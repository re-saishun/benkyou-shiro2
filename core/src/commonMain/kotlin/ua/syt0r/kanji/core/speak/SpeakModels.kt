package ua.syt0r.kanji.core.speak

import kotlinx.serialization.Serializable

@Serializable
enum class SpeakCameraFraming(val displayName: String, val jsValue: String) {
    Bust("Sedada", "bust"),
    WaistUp("Pundak-Perut", "waist"),
    FullBody("Seluruh Badan", "full")
}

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
    val selectedVoice: String,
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
                selectedVoice = "Aoede",
                traits = listOf(CharacterTrait.Cheerful, CharacterTrait.Patient),
                talkativeness = 0.6f,
                formality = Formality.Casual,
                correctionFrequency = CorrectionFrequency.Balanced,
                mood = 0
            )
            SpeakCharacter.Rai -> CharacterProfile(
                characterId = character.id,
                name = character.displayName,
                selectedVoice = "Fenrir",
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
    val category: String, // "Name", "JLPT Level", "Hobby", "Goal", "Repeated Mistake"
    val value: String
)

@Serializable
data class SpeakSettingsData(
    val selectedCharacter: SpeakCharacter = SpeakCharacter.Megumi,
    val selectedLevelName: String = "N4",
    val cameraFraming: SpeakCameraFraming = SpeakCameraFraming.WaistUp,
    val memoryEnabled: Boolean = true,
    val megumiProfile: CharacterProfile = CharacterProfile.defaultFor(SpeakCharacter.Megumi),
    val raiProfile: CharacterProfile = CharacterProfile.defaultFor(SpeakCharacter.Rai),
    val facts: List<MemoryFact> = listOf(
        MemoryFact("1", "Goal", "Lancar percakapan harian bahasa Jepang"),
        MemoryFact("2", "JLPT Level", "N4/N3")
    ),
    val customApiUrl: String = "",
    val customApiKey: String = ""
)
