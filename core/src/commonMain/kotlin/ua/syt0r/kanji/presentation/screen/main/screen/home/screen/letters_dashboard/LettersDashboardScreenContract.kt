package ua.syt0r.kanji.presentation.screen.main.screen.home.screen.letters_dashboard

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import ua.syt0r.kanji.core.RefreshableData
import ua.syt0r.kanji.core.deck_organization.DeckExtraMetadata
import ua.syt0r.kanji.presentation.LifecycleState
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.DeckDashboardListState
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.DecksMergeRequestData
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.DecksSortRequestData
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.LetterDeckDashboardItem
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.LetterDeckDashboardPracticeTypeItem

data class LetterAccordionGroupItem(
    val id: String,
    val title: String,
    val decks: List<LetterDeckDashboardItem>,
    val isArchived: Boolean,
    val creator: String,
    val isShared: Boolean
)

interface LettersDashboardScreenContract {

    interface ViewModel {

        val state: State<ScreenState>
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

    sealed class ScreenState {

        object Loading : ScreenState()

        data class Loaded(
            val listState: DeckDashboardListState,
            val accordionGroups: List<LetterAccordionGroupItem> = emptyList(),
            val deckMetadata: Map<Long, DeckExtraMetadata> = emptyMap(),
            val archivedDeckIds: Set<Long> = emptySet(),
            val practiceTypeItems: List<LetterDeckDashboardPracticeTypeItem>,
            val selectedPracticeTypeItem: MutableState<LetterDeckDashboardPracticeTypeItem>
        ) : ScreenState()

    }

    interface LoadDataUseCase {
        fun load(
            lifecycleState: StateFlow<LifecycleState>
        ): Flow<RefreshableData<LettersDashboardScreenData>>
    }

    interface MergeDecksUseCase {
        suspend operator fun invoke(data: DecksMergeRequestData)
    }

    interface UpdateSortUseCase {
        suspend fun update(data: DecksSortRequestData)
    }

}