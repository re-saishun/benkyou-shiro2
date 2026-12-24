package ua.syt0r.kanji.presentation.screen.main.screen.practice_grammar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ua.syt0r.kanji.core.grammar.GrammarTestQuestion
import ua.syt0r.kanji.core.grammar.ReferenceTranslatePhase
import ua.syt0r.kanji.core.grammar.ReferenceTranslationEntry
import ua.syt0r.kanji.core.grammar.ReferenceWordItem
import ua.syt0r.kanji.core.learn.LearnContentType
import ua.syt0r.kanji.core.learn.LearnPointExtras
import ua.syt0r.kanji.core.user_data.database.GrammarExample
import ua.syt0r.kanji.core.user_data.database.GrammarPointData
import ua.syt0r.kanji.core.user_data.database.GrammarQuiz
import ua.syt0r.kanji.core.user_data.database.VocabDeck
import ua.syt0r.kanji.presentation.common.AppListItem
import ua.syt0r.kanji.presentation.common.resources.string.resolveString
import ua.syt0r.kanji.presentation.common.theme.extraColorScheme
import ua.syt0r.kanji.presentation.common.ui.FuriganaLearnText
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.CreatorCreditOverlay
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeAnswerButtonsContainer
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeEarlyFinishDialog
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeSummaryContainer
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeSummaryEmptyList
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeToolbar
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeToolbarState
import ua.syt0r.kanji.presentation.screen.main.screen.practice_grammar.GrammarPracticeScreenContract.ReviewStep
import ua.syt0r.kanji.presentation.screen.main.screen.practice_grammar.GrammarPracticeScreenContract.ScreenState

@Composable
fun GrammarPracticeScreenUI(
    state: State<ScreenState>,
    onDismissCreatorCredit: () -> Unit,
    onPreviousRead: () -> Unit,
    onNextRead: () -> Unit,
    onQuizOptionSelected: (Int) -> Unit,
    onTestOptionSelected: (Int) -> Unit,
    onRetryTestGeneration: () -> Unit,
    onTranslateReference: (String) -> Unit,
    onAddWordToVocabDeck: (ReferenceWordItem, Long?, String?) -> Unit,
    onClearVocabSaveMessage: () -> Unit,
    onNext: () -> Unit,
    onFinishPractice: () -> Unit,
    navigateBack: () -> Unit
) {

    var showEarlyFinishDialog by remember { mutableStateOf(false) }

    val tryNavigateBack: () -> Unit = {
        when (state.value) {
            is ScreenState.Review -> showEarlyFinishDialog = true
            else -> navigateBack()
        }
    }

    if (showEarlyFinishDialog) {
        PracticeEarlyFinishDialog(
            onDismissRequest = { showEarlyFinishDialog = false },
            onConfirmClick = {
                showEarlyFinishDialog = false
                onFinishPractice()
            }
        )
    }

    val currentState = state.value
    if (currentState is ScreenState.CreatorCredit) {
        CreatorCreditOverlay(
            deckTitle = currentState.deckTitle,
            creatorName = currentState.creatorName,
            onContinue = onDismissCreatorCredit
        )
        return
    }

    val toolbarState = derivedToolbarState(state)

    Scaffold(
        topBar = {
            PracticeToolbar(
                state = toolbarState,
                onUpButtonClick = tryNavigateBack
            )
        },
        modifier = Modifier.fillMaxSize()
    ) { paddingValues ->

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            when (currentState) {
                ScreenState.Loading -> {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center)
                    )
                }

                is ScreenState.CreatorCredit -> Unit

                is ScreenState.GeneratingTest -> GeneratingTestContent(
                    deckTitle = currentState.deckTitle
                )

                is ScreenState.TestError -> TestErrorContent(
                    message = currentState.message,
                    onRetry = onRetryTestGeneration,
                    onClose = navigateBack
                )

                ScreenState.Empty -> EmptyContent(onCloseClick = navigateBack)

                is ScreenState.Review -> ReviewContent(
                    state = currentState,
                    onPreviousRead = onPreviousRead,
                    onNextRead = onNextRead,
                    onQuizOptionSelected = onQuizOptionSelected,
                    onTestOptionSelected = onTestOptionSelected,
                    onTranslateReference = onTranslateReference,
                    onAddWordToVocabDeck = onAddWordToVocabDeck,
                    onClearVocabSaveMessage = onClearVocabSaveMessage,
                    onNext = onNext
                )

                is ScreenState.Summary -> SummaryContent(
                    state = currentState,
                    onFinishClick = navigateBack
                )
            }
        }

    }

}

