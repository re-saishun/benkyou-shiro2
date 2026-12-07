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
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.NoiseSuppressor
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
import ua.syt0r.kanji.core.speak.CharacterVoicePreset
import ua.syt0r.kanji.core.speak.KokoroModelState
import ua.syt0r.kanji.core.speak.SpeakCallConnectionState
import ua.syt0r.kanji.core.speak.SpeakCharacter
import ua.syt0r.kanji.core.speak.SpeakConversationMode
import ua.syt0r.kanji.core.speak.SpeakTranscriptMessage
import ua.syt0r.kanji.core.speak.SpeakVoiceCallBridge
import ua.syt0r.kanji.core.speak.SpeakVoiceCallStatus
import ua.syt0r.kanji.core.supabase.SupabaseAuthState
import ua.syt0r.kanji.core.supabase.SupabaseService
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

private const val TAG = "SupabaseLiveVoiceCall"
private const val INPUT_SAMPLE_RATE = 16_000
private const val OUTPUT_SAMPLE_RATE = 24_000
private const val MIC_PCM_CHUNK_BYTES = 4096 // 2048 samples * 2 bytes/sample (16-bit mono)
private const val DEFAULT_GEMINI_LIVE_MODEL = "models/gemini-2.5-flash-native-audio-preview-12-2025"

private data class LiveSessionToken(
    val token: String,
    val model: String,
    val endpoint: String
)

