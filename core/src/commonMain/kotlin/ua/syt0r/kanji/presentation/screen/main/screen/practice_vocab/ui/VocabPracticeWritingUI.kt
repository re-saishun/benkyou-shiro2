package ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.ArrowOutward
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import ua.syt0r.kanji.core.app_data.data.CharacterRadical
import ua.syt0r.kanji.core.app_data.data.JapaneseWord
import ua.syt0r.kanji.core.app_data.data.toFurigana
import ua.syt0r.kanji.core.japanese.isHiragana
import ua.syt0r.kanji.presentation.common.AppListItemDefaults
import ua.syt0r.kanji.presentation.common.MultiplatformDialog
import ua.syt0r.kanji.presentation.common.copyCentered
import ua.syt0r.kanji.presentation.common.resources.string.IndonesianStrings
import ua.syt0r.kanji.presentation.common.resources.string.LocalStrings
import ua.syt0r.kanji.presentation.common.resources.string.resolveString
import ua.syt0r.kanji.presentation.common.theme.Dimens
import ua.syt0r.kanji.presentation.common.theme.extraColorScheme
import ua.syt0r.kanji.presentation.common.ui.LocalOrientation
import ua.syt0r.kanji.presentation.common.ui.Orientation
import ua.syt0r.kanji.presentation.common.ui.kanji.Kanji
import ua.syt0r.kanji.presentation.common.ui.kanji.KanjiReadingsContainer
import ua.syt0r.kanji.presentation.common.ui.kanji.RadicalKanji
import ua.syt0r.kanji.presentation.common.ui.kanji.getColoredKanjiStrokes
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.CharacterWriter
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.CharacterWriterDecorations
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.CharacterWritingProgress
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeAnswer
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeAnswerButtonsContainer
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeAnswerButtonsRow
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeAnswers
import ua.syt0r.kanji.presentation.screen.main.screen.practice_letter.ui.KanjiVariantsRow
import ua.syt0r.kanji.presentation.screen.main.screen.practice_letter.ui.LetterPracticeKanaInfo
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.VocabCharacterDetails
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.VocabCharacterWritingData
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.VocabQuestionMode
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.VocabReviewState
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.sanitizeHiraganaHints
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.sanitizePickerMeaningPrompt

