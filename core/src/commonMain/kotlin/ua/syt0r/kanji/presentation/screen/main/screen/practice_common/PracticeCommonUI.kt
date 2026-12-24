package ua.syt0r.kanji.presentation.screen.main.screen.practice_common

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import ua.syt0r.kanji.Res
import ua.syt0r.kanji.core.user_data.preferences.PreferencesNewCardsOrder
import ua.syt0r.kanji.practice_new_cards_config_first
import ua.syt0r.kanji.practice_new_cards_config_last
import ua.syt0r.kanji.practice_new_cards_config_mixed
import ua.syt0r.kanji.practice_new_cards_config_subtitle
import ua.syt0r.kanji.practice_new_cards_config_title
import ua.syt0r.kanji.practice_summary_button
import ua.syt0r.kanji.practice_summary_empty
import ua.syt0r.kanji.practice_summary_header_reviews
import ua.syt0r.kanji.practice_summary_header_time
import ua.syt0r.kanji.practice_summary_item_insights
import ua.syt0r.kanji.presentation.common.AppDropdownMenu
import ua.syt0r.kanji.presentation.common.AppDropdownMenuItem
import ua.syt0r.kanji.presentation.common.AppListItem
import ua.syt0r.kanji.presentation.common.AppListItemDefaults
import ua.syt0r.kanji.presentation.common.MultiplatformDialog
import ua.syt0r.kanji.presentation.common.resources.string.StringResolveScope
import ua.syt0r.kanji.presentation.common.resources.string.resolveString
import ua.syt0r.kanji.presentation.common.theme.Dimens
import ua.syt0r.kanji.presentation.common.theme.extraColorScheme
import ua.syt0r.kanji.presentation.common.theme.neutralButtonColors
import ua.syt0r.kanji.presentation.common.theme.snapToBiggerContainerCrossfadeTransitionSpec
import ua.syt0r.kanji.presentation.common.ui.FilledTextField
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.delay
import ua.syt0r.kanji.presentation.common.resources.string.IndonesianStrings
import ua.syt0r.kanji.presentation.common.resources.string.LocalStrings
import kotlin.math.roundToInt
import kotlin.time.Duration

interface PracticeConfigurationCard

sealed interface PracticeToolbarState {

    object Idle : PracticeToolbarState

    object Configuration : PracticeToolbarState

    data class Review(
        val practiceQueueProgress: PracticeQueueProgress
    ) : PracticeToolbarState

}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PracticeToolbar(
    state: State<PracticeToolbarState>,
    onUpButtonClick: () -> Unit
) {
    TopAppBar(
        navigationIcon = {
            IconButton(onClick = onUpButtonClick) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, null)
            }
        },
        title = {
            AnimatedContent(
                targetState = state.value,
                transitionSpec = snapToBiggerContainerCrossfadeTransitionSpec()
            ) {
                when (it) {
                    PracticeToolbarState.Configuration -> {
                        Text(
                            text = resolveString { commonPractice.configurationTitle }
                        )
                    }

                    else -> {}
                }
            }
        },
        actions = {
            AnimatedContent(
                targetState = state.value,
                transitionSpec = snapToBiggerContainerCrossfadeTransitionSpec(),
                contentKey = { it is PracticeToolbarState.Review }
            ) {
                when (it) {
                    is PracticeToolbarState.Review -> {
                        val progress = it.practiceQueueProgress
                        PracticeProgressCounter(
                            pending = progress.pending,
                            repeat = progress.repeats,
                            completed = progress.completed
                        )
                    }

                    else -> {}
                }
            }
        }
    )
}

