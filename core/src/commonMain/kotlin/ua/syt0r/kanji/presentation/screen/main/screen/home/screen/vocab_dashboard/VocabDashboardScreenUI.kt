package ua.syt0r.kanji.presentation.screen.main.screen.home.screen.vocab_dashboard

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ua.syt0r.kanji.core.deck_organization.DeckExtraMetadata
import ua.syt0r.kanji.presentation.common.ScreenVocabPracticeType
import ua.syt0r.kanji.presentation.common.rememberExtraListSpacerState
import ua.syt0r.kanji.presentation.common.theme.snapSizeTransform
import ua.syt0r.kanji.presentation.common.ui.FancyLoading
import ua.syt0r.kanji.presentation.screen.main.screen.deck_details.rememberPracticeSharer
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.AccordionDeckGroupCard
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.DeckDashboardEmptyState
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.DeckDashboardListItem
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.DeckDashboardListMode
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.DeckDashboardListState
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.DeckDashboardLoadedStateContainer
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.DecksMergeRequestData
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.DecksSortRequestData
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.EditGroupDialog
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.ShareDeckDialog
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.VocabDeckDashboardItem
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.addMergeItems
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.addSelectItems
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.addSortItems
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.deckDashboardListModeButtons
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.vocab_dashboard.VocabDashboardScreenContract.ScreenState
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.vocab_dashboard.ui.VocabDashboardBottomBarUI

private sealed interface VocabShareTarget {
    val title: String

    data class Deck(val item: VocabDeckDashboardItem) : VocabShareTarget {
        override val title: String get() = item.title
    }

    data class Group(val item: VocabAccordionGroupItem) : VocabShareTarget {
        override val title: String get() = item.title
    }
}

