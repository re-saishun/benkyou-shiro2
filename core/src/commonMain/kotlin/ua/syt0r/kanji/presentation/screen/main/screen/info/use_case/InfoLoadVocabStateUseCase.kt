package ua.syt0r.kanji.presentation.screen.main.screen.info.use_case

import kotlinx.coroutines.CoroutineScope
import ua.syt0r.kanji.core.app_data.AppDataRepository
import ua.syt0r.kanji.core.app_data.data.DetailedJapaneseWord
import ua.syt0r.kanji.core.app_data.data.DetailedVocabReading
import ua.syt0r.kanji.core.app_data.data.DetailedVocabSense
import ua.syt0r.kanji.core.app_data.data.JapaneseWord
import ua.syt0r.kanji.core.app_data.data.VocabReading
import ua.syt0r.kanji.core.jisho.CustomVocabDetailEntry
import ua.syt0r.kanji.core.jisho.CustomVocabDetailsStore
import ua.syt0r.kanji.core.user_data.preferences.PreferencesContract
import ua.syt0r.kanji.presentation.common.paginateable
import ua.syt0r.kanji.presentation.screen.main.screen.info.InfoScreenContract
import ua.syt0r.kanji.presentation.screen.main.screen.info.InfoScreenContract.ScreenState
import ua.syt0r.kanji.presentation.screen.main.screen.info.InfoScreenData
import ua.syt0r.kanji.presentation.screen.main.screen.info.VocabInfoData

class InfoLoadVocabStateUseCase(
    private val appDataRepository: AppDataRepository,
    private val appPreferences: PreferencesContract.AppPreferences
) : InfoScreenContract.LoadVocabStateUseCase {

    override suspend fun invoke(
        data: InfoScreenData.Vocab,
        coroutineScope: CoroutineScope
    ): ScreenState {

        val targetWord: JapaneseWord? = when {
            data.id == null || data.kanaReading == null -> appDataRepository
                .findWords(null, data.kanjiReading, data.kanaReading)
                .firstOrNull()

            else -> appDataRepository.getWord(data.id, data.kanjiReading, data.kanaReading)
        }

        val detailedWord = targetWord?.let { appDataRepository.getDetailedWord(it.id) }

        if (targetWord == null || detailedWord == null) {
            val savedCustom = CustomVocabDetailsStore.find(
                appPreferences = appPreferences,
                kanjiReading = data.kanjiReading,
                kanaReading = data.kanaReading
            )
            if (savedCustom != null) {
                return buildCustomVocabState(
                    entry = savedCustom,
                    appDataRepository = appDataRepository,
                    coroutineScope = coroutineScope
                )
            }
            return ScreenState.NoData(data)
        }

        val reading = targetWord.reading
        val matchingSenses = detailedWord.senseList
            .filter { vocabSense -> vocabSense.readings.any { it.matches(reading) } }
            .map {
                VocabInfoData.Sense(
                    glossary = it.glossary.joinToString(),
                    otherReadings = it.readings.filterNot { it.matches(reading) },
                    pos = it.partOfSpeechList.joinToString().takeIf { it.isNotEmpty() }
                )
            }

        val sentenceSearchReading = reading.run { kanjiReading ?: kanaReading }
        val sentencePaginateable = paginateable(
            coroutineScope = coroutineScope,
            limit = appDataRepository.getSentencesWithTextCount(sentenceSearchReading),
            load = { offset ->
                appDataRepository.getSentencesWithText(
                    text = sentenceSearchReading,
                    offset = offset,
                    limit = InfoScreenContract.ListPageItemsCount
                )
            }
        )

        val vocabInfoData = VocabInfoData(
            word = targetWord,
            senseList = matchingSenses,
            detailedJapaneseWord = detailedWord,
            sentences = sentencePaginateable
        )

        return ScreenState.Loaded.Vocab(vocabInfoData)
    }

    private fun DetailedVocabReading.matches(vocabReading: VocabReading): Boolean {
        return kanji == vocabReading.kanjiReading && kana == vocabReading.kanaReading
    }

    companion object {
        suspend fun buildCustomVocabState(
            entry: CustomVocabDetailEntry,
            appDataRepository: AppDataRepository,
            coroutineScope: CoroutineScope
        ): ScreenState.Loaded.Vocab {
            val vocabReading = VocabReading(
                kanjiReading = entry.kanji,
                kanaReading = entry.kana,
                furigana = null
            )
            val syntheticId = -((entry.lookupKey.hashCode().toLong() and 0x7FFFFFFFL) + 1L)
            val allGlossary = entry.senses.flatMap { it.definitions }.distinct()
            val allPos = entry.senses.flatMap { it.partsOfSpeech }.distinct()
            val word = JapaneseWord(
                id = syntheticId,
                reading = vocabReading,
                glossary = allGlossary,
                partOfSpeechList = allPos
            )
            val detailedReading = DetailedVocabReading(
                elementId = syntheticId,
                kanji = entry.kanji,
                kana = entry.kana,
                furigana = null,
                info = emptySet(),
                noKanji = entry.kanji == null
            )
            val detailedWord = DetailedJapaneseWord(
                id = syntheticId,
                senseList = entry.senses.map { sense ->
                    DetailedVocabSense(
                        glossary = sense.definitions,
                        partOfSpeechList = sense.partsOfSpeech,
                        readings = listOf(detailedReading)
                    )
                }
            )
            val senseList = entry.senses.map { sense ->
                VocabInfoData.Sense(
                    glossary = sense.definitions.joinToString("; "),
                    otherReadings = emptyList(),
                    pos = sense.partsOfSpeech.joinToString(" · ").takeIf { it.isNotEmpty() }
                )
            }
            val sentenceSearchReading = entry.kanji ?: entry.kana
            val sentencePaginateable = paginateable(
                coroutineScope = coroutineScope,
                limit = runCatching {
                    appDataRepository.getSentencesWithTextCount(sentenceSearchReading)
                }.getOrDefault(0),
                load = { offset ->
                    runCatching {
                        appDataRepository.getSentencesWithText(
                            text = sentenceSearchReading,
                            offset = offset,
                            limit = InfoScreenContract.ListPageItemsCount
                        )
                    }.getOrDefault(emptyList())
                }
            )
            return ScreenState.Loaded.Vocab(
                VocabInfoData(
                    word = word,
                    senseList = senseList,
                    detailedJapaneseWord = detailedWord,
                    sentences = sentencePaginateable
                )
            )
        }
    }
}