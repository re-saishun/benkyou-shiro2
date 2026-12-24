package ua.syt0r.kanji.presentation.common.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

sealed interface LearnRubySegment {
    data class Plain(val text: String) : LearnRubySegment
    data class Ruby(val base: String, val reading: String) : LearnRubySegment
}

/**
 * Matches inline furigana syntax in JSON Learn content:
 * 1) <ruby>漢字<rt>かんじ</rt></ruby>
 * 2) {漢字|かんじ}
 * 3) 漢字[かんじ]  (only CJK/kanji base immediately followed by [reading])
 */
private val COMBINED_FURIGANA_REGEX = Regex(
    """<ruby>\s*([^<]+?)\s*(?:<rp>[^<]*</rp>)?\s*<rt>\s*([^<]+?)\s*</rt>\s*(?:<rp>[^<]*</rp>)?\s*</ruby>|\{([^|{}]+?)\|([^{}]+?)\}|([\u4E00-\u9FFF\u3400-\u4DBF々ヶヵ〇〆]+)\[([^\[\]\n]{1,32})\]"""
)

fun String.hasFuriganaAnnotations(): Boolean {
    return COMBINED_FURIGANA_REGEX.containsMatchIn(this)
}

fun String.stripFuriganaAnnotations(): String {
    if (!contains('<') && !contains('{') && !contains('[')) return this
    return COMBINED_FURIGANA_REGEX.replace(this) { match ->
        match.groupValues[1].ifEmpty {
            match.groupValues[3].ifEmpty {
                match.groupValues[5]
            }
        }
    }
}

/**
 * Truncates text by visible base-character count without ever splitting a furigana token
 * (`漢字[かんじ]`, `{漢字|かんじ}`, or `<ruby>漢字<rt>かんじ</rt></ruby>`).
 */
fun String.truncatePreservingFurigana(maxBaseChars: Int, ellipsis: String = "…"): String {
    if (maxBaseChars <= 0 || isEmpty()) return ""
    val out = StringBuilder()
    var visibleCount = 0
    var truncated = false
    var cursor = 0

    for (match in COMBINED_FURIGANA_REGEX.findAll(this)) {
        if (match.range.first > cursor) {
            val plain = substring(cursor, match.range.first)
            val remaining = maxBaseChars - visibleCount
            if (plain.length <= remaining) {
                out.append(plain)
                visibleCount += plain.length
            } else {
                out.append(plain.take(remaining))
                truncated = true
                cursor = length
                break
            }
        }
        val base = match.groupValues[1].ifEmpty {
            match.groupValues[3].ifEmpty { match.groupValues[5] }
        }
        if (visibleCount + base.length > maxBaseChars) {
            truncated = true
            cursor = length
            break
        }
        out.append(match.value)
        visibleCount += base.length
        cursor = match.range.last + 1
    }

    if (cursor < length) {
        val tail = substring(cursor)
        val remaining = maxBaseChars - visibleCount
        if (tail.length <= remaining) {
            out.append(tail)
        } else {
            out.append(tail.take(remaining))
            truncated = true
        }
    }

    return if (truncated) out.toString().trimEnd() + ellipsis else out.toString()
}

fun parseLearnRubySegments(rawText: String): List<LearnRubySegment> {
    if (rawText.isEmpty()) return emptyList()
    val result = mutableListOf<LearnRubySegment>()
    var cursor = 0
    for (match in COMBINED_FURIGANA_REGEX.findAll(rawText)) {
        if (match.range.first > cursor) {
            result.add(LearnRubySegment.Plain(rawText.substring(cursor, match.range.first)))
        }
        val base = match.groupValues[1].ifEmpty {
            match.groupValues[3].ifEmpty {
                match.groupValues[5]
            }
        }.trim()
        val reading = match.groupValues[2].ifEmpty {
            match.groupValues[4].ifEmpty {
                match.groupValues[6]
            }
        }.trim()
        if (base.isNotEmpty() && reading.isNotEmpty()) {
            result.add(LearnRubySegment.Ruby(base = base, reading = reading))
        } else {
            result.add(LearnRubySegment.Plain(match.value))
        }
        cursor = match.range.last + 1
    }
    if (cursor < rawText.length) {
        result.add(LearnRubySegment.Plain(rawText.substring(cursor)))
    }
    return result
}

private fun Char.isCjkOrKanaWrapChar(): Boolean {
    val c = code
    return c in 0x3040..0x30FF || // Hiragana & Katakana
        c in 0x4E00..0x9FFF || // CJK Unified Ideographs
        c in 0x3400..0x4DBF || // CJK Extension A
        c in 0xFF00..0xFFEF || // Fullwidth forms
        this == '々' || this == 'ー' || this == '・' || this == '、' || this == '。'
}

