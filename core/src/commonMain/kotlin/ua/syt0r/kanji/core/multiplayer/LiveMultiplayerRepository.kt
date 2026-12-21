package ua.syt0r.kanji.core.multiplayer

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.encodeURLParameter
import io.ktor.http.isSuccess
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.Month
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import ua.syt0r.kanji.core.NetworkClients
import ua.syt0r.kanji.core.security.SecureStorage
import ua.syt0r.kanji.core.supabase.SupabaseRuntimeConfig
import ua.syt0r.kanji.core.supabase.SupabaseService
import ua.syt0r.kanji.core.user_data.preferences.PreferencesContract
import kotlin.random.Random

interface LiveMultiplayerRepository {
    suspend fun getOrCreateClientId(): String
    suspend fun getSavedDisplayName(): String
    suspend fun saveDisplayName(name: String)

    suspend fun createRoom(
        config: LiveTestSetupConfig,
        questions: List<LiveQuestion>,
        hostPlays: Boolean,
        hostNickname: String
    ): Result<LiveRoomRpcResult>

    suspend fun setHostParticipation(
        roomId: String,
        hostPlays: Boolean,
        hostNickname: String
    ): Result<LiveRoomRpcResult>

    suspend fun joinRoom(
        code: String,
        nickname: String
    ): Result<LiveRoomRpcResult>

    suspend fun advanceRoom(
        roomId: String,
        nextStatus: LiveRoomStatus,
        nextIndex: Int? = null
    ): Result<LiveRoom>

    suspend fun submitAnswer(
        roomId: String,
        participantId: String,
        questionIndex: Int,
        answerText: String,
        isCorrect: Boolean,
        responseMs: Int
    ): Result<LiveAnswer>

    suspend fun versusRevealCard(
        roomId: String,
        participantId: String
    ): Result<LiveRoom>

    suspend fun versusGradeTurn(
        roomId: String,
        participantId: String,
        rating: LiveRating
    ): Result<LiveRoom>

    suspend fun fetchRoomBundle(roomId: String): Result<LiveRoomBundle>

    fun observeRoomBundle(roomId: String): Flow<LiveRoomBundle>

    fun buildShareLink(code: String): String
}

