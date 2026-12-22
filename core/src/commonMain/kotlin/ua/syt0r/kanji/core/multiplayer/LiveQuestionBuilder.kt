package ua.syt0r.kanji.core.multiplayer

import ua.syt0r.kanji.core.VocabCardResolver
import ua.syt0r.kanji.core.app_data.AppDataRepository
import ua.syt0r.kanji.core.app_data.data.ReadingType
import ua.syt0r.kanji.core.app_data.data.withoutAnnotations
import ua.syt0r.kanji.core.japanese.CharacterClassification
import ua.syt0r.kanji.core.japanese.allHiraganaReadings
import ua.syt0r.kanji.core.japanese.getKanaInfo
import ua.syt0r.kanji.core.japanese.hiraganaToKatakana
import ua.syt0r.kanji.core.japanese.isHiragana
import ua.syt0r.kanji.core.japanese.isKana
import ua.syt0r.kanji.core.japanese.kanaToRomaji
import ua.syt0r.kanji.core.deck_organization.DeckOrganizationRepository
import ua.syt0r.kanji.core.deck_organization.DeckScope
import ua.syt0r.kanji.core.deck_organization.deckMetaKey
import ua.syt0r.kanji.core.grammar.GrammarQuizAutoGenerator
import ua.syt0r.kanji.core.grammar.GrammarTestGenerator
import ua.syt0r.kanji.core.learn.LearnContentType
import ua.syt0r.kanji.core.learn.LearnPointExtras
import ua.syt0r.kanji.core.user_data.database.GrammarPracticeRepository
import ua.syt0r.kanji.core.user_data.database.LetterPracticeRepository
import ua.syt0r.kanji.core.user_data.database.VocabPracticeRepository
import ua.syt0r.kanji.presentation.common.ui.stripFuriganaAnnotations
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.effectiveKanaReading
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.effectiveRomaji
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.extractShortChoiceMeaning
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.sanitizePickerMeaningPrompt

interface LiveQuestionBuilder {
    suspend fun getLetterDeckOptions(): List<LiveDeckOption>
    suspend fun getVocabDeckOptions(): List<LiveDeckOption>
    suspend fun getLearnDeckOptions(contentType: LearnContentType): List<LiveDeckOption>
    suspend fun getLetterPreviewCharacters(deckIds: List<Long>): List<String>
    suspend fun getVocabPreviewWords(deckIds: List<Long>): List<String>
    suspend fun getLearnPreviewTitles(deckIds: List<Long>): List<String>
    suspend fun buildQuestions(config: LiveTestSetupConfig): List<LiveQuestion>
}

