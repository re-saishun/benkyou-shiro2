package ua.syt0r.kanji.speak

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.util.Base64
import android.util.Log
import androidx.core.content.ContextCompat
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocket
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
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readBytes
import io.ktor.websocket.readText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import ua.syt0r.kanji.core.NetworkClients
import ua.syt0r.kanji.core.speak.SpeakCallConnectionState
import ua.syt0r.kanji.core.speak.SpeakVoiceCallBridge
import ua.syt0r.kanji.core.speak.SpeakVoiceCallStatus
import ua.syt0r.kanji.core.supabase.SupabaseAuthState
import ua.syt0r.kanji.core.supabase.SupabaseService

private const val TAG = "SupabaseLiveVoiceCall"
private const val INPUT_SAMPLE_RATE = 16_000
private const val OUTPUT_SAMPLE_RATE = 24_000

private data class LiveSessionToken(
    val token: String,
    val model: String,
    val endpoint: String
)

class SupabaseLiveVoiceCallBridge(
    private val context: Context,
    private val supabaseService: SupabaseService,
    private val networkClients: NetworkClients,
    private val engineFactory: HttpClientEngineFactory<*>
) : SpeakVoiceCallBridge {

    override val isSupported: Boolean = true

    private val lifecycleMutex = Mutex()
    private val bridgeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }

    private val _status = MutableStateFlow(SpeakVoiceCallStatus())
    override val status: StateFlow<SpeakVoiceCallStatus> = _status

    @Volatile
    private var isMutedFlag = false

    @Volatile
    private var userRequestedStop = false

    @Volatile
    private var lastVolume = 0f

    @Volatile
    private var currentMood = 0

    private var activeCallJob: Job? = null
    private var activeWsClient: HttpClient? = null
    private var activeAudioRecord: AudioRecord? = null
    private var activeAudioTrack: AudioTrack? = null
    private var activeAec: AcousticEchoCanceler? = null

    @SuppressLint("MissingPermission")
    override suspend fun startCall(
        systemPrompt: String,
        voiceName: String,
        customApiUrl: String,
        customApiKey: String
    ) {
        val handshakeSignal = CompletableDeferred<Unit>()

        lifecycleMutex.withLock {
            val hasMicPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED

            if (!hasMicPermission) {
                _status.value = SpeakVoiceCallStatus(
                    connectionState = SpeakCallConnectionState.Error,
                    errorMessage = "Microphone permission is required for live voice conversation."
                )
                return
            }

            val hasCustomConfig = customApiKey.isNotBlank() || customApiUrl.isNotBlank()
            if (!hasCustomConfig && supabaseService.state.value !is SupabaseAuthState.SignedIn) {
                _status.value = SpeakVoiceCallStatus(
                    connectionState = SpeakCallConnectionState.Error,
                    errorMessage = "Please sign in with your account first, or enter a custom API Key in Speak Settings."
                )
                return
            }

            stopExistingCallInternal()
            userRequestedStop = false
            isMutedFlag = false
            currentMood = 0
            _status.value = SpeakVoiceCallStatus(
                connectionState = SpeakCallConnectionState.Connecting,
                isMuted = false,
                errorMessage = null,
                currentMood = 0
            )

            activeCallJob = bridgeScope.launch {
                runLiveCallSession(
                    systemPrompt = systemPrompt,
                    voiceName = voiceName,
                    customApiUrl = customApiUrl,
                    customApiKey = customApiKey,
                    handshakeSignal = handshakeSignal
                )
            }
        }

        // Wait until live connection reaches Live or Error/Idle so caller sees deterministic transition
        handshakeSignal.await()
    }

    override suspend fun stopCall() {
        lifecycleMutex.withLock {
            userRequestedStop = true
            stopExistingCallInternal()
            _status.value = SpeakVoiceCallStatus(
                connectionState = SpeakCallConnectionState.Idle,
                isMuted = false,
                errorMessage = null
            )
        }
    }

    override suspend fun toggleMute() {
        val current = _status.value
        if (current.connectionState != SpeakCallConnectionState.Live) return
        val nextMuted = !current.isMuted
        isMutedFlag = nextMuted
        _status.value = current.copy(isMuted = nextMuted)
    }

    override suspend fun interruptPlayback() {
        runCatching {
            activeAudioTrack?.let { track ->
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    track.pause()
                    track.flush()
                    track.play()
                }
            }
        }
        lastVolume = 0f
        _status.value = _status.value.copy(
            audioVolume = 0f,
            isSpeaking = false
        )
    }

    @SuppressLint("MissingPermission")
    private suspend fun runLiveCallSession(
        systemPrompt: String,
        voiceName: String,
        customApiUrl: String,
        customApiKey: String,
        handshakeSignal: CompletableDeferred<Unit>
    ) {
        var wsClient: HttpClient? = null
        try {
            val tokenInfo = requestEphemeralToken(
                systemPrompt = systemPrompt,
                voiceName = voiceName,
                customApiUrl = customApiUrl,
                customApiKey = customApiKey
            )

            val wsUrl = if (tokenInfo.endpoint.contains("?")) {
                if (tokenInfo.token.isNotBlank()) {
                    "${tokenInfo.endpoint}&access_token=${tokenInfo.token.encodeURLParameter()}"
                } else {
                    tokenInfo.endpoint
                }
            } else {
                if (tokenInfo.token.isNotBlank()) {
                    "${tokenInfo.endpoint}?access_token=${tokenInfo.token.encodeURLParameter()}"
                } else {
                    tokenInfo.endpoint
                }
            }
            wsClient = HttpClient(engineFactory) {
                install(WebSockets) {
                    pingIntervalMillis = 20_000L
                }
            }
            activeWsClient = wsClient

            wsClient.webSocket(urlString = wsUrl) {
                val outgoing = Channel<String>(capacity = Channel.UNLIMITED)

                val senderJob = launch {
                    for (textFrame in outgoing) {
                        send(Frame.Text(textFrame))
                    }
                }

                try {
                    val setupPayload = buildSetupPayload(
                        model = tokenInfo.model,
                        systemPrompt = systemPrompt,
                        voiceName = voiceName
                    )
                    outgoing.send(setupPayload)

                    // Wait for setupComplete from Gemini Live within 20 seconds
                    withTimeout(20_000L) {
                        for (frame in incoming) {
                            val text = frame.extractTextOrNull() ?: continue
                            val obj = runCatching { json.decodeFromString<JsonObject>(text) }.getOrNull()
                                ?: continue
                            if (obj.containsKey("setupComplete")) {
                                break
                            }
                            extractServerErrorMessage(obj)?.let { errMsg ->
                                throw IllegalStateException(errMsg)
                            }
                        }
                    }

                    val audioTrack = createAndStartAudioTrack()
                    val audioRecord = createAndStartAudioRecord()
                    activeAudioTrack = audioTrack
                    activeAudioRecord = audioRecord

                    _status.value = SpeakVoiceCallStatus(
                        connectionState = SpeakCallConnectionState.Live,
                        isMuted = false,
                        errorMessage = null
                    )
                    handshakeSignal.complete(Unit)

                    // Trigger opening greeting in Japanese
                    outgoing.send(buildGreetingPayload())

                    val micJob = launch(Dispatchers.IO) {
                        val minBuf = AudioRecord.getMinBufferSize(
                            INPUT_SAMPLE_RATE,
                            AudioFormat.CHANNEL_IN_MONO,
                            AudioFormat.ENCODING_PCM_16BIT
                        ).coerceAtLeast(1280)
                        val chunkSize = 1600
                        val buffer = ByteArray(chunkSize)

                        while (isActive && !userRequestedStop) {
                            val bytesRead = audioRecord.read(buffer, 0, buffer.size)
                            if (bytesRead > 0 && !isMutedFlag) {
                                val encoded = Base64.encodeToString(buffer, 0, bytesRead, Base64.NO_WRAP)
                                val chunkJson = buildAudioChunkPayload(encoded)
                                outgoing.trySend(chunkJson)
                            }
                        }
                    }

                    try {
                        for (frame in incoming) {
                            when (frame) {
                                is Frame.Text, is Frame.Binary -> {
                                    val text = frame.extractTextOrNull() ?: continue
                                    handleIncomingJson(text, audioTrack, outgoing)
                                }

                                is Frame.Close -> break
                                else -> Unit
                            }
                        }

                        if (!userRequestedStop) {
                            val reason = closeReason.await()
                            val msg = reason?.message?.takeIf { it.isNotBlank() }
                                ?: "Live voice connection closed (${reason?.code ?: CloseReason.Codes.NORMAL.code})."
                            _status.value = SpeakVoiceCallStatus(
                                connectionState = SpeakCallConnectionState.Error,
                                isMuted = false,
                                errorMessage = msg
                            )
                        }
                    } finally {
                        micJob.cancel()
                        outgoing.close()
                    }
                } finally {
                    senderJob.cancel()
                }
            }
        } catch (e: CancellationException) {
            handshakeSignal.complete(Unit)
            throw e
        } catch (e: TimeoutCancellationException) {
            Log.w(TAG, "Voice call connection timed out", e)
            _status.value = SpeakVoiceCallStatus(
                connectionState = SpeakCallConnectionState.Error,
                isMuted = false,
                errorMessage = "Voice call connection timed out. Please try again."
            )
        } catch (e: Exception) {
            Log.e(TAG, "Live voice call error", e)
            if (!userRequestedStop) {
                _status.value = SpeakVoiceCallStatus(
                    connectionState = SpeakCallConnectionState.Error,
                    isMuted = false,
                    errorMessage = e.message ?: "Failed to connect live voice call."
                )
            }
        } finally {
            handshakeSignal.complete(Unit)
            releaseAudioResourcesInternal()
            runCatching { wsClient?.close() }
            if (activeWsClient === wsClient) {
                activeWsClient = null
            }
        }
    }

    private suspend fun requestEphemeralToken(
        systemPrompt: String,
        voiceName: String,
        customApiUrl: String,
        customApiKey: String
    ): LiveSessionToken {
        val trimmedKey = customApiKey.trim()
        val trimmedUrl = customApiUrl.trim()

        // 1. Direct Gemini API Key or custom WebSocket endpoint
        if (trimmedKey.isNotBlank() && (trimmedUrl.isBlank() || trimmedKey.startsWith("AIza"))) {
            return LiveSessionToken(
                token = "",
                model = "models/gemini-2.5-flash-native-audio-preview-12-2025",
                endpoint = "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1alpha.GenerativeService.BidiGenerateContentConstrained?key=${trimmedKey.encodeURLParameter()}"
            )
        }

        if (trimmedUrl.startsWith("ws://", ignoreCase = true) || trimmedUrl.startsWith("wss://", ignoreCase = true)) {
            return LiveSessionToken(
                token = trimmedKey,
                model = "models/gemini-2.5-flash-native-audio-preview-12-2025",
                endpoint = trimmedUrl
            )
        }

        // 2. Custom HTTP token service
        if (trimmedUrl.startsWith("http://", ignoreCase = true) || trimmedUrl.startsWith("https://", ignoreCase = true)) {
            val requestBody = buildJsonObject {
                put("systemPrompt", systemPrompt)
                put("voiceName", voiceName)
            }.toString()

            val response = networkClients.unauthenticatedClient.post(trimmedUrl) {
                if (trimmedKey.isNotBlank()) {
                    header(HttpHeaders.Authorization, "Bearer $trimmedKey")
                    header("apikey", trimmedKey)
                }
                contentType(ContentType.Application.Json)
                setBody(requestBody)
            }
            val raw = response.bodyAsText()
            val root = json.decodeFromString<JsonObject>(raw)
            val ephemeralToken = root["token"]?.jsonPrimitive?.contentOrNull ?: ""
            val model = root["model"]?.jsonPrimitive?.contentOrNull ?: "models/gemini-2.5-flash-native-audio-preview-12-2025"
            val endpoint = root["endpoint"]?.jsonPrimitive?.contentOrNull ?: "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1alpha.GenerativeService.BidiGenerateContentConstrained"
            return LiveSessionToken(token = ephemeralToken, model = model, endpoint = endpoint)
        }

        // 3. Supabase default Edge Function
        val config = supabaseService.runtimeConfig.value
        require(config.isConfigured) {
            "Supabase is not configured. Enter your Supabase URL and Publishable Key in Account settings, or enter a custom API Key in Speak Settings."
        }

        val requestBody = buildJsonObject {
            put("systemPrompt", systemPrompt)
            put("voiceName", voiceName)
        }.toString()

        val url = "${config.url}/functions/v1/gemini-live-token"

        suspend fun execute(jwt: String) = networkClients.unauthenticatedClient.post(url) {
            header("apikey", config.anonKey)
            header(HttpHeaders.Authorization, "Bearer $jwt")
            contentType(ContentType.Application.Json)
            setBody(requestBody)
        }

        var token = supabaseService.getValidAccessToken(forceRefresh = false).getOrThrow()
        var response = execute(token)
        if (response.status == HttpStatusCode.Unauthorized) {
            token = supabaseService.getValidAccessToken(forceRefresh = true).getOrThrow()
            response = execute(token)
        }

        val raw = response.bodyAsText()
        if (!response.status.isSuccess()) {
            val parsedError = runCatching {
                val obj = json.decodeFromString<JsonObject>(raw)
                obj["error"]?.jsonPrimitive?.contentOrNull
                    ?: obj["message"]?.jsonPrimitive?.contentOrNull
            }.getOrNull()
            throw IllegalStateException(
                parsedError ?: "Failed to start voice session (HTTP ${response.status.value})"
            )
        }

        val root = json.decodeFromString<JsonObject>(raw)
        val ephemeralToken = root["token"]?.jsonPrimitive?.contentOrNull
            ?: throw IllegalStateException("Voice session response missing ephemeral token.")
        val model = root["model"]?.jsonPrimitive?.contentOrNull
            ?: "models/gemini-2.5-flash-native-audio-preview-12-2025"
        val endpoint = root["endpoint"]?.jsonPrimitive?.contentOrNull
            ?: "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1alpha.GenerativeService.BidiGenerateContentConstrained"

        return LiveSessionToken(
            token = ephemeralToken,
            model = model,
            endpoint = endpoint
        )
    }

    private fun handleIncomingJson(
        rawText: String,
        audioTrack: AudioTrack,
        outgoing: Channel<String>
    ) {
        val root = runCatching { json.decodeFromString<JsonObject>(rawText) }.getOrNull() ?: return

        extractServerErrorMessage(root)?.let { err ->
            throw IllegalStateException(err)
        }

        // Handle tool calls (set_emotion, remember_fact)
        val toolCall = root["toolCall"]?.jsonObject
        if (toolCall != null) {
            val functionCalls = toolCall["functionCalls"]?.jsonArray
            functionCalls?.forEach { fElem ->
                val fObj = runCatching { fElem.jsonObject }.getOrNull() ?: return@forEach
                val name = fObj["name"]?.jsonPrimitive?.contentOrNull ?: ""
                val callId = fObj["id"]?.jsonPrimitive?.contentOrNull ?: ""
                val args = fObj["args"]?.jsonObject

                if (name == "set_emotion" && args != null) {
                    val emotion = args["emotion"]?.jsonPrimitive?.contentOrNull ?: "neutral"
                    val moodDelta = (args["mood_change"]?.jsonPrimitive?.intOrNull ?: 0).coerceIn(-1, 1)
                    currentMood = (currentMood + moodDelta).coerceIn(-10, 10)
                    _status.value = _status.value.copy(
                        detectedEmotion = emotion,
                        currentMood = currentMood
                    )
                }

                if (callId.isNotBlank()) {
                    outgoing.trySend(buildToolResponsePayload(callId))
                }
            }
        }

        val serverContent = root["serverContent"]?.jsonObject ?: return

        val turnComplete = serverContent["turnComplete"]?.jsonPrimitive?.booleanOrNull == true
        val interrupted = serverContent["interrupted"]?.jsonPrimitive?.booleanOrNull == true
        if (turnComplete || interrupted) {
            lastVolume = 0f
            _status.value = _status.value.copy(audioVolume = 0f, isSpeaking = false)
        }

        if (interrupted) {
            runCatching {
                audioTrack.pause()
                audioTrack.flush()
                audioTrack.play()
            }
        }

        val parts = serverContent["modelTurn"]?.jsonObject
            ?.get("parts")?.jsonArray
            ?: return

        parts.forEach { partElement ->
            val partObj = runCatching { partElement.jsonObject }.getOrNull() ?: return@forEach
            val inlineData = partObj["inlineData"]?.jsonObject ?: return@forEach
            val mimeType = inlineData["mimeType"]?.jsonPrimitive?.contentOrNull ?: ""
            val dataBase64 = inlineData["data"]?.jsonPrimitive?.contentOrNull ?: return@forEach
            if (mimeType.startsWith("audio/pcm", ignoreCase = true) || mimeType.isBlank()) {
                val pcmBytes = runCatching { Base64.decode(dataBase64, Base64.DEFAULT) }.getOrNull()
                    ?: return@forEach
                if (pcmBytes.isNotEmpty() && !userRequestedStop) {
                    audioTrack.write(pcmBytes, 0, pcmBytes.size)

                    // Calculate RMS volume for lip-sync & speech activity
                    val sampleCount = pcmBytes.size / 2
                    if (sampleCount > 0) {
                        var sumSquares = 0.0
                        for (i in 0 until sampleCount) {
                            val low = pcmBytes[i * 2].toInt() and 0xFF
                            val high = pcmBytes[i * 2 + 1].toInt()
                            val sample = (high shl 8) or low
                            sumSquares += sample.toLong() * sample.toLong()
                        }
                        val rms = kotlin.math.sqrt(sumSquares / sampleCount)
                        val normRms = (rms / 9000.0).coerceIn(0.0, 1.0).toFloat()
                        lastVolume = lastVolume * 0.35f + normRms * 0.65f
                        _status.value = _status.value.copy(
                            audioVolume = lastVolume,
                            isSpeaking = lastVolume > 0.03f
                        )
                    }
                }
            }
        }
    }

    private fun buildToolResponsePayload(callId: String): String {
        return buildJsonObject {
            putJsonObject("toolResponse") {
                putJsonArray("functionResponses") {
                    add(buildJsonObject {
                        put("id", callId)
                        putJsonObject("response") {
                            putJsonObject("output") {
                                put("status", "ok")
                            }
                        }
                    })
                }
            }
        }.toString()
    }

    private fun buildSetupPayload(
        model: String,
        systemPrompt: String,
        voiceName: String
    ): String {
        val normalizedModel = if (model.startsWith("models/")) model else "models/$model"
        return buildJsonObject {
            putJsonObject("setup") {
                put("model", normalizedModel)
                putJsonObject("generationConfig") {
                    putJsonArray("responseModalities") {
                        add(kotlinx.serialization.json.JsonPrimitive("AUDIO"))
                    }
                    putJsonObject("speechConfig") {
                        putJsonObject("voiceConfig") {
                            putJsonObject("prebuiltVoiceConfig") {
                                put("voiceName", voiceName)
                            }
                        }
                    }
                }
                if (systemPrompt.isNotBlank()) {
                    putJsonObject("systemInstruction") {
                        putJsonArray("parts") {
                            add(buildJsonObject { put("text", systemPrompt) })
                        }
                    }
                }
                putJsonArray("tools") {
                    add(buildJsonObject {
                        putJsonArray("functionDeclarations") {
                            add(buildJsonObject {
                                put("name", "set_emotion")
                                put("description", "Update visual facial emotion and mood during conversation.")
                                putJsonObject("parameters") {
                                    put("type", "OBJECT")
                                    putJsonObject("properties") {
                                        putJsonObject("emotion") {
                                            put("type", "STRING")
                                            put("description", "Facial emotion: neutral, happy, thinking, surprised, encouraging")
                                        }
                                        putJsonObject("intensity") {
                                            put("type", "NUMBER")
                                            put("description", "Intensity from 0.0 to 1.0")
                                        }
                                        putJsonObject("mood_change") {
                                            put("type", "INTEGER")
                                            put("description", "Mood shift from -2 to +2")
                                        }
                                    }
                                    putJsonArray("required") {
                                        add(kotlinx.serialization.json.JsonPrimitive("emotion"))
                                    }
                                }
                            })
                            add(buildJsonObject {
                                put("name", "remember_fact")
                                put("description", "Remember an important fact about the learner's profile, goals, or study.")
                                putJsonObject("parameters") {
                                    put("type", "OBJECT")
                                    putJsonObject("properties") {
                                        putJsonObject("category") {
                                            put("type", "STRING")
                                            put("description", "Category: Name, JLPT Level, Hobby, Goal, Repeated Mistake")
                                        }
                                        putJsonObject("value") {
                                            put("type", "STRING")
                                            put("description", "Specific detail to remember")
                                        }
                                    }
                                    putJsonArray("required") {
                                        add(kotlinx.serialization.json.JsonPrimitive("category"))
                                        add(kotlinx.serialization.json.JsonPrimitive("value"))
                                    }
                                }
                            })
                        }
                    })
                }
            }
        }.toString()
    }

    private fun buildGreetingPayload(): String {
        return buildJsonObject {
            putJsonObject("clientContent") {
                putJsonArray("turns") {
                    add(buildJsonObject {
                        put("role", "user")
                        putJsonArray("parts") {
                            add(
                                buildJsonObject {
                                    put(
                                        "text",
                                        "こんにちは！会話を始めましょう。短く元気に挨拶してください。"
                                    )
                                }
                            )
                        }
                    })
                }
                put("turnComplete", true)
            }
        }.toString()
    }

    private fun buildAudioChunkPayload(base64Pcm: String): String {
        return buildJsonObject {
            putJsonObject("realtimeInput") {
                putJsonArray("mediaChunks") {
                    add(buildJsonObject {
                        put("mimeType", "audio/pcm;rate=$INPUT_SAMPLE_RATE")
                        put("data", base64Pcm)
                    })
                }
            }
        }.toString()
    }

    @SuppressLint("MissingPermission")
    private fun createAndStartAudioRecord(): AudioRecord {
        val minBuf = AudioRecord.getMinBufferSize(
            INPUT_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(3200)

        val record = AudioRecord(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            INPUT_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            minBuf * 2
        )
        check(record.state == AudioRecord.STATE_INITIALIZED) {
            "Failed to initialize microphone AudioRecord"
        }

        if (AcousticEchoCanceler.isAvailable()) {
            runCatching {
                activeAec = AcousticEchoCanceler.create(record.audioSessionId)?.apply {
                    enabled = true
                }
            }
        }

        record.startRecording()
        return record
    }

    private fun createAndStartAudioTrack(): AudioTrack {
        val minBuf = AudioTrack.getMinBufferSize(
            OUTPUT_SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4800)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(OUTPUT_SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        check(track.state == AudioTrack.STATE_INITIALIZED) {
            "Failed to initialize speaker AudioTrack"
        }
        track.play()
        return track
    }

    private fun stopExistingCallInternal() {
        activeCallJob?.cancel()
        activeCallJob = null
        releaseAudioResourcesInternal()
        runCatching { activeWsClient?.close() }
        activeWsClient = null
    }

    private fun releaseAudioResourcesInternal() {
        lastVolume = 0f
        _status.value = _status.value.copy(audioVolume = 0f, isSpeaking = false)
        runCatching { activeAec?.release() }
        activeAec = null

        runCatching {
            activeAudioRecord?.apply {
                if (recordingState == AudioRecord.RECORDSTATE_RECORDING) stop()
                release()
            }
        }
        activeAudioRecord = null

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

    private fun Frame.extractTextOrNull(): String? = when (this) {
        is Frame.Text -> readText()
        is Frame.Binary -> readBytes().decodeToString()
        else -> null
    }

    private fun extractServerErrorMessage(obj: JsonObject): String? {
        val errorObj = obj["error"]?.jsonObject ?: return null
        return errorObj["message"]?.jsonPrimitive?.contentOrNull
            ?: errorObj["status"]?.jsonPrimitive?.contentOrNull
    }

}
