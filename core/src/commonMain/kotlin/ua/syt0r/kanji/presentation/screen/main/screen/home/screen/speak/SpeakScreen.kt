package ua.syt0r.kanji.presentation.screen.main.screen.home.screen.speak

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.CloudOff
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
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ua.syt0r.kanji.core.speak.CharacterTrait
import ua.syt0r.kanji.core.speak.CorrectionFrequency
import ua.syt0r.kanji.core.speak.Formality
import ua.syt0r.kanji.core.speak.GroqModelOption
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
        onVrmRendererReady = viewModel::onVrmRendererReady,
        onVrmRendererError = viewModel::onVrmRendererError,
        onStartCall = viewModel::startCall,
        onStopCall = viewModel::stopCall,
        onToggleMute = viewModel::toggleMute,
        onToggleListen = viewModel::toggleListenHold,
        onUpdateCharacterName = viewModel::updateCharacterName,
        onToggleTrait = viewModel::toggleCharacterTrait,
        onUpdateTalkativeness = viewModel::updateTalkativeness,
        onUpdateFormality = viewModel::updateFormality,
        onUpdateCorrectionFrequency = viewModel::updateCorrectionFrequency,
        onUpdateVoice = viewModel::updateVoice,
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
    onVrmRendererReady: () -> Unit,
    onVrmRendererError: (String) -> Unit,
    onStartCall: () -> Unit,
    onStopCall: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleListen: () -> Unit,
    onUpdateCharacterName: (SpeakCharacter, String) -> Unit,
    onToggleTrait: (SpeakCharacter, CharacterTrait) -> Unit,
    onUpdateTalkativeness: (SpeakCharacter, Float) -> Unit,
    onUpdateFormality: (SpeakCharacter, Formality) -> Unit,
    onUpdateCorrectionFrequency: (SpeakCharacter, CorrectionFrequency) -> Unit,
    onUpdateVoice: (SpeakCharacter, String) -> Unit,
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

                        // 2. Kesulitan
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

                        // 3. Gaya Bahasa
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

                        // 4. Frekuensi Koreksi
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

                        // 5. Sifat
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

                        // 6. Aktif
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

                        // 7. Suara
                        Text(
                            text = "Suara",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = appColors.textPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("Aoede", "Fenrir", "Puck", "Charon").forEach { voice ->
                                val isSelected = activeProfile.selectedVoice.equals(voice, ignoreCase = true)
                                SelectablePill(
                                    label = voice,
                                    selected = isSelected,
                                    enabled = true,
                                    onClick = { onUpdateVoice(uiState.selectedCharacter, voice) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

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
                            Text(
                                text = "Aktifkan Memori",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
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
                                text = "Belum ada fakta tersimpan.",
                                style = MaterialTheme.typography.bodySmall,
                                color = appColors.textMuted,
                                modifier = Modifier.padding(vertical = 4.dp)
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
                                placeholder = { Text("Tambah fakta...") },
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
                            text = "Mode Live (Gemini Optimal)",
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .wrapContentWidth()
            .widthIn(max = 520.dp)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Header directly above character box
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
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
                    style = MaterialTheme.typography.bodyMedium,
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

        // 2. VRM 3D Character Viewport Box
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = appColors.card,
            border = cardBorder,
            modifier = Modifier
                .fillMaxWidth()
                .height(380.dp)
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

                // Framing controls overlay inside top-right of character box
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = appColors.card.copy(alpha = 0.86f),
                    border = cardBorder,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SpeakCameraFraming.entries.forEach { framing ->
                            val selected = uiState.cameraFraming == framing
                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = if (selected) appColors.accent else appColors.progressTrack.copy(alpha = 0.7f),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(9.dp))
                                    .clickable { onSelectCameraFraming(framing) }
                                    .testTag("speak_framing_${framing.jsValue}")
                            ) {
                                Text(
                                    text = framing.displayName,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) appColors.onAccent else appColors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                // Floating Japanese character name label inside bottom-left of character box
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = appColors.card.copy(alpha = 0.88f),
                    border = cardBorder,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(12.dp)
                        .testTag("speak_character_floating_name")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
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
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = appColors.textPrimary
                        )
                    }
                }
            }
        }

        // Mic permission prompt card if not granted
        if (uiState.isSupported && !hasAudioPermission) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = appColors.card,
                border = cardBorder,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = speakStrings.micPermissionNeededTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = appColors.textPrimary
                    )
                    Text(
                        text = speakStrings.micPermissionNeededMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = appColors.textMuted
                    )
                    OutlinedButton(
                        onClick = onRequestAudioPermission,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("speak_grant_mic_button")
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null)
                        Spacer(Modifier.size(8.dp))
                        Text(speakStrings.grantMicPermissionButton)
                    }
                }
            }
        }

        // Status indicator & conversation transcript (no mood or emotion labels shown)
        when (uiState.connectionState) {
            SpeakCallConnectionState.Connecting -> {
                Text(
                    text = uiState.statusLabel ?: speakStrings.connectingLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = appColors.textPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            SpeakCallConnectionState.Live -> {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${uiState.speakSettings.conversationMode.shortLabel} • ${formatElapsedSeconds(uiState.elapsedSeconds)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = appColors.accent
                        )
                        val liveActivityLabel = uiState.statusLabel
                        if (!liveActivityLabel.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = appColors.accent.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = liveActivityLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = appColors.accent,
                                    modifier = Modifier
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                        .testTag("speak_status_indicator")
                                )
                            }
                        }
                    }

                    if (uiState.isListeningHold) {
                        Text(
                            text = "Mendengarkan... tekan Done kalau sudah selesai",
                            style = MaterialTheme.typography.bodySmall,
                            color = appColors.accent,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            SpeakCallConnectionState.Error -> {
                Text(
                    text = uiState.errorMessage ?: "Call error",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            SpeakCallConnectionState.Idle -> Unit
        }

        if (uiState.transcripts.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = appColors.card,
                border = cardBorder,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("speak_transcript_card")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Transkrip Percakapan",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = appColors.textMuted
                    )
                    uiState.transcripts.takeLast(6).forEach { entry ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = if (entry.isUser) "Kamu:" else "${activeProfile.name}:",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (entry.isUser) appColors.textPrimary else appColors.accent
                            )
                            Text(
                                text = entry.text,
                                style = MaterialTheme.typography.bodySmall,
                                color = appColors.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // Call Action Controls
        if (!uiState.isSupported) {
            Text(
                text = speakStrings.unsupportedMessage,
                style = MaterialTheme.typography.bodySmall,
                color = appColors.textMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        } else if (!isCallActive) {
            Button(
                onClick = {
                    if (hasAudioPermission) onStartCall() else onRequestAudioPermission()
                },
                enabled = isVrmModelReady,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = appColors.accent,
                    contentColor = appColors.onAccent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("speak_start_call_button")
            ) {
                Icon(Icons.Default.Call, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text(
                    text = if (isVrmModelReady) "Mulai Percakapan" else "Menunggu Karakter VRM...",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
        } else {
            // Only Mute, Listen!/Done, and Stop buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onToggleMute,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("speak_mute_button")
                ) {
                    Icon(
                        imageVector = if (uiState.isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.size(4.dp))
                    Text(
                        text = if (uiState.isMuted) "Unmute" else "Mute",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1
                    )
                }

                Button(
                    onClick = onToggleListen,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (uiState.isListeningHold) MaterialTheme.colorScheme.primary else appColors.progressTrack,
                        contentColor = if (uiState.isListeningHold) appColors.onAccent else appColors.textPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("speak_listen_button")
                ) {
                    Text(
                        text = if (uiState.isListeningHold) "Done" else "Listen!",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }

                Button(
                    onClick = onStopCall,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("speak_end_call_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Stop,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.size(4.dp))
                    Text(
                        text = "Stop",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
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
