package ua.syt0r.kanji.core.speak

import kotlinx.serialization.Serializable

@Serializable
enum class SpeakCameraFraming(val displayName: String, val jsValue: String) {
    Bust("Sedada", "bust"),
    WaistUp("Pundak-Perut", "waist"),
    FullBody("Seluruh Badan", "full")
}

@Serializable
enum class SpeakConversationMode(val displayName: String, val shortLabel: String) {
    LiveGemini("Mode Live (Gemini Optimal)", "Live (Gemini)"),
    HybridGroq("Mode Hybrid Cepat (Groq)", "Hybrid (Groq)")
}

@Serializable
enum class GroqModelOption(val modelId: String, val label: String, val description: String) {
    Qwen3_27B(
        modelId = "qwen/qwen3.8-27b",
        label = "qwen/qwen3.8-27b",
        description = "Default — bahasa Jepang paling natural & cerdas"
    ),
    GptOss20B(
        modelId = "openai/gpt-oss-20b",
        label = "openai/gpt-oss-20b",
        description = "Super cepat ~1000 tps — respons paling instan"
    ),
    GptOss120B(
        modelId = "openai/gpt-oss-120b",
        label = "openai/gpt-oss-120b",
        description = "Model besar untuk topik obrolan kompleks"
    )
}

@Serializable
enum class CharacterVoicePreset(
    val presetId: String,
    val displayName: String,
    val geminiVoiceName: String,
    val voiceSummary: String,
    val isFemale: Boolean,
    val archetype: String,
    val speechStyle: String,
    val ttsPitch: Float,
    val ttsRate: Float
) {
    FEMALE_1_GENKI(
        presetId = "FEMALE_1_GENKI",
        displayName = "Genki Kouhai",
        geminiVoiceName = "Leda",
        voiceSummary = "Leda • Youthful & Bright",
        isFemale = true,
        archetype = "Cute, energetic, cheerful anime girl / kouhai",
        speechStyle = "Fast, lively, uses cute fillers (\"えっと\", \"あのね！\", \"わあ！\"), bright intonation, and frequent soft giggles.",
        ttsPitch = 1.20f,
        ttsRate = 1.10f
    ),
    FEMALE_2_HEROIN(
        presetId = "FEMALE_2_HEROIN",
        displayName = "Warm Heroine",
        geminiVoiceName = "Zephyr",
        voiceSummary = "Zephyr • Warm & Expressive",
        isFemale = true,
        archetype = "Kind, friendly, caring main heroine / classmate",
        speechStyle = "Warm, natural conversational Japanese, empathetic reactions, gentle laughs, and sincere tone.",
        ttsPitch = 1.08f,
        ttsRate = 1.02f
    ),
    FEMALE_3_ONEESAN(
        presetId = "FEMALE_3_ONEESAN",
        displayName = "Gentle Onee-san",
        geminiVoiceName = "Aoede",
        voiceSummary = "Aoede • Breezy & Gentle",
        isFemale = true,
        archetype = "Calm, mature, affectionate big-sister (onee-san) or gentle shrine maiden",
        speechStyle = "Soft, soothing, slightly slower pacing, uses comforting phrases (\"あらあら\", \"ふふっ\", \"大丈夫だよ\"), and warm sighs.",
        ttsPitch = 0.98f,
        ttsRate = 0.93f
    ),
    FEMALE_4_TSUNDERE(
        presetId = "FEMALE_4_TSUNDERE",
        displayName = "Sharp Tsundere",
        geminiVoiceName = "Kore",
        voiceSummary = "Kore • Firm & Sharp",
        isFemale = true,
        archetype = "Proud, sharp-tongued tsundere or cool student council president (kuudere)",
        speechStyle = "Crisp, firm, slightly defensive yet caring underneath, uses phrases (\"べ、別に…\", \"もう！\", \"仕方ないわね\"), and dramatic pauses/sighs.",
        ttsPitch = 1.12f,
        ttsRate = 1.05f
    ),
    MALE_1_SHONEN(
        presetId = "MALE_1_SHONEN",
        displayName = "Lively Shonen",
        geminiVoiceName = "Puck",
        voiceSummary = "Puck • Upbeat & Lively",
        isFemale = false,
        archetype = "Energetic, friendly, optimistic shonen protagonist / best friend",
        speechStyle = "Casual, enthusiastic (tameguchi), uses lively particles (\"だよな！\", \"マジか！\", \"よっしゃ！\"), and upbeat laughs.",
        ttsPitch = 0.98f,
        ttsRate = 1.08f
    ),
    MALE_2_PASSION(
        presetId = "MALE_2_PASSION",
        displayName = "Passion Rival",
        geminiVoiceName = "Fenrir",
        voiceSummary = "Fenrir • Excitable & Raw",
        isFemale = false,
        archetype = "Hot-blooded, emotional, fiercely loyal rival or action hero",
        speechStyle = "Intense, dynamic volume shifts, slightly rough/passionate delivery, uses strong expressions (\"くそっ\", \"すごいぞ！\", \"任せろ！\").",
        ttsPitch = 0.92f,
        ttsRate = 1.10f
    ),
    MALE_3_COOL(
        presetId = "MALE_3_COOL",
        displayName = "Cool Senpai",
        geminiVoiceName = "Orus",
        voiceSummary = "Orus • Firm & Deep",
        isFemale = false,
        archetype = "Cool, composed, charismatic senpai or quiet genius",
        speechStyle = "Low, relaxed, confident, economical with words, uses subtle chuckles and calm pauses (\"まあな\", \"悪くない\", \"ふっ\").",
        ttsPitch = 0.80f,
        ttsRate = 0.93f
    ),
    MALE_4_GENTLEMAN(
        presetId = "MALE_4_GENTLEMAN",
        displayName = "Gentleman Butler",
        geminiVoiceName = "Charon",
        voiceSummary = "Charon • Informative & Smooth",
        isFemale = false,
        archetype = "Polite, wise, refined butler, teacher, or older strategist",
        speechStyle = "Polite keigo or refined conversational Japanese, steady rhythm, warm and trustworthy (\"そうですね\", \"なるほど\", \"お任せください\").",
        ttsPitch = 0.84f,
        ttsRate = 0.96f
    );

    companion object {
        fun fromVoiceName(voiceName: String, character: SpeakCharacter): CharacterVoicePreset {
            return entries.firstOrNull {
                it.geminiVoiceName.equals(voiceName, ignoreCase = true) ||
                    it.presetId.equals(voiceName, ignoreCase = true)
            } ?: defaultFor(character)
        }

        fun defaultFor(character: SpeakCharacter): CharacterVoicePreset = when (character) {
            SpeakCharacter.Megumi -> FEMALE_1_GENKI
            SpeakCharacter.Rai -> MALE_3_COOL
        }
    }
}

