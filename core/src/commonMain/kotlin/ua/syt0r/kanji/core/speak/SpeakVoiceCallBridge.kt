package ua.syt0r.kanji.core.speak

import kotlinx.coroutines.flow.StateFlow

enum class SpeakCallConnectionState {
    Idle,
    Connecting,
    Live,
    Error
}

data class SpeakVoiceCallStatus(
    val connectionState: SpeakCallConnectionState = SpeakCallConnectionState.Idle,
    val isMuted: Boolean = false,
    val errorMessage: String? = null,
    val audioVolume: Float = 0f,
    val isSpeaking: Boolean = false,
    val detectedEmotion: String = "neutral",
    val currentMood: Int = 0,
    val statusLabel: String? = null,
    val transcripts: List<SpeakTranscriptMessage> = emptyList()
)

interface SpeakVoiceCallBridge {
    val isSupported: Boolean
    val status: StateFlow<SpeakVoiceCallStatus>
    suspend fun startCall(
        mode: SpeakConversationMode = SpeakConversationMode.LiveGemini,
        systemPrompt: String,
        voiceName: String = "Aoede",
        character: SpeakCharacter = SpeakCharacter.Megumi,
        customApiUrl: String = "",
        customApiKey: String = "",
        groqApiKey: String = "",
        groqModelId: String = GroqModelOption.Qwen3_27B.modelId
    )
    suspend fun stopCall()
    suspend fun toggleMute()
    suspend fun setListenHold(hold: Boolean)
    suspend fun interruptPlayback()
}
