package ua.syt0r.kanji.presentation.screen.main.screen.deck_picker

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ua.syt0r.kanji.core.app_data.WordClassification
import ua.syt0r.kanji.core.japanese.CharacterClassification
import ua.syt0r.kanji.core.learn.PackSourceTab
import ua.syt0r.kanji.core.packs.RemoteStudyPack
import ua.syt0r.kanji.core.packs.StudyPackStatus
import ua.syt0r.kanji.presentation.common.MultiplatformDialog
import ua.syt0r.kanji.presentation.common.clickable
import ua.syt0r.kanji.presentation.common.detectUrlClick
import ua.syt0r.kanji.presentation.common.jsonSaver
import ua.syt0r.kanji.presentation.common.resources.string.resolveString
import ua.syt0r.kanji.presentation.common.theme.appCardBorder
import ua.syt0r.kanji.presentation.common.theme.appColors
import ua.syt0r.kanji.presentation.screen.main.screen.deck_picker.DeckPickerScreenContract.PacksCatalogState
import ua.syt0r.kanji.presentation.screen.main.screen.deck_picker.DeckPickerScreenContract.ScreenState
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.PackSourceTabs
import ua.syt0r.kanji.presentation.screen.main.screen.deck_picker.data.DeckPickerCategory
import ua.syt0r.kanji.presentation.screen.main.screen.deck_picker.data.DeckPickerDeck
import ua.syt0r.kanji.presentation.screen.main.screen.deck_picker.data.LetterDeckPickerDeck
import ua.syt0r.kanji.presentation.screen.main.screen.deck_picker.data.VocabDeckPickerDeck

private val listHeadingButtonTextStyle: TextStyle
    @Composable
    get() = MaterialTheme.typography.titleMedium

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeckPickerScreenUI(
    state: State<ScreenState>,
    packsCatalogState: State<PacksCatalogState>,
    packSource: State<PackSourceTab>,
    onSelectPackSource: (PackSourceTab) -> Unit,
    onUpButtonClick: () -> Unit,
    createEmpty: () -> Unit,
    onPacksCatalogOpened: () -> Unit,
    onPacksCatalogRefresh: () -> Unit,
    onDownloadPack: (RemoteStudyPack) -> Unit,
    onLetterDeckClick: (classification: CharacterClassification, title: String) -> Unit,
    onVocabDeckClick: (classification: WordClassification, title: String) -> Unit,
    onLinkClick: (String) -> Unit
) {

    var showPacksDialog by rememberSaveable { mutableStateOf(false) }

    if (showPacksDialog) {
        LaunchedEffect(packSource.value) { onPacksCatalogOpened() }
        StudyPacksCatalogDialog(
            catalogState = packsCatalogState,
            selectedSource = packSource.value,
            onSelectSource = onSelectPackSource,
            onDismissRequest = { showPacksDialog = false },
            onRefresh = onPacksCatalogRefresh,
            onDownloadPack = onDownloadPack
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = resolveString { deckPicker.title }) },
                navigationIcon = {
                    IconButton(onClick = onUpButtonClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = null
                        )
                    }
                }
            )
        }
    ) {

        AnimatedContent(
            targetState = state.value,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            modifier = Modifier
                .fillMaxSize()
                .padding(it)
        ) { screenState ->

            when (screenState) {
                ScreenState.Loading -> LoadingState()
                is ScreenState.Loaded -> LoadedState(
                    screenState = screenState,
                    createEmpty = createEmpty,
                    openPacks = { showPacksDialog = true },
                    onLetterDeckClick = onLetterDeckClick,
                    onVocabDeckClick = onVocabDeckClick,
                    onLinkClick = onLinkClick
                )
            }

        }

    }

}

@Composable
private fun LoadingState() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .wrapContentSize()
    ) {
        CircularProgressIndicator()
    }
}

