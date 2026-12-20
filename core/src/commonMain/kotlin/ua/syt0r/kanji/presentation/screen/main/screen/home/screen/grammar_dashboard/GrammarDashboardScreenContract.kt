package ua.syt0r.kanji.presentation.screen.main.screen.home.screen.grammar_dashboard

import kotlinx.coroutines.flow.StateFlow
import ua.syt0r.kanji.core.grammar.RemoteGrammarPack
import ua.syt0r.kanji.presentation.common.ScreenGrammarPracticeType
import ua.syt0r.kanji.presentation.screen.main.screen.practice_grammar.data.GrammarPracticeScreenConfiguration

interface GrammarDashboardScreenContract {

    interface ViewModel {
        val screenState: StateFlow<ScreenState>
        val catalogState: StateFlow<CatalogState>
        val geminiApiKey: StateFlow<String>

        fun loadCatalog(forceRefresh: Boolean = false)
        fun downloadPack(pack: RemoteGrammarPack)
        fun createEmptyDeck(title: String)
        fun deleteDeck(deckId: Long)
        fun deleteDecks(deckIds: List<Long>)
        fun mergeDecks(title: String, deckIds: List<Long>)
        fun sortDecks(reorderedDeckIds: List<Long>, sortByReviewTime: Boolean)
        fun saveGeminiApiKey(apiKey: String)
    }

    sealed interface ScreenState {

        data object Loading : ScreenState

        data class Loaded(
            val decks: List<GrammarDeckItem>,
            val sortByReviewTime: Boolean = false
        ) : ScreenState

    }

    sealed interface CatalogState {

        data object Idle : CatalogState

        data object Loading : CatalogState

        data class Error(val message: String) : CatalogState

        data class Loaded(
            val packs: List<RemoteGrammarPack>,
            val downloadingIds: Set<String> = emptySet(),
            val error: String? = null
        ) : CatalogState

    }

}

data class GrammarDeckItem(
    val deckId: Long,
    val title: String,
    val level: String,
    val description: String,
    val pointCount: Int,
    val position: Int,
    val isQuizCompletedForChapter: Boolean,
    val hasCachedTest: Boolean,
    val practiceItems: List<GrammarDeckPracticeItem>
)

data class GrammarDeckPracticeItem(
    val practiceType: ScreenGrammarPracticeType,
    val newCards: List<GrammarPracticeScreenConfiguration.Card>,
    val dueCards: List<GrammarPracticeScreenConfiguration.Card>,
    val allCards: List<GrammarPracticeScreenConfiguration.Card>,
    val totalReps: Int = 0
) {
    val combinedCards: List<GrammarPracticeScreenConfiguration.Card>
        get() = newCards + dueCards
}
