package ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import ua.syt0r.kanji.Res
import ua.syt0r.kanji.core.app_data.data.JapaneseWord
import ua.syt0r.kanji.practice_summary_header_accuracy
import ua.syt0r.kanji.presentation.common.MultiplatformBackHandler
import ua.syt0r.kanji.presentation.common.ScreenVocabPracticeType
import ua.syt0r.kanji.presentation.common.resources.string.resolveString
import ua.syt0r.kanji.presentation.common.theme.snapToBiggerContainerCrossfadeTransitionSpec
import ua.syt0r.kanji.presentation.common.ui.FancyLoading
import ua.syt0r.kanji.presentation.common.ui.FuriganaText
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeAnswer
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeConfigurationContainer
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeConfigurationEnumSelector
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeConfigurationItemsSelector
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeConfigurationOption
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeEarlyFinishDialog
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeSummaryContainer
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeSummaryEmptyList
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeSummaryInfoLabel
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeSummaryItem
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeToolbar
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeToolbarState
import ua.syt0r.kanji.presentation.screen.main.screen.practice_letter.data.WritingPracticeHintMode
import ua.syt0r.kanji.presentation.screen.main.screen.practice_letter.data.WritingPracticeInputMode
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.VocabPracticeScreenContract.ScreenState
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.VocabQuestionMode
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.VocabReviewState
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.VocabSummaryItem
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.resolveDifferentVocabPrompt
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.ui.VocabPracticeFlashcardUI
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.ui.VocabPracticeReadingPickerUI
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.ui.VocabPracticeWritingUI
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.ui.VocabQuestionModeSelector

@Composable
fun VocabPracticeScreenUI(
    state: State<ScreenState>,
    onConfigured: () -> Unit,
    onSaveConfiguration: () -> Unit = {},
    onFlashcardAnswerRevealClick: () -> Unit,
    onReadingPickerAnswerSelected: (String) -> Unit,
    onNext: (PracticeAnswer) -> Unit,
    onInfoClick: (VocabReviewState) -> Unit,
    onCharacterInfoClick: (String) -> Unit,
    onSummaryItemClick: (VocabSummaryItem) -> Unit,
    onFeedback: (JapaneseWord) -> Unit,
    navigateBack: () -> Unit,
    finishPractice: () -> Unit
) {

    var showPracticeFinishDialog by rememberSaveable { mutableStateOf(false) }
    if (showPracticeFinishDialog) {
        PracticeEarlyFinishDialog(
            onDismissRequest = { showPracticeFinishDialog = false },
            onConfirmClick = {
                finishPractice()
                showPracticeFinishDialog = false
            }
        )
    }

    val tryNavigateBack = {
        val isSafeToLeave = state.value.let {
            it is ScreenState.Configuration || it is ScreenState.Summary
        }

        if (isSafeToLeave) navigateBack()
        else showPracticeFinishDialog = true
    }

    MultiplatformBackHandler(onBack = tryNavigateBack)

    Scaffold(
        topBar = {
            PracticeToolbar(
                state = state.toPracticeToolbarState(),
                onUpButtonClick = tryNavigateBack
            )
        },
        modifier = Modifier.fillMaxSize()
    ) { paddingValues ->

        AnimatedContent(
            targetState = state.value,
            transitionSpec = snapToBiggerContainerCrossfadeTransitionSpec(),
            modifier = Modifier.fillMaxSize().padding(paddingValues)
        ) {

            when (it) {
                ScreenState.Loading -> {
                    FancyLoading(Modifier.fillMaxSize().wrapContentSize())
                }

                is ScreenState.Configuration -> {
                    ScreenConfiguration(
                        screenState = it,
                        onConfigured = onConfigured,
                        onSaveConfiguration = onSaveConfiguration
                    )
                }

                is ScreenState.Review -> {
                    ScreenReview(
                        screenState = it,
                        onFlashcardAnswerRevealClick = onFlashcardAnswerRevealClick,
                        onAnswerSelected = onReadingPickerAnswerSelected,
                        onNextClick = onNext,
                        onInfoClick = onInfoClick,
                        onCharacterInfoClick = onCharacterInfoClick,
                        onFeedbackClick = onFeedback
                    )
                }

                is ScreenState.Summary -> {
                    ScreenSummary(
                        screenState = it,
                        onVocabClick = onSummaryItemClick,
                        onFinishClick = navigateBack
                    )
                }
            }

        }

    }

}

