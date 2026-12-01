package ua.syt0r.kanji.core.speak

import kotlinx.serialization.Serializable

@Serializable
enum class SpeakCharacter(
    val id: String,
    val displayName: String,
    val japaneseName: String,
    val gender: String
) {
    Megumi("megumi", "めぐみっち", "めぐみっち", "female"),
    Rai("rai", "Rai", "ライ", "male")
}
