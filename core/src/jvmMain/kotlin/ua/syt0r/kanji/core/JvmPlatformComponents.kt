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
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.koin.core.module.Module
import org.koin.dsl.module
import ua.syt0r.kanji.JvmMainBuildConfig
import ua.syt0r.kanji.Res
import ua.syt0r.kanji.core.app_data.AppDataDatabaseProvider
import ua.syt0r.kanji.core.app_data.AppDataDatabaseResourceName
import ua.syt0r.kanji.core.app_data.AppDataDatabaseVersion
import ua.syt0r.kanji.core.app_data.db.AppDataDatabase
import ua.syt0r.kanji.core.backup.BackupArchiveData
import ua.syt0r.kanji.core.backup.BackupArchiveHandler
import ua.syt0r.kanji.core.backup.BackupArchiveSchema
import ua.syt0r.kanji.core.backup.BackupInfo
import ua.syt0r.kanji.core.file.PlatformFile
import ua.syt0r.kanji.core.file.PlatformFileHandler
import ua.syt0r.kanji.core.logger.LoggerConfiguration
import ua.syt0r.kanji.core.security.SecureStorage
import ua.syt0r.kanji.core.speak.JvmSpeakVoiceCallBridge
import ua.syt0r.kanji.core.speak.JvmSpeakVrmManager
import ua.syt0r.kanji.core.speak.SpeakVoiceCallBridge
import ua.syt0r.kanji.core.speak.SpeakVrmManager
import ua.syt0r.kanji.core.supabase.GoogleSignInBridge
import ua.syt0r.kanji.core.supabase.GoogleSignInResult
import ua.syt0r.kanji.core.sync.SyncBackupFileProvider
import ua.syt0r.kanji.core.tts.JvmKanaTtsManager
import ua.syt0r.kanji.core.tts.KanaTtsManager
import ua.syt0r.kanji.core.tts.Neural2BKanaVoiceData
import ua.syt0r.kanji.core.user_data.database.DatabaseConnection
import ua.syt0r.kanji.core.user_data.database.UserDataDatabaseContract
import ua.syt0r.kanji.core.user_data.db.UserDataDatabase
import ua.syt0r.kanji.core.user_data.preferences.DefaultUserPreferencesMigrationManager
import ua.syt0r.kanji.core.user_data.preferences.PreferencesContentLanguage
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.sql.DriverManager
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

private val desktopDataDir: File
    get() = File(System.getProperty("user.home"), ".kanji-dojo").apply { mkdirs() }

private const val IndonesianPatchVersion = 3

private fun resolveSecret(envName: String, builtInDefault: String): String {
    val fromEnv = System.getenv(envName).orEmpty().trim()
        .takeUnless { it.startsWith("your_") && it.endsWith("_here") }
        .orEmpty()
    if (fromEnv.isNotEmpty()) return fromEnv
    return builtInDefault.trim()
        .takeUnless { it.startsWith("your_") && it.endsWith("_here") }
        .orEmpty()
}

val jvmPlatformComponentsModule: Module = module {
    single { LoggerConfiguration(isEnabled = false) }
    single<AppSecretsConfig> {
        object : AppSecretsConfig {
            override val supabaseUrl = resolveSecret(
                envName = "SUPABASE_URL",
                builtInDefault = JvmMainBuildConfig.defaultSupabaseUrl
            ).trimEnd('/')
            override val supabaseAnonKey = resolveSecret(
                envName = "SUPABASE_ANON_KEY",
                builtInDefault = JvmMainBuildConfig.defaultSupabaseAnonKey
            )
            override val googleWebClientId = resolveSecret(
                envName = "GOOGLE_WEB_CLIENT_ID",
                builtInDefault = JvmMainBuildConfig.defaultGoogleWebClientId
            )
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
    single<SpeakVoiceCallBridge> {
        JvmSpeakVoiceCallBridge(
            supabaseService = get(),
            networkClients = get(),
            engineFactory = get()
        )
    }
    single<SpeakVrmManager> {
        JvmSpeakVrmManager(
            vrmDir = File(desktopDataDir, "vrm"),
            supabaseService = get(),
            engineFactory = get()
        )
    }
    single<KanaTtsManager> {
        JvmKanaTtsManager(
            voiceData = Neural2BKanaVoiceData(
                assetPath = "files/${JvmMainBuildConfig.kanaVoiceAssetName}"
            )
        )
    }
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
            callbacks = migrationProvider()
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

@OptIn(ExperimentalSerializationApi::class)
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
            json.decodeFromStream(this)
        }

    override suspend fun readBackupZip(
        file: PlatformFile,
        action: suspend (BackupArchiveData) -> Unit
    ) {
        val info = readZipBackupInfo(file)
        val preferences = file.withZipEntry(BackupArchiveSchema.PREFERENCES_FILENAME) {
            json.decodeFromStream<JsonObject>(this)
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
        return SecretKeySpec(keyFile.readBytes(), "AES")
    }
}

private fun PlatformFile.asFile(): File = File(uri)
