package ua.syt0r.kanji.presentation.screen.main.screen.home.screen.speak

import kotlinx.coroutines.flow.StateFlow
import ua.syt0r.kanji.core.speak.SpeakCharacter
import ua.syt0r.kanji.core.speak.SpeakCallConnectionState

enum class SpeakTopic {
    FreeTalk,
    CafeOrder,
    ConvenienceStore,
    StationTravel,
    SelfIntro,
    Custom
}

enum class SpeakLevel(val label: String, val levelName: String) {
    N5("N5", "Pemula"),
    N4("N4", "Dasar"),
    N3("N3", "Menengah"),
    N2("N2", "Mahir"),
    N1("N1", "Fasih")
}

data class SpeakStarterPhrase(
    val japanese: String,
    val reading: String,
    val translation: String
)

data class SpeakUiState(
    val isSupported: Boolean = true,
    val connectionState: SpeakCallConnectionState = SpeakCallConnectionState.Idle,
    val isMuted: Boolean = false,
    val isListeningHold: Boolean = false,
    val errorMessage: String? = null,
    val selectedTopic: SpeakTopic = SpeakTopic.FreeTalk,
    val selectedLevel: SpeakLevel = SpeakLevel.N4,
    val selectedCharacter: SpeakCharacter = SpeakCharacter.Megumi,
    val customPrompt: String = "",
    val elapsedSeconds: Int = 0,
    val isDownloadingModel: Boolean = false,
    val modelDownloadProgress: Float = 0f,
    val downloadedModelStatus: String? = null,
    val speakSettings: ua.syt0r.kanji.core.speak.SpeakSettingsData = ua.syt0r.kanji.core.speak.SpeakSettingsData(),
    val audioVolume: Float = 0f,
    val isSpeaking: Boolean = false,
    val detectedEmotion: String = "neutral",
    val reportSubmittedMessage: String? = null
)

interface SpeakScreenContract {

    interface ViewModel {
        val state: StateFlow<SpeakUiState>
        fun selectTopic(topic: SpeakTopic)
        fun selectLevel(level: SpeakLevel)
        fun selectCharacter(character: SpeakCharacter)
        fun deleteDownloadedModels()
        fun updateCustomPrompt(prompt: String)
        fun startCall()
        fun stopCall()
        fun toggleMute()
        fun toggleListenHold()

        // Phase 5: Character profile & personality
        fun updateCharacterName(character: SpeakCharacter, name: String)
        fun toggleCharacterTrait(character: SpeakCharacter, trait: ua.syt0r.kanji.core.speak.CharacterTrait)
        fun updateTalkativeness(character: SpeakCharacter, value: Float)
        fun updateFormality(character: SpeakCharacter, formality: ua.syt0r.kanji.core.speak.Formality)
        fun updateCorrectionFrequency(character: SpeakCharacter, frequency: ua.syt0r.kanji.core.speak.CorrectionFrequency)
        fun updateVoice(character: SpeakCharacter, voice: String)
        fun resetCharacterProfile(character: SpeakCharacter)

        // Phase 6: Memory management
        fun toggleMemory(enabled: Boolean)
        fun addMemoryFact(category: String, value: String)
        fun deleteMemoryFact(id: String)
        fun clearAllMemories()

        // Custom API settings
        fun updateCustomApi(url: String, key: String)

        // Content safety reporting
        fun reportResponse(reason: String)
        fun dismissReportMessage()
    }

}
