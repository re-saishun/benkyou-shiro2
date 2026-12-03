package ua.syt0r.kanji.presentation.screen.main.screen.home.screen.speak

import kotlinx.coroutines.flow.StateFlow
import ua.syt0r.kanji.core.speak.CharacterTrait
import ua.syt0r.kanji.core.speak.CharacterVoicePreset
import ua.syt0r.kanji.core.speak.CorrectionFrequency
import ua.syt0r.kanji.core.speak.Formality
import ua.syt0r.kanji.core.speak.GroqModelOption
import ua.syt0r.kanji.core.speak.KokoroModelState
import ua.syt0r.kanji.core.speak.SpeakCallConnectionState
import ua.syt0r.kanji.core.speak.SpeakCameraFraming
import ua.syt0r.kanji.core.speak.SpeakCharacter
import ua.syt0r.kanji.core.speak.SpeakConversationMode
import ua.syt0r.kanji.core.speak.SpeakSettingsData
import ua.syt0r.kanji.core.speak.SpeakTranscriptMessage
import ua.syt0r.kanji.core.speak.VrmManagerState

enum class SpeakLevel(val label: String, val levelName: String) {
    N5("N5", "Pemula"),
    N4("N4", "Dasar"),
    N3("N3", "Menengah"),
    N2("N2", "Mahir"),
    N1("N1", "Fasih")
}

data class SpeakUiState(
    val isSupported: Boolean = true,
    val connectionState: SpeakCallConnectionState = SpeakCallConnectionState.Idle,
    val isMuted: Boolean = false,
    val isListeningHold: Boolean = false,
    val errorMessage: String? = null,
    val selectedLevel: SpeakLevel = SpeakLevel.N4,
    val selectedCharacter: SpeakCharacter = SpeakCharacter.Megumi,
    val cameraFraming: SpeakCameraFraming = SpeakCameraFraming.WaistUp,
    val elapsedSeconds: Int = 0,
    val vrmManagerState: VrmManagerState = VrmManagerState(),
    val kokoroModelState: KokoroModelState = KokoroModelState(),
    val isVrmRendererReady: Boolean = false,
    val rendererError: String? = null,
    val speakSettings: SpeakSettingsData = SpeakSettingsData(),
    val audioVolume: Float = 0f,
    val isSpeaking: Boolean = false,
    val detectedEmotion: String = "neutral",
    val currentMood: Int = 0,
    val statusLabel: String? = null,
    val transcripts: List<SpeakTranscriptMessage> = emptyList()
)

interface SpeakScreenContract {

    interface ViewModel {
        val state: StateFlow<SpeakUiState>
        fun selectLevel(level: SpeakLevel)
        fun selectCharacter(character: SpeakCharacter)
        fun selectCameraFraming(framing: SpeakCameraFraming)
        fun selectConversationMode(mode: SpeakConversationMode)
        fun checkVrmModels()
        fun downloadMissingVrmModels()
        fun retryActiveVrmModel()
        fun deleteDownloadedModels()
        fun downloadKokoroModel()
        fun deleteKokoroModel()
        fun onVrmRendererReady()
        fun onVrmRendererError(message: String)
        fun startCall()
        fun stopCall()
        fun toggleMute()
        fun setListenHold(hold: Boolean)

        // Character profile & personality
        fun updateCharacterName(character: SpeakCharacter, name: String)
        fun toggleCharacterTrait(character: SpeakCharacter, trait: CharacterTrait)
        fun updateTalkativeness(character: SpeakCharacter, value: Float)
        fun updateFormality(character: SpeakCharacter, formality: Formality)
        fun updateCorrectionFrequency(character: SpeakCharacter, frequency: CorrectionFrequency)
        fun updateVoice(character: SpeakCharacter, voice: String)
        fun updateVoicePreset(character: SpeakCharacter, preset: CharacterVoicePreset)
        fun resetCharacterProfile(character: SpeakCharacter)

        // Memory management
        fun toggleMemory(enabled: Boolean)
        fun addMemoryFact(category: String, value: String)
        fun deleteMemoryFact(id: String)
        fun clearAllMemories()

        // Custom API & Groq settings
        fun updateCustomApi(url: String, key: String)
        fun updateGroqSettings(apiKey: String, model: GroqModelOption)
    }

}
