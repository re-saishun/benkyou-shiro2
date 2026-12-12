package ua.syt0r.kanji.core

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.copyTo
import io.ktor.utils.io.jvm.javaio.toByteReadChannel
import io.ktor.utils.io.streams.asByteWriteChannel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.koin.core.module.Module
import org.koin.dsl.module
import ua.syt0r.kanji.Res
import ua.syt0r.kanji.core.app_data.AppDataDatabaseProvider
import ua.syt0r.kanji.core.app_data.AppDataDatabaseVersion
import ua.syt0r.kanji.core.app_data.AppDataDatabaseResourceName
import ua.syt0r.kanji.core.app_data.db.AppDataDatabase
import ua.syt0r.kanji.core.AppSecretsConfig
import ua.syt0r.kanji.core.user_data.preferences.PreferencesContentLanguage
import ua.syt0r.kanji.core.backup.BackupArchiveData
import ua.syt0r.kanji.core.backup.BackupArchiveHandler
import ua.syt0r.kanji.core.backup.BackupArchiveSchema
import ua.syt0r.kanji.core.backup.BackupInfo
import ua.syt0r.kanji.core.file.PlatformFile
import ua.syt0r.kanji.core.file.PlatformFileHandler
import ua.syt0r.kanji.core.logger.LoggerConfiguration
import ua.syt0r.kanji.core.security.SecureStorage
import ua.syt0r.kanji.core.sync.SyncBackupFileProvider
import ua.syt0r.kanji.core.tts.KanaTtsManager
import ua.syt0r.kanji.core.user_data.database.DatabaseConnection
import ua.syt0r.kanji.core.user_data.database.UserDataDatabaseContract
import ua.syt0r.kanji.core.user_data.db.UserDataDatabase
import ua.syt0r.kanji.core.user_data.preferences.DefaultUserPreferencesMigrationManager
import ua.syt0r.kanji.core.supabase.GoogleSignInBridge
import ua.syt0r.kanji.core.supabase.GoogleSignInResult
import ua.syt0r.kanji.core.speak.SpeakCallConnectionState
import ua.syt0r.kanji.core.speak.SpeakVoiceCallBridge
import ua.syt0r.kanji.core.speak.SpeakVoiceCallStatus
import ua.syt0r.kanji.core.speak.SpeakVrmManager
import ua.syt0r.kanji.core.speak.SpeakCharacter
import ua.syt0r.kanji.core.speak.VrmManagerState
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.encodeToStream
import java.io.File
import java.io.InputStream
import java.sql.DriverManager
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import java.security.MessageDigest

private val desktopDataDir: File
    get() = File(System.getProperty("user.home"), ".kanji-dojo").apply { mkdirs() }

private const val IndonesianPatchVersion = 2

private fun envConfig(name: String): String =
    System.getenv(name).orEmpty().trim().takeUnless {
        it.startsWith("your_") && it.endsWith("_here")
    }.orEmpty()

val jvmPlatformComponentsModule: Module = module {
    single { LoggerConfiguration(isEnabled = false) }
    single<AppSecretsConfig> {
        object : AppSecretsConfig {
            override val supabaseUrl = envConfig("SUPABASE_URL")
            override val supabaseAnonKey = envConfig("SUPABASE_ANON_KEY")
            override val googleWebClientId = envConfig("GOOGLE_WEB_CLIENT_ID")
        }
    }
    single<DataStore<*>> {
        PreferenceDataStoreFactory.create(
            migrations = DefaultUserPreferencesMigrationManager.DefaultMigrations,
            produceFile = { File(desktopDataDir, "preferences.preferences_pb") }
        )
    }
    single<AppDataDatabaseProvider> {
        JvmAppDataDatabaseProvider(
            appPreferences = get(),
            databaseDirectory = File(desktopDataDir, "databases")
        )
    }
    single<UserDataDatabaseContract.PlatformHandler> {
        JvmUserDataDatabasePlatformHandler(
            databaseDirectory = File(desktopDataDir, "databases"),
            migrationProvider = get()
        )
    }
    single<PlatformFileHandler> { JvmPlatformFileHandler() }
    single<BackupArchiveHandler> { JvmBackupArchiveHandler() }
    single<SyncBackupFileProvider> {
        object : SyncBackupFileProvider {
            override fun invoke() = PlatformFile(File(desktopDataDir, "sync_backup.zip").toURI())
        }
    }
    single<SecureStorage> { JvmSecureStorage(File(desktopDataDir, "secure")) }
    single<GoogleSignInBridge> {
        object : GoogleSignInBridge {
            override suspend fun signIn(webClientId: String) = GoogleSignInResult.NotConfigured
        }
    }
    single<SpeakVoiceCallBridge> { DesktopSpeakVoiceCallBridge }
    single<SpeakVrmManager> { DesktopSpeakVrmManager(File(desktopDataDir, "vrm")) }
    single<KanaTtsManager> { DesktopKanaTtsManager }
}

