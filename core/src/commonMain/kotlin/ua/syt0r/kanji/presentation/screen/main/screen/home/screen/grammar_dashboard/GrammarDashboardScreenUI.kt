package ua.syt0r.kanji.presentation.screen.main.screen.home.screen.grammar_dashboard

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mediation
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.BorderStroke
import kotlinx.coroutines.launch
import ua.syt0r.kanji.core.grammar.GeminiApiUsageStats
import ua.syt0r.kanji.core.grammar.GeminiApiUsageTracker
import ua.syt0r.kanji.core.grammar.GeminiUsageSafetyLevel
import ua.syt0r.kanji.core.grammar.RemoteGrammarPack
import ua.syt0r.kanji.core.learn.LearnContentType
import ua.syt0r.kanji.core.learn.PackSourceTab
import ua.syt0r.kanji.presentation.common.AppDropdownMenu
import ua.syt0r.kanji.presentation.common.AppDropdownMenuItem
import ua.syt0r.kanji.presentation.common.MultiplatformBackHandler
import ua.syt0r.kanji.presentation.common.MultiplatformDialog
import ua.syt0r.kanji.presentation.common.ScreenGrammarPracticeType
import ua.syt0r.kanji.presentation.common.resources.string.resolveString
import ua.syt0r.kanji.presentation.common.theme.appCardBorder
import ua.syt0r.kanji.presentation.common.theme.appColors
import ua.syt0r.kanji.presentation.common.theme.extraColorScheme
import ua.syt0r.kanji.presentation.common.ui.FancyLoading
import ua.syt0r.kanji.presentation.common.ui.FuriganaLearnText
import ua.syt0r.kanji.presentation.screen.main.screen.deck_details.rememberPracticeSharer
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.AccordionDeckGroupCard
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.AssignToGroupDialog
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.EditGroupDialog
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.ShareDeckDialog
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.withSwappedItems
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.grammar_dashboard.GrammarDashboardScreenContract.CatalogState
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.grammar_dashboard.GrammarDashboardScreenContract.ScreenState

private sealed interface GrammarListMode {
    data object Browsing : GrammarListMode
    data object Sort : GrammarListMode
    data class Group(val initialSelected: Set<Long> = emptySet()) : GrammarListMode
    data object Select : GrammarListMode
}

private sealed interface ShareTarget {
    val title: String

    data class Deck(val item: GrammarDeckItem) : ShareTarget {
        override val title: String get() = item.title
    }

    data class Group(val item: GrammarAccordionGroupItem) : ShareTarget {
        override val title: String get() = item.title
    }
}

