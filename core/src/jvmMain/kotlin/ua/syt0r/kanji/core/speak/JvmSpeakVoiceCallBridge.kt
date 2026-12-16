package ua.syt0r.kanji.core.speak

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
import io.ktor.websocket.readBytes
import io.ktor.websocket.readText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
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
import ua.syt0r.kanji.core.logger.Logger
import ua.syt0r.kanji.core.supabase.SupabaseAuthState
import ua.syt0r.kanji.core.supabase.SupabaseService
import java.util.Base64
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.SourceDataLine
import javax.sound.sampled.TargetDataLine
import kotlin.math.sqrt

private const val INPUT_SAMPLE_RATE = 16_000
private const val OUTPUT_SAMPLE_RATE = 24_000
private const val MIC_PCM_CHUNK_BYTES = 4096 // 2048 samples * 2 bytes/sample (16-bit mono)
private const val DEFAULT_GEMINI_LIVE_MODEL = "models/gemini-2.5-flash-native-audio-preview-12-2025"

private data class LiveSessionToken(
    val token: String,
    val model: String,
    val endpoint: String
)

class JvmSpeakVoiceCallBridge(
    private val supabaseService: SupabaseService,
    private val networkClients: NetworkClients,
    private val engineFactory: HttpClientEngineFactory<*>
) : SpeakVoiceCallBridge {

    override val isSupported: Boolean = true

    private val lifecycleMutex = Mutex()
    private val bridgeExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Logger.e("Uncaught coroutine exception in Desktop Speak bridge: ${throwable.message}")
    }
    private val bridgeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + bridgeExceptionHandler)
    private val json = Json { ignoreUnknownKeys = true }

    private val _status = MutableStateFlow(SpeakVoiceCallStatus())
    override val status: StateFlow<SpeakVoiceCallStatus> = _status

    private val _learnedFacts = MutableSharedFlow<Pair<String, String>>(extraBufferCapacity = 32)
    override val learnedFacts: Flow<Pair<String, String>> = _learnedFacts

    @Volatile
    private var activeMemoryEnabled: Boolean = true

    @Volatile
    private var isMutedFlag = false

    @Volatile
    private var isListenHoldFlag = false

    @Volatile
    private var userRequestedStop = false

    @Volatile
    private var lastVolume = 0f

    @Volatile
    private var currentMood = 0

    @Volatile
    private var outputFadeFactor = 1f

    private val serverTurnComplete = AtomicBoolean(false)
    private val isFadingOutTrack = AtomicBoolean(false)
    private val totalFramesWritten = AtomicLong(0L)

    private var activeCallJob: Job? = null
    private var activeWsClient: HttpClient? = null
    private var activeMicLine: TargetDataLine? = null
    private var activeSpeakerLine: SourceDataLine? = null
    private var activePlaybackChannel: Channel<ByteArray>? = null
    private var activeOutgoingChannel: Channel<String>? = null

    private val liveTranscripts = mutableListOf<SpeakTranscriptMessage>()
    private var lastTranscriptIsUser: Boolean? = null

    override suspend fun startCall(
        systemPrompt: String,
        voicePreset: CharacterVoicePreset,
        voiceName: String,
        character: SpeakCharacter,
        memoryEnabled: Boolean,
        existingFactsSummary: String,
        customApiUrl: String,
        customApiKey: String
    ) {
        val handshakeSignal = CompletableDeferred<Unit>()

        lifecycleMutex.withLock {
            stopExistingCallInternal()
            activeMemoryEnabled = memoryEnabled
            userRequestedStop = false
            isMutedFlag = false
            isListenHoldFlag = false
            currentMood = 0
            outputFadeFactor = 1f
            liveTranscripts.clear()
            lastTranscriptIsUser = null

            val hasCustomConfig = customApiKey.isNotBlank() || customApiUrl.isNotBlank()
            if (!hasCustomConfig && supabaseService.state.value !is SupabaseAuthState.SignedIn) {
                _status.value = SpeakVoiceCallStatus(
                    connectionState = SpeakCallConnectionState.Error,
                    errorMessage = "Please sign in first, or enter a Gemini API Key in Speak Settings -> API."
                )
                return
            }

            _status.value = SpeakVoiceCallStatus(
                connectionState = SpeakCallConnectionState.Connecting,
                isMuted = false,
                errorMessage = null,
                currentMood = 0,
                statusLabel = "Connecting Gemini Live..."
            )

            val resolvedVoice = voicePreset.geminiVoiceName.ifBlank { voiceName }
            activeCallJob = bridgeScope.launch {
                runLiveCallSession(
                    systemPrompt = systemPrompt,
                    voiceName = resolvedVoice,
                    customApiUrl = customApiUrl,
                    customApiKey = customApiKey,
                    handshakeSignal = handshakeSignal
                )
            }
        }

        handshakeSignal.await()
    }

    override suspend fun stopCall() {
        lifecycleMutex.withLock {
            userRequestedStop = true
            stopExistingCallInternal()
            _status.value = SpeakVoiceCallStatus(
                connectionState = SpeakCallConnectionState.Idle,
                isMuted = false,
                errorMessage = null,
                statusLabel = null,
                transcripts = emptyList()
            )
        }
    }

    override suspend fun toggleMute() {
        val current = _status.value
        if (current.connectionState != SpeakCallConnectionState.Live) return
        val nextMuted = !current.isMuted
        isMutedFlag = nextMuted
        _status.value = current.copy(
            isMuted = nextMuted,
            statusLabel = when {
                isListenHoldFlag -> "Listening..."
                current.isSpeaking -> if (nextMuted) "Speaking (Mic Muted)" else "Speaking..."
                nextMuted -> "Mic Muted • AI Active"
                else -> "Listening..."
            }
        )
    }

    override suspend fun setListenHold(hold: Boolean) {
        if (_status.value.connectionState != SpeakCallConnectionState.Live) return
        val wasHeld = isListenHoldFlag
        isListenHoldFlag = hold
        if (hold) {
            if (_status.value.isSpeaking) {
                interruptPlayback()
            }
            _status.value = _status.value.copy(
                detectedEmotion = "encouraging",
                statusLabel = "Listening..."
            )
        } else if (wasHeld) {
            if (isMutedFlag) {
                val silentB64 = Base64.getEncoder().encodeToString(ByteArray(MIC_PCM_CHUNK_BYTES))
                repeat(4) {
                    activeOutgoingChannel?.trySend(buildAudioChunkPayload(silentB64))
                }
            }
            val current = _status.value
            _status.value = current.copy(
                detectedEmotion = "neutral",
                statusLabel = when {
                    current.isSpeaking -> if (isMutedFlag) "Speaking (Mic Muted)" else "Speaking..."
                    isMutedFlag -> "Mic Muted • AI Active"
                    else -> "Listening..."
                }
            )
        }
    }

    override suspend fun interruptPlayback() {
        gracefulFadeAndFlushSpeaker()
    }

    private suspend fun gracefulFadeAndFlushSpeaker() {
        drainChannel(activePlaybackChannel)
        serverTurnComplete.set(false)
        totalFramesWritten.set(0L)
        lastVolume = 0f

        _status.value = _status.value.copy(
            audioVolume = 0f,
            isSpeaking = false,
            detectedEmotion = if (isListenHoldFlag) "encouraging" else "surprised",
            statusLabel = when {
                isListenHoldFlag -> "Listening..."
                isMutedFlag -> "Mic Muted • AI Active"
                else -> "Listening..."
            }
        )

        val line = activeSpeakerLine ?: return
        if (isFadingOutTrack.compareAndSet(false, true)) {
            try {
                for (factor in floatArrayOf(0.62f, 0.26f, 0.05f, 0f)) {
                    outputFadeFactor = factor
                    delay(25L)
                }
                runCatching { line.flush() }
            } finally {
                outputFadeFactor = 1f
                isFadingOutTrack.set(false)
            }
        }
    }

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

            val wsUrl = if (tokenInfo.token.isNotBlank()) {
                val sep = if (tokenInfo.endpoint.contains("?")) "&" else "?"
                "${tokenInfo.endpoint}${sep}access_token=${tokenInfo.token.encodeURLParameter()}"
            } else {
                tokenInfo.endpoint
            }

            wsClient = HttpClient(engineFactory) {
                install(WebSockets) {
                    pingIntervalMillis = 20_000L
                }
            }
            activeWsClient = wsClient

            wsClient.webSocket(urlString = wsUrl) {
                val outgoing = Channel<String>(capacity = Channel.UNLIMITED)
                val playbackChannel = Channel<ByteArray>(capacity = Channel.UNLIMITED)
                activeOutgoingChannel = outgoing
                activePlaybackChannel = playbackChannel
                serverTurnComplete.set(false)
                totalFramesWritten.set(0L)
                isFadingOutTrack.set(false)
                outputFadeFactor = 1f

                val senderJob = launch {
                    for (textFrame in outgoing) {
                        send(Frame.Text(textFrame))
                    }
                }

                try {
                    val primarySetup = buildSetupPayload(
                        model = tokenInfo.model,
                        systemPrompt = systemPrompt,
                        voiceName = voiceName,
                        includeOptionalLatencyFields = true
                    )
                    outgoing.send(primarySetup)

                    var retriedMinimalSetup = false
                    withTimeout(20_000L) {
                        for (frame in incoming) {
                            val text = frame.extractTextOrNull() ?: continue
                            val obj = runCatching { json.decodeFromString<JsonObject>(text) }.getOrNull()
                                ?: continue
                            if (obj.containsKey("setupComplete")) {
                                break
                            }
                            extractServerErrorMessage(obj)?.let { errMsg ->
                                if (!retriedMinimalSetup) {
                                    retriedMinimalSetup = true
                                    Logger.d("Primary Live setup rejected ($errMsg), retrying minimal setup")
                                    outgoing.send(
                                        buildSetupPayload(
                                            model = tokenInfo.model,
                                            systemPrompt = systemPrompt,
                                            voiceName = voiceName,
                                            includeOptionalLatencyFields = false
                                        )
                                    )
                                } else {
                                    throw IllegalStateException(errMsg)
                                }
                            }
                        }
                    }

                    val speakerLine = createAndStartSpeakerLine()
                    val micLine = createAndStartMicLine()
                    activeSpeakerLine = speakerLine
                    activeMicLine = micLine

                    _status.value = SpeakVoiceCallStatus(
                        connectionState = SpeakCallConnectionState.Live,
                        isMuted = false,
                        errorMessage = null,
                        statusLabel = "Listening...",
                        transcripts = emptyList()
                    )
                    handshakeSignal.complete(Unit)

                    outgoing.send(buildGreetingPayload())

                    val playbackJob = launch(Dispatchers.IO) {
                        var isPlayingBurst = false
                        while (isActive && !userRequestedStop) {
                            val timeoutMs = if (serverTurnComplete.get()) 280L else 950L
                            val chunk = withTimeoutOrNull(timeoutMs) {
                                playbackChannel.receive()
                            }
                            if (chunk == null) {
                                if (isPlayingBurst) {
                                    val written = totalFramesWritten.get()
                                    if (written > 0L) {
                                        val headDeadline = System.currentTimeMillis() + 1_200L
                                        while (isActive && !userRequestedStop && !isFadingOutTrack.get() &&
                                            playbackChannel.isEmpty && System.currentTimeMillis() < headDeadline
                                        ) {
                                            val head = runCatching { speakerLine.longFramePosition }.getOrDefault(written)
                                            if (head >= written) break
                                            delay(25L)
                                        }
                                    }
                                    if (!playbackChannel.isEmpty) continue

                                    isPlayingBurst = false
                                    lastVolume = 0f
                                    _status.value = _status.value.copy(
                                        audioVolume = 0f,
                                        isSpeaking = false,
                                        statusLabel = when {
                                            isListenHoldFlag -> "Listening..."
                                            isMutedFlag -> "Mic Muted • AI Active"
                                            else -> "Listening..."
                                        }
                                    )
                                }
                                continue
                            }

                            while (isFadingOutTrack.get() && isActive && !userRequestedStop) {
                                delay(15L)
                            }

                            if (!isPlayingBurst) {
                                isPlayingBurst = true
                                delay(35L)
                            }

                            if (!userRequestedStop && !isFadingOutTrack.get()) {
                                val boosted = scalePcm16(chunk, gain = 1.8f * outputFadeFactor)
                                val writtenBytes = runCatching {
                                    speakerLine.write(boosted, 0, boosted.size)
                                }.getOrDefault(0)
                                if (writtenBytes > 0) {
                                    totalFramesWritten.addAndGet(writtenBytes / 2L)
                                }
                                updateSpeakingRms(chunk)
                            }
                        }
                    }

                    val micJob = launch(Dispatchers.IO) {
                        val buffer = ByteArray(MIC_PCM_CHUNK_BYTES)
                        val silentFrame = ByteArray(MIC_PCM_CHUNK_BYTES)
                        while (isActive && !userRequestedStop) {
                            val bytesRead = runCatching { micLine.read(buffer, 0, buffer.size) }.getOrDefault(-1)
                            if (bytesRead <= 0) {
                                delay(10L)
                                continue
                            }

                            val allowMic = !isMutedFlag || isListenHoldFlag
                            if (!allowMic) continue

                            val shouldEchoGate = _status.value.isSpeaking && !isListenHoldFlag
                            val bytesToSend = if (shouldEchoGate) {
                                val micRms = computePcm16Rms(buffer, bytesRead)
                                if (micRms < 550.0) silentFrame else buffer
                            } else {
                                buffer
                            }
                            val slice = if (bytesRead == bytesToSend.size) bytesToSend else bytesToSend.copyOf(bytesRead)
                            val encoded = Base64.getEncoder().encodeToString(slice)
                            outgoing.trySend(buildAudioChunkPayload(encoded))
                        }
                    }

                    try {
                        for (frame in incoming) {
                            when (frame) {
                                is Frame.Text, is Frame.Binary -> {
                                    val text = frame.extractTextOrNull() ?: continue
                                    handleIncomingJson(text, playbackChannel, outgoing)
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
                                errorMessage = msg,
                                transcripts = liveTranscripts.toList()
                            )
                        }
                    } finally {
                        micJob.cancel()
                        playbackJob.cancel()
                        playbackChannel.close()
                        if (activePlaybackChannel === playbackChannel) {
                            activePlaybackChannel = null
                        }
                        if (activeOutgoingChannel === outgoing) {
                            activeOutgoingChannel = null
                        }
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
            Logger.d("Desktop voice call timed out: ${e.message}")
            _status.value = SpeakVoiceCallStatus(
                connectionState = SpeakCallConnectionState.Error,
                isMuted = false,
                errorMessage = "Voice connection timed out. Please try again.",
                transcripts = liveTranscripts.toList()
            )
        } catch (e: Exception) {
            Logger.e("Desktop live voice call error: ${e.message}")
            if (!userRequestedStop) {
                _status.value = SpeakVoiceCallStatus(
                    connectionState = SpeakCallConnectionState.Error,
                    isMuted = false,
                    errorMessage = e.message ?: "Failed to connect live voice call.",
                    transcripts = liveTranscripts.toList()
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

        if (trimmedKey.isNotBlank() && (trimmedUrl.isBlank() || trimmedKey.startsWith("AIza"))) {
            return LiveSessionToken(
                token = "",
                model = DEFAULT_GEMINI_LIVE_MODEL,
                endpoint = "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1alpha.GenerativeService.BidiGenerateContent?key=${trimmedKey.encodeURLParameter()}"
            )
        }

        if (trimmedUrl.startsWith("ws://", ignoreCase = true) || trimmedUrl.startsWith("wss://", ignoreCase = true)) {
            return LiveSessionToken(
                token = trimmedKey,
                model = DEFAULT_GEMINI_LIVE_MODEL,
                endpoint = trimmedUrl
            )
        }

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
            val model = root["model"]?.jsonPrimitive?.contentOrNull ?: DEFAULT_GEMINI_LIVE_MODEL
            val endpoint = root["endpoint"]?.jsonPrimitive?.contentOrNull
                ?: "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1alpha.GenerativeService.BidiGenerateContentConstrained"
            return LiveSessionToken(token = ephemeralToken, model = model, endpoint = endpoint)
        }

        val config = supabaseService.runtimeConfig.value
        require(config.isConfigured) {
            "Supabase is not configured. Sign in under Account settings, or enter a Gemini API Key in Speak Settings -> API."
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
            ?: throw IllegalStateException("Voice session response is missing ephemeral token.")
        val model = root["model"]?.jsonPrimitive?.contentOrNull ?: DEFAULT_GEMINI_LIVE_MODEL
        val endpoint = root["endpoint"]?.jsonPrimitive?.contentOrNull
            ?: "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1alpha.GenerativeService.BidiGenerateContentConstrained"

        return LiveSessionToken(token = ephemeralToken, model = model, endpoint = endpoint)
    }

    private fun handleIncomingJson(
        rawText: String,
        playbackChannel: Channel<ByteArray>,
        outgoing: Channel<String>
    ) {
        val root = runCatching { json.decodeFromString<JsonObject>(rawText) }.getOrNull() ?: return

        extractServerErrorMessage(root)?.let { err ->
            throw IllegalStateException(err)
        }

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
                } else if (name == "remember_fact" && args != null && activeMemoryEnabled) {
                    val category = args["category"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    val value = args["value"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    if (category.isNotBlank() && value.isNotBlank()) {
                        _learnedFacts.tryEmit(category to value)
                    }
                }

                if (callId.isNotBlank()) {
                    outgoing.trySend(buildToolResponsePayload(callId))
                }
            }
        }

        val serverContent = root["serverContent"]?.jsonObject ?: return

        val inputText = serverContent["inputTranscription"]?.jsonObject
            ?.get("text")?.jsonPrimitive?.contentOrNull
        if (!inputText.isNullOrBlank()) {
            appendOrCoalesceTranscript(isUser = true, chunkText = inputText)
        }

        val outputText = serverContent["outputTranscription"]?.jsonObject
            ?.get("text")?.jsonPrimitive?.contentOrNull
        if (!outputText.isNullOrBlank()) {
            val cleaned = outputText
                .replace(Regex("</?think>"), "")
                .replace(Regex("\\[(giggle|laugh|sigh|excited|whisper|gasp)]", RegexOption.IGNORE_CASE), "")
                .replace(Regex("<short\\s*pause>", RegexOption.IGNORE_CASE), "")
            if (cleaned.isNotBlank()) {
                appendOrCoalesceTranscript(isUser = false, chunkText = cleaned)
            }
        }

        val turnComplete = serverContent["turnComplete"]?.jsonPrimitive?.booleanOrNull == true
        val interrupted = serverContent["interrupted"]?.jsonPrimitive?.booleanOrNull == true

        if (interrupted) {
            lastTranscriptIsUser = null
            bridgeScope.launch {
                gracefulFadeAndFlushSpeaker()
            }
        } else if (turnComplete) {
            serverTurnComplete.set(true)
            lastTranscriptIsUser = null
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
                val pcmBytes = runCatching { Base64.getDecoder().decode(dataBase64) }.getOrNull()
                    ?: return@forEach
                if (pcmBytes.isNotEmpty() && !userRequestedStop) {
                    serverTurnComplete.set(false)
                    playbackChannel.trySend(pcmBytes)
                }
            }
        }
    }

    private fun createAndStartMicLine(): TargetDataLine {
        val format = AudioFormat(INPUT_SAMPLE_RATE.toFloat(), 16, 1, true, false)
        val info = DataLine.Info(TargetDataLine::class.java, format)
        if (!AudioSystem.isLineSupported(info)) {
            throw IllegalStateException("No 16 kHz microphone input device was found on this system.")
        }
        val line = AudioSystem.getLine(info) as TargetDataLine
        line.open(format, MIC_PCM_CHUNK_BYTES * 4)
        line.start()
        return line
    }

    private fun createAndStartSpeakerLine(): SourceDataLine {
        val format = AudioFormat(OUTPUT_SAMPLE_RATE.toFloat(), 16, 1, true, false)
        val info = DataLine.Info(SourceDataLine::class.java, format)
        if (!AudioSystem.isLineSupported(info)) {
            throw IllegalStateException("No compatible audio output device was found on this system.")
        }
        val line = AudioSystem.getLine(info) as SourceDataLine
        line.open(format, maxOf(OUTPUT_SAMPLE_RATE * 2, 16_384))
        line.start()
        return line
    }

    private suspend fun stopExistingCallInternal() {
        val prevJob = activeCallJob
        activeCallJob = null
        releaseAudioResourcesInternal()
        runCatching { activePlaybackChannel?.close() }
        activePlaybackChannel = null
        runCatching { activeOutgoingChannel?.close() }
        activeOutgoingChannel = null
        runCatching { activeWsClient?.close() }
        activeWsClient = null
        prevJob?.cancel()
        runCatching { prevJob?.join() }
    }

    private fun releaseAudioResourcesInternal() {
        runCatching { activeMicLine?.stop() }
        runCatching { activeMicLine?.close() }
        activeMicLine = null

        runCatching { activeSpeakerLine?.stop() }
        runCatching { activeSpeakerLine?.flush() }
        runCatching { activeSpeakerLine?.close() }
        activeSpeakerLine = null
    }

    private fun computePcm16Rms(pcmBytes: ByteArray, length: Int = pcmBytes.size): Double {
        val sampleCount = length / 2
        if (sampleCount <= 0) return 0.0
        var sumSquares = 0.0
        for (i in 0 until sampleCount) {
            val low = pcmBytes[i * 2].toInt() and 0xFF
            val high = pcmBytes[i * 2 + 1].toInt()
            val sample = (high shl 8) or low
            sumSquares += sample.toLong() * sample.toLong()
        }
        return sqrt(sumSquares / sampleCount)
    }

    private fun scalePcm16(pcmBytes: ByteArray, gain: Float): ByteArray {
        if (gain == 1f) return pcmBytes
        val out = ByteArray(pcmBytes.size)
        val sampleCount = pcmBytes.size / 2
        for (i in 0 until sampleCount) {
            val low = pcmBytes[i * 2].toInt() and 0xFF
            val high = pcmBytes[i * 2 + 1].toInt()
            val sample = (high shl 8) or low
            val scaled = (sample * gain).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            out[i * 2] = (scaled and 0xFF).toByte()
            out[i * 2 + 1] = ((scaled shr 8) and 0xFF).toByte()
        }
        return out
    }

    private fun updateSpeakingRms(pcmBytes: ByteArray) {
        val rms = computePcm16Rms(pcmBytes)
        if (rms <= 0.0) return
        val normRms = (rms / 8500.0).coerceIn(0.0, 1.0).toFloat()
        lastVolume = lastVolume * 0.35f + normRms * 0.65f
        val speakingNow = lastVolume > 0.025f
        _status.value = _status.value.copy(
            audioVolume = lastVolume,
            isSpeaking = speakingNow,
            statusLabel = when {
                speakingNow -> if (isMutedFlag) "Speaking (Mic Muted)" else "Speaking..."
                else -> _status.value.statusLabel
            }
        )
    }

    private fun appendOrCoalesceTranscript(isUser: Boolean, chunkText: String) {
        val text = chunkText.trim()
        if (text.isBlank()) return
        if (lastTranscriptIsUser == isUser && liveTranscripts.isNotEmpty()) {
            val last = liveTranscripts.last()
            val joined = if (last.text.endsWith(" ") || text.startsWith(" ") || isJapaneseChar(text.first())) {
                "${last.text}$text"
            } else {
                "${last.text} $text"
            }
            liveTranscripts[liveTranscripts.lastIndex] = last.copy(text = joined)
        } else {
            lastTranscriptIsUser = isUser
            liveTranscripts.add(
                SpeakTranscriptMessage(
                    id = UUID.randomUUID().toString(),
                    isUser = isUser,
                    text = text
                )
            )
            if (liveTranscripts.size > 16) {
                liveTranscripts.removeAt(0)
            }
        }
        _status.value = _status.value.copy(transcripts = liveTranscripts.toList())
    }

    private fun isJapaneseChar(c: Char): Boolean {
        val code = c.code
        return code in 0x3040..0x30FF || code in 0x4E00..0x9FFF || code in 0x3000..0x303F
    }

    private fun drainChannel(channel: Channel<ByteArray>?) {
        if (channel == null) return
        while (channel.tryReceive().isSuccess) {
            // drain queued audio chunks cleanly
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
        voiceName: String,
        includeOptionalLatencyFields: Boolean
    ): String {
        val normalizedModel = if (model.startsWith("models/")) model else "models/$model"
        return buildJsonObject {
            putJsonObject("setup") {
                put("model", normalizedModel)
                putJsonObject("generationConfig") {
                    putJsonArray("responseModalities") {
                        add(JsonPrimitive("AUDIO"))
                    }
                    if (includeOptionalLatencyFields) {
                        putJsonObject("thinkingConfig") {
                            put("thinkingBudget", 0)
                        }
                    }
                    putJsonObject("speechConfig") {
                        putJsonObject("voiceConfig") {
                            putJsonObject("prebuiltVoiceConfig") {
                                put("voiceName", voiceName)
                            }
                        }
                    }
                }
                if (includeOptionalLatencyFields) {
                    putJsonObject("inputAudioTranscription") {}
                    putJsonObject("outputAudioTranscription") {}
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
                                        add(JsonPrimitive("emotion"))
                                    }
                                }
                            })
                            add(buildJsonObject {
                                put("name", "remember_fact")
                                put("description", "Automatically save an important fact learned about the user during conversation.")
                                putJsonObject("parameters") {
                                    put("type", "OBJECT")
                                    putJsonObject("properties") {
                                        putJsonObject("category") {
                                            put("type", "STRING")
                                            put("description", "Category: Name, JLPT Level, Hobby, Goal, Preference, Repeated Mistake")
                                        }
                                        putJsonObject("value") {
                                            put("type", "STRING")
                                            put("description", "Specific concise detail to remember")
                                        }
                                    }
                                    putJsonArray("required") {
                                        add(JsonPrimitive("category"))
                                        add(JsonPrimitive("value"))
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
                                        "こんにちは！会話を始めましょう。あなたのキャラクターらしく短く元気に挨拶して話しかけてください。"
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

    private fun Frame.extractTextOrNull(): String? = when (this) {
        is Frame.Text -> readText()
        is Frame.Binary -> readBytes().decodeToString()
        else -> null
    }

    private fun extractServerErrorMessage(obj: JsonObject): String? {
        val errorObj = obj["error"]?.jsonObject ?: return null
        return errorObj["message"]?.jsonPrimitive?.contentOrNull
            ?: errorObj["status"]?.jsonPrimitive?.contentOrNull
            ?: "Voice server returned an error."
    }

}