@Composable
private fun State<ScreenState>.toPracticeToolbarState(): State<PracticeToolbarState> {
    return remember {
        derivedStateOf {
            when (val currentValue = value) {
                ScreenState.Loading,
                is ScreenState.Summary -> PracticeToolbarState.Idle

                is ScreenState.Configuration -> PracticeToolbarState.Configuration

                is ScreenState.Review -> PracticeToolbarState.Review(
                    practiceQueueProgress = currentValue.state.value.progress
                )
            }
        }
    }
}

@Composable
private fun ScreenConfiguration(
    screenState: ScreenState.Configuration,
    onConfigured: () -> Unit,
    onSaveConfiguration: () -> Unit
) {

    val practiceTypeTitle = resolveString(screenState.practiceType.titleResolver)
    val isIndonesian = ua.syt0r.kanji.presentation.common.resources.string.LocalStrings.current ===
        ua.syt0r.kanji.presentation.common.resources.string.IndonesianStrings

    val flashcardLabel = resolveString { vocabPracticeTypeFlashcard }
    val readingPickerLabel = resolveString { vocabPracticeTypeReadingPicker }
    val writingLabel = resolveString { vocabPracticeTypeWriting }

    val cleanModeTitle = if (isIndonesian) "Clean Mode" else "Clean Mode"
    val cleanModeSubtitle = if (isIndonesian) {
        "Sembunyikan catatan di dalam [ ... ] saat latihan"
    } else {
        "Hide bracketed notes [ ... ] during practice"
    }
    val optionalTitle = if (isIndonesian) "Opsional" else "Optional"
    val optionalSubtitle = if (isIndonesian) {
        "Share mode, clean mode, dan pengaturan tambahan"
    } else {
        "Share mode, clean mode, and extra options"
    }

    PracticeConfigurationContainer(
        onClick = onConfigured,
        onSaveClick = onSaveConfiguration,
        practiceTypeMessage = resolveString { vocabPractice.configurationTitle(practiceTypeTitle) }
    ) {

        when (screenState.practiceType) {
            ScreenVocabPracticeType.Flashcard -> {
                var questionMode by screenState.flashcard.questionMode
                var answerMode by screenState.flashcard.answerMode
                var cleanMode by screenState.flashcard.cleanMode
                var shareModes by screenState.flashcard.shareModes

                PracticeConfigurationItemsSelector(
                    state = screenState.cardsSelectorState
                )

                VocabQuestionModeSelector(
                    title = resolveString { vocabPractice.questionModeConfigurationTitle },
                    subtitle = resolveString { vocabPractice.flashcardQuestionModeConfigurationMessage },
                    selected = questionMode,
                    onSelected = {
                        questionMode = it
                        answerMode = resolveDifferentVocabPrompt(it, answerMode)
                    },
                    testTagPrefix = "vocab_flashcard_question_mode"
                )
                VocabQuestionModeSelector(
                    title = resolveString { vocabPractice.answerModeConfigurationTitle },
                    subtitle = resolveString { vocabPractice.flashcardAnswerModeConfigurationMessage },
                    selected = answerMode,
                    onSelected = {
                        answerMode = it
                        questionMode = resolveDifferentVocabPrompt(it, questionMode)
                    },
                    testTagPrefix = "vocab_flashcard_answer_mode"
                )

                ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeConfigurationAccordion(
                    title = optionalTitle,
                    subtitle = optionalSubtitle,
                    testTag = "vocab_flashcard_optional_accordion"
                ) {
                    ua.syt0r.kanji.presentation.screen.main.screen.practice_common.ShareModeAccordion(
                        availableModes = listOf(
                            ScreenVocabPracticeType.ReadingPicker.dataType.srsPracticeType.value.toString() to readingPickerLabel,
                            ScreenVocabPracticeType.Writing.dataType.srsPracticeType.value.toString() to writingLabel
                        ),
                        selectedModes = shareModes,
                        onSelectedModesChange = { shareModes = it },
                        testTagPrefix = "vocab_flashcard_share_mode"
                    )
                    PracticeConfigurationOption(
                        title = cleanModeTitle,
                        subtitle = cleanModeSubtitle,
                        checked = cleanMode,
                        onChange = { cleanMode = it }
                    )
                }
            }

            ScreenVocabPracticeType.ReadingPicker -> {
                var questionMode by screenState.readingPicker.questionMode
                var answerMode by screenState.readingPicker.answerMode
                var showMeaning by screenState.readingPicker.showMeaning
                var cleanMode by screenState.readingPicker.cleanMode
                var shareModes by screenState.readingPicker.shareModes

                PracticeConfigurationItemsSelector(
                    state = screenState.cardsSelectorState
                )

                VocabQuestionModeSelector(
                    title = resolveString { vocabPractice.questionModeConfigurationTitle },
                    subtitle = resolveString { vocabPractice.readingPickerQuestionModeConfigurationMessage },
                    selected = questionMode,
                    onSelected = {
                        questionMode = it
                        answerMode = resolveDifferentVocabPrompt(it, answerMode)
                    },
                    testTagPrefix = "vocab_picker_question_mode"
                )

                VocabQuestionModeSelector(
                    title = resolveString { vocabPractice.answerModeConfigurationTitle },
                    subtitle = resolveString { vocabPractice.readingPickerAnswerModeConfigurationMessage },
                    selected = answerMode,
                    onSelected = {
                        answerMode = it
                        questionMode = resolveDifferentVocabPrompt(it, questionMode)
                    },
                    testTagPrefix = "vocab_picker_answer_mode"
                )

                if (questionMode != VocabQuestionMode.Meaning && answerMode != VocabQuestionMode.Meaning) {
                    PracticeConfigurationOption(
                        title = resolveString { vocabPractice.readingMeaningConfigurationTitle },
                        subtitle = resolveString { vocabPractice.readingMeaningConfigurationMessage },
                        checked = showMeaning,
                        onChange = { showMeaning = it }
                    )
                }

                ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeConfigurationAccordion(
                    title = optionalTitle,
                    subtitle = optionalSubtitle,
                    testTag = "vocab_picker_optional_accordion"
                ) {
                    ua.syt0r.kanji.presentation.screen.main.screen.practice_common.ShareModeAccordion(
                        availableModes = listOf(
                            ScreenVocabPracticeType.Flashcard.dataType.srsPracticeType.value.toString() to flashcardLabel,
                            ScreenVocabPracticeType.Writing.dataType.srsPracticeType.value.toString() to writingLabel
                        ),
                        selectedModes = shareModes,
                        onSelectedModesChange = { shareModes = it },
                        testTagPrefix = "vocab_picker_share_mode"
                    )
                    PracticeConfigurationOption(
                        title = cleanModeTitle,
                        subtitle = cleanModeSubtitle,
                        checked = cleanMode,
                        onChange = { cleanMode = it }
                    )
                }
            }

            ScreenVocabPracticeType.Writing -> {
                val letterStrings = resolveString { letterPractice }
                val vocabStrings = resolveString { vocabPractice }

                var questionMode by screenState.writing.questionMode
                var answerMode by screenState.writing.answerMode
                var selectedHintMode by screenState.writing.hintMode
                var selectedInputMode by screenState.writing.inputMode
                var showKanaReading by screenState.writing.showKanaReading
                var noTranslationLayout by screenState.writing.noTranslationsLayout
                var leftHandedMode by screenState.writing.leftHandedMode
                var altStrokeEvaluatorEnabled by screenState.writing.altStrokeEvaluatorEnabled
                var cleanMode by screenState.writing.cleanMode
                var shareModes by screenState.writing.shareModes

                // Main: Selected & bar -> Preview -> Shuffle -> New cards order
                PracticeConfigurationItemsSelector(
                    state = screenState.cardsSelectorState
                )

                WordsPreview(
                    words = screenState.writing.unfilteredWordsPreview.value,
                    selectedCount = screenState.cardsSelectorState.selectedCountIntState
                )

                // Question & Answer Prompts as accordions showing selected option
                VocabQuestionModeSelector(
                    title = vocabStrings.questionModeConfigurationTitle,
                    subtitle = vocabStrings.writingQuestionModeConfigurationMessage,
                    selected = questionMode,
                    onSelected = {
                        questionMode = it
                        answerMode = resolveDifferentVocabPrompt(it, answerMode)
                    },
                    testTagPrefix = "vocab_writing_question_mode"
                )

                VocabQuestionModeSelector(
                    title = vocabStrings.answerModeConfigurationTitle,
                    subtitle = vocabStrings.writingAnswerModeConfigurationMessage,
                    selected = answerMode,
                    onSelected = {
                        answerMode = it
                        questionMode = resolveDifferentVocabPrompt(it, questionMode)
                    },
                    testTagPrefix = "vocab_writing_answer_mode"
                )

                // Hint stroke & Input mode
                PracticeConfigurationEnumSelector(
                    title = letterStrings.hintStrokesTitle,
                    subtitle = vocabStrings.writingHintStrokesMessage,
                    values = WritingPracticeHintMode.entries,
                    selected = selectedHintMode,
                    onSelected = { selectedHintMode = it }
                )

                PracticeConfigurationEnumSelector(
                    title = letterStrings.inputModeTitle,
                    subtitle = vocabStrings.writingInputModeMessage,
                    values = WritingPracticeInputMode.entries,
                    selected = selectedInputMode,
                    onSelected = { selectedInputMode = it }
                )

                // Optional collapsed accordion at bottom
                ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeConfigurationAccordion(
                    title = optionalTitle,
                    subtitle = optionalSubtitle,
                    testTag = "vocab_writing_optional_accordion"
                ) {
                    ua.syt0r.kanji.presentation.screen.main.screen.practice_common.ShareModeAccordion(
                        availableModes = listOf(
                            ScreenVocabPracticeType.Flashcard.dataType.srsPracticeType.value.toString() to flashcardLabel,
                            ScreenVocabPracticeType.ReadingPicker.dataType.srsPracticeType.value.toString() to readingPickerLabel
                        ),
                        selectedModes = shareModes,
                        onSelectedModesChange = { shareModes = it },
                        testTagPrefix = "vocab_writing_share_mode"
                    )

                    PracticeConfigurationOption(
                        title = cleanModeTitle,
                        subtitle = cleanModeSubtitle,
                        checked = cleanMode,
                        onChange = { cleanMode = it }
                    )

                    PracticeConfigurationOption(
                        title = vocabStrings.writingKanaReadingConfigurationTitle,
                        subtitle = vocabStrings.writingKanaReadingConfigurationMessage,
                        checked = showKanaReading,
                        onChange = { showKanaReading = it }
                    )

                    PracticeConfigurationOption(
                        title = letterStrings.noTranslationLayoutTitle,
                        subtitle = vocabStrings.writingNoTranslationLayoutMessage,
                        checked = noTranslationLayout,
                        onChange = { noTranslationLayout = it }
                    )

                    PracticeConfigurationOption(
                        title = letterStrings.leftHandedModeTitle,
                        subtitle = letterStrings.leftHandedModeMessage,
                        checked = leftHandedMode,
                        onChange = { leftHandedMode = it }
                    )

                    PracticeConfigurationOption(
                        title = letterStrings.altStrokeEvaluatorTitle,
                        subtitle = letterStrings.altStrokeEvaluatorMessage,
                        checked = altStrokeEvaluatorEnabled,
                        onChange = { altStrokeEvaluatorEnabled = it }
                    )
                }
            }
        }

    }

}

