package ua.syt0r.kanji.core.speak

import kotlinx.serialization.Serializable

@Serializable
enum class SpeakCharacter(val id: String, val displayName: String, val gender: String) {
    Megumi("megumi", "めぐみっち", "female"),
    Rai("rai", "Rai", "male")
}
