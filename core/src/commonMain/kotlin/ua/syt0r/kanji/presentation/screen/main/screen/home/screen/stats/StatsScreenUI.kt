package ua.syt0r.kanji.presentation.screen.main.screen.home.screen.stats

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import ua.syt0r.kanji.core.user_data.database.LiveTestHistoryRecord
import ua.syt0r.kanji.presentation.common.CommonDateTimeFormat
import ua.syt0r.kanji.presentation.common.resources.string.resolveString
import ua.syt0r.kanji.presentation.common.theme.appCardBorder
import ua.syt0r.kanji.presentation.common.theme.appColors
import ua.syt0r.kanji.presentation.common.ui.AutoSizeText
import ua.syt0r.kanji.presentation.common.ui.FancyLoading
import ua.syt0r.kanji.presentation.common.ui.LocalOrientation
import ua.syt0r.kanji.presentation.common.ui.Orientation
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.stats.StatsScreenContract.ScreenState
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.stats.ui.StatsMonthCalendar
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.stats.ui.StatsYearCalendar

@Composable
fun StatsScreenUI(
    state: State<ScreenState>,
    onTogglePinTestHistory: (String) -> Unit = {},
    onDeleteTestHistory: (Long) -> Unit = {}
) {

    AnimatedContent(
        targetState = state.value,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        modifier = Modifier.fillMaxSize()
    ) {

        when (it) {
            ScreenState.Loading -> {
                FancyLoading(modifier = Modifier.fillMaxSize().wrapContentSize())
            }

            is ScreenState.Loaded -> {
                LoadedState(
                    screenState = it,
                    onTogglePinTestHistory = onTogglePinTestHistory,
                    onDeleteTestHistory = onDeleteTestHistory
                )
            }
        }

    }


}

@Composable
fun StatsSectionUI(
    state: State<ScreenState>,
    modifier: Modifier = Modifier,
    onTogglePinTestHistory: (String) -> Unit = {},
    onDeleteTestHistory: (Long) -> Unit = {}
) {
    when (val screenState = state.value) {
        ScreenState.Loading -> {
            FancyLoading(
                modifier = modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp)
                    .wrapContentSize()
            )
        }

        is ScreenState.Loaded -> {
            val statsData = screenState.stats
            val strings = resolveString { stats }

            Column(
                modifier = modifier,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val monthStats = screenState.stats.monthStats
                val selectedMonth = monthStats.selectedTimePeriodState.value

                Row(
                    modifier = Modifier.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val text = when {
                        monthStats.currentTimePeriod == selectedMonth -> {
                            strings.monthTitle
                        }

                        else -> {
                            strings.monthLabel(selectedMonth.monthStart)
                        }
                    }
                    Text(
                        text = text,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            val previousMonthStart = selectedMonth.monthStart
                                .minus(1, DateTimeUnit.MONTH)
                            monthStats.selectedTimePeriodState.value = YearMonth(previousMonthStart)
                        }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Default.KeyboardArrowLeft,
                            contentDescription = "Previous month"
                        )
                    }
                    IconButton(onClick = {
                        val nextMonthStart = selectedMonth.monthStart
                            .plus(1, DateTimeUnit.MONTH)
                        monthStats.selectedTimePeriodState.value = YearMonth(nextMonthStart)
                    }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Default.KeyboardArrowRight,
                            contentDescription = "Next month"
                        )
                    }
                }

                StatsMonthCalendar(
                    today = statsData.todayStats.date,
                    monthStats = monthStats
                )

                val yearStats = screenState.stats.yearStats
                val selectedYear = yearStats.selectedTimePeriodState.value
                val yearDaysCount = LocalDate(selectedYear + 1, 1, 1)
                    .minus(1, DateTimeUnit.DAY)
                    .dayOfYear

                Row(
                    modifier = Modifier.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val text = when {
                        screenState.stats.todayStats.date.year == selectedYear -> strings.yearTitle
                        else -> selectedYear.toString()
                    }
                    Header(text = text)
                    Spacer(Modifier.weight(1f))
                    IconButton(
                        onClick = {
                            yearStats.selectedTimePeriodState.value = (selectedYear - 1)
                        }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Default.KeyboardArrowLeft,
                            contentDescription = "Previous year"
                        )
                    }
                    IconButton(
                        onClick = {
                            yearStats.selectedTimePeriodState.value = (selectedYear + 1)
                        }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Default.KeyboardArrowRight,
                            contentDescription = "Next year"
                        )
                    }
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    StatsYearCalendar(
                        today = statsData.todayStats.date,
                        stats = statsData.yearStats
                    )
                    Text(
                        text = strings.yearDaysPracticedLabel(
                            yearStats.statsState.value.dateToReviewsMap.size,
                            yearDaysCount
                        )
                    )
                }

                Header(text = strings.totalTitle)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    InfoCard(
                        title = strings.formattedDuration(statsData.totalStats.timeSpent),
                        subtitle = strings.timeSpentTitle,
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 124.dp)
                    )
                    InfoCard(
                        title = statsData.totalStats.reviews.toString(),
                        subtitle = strings.reviewsCountTitle,
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 124.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    InfoCard(
                        title = statsData.totalStats.uniqueLettersStudied.toString(),
                        subtitle = strings.uniqueLettersReviewed,
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 124.dp)
                    )
                    InfoCard(
                        title = statsData.totalStats.uniqueWordsStudied.toString(),
                        subtitle = strings.uniqueWordsReviewed,
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 124.dp)
                    )
                }

                TestHistorySection(
                    records = statsData.testHistory,
                    pinnedRoomId = statsData.pinnedTestHistoryRoomId,
                    onTogglePin = onTogglePinTestHistory,
                    onDelete = onDeleteTestHistory
                )
            }
        }
    }
}

