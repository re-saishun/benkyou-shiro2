package ua.syt0r.kanji.presentation.screen.main.screen.home.screen.speak

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ua.syt0r.kanji.core.speak.CharacterTrait
import ua.syt0r.kanji.core.speak.CorrectionFrequency
import ua.syt0r.kanji.core.speak.Formality
import ua.syt0r.kanji.core.speak.SpeakCallConnectionState
import ua.syt0r.kanji.core.speak.SpeakCharacter
import ua.syt0r.kanji.presentation.common.MultiplatformDialog
import ua.syt0r.kanji.presentation.common.resources.string.resolveString
import ua.syt0r.kanji.presentation.common.theme.appCardBorder
import ua.syt0r.kanji.presentation.common.theme.appColors
import ua.syt0r.kanji.presentation.getMultiplatformViewModel

enum class SpeakSettingsTab(val label: String) {
    Character("Karakter & Level"),
    Memory("Memori"),
    CustomApi("API Kustom"),
    VrmModels("Model VRM")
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
        onDeleteDownloadedModels = viewModel::deleteDownloadedModels,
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
        onReportResponse = viewModel::reportResponse,
        onDismissReport = viewModel::dismissReportMessage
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
    onDeleteDownloadedModels: () -> Unit,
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
    onReportResponse: (String) -> Unit,
    onDismissReport: () -> Unit
) {
    val uiState = state.value
    val appColors = MaterialTheme.appColors
    val speakStrings = resolveString { speak }
    val cardBorder = appCardBorder()

    val isCallActive = uiState.connectionState == SpeakCallConnectionState.Live ||
            uiState.connectionState == SpeakCallConnectionState.Connecting

    KeepScreenOn(enabled = isCallActive)

    var showSpeakSettings by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var selectedSettingsTab by remember { mutableStateOf(SpeakSettingsTab.Character) }

    val activeProfile = when (uiState.selectedCharacter) {
        SpeakCharacter.Megumi -> uiState.speakSettings.megumiProfile
        SpeakCharacter.Rai -> uiState.speakSettings.raiProfile
    }

    // Content Safety Report Modal
    if (showReportDialog) {
        MultiplatformDialog(
            onDismissRequest = { showReportDialog = false },
            title = { Text("Laporkan Percakapan") },
            content = {
                Text(
                    text = "Aplikasi ini dirancang khusus untuk pembelajaran bahasa Jepang yang aman dan ramah bagi semua umur. Apakah respons tutor melanggar kebijakan konten atau tidak pantas?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = appColors.textPrimary
                )
            },
            buttons = {
                TextButton(onClick = { showReportDialog = false }) {
                    Text("Batal")
                }
                Button(
                    onClick = {
                        showReportDialog = false
                        onReportResponse("Percakapan dilaporkan oleh pengguna")
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Kirim Laporan")
                }
            }
        )
    }

    // Speak Settings Modal (Crash-Free, Clean & Organized)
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
                    Text("Pengaturan Speak", fontWeight = FontWeight.Bold)
                }
            },
            content = {
                // Settings Tabs Switcher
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
                                .heightIn(min = 36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { selectedSettingsTab = tab }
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
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                when (selectedSettingsTab) {
                    SpeakSettingsTab.Character -> {
                        // 1. Character Selection
                        Text(
                            text = "Karakter Tutor",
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
                                    label = char.displayName,
                                    selected = selected,
                                    enabled = !isCallActive,
                                    onClick = { onSelectCharacter(char) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        // 2. Editable Name
                        OutlinedTextField(
                            value = activeProfile.name,
                            onValueChange = { onUpdateCharacterName(uiState.selectedCharacter, it) },
                            label = { Text("Nama Panggilan Tutor (Maks 20)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                        )

                        HorizontalDivider(color = appColors.progressTrack, modifier = Modifier.padding(vertical = 6.dp))

                        // 3. Difficulty / JLPT Level Selection (Moved to Settings)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.School, contentDescription = null, tint = appColors.accent, modifier = Modifier.size(18.dp))
                            Text(
                                text = "Tingkat Kesulitan (Difficulty / JLPT)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = appColors.textPrimary
                            )
                        }
                        Text(
                            text = "Menyesuaikan kompleksitas kosakata dan tata bahasa tutor.",
                            style = MaterialTheme.typography.bodySmall,
                            color = appColors.textMuted
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SpeakLevel.entries.forEach { level ->
                                val isSelected = uiState.selectedLevel == level
                                SelectablePill(
                                    label = "${level.label}\n${level.levelName}",
                                    selected = isSelected,
                                    enabled = !isCallActive,
                                    onClick = { onSelectLevel(level) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        HorizontalDivider(color = appColors.progressTrack, modifier = Modifier.padding(vertical = 6.dp))

                        // 4. Formality
                        Text(
                            text = "Gaya Kesopanan Bahasa:",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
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

                        // 5. Correction Frequency
                        Text(
                            text = "Frekuensi Koreksi Kesalahan:",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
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

                        // 6. Traits
                        Text(
                            text = "Sifat & Kepribadian (Maks 3):",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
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

                        // 7. Talkativeness Slider
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Keaktifan Bicara:", style = MaterialTheme.typography.labelMedium)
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

                        // 8. Voice Selection
                        Text(
                            text = "Suara Gemini Live (Prebuilt Voice):",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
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

                        // 9. Reset Profile Button
                        OutlinedButton(
                            onClick = { onResetProfile(uiState.selectedCharacter) },
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                        ) {
                            Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Reset Karakter ke Default")
                        }
                    }

                    SpeakSettingsTab.Memory -> {
                        // Memory toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Aktifkan Memori Tutor", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text("Mengingat nama, level, dan target belajar di percakapan berikutnya.", style = MaterialTheme.typography.bodySmall, color = appColors.textMuted)
                            }
                            Switch(
                                checked = uiState.speakSettings.memoryEnabled,
                                onCheckedChange = onToggleMemory
                            )
                        }

                        HorizontalDivider(color = appColors.progressTrack, modifier = Modifier.padding(vertical = 8.dp))

                        Text("Daftar Fakta Tersimpan:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        if (uiState.speakSettings.facts.isEmpty()) {
                            Text(
                                "Belum ada fakta profil tersimpan.",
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
                                            Text(fact.category, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = appColors.accent)
                                            Text(fact.value, style = MaterialTheme.typography.bodySmall, color = appColors.textPrimary)
                                        }
                                        IconButton(
                                            onClick = { onDeleteMemoryFact(fact.id) },
                                            modifier = Modifier.size(32.dp)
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

                        // Add Fact Row
                        var newFactValue by remember { mutableStateOf("") }
                        var newFactCategory by remember { mutableStateOf("Goal") }

                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("Goal", "JLPT Level", "Hobby", "Name").forEach { cat ->
                                val isCat = newFactCategory == cat
                                SelectablePill(
                                    label = cat,
                                    selected = isCat,
                                    enabled = true,
                                    onClick = { newFactCategory = cat },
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
                                placeholder = { Text("Contoh: Target lulus N3 tahun ini") },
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
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        }

                        if (uiState.speakSettings.facts.isNotEmpty()) {
                            TextButton(
                                onClick = onClearAllMemories,
                                modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                            ) {
                                Text("Hapus Semua Memori", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }

                    SpeakSettingsTab.CustomApi -> {
                        Text("Konfigurasi API / Token Sendiri", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "Jika kamu memiliki Google Gemini API Key sendiri atau backend WebSocket custom, masukkan di sini agar tidak tergantung pada server pengembang.",
                            style = MaterialTheme.typography.bodySmall,
                            color = appColors.textMuted
                        )

                        var tempUrl by remember(uiState.speakSettings.customApiUrl) { mutableStateOf(uiState.speakSettings.customApiUrl) }
                        var tempKey by remember(uiState.speakSettings.customApiKey) { mutableStateOf(uiState.speakSettings.customApiKey) }

                        OutlinedTextField(
                            value = tempUrl,
                            onValueChange = {
                                tempUrl = it
                                onUpdateCustomApi(it, tempKey)
                            },
                            label = { Text("Custom Endpoint / Token URL (Opsional)") },
                            placeholder = { Text("https://... atau wss://...") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                        )

                        OutlinedTextField(
                            value = tempKey,
                            onValueChange = {
                                tempKey = it
                                onUpdateCustomApi(tempUrl, it)
                            },
                            label = { Text("Gemini API Key Sendiri (AIza...)") },
                            placeholder = { Text("Masukkan API key Gemini Anda") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                        )

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = appColors.card,
                            border = cardBorder,
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                        ) {
                            Text(
                                text = "💡 Info: Jika diisi Gemini API Key (AIza...), panggilan suara akan tersambung langsung ke WebSocket Google Gemini Live tanpa perlu server Supabase.",
                                style = MaterialTheme.typography.bodySmall,
                                color = appColors.accent,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    SpeakSettingsTab.VrmModels -> {
                        Text("Penyimpanan & Cache Model VRM", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = appColors.card,
                            border = cardBorder,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("Lokasi Penyimpanan File:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                Text("📁 Internal App Files: context.filesDir/vrm/", style = MaterialTheme.typography.bodySmall, color = appColors.accent)
                                Text("• Model 'めぐみっち': megumi.vrm\n• Model 'Rai': rai.vrm", style = MaterialTheme.typography.bodySmall, color = appColors.textPrimary)
                                HorizontalDivider(color = appColors.progressTrack)
                                Text("Keamanan Link Private Repo:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                Text("Link dan token repo privat disimpan secara rahasia di Supabase Edge Function Secrets (bukan di APK). Edge function yang men-stream file secara aman ke aplikasi.", style = MaterialTheme.typography.bodySmall, color = appColors.textMuted)
                            }
                        }

                        Text(
                            text = uiState.downloadedModelStatus ?: "Model VRM siap digunakan di perangkat",
                            style = MaterialTheme.typography.bodySmall,
                            color = appColors.textMuted,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )

                        OutlinedButton(
                            onClick = onDeleteDownloadedModels,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                        ) {
                            Text("Hapus Cache Model VRM")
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
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = speakStrings.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = appColors.textPrimary
                )
                Text(
                    text = "Mari biasakan ngomong bahasa Jepang",
                    style = MaterialTheme.typography.bodyMedium,
                    color = appColors.textMuted
                )
            }

            IconButton(
                onClick = { showSpeakSettings = true },
                modifier = Modifier.testTag("speak_settings_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Tune,
                    contentDescription = "Speak Settings",
                    tint = appColors.textPrimary
                )
            }
        }

        // Active Tutor & Difficulty Summary Card
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = appColors.card,
            border = cardBorder,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showSpeakSettings = true }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = activeProfile.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = appColors.textPrimary
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = appColors.accent.copy(alpha = 0.15f)
                        ) {
                            Text(
                                text = "${uiState.selectedLevel.label} (${uiState.selectedLevel.levelName})",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = appColors.accent,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = "Suara: ${activeProfile.selectedVoice} • ${activeProfile.formality.displayName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = appColors.textMuted
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = appColors.progressTrack
                ) {
                    Text(
                        text = "Atur",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = appColors.textPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Safety report banner feedback
        uiState.reportSubmittedMessage?.let { msg ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = appColors.card,
                border = cardBorder,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = appColors.accent,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onDismissReport) {
                        Text("OK")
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

        // Live Voice Call Hero Card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = appColors.card,
            border = cardBorder,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                val infiniteTransition = rememberInfiniteTransition(label = "voice_orb")
                val idlePulseScale by infiniteTransition.animateFloat(
                    initialValue = 1f,
                    targetValue = if (uiState.connectionState == SpeakCallConnectionState.Live) 1.15f else 1.05f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 900),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "pulse_scale"
                )

                // Dynamic lip-sync scale responding to live audio volume RMS
                val dynamicPulseScale = if (uiState.connectionState == SpeakCallConnectionState.Live && uiState.isSpeaking) {
                    1.05f + (uiState.audioVolume * 0.45f).coerceIn(0f, 0.45f)
                } else {
                    idlePulseScale
                }

                val orbContainerColor by animateColorAsState(
                    targetValue = when (uiState.connectionState) {
                        SpeakCallConnectionState.Live -> appColors.accent
                        SpeakCallConnectionState.Connecting -> appColors.progressTrack
                        SpeakCallConnectionState.Error -> MaterialTheme.colorScheme.errorContainer
                        SpeakCallConnectionState.Idle -> appColors.progressTrack
                    },
                    label = "orb_color"
                )

                val orbContentColor = when (uiState.connectionState) {
                    SpeakCallConnectionState.Live -> appColors.onAccent
                    SpeakCallConnectionState.Error -> MaterialTheme.colorScheme.onErrorContainer
                    else -> appColors.accent
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(116.dp)
                ) {
                    if (isCallActive) {
                        Box(
                            modifier = Modifier
                                .size(112.dp)
                                .scale(dynamicPulseScale)
                                .clip(CircleShape)
                                .background(appColors.accent.copy(alpha = if (uiState.isSpeaking) 0.28f else 0.16f))
                        )
                    }

                    Surface(
                        shape = CircleShape,
                        color = orbContainerColor,
                        modifier = Modifier.size(88.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            when (uiState.connectionState) {
                                SpeakCallConnectionState.Connecting -> {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(32.dp),
                                        color = appColors.accent,
                                        strokeWidth = 3.dp
                                    )
                                }

                                SpeakCallConnectionState.Live -> {
                                    Icon(
                                        imageVector = if (uiState.isMuted) Icons.Default.MicOff else Icons.Default.GraphicEq,
                                        contentDescription = speakStrings.liveStatusLabel,
                                        tint = orbContentColor,
                                        modifier = Modifier.size(36.dp)
                                    )
                                }

                                else -> {
                                    Icon(
                                        imageVector = Icons.Outlined.RecordVoiceOver,
                                        contentDescription = speakStrings.title,
                                        tint = orbContentColor,
                                        modifier = Modifier.size(36.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Detected Emotion & Speaking Indicator
                if (uiState.connectionState == SpeakCallConnectionState.Live) {
                    val emotionLabel = when (uiState.detectedEmotion.lowercase()) {
                        "happy" -> "😊 Senang"
                        "thinking" -> "🤔 Berpikir"
                        "surprised" -> "😮 Terkejut"
                        "encouraging" -> "🌟 Menyemangati"
                        else -> "🙂 Ramah"
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = appColors.accent.copy(alpha = 0.12f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (uiState.isSpeaking) {
                                Icon(Icons.Default.VolumeUp, contentDescription = null, tint = appColors.accent, modifier = Modifier.size(14.dp))
                            }
                            Text(
                                text = if (uiState.isSpeaking) "Tutor Bicara • $emotionLabel" else emotionLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = appColors.accent
                            )
                        }
                    }
                }

                // Status & Timer
                when (uiState.connectionState) {
                    SpeakCallConnectionState.Connecting -> {
                        Text(
                            text = speakStrings.connectingLabel,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = appColors.textPrimary
                        )
                    }

                    SpeakCallConnectionState.Live -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "${speakStrings.liveStatusLabel} • ${formatElapsedSeconds(uiState.elapsedSeconds)}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = appColors.accent
                            )
                            if (uiState.isListeningHold) {
                                Text(
                                    text = "Mendengarkan... tekan Done kalau sudah selesai",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = appColors.accent,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    SpeakCallConnectionState.Error -> {
                        Text(
                            text = uiState.errorMessage ?: "Call error",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center
                        )
                    }

                    SpeakCallConnectionState.Idle -> {
                        Text(
                            text = speakStrings.liveCallTips,
                            style = MaterialTheme.typography.bodySmall,
                            color = appColors.textMuted,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                if (!uiState.isSupported) {
                    Text(
                        text = speakStrings.unsupportedMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = appColors.textMuted,
                        textAlign = TextAlign.Center
                    )
                } else if (!isCallActive) {
                    Button(
                        onClick = {
                            if (hasAudioPermission) onStartCall() else onRequestAudioPermission()
                        },
                        shape = RoundedCornerShape(12.dp),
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
                            text = "Mulai Percakapan (${activeProfile.name})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                } else {
                    // Call Controls in required order: 1. Mute, 2. Listen!/Done, 3. End
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // 1. Mute
                        OutlinedButton(
                            onClick = onToggleMute,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("speak_mute_button")
                        ) {
                            Icon(
                                imageVector = if (uiState.isMuted) Icons.Default.Mic else Icons.Default.MicOff,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.size(4.dp))
                            Text(
                                text = if (uiState.isMuted) "Unmute" else "Mute",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }

                        // 2. Listen! / Done
                        Button(
                            onClick = onToggleListen,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (uiState.isListeningHold) MaterialTheme.colorScheme.primary else appColors.progressTrack,
                                contentColor = if (uiState.isListeningHold) appColors.onAccent else appColors.textPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("speak_listen_button")
                        ) {
                            Text(
                                text = if (uiState.isListeningHold) "Done" else "Listen!",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        // 3. End Call
                        Button(
                            onClick = onStopCall,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("speak_end_call_button")
                        ) {
                            Icon(
                                Icons.Default.CallEnd,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.size(4.dp))
                            Text(
                                text = "End",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }

                    // Report response button
                    OutlinedButton(
                        onClick = { showReportDialog = true },
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("speak_report_button")
                    ) {
                        Icon(Icons.Default.ReportProblem, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("Laporkan Percakapan", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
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
