package ua.syt0r.kanji.presentation.screen.main.screen.practice_letter.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.rememberBottomSheetScaffoldState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import ua.syt0r.kanji.core.app_data.data.JapaneseWord
import ua.syt0r.kanji.core.app_data.data.formattedVocabDefinition
import ua.syt0r.kanji.core.app_data.data.withEncodedText
import ua.syt0r.kanji.core.japanese.KanaReading
import ua.syt0r.kanji.presentation.common.AppListItemDefaults
import ua.syt0r.kanji.presentation.common.FuriganaWordHeadline
import ua.syt0r.kanji.presentation.common.MultiplatformBackHandler
import ua.syt0r.kanji.presentation.common.clickable
import ua.syt0r.kanji.presentation.common.copyCentered
import ua.syt0r.kanji.presentation.common.resources.string.IndonesianStrings
import ua.syt0r.kanji.presentation.common.resources.string.LocalStrings
import ua.syt0r.kanji.presentation.common.resources.string.resolveString
import ua.syt0r.kanji.presentation.common.theme.Dimens
import ua.syt0r.kanji.presentation.common.trackItemPosition
import ua.syt0r.kanji.presentation.common.ui.FuriganaText
import ua.syt0r.kanji.presentation.common.ui.LocalOrientation
import ua.syt0r.kanji.presentation.common.ui.Material3BottomSheetScaffold
import ua.syt0r.kanji.presentation.common.ui.Orientation
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.CharacterWritingProgress
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeAnswer
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeAnswerButtonsContainer
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeAnswerButtonsRow
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeAnswers
import ua.syt0r.kanji.presentation.screen.main.screen.practice_letter.data.LetterPracticeExampleWord
import ua.syt0r.kanji.presentation.screen.main.screen.practice_letter.data.LetterPracticeLayoutConfiguration
import ua.syt0r.kanji.presentation.screen.main.screen.practice_letter.data.LetterPracticeReviewState

