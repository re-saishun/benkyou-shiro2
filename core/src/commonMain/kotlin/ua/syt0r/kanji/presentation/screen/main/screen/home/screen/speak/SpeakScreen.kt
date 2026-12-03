package ua.syt0r.kanji.presentation.screen.main.screen.home.screen.speak

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ua.syt0r.kanji.core.speak.CharacterTrait
import ua.syt0r.kanji.core.speak.CharacterVoicePreset
import ua.syt0r.kanji.core.speak.CorrectionFrequency
import ua.syt0r.kanji.core.speak.Formality
import ua.syt0r.kanji.core.speak.GroqModelOption
import ua.syt0r.kanji.core.speak.KokoroModelStatus
import ua.syt0r.kanji.core.speak.SpeakCallConnectionState
import ua.syt0r.kanji.core.speak.SpeakCameraFraming
import ua.syt0r.kanji.core.speak.SpeakCharacter
import ua.syt0r.kanji.core.speak.SpeakConversationMode
import ua.syt0r.kanji.core.speak.VrmModelStatus
import ua.syt0r.kanji.presentation.common.MultiplatformDialog
import ua.syt0r.kanji.presentation.common.resources.string.resolveString
import ua.syt0r.kanji.presentation.common.theme.appCardBorder
import ua.syt0r.kanji.presentation.common.theme.appColors
import ua.syt0r.kanji.presentation.getMultiplatformViewModel

enum class SpeakSettingsTab(val label: String) {
    Character("Character"),
    Memory("Memori"),
    CustomApi("API"),
    VrmModels("Model")
}

