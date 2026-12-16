package ua.syt0r.kanji.presentation.screen.main.screen.practice_letter.use_case

import kotlinx.coroutines.CoroutineScope
import ua.syt0r.kanji.core.app_data.AppDataRepository
import ua.syt0r.kanji.core.app_data.data.JapaneseWord
import ua.syt0r.kanji.core.app_data.data.ReadingType
import ua.syt0r.kanji.core.japanese.CharacterClassification
import ua.syt0r.kanji.core.japanese.allHiraganaReadings
import ua.syt0r.kanji.core.japanese.getKanaInfo
import ua.syt0r.kanji.core.japanese.hiraganaToKatakana
import ua.syt0r.kanji.core.japanese.isHiragana
import ua.syt0r.kanji.core.japanese.isKana
import ua.syt0r.kanji.core.japanese.kanaToRomaji
import ua.syt0r.kanji.presentation.common.Paginateable
import ua.syt0r.kanji.presentation.common.paginateable
import ua.syt0r.kanji.presentation.common.ui.kanji.parseKanjiStrokes
import ua.syt0r.kanji.presentation.screen.main.screen.practice_letter.LetterPracticeScreenContract
import ua.syt0r.kanji.presentation.screen.main.screen.practice_letter.data.LetterPracticeExampleWord
import ua.syt0r.kanji.presentation.screen.main.screen.practice_letter.data.LetterPracticeItemData
import ua.syt0r.kanji.presentation.screen.main.screen.practice_letter.data.LetterPracticeQueueItemDescriptor
import ua.syt0r.kanji.presentation.screen.main.screen.practice_letter.data.LetterPromptMode

interface GetLetterPracticeQueueItemDataUseCase {
    suspend operator fun invoke(
        descriptor: LetterPracticeQueueItemDescriptor,
        coroutineScope: CoroutineScope
    ): LetterPracticeItemData
}