class SupabaseLiveVoiceCallBridge(
    private val context: Context,
    private val supabaseService: SupabaseService,
    private val networkClients: NetworkClients,
    private val engineFactory: HttpClientEngineFactory<*>,
    private val kokoroEngine: AndroidKokoroTtsEngine
) : SpeakVoiceCallBridge {

    override val isSupported: Boolean = true

    private val lifecycleMutex = Mutex()
    private val bridgeExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e(TAG, "Uncaught coroutine exception in Speak bridge", throwable)
    }
    private val bridgeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + bridgeExceptionHandler)
    private val json = Json { ignoreUnknownKeys = true }

    private val _status = MutableStateFlow(SpeakVoiceCallStatus())
    override val status: StateFlow<SpeakVoiceCallStatus> = _status

    override val kokoroState: StateFlow<KokoroModelState> = kokoroEngine.state

    private val _learnedFacts = MutableSharedFlow<Pair<String, String>>(extraBufferCapacity = 32)
    override val learnedFacts: Flow<Pair<String, String>> = _learnedFacts

    private val hybridGroqRunner = HybridGroqVoiceRunner(
        context = context,
        httpClient = networkClients.unauthenticatedClient,
        supabaseService = supabaseService,
        kokoroEngine = kokoroEngine,
        parentScope = bridgeScope,
        statusFlow = _status,
        onFactLearned = { category, value ->
            _learnedFacts.tryEmit(category to value)
        }
    )

    @Volatile
    private var activeMode: SpeakConversationMode = SpeakConversationMode.LiveGemini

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

    private val serverTurnComplete = AtomicBoolean(false)
    private val isFadingOutTrack = AtomicBoolean(false)
    private val totalFramesWritten = AtomicLong(0L)

    private var activeCallJob: Job? = null
    private var activeWsClient: HttpClient? = null
    private var activeAudioRecord: AudioRecord? = null
    private var activeAudioTrack: AudioTrack? = null
    private var activeAec: AcousticEchoCanceler? = null
    private var activeNs: NoiseSuppressor? = null
    private var activeAgc: AutomaticGainControl? = null
    private var activeLoudnessEnhancer: LoudnessEnhancer? = null
    private var activePlaybackChannel: Channel<ByteArray>? = null
    private var activeOutgoingChannel: Channel<String>? = null

    private val liveTranscripts = mutableListOf<SpeakTranscriptMessage>()
    private var lastTranscriptIsUser: Boolean? = null

    @SuppressLint("MissingPermission")
    override suspend fun startCall(
        mode: SpeakConversationMode,
        systemPrompt: String,
        voicePreset: CharacterVoicePreset,
        voiceName: String,
        character: SpeakCharacter,
        memoryEnabled: Boolean,
        existingFactsSummary: String,
        customApiUrl: String,
        customApiKey: String,
        groqApiKey: String,
        groqModelId: String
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
                    errorMessage = "Izin mikrofon diperlukan untuk percakapan suara."
                )
                return
            }

            // Always tear down previous mode/resources first so RAM stays clean & mic never conflicts
            stopExistingCallInternal()
            activeMode = mode
            activeMemoryEnabled = memoryEnabled
            userRequestedStop = false
            isMutedFlag = false
            isListenHoldFlag = false
            currentMood = 0
            liveTranscripts.clear()
            lastTranscriptIsUser = null

            if (mode == SpeakConversationMode.HybridGroq) {
                hybridGroqRunner.start(
                    groqApiKey = groqApiKey,
                    modelId = groqModelId,
                    character = character,
                    voicePreset = voicePreset,
                    tutorContextPrompt = systemPrompt,
                    memoryEnabled = memoryEnabled,
                    existingFactsSummary = existingFactsSummary,
                    geminiApiKey = customApiKey
                )
                handshakeSignal.complete(Unit)
                return
            }

            val hasCustomConfig = customApiKey.isNotBlank() || customApiUrl.isNotBlank()
            if (!hasCustomConfig && supabaseService.state.value !is SupabaseAuthState.SignedIn) {
                _status.value = SpeakVoiceCallStatus(
                    connectionState = SpeakCallConnectionState.Error,
                    errorMessage = "Silakan login akun terlebih dahulu, atau masukkan API Key Gemini di Speak Settings -> API."
                )
                return
            }

            _status.value = SpeakVoiceCallStatus(
                connectionState = SpeakCallConnectionState.Connecting,
                isMuted = false,
                errorMessage = null,
                currentMood = 0,
                statusLabel = "Menghubungkan Gemini Live..."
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
        if (activeMode == SpeakConversationMode.HybridGroq) {
            hybridGroqRunner.toggleMute()
            return
        }
        val nextMuted = !current.isMuted
        isMutedFlag = nextMuted
        // Muting ONLY suppresses user mic input so AI cannot hear or be interrupted; AI keeps finishing its speech/turn!
        _status.value = current.copy(
            isMuted = nextMuted,
            statusLabel = when {
                isListenHoldFlag -> "Mendengarkan penuh..."
                current.isSpeaking -> if (nextMuted) "Berbicara (Mic Mute)" else "Berbicara..."
                nextMuted -> "Mic Mute • AI Aktif"
                else -> "Mendengarkan..."
            }
        )
    }

    override suspend fun setListenHold(hold: Boolean) {
        if (_status.value.connectionState != SpeakCallConnectionState.Live) return
        if (activeMode == SpeakConversationMode.HybridGroq) {
            hybridGroqRunner.setListenHold(hold)
            return
        }
        val wasHeld = isListenHoldFlag
        isListenHoldFlag = hold
        if (hold) {
            // Press-and-hold: smoothly interrupt AI if speaking and open mic fully even if muted
            if (_status.value.isSpeaking) {
                interruptPlayback()
            }
            _status.value = _status.value.copy(
                detectedEmotion = "encouraging",
                statusLabel = "Mendengarkan penuh..."
            )
        } else if (wasHeld) {
            // If user had Mute enabled, send a brief silence tail so server VAD closes turn promptly after release
            if (isMutedFlag) {
                val silentB64 = Base64.encodeToString(ByteArray(MIC_PCM_CHUNK_BYTES), Base64.NO_WRAP)
                repeat(4) {
                    activeOutgoingChannel?.trySend(buildAudioChunkPayload(silentB64))
                }
            }
            val current = _status.value
            _status.value = current.copy(
                detectedEmotion = "neutral",
                statusLabel = when {
                    current.isSpeaking -> if (isMutedFlag) "Berbicara (Mic Mute)" else "Berbicara..."
                    isMutedFlag -> "Mic Mute • AI Aktif"
                    else -> "Mendengarkan..."
                }
            )
        }
    }

    override suspend fun interruptPlayback() {
        if (activeMode == SpeakConversationMode.HybridGroq) {
            hybridGroqRunner.interruptPlayback()
            return
        }
        gracefulFadeAndFlushLiveTrack()
    }

    override suspend fun downloadKokoroModel() {
        kokoroEngine.ensureDownloaded()
    }

    override suspend fun deleteKokoroModel() {
        kokoroEngine.deleteModel()
    }

    private suspend fun gracefulFadeAndFlushLiveTrack() {
        drainChannel(activePlaybackChannel)
        serverTurnComplete.set(false)
        totalFramesWritten.set(0L)
        lastVolume = 0f

        _status.value = _status.value.copy(
            audioVolume = 0f,
            isSpeaking = false,
            detectedEmotion = if (isListenHoldFlag) "encouraging" else "surprised",
            statusLabel = when {
                isListenHoldFlag -> "Mendengarkan penuh..."
                isMutedFlag -> "Mic Mute • AI Aktif"
                else -> "Mendengarkan..."
            }
        )

        val track = activeAudioTrack ?: return
        if (isFadingOutTrack.compareAndSet(false, true)) {
            try {
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    val maxVol = AudioTrack.getMaxVolume()
                    val ramp = floatArrayOf(0.62f, 0.26f, 0.05f, 0f)
                    for (factor in ramp) {
                        runCatching { track.setVolume(maxVol * factor) }
                        delay(30L)
                    }
                    runCatching {
                        track.pause()
                        track.flush()
                        track.setVolume(maxVol)
                        track.play()
                    }
                }
            } finally {
                isFadingOutTrack.set(false)
            }
        }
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
                                    Log.w(TAG, "Primary Live setup rejected ($errMsg), retrying minimal setup")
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

                    val audioTrack = createAndStartAudioTrack()
                    val audioRecord = createAndStartAudioRecord()
                    activeAudioTrack = audioTrack
                    activeAudioRecord = audioRecord

                    _status.value = SpeakVoiceCallStatus(
                        connectionState = SpeakCallConnectionState.Live,
                        isMuted = false,
                        errorMessage = null,
                        statusLabel = "Mendengarkan...",
                        transcripts = emptyList()
                    )
                    handshakeSignal.complete(Unit)

                    outgoing.send(buildGreetingPayload())

                    // Jitter-tolerant continuous audio playback coroutine that drains hardware buffer cleanly
                    val playbackJob = launch(Dispatchers.IO) {
                        var isPlayingBurst = false
                        val silenceFrameBytes = ByteArray(MIC_PCM_CHUNK_BYTES)
                        while (isActive && !userRequestedStop) {
                            val timeoutMs = if (serverTurnComplete.get()) 280L else 950L
                            val chunk = withTimeoutOrNull(timeoutMs) {
                                playbackChannel.receive()
                            }
                            if (chunk == null) {
                                if (isPlayingBurst) {
                                    // Wait until hardware playbackHead catches up so final syllables never cut off
                                    val written = totalFramesWritten.get()
                                    if (written > 0L) {
                                        val headDeadline = System.currentTimeMillis() + 1_200L
                                        while (isActive && !userRequestedStop && !isFadingOutTrack.get() &&
                                            playbackChannel.isEmpty && System.currentTimeMillis() < headDeadline
                                        ) {
                                            val head = runCatching {
                                                audioTrack.playbackHeadPosition.toLong() and 0xFFFFFFFFL
                                            }.getOrDefault(written)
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
                                            isListenHoldFlag -> "Mendengarkan penuh..."
                                            isMutedFlag -> "Mic Mute • AI Aktif"
                                            else -> "Mendengarkan..."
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
                                delay(45L) // small initial jitter cushion at burst start only
                            }

                            if (!userRequestedStop && !isFadingOutTrack.get()) {
                                val boosted = boostPcm16(chunk, gain = 2.6f)
                                val writtenBytes = runCatching {
                                    audioTrack.write(boosted, 0, boosted.size)
                                }.getOrDefault(0)
                                if (writtenBytes > 0) {
                                    totalFramesWritten.addAndGet(writtenBytes / 2L)
                                }
                                updateSpeakingRms(chunk)
                            }
                        }
                        @Suppress("UNUSED_EXPRESSION")
                        silenceFrameBytes.size
                    }

                    // Compact 16kHz mono PCM capture loop (4096 bytes = 2048 samples per chunk)
                    val micJob = launch(Dispatchers.IO) {
                        val buffer = ByteArray(MIC_PCM_CHUNK_BYTES)
                        val silentFrame = ByteArray(MIC_PCM_CHUNK_BYTES)
                        while (isActive && !userRequestedStop) {
                            val bytesRead = audioRecord.read(buffer, 0, buffer.size)
                            if (bytesRead <= 0) continue

                            val allowMic = !isMutedFlag || isListenHoldFlag
                            if (!allowMic) continue

                            // Prevent loud speaker bleed from false-triggering Gemini server VAD mid-sentence
                            val shouldEchoGate = _status.value.isSpeaking && !isListenHoldFlag
                            val bytesToSend = if (shouldEchoGate) {
                                val micRms = computePcm16Rms(buffer, bytesRead)
                                if (micRms < 550.0) silentFrame else buffer
                            } else {
                                buffer
                            }
                            val sendLen = if (bytesToSend === silentFrame) bytesRead else bytesRead
                            val encoded = Base64.encodeToString(bytesToSend, 0, sendLen, Base64.NO_WRAP)
                            outgoing.trySend(buildAudioChunkPayload(encoded))
                        }
                    }

                    try {
                        for (frame in incoming) {
                            when (frame) {
                                is Frame.Text, is Frame.Binary -> {
                                    val text = frame.extractTextOrNull() ?: continue
                                    handleIncomingJson(text, audioTrack, playbackChannel, outgoing)
                                }
                                is Frame.Close -> break
                                else -> Unit
                            }
                        }

                        if (!userRequestedStop) {
                            val reason = closeReason.await()
                            val msg = reason?.message?.takeIf { it.isNotBlank() }
                                ?: "Koneksi suara live terputus (${reason?.code ?: CloseReason.Codes.NORMAL.code})."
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
            Log.w(TAG, "Voice call connection timed out", e)
            _status.value = SpeakVoiceCallStatus(
                connectionState = SpeakCallConnectionState.Error,
                isMuted = false,
                errorMessage = "Koneksi suara habis waktu. Silakan coba lagi.",
                transcripts = liveTranscripts.toList()
            )
        } catch (e: Exception) {
            Log.e(TAG, "Live voice call error", e)
            if (!userRequestedStop) {
                _status.value = SpeakVoiceCallStatus(
                    connectionState = SpeakCallConnectionState.Error,
                    isMuted = false,
                    errorMessage = e.message ?: "Gagal menghubungkan panggilan suara live.",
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
            "Supabase belum dikonfigurasi. Login akun terlebih dahulu, atau masukkan API Key Gemini di Speak Settings -> API."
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
                parsedError ?: "Gagal memulai sesi suara live (HTTP ${response.status.value})"
            )
        }

        val root = json.decodeFromString<JsonObject>(raw)
        val ephemeralToken = root["token"]?.jsonPrimitive?.contentOrNull
            ?: throw IllegalStateException("Respons sesi suara tidak memiliki ephemeral token.")
        val model = root["model"]?.jsonPrimitive?.contentOrNull
            ?: DEFAULT_GEMINI_LIVE_MODEL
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
                .replace(Regex("\\[(giggle|laugh|sigh|excited|whisper|gasp)\\]", RegexOption.IGNORE_CASE), "")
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
                gracefulFadeAndFlushLiveTrack()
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
                val pcmBytes = runCatching { Base64.decode(dataBase64, Base64.DEFAULT) }.getOrNull()
                    ?: return@forEach
                if (pcmBytes.isNotEmpty() && !userRequestedStop) {
                    serverTurnComplete.set(false)
                    playbackChannel.trySend(pcmBytes)
                }
            }
        }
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
        return kotlin.math.sqrt(sumSquares / sampleCount)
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
                speakingNow -> if (isMutedFlag) "Berbicara (Mic Mute)" else "Berbicara..."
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
        _status.value = _status.value.copy(
            transcripts = liveTranscripts.toList()
        )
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

    @SuppressLint("MissingPermission")
    private fun createAndStartAudioRecord(): AudioRecord {
        val minBuf = AudioRecord.getMinBufferSize(
            INPUT_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(MIC_PCM_CHUNK_BYTES)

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
        if (NoiseSuppressor.isAvailable()) {
            runCatching {
                activeNs = NoiseSuppressor.create(record.audioSessionId)?.apply {
                    enabled = true
                }
            }
        }
        if (AutomaticGainControl.isAvailable()) {
            runCatching {
                activeAgc = AutomaticGainControl.create(record.audioSessionId)?.apply {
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

        // USAGE_MEDIA routes full-bandwidth 24kHz audio to the main speaker instead of tinny earpiece gain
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
                    .setSampleRate(OUTPUT_SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(maxOf(minBuf * 8, OUTPUT_SAMPLE_RATE * 2))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        check(track.state == AudioTrack.STATE_INITIALIZED) {
            "Failed to initialize speaker AudioTrack"
        }
        runCatching { track.setVolume(AudioTrack.getMaxVolume()) }
        runCatching {
            activeLoudnessEnhancer?.release()
            activeLoudnessEnhancer = LoudnessEnhancer(track.audioSessionId).apply {
                setTargetGain(800) // +8 dB speech loudness boost with hardware DRC limiter
                enabled = true
            }
        }
        track.play()
        return track
    }

    private fun boostPcm16(src: ByteArray, gain: Float): ByteArray {
        val sampleCount = src.size / 2
        if (sampleCount <= 0) return src
        val out = ByteArray(sampleCount * 2)
        val threshold = 0.72f
        val headroom = 1f - threshold
        for (i in 0 until sampleCount) {
            val lo = src[i * 2].toInt() and 0xFF
            val hi = src[i * 2 + 1].toInt()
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

    private fun stopExistingCallInternal() {
        hybridGroqRunner.stop()
        activeCallJob?.cancel()
        activeCallJob = null
        activePlaybackChannel?.close()
        activePlaybackChannel = null
        releaseAudioResourcesInternal()
        runCatching { activeWsClient?.close() }
        activeWsClient = null
    }

    private fun releaseAudioResourcesInternal() {
        lastVolume = 0f
        _status.value = _status.value.copy(audioVolume = 0f, isSpeaking = false)

        runCatching { activeLoudnessEnhancer?.release() }
        activeLoudnessEnhancer = null
        runCatching { activeAec?.release() }
        activeAec = null
        runCatching { activeNs?.release() }
        activeNs = null
        runCatching { activeAgc?.release() }
        activeAgc = null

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