@Composable
private fun ColumnScope.WordsPreview(
    words: List<String>,
    selectedCount: State<Int>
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
            text = resolveString { vocabPractice.writingWordsPreviewTitle },
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = { previewExpanded = !previewExpanded }) {
            val icon = if (previewExpanded) Icons.Default.KeyboardArrowUp
            else Icons.Default.KeyboardArrowDown
            Icon(imageVector = icon, contentDescription = null)
        }
    }

    if (previewExpanded) {
        val count = selectedCount.value
        Text(
            text = buildAnnotatedString {
                words.forEachIndexed { index, word ->
                    if (index > 0) append("・")
                    if (index < count) {
                        append(word)
                    } else {
                        withStyle(SpanStyle(color = MaterialTheme.colorScheme.surfaceVariant)) {
                            append(word)
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 30.dp),
            style = MaterialTheme.typography.titleMedium
        )
    }
}

@Composable
private fun ScreenReview(
    screenState: ScreenState.Review,
    onFlashcardAnswerRevealClick: () -> Unit,
    onAnswerSelected: (String) -> Unit,
    onNextClick: (PracticeAnswer) -> Unit,
    onInfoClick: (VocabReviewState) -> Unit,
    onCharacterInfoClick: (String) -> Unit,
    onFeedbackClick: (JapaneseWord) -> Unit
) {

    AnimatedContent(
        targetState = screenState.state.value,
        contentKey = { it.transitionKey },
        transitionSpec = {
            fadeIn(tween(180, delayMillis = 120)) togetherWith fadeOut(tween(110))
        },
        modifier = Modifier.fillMaxSize()
    ) { reviewState ->
        Box(
            modifier = Modifier.fillMaxSize()
        ) {
            when (val currentState = reviewState.reviewState) {
                is VocabReviewState.Flashcard -> {
                    VocabPracticeFlashcardUI(
                        reviewState = currentState,
                        answers = reviewState.answers,
                        onRevealAnswerClick = onFlashcardAnswerRevealClick,
                        onNextClick = onNextClick,
                        onInfoClick = { onInfoClick(currentState) },
                    )
                }

                is VocabReviewState.Reading -> {
                    VocabPracticeReadingPickerUI(
                        reviewState = currentState,
                        answers = reviewState.answers,
                        onAnswerSelected = onAnswerSelected,
                        onNextClick = onNextClick,
                        onInfoClick = { onInfoClick(currentState) },
                        onFeedbackClick = onFeedbackClick
                    )
                }

                is VocabReviewState.Writing -> {
                    VocabPracticeWritingUI(
                        reviewState = currentState,
                        answers = reviewState.answers,
                        answerSelected = onNextClick,
                        onInfoClick = { onInfoClick(currentState) },
                        onCharacterInfoClick = onCharacterInfoClick,
                        onFeedbackClick = onFeedbackClick
                    )
                }
            }
        }
    }

}

@Composable
private fun ScreenSummary(
    screenState: ScreenState.Summary,
    onVocabClick: (VocabSummaryItem) -> Unit,
    onFinishClick: () -> Unit
) {

    PracticeSummaryContainer(
        practiceDuration = screenState.practiceDuration,
        summaryItemsCount = screenState.results.size,
        onFinishClick = onFinishClick,
        extraHeaderContent = {
            if (screenState.accuracy != null) {
                PracticeSummaryInfoLabel(
                    title = stringResource(Res.string.practice_summary_header_accuracy),
                    data = "${screenState.accuracy}%"
                )
            }
        }
    ) {

        screenState.results.takeIf { it.isNotEmpty() }
            ?.forEachIndexed { index, item ->
                PracticeSummaryItem(
                    index = index,
                    header = {
                        FuriganaText(
                            furiganaString = item.reading,
                            modifier = Modifier
                        )
                    },
                    totalReviews = item.totalReviews,
                    nextInterval = item.nextInterval,
                    onClick = { onVocabClick(item) }
                )
            }
            ?: PracticeSummaryEmptyList()

    }

}
