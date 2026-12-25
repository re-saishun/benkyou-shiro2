package ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowOutward
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ua.syt0r.kanji.core.app_data.data.FuriganaString
import ua.syt0r.kanji.core.app_data.data.withoutAnnotations
import ua.syt0r.kanji.presentation.common.resources.string.resolveString
import ua.syt0r.kanji.presentation.common.ui.FuriganaText
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.VocabQuestionMode
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.isLeadingRomajiLine
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.parseMeaningLines

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VocabQuestionModeSelector(
    title: String,
    subtitle: String,
    selected: VocabQuestionMode,
    onSelected: (VocabQuestionMode) -> Unit,
    options: List<VocabQuestionMode> = VocabQuestionMode.entries,
    testTagPrefix: String = "vocab_question_mode",
    modifier: Modifier = Modifier
) {
    ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeConfigurationAccordion(
        title = title,
        subtitle = subtitle,
        summaryText = resolveString(selected.titleResolver),
        showExpandIcon = false,
        testTag = "${testTagPrefix}_accordion",
        modifier = modifier
    ) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            maxItemsInEachRow = if (options.size <= 3) options.size else 2,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            options.forEach { mode ->
                val isSelected = mode == selected
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelected(mode) },
                    label = {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = resolveString(mode.titleResolver),
                                maxLines = 1
                            )
                        }
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("${testTagPrefix}_${mode.name.lowercase()}")
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VocabPromptBadgeRow(
    questionMode: VocabQuestionMode,
    answerMode: VocabQuestionMode,
    modifier: Modifier = Modifier
) {
    // Question / Answer labels intentionally removed for cleaner practice focus
}

@Composable
fun VocabPromptCard(
    badge: String? = null,
    subtitle: String? = null,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(if (compact) Modifier else Modifier.widthIn(max = 560.dp)),
        shape = RoundedCornerShape(if (compact) 16.dp else 20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (compact) Modifier.heightIn(min = 104.dp) else Modifier)
                .padding(
                    horizontal = if (compact) 18.dp else 20.dp,
                    vertical = if (compact) 20.dp else 22.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 10.dp, Alignment.CenterVertically)
        ) {
            content()

            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = if (compact) {
                        MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, lineHeight = 23.sp)
                    } else {
                        MaterialTheme.typography.titleMedium
                    },
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
fun VocabAdaptiveFuriganaText(
    furiganaString: FuriganaString,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val charLength = furiganaString.withoutAnnotations().length
    val textStyle = if (compact) {
        when {
            charLength <= 4 -> MaterialTheme.typography.displayMedium.copy(
                fontSize = 54.sp,
                lineHeight = 62.sp,
                textAlign = TextAlign.Center
            )

            charLength <= 7 -> MaterialTheme.typography.displaySmall.copy(
                fontSize = 42.sp,
                lineHeight = 50.sp,
                textAlign = TextAlign.Center
            )

            charLength <= 11 -> MaterialTheme.typography.headlineLarge.copy(
                fontSize = 34.sp,
                lineHeight = 42.sp,
                textAlign = TextAlign.Center
            )

            else -> MaterialTheme.typography.headlineSmall.copy(
                fontSize = 28.sp,
                lineHeight = 35.sp,
                textAlign = TextAlign.Center
            )
        }
    } else {
        when {
            charLength <= 4 -> MaterialTheme.typography.displayLarge.copy(
                fontSize = 46.sp,
                lineHeight = 56.sp,
                textAlign = TextAlign.Center
            )

            charLength <= 7 -> MaterialTheme.typography.displayMedium.copy(
                fontSize = 36.sp,
                lineHeight = 46.sp,
                textAlign = TextAlign.Center
            )

            charLength <= 11 -> MaterialTheme.typography.displaySmall.copy(
                fontSize = 28.sp,
                lineHeight = 38.sp,
                textAlign = TextAlign.Center
            )

            else -> MaterialTheme.typography.headlineMedium.copy(
                fontSize = 24.sp,
                lineHeight = 32.sp,
                textAlign = TextAlign.Center
            )
        }
    }

    FuriganaText(
        furiganaString = furiganaString,
        textStyle = textStyle,
        annotationTextStyle = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
        modifier = modifier
    )
}

@Composable
fun VocabAdaptiveRomajiText(
    romaji: String,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val textStyle = if (compact) {
        when {
            romaji.length <= 12 -> MaterialTheme.typography.displaySmall.copy(
                fontSize = 40.sp,
                lineHeight = 48.sp
            )

            romaji.length <= 22 -> MaterialTheme.typography.headlineMedium.copy(
                fontSize = 32.sp,
                lineHeight = 39.sp
            )

            else -> MaterialTheme.typography.headlineSmall.copy(
                fontSize = 26.sp,
                lineHeight = 33.sp
            )
        }
    } else {
        when {
            romaji.length <= 12 -> MaterialTheme.typography.displaySmall.copy(
                fontSize = 32.sp,
                lineHeight = 40.sp
            )

            romaji.length <= 22 -> MaterialTheme.typography.headlineMedium.copy(
                fontSize = 26.sp,
                lineHeight = 34.sp
            )

            else -> MaterialTheme.typography.titleLarge.copy(
                lineHeight = 30.sp
            )
        }
    }

    Text(
        text = romaji,
        style = textStyle,
        fontWeight = FontWeight.Medium,
        textAlign = TextAlign.Center,
        modifier = modifier
    )
}