class DefaultLiveMultiplayerRepository(
    private val supabaseService: SupabaseService,
    private val networkClients: NetworkClients,
    private val httpClientEngineFactory: HttpClientEngineFactory<*>,
    private val secureStorage: SecureStorage,
    private val appPreferences: PreferencesContract.AppPreferences
) : LiveMultiplayerRepository {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val clientIdMutex = Mutex()
    private var cachedClientId: String? = null
    private val questionsCacheMutex = Mutex()
    private val cachedRoomQuestions = mutableMapOf<String, List<LiveQuestion>>()
    private val clockOffsetMutex = Mutex()
    private val cachedClockOffsetMs = mutableMapOf<String, Long>()

    @Serializable
    private data class LiveRoomMeta(
        val id: String,
        val code: String,
        @SerialName("room_name") val roomName: String,
        @SerialName("host_client_id") val hostClientId: String,
        val category: String,
        @SerialName("sub_mode") val subMode: String,
        val status: String,
        @SerialName("host_plays") val hostPlays: Boolean = false,
        @SerialName("timer_seconds") val timerSeconds: Int = 20,
        @SerialName("current_index") val currentIndex: Int = 0,
        @SerialName("question_started_at") val questionStartedAt: String? = null,
        @SerialName("versus_state") val versusState: LiveVersusState? = null,
        val settings: JsonObject? = null,
        @SerialName("updated_at") val updatedAt: String? = null
    ) {
        fun toLiveRoom(questions: List<LiveQuestion>): LiveRoom = LiveRoom(
            id = id,
            code = code,
            roomName = roomName,
            hostClientId = hostClientId,
            category = category,
            subMode = subMode,
            status = status,
            hostPlays = hostPlays,
            timerSeconds = timerSeconds,
            currentIndex = currentIndex,
            questionStartedAt = questionStartedAt,
            questions = questions,
            versusState = versusState,
            settings = settings,
            updatedAt = updatedAt
        )
    }

    override suspend fun getOrCreateClientId(): String {
        cachedClientId?.let { return it }
        return clientIdMutex.withLock {
            cachedClientId?.let { return@withLock it }
            val existing = secureStorage.read(CLIENT_ID_KEY)?.takeIf { it.isNotBlank() }
            if (existing != null) {
                cachedClientId = existing
                return@withLock existing
            }
            val generated = buildString {
                append("android-")
                val alphabet = "0123456789abcdef"
                repeat(24) { append(alphabet[Random.nextInt(alphabet.length)]) }
            }
            secureStorage.write(CLIENT_ID_KEY, generated)
            cachedClientId = generated
            generated
        }
    }

    override suspend fun getSavedDisplayName(): String {
        return appPreferences.userDisplayName.get().trim()
    }

    override suspend fun saveDisplayName(name: String) {
        val cleaned = name.trim().take(24)
        if (cleaned.isNotEmpty()) {
            appPreferences.userDisplayName.set(cleaned)
        }
    }

    override fun buildShareLink(code: String): String {
        return "$WEB_GUEST_BASE_URL?code=${code.trim().uppercase()}"
    }

    private fun requireConfig(): SupabaseRuntimeConfig {
        val cfg = supabaseService.runtimeConfig.value
        check(cfg.isConfigured) { "Supabase is not configured. Open Settings -> Account first." }
        return cfg
    }

    private suspend inline fun <reified T> callRpc(
        fnName: String,
        payload: JsonObject
    ): Result<T> = runCatching {
        val cfg = requireConfig()
        val response = networkClients.unauthenticatedClient.post("${cfg.url}/rest/v1/rpc/$fnName") {
            header("apikey", cfg.anonKey)
            header(HttpHeaders.Authorization, "Bearer ${cfg.anonKey}")
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(payload))
        }
        val bodyText = response.bodyAsText()
        if (!response.status.isSuccess()) {
            throw IllegalStateException(extractSupabaseError(response, bodyText))
        }
        json.decodeFromString<T>(bodyText)
    }

    override suspend fun createRoom(
        config: LiveTestSetupConfig,
        questions: List<LiveQuestion>,
        hostPlays: Boolean,
        hostNickname: String
    ): Result<LiveRoomRpcResult> {
        val clientId = getOrCreateClientId()
        if (hostNickname.isNotBlank()) saveDisplayName(hostNickname)
        val payload = buildJsonObject {
            put("p_room_name", config.roomName.trim())
            put("p_host_client_id", clientId)
            put("p_category", config.category.apiValue)
            put("p_sub_mode", config.subMode.apiValue)
            put("p_host_plays", hostPlays)
            put("p_host_nickname", hostNickname.trim().ifBlank { "Host" })
            put("p_timer_seconds", config.timerSeconds)
            put("p_questions", json.encodeToJsonElement(questions))
            put("p_settings", buildJsonObject {
                put("vocabPromptMode", config.vocabPromptMode.apiValue)
                put("vocabAnswerMode", config.vocabAnswerMode.apiValue)
                put("letterQuestionMode", config.letterQuestionMode.apiValue)
                put("letterAnswerMode", config.letterAnswerMode.apiValue)
                put("shuffle", config.shuffle)
                put("showMeaning", config.showMeaning)
                put("showKanaReading", config.showKanaReading)
                put("useRomajiForKanaWords", config.useRomajiForKanaWords)
            })
        }
        return callRpc("create_live_room", payload)
    }

    override suspend fun setHostParticipation(
        roomId: String,
        hostPlays: Boolean,
        hostNickname: String
    ): Result<LiveRoomRpcResult> {
        val clientId = getOrCreateClientId()
        if (hostNickname.isNotBlank()) saveDisplayName(hostNickname)
        val payload = buildJsonObject {
            put("p_room_id", roomId)
            put("p_host_client_id", clientId)
            put("p_host_plays", hostPlays)
            put("p_host_nickname", hostNickname.trim().ifBlank { "Host" })
        }
        return callRpc("set_live_host_participation", payload)
    }

    override suspend fun joinRoom(
        code: String,
        nickname: String
    ): Result<LiveRoomRpcResult> {
        val clientId = getOrCreateClientId()
        val cleanNick = nickname.trim().take(24)
        if (cleanNick.isNotEmpty()) saveDisplayName(cleanNick)
        val payload = buildJsonObject {
            put("p_code", code.trim().uppercase())
            put("p_client_id", clientId)
            put("p_nickname", cleanNick)
            put("p_platform", "android")
        }
        return callRpc("join_live_room", payload)
    }

    override suspend fun advanceRoom(
        roomId: String,
        nextStatus: LiveRoomStatus,
        nextIndex: Int?
    ): Result<LiveRoom> {
        val clientId = getOrCreateClientId()
        val payload = buildJsonObject {
            put("p_room_id", roomId)
            put("p_host_client_id", clientId)
            put("p_next_status", nextStatus.apiValue)
            if (nextIndex != null) {
                put("p_next_index", nextIndex)
            } else {
                put("p_next_index", JsonPrimitive(null as String?))
            }
        }
        return callRpc("advance_live_room", payload)
    }

    override suspend fun submitAnswer(
        roomId: String,
        participantId: String,
        questionIndex: Int,
        answerText: String,
        isCorrect: Boolean,
        responseMs: Int
    ): Result<LiveAnswer> {
        val payload = buildJsonObject {
            put("p_room_id", roomId)
            put("p_participant_id", participantId)
            put("p_question_index", questionIndex)
            put("p_answer_payload", buildJsonObject {
                put("answer", answerText)
            })
            put("p_is_correct", isCorrect)
            put("p_response_ms", responseMs.coerceAtLeast(0))
        }
        return callRpc("submit_live_answer", payload)
    }

    override suspend fun versusRevealCard(
        roomId: String,
        participantId: String
    ): Result<LiveRoom> {
        val payload = buildJsonObject {
            put("p_room_id", roomId)
            put("p_participant_id", participantId)
        }
        return callRpc("versus_reveal_card", payload)
    }

    override suspend fun versusGradeTurn(
        roomId: String,
        participantId: String,
        rating: LiveRating
    ): Result<LiveRoom> {
        val payload = buildJsonObject {
            put("p_room_id", roomId)
            put("p_participant_id", participantId)
            put("p_rating", rating.apiValue)
        }
        return callRpc("versus_grade_turn", payload)
    }

    override suspend fun fetchRoomBundle(roomId: String): Result<LiveRoomBundle> = runCatching {
        val cfg = requireConfig()
        val clientId = getOrCreateClientId()
        val encodedRoomId = roomId.encodeURLParameter()
        val cachedQuestions = questionsCacheMutex.withLock { cachedRoomQuestions[roomId] }
        val roomSelect = if (cachedQuestions != null) LIGHT_ROOM_SELECT else "*"

        coroutineScope {
            val roomDeferred = async(Dispatchers.IO) {
                val roomResp = networkClients.unauthenticatedClient.get(
                    "${cfg.url}/rest/v1/live_rooms?id=eq.$encodedRoomId&select=$roomSelect"
                ) {
                    header("apikey", cfg.anonKey)
                    header(HttpHeaders.Authorization, "Bearer ${cfg.anonKey}")
                }
                val roomBody = roomResp.bodyAsText()
                if (!roomResp.status.isSuccess()) {
                    throw IllegalStateException(extractSupabaseError(roomResp, roomBody))
                }
                val room = if (cachedQuestions != null) {
                    val meta = json.decodeFromString<List<LiveRoomMeta>>(roomBody).firstOrNull()
                        ?: throw IllegalStateException("Live room not found")
                    meta.toLiveRoom(cachedQuestions)
                } else {
                    val fullRoom = json.decodeFromString<List<LiveRoom>>(roomBody).firstOrNull()
                        ?: throw IllegalStateException("Live room not found")
                    questionsCacheMutex.withLock { cachedRoomQuestions[roomId] = fullRoom.questions }
                    fullRoom
                }
                room to roomResp.headers[HttpHeaders.Date]
            }

            val participantsDeferred = async(Dispatchers.IO) {
                val partResp = networkClients.unauthenticatedClient.get(
                    "${cfg.url}/rest/v1/live_participants?room_id=eq.$encodedRoomId&order=score.desc,joined_at.asc&select=*"
                ) {
                    header("apikey", cfg.anonKey)
                    header(HttpHeaders.Authorization, "Bearer ${cfg.anonKey}")
                }
                val partBody = partResp.bodyAsText()
                if (!partResp.status.isSuccess()) {
                    throw IllegalStateException(extractSupabaseError(partResp, partBody))
                }
                json.decodeFromString<List<LiveParticipant>>(partBody)
            }

            val answersDeferred = async(Dispatchers.IO) {
                val ansResp = networkClients.unauthenticatedClient.get(
                    "${cfg.url}/rest/v1/live_answers?room_id=eq.$encodedRoomId&select=*"
                ) {
                    header("apikey", cfg.anonKey)
                    header(HttpHeaders.Authorization, "Bearer ${cfg.anonKey}")
                }
                val ansBody = ansResp.bodyAsText()
                if (!ansResp.status.isSuccess()) {
                    throw IllegalStateException(extractSupabaseError(ansResp, ansBody))
                }
                json.decodeFromString<List<LiveAnswer>>(ansBody)
            }

            val (room, dateHeader) = roomDeferred.await()
            val participants = participantsDeferred.await()
            val answers = answersDeferred.await()

            val myParticipant = participants.firstOrNull { it.clientId == clientId }
            val serverNow = parseHttpDateHeader(dateHeader)
            val rawOffsetMs = if (serverNow != null) {
                (Clock.System.now() - serverNow).inWholeMilliseconds
            } else {
                null
            }
            val offsetMs = clockOffsetMutex.withLock {
                val prev = cachedClockOffsetMs[roomId]
                val next = when {
                    rawOffsetMs == null -> prev ?: 0L
                    prev == null -> rawOffsetMs
                    kotlin.math.abs(rawOffsetMs - prev) > 8_000L -> rawOffsetMs
                    else -> ((prev * 4L) + rawOffsetMs) / 5L
                }
                cachedClockOffsetMs[roomId] = next
                next
            }

            LiveRoomBundle(
                room = room,
                participants = participants,
                answers = answers,
                myParticipant = myParticipant,
                serverClockOffsetMs = offsetMs
            )
        }
    }

    override fun observeRoomBundle(roomId: String): Flow<LiveRoomBundle> = channelFlow {
        val fetchMutex = Mutex()
        suspend fun emitLatest() {
            fetchMutex.withLock {
                fetchRoomBundle(roomId).onSuccess { send(it) }
            }
        }

        // Initial snapshot immediately
        emitLatest()

        coroutineScope {
            // Resilient polling fallback so poor networks never stall state
            launch(Dispatchers.IO) {
                while (currentCoroutineContext().isActive) {
                    delay(3500L)
                    emitLatest()
                }
            }

            // Realtime Phoenix WebSocket subscription
            launch(Dispatchers.IO) {
                var retryDelay = 1000L
                while (currentCoroutineContext().isActive) {
                    val cfg = supabaseService.runtimeConfig.value
                    if (!cfg.isConfigured) {
                        delay(3000L)
                        continue
                    }
                    val wsUrl = buildRealtimeWsUrl(cfg)
                    val wsClient = HttpClient(httpClientEngineFactory) {
                        install(WebSockets) {
                            pingIntervalMillis = 20_000L
                        }
                    }
                    try {
                        wsClient.webSocket(urlString = wsUrl) {
                            retryDelay = 1000L
                            val topic = "realtime:live-room-$roomId"
                            val joinFrame = buildJsonObject {
                                put("topic", topic)
                                put("event", "phx_join")
                                put("ref", "1")
                                put("payload", buildJsonObject {
                                    put("config", buildJsonObject {
                                        put("postgres_changes", buildJsonArray {
                                            add(buildJsonObject {
                                                put("event", "*")
                                                put("schema", "public")
                                                put("table", "live_rooms")
                                                put("filter", "id=eq.$roomId")
                                            })
                                            add(buildJsonObject {
                                                put("event", "*")
                                                put("schema", "public")
                                                put("table", "live_participants")
                                                put("filter", "room_id=eq.$roomId")
                                            })
                                            add(buildJsonObject {
                                                put("event", "*")
                                                put("schema", "public")
                                                put("table", "live_answers")
                                                put("filter", "room_id=eq.$roomId")
                                            })
                                        })
                                    })
                                    put("access_token", cfg.anonKey)
                                })
                            }
                            send(Frame.Text(json.encodeToString(joinFrame)))

                            val heartbeatJob = launch {
                                var refCounter = 10
                                while (isActive) {
                                    delay(25_000L)
                                    val hb = buildJsonObject {
                                        put("topic", "phoenix")
                                        put("event", "heartbeat")
                                        put("ref", (++refCounter).toString())
                                        put("payload", buildJsonObject {})
                                    }
                                    send(Frame.Text(json.encodeToString(hb)))
                                }
                            }

                            var debounceJob: Job? = null
                            try {
                                for (frame in incoming) {
                                    val text = (frame as? Frame.Text)?.readText() ?: continue
                                    val msg = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
                                        ?: continue
                                    val event = msg["event"]?.jsonPrimitive?.contentOrNull
                                    if (event == "postgres_changes") {
                                        debounceJob?.cancel()
                                        debounceJob = launch {
                                            delay(WS_DEBOUNCE_MS)
                                            emitLatest()
                                        }
                                    }
                                }
                            } finally {
                                debounceJob?.cancel()
                                heartbeatJob.cancel()
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        // Reconnect silently; fallback poller keeps UI synced
                    } finally {
                        runCatching { wsClient.close() }
                    }
                    delay(retryDelay)
                    retryDelay = (retryDelay * 2).coerceAtMost(10_000L)
                }
            }
        }
    }

    private fun buildRealtimeWsUrl(cfg: SupabaseRuntimeConfig): String {
        val base = cfg.url.trim().trimEnd('/')
        val wsBase = when {
            base.startsWith("https://", ignoreCase = true) -> "wss://" + base.removePrefix("https://")
            base.startsWith("http://", ignoreCase = true) -> "ws://" + base.removePrefix("http://")
            else -> "wss://$base"
        }
        return "$wsBase/realtime/v1/websocket?apikey=${cfg.anonKey.encodeURLParameter()}&vsn=1.0.0"
    }

    private fun extractSupabaseError(response: HttpResponse, body: String): String {
        val parsedMsg = runCatching {
            val obj = json.parseToJsonElement(body).jsonObject
            obj["message"]?.jsonPrimitive?.contentOrNull
                ?: obj["error_description"]?.jsonPrimitive?.contentOrNull
                ?: obj["error"]?.jsonPrimitive?.contentOrNull
        }.getOrNull()
        return parsedMsg?.takeIf { it.isNotBlank() }
            ?: "Request failed (HTTP ${response.status.value})"
    }

    private fun parseHttpDateHeader(header: String?): Instant? {
        if (header.isNullOrBlank()) return null
        return runCatching {
            // Format: "Wed, 09 Dec 2026 13:10:00 GMT"
            val parts = header.substringAfter(',').trim().split(' ').filter { it.isNotBlank() }
            if (parts.size < 4) return null
            val day = parts[0].toInt()
            val month = when (parts[1].lowercase()) {
                "jan" -> Month.JANUARY
                "feb" -> Month.FEBRUARY
                "mar" -> Month.MARCH
                "apr" -> Month.APRIL
                "may" -> Month.MAY
                "jun" -> Month.JUNE
                "jul" -> Month.JULY
                "aug" -> Month.AUGUST
                "sep" -> Month.SEPTEMBER
                "oct" -> Month.OCTOBER
                "nov" -> Month.NOVEMBER
                "dec" -> Month.DECEMBER
                else -> return null
            }
            val year = parts[2].toInt()
            val timeParts = parts[3].split(':')
            if (timeParts.size < 3) return null
            LocalDateTime(
                year = year,
                month = month,
                dayOfMonth = day,
                hour = timeParts[0].toInt(),
                minute = timeParts[1].toInt(),
                second = timeParts[2].toInt()
            ).toInstant(TimeZone.UTC)
        }.getOrNull()
    }

    companion object {
        private const val CLIENT_ID_KEY = "live_multiplayer_client_id"
        private const val WEB_GUEST_BASE_URL = "https://re-saishun.github.io/benkyou-shiro2/"
        private const val WS_DEBOUNCE_MS = 120L
        private const val LIGHT_ROOM_SELECT =
            "id,code,room_name,host_client_id,category,sub_mode,status,host_plays,timer_seconds,current_index,question_started_at,versus_state,settings,created_at,updated_at"
    }

}