@Composable
fun VocabPracticeWritingUI(
    reviewState: VocabReviewState.Writing,
    answers: PracticeAnswers,
    answerSelected: (PracticeAnswer) -> Unit,
    onInfoClick: () -> Unit,
    onCharacterInfoClick: (String) -> Unit,
    onFeedbackClick: (JapaneseWord) -> Unit
) {

    AutoSwitchSelectedItemLaunchedEffect(reviewState)

    val handleAnswer = { answer: PracticeAnswer ->
        val strokeMistakes = reviewState.charactersData
            .filterIsInstance<VocabCharacterWritingData.WithStrokes>()
            .map { it.reviewWriterState.progress.value }
            .filterIsInstance<CharacterWritingProgress.Completed>()
            .sumOf { it.mistakes }
        val updatedAnswer = answer.copy(
            mistakes = if (answer == answers.again) strokeMistakes.coerceAtLeast(1) else strokeMistakes
        )
        answerSelected(updatedAnswer)
    }

    val revealAnswer = remember(reviewState) {
        derivedStateOf {
            !reviewState.isStudyMode.value &&
                    reviewState.charactersData.filterIsInstance<VocabCharacterWritingData.WithStrokes>()
                        .all { it.reviewWriterState.progress.value is CharacterWritingProgress.Completed }
        }
    }

    val updatedState = rememberUpdatedState(reviewState to answers)
    val buttonsState = remember(reviewState) {
        derivedStateOf {
            val (state, currentAnswers) = updatedState.value
            val allCompletedIdle = state.charactersData
                .filterIsInstance<VocabCharacterWritingData.WithStrokes>()
                .all { it.writerState.value.progress.value is CharacterWritingProgress.Completed.Idle }

            when {
                state.isStudyMode.value && !allCompletedIdle -> VocabWritingButtonsState.SkipStudyButtons
                !allCompletedIdle -> VocabWritingButtonsState.Hidden
                state.isStudyMode.value -> VocabWritingButtonsState.StudyButtons
                else -> VocabWritingButtonsState.AnswerButtons(currentAnswers)
            }
        }
    }

    val onStudyCompleted: () -> Unit = {
        reviewState.isStudyMode.value = false
        reviewState.selected.value = reviewState.charactersData
            .firstOrNull { it is VocabCharacterWritingData.WithStrokes }
            ?: reviewState.charactersData.first()
    }

    val selectedReviewState = rememberUpdatedState(reviewState.selected.value)

    val portrait = LocalOrientation.current == Orientation.Portrait

    if (portrait) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize()
        ) {
            val totalHeight = maxHeight
            val estimatedButtonsHeight = 84.dp
            val usableHeight = (totalHeight - estimatedButtonsHeight).coerceAtLeast(360.dp)
            val inputCanvasSize = minOf(
                maxWidth - 24.dp,
                usableHeight * 0.49f
            ).coerceIn(210.dp, 370.dp)
            val canvasSectionHeight = inputCanvasSize + 10.dp
            val questionSectionHeight = (usableHeight - canvasSectionHeight).coerceAtLeast(200.dp)

            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Section 1: Fixed Question Area (matching canvas outer width exactly)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(questionSectionHeight),
                    contentAlignment = Alignment.Center
                ) {
                    Progress(
                        reviewState = reviewState,
                        revealAnswer = revealAnswer,
                        onInfoClick = onInfoClick,
                        onCharacterInfoClick = onCharacterInfoClick,
                        modifier = Modifier
                            .width(inputCanvasSize)
                            .verticalScroll(rememberScrollState())
                            .padding(top = 10.dp, bottom = 6.dp)
                    )
                }

                // Section 2: Fixed Answer Writing Canvas Area
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(canvasSectionHeight),
                    contentAlignment = Alignment.Center
                ) {
                    Input(
                        state = selectedReviewState,
                        showStudyModeIndicator = reviewState.isStudyMode.value,
                        modifier = Modifier.size(inputCanvasSize)
                    )
                }

                // Section 3: Fixed Review Buttons Area
                VocabWritingAnswerButtons(
                    resetKey = reviewState,
                    placeholderAnswers = answers,
                    buttonsState = buttonsState,
                    studyCompleted = onStudyCompleted,
                    answerSelected = handleAnswer,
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
            val progressPane: @Composable RowScope.() -> Unit = {
                Progress(
                    reviewState = reviewState,
                    revealAnswer = revealAnswer,
                    onInfoClick = onInfoClick,
                    onCharacterInfoClick = onCharacterInfoClick,
                    modifier = Modifier.weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                )
            }
            val inputPane: @Composable RowScope.() -> Unit = {
                Input(
                    state = selectedReviewState,
                    showStudyModeIndicator = reviewState.isStudyMode.value,
                    modifier = Modifier.weight(1f)
                        .fillMaxHeight()
                        .padding(20.dp)
                        .wrapContentSize()
                        .widthIn(max = 400.dp)
                        .aspectRatio(1f, matchHeightConstraintsFirst = true)
                )
            }

            val (firstPane, secondPane) = if (reviewState.leftHandedMode) {
                inputPane to progressPane
            } else {
                progressPane to inputPane
            }

            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                firstPane()
                secondPane()
            }

            VocabWritingAnswerButtons(
                resetKey = reviewState,
                placeholderAnswers = answers,
                buttonsState = buttonsState,
                studyCompleted = onStudyCompleted,
                answerSelected = handleAnswer,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

}

private sealed interface VocabWritingButtonsState {
    object Hidden : VocabWritingButtonsState
    object SkipStudyButtons : VocabWritingButtonsState
    object StudyButtons : VocabWritingButtonsState
    data class AnswerButtons(val answers: PracticeAnswers) : VocabWritingButtonsState
}

