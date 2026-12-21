package ua.syt0r.kanji.core.deck_organization

import kotlinx.serialization.Serializable

object DeckScope {
    const val LETTERS = "letters"
    const val VOCAB = "vocab"
    const val LEARN_GENERAL = "learn_general"
    const val LEARN_GRAMMAR = "learn_grammar"
    const val LEARN_CULTURE = "learn_culture"

    fun allLearnScopes(): List<String> = listOf(LEARN_GENERAL, LEARN_GRAMMAR, LEARN_CULTURE)
}

@Serializable
data class DeckAccordionGroup(
    val id: String,
    val scope: String,
    val title: String,
    val deckIds: List<Long>,
    val isArchived: Boolean = false,
    val creator: String = "",
    val isShared: Boolean = false,
    val createdAtMillis: Long = 0L
)

@Serializable
data class DeckExtraMetadata(
    val contentType: String = "",
    val creator: String = "",
    val isShared: Boolean = false
)

@Serializable
data class DeckOrganizationSnapshot(
    val groups: List<DeckAccordionGroup> = emptyList(),
    val archivedDecks: Map<String, List<Long>> = emptyMap(),
    val deckMetadata: Map<String, DeckExtraMetadata> = emptyMap()
)

fun deckMetaKey(scope: String, deckId: Long): String = "$scope:$deckId"
