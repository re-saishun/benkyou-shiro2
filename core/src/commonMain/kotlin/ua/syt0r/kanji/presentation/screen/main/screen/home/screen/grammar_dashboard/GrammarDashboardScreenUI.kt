package ua.syt0r.kanji.presentation.screen.main.screen.home.screen.grammar_dashboard

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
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
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import ua.syt0r.kanji.core.grammar.GrammarPackStatus
import ua.syt0r.kanji.core.grammar.RemoteGrammarPack
import ua.syt0r.kanji.presentation.common.AppDropdownMenu
import ua.syt0r.kanji.presentation.common.AppDropdownMenuItem
import ua.syt0r.kanji.presentation.common.MultiplatformDialog
import ua.syt0r.kanji.presentation.common.ScreenGrammarPracticeType
import ua.syt0r.kanji.presentation.common.resources.string.resolveString
import ua.syt0r.kanji.presentation.common.theme.appCardBorder
import ua.syt0r.kanji.presentation.common.theme.appColors
import ua.syt0r.kanji.presentation.common.ui.FancyLoading
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.withSwappedItems
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.grammar_dashboard.GrammarDashboardScreenContract.CatalogState
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.grammar_dashboard.GrammarDashboardScreenContract.ScreenState
import ua.syt0r.kanji.presentation.screen.main.screen.practice_grammar.data.GrammarReadMode

private sealed interface GrammarListMode {
    data object Browsing : GrammarListMode
    data object Sort : GrammarListMode
    data class Group(val initialSelected: Set<Long> = emptySet()) : GrammarListMode
    data object Select : GrammarListMode
}