@Composable
fun GrammarDashboardScreenUI(
    screenState: State<ScreenState>,
    catalogState: State<CatalogState>,
    geminiApiKey: State<String>,
    furiganaEnabled: State<Boolean>,
    selectedContentType: State<LearnContentType?>,
    catalogSource: State<PackSourceTab>,
    showArchived: State<Boolean>,
    shareBusy: State<Boolean>,
    shareMessage: State<String?>,
    onSelectContentType: (LearnContentType?) -> Unit,
    onSelectCatalogSource: (PackSourceTab) -> Unit,
    onToggleArchivedView: () -> Unit,
    onCatalogOpened: () -> Unit,
    onCatalogRefresh: () -> Unit,
    onDownloadPack: (RemoteGrammarPack) -> Unit,
    onCreateEmptyDeck: (String) -> Unit,
    onCreateStructuredDeck: (
        title: String,
        level: String,
        description: String,
        points: List<ua.syt0r.kanji.core.user_data.database.GrammarPointData>
    ) -> Unit,
    onOpenCreateEmptyScreen: (LearnContentType, String) -> Unit,
    onDeleteDeck: (GrammarDeckItem) -> Unit,
    onDeleteDecks: (List<Long>) -> Unit,
    onCreateAccordionGroup: (String, List<Long>) -> Unit,
    onUngroupAccordion: (String) -> Unit,
    onUpdateAccordionGroup: (String, String, List<Long>) -> Unit = { _, _, _ -> },
    onAddDecksToGroup: (String, List<Long>) -> Unit = { _, _ -> },
    onSetDeckArchived: (Long, Boolean) -> Unit,
    onSetGroupArchived: (String, Boolean) -> Unit,
    onSortDecks: (List<Long>, Boolean) -> Unit,
    onSaveLearnSettings: (String, Boolean) -> Unit,
    onExportDeckJson: suspend (Long) -> String?,
    onExportGroupJson: suspend (String) -> String?,
    onShareDeckToDatabase: (Long, String, String) -> Unit,
    onShareGroupToDatabase: (String, String, String) -> Unit,
    onClearShareMessage: () -> Unit,
    onStartPractice: (GrammarDeckItem, GrammarDeckPracticeItem) -> Unit,
    onStartGroupRead: (GrammarAccordionGroupItem) -> Unit
) {
    val activeCategory = selectedContentType.value
    var showCatalogDialog by rememberSaveable { mutableStateOf(false) }
    var showSettingsDialog by rememberSaveable { mutableStateOf(false) }
    var deckToDelete by remember { mutableStateOf<GrammarDeckItem?>(null) }
    var lockedTestDeckTitle by remember { mutableStateOf<String?>(null) }
    var listMode by remember { mutableStateOf<GrammarListMode>(GrammarListMode.Browsing) }
    var shareTarget by remember { mutableStateOf<ShareTarget?>(null) }
    var editingGroup by remember { mutableStateOf<GrammarAccordionGroupItem?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val sharer = rememberPracticeSharer(snackbarHostState)
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(shareMessage.value) {
        val msg = shareMessage.value ?: return@LaunchedEffect
        shareTarget = null
        snackbarHostState.showSnackbar(msg)
        onClearShareMessage()
    }

    if (activeCategory != null) {
        MultiplatformBackHandler(onBack = {
            if (listMode != GrammarListMode.Browsing) {
                listMode = GrammarListMode.Browsing
            } else {
                onSelectContentType(null)
            }
        })
    }

    if (showCatalogDialog && activeCategory != null) {
        LaunchedEffect(activeCategory, catalogSource.value) { onCatalogOpened() }
        LearnCatalogDialog(
            contentType = activeCategory,
            selectedSource = catalogSource.value,
            catalogState = catalogState,
            onSelectSource = onSelectCatalogSource,
            onDismissRequest = { showCatalogDialog = false },
            onRefresh = onCatalogRefresh,
            onDownloadPack = onDownloadPack,
            onCreateEmptyDeck = {
                onCreateEmptyDeck(it)
                showCatalogDialog = false
            },
            onOpenCreateEmpty = { draftTitle ->
                showCatalogDialog = false
                onOpenCreateEmptyScreen(activeCategory, draftTitle)
            }
        )
    }

    if (showSettingsDialog) {
        GrammarSettingsDialog(
            currentKey = geminiApiKey.value,
            currentFuriganaEnabled = furiganaEnabled.value,
            onDismissRequest = { showSettingsDialog = false },
            onSave = { key, furigana ->
                onSaveLearnSettings(key, furigana)
                showSettingsDialog = false
            }
        )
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
            isGroup = target is ShareTarget.Group,
            isSubmitting = shareBusy.value,
            onDismiss = { shareTarget = null },
            onExportJson = {
                coroutineScope.launch {
                    val jsonText = when (target) {
                        is ShareTarget.Deck -> onExportDeckJson(target.item.deckId)
                        is ShareTarget.Group -> onExportGroupJson(target.item.id)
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
                    is ShareTarget.Deck -> onShareDeckToDatabase(target.item.deckId, title, creator)
                    is ShareTarget.Group -> onShareGroupToDatabase(target.item.id, title, creator)
                }
            }
        )
    }

    lockedTestDeckTitle?.let { title ->
        MultiplatformDialog(
            onDismissRequest = { lockedTestDeckTitle = null },
            title = { Text("Test Locked") },
            content = {
                Text("Complete all quizzes in \"$title\" first to unlock the AI-generated multiple-choice test.")
            },
            buttons = {
                TextButton(onClick = { lockedTestDeckTitle = null }) {
                    Text(resolveString { grammar.closeButton })
                }
            }
        )
    }

    deckToDelete?.let { deck ->
        val strings = resolveString { grammar }
        MultiplatformDialog(
            onDismissRequest = { deckToDelete = null },
            title = { Text(strings.deleteDeckDialogTitle) },
            content = { Text(strings.deleteDeckDialogMessage(deck.title)) },
            buttons = {
                TextButton(onClick = { deckToDelete = null }) {
                    Text(strings.closeButton)
                }
                TextButton(
                    onClick = {
                        onDeleteDeck(deck)
                        deckToDelete = null
                    }
                ) {
                    Text(strings.deleteDeckButton)
                }
            }
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (activeCategory != null && listMode == GrammarListMode.Browsing && !showArchived.value) {
                FloatingActionButton(
                    onClick = { showCatalogDialog = true },
                    modifier = Modifier.testTag("grammar_add_pack_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = resolveString { grammar.addPackButton })
                }
            }
        }
    ) { innerPadding ->

        AnimatedContent(
            targetState = screenState.value,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            modifier = Modifier.fillMaxSize().padding(innerPadding)
        ) { state ->
            when (state) {
                ScreenState.Loading -> {
                    FancyLoading(Modifier.fillMaxSize().wrapContentSize())
                }

                is ScreenState.Loaded -> {
                    if (activeCategory == null) {
                        LearnCategoryHub(
                            hubStats = state.hubStats,
                            onSelectCategory = {
                                listMode = GrammarListMode.Browsing
                                onSelectContentType(it)
                            }
                        )
                    } else {
                        val allSelectableDecks = remember(state.decks, state.accordionGroups) {
                            state.decks + state.accordionGroups.flatMap { it.decks }
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .wrapContentWidth()
                                .widthIn(max = 480.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = {
                                        listMode = GrammarListMode.Browsing
                                        onSelectContentType(null)
                                    },
                                    modifier = Modifier.testTag("learn_back_to_hub_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Back to Learn"
                                    )
                                }
                                Text(
                                    text = if (showArchived.value) "${activeCategory.label} · Archived"
                                    else activeCategory.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            var selectedIds by remember(listMode) {
                                mutableStateOf(
                                    if (listMode is GrammarListMode.Group) {
                                        (listMode as GrammarListMode.Group).initialSelected
                                    } else emptySet()
                                )
                            }
                            var groupTitle by remember(listMode) { mutableStateOf("") }
                            var reorderedDecks by remember(listMode, state.decks) {
                                mutableStateOf(state.decks)
                            }
                            var sortByReviewTime by remember(listMode, state.sortByReviewTime) {
                                mutableStateOf(state.sortByReviewTime)
                            }

                            GrammarSubheaderBar(
                                mode = listMode,
                                showArchived = showArchived.value,
                                hasDecks = allSelectableDecks.isNotEmpty(),
                                canGroup = allSelectableDecks.size > 1,
                                selectedIds = selectedIds,
                                groupTitle = groupTitle,
                                existingGroups = state.accordionGroups.map { it.id to it.title },
                                onModeChange = { listMode = it },
                                onToggleArchived = {
                                    listMode = GrammarListMode.Browsing
                                    onToggleArchivedView()
                                },
                                onApplySort = {
                                    onSortDecks(reorderedDecks.map { it.deckId }, sortByReviewTime)
                                    listMode = GrammarListMode.Browsing
                                },
                                onApplyGroup = {
                                    onCreateAccordionGroup(groupTitle, selectedIds.toList())
                                    listMode = GrammarListMode.Browsing
                                },
                                onAddToExistingGroup = { groupId ->
                                    onAddDecksToGroup(groupId, selectedIds.toList())
                                    listMode = GrammarListMode.Browsing
                                },
                                onDeleteSelected = {
                                    onDeleteDecks(selectedIds.toList())
                                    listMode = GrammarListMode.Browsing
                                },
                                onSettingsClick = { showSettingsDialog = true }
                            )

                            if (state.decks.isEmpty() && state.accordionGroups.isEmpty()) {
                                EmptyState(
                                    category = activeCategory,
                                    isArchiveView = showArchived.value,
                                    onAddClick = { showCatalogDialog = true },
                                    onExitArchive = onToggleArchivedView
                                )
                            } else {
                                when (listMode) {
                                    GrammarListMode.Browsing -> DeckList(
                                        accordionGroups = state.accordionGroups,
                                        decks = state.decks,
                                        furiganaEnabled = furiganaEnabled.value,
                                        onDeleteRequest = { deckToDelete = it },
                                        onShareDeck = { shareTarget = ShareTarget.Deck(it) },
                                        onShareGroup = { shareTarget = ShareTarget.Group(it) },
                                        onToggleArchiveDeck = { deck ->
                                            onSetDeckArchived(deck.deckId, !deck.isArchived)
                                        },
                                        onToggleArchiveGroup = { group ->
                                            onSetGroupArchived(group.id, !group.isArchived)
                                        },
                                        onEditGroup = { editingGroup = it },
                                        onUngroupAccordion = { onUngroupAccordion(it.id) },
                                        onPlayGroup = onStartGroupRead,
                                        onPracticeClick = { deck, practiceItem ->
                                            when (practiceItem.practiceType) {
                                                ScreenGrammarPracticeType.Read,
                                                ScreenGrammarPracticeType.Quiz -> {
                                                    onStartPractice(deck, practiceItem)
                                                }

                                                ScreenGrammarPracticeType.Test -> {
                                                    if (deck.isQuizCompletedForChapter || deck.hasCachedTest) {
                                                        onStartPractice(deck, practiceItem)
                                                    } else {
                                                        lockedTestDeckTitle = deck.title
                                                    }
                                                }
                                            }
                                        }
                                    )

                                    GrammarListMode.Sort -> GrammarSortList(
                                        decks = reorderedDecks,
                                        sortByReviewTime = sortByReviewTime,
                                        onToggleSortByTime = { sortByReviewTime = it },
                                        onReorder = { reorderedDecks = it }
                                    )

                                    is GrammarListMode.Group -> GrammarGroupList(
                                        decks = allSelectableDecks,
                                        title = groupTitle,
                                        selectedIds = selectedIds,
                                        onTitleChange = { groupTitle = it },
                                        onToggleDeck = { id ->
                                            selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
                                        },
                                        onClearSelection = { selectedIds = emptySet() }
                                    )

                                    GrammarListMode.Select -> GrammarSelectList(
                                        decks = allSelectableDecks,
                                        selectedIds = selectedIds,
                                        onToggleDeck = { id ->
                                            selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
                                        },
                                        onToggleAll = {
                                            selectedIds = if (selectedIds.size == allSelectableDecks.size) emptySet()
                                            else allSelectableDecks.map { it.deckId }.toSet()
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GrammarSubheaderBar(
    mode: GrammarListMode,
    showArchived: Boolean,
    hasDecks: Boolean,
    canGroup: Boolean,
    selectedIds: Set<Long>,
    groupTitle: String,
    existingGroups: List<Pair<String, String>> = emptyList(),
    onModeChange: (GrammarListMode) -> Unit,
    onToggleArchived: () -> Unit,
    onApplySort: () -> Unit,
    onApplyGroup: () -> Unit,
    onAddToExistingGroup: (String) -> Unit = {},
    onDeleteSelected: () -> Unit,
    onSettingsClick: () -> Unit
) {
    val corner = 12.dp
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showAssignGroupDialog by remember { mutableStateOf(false) }

    if (showDeleteConfirm) {
        MultiplatformDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete selected decks?") },
            content = { Text("Delete ${selectedIds.size} selected deck(s)? This cannot be undone.") },
            buttons = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(resolveString { commonDashboard.mergeCancelButton })
                }
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteSelected()
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            }
        )
    }

    if (showAssignGroupDialog) {
        AssignToGroupDialog(
            selectedCount = selectedIds.size,
            existingGroups = existingGroups,
            onDismiss = { showAssignGroupDialog = false },
            onAddToGroup = { groupId -> onAddToExistingGroup(groupId) },
            onCreateNewGroup = { onModeChange(GrammarListMode.Group(selectedIds)) }
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        when (mode) {
            GrammarListMode.Browsing -> {
                SubheaderActionButton(
                    label = resolveString { commonDashboard.sortButton },
                    icon = Icons.AutoMirrored.Filled.Sort,
                    shape = RoundedCornerShape(topStart = corner, bottomStart = corner),
                    enabled = hasDecks,
                    onClick = { onModeChange(GrammarListMode.Sort) },
                    modifier = Modifier.weight(1f)
                )
                SubheaderActionButton(
                    label = "Group",
                    icon = Icons.Default.Mediation,
                    shape = RoundedCornerShape(2.dp),
                    enabled = canGroup,
                    onClick = { onModeChange(GrammarListMode.Group()) },
                    modifier = Modifier.weight(1f)
                )
                SubheaderActionButton(
                    label = "Select",
                    icon = Icons.Default.SelectAll,
                    shape = RoundedCornerShape(2.dp),
                    enabled = hasDecks,
                    onClick = { onModeChange(GrammarListMode.Select) },
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onToggleArchived,
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .background(
                            color = if (showArchived) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(2.dp)
                        )
                        .testTag("learn_archive_toggle_button")
                ) {
                    Icon(
                        imageVector = if (showArchived) Icons.Default.Unarchive else Icons.Default.Archive,
                        contentDescription = if (showArchived) "Show active decks" else "Show archived decks",
                        tint = if (showArchived) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onSettingsClick,
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .background(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(topEnd = corner, bottomEnd = corner)
                        )
                        .testTag("grammar_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = "Learn AI Settings",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            GrammarListMode.Sort -> {
                SubheaderActionButton(
                    label = resolveString { commonDashboard.sortCancelButton },
                    icon = Icons.Default.Clear,
                    shape = RoundedCornerShape(topStart = corner, bottomStart = corner),
                    enabled = true,
                    onClick = { onModeChange(GrammarListMode.Browsing) },
                    modifier = Modifier.weight(1f)
                )
                SubheaderActionButton(
                    label = resolveString { commonDashboard.sortAcceptButton },
                    icon = Icons.Default.Check,
                    shape = RoundedCornerShape(topEnd = corner, bottomEnd = corner),
                    enabled = true,
                    onClick = onApplySort,
                    modifier = Modifier.weight(1f)
                )
            }

            is GrammarListMode.Group -> {
                SubheaderActionButton(
                    label = resolveString { commonDashboard.mergeCancelButton },
                    icon = Icons.Default.Clear,
                    shape = RoundedCornerShape(topStart = corner, bottomStart = corner),
                    enabled = true,
                    onClick = { onModeChange(GrammarListMode.Browsing) },
                    modifier = Modifier.weight(1f)
                )
                SubheaderActionButton(
                    label = "Group",
                    icon = Icons.Default.Check,
                    shape = RoundedCornerShape(topEnd = corner, bottomEnd = corner),
                    enabled = groupTitle.isNotBlank() && selectedIds.size > 1,
                    onClick = onApplyGroup,
                    modifier = Modifier.weight(1f)
                )
            }

            GrammarListMode.Select -> {
                SubheaderActionButton(
                    label = resolveString { commonDashboard.mergeCancelButton },
                    icon = Icons.Default.Clear,
                    shape = RoundedCornerShape(topStart = corner, bottomStart = corner),
                    enabled = true,
                    onClick = { onModeChange(GrammarListMode.Browsing) },
                    modifier = Modifier.weight(1f)
                )
                val canGroupSelection = selectedIds.size > 1 ||
                    (selectedIds.isNotEmpty() && existingGroups.isNotEmpty())
                SubheaderActionButton(
                    label = "Group",
                    icon = Icons.Default.Mediation,
                    shape = RoundedCornerShape(2.dp),
                    enabled = canGroupSelection,
                    onClick = {
                        if (existingGroups.isNotEmpty()) {
                            showAssignGroupDialog = true
                        } else {
                            onModeChange(GrammarListMode.Group(selectedIds))
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
                SubheaderActionButton(
                    label = "Delete",
                    icon = Icons.Default.DeleteOutline,
                    shape = RoundedCornerShape(topEnd = corner, bottomEnd = corner),
                    enabled = selectedIds.isNotEmpty(),
                    onClick = { showDeleteConfirm = true },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun SubheaderActionButton(
    label: String,
    icon: ImageVector,
    shape: RoundedCornerShape,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
        ),
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(18.dp).padding(end = 3.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun GrammarSortList(
    decks: List<GrammarDeckItem>,
    sortByReviewTime: Boolean,
    onToggleSortByTime: (Boolean) -> Unit,
    onReorder: (List<GrammarDeckItem>) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .clickable { onToggleSortByTime(!sortByReviewTime) }
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text(
                text = resolveString { commonDashboard.sortByTimeTitle },
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f)
            )
            Switch(checked = sortByReviewTime, onCheckedChange = onToggleSortByTime)
        }
        decks.forEachIndexed { index, deck ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                Text(
                    text = deck.title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    enabled = !sortByReviewTime && index < decks.lastIndex,
                    onClick = { onReorder(decks.withSwappedItems(index, index + 1)) }
                ) {
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Move down")
                }
                IconButton(
                    enabled = !sortByReviewTime && index > 0,
                    onClick = { onReorder(decks.withSwappedItems(index, index - 1)) }
                ) {
                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Move up")
                }
            }
        }
        Spacer(Modifier.height(72.dp))
    }
}

@Composable
private fun GrammarGroupList(
    decks: List<GrammarDeckItem>,
    title: String,
    selectedIds: Set<Long>,
    onTitleChange: (String) -> Unit,
    onToggleDeck: (Long) -> Unit,
    onClearSelection: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = title,
            onValueChange = onTitleChange,
            label = { Text("Accordion Group Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = resolveString { commonDashboard.mergeSelectedCount(selectedIds.size) },
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onClearSelection, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(resolveString { commonDashboard.mergeClearSelectionButton })
            }
        }
        decks.forEach { deck ->
            val selected = deck.deckId in selectedIds
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.large)
                    .clickable { onToggleDeck(deck.deckId) }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = deck.title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                RadioButton(selected = selected, onClick = { onToggleDeck(deck.deckId) })
            }
        }
        Spacer(Modifier.height(72.dp))
    }
}

@Composable
private fun GrammarSelectList(
    decks: List<GrammarDeckItem>,
    selectedIds: Set<Long>,
    onToggleDeck: (Long) -> Unit,
    onToggleAll: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "${selectedIds.size} selected",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onToggleAll, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(if (selectedIds.size == decks.size) "Clear" else "All")
            }
        }
        decks.forEach { deck ->
            val selected = deck.deckId in selectedIds
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.large)
                    .clickable { onToggleDeck(deck.deckId) }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Icon(
                    imageVector = if (selected) Icons.Default.CheckBox
                    else Icons.Default.CheckBoxOutlineBlank,
                    contentDescription = null,
                    tint = if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = deck.title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Spacer(Modifier.height(72.dp))
    }
}

@Composable
private fun GrammarSettingsDialog(
    currentKey: String,
    currentFuriganaEnabled: Boolean,
    onDismissRequest: () -> Unit,
    onSave: (String, Boolean) -> Unit
) {
    var apiKeyDraft by remember(currentKey) { mutableStateOf(currentKey) }
    var furiganaDraft by remember(currentFuriganaEnabled) { mutableStateOf(currentFuriganaEnabled) }
    val usageStats by GeminiApiUsageTracker.stats.collectAsState()

    LaunchedEffect(Unit) {
        GeminiApiUsageTracker.refreshStats()
    }

    MultiplatformDialog(
        onDismissRequest = onDismissRequest,
        title = { Text("Learn Settings") },
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Optionally provide your own Gemini API key for AI chapter tests and AI Reference translation. Leave blank to use the built-in system AI for tests.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = apiKeyDraft,
                    onValueChange = { apiKeyDraft = it },
                    label = { Text("Gemini API Key (Optional)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth().testTag("grammar_gemini_api_key_input")
                )
                if (apiKeyDraft.isNotBlank()) {
                    TextButton(
                        onClick = { apiKeyDraft = "" },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("Use System Default")
                    }
                }
                GeminiUsageStatsCard(usage = usageStats)
                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { furiganaDraft = !furiganaDraft }
                        .padding(vertical = 4.dp)
                        .testTag("learn_furigana_toggle"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Furigana",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Show kanji readings above text in Learn content and AI tests.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = furiganaDraft,
                        onCheckedChange = { furiganaDraft = it }
                    )
                }
            }
        },
        buttons = {
            TextButton(onClick = onDismissRequest) {
                Text(resolveString { grammar.closeButton })
            }
            Button(onClick = { onSave(apiKeyDraft, furiganaDraft) }) {
                Text("Save")
            }
        }
    )
}

@Composable
private fun GeminiUsageStatsCard(usage: GeminiApiUsageStats) {
    val successColor = MaterialTheme.extraColorScheme.success
    val cautionColor = MaterialTheme.colorScheme.tertiary
    val dangerColor = MaterialTheme.colorScheme.error

    val statusColor = when (usage.safetyLevel) {
        GeminiUsageSafetyLevel.Safe -> successColor
        GeminiUsageSafetyLevel.Caution -> cautionColor
        GeminiUsageSafetyLevel.NearLimit -> dangerColor
    }
    val statusLabel = when {
        usage.lastErrorStatus == 429 -> "Rate limited (429)"
        usage.safetyLevel == GeminiUsageSafetyLevel.Safe -> "Safe"
        usage.safetyLevel == GeminiUsageSafetyLevel.Caution -> "Caution"
        else -> "Near limit"
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth().testTag("gemini_usage_stats_card")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "API Usage Limits",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = statusColor.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }

            UsageLimitRow(
                label = "RPM",
                valueText = "${usage.rpmUsed} / ${usage.rpmLimit}",
                fraction = usage.rpmFraction,
                barColor = statusColor
            )
            UsageLimitRow(
                label = "TPM",
                valueText = "${formatTokenCount(usage.tpmUsed)} / ${formatTokenCount(usage.tpmLimit)}",
                fraction = usage.tpmFraction,
                barColor = statusColor
            )
            UsageLimitRow(
                label = "RPD",
                valueText = "${usage.rpdUsed} / ${usage.rpdLimit}",
                fraction = usage.rpdFraction,
                barColor = statusColor
            )

            Text(
                text = "Local count of Gemini requests from this app vs typical Flash free-tier limits.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun UsageLimitRow(
    label: String,
    valueText: String,
    fraction: Float,
    barColor: androidx.compose.ui.graphics.Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        LinearProgressIndicator(
            progress = { fraction.coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp)),
            color = barColor,
            trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
        )
    }
}

private fun formatTokenCount(tokens: Int): String {
    return if (tokens >= 1000) {
        val k = tokens / 1000
        val rem = (tokens % 1000) / 100
        if (rem > 0 && k < 100) "${k}.${rem}k" else "${k}k"
    } else {
        tokens.toString()
    }
}

@Composable
private fun EmptyState(
    category: LearnContentType,
    isArchiveView: Boolean,
    onAddClick: () -> Unit,
    onExitArchive: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .wrapContentSize()
            .widthIn(max = 360.dp)
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = category.badge,
            style = MaterialTheme.typography.displayLarge,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = if (isArchiveView) "No archived ${category.label} decks"
            else "No ${category.label} decks yet",
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center
        )
        Text(
            text = if (isArchiveView) "Archive decks you want to pause and restore them anytime."
            else "Add packs from General or Sharing Deck catalog to start learning.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (isArchiveView) {
            Button(onClick = onExitArchive) { Text("Back to Active") }
        } else {
            Button(onClick = onAddClick) { Text(resolveString { grammar.addPackButton }) }
        }
    }
}

@Composable
private fun DeckList(
    accordionGroups: List<GrammarAccordionGroupItem>,
    decks: List<GrammarDeckItem>,
    furiganaEnabled: Boolean,
    onDeleteRequest: (GrammarDeckItem) -> Unit,
    onShareDeck: (GrammarDeckItem) -> Unit,
    onShareGroup: (GrammarAccordionGroupItem) -> Unit,
    onToggleArchiveDeck: (GrammarDeckItem) -> Unit,
    onToggleArchiveGroup: (GrammarAccordionGroupItem) -> Unit,
    onEditGroup: (GrammarAccordionGroupItem) -> Unit = {},
    onUngroupAccordion: (GrammarAccordionGroupItem) -> Unit,
    onPlayGroup: (GrammarAccordionGroupItem) -> Unit,
    onPracticeClick: (GrammarDeckItem, GrammarDeckPracticeItem) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        accordionGroups.forEach { group ->
            AccordionDeckGroupCard(
                groupKey = group.id,
                title = group.title,
                deckCount = group.decks.size,
                creatorName = group.creator,
                isArchived = group.isArchived,
                onPlayGroup = { onPlayGroup(group) },
                playLabel = "Read All",
                onEdit = { onEditGroup(group) },
                onUngroup = { onUngroupAccordion(group) },
                onToggleArchive = { onToggleArchiveGroup(group) },
                onShare = { onShareGroup(group) }
            ) {
                group.decks.forEach { deck ->
                    GrammarDeckCard(
                        deck = deck,
                        furiganaEnabled = furiganaEnabled,
                        onDeleteRequest = { onDeleteRequest(deck) },
                        onShareRequest = { onShareDeck(deck) },
                        onToggleArchiveRequest = { onToggleArchiveDeck(deck) },
                        onPracticeClick = { onPracticeClick(deck, it) },
                        modifier = Modifier.padding(horizontal = 10.dp)
                    )
                }
            }
        }
        decks.forEach { deck ->
            GrammarDeckCard(
                deck = deck,
                furiganaEnabled = furiganaEnabled,
                onDeleteRequest = { onDeleteRequest(deck) },
                onShareRequest = { onShareDeck(deck) },
                onToggleArchiveRequest = { onToggleArchiveDeck(deck) },
                onPracticeClick = { onPracticeClick(deck, it) },
                modifier = Modifier.padding(horizontal = 20.dp)
            )
        }
        Spacer(Modifier.height(72.dp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GrammarDeckCard(
    deck: GrammarDeckItem,
    furiganaEnabled: Boolean,
    onDeleteRequest: () -> Unit,
    onShareRequest: () -> Unit,
    onToggleArchiveRequest: () -> Unit,
    onPracticeClick: (GrammarDeckPracticeItem) -> Unit,
    modifier: Modifier = Modifier
) {
    var showMenu by remember { mutableStateOf(false) }
    val appColors = MaterialTheme.appColors

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .combinedClickable(
                onClick = {},
                onLongClick = { showMenu = true }
            )
            .testTag("grammar_deck_${deck.deckId}"),
        shape = MaterialTheme.shapes.medium,
        color = appColors.card,
        contentColor = appColors.textPrimary,
        border = appCardBorder(),
        tonalElevation = if (appColors.useCardBorder) 0.dp else 1.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    val metaRow = buildList {
                        if (deck.level.isNotBlank()) add(deck.level)
                        if (deck.creator.isNotBlank()) add("by ${deck.creator}")
                    }
                    if (metaRow.isNotEmpty()) {
                        Text(
                            text = metaRow.joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    FuriganaLearnText(
                        text = deck.title,
                        showFurigana = furiganaEnabled,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = appColors.textPrimary
                    )
                    Text(
                        text = resolveString { grammar.catalogPointCount }(deck.pointCount),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Box {
                    IconButton(onClick = { showMenu = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Deck options")
                    }
                    AppDropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false }
                    ) {
                        AppDropdownMenuItem(
                            onClick = {
                                showMenu = false
                                onShareRequest()
                            }
                        ) {
                            Icon(Icons.Default.Share, null)
                            Text("Share")
                        }
                        AppDropdownMenuItem(
                            onClick = {
                                showMenu = false
                                onToggleArchiveRequest()
                            }
                        ) {
                            Icon(
                                imageVector = if (deck.isArchived) Icons.Default.Unarchive else Icons.Default.Archive,
                                contentDescription = null
                            )
                            Text(if (deck.isArchived) "Unarchive" else "Archive")
                        }
                        AppDropdownMenuItem(
                            onClick = {
                                showMenu = false
                                onDeleteRequest()
                            }
                        ) {
                            Icon(Icons.Outlined.Delete, null)
                            Text(resolveString { grammar.deleteDeckButton })
                        }
                    }
                }
            }

            if (deck.description.isNotBlank()) {
                FuriganaLearnText(
                    text = deck.description,
                    showFurigana = furiganaEnabled,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                deck.practiceItems.forEach { practiceItem ->
                    val isLocked = practiceItem.practiceType == ScreenGrammarPracticeType.Test &&
                        !deck.isQuizCompletedForChapter && !deck.hasCachedTest
                    PracticeTile(
                        practiceItem = practiceItem,
                        isLocked = isLocked,
                        hasCachedTest = deck.hasCachedTest &&
                            practiceItem.practiceType == ScreenGrammarPracticeType.Test,
                        onClick = { onPracticeClick(practiceItem) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun PracticeTile(
    practiceItem: GrammarDeckPracticeItem,
    isLocked: Boolean,
    hasCachedTest: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isCompleted = !isLocked && practiceItem.combinedCards.isEmpty() && practiceItem.allCards.isNotEmpty()
    val appColors = MaterialTheme.appColors
    val doneColor = MaterialTheme.colorScheme.primary
    val containerColor = when {
        isLocked -> appColors.progressTrack.copy(alpha = 0.35f)
        isCompleted -> doneColor.copy(alpha = 0.12f)
        else -> appColors.progressTrack.copy(alpha = 0.55f)
    }

    val subLabel = when {
        isLocked -> "Locked"
        isCompleted && practiceItem.totalReps > 0 -> "Done · ${practiceItem.totalReps}x"
        isCompleted -> "Done"
        hasCachedTest -> "Saved AI"
        practiceItem.practiceType == ScreenGrammarPracticeType.Quiz -> "20 Q"
        else -> "Open"
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag("grammar_practice_${practiceItem.practiceType.name}")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = resolveString(practiceItem.practiceType.titleResolver),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = when {
                        isLocked -> appColors.textMuted
                        isCompleted -> doneColor
                        else -> appColors.textPrimary
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isLocked) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "Locked",
                        tint = appColors.textMuted,
                        modifier = Modifier.size(14.dp)
                    )
                } else if (isCompleted) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = "Done",
                        tint = doneColor,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
            Text(
                text = subLabel,
                style = MaterialTheme.typography.labelSmall,
                color = if (isCompleted) doneColor else appColors.textMuted,
                maxLines = 1
            )
        }
    }
}