@Serializable
data class SpeakTranscriptMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val secondaryText: String? = null
)

@Serializable
enum class CharacterTrait(val displayName: String) {
    Cheerful("Cheerful"),
    Calm("Calm"),
    Patient("Patient"),
    Playful("Playful"),
    Serious("Serious"),
    Shy("Shy")
}

@Serializable
enum class Formality(val displayName: String) {
    Casual("Casual (ため口)"),
    Polite("Polite (丁寧語)")
}

@Serializable
enum class CorrectionFrequency(val displayName: String) {
    Rarely("Jarang"),
    Balanced("Sedang"),
    Always("Sering")
}

@Serializable
data class CharacterProfile(
    val characterId: String,
    val name: String,
    val voicePreset: CharacterVoicePreset = CharacterVoicePreset.FEMALE_1_GENKI,
    val selectedVoice: String = voicePreset.geminiVoiceName,
    val traits: List<CharacterTrait> = listOf(CharacterTrait.Cheerful, CharacterTrait.Patient),
    val talkativeness: Float = 0.5f,
    val formality: Formality = Formality.Casual,
    val correctionFrequency: CorrectionFrequency = CorrectionFrequency.Balanced,
    val mood: Int = 0 // -10 to 10
) {
    companion object {
        fun defaultFor(character: SpeakCharacter): CharacterProfile = when (character) {
            SpeakCharacter.Megumi -> CharacterProfile(
                characterId = character.id,
                name = character.displayName,
                voicePreset = CharacterVoicePreset.FEMALE_1_GENKI,
                selectedVoice = CharacterVoicePreset.FEMALE_1_GENKI.geminiVoiceName,
                traits = listOf(CharacterTrait.Cheerful, CharacterTrait.Patient),
                talkativeness = 0.6f,
                formality = Formality.Casual,
                correctionFrequency = CorrectionFrequency.Balanced,
                mood = 0
            )
            SpeakCharacter.Rai -> CharacterProfile(
                characterId = character.id,
                name = character.displayName,
                voicePreset = CharacterVoicePreset.MALE_3_COOL,
                selectedVoice = CharacterVoicePreset.MALE_3_COOL.geminiVoiceName,
                traits = listOf(CharacterTrait.Calm, CharacterTrait.Patient),
                talkativeness = 0.5f,
                formality = Formality.Polite,
                correctionFrequency = CorrectionFrequency.Balanced,
                mood = 0
            )
        }
    }
}

@Serializable
data class MemoryFact(
    val id: String,
    val category: String, // "Name", "JLPT Level", "Hobby", "Goal", "Repeated Mistake", "Preference"
    val value: String
)

@Serializable
data class SpeakSettingsData(
    val selectedCharacter: SpeakCharacter = SpeakCharacter.Megumi,
    val selectedLevelName: String = "N4",
    val cameraFraming: SpeakCameraFraming = SpeakCameraFraming.WaistUp,
    val conversationMode: SpeakConversationMode = SpeakConversationMode.LiveGemini,
    val memoryEnabled: Boolean = true,
    val megumiProfile: CharacterProfile = CharacterProfile.defaultFor(SpeakCharacter.Megumi),
    val raiProfile: CharacterProfile = CharacterProfile.defaultFor(SpeakCharacter.Rai),
    val facts: List<MemoryFact> = emptyList(),
    val customApiUrl: String = "",
    val customApiKey: String = "",
    val groqApiKey: String = "",
    val groqModel: GroqModelOption = GroqModelOption.Qwen3_27B
)
