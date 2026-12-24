package ua.syt0r.kanji.presentation.screen.main.screen.home.screen.vocab_dashboard

import androidx.compose.runtime.MutableState
import kotlinx.coroutines.flow.StateFlow
import ua.syt0r.kanji.core.deck_organization.DeckExtraMetadata
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.DeckDashboardListState
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.DecksMergeRequestData
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.DecksSortRequestData
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.VocabDeckDashboardItem
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.VocabDeckDashboardPracticeTypeItem

data class VocabAccordionGroupItem(
    val id: String,
    val title: String,
    val decks: List<VocabDeckDashboardItem>,
    val isArchived: Boolean,
    val creator: String,
    val isShared: Boolean
)

interface VocabDashboardScreenContract {

    interface ViewModel {

        val screenState: StateFlow<ScreenState>
        val showArchived: StateFlow<Boolean>
        val shareBusy: StateFlow<Boolean>
        val shareMessage: StateFlow<String?>

        fun mergeDecks(data: DecksMergeRequestData)
        fun sortDecks(data: DecksSortRequestData)
        fun deleteDecks(deckIds: List<Long>)
        fun toggleArchivedView()
        fun ungroupAccordion(groupId: String)
        fun updateAccordionGroup(groupId: String, newTitle: String, deckIds: List<Long>)
        fun addDecksToGroup(groupId: String, deckIds: List<Long>)
        fun setDeckArchived(deckId: Long, archived: Boolean)
        fun setGroupArchived(groupId: String, archived: Boolean)
        suspend fun exportDeckJson(deckId: Long): String?
        suspend fun exportGroupJson(groupId: String): String?
        fun shareDeckToDatabase(deckId: Long, title: String, creator: String)
        fun shareGroupToDatabase(groupId: String, title: String, creator: String)
        fun clearShareMessage()

    }

    sealed interface ScreenState {

        object Loading : ScreenState

        data class Loaded(
            val listState: DeckDashboardListState,
            val accordionGroups: List<VocabAccordionGroupItem> = emptyList(),
            val deckMetadata: Map<Long, DeckExtraMetadata> = emptyMap(),
            val archivedDeckIds: Set<Long> = emptySet(),
            val practiceTypeItems: List<VocabDeckDashboardPracticeTypeItem>,
            val selectedPracticeTypeItem: MutableState<VocabDeckDashboardPracticeTypeItem>,
        ) : ScreenState

    }

}