class DefaultLiveQuestionBuilder(
    private val letterPracticeRepository: LetterPracticeRepository,
    private val vocabPracticeRepository: VocabPracticeRepository,
    private val grammarPracticeRepository: GrammarPracticeRepository,
    private val grammarTestGenerator: GrammarTestGenerator,
    private val vocabCardResolver: VocabCardResolver,
    private val appDataRepository: AppDataRepository,
    private val deckOrganizationRepository: DeckOrganizationRepository
) : LiveQuestionBuilder {

    override suspend fun getLetterDeckOptions(): List<LiveDeckOption> {
        val archivedIds = getArchivedDeckIds(DeckScope.LETTERS)
        return letterPracticeRepository.getDecks()
            .filterNot { it.id in archivedIds }
            .map { deck ->
                val count = letterPracticeRepository.getDeckCharacters(deck.id).size
                LiveDeckOption(id = deck.id, title = deck.name, itemCount = count)
            }
    }

    override suspend fun getVocabDeckOptions(): List<LiveDeckOption> {
        val archivedIds = getArchivedDeckIds(DeckScope.VOCAB)
        return vocabPracticeRepository.getDecks()
            .filterNot { it.id in archivedIds }
            .map { deck ->
                val count = vocabPracticeRepository.getCardIdList(deck.id).size
                LiveDeckOption(id = deck.id, title = deck.title, itemCount = count)
            }
    }

    override suspend fun getLearnDeckOptions(contentType: LearnContentType): List<LiveDeckOption> {
        val snap = deckOrganizationRepository.getSnapshot()
        val archivedIds = getArchivedDeckIds(contentType.deckScope)
        val allDecks = grammarPracticeRepository.getDecks()
        val allPointsByDeck = grammarPracticeRepository.getAllPoints().groupBy { it.deckId }
        return allDecks.mapNotNull { deck ->
            if (deck.id in archivedIds) return@mapNotNull null
            val deckPoints = allPointsByDeck[deck.id].orEmpty()
            val resolvedType = resolveLearnDeckType(snap, deck.id, deckPoints.firstOrNull()?.data?.nuance)
            if (resolvedType != contentType) return@mapNotNull null
            val cachedTestCount = runCatching {
                grammarPracticeRepository.getTestCache(deck.id)?.let { entry ->
                    grammarTestGenerator.decodeCachedQuestions(entry.questionsJson).size
                } ?: 0
            }.getOrDefault(0)
            val totalQuestions = if (deckPoints.isNotEmpty()) {
                maxOf(deckPoints.size, cachedTestCount)
            } else {
                cachedTestCount
            }
            if (totalQuestions <= 0) return@mapNotNull null
            LiveDeckOption(
                id = deck.id,
                title = deck.title,
                itemCount = totalQuestions
            )
        }
    }

    private fun resolveLearnDeckType(
        snap: ua.syt0r.kanji.core.deck_organization.DeckOrganizationSnapshot,
        deckId: Long,
        sampleNuance: String?
    ): LearnContentType {
        for (type in LearnContentType.entries) {
            val meta = snap.deckMetadata[deckMetaKey(type.deckScope, deckId)]
            if (meta != null && meta.contentType.isNotBlank()) {
                return LearnContentType.fromApiValue(meta.contentType)
            }
        }
        val decoded = sampleNuance?.let { LearnPointExtras.decode(it) }
        return decoded?.parsedType ?: LearnContentType.Grammar
    }

    private suspend fun getArchivedDeckIds(scope: String): Set<Long> {
        val snap = deckOrganizationRepository.getSnapshot()
        val direct = snap.archivedDecks[scope].orEmpty()
        val fromArchivedGroups = snap.groups
            .filter { it.scope == scope && it.isArchived }
            .flatMap { it.deckIds }
        return (direct + fromArchivedGroups).toSet()
    }

    override suspend fun getLetterPreviewCharacters(deckIds: List<Long>): List<String> {
        return deckIds.flatMap { letterPracticeRepository.getDeckCharacters(it) }.distinct()
    }

    override suspend fun getVocabPreviewWords(deckIds: List<Long>): List<String> {
        return deckIds.flatMap { vocabPracticeRepository.getCardIdList(it) }
            .distinct()
            .mapNotNull { cardId ->
                runCatching {
                    val card = vocabCardResolver.resolveUserCard(cardId)
                    card.kanjiReading?.takeIf { it.isNotBlank() } ?: card.effectiveKanaReading()
                }.getOrNull()
            }
    }

    override suspend fun getLearnPreviewTitles(deckIds: List<Long>): List<String> {
        val preview = mutableListOf<String>()
        for (deckId in deckIds) {
            val points = grammarPracticeRepository.getPoints(deckId)
            points.forEach { pt ->
                val clean = LearnPointExtras.stripMeta(pt.data.title).stripFuriganaAnnotations()
                if (clean.isNotBlank()) preview.add(clean)
            }
            val cached = runCatching {
                grammarPracticeRepository.getTestCache(deckId)?.let { entry ->
                    grammarTestGenerator.decodeCachedQuestions(entry.questionsJson)
                }.orEmpty()
            }.getOrDefault(emptyList())
            cached.forEach { q ->
                val clean = LearnPointExtras.stripMeta(q.question).stripFuriganaAnnotations().take(40)
                if (clean.isNotBlank()) preview.add(clean)
            }
        }
        return preview.distinct()
    }

    override suspend fun buildQuestions(config: LiveTestSetupConfig): List<LiveQuestion> {
        return when (config.category) {
            LiveCategory.Letters -> buildLetterQuestions(config)
            LiveCategory.Vocab -> buildVocabQuestions(config)
            LiveCategory.General,
            LiveCategory.Grammar,
            LiveCategory.Culture -> buildLearnQuestions(config)
        }
    }

    private suspend fun buildLearnQuestions(config: LiveTestSetupConfig): List<LiveQuestion> {
        val allPoints = grammarPracticeRepository.getAllPoints()
        val combined = mutableListOf<LiveQuestion>()
        val seenPrompts = mutableSetOf<String>()

        for (deckId in config.deckIds) {
            val deckPoints = allPoints.filter { it.deckId == deckId }
            if (deckPoints.isNotEmpty()) {
                val quizItems = GrammarQuizAutoGenerator.buildQuizSession(
                    deckPoints = deckPoints,
                    allPoints = allPoints,
                    targetCount = maxOf(config.questionCount, GrammarQuizAutoGenerator.DEFAULT_QUIZ_QUESTION_COUNT)
                )
                for (item in quizItems) {
                    val prompt = LearnPointExtras.stripMeta(item.quiz.question).stripFuriganaAnnotations().trim()
                    val options = item.quiz.options
                        .map { LearnPointExtras.stripMeta(it).stripFuriganaAnnotations().trim() }
                        .filter { it.isNotBlank() }
                    if (prompt.isBlank() || options.size < 2) continue
                    val safeIdx = item.quiz.correctIndex.coerceIn(0, options.lastIndex)
                    val correctText = options[safeIdx]
                    if (!seenPrompts.add("q|$prompt|$correctText")) continue
                    val cleanTitle = LearnPointExtras.stripMeta(item.point.data.title).stripFuriganaAnnotations()
                    val cleanExplanation = LearnPointExtras.stripMeta(item.quiz.explanation).stripFuriganaAnnotations()
                    combined.add(
                        LiveQuestion(
                            index = combined.size,
                            prompt = prompt,
                            secondaryPrompt = cleanTitle.takeIf { it.isNotBlank() },
                            reading = cleanTitle,
                            romaji = "",
                            meaning = cleanExplanation,
                            options = options,
                            correctAnswer = correctText,
                            correctIndex = safeIdx
                        )
                    )
                }
            }

            // Include cached AI Test questions if available
            val cachedQuestions = runCatching {
                grammarPracticeRepository.getTestCache(deckId)?.let { entry ->
                    grammarTestGenerator.decodeCachedQuestions(entry.questionsJson)
                }.orEmpty()
            }.getOrDefault(emptyList())

            for (tq in cachedQuestions) {
                val prompt = LearnPointExtras.stripMeta(tq.question).stripFuriganaAnnotations().trim()
                val options = tq.options
                    .map { LearnPointExtras.stripMeta(it).stripFuriganaAnnotations().trim() }
                    .filter { it.isNotBlank() }
                if (prompt.isBlank() || options.size < 2) continue
                val safeIdx = tq.correctIndex.coerceIn(0, options.lastIndex)
                val correctText = options[safeIdx]
                if (!seenPrompts.add("t|$prompt|$correctText")) continue
                val cleanFocus = tq.focusArea.ifBlank { "AI Test" }
                val cleanExplanation = LearnPointExtras.stripMeta(tq.explanation).stripFuriganaAnnotations()
                combined.add(
                    LiveQuestion(
                        index = combined.size,
                        prompt = prompt,
                        secondaryPrompt = cleanFocus,
                        reading = cleanFocus,
                        romaji = "",
                        meaning = cleanExplanation,
                        options = options,
                        correctAnswer = correctText,
                        correctIndex = safeIdx
                    )
                )
            }
        }

        val ordered = if (config.shuffle) combined.shuffled() else combined
        return ordered.take(config.questionCount).mapIndexed { idx, q -> q.copy(index = idx) }
    }

    private suspend fun buildLetterQuestions(config: LiveTestSetupConfig): List<LiveQuestion> {
        val baseChars = config.deckIds
            .flatMap { letterPracticeRepository.getDeckCharacters(it) }
            .distinct()
        val rawChars = if (config.shuffle) baseChars.shuffled() else baseChars

        if (rawChars.isEmpty()) return emptyList()

        val qMode = config.letterQuestionMode
        val aMode = if (config.letterAnswerMode == qMode) {
            LiveLetterPromptMode.entries.first { it != qMode }
        } else {
            config.letterAnswerMode
        }

        val fallbackKanjiPool = listOf(
            CharacterClassification.JLPT(5).dbValue,
            CharacterClassification.JLPT(4).dbValue
        )
        val cachedFallbackKanji = if (config.subMode == LiveSubMode.Reading || config.subMode == LiveSubMode.Picker) {
            fallbackKanjiPool.flatMap { appDataRepository.getKanjiForClassification(it) }.distinct()
        } else {
            emptyList()
        }
        val kanjiPromptCache = mutableMapOf<Pair<String, LiveLetterPromptMode>, String?>()
        var cachedRawFallbackReadings: List<String>? = null

        suspend fun getCachedFallbackReadings(): List<String> {
            return cachedRawFallbackReadings ?: buildList {
                addAll(appDataRepository.getCharacterReadingsOfLength(1, 20))
                addAll(appDataRepository.getCharacterReadingsOfLength(2, 20))
                addAll(allHiraganaReadings.keys.map { it.toString() })
            }.also { cachedRawFallbackReadings = it }
        }

        val questions = mutableListOf<LiveQuestion>()
        for (character in rawChars) {
            if (questions.size >= config.questionCount) break
            val isKana = character.first().isKana()
            val strokes = if (config.subMode == LiveSubMode.Writing) {
                appDataRepository.getStrokes(character)
            } else {
                emptyList()
            }

            if (config.subMode == LiveSubMode.Writing && strokes.isEmpty()) {
                continue
            }

            if (isKana) {
                val kanaInfo = runCatching { getKanaInfo(character.first()) }.getOrNull() ?: continue
                val romaji = kanaInfo.reading.nihonShiki
                val kanaLabel = kanaInfo.classification.resolveSimpleLabel()
                val excludedReadings = buildSet {
                    add(romaji)
                    kanaInfo.reading.alternative?.let { addAll(it) }
                }

                when (config.subMode) {
                    LiveSubMode.Writing -> {
                        val prompt = when (qMode) {
                            LiveLetterPromptMode.Meaning -> {
                                if (config.noTranslationsLayout) {
                                    if (aMode == LiveLetterPromptMode.Romaji) character else romaji
                                } else {
                                    kanaLabel
                                }
                            }
                            else -> resolveKanaPromptValue(character, qMode, romaji, kanaLabel)
                        }
                        val secondary = when {
                            config.noTranslationsLayout -> null
                            qMode == LiveLetterPromptMode.Meaning &&
                                aMode != LiveLetterPromptMode.Romaji -> romaji
                            qMode != LiveLetterPromptMode.Meaning &&
                                aMode != LiveLetterPromptMode.Meaning -> kanaLabel
                            else -> null
                        }
                        val correct = resolveKanaPromptValue(character, aMode, romaji, kanaLabel)
                        questions.add(
                            LiveQuestion(
                                index = questions.size,
                                prompt = prompt,
                                secondaryPrompt = secondary,
                                reading = character,
                                romaji = romaji,
                                meaning = kanaLabel,
                                correctAnswer = correct,
                                writingChars = listOf(
                                    LiveWritingChar(
                                        char = character,
                                        strokes = strokes,
                                        strokeCount = strokes.size
                                    )
                                ),
                                expectedStrokeCount = strokes.size
                            )
                        )
                    }

                    LiveSubMode.Reading,
                    LiveSubMode.Picker -> {
                        val prompt = resolveKanaPromptValue(character, qMode, romaji, kanaLabel)
                        val correct = resolveKanaPromptValue(character, aMode, romaji, kanaLabel)
                        val distractors = buildKanaLetterDistractors(
                            targetChar = character,
                            correctAnswer = correct,
                            answerMode = aMode,
                            excludedReadings = excludedReadings,
                            poolChars = baseChars
                        )
                        val options = (listOf(correct) + distractors).distinct().take(CHOICE_COUNT).shuffled()
                        val secondary = if (config.showMeaning &&
                            qMode != LiveLetterPromptMode.Meaning &&
                            aMode != LiveLetterPromptMode.Meaning
                        ) {
                            kanaLabel
                        } else {
                            null
                        }
                        questions.add(
                            LiveQuestion(
                                index = questions.size,
                                prompt = prompt,
                                secondaryPrompt = secondary,
                                reading = romaji,
                                romaji = romaji,
                                meaning = kanaLabel,
                                options = options,
                                correctAnswer = correct,
                                correctIndex = options.indexOf(correct)
                            )
                        )
                    }

                    LiveSubMode.Flashcard -> {
                        val prompt = resolveKanaPromptValue(character, qMode, romaji, kanaLabel)
                        val correct = resolveKanaPromptValue(character, aMode, romaji, kanaLabel)
                        val secondary = if (qMode == LiveLetterPromptMode.Character) kanaLabel else null
                        questions.add(
                            LiveQuestion(
                                index = questions.size,
                                prompt = prompt,
                                secondaryPrompt = secondary,
                                reading = "$character ($romaji)",
                                romaji = romaji,
                                meaning = kanaLabel,
                                correctAnswer = correct
                            )
                        )
                    }
                }
            } else {
                val readings = appDataRepository.getReadings(character)
                val meanings = appDataRepository.getMeanings(character)
                val on = readings.filter { it.value == ReadingType.ON }.keys.toList()
                val kun = readings.filter { it.value == ReadingType.KUN }.keys.toList()
                val cleanedKun = kun.map { it.substringBefore('.').trim('-') }.filter { it.isNotBlank() }
                val cleanedOn = on.map { it.substringBefore('.').trim('-') }.filter { it.isNotBlank() }
                val preferKun = cleanedKun.isNotEmpty()
                val primaryReading = cleanedKun.firstOrNull()
                    ?: cleanedOn.firstOrNull()
                    ?: readings.keys.firstOrNull()
                    ?: character
                val primaryRomaji = primaryReading.kanaToRomaji().trim().ifBlank { primaryReading }
                val primaryMeaning = meanings.take(3).joinToString(", ").ifBlank { primaryReading }
                val shortMeaning = meanings.take(2).joinToString(", ").ifBlank { primaryReading }
                val joinedReadings = buildList {
                    if (kun.isNotEmpty()) {
                        add("Kun: ${kun.take(2).joinToString(", ")}")
                    }
                    if (on.isNotEmpty()) {
                        add("On: ${on.take(2).joinToString(", ")}")
                    }
                }.joinToString("  |  ")

                when (config.subMode) {
                    LiveSubMode.Writing -> {
                        val readingHint = joinedReadings.ifBlank { primaryReading }
                        val prompt = when (qMode) {
                            LiveLetterPromptMode.Character -> character
                            LiveLetterPromptMode.Reading -> readingHint
                            LiveLetterPromptMode.Romaji -> primaryRomaji
                            LiveLetterPromptMode.Meaning -> if (config.noTranslationsLayout) {
                                if (aMode == LiveLetterPromptMode.Reading) primaryRomaji else readingHint
                            } else {
                                primaryMeaning
                            }
                        }
                        val secondary = when {
                            config.noTranslationsLayout -> null
                            qMode == LiveLetterPromptMode.Meaning &&
                                aMode != LiveLetterPromptMode.Reading &&
                                aMode != LiveLetterPromptMode.Romaji -> readingHint
                            qMode != LiveLetterPromptMode.Meaning &&
                                aMode != LiveLetterPromptMode.Meaning -> primaryMeaning
                            else -> null
                        }
                        val correct = when (aMode) {
                            LiveLetterPromptMode.Character -> character
                            LiveLetterPromptMode.Reading -> primaryReading
                            LiveLetterPromptMode.Romaji -> primaryRomaji
                            LiveLetterPromptMode.Meaning -> shortMeaning
                        }
                        questions.add(
                            LiveQuestion(
                                index = questions.size,
                                prompt = prompt,
                                secondaryPrompt = secondary,
                                reading = readingHint,
                                romaji = primaryRomaji,
                                meaning = primaryMeaning,
                                correctAnswer = correct,
                                writingChars = listOf(
                                    LiveWritingChar(
                                        char = character,
                                        strokes = strokes,
                                        strokeCount = strokes.size
                                    )
                                ),
                                expectedStrokeCount = strokes.size
                            )
                        )
                    }

                    LiveSubMode.Reading,
                    LiveSubMode.Picker -> {
                        val prompt = when (qMode) {
                            LiveLetterPromptMode.Character -> character
                            LiveLetterPromptMode.Reading -> primaryReading
                            LiveLetterPromptMode.Romaji -> primaryRomaji
                            LiveLetterPromptMode.Meaning -> shortMeaning
                        }
                        val correct = when (aMode) {
                            LiveLetterPromptMode.Character -> character
                            LiveLetterPromptMode.Reading -> primaryReading
                            LiveLetterPromptMode.Romaji -> primaryRomaji
                            LiveLetterPromptMode.Meaning -> shortMeaning
                        }
                        val allValidReadings = (cleanedKun + cleanedOn + readings.keys).toSet()
                        val distractors = buildKanjiLetterDistractors(
                            targetChar = character,
                            correctAnswer = correct,
                            answerMode = aMode,
                            preferKun = preferKun,
                            allValidReadings = allValidReadings,
                            poolChars = baseChars,
                            fallbackKanjiPool = cachedFallbackKanji,
                            kanjiPromptCache = kanjiPromptCache,
                            getFallbackReadings = ::getCachedFallbackReadings
                        )
                        val options = (listOf(correct) + distractors).distinct().take(CHOICE_COUNT).shuffled()
                        val showExtraMeaning = (config.showMeaning ||
                                (config.subMode == LiveSubMode.Reading && qMode == LiveLetterPromptMode.Character)) &&
                                qMode != LiveLetterPromptMode.Meaning &&
                                aMode != LiveLetterPromptMode.Meaning
                        questions.add(
                            LiveQuestion(
                                index = questions.size,
                                prompt = prompt,
                                secondaryPrompt = if (showExtraMeaning) primaryMeaning else null,
                                reading = joinedReadings.ifBlank { primaryReading },
                                romaji = primaryRomaji,
                                meaning = primaryMeaning,
                                options = options,
                                correctAnswer = correct,
                                correctIndex = options.indexOf(correct)
                            )
                        )
                    }

                    LiveSubMode.Flashcard -> {
                        val prompt = when (qMode) {
                            LiveLetterPromptMode.Character -> character
                            LiveLetterPromptMode.Reading -> primaryReading
                            LiveLetterPromptMode.Romaji -> primaryRomaji
                            LiveLetterPromptMode.Meaning -> shortMeaning
                        }
                        val correct = when (aMode) {
                            LiveLetterPromptMode.Character -> character
                            LiveLetterPromptMode.Reading -> primaryReading
                            LiveLetterPromptMode.Romaji -> primaryRomaji
                            LiveLetterPromptMode.Meaning -> shortMeaning
                        }
                        questions.add(
                            LiveQuestion(
                                index = questions.size,
                                prompt = prompt,
                                secondaryPrompt = if (qMode == LiveLetterPromptMode.Character) "Kanji" else null,
                                reading = "$character  |  ${joinedReadings.ifBlank { primaryReading }}",
                                romaji = primaryRomaji,
                                meaning = primaryMeaning,
                                correctAnswer = correct
                            )
                        )
                    }
                }
            }
        }
        return questions
    }

    private fun resolveKanaPromptValue(
        character: String,
        mode: LiveLetterPromptMode,
        romaji: String,
        kanaLabel: String
    ): String {
        return when (mode) {
            LiveLetterPromptMode.Character -> character
            LiveLetterPromptMode.Reading -> character
            LiveLetterPromptMode.Romaji -> romaji
            LiveLetterPromptMode.Meaning -> kanaLabel
        }
    }

    private fun buildKanaLetterDistractors(
        targetChar: String,
        correctAnswer: String,
        answerMode: LiveLetterPromptMode,
        excludedReadings: Set<String>,
        poolChars: List<String>
    ): List<String> {
        val isHiragana = targetChar.first().isHiragana()
        val sameDeckKana = poolChars.filter { it != targetChar && it.first().isKana() }.shuffled()
        val fallbackKana = allHiraganaReadings.keys.map { ch ->
            if (isHiragana) ch.toString() else hiraganaToKatakana(ch).toString()
        }.shuffled()

        val result = linkedSetOf<String>()
        for (candidateChar in (sameDeckKana + fallbackKana).distinct()) {
            val info = runCatching { getKanaInfo(candidateChar.first()) }.getOrNull() ?: continue
            val r = info.reading.nihonShiki
            val label = info.classification.resolveSimpleLabel()
            val candidateVal = resolveKanaPromptValue(candidateChar, answerMode, r, label)
            val readingConflict = answerMode == LiveLetterPromptMode.Romaji &&
                    r in excludedReadings
            if (candidateVal.isNotBlank() && candidateVal != correctAnswer && !readingConflict) {
                result.add(candidateVal)
                if (result.size >= CHOICE_COUNT - 1) break
            }
        }
        return result.toList()
    }

    private suspend fun buildKanjiLetterDistractors(
        targetChar: String,
        correctAnswer: String,
        answerMode: LiveLetterPromptMode,
        preferKun: Boolean,
        allValidReadings: Set<String>,
        poolChars: List<String>,
        fallbackKanjiPool: List<String>,
        kanjiPromptCache: MutableMap<Pair<String, LiveLetterPromptMode>, String?>,
        getFallbackReadings: suspend () -> List<String>
    ): List<String> {
        val allValidRomaji = allValidReadings.map { it.kanaToRomaji().trim().lowercase() }.toSet()
        val distractors = linkedSetOf<String>()

        val sameDeckKanji = poolChars.filter { it != targetChar && !it.first().isKana() }.shuffled()
        val fallbackKanji = fallbackKanjiPool.filter { it != targetChar }.shuffled()

        for (candidateChar in (sameDeckKanji + fallbackKanji).distinct().take(48)) {
            val cacheKey = candidateChar to answerMode
            val candidateVal = if (kanjiPromptCache.containsKey(cacheKey)) {
                kanjiPromptCache[cacheKey]
            } else {
                resolveKanjiPromptValue(candidateChar, answerMode).also {
                    kanjiPromptCache[cacheKey] = it
                }
            } ?: continue
            val conflict = when (answerMode) {
                LiveLetterPromptMode.Reading -> candidateVal in allValidReadings || candidateVal == correctAnswer
                LiveLetterPromptMode.Romaji -> candidateVal.lowercase() in allValidRomaji ||
                        candidateVal.equals(correctAnswer, ignoreCase = true)
                LiveLetterPromptMode.Meaning -> candidateVal.equals(correctAnswer, ignoreCase = true)
                LiveLetterPromptMode.Character -> candidateVal == correctAnswer
            }
            if (!conflict) {
                distractors.add(candidateVal)
                if (distractors.size >= CHOICE_COUNT - 1) return distractors.toList()
            }
        }

        if (answerMode == LiveLetterPromptMode.Reading || answerMode == LiveLetterPromptMode.Romaji) {
            val rawReadings = getFallbackReadings().shuffled()

            for (raw in rawReadings) {
                val adjusted = if (!preferKun) {
                    raw.map { ch -> if (ch.isHiragana()) hiraganaToKatakana(ch) else ch }.joinToString("")
                } else {
                    raw
                }
                val candidateVal = when (answerMode) {
                    LiveLetterPromptMode.Romaji -> adjusted.kanaToRomaji().trim()
                    LiveLetterPromptMode.Reading -> adjusted
                    else -> adjusted
                }
                val conflict = (answerMode == LiveLetterPromptMode.Reading && candidateVal in allValidReadings) ||
                        (answerMode == LiveLetterPromptMode.Romaji && candidateVal.lowercase() in allValidRomaji) ||
                        candidateVal == correctAnswer
                if (candidateVal.isNotBlank() && !conflict) {
                    distractors.add(candidateVal)
                    if (distractors.size >= CHOICE_COUNT - 1) break
                }
            }
        }

        return distractors.toList()
    }

    private suspend fun resolveKanjiPromptValue(
        character: String,
        mode: LiveLetterPromptMode
    ): String? {
        return when (mode) {
            LiveLetterPromptMode.Character -> character
            LiveLetterPromptMode.Meaning -> appDataRepository.getMeanings(character)
                .take(2).joinToString(", ").takeIf { it.isNotBlank() }

            LiveLetterPromptMode.Reading,
            LiveLetterPromptMode.Romaji -> {
                val rMap = appDataRepository.getReadings(character)
                val kunList = rMap.filter { it.value == ReadingType.KUN }.keys
                    .map { it.substringBefore('.').trim('-') }.filter { it.isNotBlank() }
                val onList = rMap.filter { it.value == ReadingType.ON }.keys
                    .map { it.substringBefore('.').trim('-') }.filter { it.isNotBlank() }
                val primary = kunList.firstOrNull() ?: onList.firstOrNull() ?: rMap.keys.firstOrNull()
                    ?: return null
                if (mode == LiveLetterPromptMode.Romaji) {
                    primary.kanaToRomaji().trim().takeIf { it.isNotBlank() }
                } else {
                    primary
                }
            }
        }
    }

    private suspend fun buildVocabQuestions(config: LiveTestSetupConfig): List<LiveQuestion> {
        val baseCardIds = config.deckIds
            .flatMap { vocabPracticeRepository.getCardIdList(it) }
            .distinct()
        val cardIds = if (config.shuffle) baseCardIds.shuffled() else baseCardIds

        if (cardIds.isEmpty()) return emptyList()

        // Sample only enough cards to fulfill questions + distractor pool for fast setup on large decks
        val sampleMultiplier = if (config.subMode == LiveSubMode.Writing) 3 else 2
        val targetSampleSize = maxOf(config.questionCount * sampleMultiplier, 28)
        val sampledIds = cardIds.take(targetSampleSize)
        val resolvedCards = sampledIds.map { vocabCardResolver.resolveUserCard(it) }
        val extraCardsQueue = cardIds.drop(targetSampleSize).iterator()

        val poolWords = resolvedCards
            .map { it.kanjiReading?.takeIf { k -> k.isNotBlank() } ?: it.effectiveKanaReading() }
            .filter { it.isNotBlank() }
            .distinct()
        val poolKana = resolvedCards.map { it.effectiveKanaReading() }.filter { it.isNotBlank() }.distinct()
        val poolRomaji = resolvedCards.map { it.effectiveRomaji() }.filter { it.isNotBlank() }.distinct()
        val poolMeanings = resolvedCards
            .map { extractShortChoiceMeaning(it.meaning, it.effectiveRomaji()) }
            .filter { it.isNotBlank() }
            .distinct()

        var cachedN5Words: List<ua.syt0r.kanji.core.app_data.ImportDeckWord>? = null
        val cachedReadingsByLength = mutableMapOf<Int, List<String>>()
        val strokeCache = mutableMapOf<String, List<String>>()

        suspend fun getCachedN5Words(): List<ua.syt0r.kanji.core.app_data.ImportDeckWord> {
            return cachedN5Words ?: appDataRepository.getImportDeckWords("n5").also { cachedN5Words = it }
        }

        suspend fun getCachedReadingsOfLength(len: Int): List<String> {
            val safeLen = len.coerceAtLeast(1)
            return cachedReadingsByLength.getOrPut(safeLen) {
                appDataRepository.getCharacterReadingsOfLength(safeLen, 20)
            }
        }

        val qMode = config.vocabPromptMode
        val aMode = if (config.vocabAnswerMode == qMode) {
            LiveVocabPromptMode.entries.first { it != qMode }
        } else {
            config.vocabAnswerMode
        }

        val questions = mutableListOf<LiveQuestion>()
        var cardIndex = 0
        val mutableCards = resolvedCards.toMutableList()
        while (questions.size < config.questionCount && (cardIndex < mutableCards.size || extraCardsQueue.hasNext())) {
            val card = if (cardIndex < mutableCards.size) {
                mutableCards[cardIndex++]
            } else {
                val resolved = vocabCardResolver.resolveUserCard(extraCardsQueue.next())
                mutableCards.add(resolved)
                cardIndex++
                resolved
            }
            val kana = card.effectiveKanaReading()
            val romaji = card.effectiveRomaji()
            val displayWord = card.kanjiReading?.takeIf { it.isNotBlank() } ?: kana
            val shortMeaning = extractShortChoiceMeaning(card.meaning, romaji)
            val cleanPromptMeaning = sanitizePickerMeaningPrompt(card.meaning, romaji)

            when (config.subMode) {
                LiveSubMode.Writing -> {
                    val writeKana = aMode == LiveVocabPromptMode.Kana
                    val targetLetters = if (writeKana) {
                        card.kanaReading.ifBlank { kana }
                    } else {
                        when {
                            card.furigana != null -> card.furigana.withoutAnnotations()
                            !card.kanjiReading.isNullOrBlank() -> card.kanjiReading
                            else -> card.kanaReading
                        }
                    }
                    val writingChars = mutableListOf<LiveWritingChar>()
                    for (ch in targetLetters) {
                        val chStr = ch.toString()
                        val strokes = strokeCache.getOrPut(chStr) { appDataRepository.getStrokes(chStr) }
                        if (strokes.isNotEmpty()) {
                            writingChars.add(
                                LiveWritingChar(
                                    char = chStr,
                                    strokes = strokes,
                                    strokeCount = strokes.size
                                )
                            )
                        }
                    }
                    if (writingChars.isEmpty()) continue
                    val totalStrokes = writingChars.sumOf { it.strokeCount }
                    val isPureKanaTarget = targetLetters.all { it.isKana() }

                    val promptText = when (qMode) {
                        LiveVocabPromptMode.Word -> displayWord
                        LiveVocabPromptMode.Kana -> kana
                        LiveVocabPromptMode.Romaji -> romaji
                        LiveVocabPromptMode.Meaning -> {
                            if (config.noTranslationsLayout) {
                                when {
                                    aMode != LiveVocabPromptMode.Kana &&
                                        config.showKanaReading && !isPureKanaTarget -> kana
                                    aMode != LiveVocabPromptMode.Romaji -> romaji
                                    else -> kana
                                }
                            } else {
                                cleanPromptMeaning
                            }
                        }
                    }
                    val secondaryText = when {
                        config.noTranslationsLayout -> null
                        qMode == LiveVocabPromptMode.Meaning -> {
                            val canShowKana = config.showKanaReading &&
                                !isPureKanaTarget &&
                                aMode != LiveVocabPromptMode.Kana
                            val canShowRomaji = aMode != LiveVocabPromptMode.Romaji &&
                                aMode != LiveVocabPromptMode.Kana
                            when {
                                canShowKana && canShowRomaji -> "$kana  ($romaji)"
                                canShowKana -> kana
                                canShowRomaji -> romaji
                                else -> null
                            }
                        }
                        aMode != LiveVocabPromptMode.Meaning -> cleanPromptMeaning
                        else -> null
                    }
                    val correct = resolveVocabAnswerValue(aMode, displayWord, kana, romaji, shortMeaning)

                    questions.add(
                        LiveQuestion(
                            index = questions.size,
                            prompt = promptText,
                            secondaryPrompt = secondaryText,
                            reading = kana,
                            romaji = romaji,
                            meaning = card.meaning,
                            correctAnswer = correct,
                            writingChars = writingChars,
                            expectedStrokeCount = totalStrokes
                        )
                    )
                }

                LiveSubMode.Reading,
                LiveSubMode.Picker -> {
                    if (aMode == LiveVocabPromptMode.Kana && kana.isBlank()) continue
                    val prompt = resolveVocabPromptValue(qMode, displayWord, kana, romaji, cleanPromptMeaning)
                    val correct = resolveVocabAnswerValue(aMode, displayWord, kana, romaji, shortMeaning)
                    if (prompt.isBlank() || correct.isBlank()) continue

                    val distractors = when (aMode) {
                        LiveVocabPromptMode.Word -> buildWordDistractors(correct, poolWords, ::getCachedN5Words)
                        LiveVocabPromptMode.Kana -> buildKanaDistractors(correct, poolKana, ::getCachedReadingsOfLength)
                        LiveVocabPromptMode.Romaji -> buildRomajiDistractors(correct, poolRomaji, ::getCachedReadingsOfLength)
                        LiveVocabPromptMode.Meaning -> buildMeaningDistractors(correct, poolMeanings, ::getCachedN5Words)
                    }
                    val options = (listOf(correct) + distractors).distinct().take(CHOICE_COUNT).shuffled()
                    val secondary = if (config.showMeaning &&
                        qMode != LiveVocabPromptMode.Meaning &&
                        aMode != LiveVocabPromptMode.Meaning
                    ) {
                        cleanPromptMeaning
                    } else {
                        null
                    }
                    questions.add(
                        LiveQuestion(
                            index = questions.size,
                            prompt = prompt,
                            secondaryPrompt = secondary,
                            reading = if (card.kanjiReading.isNullOrBlank()) kana else "$displayWord ($kana)",
                            romaji = romaji,
                            meaning = card.meaning,
                            options = options,
                            correctAnswer = correct,
                            correctIndex = options.indexOf(correct)
                        )
                    )
                }

                LiveSubMode.Flashcard -> {
                    val frontPrompt = resolveVocabPromptValue(qMode, displayWord, kana, romaji, cleanPromptMeaning)
                    val correct = resolveVocabAnswerValue(aMode, displayWord, kana, romaji, shortMeaning)
                    questions.add(
                        LiveQuestion(
                            index = questions.size,
                            prompt = frontPrompt,
                            secondaryPrompt = if (qMode == LiveVocabPromptMode.Word || qMode == LiveVocabPromptMode.Kana) null else "Vocabulary",
                            reading = if (card.kanjiReading.isNullOrBlank()) kana else "${card.kanjiReading} ($kana)",
                            romaji = romaji,
                            meaning = card.meaning,
                            correctAnswer = correct
                        )
                    )
                }
            }
        }
        return questions
    }

    private fun resolveVocabPromptValue(
        mode: LiveVocabPromptMode,
        displayWord: String,
        kana: String,
        romaji: String,
        cleanPromptMeaning: String
    ): String {
        return when (mode) {
            LiveVocabPromptMode.Word -> displayWord
            LiveVocabPromptMode.Kana -> kana
            LiveVocabPromptMode.Romaji -> romaji
            LiveVocabPromptMode.Meaning -> cleanPromptMeaning
        }
    }

    private fun resolveVocabAnswerValue(
        mode: LiveVocabPromptMode,
        displayWord: String,
        kana: String,
        romaji: String,
        shortMeaning: String
    ): String {
        return when (mode) {
            LiveVocabPromptMode.Word -> displayWord
            LiveVocabPromptMode.Kana -> kana
            LiveVocabPromptMode.Romaji -> romaji
            LiveVocabPromptMode.Meaning -> shortMeaning
        }
    }

    private suspend fun buildWordDistractors(
        correct: String,
        pool: List<String>,
        getFallbackWords: suspend () -> List<ua.syt0r.kanji.core.app_data.ImportDeckWord>
    ): List<String> {
        val result = linkedSetOf<String>()
        pool.filter { it != correct && it.isNotBlank() }.shuffled().forEach {
            if (result.size < CHOICE_COUNT - 1) result.add(it)
        }
        if (result.size < CHOICE_COUNT - 1) {
            getFallbackWords().shuffled().forEach { word ->
                val candidate = word.kanji?.takeIf { it.isNotBlank() } ?: word.kana
                if (candidate.isNotBlank() && candidate != correct) {
                    if (result.size < CHOICE_COUNT - 1) result.add(candidate)
                }
            }
        }
        return result.toList()
    }

    private suspend fun buildKanaDistractors(
        correct: String,
        pool: List<String>,
        getReadingsOfLength: suspend (Int) -> List<String>
    ): List<String> {
        val result = linkedSetOf<String>()
        pool.filter { it != correct && it.isNotBlank() }.shuffled().forEach {
            if (result.size < CHOICE_COUNT - 1) result.add(it)
        }
        if (result.size < CHOICE_COUNT - 1) {
            getReadingsOfLength(correct.length)
                .filter { it != correct && it.isNotBlank() }
                .shuffled()
                .forEach { if (result.size < CHOICE_COUNT - 1) result.add(it) }
        }
        return result.toList()
    }

    private suspend fun buildRomajiDistractors(
        correct: String,
        pool: List<String>,
        getReadingsOfLength: suspend (Int) -> List<String>
    ): List<String> {
        val result = linkedSetOf<String>()
        pool.filter { !it.equals(correct, ignoreCase = true) && it.isNotBlank() }.shuffled().forEach {
            if (result.size < CHOICE_COUNT - 1) result.add(it)
        }
        if (result.size < CHOICE_COUNT - 1) {
            getReadingsOfLength(2)
                .map { it.kanaToRomaji().trim() }
                .filter { it.isNotBlank() && !it.equals(correct, ignoreCase = true) }
                .shuffled()
                .forEach { if (result.size < CHOICE_COUNT - 1) result.add(it) }
        }
        return result.toList()
    }

    private suspend fun buildMeaningDistractors(
        correct: String,
        pool: List<String>,
        getFallbackWords: suspend () -> List<ua.syt0r.kanji.core.app_data.ImportDeckWord>
    ): List<String> {
        val result = linkedSetOf<String>()
        pool.filter { !it.equals(correct, ignoreCase = true) && it.isNotBlank() }.shuffled().forEach {
            if (result.size < CHOICE_COUNT - 1) result.add(it)
        }
        if (result.size < CHOICE_COUNT - 1) {
            getFallbackWords().shuffled().forEach { word ->
                val short = word.meaning?.let { extractShortChoiceMeaning(it) } ?: return@forEach
                if (short.isNotBlank() && !short.equals(correct, ignoreCase = true)) {
                    if (result.size < CHOICE_COUNT - 1) result.add(short)
                }
            }
        }
        return result.toList()
    }

    private fun ua.syt0r.kanji.core.japanese.CharacterClassification.Kana.resolveSimpleLabel(): String {
        return when (this) {
            ua.syt0r.kanji.core.japanese.CharacterClassification.Kana.Hiragana -> "Hiragana"
            ua.syt0r.kanji.core.japanese.CharacterClassification.Kana.Katakana -> "Katakana"
        }
    }

    companion object {
        private const val CHOICE_COUNT = 4
    }

}