private fun splitPlainForFlowWrap(text: String): List<String> {
    if (text.isEmpty()) return emptyList()
    val tokens = mutableListOf<String>()
    val buf = StringBuilder()

    fun flush() {
        if (buf.isNotEmpty()) {
            tokens.add(buf.toString())
            buf.setLength(0)
        }
    }

    var i = 0
    while (i < text.length) {
        val ch = text[i]
        if (ch.isCjkOrKanaWrapChar()) {
            flush()
            // Keep closing Japanese punctuation attached to the previous character so it never orphans at line start
            if ((ch == '、' || ch == '。' || ch == '！' || ch == '？' || ch == '」' || ch == '』' || ch == '）') &&
                tokens.isNotEmpty()
            ) {
                tokens[tokens.lastIndex] = tokens.last() + ch
            } else {
                tokens.add(ch.toString())
            }
        } else {
            buf.append(ch)
            if (ch == ' ' || ch == '\t' || ch == ',' || ch == '.' || ch == '/' || ch == '-') {
                flush()
            }
        }
        i++
    }
    flush()
    return tokens
}

/**
 * Renders text with optional inline furigana annotations (`漢字[かんじ]`, `{漢字|かんじ}`,
 * or `<ruby>漢字<rt>かんじ</rt></ruby>`). When [showFurigana] is false, reading annotations
 * are cleanly stripped so only the plain text is rendered.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FuriganaLearnText(
    text: String,
    showFurigana: Boolean,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    readingColor: Color? = null
) {
    val baseFontSize = if (style.fontSize.value > 0f && !style.fontSize.value.isNaN()) {
        style.fontSize
    } else {
        15.sp
    }
    val balancedLineHeight = if (style.lineHeight.value > 0f && !style.lineHeight.value.isNaN()) {
        maxOf(style.lineHeight.value, baseFontSize.value * 1.42f).sp
    } else {
        (baseFontSize.value * 1.42f).sp
    }
    val hasRuby = remember(text) { text.hasFuriganaAnnotations() }

    if (!hasRuby || !showFurigana) {
        val cleanText = remember(text, hasRuby) {
            if (hasRuby) text.stripFuriganaAnnotations() else text
        }
        Text(
            text = cleanText,
            modifier = modifier,
            style = style.copy(lineHeight = balancedLineHeight),
            color = color,
            fontWeight = fontWeight,
            textAlign = textAlign
        )
        return
    }

    val effectiveReadingColor = readingColor
        ?: if (color != Color.Unspecified) color.copy(alpha = 0.70f)
        else MaterialTheme.colorScheme.onSurfaceVariant
    val rubyFontSize = (baseFontSize.value * 0.50f).coerceIn(8.5f, 12f).sp
    val baseInlineStyle = style.copy(
        fontSize = baseFontSize,
        lineHeight = (baseFontSize.value * 1.26f).sp,
        fontWeight = fontWeight ?: style.fontWeight
    )
    val rubyStyle = style.copy(
        fontSize = rubyFontSize,
        lineHeight = (rubyFontSize.value * 1.08f).sp,
        letterSpacing = 0.sp,
        fontWeight = FontWeight.Normal,
        color = effectiveReadingColor
    )

    val paragraphs = remember(text) { text.split('\n') }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        paragraphs.forEach { paragraph ->
            if (paragraph.isBlank()) {
                Text(text = "", style = baseInlineStyle)
            } else {
                val segments = remember(paragraph) { parseLearnRubySegments(paragraph) }
                val paragraphHasRuby = segments.any { it is LearnRubySegment.Ruby }
                if (!paragraphHasRuby) {
                    Text(
                        text = paragraph,
                        style = style.copy(lineHeight = balancedLineHeight),
                        color = color,
                        fontWeight = fontWeight,
                        textAlign = textAlign
                    )
                } else {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = when (textAlign) {
                            TextAlign.Center -> Arrangement.Center
                            TextAlign.End -> Arrangement.End
                            else -> Arrangement.Start
                        },
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        segments.forEach { segment ->
                            when (segment) {
                                is LearnRubySegment.Plain -> {
                                    splitPlainForFlowWrap(segment.text).forEach { token ->
                                        Text(
                                            text = token,
                                            style = baseInlineStyle,
                                            color = color,
                                            fontWeight = fontWeight,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.align(Alignment.Bottom)
                                        )
                                    }
                                }

                                is LearnRubySegment.Ruby -> {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Bottom,
                                        modifier = Modifier.align(Alignment.Bottom)
                                    ) {
                                        Text(
                                            text = segment.reading,
                                            style = rubyStyle,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                        Text(
                                            text = segment.base,
                                            style = baseInlineStyle,
                                            color = color,
                                            fontWeight = fontWeight,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
