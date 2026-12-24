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
import kotlinx.datetime.Clock
import ua.syt0r.kanji.core.NetworkClients
import ua.syt0r.kanji.core.app_data.AppDataRepository
import ua.syt0r.kanji.core.learn.LearnContentType
import ua.syt0r.kanji.core.learn.LearnPointExtras
import ua.syt0r.kanji.core.supabase.SupabaseService
import ua.syt0r.kanji.core.user_data.database.GrammarExample
import ua.syt0r.kanji.core.user_data.preferences.PreferencesContentLanguage
import ua.syt0r.kanji.core.user_data.preferences.PreferencesContract
import ua.syt0r.kanji.presentation.common.ui.stripFuriganaAnnotations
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

    suspend fun translateReferenceRich(
        text: String,
        onProgress: (phase: ReferenceTranslatePhase, progress: Float) -> Unit = { _, _ -> }
    ): Result<ReferenceTranslationEntry>

    suspend fun isFuriganaEnabled(): Boolean

    suspend fun getContentLanguage(): PreferencesContentLanguage

    fun decodeCachedQuestions(jsonText: String): List<GrammarTestQuestion>

    companion object {
        const val DEFAULT_QUESTION_COUNT = 15
        private const val PRIMARY_MODEL = "gemini-2.5-flash"
        private const val FALLBACK_MODEL = "gemini-2.5-flash-lite"
    }
}

@Serializable
private data class RichTranslateAiPayload(
    val fullTranslation: String = "",
    val sentences: List<ReferenceSentenceTranslation> = emptyList(),
    val words: List<RichTranslateAiWord> = emptyList()
)

@Serializable
private data class RichTranslateAiWord(
    val surface: String = "",
    val baseForm: String = "",
    val reading: String = "",
    val meaning: String = "",
    val explanation: String = "",
    val partOfSpeech: String = ""
)

