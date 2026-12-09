package ua.syt0r.kanji.core.multiplayer

import ua.syt0r.kanji.core.VocabCardResolver
import ua.syt0r.kanji.core.app_data.AppDataRepository
import ua.syt0r.kanji.core.app_data.data.ReadingType
import ua.syt0r.kanji.core.app_data.data.withoutAnnotations
import ua.syt0r.kanji.core.japanese.allHiraganaReadings
import ua.syt0r.kanji.core.japanese.getKanaInfo
import ua.syt0r.kanji.core.japanese.hiraganaToKatakana
import ua.syt0r.kanji.core.japanese.isHiragana
import ua.syt0r.kanji.core.japanese.isKana
import ua.syt0r.kanji.core.japanese.kanaToRomaji
import ua.syt0r.kanji.core.user_data.database.LetterPracticeRepository
import ua.syt0r.kanji.core.user_data.database.VocabPracticeRepository
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.effectiveKanaReading
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.effectiveRomaji
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.extractShortChoiceMeaning
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.sanitizePickerMeaningPrompt

interface LiveQuestionBuilder {
    suspend fun getLetterDeckOptions(): List<LiveDeckOption>
    suspend fun getVocabDeckOptions(): List<LiveDeckOption>
    suspend fun getLetterPreviewCharacters(deckIds: List<Long>): List<String>
    suspend fun getVocabPreviewWords(deckIds: List<Long>): List<String>
    suspend fun buildQuestions(config: LiveTestSetupConfig): List<LiveQuestion>
}