@Composable
fun GrammarDashboardScreenUI(
    screenState: State<ScreenState>,
    catalogState: State<CatalogState>,
    geminiApiKey: State<String>,
    onCatalogOpened: () -> Unit,
    onCatalogRefresh: () -> Unit,
    onDownloadPack: (RemoteGrammarPack) -> Unit,
    onCreateEmptyDeck: (String) -> Unit,
    onDeleteDeck: (GrammarDeckItem) -> Unit,
    onDeleteDecks: (List<Long>) -> Unit,
    onMergeDecks: (String, List<Long>) -> Unit,
    onSortDecks: (List<Long>, Boolean) -> Unit,
    onSaveGeminiApiKey: (String) -> Unit,
    onStartPractice: (GrammarDeckItem, GrammarDeckPracticeItem, GrammarReadMode) -> Unit
) {

    var showCatalogDialog by rememberSaveable { mutableStateOf(false) }
    var showSettingsDialog by rememberSaveable { mutableStateOf(false) }
    var deckToDelete by remember { mutableStateOf<GrammarDeckItem?>(null) }
    var lockedTestDeckTitle by remember { mutableStateOf<String?>(null) }
    var readModePickerTarget by remember { mutableStateOf<Pair<GrammarDeckItem, GrammarDeckPracticeItem>?>(null) }
    var listMode by remember { mutableStateOf<GrammarListMode>(GrammarListMode.Browsing) }

    if (showCatalogDialog) {
        LaunchedEffect(Unit) { onCatalogOpened() }
        GrammarCatalogDialog(
            catalogState = catalogState,
            onDismissRequest = { showCatalogDialog = false },
            onRefresh = onCatalogRefresh,
            onDownloadPack = onDownloadPack,
            onCreateEmptyDeck = {
                onCreateEmptyDeck(it)
                showCatalogDialog = false
            }
        )
    }

    if (showSettingsDialog) {
        GrammarSettingsDialog(
            currentKey = geminiApiKey.value,
            onDismissRequest = { showSettingsDialog = false },
            onSave = {
                onSaveGeminiApiKey(it)
                showSettingsDialog = false
            }
        )
    }

    readModePickerTarget?.let { (deck, practiceItem) ->
        ReadModePickerDialog(
            deckTitle = deck.title,
            onDismissRequest = { readModePickerTarget = null },
            onSelect = { mode ->
                readModePickerTarget = null
                onStartPractice(deck, practiceItem, mode)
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

    Box(Modifier.fillMaxSize()) {

        AnimatedContent(
            targetState = screenState.value,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            modifier = Modifier.fillMaxSize()
        ) { state ->

            when (state) {
                ScreenState.Loading -> {
                    FancyLoading(Modifier.fillMaxSize().wrapContentSize())
                }

                is ScreenState.Loaded -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .wrapContentWidth()
                            .widthIn(max = 480.dp)
                    ) {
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
                            hasDecks = state.decks.isNotEmpty(),
                            canGroup = state.decks.size > 1,
                            selectedIds = selectedIds,
                            groupTitle = groupTitle,
                            onModeChange = { listMode = it },
                            onApplySort = {
                                onSortDecks(reorderedDecks.map { it.deckId }, sortByReviewTime)
                                listMode = GrammarListMode.Browsing
                            },
                            onApplyGroup = {
                                onMergeDecks(groupTitle, selectedIds.toList())
                                listMode = GrammarListMode.Browsing
                            },
                            onDeleteSelected = {
                                onDeleteDecks(selectedIds.toList())
                                listMode = GrammarListMode.Browsing
                            },
                            onSettingsClick = { showSettingsDialog = true }
                        )

                        if (state.decks.isEmpty()) {
                            EmptyState(onAddClick = { showCatalogDialog = true })
                        } else {
                            when (listMode) {
                                GrammarListMode.Browsing -> DeckList(
                                    decks = state.decks,
                                    onDeleteRequest = { deckToDelete = it },
                                    onPracticeClick = { deck, practiceItem ->
                                        when (practiceItem.practiceType) {
                                            ScreenGrammarPracticeType.Read -> {
                                                readModePickerTarget = deck to practiceItem
                                            }

                                            ScreenGrammarPracticeType.Quiz -> {
                                                onStartPractice(deck, practiceItem, GrammarReadMode.Flashcard)
                                            }

                                            ScreenGrammarPracticeType.Test -> {
                                                if (deck.isQuizCompletedForChapter || deck.hasCachedTest) {
                                                    onStartPractice(deck, practiceItem, GrammarReadMode.Flashcard)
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
                                    decks = state.decks,
                                    title = groupTitle,
                                    selectedIds = selectedIds,
                                    onTitleChange = { groupTitle = it },
                                    onToggleDeck = { id ->
                                        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
                                    },
                                    onClearSelection = { selectedIds = emptySet() }
                                )

                                GrammarListMode.Select -> GrammarSelectList(
                                    decks = state.decks,
                                    selectedIds = selectedIds,
                                    onToggleDeck = { id ->
                                        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
                                    },
                                    onToggleAll = {
                                        selectedIds = if (selectedIds.size == state.decks.size) emptySet()
                                        else state.decks.map { it.deckId }.toSet()
                                    }
                                )
                            }
                        }
                    }
                }
            }

        }

        if (listMode == GrammarListMode.Browsing) {
            FloatingActionButton(
                onClick = { showCatalogDialog = true },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp)
                    .testTag("grammar_add_pack_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = resolveString { grammar.addPackButton })
            }
        }

    }

}

@Composable
private fun GrammarSubheaderBar(
    mode: GrammarListMode,
    hasDecks: Boolean,
    canGroup: Boolean,
    selectedIds: Set<Long>,
    groupTitle: String,
    onModeChange: (GrammarListMode) -> Unit,
    onApplySort: () -> Unit,
    onApplyGroup: () -> Unit,
    onDeleteSelected: () -> Unit,
    onSettingsClick: () -> Unit
) {
    val corner = 12.dp
    var showDeleteConfirm by remember { mutableStateOf(false) }

    if (showDeleteConfirm) {
        MultiplatformDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete selected decks?") },
            content = { Text("Delete ${selectedIds.size} selected grammar deck(s)? This cannot be undone.") },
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

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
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
                        contentDescription = "Grammar AI Settings",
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
                    label = resolveString { commonDashboard.mergeAcceptButton },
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
                SubheaderActionButton(
                    label = "Group",
                    icon = Icons.Default.Mediation,
                    shape = RoundedCornerShape(2.dp),
                    enabled = selectedIds.size > 1,
                    onClick = { onModeChange(GrammarListMode.Group(selectedIds)) },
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
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(18.dp).padding(end = 4.dp)
        )
        Text(text = label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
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
            label = { Text(resolveString { commonDashboard.mergeTitleHint }) },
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
    onDismissRequest: () -> Unit,
    onSave: (String) -> Unit
) {
    var apiKeyDraft by remember(currentKey) { mutableStateOf(currentKey) }

    MultiplatformDialog(
        onDismissRequest = onDismissRequest,
        title = { Text("Grammar AI Settings") },
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Optionally provide your own Gemini API key for AI chapter test generation. Leave blank to use the built-in system AI.",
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
            }
        },
        buttons = {
            TextButton(onClick = onDismissRequest) {
                Text(resolveString { grammar.closeButton })
            }
            Button(onClick = { onSave(apiKeyDraft) }) {
                Text("Save")
            }
        }
    )
}

@Composable
private fun ReadModePickerDialog(
    deckTitle: String,
    onDismissRequest: () -> Unit,
    onSelect: (GrammarReadMode) -> Unit
) {
    MultiplatformDialog(
        onDismissRequest = onDismissRequest,
        title = { Text("Choose Read Mode") },
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = deckTitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = { onSelect(GrammarReadMode.Flashcard) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Outlined.Style, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    Text("Flashcard (tap to reveal)")
                }
                OutlinedButton(
                    onClick = { onSelect(GrammarReadMode.Notebook) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Outlined.MenuBook, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    Text("Notebook (show all notes)")
                }
            }
        },
        buttons = {
            TextButton(onClick = onDismissRequest) {
                Text(resolveString { grammar.closeButton })
            }
        }
    )
}

@Composable
private fun EmptyState(onAddClick: () -> Unit) {
    val strings = resolveString { grammar }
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
            text = "文",
            style = MaterialTheme.typography.displayLarge,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = strings.emptyTitle,
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center
        )
        Text(
            text = strings.emptyMessage,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Button(onClick = onAddClick) {
            Text(strings.addPackButton)
        }
    }
}

@Composable
private fun DeckList(
    decks: List<GrammarDeckItem>,
    onDeleteRequest: (GrammarDeckItem) -> Unit,
    onPracticeClick: (GrammarDeckItem, GrammarDeckPracticeItem) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        decks.forEach { deck ->
            GrammarDeckCard(
                deck = deck,
                onDeleteRequest = { onDeleteRequest(deck) },
                onPracticeClick = { onPracticeClick(deck, it) }
            )
        }
        Spacer(Modifier.height(72.dp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GrammarDeckCard(
    deck: GrammarDeckItem,
    onDeleteRequest: () -> Unit,
    onPracticeClick: (GrammarDeckPracticeItem) -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }
    val appColors = MaterialTheme.appColors

    Surface(
        modifier = Modifier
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
                    if (deck.level.isNotBlank()) {
                        Text(
                            text = deck.level,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = deck.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = resolveString { grammar.catalogPointCount }(deck.pointCount),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Box {
                    IconButton(onClick = { showMenu = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = null)
                    }
                    AppDropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false }
                    ) {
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
                Text(
                    text = deck.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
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
                color = when {
                    isLocked -> appColors.textMuted
                    isCompleted -> doneColor
                    else -> appColors.textMuted
                },
                maxLines = 1
            )
        }
    }
}

private val JlptLevelOrder = listOf("N5", "N4", "N3", "N2", "N1")

@Composable
private fun GrammarCatalogDialog(
    catalogState: State<CatalogState>,
    onDismissRequest: () -> Unit,
    onRefresh: () -> Unit,
    onDownloadPack: (RemoteGrammarPack) -> Unit,
    onCreateEmptyDeck: (String) -> Unit
) {
    val strings = resolveString { grammar }
    val appColors = MaterialTheme.appColors
    val state = catalogState.value

    var localTitle by rememberSaveable { mutableStateOf("") }
    val expandedLevels = remember { mutableStateMapOf<String, Boolean>() }

    val groupedPacks = remember(state, strings.catalogOtherLevel) {
        if (state !is CatalogState.Loaded) {
            emptyList()
        } else {
            val grouped = state.packs.groupBy { pack ->
                val raw = pack.entry.level.trim()
                if (raw.isEmpty()) strings.catalogOtherLevel else raw.uppercase()
            }
            val orderedKeys = buildList {
                JlptLevelOrder.forEach { jlpt ->
                    if (grouped.containsKey(jlpt)) add(jlpt)
                }
                grouped.keys
                    .filterNot { it in JlptLevelOrder || it == strings.catalogOtherLevel }
                    .sorted()
                    .forEach { add(it) }
                if (grouped.containsKey(strings.catalogOtherLevel)) {
                    add(strings.catalogOtherLevel)
                }
            }
            orderedKeys.map { level -> level to grouped.getValue(level) }
        }
    }

    LaunchedEffect(groupedPacks) {
        if (groupedPacks.isNotEmpty() && expandedLevels.isEmpty()) {
            expandedLevels[groupedPacks.first().first] = true
        }
    }

    MultiplatformDialog(
        onDismissRequest = onDismissRequest,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = strings.catalogDialogTitle,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onRefresh,
                    enabled = state !is CatalogState.Loading,
                    modifier = Modifier.testTag("grammar_catalog_refresh_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = strings.catalogRefreshDescription
                    )
                }
            }
        },
        content = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {

                when (state) {
                    CatalogState.Idle -> Unit

                    is CatalogState.Loading -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                            Text(
                                text = strings.catalogLoading,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    is CatalogState.Error -> {
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                        TextButton(onClick = onRefresh) {
                            Text(strings.catalogRetry)
                        }
                    }

                    is CatalogState.Loaded -> {
                        state.error?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        groupedPacks.forEach { (level, packs) ->
                            val isExpanded = expandedLevels[level] == true
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = appColors.card,
                                border = appCardBorder(),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .clickable { expandedLevels[level] = !isExpanded }
                                            .padding(horizontal = 14.dp, vertical = 10.dp)
                                            .testTag("grammar_catalog_level_$level")
                                    ) {
                                        Text(
                                            text = level,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = appColors.accent,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = packs.size.toString(),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = appColors.textMuted
                                        )
                                        Icon(
                                            imageVector = if (isExpanded) {
                                                Icons.Default.KeyboardArrowUp
                                            } else {
                                                Icons.Default.KeyboardArrowDown
                                            },
                                            contentDescription = null,
                                            tint = appColors.textMuted
                                        )
                                    }

                                    AnimatedVisibility(visible = isExpanded) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            packs.forEachIndexed { index, pack ->
                                                if (index > 0) {
                                                    HorizontalDivider()
                                                }
                                                PackRow(
                                                    pack = pack,
                                                    isDownloading = pack.entry.id in state.downloadingIds,
                                                    onDownload = { onDownloadPack(pack) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = localTitle,
                        onValueChange = { localTitle = it },
                        label = { Text(strings.catalogLocalTitleHint) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { onCreateEmptyDeck(localTitle) },
                        enabled = localTitle.isNotBlank(),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("grammar_create_empty_button")
                    ) {
                        Text(
                            text = strings.catalogCreateEmptyShortButton,
                            maxLines = 1
                        )
                    }
                }

            }
        },
        buttons = {
            TextButton(onClick = onDismissRequest) {
                Text(strings.closeButton)
            }
        }
    )
}

@Composable
private fun PackRow(
    pack: RemoteGrammarPack,
    isDownloading: Boolean,
    onDownload: () -> Unit
) {
    val strings = resolveString { grammar }
    val entry = pack.entry

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }

            when {
                isDownloading -> Text(
                    text = strings.catalogLoading,
                    style = MaterialTheme.typography.labelMedium
                )

                pack.status == GrammarPackStatus.Downloaded -> Text(
                    text = strings.catalogStatusDownloaded,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )

                else -> TextButton(onClick = onDownload) {
                    Text(
                        if (pack.status == GrammarPackStatus.UpdateAvailable) strings.catalogUpdateButton
                        else strings.catalogDownloadButton
                    )
                }
            }
        }

        if (entry.description.isNotBlank()) {
            Text(
                text = entry.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        val statusText = when (pack.status) {
            GrammarPackStatus.NotDownloaded -> strings.catalogStatusNotDownloaded
            GrammarPackStatus.Downloaded -> strings.catalogStatusDownloaded
            GrammarPackStatus.UpdateAvailable -> strings.catalogStatusUpdateAvailable
        }
        Text(
            text = listOf(strings.catalogPointCount(entry.pointCount), statusText)
                .joinToString(" · "),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

    }
}
