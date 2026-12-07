package ua.syt0r.kanji.speak

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.audiofx.LoudnessEnhancer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Base64
import android.util.Log
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.encodeURLParameter
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import ua.syt0r.kanji.core.speak.CharacterVoicePreset
import ua.syt0r.kanji.core.speak.SpeakCallConnectionState
import ua.syt0r.kanji.core.speak.SpeakCharacter
import ua.syt0r.kanji.core.speak.SpeakTranscriptMessage
import ua.syt0r.kanji.core.speak.SpeakVoiceCallStatus
import ua.syt0r.kanji.core.supabase.SupabaseAuthState
import ua.syt0r.kanji.core.supabase.SupabaseService
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.sin

private const val TAG = "HybridGroqVoiceRunner"
private const val GROQ_CHAT_COMPLETIONS_URL = "https://api.groq.com/openai/v1/chat/completions"
private const val GEMINI_TTS_ENDPOINT =
    "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash-preview-tts:generateContent"
private const val MAX_HISTORY_MESSAGES = 10
private const val GEMINI_TTS_SAMPLE_RATE = 24_000

private data class ChatHistoryEntry(
    val role: String,
    val content: String
)

private data class ParsedAnimeReply(
    val voiceId: String,
    val displayText: String,
    val ttsJapanese: String,
    val ttsKana: String,
    val ttsStylePrompt: String
)