class DefaultLiveQuestionBuilder(
    private val letterPracticeRepository: LetterPracticeRepository,
    private val vocabPracticeRepository: VocabPracticeRepository,
    private val vocabCardResolver: VocabCardResolver,
    private val appDataRepository: AppDataRepository
) : LiveQuestionBuilder {

    override suspend fun getLetterDeckOptions(): List<LiveDeckOption> {
        return letterPracticeRepository.getDecks().map { deck ->
            val count = letterPracticeRepository.getDeckCharacters(deck.id).size
            LiveDeckOption(id = deck.id, title = deck.name, itemCount = count)
        }
    }

    override suspend fun getVocabDeckOptions(): List<LiveDeckOption> {
        return vocabPracticeRepository.getDecks().map { deck ->
            val count = vocabPracticeRepository.getCardIdList(deck.id).size
            LiveDeckOption(id = deck.id, title = deck.title, itemCount = count)
        }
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

    override suspend fun buildQuestions(config: LiveTestSetupConfig): List<LiveQuestion> {
        return when (config.category) {
            LiveCategory.Letters -> buildLetterQuestions(config)
            LiveCategory.Vocab -> buildVocabQuestions(config)
        }
    }

    private suspend fun buildLetterQuestions(config: LiveTestSetupConfig): List<LiveQuestion> {
        val baseChars = config.deckIds
            .flatMap { letterPracticeRepository.getDeckCharacters(it) }
            .distinct()
        val rawChars = if (config.shuffle) baseChars.shuffled() else baseChars

        if (rawChars.isEmpty()) return emptyList()

        val questions = mutableListOf<LiveQuestion>()
        for (character in rawChars) {
            if (questions.size >= config.questionCount) break
            val isKana = character.first().isKana()
            val strokes = appDataRepository.getStrokes(character)

            if (config.subMode == LiveSubMode.Writing && strokes.isEmpty()) {
                continue
            }

            if (isKana) {
                val kanaInfo = runCatching { getKanaInfo(character.first()) }.getOrNull() ?: continue
                val romaji = kanaInfo.reading.nihonShiki
                val kanaLabel = kanaInfo.classification.resolveSimpleLabel()
                val excluded = buildSet {
                    add(romaji)
                    kanaInfo.reading.alternative?.let { addAll(it) }
                }

                when (config.subMode) {
                    LiveSubMode.Writing -> {
                        questions.add(
                            LiveQuestion(
                                index = questions.size,
                                prompt = romaji,
                                secondaryPrompt = if (config.noTranslationsLayout) null else kanaLabel,
                                reading = character,
                                romaji = romaji,
                                meaning = kanaLabel,
                                correctAnswer = character,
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
                        val distractors = allHiraganaReadings.values
                            .map { it.nihonShiki }
                            .distinct()
                            .filterNot { it in excluded }
                            .shuffled()
                            .take(CHOICE_COUNT - 1)
                        val options = (listOf(romaji) + distractors).shuffled()
                        questions.add(
                            LiveQuestion(
                                index = questions.size,
                                prompt = character,
                                secondaryPrompt = if (config.showMeaning) kanaLabel else null,
                                reading = romaji,
                                romaji = romaji,
                                meaning = kanaLabel,
                                options = options,
                                correctAnswer = romaji,
                                correctIndex = options.indexOf(romaji)
                            )
                        )
                    }

                    LiveSubMode.Flashcard -> {
                        questions.add(
                            LiveQuestion(
                                index = questions.size,
                                prompt = character,
                                secondaryPrompt = kanaLabel,
                                reading = romaji,
                                romaji = romaji,
                                meaning = kanaLabel,
                                correctAnswer = romaji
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
                val primaryReadingDisplay = if (config.useRomajiForKanaWords) {
                    primaryReading.kanaToRomaji()
                } else {
                    primaryReading
                }
                val primaryMeaning = meanings.take(3).joinToString(", ").ifBlank { primaryReadingDisplay }
                val joinedReadings = buildList {
                    if (kun.isNotEmpty()) {
                        val vals = kun.take(2).map { if (config.useRomajiForKanaWords) it.kanaToRomaji() else it }
                        add("Kun: ${vals.joinToString(", ")}")
                    }
                    if (on.isNotEmpty()) {
                        val vals = on.take(2).map { if (config.useRomajiForKanaWords) it.kanaToRomaji() else it }
                        add("On: ${vals.joinToString(", ")}")
                    }
                }.joinToString("  |  ")

                when (config.subMode) {
                    LiveSubMode.Writing -> {
                        questions.add(
                            LiveQuestion(
                                index = questions.size,
                                prompt = if (config.noTranslationsLayout) {
                                    joinedReadings.ifBlank { primaryReadingDisplay }
                                } else {
                                    primaryMeaning
                                },
                                secondaryPrompt = if (config.noTranslationsLayout) {
                                    null
                                } else {
                                    joinedReadings.ifBlank { primaryReadingDisplay }
                                },
                                reading = joinedReadings.ifBlank { primaryReadingDisplay },
                                romaji = primaryReading.kanaToRomaji(),
                                meaning = primaryMeaning,
                                correctAnswer = character,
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
                        val allValid = (cleanedKun + cleanedOn + readings.keys).toSet()
                        val rawDistractors = buildList {
                            if (primaryReading.isNotEmpty()) {
                                addAll(appDataRepository.getCharacterReadingsOfLength(primaryReading.length, 20))
                            }
                            if (primaryReading.length > 1) {
                                addAll(appDataRepository.getCharacterReadingsOfLength(primaryReading.length - 1, 12))
                            }
                            addAll(appDataRepository.getCharacterReadingsOfLength(1, 20))
                        }
                        val distractors = rawDistractors
                            .asSequence()
                            .map { candidate ->
                                val adjusted = if (!preferKun) {
                                    candidate.map { ch ->
                                        if (ch.isHiragana()) hiraganaToKatakana(ch) else ch
                                    }.joinToString("")
                                } else candidate
                                if (config.useRomajiForKanaWords) adjusted.kanaToRomaji() else adjusted
                            }
                            .distinct()
                            .filterNot { it in allValid || it == primaryReading || it == primaryReadingDisplay }
                            .shuffled()
                            .take(CHOICE_COUNT - 1)
                            .toList()
                        val options = (listOf(primaryReadingDisplay) + distractors).shuffled()
                        questions.add(
                            LiveQuestion(
                                index = questions.size,
                                prompt = character,
                                secondaryPrompt = if (config.showMeaning || config.subMode == LiveSubMode.Reading) {
                                    primaryMeaning
                                } else {
                                    null
                                },
                                reading = joinedReadings.ifBlank { primaryReadingDisplay },
                                romaji = primaryReading.kanaToRomaji(),
                                meaning = primaryMeaning,
                                options = options,
                                correctAnswer = primaryReadingDisplay,
                                correctIndex = options.indexOf(primaryReadingDisplay)
                            )
                        )
                    }

                    LiveSubMode.Flashcard -> {
                        questions.add(
                            LiveQuestion(
                                index = questions.size,
                                prompt = character,
                                secondaryPrompt = "Kanji",
                                reading = joinedReadings.ifBlank { primaryReadingDisplay },
                                romaji = primaryReading.kanaToRomaji(),
                                meaning = primaryMeaning,
                                correctAnswer = primaryReadingDisplay
                            )
                        )
                    }
                }
            }
        }
        return questions
    }

    private suspend fun buildVocabQuestions(config: LiveTestSetupConfig): List<LiveQuestion> {
        val baseCardIds = config.deckIds
            .flatMap { vocabPracticeRepository.getCardIdList(it) }
            .distinct()
        val cardIds = if (config.shuffle) baseCardIds.shuffled() else baseCardIds

        if (cardIds.isEmpty()) return emptyList()

        val resolvedCards = cardIds.map { vocabCardResolver.resolveUserCard(it) }
        val poolKana = resolvedCards.map { it.effectiveKanaReading() }.filter { it.isNotBlank() }.distinct()
        val poolMeanings = resolvedCards
            .map { extractShortChoiceMeaning(it.meaning, it.effectiveRomaji()) }
            .filter { it.isNotBlank() }
            .distinct()

        val questions = mutableListOf<LiveQuestion>()
        for (card in resolvedCards) {
            if (questions.size >= config.questionCount) break
            val kana = card.effectiveKanaReading()
            val romaji = card.effectiveRomaji()
            val displayWord = card.kanjiReading?.takeIf { it.isNotBlank() } ?: kana
            val shortMeaning = extractShortChoiceMeaning(card.meaning, romaji)
            val cleanPromptMeaning = sanitizePickerMeaningPrompt(card.meaning, romaji)

            when (config.subMode) {
                LiveSubMode.Writing -> {
                    val targetLetters = when {
                        card.furigana != null -> card.furigana.withoutAnnotations()
                        !card.kanjiReading.isNullOrBlank() -> card.kanjiReading
                        else -> card.kanaReading
                    }
                    val writingChars = mutableListOf<LiveWritingChar>()
                    for (ch in targetLetters) {
                        val chStr = ch.toString()
                        val strokes = appDataRepository.getStrokes(chStr)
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
                    val promptText = if (config.noTranslationsLayout) {
                        if (config.showKanaReading && !isPureKanaTarget) kana else romaji
                    } else {
                        cleanPromptMeaning
                    }
                    val secondaryText = if (config.noTranslationsLayout) {
                        null
                    } else {
                        if (config.showKanaReading && !isPureKanaTarget) "$kana  ($romaji)" else romaji
                    }
                    questions.add(
                        LiveQuestion(
                            index = questions.size,
                            prompt = promptText,
                            secondaryPrompt = secondaryText,
                            reading = kana,
                            romaji = romaji,
                            meaning = card.meaning,
                            correctAnswer = displayWord,
                            writingChars = writingChars,
                            expectedStrokeCount = totalStrokes
                        )
                    )
                }

                LiveSubMode.Reading -> {
                    if (kana.isBlank()) continue
                    val distractors = buildKanaDistractors(kana, poolKana)
                    val options = (listOf(kana) + distractors).distinct().take(CHOICE_COUNT).shuffled()
                    questions.add(
                        LiveQuestion(
                            index = questions.size,
                            prompt = displayWord,
                            secondaryPrompt = shortMeaning,
                            reading = kana,
                            romaji = romaji,
                            meaning = card.meaning,
                            options = options,
                            correctAnswer = kana,
                            correctIndex = options.indexOf(kana)
                        )
                    )
                }

                LiveSubMode.Picker -> {
                    val prompt: String
                    val correct: String
                    val distractors: List<String>
                    val secondary: String?
                    when (config.vocabPromptMode) {
                        LiveVocabPromptMode.Kana -> {
                            prompt = kana
                            correct = shortMeaning
                            distractors = buildMeaningDistractors(correct, poolMeanings)
                            secondary = null
                        }

                        LiveVocabPromptMode.Romaji -> {
                            prompt = romaji
                            correct = kana
                            distractors = buildKanaDistractors(correct, poolKana)
                            secondary = if (config.showMeaning) cleanPromptMeaning else null
                        }

                        LiveVocabPromptMode.Meaning -> {
                            prompt = cleanPromptMeaning
                            correct = kana
                            distractors = buildKanaDistractors(correct, poolKana)
                            secondary = null
                        }
                    }
                    val options = (listOf(correct) + distractors).distinct().take(CHOICE_COUNT).shuffled()
                    questions.add(
                        LiveQuestion(
                            index = questions.size,
                            prompt = prompt,
                            secondaryPrompt = secondary,
                            reading = "$displayWord ($kana)",
                            romaji = romaji,
                            meaning = card.meaning,
                            options = options,
                            correctAnswer = correct,
                            correctIndex = options.indexOf(correct)
                        )
                    )
                }

                LiveSubMode.Flashcard -> {
                    val frontPrompt = when (config.vocabPromptMode) {
                        LiveVocabPromptMode.Kana -> displayWord
                        LiveVocabPromptMode.Romaji -> romaji
                        LiveVocabPromptMode.Meaning -> cleanPromptMeaning
                    }
                    questions.add(
                        LiveQuestion(
                            index = questions.size,
                            prompt = frontPrompt,
                            secondaryPrompt = if (config.vocabPromptMode == LiveVocabPromptMode.Kana) null else "Vocabulary",
                            reading = if (card.kanjiReading.isNullOrBlank()) kana else "${card.kanjiReading} ($kana)",
                            romaji = romaji,
                            meaning = card.meaning,
                            correctAnswer = shortMeaning
                        )
                    )
                }
            }
        }
        return questions
    }

    private suspend fun buildKanaDistractors(correct: String, pool: List<String>): List<String> {
        val result = linkedSetOf<String>()
        pool.filter { it != correct && it.isNotBlank() }.shuffled().forEach {
            if (result.size < CHOICE_COUNT - 1) result.add(it)
        }
        if (result.size < CHOICE_COUNT - 1) {
            val len = correct.length.coerceAtLeast(1)
            appDataRepository.getCharacterReadingsOfLength(len, 16)
                .filter { it != correct && it.isNotBlank() }
                .shuffled()
                .forEach { if (result.size < CHOICE_COUNT - 1) result.add(it) }
        }
        return result.toList()
    }

    private suspend fun buildMeaningDistractors(correct: String, pool: List<String>): List<String> {
        val result = linkedSetOf<String>()
        pool.filter { !it.equals(correct, ignoreCase = true) && it.isNotBlank() }.shuffled().forEach {
            if (result.size < CHOICE_COUNT - 1) result.add(it)
        }
        if (result.size < CHOICE_COUNT - 1) {
            appDataRepository.getImportDeckWords("n5").shuffled().forEach { word ->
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