@Composable
private fun derivedToolbarState(
    state: State<ScreenState>
): State<PracticeToolbarState> {
    return remember(state) {
        derivedStateOf {
            when (val value = state.value) {
                is ScreenState.Review -> PracticeToolbarState.Review(value.progress)
                else -> PracticeToolbarState.Idle
            }
        }
    }
}

@Composable
private fun GeneratingTestContent(deckTitle: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
            .wrapContentSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        CircularProgressIndicator()
        Text(
            text = "Preparing AI Test",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
        Text(
            text = "Analyzing your quiz statistics for \"$deckTitle\" and generating tailored multiple-choice questions...",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 360.dp)
        )
    }
}

@Composable
private fun TestErrorContent(
    message: String,
    onRetry: () -> Unit,
    onClose: () -> Unit
) {
    val strings = resolveString { grammar }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
            .wrapContentSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Unable to generate AI Test",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 360.dp)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TextButton(onClick = onClose) {
                Text(strings.closeButton)
            }
            Button(onClick = onRetry) {
                Text("Retry")
            }
        }
    }
}

@Composable
private fun EmptyContent(onCloseClick: () -> Unit) {
    val strings = resolveString { grammar }
    Column(
        modifier = Modifier.fillMaxSize().wrapContentSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = strings.practiceEmptyQueue,
            style = MaterialTheme.typography.titleMedium
        )
        TextButton(onClick = onCloseClick) {
            Text(strings.closeButton)
        }
    }
}

@Composable
private fun ReviewContent(
    state: ScreenState.Review,
    onPreviousRead: () -> Unit,
    onNextRead: () -> Unit,
    onQuizOptionSelected: (Int) -> Unit,
    onTestOptionSelected: (Int) -> Unit,
    onTranslateReference: (String) -> Unit,
    onAddWordToVocabDeck: (ReferenceWordItem, Long?, String?) -> Unit,
    onClearVocabSaveMessage: () -> Unit,
    onNext: () -> Unit
) {

    Column(modifier = Modifier.fillMaxSize()) {

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .wrapContentSize(Alignment.TopCenter)
                .widthIn(max = 560.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = "${state.contentType.label} · ${resolveString(state.practiceType.titleResolver)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                if (state.totalQuestions > 0 && state.questionNumber > 0) {
                    Text(
                        text = "${state.questionNumber} / ${state.totalQuestions}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            when (val step = state.step) {
                is ReviewStep.Read -> ReadBody(
                    state = state,
                    onTranslateReference = onTranslateReference,
                    onAddWordToVocabDeck = onAddWordToVocabDeck,
                    onClearVocabSaveMessage = onClearVocabSaveMessage
                )

                ReviewStep.QuizQuestion -> state.activeQuiz?.let { quiz ->
                    QuizBody(
                        state = state,
                        quiz = quiz,
                        selectedIndex = null,
                        onTranslateReference = onTranslateReference,
                        onAddWordToVocabDeck = onAddWordToVocabDeck,
                        onClearVocabSaveMessage = onClearVocabSaveMessage,
                        onOptionSelected = onQuizOptionSelected
                    )
                }

                is ReviewStep.QuizResult -> state.activeQuiz?.let { quiz ->
                    QuizBody(
                        state = state,
                        quiz = quiz,
                        selectedIndex = step.selectedIndex,
                        onTranslateReference = onTranslateReference,
                        onAddWordToVocabDeck = onAddWordToVocabDeck,
                        onClearVocabSaveMessage = onClearVocabSaveMessage,
                        onOptionSelected = {}
                    )
                }

                ReviewStep.TestQuestion -> state.activeTestQuestion?.let { testQ ->
                    TestMcqBody(
                        question = testQ,
                        state = state,
                        selectedIndex = null,
                        onTranslateReference = onTranslateReference,
                        onAddWordToVocabDeck = onAddWordToVocabDeck,
                        onClearVocabSaveMessage = onClearVocabSaveMessage,
                        onOptionSelected = onTestOptionSelected
                    )
                }

                is ReviewStep.TestResult -> state.activeTestQuestion?.let { testQ ->
                    TestMcqBody(
                        question = testQ,
                        state = state,
                        selectedIndex = step.selectedIndex,
                        onTranslateReference = onTranslateReference,
                        onAddWordToVocabDeck = onAddWordToVocabDeck,
                        onClearVocabSaveMessage = onClearVocabSaveMessage,
                        onOptionSelected = {}
                    )
                }
            }

        }

        when (state.step) {
            is ReviewStep.Read -> ReadNavigationButtons(
                canGoPrevious = state.canGoPrevious,
                isLastItem = state.isLastReadItem,
                onPrevious = onPreviousRead,
                onNext = onNextRead
            )

            is ReviewStep.QuizResult,
            is ReviewStep.TestResult -> NextButton(onNext)

            else -> {}
        }

    }

}