class DefaultGetLetterPracticeQueueItemDataUseCase(
    private val appDataRepository: AppDataRepository
) : GetLetterPracticeQueueItemDataUseCase {

    override suspend fun invoke(
        descriptor: LetterPracticeQueueItemDescriptor,
        coroutineScope: CoroutineScope
    ): LetterPracticeItemData {

        val isKana = descriptor.character.first().isKana()

        val examples: Paginateable<LetterPracticeExampleWord> = when {
            isKana -> getExamples(
                coroutineScope = coroutineScope,
                descriptor = descriptor,
                countProvider = { appDataRepository.getKanaWordsWithTextCount(descriptor.character) },
                wordsProvider = { offset ->
                    appDataRepository.getKanaWords(
                        char = descriptor.character,
                        offset = offset,
                        limit = LetterPracticeScreenContract.EXAMPLES_LOAD_PAGE_SIZE
                    )
                },
                mapper = { it.toExample(romajiReading = descriptor.romajiReading) }
            )

            else -> getExamples(
                coroutineScope = coroutineScope,
                descriptor = descriptor,
                countProvider = { appDataRepository.getWordsWithTextCount(descriptor.character) },
                wordsProvider = { offset ->
                    appDataRepository.getWordsWithText(
                        text = descriptor.character,
                        offset = offset,
                        limit = LetterPracticeScreenContract.EXAMPLES_LOAD_PAGE_SIZE
                    )
                },
                mapper = { it.toExample(romajiReading = false) }
            )
        }

        return when (descriptor) {
            is LetterPracticeQueueItemDescriptor.Writing -> {
                getWritingItemData(
                    character = descriptor.character,
                    isKana = isKana,
                    examples = examples
                )
            }

            is LetterPracticeQueueItemDescriptor.Reading -> {
                getReadingItemData(
                    character = descriptor.character,
                    isKana = isKana,
                    examples = examples
                )
            }

            is LetterPracticeQueueItemDescriptor.ReadingPicker -> {
                getReadingPickerItemData(
                    descriptor = descriptor,
                    isKana = isKana,
                    examples = examples
                )
            }
        }
    }

    private suspend fun getExamples(
        coroutineScope: CoroutineScope,
        descriptor: LetterPracticeQueueItemDescriptor,
        countProvider: suspend () -> Int,
        wordsProvider: suspend (offset: Int) -> List<JapaneseWord>,
        mapper: (JapaneseWord) -> LetterPracticeExampleWord
    ): Paginateable<LetterPracticeExampleWord> {
        val primaryExamples = appDataRepository
            .getWordExamples(descriptor.character)
            .map { mapper(it) }

        val primaryExamplesIds = primaryExamples
            .map { it.word.id }
            .toSet()

        var extraOffset = 0

        val paginateable = paginateable(
            coroutineScope = coroutineScope,
            limit = countProvider(),
            initial = primaryExamples,
            loadMoreImmediately = true
        ) { offset ->
            val newWords = wordsProvider(offset + extraOffset)
            val filteredNewWords = newWords.filter { !primaryExamplesIds.contains(it.id) }
            extraOffset += LetterPracticeScreenContract.EXAMPLES_LOAD_PAGE_SIZE - filteredNewWords.size

            filteredNewWords.map { mapper(it) }
        }

        return paginateable
    }

    private fun JapaneseWord.toExample(romajiReading: Boolean): LetterPracticeExampleWord {
        return LetterPracticeExampleWord(
            word = this,
            romaji = when {
                romajiReading -> reading.kanaReading.kanaToRomaji()
                else -> null
            }
        )
    }

    private suspend fun getWritingItemData(
        character: String,
        isKana: Boolean,
        examples: Paginateable<LetterPracticeExampleWord>
    ): LetterPracticeItemData {
        val strokes = parseKanjiStrokes(appDataRepository.getStrokes(character))
        return when {
            isKana -> {
                val kanaInfo = getKanaInfo(character.first())

                LetterPracticeItemData.KanaWritingData(
                    character = character,
                    strokes = strokes,
                    examples = examples,
                    kanaSystem = kanaInfo.classification,
                    reading = kanaInfo.reading
                )
            }

            else -> {
                val readings = appDataRepository.getReadings(character)
                LetterPracticeItemData.KanjiWritingData(
                    character = character,
                    strokes = strokes,
                    radicals = appDataRepository.getRadicalsInCharacter(character),
                    examples = examples,
                    on = readings.filter { it.value == ReadingType.ON }
                        .keys
                        .toList(),
                    kun = readings.filter { it.value == ReadingType.KUN }
                        .keys
                        .toList(),
                    meanings = appDataRepository.getMeanings(character),
                    variants = appDataRepository.getData(character)
                        ?.variantFamily
                        ?.replace(character, "")
                )
            }
        }
    }

    private suspend fun getReadingItemData(
        character: String,
        isKana: Boolean,
        examples: Paginateable<LetterPracticeExampleWord>
    ): LetterPracticeItemData.ReadingData {
        return when {
            isKana -> {
                val kanaInfo = getKanaInfo(character.first())
                LetterPracticeItemData.KanaReadingData(
                    character = character,
                    examples = examples,
                    kanaSystem = kanaInfo.classification,
                    reading = kanaInfo.reading
                )
            }

            else -> {
                val readings = appDataRepository.getReadings(character)
                LetterPracticeItemData.KanjiReadingData(
                    character = character,
                    examples = examples,
                    radicals = appDataRepository.getRadicalsInCharacter(character),
                    on = readings.filter { it.value == ReadingType.ON }
                        .keys
                        .toList(),
                    kun = readings.filter { it.value == ReadingType.KUN }
                        .keys
                        .toList(),
                    meanings = appDataRepository.getMeanings(character),
                    variants = appDataRepository.getData(character)
                        ?.variantFamily
                        ?.replace(character, "")
                )
            }
        }
    }

    private suspend fun getReadingPickerItemData(
        descriptor: LetterPracticeQueueItemDescriptor.ReadingPicker,
        isKana: Boolean,
        examples: Paginateable<LetterPracticeExampleWord>
    ): LetterPracticeItemData.ReadingPickerData {
        val character = descriptor.character
        val questionMode = descriptor.layoutConfiguration.questionMode
        val answerMode = descriptor.layoutConfiguration.answerMode

        return when {
            isKana -> {
                val kanaInfo = getKanaInfo(character.first())
                val isHiraganaChar = character.first().isHiragana()
                val kanaMeaningLabel = if (isHiraganaChar) "Hiragana" else "Katakana"

                fun kanaPromptValue(targetChar: String, mode: LetterPromptMode): String {
                    val info = runCatching { getKanaInfo(targetChar.first()) }.getOrNull()
                    val romaji = info?.reading?.nihonShiki ?: targetChar
                    val system = if (targetChar.firstOrNull()?.isHiragana() != false) "Hiragana" else "Katakana"
                    return when (mode) {
                        LetterPromptMode.Character -> targetChar
                        LetterPromptMode.Reading -> targetChar
                        LetterPromptMode.Romaji -> romaji
                        LetterPromptMode.Meaning -> system
                    }
                }

                val promptText = kanaPromptValue(character, questionMode)
                val correctAnswer = kanaPromptValue(character, answerMode)

                val poolCandidates = descriptor.poolCharacters
                    .filter { it != character }
                    .shuffled()
                val fallbackKanaPool = allHiraganaReadings.keys.map { ch ->
                    if (isHiraganaChar) ch.toString() else hiraganaToKatakana(ch).toString()
                }.shuffled()

                val excluded = buildSet {
                    add(correctAnswer)
                    if (answerMode == LetterPromptMode.Romaji) {
                        kanaInfo.reading.alternative?.let { addAll(it) }
                    }
                }

                val distractors = (poolCandidates + fallbackKanaPool)
                    .asSequence()
                    .distinct()
                    .map { kanaPromptValue(it, answerMode) }
                    .filter { it.isNotBlank() && it !in excluded }
                    .distinct()
                    .take(READING_PICKER_ANSWERS_COUNT - 1)
                    .toList()

                val answers = (listOf(correctAnswer) + distractors).shuffled()

                LetterPracticeItemData.KanaReadingPickerData(
                    character = character,
                    examples = examples,
                    kanaSystem = kanaInfo.classification,
                    reading = kanaInfo.reading,
                    promptText = promptText.ifBlank { kanaMeaningLabel },
                    answers = answers,
                    correctAnswer = correctAnswer
                )
            }

            else -> {
                val readings = appDataRepository.getReadings(character)
                val on = readings.filter { it.value == ReadingType.ON }.keys.toList()
                val kun = readings.filter { it.value == ReadingType.KUN }.keys.toList()
                val meanings = appDataRepository.getMeanings(character)

                suspend fun resolveKanjiPromptValue(
                    targetChar: String,
                    mode: LetterPromptMode,
                    cachedReadings: Map<String, ReadingType>? = null,
                    cachedMeanings: List<String>? = null
                ): String? {
                    return when (mode) {
                        LetterPromptMode.Character -> targetChar
                        LetterPromptMode.Meaning -> {
                            val list = cachedMeanings ?: appDataRepository.getMeanings(targetChar)
                            list.take(2).joinToString(", ").takeIf { it.isNotBlank() }
                        }

                        LetterPromptMode.Reading -> {
                            val rMap = cachedReadings ?: appDataRepository.getReadings(targetChar)
                            val kunList = rMap.filter { it.value == ReadingType.KUN }.keys
                                .map { it.substringBefore('.').trim('-') }.filter { it.isNotBlank() }
                            val onList = rMap.filter { it.value == ReadingType.ON }.keys
                                .map { it.substringBefore('.').trim('-') }.filter { it.isNotBlank() }
                            kunList.firstOrNull()
                                ?: onList.firstOrNull()
                                ?: rMap.keys.firstOrNull()
                        }

                        LetterPromptMode.Romaji -> {
                            val rMap = cachedReadings ?: appDataRepository.getReadings(targetChar)
                            val kunList = rMap.filter { it.value == ReadingType.KUN }.keys
                                .map { it.substringBefore('.').trim('-') }.filter { it.isNotBlank() }
                            val onList = rMap.filter { it.value == ReadingType.ON }.keys
                                .map { it.substringBefore('.').trim('-') }.filter { it.isNotBlank() }
                            val kana = kunList.firstOrNull()
                                ?: onList.firstOrNull()
                                ?: rMap.keys.firstOrNull()
                            kana?.kanaToRomaji()?.trim()?.takeIf { it.isNotBlank() }
                        }
                    }
                }

                val promptText = resolveKanjiPromptValue(character, questionMode, readings, meanings)
                    ?: character
                val correctAnswer = resolveKanjiPromptValue(character, answerMode, readings, meanings)
                    ?: character

                val cleanedKun = kun.map { it.substringBefore('.').trim('-') }.filter { it.isNotBlank() }
                val cleanedOn = on.map { it.substringBefore('.').trim('-') }.filter { it.isNotBlank() }
                val allValidReadings = (cleanedKun + cleanedOn + readings.keys).toSet()
                val allValidRomaji = allValidReadings.map { it.kanaToRomaji().trim().lowercase() }.toSet()

                val distractors = linkedSetOf<String>()

                val poolCandidates = descriptor.poolCharacters
                    .filter { it != character && !it.first().isKana() }
                    .shuffled()
                val fallbackKanji = (
                        appDataRepository.getKanjiForClassification(CharacterClassification.JLPT(5).dbValue) +
                                appDataRepository.getKanjiForClassification(CharacterClassification.JLPT(4).dbValue)
                        ).filter { it != character }.shuffled()

                for (candidateChar in (poolCandidates + fallbackKanji).distinct().take(48)) {
                    val value = resolveKanjiPromptValue(candidateChar, answerMode) ?: continue
                    val isExcluded = when (answerMode) {
                        LetterPromptMode.Reading -> value in allValidReadings || value == correctAnswer
                        LetterPromptMode.Romaji -> value.lowercase() in allValidRomaji ||
                                value.equals(correctAnswer, ignoreCase = true)
                        LetterPromptMode.Meaning -> value.equals(correctAnswer, ignoreCase = true)
                        LetterPromptMode.Character -> value == correctAnswer
                    }
                    if (!isExcluded) {
                        distractors.add(value)
                        if (distractors.size >= READING_PICKER_ANSWERS_COUNT - 1) break
                    }
                }

                if (distractors.size < READING_PICKER_ANSWERS_COUNT - 1 &&
                    (answerMode == LetterPromptMode.Reading || answerMode == LetterPromptMode.Romaji)
                ) {
                    val preferKun = cleanedKun.isNotEmpty()
                    val rawReadingPool = mutableListOf<String>()
                    rawReadingPool.addAll(appDataRepository.getCharacterReadingsOfLength(1, 24))
                    rawReadingPool.addAll(appDataRepository.getCharacterReadingsOfLength(2, 24))
                    rawReadingPool.addAll(allHiraganaReadings.keys.map { it.toString() })

                    for (raw in rawReadingPool.shuffled()) {
                        val normalizedKana = if (!preferKun) {
                            raw.map { ch -> if (ch.isHiragana()) hiraganaToKatakana(ch) else ch }.joinToString("")
                        } else {
                            raw
                        }
                        val candidateVal = if (answerMode == LetterPromptMode.Romaji) {
                            normalizedKana.kanaToRomaji().trim()
                        } else {
                            normalizedKana
                        }
                        if (candidateVal.isNotBlank() &&
                            candidateVal != correctAnswer &&
                            (answerMode != LetterPromptMode.Reading || candidateVal !in allValidReadings) &&
                            (answerMode != LetterPromptMode.Romaji || candidateVal.lowercase() !in allValidRomaji)
                        ) {
                            distractors.add(candidateVal)
                            if (distractors.size >= READING_PICKER_ANSWERS_COUNT - 1) break
                        }
                    }
                }

                val answers = (listOf(correctAnswer) + distractors)
                    .distinct()
                    .take(READING_PICKER_ANSWERS_COUNT)
                    .shuffled()

                LetterPracticeItemData.KanjiReadingPickerData(
                    character = character,
                    examples = examples,
                    radicals = appDataRepository.getRadicalsInCharacter(character),
                    on = on,
                    kun = kun,
                    meanings = meanings,
                    variants = appDataRepository.getData(character)
                        ?.variantFamily
                        ?.replace(character, ""),
                    promptText = promptText,
                    answers = answers,
                    correctAnswer = correctAnswer
                )
            }
        }
    }

    companion object {
        private const val READING_PICKER_ANSWERS_COUNT = 8
    }

}