private class JvmAppDataDatabaseProvider(
    private val appPreferences: ua.syt0r.kanji.core.user_data.preferences.PreferencesContract.AppPreferences,
    private val databaseDirectory: File
) : AppDataDatabaseProvider {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cache = mutableMapOf<PreferencesContentLanguage, Deferred<AppDataDatabase>>()

    override fun provideAsync(): Deferred<AppDataDatabase> = scope.async {
        provideAsync(appPreferences.contentLanguage.get()).await()
    }

    @Synchronized
    override fun provideAsync(
        language: PreferencesContentLanguage
    ): Deferred<AppDataDatabase> = cache.getOrPut(language) {
        scope.async {
            databaseDirectory.mkdirs()
            val resourceVersion = when (language) {
                PreferencesContentLanguage.English -> "v$AppDataDatabaseVersion"
                PreferencesContentLanguage.Indonesian -> "v$AppDataDatabaseVersion-patch$IndonesianPatchVersion"
            }
            val dbFile = File(databaseDirectory, "app_data_${language.name.lowercase()}_$resourceVersion.db")
            if (!dbFile.exists()) {
                @OptIn(ExperimentalResourceApi::class)
                val bytes = Res.readBytes("files/$AppDataDatabaseResourceName")
                dbFile.writeBytes(bytes)
                if (language == PreferencesContentLanguage.Indonesian) {
                    applyIndonesianPatch(dbFile)
                }
            }
            val driver = JdbcSqliteDriver("jdbc:sqlite:${dbFile.absolutePath}")
            AppDataDatabase(driver)
        }
    }

    @OptIn(ExperimentalResourceApi::class)
    private suspend fun applyIndonesianPatch(databaseFile: File) = withContext(Dispatchers.IO) {
        val patch = Res.readBytes("files/indonesian_patch.sql").decodeToString()
        val statements = mutableListOf<String>()
        val current = StringBuilder()
        patch.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isNotEmpty() && !trimmed.startsWith("--")) {
                if (trimmed.equals("BEGIN TRANSACTION;", true) ||
                    trimmed.equals("COMMIT;", true) ||
                    trimmed.equals("BEGIN TRANSACTION", true) ||
                    trimmed.equals("COMMIT", true)
                ) return@forEach
                current.append(line).append('\n')
                if (trimmed.endsWith(";")) {
                    statements += current.toString().trim().removeSuffix(";")
                    current.clear()
                }
            }
        }
        DriverManager.getConnection("jdbc:sqlite:${databaseFile.absolutePath}").use { connection ->
            connection.createStatement().use { statement ->
                connection.autoCommit = false
                statements.forEach { sql -> statement.execute(sql) }
                connection.commit()
            }
        }
    }
}

private class JvmUserDataDatabasePlatformHandler(
    private val databaseDirectory: File,
    private val migrationProvider: UserDataDatabaseContract.MigrationProvider
) : UserDataDatabaseContract.PlatformHandler {
    private val databaseFile: File
        get() = File(databaseDirectory, "user_data.db")

    override suspend fun newConnection(): DatabaseConnection = withContext(Dispatchers.IO) {
        databaseDirectory.mkdirs()
        val driver = JdbcSqliteDriver(
            url = "jdbc:sqlite:${databaseFile.absolutePath}",
            schema = UserDataDatabase.Schema,
            callbacks = migrationProvider().toList()
        )
        DatabaseConnection(driver, UserDataDatabase(driver))
    }

    override fun getDatabaseAsFile(): PlatformFile = PlatformFile(databaseFile.toURI())

    override suspend fun replaceDatabaseFile(content: ByteReadChannel) {
        databaseDirectory.mkdirs()
        databaseFile.outputStream().use { output ->
            val writeChannel = output.asByteWriteChannel()
            content.copyTo(writeChannel)
            writeChannel.flushAndClose()
        }
    }
}

