package ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ua.syt0r.kanji.core.app_data.data.JapaneseWord
import ua.syt0r.kanji.presentation.common.resources.string.resolveString
import ua.syt0r.kanji.presentation.common.theme.extraColorScheme
import ua.syt0r.kanji.presentation.common.ui.LocalOrientation
import ua.syt0r.kanji.presentation.common.ui.Orientation
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.ExpandablePracticeAnswerButtonsRow
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.ExpandableVocabPracticeAnswersRowState
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeAnswer
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeAnswers
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.SelectedReadingAnswer
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.VocabQuestionMode
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.VocabReviewState
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.sanitizePickerMeaningPrompt

@Composable
fun VocabPracticeReadingPickerUI(
    reviewState: VocabReviewState.Reading,
    answers: PracticeAnswers,
    onInfoClick: () -> Unit,
    onAnswerSelected: (String) -> Unit,
    onNextClick: (PracticeAnswer) -> Unit,
    onFeedbackClick: (JapaneseWord) -> Unit
) {
    val selectedAnswer by reviewState.selectedAnswer
    val isAnswered = selectedAnswer != null

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            VocabPromptBadgeRow(
                questionMode = reviewState.questionMode,
                answerMode = reviewState.answerMode
            )

            val questionTitle = resolveString(reviewState.questionMode.titleResolver)
            val badgeLabel = resolveString { commonPractice.questionPromptBadge(questionTitle) }

            if (!isAnswered && reviewState.questionMode == VocabQuestionMode.Meaning) {
                VocabMeaningCard(
                    meaning = reviewState.questionCharacter,
                    showHeaderLabel = true,
                    showInfoButton = false
                )
            } else {
                VocabPromptCard(
                    badge = if (isAnswered) resolveString { vocabPractice.readingLabel } else badgeLabel,
                    subtitle = if (isAnswered) reviewState.romaji else null
                ) {
                    if (!isAnswered && reviewState.questionMode == VocabQuestionMode.Romaji) {
                        VocabAdaptiveRomajiText(romaji = reviewState.questionCharacter)
                    } else {
                        VocabAdaptiveFuriganaText(furiganaString = reviewState.displayReading.value)
                    }
                }

                AnimatedVisibility(
                    visible = isAnswered || reviewState.showMeaning,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    val displayedMeaning = if (isAnswered) {
                        reviewState.meaning
                    } else {
                        sanitizePickerMeaningPrompt(reviewState.meaning, reviewState.romaji)
                    }
                    VocabMeaningCard(
                        meaning = displayedMeaning,
                        romaji = if (isAnswered) reviewState.romaji else null,
                        showInfoButton = true,
                        infoEnabled = isAnswered,
                        onInfoClick = onInfoClick
                    )
                }
            }
        }

        val maxItemsInEachRow = when (LocalOrientation.current) {
            Orientation.Portrait -> 2
            Orientation.Landscape -> 4
        }
        val answerRows = reviewState.answers.chunked(maxItemsInEachRow)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            answerRows.forEach { rowAnswers ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowAnswers.forEach { answer ->
                        ReadingAnswerButton(
                            answer = answer,
                            isMeaningOption = reviewState.isMeaningOptions,
                            selectedAnswer = selectedAnswer,
                            enabled = !isAnswered,
                            onClick = { onAnswerSelected(answer) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }

                    val missingSpots = maxItemsInEachRow - rowAnswers.size
                    if (missingSpots != 0) {
                        Spacer(Modifier.weight(missingSpots.toFloat()))
                    }
                }
            }
        }

        val updatedState = rememberUpdatedState(reviewState to answers)

        ExpandablePracticeAnswerButtonsRow(
            state = remember {
                derivedStateOf {
                    val (state, updatedAnswers) = updatedState.value
                    ExpandableVocabPracticeAnswersRowState(
                        answers = updatedAnswers,
                        showButton = state.selectedAnswer.value != null
                    )
                }
            },
            onClick = {
                val updatedAnswer = it.copy(
                    mistakes = if (selectedAnswer!!.isCorrect && it != answers.again) 0 else 1
                )
                onNextClick(updatedAnswer)
            },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ReadingAnswerButton(
    answer: String,
    isMeaningOption: Boolean,
    selectedAnswer: SelectedReadingAnswer?,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (textColor, containerColor, borderColor) = MaterialTheme.run {
        when {
            answer == selectedAnswer?.correct -> {
                Triple(
                    colorScheme.surface,
                    extraColorScheme.success,
                    extraColorScheme.success
                )
            }

            answer == selectedAnswer?.selected && !selectedAnswer.isCorrect -> {
                Triple(
                    colorScheme.surface,
                    colorScheme.error,
                    colorScheme.error
                )
            }

            else -> {
                Triple(
                    colorScheme.onSurface,
                    colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    colorScheme.outlineVariant.copy(alpha = 0.5f)
                )
            }
        }
    }

    Button(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, borderColor),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        colors = ButtonDefaults.buttonColors(
            contentColor = textColor,
            disabledContentColor = textColor,
            containerColor = containerColor,
            disabledContainerColor = containerColor
        ),
        enabled = enabled,
        modifier = modifier.heightIn(min = 52.dp)
    ) {
        Text(
            text = answer,
            style = if (isMeaningOption) {
                MaterialTheme.typography.bodyMedium
            } else {
                MaterialTheme.typography.titleMedium
            },
            textAlign = TextAlign.Center
        )
    }
}