@Composable
private fun ReadNavigationButtons(
    canGoPrevious: Boolean,
    isLastItem: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit
) {
    PracticeAnswerButtonsContainer {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .padding(horizontal = 20.dp)
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(
                onClick = onPrevious,
                enabled = canGoPrevious,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("learn_read_previous_button"),
                shape = MaterialTheme.shapes.medium
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Previous",
                    modifier = Modifier.padding(start = 6.dp)
                )
            }
            Button(
                onClick = onNext,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("learn_read_next_button"),
                shape = MaterialTheme.shapes.medium
            ) {
                Text(
                    text = if (isLastItem) "Finish" else "Next",
                    modifier = Modifier.padding(end = 6.dp)
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun NextButton(onClick: () -> Unit) {
    PracticeAnswerButtonsContainer {
        Button(
            onClick = onClick,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .padding(horizontal = 20.dp)
                .padding(top = 4.dp)
                .heightIn(min = 48.dp),
            shape = MaterialTheme.shapes.medium
        ) {
            Text(
                text = resolveString { grammar.practiceNextButton },
                modifier = Modifier.padding(vertical = 4.dp)
            )
        }
    }
}

// region Read (Tailored Notebook Layouts)

@Composable
private fun ColumnScope.ReadBody(
    state: ScreenState.Review,
    onTranslateReference: (String) -> Unit,
    onAddWordToVocabDeck: (ReferenceWordItem, Long?, String?) -> Unit,
    onClearVocabSaveMessage: () -> Unit
) {
    val point = state.point
    val contentType = state.contentType
    val showFurigana = state.furiganaEnabled
    val extras = remember(point.nuance) { LearnPointExtras.decode(point.nuance) }
    val effectiveType = extras?.parsedType ?: contentType
    val referenceText = LearnPointExtras.stripMeta(extras?.reference.orEmpty()).trim()

    FuriganaLearnText(
        text = LearnPointExtras.stripMeta(point.title),
        showFurigana = showFurigana,
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold
    )

    HorizontalDivider()

    when (effectiveType) {
        LearnContentType.General -> {
            val readContent = LearnPointExtras.stripMeta(extras?.read.orEmpty().ifBlank { point.structure })
            val clueContent = LearnPointExtras.stripMeta(extras?.clue.orEmpty().ifBlank { point.meaning })

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Read",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    FuriganaLearnText(
                        text = readContent.ifBlank { point.title },
                        showFurigana = showFurigana,
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }

            if (clueContent.isNotBlank()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Clue",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        FuriganaLearnText(
                            text = clueContent,
                            showFurigana = showFurigana,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
        }

        LearnContentType.Culture -> {
            val situationText = LearnPointExtras.stripMeta(extras?.situation.orEmpty().ifBlank { point.structure })
            val dos = extras?.dos.orEmpty().map { LearnPointExtras.stripMeta(it) }.filter { it.isNotBlank() }
            val donts = extras?.donts.orEmpty().map { LearnPointExtras.stripMeta(it) }.filter { it.isNotBlank() }
            val noteText = LearnPointExtras.stripMeta(extras?.note.orEmpty().ifBlank { point.meaning })
            val strings = resolveString { grammar }

            if (situationText.isNotBlank()) {
                LabeledSection("Situation", situationText, showFurigana)
            }

            if (dos.isNotEmpty() || donts.isNotEmpty()) {
                Text(
                    text = "Do's & Don'ts",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                if (dos.isNotEmpty()) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.extraColorScheme.success.copy(alpha = 0.1f)
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.extraColorScheme.success.copy(alpha = 0.35f))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "DO",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.extraColorScheme.success
                            )
                            dos.forEach { item ->
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.extraColorScheme.success,
                                        modifier = Modifier.size(18.dp).padding(top = 2.dp)
                                    )
                                    FuriganaLearnText(
                                        text = item,
                                        showFurigana = showFurigana,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                        }
                    }
                }
                if (donts.isNotEmpty()) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.08f)
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "DON'T",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.error
                            )
                            donts.forEach { item ->
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DoNotDisturbOn,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp).padding(top = 2.dp)
                                    )
                                    FuriganaLearnText(
                                        text = item,
                                        showFurigana = showFurigana,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (noteText.isNotBlank()) {
                LabeledSection("Note", noteText, showFurigana)
            }

            if (point.examples.isNotEmpty()) {
                Text(
                    text = strings.practiceExamplesLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                point.examples.forEach { ExampleCard(it, showFurigana) }
            }
        }

        LearnContentType.Grammar -> {
            val strings = resolveString { grammar }
            LabeledSection(strings.practiceStructureLabel, LearnPointExtras.stripMeta(point.structure), showFurigana)
            LabeledSection(strings.practiceMeaningLabel, LearnPointExtras.stripMeta(point.meaning), showFurigana)
            val cleanNuance = LearnPointExtras.plainTextPreview(point.nuance)
            if (cleanNuance.isNotBlank()) {
                LabeledSection(strings.practiceNuanceLabel, cleanNuance, showFurigana)
            }

            if (point.examples.isNotEmpty()) {
                Text(
                    text = strings.practiceExamplesLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                point.examples.forEach { ExampleCard(it, showFurigana) }
            }
        }
    }

    if (referenceText.isNotBlank()) {
        LearnReferenceCard(
            referenceText = referenceText,
            showFurigana = showFurigana,
            translationEntry = state.referenceTranslation,
            isTranslating = state.isTranslatingReference,
            translatePhase = state.referenceTranslatePhase,
            translateProgress = state.referenceTranslateProgress,
            errorMessage = state.referenceTranslationError,
            vocabDecks = state.vocabDecks,
            vocabSaveMessage = state.vocabSaveMessage,
            onTranslateClick = { onTranslateReference(referenceText) },
            onAddWordToVocabDeck = onAddWordToVocabDeck,
            onClearVocabSaveMessage = onClearVocabSaveMessage
        )
    }

}

@Composable
private fun LabeledSection(
    label: String,
    value: String,
    showFurigana: Boolean = true
) {
    if (value.isBlank()) return
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
        )
        FuriganaLearnText(
            text = value,
            showFurigana = showFurigana,
            style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 25.sp)
        )
    }
}

