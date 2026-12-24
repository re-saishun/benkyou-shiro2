package ua.syt0r.kanji.core.grammar

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import ua.syt0r.kanji.core.user_data.preferences.PreferencesContract

@Serializable
data class GeminiApiUsageEvent(
    val timestampEpochMs: Long,
    val promptTokens: Int = 0,
    val outputTokens: Int = 0,
    val statusCode: Int = 200,
    val model: String = ""
) {
    val totalTokens: Int get() = (promptTokens + outputTokens).coerceAtLeast(0)
}

@Serializable
private data class GeminiApiUsageLog(
    val events: List<GeminiApiUsageEvent> = emptyList()
)

enum class GeminiUsageSafetyLevel {
    Safe,
    Caution,
    NearLimit
}

data class GeminiApiUsageStats(
    val rpmUsed: Int = 0,
    val rpmLimit: Int = DEFAULT_RPM_LIMIT,
    val tpmUsed: Int = 0,
    val tpmLimit: Int = DEFAULT_TPM_LIMIT,
    val rpdUsed: Int = 0,
    val rpdLimit: Int = DEFAULT_RPD_LIMIT,
    val lastRequestEpochMs: Long? = null,
    val lastErrorStatus: Int? = null,
    val totalTokensToday: Int = 0
) {
    val rpmFraction: Float get() = (rpmUsed.toFloat() / rpmLimit.coerceAtLeast(1)).coerceIn(0f, 1f)
    val tpmFraction: Float get() = (tpmUsed.toFloat() / tpmLimit.coerceAtLeast(1)).coerceIn(0f, 1f)
    val rpdFraction: Float get() = (rpdUsed.toFloat() / rpdLimit.coerceAtLeast(1)).coerceIn(0f, 1f)

    val safetyLevel: GeminiUsageSafetyLevel
        get() {
            val maxRatio = maxOf(rpmFraction, tpmFraction, rpdFraction)
            return when {
                lastErrorStatus == 429 || maxRatio >= 0.9f -> GeminiUsageSafetyLevel.NearLimit
                maxRatio >= 0.65f -> GeminiUsageSafetyLevel.Caution
                else -> GeminiUsageSafetyLevel.Safe
            }
        }

    companion object {
        // Reference free-tier limits for Gemini 2.5 Flash
        const val DEFAULT_RPM_LIMIT = 10
        const val DEFAULT_TPM_LIMIT = 250_000
        const val DEFAULT_RPD_LIMIT = 250
    }
}

/**
 * Tracks real Gemini API requests and token counts made from this device so the Learn Settings
 * dialog can show RPM / TPM / RPD safety status.
 */
object GeminiApiUsageTracker {

    private const val ONE_MINUTE_MS = 60_000L
    private const val RETENTION_MS = 48 * 60 * 60_000L

    private val codec = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val _events = MutableStateFlow<List<GeminiApiUsageEvent>>(emptyList())
    private val _stats = MutableStateFlow(GeminiApiUsageStats())
    val stats: StateFlow<GeminiApiUsageStats> = _stats.asStateFlow()

    private var loadedFromPrefs = false

    suspend fun ensureLoaded(appPreferences: PreferencesContract.AppPreferences) {
        if (loadedFromPrefs) {
            refreshStats()
            return
        }
        val raw = runCatching { appPreferences.geminiApiUsageJson.get() }.getOrDefault("")
        val parsed = if (raw.isNotBlank()) {
            runCatching { codec.decodeFromString<GeminiApiUsageLog>(raw).events }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        val now = Clock.System.now().toEpochMilliseconds()
        val pruned = parsed.filter { now - it.timestampEpochMs <= RETENTION_MS }
        val merged = (pruned + _events.value)
            .distinctBy { "${it.timestampEpochMs}_${it.statusCode}_${it.promptTokens}_${it.outputTokens}" }
            .sortedBy { it.timestampEpochMs }
        _events.value = merged
        loadedFromPrefs = true
        refreshStats(now)
    }

    fun refreshStats(nowEpochMs: Long = Clock.System.now().toEpochMilliseconds()) {
        val currentEvents = _events.value.filter { nowEpochMs - it.timestampEpochMs <= RETENTION_MS }
        val timeZone = TimeZone.currentSystemDefault()
        val today = Instant.fromEpochMilliseconds(nowEpochMs).toLocalDateTime(timeZone).date

        val lastMinute = currentEvents.filter { nowEpochMs - it.timestampEpochMs <= ONE_MINUTE_MS }
        val todayEvents = currentEvents.filter {
            Instant.fromEpochMilliseconds(it.timestampEpochMs).toLocalDateTime(timeZone).date == today
        }
        val recentError = currentEvents
            .lastOrNull { nowEpochMs - it.timestampEpochMs <= ONE_MINUTE_MS && it.statusCode == 429 }
            ?.statusCode

        _stats.value = GeminiApiUsageStats(
            rpmUsed = lastMinute.size,
            tpmUsed = lastMinute.sumOf { it.totalTokens },
            rpdUsed = todayEvents.size,
            lastRequestEpochMs = currentEvents.lastOrNull()?.timestampEpochMs,
            lastErrorStatus = recentError,
            totalTokensToday = todayEvents.sumOf { it.totalTokens }
        )
    }

    suspend fun recordFromResponse(
        appPreferences: PreferencesContract.AppPreferences,
        model: String,
        statusCode: Int,
        requestBody: String,
        responseBody: String
    ) {
        ensureLoaded(appPreferences)
        val (promptTokens, outputTokens) = parseTokenCounts(requestBody, responseBody)
        val now = Clock.System.now().toEpochMilliseconds()
        val event = GeminiApiUsageEvent(
            timestampEpochMs = now,
            promptTokens = promptTokens,
            outputTokens = outputTokens,
            statusCode = statusCode,
            model = model
        )
        val updated = (_events.value + event).filter { now - it.timestampEpochMs <= RETENTION_MS }
        _events.value = updated
        refreshStats(now)
        runCatching {
            appPreferences.geminiApiUsageJson.set(codec.encodeToString(GeminiApiUsageLog(updated)))
        }
    }

    private fun parseTokenCounts(requestBody: String, responseBody: String): Pair<Int, Int> {
        val usage = runCatching {
            codec.parseToJsonElement(responseBody).jsonObject["usageMetadata"]?.jsonObject
        }.getOrNull()

        if (usage != null) {
            val prompt = usage["promptTokenCount"]?.jsonPrimitive?.intOrNull ?: 0
            val candidates = usage["candidatesTokenCount"]?.jsonPrimitive?.intOrNull
            val total = usage["totalTokenCount"]?.jsonPrimitive?.intOrNull
            val output = candidates ?: ((total ?: prompt) - prompt).coerceAtLeast(0)
            return prompt.coerceAtLeast(0) to output.coerceAtLeast(0)
        }

        // Conservative fallback when response omits usageMetadata (e.g. error responses)
        val estPrompt = (requestBody.length / 4).coerceAtLeast(1)
        return estPrompt to 0
    }
}