@Composable
private fun VocabWritingAnswerButtons(
    resetKey: Any,
    placeholderAnswers: PracticeAnswers,
    buttonsState: State<VocabWritingButtonsState>,
    studyCompleted: () -> Unit,
    answerSelected: (PracticeAnswer) -> Unit,
    modifier: Modifier
) {
    val isIndonesian = LocalStrings.current === IndonesianStrings
    val current = buttonsState.value
    val lastVisibleState = remember(resetKey) {
        mutableStateOf<VocabWritingButtonsState>(VocabWritingButtonsState.Hidden)
    }
    if (current !is VocabWritingButtonsState.Hidden) {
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
            visible = current !is VocabWritingButtonsState.Hidden,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(120)),
            modifier = Modifier.matchParentSize()
        ) {
            when (val state = lastVisibleState.value) {
                VocabWritingButtonsState.Hidden -> Unit

                VocabWritingButtonsState.SkipStudyButtons -> {
                    PracticeAnswerButtonsContainer(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxHeight()
                                .padding(horizontal = 20.dp)
                                .clip(MaterialTheme.shapes.medium)
                                .clickable(onClick = studyCompleted)
                                .widthIn(max = 400.dp)
                                .fillMaxWidth()
                                .padding(horizontal = Dimens.SpacingBig)
                                .testTag("vocab_writing_skip_study_button"),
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

                VocabWritingButtonsState.StudyButtons -> {
                    PracticeAnswerButtonsContainer(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxHeight()
                                .padding(horizontal = 20.dp)
                                .clip(MaterialTheme.shapes.medium)
                                .clickable(onClick = studyCompleted)
                                .widthIn(max = 400.dp)
                                .fillMaxWidth()
                                .padding(horizontal = Dimens.SpacingBig)
                                .testTag("vocab_writing_review_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Dimens.SpacingMid)
                        ) {
                            Spacer(Modifier.weight(1f))
                            Text(
                                text = resolveString { letterPractice.studyFinishedButton },
                                style = MaterialTheme.typography.bodyLarge.copyCentered(),
                                textAlign = TextAlign.Center
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Default.NavigateNext,
                                contentDescription = resolveString { letterPractice.studyFinishedButton },
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(24.dp, 24.dp)
                                    .wrapContentSize(Alignment.CenterStart)
                            )
                        }
                    }
                }

                is VocabWritingButtonsState.AnswerButtons -> {
                    PracticeAnswerButtonsRow(
                        answers = state.answers,
                        onClick = answerSelected,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}

@Composable
private fun Progress(
    reviewState: VocabReviewState.Writing,
    revealAnswer: State<Boolean>,
    onInfoClick: () -> Unit,
    onCharacterInfoClick: (String) -> Unit,
    modifier: Modifier,
) {

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {

        val isRevealedOrStudy = reviewState.isStudyMode.value || revealAnswer.value
        val showMeaningCard = isRevealedOrStudy
        val isIndonesian = LocalStrings.current === IndonesianStrings

        var showLettersInfoHelpDialog by remember { mutableStateOf(false) }
        var detailDialogCharacter by remember(reviewState) { mutableStateOf<VocabCharacterDetails?>(null) }

        if (!isRevealedOrStudy) {
            when (reviewState.questionMode) {
                VocabQuestionMode.Word -> {
                    val wordPrompt = reviewState.vocabReference.kanjiReading
                        ?: reviewState.vocabReference.kanaReading
                        ?: reviewState.kanaReading
                    VocabPromptCard(compact = true) {
                        VocabAdaptiveFuriganaText(furiganaString = wordPrompt.toFurigana(), compact = true)
                    }
                }

                VocabQuestionMode.Kana -> {
                    VocabPromptCard(compact = true) {
                        VocabAdaptiveFuriganaText(furiganaString = reviewState.kanaReading.toFurigana(), compact = true)
                    }
                }

                VocabQuestionMode.Romaji -> {
                    VocabPromptCard(compact = true) {
                        VocabAdaptiveRomajiText(romaji = reviewState.romaji, compact = true)
                    }
                }

                VocabQuestionMode.Meaning -> {
                    val showMeaningContent = !reviewState.noTranslationsLayout
                    val promptMeaning = when {
                        !showMeaningContent -> resolveString { letterPractice.noKanjiTranslationsLabel }
                        reviewState.answerMode == VocabQuestionMode.Romaji ->
                            sanitizePickerMeaningPrompt(reviewState.meaning, reviewState.romaji)
                        else -> sanitizeHiraganaHints(reviewState.meaning)
                    }
                    val meaningStyle = when {
                        promptMeaning.length <= 24 -> MaterialTheme.typography.headlineMedium.copy(
                            fontSize = 30.sp,
                            lineHeight = 36.sp
                        )
                        promptMeaning.length <= 50 -> MaterialTheme.typography.headlineSmall.copy(
                            fontSize = 25.sp,
                            lineHeight = 31.sp
                        )
                        else -> MaterialTheme.typography.titleLarge.copy(
                            fontSize = 21.sp,
                            lineHeight = 27.sp
                        )
                    }
                    VocabPromptCard(compact = true) {
                        Text(
                            text = promptMeaning,
                            style = meaningStyle,
                            fontWeight = FontWeight.SemiBold,
                            color = if (showMeaningContent) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp)
                        )
                    }
                }
            }
        } else {
            when (reviewState.answerMode) {
                VocabQuestionMode.Word -> {
                    val wordAnswerText = reviewState.vocabReference.kanjiReading
                        ?: reviewState.vocabReference.kanaReading
                        ?: reviewState.kanaReading
                    val wordSubtitle = if (reviewState.showKanaReading &&
                        reviewState.kanaReading.isNotBlank() &&
                        reviewState.kanaReading != wordAnswerText
                    ) {
                        "${reviewState.kanaReading} · ${reviewState.romaji}"
                    } else {
                        reviewState.romaji
                    }
                    VocabPromptCard(subtitle = wordSubtitle, compact = true) {
                        VocabAdaptiveFuriganaText(furiganaString = wordAnswerText.toFurigana(), compact = true)
                    }
                }

                VocabQuestionMode.Kana -> {
                    VocabPromptCard(subtitle = reviewState.romaji, compact = true) {
                        VocabAdaptiveFuriganaText(furiganaString = reviewState.kanaReading.toFurigana(), compact = true)
                    }
                }

                VocabQuestionMode.Romaji -> {
                    VocabPromptCard(compact = true) {
                        VocabAdaptiveRomajiText(romaji = reviewState.romaji, compact = true)
                    }
                }

                VocabQuestionMode.Meaning -> {
                    val wordAnswerText = reviewState.vocabReference.kanjiReading
                        ?: reviewState.vocabReference.kanaReading
                        ?: reviewState.kanaReading
                    val wordSubtitle = if (reviewState.showKanaReading &&
                        reviewState.kanaReading.isNotBlank() &&
                        reviewState.kanaReading != wordAnswerText
                    ) {
                        "${reviewState.kanaReading} · ${reviewState.romaji}"
                    } else {
                        reviewState.romaji
                    }
                    VocabPromptCard(subtitle = wordSubtitle, compact = true) {
                        VocabAdaptiveFuriganaText(furiganaString = wordAnswerText.toFurigana(), compact = true)
                    }
                }
            }
        }

        if (showMeaningCard) {
            val showMeaningContent = !reviewState.noTranslationsLayout || isRevealedOrStudy
            val displayedMeaningText = when {
                !showMeaningContent -> resolveString { letterPractice.noKanjiTranslationsLabel }
                isRevealedOrStudy -> reviewState.meaning
                reviewState.answerMode == VocabQuestionMode.Romaji ->
                    sanitizePickerMeaningPrompt(reviewState.meaning, reviewState.romaji)
                else -> sanitizeHiraganaHints(reviewState.meaning)
            }

            VocabMeaningCard(
                meaning = displayedMeaningText,
                romaji = if (showMeaningContent && (isRevealedOrStudy || reviewState.answerMode != VocabQuestionMode.Romaji)) {
                    reviewState.romaji
                } else {
                    null
                },
                showHeaderLabel = true,
                showInfoButton = true,
                infoEnabled = revealAnswer.value,
                onInfoClick = onInfoClick,
                infoButtonTestTag = "vocab_writing_vocab_info_button",
                compact = true,
                mutedText = !showMeaningContent
            )
        }

        val canShowKanaReadingChip = reviewState.showKanaReading &&
                (isRevealedOrStudy || (reviewState.questionMode != VocabQuestionMode.Kana &&
                        reviewState.answerMode != VocabQuestionMode.Kana))

        if (canShowKanaReadingChip) {
            val hasUncompletedHiragana = !isRevealedOrStudy &&
                    reviewState.charactersData.any { charData ->
                        val isHiraganaChar = charData.character.firstOrNull()?.isHiragana() == true
                        val notCompleted = (charData as? VocabCharacterWritingData.WithStrokes)
                            ?.writerState?.value?.progress?.value !is CharacterWritingProgress.Completed
                        isHiraganaChar && notCompleted
                    }

            val readingHintText = if (hasUncompletedHiragana) {
                reviewState.romaji
            } else {
                reviewState.kanaReading
            }

            if (readingHintText.isNotBlank()) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                ) {
                    Text(
                        text = readingHintText,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
                    )
                }
            }
        }

        val lazyListState = rememberLazyListState()
        AutoscrollCharacterIndicatorRowLaunchedEffect(reviewState, lazyListState)

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth()
            ) {
                // Row 1: Right-aligned compact "Letters info ?" header (text height only)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 10.dp, top = 4.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { showLettersInfoHelpDialog = true }
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                            .testTag("vocab_writing_letters_info_help_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = if (isIndonesian) "Info huruf" else "Letters info",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                        )
                        Icon(
                            imageVector = Icons.Outlined.HelpOutline,
                            contentDescription = if (isIndonesian) "Info huruf" else "Letters info",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }

                // Row 2: Enlarged character tiles
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 8.dp, end = 8.dp, top = 2.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                    state = lazyListState
                ) {
                    items(reviewState.charactersData) { charData ->
                        val isTileCompleted = (charData as? VocabCharacterWritingData.WithStrokes)
                            ?.writerState?.value?.progress?.value is CharacterWritingProgress.Completed
                        val canShowDetails = reviewState.isStudyMode.value ||
                                isTileCompleted ||
                                revealAnswer.value
                        val details = reviewState.characterDetails[charData.character]

                        CharacterStateIndicator(
                            characterData = charData,
                            selectedState = reviewState.selected,
                            isStudyMode = reviewState.isStudyMode.value,
                            onTileClick = {
                                if (canShowDetails && details != null) {
                                    detailDialogCharacter = details
                                }
                            }
                        )
                    }
                }
            }
        }

        if (showLettersInfoHelpDialog) {
            MultiplatformDialog(
                onDismissRequest = { showLettersInfoHelpDialog = false },
                title = {
                    Text(
                        text = if (isIndonesian) "Info huruf" else "Letters info"
                    )
                },
                content = {
                    Text(
                        text = if (isIndonesian) {
                            "Ketuk salah satu kotak huruf untuk melihat detail huruf, urutan goresan, bacaan, dan artinya (tersedia saat mode petunjuk goresan atau setelah huruf selesai dijawab)."
                        } else {
                            "Tap a tile to view letter detail info, stroke order, readings, and meanings (available during hint stroke study mode or after answering)."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                buttons = {
                    TextButton(
                        onClick = { showLettersInfoHelpDialog = false },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(if (isIndonesian) "Mengerti" else "Got it")
                    }
                }
            )
        }

        detailDialogCharacter?.let { details ->
            CharacterDetailPopupDialog(
                details = details,
                reviewState = reviewState,
                isIndonesian = isIndonesian,
                onDismiss = { detailDialogCharacter = null },
                onOpenFullInfo = {
                    detailDialogCharacter = null
                    onCharacterInfoClick(details.character)
                }
            )
        }
    }

}

@Composable
private fun CharacterDetailPopupDialog(
    details: VocabCharacterDetails,
    reviewState: VocabReviewState.Writing,
    isIndonesian: Boolean,
    onDismiss: () -> Unit,
    onOpenFullInfo: () -> Unit
) {
    MultiplatformDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = details.character,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = resolveString { letterPractice.strokeCountTitle(details.strokes.size) },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        content = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (details) {
                    is VocabCharacterDetails.Kanji -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            VocabAnimatedKanjiPreview(
                                strokes = details.strokes,
                                radicals = details.radicals,
                                shouldHighlightRadicals = reviewState.radicalsHighlight,
                                toggleRadicalsHighlight = {
                                    reviewState.radicalsHighlight.value = !reviewState.radicalsHighlight.value
                                },
                                modifier = Modifier.size(80.dp)
                            )
                            if (details.meanings.isNotEmpty()) {
                                Text(
                                    text = details.meanings.joinToString(),
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        KanjiReadingsContainer(
                            on = details.on,
                            kun = details.kun,
                            modifier = Modifier.fillMaxWidth()
                        )

                        details.variants?.let {
                            KanjiVariantsRow(variants = it)
                        }
                    }

                    is VocabCharacterDetails.Kana -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Kanji(
                                strokes = details.strokes,
                                modifier = Modifier.size(72.dp)
                            )
                            LetterPracticeKanaInfo(
                                kanaSystem = details.kanaSystem,
                                reading = details.reading,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        },
        buttons = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(if (isIndonesian) "Tutup" else "Close")
            }
            Button(
                onClick = onOpenFullInfo,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("vocab_writing_character_info_button")
            ) {
                Text(if (isIndonesian) "Detail lengkap" else "Full info")
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Default.ArrowOutward,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    )
}

@Composable
private fun VocabAnimatedKanjiPreview(
    strokes: List<Path>,
    radicals: List<CharacterRadical>,
    shouldHighlightRadicals: State<Boolean>,
    toggleRadicalsHighlight: () -> Unit,
    modifier: Modifier = Modifier
) {
    val radicalsTransition = updateTransition(
        targetState = shouldHighlightRadicals.value,
        label = "Vocab radical highlight transition"
    )

    radicalsTransition.AnimatedContent(
        modifier = modifier
            .size(64.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = toggleRadicalsHighlight),
        transitionSpec = { fadeIn() togetherWith fadeOut() }
    ) { shouldHighlight ->
        when (shouldHighlight) {
            true -> RadicalKanji(
                strokes = getColoredKanjiStrokes(
                    strokes = strokes,
                    radicalToStrokeRangeList = radicals.map {
                        val range = it.startPosition until (it.startPosition + it.strokesCount)
                        it.radical to range
                    }
                ),
                modifier = Modifier.fillMaxSize()
            )

            false -> Kanji(
                strokes = strokes,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun Input(
    state: State<VocabCharacterWritingData>,
    showStudyModeIndicator: Boolean,
    modifier: Modifier
) {

    CharacterWriterDecorations(
        modifier = modifier,
        showStudyModeIndicator = showStudyModeIndicator,
        state = remember {
            derivedStateOf {
                state.value.let { it as? VocabCharacterWritingData.WithStrokes }?.writerState?.value
            }
        }
    ) {

        Crossfade(
            targetState = state.value
        ) { writingData ->

            when (writingData) {
                is VocabCharacterWritingData.NoStrokes -> {}
                is VocabCharacterWritingData.WithStrokes -> CharacterWriter(
                    state = writingData.writerState.value,
                    modifier = Modifier.fillMaxSize()
                )
            }

        }

    }

}

private enum class CharacterWritingDisplayState { NoWritingData, Writing, Correct, Failed }

@Composable
private fun CharacterStateIndicator(
    characterData: VocabCharacterWritingData,
    selectedState: MutableState<VocabCharacterWritingData>,
    isStudyMode: Boolean,
    onTileClick: () -> Unit = {}
) {

    val state = when (characterData) {
        is VocabCharacterWritingData.NoStrokes -> {
            CharacterWritingDisplayState.NoWritingData
        }

        is VocabCharacterWritingData.WithStrokes -> {
            when (val status = characterData.writerState.value.progress.value) {
                CharacterWritingProgress.Writing -> {
                    CharacterWritingDisplayState.Writing
                }

                is CharacterWritingProgress.Completed -> {
                    if (status.isCorrect) CharacterWritingDisplayState.Correct
                    else CharacterWritingDisplayState.Failed
                }

            }
        }
    }

    val borderColor = when (state) {
        CharacterWritingDisplayState.NoWritingData,
        CharacterWritingDisplayState.Writing -> MaterialTheme.colorScheme.surfaceVariant

        CharacterWritingDisplayState.Failed -> MaterialTheme.colorScheme.error
        CharacterWritingDisplayState.Correct -> MaterialTheme.extraColorScheme.success
    }

    val textColor = when {
        state == CharacterWritingDisplayState.NoWritingData -> MaterialTheme.colorScheme
            .onSurface.copy(alpha = 0.6f)

        state == CharacterWritingDisplayState.Writing && isStudyMode -> MaterialTheme.colorScheme.onSurfaceVariant
        state == CharacterWritingDisplayState.Writing -> MaterialTheme.colorScheme.surfaceVariant
        else -> MaterialTheme.colorScheme.onSurface
    }

    Column(
        modifier = Modifier.width(IntrinsicSize.Max),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Box(
            modifier = Modifier
                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                .clip(MaterialTheme.shapes.small)
                .clickable(
                    enabled = state != CharacterWritingDisplayState.NoWritingData
                ) {
                    selectedState.value = characterData
                    onTileClick()
                },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = characterData.character,
                color = textColor,
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp),
                modifier = Modifier
                    .size(43.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(2.dp, borderColor, MaterialTheme.shapes.small)
                    .wrapContentSize()
            )
        }

        Box(
            Modifier
                .width(34.dp)
                .height(2.dp)
                .clip(CircleShape)
                .background(
                    when (characterData == selectedState.value) {
                        true -> MaterialTheme.colorScheme.onSurface
                        false -> MaterialTheme.colorScheme.surface.copy(alpha = 0f)
                    }
                )
        )
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@Composable
private fun AutoSwitchSelectedItemLaunchedEffect(reviewState: VocabReviewState.Writing) {
    LaunchedEffect(reviewState, reviewState.isStudyMode.value) {
        val completedItemIndexes = mutableSetOf<Int>()
        val selectedStateToIndexFlow = snapshotFlow {
            val selected = reviewState.selected.value
            val index = reviewState.charactersData.indexOf(selected)
            selected to index
        }

        selectedStateToIndexFlow.filter { (_, index) -> !completedItemIndexes.contains(index) }
            .flatMapLatest { (state: VocabCharacterWritingData, index: Int) ->
                if (state !is VocabCharacterWritingData.WithStrokes)
                    return@flatMapLatest flow<Int> { }

                val writingStatusFlow = snapshotFlow { state.writerState.value.progress.value }
                writingStatusFlow.filterIsInstance<CharacterWritingProgress.Completed>()
                    .map { index }
            }
            .onEach { index ->
                completedItemIndexes.add(index)
                delay(800)
                val nextState = reviewState.charactersData
                    .filterIsInstance<VocabCharacterWritingData.WithStrokes>()
                    .find { it.writerState.value.progress.value !is CharacterWritingProgress.Completed }
                    ?: return@onEach
                reviewState.selected.value = nextState
            }
            .collect()
    }
}

@Composable
fun AutoscrollCharacterIndicatorRowLaunchedEffect(
    reviewState: VocabReviewState.Writing,
    lazyListState: LazyListState
) {
    LaunchedEffect(reviewState) {
        snapshotFlow { reviewState.selected.value }
            .collectLatest {
                val index = reviewState.charactersData.indexOf(it)

                val offset = lazyListState.layoutInfo.visibleItemsInfo.firstOrNull()
                    ?.size?.times(3) ?: return@collectLatest

                val firstVisibleItemIndex = lazyListState.firstVisibleItemIndex
                if (index < firstVisibleItemIndex + 3)
                    lazyListState.animateScrollToItem(index, -offset)

                val lastVisibleItemIndex = lazyListState.layoutInfo.visibleItemsInfo.last().index
                if (index > lastVisibleItemIndex - 3)
                    lazyListState.animateScrollToItem(index, offset)
            }
    }
}
