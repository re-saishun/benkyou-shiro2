package ua.syt0r.kanji.presentation.screen.main.screen.home.screen.grammar_dashboard

import kotlinx.coroutines.flow.StateFlow
import ua.syt0r.kanji.core.grammar.RemoteGrammarPack
import ua.syt0r.kanji.core.learn.LearnContentType
import ua.syt0r.kanji.core.learn.PackSourceTab
import ua.syt0r.kanji.presentation.common.ScreenGrammarPracticeType
import ua.syt0r.kanji.presentation.screen.main.screen.practice_grammar.data.GrammarPracticeScreenConfiguration

interface GrammarDashboardScreenContract {

    interface ViewModel {
        val screenState: StateFlow<ScreenState>
        val catalogState: StateFlow<CatalogState>
        val geminiApiKey: StateFlow<String>
        val furiganaEnabled: StateFlow<Boolean>
        val selectedContentType: StateFlow<LearnContentType?>
        val catalogSource: StateFlow<PackSourceTab>
        val showArchived: StateFlow<Boolean>
        val shareBusy: StateFlow<Boolean>
        val shareMessage: StateFlow<String?>

        fun selectContentType(contentType: LearnContentType?)
        fun setCatalogSource(source: PackSourceTab)
        fun toggleArchivedView()
        fun loadCatalog(forceRefresh: Boolean = false)
        fun downloadPack(pack: RemoteGrammarPack)
        fun createEmptyDeck(title: String)
        fun createStructuredDeck(
            title: String,
            level: String,
            description: String,
            points: List<ua.syt0r.kanji.core.user_data.database.GrammarPointData>
        )
        fun deleteDeck(deckId: Long)
        fun deleteDecks(deckIds: List<Long>)
        fun createAccordionGroup(title: String, deckIds: List<Long>)
        fun ungroupAccordion(groupId: String)
        fun updateAccordionGroup(groupId: String, newTitle: String, deckIds: List<Long>)
        fun addDecksToGroup(groupId: String, deckIds: List<Long>)
        fun setDeckArchived(deckId: Long, archived: Boolean)
        fun setGroupArchived(groupId: String, archived: Boolean)
        fun sortDecks(reorderedDeckIds: List<Long>, sortByReviewTime: Boolean)
        fun saveGeminiApiKey(apiKey: String)
        fun saveLearnSettings(apiKey: String, furiganaEnabled: Boolean)
        suspend fun exportDeckJson(deckId: Long): String?
        suspend fun exportGroupJson(groupId: String): String?
        fun shareDeckToDatabase(deckId: Long, title: String, creator: String)
        fun shareGroupToDatabase(groupId: String, title: String, creator: String)
        fun clearShareMessage()
    }

    sealed interface ScreenState {

        data object Loading : ScreenState

        data class Loaded(
            val allDecks: List<GrammarDeckItem>,
            val decks: List<GrammarDeckItem>,
            val accordionGroups: List<GrammarAccordionGroupItem>,
            val hubStats: Map<LearnContentType, LearnHubCategoryStat>,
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

data class LearnHubCategoryStat(
    val deckCount: Int,
    val newCount: Int,
    val dueCount: Int
)

data class GrammarAccordionGroupItem(
    val id: String,
    val title: String,
    val contentType: LearnContentType,
    val decks: List<GrammarDeckItem>,
    val isArchived: Boolean,
    val creator: String,
    val isShared: Boolean
)

data class GrammarDeckItem(
    val deckId: Long,
    val title: String,
    val level: String,
    val description: String,
    val pointCount: Int,
    val position: Int,
    val isQuizCompletedForChapter: Boolean,
    val hasCachedTest: Boolean,
    val practiceItems: List<GrammarDeckPracticeItem>,
    val contentType: LearnContentType = LearnContentType.Grammar,
    val creator: String = "",
    val isShared: Boolean = false,
    val isArchived: Boolean = false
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