@Composable
fun PracticeProgressCounter(pending: Int, repeat: Int, completed: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentSize(align = Alignment.CenterEnd),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ToolbarCountItem(
            count = pending,
            color = MaterialTheme.extraColorScheme.pending
        )

        ToolbarCountItem(
            count = repeat,
            color = MaterialTheme.extraColorScheme.due
        )

        ToolbarCountItem(
            count = completed,
            color = MaterialTheme.extraColorScheme.success
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ToolbarCountItem(count: Int, color: Color) {
    CompositionLocalProvider(
        LocalRippleConfiguration provides RippleConfiguration(color)
    ) {
        TextButton(onClick = {}) {
            Box(
                modifier = Modifier
                    .alignBy { it.measuredHeight }
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = count.toString(),
                color = color,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.alignByBaseline()
            )
        }
    }
}


@Composable
fun PracticeConfigurationContainer(
    onClick: () -> Unit,
    practiceTypeMessage: String,
    onSaveClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val isIndonesian = LocalStrings.current === IndonesianStrings
    var showSavedFeedback by remember { mutableStateOf(false) }

    LaunchedEffect(showSavedFeedback) {
        if (showSavedFeedback) {
            delay(1500)
            showSavedFeedback = false
        }
    }

    Column(
        modifier = Modifier.fillMaxSize()
            .wrapContentSize()
            .widthIn(max = 420.dp)
            .padding(horizontal = 20.dp)
            .padding(bottom = 20.dp)
    ) {

        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())
        ) {

            Text(
                text = practiceTypeMessage,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.CenterHorizontally)
                    .padding(bottom = 8.dp)
            )

            content()

            Spacer(Modifier.padding(bottom = 12.dp))
        }

        if (onSaveClick != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        onSaveClick()
                        showSavedFeedback = true
                    },
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("practice_config_save_button")
                ) {
                    Text(
                        text = when {
                            showSavedFeedback && isIndonesian -> "Tersimpan"
                            showSavedFeedback -> "Saved"
                            isIndonesian -> "Simpan"
                            else -> "Save"
                        }
                    )
                }

                Button(
                    onClick = onClick,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("practice_config_start_button"),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Text(
                        text = resolveString { commonPractice.configurationCompleteButton }
                    )
                }
            }
        } else {
            Button(
                onClick = onClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("practice_config_start_button"),
                shape = MaterialTheme.shapes.medium
            ) {
                Text(
                    text = resolveString { commonPractice.configurationCompleteButton }
                )
            }
        }

    }

}