private class JvmPlatformFileHandler : PlatformFileHandler {
    override fun read(file: PlatformFile): ByteReadChannel = file.asFile().inputStream().toByteReadChannel()

    override suspend fun write(file: PlatformFile, channel: ByteReadChannel) {
        file.asFile().parentFile?.mkdirs()
        file.asFile().outputStream().use { output ->
            val writeChannel = output.asByteWriteChannel()
            channel.copyTo(writeChannel)
            writeChannel.flushAndClose()
        }
    }

    override fun delete(file: PlatformFile) {
        file.asFile().deleteRecursively()
    }
}

@OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
private class JvmBackupArchiveHandler : BackupArchiveHandler {
    private val json = Json { prettyPrint = true }

    override suspend fun writeBackupZip(
        backupInfo: BackupInfo,
        preferences: JsonObject,
        database: PlatformFile,
        output: PlatformFile
    ) {
        output.asFile().parentFile?.mkdirs()
        ZipOutputStream(output.asFile().outputStream()).use { zip ->
            zip.writeJson(BackupArchiveSchema.BACKUP_INFO_FILENAME, backupInfo)
            zip.writeJson(BackupArchiveSchema.PREFERENCES_FILENAME, preferences)
            zip.putNextEntry(ZipEntry(backupInfo.userDatabaseFileName))
            database.asFile().inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
        }
    }

    override suspend fun readZipBackupInfo(file: PlatformFile): BackupInfo =
        file.withZipEntry(BackupArchiveSchema.BACKUP_INFO_FILENAME) {
            kotlinx.serialization.json.decodeFromStream(this)
        }

    override suspend fun readBackupZip(
        file: PlatformFile,
        action: suspend (BackupArchiveData) -> Unit
    ) {
        val info = readZipBackupInfo(file)
        val preferences = file.withZipEntry(BackupArchiveSchema.PREFERENCES_FILENAME) {
            kotlinx.serialization.json.decodeFromStream<JsonObject>(this)
        }
        file.withZipEntry(info.userDatabaseFileName) {
            action(BackupArchiveData(info, preferences, toByteReadChannel()))
        }
    }

    private inline fun <reified T> ZipOutputStream.writeJson(name: String, data: T) {
        putNextEntry(ZipEntry(name))
        json.encodeToStream(data, this)
        closeEntry()
    }

    private inline fun <T> PlatformFile.withZipEntry(name: String, block: InputStream.() -> T): T {
        ZipInputStream(asFile().inputStream()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: error("Backup archive is missing $name")
                if (entry.name == name) return zip.block()
            }
        }
    }
}

private class JvmSecureStorage(private val directory: File) : SecureStorage {
    private val keyFile = File(directory, "cache.key")
    private val key: SecretKey by lazy { loadOrCreateKey() }

    override suspend fun read(key: String): String? {
        val file = fileFor(key)
        if (!file.exists()) return null
        val payload = file.readBytes()
        require(payload.size > 12) { "Invalid secure-cache data" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, this.key, GCMParameterSpec(128, payload.copyOfRange(0, 12)))
        return cipher.doFinal(payload.copyOfRange(12, payload.size)).decodeToString()
    }

    override suspend fun write(key: String, value: String) {
        directory.mkdirs()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, this.key)
        val payload = cipher.iv + cipher.doFinal(value.encodeToByteArray())
        fileFor(key).writeBytes(payload)
    }

    override suspend fun delete(key: String) {
        val file = fileFor(key)
        check(!file.exists() || file.delete()) { "Could not delete secure-cache entry." }
    }

    private fun fileFor(name: String): File {
        val hash = MessageDigest.getInstance("SHA-256").digest(name.encodeToByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(directory, "$hash.enc")
    }

    private fun loadOrCreateKey(): SecretKey {
        directory.mkdirs()
        if (!keyFile.exists()) {
            val generator = KeyGenerator.getInstance("AES")
            generator.init(256)
            keyFile.writeBytes(generator.generateKey().encoded)
        }
        return javax.crypto.spec.SecretKeySpec(keyFile.readBytes(), "AES")
    }
}

