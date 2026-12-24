package ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.use_case

import ua.syt0r.kanji.core.VocabCardResolver
import ua.syt0r.kanji.core.app_data.AppDataRepository
import ua.syt0r.kanji.core.app_data.data.formattedVocabReading
import ua.syt0r.kanji.core.app_data.data.toFurigana
import ua.syt0r.kanji.core.app_data.data.withEmptyFurigana
import ua.syt0r.kanji.core.japanese.kanaToRomaji
import ua.syt0r.kanji.core.toInfoScreenData
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.VocabExampleSentence
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.VocabPracticeItemData
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.VocabPracticeQueueItemDescriptor
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.effectiveKanaReading
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.effectiveRomaji
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.stripBracketedNotes

interface GetVocabPracticeFlashcardDataUseCase {
    suspend operator fun invoke(
        descriptor: VocabPracticeQueueItemDescriptor.Flashcard
    ): VocabPracticeItemData.Flashcard
}

class DefaultGetVocabPracticeFlashcardDataUseCase(
    private val vocabCardResolver: VocabCardResolver,
    private val appDataRepository: AppDataRepository
) : GetVocabPracticeFlashcardDataUseCase {

    override suspend fun invoke(
        descriptor: VocabPracticeQueueItemDescriptor.Flashcard
    ): VocabPracticeItemData.Flashcard {
        val card = vocabCardResolver.resolveUserCard(descriptor.cardId)
        val clean = descriptor.cleanMode
        val rawKana = card.kanaReading.let { if (clean) it.stripBracketedNotes() else it }
        val rawKanji = card.kanjiReading?.let { if (clean) it.stripBracketedNotes() else it }
        val revealedReading = formattedVocabReading(rawKana, rawKanji, card.furigana).let {
            if (clean) it.stripBracketedNotes() else it
        }
        val hiddenReading = (card.furigana?.withEmptyFurigana()
            ?: rawKanji?.toFurigana()
            ?: rawKana.toFurigana()).let {
            if (clean) it.stripBracketedNotes() else it
        }
        val effectiveKana = card.effectiveKanaReading().let {
            if (clean) it.stripBracketedNotes() else it
        }
        val kanaOnlyReading = effectiveKana.toFurigana()
        val displayMeaning = if (clean) card.meaning.stripBracketedNotes() else card.meaning
        val displayRomaji = if (clean) effectiveKana.kanaToRomaji().trim() else card.effectiveRomaji()

        val sentence = appDataRepository.getSentencesWithText(
            text = rawKanji ?: rawKana,
            limit = 1
        ).firstOrNull()

        return VocabPracticeItemData.Flashcard(
            reading = revealedReading,
            hiddenReading = hiddenReading,
            kanaOnlyReading = kanaOnlyReading,
            romaji = displayRomaji,
            meaning = displayMeaning,
            exampleSentence = sentence?.let {
                VocabExampleSentence(
                    text = it.value,
                    it.furigana,
                    translation = it.translation
                )
            },
            questionMode = descriptor.questionMode,
            answerMode = descriptor.answerMode,
            vocabReference = card.toInfoScreenData()
        )
    }

}