@Composable
private fun LoadedState(
    screenState: ScreenState.Loaded,
    createEmpty: () -> Unit,
    openPacks: () -> Unit,
    onLetterDeckClick: (classification: CharacterClassification, title: String) -> Unit,
    onVocabDeckClick: (classification: WordClassification, title: String) -> Unit,
    onLinkClick: (String) -> Unit
) {

    val categoryWithIndexMap = screenState.categories.mapIndexed { i, c -> i to c }
    var categoryIndexToExpandedMap by rememberSaveable(stateSaver = jsonSaver()) {
        mutableStateOf(mapOf<Int, Boolean>())
    }

    val appColors = MaterialTheme.appColors

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .wrapContentWidth()
            .widthIn(max = 460.dp),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {

        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = appColors.card,
                contentColor = appColors.textPrimary,
                border = appCardBorder(),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(createEmpty)
            ) {
                ListItem(
                    headlineContent = {
                        Text(
                            text = resolveString { deckPicker.customDeckButton },
                            style = listHeadingButtonTextStyle
                        )
                    },
                    trailingContent = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = appColors.textMuted
                        )
                    },
                    colors = ListItemDefaults.colors(
                        containerColor = Color.Transparent,
                        headlineColor = appColors.textPrimary
                    )
                )
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = appColors.card,
                contentColor = appColors.textPrimary,
                border = appCardBorder(),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(openPacks)
                    .testTag("deck_picker_packs_button")
            ) {
                ListItem(
                    headlineContent = {
                        Text(
                            text = resolveString { deckPicker.packsButton },
                            style = listHeadingButtonTextStyle
                        )
                    },
                    trailingContent = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Download,
                                contentDescription = null,
                                tint = appColors.accent,
                                modifier = Modifier.size(20.dp)
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = appColors.textMuted
                            )
                        }
                    },
                    colors = ListItemDefaults.colors(
                        containerColor = Color.Transparent,
                        headlineColor = appColors.textPrimary
                    )
                )
            }
        }

        categoryWithIndexMap.forEach { (categoryIndex, category) ->

            val isExpanded = categoryIndexToExpandedMap[categoryIndex] == true

            val toggleCategoryExpanded = {
                categoryIndexToExpandedMap = categoryIndexToExpandedMap.plus(
                    categoryIndex to !isExpanded
                )
            }

            item(
                key = "$categoryIndex header"
            ) {
                CategoryHeader(
                    category = category,
                    isExpanded = isExpanded,
                    toggleCategoryExpanded = toggleCategoryExpanded,
                    modifier = Modifier.animateItem()
                )
            }

            if (isExpanded) {

                item(
                    key = "$categoryIndex description"
                ) {
                    val description = resolveString(category.description)
                    ClickableText(
                        text = description,
                        onClick = { position ->
                            description.detectUrlClick(position, onLinkClick)
                        },
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = appColors.textMuted,
                            textAlign = TextAlign.Start
                        ),
                        modifier = Modifier
                            .animateItem()
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }

                itemsIndexed(
                    items = category.items,
                    key = { index, _ -> "$categoryIndex $index" }
                ) { _, it ->
                    CategoryItem(
                        deck = it,
                        onLetterDeckClick = onLetterDeckClick,
                        onVocabDeckClick = onVocabDeckClick,
                        modifier = Modifier.animateItem()
                    )
                }

            }

        }

        item { Spacer(Modifier.height(20.dp)) }

    }
}

@Composable
private fun CategoryHeader(
    category: DeckPickerCategory,
    isExpanded: Boolean,
    toggleCategoryExpanded: () -> Unit,
    modifier: Modifier
) {
    val appColors = MaterialTheme.appColors
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = appColors.card,
        contentColor = appColors.textPrimary,
        border = appCardBorder(),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(toggleCategoryExpanded)
    ) {
        ListItem(
            headlineContent = {
                Text(
                    text = resolveString(category.title),
                    style = listHeadingButtonTextStyle
                )
            },
            trailingContent = {
                val icon = if (isExpanded) {
                    Icons.Default.KeyboardArrowUp
                } else {
                    Icons.Default.KeyboardArrowDown
                }
                Icon(icon, null, tint = appColors.textMuted)
            },
            colors = ListItemDefaults.colors(
                containerColor = Color.Transparent,
                headlineColor = appColors.textPrimary
            )
        )
    }
}

@Composable
private fun CategoryItem(
    deck: DeckPickerDeck,
    onLetterDeckClick: (classification: CharacterClassification, title: String) -> Unit,
    onVocabDeckClick: (classification: WordClassification, title: String) -> Unit,
    modifier: Modifier
) {

    val appColors = MaterialTheme.appColors
    val title = resolveString(deck.title)
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = appColors.card,
        contentColor = appColors.textPrimary,
        border = appCardBorder(),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable {
                when (deck) {
                    is LetterDeckPickerDeck -> onLetterDeckClick(deck.classification, title)
                    is VocabDeckPickerDeck -> onVocabDeckClick(deck.classification, title)
                }
            }
    ) {
        ListItem(
            leadingContent = {
                if (deck is LetterDeckPickerDeck) {

                    Card(
                        modifier = Modifier.padding(vertical = 4.dp).size(46.dp)
                    ) {

                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = deck.previewText, fontSize = 30.sp)
                        }
                    }

                }
            },
            headlineContent = {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            trailingContent = {
                if (deck is VocabDeckPickerDeck) {
                    Text(
                        text = resolveString { deckPicker.vocabDeckItemWordsCountLabel(deck.wordsCount) },
                        color = appColors.textMuted,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            },
            colors = ListItemDefaults.colors(
                containerColor = Color.Transparent,
                headlineColor = appColors.textPrimary,
                supportingColor = appColors.textMuted
            )
        )
    }

}

private val JlptPackOrder = listOf("N5", "N4", "N3", "N2", "N1")