@Composable
private fun LoadedState(
    screenState: ScreenState.Loaded,
    onTogglePinTestHistory: (String) -> Unit,
    onDeleteTestHistory: (Long) -> Unit
) {
    val statsData = screenState.stats
    val strings = resolveString { stats }

    val orientation = LocalOrientation.current

    LazyVerticalStaggeredGrid(
        columns = StaggeredGridCells.Fixed(2),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalItemSpacing = 12.dp,
        modifier = Modifier.fillMaxSize()
            .wrapContentWidth()
            .widthIn(max = 400.dp)
            .padding(horizontal = 20.dp)
    ) {

        if (orientation == Orientation.Landscape) {
            item(span = StaggeredGridItemSpan.FullLine) { Spacer(Modifier.height(20.dp)) }
        }

        item(span = StaggeredGridItemSpan.FullLine) {
            Header(text = strings.todayTitle)
        }

        item {
            InfoCard(
                title = strings.formattedDuration(statsData.todayStats.timeSpent),
                subtitle = strings.timeSpentTitle
            )
        }

        item {
            InfoCard(
                title = statsData.todayStats.reviews.toString(),
                subtitle = strings.reviewsCountTitle
            )
        }

        val monthStats = screenState.stats.monthStats
        val selectedMonth = monthStats.selectedTimePeriodState.value

        item(
            span = StaggeredGridItemSpan.FullLine
        ) {
            Row(
                modifier = Modifier.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val text = when {
                    monthStats.currentTimePeriod == selectedMonth -> {
                        strings.monthTitle
                    }

                    else -> {
                        strings.monthLabel(selectedMonth.monthStart)
                    }
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = {
                        val previousMonthStart = selectedMonth.monthStart
                            .minus(1, DateTimeUnit.MONTH)
                        monthStats.selectedTimePeriodState.value = YearMonth(previousMonthStart)
                    }
                ) {
                    Icon(Icons.AutoMirrored.Default.KeyboardArrowLeft, null)
                }
                IconButton(onClick = {
                    val nextMonthStart = selectedMonth.monthStart
                        .plus(1, DateTimeUnit.MONTH)
                    monthStats.selectedTimePeriodState.value = YearMonth(nextMonthStart)
                }) {
                    Icon(Icons.AutoMirrored.Default.KeyboardArrowRight, null)
                }
            }
        }


        item(span = StaggeredGridItemSpan.FullLine) {
            StatsMonthCalendar(
                today = statsData.todayStats.date,
                monthStats = monthStats
            )
        }

        val yearStats = screenState.stats.yearStats
        val selectedYear = yearStats.selectedTimePeriodState.value
        val yearDaysCount = LocalDate(selectedYear + 1, 1, 1)
            .minus(1, DateTimeUnit.DAY)
            .dayOfYear

        item(span = StaggeredGridItemSpan.FullLine) {
            Row(
                modifier = Modifier.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val text = when {
                    screenState.stats.todayStats.date.year == selectedYear -> strings.yearTitle
                    else -> selectedYear.toString()
                }
                Header(text = text)
                Spacer(Modifier.weight(1f))
                IconButton(
                    onClick = {
                        yearStats.selectedTimePeriodState.value = (selectedYear - 1)
                    }
                ) {
                    Icon(Icons.AutoMirrored.Default.KeyboardArrowLeft, null)
                }
                IconButton(
                    onClick = {
                        yearStats.selectedTimePeriodState.value = (selectedYear + 1)
                    }
                ) {
                    Icon(Icons.AutoMirrored.Default.KeyboardArrowRight, null)
                }
            }
        }


        item(span = StaggeredGridItemSpan.FullLine) {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                StatsYearCalendar(
                    today = statsData.todayStats.date,
                    stats = statsData.yearStats
                )
                Text(
                    text = strings.yearDaysPracticedLabel(
                        yearStats.statsState.value.dateToReviewsMap.size,
                        yearDaysCount
                    )
                )
            }
        }

        item(span = StaggeredGridItemSpan.FullLine) {
            Header(text = strings.totalTitle)
        }

        item {
            InfoCard(
                title = strings.formattedDuration(statsData.totalStats.timeSpent),
                subtitle = strings.timeSpentTitle
            )
        }
        item {
            InfoCard(
                title = statsData.totalStats.reviews.toString(),
                subtitle = strings.reviewsCountTitle
            )
        }

        item {
            InfoCard(
                title = statsData.totalStats.uniqueLettersStudied.toString(),
                subtitle = strings.uniqueLettersReviewed
            )
        }

        item {
            InfoCard(
                title = statsData.totalStats.uniqueWordsStudied.toString(),
                subtitle = strings.uniqueWordsReviewed
            )
        }

        item(span = StaggeredGridItemSpan.FullLine) {
            TestHistorySection(
                records = statsData.testHistory,
                pinnedRoomId = statsData.pinnedTestHistoryRoomId,
                onTogglePin = onTogglePinTestHistory,
                onDelete = onDeleteTestHistory
            )
        }

        item(span = StaggeredGridItemSpan.FullLine) {
            Spacer(Modifier.height(20.dp))
        }

    }
}

