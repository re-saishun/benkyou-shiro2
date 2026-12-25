package ua.syt0r.kanji.core.jisho

import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import ua.syt0r.kanji.core.NetworkClients
import ua.syt0r.kanji.core.grammar.GeminiApiUsageTracker
import ua.syt0r.kanji.core.user_data.preferences.PreferencesContentLanguage
import ua.syt0r.kanji.core.user_data.preferences.PreferencesContract

@Serializable
data class CustomVocabDetailEntry(
    val lookupKey: String,
    val kanji: String? = null,
    val kana: String,
    val senses: List<JishoWordSense> = emptyList(),
    val language: String = "en",
    val jlpt: List<String> = emptyList(),
    val isCommon: Boolean = false
)

@Serializable
private data class CustomVocabDetailsMap(
    val entries: Map<String, CustomVocabDetailEntry> = emptyMap()
)

@Serializable
private data class TranslatedSensesPayload(
    val senses: List<JishoWordSense> = emptyList()
)

data class SavedJishoDetailResult(
    val entry: CustomVocabDetailEntry,
    val noticeMessage: String? = null
)

object CustomVocabDetailsStore {

    private const val PRIMARY_MODEL = "gemini-2.5-flash"
    private const val FALLBACK_MODEL = "gemini-2.5-flash-lite"

    private val codec = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private fun normalizeKey(raw: String?): String? {
        return raw?.trim()?.takeIf { it.isNotEmpty() }?.lowercase()
    }

    suspend fun find(
        appPreferences: PreferencesContract.AppPreferences,
        kanjiReading: String?,
        kanaReading: String?
    ): CustomVocabDetailEntry? = withContext(Dispatchers.IO) {
        val raw = runCatching { appPreferences.customVocabDetailsJson.get() }.getOrDefault("")
        if (raw.isBlank()) return@withContext null
        val map = runCatching { codec.decodeFromString<CustomVocabDetailsMap>(raw).entries }
            .getOrDefault(emptyMap())
        if (map.isEmpty()) return@withContext null

        val candidateKeys = buildList {
            val k = normalizeKey(kanjiReading)
            val r = normalizeKey(kanaReading)
            if (k != null && r != null) add("$k|$r")
            if (k != null) add(k)
            if (r != null) add(r)
        }
        candidateKeys.firstNotNullOfOrNull { map[it] }
    }

    suspend fun saveTranslatedFromJisho(
        lookupKanji: String?,
        lookupKana: String?,
        jishoEntry: JishoWordEntry,
        networkClients: NetworkClients,
        appPreferences: PreferencesContract.AppPreferences
    ): SavedJishoDetailResult = withContext(Dispatchers.IO) {
        val baseSenses = jishoEntry.senses.ifEmpty {
            listOf(
                JishoWordSense(
                    definitions = jishoEntry.meanings,
                    partsOfSpeech = jishoEntry.partsOfSpeech
                )
            )
        }.filter { it.definitions.isNotEmpty() }

        val contentLanguage = appPreferences.contentLanguage.get()
        var finalSenses = baseSenses
        var langCode = "en"
        var notice: String? = null

        if (contentLanguage == PreferencesContentLanguage.Indonesian && baseSenses.isNotEmpty()) {
            val apiKey = appPreferences.grammarGeminiApiKey.get().trim()
                .ifEmpty { appPreferences.textAnalysisGeminiApiKey.get().trim() }
            if (apiKey.isEmpty()) {
                notice = "Disimpan dalam bahasa Inggris. Tambahkan Gemini API key di Learn → Settings untuk terjemahan otomatis bahasa Indonesia."
            } else {
                translateSensesToIndonesian(
                    wordLabel = jishoEntry.primaryDisplay,
                    kanaReading = jishoEntry.kana,
                    senses = baseSenses,
                    apiKey = apiKey,
                    networkClients = networkClients,
                    appPreferences = appPreferences
                ).onSuccess { translated ->
                    if (translated.isNotEmpty()) {
                        finalSenses = translated
                        langCode = "id"
                    }
                }.onFailure { err ->
                    notice = "Disimpan dalam bahasa Inggris (gagal menerjemahkan: ${err.message ?: "error"})."
                }
            }
        }

        val primaryKey = buildPrimaryKey(lookupKanji, lookupKana, jishoEntry)
        val savedEntry = CustomVocabDetailEntry(
            lookupKey = primaryKey,
            kanji = jishoEntry.kanji ?: lookupKanji?.takeIf { it.isNotBlank() && it != jishoEntry.kana },
            kana = jishoEntry.kana,
            senses = finalSenses,
            language = langCode,
            jlpt = jishoEntry.jlpt,
            isCommon = jishoEntry.isCommon
        )

        val currentRaw = runCatching { appPreferences.customVocabDetailsJson.get() }.getOrDefault("")
        val currentMap = if (currentRaw.isBlank()) {
            emptyMap()
        } else {
            runCatching { codec.decodeFromString<CustomVocabDetailsMap>(currentRaw).entries }
                .getOrDefault(emptyMap())
        }.toMutableMap()

        val keysToBind = buildSet {
            add(primaryKey)
            normalizeKey(lookupKanji)?.let { add(it) }
            normalizeKey(lookupKana)?.let { add(it) }
            normalizeKey(savedEntry.kanji)?.let { add(it) }
            normalizeKey(savedEntry.kana)?.let { add(it) }
            val lk = normalizeKey(lookupKanji)
            val lr = normalizeKey(lookupKana)
            if (lk != null && lr != null) add("$lk|$lr")
        }
        keysToBind.forEach { currentMap[it] = savedEntry }

        appPreferences.customVocabDetailsJson.set(
            codec.encodeToString(CustomVocabDetailsMap(currentMap))
        )

        SavedJishoDetailResult(entry = savedEntry, noticeMessage = notice)
    }