@Composable
private fun StudyPacksCatalogDialog(
    catalogState: State<PacksCatalogState>,
    selectedSource: PackSourceTab,
    onSelectSource: (PackSourceTab) -> Unit,
    onDismissRequest: () -> Unit,
    onRefresh: () -> Unit,
    onDownloadPack: (RemoteStudyPack) -> Unit
) {
    val strings = resolveString { deckPicker }
    val appColors = MaterialTheme.appColors
    val state = catalogState.value
    val expandedLevels = remember(selectedSource) { mutableStateMapOf<String, Boolean>() }

    val groupedPacks = remember(state, strings.packsOtherCategory) {
        if (state !is PacksCatalogState.Loaded) {
            emptyList()
        } else {
            val grouped = state.packs.groupBy { pack ->
                val raw = pack.entry.level.trim()
                if (raw.isEmpty()) strings.packsOtherCategory else raw.uppercase()
            }
            val orderedKeys = buildList {
                JlptPackOrder.forEach { jlpt ->
                    if (grouped.containsKey(jlpt)) add(jlpt)
                }
                grouped.keys
                    .filterNot { it in JlptPackOrder || it == strings.packsOtherCategory }
                    .sorted()
                    .forEach { add(it) }
                if (grouped.containsKey(strings.packsOtherCategory)) {
                    add(strings.packsOtherCategory)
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
                    text = strings.packsDialogTitle,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onRefresh,
                    enabled = state !is PacksCatalogState.Loading,
                    modifier = Modifier.testTag("study_packs_refresh_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = strings.packsRefreshDescription
                    )
                }
            }
        },
        content = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PackSourceTabs(
                    selectedSource = selectedSource,
                    onSelectSource = onSelectSource
                )
                when (state) {
                    PacksCatalogState.Idle -> Unit

                    is PacksCatalogState.Loading -> {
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
                                text = strings.packsLoading,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    is PacksCatalogState.Error -> {
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                        TextButton(onClick = onRefresh) {
                            Text(strings.packsRetry)
                        }
                    }

                    is PacksCatalogState.Loaded -> {
                        state.error?.let { errorMsg ->
                            Text(
                                text = errorMsg,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        if (groupedPacks.isEmpty()) {
                            Text(
                                text = if (selectedSource == PackSourceTab.Sharing) {
                                    "No shared decks yet. Share a deck from its menu to publish it here!"
                                } else {
                                    strings.packsEmptyMessage
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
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
                                                .testTag("study_packs_level_$level")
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
                                            val arrowRotation by animateFloatAsState(
                                                targetValue = if (isExpanded) 180f else 0f,
                                                animationSpec = tween(
                                                    durationMillis = 220,
                                                    easing = FastOutSlowInEasing
                                                ),
                                                label = "pack_accordion_arrow"
                                            )
                                            Icon(
                                                imageVector = Icons.Default.KeyboardArrowDown,
                                                contentDescription = null,
                                                tint = appColors.textMuted,
                                                modifier = Modifier.rotate(arrowRotation)
                                            )
                                        }

                                        AnimatedVisibility(
                                            visible = isExpanded,
                                            enter = expandVertically(
                                                animationSpec = tween(
                                                    durationMillis = 260,
                                                    easing = FastOutSlowInEasing
                                                ),
                                                expandFrom = Alignment.Top
                                            ) + fadeIn(animationSpec = tween(durationMillis = 190)),
                                            exit = shrinkVertically(
                                                animationSpec = tween(
                                                    durationMillis = 220,
                                                    easing = FastOutSlowInEasing
                                                ),
                                                shrinkTowards = Alignment.Top
                                            ) + fadeOut(animationSpec = tween(durationMillis = 140))
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(
                                                        start = 14.dp,
                                                        end = 14.dp,
                                                        bottom = 12.dp
                                                    ),
                                                verticalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                packs.forEachIndexed { index, pack ->
                                                    if (index > 0) {
                                                        HorizontalDivider()
                                                    }
                                                    StudyPackRow(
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
                }
            }
        },
        buttons = {
            TextButton(onClick = onDismissRequest) {
                Text(strings.packsCloseButton)
            }
        }
    )
}

@Composable
private fun StudyPackRow(
    pack: RemoteStudyPack,
    isDownloading: Boolean,
    onDownload: () -> Unit
) {
    val strings = resolveString { deckPicker }
    val entry = pack.entry

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                if (entry.creator.isNotBlank()) {
                    Text(
                        text = "by ${entry.creator}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            when {
                isDownloading -> Text(
                    text = strings.packsLoading,
                    style = MaterialTheme.typography.labelMedium
                )

                pack.status == StudyPackStatus.Downloaded -> Text(
                    text = strings.packsStatusDownloaded,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )

                else -> TextButton(onClick = onDownload) {
                    Text(
                        if (pack.status == StudyPackStatus.UpdateAvailable) strings.packsUpdateButton
                        else strings.packsDownloadButton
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
            StudyPackStatus.NotDownloaded -> strings.packsStatusNotDownloaded
            StudyPackStatus.Downloaded -> strings.packsStatusDownloaded
            StudyPackStatus.UpdateAvailable -> strings.packsStatusUpdateAvailable
        }
        val metaParts = buildList {
            if (entry.isGroup) add("Group")
            if (entry.itemCount > 0) add(strings.packsItemCount(entry.itemCount))
            add(statusText)
        }
        val metaText = metaParts.joinToString(" · ")
        Text(
            text = metaText,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