private object DesktopSpeakVoiceCallBridge : SpeakVoiceCallBridge {
    private val _status = MutableStateFlow(
        SpeakVoiceCallStatus(
            connectionState = SpeakCallConnectionState.Error,
            errorMessage = "Live voice conversation is not available on desktop yet."
        )
    )
    override val isSupported: Boolean = false
    override val status: StateFlow<SpeakVoiceCallStatus> = _status
    override val learnedFacts = MutableSharedFlow<Pair<String, String>>().asSharedFlow()
    override suspend fun startCall(
        systemPrompt: String,
        voicePreset: ua.syt0r.kanji.core.speak.CharacterVoicePreset,
        voiceName: String,
        character: SpeakCharacter,
        memoryEnabled: Boolean,
        existingFactsSummary: String,
        customApiUrl: String,
        customApiKey: String
    ) {
        _status.value = _status.value.copy(errorMessage = "Live voice conversation is not available on desktop yet.")
    }
    override suspend fun stopCall() { _status.value = SpeakVoiceCallStatus() }
    override suspend fun toggleMute() = unavailable()
    override suspend fun setListenHold(hold: Boolean) = unavailable()
    override suspend fun interruptPlayback() = unavailable()

    private fun unavailable() {
        _status.value = _status.value.copy(
            connectionState = SpeakCallConnectionState.Error,
            errorMessage = "Live voice conversation is not available on desktop yet."
        )
    }
}

private class DesktopSpeakVrmManager(private val directory: File) : SpeakVrmManager {
    private val mutableState = MutableStateFlow(VrmManagerState())
    override val state: StateFlow<VrmManagerState> = mutableState
    override suspend fun ensureLoaded(character: SpeakCharacter) {
        mutableState.value = mutableState.value.copy(
            activeCharacter = character,
            activeFilePath = null,
            errorMessage = "VRM model management is not available on desktop yet."
        )
    }
    override suspend fun checkAllModels() {
        mutableState.value = mutableState.value.copy(
            isCheckingAll = false,
            statusMessage = "VRM model management is not available on desktop yet.",
            errorMessage = "VRM model management is not available on desktop yet."
        )
    }
    override suspend fun downloadModel(character: SpeakCharacter) = ensureLoaded(character)
    override suspend fun downloadAllMissingModels() = ensureLoaded(SpeakCharacter.Megumi)
    override suspend fun deleteDownloadedModels() {
        check(!directory.exists() || directory.deleteRecursively()) {
            "Could not delete downloaded desktop VRM models."
        }
        mutableState.value = VrmManagerState(
            statusMessage = "VRM model management is not available on desktop yet."
        )
    }
}

private object DesktopKanaTtsManager : KanaTtsManager {
    override suspend fun speak(reading: ua.syt0r.kanji.core.japanese.KanaReading) {
        val os = System.getProperty("os.name").lowercase()
        if (os.contains("win")) {
            val escapedText = reading.nihonShiki.replace("'", "''")
            val script = "Add-Type -AssemblyName System.Speech; " +
                "\$voice = New-Object System.Speech.Synthesis.SpeechSynthesizer; " +
                "\$voice.Speak('$escapedText')"
            check(ProcessBuilder("powershell.exe", "-NoProfile", "-Command", script)
                .start().waitFor() == 0) { "Windows text-to-speech could not speak this kana." }
        } else {
            val tts = listOf("espeak-ng", "espeak").firstOrNull { commandExists(it) }
                ?: error("Install espeak-ng to enable kana audio on this desktop.")
            check(ProcessBuilder(tts, reading.nihonShiki).start().waitFor() == 0) {
                "The installed desktop text-to-speech engine failed."
            }
        }
    }

    private fun commandExists(command: String): Boolean =
        runCatching { ProcessBuilder("sh", "-c", "command -v $command").start().waitFor() == 0 }
            .getOrDefault(false)
}

private fun PlatformFile.asFile(): File = File(uri)