private const val MAX_VISIBLE_TEST_HISTORY_ON_HOME = 3

@Composable
private fun TestHistorySection(
    records: List<LiveTestHistoryRecord>,
    pinnedRoomId: String,
    onTogglePin: (String) -> Unit,
    onDelete: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val appColors = MaterialTheme.appColors
    val strings = resolveString { stats }
    val liveStrings = resolveString { liveTest }
    var isEditing by remember { mutableStateOf(false) }

    val displayedRecords = remember(records, isEditing) {
        if (isEditing) records else records.take(MAX_VISIBLE_TEST_HISTORY_ON_HOME)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("stats_test_history_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Header(text = strings.testHistoryTitle)
            if (records.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = appColors.progressTrack
                    ) {
                        Text(
                            text = records.size.toString(),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFeatureSettings = "tnum"
                            ),
                            color = appColors.textMuted,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    IconButton(
                        onClick = { isEditing = !isEditing },
                        modifier = Modifier.testTag("stats_test_history_edit_button")
                    ) {
                        Icon(
                            imageVector = if (isEditing) Icons.Rounded.Check else Icons.Rounded.Edit,
                            contentDescription = if (isEditing) "Done editing test history" else "Edit test history",
                            tint = if (isEditing) appColors.accent else appColors.textMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        if (isEditing && records.isNotEmpty()) {
            Text(
                text = "Tap pin to keep 1 result at the top (max 3 shown on Home).",
                style = MaterialTheme.typography.labelSmall,
                color = appColors.textMuted
            )
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = appColors.card,
                contentColor = appColors.textPrimary
            ),
            border = appCardBorder()
        ) {
            if (records.isEmpty()) {
                Text(
                    text = strings.testHistoryEmpty,
                    style = MaterialTheme.typography.bodyMedium,
                    color = appColors.textMuted,
                    modifier = Modifier.padding(18.dp)
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    displayedRecords.forEachIndexed { index, record ->
                        if (index > 0) {
                            HorizontalDivider(color = appColors.progressTrack.copy(alpha = 0.6f))
                        }
                        val isPinned = pinnedRoomId.isNotBlank() && record.roomId == pinnedRoomId
                        val formattedDate = record.recordedAt
                            .toLocalDateTime(TimeZone.currentSystemDefault())
                            .format(CommonDateTimeFormat)
                        val standingText = if (record.rank > 0) {
                            liveStrings.saveResultScoreRankValue(
                                record.points,
                                record.rank,
                                record.totalParticipants
                            )
                        } else {
                            liveStrings.saveResultHostSpectatorValue(record.totalParticipants)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("stats_test_history_item_${record.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = appColors.accent.copy(alpha = 0.14f)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        ) {
                                            if (isPinned) {
                                                Icon(
                                                    imageVector = Icons.Rounded.PushPin,
                                                    contentDescription = "Pinned",
                                                    tint = appColors.accent,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                            }
                                            Text(
                                                text = record.roomCode,
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontFamily = FontFamily.Monospace,
                                                    letterSpacing = 1.sp
                                                ),
                                                fontWeight = FontWeight.Bold,
                                                color = appColors.accent
                                            )
                                        }
                                    }
                                    Text(
                                        text = record.roomName.ifBlank { "${record.category} · ${record.subMode}" },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = appColors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Text(
                                    text = standingText,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFeatureSettings = "tnum"
                                    ),
                                    fontWeight = FontWeight.SemiBold,
                                    color = appColors.textPrimary
                                )
                                Text(
                                    text = "$formattedDate  ·  ${record.category}/${record.subMode}  ·  v${record.appVersion}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = appColors.textMuted
                                )
                            }

                            if (isEditing) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { onTogglePin(record.roomId) },
                                        modifier = Modifier.testTag("stats_test_history_pin_${record.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PushPin,
                                            contentDescription = if (isPinned) "Unpin test result" else "Pin test result",
                                            tint = if (isPinned) appColors.accent else appColors.textMuted,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDelete(record.id) },
                                        modifier = Modifier.testTag("stats_test_history_delete_${record.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Delete,
                                            contentDescription = "Delete test result",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (!isEditing && records.size > MAX_VISIBLE_TEST_HISTORY_ON_HOME) {
                        HorizontalDivider(color = appColors.progressTrack.copy(alpha = 0.6f))
                        Text(
                            text = "+${records.size - MAX_VISIBLE_TEST_HISTORY_ON_HOME} more · Tap Edit to manage",
                            style = MaterialTheme.typography.labelSmall,
                            color = appColors.textMuted
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold
    )
}

@Composable
private fun InfoCard(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    val appColors = MaterialTheme.appColors
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = appColors.card,
            contentColor = appColors.textPrimary
        ),
        border = appCardBorder()
    ) {
        Column(Modifier.padding(20.dp)) {
            AutoSizeText(
                text = title,
                style = MaterialTheme.typography.displayMedium
            )
            Text(
                text = subtitle,
                color = appColors.textMuted
            )
        }
    }
}
