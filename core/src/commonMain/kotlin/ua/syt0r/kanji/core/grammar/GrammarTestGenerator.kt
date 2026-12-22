package ua.syt0r.kanji.core.grammar

import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import ua.syt0r.kanji.core.NetworkClients
import ua.syt0r.kanji.core.learn.LearnContentType
import ua.syt0r.kanji.core.learn.LearnPointExtras
import ua.syt0r.kanji.core.supabase.SupabaseService
import ua.syt0r.kanji.core.user_data.database.GrammarExample
import ua.syt0r.kanji.core.user_data.preferences.PreferencesContentLanguage
import ua.syt0r.kanji.core.user_data.preferences.PreferencesContract
import ua.syt0r.kanji.presentation.common.ui.truncatePreservingFurigana

@Serializable
data class GrammarTestQuestion(
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String = "",
    val pointKey: String = "",
    val focusArea: String = ""
)

@Serializable
private data class GrammarTestPayload(
    val questions: List<GrammarTestQuestion> = emptyList()
)

data class GrammarPointQuizStat(
    val pointKey: String,
    val title: String,
    val structure: String,
    val meaning: String,
    val nuance: String,
    val examples: List<GrammarExample>,
    val totalAttempts: Int,
    val mistakes: Int,
    val lapses: Int,
    val accuracyPercent: Int,
    val contentType: LearnContentType = LearnContentType.Grammar,
    val read: String = "",
    val clue: String = "",
    val situation: String = "",
    val dos: List<String> = emptyList(),
    val donts: List<String> = emptyList(),
    val note: String = "",
    val reference: String = ""
)

data class GeneratedGrammarTest(
    val questions: List<GrammarTestQuestion>,
    val serializedJson: String,
    val generatedBy: String
)

interface GrammarTestGenerator {
    suspend fun generateTest(
        deckTitle: String,
        stats: List<GrammarPointQuizStat>,
        contentType: LearnContentType = LearnContentType.Grammar,
        questionCount: Int = DEFAULT_QUESTION_COUNT
    ): Result<GeneratedGrammarTest>

    suspend fun translateReference(text: String): Result<String>

    suspend fun isFuriganaEnabled(): Boolean

    fun decodeCachedQuestions(jsonText: String): List<GrammarTestQuestion>

    companion object {
        const val DEFAULT_QUESTION_COUNT = 15
        private const val PRIMARY_MODEL = "gemini-2.5-flash"
        private const val FALLBACK_MODEL = "gemini-2.5-flash-lite"
    }
}

