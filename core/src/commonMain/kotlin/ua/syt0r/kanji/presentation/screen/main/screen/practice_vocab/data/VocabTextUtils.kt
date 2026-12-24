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

private val bracketedNoteRegex = Regex("\\s*\\[[^\\]]*\\]\\s*")

fun String.stripBracketedNotes(): String {
    if (!contains('[')) return this
    val cleaned = replace(bracketedNoteRegex, " ")
        .lines()
        .joinToString("\n") { line ->
            line.replace(Regex("\\s{2,}"), " ").trim()
        }
        .trim()
    return cleaned.ifBlank { this }
}

fun ua.syt0r.kanji.core.app_data.data.FuriganaString.stripBracketedNotes():
    ua.syt0r.kanji.core.app_data.data.FuriganaString {
    if (compounds.none { it.text.contains('[') || it.text.contains(']') }) return this
    val out = mutableListOf<ua.syt0r.kanji.core.app_data.data.FuriganaStringCompound>()
    var inBracket = false
    for (compound in compounds) {
        val text = compound.text
        if (!inBracket && !text.contains('[')) {
            out.add(compound)
            continue
        }
        val sb = StringBuilder()
        for (ch in text) {
            when (ch) {
                '[' -> inBracket = true
                ']' -> inBracket = false
                else -> if (!inBracket) sb.append(ch)
            }
        }
        val remaining = sb.toString()
        if (remaining.isNotEmpty()) {
            out.add(compound.copy(text = remaining))
        }
    }
    // Trim leading/trailing whitespace on outer compounds
    while (out.isNotEmpty() && out.first().text.isBlank()) out.removeAt(0)
    while (out.isNotEmpty() && out.last().text.isBlank()) out.removeAt(out.lastIndex)
    if (out.isEmpty()) return this
    out[0] = out.first().copy(text = out.first().text.trimStart())
    out[out.lastIndex] = out.last().copy(text = out.last().text.trimEnd())
    return ua.syt0r.kanji.core.app_data.data.FuriganaString(out)
}
