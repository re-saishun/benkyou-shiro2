package ua.syt0r.kanji.core.learn

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import ua.syt0r.kanji.core.user_data.database.GrammarExample

@Serializable
enum class LearnContentType(
    val apiValue: String,
    val label: String,
    val badge: String,
    val subtitle: String,
    val deckScope: String
) {
    General(
        apiValue = "general",
        label = "General",
        badge = "読",
        subtitle = "Short readings & quick clues with Read, Quiz, and Test",
        deckScope = "learn_general"
    ),
    Grammar(
        apiValue = "grammar",
        label = "Grammar",
        badge = "文",
        subtitle = "Structures, meanings, nuances, and sentence examples",
        deckScope = "learn_grammar"
    ),
    Culture(
        apiValue = "culture",
        label = "Culture",
        badge = "化",
        subtitle = "Real situations, Do's & Don'ts, notes, and examples",
        deckScope = "learn_culture"
    );

    companion object {
        fun fromApiValue(raw: String?): LearnContentType {
            val normalized = raw?.trim()?.lowercase() ?: return Grammar
            return entries.firstOrNull { it.apiValue == normalized } ?: Grammar
        }
    }
}

@Serializable
enum class PackSourceTab(val apiValue: String, val label: String) {
    General("general", "General"),
    Sharing("sharing", "Sharing Deck")
}

/**
 * Structured extra fields for General and Culture Learn points, stored safely
 * inside `grammar_point.nuance` with [META_PREFIX] so existing databases stay
 * fully compatible without schema breaking changes.
 */
@Serializable
data class LearnPointExtras(
    val contentType: String = LearnContentType.Grammar.apiValue,
    val read: String = "",
    val clue: String = "",
    val situation: String = "",
    val dos: List<String> = emptyList(),
    val donts: List<String> = emptyList(),
    val note: String = "",
    val reference: String = ""
) {
    val parsedType: LearnContentType
        get() = LearnContentType.fromApiValue(contentType)

    companion object {
        private const val META_PREFIX = "LEARN_META::"
        private val codec = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

        fun encode(extras: LearnPointExtras): String {
            return META_PREFIX + codec.encodeToString(extras)
        }

        fun decode(rawNuance: String): LearnPointExtras? {
            val markerIdx = rawNuance.indexOf(META_PREFIX)
            if (markerIdx < 0) return null
            val payload = rawNuance.substring(markerIdx + META_PREFIX.length).trim()
            return runCatching { codec.decodeFromString<LearnPointExtras>(payload) }.getOrNull()
        }

        fun plainTextPreview(rawNuance: String): String {
            val decoded = decode(rawNuance) ?: return stripMeta(rawNuance)
            return when (decoded.parsedType) {
                LearnContentType.General -> stripMeta(decoded.clue.ifBlank { decoded.read })
                LearnContentType.Culture -> stripMeta(decoded.situation.ifBlank { decoded.note })
                LearnContentType.Grammar -> stripMeta(decoded.note)
            }
        }

        fun stripMeta(rawText: String): String {
            val markerIdx = rawText.indexOf(META_PREFIX)
            if (markerIdx < 0) return rawText.trim()
            return rawText.substring(0, markerIdx).trim()
        }
    }
}

/**
 * Natural alphanumeric comparator so embedded numbers sort numerically
 * (e.g. "ch.2" comes before "ch.11").
 */
fun compareNatural(a: String, b: String): Int {
    val s1 = a.trim().lowercase()
    val s2 = b.trim().lowercase()
    var i = 0
    var j = 0
    while (i < s1.length && j < s2.length) {
        val c1 = s1[i]
        val c2 = s2[j]
        if (c1.isDigit() && c2.isDigit()) {
            val start1 = i
            while (i < s1.length && s1[i].isDigit()) i++
            val start2 = j
            while (j < s2.length && s2[j].isDigit()) j++

            val num1 = s1.substring(start1, i)
            val num2 = s2.substring(start2, j)
            val sig1 = num1.trimStart('0').ifEmpty { "0" }
            val sig2 = num2.trimStart('0').ifEmpty { "0" }

            if (sig1.length != sig2.length) return sig1.length - sig2.length
            val digitCmp = sig1.compareTo(sig2)
            if (digitCmp != 0) return digitCmp
            if (num1.length != num2.length) return num1.length - num2.length
        } else {
            if (c1 != c2) return c1.compareTo(c2)
            i++
            j++
        }
    }
    return s1.length - s2.length
}