class DefaultGrammarTestGenerator(
    private val networkClients: NetworkClients,
    private val appPreferences: PreferencesContract.AppPreferences,
    private val supabaseService: SupabaseService,
    private val appDataRepository: AppDataRepository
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

    override suspend fun getContentLanguage(): PreferencesContentLanguage {
        return appPreferences.contentLanguage.get()
    }

    override suspend fun translateReference(text: String): Result<String> {
        return translateReferenceRich(text).map { it.fullTranslation }
    }

    override suspend fun translateReferenceRich(
        text: String,
        onProgress: (phase: ReferenceTranslatePhase, progress: Float) -> Unit
    ): Result<ReferenceTranslationEntry> = runCatching {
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

        // Phase 1: Split sentences & scan the app's own dictionary DB first
        onProgress(ReferenceTranslatePhase.ScanningDatabase, 0.12f)
        val rawSentences = ReferenceTranslationHelper.splitSentences(trimmedText)
            .ifEmpty { listOf(trimmedText) }
        val cleanText = trimmedText.stripFuriganaAnnotations()
        val candidateTerms = ReferenceTranslationHelper.extractCandidateTerms(cleanText).take(60)
        val dbWordsBySurface = linkedMapOf<String, ReferenceWordItem>()
        for ((idx, term) in candidateTerms.withIndex()) {
            val hits = runCatching { appDataRepository.getWordsWithText(term, offset = 0, limit = 5) }
                .getOrDefault(emptyList())
            val exactHit = hits.firstOrNull { w ->
                w.reading.kanjiReading == term || w.reading.kanaReading == term
            }
            if (exactHit != null) {
                val primaryReading = exactHit.reading
                val meaning = exactHit.combinedGlossary().take(180)
                if (meaning.isNotBlank()) {
                    dbWordsBySurface[term] = ReferenceWordItem(
                        surface = term,
                        baseForm = primaryReading.kanjiReading ?: primaryReading.kanaReading,
                        reading = primaryReading.kanaReading,
                        meaning = meaning,
                        partOfSpeech = exactHit.partOfSpeechList.firstOrNull().orEmpty(),
                        dictionaryId = exactHit.id,
                        fromAppDb = true
                    )
                }
            }
            if (candidateTerms.isNotEmpty() && idx % 6 == 0) {
                val frac = 0.12f + 0.22f * ((idx + 1).toFloat() / candidateTerms.size)
                onProgress(ReferenceTranslatePhase.ScanningDatabase, frac.coerceAtMost(0.34f))
            }
        }

        // Phase 2: Call Gemini for full + sentence-by-sentence + word-by-word analysis
        onProgress(ReferenceTranslatePhase.TranslatingSentences, 0.45f)
        val sentenceListPrompt = rawSentences.mapIndexed { index, s ->
            "${index + 1}. ${s.stripFuriganaAnnotations()}"
        }.joinToString("\n")
        val dbWordsPrompt = if (dbWordsBySurface.isEmpty()) {
            "(none found)"
        } else {
            dbWordsBySurface.values.take(35).joinToString("\n") { w ->
                "- ${w.surface} (${w.reading}): ${w.meaning}"
            }
        }

        val prompt = """
            You are a precise Japanese-to-$targetLanguage teacher and translator.
            Analyze the following Japanese reference text in THREE layers and return valid JSON matching the schema:
            1. "fullTranslation": accurate, natural full translation into $targetLanguage (no furigana tags).
            2. "sentences": EXACTLY ${rawSentences.size} items in the same order as the numbered sentences below. Each item has:
               - "original": the original sentence text (without furigana tags).
               - "translation": natural $targetLanguage translation for that single sentence.
            3. "words": every important UNIQUE content word/kotoba/expression from the text (nouns, verbs, adjectives, adverbs, key grammar expressions — skip single-char trivial punctuation). If the same word appears in multiple sentences, include it ONLY ONCE in this array (it will be reused across all sentences). For each unique item:
               - "surface": exact word form appearing in the text (no furigana tags).
               - "baseForm": dictionary form in kanji/kana.
               - "reading": kana reading (hiragana/katakana).
               - "meaning": concise $targetLanguage meaning.
               - "partOfSpeech": short tag in $targetLanguage (e.g. Kata benda, Kata kerja, Kata sifat, Ekspresi).
               - "explanation": 1-2 short clear sentences in $targetLanguage explaining its meaning/nuance in this context (for words already in the app DB below, keep their meaning consistent and add a brief contextual note).

            Words already found in the app dictionary database:
            $dbWordsPrompt

            Numbered sentences (total ${rawSentences.size}):
            $sentenceListPrompt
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
                put("responseMimeType", "application/json")
                putJsonObject("responseSchema") {
                    put("type", "OBJECT")
                    putJsonObject("properties") {
                        putJsonObject("fullTranslation") { put("type", "STRING") }
                        putJsonObject("sentences") {
                            put("type", "ARRAY")
                            putJsonObject("items") {
                                put("type", "OBJECT")
                                putJsonObject("properties") {
                                    putJsonObject("original") { put("type", "STRING") }
                                    putJsonObject("translation") { put("type", "STRING") }
                                }
                                putJsonArray("required") {
                                    add(kotlinx.serialization.json.JsonPrimitive("original"))
                                    add(kotlinx.serialization.json.JsonPrimitive("translation"))
                                }
                            }
                        }
                        putJsonObject("words") {
                            put("type", "ARRAY")
                            putJsonObject("items") {
                                put("type", "OBJECT")
                                putJsonObject("properties") {
                                    putJsonObject("surface") { put("type", "STRING") }
                                    putJsonObject("baseForm") { put("type", "STRING") }
                                    putJsonObject("reading") { put("type", "STRING") }
                                    putJsonObject("meaning") { put("type", "STRING") }
                                    putJsonObject("partOfSpeech") { put("type", "STRING") }
                                    putJsonObject("explanation") { put("type", "STRING") }
                                }
                                putJsonArray("required") {
                                    add(kotlinx.serialization.json.JsonPrimitive("surface"))
                                    add(kotlinx.serialization.json.JsonPrimitive("reading"))
                                    add(kotlinx.serialization.json.JsonPrimitive("meaning"))
                                }
                            }
                        }
                    }
                    putJsonArray("required") {
                        add(kotlinx.serialization.json.JsonPrimitive("fullTranslation"))
                        add(kotlinx.serialization.json.JsonPrimitive("sentences"))
                        add(kotlinx.serialization.json.JsonPrimitive("words"))
                    }
                }
            }
        }.toString()

        val primaryModel = "gemini-2.5-flash"
        val primaryUrl = buildGeminiEndpoint(primaryModel)
        var usedModel = primaryModel
        var response = networkClients.unauthenticatedClient.post(primaryUrl) {
            header("x-goog-api-key", customApiKey)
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
            usedModel = "gemini-2.5-flash-lite"
            val fallbackUrl = buildGeminiEndpoint(usedModel)
            response = networkClients.unauthenticatedClient.post(fallbackUrl) {
                header("x-goog-api-key", customApiKey)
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
            throw IllegalStateException(extractErrorMessage(response.status.value, bodyText))
        }

        // Phase 3: Merge app DB entries + AI word explanations
        onProgress(ReferenceTranslatePhase.TranslatingWords, 0.80f)
        val rawAiJson = extractGeminiCandidateText(bodyText)
            .trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val parsed = runCatching {
            json.decodeFromString<RichTranslateAiPayload>(rawAiJson)
        }.getOrElse {
            RichTranslateAiPayload(fullTranslation = rawAiJson)
        }

        val alignedSentences = rawSentences.mapIndexed { idx, originalWithRuby ->
            val aiSentence = parsed.sentences.getOrNull(idx)
            ReferenceSentenceTranslation(
                original = originalWithRuby,
                translation = aiSentence?.translation?.trim().orEmpty()
            )
        }

        val mergedWords = linkedMapOf<String, ReferenceWordItem>()
        // Deduplicate by surface & baseForm so recurring words across sentences reuse a single entry
        parsed.words.forEach { aiWord ->
            val surface = aiWord.surface.stripFuriganaAnnotations().trim()
            if (surface.isEmpty()) return@forEach
            val baseForm = aiWord.baseForm.stripFuriganaAnnotations().trim().ifEmpty { surface }
            val alreadyExists = mergedWords.containsKey(surface) ||
                mergedWords.values.any {
                    it.surface.equals(surface, ignoreCase = true) ||
                        (baseForm.length >= 2 && it.baseForm.equals(baseForm, ignoreCase = true) && it.reading == aiWord.reading.trim())
                }
            if (alreadyExists) return@forEach
            val dbHit = dbWordsBySurface[surface] ?: dbWordsBySurface[baseForm]
            if (dbHit != null) {
                mergedWords[surface] = dbHit.copy(
                    surface = surface,
                    baseForm = dbHit.baseForm.ifEmpty { baseForm },
                    reading = dbHit.reading.ifEmpty { aiWord.reading.trim() },
                    meaning = dbHit.meaning.ifEmpty { aiWord.meaning.trim() },
                    partOfSpeech = aiWord.partOfSpeech.trim(),
                    explanation = aiWord.explanation.trim().ifEmpty { dbHit.meaning }
                )
            } else {
                mergedWords[surface] = ReferenceWordItem(
                    surface = surface,
                    baseForm = baseForm,
                    reading = aiWord.reading.trim(),
                    meaning = aiWord.meaning.trim(),
                    partOfSpeech = aiWord.partOfSpeech.trim(),
                    explanation = aiWord.explanation.trim(),
                    dictionaryId = null,
                    fromAppDb = false
                )
            }
        }
        // Include any DB-matched words that AI skipped
        dbWordsBySurface.forEach { (surface, dbWord) ->
            val alreadyCovered = mergedWords.containsKey(surface) ||
                mergedWords.values.any {
                    it.surface == surface ||
                        (it.baseForm == dbWord.baseForm && dbWord.dictionaryId != null && it.dictionaryId == dbWord.dictionaryId)
                }
            if (!alreadyCovered) {
                mergedWords[surface] = dbWord.copy(explanation = dbWord.meaning)
            }
        }

        val fullTranslation = parsed.fullTranslation.trim()
            .ifBlank { alignedSentences.joinToString(" ") { it.translation }.trim() }
        require(fullTranslation.isNotEmpty()) { "AI returned an empty translation." }

        onProgress(ReferenceTranslatePhase.Done, 1f)
        ReferenceTranslationEntry(
            sourceKey = ReferenceTranslationHelper.sourceKeyFor(trimmedText),
            fullTranslation = fullTranslation,
            sentences = alignedSentences,
            words = mergedWords.values.toList(),
            targetLanguage = targetLanguage,
            translatedAtEpochMs = Clock.System.now().toEpochMilliseconds()
        )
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
        val primaryModel = "gemini-2.5-flash"
        val primaryUrl = buildGeminiEndpoint(primaryModel)
        var usedModel = primaryModel
        var response = networkClients.unauthenticatedClient.post(primaryUrl) {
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
            usedModel = "gemini-2.5-flash-lite"
            val fallbackUrl = buildGeminiEndpoint(usedModel)
            response = networkClients.unauthenticatedClient.post(fallbackUrl) {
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
