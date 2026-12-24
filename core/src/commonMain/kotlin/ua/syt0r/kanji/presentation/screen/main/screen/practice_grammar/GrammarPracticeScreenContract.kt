package ua.syt0r.kanji.presentation.screen.main.screen.practice_grammar

import kotlinx.coroutines.flow.StateFlow
import ua.syt0r.kanji.core.grammar.GrammarTestQuestion
import ua.syt0r.kanji.core.grammar.ReferenceTranslatePhase
import ua.syt0r.kanji.core.grammar.ReferenceTranslationEntry
import ua.syt0r.kanji.core.grammar.ReferenceWordItem
import ua.syt0r.kanji.core.learn.LearnContentType
import ua.syt0r.kanji.core.user_data.database.GrammarPointData
import ua.syt0r.kanji.core.user_data.database.GrammarQuiz
import ua.syt0r.kanji.core.user_data.database.VocabDeck
import ua.syt0r.kanji.presentation.common.ScreenGrammarPracticeType
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeAnswer
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeAnswers
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeQueueProgress
import ua.syt0r.kanji.presentation.screen.main.screen.practice_grammar.data.GrammarPracticeScreenConfiguration
import ua.syt0r.kanji.presentation.screen.main.screen.practice_grammar.data.GrammarReadMode
import kotlin.time.Duration

interface GrammarPracticeScreenContract {

    interface ViewModel {

        val state: StateFlow<ScreenState>

        fun initialize(configuration: GrammarPracticeScreenConfiguration)

        fun dismissCreatorCredit()

        /** Read mode: show the answer side of the card */
        fun reveal()

        /** Read mode: grade the card (kept for compatibility) */
        fun submitGrade(answer: PracticeAnswer)

        /** Read mode: step backward */
        fun previousReadItem()

        /** Read mode: step forward or finish on last item */
        fun nextReadItem()

        /** Quiz mode: pick one of the options */
        fun selectQuizOption(index: Int)

        /** Test mode: pick one of the AI-generated multiple-choice options */
        fun selectTestOption(index: Int)

        /** Test mode: retry AI question generation after an error */
        fun retryTestGeneration()

        /** Translate Japanese reference text using user Gemini API key (full + sentences + words) */
        fun translateReference(rawReference: String)

        /** Add a kotoba from the reference word explanation popup to an existing or new Vocab deck */
        fun addWordToVocabDeck(
            word: ReferenceWordItem,
            existingDeckId: Long?,
            newDeckTitle: String?
        )

        fun clearVocabSaveMessage()

        /** Quiz / Test mode: continue after the result was shown */
        fun next()

        fun finishPractice()

    }

    sealed interface ScreenState {

        data object Loading : ScreenState

        data class CreatorCredit(
            val deckTitle: String,
            val creatorName: String
        ) : ScreenState

        data class GeneratingTest(
            val deckTitle: String
        ) : ScreenState

        data class TestError(
            val message: String
        ) : ScreenState

        data object Empty : ScreenState

        data class Review(
            val point: GrammarPointData,
            val practiceType: ScreenGrammarPracticeType,
            val readMode: GrammarReadMode,
            val contentType: LearnContentType = LearnContentType.Grammar,
            val progress: PracticeQueueProgress,
            val answers: PracticeAnswers,
            val step: ReviewStep,
            val activeQuiz: GrammarQuiz? = null,
            val activeTestQuestion: GrammarTestQuestion? = null,
            val questionNumber: Int = 0,
            val totalQuestions: Int = 0,
            val isCachedTest: Boolean = false,
            val canGoPrevious: Boolean = false,
            val isLastReadItem: Boolean = false,
            val furiganaEnabled: Boolean = true,
            val referenceTranslation: ReferenceTranslationEntry? = null,
            val isTranslatingReference: Boolean = false,
            val referenceTranslatePhase: ReferenceTranslatePhase = ReferenceTranslatePhase.Idle,
            val referenceTranslateProgress: Float = 0f,
            val referenceTranslationError: String? = null,
            val vocabDecks: List<VocabDeck> = emptyList(),
            val vocabSaveMessage: String? = null
        ) : ScreenState

        data class Summary(
            val practiceDuration: Duration,
            val reviewsCount: Int,
            val correctCount: Int? = null,
            val totalCount: Int? = null,
            val items: List<SummaryItem>,
            val furiganaEnabled: Boolean = true
        ) : ScreenState

    }

    sealed interface ReviewStep {

        data class Read(val revealed: Boolean) : ReviewStep

        data object QuizQuestion : ReviewStep

        data class QuizResult(
            val selectedIndex: Int,
            val isCorrect: Boolean
        ) : ReviewStep

        data object TestQuestion : ReviewStep

        data class TestResult(
            val selectedIndex: Int,
            val isCorrect: Boolean
        ) : ReviewStep

    }

    data class SummaryItem(
        val title: String,
        val reviews: Int,
        val nextInterval: Duration
    )

}
