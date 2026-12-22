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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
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
import androidx.compose.material.icons.rounded.Translate
import ua.syt0r.kanji.core.grammar.GrammarTestQuestion
import ua.syt0r.kanji.core.japanese.containsJapaneseText
import ua.syt0r.kanji.core.learn.LearnContentType
import ua.syt0r.kanji.core.learn.LearnPointExtras
import ua.syt0r.kanji.core.user_data.database.GrammarExample
import ua.syt0r.kanji.core.user_data.database.GrammarPointData
import ua.syt0r.kanji.core.user_data.database.GrammarQuiz
import ua.syt0r.kanji.presentation.common.AppListItem
import ua.syt0r.kanji.presentation.common.resources.string.resolveString
import ua.syt0r.kanji.presentation.common.theme.extraColorScheme
import ua.syt0r.kanji.presentation.common.ui.FuriganaLearnText
import ua.syt0r.kanji.presentation.common.ui.stripFuriganaAnnotations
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
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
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
                    point = state.point,
                    contentType = state.contentType,
                    showFurigana = state.furiganaEnabled,
                    translatedReference = state.translatedReference,
                    isTranslatingReference = state.isTranslatingReference,
                    referenceTranslationError = state.referenceTranslationError,
                    onTranslateReference = onTranslateReference
                )

                ReviewStep.QuizQuestion -> state.activeQuiz?.let { quiz ->
                    QuizBody(
                        point = state.point,
                        contentType = state.contentType,
                        quiz = quiz,
                        selectedIndex = null,
                        showFurigana = state.furiganaEnabled,
                        translatedReference = state.translatedReference,
                        isTranslatingReference = state.isTranslatingReference,
                        referenceTranslationError = state.referenceTranslationError,
                        onTranslateReference = onTranslateReference,
                        onOptionSelected = onQuizOptionSelected
                    )
                }

                is ReviewStep.QuizResult -> state.activeQuiz?.let { quiz ->
                    QuizBody(
                        point = state.point,
                        contentType = state.contentType,
                        quiz = quiz,
                        selectedIndex = step.selectedIndex,
                        showFurigana = state.furiganaEnabled,
                        translatedReference = state.translatedReference,
                        isTranslatingReference = state.isTranslatingReference,
                        referenceTranslationError = state.referenceTranslationError,
                        onTranslateReference = onTranslateReference,
                        onOptionSelected = {}
                    )
                }

                ReviewStep.TestQuestion -> state.activeTestQuestion?.let { testQ ->
                    TestMcqBody(
                        question = testQ,
                        point = state.point,
                        contentType = state.contentType,
                        selectedIndex = null,
                        showFurigana = state.furiganaEnabled,
                        translatedReference = state.translatedReference,
                        isTranslatingReference = state.isTranslatingReference,
                        referenceTranslationError = state.referenceTranslationError,
                        onTranslateReference = onTranslateReference,
                        onOptionSelected = onTestOptionSelected
                    )
                }

                is ReviewStep.TestResult -> state.activeTestQuestion?.let { testQ ->
                    TestMcqBody(
                        question = testQ,
                        point = state.point,
                        contentType = state.contentType,
                        selectedIndex = step.selectedIndex,
                        showFurigana = state.furiganaEnabled,
                        translatedReference = state.translatedReference,
                        isTranslatingReference = state.isTranslatingReference,
                        referenceTranslationError = state.referenceTranslationError,
                        onTranslateReference = onTranslateReference,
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
    point: GrammarPointData,
    contentType: LearnContentType,
    showFurigana: Boolean,
    translatedReference: String?,
    isTranslatingReference: Boolean,
    referenceTranslationError: String?,
    onTranslateReference: (String) -> Unit
) {
    val extras = remember(point.nuance) { LearnPointExtras.decode(point.nuance) }
    val effectiveType = extras?.parsedType ?: contentType
    val referenceText = extras?.reference.orEmpty().trim()

    FuriganaLearnText(
        text = point.title,
        showFurigana = showFurigana,
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold
    )

    HorizontalDivider()

    when (effectiveType) {
        LearnContentType.General -> {
            val readContent = extras?.read.orEmpty().ifBlank { point.structure }
            val clueContent = extras?.clue.orEmpty().ifBlank { point.meaning }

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
            val situationText = extras?.situation.orEmpty().ifBlank { point.structure }
            val dos = extras?.dos.orEmpty().filter { it.isNotBlank() }
            val donts = extras?.donts.orEmpty().filter { it.isNotBlank() }
            val noteText = extras?.note.orEmpty().ifBlank { point.meaning }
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
            LabeledSection(strings.practiceStructureLabel, point.structure, showFurigana)
            LabeledSection(strings.practiceMeaningLabel, point.meaning, showFurigana)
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
        ReferenceCard(
            referenceText = referenceText,
            showFurigana = showFurigana,
            translatedText = translatedReference,
            isTranslating = isTranslatingReference,
            errorMessage = referenceTranslationError,
            onTranslateClick = { onTranslateReference(referenceText) }
        )
    }

}

@Composable
private fun ReferenceCard(
    referenceText: String,
    showFurigana: Boolean,
    translatedText: String?,
    isTranslating: Boolean,
    errorMessage: String?,
    onTranslateClick: () -> Unit
) {
    val isJapanese = remember(referenceText) {
        referenceText.stripFuriganaAnnotations().containsJapaneseText()
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("learn_reference_card"),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Reference",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                if (isJapanese) {
                    TextButton(
                        onClick = onTranslateClick,
                        enabled = !isTranslating,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("learn_reference_translate_button")
                    ) {
                        if (isTranslating) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Translate,
                                contentDescription = "AI Translate",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Text(
                            text = if (isTranslating) "Translating..." else "AI Translate",
                            modifier = Modifier.padding(start = 6.dp)
                        )
                    }
                }
            }
            FuriganaLearnText(
                text = referenceText,
                showFurigana = showFurigana,
                style = MaterialTheme.typography.bodyMedium
            )
            if (!translatedText.isNullOrBlank()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                Text(
                    text = "Translation",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = translatedText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun LabeledSection(
    label: String,
    value: String,
    showFurigana: Boolean = true
) {
    if (value.isBlank()) return
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary
        )
        FuriganaLearnText(
            text = value,
            showFurigana = showFurigana,
            style = MaterialTheme.typography.bodyLarge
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
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            FuriganaLearnText(
                text = example.japanese,
                showFurigana = showFurigana,
                style = MaterialTheme.typography.titleMedium
            )
            if (showFurigana && example.reading.isNotBlank()) {
                Text(
                    text = example.reading,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
            if (example.translation.isNotBlank()) {
                FuriganaLearnText(
                    text = example.translation,
                    showFurigana = showFurigana,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

// endregion

// region Quiz & Test MCQ

@Composable
private fun ColumnScope.QuizBody(
    point: GrammarPointData,
    contentType: LearnContentType,
    quiz: GrammarQuiz,
    selectedIndex: Int?,
    showFurigana: Boolean,
    translatedReference: String?,
    isTranslatingReference: Boolean,
    referenceTranslationError: String?,
    onTranslateReference: (String) -> Unit,
    onOptionSelected: (Int) -> Unit
) {
    McqOptionsSection(
        headerTag = point.title,
        questionText = LearnPointExtras.stripMeta(quiz.question),
        options = quiz.options,
        correctIndex = quiz.correctIndex,
        selectedIndex = selectedIndex,
        explanation = quiz.explanation,
        point = point,
        contentType = contentType,
        showRawExplanation = false,
        showFurigana = showFurigana,
        translatedReference = translatedReference,
        isTranslatingReference = isTranslatingReference,
        referenceTranslationError = referenceTranslationError,
        onTranslateReference = onTranslateReference,
        onOptionSelected = onOptionSelected
    )
}

@Composable
private fun ColumnScope.TestMcqBody(
    question: GrammarTestQuestion,
    point: GrammarPointData,
    contentType: LearnContentType,
    selectedIndex: Int?,
    showFurigana: Boolean,
    translatedReference: String?,
    isTranslatingReference: Boolean,
    referenceTranslationError: String?,
    onTranslateReference: (String) -> Unit,
    onOptionSelected: (Int) -> Unit
) {
    val tag = buildString {
        append(question.focusArea.ifBlank { "AI Test" })
        if (selectedIndex != null && point.title.isNotBlank()) {
            append(" · ")
            append(point.title)
        }
    }
    McqOptionsSection(
        headerTag = tag,
        questionText = LearnPointExtras.stripMeta(question.question),
        options = question.options,
        correctIndex = question.correctIndex,
        selectedIndex = selectedIndex,
        explanation = question.explanation,
        point = point,
        contentType = contentType,
        showRawExplanation = true,
        showFurigana = showFurigana,
        translatedReference = translatedReference,
        isTranslatingReference = isTranslatingReference,
        referenceTranslationError = referenceTranslationError,
        onTranslateReference = onTranslateReference,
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
    point: GrammarPointData,
    contentType: LearnContentType,
    showRawExplanation: Boolean,
    showFurigana: Boolean,
    translatedReference: String?,
    isTranslatingReference: Boolean,
    referenceTranslationError: String?,
    onTranslateReference: (String) -> Unit,
    onOptionSelected: (Int) -> Unit
) {
    val success = MaterialTheme.extraColorScheme.success
    val error = MaterialTheme.colorScheme.error

    if (headerTag.isNotBlank()) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = MaterialTheme.shapes.small
        ) {
            FuriganaLearnText(
                text = headerTag,
                showFurigana = showFurigana,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }

    FuriganaLearnText(
        text = questionText,
        showFurigana = showFurigana,
        style = MaterialTheme.typography.headlineSmall
    )

    options.forEachIndexed { index, option ->
        val answered = selectedIndex != null
        val isCorrectOption = index == correctIndex
        val isWrongSelection = answered && index == selectedIndex && !isCorrectOption
        val highlighted = answered && (isCorrectOption || isWrongSelection)
        val borderColor: Color = when {
            answered && isCorrectOption -> success
            isWrongSelection -> error
            else -> MaterialTheme.colorScheme.outlineVariant
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = !answered) { onOptionSelected(index) },
            border = BorderStroke(
                width = if (highlighted) 2.dp else 1.dp,
                color = borderColor
            ),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            FuriganaLearnText(
                text = LearnPointExtras.stripMeta(option),
                showFurigana = showFurigana,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(16.dp)
            )
        }
    }

    if (selectedIndex != null) {
        val isCorrect = selectedIndex == correctIndex
        ResultLabel(isCorrect)
        StructuredExplanationSection(
            point = point,
            contentType = contentType,
            rawExplanation = explanation,
            showRawExplanation = showRawExplanation,
            showFurigana = showFurigana,
            translatedReference = translatedReference,
            isTranslatingReference = isTranslatingReference,
            referenceTranslationError = referenceTranslationError,
            onTranslateReference = onTranslateReference
        )
    }
}

@Composable
private fun StructuredExplanationSection(
    point: GrammarPointData,
    contentType: LearnContentType,
    rawExplanation: String,
    showRawExplanation: Boolean,
    showFurigana: Boolean,
    translatedReference: String?,
    isTranslatingReference: Boolean,
    referenceTranslationError: String?,
    onTranslateReference: (String) -> Unit
) {
    val extras = remember(point.nuance) { LearnPointExtras.decode(point.nuance) }
    val effectiveType = extras?.parsedType ?: contentType
    val cleanExplanation = remember(rawExplanation) { LearnPointExtras.stripMeta(rawExplanation) }
    val referenceText = extras?.reference.orEmpty().trim()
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
                    val readContent = extras?.read.orEmpty().ifBlank { point.structure }.trim()
                    val clueContent = extras?.clue.orEmpty().ifBlank { point.meaning }.trim()
                    if (point.title.isNotBlank()) {
                        FuriganaLearnText(
                            text = point.title,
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
                    val situationText = extras?.situation.orEmpty().ifBlank { point.structure }.trim()
                    val dos = extras?.dos.orEmpty().filter { it.isNotBlank() }
                    val donts = extras?.donts.orEmpty().filter { it.isNotBlank() }
                    val noteText = extras?.note.orEmpty().ifBlank { point.meaning }.trim()

                    if (point.title.isNotBlank()) {
                        FuriganaLearnText(
                            text = point.title,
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
                    if (point.structure.isNotBlank()) {
                        LabeledSection(strings.practiceStructureLabel, point.structure, showFurigana)
                    }
                    if (point.meaning.isNotBlank()) {
                        LabeledSection(strings.practiceMeaningLabel, point.meaning, showFurigana)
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
        ReferenceCard(
            referenceText = referenceText,
            showFurigana = showFurigana,
            translatedText = translatedReference,
            isTranslating = isTranslatingReference,
            errorMessage = referenceTranslationError,
            onTranslateClick = { onTranslateReference(referenceText) }
        )
    }
}

@Composable
private fun ResultLabel(isCorrect: Boolean) {
    val strings = resolveString { grammar }
    Text(
        text = if (isCorrect) strings.practiceCorrectAnswerLabel
        else strings.practiceIncorrectAnswerLabel,
        style = MaterialTheme.typography.titleMedium,
        color = if (isCorrect) MaterialTheme.extraColorScheme.success
        else MaterialTheme.colorScheme.error
    )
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