    private fun buildPrimaryKey(
        lookupKanji: String?,
        lookupKana: String?,
        jishoEntry: JishoWordEntry
    ): String {
        val k = normalizeKey(lookupKanji) ?: normalizeKey(jishoEntry.kanji)
        val r = normalizeKey(lookupKana) ?: normalizeKey(jishoEntry.kana)
        return when {
            k != null && r != null -> "$k|$r"
            k != null -> k
            r != null -> r
            else -> jishoEntry.primaryDisplay.lowercase()
        }
    }

    private suspend fun translateSensesToIndonesian(
        wordLabel: String,
        kanaReading: String,
        senses: List<JishoWordSense>,
        apiKey: String,
        networkClients: NetworkClients,
        appPreferences: PreferencesContract.AppPreferences
    ): Result<List<JishoWordSense>> = runCatching {
        val inputJson = codec.encodeToString(TranslatedSensesPayload(senses.take(8)))
        val prompt = """
            Translate the following Japanese dictionary entry's meanings and parts of speech from English into natural, concise Indonesian.
            Keep the exact same number of senses and keep the same array order.
            Word: $wordLabel ($kanaReading)
            Input JSON:
            $inputJson
        """.trimIndent()

        val requestBody = buildJsonObject {
            putJsonArray("contents") {
                add(buildJsonObject {
                    putJsonArray("parts") {
                        add(buildJsonObject { put("text", prompt) })
                    }
                })
            }
            putJsonObject("generationConfig") {
                put("temperature", 0.1)
                put("responseMimeType", "application/json")
                putJsonObject("responseSchema") {
                    put("type", "OBJECT")
                    putJsonObject("properties") {
                        putJsonObject("senses") {
                            put("type", "ARRAY")
                            putJsonObject("items") {
                                put("type", "OBJECT")
                                putJsonObject("properties") {
                                    putJsonObject("definitions") {
                                        put("type", "ARRAY")
                                        putJsonObject("items") { put("type", "STRING") }
                                    }
                                    putJsonObject("partsOfSpeech") {
                                        put("type", "ARRAY")
                                        putJsonObject("items") { put("type", "STRING") }
                                    }
                                }
                                putJsonArray("required") {
                                    add(JsonPrimitive("definitions"))
                                    add(JsonPrimitive("partsOfSpeech"))
                                }
                            }
                        }
                    }
                    putJsonArray("required") {
                        add(JsonPrimitive("senses"))
                    }
                }
            }
        }.toString()

        var usedModel = PRIMARY_MODEL
        var response = networkClients.unauthenticatedClient.post(buildEndpoint(usedModel)) {
            header("x-goog-api-key", apiKey)
            contentType(ContentType.Application.Json)
            setBody(requestBody)
        }
        var bodyText = response.bodyAsText()
        GeminiApiUsageTracker.recordFromResponse(
            appPreferences = appPreferences,
            model = usedModel,
            statusCode = response.status.value,
            requestBody = requestBody,
            responseBody = bodyText
        )
        if (response.status == HttpStatusCode.NotFound) {
            usedModel = FALLBACK_MODEL
            response = networkClients.unauthenticatedClient.post(buildEndpoint(usedModel)) {
                header("x-goog-api-key", apiKey)
                contentType(ContentType.Application.Json)
                setBody(requestBody)
            }
            bodyText = response.bodyAsText()
            GeminiApiUsageTracker.recordFromResponse(
                appPreferences = appPreferences,
                model = usedModel,
                statusCode = response.status.value,
                requestBody = requestBody,
                responseBody = bodyText
            )
        }
        if (!response.status.isSuccess()) {
            error("HTTP ${response.status.value}")
        }

        val root = codec.parseToJsonElement(bodyText).jsonObject
        val text = root["candidates"]?.jsonArray
            ?.firstOrNull()?.jsonObject
            ?.get("content")?.jsonObject
            ?.get("parts")?.jsonArray
            ?.mapNotNull { el ->
                val obj = el.jsonObject
                if (obj["thought"]?.jsonPrimitive?.contentOrNull == "true") null
                else obj["text"]?.jsonPrimitive?.contentOrNull
            }
            ?.joinToString("")
            ?.trim()
            ?.removePrefix("```json")
            ?.removePrefix("```")
            ?.removeSuffix("```")
            ?.trim()
            ?: error("Empty translation response")

        val parsed = codec.decodeFromString<TranslatedSensesPayload>(text).senses
        parsed.mapIndexedNotNull { idx, item ->
            val defs = item.definitions.map { it.trim() }.filter { it.isNotEmpty() }
            if (defs.isEmpty()) return@mapIndexedNotNull senses.getOrNull(idx)
            val pos = item.partsOfSpeech.map { it.trim() }.filter { it.isNotEmpty() }
                .ifEmpty { senses.getOrNull(idx)?.partsOfSpeech.orEmpty() }
            JishoWordSense(definitions = defs, partsOfSpeech = pos)
        }.ifEmpty { senses }
    }

    private fun buildEndpoint(modelId: String): String {
        return "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent"
    }
}