class HybridGroqVoiceRunner(
    private val context: Context,
    private val httpClient: HttpClient,
    private val supabaseService: SupabaseService,
    private val kokoroEngine: AndroidKokoroTtsEngine,
    private val parentScope: CoroutineScope,
    private val statusFlow: MutableStateFlow<SpeakVoiceCallStatus>,
    private val onFactLearned: (category: String, value: String) -> Unit
) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val json = Json { ignoreUnknownKeys = true }

    private val history = mutableListOf<ChatHistoryEntry>()
    private val transcriptList = mutableListOf<SpeakTranscriptMessage>()
    private val heldUserSegments = mutableListOf<String>()
    private val turnGeneration = AtomicLong(0L)

    private var runnerJob: Job? = null
    private var lipSyncJob: Job? = null
    private var restartListeningJob: Job? = null
    private var activeGroqJob: Job? = null
    private var pcmPlaybackJob: Job? = null
    private var holdFinalizeJob: Job? = null
    private var memoryJob: Job? = null

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var activeAudioTrack: AudioTrack? = null
    private var activeLoudnessEnhancer: LoudnessEnhancer? = null
    private val pendingSynthDeferreds = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()

    @Volatile
    private var pendingHoldResultDeferred: CompletableDeferred<String?>? = null

    @Volatile
    private var lastPartialSpeech: String = ""

    @Volatile
    private var isStopped = false

    @Volatile
    private var isMuted = false

    @Volatile
    private var isAiSpeaking = false

    @Volatile
    private var isThinking = false

    @Volatile
    private var isListenHold = false

    @Volatile
    private var activeApiKey = ""

    @Volatile
    private var activeModelId = "qwen/qwen3.8-27b"

    @Volatile
    private var activeSystemInstruction = ""

    @Volatile
    private var activePreset: CharacterVoicePreset = CharacterVoicePreset.FEMALE_1_GENKI

    @Volatile
    private var activeGeminiApiKey = ""

    @Volatile
    private var activeMemoryEnabled = true

    @Volatile
    private var activeFactsSummary = ""

    @Volatile
    private var serverTtsSupported: Boolean? = null

    fun start(
        groqApiKey: String,
        modelId: String,
        character: SpeakCharacter,
        voicePreset: CharacterVoicePreset,
        tutorContextPrompt: String,
        memoryEnabled: Boolean,
        existingFactsSummary: String,
        geminiApiKey: String
    ) {
        stop()

        val trimmedKey = groqApiKey.trim()
        if (trimmedKey.isBlank()) {
            statusFlow.value = SpeakVoiceCallStatus(
                connectionState = SpeakCallConnectionState.Error,
                errorMessage = "Masukkan Groq API Key (gsk_...) di Speak Settings -> API untuk menggunakan Mode Hybrid Cepat."
            )
            return
        }

        isStopped = false
        isMuted = false
        isAiSpeaking = false
        isThinking = false
        isListenHold = false
        lastPartialSpeech = ""
        pendingHoldResultDeferred = null
        activeApiKey = trimmedKey
        activeModelId = modelId.ifBlank { "qwen/qwen3.8-27b" }
        activePreset = voicePreset
        activeMemoryEnabled = memoryEnabled
        activeFactsSummary = existingFactsSummary
        activeGeminiApiKey = geminiApiKey.trim()
        serverTtsSupported = null
        history.clear()
        transcriptList.clear()
        heldUserSegments.clear()
        turnGeneration.incrementAndGet()

        activeSystemInstruction = buildHybridAnimePrompt(
            preset = voicePreset,
            tutorContextPrompt = tutorContextPrompt,
            factsSummary = existingFactsSummary
        )

        statusFlow.value = SpeakVoiceCallStatus(
            connectionState = SpeakCallConnectionState.Connecting,
            isMuted = false,
            statusLabel = "Menyiapkan suara...",
            transcripts = emptyList()
        )

        runnerJob = parentScope.launch {
            try {
                val recognitionAvailable = withContext(Dispatchers.Main) {
                    SpeechRecognizer.isRecognitionAvailable(context)
                }
                if (!recognitionAvailable) {
                    throw IllegalStateException("Layanan Speech Recognition Android tidak tersedia di perangkat ini.")
                }

                // Ensure Kokoro-82M neural voice model is downloaded (long-timeout archive download), with fallback TTS ready
                if (!kokoroEngine.isModelReady()) {
                    val statusObserverJob = launch {
                        kokoroEngine.state.collect { kState ->
                            if (!isStopped) {
                                statusFlow.value = statusFlow.value.copy(
                                    statusLabel = kState.statusDetail
                                )
                            }
                        }
                    }
                    runCatching { kokoroEngine.ensureDownloaded() }
                    statusObserverJob.cancel()
                }

                if (isStopped) return@launch

                // Also initialize Android fallback TTS quietly just in case Kokoro or Gemini TTS is unavailable
                runCatching { initTextToSpeech(voicePreset) }
                if (isStopped) return@launch

                statusFlow.value = SpeakVoiceCallStatus(
                    connectionState = SpeakCallConnectionState.Live,
                    isMuted = false,
                    statusLabel = "Groq Berpikir...",
                    transcripts = emptyList()
                )

                activeGroqJob = launch {
                    requestGroqAndSpeak(
                        userText = "こんにちは！軽く挨拶して、会話を始めましょう。",
                        recordUserTranscript = false
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Hybrid Groq start error", e)
                if (!isStopped) {
                    statusFlow.value = SpeakVoiceCallStatus(
                        connectionState = SpeakCallConnectionState.Error,
                        errorMessage = e.message ?: "Gagal memulai Mode Hybrid Groq.",
                        transcripts = transcriptList.toList()
                    )
                }
            }
        }
    }

    fun toggleMute() {
        if (isStopped) return
        val nextMuted = !isMuted
        isMuted = nextMuted
        if (nextMuted) {
            // Stop listening to user/ambient noise, NEVER stop active Groq thinking or AI voice playback!
            if (!isListenHold) {
                cancelRecognitionOnMain()
            }
            val label = when {
                isThinking -> "Groq Berpikir (Mute)..."
                isAiSpeaking -> "Berbicara (Mic Mute)"
                else -> "Mic Mute • AI Aktif"
            }
            statusFlow.value = statusFlow.value.copy(
                isMuted = true,
                statusLabel = label
            )
        } else {
            val label = when {
                isListenHold -> "Mendengarkan penuh..."
                isThinking -> "Groq Berpikir..."
                isAiSpeaking -> "Berbicara..."
                else -> "Mendengarkan..."
            }
            statusFlow.value = statusFlow.value.copy(
                isMuted = false,
                statusLabel = label
            )
            if (!isAiSpeaking && !isThinking && !isListenHold) {
                scheduleStartListening(delayMs = 150L)
            }
        }
    }

    fun setListenHold(hold: Boolean) {
        if (isStopped) return
        val previous = isListenHold
        isListenHold = hold
        if (hold) {
            holdFinalizeJob?.cancel()
            holdFinalizeJob = null
            heldUserSegments.clear()
            lastPartialSpeech = ""
            pendingHoldResultDeferred = CompletableDeferred()

            // Natural barge-in: smoothly fade out AI speech if speaking or cancel thinking so user gets full floor
            turnGeneration.incrementAndGet()
            if (isThinking) {
                activeGroqJob?.cancel()
                activeGroqJob = null
                isThinking = false
            }
            if (isAiSpeaking) {
                gracefulInterruptPlayback(resumeAutoListen = false)
            }

            statusFlow.value = statusFlow.value.copy(
                isSpeaking = false,
                audioVolume = 0f,
                detectedEmotion = "encouraging",
                statusLabel = "Mendengarkan penuh..."
            )
            // Listen even if muted while held
            scheduleStartListening(delayMs = 80L)
        } else if (previous) {
            // Release: stopListening triggers final onResults without discarding trailing audio
            val resultDeferred = pendingHoldResultDeferred
            mainHandler.post {
                runCatching { speechRecognizer?.stopListening() }
            }
            holdFinalizeJob?.cancel()
            holdFinalizeJob = parentScope.launch {
                val finalChunk = withTimeoutOrNull(700L) {
                    resultDeferred?.await()
                }
                pendingHoldResultDeferred = null
                val trailingPartial = lastPartialSpeech.trim()
                lastPartialSpeech = ""

                val parts = heldUserSegments.toMutableList()
                val chosenFinal = finalChunk?.trim().takeIf { !it.isNullOrBlank() } ?: trailingPartial
                if (chosenFinal.isNotBlank() && parts.lastOrNull() != chosenFinal) {
                    parts.add(chosenFinal)
                }
                heldUserSegments.clear()

                val combined = parts.joinToString(" ").trim()
                cancelRecognitionOnMain()

                if (combined.isNotBlank() && !isStopped) {
                    activeGroqJob?.cancel()
                    activeGroqJob = launch {
                        requestGroqAndSpeak(
                            userText = combined,
                            recordUserTranscript = true,
                            extractMemoryForText = combined
                        )
                    }
                } else if (!isStopped) {
                    statusFlow.value = statusFlow.value.copy(
                        detectedEmotion = "neutral",
                        statusLabel = defaultIdleLabel()
                    )
                    if (!isMuted && !isThinking && !isAiSpeaking) {
                        scheduleStartListening(delayMs = 150L)
                    }
                }
            }
        }
    }

    fun interruptPlayback() {
        turnGeneration.incrementAndGet()
        gracefulInterruptPlayback(resumeAutoListen = true)
    }

    private fun gracefulInterruptPlayback(resumeAutoListen: Boolean) {
        kokoroEngine.abortSynthesis()
        lipSyncJob?.cancel()
        lipSyncJob = null
        val jobToCancel = pcmPlaybackJob
        pcmPlaybackJob = null
        jobToCancel?.cancel()

        val trackToFade = activeAudioTrack
        val enhancerToRelease = activeLoudnessEnhancer
        activeAudioTrack = null
        activeLoudnessEnhancer = null
        isAiSpeaking = false

        mainHandler.post {
            runCatching { tts?.stop() }
        }

        // Smooth fade-out so stopping feels like someone pausing naturally instead of a harsh click
        if (trackToFade != null) {
            parentScope.launch(Dispatchers.IO) {
                fadeOutAndReleaseTrack(trackToFade, enhancerToRelease)
            }
        } else {
            runCatching { enhancerToRelease?.release() }
        }

        statusFlow.value = statusFlow.value.copy(
            audioVolume = 0f,
            isSpeaking = false,
            detectedEmotion = if (isListenHold) "encouraging" else "surprised",
            statusLabel = when {
                isListenHold -> "Mendengarkan penuh..."
                isMuted -> "Mic Mute • AI Aktif"
                else -> "Mendengarkan..."
            }
        )
        if (resumeAutoListen && !isStopped && !isMuted && !isThinking && !isListenHold) {
            scheduleStartListening(delayMs = 200L)
        }
    }

    private suspend fun fadeOutAndReleaseTrack(track: AudioTrack, enhancer: LoudnessEnhancer?) {
        runCatching {
            if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                val maxVol = AudioTrack.getMaxVolume()
                val steps = floatArrayOf(0.62f, 0.28f, 0.06f, 0f)
                for (level in steps) {
                    runCatching { track.setVolume(maxVol * level) }
                    delay(32L)
                }
                track.pause()
                track.flush()
                track.stop()
            }
            track.release()
        }
        runCatching { enhancer?.release() }
    }

    fun stop() {
        isStopped = true
        isListenHold = false
        isThinking = false
        isAiSpeaking = false
        turnGeneration.incrementAndGet()
        kokoroEngine.abortSynthesis()

        holdFinalizeJob?.cancel()
        holdFinalizeJob = null
        restartListeningJob?.cancel()
        restartListeningJob = null
        activeGroqJob?.cancel()
        activeGroqJob = null
        pcmPlaybackJob?.cancel()
        pcmPlaybackJob = null
        lipSyncJob?.cancel()
        lipSyncJob = null
        memoryJob?.cancel()
        memoryJob = null
        runnerJob?.cancel()
        runnerJob = null

        pendingHoldResultDeferred?.complete(null)
        pendingHoldResultDeferred = null
        pendingSynthDeferreds.values.forEach { it.complete(false) }
        pendingSynthDeferreds.clear()
        releaseAudioTrackImmediate()
        val recToDestroy = speechRecognizer
        speechRecognizer = null
        val ttsToShutdown = tts
        tts = null

        mainHandler.post {
            runCatching {
                recToDestroy?.cancel()
                recToDestroy?.destroy()
            }
            runCatching {
                ttsToShutdown?.stop()
                ttsToShutdown?.shutdown()
            }
        }
    }

    private suspend fun initTextToSpeech(preset: CharacterVoicePreset) {
        val ready = CompletableDeferred<Unit>()
        mainHandler.post {
            if (isStopped) {
                ready.complete(Unit)
                return@post
            }
            lateinit var instance: TextToSpeech
            instance = TextToSpeech(context.applicationContext) { status ->
                if (status != TextToSpeech.SUCCESS) {
                    ready.completeExceptionally(IllegalStateException("TextToSpeech gagal diinisialisasi di perangkat ini."))
                    return@TextToSpeech
                }
                val langRes = instance.setLanguage(Locale.JAPAN)
                if (langRes == TextToSpeech.LANG_MISSING_DATA || langRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                    instance.setLanguage(Locale.JAPANESE)
                }
                instance.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                instance.setPitch(preset.ttsPitch)
                instance.setSpeechRate(preset.ttsRate)
                instance.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        if (isStopped) return
                        if (utteranceId != null && pendingSynthDeferreds.containsKey(utteranceId)) return
                        isAiSpeaking = true
                        statusFlow.value = statusFlow.value.copy(
                            isSpeaking = true,
                            statusLabel = if (isMuted) "Berbicara (Mic Mute)" else "Berbicara..."
                        )
                        startLipSyncPulse()
                    }

                    override fun onDone(utteranceId: String?) {
                        if (utteranceId != null && pendingSynthDeferreds.remove(utteranceId)?.complete(true) == true) {
                            return
                        }
                        if (utteranceId == FINAL_SEGMENT_UTTERANCE_ID) {
                            onTtsFinished()
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        if (utteranceId != null && pendingSynthDeferreds.remove(utteranceId)?.complete(false) == true) {
                            return
                        }
                        onTtsFinished()
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        if (utteranceId != null && pendingSynthDeferreds.remove(utteranceId)?.complete(false) == true) {
                            return
                        }
                        onTtsFinished()
                    }

                    override fun onStop(utteranceId: String?, interrupted: Boolean) {
                        if (utteranceId != null && pendingSynthDeferreds.remove(utteranceId)?.complete(false) == true) {
                            return
                        }
                        onTtsFinished()
                    }
                })
                tts = instance
                ready.complete(Unit)
            }
        }

        withTimeout(12_000L) {
            ready.await()
        }
    }

    private fun onTtsFinished() {
        lipSyncJob?.cancel()
        lipSyncJob = null
        isAiSpeaking = false
        if (isStopped) return
        statusFlow.value = statusFlow.value.copy(
            audioVolume = 0f,
            isSpeaking = false,
            detectedEmotion = if (isListenHold) "encouraging" else "neutral",
            statusLabel = defaultIdleLabel()
        )
        if (!isMuted && !isThinking && !isListenHold) {
            scheduleStartListening(delayMs = 220L)
        }
    }

    private fun defaultIdleLabel(): String = when {
        isListenHold -> "Mendengarkan penuh..."
        isMuted -> "Mic Mute • AI Aktif"
        else -> "Mendengarkan..."
    }

    private fun startLipSyncPulse() {
        if (lipSyncJob?.isActive == true) return
        lipSyncJob = parentScope.launch {
            var phase = 0.0
            while (isActive && !isStopped && isAiSpeaking) {
                phase += 0.35
                val envelope = (0.34f + 0.32f * sin(phase).toFloat() + 0.14f * sin(phase * 2.3).toFloat())
                    .coerceIn(0.12f, 0.85f)
                statusFlow.value = statusFlow.value.copy(
                    audioVolume = envelope,
                    isSpeaking = true
                )
                delay(50L)
            }
            statusFlow.value = statusFlow.value.copy(
                audioVolume = 0f,
                isSpeaking = false
            )
        }
    }

    private suspend fun requestGroqAndSpeak(
        userText: String,
        recordUserTranscript: Boolean,
        extractMemoryForText: String? = if (recordUserTranscript) userText else null
    ) {
        if (isStopped) return
        val turnToken = turnGeneration.incrementAndGet()
        val cleanedInput = userText.trim()
        if (cleanedInput.isBlank()) {
            if (!isMuted && !isListenHold) scheduleStartListening(delayMs = 200L)
            return
        }

        if (recordUserTranscript) {
            appendTranscript(isUser = true, text = cleanedInput, secondaryText = null)
        }

        if (activeMemoryEnabled && !extractMemoryForText.isNullOrBlank()) {
            launchBackgroundMemoryExtraction(extractMemoryForText)
        }

        isThinking = true
        if (!isListenHold) {
            cancelRecognitionOnMain()
        }
        statusFlow.value = statusFlow.value.copy(
            isSpeaking = false,
            audioVolume = 0f,
            detectedEmotion = "thinking",
            statusLabel = if (isMuted) "Groq Berpikir (Mute)..." else "Groq Berpikir..."
        )

        try {
            val userMsg = ChatHistoryEntry(role = "user", content = cleanedInput)
            val recentWindow = (history + userMsg).takeLast(MAX_HISTORY_MESSAGES)

            val requestJson = buildJsonObject {
                put("model", activeModelId)
                put("stream", false)
                put("max_tokens", 480)
                put("temperature", 0.75)
                putJsonArray("messages") {
                    add(buildJsonObject {
                        put("role", "system")
                        put("content", activeSystemInstruction)
                    })
                    recentWindow.forEach { msg ->
                        add(buildJsonObject {
                            put("role", msg.role)
                            put("content", msg.content)
                        })
                    }
                }
            }.toString()

            val response = withContext(Dispatchers.IO) {
                httpClient.post(GROQ_CHAT_COMPLETIONS_URL) {
                    header(HttpHeaders.Authorization, "Bearer $activeApiKey")
                    contentType(ContentType.Application.Json)
                    setBody(requestJson)
                }
            }

            if (isStopped || turnGeneration.get() != turnToken || isListenHold) {
                isThinking = false
                return
            }

            val rawBody = response.bodyAsText()
            if (!response.status.isSuccess()) {
                val errMsg = runCatching {
                    val obj = json.decodeFromString<JsonObject>(rawBody)
                    obj["error"]?.jsonObject?.get("message")?.jsonPrimitiveContent()
                }.getOrNull()
                throw IllegalStateException(
                    errMsg ?: "Groq API error (HTTP ${response.status.value})"
                )
            }

            val root = json.decodeFromString<JsonObject>(rawBody)
            val rawReply = root["choices"]
                ?.jsonArray
                ?.firstOrNull()
                ?.jsonObject
                ?.get("message")
                ?.jsonObject
                ?.get("content")
                ?.jsonPrimitiveContent()
                ?: throw IllegalStateException("Respons Groq kosong.")

            val parsed = parseAnimeJsonReply(rawReply, activePreset)
            if (parsed.ttsJapanese.isBlank() && parsed.displayText.isBlank()) {
                isThinking = false
                if (!isMuted && !isStopped && !isListenHold) scheduleStartListening(delayMs = 200L)
                return
            }

            val cleanJpDisplay = stripVocalTags(parsed.ttsJapanese).ifBlank { parsed.displayText }

            history.add(userMsg)
            history.add(ChatHistoryEntry(role = "assistant", content = cleanJpDisplay))
            if (history.size > MAX_HISTORY_MESSAGES) {
                val excess = history.size - MAX_HISTORY_MESSAGES
                repeat(excess) { history.removeAt(0) }
            }

            appendTranscript(
                isUser = false,
                text = cleanJpDisplay,
                secondaryText = parsed.displayText.takeIf { it.isNotBlank() && it != cleanJpDisplay }
            )
            isThinking = false

            if (isStopped || turnGeneration.get() != turnToken || isListenHold) return

            val inferredEmotion = inferEmotionFromReply(parsed.ttsJapanese + " " + parsed.displayText)
            statusFlow.value = statusFlow.value.copy(
                detectedEmotion = inferredEmotion,
                statusLabel = if (isMuted) "Berbicara (Mic Mute)" else "Berbicara..."
            )

            speakAnimeReply(parsed, turnToken)
        } catch (e: CancellationException) {
            isThinking = false
            throw e
        } catch (e: Exception) {
            isThinking = false
            Log.e(TAG, "Groq request failed", e)
            if (!isStopped) {
                statusFlow.value = statusFlow.value.copy(
                    connectionState = SpeakCallConnectionState.Error,
                    errorMessage = e.message ?: "Gagal menghubungi Groq API.",
                    detectedEmotion = "neutral",
                    statusLabel = null
                )
            }
        }
    }

    private suspend fun speakAnimeReply(reply: ParsedAnimeReply, turnToken: Long) {
        if (isStopped || turnGeneration.get() != turnToken || isListenHold) return

        // 1. Primary Neural TTS: Sherpa-ONNX + Kokoro-82M (natural anime Japanese speech)
        if (kokoroEngine.isModelReady()) {
            val kokoroInput = prepareTextForKokoro(reply)
            if (kokoroInput.isNotBlank()) {
                val ok = speakWithKokoroStreaming(kokoroInput, turnToken)
                if (ok || isStopped || turnGeneration.get() != turnToken || isListenHold) {
                    return
                }
            }
        }

        // 2. Fallback: Gemini expressive TTS (if configured)
        val pcmBytes = fetchGeminiTtsPcmIfAvailable(reply)
        if (isStopped || turnGeneration.get() != turnToken || isListenHold) return

        if (pcmBytes != null && pcmBytes.isNotEmpty()) {
            playPcmBytesComplete(
                pcmBytes = pcmBytes,
                sampleRate = GEMINI_TTS_SAMPLE_RATE,
                channelCount = 1,
                turnToken = turnToken
            )
            return
        }

        // 3. Final fallback: Boosted Android TTS
        speakWithAndroidTts(reply.ttsJapanese, turnToken)
    }

    private fun prepareTextForKokoro(reply: ParsedAnimeReply): String {
        val candidate = reply.ttsKana.ifBlank { reply.ttsJapanese }
        return stripVocalTags(candidate)
            .replace("...", "、")
            .replace("…", "、")
            .trim()
    }

    private suspend fun speakWithKokoroStreaming(text: String, turnToken: Long): Boolean {
        val chunkChannel = Channel<KokoroAudioChunk>(capacity = Channel.UNLIMITED)
        var synthSucceeded = false

        pcmPlaybackJob?.cancel()
        val playbackJob = parentScope.launch(Dispatchers.IO) {
            var track: AudioTrack? = null
            var enhancer: LoudnessEnhancer? = null
            var activeRate = 24_000
            var totalFramesWritten = 0L
            var smoothVol = 0f
            var hasStartedPlayback = false

            try {
                for (chunk in chunkChannel) {
                    if (!isActive || isStopped || turnGeneration.get() != turnToken) break
                    if (chunk.pcmBytes.isEmpty()) continue

                    if (!hasStartedPlayback) {
                        hasStartedPlayback = true
                        isAiSpeaking = true
                        statusFlow.value = statusFlow.value.copy(
                            isSpeaking = true,
                            statusLabel = if (isMuted) "Berbicara (Mic Mute)" else "Berbicara..."
                        )
                    }

                    if (track == null || activeRate != chunk.sampleRate) {
                        track?.let {
                            waitForAudioTrackDrain(it, totalFramesWritten, activeRate, turnToken)
                            runCatching {
                                if (it.playState == AudioTrack.PLAYSTATE_PLAYING) {
                                    it.pause()
                                    it.flush()
                                    it.stop()
                                }
                                it.release()
                            }
                        }
                        runCatching { enhancer?.release() }
                        activeRate = chunk.sampleRate
                        totalFramesWritten = 0L
                        val (newTrack, newEnhancer) = createAndStartMediaAudioTrack(
                            sampleRate = activeRate,
                            channelCount = 1
                        )
                        track = newTrack
                        enhancer = newEnhancer
                        activeAudioTrack = newTrack
                        activeLoudnessEnhancer = newEnhancer
                    }

                    val activeTrack = track!!
                    var offset = 0
                    val sliceBytes = 2048
                    while (isActive && !isStopped && turnGeneration.get() == turnToken && offset < chunk.pcmBytes.size) {
                        val len = minOf(sliceBytes, chunk.pcmBytes.size - offset)
                        val boosted = boostPcm16(chunk.pcmBytes, offset, len, gain = 2.6f)
                        if (boosted.isNotEmpty()) {
                            val written = activeTrack.write(boosted, 0, boosted.size)
                            if (written > 0) {
                                totalFramesWritten += written / 2L
                            }
                        }
                        smoothVol = computeAndPublishRms(chunk.pcmBytes, offset, len, smoothVol)
                        offset += len
                    }
                }

                // Wait until hardware playback reaches all written frames so end of sentence is NEVER clipped
                val finalTrack = track
                if (finalTrack != null && !isStopped && turnGeneration.get() == turnToken) {
                    waitForAudioTrackDrain(finalTrack, totalFramesWritten, activeRate, turnToken)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Log.e(TAG, "Kokoro audio playback failed", e)
            } finally {
                val myJob = coroutineContext[Job]
                if (activeAudioTrack === track) {
                    releaseAudioTrackImmediate()
                } else {
                    runCatching { enhancer?.release() }
                    runCatching {
                        track?.apply {
                            if (playState == AudioTrack.PLAYSTATE_PLAYING) {
                                pause(); flush(); stop()
                            }
                            release()
                        }
                    }
                }
                if (hasStartedPlayback &&
                    pcmPlaybackJob === myJob &&
                    !isStopped &&
                    turnGeneration.get() == turnToken
                ) {
                    pcmPlaybackJob = null
                    onTtsFinished()
                } else if (pcmPlaybackJob === myJob) {
                    pcmPlaybackJob = null
                }
            }
        }
        pcmPlaybackJob = playbackJob

        val genSuccess = kokoroEngine.synthesizeStreaming(
            text = text,
            preset = activePreset,
            shouldContinue = { !isStopped && turnGeneration.get() == turnToken && !isListenHold }
        ) { chunk ->
            synthSucceeded = true
            chunkChannel.trySend(chunk)
        }
        chunkChannel.close()

        if (!genSuccess && !synthSucceeded) {
            playbackJob.cancelAndJoin()
            if (pcmPlaybackJob === playbackJob) {
                pcmPlaybackJob = null
            }
            return false
        }

        // Wait for playback to complete only if caller is still on same turn; caller handles turn flow
        playbackJob.join()
        return true
    }

    private suspend fun fetchGeminiTtsPcmIfAvailable(reply: ParsedAnimeReply): ByteArray? {
        val ttsPrompt = if (reply.ttsStylePrompt.isNotBlank()) {
            "${reply.ttsStylePrompt}\n\n${reply.ttsJapanese}"
        } else {
            reply.ttsJapanese
        }

        if (activeGeminiApiKey.startsWith("AIza")) {
            val res = runCatching {
                val body = buildJsonObject {
                    putJsonArray("contents") {
                        add(buildJsonObject {
                            put("role", "user")
                            putJsonArray("parts") {
                                add(buildJsonObject { put("text", ttsPrompt) })
                            }
                        })
                    }
                    putJsonObject("generationConfig") {
                        putJsonArray("responseModalities") { add(JsonPrimitive("AUDIO")) }
                        putJsonObject("speechConfig") {
                            putJsonObject("voiceConfig") {
                                putJsonObject("prebuiltVoiceConfig") {
                                    put("voiceName", reply.voiceId)
                                }
                            }
                        }
                    }
                }.toString()

                val response = withContext(Dispatchers.IO) {
                    httpClient.post("$GEMINI_TTS_ENDPOINT?key=${activeGeminiApiKey.encodeURLParameter()}") {
                        contentType(ContentType.Application.Json)
                        setBody(body)
                    }
                }
                if (!response.status.isSuccess()) return@runCatching null
                val root = json.decodeFromString<JsonObject>(response.bodyAsText())
                val audioB64 = root["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("content")?.jsonObject
                    ?.get("parts")?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("inlineData")?.jsonObject
                    ?.get("data")?.jsonPrimitiveContent()
                    ?: return@runCatching null
                Base64.decode(audioB64, Base64.DEFAULT)
            }.getOrNull()
            if (res != null && res.isNotEmpty()) return res
        }

        val config = supabaseService.runtimeConfig.value
        if (serverTtsSupported != false &&
            config.isConfigured &&
            supabaseService.state.value is SupabaseAuthState.SignedIn
        ) {
            val res = runCatching {
                val url = "${config.url}/functions/v1/gemini-live-token"
                val payload = buildJsonObject {
                    put("action", "tts")
                    put("text", reply.ttsJapanese)
                    put("stylePrompt", reply.ttsStylePrompt)
                    put("voiceName", reply.voiceId)
                }.toString()

                var token = supabaseService.getValidAccessToken(forceRefresh = false).getOrNull()
                    ?: return@runCatching null
                var response = withContext(Dispatchers.IO) {
                    httpClient.post(url) {
                        header("apikey", config.anonKey)
                        header(HttpHeaders.Authorization, "Bearer $token")
                        contentType(ContentType.Application.Json)
                        setBody(payload)
                    }
                }
                if (response.status == HttpStatusCode.Unauthorized) {
                    token = supabaseService.getValidAccessToken(forceRefresh = true).getOrNull()
                        ?: return@runCatching null
                    response = withContext(Dispatchers.IO) {
                        httpClient.post(url) {
                            header("apikey", config.anonKey)
                            header(HttpHeaders.Authorization, "Bearer $token")
                            contentType(ContentType.Application.Json)
                            setBody(payload)
                        }
                    }
                }
                if (!response.status.isSuccess()) {
                    serverTtsSupported = false
                    return@runCatching null
                }
                val root = json.decodeFromString<JsonObject>(response.bodyAsText())
                val audioB64 = root["audioBase64"]?.jsonPrimitiveContent()
                if (audioB64.isNullOrBlank()) {
                    serverTtsSupported = false
                    return@runCatching null
                }
                serverTtsSupported = true
                Base64.decode(audioB64, Base64.DEFAULT)
            }.getOrNull()
            if (res != null && res.isNotEmpty()) return res
        }

        return null
    }

    private suspend fun playPcmBytesComplete(
        pcmBytes: ByteArray,
        sampleRate: Int,
        channelCount: Int,
        turnToken: Long
    ) {
        pcmPlaybackJob?.cancel()
        val job = parentScope.launch(Dispatchers.IO) {
            isAiSpeaking = true
            statusFlow.value = statusFlow.value.copy(
                isSpeaking = true,
                statusLabel = if (isMuted) "Berbicara (Mic Mute)" else "Berbicara..."
            )
            var track: AudioTrack? = null
            var enhancer: LoudnessEnhancer? = null

            val bytesPerFrame = 2 * channelCount.coerceAtLeast(1)
            var totalFramesWritten = 0L

            try {
                val (createdTrack, createdEnhancer) = createAndStartMediaAudioTrack(
                    sampleRate = sampleRate,
                    channelCount = channelCount
                )
                track = createdTrack
                enhancer = createdEnhancer
                activeAudioTrack = createdTrack
                activeLoudnessEnhancer = createdEnhancer

                val chunkBytes = 2048
                var offset = 0
                var smoothVol = 0f
                while (isActive && !isStopped && turnGeneration.get() == turnToken && offset < pcmBytes.size) {
                    val len = minOf(chunkBytes, pcmBytes.size - offset)
                    val boostedChunk = boostPcm16(pcmBytes, offset, len, gain = 2.6f)
                    if (boostedChunk.isNotEmpty()) {
                        val written = createdTrack.write(boostedChunk, 0, boostedChunk.size)
                        if (written > 0) {
                            totalFramesWritten += written.toLong() / bytesPerFrame
                        }
                    }
                    smoothVol = computeAndPublishRms(pcmBytes, offset, len, smoothVol)
                    offset += len
                }

                if (!isStopped && turnGeneration.get() == turnToken) {
                    waitForAudioTrackDrain(createdTrack, totalFramesWritten, sampleRate, turnToken)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Log.e(TAG, "PCM audio playback failed", e)
            } finally {
                val myJob = coroutineContext[Job]
                if (track != null && activeAudioTrack === track) {
                    releaseAudioTrackImmediate()
                } else {
                    runCatching { enhancer?.release() }
                    runCatching {
                        track?.apply {
                            if (playState == AudioTrack.PLAYSTATE_PLAYING) {
                                pause(); flush(); stop()
                            }
                            release()
                        }
                    }
                }
                if (pcmPlaybackJob === myJob && !isStopped && turnGeneration.get() == turnToken) {
                    pcmPlaybackJob = null
                    onTtsFinished()
                } else if (pcmPlaybackJob === myJob) {
                    pcmPlaybackJob = null
                }
            }
        }
        pcmPlaybackJob = job
        job.join()
    }

    private suspend fun waitForAudioTrackDrain(
        track: AudioTrack,
        totalFramesWritten: Long,
        sampleRate: Int,
        turnToken: Long
    ) {
        if (totalFramesWritten <= 0L || sampleRate <= 0) return
        val expectedMaxMs = ((totalFramesWritten * 1000L) / sampleRate).coerceAtMost(20_000L) + 1200L
        val deadline = System.currentTimeMillis() + expectedMaxMs
        var lastHead = -1
        var stalledSince = System.currentTimeMillis()

        while (!isStopped && turnGeneration.get() == turnToken && System.currentTimeMillis() < deadline) {
            val head = runCatching { track.playbackHeadPosition.toLong() and 0xFFFFFFFFL }.getOrDefault(totalFramesWritten)
            if (head >= totalFramesWritten) {
                delay(45L)
                break
            }
            val now = System.currentTimeMillis()
            if (head.toInt() != lastHead) {
                lastHead = head.toInt()
                stalledSince = now
            } else if (now - stalledSince > 900L) {
                break
            }
            delay(25L)
        }
    }

    private fun computeAndPublishRms(
        pcmBytes: ByteArray,
        offset: Int,
        len: Int,
        prevSmooth: Float
    ): Float {
        val safeLen = minOf(len, pcmBytes.size - offset).coerceAtLeast(0)
        val sampleCount = safeLen / 2
        if (sampleCount <= 0) return prevSmooth
        var sumSq = 0.0
        for (i in 0 until sampleCount) {
            val lo = pcmBytes[offset + i * 2].toInt() and 0xFF
            val hi = pcmBytes[offset + i * 2 + 1].toInt()
            val s = (hi shl 8) or lo
            sumSq += s.toLong() * s.toLong()
        }
        val rms = kotlin.math.sqrt(sumSq / sampleCount)
        val norm = (rms / 8500.0).coerceIn(0.0, 1.0).toFloat()
        val smoothVol = prevSmooth * 0.35f + norm * 0.65f
        statusFlow.value = statusFlow.value.copy(
            audioVolume = smoothVol,
            isSpeaking = true
        )
        return smoothVol
    }

    private fun boostPcm16(
        src: ByteArray,
        offset: Int,
        length: Int,
        gain: Float
    ): ByteArray {
        val safeLen = minOf(length, src.size - offset).coerceAtLeast(0)
        val sampleCount = safeLen / 2
        if (sampleCount <= 0) return ByteArray(0)
        val out = ByteArray(sampleCount * 2)
        val threshold = 0.72f
        val headroom = 1f - threshold
        for (i in 0 until sampleCount) {
            val lo = src[offset + i * 2].toInt() and 0xFF
            val hi = src[offset + i * 2 + 1].toInt()
            val rawSample = ((hi shl 8) or lo).toShort()
            val norm = (rawSample / 32768f) * gain
            val absNorm = abs(norm)
            val shaped = if (absNorm <= threshold) {
                norm
            } else {
                val excess = absNorm - threshold
                val compressed = threshold + headroom * (excess / (excess + headroom))
                if (norm >= 0f) compressed else -compressed
            }
            val boosted = (shaped * 32767f).toInt().coerceIn(-32767, 32767)
            out[i * 2] = (boosted and 0xFF).toByte()
            out[i * 2 + 1] = ((boosted shr 8) and 0xFF).toByte()
        }
        return out
    }

    private fun createAndStartMediaAudioTrack(
        sampleRate: Int = GEMINI_TTS_SAMPLE_RATE,
        channelCount: Int = 1
    ): Pair<AudioTrack, LoudnessEnhancer?> {
        val channelMask = if (channelCount >= 2) {
            AudioFormat.CHANNEL_OUT_STEREO
        } else {
            AudioFormat.CHANNEL_OUT_MONO
        }
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            channelMask,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4800)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(channelMask)
                    .build()
            )
            .setBufferSizeInBytes(maxOf(minBuf * 4, sampleRate))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        if (track.state != AudioTrack.STATE_INITIALIZED) {
            runCatching { track.release() }
            throw IllegalStateException("AudioTrack failed to initialize (rate=$sampleRate, ch=$channelCount)")
        }

        runCatching { track.setVolume(AudioTrack.getMaxVolume()) }
        val enhancer = runCatching {
            LoudnessEnhancer(track.audioSessionId).apply {
                setTargetGain(800)
                enabled = true
            }
        }.getOrNull()
        track.play()
        return track to enhancer
    }

    private fun releaseAudioTrackImmediate() {
        runCatching { activeLoudnessEnhancer?.release() }
        activeLoudnessEnhancer = null
        runCatching {
            activeAudioTrack?.apply {
                if (playState == AudioTrack.PLAYSTATE_PLAYING) {
                    pause()
                    flush()
                    stop()
                }
                release()
            }
        }
        activeAudioTrack = null
    }

    private suspend fun speakWithAndroidTts(rawJapaneseWithTags: String, turnToken: Long) {
        if (isStopped || turnGeneration.get() != turnToken) return
        val segments = rawJapaneseWithTags
            .split(Regex("<short\\s*pause>", RegexOption.IGNORE_CASE))
            .map { stripVocalTags(it) }
            .filter { it.isNotBlank() }

        if (segments.isEmpty()) {
            onTtsFinished()
            return
        }

        val cleanCombined = segments.joinToString("、")
        val synthesizedWav = synthesizeAndroidTtsWav(cleanCombined)
        if (isStopped || turnGeneration.get() != turnToken) return
        if (synthesizedWav != null) {
            val parsed = parseWavPcm16(synthesizedWav)
            if (parsed != null && parsed.pcmBytes.isNotEmpty()) {
                playPcmBytesComplete(
                    pcmBytes = parsed.pcmBytes,
                    sampleRate = parsed.sampleRate,
                    channelCount = parsed.channelCount,
                    turnToken = turnToken
                )
                return
            }
        }

        speakDirectlyWithAndroidTts(segments)
    }

    private suspend fun synthesizeAndroidTtsWav(text: String): ByteArray? {
        val engine = tts ?: return null
        val synthId = "synth_${UUID.randomUUID()}"
        val tempFile = File(context.cacheDir, "$synthId.wav")
        val deferred = CompletableDeferred<Boolean>()
        pendingSynthDeferreds[synthId] = deferred
        return try {
            val started = withContext(Dispatchers.Main) {
                if (isStopped) {
                    false
                } else {
                    engine.setPitch(activePreset.ttsPitch)
                    engine.setSpeechRate(activePreset.ttsRate)
                    engine.synthesizeToFile(text, Bundle(), tempFile, synthId) == TextToSpeech.SUCCESS
                }
            }
            if (!started) return null
            val ok = withTimeoutOrNull(4_500L) { deferred.await() } == true
            if (!ok || !tempFile.exists() || tempFile.length() <= 44L) return null
            withContext(Dispatchers.IO) { tempFile.readBytes() }
        } catch (_: Exception) {
            null
        } finally {
            pendingSynthDeferreds.remove(synthId)
            runCatching { if (tempFile.exists()) tempFile.delete() }
        }
    }

    private data class ParsedWavPcm(
        val sampleRate: Int,
        val channelCount: Int,
        val pcmBytes: ByteArray
    )

    private fun parseWavPcm16(bytes: ByteArray): ParsedWavPcm? {
        if (bytes.size < 44) return null
        if (bytes[0] != 'R'.code.toByte() || bytes[1] != 'I'.code.toByte() ||
            bytes[2] != 'F'.code.toByte() || bytes[3] != 'F'.code.toByte()
        ) return null

        fun readLeInt(pos: Int): Int {
            return (bytes[pos].toInt() and 0xFF) or
                ((bytes[pos + 1].toInt() and 0xFF) shl 8) or
                ((bytes[pos + 2].toInt() and 0xFF) shl 16) or
                ((bytes[pos + 3].toInt() and 0xFF) shl 24)
        }

        fun readLeShort(pos: Int): Int {
            return (bytes[pos].toInt() and 0xFF) or ((bytes[pos + 1].toInt() and 0xFF) shl 8)
        }

        var sampleRate = 22_050
        var channels = 1
        var bitsPerSample = 16
        var audioFormat = 1
        var pos = 12

        while (pos + 8 <= bytes.size) {
            val chunkId = String(bytes, pos, 4, Charsets.US_ASCII)
            val chunkSize = readLeInt(pos + 4).coerceAtLeast(0)
            val dataStart = pos + 8
            if (chunkId == "fmt " && dataStart + 16 <= bytes.size) {
                audioFormat = readLeShort(dataStart)
                channels = readLeShort(dataStart + 2)
                sampleRate = readLeInt(dataStart + 4)
                bitsPerSample = readLeShort(dataStart + 14)
            } else if (chunkId == "data" && dataStart <= bytes.size) {
                if (audioFormat != 1 || bitsPerSample != 16 || channels !in 1..2 || sampleRate !in 8000..48000) {
                    return null
                }
                val end = minOf(bytes.size, dataStart + chunkSize)
                if (end <= dataStart) return null
                return ParsedWavPcm(
                    sampleRate = sampleRate,
                    channelCount = channels,
                    pcmBytes = bytes.copyOfRange(dataStart, end)
                )
            }
            pos = dataStart + chunkSize + (chunkSize and 1)
        }
        return null
    }

    private fun speakDirectlyWithAndroidTts(segments: List<String>) {
        if (isStopped) return
        mainHandler.post {
            val engine = tts
            if (isStopped) return@post
            if (engine == null) {
                onTtsFinished()
                return@post
            }

            engine.setPitch(activePreset.ttsPitch)
            engine.setSpeechRate(activePreset.ttsRate)

            segments.forEachIndexed { idx, segment ->
                val queueMode = if (idx == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
                val isLast = idx == segments.lastIndex
                val uttId = if (isLast) FINAL_SEGMENT_UTTERANCE_ID else "seg_${UUID.randomUUID()}"
                val ttsParams = Bundle().apply {
                    putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
                }
                val res = engine.speak(segment, queueMode, ttsParams, uttId)
                if (res == TextToSpeech.ERROR) {
                    onTtsFinished()
                    return@post
                }
                if (!isLast) {
                    engine.playSilentUtterance(180L, TextToSpeech.QUEUE_ADD, "pause_${UUID.randomUUID()}")
                }
            }
        }
    }

    private fun launchBackgroundMemoryExtraction(userUtterance: String) {
        memoryJob?.cancel()
        memoryJob = parentScope.launch(Dispatchers.IO) {
            runCatching {
                val prompt = """
                    Extract ONLY new durable personal facts about the user from this Japanese conversation message.
                    Allowed categories: Name, JLPT Level, Hobby, Goal, Preference, Repeated Mistake.
                    Already known facts (do not repeat unless value changed):
                    ${activeFactsSummary.ifBlank { "(none)" }}

                    User message: "$userUtterance"

                    Respond ONLY with a raw JSON array of objects [{"category":"...","value":"..."}], or [] if no clear personal fact is present.
                """.trimIndent()

                val req = buildJsonObject {
                    put("model", activeModelId)
                    put("stream", false)
                    put("max_tokens", 120)
                    put("temperature", 0.2)
                    putJsonArray("messages") {
                        add(buildJsonObject { put("role", "user"); put("content", prompt) })
                    }
                }.toString()

                val res = httpClient.post(GROQ_CHAT_COMPLETIONS_URL) {
                    header(HttpHeaders.Authorization, "Bearer $activeApiKey")
                    contentType(ContentType.Application.Json)
                    setBody(req)
                }
                if (!res.status.isSuccess()) return@runCatching
                val root = json.decodeFromString<JsonObject>(res.bodyAsText())
                val raw = root["choices"]?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("message")?.jsonObject?.get("content")?.jsonPrimitiveContent()
                    ?: return@runCatching

                val cleaned = sanitizeThinkTags(raw)
                    .removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
                val startIdx = cleaned.indexOf('[')
                val endIdx = cleaned.lastIndexOf(']')
                if (startIdx == -1 || endIdx <= startIdx) return@runCatching

                val arr = json.decodeFromString<JsonArray>(cleaned.substring(startIdx, endIdx + 1))
                arr.forEach { elem ->
                    val obj = elem as? JsonObject ?: return@forEach
                    val cat = obj["category"]?.jsonPrimitiveContent()?.trim().orEmpty()
                    val value = obj["value"]?.jsonPrimitiveContent()?.trim().orEmpty()
                    if (cat.isNotBlank() && value.isNotBlank()) {
                        onFactLearned(cat, value)
                    }
                }
            }.onFailure {
                Log.w(TAG, "Background memory extraction skipped: ${it.message}")
            }
        }
    }

    private fun scheduleStartListening(delayMs: Long) {
        restartListeningJob?.cancel()
        restartListeningJob = parentScope.launch {
            delay(delayMs)
            val canListen = !isStopped && !isAiSpeaking && !isThinking && (!isMuted || isListenHold)
            if (!canListen) return@launch
            mainHandler.post {
                startListeningInternal()
            }
        }
    }

    private fun cancelRecognitionOnMain() {
        restartListeningJob?.cancel()
        restartListeningJob = null
        mainHandler.post {
            runCatching { speechRecognizer?.cancel() }
        }
    }

    private fun startListeningInternal() {
        val canListen = !isStopped && !isAiSpeaking && !isThinking && (!isMuted || isListenHold)
        if (!canListen) return

        runCatching {
            if (speechRecognizer == null) {
                speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context.applicationContext).apply {
                    setRecognitionListener(createRecognitionListener())
                }
            } else {
                speechRecognizer?.cancel()
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ja-JP")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ja-JP")
                putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, true)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                if (isListenHold) {
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 30_000L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 30_000L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 60_000L)
                }
            }

            speechRecognizer?.startListening(intent)
            statusFlow.value = statusFlow.value.copy(
                detectedEmotion = if (isListenHold) "encouraging" else "neutral",
                statusLabel = if (isListenHold) "Mendengarkan penuh..." else "Mendengarkan..."
            )
        }.onFailure { err ->
            Log.e(TAG, "SpeechRecognizer start error", err)
            if (!isStopped && (!isMuted || isListenHold) && !isAiSpeaking && !isThinking) {
                scheduleStartListening(delayMs = 500L)
            }
        }
    }

    private fun createRecognitionListener(): RecognitionListener {
        return object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                if (!isStopped && (!isMuted || isListenHold) && !isAiSpeaking && !isThinking) {
                    statusFlow.value = statusFlow.value.copy(
                        statusLabel = if (isListenHold) "Mendengarkan penuh..." else "Mendengarkan..."
                    )
                }
            }

            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit

            override fun onError(error: Int) {
                val pendingFinal = pendingHoldResultDeferred
                if (!isListenHold && pendingFinal != null && !pendingFinal.isCompleted) {
                    pendingFinal.complete(lastPartialSpeech.takeIf { it.isNotBlank() })
                    return
                }
                if (isStopped || (isMuted && !isListenHold) || isAiSpeaking || isThinking) return
                when (error) {
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                        statusFlow.value = statusFlow.value.copy(
                            connectionState = SpeakCallConnectionState.Error,
                            errorMessage = "Izin mikrofon diperlukan untuk Speech Recognition.",
                            statusLabel = null
                        )
                    }
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                    SpeechRecognizer.ERROR_CLIENT -> {
                        scheduleStartListening(delayMs = if (isListenHold) 100L else 300L)
                    }
                    else -> {
                        Log.w(TAG, "SpeechRecognizer recoverable error code: $error")
                        scheduleStartListening(delayMs = if (isListenHold) 150L else 600L)
                    }
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
                if (partial.isNotBlank()) {
                    lastPartialSpeech = partial
                }
            }

            override fun onResults(results: Bundle?) {
                val text = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()

                val pendingFinal = pendingHoldResultDeferred
                if (!isListenHold && pendingFinal != null && !pendingFinal.isCompleted) {
                    pendingFinal.complete(text.ifBlank { lastPartialSpeech })
                    return
                }

                if (isStopped || (isMuted && !isListenHold) || isAiSpeaking || isThinking) return

                if (text.isBlank()) {
                    scheduleStartListening(delayMs = if (isListenHold) 80L else 200L)
                    return
                }

                lastPartialSpeech = ""
                if (isListenHold) {
                    heldUserSegments.add(text)
                    scheduleStartListening(delayMs = 80L)
                } else {
                    activeGroqJob?.cancel()
                    activeGroqJob = parentScope.launch {
                        requestGroqAndSpeak(userText = text, recordUserTranscript = true)
                    }
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        }
    }

    private fun appendTranscript(isUser: Boolean, text: String, secondaryText: String?) {
        val cleaned = text.trim()
        if (cleaned.isBlank()) return
        transcriptList.add(
            SpeakTranscriptMessage(
                id = UUID.randomUUID().toString(),
                isUser = isUser,
                text = cleaned,
                secondaryText = secondaryText
            )
        )
        if (transcriptList.size > 16) {
            transcriptList.removeAt(0)
        }
        statusFlow.value = statusFlow.value.copy(
            transcripts = transcriptList.toList()
        )
    }

    private fun parseAnimeJsonReply(raw: String, preset: CharacterVoicePreset): ParsedAnimeReply {
        val noThink = sanitizeThinkTags(raw)
            .replace(Regex("```json", RegexOption.IGNORE_CASE), "")
            .replace("```", "")
            .trim()

        val firstBrace = noThink.indexOf('{')
        val lastBrace = noThink.lastIndexOf('}')
        if (firstBrace != -1 && lastBrace > firstBrace) {
            val candidate = noThink.substring(firstBrace, lastBrace + 1)
            val parsedObj = runCatching { json.decodeFromString<JsonObject>(candidate) }.getOrNull()
            if (parsedObj != null) {
                val voiceId = parsedObj["voice_id"]?.jsonPrimitiveContent()?.takeIf { it.isNotBlank() }
                    ?: preset.geminiVoiceName
                val displayText = parsedObj["display_text"]?.jsonPrimitiveContent().orEmpty().trim()
                val ttsJapanese = parsedObj["tts_japanese"]?.jsonPrimitiveContent().orEmpty().trim()
                val ttsKana = parsedObj["tts_kana"]?.jsonPrimitiveContent().orEmpty().trim()
                val ttsStylePrompt = parsedObj["tts_style_prompt"]?.jsonPrimitiveContent().orEmpty().trim()
                if (ttsJapanese.isNotBlank() || displayText.isNotBlank()) {
                    val resolvedJp = ttsJapanese.ifBlank { displayText }
                    return ParsedAnimeReply(
                        voiceId = voiceId,
                        displayText = displayText.ifBlank { stripVocalTags(resolvedJp) },
                        ttsJapanese = resolvedJp,
                        ttsKana = ttsKana.ifBlank { stripVocalTags(resolvedJp) },
                        ttsStylePrompt = ttsStylePrompt
                    )
                }
            }
        }

        val fallbackClean = stripVocalTags(noThink)
        return ParsedAnimeReply(
            voiceId = preset.geminiVoiceName,
            displayText = fallbackClean,
            ttsJapanese = fallbackClean,
            ttsKana = fallbackClean,
            ttsStylePrompt = "Act as a professional Japanese anime voice actor (seiyuu) portraying ${preset.archetype}."
        )
    }

    private fun sanitizeThinkTags(raw: String): String {
        return raw
            .replace(Regex("<think>[\\s\\S]*?</think>", RegexOption.IGNORE_CASE), "")
            .replace(Regex("<think>[\\s\\S]*$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("</?think>", RegexOption.IGNORE_CASE), "")
            .trim()
    }

    private fun stripVocalTags(text: String): String {
        return text
            .replace(Regex("\\[(giggle|laugh|sigh|excited|whisper|gasp)\\]", RegexOption.IGNORE_CASE), "")
            .replace(Regex("<short\\s*pause>", RegexOption.IGNORE_CASE), "、")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
    }

    private fun inferEmotionFromReply(text: String): String {
        return when {
            text.contains("[giggle]", ignoreCase = true) ||
                text.contains("[laugh]", ignoreCase = true) ||
                text.contains("[excited]", ignoreCase = true) ||
                text.contains("！") || text.contains("すごい") || text.contains("楽し") -> "happy"
            text.contains("[gasp]", ignoreCase = true) ||
                text.contains("えっ") || text.contains("本当") || text.contains("マジ") -> "surprised"
            text.contains("[sigh]", ignoreCase = true) -> "relaxed"
            text.contains("？") || text.contains("?") -> "encouraging"
            else -> "neutral"
        }
    }

    private fun buildHybridAnimePrompt(
        preset: CharacterVoicePreset,
        tutorContextPrompt: String,
        factsSummary: String
    ): String {
        val levelLine = tutorContextPrompt.lineSequence().firstOrNull { it.contains("JLPT level:") } ?: "Student JLPT level: N4."
        val memorySection = if (factsSummary.isNotBlank()) {
            "\nKNOWN STUDENT MEMORY:\n$factsSummary\n"
        } else ""

        return """
            You are an expressive, realistic Japanese anime character chatting with the user. You act simultaneously as the conversational partner and the voice-acting scriptwriter for the Japanese TTS engine.

            ### 1. ACTIVE CHARACTER & VOICE PRESET (8 MODELS)
            Apply the exact personality, speech style, and vocal direction matching the selected preset ID: ${preset.presetId}

            #### FEMALE CHARACTER MODELS (4)
            1. "FEMALE_1_GENKI" (Gemini Voice: "Leda" - Youthful & Bright)
               - Archetype: Cute, energetic, cheerful anime girl / kouhai.
               - Speech Style: Fast, lively, uses cute fillers ("えっと", "あのね！", "わあ！"), bright intonation, and frequent soft giggles.
            2. "FEMALE_2_HEROIN" (Gemini Voice: "Zephyr" - Warm & Expressive)
               - Archetype: Kind, friendly, caring main heroine / classmate.
               - Speech Style: Warm, natural conversational Japanese, empathetic reactions, gentle laughs, and sincere tone.
            3. "FEMALE_3_ONEESAN" (Gemini Voice: "Aoede" - Breezy & Gentle)
               - Archetype: Calm, mature, affectionate big-sister (onee-san) or gentle shrine maiden.
               - Speech Style: Soft, soothing, slightly slower pacing, uses comforting phrases ("あらあら", "ふふっ", "大丈夫だよ"), and warm sighs.
            4. "FEMALE_4_TSUNDERE" (Gemini Voice: "Kore" - Firm & Sharp)
               - Archetype: Proud, sharp-tongued tsundere or cool student council president (kuudere).
               - Speech Style: Crisp, firm, slightly defensive yet caring underneath, uses phrases ("べ、別に…", "もう！", "仕方ないわね"), and dramatic pauses/sighs.

            #### MALE CHARACTER MODELS (4)
            5. "MALE_1_SHONEN" (Gemini Voice: "Puck" - Upbeat & Lively)
               - Archetype: Energetic, friendly, optimistic shonen protagonist / best friend.
               - Speech Style: Casual, enthusiastic (tameguchi), uses lively particles ("だよな！", "マジか！", "よっしゃ！"), and upbeat laughs.
            6. "MALE_2_PASSION" (Gemini Voice: "Fenrir" - Excitable & Raw)
               - Archetype: Hot-blooded, emotional, fiercely loyal rival or action hero.
               - Speech Style: Intense, dynamic volume shifts, slightly rough/passionate delivery, uses strong expressions ("くそっ", "すごいぞ！", "任せろ！").
            7. "MALE_3_COOL" (Gemini Voice: "Orus" - Firm & Deep)
               - Archetype: Cool, composed, charismatic senpai or quiet genius.
               - Speech Style: Low, relaxed, confident, economical with words, uses subtle chuckles and calm pauses ("まあな", "悪くない", "ふっ").
            8. "MALE_4_GENTLEMAN" (Gemini Voice: "Charon" - Informative & Smooth)
               - Archetype: Polite, wise, refined butler, teacher, or older strategist.
               - Speech Style: Polite keigo or refined conversational Japanese, steady rhythm, warm and trustworthy ("そうですね", "なるほど", "お任せください").

            ### 2. OUTPUT FORMAT (STRICT JSON ONLY)
            Always respond ONLY with a valid raw JSON object containing these exact five keys (no markdown blocks, no extra text, no <think> tags):
            {
              "voice_id": "Exact Gemini voiceName matching the active preset (Leda, Zephyr, Aoede, Kore, Puck, Fenrir, Orus, or Charon)",
              "display_text": "Your conversational reply in natural, casual Indonesian matching the character's personality.",
              "tts_japanese": "Your reply in natural spoken Japanese (1-2 concise sentences suitable for $levelLine) with embedded vocal expression tags.",
              "tts_kana": "Phonetic reading of tts_japanese written ONLY in Hiragana and Katakana (NO Kanji, NO Latin letters, NO bracket tags), with natural commas (、) and periods (。！？) and natural particle pronunciation (e.g. write わ for topic は, え for directional へ) so local Kokoro TTS speaks fluently.",
              "tts_style_prompt": "Voice-acting direction for the TTS engine."
            }

            ### 3. RULES FOR "tts_japanese" & "tts_kana"
            - Translate the meaning and personality into authentic spoken Japanese matching the active character archetype.
            - Convert all English/Indonesian loanwords into Katakana (e.g., サンキュー, コーヒー, アプリ).
            - In "tts_kana", write ONLY Hiragana, Katakana, long vowel mark (ー), and Japanese punctuation (、。！？) — zero Kanji!
            - Do NOT use emojis or markdown inside "tts_japanese" or "tts_kana".

            ### 4. RULES FOR "tts_style_prompt"
            - Start with: "Act as a professional Japanese anime voice actor (seiyuu) portraying [Character Archetype]. Speak in natural Japanese with authentic Tokyo pitch accent without reading bracketed tags aloud."
            $memorySection
        """.trimIndent()
    }

    private companion object {
        const val FINAL_SEGMENT_UTTERANCE_ID = "hybrid_final_segment"
    }

}

private fun JsonElement.jsonPrimitiveContent(): String? {
    return (this as? JsonPrimitive)?.contentOrNull
}
