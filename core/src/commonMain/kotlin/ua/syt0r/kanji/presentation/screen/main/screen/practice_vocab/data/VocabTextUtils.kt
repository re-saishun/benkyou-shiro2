package ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data

import ua.syt0r.kanji.core.ResolvedVocabCard
import ua.syt0r.kanji.core.japanese.isHiragana
import ua.syt0r.kanji.core.japanese.isKanji
import ua.syt0r.kanji.core.japanese.kanaToRomaji

fun ResolvedVocabCard.effectiveKanaReading(): String {
    if (kanaReading.isNotBlank() && kanaReading.none { it.isKanji() }) {
        return kanaReading
    }
    if (furigana != null) {
        val fromFurigana = furigana.compounds.joinToString("") { it.annotation ?: it.text }
        if (fromFurigana.isNotBlank() && fromFurigana.none { it.isKanji() }) {
            return fromFurigana
        }
    }
    if (!kanjiReading.isNullOrBlank() && kanjiReading.none { it.isKanji() }) {
        return kanjiReading
    }
    return kanaReading.ifBlank { kanjiReading.orEmpty() }
}

fun ResolvedVocabCard.effectiveRomaji(): String {
    return effectiveKanaReading().kanaToRomaji().trim()
}

fun parseMeaningLines(meaning: String): List<String> {
    return meaning
        .split('\n')
        .map { line ->
            line.trim()
                .replace(" ,", ",")
                .replace(Regex("\\s{2,}"), " ")
        }
        .filter { it.isNotEmpty() }
}

private val lowercaseRomajiLineRegex = Regex("^[a-z0-9\\s\\-']+$")

private fun String.normalizeRomajiForMatch(): String {
    return lowercase().replace(Regex("[\\s\\-']+"), "")
}

fun isLeadingRomajiLine(line: String, romaji: String? = null): Boolean {
    val trimmed = line.trim()
    if (trimmed.isEmpty()) return false
    if (!romaji.isNullOrBlank()) {
        if (trimmed.normalizeRomajiForMatch() == romaji.normalizeRomajiForMatch()) {
            return true
        }
    }
    return trimmed.matches(lowercaseRomajiLineRegex) && trimmed.any { it in 'a'..'z' }
}

fun extractShortChoiceMeaning(meaning: String, romaji: String? = null): String {
    val lines = parseMeaningLines(meaning)
    if (lines.isEmpty()) return meaning.trim()

    val meaningfulLine = if (
        lines.size >= 2 &&
        isLeadingRomajiLine(lines.first(), romaji)
    ) {
        lines[1]
    } else {
        lines.first()
    }

    return sanitizeHiraganaHints(meaningfulLine).trim()
}

fun sanitizeHiraganaHints(text: String): String {
    if (text.none { it.isHiragana() }) return text
    val result = StringBuilder(text.length)
    val hiraganaBuffer = StringBuilder()

    fun flushBuffer() {
        if (hiraganaBuffer.isNotEmpty()) {
            result.append(hiraganaBuffer.toString().kanaToRomaji())
            hiraganaBuffer.clear()
        }
    }

    for (ch in text) {
        if (ch.isHiragana()) {
            hiraganaBuffer.append(ch)
        } else {
            flushBuffer()
            result.append(ch)
        }
    }
    flushBuffer()
    return result.toString()
}

fun sanitizePickerMeaningPrompt(meaning: String, romaji: String): String {
    val lines = parseMeaningLines(meaning)
    if (lines.isEmpty()) return sanitizeHiraganaHints(meaning)

    val filteredLines = if (
        lines.size > 1 &&
        isLeadingRomajiLine(lines.first(), romaji)
    ) {
        lines.drop(1)
    } else {
        lines
    }

    return filteredLines.joinToString("\n") { sanitizeHiraganaHints(it) }
}
