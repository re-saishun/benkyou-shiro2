package ua.syt0r.kanji.speak

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import ua.syt0r.kanji.core.speak.SpeakCallConnectionState
import ua.syt0r.kanji.core.speak.SpeakCharacter
import ua.syt0r.kanji.core.speak.SpeakTranscriptMessage
import ua.syt0r.kanji.core.speak.SpeakVoiceCallStatus
import java.util.Locale
import java.util.UUID
import kotlin.math.sin

private const val TAG = "HybridGroqVoiceRunner"
private const val GROQ_CHAT_COMPLETIONS_URL = "https://api.groq.com/openai/v1/chat/completions"
private const val MAX_HISTORY_MESSAGES = 10

private data class ChatHistoryEntry(
    val role: String,
    val content: String
)

class HybridGroqVoiceRunner(
    private val context: Context,
    private val httpClient: HttpClient,
    private val parentScope: CoroutineScope,
    private val statusFlow: MutableStateFlow<SpeakVoiceCallStatus>
) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val json = Json { ignoreUnknownKeys = true }

    private val history = mutableListOf<ChatHistoryEntry>()
    private val transcriptList = mutableListOf<SpeakTranscriptMessage>()
    private val heldUserSegments = mutableListOf<String>()

    private var runnerJob: Job? = null
    private var lipSyncJob: Job? = null
    private var restartListeningJob: Job? = null
    private var activeGroqJob: Job? = null

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null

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

    fun start(
        groqApiKey: String,
        modelId: String,
        character: SpeakCharacter,
        tutorContextPrompt: String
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
        activeApiKey = trimmedKey
        activeModelId = modelId.ifBlank { "qwen/qwen3.8-27b" }
        history.clear()
        transcriptList.clear()
        heldUserSegments.clear()

        val condensedTutorNote = tutorContextPrompt
            .lineSequence()
            .filter { line ->
                line.contains("You are ") ||
                    line.contains("Formality:") ||
                    line.contains("Student JLPT level:") ||
                    line.trimStart().startsWith("- ")
            }
            .take(8)
            .joinToString("\n")

        activeSystemInstruction = buildString {
            append(
                "Kamu adalah teman ngobrol bahasa Jepang. Jawab secara natural dalam bahasa Jepang sehari-hari dengan singkat (maksimal 1-2 kalimat pendek). Jangan sertakan tag <think> atau proses berpikir, langsung berikan kalimat jawabannya saja."
            )
            if (condensedTutorNote.isNotBlank()) {
                append("\n\nKonteks tutor:\n")
                append(condensedTutorNote)
            }
        }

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

                initTextToSpeech(character)
                if (isStopped) return@launch

                statusFlow.value = SpeakVoiceCallStatus(
                    connectionState = SpeakCallConnectionState.Live,
                    isMuted = false,
                    statusLabel = "Groq Berpikir...",
                    transcripts = emptyList()
                )

                // Quick opening Japanese greeting from Groq, then auto-listen after TTS finishes
                requestGroqAndSpeak(
                    userText = "こんにちは！軽く挨拶して、会話を始めましょう。",
                    recordUserTranscript = false
                )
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
            cancelRecognitionOnMain()
            if (!isAiSpeaking && !isThinking) {
                statusFlow.value = statusFlow.value.copy(
                    isMuted = true,
                    statusLabel = "Mikrofon Dijeda (Mute)"
                )
            } else {
                statusFlow.value = statusFlow.value.copy(isMuted = true)
            }
        } else {
            statusFlow.value = statusFlow.value.copy(isMuted = false)
            if (!isAiSpeaking && !isThinking) {
                scheduleStartListening(delayMs = 150L)
            }
        }
    }

    fun setListenHold(hold: Boolean) {
        if (isStopped) return
        val previous = isListenHold
        isListenHold = hold
        if (hold) {
            if (isAiSpeaking) {
                interruptPlayback()
            }
            if (!isMuted && !isThinking) {
                scheduleStartListening(delayMs = 100L)
            }
        } else if (previous) {
            // Flush any accumulated held speech when user taps Done
            val combined = heldUserSegments.joinToString(" ").trim()
            heldUserSegments.clear()
            if (combined.isNotBlank() && !isThinking) {
                cancelRecognitionOnMain()
                appendTranscript(isUser = true, text = combined)
                activeGroqJob?.cancel()
                activeGroqJob = parentScope.launch {
                    requestGroqAndSpeak(userText = combined, recordUserTranscript = false)
                }
            }
        }
    }

    fun interruptPlayback() {
        lipSyncJob?.cancel()
        lipSyncJob = null
        isAiSpeaking = false
        mainHandler.post {
            runCatching { tts?.stop() }
        }
        statusFlow.value = statusFlow.value.copy(
            audioVolume = 0f,
            isSpeaking = false,
            statusLabel = if (isMuted) "Mikrofon Dijeda (Mute)" else "Mendengarkan..."
        )
        if (!isStopped && !isMuted && !isThinking) {
            scheduleStartListening(delayMs = 180L)
        }
    }

    fun stop() {
        isStopped = true
        isListenHold = false
        isThinking = false
        isAiSpeaking = false

        restartListeningJob?.cancel()
        restartListeningJob = null
        activeGroqJob?.cancel()
        activeGroqJob = null
        lipSyncJob?.cancel()
        lipSyncJob = null
        runnerJob?.cancel()
        runnerJob = null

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

    private suspend fun initTextToSpeech(character: SpeakCharacter) {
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
                    val fallbackRes = instance.setLanguage(Locale.JAPANESE)
                    if (fallbackRes == TextToSpeech.LANG_MISSING_DATA || fallbackRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                        Log.w(TAG, "Japanese TTS language pack not explicitly reported, continuing with default.")
                    }
                }
                instance.setPitch(
                    when (character) {
                        SpeakCharacter.Megumi -> 1.08f
                        SpeakCharacter.Rai -> 0.90f
                    }
                )
                instance.setSpeechRate(1.0f)
                instance.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        if (isStopped) return
                        isAiSpeaking = true
                        statusFlow.value = statusFlow.value.copy(
                            isSpeaking = true,
                            statusLabel = "Berbicara..."
                        )
                        startLipSyncPulse()
                    }

                    override fun onDone(utteranceId: String?) {
                        onTtsFinished()
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        onTtsFinished()
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        onTtsFinished()
                    }

                    override fun onStop(utteranceId: String?, interrupted: Boolean) {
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
            detectedEmotion = "neutral",
            statusLabel = if (isMuted) "Mikrofon Dijeda (Mute)" else "Mendengarkan..."
        )
        if (!isMuted && !isThinking) {
            scheduleStartListening(delayMs = 220L)
        }
    }

    private fun startLipSyncPulse() {
        lipSyncJob?.cancel()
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
        recordUserTranscript: Boolean
    ) {
        if (isStopped) return
        val cleanedInput = userText.trim()
        if (cleanedInput.isBlank()) {
            if (!isMuted) scheduleStartListening(delayMs = 200L)
            return
        }

        if (recordUserTranscript) {
            appendTranscript(isUser = true, text = cleanedInput)
        }

        isThinking = true
        cancelRecognitionOnMain()
        statusFlow.value = statusFlow.value.copy(
            isSpeaking = false,
            audioVolume = 0f,
            detectedEmotion = "thinking",
            statusLabel = "Groq Berpikir..."
        )

        try {
            val userMsg = ChatHistoryEntry(role = "user", content = cleanedInput)
            val recentWindow = (history + userMsg).takeLast(MAX_HISTORY_MESSAGES)

            val requestJson = buildJsonObject {
                put("model", activeModelId)
                put("stream", false)
                put("max_tokens", 150)
                put("temperature", 0.7)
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

            val cleanedReply = sanitizeThinkTags(rawReply)
            if (cleanedReply.isBlank()) {
                isThinking = false
                if (!isMuted && !isStopped) scheduleStartListening(delayMs = 200L)
                return
            }

            history.add(userMsg)
            history.add(ChatHistoryEntry(role = "assistant", content = cleanedReply))
            if (history.size > MAX_HISTORY_MESSAGES) {
                val excess = history.size - MAX_HISTORY_MESSAGES
                repeat(excess) { history.removeAt(0) }
            }

            appendTranscript(isUser = false, text = cleanedReply)
            isThinking = false

            val inferredEmotion = inferEmotionFromJapanese(cleanedReply)
            statusFlow.value = statusFlow.value.copy(
                detectedEmotion = inferredEmotion,
                statusLabel = "Berbicara..."
            )

            speakReply(cleanedReply)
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

    private fun speakReply(text: String) {
        if (isStopped) return
        mainHandler.post {
            val engine = tts
            if (isStopped || engine == null) return@post
            val utteranceId = UUID.randomUUID().toString()
            val params = Bundle()
            val res = engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
            if (res == TextToSpeech.ERROR) {
                onTtsFinished()
            }
        }
    }

    private fun scheduleStartListening(delayMs: Long) {
        restartListeningJob?.cancel()
        restartListeningJob = parentScope.launch {
            delay(delayMs)
            if (isStopped || isMuted || isAiSpeaking || isThinking) return@launch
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
        if (isStopped || isMuted || isAiSpeaking || isThinking) return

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
            }

            speechRecognizer?.startListening(intent)
            statusFlow.value = statusFlow.value.copy(
                detectedEmotion = "neutral",
                statusLabel = "Mendengarkan..."
            )
        }.onFailure { err ->
            Log.e(TAG, "SpeechRecognizer start error", err)
            if (!isStopped && !isMuted && !isAiSpeaking && !isThinking) {
                scheduleStartListening(delayMs = 500L)
            }
        }
    }

    private fun createRecognitionListener(): RecognitionListener {
        return object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                if (!isStopped && !isMuted && !isAiSpeaking && !isThinking) {
                    statusFlow.value = statusFlow.value.copy(statusLabel = "Mendengarkan...")
                }
            }

            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit

            override fun onError(error: Int) {
                if (isStopped || isMuted || isAiSpeaking || isThinking) return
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
                        scheduleStartListening(delayMs = 300L)
                    }
                    else -> {
                        Log.w(TAG, "SpeechRecognizer recoverable error code: $error")
                        scheduleStartListening(delayMs = 600L)
                    }
                }
            }

            override fun onResults(results: Bundle?) {
                if (isStopped || isMuted || isAiSpeaking || isThinking) return
                val text = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()

                if (text.isBlank()) {
                    scheduleStartListening(delayMs = 200L)
                    return
                }

                if (isListenHold) {
                    heldUserSegments.add(text)
                    scheduleStartListening(delayMs = 150L)
                } else {
                    activeGroqJob?.cancel()
                    activeGroqJob = parentScope.launch {
                        requestGroqAndSpeak(userText = text, recordUserTranscript = true)
                    }
                }
            }

            override fun onPartialResults(partialResults: Bundle?) = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        }
    }

    private fun appendTranscript(isUser: Boolean, text: String) {
        val cleaned = text.trim()
        if (cleaned.isBlank()) return
        transcriptList.add(
            SpeakTranscriptMessage(
                id = UUID.randomUUID().toString(),
                isUser = isUser,
                text = cleaned
            )
        )
        if (transcriptList.size > 16) {
            transcriptList.removeAt(0)
        }
        statusFlow.value = statusFlow.value.copy(
            transcripts = transcriptList.toList()
        )
    }

    private fun sanitizeThinkTags(raw: String): String {
        return raw
            .replace(Regex("<think>[\\s\\S]*?</think>", RegexOption.IGNORE_CASE), "")
            .replace(Regex("<think>[\\s\\S]*$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("</?think>", RegexOption.IGNORE_CASE), "")
            .trim()
    }

    private fun inferEmotionFromJapanese(text: String): String {
        return when {
            text.contains("！") || text.contains("すごい") || text.contains("楽し") || text.contains("嬉し") -> "happy"
            text.contains("？") || text.contains("?") || text.contains("がんば") -> "encouraging"
            text.contains("えっ") || text.contains("本当") || text.contains("ほんと") -> "surprised"
            text.contains("なるほど") || text.contains("そうだね") -> "relaxed"
            else -> "neutral"
        }
    }

}

private fun kotlinx.serialization.json.JsonElement.jsonPrimitiveContent(): String? {
    return (this as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
}