@Composable
fun VocabMeaningCard(
    meaning: String,
    modifier: Modifier = Modifier,
    romaji: String? = null,
    showHeaderLabel: Boolean = true,
    showInfoButton: Boolean = true,
    infoEnabled: Boolean = true,
    onInfoClick: () -> Unit = {},
    infoButtonTestTag: String? = null,
    compact: Boolean = false,
    mutedText: Boolean = false
) {
    val lines = parseMeaningLines(meaning)
    val horizontalPadding = if (compact) 20.dp else 18.dp
    val verticalPadding = if (compact) 12.dp else 16.dp

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(if (compact) Modifier else Modifier.widthIn(max = 560.dp)),
        shape = RoundedCornerShape(if (compact) 16.dp else 16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPadding, vertical = verticalPadding),
                horizontalAlignment = if (compact) Alignment.CenterHorizontally else Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 10.dp)
            ) {
                if (compact) {
                    if (showHeaderLabel) {
                        Text(
                            text = resolveString { vocabPractice.meaningAndExplanationLabel },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = if (showInfoButton) 26.dp else 0.dp)
                        )
                    }
                } else if (showHeaderLabel || showInfoButton) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        if (showHeaderLabel) {
                            Text(
                                text = resolveString { vocabPractice.meaningAndExplanationLabel },
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }

                        if (showInfoButton) {
                            IconButton(
                                enabled = infoEnabled,
                                onClick = onInfoClick,
                                modifier = Modifier.then(
                                    if (infoButtonTestTag != null) Modifier.testTag(infoButtonTestTag)
                                    else Modifier
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ArrowOutward,
                                    contentDescription = resolveString { vocabPractice.detailsButton }
                                )
                            }
                        }
                    }
                }

                if (lines.size <= 1) {
                    val singleLine = lines.firstOrNull() ?: meaning
                    val singleStyle = when {
                        mutedText -> if (compact) MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp, lineHeight = 24.sp) else MaterialTheme.typography.titleMedium
                        compact -> MaterialTheme.typography.titleLarge.copy(fontSize = 21.sp, lineHeight = 27.sp)
                        singleLine.length <= 40 -> MaterialTheme.typography.headlineSmall
                        else -> MaterialTheme.typography.titleLarge
                    }
                    Text(
                        text = singleLine,
                        style = singleStyle,
                        fontWeight = if (compact && !mutedText) FontWeight.SemiBold else null,
                        color = if (mutedText) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        textAlign = if (compact) TextAlign.Center else TextAlign.Start,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = if (compact) 4.dp else 0.dp)
                    )
                } else {
                    val hasLeadingRomaji = isLeadingRomajiLine(lines.first(), romaji)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = if (compact) Alignment.CenterHorizontally else Alignment.Start,
                        verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp)
                    ) {
                        lines.forEachIndexed { index, line ->
                            when {
                                hasLeadingRomaji && index == 0 -> {
                                    Text(
                                        text = line,
                                        style = if (compact) MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 21.sp) else MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = if (compact) TextAlign.Center else TextAlign.Start,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                (hasLeadingRomaji && index == 1) || (!hasLeadingRomaji && index == 0) -> {
                                    Text(
                                        text = line,
                                        style = if (compact) {
                                            MaterialTheme.typography.titleLarge.copy(fontSize = 21.sp, lineHeight = 27.sp)
                                        } else {
                                            MaterialTheme.typography.titleLarge
                                        },
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        textAlign = if (compact) TextAlign.Center else TextAlign.Start,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    if (index < lines.lastIndex) {
                                        HorizontalDivider(
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                        )
                                    }
                                }

                                else -> {
                                    Text(
                                        text = line,
                                        style = if (compact) {
                                            MaterialTheme.typography.bodyMedium.copy(fontSize = 16.sp, lineHeight = 22.sp)
                                        } else {
                                            MaterialTheme.typography.bodyLarge
                                        },
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = if (compact) TextAlign.Center else TextAlign.Start,
                                        lineHeight = if (compact) 22.sp else 23.sp,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (compact && showInfoButton) {
                IconButton(
                    enabled = infoEnabled,
                    onClick = onInfoClick,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .then(
                            if (infoButtonTestTag != null) Modifier.testTag(infoButtonTestTag)
                            else Modifier
                        )
                ) {
                    Icon(
                        imageVector = Icons.Default.ArrowOutward,
                        contentDescription = resolveString { vocabPractice.detailsButton },
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun VocabExampleSentenceCard(
    text: String,
    furigana: FuriganaString,
    translation: String,
    showTranslation: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 520.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = resolveString { vocabPractice.exampleSentenceLabel },
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            SelectionContainer {
                if (showTranslation) {
                    FuriganaText(
                        furiganaString = furigana,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(lineHeight = 24.sp),
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 24.sp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            if (showTranslation && translation.isNotBlank()) {
                SelectionContainer {
                    Text(
                        text = translation,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}