@Composable
fun LetterPracticeWritingUI(
    layoutConfiguration: LetterPracticeLayoutConfiguration.WritingLayoutConfiguration,
    reviewState: LetterPracticeReviewState.Writing,
    onNextClick: (PracticeAnswer) -> Unit,
    speakKana: (KanaReading) -> Unit,
    onWordClick: (JapaneseWord) -> Unit
) {

    val reviewState = rememberUpdatedState(reviewState)

    val infoSectionState = reviewState.asInfoSectionState(layoutConfiguration)
    val wordsBottomSheetState = reviewState.asWordsBottomSheetState()

    val scaffoldState = rememberBottomSheetScaffoldState()
    val coroutineScope = rememberCoroutineScope()

    if (scaffoldState.bottomSheetState.isExpanded) {
        MultiplatformBackHandler {
            coroutineScope.launch { scaffoldState.bottomSheetState.collapse() }
        }
    }

    val expressionSectionCoordinates = remember { MutableSharedFlow<LayoutCoordinates?>(1) }
    val bottomSheetScaffoldCoordinates = remember { MutableSharedFlow<LayoutCoordinates?>(1) }

    val onExpressionSectionCoordinatesUpdate: (LayoutCoordinates?) -> Unit = {
        coroutineScope.launch { expressionSectionCoordinates.emit(it) }
    }
    val onBottomSheetScaffoldCoordinatesUpdate: (LayoutCoordinates) -> Unit = {
        coroutineScope.launch { bottomSheetScaffoldCoordinates.emit(it) }
    }

    val bottomSheetHeight = letterPracticeWritingWordsBottomSheetHeight(
        scaffoldCoordinates = bottomSheetScaffoldCoordinates,
        expressionSectionCoordinates = expressionSectionCoordinates
    )

    val openBottomSheet: () -> Unit = {
        coroutineScope.launch { scaffoldState.bottomSheetState.expand() }
    }

    val hideBottomSheet: () -> Unit = {
        coroutineScope.launch { scaffoldState.bottomSheetState.collapse() }
    }

    if (LocalOrientation.current == Orientation.Portrait) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize()
        ) {
            val totalHeight = maxHeight
            val estimatedButtonsHeight = 84.dp
            val usableHeight = (totalHeight - estimatedButtonsHeight).coerceAtLeast(320.dp)
            val canvasSize = minOf(
                maxWidth - 24.dp,
                usableHeight * 0.49f
            ).coerceIn(210.dp, 370.dp)
            val canvasSectionHeight = canvasSize + 10.dp
            val questionSectionHeight = (usableHeight - canvasSectionHeight).coerceAtLeast(200.dp)

            Column(modifier = Modifier.fillMaxSize()) {
                Material3BottomSheetScaffold(
                    scaffoldState = scaffoldState,
                    sheetContent = {
                        LetterPracticeWritingWordsBottomSheet(
                            state = wordsBottomSheetState,
                            sheetContentHeight = bottomSheetHeight,
                            hideSheet = hideBottomSheet,
                            onWordClick = onWordClick
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(questionSectionHeight + canvasSectionHeight)
                        .onGloballyPositioned(onBottomSheetScaffoldCoordinatesUpdate)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(questionSectionHeight),
                            contentAlignment = Alignment.Center
                        ) {
                            LetterPracticeWritingInfoSection(
                                state = infoSectionState,
                                onExpressionsClick = openBottomSheet,
                                onExpressionSectionCoordinatesUpdate = onExpressionSectionCoordinatesUpdate,
                                speakKana = speakKana,
                                modifier = Modifier.width(canvasSize)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(canvasSectionHeight),
                            contentAlignment = Alignment.Center
                        ) {
                            LetterPracticeWritingInputSection(
                                state = reviewState,
                                modifier = Modifier.size(canvasSize)
                            )
                        }
                    }
                }

                AnswerButtons(
                    resetKey = reviewState.value,
                    placeholderAnswers = reviewState.value.answers,
                    letterWritingButtonsState = reviewState.toAnswerButtonsState(),
                    studyCompleted = { reviewState.value.isStudyMode.value = false },
                    answerSelected = onNextClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }
        }
    } else {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            val infoSection: @Composable RowScope.() -> Unit = {
                Material3BottomSheetScaffold(
                    scaffoldState = scaffoldState,
                    sheetContent = {
                        LetterPracticeWritingWordsBottomSheet(
                            state = wordsBottomSheetState,
                            sheetContentHeight = bottomSheetHeight,
                            hideSheet = hideBottomSheet,
                            onWordClick = onWordClick
                        )
                    },
                    modifier = Modifier
                        .fillMaxHeight()
                        .weight(1f)
                        .onGloballyPositioned(onBottomSheetScaffoldCoordinatesUpdate)
                ) {
                    LetterPracticeWritingInfoSection(
                        state = infoSectionState,
                        onExpressionsClick = openBottomSheet,
                        onExpressionSectionCoordinatesUpdate = onExpressionSectionCoordinatesUpdate,
                        speakKana = speakKana,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            val inputSection: @Composable RowScope.() -> Unit = {
                LetterPracticeWritingInputSection(
                    state = reviewState,
                    modifier = Modifier
                        .fillMaxHeight()
                        .weight(1f)
                        .wrapContentSize()
                        .sizeIn(maxWidth = 400.dp)
                        .aspectRatio(1f)
                        .padding(20.dp)
                )
            }

            val (firstSection, secondSection) = when (layoutConfiguration.leftHandedMode) {
                true -> inputSection to infoSection
                false -> infoSection to inputSection
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                firstSection()
                secondSection()
            }

            AnswerButtons(
                resetKey = reviewState.value,
                placeholderAnswers = reviewState.value.answers,
                letterWritingButtonsState = reviewState.toAnswerButtonsState(),
                studyCompleted = { reviewState.value.isStudyMode.value = false },
                answerSelected = onNextClick,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

}


private sealed interface LetterWritingButtonsState {
    object Hidden : LetterWritingButtonsState
    object SkipStudyButtons : LetterWritingButtonsState
    object StudyButtons : LetterWritingButtonsState
    data class DefaultButtons(
        val answers: PracticeAnswers,
        val mistakes: Int
    ) : LetterWritingButtonsState
}

@Composable
private fun State<LetterPracticeReviewState.Writing>.toAnswerButtonsState(): State<LetterWritingButtonsState> =
    remember {
        derivedStateOf {
            val currentState = value
            val writerState = currentState.writerState.value
            val progress = writerState.progress.value

            when {
                progress is CharacterWritingProgress.Completed.Idle -> {
                    if (currentState.isStudyMode.value) LetterWritingButtonsState.StudyButtons
                    else LetterWritingButtonsState.DefaultButtons(
                        answers = currentState.answers,
                        mistakes = progress.mistakes
                    )
                }

                currentState.isStudyMode.value -> LetterWritingButtonsState.SkipStudyButtons

                else -> LetterWritingButtonsState.Hidden
            }
        }
    }


@Composable
private fun AnswerButtons(
    resetKey: Any,
    placeholderAnswers: PracticeAnswers,
    letterWritingButtonsState: State<LetterWritingButtonsState>,
    studyCompleted: () -> Unit,
    answerSelected: (PracticeAnswer) -> Unit,
    modifier: Modifier
) {
    val isIndonesian = LocalStrings.current === IndonesianStrings
    val current = letterWritingButtonsState.value
    val lastVisibleState = remember(resetKey) {
        mutableStateOf<LetterWritingButtonsState>(LetterWritingButtonsState.Hidden)
    }
    if (current !is LetterWritingButtonsState.Hidden) {
        lastVisibleState.value = current
    }

    Box(
        modifier = modifier.height(IntrinsicSize.Max),
        contentAlignment = Alignment.BottomCenter
    ) {
        PracticeAnswerButtonsRow(
            answers = placeholderAnswers,
            enableKeyboardControls = false,
            enabled = false,
            onClick = {},
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = 0f }
                .clearAndSetSemantics { }
        )

        AnimatedVisibility(
            visible = current !is LetterWritingButtonsState.Hidden,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(120)),
            modifier = Modifier.matchParentSize()
        ) {
            when (val writingButtonsState = lastVisibleState.value) {
                LetterWritingButtonsState.Hidden -> Unit

                LetterWritingButtonsState.SkipStudyButtons -> {
                    PracticeAnswerButtonsContainer(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxHeight()
                                .padding(horizontal = 20.dp)
                                .clip(MaterialTheme.shapes.medium)
                                .clickable(studyCompleted)
                                .widthIn(max = 400.dp)
                                .fillMaxWidth()
                                .padding(horizontal = Dimens.SpacingBig),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Dimens.SpacingMid)
                        ) {
                            Spacer(Modifier.weight(1f))
                            Text(
                                text = if (isIndonesian) "Lewati" else "Skip",
                                style = MaterialTheme.typography.bodyLarge.copyCentered(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Default.NavigateNext,
                                contentDescription = if (isIndonesian) "Lewati" else "Skip",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(24.dp, 24.dp)
                                    .wrapContentSize(Alignment.CenterStart)
                            )
                        }
                    }
                }

                LetterWritingButtonsState.StudyButtons -> {
                    PracticeAnswerButtonsContainer(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxHeight()
                                .padding(horizontal = 20.dp)
                                .clip(MaterialTheme.shapes.medium)
                                .clickable(studyCompleted)
                                .widthIn(max = 400.dp)
                                .fillMaxWidth()
                                .padding(horizontal = Dimens.SpacingBig),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Dimens.SpacingMid)
                        ) {
                            Spacer(Modifier.weight(1f))
                            Text(
                                text = resolveString { letterPractice.studyFinishedButton },
                                modifier = Modifier,
                                style = MaterialTheme.typography.bodyLarge.copyCentered(),
                                textAlign = TextAlign.Center
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Default.NavigateNext,
                                contentDescription = null,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(24.dp, 24.dp)
                                    .wrapContentSize(Alignment.CenterStart)
                            )
                        }
                    }
                }

                is LetterWritingButtonsState.DefaultButtons -> {
                    PracticeAnswerButtonsRow(
                        answers = writingButtonsState.answers,
                        onClick = {
                            val updatedAnswer = it.copy(mistakes = writingButtonsState.mistakes)
                            answerSelected(updatedAnswer)
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}

@Composable
fun WritingPracticeVocabHeadline(
    word: LetterPracticeExampleWord,
    reveal: Boolean,
    letter: String
) {
    when {
        word.romaji != null -> {
            Text(formattedVocabDefinition(word.romaji, word.word.combinedGlossary()))
        }

        reveal -> {
            FuriganaWordHeadline(
                reading = word.word.reading,
                glossary = word.word.combinedGlossary()
            )
        }

        else -> {
            val text = formattedVocabDefinition(word.word.reading, word.word.combinedGlossary())
                .withEncodedText(letter)
            FuriganaText(text)
        }
    }
}