@Composable
fun PracticeConfigurationAccordion(
    title: String,
    subtitle: String? = null,
    summaryText: String? = null,
    initiallyExpanded: Boolean = false,
    showExpandIcon: Boolean = true,
    testTag: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    var expanded by remember { mutableStateOf(initiallyExpanded) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable { expanded = !expanded }
                .minimumInteractiveComponentSize()
                .let { if (testTag != null) it.testTag(testTag) else it }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (!summaryText.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                    ) {
                        Text(
                            text = summaryText,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                if (showExpandIcon) {
                    Icon(
                        imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                content = content
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShareModeAccordion(
    availableModes: List<Pair<String, String>>,
    selectedModes: Set<String>,
    onSelectedModesChange: (Set<String>) -> Unit,
    testTagPrefix: String = "share_mode"
) {
    val isIndonesian = LocalStrings.current === IndonesianStrings
    val validSelected = selectedModes.filter { key -> availableModes.any { it.first == key } }.toSet()
    val summary = when (validSelected.size) {
        0 -> if (isIndonesian) "Nonaktif" else "Off"
        1 -> if (isIndonesian) "+1 mode" else "+1 mode"
        else -> if (isIndonesian) "+${validSelected.size} mode" else "+${validSelected.size} modes"
    }

    PracticeConfigurationAccordion(
        title = if (isIndonesian) "Share Mode" else "Share Mode",
        subtitle = if (isIndonesian) {
            "Hitung hasil review ke mode lain juga (tetap dihitung 1x per mode)"
        } else {
            "Count this review in other mode(s) too (counted once per mode)"
        },
        summaryText = summary,
        testTag = "${testTagPrefix}_accordion"
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = validSelected.isEmpty(),
                    onClick = { onSelectedModesChange(emptySet()) },
                    label = { Text(if (isIndonesian) "Nonaktif" else "Off") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("${testTagPrefix}_off")
                )

                if (availableModes.isNotEmpty()) {
                    FilterChip(
                        selected = validSelected.size == 1,
                        onClick = {
                            if (validSelected.size != 1) {
                                onSelectedModesChange(setOf(availableModes.first().first))
                            }
                        },
                        label = { Text(if (isIndonesian) "+1 mode lain" else "+1 other mode") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("${testTagPrefix}_plus_1")
                    )
                }

                if (availableModes.size >= 2) {
                    FilterChip(
                        selected = validSelected.size >= 2,
                        onClick = {
                            onSelectedModesChange(availableModes.map { it.first }.toSet())
                        },
                        label = { Text(if (isIndonesian) "+2 mode lain" else "+2 other modes") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("${testTagPrefix}_plus_2")
                    )
                }
            }

            if (validSelected.isNotEmpty()) {
                Text(
                    text = if (isIndonesian) "Pilih mode tujuan:" else "Target mode(s):",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    availableModes.forEach { (key, label) ->
                        val isSelected = key in validSelected
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                val next = validSelected.toMutableSet()
                                if (isSelected) next.remove(key) else next.add(key)
                                onSelectedModesChange(next)
                            },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("${testTagPrefix}_target_$key")
                        )
                    }
                }
            }
        }
    }
}

class PracticeConfigurationCardsSelectorState(
    val cardsCount: Int,
    val shuffle: MutableState<Boolean>,
    val newCardsOrder: MutableState<PreferencesNewCardsOrder>
) {
    val range = 1f..cardsCount.toFloat()
    val selectedCountFloatState = mutableStateOf(cardsCount.toFloat())
    val selectedCountIntState = derivedStateOf { selectedCountFloatState.value.roundToInt() }
    val selectedCountTextState = mutableStateOf(selectedCountIntState.value.toString())
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PracticeConfigurationItemsSelector(
    state: PracticeConfigurationCardsSelectorState
) {

    Row(
        modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {

        Text(
            text = resolveString { commonPractice.configurationSelectedItemsLabel },
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.alignByBaseline()
        )

        FilledTextField(
            value = state.selectedCountTextState.value,
            onValueChange = { textValue ->
                state.selectedCountTextState.value = textValue
                textValue.toIntOrNull()?.toFloat()
                    ?.coerceIn(state.range)
                    ?.also { state.selectedCountFloatState.value = it }
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.widthIn(min = 80.dp).alignByBaseline()
        )

    }

    Row(
        modifier = Modifier.fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {

        Text(text = 1.toString())

        val colors = SliderDefaults.colors(
            activeTrackColor = MaterialTheme.colorScheme.surfaceVariant,
            inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
            activeTickColor = MaterialTheme.colorScheme.primary,
            inactiveTickColor = MaterialTheme.colorScheme.primary
        )

        Slider(
            value = state.selectedCountFloatState.value,
            onValueChange = {
                state.selectedCountFloatState.value = it
                state.selectedCountTextState.value = it.roundToInt().toString()
            },
            valueRange = state.range,
            modifier = Modifier.weight(1f),
            track = {
                SliderDefaults.Track(
                    sliderState = it,
                    thumbTrackGapSize = 2.dp,
                    colors = colors,
                    drawStopIndicator = {},
                    drawTick = { _, _ -> }
                )
            },
            thumb = {
                SliderDefaults.Thumb(
                    interactionSource = remember { MutableInteractionSource() },
                    colors = colors,
                    thumbSize = DpSize(6.dp, 30.dp)
                )
            }
        )

        Text(text = state.cardsCount.toString())

    }

    PracticeConfigurationOption(
        title = resolveString { commonPractice.shuffleConfigurationTitle },
        subtitle = resolveString { commonPractice.shuffleConfigurationMessage },
        checked = state.shuffle.value,
        onChange = { state.shuffle.value = it }
    )

    PracticeConfigurationEnumSelector(
        title = stringResource(Res.string.practice_new_cards_config_title),
        subtitle = stringResource(Res.string.practice_new_cards_config_subtitle),
        values = ScreenNewCardsOrder.entries,
        selected = ScreenNewCardsOrder.from(state.newCardsOrder.value),
        onSelected = { state.newCardsOrder.value = it.repoType }
    )

}

enum class ScreenNewCardsOrder(
    stringResource: StringResource,
    val repoType: PreferencesNewCardsOrder
) : DisplayableEnum {

    First(Res.string.practice_new_cards_config_first, PreferencesNewCardsOrder.First),
    Last(Res.string.practice_new_cards_config_last, PreferencesNewCardsOrder.Last),
    Mixed(Res.string.practice_new_cards_config_mixed, PreferencesNewCardsOrder.Mixed);

    override val titleResolver: StringResolveScope<String> = { stringResource(stringResource) }

    companion object {
        fun from(repoType: PreferencesNewCardsOrder) = entries.first { it.repoType == repoType }
    }

}

@Composable
fun ColumnScope.PracticeConfigurationCharactersPreview(
    characters: List<String>,
    selectedCharactersCount: State<Int>
) {

    var previewExpanded by remember { mutableStateOf(false) }

    Row(
        Modifier.clip(MaterialTheme.shapes.medium)
            .clickable(onClick = { previewExpanded = !previewExpanded })
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .padding(start = 20.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = resolveString { commonPractice.configurationCharactersPreview },
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = { previewExpanded = !previewExpanded }) {
            val icon = if (previewExpanded) Icons.Default.KeyboardArrowUp
            else Icons.Default.KeyboardArrowDown
            Icon(imageVector = icon, contentDescription = null)
        }
    }

    if (previewExpanded) {
        Text(
            text = buildAnnotatedString {
                append(characters.joinToString(""))
                addStyle(
                    style = SpanStyle(color = MaterialTheme.colorScheme.surfaceVariant),
                    start = selectedCharactersCount.value,
                    end = length
                )
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 30.dp),
            style = MaterialTheme.typography.titleLarge
        )
    }
}


@Composable
fun PracticeConfigurationOption(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    enabled: Boolean = true
) {

    PracticeConfigurationItem(
        title = title,
        subtitle = subtitle,
        onClick = { if (enabled) onChange(!checked) }
    ) {

        Switch(
            checked = checked,
            onCheckedChange = { onChange(it) },
            colors = SwitchDefaults.colors(
                uncheckedTrackColor = MaterialTheme.colorScheme.background
            ),
            enabled = enabled
        )
    }

}

@Composable
private fun PracticeConfigurationItem(
    title: String,
    subtitle: String,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {

    Row(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .run { if (onClick != null) clickable(onClick = onClick) else this }
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(text = title)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall)
        }

        content()

    }

}

@Composable
private fun PracticeConfigurationDropDownButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {

    TextButton(
        onClick = onClick,
        colors = ButtonDefaults.textButtonColors(
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
        ),
        modifier = modifier.width(IntrinsicSize.Max)
    ) {
        Text(
            text = text,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Icon(Icons.Default.ArrowDropDown, null)
    }

}

interface DisplayableEnum {
    val titleResolver: StringResolveScope<String>
}

@Composable
fun <T> PracticeConfigurationEnumSelector(
    title: String,
    subtitle: String,
    values: List<T>,
    selected: T,
    onSelected: (T) -> Unit
) where T : Enum<T>, T : DisplayableEnum {

    PracticeConfigurationItem(
        title = title,
        subtitle = subtitle
    ) {

        var expanded by remember { mutableStateOf(false) }

        Box(
            modifier = Modifier.offset(Dimens.ContentPaddingSmall)
        ) {

            PracticeConfigurationDropDownButton(
                text = resolveString(selected.titleResolver),
                onClick = { expanded = true }
            )

            AppDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
            ) {
                values.forEach {
                    AppDropdownMenuItem(
                        onClick = {
                            onSelected(it)
                            expanded = false
                        },
                        content = { Text(resolveString(it.titleResolver)) }
                    )
                }
            }
        }

    }

}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PracticeSummaryContainer(
    practiceDuration: Duration,
    summaryItemsCount: Int,
    onFinishClick: () -> Unit,
    extraHeaderContent: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {

    Column(
        modifier = Modifier.fillMaxSize()
            .wrapContentSize()
            .widthIn(max = 400.dp)
            .padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {

        Column(
            modifier = Modifier.weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {


            AppListItem(
                headlineContent = {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {

                        PracticeSummaryInfoLabel(
                            title = stringResource(Res.string.practice_summary_header_time),
                            data = resolveString {
                                commonPractice.summaryTimeSpentValue(practiceDuration)
                            }
                        )

                        PracticeSummaryInfoLabel(
                            title = stringResource(Res.string.practice_summary_header_reviews),
                            data = summaryItemsCount.toString()
                        )

                        extraHeaderContent()

                    }
                }
            )

            HorizontalDivider()

            content()

            HorizontalDivider()

        }

        Button(
            onClick = onFinishClick,
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppListItemDefaults.ExtraPaddings),
            shape = MaterialTheme.shapes.medium,
            colors = ButtonDefaults.neutralButtonColors()
        ) {
            Text(stringResource(Res.string.practice_summary_button))
        }

    }

}

@Composable
fun PracticeSummaryEmptyList() {

    Text(
        text = stringResource(Res.string.practice_summary_empty),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 50.dp)
            .wrapContentSize()
    )

}

@Composable
fun RowScope.PracticeSummaryInfoLabel(
    title: String,
    data: String
) {
    Column(
        modifier = Modifier.weight(1f),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center
        )
        Text(
            text = data,
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center
        )
    }
}


@OptIn(ExperimentalCoroutinesApi::class)
@Composable
fun PracticeSummaryItem(
    index: Int,
    header: @Composable () -> Unit,
    totalReviews: Deferred<Int>,
    nextInterval: Duration,
    onClick: () -> Unit
) {
    AppListItem(
        leadingContent = { Text(index.plus(1).toString()) },
        onClick = onClick,
        headlineContent = header,
        supportingContent = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Insights,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )

                Text(
                    text = stringResource(
                        Res.string.practice_summary_item_insights,
                        totalReviews.getCompleted().toString(),
                        resolveString { commonPractice.formattedSrsInterval(nextInterval) }
                    ),
                    fontSize = 12.sp
                )
            }
        },
        trailingContent = { Icon(Icons.AutoMirrored.Default.NavigateNext, null) }
    )
}

@Composable
fun PracticeEarlyFinishDialog(
    onDismissRequest: () -> Unit,
    onConfirmClick: () -> Unit
) {

    val strings = resolveString { commonPractice }

    MultiplatformDialog(
        onDismissRequest = onDismissRequest,
        title = {
            Text(
                text = strings.earlyFinishDialogTitle,
                style = MaterialTheme.typography.headlineSmall
            )
        },
        content = {
            Text(
                text = strings.earlyFinishDialogMessage,
                style = MaterialTheme.typography.bodyMedium
            )
        },
        buttons = {
            TextButton(onClick = onDismissRequest) {
                Text(text = strings.earlyFinishDialogCancelButton)
            }
            TextButton(onClick = onConfirmClick) {
                Text(text = strings.earlyFinishDialogAcceptButton)
            }
        }
    )
}
