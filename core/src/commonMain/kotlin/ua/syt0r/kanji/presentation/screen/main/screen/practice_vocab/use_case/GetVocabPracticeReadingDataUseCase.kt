package ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.use_case

import ua.syt0r.kanji.core.VocabCardResolver
import ua.syt0r.kanji.core.app_data.AppDataRepository
import ua.syt0r.kanji.core.app_data.data.FuriganaString
import ua.syt0r.kanji.core.app_data.data.formattedVocabReading
import ua.syt0r.kanji.core.app_data.data.toFurigana
import ua.syt0r.kanji.core.app_data.data.withEmptyFurigana
import ua.syt0r.kanji.core.japanese.kanaToRomaji
import ua.syt0r.kanji.core.toInfoScreenData
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.VocabPracticeItemData
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.VocabPracticeQueueItemDescriptor
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.VocabQuestionMode
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.effectiveKanaReading
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.effectiveRomaji
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.extractShortChoiceMeaning
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.sanitizePickerMeaningPrompt

interface GetVocabPracticeReadingDataUseCase {
    suspend operator fun invoke(
        descriptor: VocabPracticeQueueItemDescriptor.ReadingPicker
    ): VocabPracticeItemData.Reading
}

class DefaultGetVocabPracticeReadingDataUseCase(
    private val vocabCardResolver: VocabCardResolver,
    private val appDataRepository: AppDataRepository,
) : GetVocabPracticeReadingDataUseCase {

    override suspend fun invoke(
        descriptor: VocabPracticeQueueItemDescriptor.ReadingPicker
    ): VocabPracticeItemData.Reading {
        val card = vocabCardResolver.resolveUserCard(descriptor.cardId)
        val kana = card.effectiveKanaReading()
        val romaji = card.effectiveRomaji()
        val word = card.kanjiReading ?: kana
        val revealedReading = formattedVocabReading(card.kanaReading, card.kanjiReading, card.furigana)

        val (question, hiddenReading) = when (descriptor.questionMode) {
            VocabQuestionMode.Word -> {
                val hiddenWordReading = card.furigana?.withEmptyFurigana()
                    ?: card.kanjiReading?.toFurigana()
                    ?: kana.toFurigana()
                word to hiddenWordReading
            }

            VocabQuestionMode.Kana -> kana to kana.toFurigana()
            VocabQuestionMode.Romaji -> romaji to romaji.toFurigana()
            VocabQuestionMode.Meaning -> {
                val sanitizedPrompt = sanitizePickerMeaningPrompt(card.meaning, romaji)
                sanitizedPrompt to sanitizedPrompt.toFurigana()
            }
        }

        val (correctAnswer, distractors, isMeaningOptions) = when (descriptor.answerMode) {
            VocabQuestionMode.Word -> {
                Triple(
                    word,
                    getWordDistractors(
                        deckId = descriptor.deckId,
                        excludeCardId = descriptor.cardId,
                        correctAnswer = word
                    ),
                    false
                )
            }

            VocabQuestionMode.Kana -> {
                Triple(
                    kana,
                    getKanaDistractors(
                        deckId = descriptor.deckId,
                        excludeCardId = descriptor.cardId,
                        correctAnswer = kana
                    ),
                    false
                )
            }

            VocabQuestionMode.Romaji -> {
                Triple(
                    romaji,
                    getRomajiDistractors(
                        deckId = descriptor.deckId,
                        excludeCardId = descriptor.cardId,
                        correctAnswer = romaji
                    ),
                    false
                )
            }

            VocabQuestionMode.Meaning -> {
                val shortMeaning = extractShortChoiceMeaning(card.meaning, romaji)
                Triple(
                    shortMeaning,
                    getMeaningDistractors(
                        deckId = descriptor.deckId,
                        excludeCardId = descriptor.cardId,
                        correctAnswer = shortMeaning
                    ),
                    true
                )
            }
        }

        val answers = listOf(correctAnswer)
            .plus(distractors)
            .distinct()
            .take(ANSWERS_COUNT)
            .shuffled()

        val effectiveShowMeaning = descriptor.showMeaning &&
                descriptor.questionMode != VocabQuestionMode.Meaning &&
                descriptor.answerMode != VocabQuestionMode.Meaning

        return VocabPracticeItemData.Reading(
            question = question,
            romaji = romaji,
            questionMode = descriptor.questionMode,
            answerMode = descriptor.answerMode,
            isMeaningOptions = isMeaningOptions,
            revealedReading = revealedReading,
            hiddenReading = hiddenReading,
            meaning = card.meaning,
            answers = answers,
            correctAnswer = correctAnswer,
            showMeaning = effectiveShowMeaning,
            vocabReference = card.toInfoScreenData()
        )
    }

    private suspend fun getWordDistractors(
        deckId: Long,
        excludeCardId: Long,
        correctAnswer: String
    ): List<String> {
        val result = linkedSetOf<String>()
        val allCards = vocabCardResolver.cardsCache.await().values
        val sameDeck = allCards.filter { it.cardId != excludeCardId && it.deckId == deckId }.shuffled()
        val otherDecks = allCards.filter { it.cardId != excludeCardId && it.deckId != deckId }.shuffled()

        for (candidate in (sameDeck + otherDecks).take(32)) {
            val resolved = vocabCardResolver.resolveUserCard(candidate.cardId)
            val candidateWord = resolved.kanjiReading ?: resolved.effectiveKanaReading()
            if (candidateWord.isNotBlank() && candidateWord != correctAnswer) {
                result.add(candidateWord)
                if (result.size >= ANSWERS_COUNT - 1) return result.toList()
            }
        }

        val fallbackWords = appDataRepository.getImportDeckWords("n5").shuffled()
        for (word in fallbackWords) {
            val candidateWord = word.kanji?.takeIf { it.isNotBlank() } ?: word.kana
            if (candidateWord.isNotBlank() && candidateWord != correctAnswer) {
                result.add(candidateWord)
                if (result.size >= ANSWERS_COUNT - 1) break
            }
        }
        return result.toList()
    }

    private suspend fun getKanaDistractors(
        deckId: Long,
        excludeCardId: Long,
        correctAnswer: String
    ): List<String> {
        val result = linkedSetOf<String>()
        val allCards = vocabCardResolver.cardsCache.await().values
        val sameDeck = allCards.filter { it.cardId != excludeCardId && it.deckId == deckId }.shuffled()
        val otherDecks = allCards.filter { it.cardId != excludeCardId && it.deckId != deckId }.shuffled()
        val candidates = (sameDeck + otherDecks).take(24)

        for (candidate in candidates) {
            val resolved = vocabCardResolver.resolveUserCard(candidate.cardId)
            val candidateKana = resolved.effectiveKanaReading()
            if (candidateKana.isNotBlank() && candidateKana != correctAnswer) {
                result.add(candidateKana)
                if (result.size >= ANSWERS_COUNT - 1) return result.toList()
            }
        }

        val fallback = getSimilarKanjiReadings(correctAnswer)
        for (item in fallback) {
            if (item != correctAnswer) {
                result.add(item)
                if (result.size >= ANSWERS_COUNT - 1) break
            }
        }
        return result.toList()
    }

    private suspend fun getRomajiDistractors(
        deckId: Long,
        excludeCardId: Long,
        correctAnswer: String
    ): List<String> {
        val result = linkedSetOf<String>()
        val allCards = vocabCardResolver.cardsCache.await().values
        val sameDeck = allCards.filter { it.cardId != excludeCardId && it.deckId == deckId }.shuffled()
        val otherDecks = allCards.filter { it.cardId != excludeCardId && it.deckId != deckId }.shuffled()

        for (candidate in (sameDeck + otherDecks).take(32)) {
            val resolved = vocabCardResolver.resolveUserCard(candidate.cardId)
            val candidateRomaji = resolved.effectiveRomaji()
            if (candidateRomaji.isNotBlank() && !candidateRomaji.equals(correctAnswer, ignoreCase = true)) {
                result.add(candidateRomaji)
                if (result.size >= ANSWERS_COUNT - 1) return result.toList()
            }
        }

        val fallbackKana = getSimilarKanjiReadings(correctAnswer)
        for (item in fallbackKana) {
            val candidateRomaji = item.kanaToRomaji().trim()
            if (candidateRomaji.isNotBlank() && !candidateRomaji.equals(correctAnswer, ignoreCase = true)) {
                result.add(candidateRomaji)
                if (result.size >= ANSWERS_COUNT - 1) break
            }
        }
        return result.toList()
    }

    private suspend fun getMeaningDistractors(
        deckId: Long,
        excludeCardId: Long,
        correctAnswer: String
    ): List<String> {
        val result = linkedSetOf<String>()
        val allCards = vocabCardResolver.cardsCache.await().values
        val sameDeck = allCards.filter { it.cardId != excludeCardId && it.deckId == deckId }.shuffled()
        val otherDecks = allCards.filter { it.cardId != excludeCardId && it.deckId != deckId }.shuffled()

        for (candidate in (sameDeck + otherDecks).take(32)) {
            val resolved = vocabCardResolver.resolveUserCard(candidate.cardId)
            val shortMeaning = extractShortChoiceMeaning(resolved.meaning, resolved.effectiveRomaji())
            if (shortMeaning.isNotBlank() && !shortMeaning.equals(correctAnswer, ignoreCase = true)) {
                result.add(shortMeaning)
                if (result.size >= ANSWERS_COUNT - 1) return result.toList()
            }
        }

        val fallbackWords = appDataRepository.getImportDeckWords("n5").shuffled()
        for (word in fallbackWords) {
            val rawMeaning = word.meaning ?: continue
            val shortMeaning = extractShortChoiceMeaning(rawMeaning)
            if (shortMeaning.isNotBlank() && !shortMeaning.equals(correctAnswer, ignoreCase = true)) {
                result.add(shortMeaning)
                if (result.size >= ANSWERS_COUNT - 1) break
            }
        }
        return result.toList()
    }

    private suspend fun getSimilarKanjiReadings(text: String): List<String> {
        val readings = mutableListOf<String>()
        readings.addAll(
            appDataRepository.getCharacterReadingsOfLength(text.length, ANSWERS_COUNT)
        )
        if (text.length > 1)
            readings.addAll(
                appDataRepository.getCharacterReadingsOfLength(text.length - 1, ANSWERS_COUNT)
            )
        return readings.shuffled()
    }

    companion object {
        private const val ANSWERS_COUNT = 8
    }

}