@Composable
fun VocabDashboardScreenUI(
    screenState: State<ScreenState>,
    showArchived: State<Boolean> = remember { mutableStateOf(false) },
    shareBusy: State<Boolean> = remember { mutableStateOf(false) },
    shareMessage: State<String?> = remember { mutableStateOf(null) },
    mergeDecks: (DecksMergeRequestData) -> Unit,
    sortDecks: (DecksSortRequestData) -> Unit,
    deleteDecks: (List<Long>) -> Unit,
    onToggleArchivedView: () -> Unit = {},
    onUngroupAccordion: (String) -> Unit = {},
    onUpdateAccordionGroup: (String, String, List<Long>) -> Unit = { _, _, _ -> },
    onAddDecksToGroup: (String, List<Long>) -> Unit = { _, _ -> },
    onSetDeckArchived: (Long, Boolean) -> Unit = { _, _ -> },
    onSetGroupArchived: (String, Boolean) -> Unit = { _, _ -> },
    onExportDeckJson: suspend (Long) -> String? = { null },
    onExportGroupJson: suspend (String) -> String? = { null },
    onShareDeckToDatabase: (Long, String, String) -> Unit = { _, _, _ -> },
    onShareGroupToDatabase: (String, String, String) -> Unit = { _, _, _ -> },
    onClearShareMessage: () -> Unit = {},
    navigateToDeckDetails: (VocabDeckDashboardItem) -> Unit,
    navigateToDeckEdit: (VocabDeckDashboardItem) -> Unit,
    startQuickPractice: (VocabDeckDashboardItem, ScreenVocabPracticeType, List<Long>, DeckExtraMetadata?) -> Unit,
    startGroupPractice: (VocabAccordionGroupItem, ScreenVocabPracticeType) -> Unit = { _, _ -> },
    createDeck: () -> Unit
) {
    val extraListSpacerState = rememberExtraListSpacerState()
    val snackbarHostState = remember { SnackbarHostState() }
    val sharer = rememberPracticeSharer(snackbarHostState)
    val coroutineScope = rememberCoroutineScope()
    var shareTarget by remember { mutableStateOf<VocabShareTarget?>(null) }
    var editingGroup by remember { mutableStateOf<VocabAccordionGroupItem?>(null) }

    LaunchedEffect(shareMessage.value) {
        val msg = shareMessage.value ?: return@LaunchedEffect
        shareTarget = null
        snackbarHostState.showSnackbar(msg)
        onClearShareMessage()
    }

    editingGroup?.let { group ->
        EditGroupDialog(
            initialTitle = group.title,
            memberDecks = group.decks.map { it.deckId to it.title },
            onDismiss = { editingGroup = null },
            onSave = { newTitle, keptIds ->
                onUpdateAccordionGroup(group.id, newTitle, keptIds)
            },
            onUngroupAll = {
                onUngroupAccordion(group.id)
            }
        )
    }

    shareTarget?.let { target ->
        ShareDeckDialog(
            initialTitle = target.title,
            isGroup = target is VocabShareTarget.Group,
            isSubmitting = shareBusy.value,
            onDismiss = { shareTarget = null },
            onExportJson = {
                coroutineScope.launch {
                    val jsonText = when (target) {
                        is VocabShareTarget.Deck -> onExportDeckJson(target.item.deckId)
                        is VocabShareTarget.Group -> onExportGroupJson(target.item.id)
                    }
                    if (!jsonText.isNullOrBlank()) {
                        sharer.share(jsonText)
                    } else {
                        snackbarHostState.showSnackbar("Failed to export JSON")
                    }
                }
            },
            onShareToDatabase = { title, creator ->
                when (target) {
                    is VocabShareTarget.Deck -> onShareDeckToDatabase(target.item.deckId, title, creator)
                    is VocabShareTarget.Group -> onShareGroupToDatabase(target.item.id, title, creator)
                }
            }
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = screenState.value,
            transitionSpec = { fadeIn() togetherWith fadeOut() using snapSizeTransform() },
            modifier = Modifier.fillMaxSize()
        ) { state ->
            when (state) {
                ScreenState.Loading -> FancyLoading(Modifier.fillMaxSize().wrapContentSize())
                is ScreenState.Loaded -> {
                    val isCompletelyEmpty = state.listState.items.isEmpty() &&
                        state.accordionGroups.isEmpty() &&
                        !showArchived.value

                    if (isCompletelyEmpty) {
                        DeckDashboardEmptyState()
                    } else {
                        val practiceType = remember {
                            derivedStateOf { state.selectedPracticeTypeItem.value.practiceType }
                        }
                        DeckDashboardLoadedStateContainer(extraListSpacerState) {
                            deckDashboardListModeButtons(
                                listState = state.listState,
                                mergeDecks = mergeDecks,
                                sortDecks = sortDecks,
                                deleteDecks = deleteDecks,
                                existingGroups = state.accordionGroups.map { it.id to it.title },
                                onAddToExistingGroup = onAddDecksToGroup,
                                showArchived = showArchived.value,
                                onToggleArchivedView = onToggleArchivedView
                            )

                            when (val currentMode = state.listState.mode.value) {
                                is DeckDashboardListMode.Browsing -> {
                                    if (state.listState.items.isEmpty() && state.accordionGroups.isEmpty()) {
                                        item("archived_empty_vocab") {
                                            Text(
                                                text = "No archived vocabulary decks.",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 24.dp, vertical = 40.dp)
                                            )
                                        }
                                    } else {
                                        addVocabAccordionGroups(
                                            scope = this,
                                            groups = state.accordionGroups,
                                            deckMetadata = state.deckMetadata,
                                            archivedDeckIds = state.archivedDeckIds,
                                            practiceType = practiceType,
                                            showNewIndicator = state.listState.showDailyNewIndicator,
                                            onPlayGroup = { startGroupPractice(it, practiceType.value) },
                                            onEditGroup = { editingGroup = it },
                                            onUngroup = { onUngroupAccordion(it.id) },
                                            onToggleArchiveGroup = { onSetGroupArchived(it.id, !it.isArchived) },
                                            onShareGroup = { shareTarget = VocabShareTarget.Group(it) },
                                            onShareDeck = { shareTarget = VocabShareTarget.Deck(it) },
                                            onToggleArchiveDeck = { onSetDeckArchived(it.deckId, it.deckId !in state.archivedDeckIds) },
                                            navigateToDetails = navigateToDeckDetails,
                                            navigateToEdit = navigateToDeckEdit,
                                            navigateToPractice = startQuickPractice
                                        )
                                        state.listState.addBrowseItems(
                                            scope = this,
                                            practiceType = practiceType,
                                            deckMetadata = state.deckMetadata,
                                            archivedDeckIds = state.archivedDeckIds,
                                            showNewIndicator = state.listState.showDailyNewIndicator,
                                            onShareDeck = { shareTarget = VocabShareTarget.Deck(it) },
                                            onToggleArchiveDeck = { onSetDeckArchived(it.deckId, it.deckId !in state.archivedDeckIds) },
                                            navigateToDetails = navigateToDeckDetails,
                                            navigateToEdit = navigateToDeckEdit,
                                            navigateToPractice = startQuickPractice
                                        )
                                    }
                                }

                                is DeckDashboardListMode.MergeMode -> {
                                    state.listState.addMergeItems(
                                        scope = this,
                                        listMode = currentMode
                                    )
                                }

                                is DeckDashboardListMode.SortMode -> {
                                    state.listState.addSortItems(
                                        scope = this,
                                        listMode = currentMode
                                    )
                                }

                                is DeckDashboardListMode.SelectMode -> {
                                    state.listState.addSelectItems(
                                        scope = this,
                                        listMode = currentMode
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        VocabDashboardBottomBarUI(
            state = screenState,
            navigateToDeckPicker = createDeck,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .onGloballyPositioned { extraListSpacerState.updateOverlay(it) }
        )

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 80.dp)
        )
    }
}

private fun addVocabAccordionGroups(
    scope: LazyListScope,
    groups: List<VocabAccordionGroupItem>,
    deckMetadata: Map<Long, DeckExtraMetadata>,
    archivedDeckIds: Set<Long>,
    practiceType: State<ScreenVocabPracticeType>,
    showNewIndicator: Boolean,
    onPlayGroup: (VocabAccordionGroupItem) -> Unit,
    onEditGroup: (VocabAccordionGroupItem) -> Unit,
    onUngroup: (VocabAccordionGroupItem) -> Unit,
    onToggleArchiveGroup: (VocabAccordionGroupItem) -> Unit,
    onShareGroup: (VocabAccordionGroupItem) -> Unit,
    onShareDeck: (VocabDeckDashboardItem) -> Unit,
    onToggleArchiveDeck: (VocabDeckDashboardItem) -> Unit,
    navigateToDetails: (VocabDeckDashboardItem) -> Unit,
    navigateToEdit: (VocabDeckDashboardItem) -> Unit,
    navigateToPractice: (VocabDeckDashboardItem, ScreenVocabPracticeType, List<Long>, DeckExtraMetadata?) -> Unit
) = scope.apply {
    items(
        items = groups,
        key = { "vocab_group_${it.id}" }
    ) { group ->
        AccordionDeckGroupCard(
            groupKey = group.id,
            title = group.title,
            deckCount = group.decks.size,
            creatorName = group.creator,
            isArchived = group.isArchived,
            onPlayGroup = { onPlayGroup(group) },
            playLabel = "Play All",
            onEdit = { onEditGroup(group) },
            onUngroup = { onUngroup(group) },
            onToggleArchive = { onToggleArchiveGroup(group) },
            onShare = { onShareGroup(group) }
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                group.decks.forEach { item ->
                    val studyProgress = remember {
                        derivedStateOf { item.studyProgress.getValue(practiceType.value) }
                    }
                    val meta = deckMetadata[item.deckId]
                    DeckDashboardListItem(
                        itemKey = item.deckId,
                        title = item.title,
                        elapsedSinceLastReview = item.elapsedSinceLastReview,
                        showNewIndicator = showNewIndicator,
                        studyProgress = studyProgress.value,
                        isArchived = item.deckId in archivedDeckIds,
                        onDetailsClick = { navigateToDetails(item) },
                        onEditClick = { navigateToEdit(item) },
                        onArchiveClick = { onToggleArchiveDeck(item) },
                        onShareClick = { onShareDeck(item) },
                        navigateToPractice = { navigateToPractice(item, practiceType.value, it, meta) }
                    )
                }
            }
        }
    }
}

private fun DeckDashboardListState.addBrowseItems(
    scope: LazyListScope,
    practiceType: State<ScreenVocabPracticeType>,
    deckMetadata: Map<Long, DeckExtraMetadata>,
    archivedDeckIds: Set<Long>,
    showNewIndicator: Boolean,
    onShareDeck: (VocabDeckDashboardItem) -> Unit,
    onToggleArchiveDeck: (VocabDeckDashboardItem) -> Unit,
    navigateToDetails: (VocabDeckDashboardItem) -> Unit,
    navigateToEdit: (VocabDeckDashboardItem) -> Unit,
    navigateToPractice: (VocabDeckDashboardItem, ScreenVocabPracticeType, List<Long>, DeckExtraMetadata?) -> Unit,
) = scope.apply {
    val uniqueItems = items.distinctBy { it.deckId }
    items(
        items = uniqueItems,
        key = { "${DeckDashboardListMode.Browsing::class.simpleName}_${it.deckId}" }
    ) { item ->
        item as VocabDeckDashboardItem
        val studyProgress = remember {
            derivedStateOf { item.studyProgress.getValue(practiceType.value) }
        }
        val meta = deckMetadata[item.deckId]
        DeckDashboardListItem(
            itemKey = item.deckId,
            title = item.title,
            elapsedSinceLastReview = item.elapsedSinceLastReview,
            showNewIndicator = showNewIndicator,
            studyProgress = studyProgress.value,
            isArchived = item.deckId in archivedDeckIds,
            onDetailsClick = { navigateToDetails(item) },
            onEditClick = { navigateToEdit(item) },
            onArchiveClick = { onToggleArchiveDeck(item) },
            onShareClick = { onShareDeck(item) },
            navigateToPractice = { navigateToPractice(item, practiceType.value, it, meta) }
        )
    }
}