/**
 * Sort priority order for General & Culture urgency tiers (in English)
 * and Grammar JLPT/JFT levels.
 */
fun learnLevelSortRank(level: String, contentType: LearnContentType): Int {
    val normalized = level.trim().lowercase()
    return when (contentType) {
        LearnContentType.Grammar -> when {
            normalized.contains("jft") && normalized.contains("a1") -> 0
            normalized.contains("jft") && normalized.contains("a2") -> 1
            normalized == "n5" || normalized.contains("jlpt n5") -> 2
            normalized == "n4" || normalized.contains("jlpt n4") -> 3
            normalized == "n3" || normalized.contains("jlpt n3") -> 4
            normalized == "n2" || normalized.contains("jlpt n2") -> 5
            normalized == "n1" || normalized.contains("jlpt n1") -> 6
            else -> 99
        }
        LearnContentType.General,
        LearnContentType.Culture -> when {
            normalized.contains("essential") || normalized.contains("must know") || normalized.contains("critical") -> 0
            normalized.contains("very useful") || normalized.contains("high") -> 1
            normalized.contains("recommended") || normalized.contains("good to know") || normalized.contains("useful") -> 2
            normalized.contains("nice to know") || normalized.contains("medium") -> 3
            normalized.contains("optional") || normalized.contains("bonus") || normalized.contains("low") -> 4
            else -> 99
        }
    }
}

@Serializable
data class SharedLearnQuizDto(
    val question: String = "",
    val options: List<String> = emptyList(),
    val correctIndex: Int = 0,
    val explanation: String = ""
)

@Serializable
data class SharedLearnPointDto(
    val key: String = "",
    val title: String = "",
    // Grammar fields
    val structure: String = "",
    val meaning: String = "",
    val nuance: String = "",
    // General fields
    val read: String = "",
    val clue: String = "",
    // Culture fields
    val situation: String = "",
    val dos: List<String> = emptyList(),
    val donts: List<String> = emptyList(),
    val note: String = "",
    val reference: String = "",
    val examples: List<GrammarExample> = emptyList(),
    val quiz: SharedLearnQuizDto? = null
)

@Serializable
data class SharedLearnDeckDto(
    val id: String = "",
    val contentType: String = LearnContentType.Grammar.apiValue,
    val title: String = "",
    val level: String = "",
    val description: String = "",
    val creator: String = "",
    val isShared: Boolean = true,
    val version: Int = 1,
    val points: List<SharedLearnPointDto> = emptyList()
)

@Serializable
data class SharedLearnAccordionDto(
    val schema: String = "benkyou-shiro-learn-accordion-v1",
    val title: String = "",
    val contentType: String = LearnContentType.Grammar.apiValue,
    val creator: String = "",
    val isShared: Boolean = true,
    val decks: List<SharedLearnDeckDto> = emptyList()
)

@Serializable
data class SharedStudyCardDeckDto(
    val id: String = "",
    val type: String = "letters",
    val title: String = "",
    val level: String = "",
    val description: String = "",
    val creator: String = "",
    val isShared: Boolean = true,
    val version: Int = 1,
    val characters: List<String> = emptyList(),
    val words: List<SharedVocabCardDto> = emptyList()
)

@Serializable
data class SharedVocabCardDto(
    val kanjiReading: String? = null,
    val kanaReading: String = "",
    val meaning: String = "",
    val dictionaryId: Long? = null
)

@Serializable
data class SharedStudyAccordionDto(
    val schema: String = "benkyou-shiro-study-accordion-v1",
    val type: String = "letters",
    val title: String = "",
    val creator: String = "",
    val isShared: Boolean = true,
    val decks: List<SharedStudyCardDeckDto> = emptyList()
)