@Composable
private fun ExampleCard(
    example: GrammarExample,
    showFurigana: Boolean = true
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FuriganaLearnText(
                text = example.japanese,
                showFurigana = showFurigana,
                style = MaterialTheme.typography.titleMedium.copy(lineHeight = 26.sp)
            )
            if (showFurigana && example.reading.isNotBlank()) {
                Text(
                    text = example.reading,
                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                    color = MaterialTheme.colorScheme.outline
                )
            }
            if (example.translation.isNotBlank()) {
                FuriganaLearnText(
                    text = example.translation,
                    showFurigana = showFurigana,
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp)
                )
            }
        }
    }
}

// endregion

// region Quiz & Test MCQ

@Composable
private fun ColumnScope.QuizBody(
    state: ScreenState.Review,
    quiz: GrammarQuiz,
    selectedIndex: Int?,
    onTranslateReference: (String) -> Unit,
    onAddWordToVocabDeck: (ReferenceWordItem, Long?, String?) -> Unit,
    onClearVocabSaveMessage: () -> Unit,
    onOptionSelected: (Int) -> Unit
) {
    McqOptionsSection(
        headerTag = state.point.title,
        questionText = LearnPointExtras.stripMeta(quiz.question),
        options = quiz.options,
        correctIndex = quiz.correctIndex,
        selectedIndex = selectedIndex,
        explanation = quiz.explanation,
        state = state,
        showRawExplanation = false,
        onTranslateReference = onTranslateReference,
        onAddWordToVocabDeck = onAddWordToVocabDeck,
        onClearVocabSaveMessage = onClearVocabSaveMessage,
        onOptionSelected = onOptionSelected
    )
}