@Composable
fun SpeakScreen(
    viewModel: SpeakScreenContract.ViewModel = getMultiplatformViewModel()
) {
    val audioPermissionState = rememberAudioPermissionState(
        onPermissionGranted = { viewModel.startCall() }
    )

    SpeakScreenUI(
        state = viewModel.state.collectAsState(),
        hasAudioPermission = audioPermissionState.isGranted,
        onRequestAudioPermission = audioPermissionState.requestPermission,
        onSelectLevel = viewModel::selectLevel,
        onSelectCharacter = viewModel::selectCharacter,
        onSelectCameraFraming = viewModel::selectCameraFraming,
        onSelectConversationMode = viewModel::selectConversationMode,
        onCheckVrmModels = viewModel::checkVrmModels,
        onDownloadMissingModels = viewModel::downloadMissingVrmModels,
        onRetryActiveVrm = viewModel::retryActiveVrmModel,
        onDeleteDownloadedModels = viewModel::deleteDownloadedModels,
        onDownloadKokoroModel = viewModel::downloadKokoroModel,
        onDeleteKokoroModel = viewModel::deleteKokoroModel,
        onVrmRendererReady = viewModel::onVrmRendererReady,
        onVrmRendererError = viewModel::onVrmRendererError,
        onStartCall = viewModel::startCall,
        onStopCall = viewModel::stopCall,
        onToggleMute = viewModel::toggleMute,
        onSetListenHold = viewModel::setListenHold,
        onUpdateCharacterName = viewModel::updateCharacterName,
        onToggleTrait = viewModel::toggleCharacterTrait,
        onUpdateTalkativeness = viewModel::updateTalkativeness,
        onUpdateFormality = viewModel::updateFormality,
        onUpdateCorrectionFrequency = viewModel::updateCorrectionFrequency,
        onUpdateVoicePreset = viewModel::updateVoicePreset,
        onResetProfile = viewModel::resetCharacterProfile,
        onToggleMemory = viewModel::toggleMemory,
        onAddMemoryFact = viewModel::addMemoryFact,
        onDeleteMemoryFact = viewModel::deleteMemoryFact,
        onClearAllMemories = viewModel::clearAllMemories,
        onUpdateCustomApi = viewModel::updateCustomApi,
        onUpdateGroqSettings = viewModel::updateGroqSettings
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpeakScreenUI(
    state: State<SpeakUiState>,
    hasAudioPermission: Boolean,
    onRequestAudioPermission: () -> Unit,
    onSelectLevel: (SpeakLevel) -> Unit,
    onSelectCharacter: (SpeakCharacter) -> Unit,
    onSelectCameraFraming: (SpeakCameraFraming) -> Unit,
    onSelectConversationMode: (SpeakConversationMode) -> Unit,
    onCheckVrmModels: () -> Unit,
    onDownloadMissingModels: () -> Unit,
    onRetryActiveVrm: () -> Unit,
    onDeleteDownloadedModels: () -> Unit,
    onDownloadKokoroModel: () -> Unit,
    onDeleteKokoroModel: () -> Unit,
    onVrmRendererReady: () -> Unit,
    onVrmRendererError: (String) -> Unit,
    onStartCall: () -> Unit,
    onStopCall: () -> Unit,
    onToggleMute: () -> Unit,
    onSetListenHold: (Boolean) -> Unit,
    onUpdateCharacterName: (SpeakCharacter, String) -> Unit,
    onToggleTrait: (SpeakCharacter, CharacterTrait) -> Unit,
    onUpdateTalkativeness: (SpeakCharacter, Float) -> Unit,
    onUpdateFormality: (SpeakCharacter, Formality) -> Unit,
    onUpdateCorrectionFrequency: (SpeakCharacter, CorrectionFrequency) -> Unit,
    onUpdateVoicePreset: (SpeakCharacter, CharacterVoicePreset) -> Unit,
    onResetProfile: (SpeakCharacter) -> Unit,
    onToggleMemory: (Boolean) -> Unit,
    onAddMemoryFact: (String, String) -> Unit,
    onDeleteMemoryFact: (String) -> Unit,
    onClearAllMemories: () -> Unit,
    onUpdateCustomApi: (String, String) -> Unit,
    onUpdateGroqSettings: (String, GroqModelOption) -> Unit
) {
    val uiState = state.value
    val appColors = MaterialTheme.appColors
    val speakStrings = resolveString { speak }
    val cardBorder = appCardBorder()
    val haptic = LocalHapticFeedback.current

    val isCallActive = uiState.connectionState == SpeakCallConnectionState.Live ||
        uiState.connectionState == SpeakCallConnectionState.Connecting

    val isVrmModelReady = uiState.vrmManagerState.activeStatus == VrmModelStatus.Ready &&
        !uiState.vrmManagerState.activeFilePath.isNullOrBlank() &&
        uiState.isVrmRendererReady &&
        uiState.rendererError == null

    KeepScreenOn(enabled = isCallActive)

    var showSpeakSettings by remember { mutableStateOf(false) }
    var selectedSettingsTab by remember { mutableStateOf(SpeakSettingsTab.Character) }

    val activeProfile = when (uiState.selectedCharacter) {
        SpeakCharacter.Megumi -> uiState.speakSettings.megumiProfile
        SpeakCharacter.Rai -> uiState.speakSettings.raiProfile
    }

    if (showSpeakSettings) {
        MultiplatformDialog(
            onDismissRequest = { showSpeakSettings = false },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = null,
                        tint = appColors.accent
                    )
                    Text("Speak Settings", fontWeight = FontWeight.Bold)
                }
            },
            content = {
                // Mode Switcher at top of Speak Settings
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = appColors.card,
                    border = cardBorder,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Mode Percakapan",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = appColors.textPrimary
                            )
                            Text(
                                text = uiState.speakSettings.conversationMode.shortLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = appColors.accent
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SpeakConversationMode.entries.forEach { mode ->
                                val isModeSelected = uiState.speakSettings.conversationMode == mode
                                SelectablePill(
                                    label = mode.displayName,
                                    selected = isModeSelected,
                                    enabled = true,
                                    onClick = { onSelectConversationMode(mode) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("speak_mode_${mode.name.lowercase()}")
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SpeakSettingsTab.entries.forEach { tab ->
                        val isTabSelected = selectedSettingsTab == tab
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isTabSelected) appColors.accent else appColors.progressTrack,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 38.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { selectedSettingsTab = tab }
                                .testTag("speak_settings_tab_${tab.name.lowercase()}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isTabSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isTabSelected) appColors.onAccent else appColors.textPrimary,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                when (selectedSettingsTab) {
                    SpeakSettingsTab.Character -> {
                        // 1. Tutor
                        Text(
                            text = "Tutor",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = appColors.textPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SpeakCharacter.entries.forEach { char ->
                                val selected = uiState.selectedCharacter == char
                                SelectablePill(
                                    label = char.japaneseName,
                                    selected = selected,
                                    enabled = !isCallActive,
                                    onClick = { onSelectCharacter(char) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        OutlinedTextField(
                            value = activeProfile.name,
                            onValueChange = { onUpdateCharacterName(uiState.selectedCharacter, it) },
                            label = { Text("Nama Tutor") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                        )

                        HorizontalDivider(
                            color = appColors.progressTrack,
                            modifier = Modifier.padding(vertical = 6.dp)
                        )

                        // 2. 8 Anime Character & Voice Presets
                        Text(
                            text = "Preset Karakter & Suara",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = appColors.textPrimary
                        )
                        Spacer(Modifier.height(4.dp))
                        val femalePresets = CharacterVoicePreset.entries.filter { it.isFemale }
                        val malePresets = CharacterVoicePreset.entries.filter { !it.isFemale }
                        val orderedPresets = if (uiState.selectedCharacter == SpeakCharacter.Megumi) {
                            femalePresets + malePresets
                        } else {
                            malePresets + femalePresets
                        }

                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            orderedPresets.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    pair.forEach { preset ->
                                        val isPresetSelected = activeProfile.voicePreset == preset
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (isPresetSelected) appColors.accent else appColors.progressTrack,
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable {
                                                    onUpdateVoicePreset(uiState.selectedCharacter, preset)
                                                }
                                                .testTag("speak_preset_${preset.presetId.lowercase()}")
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    text = preset.displayName,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = if (isPresetSelected) FontWeight.Bold else FontWeight.SemiBold,
                                                    color = if (isPresetSelected) appColors.onAccent else appColors.textPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = preset.voiceSummary,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (isPresetSelected) {
                                                        appColors.onAccent.copy(alpha = 0.85f)
                                                    } else {
                                                        appColors.textMuted
                                                    },
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(
                            color = appColors.progressTrack,
                            modifier = Modifier.padding(vertical = 6.dp)
                        )

                        // 3. Kesulitan
                        Text(
                            text = "Kesulitan",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = appColors.textPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SpeakLevel.entries.forEach { level ->
                                val isSelected = uiState.selectedLevel == level
                                SelectablePill(
                                    label = level.label,
                                    selected = isSelected,
                                    enabled = !isCallActive,
                                    onClick = { onSelectLevel(level) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        HorizontalDivider(
                            color = appColors.progressTrack,
                            modifier = Modifier.padding(vertical = 6.dp)
                        )

                        // 4. Gaya Bahasa
                        Text(
                            text = "Gaya Bahasa",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = appColors.textPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Formality.entries.forEach { formality ->
                                val isSelected = activeProfile.formality == formality
                                SelectablePill(
                                    label = formality.displayName,
                                    selected = isSelected,
                                    enabled = true,
                                    onClick = { onUpdateFormality(uiState.selectedCharacter, formality) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        // 5. Frekuensi Koreksi
                        Text(
                            text = "Frekuensi Koreksi",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = appColors.textPrimary,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CorrectionFrequency.entries.forEach { freq ->
                                val isSelected = activeProfile.correctionFrequency == freq
                                SelectablePill(
                                    label = freq.displayName,
                                    selected = isSelected,
                                    enabled = true,
                                    onClick = { onUpdateCorrectionFrequency(uiState.selectedCharacter, freq) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        // 6. Sifat
                        Text(
                            text = "Sifat",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = appColors.textPrimary,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CharacterTrait.entries.forEach { trait ->
                                val isSelected = activeProfile.traits.contains(trait)
                                SelectablePill(
                                    label = trait.displayName,
                                    selected = isSelected,
                                    enabled = true,
                                    onClick = { onToggleTrait(uiState.selectedCharacter, trait) },
                                    modifier = Modifier.wrapContentWidth()
                                )
                            }
                        }

                        // 7. Aktif
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Aktif",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = appColors.textPrimary
                            )
                            Text(
                                "${(activeProfile.talkativeness * 100).toInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = appColors.accent
                            )
                        }
                        Slider(
                            value = activeProfile.talkativeness,
                            onValueChange = { onUpdateTalkativeness(uiState.selectedCharacter, it) },
                            valueRange = 0.1f..1.0f,
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedButton(
                            onClick = { onResetProfile(uiState.selectedCharacter) },
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                        ) {
                            Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Reset")
                        }
                    }

                    SpeakSettingsTab.Memory -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Memori Otomatis",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Model otomatis mengingat info penting saat mengobrol",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = appColors.textMuted
                                )
                            }
                            Switch(
                                checked = uiState.speakSettings.memoryEnabled,
                                onCheckedChange = onToggleMemory
                            )
                        }

                        HorizontalDivider(
                            color = appColors.progressTrack,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )

                        Text(
                            text = "Daftar Fakta",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        if (uiState.speakSettings.facts.isEmpty()) {
                            Text(
                                text = "Belum ada fakta. Akan terisi otomatis selama percakapan.",
                                style = MaterialTheme.typography.bodySmall,
                                color = appColors.textMuted,
                                modifier = Modifier.padding(vertical = 6.dp)
                            )
                        } else {
                            uiState.speakSettings.facts.forEach { fact ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = appColors.card,
                                    border = cardBorder,
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = fact.category,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = appColors.accent
                                            )
                                            Text(
                                                text = fact.value,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = appColors.textPrimary
                                            )
                                        }
                                        IconButton(
                                            onClick = { onDeleteMemoryFact(fact.id) },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Delete,
                                                contentDescription = "Hapus",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        var newFactValue by remember { mutableStateOf("") }
                        var newFactCategory by remember { mutableStateOf("Goal") }

                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("Goal", "JLPT", "Hobby", "Name").forEach { cat ->
                                val mappedCat = if (cat == "JLPT") "JLPT Level" else cat
                                val isCat = newFactCategory == mappedCat
                                SelectablePill(
                                    label = cat,
                                    selected = isCat,
                                    enabled = true,
                                    onClick = { newFactCategory = mappedCat },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = newFactValue,
                                onValueChange = { newFactValue = it },
                                placeholder = { Text("Tambah manual...") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    if (newFactValue.isNotBlank()) {
                                        onAddMemoryFact(newFactCategory, newFactValue)
                                        newFactValue = ""
                                    }
                                },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Tambah", modifier = Modifier.size(18.dp))
                            }
                        }

                        if (uiState.speakSettings.facts.isNotEmpty()) {
                            TextButton(
                                onClick = onClearAllMemories,
                                modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                            ) {
                                Text("Hapus Semua", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }

                    SpeakSettingsTab.CustomApi -> {
                        var tempUrl by remember(uiState.speakSettings.customApiUrl) {
                            mutableStateOf(uiState.speakSettings.customApiUrl)
                        }
                        var tempKey by remember(uiState.speakSettings.customApiKey) {
                            mutableStateOf(uiState.speakSettings.customApiKey)
                        }
                        var tempGroqKey by remember(uiState.speakSettings.groqApiKey) {
                            mutableStateOf(uiState.speakSettings.groqApiKey)
                        }
                        var selectedGroqModel by remember(uiState.speakSettings.groqModel) {
                            mutableStateOf(uiState.speakSettings.groqModel)
                        }
                        var groqDropdownExpanded by remember { mutableStateOf(false) }

                        Text(
                            text = "Mode Hybrid Cepat (Groq)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = appColors.accent
                        )
                        Spacer(Modifier.height(6.dp))

                        OutlinedTextField(
                            value = tempGroqKey,
                            onValueChange = {
                                tempGroqKey = it
                                onUpdateGroqSettings(it, selectedGroqModel)
                            },
                            label = { Text("Groq API Key (gsk_...)") },
                            placeholder = { Text("gsk_...") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("speak_groq_api_key_input")
                        )

                        Spacer(Modifier.height(10.dp))

                        Text(
                            text = "Model Groq",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = appColors.textPrimary
                        )
                        Spacer(Modifier.height(4.dp))

                        Box(modifier = Modifier.fillMaxWidth()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = appColors.card,
                                border = cardBorder,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { groqDropdownExpanded = true }
                                    .testTag("speak_groq_model_dropdown")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = selectedGroqModel.label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = appColors.textPrimary
                                        )
                                        Text(
                                            text = selectedGroqModel.description,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = appColors.textMuted
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Default.ArrowDropDown,
                                        contentDescription = "Pilih Model Groq",
                                        tint = appColors.textPrimary
                                    )
                                }
                            }

                            DropdownMenu(
                                expanded = groqDropdownExpanded,
                                onDismissRequest = { groqDropdownExpanded = false }
                            ) {
                                GroqModelOption.entries.forEach { option ->
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text(
                                                    text = option.label,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = if (option == selectedGroqModel) FontWeight.Bold else FontWeight.Medium
                                                )
                                                Text(
                                                    text = option.description,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = appColors.textMuted
                                                )
                                            }
                                        },
                                        onClick = {
                                            selectedGroqModel = option
                                            groqDropdownExpanded = false
                                            onUpdateGroqSettings(tempGroqKey, option)
                                        }
                                    )
                                }
                            }
                        }

                        HorizontalDivider(
                            color = appColors.progressTrack,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )

                        Text(
                            text = "Mode Live & Gemini TTS (Opsional)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = appColors.textPrimary
                        )
                        Spacer(Modifier.height(6.dp))

                        OutlinedTextField(
                            value = tempUrl,
                            onValueChange = {
                                tempUrl = it
                                onUpdateCustomApi(it, tempKey)
                            },
                            label = { Text("Endpoint (Opsional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("speak_api_endpoint_input")
                        )

                        Spacer(Modifier.height(10.dp))

                        OutlinedTextField(
                            value = tempKey,
                            onValueChange = {
                                tempKey = it
                                onUpdateCustomApi(tempUrl, it)
                            },
                            label = { Text("API Key (Gemini Opsional)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("speak_api_key_input")
                        )
                    }

                    SpeakSettingsTab.VrmModels -> {
                        val vrmState = uiState.vrmManagerState
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SpeakCharacter.entries.forEach { character ->
                                val info = vrmState.characterInfos[character]
                                val isDownloaded = info?.isDownloaded == true
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = appColors.card,
                                    border = cardBorder,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = character.japaneseName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = appColors.textPrimary
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isDownloaded) {
                                                    Icons.Default.CheckCircle
                                                } else {
                                                    Icons.Outlined.CloudOff
                                                },
                                                contentDescription = null,
                                                tint = if (isDownloaded) appColors.accent else appColors.textMuted,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = info?.statusDetail ?: if (isDownloaded) "Siap" else "Belum diunduh",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (isDownloaded) appColors.accent else appColors.textMuted
                                            )
                                        }
                                    }
                                }
                            }

                            if (vrmState.activeStatus == VrmModelStatus.Downloading) {
                                LinearProgressIndicator(
                                    progress = { vrmState.downloadProgress.coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onCheckVrmModels,
                                    enabled = !vrmState.isCheckingAll && vrmState.activeStatus != VrmModelStatus.Downloading,
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("speak_vrm_check_button")
                                ) {
                                    Text("Check", maxLines = 1)
                                }

                                Button(
                                    onClick = onDownloadMissingModels,
                                    enabled = vrmState.activeStatus != VrmModelStatus.Downloading && !isCallActive,
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = appColors.accent,
                                        contentColor = appColors.onAccent
                                    ),
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("speak_vrm_download_button")
                                ) {
                                    Text("Download", maxLines = 1)
                                }

                                OutlinedButton(
                                    onClick = onDeleteDownloadedModels,
                                    enabled = vrmState.activeStatus != VrmModelStatus.Downloading && !isCallActive,
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.error
                                    ),
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("speak_vrm_delete_button")
                                ) {
                                    Text("Hapus", maxLines = 1)
                                }
                            }

                            HorizontalDivider(
                                color = appColors.progressTrack,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )

                            val kokoroState = uiState.kokoroModelState
                            val isKokoroReady = kokoroState.status == KokoroModelStatus.Ready
                            val isKokoroBusy = kokoroState.status == KokoroModelStatus.Downloading ||
                                kokoroState.status == KokoroModelStatus.Extracting

                            Text(
                                text = "Suara Hybrid Natural (Kokoro-82M)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = appColors.textPrimary
                            )
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = appColors.card,
                                border = cardBorder,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Sherpa-ONNX Kokoro-82M",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = appColors.textPrimary
                                            )
                                            Text(
                                                text = kokoroState.errorMessage ?: kokoroState.statusDetail,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = when {
                                                    kokoroState.status == KokoroModelStatus.Error -> MaterialTheme.colorScheme.error
                                                    isKokoroReady -> appColors.accent
                                                    else -> appColors.textMuted
                                                },
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Icon(
                                            imageVector = if (isKokoroReady) {
                                                Icons.Default.CheckCircle
                                            } else {
                                                Icons.Outlined.CloudOff
                                            },
                                            contentDescription = null,
                                            tint = if (isKokoroReady) appColors.accent else appColors.textMuted,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }

                                    if (isKokoroBusy) {
                                        LinearProgressIndicator(
                                            progress = { kokoroState.progress.coerceIn(0f, 1f) },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = onDownloadKokoroModel,
                                            enabled = !isKokoroBusy && !isKokoroReady,
                                            shape = RoundedCornerShape(8.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = appColors.accent,
                                                contentColor = appColors.onAccent
                                            ),
                                            contentPadding = PaddingValues(horizontal = 10.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("speak_kokoro_download_button")
                                        ) {
                                            Text(
                                                text = if (isKokoroReady) "Terpasang" else if (isKokoroBusy) "Memproses..." else "Download",
                                                maxLines = 1
                                            )
                                        }

                                        OutlinedButton(
                                            onClick = onDeleteKokoroModel,
                                            enabled = !isKokoroBusy && isKokoroReady && !isCallActive,
                                            shape = RoundedCornerShape(8.dp),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                contentColor = MaterialTheme.colorScheme.error
                                            ),
                                            contentPadding = PaddingValues(horizontal = 10.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("speak_kokoro_delete_button")
                                        ) {
                                            Text("Hapus", maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            buttons = {
                TextButton(onClick = { showSpeakSettings = false }) {
                    Text("Tutup")
                }
            }
        )
    }

    // Full-screen height layout: compact header at top + full-height VRM stage filling down to bottom bar
    Column(
        modifier = Modifier
            .fillMaxSize()
            .wrapContentWidth()
            .widthIn(max = 600.dp)
            .padding(horizontal = 14.dp)
            .padding(top = 8.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. Compact Header directly above character box
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = speakStrings.title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = appColors.textPrimary
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = appColors.accent.copy(alpha = 0.14f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                selectedSettingsTab = SpeakSettingsTab.CustomApi
                                showSpeakSettings = true
                            }
                            .testTag("speak_active_mode_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (uiState.speakSettings.conversationMode == SpeakConversationMode.HybridGroq) {
                                    Icons.Default.Bolt
                                } else {
                                    Icons.Default.GraphicEq
                                },
                                contentDescription = null,
                                tint = appColors.accent,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = uiState.speakSettings.conversationMode.shortLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = appColors.accent
                            )
                        }
                    }
                }
                Text(
                    text = "Mari biasakan ngomong bahasa Jepang",
                    style = MaterialTheme.typography.bodySmall,
                    color = appColors.textMuted
                )
            }

            IconButton(
                onClick = { showSpeakSettings = true },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("speak_settings_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Tune,
                    contentDescription = "Speak Settings",
                    tint = appColors.textPrimary
                )
            }
        }

        // 2. Full-Height Interactive VRM 3D Stage with Floating Controls
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = appColors.card,
            border = cardBorder,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("speak_vrm_character_box")
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                appColors.accent.copy(alpha = 0.08f),
                                appColors.card
                            )
                        )
                    )
            ) {
                val vrmState = uiState.vrmManagerState
                val modelPath = vrmState.activeFilePath

                if (vrmState.activeStatus == VrmModelStatus.Ready && !modelPath.isNullOrBlank()) {
                    if (uiState.rendererError != null) {
                        VrmPlaceholderOverlay(
                            title = uiState.rendererError,
                            buttonLabel = "Muat Ulang",
                            onAction = onRetryActiveVrm,
                            isError = true
                        )
                    } else {
                        VrmAvatarViewport(
                            character = uiState.selectedCharacter,
                            modelFilePath = modelPath,
                            framing = uiState.cameraFraming,
                            audioVolume = uiState.audioVolume,
                            isSpeaking = uiState.isSpeaking,
                            isListening = uiState.isListeningHold ||
                                (uiState.connectionState == SpeakCallConnectionState.Live && !uiState.isSpeaking && !uiState.isMuted),
                            emotion = uiState.detectedEmotion,
                            mood = uiState.currentMood,
                            isCallLive = uiState.connectionState == SpeakCallConnectionState.Live,
                            onModelLoaded = onVrmRendererReady,
                            onModelError = onVrmRendererError,
                            onCharacterTouched = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            },
                            modifier = Modifier.fillMaxSize()
                        )

                        if (!uiState.isVrmRendererReady) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CircularProgressIndicator(
                                        color = appColors.accent,
                                        modifier = Modifier.size(32.dp)
                                    )
                                    Text(
                                        text = "Memuat karakter...",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = appColors.textMuted
                                    )
                                }
                            }
                        }
                    }
                } else if (vrmState.activeStatus == VrmModelStatus.Downloading ||
                    vrmState.activeStatus == VrmModelStatus.Checking
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                color = appColors.accent,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = "Menyiapkan ${uiState.selectedCharacter.japaneseName}...",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = appColors.textPrimary
                            )
                            if (vrmState.downloadProgress > 0f) {
                                LinearProgressIndicator(
                                    progress = { vrmState.downloadProgress.coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth(0.65f)
                                )
                            }
                        }
                    }
                } else {
                    VrmPlaceholderOverlay(
                        title = vrmState.errorMessage ?: "Model ${uiState.selectedCharacter.japaneseName} belum terunduh.",
                        buttonLabel = "Download Karakter",
                        onAction = onRetryActiveVrm,
                        isError = vrmState.activeStatus == VrmModelStatus.Error
                    )
                }

                // Top-Left: Compact Floating Character Name & Live Activity Status Badge
                Column(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = appColors.card.copy(alpha = 0.80f),
                        border = cardBorder,
                        modifier = Modifier.testTag("speak_character_floating_name")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (uiState.connectionState == SpeakCallConnectionState.Live) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(appColors.accent)
                                )
                            }
                            Text(
                                text = uiState.selectedCharacter.japaneseName,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = appColors.textPrimary
                            )
                            if (uiState.connectionState == SpeakCallConnectionState.Live) {
                                Text(
                                    text = formatElapsedSeconds(uiState.elapsedSeconds),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = appColors.textMuted
                                )
                            }
                        }
                    }

                    val liveStatusText = when (uiState.connectionState) {
                        SpeakCallConnectionState.Connecting -> uiState.statusLabel ?: speakStrings.connectingLabel
                        SpeakCallConnectionState.Live -> uiState.statusLabel
                        SpeakCallConnectionState.Error -> uiState.errorMessage ?: "Koneksi gagal"
                        SpeakCallConnectionState.Idle -> null
                    }
                    if (!liveStatusText.isNullOrBlank()) {
                        val isErrorState = uiState.connectionState == SpeakCallConnectionState.Error
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isErrorState) {
                                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.92f)
                            } else {
                                appColors.card.copy(alpha = 0.84f)
                            },
                            border = cardBorder,
                            modifier = Modifier.widthIn(max = 230.dp)
                        ) {
                            Text(
                                text = liveStatusText,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isErrorState) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    appColors.accent
                                },
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                                    .testTag("speak_status_indicator")
                            )
                        }
                    }
                }

                // Top-Right: Compact Small Circular Framing Icon Stack (Sedada / Pundak-Perut / Seluruh Badan)
                Column(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    SpeakCameraFraming.entries.forEach { framing ->
                        val selected = uiState.cameraFraming == framing
                        val icon = when (framing) {
                            SpeakCameraFraming.Bust -> Icons.Outlined.Face
                            SpeakCameraFraming.WaistUp -> Icons.Outlined.Person
                            SpeakCameraFraming.FullBody -> Icons.Outlined.AccessibilityNew
                        }
                        Surface(
                            shape = CircleShape,
                            color = if (selected) appColors.accent else appColors.card.copy(alpha = 0.78f),
                            border = if (selected) null else cardBorder,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .clickable { onSelectCameraFraming(framing) }
                                .testTag("speak_framing_${framing.jsValue}")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = framing.displayName,
                                    tint = if (selected) appColors.onAccent else appColors.textPrimary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                }

                // Bottom Overlay Area: Transcript / Permission Prompt + Compact Floating Call Dock
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (uiState.isSupported && !hasAudioPermission) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = appColors.card.copy(alpha = 0.90f),
                            border = cardBorder,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = speakStrings.micPermissionNeededTitle,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = appColors.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = onRequestAudioPermission,
                                    modifier = Modifier.testTag("speak_grant_mic_button")
                                ) {
                                    Text(speakStrings.grantMicPermissionButton)
                                }
                            }
                        }
                    }

                    if (uiState.transcripts.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = appColors.card.copy(alpha = 0.80f),
                            border = cardBorder,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("speak_transcript_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                uiState.transcripts.takeLast(2).forEach { entry ->
                                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            Text(
                                                text = if (entry.isUser) "Kamu:" else "${activeProfile.name}:",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (entry.isUser) appColors.textPrimary else appColors.accent
                                            )
                                            Text(
                                                text = entry.text,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = appColors.textPrimary,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        if (!entry.secondaryText.isNullOrBlank()) {
                                            Text(
                                                text = entry.secondaryText,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = appColors.textMuted,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(start = 42.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Floating Compact Call Dock (inspired by video-call pill capsule)
                    if (!uiState.isSupported) {
                        Surface(
                            shape = CircleShape,
                            color = appColors.card.copy(alpha = 0.88f),
                            border = cardBorder
                        ) {
                            Text(
                                text = speakStrings.unsupportedMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = appColors.textMuted,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    } else if (!isCallActive) {
                        Surface(
                            shape = CircleShape,
                            color = if (isVrmModelReady) appColors.accent else appColors.card.copy(alpha = 0.88f),
                            border = if (isVrmModelReady) null else cardBorder,
                            shadowElevation = 6.dp,
                            modifier = Modifier
                                .heightIn(min = 44.dp)
                                .clip(CircleShape)
                                .clickable(enabled = isVrmModelReady) {
                                    if (hasAudioPermission) onStartCall() else onRequestAudioPermission()
                                }
                                .testTag("speak_start_call_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Call,
                                    contentDescription = "Mulai Percakapan",
                                    tint = if (isVrmModelReady) appColors.onAccent else appColors.textMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (isVrmModelReady) "Mulai" else "Menunggu...",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isVrmModelReady) appColors.onAccent else appColors.textMuted
                                )
                            }
                        }
                    } else {
                        Surface(
                            shape = CircleShape,
                            color = appColors.card.copy(alpha = 0.90f),
                            border = cardBorder,
                            shadowElevation = 8.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Compact Mute circular toggle (ignores user/background noise while AI keeps speaking & finishing)
                                Surface(
                                    shape = CircleShape,
                                    color = if (uiState.isMuted) {
                                        MaterialTheme.colorScheme.errorContainer
                                    } else {
                                        appColors.progressTrack
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable(onClick = onToggleMute)
                                        .testTag("speak_mute_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (uiState.isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                                            contentDescription = if (uiState.isMuted) "Unmute Mikrofon" else "Mute Mikrofon",
                                            tint = if (uiState.isMuted) {
                                                MaterialTheme.colorScheme.onErrorContainer
                                            } else {
                                                appColors.textPrimary
                                            },
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }

                                // Press-and-Hold Listen pill: hold to speak fully without interruption, release to send & return to normal mode
                                val currentOnSetListenHold by rememberUpdatedState(onSetListenHold)
                                DisposableEffect(isCallActive) {
                                    onDispose {
                                        currentOnSetListenHold(false)
                                    }
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = if (uiState.isListeningHold) {
                                        appColors.accent
                                    } else {
                                        appColors.progressTrack
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(CircleShape)
                                        .semantics {
                                            contentDescription = if (uiState.isListeningHold) {
                                                "Sedang mendengarkan penuh, lepas untuk mengirim"
                                            } else {
                                                "Tahan untuk berbicara penuh ke AI"
                                            }
                                        }
                                        .pointerInput(Unit) {
                                            awaitEachGesture {
                                                awaitFirstDown(requireUnconsumed = false)
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                currentOnSetListenHold(true)
                                                try {
                                                    waitForUpOrCancellation()
                                                } finally {
                                                    currentOnSetListenHold(false)
                                                }
                                            }
                                        }
                                        .testTag("speak_listen_button")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.GraphicEq,
                                            contentDescription = null,
                                            tint = if (uiState.isListeningHold) {
                                                appColors.onAccent
                                            } else {
                                                appColors.accent
                                            },
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = if (uiState.isListeningHold) "Lepas Kirim" else "Tahan Bicara",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = if (uiState.isListeningHold) {
                                                appColors.onAccent
                                            } else {
                                                appColors.textPrimary
                                            }
                                        )
                                    }
                                }

                                // Compact End Call circular red button
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable(onClick = onStopCall)
                                        .testTag("speak_end_call_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.CallEnd,
                                            contentDescription = "Akhiri Percakapan",
                                            tint = MaterialTheme.colorScheme.onError,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VrmPlaceholderOverlay(
    title: String,
    buttonLabel: String,
    onAction: () -> Unit,
    isError: Boolean
) {
    val appColors = MaterialTheme.appColors
    Box(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (isError) Icons.Default.Refresh else Icons.Outlined.RecordVoiceOver,
                contentDescription = null,
                tint = if (isError) MaterialTheme.colorScheme.error else appColors.accent,
                modifier = Modifier.size(36.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                color = if (isError) MaterialTheme.colorScheme.error else appColors.textMuted,
                textAlign = TextAlign.Center
            )
            OutlinedButton(
                onClick = onAction,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(6.dp))
                Text(buttonLabel)
            }
        }
    }
}

@Composable
private fun SelectablePill(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appColors = MaterialTheme.appColors
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) appColors.accent else appColors.progressTrack,
        modifier = modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) appColors.onAccent else appColors.textPrimary,
                textAlign = TextAlign.Center
            )
        }
    }
}

private fun formatElapsedSeconds(seconds: Int): String {
    val mins = seconds / 60
    val secs = seconds % 60
    val minStr = mins.toString().padStart(2, '0')
    val secStr = secs.toString().padStart(2, '0')
    return "$minStr:$secStr"
}
