package ua.syt0r.kanji.presentation.screen.main.screen.home.screen.memorize

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import ua.syt0r.kanji.core.multiplayer.LiveCategory
import ua.syt0r.kanji.core.multiplayer.LiveSubMode
import ua.syt0r.kanji.presentation.common.AppDropdownMenu
import ua.syt0r.kanji.presentation.common.AppDropdownMenuItem
import ua.syt0r.kanji.presentation.common.MultiplatformBackHandler
import ua.syt0r.kanji.presentation.common.MultiplatformDialog
import ua.syt0r.kanji.presentation.common.ScreenLetterPracticeType
import ua.syt0r.kanji.presentation.common.ScreenVocabPracticeType
import ua.syt0r.kanji.presentation.common.rememberExtraListSpacerState
import ua.syt0r.kanji.presentation.common.resources.string.resolveString
import ua.syt0r.kanji.presentation.common.theme.snapToBiggerContainerCrossfadeTransitionSpec
import ua.syt0r.kanji.presentation.common.ui.FancyLoading
import ua.syt0r.kanji.presentation.getMultiplatformViewModel
import ua.syt0r.kanji.presentation.screen.main.MainDestination
import ua.syt0r.kanji.presentation.screen.main.MainNavigationState
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.DeckDashboardLoadedStateContainer
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeConfigurationCharactersPreview
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeConfigurationContainer
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeConfigurationEnumSelector
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeConfigurationItemsSelector
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeConfigurationOption
import ua.syt0r.kanji.presentation.screen.main.screen.practice_letter.data.LetterPromptMode
import ua.syt0r.kanji.presentation.screen.main.screen.practice_letter.data.WritingPracticeHintMode
import ua.syt0r.kanji.presentation.screen.main.screen.practice_letter.data.WritingPracticeInputMode
import ua.syt0r.kanji.presentation.screen.main.screen.practice_letter.data.resolveDifferentLetterPrompt
import ua.syt0r.kanji.presentation.screen.main.screen.practice_letter.ui.LetterPromptModeSelector
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.VocabQuestionMode
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.resolveDifferentVocabPrompt
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.ui.VocabQuestionModeSelector
import kotlin.math.max

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun LiveTestSetupScreen(
    mainNavigationState: MainNavigationState,
    onExitTestSetup: () -> Unit = {},
    viewModel: LiveTestSetupViewModel = getMultiplatformViewModel()
) {
    val uiState by viewModel.state.collectAsState()
    val strings = resolveString { liveTest }
    val commonPractice = resolveString { commonPractice }

    val handleBack = {
        when (uiState.stage) {
            LiveTestSetupStage.Configuration -> viewModel.backToDeckSelection()
            LiveTestSetupStage.DeckSelection -> onExitTestSetup()
        }
    }

    MultiplatformBackHandler(onBack = handleBack)

    Column(modifier = Modifier.fillMaxSize()) {
        // Native top toolbar matching MemorizeSubScreen (Stage 1) and PracticeToolbar (Stage 2)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = handleBack,
                modifier = Modifier.testTag("memorize_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = strings.setupTitle
                )
            }
            Text(
                text = when (uiState.stage) {
                    LiveTestSetupStage.DeckSelection -> strings.setupTitle
                    LiveTestSetupStage.Configuration -> commonPractice.configurationTitle
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        }

        AnimatedContent(
            targetState = uiState.stage,
            transitionSpec = snapToBiggerContainerCrossfadeTransitionSpec(),
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) { stage ->
            when (stage) {
                LiveTestSetupStage.DeckSelection -> {
                    TestDeckSelectionStage(
                        uiState = uiState,
                        onSelectCategory = viewModel::selectCategory,
                        onToggleDeck = viewModel::toggleDeck,
                        onSelectAllDecks = viewModel::selectAllDecks,
                        onClearAllDecks = viewModel::clearAllDecks,
                        onSelectSubMode = viewModel::selectSubMode,
                        onProceedToConfig = viewModel::enterConfiguration
                    )
                }

                LiveTestSetupStage.Configuration -> {
                    TestPracticeConfigurationStage(
                        uiState = uiState,
                        onStartClick = viewModel::openMultiplayerDialog
                    )
                }
            }
        }
    }

    if (uiState.showMultiplayerDialog) {
        MultiplayerSettingsDialog(
            uiState = uiState,
            onDismissRequest = viewModel::dismissMultiplayerDialog,
            onRoomNameChange = viewModel::updateRoomName,
            onHostNicknameChange = viewModel::updateHostNickname,
            onTimerChange = viewModel::selectTimerSeconds,
            onConfirmCreate = {
                viewModel.createRoom { roomId, code, participantId ->
                    mainNavigationState.navigate(
                        MainDestination.LiveRoom(
                            roomId = roomId,
                            code = code,
                            participantId = participantId,
                            isHost = true
                        )
                    )
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TestDeckSelectionStage(
    uiState: LiveTestSetupUiState,
    onSelectCategory: (LiveCategory) -> Unit,
    onToggleDeck: (Long) -> Unit,
    onSelectAllDecks: () -> Unit,
    onClearAllDecks: () -> Unit,
    onSelectSubMode: (LiveSubMode) -> Unit,
    onProceedToConfig: () -> Unit
) {
    val strings = resolveString { liveTest }
    val extraListSpacerState = rememberExtraListSpacerState()

    Column(modifier = Modifier.fillMaxSize()) {
        // Dynamic Category Switcher (General, Grammar, Culture, Letters, Vocab) — hides empty categories
        val availableCategories = uiState.availableCategories
        if (availableCategories.isNotEmpty()) {
            androidx.compose.foundation.lazy.LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(items = availableCategories, key = { it.apiValue }) { cat ->
                    FilterChip(
                        selected = uiState.category == cat,
                        onClick = { onSelectCategory(cat) },
                        label = {
                            Text(
                                text = resolveLiveCategoryLabel(cat),
                                maxLines = 1
                            )
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("live_setup_category_${cat.apiValue}")
                    )
                }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (uiState.isLoadingDecks) {
                FancyLoading(Modifier.fillMaxSize().wrapContentSize())
            } else if (uiState.activeDecks.isEmpty()) {
                Text(
                    text = strings.noDecksAvailable,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .wrapContentSize()
                        .widthIn(max = 400.dp)
                        .padding(horizontal = 20.dp)
                )
            } else {
                DeckDashboardLoadedStateContainer(extraListSpacerState) {
                    item {
                        Column(
                            modifier = Modifier
                                .padding(horizontal = 20.dp)
                                .padding(top = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = strings.selectDecksLabel,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.align(Alignment.CenterHorizontally)
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = strings.selectedDecksCountTemplate(
                                        uiState.selectedDeckIds.size,
                                        uiState.selectedCountLabel
                                    ),
                                    fontWeight = FontWeight.Light,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = onSelectAllDecks,
                                    colors = ButtonDefaults.textButtonColors(
                                        contentColor = MaterialTheme.colorScheme.onSurface
                                    ),
                                    modifier = Modifier.testTag("live_setup_select_all_decks")
                                ) {
                                    Text(strings.selectAllButton)
                                    Spacer(Modifier.width(4.dp))
                                    Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                                TextButton(
                                    onClick = onClearAllDecks,
                                    colors = ButtonDefaults.textButtonColors(
                                        contentColor = MaterialTheme.colorScheme.onSurface
                                    ),
                                    modifier = Modifier.testTag("live_setup_clear_decks")
                                ) {
                                    Text(strings.clearAllButton)
                                    Spacer(Modifier.width(4.dp))
                                    Icon(Icons.Default.Clear, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }

                    items(
                        items = uiState.activeDecks,
                        key = { "${uiState.category.apiValue}_${it.id}" }
                    ) { deck ->
                        val isSelected = deck.id in uiState.selectedDeckIds
                        Row(
                            modifier = Modifier
                                .padding(horizontal = 20.dp)
                                .clip(MaterialTheme.shapes.large)
                                .clickable { onToggleDeck(deck.id) }
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .padding(start = 16.dp, end = 8.dp)
                                .testTag("live_setup_deck_${deck.id}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(vertical = 6.dp)) {
                                Text(
                                    text = deck.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${deck.itemCount} items",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            RadioButton(
                                selected = isSelected,
                                onClick = { onToggleDeck(deck.id) }
                            )
                        }
                    }
                }
            }

            // Native DeckDashboardBottomBar-matching footer with Practice Mode dropdown + Next FAB
            TestDashboardBottomBar(
                category = uiState.category,
                availableModes = uiState.availableSubModes,
                selectedSubMode = uiState.subMode,
                canProceed = uiState.canProceedToConfig,
                onSelectSubMode = onSelectSubMode,
                onNextClick = onProceedToConfig,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .onGloballyPositioned { extraListSpacerState.updateOverlay(it) }
            )
        }
    }
}

@Composable
private fun TestDashboardBottomBar(
    category: LiveCategory,
    availableModes: List<LiveSubMode>,
    selectedSubMode: LiveSubMode,
    canProceed: Boolean,
    onSelectSubMode: (LiveSubMode) -> Unit,
    onNextClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Layout(
        modifier = modifier.fillMaxWidth(),
        content = {
            Box(modifier = Modifier.padding(vertical = 4.dp)) {
                var dropdownExpanded by remember { mutableStateOf(false) }
                val modeLabel = resolveLiveSubModeLabel(category, selectedSubMode)
                Box {
                    Row(
                        modifier = Modifier
                            .clip(MaterialTheme.shapes.medium)
                            .clickable(onClick = { dropdownExpanded = true })
                            .padding(ButtonDefaults.TextButtonContentPadding)
                            .testTag("live_setup_practice_dropdown"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = resolveString {
                                commonDashboard.selectedPracticeTypeTemplate(modeLabel)
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Light
                        )
                        Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                    }

                    AppDropdownMenu(
                        expanded = dropdownExpanded,
                        onDismissRequest = { dropdownExpanded = false }
                    ) {
                        availableModes.forEach { mode ->
                            val itemLabel = resolveLiveSubModeLabel(category, mode)
                            AppDropdownMenuItem(
                                onClick = {
                                    onSelectSubMode(mode)
                                    dropdownExpanded = false
                                },
                                content = {
                                    Text(
                                        text = itemLabel,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            )
                        }
                    }
                }
            }

            FloatingActionButton(
                onClick = { if (canProceed) onNextClick() },
                containerColor = if (canProceed) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
                contentColor = if (canProceed) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                },
                elevation = if (canProceed) FloatingActionButtonDefaults.elevation() else FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
                modifier = Modifier.testTag("live_setup_next_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.NavigateNext,
                    contentDescription = resolveString { liveTest.nextStageButton }
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surface)
                    .clickable(false) {}
            ) {
                HorizontalDivider(
                    Modifier
                        .width(380.dp)
                        .align(Alignment.TopCenter)
                )
            }
        }
    ) { measurables, constraints ->
        val fabPadding = 20.dp.roundToPx()
        val indicatorPlaceable = measurables[0].measure(constraints.copy(minWidth = 0))
        val fabPlaceable = measurables[1].measure(constraints.copy(minWidth = 0))
        val backgroundPlaceable = measurables[2].measure(
            constraints.copy(maxHeight = indicatorPlaceable.height)
        )

        val availableWidth = constraints.maxWidth
        val minWidthIfSingleLine = availableWidth / 2 + indicatorPlaceable.width / 2 +
                fabPlaceable.width + fabPadding * 2
        val fitsSingleLine = availableWidth > minWidthIfSingleLine

        val height = if (fitsSingleLine) {
            max(indicatorPlaceable.height, fabPlaceable.height + fabPadding)
        } else {
            indicatorPlaceable.height + fabPadding + fabPlaceable.height
        }
        val indicatorY = height - indicatorPlaceable.height

        layout(width = availableWidth, height = height) {
            backgroundPlaceable.place(x = 0, y = indicatorY)
            fabPlaceable.place(x = constraints.maxWidth - fabPlaceable.width - fabPadding, y = 0)
            indicatorPlaceable.place(x = availableWidth / 2 - indicatorPlaceable.width / 2, y = indicatorY)
        }
    }
}

@Composable
private fun TestPracticeConfigurationStage(
    uiState: LiveTestSetupUiState,
    onStartClick: () -> Unit
) {
    val selectorState = uiState.selectorState
    if (uiState.isLoadingConfig || selectorState == null) {
        FancyLoading(Modifier.fillMaxSize().wrapContentSize())
        return
    }

    val practiceTypeTitle = resolveLiveSubModeLabel(uiState.category, uiState.subMode)
    val configurationHeader = when (uiState.category) {
        LiveCategory.Letters -> resolveString { letterPractice.configurationTitle(practiceTypeTitle) }
        LiveCategory.Vocab -> resolveString { vocabPractice.configurationTitle(practiceTypeTitle) }
        LiveCategory.General,
        LiveCategory.Grammar,
        LiveCategory.Culture -> "${resolveLiveCategoryLabel(uiState.category)} · $practiceTypeTitle"
    }

    PracticeConfigurationContainer(
        onClick = onStartClick,
        practiceTypeMessage = configurationHeader
    ) {
        PracticeConfigurationItemsSelector(state = selectorState)

        when (uiState.category) {
            LiveCategory.Letters -> {
                val letterStrings = resolveString { letterPractice }
                val vocabStrings = resolveString { vocabPractice }

                PracticeConfigurationCharactersPreview(
                    characters = uiState.previewItems,
                    selectedCharactersCount = selectorState.selectedCountIntState
                )

                when (uiState.subMode) {
                    LiveSubMode.Writing -> {
                        var questionMode by uiState.letterQuestionMode
                        var answerMode by uiState.letterAnswerMode
                        var selectedHintMode by uiState.hintMode
                        var selectedInputMode by uiState.inputMode
                        var kanaRomaji by uiState.useRomajiForKanaWords
                        var noTranslationLayout by uiState.noTranslationsLayout
                        var leftHandedMode by uiState.leftHandedMode
                        var altStrokeEvaluatorEnabled by uiState.altStrokeEvaluatorEnabled

                        LetterPromptModeSelector(
                            title = letterStrings.questionPromptTitle,
                            subtitle = letterStrings.questionPromptMessage,
                            selected = questionMode,
                            onSelected = {
                                questionMode = it
                                answerMode = resolveDifferentLetterPrompt(it, answerMode)
                            },
                            testTagPrefix = "live_letter_writing_question_mode"
                        )
                        LetterPromptModeSelector(
                            title = letterStrings.answerPromptTitle,
                            subtitle = letterStrings.writingAnswerPromptMessage,
                            selected = answerMode,
                            onSelected = {
                                answerMode = it
                                questionMode = resolveDifferentLetterPrompt(it, questionMode)
                            },
                            testTagPrefix = "live_letter_writing_answer_mode"
                        )
                        PracticeConfigurationEnumSelector(
                            title = letterStrings.hintStrokesTitle,
                            subtitle = letterStrings.hintStrokesMessage,
                            values = WritingPracticeHintMode.entries,
                            selected = selectedHintMode,
                            onSelected = { selectedHintMode = it }
                        )
                        PracticeConfigurationEnumSelector(
                            title = letterStrings.inputModeTitle,
                            subtitle = letterStrings.inputModeMessage,
                            values = WritingPracticeInputMode.entries,
                            selected = selectedInputMode,
                            onSelected = { selectedInputMode = it }
                        )
                        PracticeConfigurationOption(
                            title = letterStrings.kanaRomajiTitle,
                            subtitle = letterStrings.kanaRomajiMessage,
                            checked = kanaRomaji,
                            onChange = { kanaRomaji = it }
                        )
                        PracticeConfigurationOption(
                            title = letterStrings.noTranslationLayoutTitle,
                            subtitle = letterStrings.noTranslationLayoutMessage,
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

                    LiveSubMode.Reading -> {
                        var questionMode by uiState.letterQuestionMode
                        var answerMode by uiState.letterAnswerMode
                        var kanaRomaji by uiState.useRomajiForKanaWords

                        LetterPromptModeSelector(
                            title = letterStrings.questionPromptTitle,
                            subtitle = letterStrings.questionPromptMessage,
                            selected = questionMode,
                            onSelected = {
                                questionMode = it
                                answerMode = resolveDifferentLetterPrompt(it, answerMode)
                            },
                            testTagPrefix = "live_letter_reading_question_mode"
                        )
                        LetterPromptModeSelector(
                            title = letterStrings.answerPromptTitle,
                            subtitle = letterStrings.answerPromptMessage,
                            selected = answerMode,
                            onSelected = {
                                answerMode = it
                                questionMode = resolveDifferentLetterPrompt(it, questionMode)
                            },
                            testTagPrefix = "live_letter_reading_answer_mode"
                        )
                        PracticeConfigurationOption(
                            title = letterStrings.kanaRomajiTitle,
                            subtitle = letterStrings.kanaRomajiMessage,
                            checked = kanaRomaji,
                            onChange = { kanaRomaji = it }
                        )
                    }

                    LiveSubMode.Picker -> {
                        var questionMode by uiState.letterQuestionMode
                        var answerMode by uiState.letterAnswerMode
                        var showMeaning by uiState.showMeaning
                        var kanaRomaji by uiState.useRomajiForKanaWords

                        LetterPromptModeSelector(
                            title = letterStrings.questionPromptTitle,
                            subtitle = letterStrings.questionPromptMessage,
                            selected = questionMode,
                            onSelected = {
                                questionMode = it
                                answerMode = resolveDifferentLetterPrompt(it, answerMode)
                            },
                            testTagPrefix = "live_letter_picker_question_mode"
                        )
                        LetterPromptModeSelector(
                            title = letterStrings.answerPromptTitle,
                            subtitle = letterStrings.answerPromptMessage,
                            selected = answerMode,
                            onSelected = {
                                answerMode = it
                                questionMode = resolveDifferentLetterPrompt(it, questionMode)
                            },
                            testTagPrefix = "live_letter_picker_answer_mode"
                        )
                        if (questionMode != LetterPromptMode.Meaning && answerMode != LetterPromptMode.Meaning) {
                            PracticeConfigurationOption(
                                title = vocabStrings.readingMeaningConfigurationTitle,
                                subtitle = vocabStrings.readingMeaningConfigurationMessage,
                                checked = showMeaning,
                                onChange = { showMeaning = it }
                            )
                        }
                        PracticeConfigurationOption(
                            title = letterStrings.kanaRomajiTitle,
                            subtitle = letterStrings.kanaRomajiMessage,
                            checked = kanaRomaji,
                            onChange = { kanaRomaji = it }
                        )
                    }

                    LiveSubMode.Flashcard -> {
                        var questionMode by uiState.letterQuestionMode
                        var answerMode by uiState.letterAnswerMode
                        var kanaRomaji by uiState.useRomajiForKanaWords

                        LetterPromptModeSelector(
                            title = letterStrings.questionPromptTitle,
                            subtitle = letterStrings.questionPromptMessage,
                            selected = questionMode,
                            onSelected = {
                                questionMode = it
                                answerMode = resolveDifferentLetterPrompt(it, answerMode)
                            },
                            testTagPrefix = "live_letter_flashcard_question_mode"
                        )
                        LetterPromptModeSelector(
                            title = letterStrings.answerPromptTitle,
                            subtitle = letterStrings.answerPromptMessage,
                            selected = answerMode,
                            onSelected = {
                                answerMode = it
                                questionMode = resolveDifferentLetterPrompt(it, questionMode)
                            },
                            testTagPrefix = "live_letter_flashcard_answer_mode"
                        )
                        PracticeConfigurationOption(
                            title = letterStrings.kanaRomajiTitle,
                            subtitle = letterStrings.kanaRomajiMessage,
                            checked = kanaRomaji,
                            onChange = { kanaRomaji = it }
                        )
                    }
                }
            }

            LiveCategory.Vocab -> {
                val letterStrings = resolveString { letterPractice }
                val vocabStrings = resolveString { vocabPractice }

                when (uiState.subMode) {
                    LiveSubMode.Flashcard -> {
                        var questionMode by uiState.vocabQuestionMode
                        var answerMode by uiState.vocabAnswerMode
                        VocabWordsPreview(
                            words = uiState.previewItems,
                            selectedCount = selectorState.selectedCountIntState
                        )
                        VocabQuestionModeSelector(
                            title = vocabStrings.questionModeConfigurationTitle,
                            subtitle = vocabStrings.flashcardQuestionModeConfigurationMessage,
                            selected = questionMode,
                            onSelected = {
                                questionMode = it
                                answerMode = resolveDifferentVocabPrompt(it, answerMode)
                            },
                            testTagPrefix = "live_vocab_flashcard_question_mode"
                        )
                        VocabQuestionModeSelector(
                            title = vocabStrings.answerModeConfigurationTitle,
                            subtitle = vocabStrings.flashcardAnswerModeConfigurationMessage,
                            selected = answerMode,
                            onSelected = {
                                answerMode = it
                                questionMode = resolveDifferentVocabPrompt(it, questionMode)
                            },
                            testTagPrefix = "live_vocab_flashcard_answer_mode"
                        )
                    }

                    LiveSubMode.Reading,
                    LiveSubMode.Picker -> {
                        var questionMode by uiState.vocabQuestionMode
                        var answerMode by uiState.vocabAnswerMode
                        var showMeaning by uiState.showMeaning

                        VocabWordsPreview(
                            words = uiState.previewItems,
                            selectedCount = selectorState.selectedCountIntState
                        )
                        VocabQuestionModeSelector(
                            title = vocabStrings.questionModeConfigurationTitle,
                            subtitle = vocabStrings.readingPickerQuestionModeConfigurationMessage,
                            selected = questionMode,
                            onSelected = {
                                questionMode = it
                                answerMode = resolveDifferentVocabPrompt(it, answerMode)
                            },
                            testTagPrefix = "live_vocab_picker_question_mode"
                        )
                        VocabQuestionModeSelector(
                            title = vocabStrings.answerModeConfigurationTitle,
                            subtitle = vocabStrings.readingPickerAnswerModeConfigurationMessage,
                            selected = answerMode,
                            onSelected = {
                                answerMode = it
                                questionMode = resolveDifferentVocabPrompt(it, questionMode)
                            },
                            testTagPrefix = "live_vocab_picker_answer_mode"
                        )
                        if (questionMode != VocabQuestionMode.Meaning && answerMode != VocabQuestionMode.Meaning) {
                            PracticeConfigurationOption(
                                title = vocabStrings.readingMeaningConfigurationTitle,
                                subtitle = vocabStrings.readingMeaningConfigurationMessage,
                                checked = showMeaning,
                                onChange = { showMeaning = it }
                            )
                        }
                    }

                    LiveSubMode.Writing -> {
                        var questionMode by uiState.vocabQuestionMode
                        var answerMode by uiState.vocabAnswerMode
                        var selectedHintMode by uiState.hintMode
                        var selectedInputMode by uiState.inputMode
                        var showKanaReading by uiState.showKanaReading
                        var noTranslationLayout by uiState.noTranslationsLayout
                        var leftHandedMode by uiState.leftHandedMode
                        var altStrokeEvaluatorEnabled by uiState.altStrokeEvaluatorEnabled

                        VocabWordsPreview(
                            words = uiState.previewItems,
                            selectedCount = selectorState.selectedCountIntState
                        )
                        VocabQuestionModeSelector(
                            title = vocabStrings.questionModeConfigurationTitle,
                            subtitle = vocabStrings.writingQuestionModeConfigurationMessage,
                            selected = questionMode,
                            onSelected = {
                                questionMode = it
                                answerMode = resolveDifferentVocabPrompt(
                                    selected = it,
                                    other = answerMode
                                )
                            },
                            testTagPrefix = "live_vocab_writing_question_mode"
                        )
                        VocabQuestionModeSelector(
                            title = vocabStrings.answerModeConfigurationTitle,
                            subtitle = vocabStrings.writingAnswerModeConfigurationMessage,
                            selected = answerMode,
                            onSelected = {
                                answerMode = it
                                questionMode = resolveDifferentVocabPrompt(it, questionMode)
                            },
                            testTagPrefix = "live_vocab_writing_answer_mode"
                        )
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

            LiveCategory.General,
            LiveCategory.Grammar,
            LiveCategory.Culture -> {
                Text(
                    text = "Questions are automatically combined from Quiz and any cached AI Test items in the selected decks.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun ColumnScope.VocabWordsPreview(
    words: List<String>,
    selectedCount: State<Int>
) {
    var previewExpanded by remember { mutableStateOf(false) }

    Row(
        Modifier
            .clip(MaterialTheme.shapes.medium)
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
            val icon = if (previewExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MultiplayerSettingsDialog(
    uiState: LiveTestSetupUiState,
    onDismissRequest: () -> Unit,
    onRoomNameChange: (String) -> Unit,
    onHostNicknameChange: (String) -> Unit,
    onTimerChange: (Int) -> Unit,
    onConfirmCreate: () -> Unit
) {
    val strings = resolveString { liveTest }
    val selectedCount = uiState.selectorState?.selectedCountIntState?.value ?: uiState.selectedCountLabel
    val categoryLabel = resolveLiveCategoryLabel(uiState.category)
    val modeLabel = resolveLiveSubModeLabel(uiState.category, uiState.subMode)
    val timerText = if (uiState.timerSeconds == 0) strings.timerOff else "${uiState.timerSeconds}s"

    MultiplatformDialog(
        onDismissRequest = onDismissRequest,
        title = {
            Text(
                text = strings.createDialogTitle,
                style = MaterialTheme.typography.headlineSmall
            )
        },
        contentVerticalArrangement = Arrangement.spacedBy(12.dp),
        content = {
            OutlinedTextField(
                value = uiState.roomNameDraft,
                onValueChange = onRoomNameChange,
                label = { Text(strings.roomNameLabel) },
                placeholder = { Text(strings.roomNameHint) },
                singleLine = true,
                enabled = !uiState.isCreating,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("live_create_room_name_input")
            )

            OutlinedTextField(
                value = uiState.hostNicknameDraft,
                onValueChange = onHostNicknameChange,
                label = { Text(strings.hostNicknameLabel) },
                placeholder = { Text(strings.nicknameHint) },
                singleLine = true,
                enabled = !uiState.isCreating,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("live_create_host_nickname_input")
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = strings.timerLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(15, 20, 30, 45, 60, 0).forEach { sec ->
                        val label = if (sec == 0) strings.timerOff else "${sec}s"
                        FilterChip(
                            selected = uiState.timerSeconds == sec,
                            onClick = { if (!uiState.isCreating) onTimerChange(sec) },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier.testTag("live_setup_timer_$sec")
                        )
                    }
                }
                if (uiState.subMode == LiveSubMode.Flashcard) {
                    Text(
                        text = strings.flashcardTimerHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = "$categoryLabel  ·  $modeLabel  ·  $selectedCount Q  ·  $timerText",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (uiState.isCreating) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                    Text(
                        text = strings.creatingRoomMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            uiState.errorMessage?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        },
        buttons = {
            TextButton(
                onClick = onDismissRequest,
                enabled = !uiState.isCreating,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Text(strings.cancelButton)
            }
            Button(
                onClick = onConfirmCreate,
                enabled = !uiState.isCreating,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("live_create_room_confirm_button")
            ) {
                Text(strings.createRoomButton)
            }
        }
    )
}

@Composable
private fun resolveLiveCategoryLabel(category: LiveCategory): String {
    val strings = resolveString { liveTest }
    return when (category) {
        LiveCategory.General -> "General"
        LiveCategory.Grammar -> "Grammar"
        LiveCategory.Culture -> "Culture"
        LiveCategory.Letters -> strings.categoryLetters
        LiveCategory.Vocab -> strings.categoryVocab
    }
}

@Composable
private fun resolveLiveSubModeLabel(category: LiveCategory, subMode: LiveSubMode): String {
    return when (category) {
        LiveCategory.Letters -> when (subMode) {
            LiveSubMode.Writing -> resolveString(ScreenLetterPracticeType.Writing.titleResolver)
            LiveSubMode.Reading -> resolveString(ScreenLetterPracticeType.Reading.titleResolver)
            LiveSubMode.Picker -> resolveString(ScreenLetterPracticeType.ReadingPicker.titleResolver)
            LiveSubMode.Flashcard -> resolveString { liveTest.modeFlashcard }
        }
        LiveCategory.Vocab -> when (subMode) {
            LiveSubMode.Flashcard -> resolveString(ScreenVocabPracticeType.Flashcard.titleResolver)
            LiveSubMode.Picker -> resolveString(ScreenVocabPracticeType.ReadingPicker.titleResolver)
            LiveSubMode.Writing -> resolveString(ScreenVocabPracticeType.Writing.titleResolver)
            LiveSubMode.Reading -> resolveString(ScreenVocabPracticeType.ReadingPicker.titleResolver)
        }
        LiveCategory.General,
        LiveCategory.Grammar,
        LiveCategory.Culture -> "Quiz & Test"
    }
}