@Composable
private fun ColumnScope.TestMcqBody(
    question: GrammarTestQuestion,
    state: ScreenState.Review,
    selectedIndex: Int?,
    onTranslateReference: (String) -> Unit,
    onAddWordToVocabDeck: (ReferenceWordItem, Long?, String?) -> Unit,
    onClearVocabSaveMessage: () -> Unit,
    onOptionSelected: (Int) -> Unit
) {
    val tag = buildString {
        append(question.focusArea.ifBlank { "AI Test" })
        if (selectedIndex != null && state.point.title.isNotBlank()) {
            append(" · ")
            append(state.point.title)
        }
    }
    McqOptionsSection(
        headerTag = tag,
        questionText = LearnPointExtras.stripMeta(question.question),
        options = question.options,
        correctIndex = question.correctIndex,
        selectedIndex = selectedIndex,
        explanation = question.explanation,
        state = state,
        showRawExplanation = true,
        onTranslateReference = onTranslateReference,
        onAddWordToVocabDeck = onAddWordToVocabDeck,
        onClearVocabSaveMessage = onClearVocabSaveMessage,
        onOptionSelected = onOptionSelected
    )
}

@Composable
private fun ColumnScope.McqOptionsSection(
    headerTag: String,
    questionText: String,
    options: List<String>,
    correctIndex: Int,
    selectedIndex: Int?,
    explanation: String,
    state: ScreenState.Review,
    showRawExplanation: Boolean,
    onTranslateReference: (String) -> Unit,
    onAddWordToVocabDeck: (ReferenceWordItem, Long?, String?) -> Unit,
    onClearVocabSaveMessage: () -> Unit,
    onOptionSelected: (Int) -> Unit
) {
    val success = MaterialTheme.extraColorScheme.success
    val error = MaterialTheme.colorScheme.error
    val showFurigana = state.furiganaEnabled
    val cleanHeaderTag = LearnPointExtras.stripMeta(headerTag)

    if (cleanHeaderTag.isNotBlank()) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(8.dp)
        ) {
            FuriganaLearnText(
                text = cleanHeaderTag,
                showFurigana = showFurigana,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            )
        }
    }

    // Polished Question Card
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("learn_question_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    ) {
        FuriganaLearnText(
            text = questionText,
            showFurigana = showFurigana,
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = 20.sp,
                lineHeight = 29.sp
            ),
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 18.dp)
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        options.forEachIndexed { index, option ->
            val answered = selectedIndex != null
            val isCorrectOption = index == correctIndex
            val isWrongSelection = answered && index == selectedIndex && !isCorrectOption
            val highlighted = answered && (isCorrectOption || isWrongSelection)
            val borderColor: Color = when {
                answered && isCorrectOption -> success
                isWrongSelection -> error
                else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)
            }
            val containerColor: Color = when {
                answered && isCorrectOption -> success.copy(alpha = 0.12f)
                isWrongSelection -> error.copy(alpha = 0.10f)
                else -> MaterialTheme.colorScheme.surface
            }
            val badgeBgColor: Color = when {
                answered && isCorrectOption -> success
                isWrongSelection -> error
                else -> MaterialTheme.colorScheme.surfaceVariant
            }
            val badgeFgColor: Color = when {
                highlighted -> Color.White
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            val optionLetter = ('A' + index).toString()

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clickable(enabled = !answered) { onOptionSelected(index) }
                    .testTag("learn_option_$index"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(
                    width = if (highlighted) 2.dp else 1.dp,
                    color = borderColor
                ),
                colors = CardDefaults.cardColors(containerColor = containerColor)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = badgeBgColor,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            when {
                                answered && isCorrectOption -> Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Correct option",
                                    tint = badgeFgColor,
                                    modifier = Modifier.size(18.dp)
                                )

                                isWrongSelection -> Icon(
                                    imageVector = Icons.Rounded.Cancel,
                                    contentDescription = "Wrong option",
                                    tint = badgeFgColor,
                                    modifier = Modifier.size(18.dp)
                                )

                                else -> Text(
                                    text = optionLetter,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = badgeFgColor
                                )
                            }
                        }
                    }

                    FuriganaLearnText(
                        text = LearnPointExtras.stripMeta(option),
                        showFurigana = showFurigana,
                        style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 23.sp),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    if (selectedIndex != null) {
        val isCorrect = selectedIndex == correctIndex
        ResultLabel(isCorrect)
        StructuredExplanationSection(
            state = state,
            rawExplanation = explanation,
            showRawExplanation = showRawExplanation,
            onTranslateReference = onTranslateReference,
            onAddWordToVocabDeck = onAddWordToVocabDeck,
            onClearVocabSaveMessage = onClearVocabSaveMessage
        )
    }
}

