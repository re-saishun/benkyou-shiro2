package ua.syt0r.kanji.core.grammar

import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import ua.syt0r.kanji.presentation.common.ui.stripFuriganaAnnotations

@Serializable
data class ReferenceSentenceTranslation(
    val original: String,
    val translation: String
)

@Serializable
data class ReferenceWordItem(
    val surface: String,
    val baseForm: String = "",
    val reading: String = "",
    val meaning: String = "",
    val explanation: String = "",
    val partOfSpeech: String = "",
    val dictionaryId: Long? = null,
    val fromAppDb: Boolean = false
)

@Serializable
data class ReferenceTranslationEntry(
    val sourceKey: String,
    val fullTranslation: String,
    val sentences: List<ReferenceSentenceTranslation> = emptyList(),
    val words: List<ReferenceWordItem> = emptyList(),
    val targetLanguage: String = "Indonesian",
    val translatedAtEpochMs: Long = 0L
)

enum class ReferenceTranslatePhase(val label: String) {
    Idle(""),
    ScanningDatabase("Scanning DB..."),
    TranslatingSentences("Translating sentences..."),
    TranslatingWords("Analyzing words..."),
    Done("Done")
}

object ReferenceTranslationHelper {

    private val historyJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private const val MAX_HISTORY_ENTRIES = 120

    fun sourceKeyFor(rawReference: String): String {
        val normalized = rawReference
            .stripFuriganaAnnotations()
            .replace(Regex("""\s+"""), " ")
            .trim()
        // Combine length + dual rolling hashes to avoid collisions cleanly across platforms
        var h1 = 1125899906842597L
        var h2 = -3750763034362895579L
        for (ch in normalized) {
            h1 = 31L * h1 + ch.code
            h2 = (h2 xor ch.code.toLong()) * 1099511628211L
        }
        return "${normalized.length}_${h1.toULong().toString(16)}_${h2.toULong().toString(16)}"
    }

    /**
     * Splits Japanese/mixed reference text into sentences at sentence-ending punctuation
     * (`。`, `！`, `？`, `!`, `?`, or newline) while keeping inline furigana intact.
     */
    fun splitSentences(rawText: String): List<String> {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return emptyList()

        val result = mutableListOf<String>()
        val buf = StringBuilder()
        var i = 0
        var insideBracket = 0
        var insideBrace = 0
        var insideTag = false

        while (i < trimmed.length) {
            val ch = trimmed[i]
            when (ch) {
                '[' -> insideBracket++
                ']' -> if (insideBracket > 0) insideBracket--
                '{' -> insideBrace++
                '}' -> if (insideBrace > 0) insideBrace--
                '<' -> insideTag = true
                '>' -> insideTag = false
            }

            if (ch == '\n' && insideBracket == 0 && insideBrace == 0 && !insideTag) {
                val sentence = buf.toString().trim()
                if (sentence.isNotEmpty()) result.add(sentence)
                buf.setLength(0)
                i++
                continue
            }

            buf.append(ch)

            val isDelimiter = (ch == '。' || ch == '！' || ch == '？' || ch == '!' || ch == '?') &&
                insideBracket == 0 && insideBrace == 0 && !insideTag
            if (isDelimiter) {
                // Consume consecutive closing quotes/punctuation like 」。 or ！？
                while (i + 1 < trimmed.length) {
                    val next = trimmed[i + 1]
                    if (next == '。' || next == '！' || next == '？' || next == '!' || next == '?' ||
                        next == '」' || next == '』' || next == '）' || next == ')'
                    ) {
                        buf.append(next)
                        i++
                    } else {
                        break
                    }
                }
                val sentence = buf.toString().trim()
                if (sentence.isNotEmpty()) result.add(sentence)
                buf.setLength(0)
            }
            i++
        }

        val tail = buf.toString().trim()
        if (tail.isNotEmpty()) result.add(tail)
        return result
    }

    /**
     * Extracts candidate Japanese terms (kanji compounds, kanji+okurigana prefixes, and katakana runs)
     * from clean Japanese text so we can scan the app dictionary DB first before asking AI.
     */
    fun extractCandidateTerms(cleanText: String): List<String> {
        val candidates = linkedSetOf<String>()
        val regex = Regex("""([\u4E00-\u9FFF\u3400-\u4DBF々ヶヵ〇〆]+[\u3040-\u309F]{0,3}|[\u30A0-\u30FFー]{2,})""")
        for (match in regex.findAll(cleanText)) {
            val raw = match.value.trim()
            if (raw.length >= 2) candidates.add(raw)
            val kanjiOnly = raw.takeWhile { it.isKanjiChar() }
            if (kanjiOnly.isNotEmpty()) candidates.add(kanjiOnly)
            // Also try stripping trailing common particles/okurigana lengths for better DB hits
            if (raw.length > kanjiOnly.length && kanjiOnly.isNotEmpty()) {
                for (end in raw.length - 1 downTo kanjiOnly.length + 1) {
                    candidates.add(raw.substring(0, end))
                }
            }
        }
        return candidates.toList()
    }

    private fun Char.isKanjiChar(): Boolean {
        val c = code
        return c in 0x4E00..0x9FFF || c in 0x3400..0x4DBF ||
            this == '々' || this == 'ヶ' || this == 'ヵ' || this == '〇' || this == '〆'
    }

    fun decodeHistory(rawJson: String): Map<String, ReferenceTranslationEntry> {
        if (rawJson.isBlank()) return emptyMap()
        return runCatching {
            historyJson.decodeFromString<List<ReferenceTranslationEntry>>(rawJson)
                .associateBy { it.sourceKey }
        }.getOrDefault(emptyMap())
    }

    fun encodeHistory(map: Map<String, ReferenceTranslationEntry>): String {
        val trimmed = map.values
            .sortedByDescending { it.translatedAtEpochMs }
            .take(MAX_HISTORY_ENTRIES)
        return historyJson.encodeToString(trimmed)
    }
}
