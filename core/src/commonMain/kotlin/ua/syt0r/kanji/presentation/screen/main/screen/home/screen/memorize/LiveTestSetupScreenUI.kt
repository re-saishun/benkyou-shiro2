package ua.syt0r.kanji.presentation.screen.main.screen.home.screen.memorize

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ua.syt0r.kanji.core.multiplayer.LiveCategory
import ua.syt0r.kanji.core.multiplayer.LiveSubMode
import ua.syt0r.kanji.core.multiplayer.LiveVocabPromptMode
import ua.syt0r.kanji.presentation.common.MultiplatformDialog
import ua.syt0r.kanji.presentation.common.resources.string.resolveString
import ua.syt0r.kanji.presentation.common.theme.appCardBorder
import ua.syt0r.kanji.presentation.common.theme.appColors
import ua.syt0r.kanji.presentation.common.ui.FancyLoading
import ua.syt0r.kanji.presentation.getMultiplatformViewModel
import ua.syt0r.kanji.presentation.screen.main.MainDestination
import ua.syt0r.kanji.presentation.screen.main.MainNavigationState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LiveTestSetupScreen(
    mainNavigationState: MainNavigationState,
    viewModel: LiveTestSetupViewModel = getMultiplatformViewModel()
) {
    val uiState by viewModel.state.collectAsState()
    val strings = resolveString { liveTest }
    val appColors = MaterialTheme.appColors

    var showCreateDialog by remember { mutableStateOf(false) }

    if (uiState.isLoadingDecks) {
        FancyLoading(Modifier.fillMaxSize())
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .wrapContentWidth()
            .widthIn(max = 560.dp)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Category Selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = strings.categoryLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = appColors.textPrimary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CategoryOptionPill(
                        label = strings.categoryLetters,
                        selected = uiState.category == LiveCategory.Letters,
                        onClick = { viewModel.selectCategory(LiveCategory.Letters) },
                        testTag = "live_setup_category_letters",
                        modifier = Modifier.weight(1f)
                    )
                    CategoryOptionPill(
                        label = strings.categoryVocab,
                        selected = uiState.category == LiveCategory.Vocab,
                        onClick = { viewModel.selectCategory(LiveCategory.Vocab) },
                        testTag = "live_setup_category_vocab",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 2. Source Decks
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.selectDecksLabel,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = appColors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = { viewModel.selectAllDecks() },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("live_setup_select_all_decks")
                    ) {
                        Text(strings.selectAllButton, color = appColors.accent)
                    }
                    TextButton(
                        onClick = { viewModel.clearAllDecks() },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("live_setup_clear_decks")
                    ) {
                        Text(strings.clearAllButton, color = appColors.textMuted)
                    }
                }

                if (uiState.activeDecks.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = appColors.card,
                        border = appCardBorder(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = strings.noDecksAvailable,
                            style = MaterialTheme.typography.bodyMedium,
                            color = appColors.textMuted,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = appColors.card,
                        border = appCardBorder(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            uiState.activeDecks.forEachIndexed { idx, deck ->
                                if (idx > 0) {
                                    HorizontalDivider(color = appColors.progressTrack)
                                }
                                val selected = deck.id in uiState.selectedDeckIds
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clickable { viewModel.toggleDeck(deck.id) }
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                        .testTag("live_setup_deck_${deck.id}"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = selected,
                                        onCheckedChange = { viewModel.toggleDeck(deck.id) },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = appColors.accent,
                                            checkmarkColor = appColors.onAccent
                                        )
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = deck.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = appColors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = deck.itemCount.toString(),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = appColors.textMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Practice Sub-Mode
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = strings.practiceModeLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = appColors.textPrimary
                )
                val modes = listOf(
                    Triple(LiveSubMode.Writing, strings.modeWriting, strings.modeWritingDesc),
                    Triple(LiveSubMode.Reading, strings.modeReading, strings.modeReadingDesc),
                    Triple(LiveSubMode.Picker, strings.modePicker, strings.modePickerDesc),
                    Triple(LiveSubMode.Flashcard, strings.modeFlashcard, strings.modeFlashcardDesc)
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    modes.forEach { (subMode, title, desc) ->
                        val selected = uiState.subMode == subMode
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) appColors.accent.copy(alpha = 0.10f) else appColors.card,
                            border = if (selected) BorderStroke(1.5.dp, appColors.accent) else appCardBorder(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { viewModel.selectSubMode(subMode) }
                                .testTag("live_setup_mode_${subMode.apiValue}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (selected) appColors.accent else appColors.textPrimary
                                    )
                                    Text(
                                        text = desc,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = appColors.textMuted
                                    )
                                }
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Outlined.Check,
                                        contentDescription = title,
                                        tint = appColors.accent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 4. Vocab Prompt Type (when relevant)
            if (uiState.category == LiveCategory.Vocab &&
                (uiState.subMode == LiveSubMode.Picker || uiState.subMode == LiveSubMode.Flashcard)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = strings.promptTypeLabel,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = appColors.textPrimary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val promptModes = listOf(
                            LiveVocabPromptMode.Kana to strings.promptKana,
                            LiveVocabPromptMode.Romaji to strings.promptRomaji,
                            LiveVocabPromptMode.Meaning to strings.promptMeaning
                        )
                        promptModes.forEach { (promptMode, label) ->
                            CategoryOptionPill(
                                label = label,
                                selected = uiState.vocabPromptMode == promptMode,
                                onClick = { viewModel.selectVocabPromptMode(promptMode) },
                                testTag = "live_setup_prompt_${promptMode.apiValue}",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // 5. Question Count
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = strings.questionCountLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = appColors.textPrimary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(5, 10, 15, 20, 30).forEach { count ->
                        SelectableChipPill(
                            label = count.toString(),
                            selected = uiState.questionCount == count,
                            onClick = { viewModel.selectQuestionCount(count) },
                            testTag = "live_setup_count_$count"
                        )
                    }
                }
            }

            // 6. Admin Question Timer
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = strings.timerLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = appColors.textPrimary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(15, 20, 30, 45, 60, 0).forEach { sec ->
                        val label = if (sec == 0) strings.timerOff else "${sec}s"
                        SelectableChipPill(
                            label = label,
                            selected = uiState.timerSeconds == sec,
                            onClick = { viewModel.selectTimerSeconds(sec) },
                            testTag = "live_setup_timer_$sec"
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
        }

        // Bottom Start Action
        Surface(
            color = appColors.card,
            border = appCardBorder(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Button(
                    onClick = { showCreateDialog = true },
                    enabled = uiState.canStartSetup,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = appColors.accent,
                        contentColor = appColors.onAccent
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("live_test_start_button")
                ) {
                    Text(
                        text = strings.startSetupButton,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }

    if (showCreateDialog) {
        MultiplatformDialog(
            onDismissRequest = { if (!uiState.isCreating) showCreateDialog = false },
            title = { Text(strings.createDialogTitle) },
            contentVerticalArrangement = Arrangement.spacedBy(12.dp),
            content = {
                OutlinedTextField(
                    value = uiState.roomNameDraft,
                    onValueChange = { viewModel.updateRoomName(it) },
                    label = { Text(strings.roomNameLabel) },
                    placeholder = { Text(strings.roomNameHint) },
                    singleLine = true,
                    enabled = !uiState.isCreating,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("live_create_room_name_input")
                )

                val modeLabel = when (uiState.subMode) {
                    LiveSubMode.Writing -> strings.modeWriting
                    LiveSubMode.Reading -> strings.modeReading
                    LiveSubMode.Picker -> strings.modePicker
                    LiveSubMode.Flashcard -> strings.modeFlashcard
                }
                val timerText = if (uiState.timerSeconds == 0) strings.timerOff else "${uiState.timerSeconds}s"
                Text(
                    text = "$modeLabel  |  ${uiState.questionCount} Q  |  $timerText",
                    style = MaterialTheme.typography.bodySmall,
                    color = appColors.textMuted
                )

                if (uiState.isCreating) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = appColors.accent
                        )
                        Text(
                            text = strings.creatingRoomMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = appColors.textMuted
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
                    onClick = { showCreateDialog = false },
                    enabled = !uiState.isCreating,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text(strings.cancelButton)
                }
                Button(
                    onClick = {
                        viewModel.createRoom { roomId, code, participantId ->
                            showCreateDialog = false
                            mainNavigationState.navigate(
                                MainDestination.LiveRoom(
                                    roomId = roomId,
                                    code = code,
                                    participantId = participantId,
                                    isHost = true
                                )
                            )
                        }
                    },
                    enabled = !uiState.isCreating,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = appColors.accent,
                        contentColor = appColors.onAccent
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("live_create_room_confirm_button")
                ) {
                    Text(strings.createRoomButton)
                }
            }
        )
    }
}

@Composable
private fun CategoryOptionPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val appColors = MaterialTheme.appColors
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) appColors.accent else appColors.card,
        border = if (selected) null else appCardBorder(),
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) appColors.onAccent else appColors.textPrimary
            )
        }
    }
}

@Composable
private fun SelectableChipPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val appColors = MaterialTheme.appColors
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) appColors.accent else appColors.card,
        border = if (selected) null else appCardBorder(),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) appColors.onAccent else appColors.textPrimary
            )
        }
    }
}
