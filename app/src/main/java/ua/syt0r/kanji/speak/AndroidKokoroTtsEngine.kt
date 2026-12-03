package ua.syt0r.kanji.speak

import android.content.Context
import android.util.Log
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsKokoroModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.contentLength
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import ua.syt0r.kanji.core.speak.CharacterVoicePreset
import ua.syt0r.kanji.core.speak.KokoroModelState
import ua.syt0r.kanji.core.speak.KokoroModelStatus
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.round

private const val TAG = "AndroidKokoroTtsEngine"
private const val KOKORO_MODEL_DIR_NAME = "kokoro-int8-multi-lang-v1_0"
private const val KOKORO_ARCHIVE_URL =
    "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/kokoro-int8-multi-lang-v1_0.tar.bz2"
private const val EXPECTED_MIN_MODEL_BYTES = 20_000_000L

data class KokoroAudioChunk(
    val pcmBytes: ByteArray,
    val sampleRate: Int
)

class AndroidKokoroTtsEngine(
    private val context: Context,
    engineFactory: HttpClientEngineFactory<*>
) {

    private val rootDir: File by lazy {
        File(context.filesDir, "kokoro_tts").apply { mkdirs() }
    }
    private val modelDir: File by lazy {
        File(rootDir, KOKORO_MODEL_DIR_NAME)
    }
    private val tempArchiveFile: File by lazy {
        File(rootDir, "$KOKORO_MODEL_DIR_NAME.tar.bz2.tmp")
    }
    private val readyMarkerFile: File by lazy {
        File(modelDir, ".ready")
    }

    private val downloadMutex = Mutex()
    private val engineMutex = Mutex()
    private val synthMutex = Mutex()
    private val activeCancelFlag = AtomicBoolean(false)

    @Volatile
    private var offlineTts: OfflineTts? = null

    // Very generous timeouts for ~145 MB archive downloads over mobile connections
    private val downloadClient = HttpClient(engineFactory) {
        install(HttpTimeout) {
            requestTimeoutMillis = 1_800_000L // 30 minutes
            connectTimeoutMillis = 60_000L   // 60 seconds
            socketTimeoutMillis = 300_000L   // 5 minutes per read
        }
    }

    private val _state = MutableStateFlow(KokoroModelState())
    val state: StateFlow<KokoroModelState> = _state

    init {
        refreshLocalStatus()
    }

    fun isModelReady(): Boolean = hasValidLocalFiles()

    fun refreshLocalStatus() {
        val ready = hasValidLocalFiles()
        if (ready) {
            val totalSize = computeDirSize(modelDir)
            _state.value = KokoroModelState(
                status = KokoroModelStatus.Ready,
                progress = 1f,
                statusDetail = "Siap (${formatBytes(totalSize)})",
                errorMessage = null
            )
        } else {
            _state.value = KokoroModelState(
                status = KokoroModelStatus.NotDownloaded,
                progress = 0f,
                statusDetail = "Belum diunduh (~145 MB)",
                errorMessage = null
            )
        }
    }

    suspend fun ensureDownloaded(force: Boolean = false): Boolean {
        if (!force && hasValidLocalFiles()) {
            refreshLocalStatus()
            return true
        }
        return downloadMutex.withLock {
            if (!force && hasValidLocalFiles()) {
                refreshLocalStatus()
                return@withLock true
            }
            downloadAndExtractLocked()
        }
    }

    suspend fun deleteModel() {
        abortSynthesis()
        downloadMutex.withLock {
            engineMutex.withLock {
                runCatching { offlineTts?.release() }
                offlineTts = null
            }
            withContext(Dispatchers.IO) {
                runCatching { tempArchiveFile.delete() }
                runCatching { modelDir.deleteRecursively() }
            }
            refreshLocalStatus()
        }
    }

    fun abortSynthesis() {
        activeCancelFlag.set(true)
    }

    suspend fun synthesizeStreaming(
        text: String,
        preset: CharacterVoicePreset,
        shouldContinue: () -> Boolean,
        onChunk: (KokoroAudioChunk) -> Unit
    ): Boolean {
        val cleanText = text.trim()
        if (cleanText.isBlank()) return false

        val tts = ensureEngineInitialized() ?: return false
        val (sid, speed) = mapPresetToKokoroVoice(preset)

        activeCancelFlag.set(false)
        return synthMutex.withLock {
            if (!shouldContinue() || activeCancelFlag.get()) {
                return@withLock false
            }

            withContext(Dispatchers.IO) {
                var emittedAny = false
                runCatching {
                    val sampleRate = runCatching { tts.sampleRate() }.getOrDefault(24_000)
                        .takeIf { it in 8_000..48_000 } ?: 24_000

                    val generated = tts.generateWithCallback(
                        text = cleanText,
                        sid = sid,
                        speed = speed
                    ) { samples: FloatArray ->
                        if (!shouldContinue() || activeCancelFlag.get()) {
                            return@generateWithCallback 0
                        }
                        if (samples.isNotEmpty()) {
                            emittedAny = true
                            onChunk(
                                KokoroAudioChunk(
                                    pcmBytes = floatArrayToPcm16(samples),
                                    sampleRate = sampleRate
                                )
                            )
                        }
                        1
                    }

                    // Fallback in case the native build buffered samples only in GeneratedAudio without invoking callback
                    if (!emittedAny &&
                        generated.samples.isNotEmpty() &&
                        shouldContinue() &&
                        !activeCancelFlag.get()
                    ) {
                        val sr = generated.sampleRate.takeIf { it in 8_000..48_000 } ?: sampleRate
                        emittedAny = true
                        onChunk(
                            KokoroAudioChunk(
                                pcmBytes = floatArrayToPcm16(generated.samples),
                                sampleRate = sr
                            )
                        )
                    }
                }.onFailure { err ->
                    Log.e(TAG, "Kokoro synthesis failed", err)
                }
                emittedAny
            }
        }
    }

    private suspend fun ensureEngineInitialized(): OfflineTts? {
        offlineTts?.let { return it }
        if (!hasValidLocalFiles()) return null

        return engineMutex.withLock {
            offlineTts?.let { return@withLock it }
            withContext(Dispatchers.IO) {
                val modelFile = resolveModelFile() ?: return@withContext null
                val voicesFile = File(modelDir, "voices.bin")
                val tokensFile = File(modelDir, "tokens.txt")
                val espeakDir = File(modelDir, "espeak-ng-data")

                // Try explicit lang="ja" first, then auto/blank if native config rejects explicit tag
                for (langTag in listOf("ja", "")) {
                    val initialized = runCatching {
                        val kokoroConfig = OfflineTtsKokoroModelConfig(
                            model = modelFile.absolutePath,
                            voices = voicesFile.absolutePath,
                            tokens = tokensFile.absolutePath,
                            dataDir = espeakDir.absolutePath,
                            lexicon = "", // Keep empty so Japanese is never misrouted through Chinese lexicon
                            lang = langTag
                        )
                        val modelConfig = OfflineTtsModelConfig(
                            kokoro = kokoroConfig,
                            numThreads = 2,
                            debug = false,
                            provider = "cpu"
                        )
                        val config = OfflineTtsConfig(
                            model = modelConfig,
                            maxNumSentences = 1
                        )
                        OfflineTts(assetManager = null, config = config)
                    }.onFailure { err ->
                        Log.w(TAG, "OfflineTts init attempt (lang='$langTag') failed: ${err.message}")
                    }.getOrNull()

                    if (initialized != null) {
                        offlineTts = initialized
                        Log.i(TAG, "Kokoro-82M OfflineTts initialized (lang='$langTag')")
                        return@withContext initialized
                    }
                }
                null
            }
        }
    }

    private suspend fun downloadAndExtractLocked(): Boolean {
        _state.value = KokoroModelState(
            status = KokoroModelStatus.Downloading,
            progress = 0f,
            statusDetail = "Menghubungkan server Kokoro-82M...",
            errorMessage = null
        )

        var lastError: Throwable? = null
        for (attempt in 1..2) {
            try {
                downloadArchiveWithProgress()
                extractTarBz2Archive()
                if (!hasValidLocalFiles()) {
                    throw IllegalStateException("File model Kokoro-82M tidak lengkap setelah ekstraksi.")
                }
                withContext(Dispatchers.IO) {
                    readyMarkerFile.writeText("ok")
                    runCatching { tempArchiveFile.delete() }
                }
                refreshLocalStatus()
                return true
            } catch (e: Throwable) {
                lastError = e
                Log.w(TAG, "Kokoro download attempt $attempt failed: ${e.message}", e)
                withContext(Dispatchers.IO) {
                    runCatching { tempArchiveFile.delete() }
                }
            }
        }

        withContext(Dispatchers.IO) {
            runCatching { modelDir.deleteRecursively() }
        }
        val msg = lastError?.message ?: "Gagal mengunduh model Kokoro-82M."
        _state.value = KokoroModelState(
            status = KokoroModelStatus.Error,
            progress = 0f,
            statusDetail = "Gagal mengunduh",
            errorMessage = msg
        )
        return false
    }

    private suspend fun downloadArchiveWithProgress() {
        downloadClient.prepareGet(KOKORO_ARCHIVE_URL).execute { response ->
            if (!response.status.isSuccess()) {
                throw IllegalStateException("Gagal mengunduh Kokoro-82M (HTTP ${response.status.value})")
            }

            val totalBytes = response.contentLength() ?: 152_000_000L
            val channel = response.bodyAsChannel()
            var bytesWritten = 0L
            var lastUiUpdateBytes = 0L

            withContext(Dispatchers.IO) {
                rootDir.mkdirs()
                if (tempArchiveFile.exists()) tempArchiveFile.delete()
                FileOutputStream(tempArchiveFile).use { fos ->
                    val buffer = ByteArray(64 * 1024)
                    while (!channel.isClosedForRead) {
                        val read = channel.readAvailable(buffer, 0, buffer.size)
                        if (read <= 0) break
                        fos.write(buffer, 0, read)
                        bytesWritten += read
                        if (bytesWritten - lastUiUpdateBytes >= 512 * 1024L || bytesWritten == totalBytes) {
                            lastUiUpdateBytes = bytesWritten
                            val rawFrac = if (totalBytes > 0L) {
                                (bytesWritten.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                            } else 0f
                            val overallProgress = rawFrac * 0.82f
                            _state.value = _state.value.copy(
                                status = KokoroModelStatus.Downloading,
                                progress = overallProgress,
                                statusDetail = "Mengunduh ${formatBytes(bytesWritten)} / ${formatBytes(totalBytes)}",
                                errorMessage = null
                            )
                        }
                    }
                    fos.flush()
                }
            }

            if (!tempArchiveFile.exists() || tempArchiveFile.length() < 10_000_000L) {
                throw IllegalStateException("Arsip Kokoro-82M tidak lengkap (${tempArchiveFile.length()} bytes).")
            }
        }
    }

    private suspend fun extractTarBz2Archive() {
        _state.value = _state.value.copy(
            status = KokoroModelStatus.Extracting,
            progress = 0.85f,
            statusDetail = "Mengekstrak Kokoro-82M...",
            errorMessage = null
        )

        withContext(Dispatchers.IO) {
            if (modelDir.exists()) {
                modelDir.deleteRecursively()
            }
            modelDir.mkdirs()

            val targetCanonical = modelDir.canonicalPath
            val prefix = "$KOKORO_MODEL_DIR_NAME/"
            var extractedEntries = 0

            BufferedInputStream(FileInputStream(tempArchiveFile), 64 * 1024).use { rawIn ->
                BZip2CompressorInputStream(rawIn, true).use { bzIn ->
                    TarArchiveInputStream(bzIn).use { tarIn ->
                        var entry = tarIn.nextEntry
                        val copyBuf = ByteArray(64 * 1024)
                        while (entry != null) {
                            val relName = entry.name
                                .removePrefix("./")
                                .removePrefix(prefix)
                                .trimStart('/')

                            if (relName.isNotBlank() && !relName.startsWith("..")) {
                                val outFile = File(modelDir, relName)
                                val outCanonical = outFile.canonicalPath
                                if (outCanonical == targetCanonical ||
                                    outCanonical.startsWith(targetCanonical + File.separator)
                                ) {
                                    if (entry.isDirectory) {
                                        outFile.mkdirs()
                                    } else {
                                        outFile.parentFile?.mkdirs()
                                        FileOutputStream(outFile).use { fos ->
                                            var read = tarIn.read(copyBuf)
                                            while (read != -1) {
                                                fos.write(copyBuf, 0, read)
                                                read = tarIn.read(copyBuf)
                                            }
                                            fos.flush()
                                        }
                                        extractedEntries += 1
                                        if (extractedEntries % 40 == 0) {
                                            _state.value = _state.value.copy(
                                                status = KokoroModelStatus.Extracting,
                                                progress = (0.85f + (extractedEntries / 800f)).coerceIn(0.85f, 0.98f),
                                                statusDetail = "Mengekstrak ($extractedEntries file)..."
                                            )
                                        }
                                    }
                                }
                            }
                            entry = tarIn.nextEntry
                        }
                    }
                }
            }
        }
    }

    private fun resolveModelFile(): File? {
        val int8 = File(modelDir, "model.int8.onnx")
        if (int8.exists() && int8.length() >= EXPECTED_MIN_MODEL_BYTES) return int8
        val fp32 = File(modelDir, "model.onnx")
        if (fp32.exists() && fp32.length() >= EXPECTED_MIN_MODEL_BYTES) return fp32
        return null
    }

    private fun hasValidLocalFiles(): Boolean {
        if (!modelDir.exists()) return false
        val modelFile = resolveModelFile() ?: return false
        val voices = File(modelDir, "voices.bin")
        val tokens = File(modelDir, "tokens.txt")
        val espeakDir = File(modelDir, "espeak-ng-data")
        return modelFile.exists() &&
            voices.exists() && voices.length() > 100_000L &&
            tokens.exists() && tokens.length() > 100L &&
            espeakDir.exists() && espeakDir.isDirectory &&
            (espeakDir.listFiles()?.isNotEmpty() == true)
    }

    private fun mapPresetToKokoroVoice(preset: CharacterVoicePreset): Pair<Int, Float> {
        // kokoro-multi-lang-v1_0 Japanese speaker IDs:
        // 37=jf_alpha, 38=jf_gongitsune, 39=jf_nezumi, 40=jf_tebukuro, 41=jm_kumo
        return when (preset) {
            CharacterVoicePreset.FEMALE_1_GENKI -> 39 to 1.08f
            CharacterVoicePreset.FEMALE_2_HEROIN -> 37 to 1.00f
            CharacterVoicePreset.FEMALE_3_ONEESAN -> 38 to 0.93f
            CharacterVoicePreset.FEMALE_4_TSUNDERE -> 40 to 1.05f
            CharacterVoicePreset.MALE_1_SHONEN -> 41 to 1.08f
            CharacterVoicePreset.MALE_2_PASSION -> 41 to 1.12f
            CharacterVoicePreset.MALE_3_COOL -> 41 to 0.93f
            CharacterVoicePreset.MALE_4_GENTLEMAN -> 41 to 0.96f
        }
    }

    private fun floatArrayToPcm16(samples: FloatArray): ByteArray {
        val out = ByteArray(samples.size * 2)
        for (i in samples.indices) {
            val clamped = samples[i].coerceIn(-1f, 1f)
            val s = (clamped * 32767f).toInt().coerceIn(-32767, 32767)
            out[i * 2] = (s and 0xFF).toByte()
            out[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
        }
        return out
    }

    private fun computeDirSize(dir: File): Long {
        if (!dir.exists()) return 0L
        var total = 0L
        dir.walkTopDown().forEach { file ->
            if (file.isFile) total += file.length()
        }
        return total
    }

    private fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
        val mb = bytes.toDouble() / (1024.0 * 1024.0)
        val rounded = round(mb * 10.0) / 10.0
        return "$rounded MB"
    }

}