class DefaultGrammarTestGenerator(
    private val networkClients: NetworkClients,
    private val appPreferences: PreferencesContract.AppPreferences,
    private val supabaseService: SupabaseService
) : GrammarTestGenerator {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    override suspend fun generateTest(
        deckTitle: String,
        stats: List<GrammarPointQuizStat>,
        contentType: LearnContentType,
        questionCount: Int
    ): Result<GeneratedGrammarTest> = runCatching {
        require(stats.isNotEmpty()) { "No learning points available for test generation." }
        val customApiKey = appPreferences.grammarGeminiApiKey.get().trim()
        val contentLanguage = appPreferences.contentLanguage.get()
        val targetLanguage = when (contentLanguage) {
            PreferencesContentLanguage.Indonesian -> "Indonesian"
            PreferencesContentLanguage.English -> "English"
        }

        val (rawJson, generatedBy) = if (customApiKey.isNotEmpty()) {
            val generated = generateViaCustomGeminiKey(
                apiKey = customApiKey,
                deckTitle = deckTitle,
                contentType = contentType,
                targetLanguage = targetLanguage,
                stats = stats,
                questionCount = questionCount
            )
            generated to "custom_gemini"
        } else {
            val generated = generateViaSystemEdgeFunction(
                deckTitle = deckTitle,
                contentType = contentType,
                targetLanguage = targetLanguage,
                stats = stats,
                questionCount = questionCount
            )
            generated to "system"
        }

        val validated = parseAndValidateQuestions(rawJson)
        require(validated.isNotEmpty()) { "AI did not return valid multiple-choice questions." }

        val normalizedJson = json.encodeToString(validated)
        GeneratedGrammarTest(
            questions = validated,
            serializedJson = normalizedJson,
            generatedBy = generatedBy
        )
    }

    override fun decodeCachedQuestions(jsonText: String): List<GrammarTestQuestion> {
        return parseAndValidateQuestions(jsonText)
    }

    override suspend fun isFuriganaEnabled(): Boolean {
        return appPreferences.learnFuriganaEnabled.get()
    }

    override suspend fun translateReference(text: String): Result<String> = runCatching {
        val trimmedText = text.trim()
        require(trimmedText.isNotEmpty()) { "Reference text is empty." }
        val customApiKey = appPreferences.grammarGeminiApiKey.get().trim()
        require(customApiKey.isNotEmpty()) {
            "AI Translate requires your own Gemini API key. Add it in Learn → Settings."
        }
        val targetLanguage = when (appPreferences.contentLanguage.get()) {
            PreferencesContentLanguage.Indonesian -> "Indonesian"
            PreferencesContentLanguage.English -> "English"
        }
        val prompt = """
            Translate the following Japanese reference text accurately and naturally into $targetLanguage.
            Keep inline formatting and line breaks clean. If the text already has furigana annotations like 漢字[かんじ] or {漢字|かんじ}, ignore the ruby tags when translating so the result reads naturally.
            Return ONLY the translated text without quotes, markdown fences, or commentary.

            Text:
            $trimmedText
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
                put("temperature", 0.2)
            }
        }.toString()

        val primaryUrl = buildGeminiEndpoint("gemini-2.5-flash")
        var response = networkClients.unauthenticatedClient.post(primaryUrl) {
            header("x-goog-api-key", customApiKey)
            contentType(ContentType.Application.Json)
            setBody(requestBody)
        }
        var bodyText = response.bodyAsText()
        if (response.status == HttpStatusCode.NotFound) {
            val fallbackUrl = buildGeminiEndpoint("gemini-2.5-flash-lite")
            response = networkClients.unauthenticatedClient.post(fallbackUrl) {
                header("x-goog-api-key", customApiKey)
                contentType(ContentType.Application.Json)
                setBody(requestBody)
            }
            bodyText = response.bodyAsText()
        }
        if (!response.status.isSuccess()) {
            throw IllegalStateException(extractErrorMessage(response.status.value, bodyText))
        }
        extractGeminiCandidateText(bodyText).trim()
    }

    private suspend fun generateViaCustomGeminiKey(
        apiKey: String,
        deckTitle: String,
        contentType: LearnContentType,
        targetLanguage: String,
        stats: List<GrammarPointQuizStat>,
        questionCount: Int
    ): String {
        val requestBody = buildDirectGeminiRequest(deckTitle, contentType, targetLanguage, stats, questionCount)
        val primaryUrl = buildGeminiEndpoint("gemini-2.5-flash")
        var response = networkClients.unauthenticatedClient.post(primaryUrl) {
            header("x-goog-api-key", apiKey)
            contentType(ContentType.Application.Json)
            setBody(requestBody)
        }
        var bodyText = response.bodyAsText()
        if (response.status == HttpStatusCode.NotFound) {
            val fallbackUrl = buildGeminiEndpoint("gemini-2.5-flash-lite")
            response = networkClients.unauthenticatedClient.post(fallbackUrl) {
                header("x-goog-api-key", apiKey)
                contentType(ContentType.Application.Json)
                setBody(requestBody)
            }
            bodyText = response.bodyAsText()
        }
        if (!response.status.isSuccess()) {
            throw IllegalStateException(extractErrorMessage(response.status.value, bodyText))
        }
        return extractGeminiCandidateText(bodyText)
    }

    private suspend fun generateViaSystemEdgeFunction(
        deckTitle: String,
        contentType: LearnContentType,
        targetLanguage: String,
        stats: List<GrammarPointQuizStat>,
        questionCount: Int
    ): String {
        val config = supabaseService.runtimeConfig.value
        check(config.isConfigured) {
            "System AI is not configured. Sign in or set a Gemini API key in Learn Settings."
        }
        val url = "${config.url.trimEnd('/')}/functions/v1/grammar-test"
        val requestJson = buildJsonObject {
            put("deckTitle", deckTitle)
            put("contentType", contentType.apiValue)
            put("targetLanguage", targetLanguage)
            put("questionCount", questionCount)
            put("points", buildJsonArray {
                stats.forEach { p ->
                    add(buildJsonObject {
                        put("pointKey", p.pointKey)
                        put("title", p.title)
                        put("contentType", p.contentType.apiValue)
                        put("structure", p.structure)
                        put("meaning", p.meaning)
                        put("nuance", LearnPointExtras.stripMeta(p.nuance))
                        put("read", p.read)
                        put("clue", p.clue)
                        put("situation", p.situation)
                        putJsonArray("dos") { p.dos.take(5).forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } }
                        putJsonArray("donts") { p.donts.take(5).forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } }
                        put("note", p.note)
                        put("reference", p.reference)
                        put("examples", buildJsonArray {
                            p.examples.take(2).forEach { ex ->
                                add(buildJsonObject {
                                    put("japanese", ex.japanese)
                                    put("reading", ex.reading)
                                    put("translation", ex.translation)
                                })
                            }
                        })
                        put("totalAttempts", p.totalAttempts)
                        put("mistakes", p.mistakes)
                        put("lapses", p.lapses)
                        put("accuracyPercent", p.accuracyPercent)
                    })
                }
            })
        }.toString()

        suspend fun execute(jwt: String) = networkClients.unauthenticatedClient.post(url) {
            header("apikey", config.anonKey)
            header(HttpHeaders.Authorization, "Bearer $jwt")
            contentType(ContentType.Application.Json)
            setBody(requestJson)
        }

        var token = supabaseService.getValidAccessToken(forceRefresh = false).getOrElse {
            throw IllegalStateException(
                "Sign in to use System AI, or enter your own Gemini API key in Grammar Settings."
            )
        }
        var response = execute(token)
        if (response.status == HttpStatusCode.Unauthorized) {
            token = supabaseService.getValidAccessToken(forceRefresh = true).getOrElse {
                throw IllegalStateException(
                    "Session expired. Sign in again or set a Gemini API key in Grammar Settings."
                )
            }
            response = execute(token)
        }
        val bodyText = response.bodyAsText()
        if (!response.status.isSuccess()) {
            throw IllegalStateException(extractErrorMessage(response.status.value, bodyText))
        }
        val root = runCatching { json.parseToJsonElement(bodyText).jsonObject }.getOrNull()
        val questionsJson = root?.get("questionsJson")?.jsonPrimitive?.contentOrNull
            ?: throw IllegalStateException("System AI returned an invalid response.")
        return questionsJson
    }

    private fun buildDirectGeminiRequest(
        deckTitle: String,
        contentType: LearnContentType,
        targetLanguage: String,
        stats: List<GrammarPointQuizStat>,
        questionCount: Int
    ): String {
        val sortedStats = stats.sortedWith(
            compareBy<GrammarPointQuizStat> { it.accuracyPercent }
                .thenByDescending { it.mistakes }
        )
        val summary = sortedStats.mapIndexed { idx, p ->
            val exText = p.examples.take(2)
                .filter { it.japanese.isNotBlank() }
                .joinToString(" | ") { "${it.japanese} (${it.translation})" }
            buildString {
                when (contentType) {
                    LearnContentType.General -> {
                        append("${idx + 1}. key=\"${p.pointKey}\" | title=\"${p.title}\"")
                        if (p.read.isNotBlank()) append("\n   read: ${p.read}")
                        if (p.clue.isNotBlank()) append("\n   clue: ${p.clue}")
                    }
                    LearnContentType.Culture -> {
                        append("${idx + 1}. key=\"${p.pointKey}\" | title=\"${p.title}\"")
                        if (p.situation.isNotBlank()) append("\n   situation: ${p.situation}")
                        if (p.dos.isNotEmpty()) append("\n   do: ${p.dos.joinToString(" ; ")}")
                        if (p.donts.isNotEmpty()) append("\n   dont: ${p.donts.joinToString(" ; ")}")
                        if (p.note.isNotBlank()) append("\n   note: ${p.note}")
                        if (exText.isNotBlank()) append("\n   examples: $exText")
                    }
                    LearnContentType.Grammar -> {
                        append("${idx + 1}. key=\"${p.pointKey}\" | title=\"${p.title}\" | structure=\"${p.structure}\" | meaning=\"${p.meaning}\"")
                        val cleanNuance = LearnPointExtras.stripMeta(p.nuance)
                        if (cleanNuance.isNotBlank()) append("\n   nuance: $cleanNuance")
                        if (exText.isNotBlank()) append("\n   examples: $exText")
                    }
                }
                if (p.reference.isNotBlank()) append("\n   reference: ${p.reference.truncatePreservingFurigana(260)}")
                append("\n   quiz_stats: attempts=${p.totalAttempts}, mistakes=${p.mistakes}, lapses=${p.lapses}, accuracy=${p.accuracyPercent}%")
            }
        }.joinToString("\n\n")

        val roleAndMix = when (contentType) {
            LearnContentType.General -> """
                You are a Japanese reading & practical knowledge exam author. Generate an adaptive multiple-choice final chapter test for "$deckTitle" (Category: General).
                Target explanation and question language: $targetLanguage.

                Rules:
                - Return exactly $questionCount multiple-choice questions (minimum 5).
                - Prioritize items where the student had lower quiz accuracy, more mistakes, or more lapses, while covering the chapter thoroughly.
                - Focus ONLY on General content format (Read & Clue): reading comprehension, matching passages to their clue/meaning, and key term recognition.
                - Do NOT use grammar-only tags like "Structure" or "Nuance". Use short focusArea tags like "Read", "Clue", "Recall", "Weak Area".
            """.trimIndent()
            LearnContentType.Culture -> """
                You are a Japanese culture & etiquette exam author. Generate an adaptive multiple-choice final chapter test for "$deckTitle" (Category: Culture).
                Target explanation and question language: $targetLanguage.

                Rules:
                - Return exactly $questionCount multiple-choice questions (minimum 5).
                - Prioritize items where the student had lower quiz accuracy, more mistakes, or more lapses, while covering the chapter thoroughly.
                - Focus ONLY on Culture content format (Situation, Do's & Don'ts, Note, Examples): scenario-based etiquette choices, identifying what to DO vs DON'T, and applying cultural notes.
                - Use short focusArea tags like "Situation", "Do & Don't", "Note", "Weak Area".
            """.trimIndent()
            LearnContentType.Grammar -> """
                You are a Japanese grammar exam author. Generate an adaptive multiple-choice final chapter test for "$deckTitle" (Category: Grammar).
                Target explanation and question language: $targetLanguage.

                Rules:
                - Return exactly $questionCount multiple-choice questions (minimum 5).
                - Prioritize grammar points where the student had lower quiz accuracy, more mistakes, or more lapses, while covering the chapter thoroughly.
                - Mix question types: fill-in-the-blank Japanese sentences, choosing the correct structure/usage, meaning in context, and nuance distinctions.
                - Use short focusArea tags like "Weak Area", "Structure", "Nuance", "Context".
            """.trimIndent()
        }

        val prompt = """
            $roleAndMix
            - Every question MUST have exactly 4 distinct options, a valid 0-based correctIndex (0..3), a concise explanation in $targetLanguage, the matching pointKey, and a short focusArea tag.
            - IMPORTANT FURIGANA RULE: Whenever ANY Japanese kanji word appears in "question", "options", or "explanation", ALWAYS include inline furigana using the exact format 漢字[かんじ] (e.g., 食べる -> 食[た]べる, 日本語 -> 日本語[にほんご]). Preserve existing furigana annotations from the source material and add them if missing. Do NOT add furigana to pure hiragana or katakana.
            - NEVER include raw metadata prefixes such as LEARN_META:: or JSON fragments in questions or explanations.
            - Return valid JSON matching the schema only.

            Chapter items and student quiz statistics:
            $summary
        """.trimIndent()

        return buildJsonObject {
            putJsonArray("contents") {
                add(buildJsonObject {
                    putJsonArray("parts") {
                        add(buildJsonObject { put("text", prompt) })
                    }
                })
            }
            putJsonObject("generationConfig") {
                put("temperature", 0.4)
                put("responseMimeType", "application/json")
                putJsonObject("responseSchema") {
                    put("type", "OBJECT")
                    putJsonObject("properties") {
                        putJsonObject("questions") {
                            put("type", "ARRAY")
                            putJsonObject("items") {
                                put("type", "OBJECT")
                                putJsonObject("properties") {
                                    putJsonObject("question") { put("type", "STRING") }
                                    putJsonObject("options") {
                                        put("type", "ARRAY")
                                        putJsonObject("items") { put("type", "STRING") }
                                    }
                                    putJsonObject("correctIndex") { put("type", "INTEGER") }
                                    putJsonObject("explanation") { put("type", "STRING") }
                                    putJsonObject("pointKey") { put("type", "STRING") }
                                    putJsonObject("focusArea") { put("type", "STRING") }
                                }
                                putJsonArray("required") {
                                    add(kotlinx.serialization.json.JsonPrimitive("question"))
                                    add(kotlinx.serialization.json.JsonPrimitive("options"))
                                    add(kotlinx.serialization.json.JsonPrimitive("correctIndex"))
                                    add(kotlinx.serialization.json.JsonPrimitive("explanation"))
                                    add(kotlinx.serialization.json.JsonPrimitive("pointKey"))
                                    add(kotlinx.serialization.json.JsonPrimitive("focusArea"))
                                }
                            }
                        }
                    }
                    putJsonArray("required") {
                        add(kotlinx.serialization.json.JsonPrimitive("questions"))
                    }
                }
            }
        }.toString()
    }

    private fun buildGeminiEndpoint(modelId: String): String {
        return "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent"
    }

    private fun extractGeminiCandidateText(rawResponse: String): String {
        val root = json.parseToJsonElement(rawResponse).jsonObject
        val parts = root["candidates"]?.jsonArray
            ?.firstOrNull()?.jsonObject
            ?.get("content")?.jsonObject
            ?.get("parts")?.jsonArray
            ?: throw IllegalStateException("Gemini returned an empty response.")
        val text = parts.mapNotNull { el ->
            val obj = el.jsonObject
            if (obj["thought"]?.jsonPrimitive?.contentOrNull == "true") null
            else obj["text"]?.jsonPrimitive?.contentOrNull
        }.joinToString("").trim()
        if (text.isEmpty()) throw IllegalStateException("Gemini returned empty test content.")
        return text
    }

    private fun parseAndValidateQuestions(rawText: String): List<GrammarTestQuestion> {
        val cleaned = rawText.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val list = runCatching {
            json.decodeFromString<GrammarTestPayload>(cleaned).questions
        }.getOrElse {
            runCatching { json.decodeFromString<List<GrammarTestQuestion>>(cleaned) }
                .getOrDefault(emptyList())
        }
        return list.mapNotNull { q ->
            val cleanOptions = q.options.map { it.trim() }.filter { it.isNotEmpty() }
            if (q.question.isBlank() || cleanOptions.size < 2) return@mapNotNull null
            q.copy(
                question = LearnPointExtras.stripMeta(q.question),
                options = cleanOptions.map { LearnPointExtras.stripMeta(it) },
                correctIndex = q.correctIndex.coerceIn(0, cleanOptions.lastIndex),
                explanation = LearnPointExtras.stripMeta(q.explanation),
                pointKey = q.pointKey.trim(),
                focusArea = q.focusArea.trim()
            )
        }
    }

    private fun extractErrorMessage(status: Int, body: String): String {
        val parsed = runCatching {
            val obj = json.parseToJsonElement(body).jsonObject
            obj["error"]?.let { el ->
                if (el is kotlinx.serialization.json.JsonObject) {
                    el["message"]?.jsonPrimitive?.contentOrNull
                } else {
                    el.jsonPrimitive.contentOrNull
                }
            } ?: obj["message"]?.jsonPrimitive?.contentOrNull
        }.getOrNull()
        return parsed?.takeIf { it.isNotBlank() } ?: "AI request failed (HTTP $status)"
    }
}
