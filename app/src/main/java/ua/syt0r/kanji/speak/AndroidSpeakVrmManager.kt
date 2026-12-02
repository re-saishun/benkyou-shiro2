package ua.syt0r.kanji.speak

import android.content.Context
import android.util.Log
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentLength
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import ua.syt0r.kanji.core.speak.SpeakCharacter
import ua.syt0r.kanji.core.speak.SpeakVrmManager
import ua.syt0r.kanji.core.speak.VrmCharacterInfo
import ua.syt0r.kanji.core.speak.VrmManagerState
import ua.syt0r.kanji.core.speak.VrmModelStatus
import ua.syt0r.kanji.core.supabase.SupabaseAuthState
import ua.syt0r.kanji.core.supabase.SupabaseService
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

private const val TAG = "AndroidSpeakVrmManager"

class AndroidSpeakVrmManager(
    private val context: Context,
    private val supabaseService: SupabaseService,
    engineFactory: HttpClientEngineFactory<*>
) : SpeakVrmManager {

    private val vrmDir: File by lazy {
        File(context.filesDir, "vrm").apply { mkdirs() }
    }
    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true }

    // Dedicated client with generous timeouts for large binary VRM downloads (avoids CIO 15s default)
    private val downloadClient = HttpClient(engineFactory) {
        install(HttpTimeout) {
            requestTimeoutMillis = 300_000L
            connectTimeoutMillis = 30_000L
            socketTimeoutMillis = 120_000L
        }
    }

    private val _state = MutableStateFlow(VrmManagerState())
    override val state: StateFlow<VrmManagerState> = _state

    init {
        refreshLocalCacheState(activeCharacter = SpeakCharacter.Megumi)
    }

    override suspend fun ensureLoaded(character: SpeakCharacter) {
        mutex.withLock {
            val localFile = modelFileFor(character)
            if (isValidGlbFile(localFile)) {
                val infos = buildLocalInfos()
                _state.value = _state.value.copy(
                    activeCharacter = character,
                    activeStatus = VrmModelStatus.Ready,
                    activeFilePath = localFile.absolutePath,
                    downloadProgress = 1f,
                    errorMessage = null,
                    characterInfos = infos
                )

                val remoteMeta = fetchRemoteMeta(character)
                if (remoteMeta != null && remoteMeta.available) {
                    val savedVersion = readSavedVersion(character)
                    val versionChanged = remoteMeta.version.isNotBlank() &&
                        savedVersion.isNotBlank() &&
                        remoteMeta.version != savedVersion
                    if (versionChanged) {
                        downloadModelLocked(
                            character = character,
                            expectedSize = remoteMeta.size,
                            expectedVersion = remoteMeta.version
                        )
                    } else {
                        updateCharacterRemoteInfo(character, remoteMeta)
                    }
                }
            } else {
                downloadModelLocked(character, expectedSize = null, expectedVersion = null)
            }
        }
    }

    override suspend fun checkAllModels() {
        mutex.withLock {
            _state.value = _state.value.copy(
                isCheckingAll = true,
                statusMessage = null
            )
            val updatedInfos = buildLocalInfos().toMutableMap()
            var anyError: String? = null

            for (character in SpeakCharacter.entries) {
                val localInfo = updatedInfos[character] ?: VrmCharacterInfo(character = character)
                val remote = fetchRemoteMeta(character)
                if (remote != null) {
                    val detail = when {
                        localInfo.isDownloaded && remote.available -> {
                            val savedVer = readSavedVersion(character)
                            if (savedVer.isNotBlank() && remote.version.isNotBlank() && savedVer != remote.version) {
                                "Tersedia pembaruan (${formatBytes(remote.size)})"
                            } else {
                                "Siap (${formatBytes(localInfo.fileSizeBytes)})"
                            }
                        }
                        localInfo.isDownloaded -> "Tersimpan lokal (${formatBytes(localInfo.fileSizeBytes)})"
                        remote.available -> "Tersedia di server (${formatBytes(remote.size)})"
                        else -> "Tidak tersedia di server"
                    }
                    updatedInfos[character] = localInfo.copy(
                        remoteAvailable = remote.available,
                        remoteSizeBytes = remote.size.takeIf { it > 0L },
                        statusDetail = detail
                    )
                } else {
                    anyError = "Gagal memeriksa server model VRM."
                    updatedInfos[character] = localInfo.copy(
                        statusDetail = if (localInfo.isDownloaded) {
                            "Offline • Siap (${formatBytes(localInfo.fileSizeBytes)})"
                        } else {
                            "Offline / Server belum dikonfigurasi"
                        }
                    )
                }
            }

            _state.value = _state.value.copy(
                isCheckingAll = false,
                characterInfos = updatedInfos,
                statusMessage = anyError ?: "Pemeriksaan model selesai."
            )
        }
    }

    override suspend fun downloadModel(character: SpeakCharacter) {
        mutex.withLock {
            downloadModelLocked(character, expectedSize = null, expectedVersion = null)
        }
    }

    override suspend fun downloadAllMissingModels() {
        mutex.withLock {
            for (character in SpeakCharacter.entries) {
                val file = modelFileFor(character)
                if (!isValidGlbFile(file)) {
                    downloadModelLocked(character, expectedSize = null, expectedVersion = null)
                }
            }
            val active = _state.value.activeCharacter
            val activeFile = modelFileFor(active)
            if (isValidGlbFile(activeFile)) {
                _state.value = _state.value.copy(
                    activeStatus = VrmModelStatus.Ready,
                    activeFilePath = activeFile.absolutePath,
                    errorMessage = null
                )
            }
        }
    }

    override suspend fun deleteDownloadedModels() {
        mutex.withLock {
            withContext(Dispatchers.IO) {
                SpeakCharacter.entries.forEach { char ->
                    runCatching { modelFileFor(char).delete() }
                    runCatching { tempFileFor(char).delete() }
                    runCatching { metaFileFor(char).delete() }
                }
            }
            val active = _state.value.activeCharacter
            _state.value = _state.value.copy(
                activeCharacter = active,
                activeStatus = VrmModelStatus.NotDownloaded,
                activeFilePath = null,
                downloadProgress = 0f,
                errorMessage = null,
                statusMessage = "Model VRM yang diunduh berhasil dihapus.",
                characterInfos = buildLocalInfos()
            )
        }
    }

    private suspend fun downloadModelLocked(
        character: SpeakCharacter,
        expectedSize: Long?,
        expectedVersion: String?
    ) {
        val config = supabaseService.runtimeConfig.value
        if (!config.isConfigured) {
            val localFile = modelFileFor(character)
            if (isValidGlbFile(localFile)) {
                _state.value = _state.value.copy(
                    activeCharacter = character,
                    activeStatus = VrmModelStatus.Ready,
                    activeFilePath = localFile.absolutePath,
                    errorMessage = null,
                    characterInfos = buildLocalInfos()
                )
            } else {
                _state.value = _state.value.copy(
                    activeCharacter = character,
                    activeStatus = VrmModelStatus.Error,
                    activeFilePath = null,
                    downloadProgress = 0f,
                    errorMessage = "Supabase belum dikonfigurasi untuk mengunduh model VRM.",
                    characterInfos = buildLocalInfos()
                )
            }
            return
        }

        _state.value = _state.value.copy(
            activeCharacter = character,
            activeStatus = VrmModelStatus.Downloading,
            downloadProgress = 0f,
            errorMessage = null,
            statusMessage = "Mengunduh ${character.displayName}..."
        )

        val tempFile = tempFileFor(character)
        val finalFile = modelFileFor(character)

        try {
            val authToken = if (supabaseService.state.value is SupabaseAuthState.SignedIn) {
                supabaseService.getValidAccessToken(forceRefresh = false).getOrNull()
            } else null

            val edgeUrl = "${config.url.trimEnd('/')}/functions/v1/vrm-models?id=${character.id}&action=download"

            val downloadedVersion = downloadClient.prepareGet(edgeUrl) {
                header("apikey", config.anonKey)
                if (!authToken.isNullOrBlank()) {
                    header(HttpHeaders.Authorization, "Bearer $authToken")
                }
            }.execute { response ->
                if (!response.status.isSuccess()) {
                    throwErrorFromResponse(character, response)
                }

                val isJsonResponse = response.contentType()?.match(ContentType.Application.Json) == true
                if (isJsonResponse) {
                    val jsonBody = response.bodyAsText()
                    val obj = json.decodeFromString<JsonObject>(jsonBody)
                    val signedUrl = obj["signedUrl"]?.jsonPrimitive?.contentOrNull
                        ?: obj["url"]?.jsonPrimitive?.contentOrNull
                    if (signedUrl.isNullOrBlank()) {
                        val errMsg = obj["error"]?.jsonPrimitive?.contentOrNull
                            ?: obj["message"]?.jsonPrimitive?.contentOrNull
                            ?: "Respons server tidak valid."
                        throw IllegalStateException(errMsg)
                    }
                    downloadFromDirectUrl(character, signedUrl, tempFile, expectedSize)
                } else {
                    streamBodyToFile(response, tempFile, expectedSize)
                }
            }

            if (!isValidGlbFile(tempFile)) {
                throw IllegalStateException("File yang diunduh bukan format VRM/glTF yang valid.")
            }

            withContext(Dispatchers.IO) {
                if (finalFile.exists()) finalFile.delete()
                if (!tempFile.renameTo(finalFile)) {
                    tempFile.copyTo(finalFile, overwrite = true)
                    tempFile.delete()
                }
                val versionToSave = (expectedVersion ?: downloadedVersion).trim()
                if (versionToSave.isNotEmpty()) {
                    metaFileFor(character).writeText(versionToSave)
                }
            }

            val updatedInfos = buildLocalInfos()
            _state.value = _state.value.copy(
                activeCharacter = character,
                activeStatus = VrmModelStatus.Ready,
                activeFilePath = finalFile.absolutePath,
                downloadProgress = 1f,
                errorMessage = null,
                statusMessage = "${character.displayName} berhasil diunduh.",
                characterInfos = updatedInfos
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error downloading VRM for ${character.id}", e)
            runCatching { tempFile.delete() }
            val hasFallbackCache = isValidGlbFile(finalFile)
            _state.value = _state.value.copy(
                activeCharacter = character,
                activeStatus = if (hasFallbackCache) VrmModelStatus.Ready else VrmModelStatus.Error,
                activeFilePath = if (hasFallbackCache) finalFile.absolutePath else null,
                downloadProgress = 0f,
                errorMessage = if (hasFallbackCache) null else (e.message ?: "Gagal mengunduh model VRM."),
                statusMessage = e.message,
                characterInfos = buildLocalInfos()
            )
        }
    }

    private suspend fun downloadFromDirectUrl(
        character: SpeakCharacter,
        directUrl: String,
        tempFile: File,
        expectedSize: Long?
    ): String {
        return downloadClient.prepareGet(directUrl).execute { directResp ->
            if (!directResp.status.isSuccess()) {
                throwErrorFromResponse(character, directResp)
            }
            streamBodyToFile(directResp, tempFile, expectedSize)
        }
    }

    private suspend fun streamBodyToFile(
        response: HttpResponse,
        tempFile: File,
        expectedSize: Long?
    ): String {
        val totalBytes = response.contentLength() ?: expectedSize ?: 0L
        val channel = response.bodyAsChannel()
        var bytesWritten = 0L

        withContext(Dispatchers.IO) {
            if (tempFile.exists()) tempFile.delete()
            FileOutputStream(tempFile).use { fos ->
                val buffer = ByteArray(32 * 1024)
                while (!channel.isClosedForRead) {
                    val read = channel.readAvailable(buffer, 0, buffer.size)
                    if (read <= 0) break
                    fos.write(buffer, 0, read)
                    bytesWritten += read
                    if (totalBytes > 0L) {
                        val progress = (bytesWritten.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                        _state.value = _state.value.copy(downloadProgress = progress)
                    }
                }
                fos.flush()
            }
        }

        if (expectedSize != null && expectedSize > 0L && tempFile.length() != expectedSize) {
            throw IllegalStateException("Ukuran file model tidak cocok (${tempFile.length()} vs $expectedSize).")
        }

        return response.headers[HttpHeaders.ETag]?.replace("\"", "").orEmpty()
    }

    private suspend fun throwErrorFromResponse(
        character: SpeakCharacter,
        response: HttpResponse
    ): Nothing {
        val errText = runCatching { response.bodyAsText() }.getOrNull().orEmpty()
        val parsedMsg = runCatching {
            val obj = json.decodeFromString<JsonObject>(errText)
            obj["error"]?.jsonPrimitive?.contentOrNull
                ?: obj["message"]?.jsonPrimitive?.contentOrNull
        }.getOrNull()
        throw IllegalStateException(
            parsedMsg ?: "Gagal mengunduh model ${character.displayName} (HTTP ${response.status.value})"
        )
    }

    private data class RemoteVrmMeta(
        val available: Boolean,
        val size: Long,
        val version: String
    )

    private suspend fun fetchRemoteMeta(character: SpeakCharacter): RemoteVrmMeta? {
        val config = supabaseService.runtimeConfig.value
        if (!config.isConfigured) return null

        return runCatching {
            val authToken = if (supabaseService.state.value is SupabaseAuthState.SignedIn) {
                supabaseService.getValidAccessToken(forceRefresh = false).getOrNull()
            } else null

            val url = "${config.url.trimEnd('/')}/functions/v1/vrm-models?id=${character.id}&action=check"
            val response = downloadClient.get(url) {
                header("apikey", config.anonKey)
                if (!authToken.isNullOrBlank()) {
                    header(HttpHeaders.Authorization, "Bearer $authToken")
                }
            }
            val body = response.bodyAsText()
            val obj = json.decodeFromString<JsonObject>(body)
            val available = obj["available"]?.jsonPrimitive?.booleanOrNull == true
            val size = obj["size"]?.jsonPrimitive?.longOrNull ?: 0L
            val version = obj["version"]?.jsonPrimitive?.contentOrNull ?: ""
            RemoteVrmMeta(available = available, size = size, version = version)
        }.getOrNull()
    }

    private fun refreshLocalCacheState(activeCharacter: SpeakCharacter) {
        val file = modelFileFor(activeCharacter)
        val isReady = isValidGlbFile(file)
        _state.value = _state.value.copy(
            activeCharacter = activeCharacter,
            activeStatus = if (isReady) VrmModelStatus.Ready else VrmModelStatus.NotDownloaded,
            activeFilePath = if (isReady) file.absolutePath else null,
            characterInfos = buildLocalInfos()
        )
    }

    private fun updateCharacterRemoteInfo(character: SpeakCharacter, remote: RemoteVrmMeta) {
        val currentMap = _state.value.characterInfos.toMutableMap()
        val existing = currentMap[character] ?: VrmCharacterInfo(character = character)
        currentMap[character] = existing.copy(
            remoteAvailable = remote.available,
            remoteSizeBytes = remote.size.takeIf { it > 0L }
        )
        _state.value = _state.value.copy(characterInfos = currentMap)
    }

    private fun buildLocalInfos(): Map<SpeakCharacter, VrmCharacterInfo> {
        val existingMap = _state.value.characterInfos
        return SpeakCharacter.entries.associateWith { character ->
            val file = modelFileFor(character)
            val downloaded = isValidGlbFile(file)
            val size = if (downloaded) file.length() else 0L
            val prev = existingMap[character]
            VrmCharacterInfo(
                character = character,
                isDownloaded = downloaded,
                fileSizeBytes = size,
                remoteAvailable = prev?.remoteAvailable,
                remoteSizeBytes = prev?.remoteSizeBytes,
                statusDetail = if (downloaded) {
                    "Siap (${formatBytes(size)})"
                } else {
                    "Belum diunduh"
                }
            )
        }
    }

    private fun modelFileFor(character: SpeakCharacter): File = File(vrmDir, "${character.id}.vrm")
    private fun tempFileFor(character: SpeakCharacter): File = File(vrmDir, "${character.id}.vrm.tmp")
    private fun metaFileFor(character: SpeakCharacter): File = File(vrmDir, "${character.id}.version")

    private fun readSavedVersion(character: SpeakCharacter): String {
        val f = metaFileFor(character)
        return if (f.exists()) runCatching { f.readText().trim() }.getOrDefault("") else ""
    }

    private fun isValidGlbFile(file: File): Boolean {
        if (!file.exists() || file.length() <= 1024L) return false
        return runCatching {
            val magic = ByteArray(4)
            FileInputStream(file).use { input ->
                val read = input.read(magic)
                read == 4 &&
                    magic[0] == 'g'.code.toByte() &&
                    magic[1] == 'l'.code.toByte() &&
                    magic[2] == 'T'.code.toByte() &&
                    magic[3] == 'F'.code.toByte()
            }
        }.getOrDefault(false)
    }

    private fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 KB"
        val mb = bytes.toDouble() / (1024.0 * 1024.0)
        return if (mb >= 1.0) {
            val rounded = kotlin.math.round(mb * 10.0) / 10.0
            "$rounded MB"
        } else {
            val kb = (bytes / 1024L).coerceAtLeast(1L)
            "$kb KB"
        }
    }

}
