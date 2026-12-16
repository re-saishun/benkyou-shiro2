package ua.syt0r.kanji.core.tts

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.ExperimentalResourceApi
import ua.syt0r.kanji.Res
import ua.syt0r.kanji.core.japanese.KanaReading
import java.io.BufferedInputStream
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.SourceDataLine
import kotlin.math.roundToLong

class JvmKanaTtsManager(
    private val voiceData: KanaVoiceData
) : KanaTtsManager {

    private data class LoadedAudio(
        val format: AudioFormat,
        val pcmData: ByteArray
    )

    private val loadMutex = Mutex()
    private val playMutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var cachedAudio: LoadedAudio? = null

    @Volatile
    private var activePlaybackJob: Job? = null

    override suspend fun speak(reading: KanaReading) {
        val audio = ensureAudioLoaded()
        if (audio != null) {
            val clip = voiceData.clips.firstOrNull { it.romaji == reading.nihonShiki }
            if (clip != null) {
                playClip(audio, clip)
                return
            }
        }
        speakWithOsTtsFallback(reading)
    }

    @OptIn(ExperimentalResourceApi::class)
    private suspend fun ensureAudioLoaded(): LoadedAudio? {
        cachedAudio?.let { return it }
        return loadMutex.withLock {
            cachedAudio?.let { return@withLock it }
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    val rawBytes = Res.readBytes(voiceData.assetPath)
                    AudioSystem.getAudioInputStream(BufferedInputStream(rawBytes.inputStream())).use { ais ->
                        val baseFormat = ais.format
                        val targetFormat = if (baseFormat.encoding == AudioFormat.Encoding.PCM_SIGNED &&
                            baseFormat.sampleSizeInBits == 16
                        ) {
                            baseFormat
                        } else {
                            AudioFormat(
                                AudioFormat.Encoding.PCM_SIGNED,
                                baseFormat.sampleRate,
                                16,
                                baseFormat.channels,
                                baseFormat.channels * 2,
                                baseFormat.sampleRate,
                                false
                            )
                        }
                        val pcmStream = if (targetFormat == baseFormat) {
                            ais
                        } else {
                            AudioSystem.getAudioInputStream(targetFormat, ais)
                        }
                        pcmStream.use { stream ->
                            LoadedAudio(
                                format = targetFormat,
                                pcmData = stream.readAllBytes()
                            )
                        }
                    }
                }.getOrNull()
            }
            cachedAudio = loaded
            loaded
        }
    }

    private fun playClip(audio: LoadedAudio, clip: KanaCharacterVoiceClipData) {
        val prev = activePlaybackJob
        prev?.cancel()

        activePlaybackJob = scope.launch {
            playMutex.withLock {
                val frameSize = audio.format.frameSize.coerceAtLeast(2)
                val frameRate = audio.format.frameRate.toDouble().coerceAtLeast(8000.0)

                val startFrame = (clip.clipStartSec * frameRate).roundToLong().coerceAtLeast(0L)
                val endFrame = clip.clipEndSec
                    ?.let { (it * frameRate).roundToLong() }
                    ?: (audio.pcmData.size.toLong() / frameSize)

                val startByte = (startFrame * frameSize).toInt().coerceIn(0, audio.pcmData.size)
                val endByte = (endFrame * frameSize).toInt().coerceIn(startByte, audio.pcmData.size)
                val length = endByte - startByte
                if (length <= 0) return@withLock

                val info = DataLine.Info(SourceDataLine::class.java, audio.format)
                val line = (AudioSystem.getLine(info) as SourceDataLine)
                line.open(audio.format)
                line.start()
                try {
                    val chunkSize = 4096
                    var offset = startByte
                    while (offset < endByte) {
                        val toWrite = minOf(chunkSize, endByte - offset)
                        line.write(audio.pcmData, offset, toWrite)
                        offset += toWrite
                    }
                    line.drain()
                } finally {
                    runCatching { line.stop() }
                    runCatching { line.close() }
                }
            }
        }
    }

    private suspend fun speakWithOsTtsFallback(reading: KanaReading) = withContext(Dispatchers.IO) {
        val os = System.getProperty("os.name").lowercase()
        when {
            os.contains("win") -> {
                val escapedText = reading.nihonShiki.replace("'", "''")
                val script = "Add-Type -AssemblyName System.Speech; " +
                    "\$voice = New-Object System.Speech.Synthesis.SpeechSynthesizer; " +
                    "\$voice.Speak('$escapedText')"
                check(
                    ProcessBuilder("powershell.exe", "-NoProfile", "-Command", script)
                        .start().waitFor() == 0
                ) { "Windows text-to-speech could not speak this kana." }
            }
            os.contains("mac") -> {
                check(
                    ProcessBuilder("say", reading.nihonShiki).start().waitFor() == 0
                ) { "macOS text-to-speech could not speak this kana." }
            }
            else -> {
                val tts = listOf("espeak-ng", "espeak").firstOrNull { commandExists(it) }
                    ?: error("Install espeak-ng to enable kana audio fallback on Linux.")
                check(ProcessBuilder(tts, reading.nihonShiki).start().waitFor() == 0) {
                    "The installed desktop text-to-speech engine failed."
                }
            }
        }
    }

    private fun commandExists(command: String): Boolean =
        runCatching { ProcessBuilder("sh", "-c", "command -v $command").start().waitFor() == 0 }
            .getOrDefault(false)

}