@Composable
private fun StructuredExplanationSection(
    state: ScreenState.Review,
    rawExplanation: String,
    showRawExplanation: Boolean,
    onTranslateReference: (String) -> Unit,
    onAddWordToVocabDeck: (ReferenceWordItem, Long?, String?) -> Unit,
    onClearVocabSaveMessage: () -> Unit
) {
    val point = state.point
    val contentType = state.contentType
    val showFurigana = state.furiganaEnabled
    val extras = remember(point.nuance) { LearnPointExtras.decode(point.nuance) }
    val effectiveType = extras?.parsedType ?: contentType
    val cleanExplanation = remember(rawExplanation) { LearnPointExtras.stripMeta(rawExplanation) }
    val referenceText = LearnPointExtras.stripMeta(extras?.reference.orEmpty()).trim()
    val strings = resolveString { grammar }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("learn_explanation_card"),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (showRawExplanation && cleanExplanation.isNotBlank()) {
                FuriganaLearnText(
                    text = cleanExplanation,
                    showFurigana = showFurigana,
                    style = MaterialTheme.typography.bodyMedium
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
            }

            when (effectiveType) {
                LearnContentType.General -> {
                    val readContent = LearnPointExtras.stripMeta(extras?.read.orEmpty().ifBlank { point.structure }).trim()
                    val clueContent = LearnPointExtras.stripMeta(extras?.clue.orEmpty().ifBlank { point.meaning }).trim()
                    val cleanTitle = LearnPointExtras.stripMeta(point.title).trim()
                    if (cleanTitle.isNotBlank()) {
                        FuriganaLearnText(
                            text = cleanTitle,
                            showFurigana = showFurigana,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (readContent.isNotBlank()) {
                        LabeledSection("Read", readContent, showFurigana)
                    }
                    if (clueContent.isNotBlank()) {
                        LabeledSection("Clue", clueContent, showFurigana)
                    }
                    if (readContent.isBlank() && clueContent.isBlank() && cleanExplanation.isNotBlank()) {
                        FuriganaLearnText(
                            text = cleanExplanation,
                            showFurigana = showFurigana,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }

                LearnContentType.Culture -> {
                    val situationText = LearnPointExtras.stripMeta(extras?.situation.orEmpty().ifBlank { point.structure }).trim()
                    val dos = extras?.dos.orEmpty().map { LearnPointExtras.stripMeta(it).trim() }.filter { it.isNotBlank() }
                    val donts = extras?.donts.orEmpty().map { LearnPointExtras.stripMeta(it).trim() }.filter { it.isNotBlank() }
                    val noteText = LearnPointExtras.stripMeta(extras?.note.orEmpty().ifBlank { point.meaning }).trim()
                    val cleanTitle = LearnPointExtras.stripMeta(point.title).trim()

                    if (cleanTitle.isNotBlank()) {
                        FuriganaLearnText(
                            text = cleanTitle,
                            showFurigana = showFurigana,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (situationText.isNotBlank()) {
                        LabeledSection("Situation", situationText, showFurigana)
                    }
                    if (dos.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "DO",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.extraColorScheme.success
                            )
                            dos.forEach { item ->
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.extraColorScheme.success,
                                        modifier = Modifier.size(16.dp).padding(top = 2.dp)
                                    )
                                    FuriganaLearnText(
                                        text = item,
                                        showFurigana = showFurigana,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                        }
                    }
                    if (donts.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "DON'T",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.error
                            )
                            donts.forEach { item ->
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DoNotDisturbOn,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp).padding(top = 2.dp)
                                    )
                                    FuriganaLearnText(
                                        text = item,
                                        showFurigana = showFurigana,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                        }
                    }
                    if (noteText.isNotBlank()) {
                        LabeledSection("Note", noteText, showFurigana)
                    }
                    if (cleanExplanation.isNotBlank() &&
                        situationText.isBlank() &&
                        dos.isEmpty() &&
                        donts.isEmpty() &&
                        noteText.isBlank()
                    ) {
                        FuriganaLearnText(
                            text = cleanExplanation,
                            showFurigana = showFurigana,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }

                LearnContentType.Grammar -> {
                    val structureText = LearnPointExtras.stripMeta(point.structure).trim()
                    val meaningText = LearnPointExtras.stripMeta(point.meaning).trim()
                    if (structureText.isNotBlank()) {
                        LabeledSection(strings.practiceStructureLabel, structureText, showFurigana)
                    }
                    if (meaningText.isNotBlank()) {
                        LabeledSection(strings.practiceMeaningLabel, meaningText, showFurigana)
                    }
                    val cleanNuance = LearnPointExtras.plainTextPreview(point.nuance).trim()
                    if (cleanNuance.isNotBlank()) {
                        LabeledSection(strings.practiceNuanceLabel, cleanNuance, showFurigana)
                    }
                }
            }
        }
    }

    if (referenceText.isNotBlank()) {
        LearnReferenceCard(
            referenceText = referenceText,
            showFurigana = showFurigana,
            translationEntry = state.referenceTranslation,
            isTranslating = state.isTranslatingReference,
            translatePhase = state.referenceTranslatePhase,
            translateProgress = state.referenceTranslateProgress,
            errorMessage = state.referenceTranslationError,
            vocabDecks = state.vocabDecks,
            vocabSaveMessage = state.vocabSaveMessage,
            onTranslateClick = { onTranslateReference(referenceText) },
            onAddWordToVocabDeck = onAddWordToVocabDeck,
            onClearVocabSaveMessage = onClearVocabSaveMessage
        )
    }
}

@Composable
private fun ResultLabel(isCorrect: Boolean) {
    val strings = resolveString { grammar }
    val accent = if (isCorrect) MaterialTheme.extraColorScheme.success
    else MaterialTheme.colorScheme.error
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (isCorrect) Icons.Rounded.CheckCircle else Icons.Rounded.Cancel,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = if (isCorrect) strings.practiceCorrectAnswerLabel
                else strings.practiceIncorrectAnswerLabel,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = accent
            )
        }
    }
}

// endregion

// region Summary

@Composable
private fun SummaryContent(
    state: ScreenState.Summary,
    onFinishClick: () -> Unit
) {
    PracticeSummaryContainer(
        practiceDuration = state.practiceDuration,
        summaryItemsCount = state.reviewsCount,
        onFinishClick = onFinishClick
    ) {
        if (state.correctCount != null && state.totalCount != null && state.totalCount > 0) {
            val pct = ((state.correctCount.toDouble() / state.totalCount) * 100).toInt()
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Score",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "${state.correctCount} / ${state.totalCount} ($pct%)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
        if (state.items.isEmpty()) {
            PracticeSummaryEmptyList()
        } else {
            state.items.forEachIndexed { index, item ->
                AppListItem(
                    leadingContent = { Text((index + 1).toString()) },
                    headlineContent = {
                        FuriganaLearnText(
                            text = item.title,
                            showFurigana = state.furiganaEnabled
                        )
                    },
                    supportingContent = {
                        Text(
                            resolveString { commonPractice.formattedSrsInterval(item.nextInterval) }
                        )
                    }
                )
            }
        }
    }
}

// endregion
