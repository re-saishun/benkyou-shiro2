package ua.syt0r.kanji.presentation.screen.main.screen.practice_grammar.data

import kotlinx.serialization.Serializable
import ua.syt0r.kanji.presentation.common.ScreenGrammarPracticeType
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeConfigurationCard

@Serializable
enum class GrammarReadMode {
    Flashcard,
    Notebook
}

@Serializable
data class GrammarPracticeScreenConfiguration(
    val cards: List<Card>,
    val practiceType: ScreenGrammarPracticeType,
    val readMode: GrammarReadMode = GrammarReadMode.Notebook,
    val deckId: Long? = null,
    val isReplay: Boolean = false,
    val contentType: String = "grammar",
    val deckTitle: String = "",
    val creatorName: String = "",
    val isShared: Boolean = false
) {

    @Serializable
    data class Card(
        val itemKey: String,
        val deckId: Long
    ) : PracticeConfigurationCard

}
