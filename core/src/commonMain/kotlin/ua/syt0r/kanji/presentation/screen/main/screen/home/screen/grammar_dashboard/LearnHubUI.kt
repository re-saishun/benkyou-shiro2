package ua.syt0r.kanji.presentation.screen.main.screen.home.screen.grammar_dashboard

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ua.syt0r.kanji.core.grammar.GrammarPackStatus
import ua.syt0r.kanji.core.grammar.RemoteGrammarPack
import ua.syt0r.kanji.core.learn.LearnContentType
import ua.syt0r.kanji.core.learn.PackSourceTab
import ua.syt0r.kanji.core.learn.learnLevelSortRank
import ua.syt0r.kanji.presentation.common.MultiplatformDialog
import ua.syt0r.kanji.presentation.common.resources.string.resolveString
import ua.syt0r.kanji.presentation.common.theme.appCardBorder
import ua.syt0r.kanji.presentation.common.theme.appColors
import ua.syt0r.kanji.presentation.common.ui.LocalOrientation
import ua.syt0r.kanji.presentation.common.ui.Orientation
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.PackSourceTabs
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.grammar_dashboard.GrammarDashboardScreenContract.CatalogState

@Composable
internal fun LearnCategoryHub(
    hubStats: Map<LearnContentType, LearnHubCategoryStat>,
    onSelectCategory: (LearnContentType) -> Unit
) {
    val isLandscape = LocalOrientation.current == Orientation.Landscape

    Box(
        modifier = Modifier
            .fillMaxSize()
            .wrapContentWidth()
            .widthIn(max = if (isLandscape) 820.dp else 480.dp)
            .padding(20.dp)
    ) {
        if (isLandscape) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                LearnContentType.entries.forEach { category ->
                    LearnHubCard(
                        category = category,
                        stat = hubStats[category],
                        onClick = { onSelectCategory(category) },
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LearnContentType.entries.forEach { category ->
                    LearnHubCard(
                        category = category,
                        stat = hubStats[category],
                        onClick = { onSelectCategory(category) },
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun LearnHubCard(
    category: LearnContentType,
    stat: LearnHubCategoryStat?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appColors = MaterialTheme.appColors
    val strings = resolveString { memorize }

    Surface(
        modifier = modifier
            .clip(MaterialTheme.shapes.extraLarge)
            .clickable(onClick = onClick)
            .testTag("learn_category_${category.apiValue}"),
        shape = MaterialTheme.shapes.extraLarge,
        color = appColors.card,
        contentColor = appColors.textPrimary,
        border = appCardBorder(),
        tonalElevation = if (appColors.useCardBorder) 0.dp else 1.dp
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = category.badge,
                fontSize = 44.sp,
                fontWeight = FontWeight.Bold,
                color = appColors.accent
            )
            Text(
                text = category.label,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = appColors.textPrimary
            )
            Text(
                text = category.subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = appColors.textMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Box(Modifier.weight(1f))
            if (stat != null) {
                Text(
                    text = listOf(
                        strings.decksCountLabel(stat.deckCount),
                        strings.newCountLabel(stat.newCount),
                        strings.dueCountLabel(stat.dueCount)
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.labelLarge,
                    color = appColors.textMuted
                )
            }
        }
    }
}

@Composable
internal fun LearnCatalogDialog(
    contentType: LearnContentType,
    selectedSource: PackSourceTab,
    catalogState: State<CatalogState>,
    onSelectSource: (PackSourceTab) -> Unit,
    onDismissRequest: () -> Unit,
    onRefresh: () -> Unit,
    onDownloadPack: (RemoteGrammarPack) -> Unit,
    onCreateEmptyDeck: (String) -> Unit
) {
    val strings = resolveString { grammar }
    val appColors = MaterialTheme.appColors
    val state = catalogState.value

    var localTitle by rememberSaveable { mutableStateOf("") }
    val expandedLevels = remember(contentType, selectedSource) {
        mutableStateMapOf<String, Boolean>()
    }

    val groupedPacks = remember(state, contentType, strings.catalogOtherLevel) {
        if (state !is CatalogState.Loaded) {
            emptyList()
        } else {
            val grouped = state.packs.groupBy { pack ->
                val raw = pack.entry.level.trim()
                if (raw.isEmpty()) strings.catalogOtherLevel else raw
            }
            grouped.entries
                .sortedWith(
                    compareBy<Map.Entry<String, List<RemoteGrammarPack>>> {
                        if (it.key == strings.catalogOtherLevel) Int.MAX_VALUE
                        else learnLevelSortRank(it.key, contentType)
                    }.thenBy { it.key.lowercase() }
                )
                .map { it.key to it.value }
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
                    text = "${contentType.label} Packs",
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
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PackSourceTabs(
                    selectedSource = selectedSource,
                    onSelectSource = onSelectSource
                )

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
                        if (groupedPacks.isEmpty()) {
                            Text(
                                text = if (selectedSource == PackSourceTab.Sharing) {
                                    "No shared decks yet. Be the first to share one from a deck menu!"
                                } else {
                                    "No packs available in this category yet."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 12.dp)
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
                                                LearnPackRow(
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
private fun LearnPackRow(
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
        val extraLabel = buildList {
            if (entry.isGroup) add("Group")
            add(strings.catalogPointCount(entry.pointCount))
            add(statusText)
        }
        Text(
            text = extraLabel.joinToString(" · "),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
