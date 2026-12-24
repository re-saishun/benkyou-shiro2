package ua.syt0r.kanji.presentation.screen.main.screen.practice_grammar

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ua.syt0r.kanji.core.grammar.ReferenceSentenceTranslation
import ua.syt0r.kanji.core.grammar.ReferenceTranslatePhase
import ua.syt0r.kanji.core.grammar.ReferenceTranslationEntry
import ua.syt0r.kanji.core.grammar.ReferenceTranslationHelper
import ua.syt0r.kanji.core.grammar.ReferenceWordItem
import ua.syt0r.kanji.core.japanese.containsJapaneseText
import ua.syt0r.kanji.core.user_data.database.VocabDeck
import ua.syt0r.kanji.presentation.common.MultiplatformDialog
import ua.syt0r.kanji.presentation.common.theme.extraColorScheme
import ua.syt0r.kanji.presentation.common.ui.FuriganaLearnText
import ua.syt0r.kanji.presentation.common.ui.LearnRubySegment
import ua.syt0r.kanji.presentation.common.ui.parseLearnRubySegments
import ua.syt0r.kanji.presentation.common.ui.stripFuriganaAnnotations

private val FixedActionWidth = 116.dp
private val FixedActionHeight = 48.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LearnReferenceCard(
    referenceText: String,
    showFurigana: Boolean,
    translationEntry: ReferenceTranslationEntry?,
    isTranslating: Boolean,
    translatePhase: ReferenceTranslatePhase,
    translateProgress: Float,
    errorMessage: String?,
    vocabDecks: List<VocabDeck>,
    vocabSaveMessage: String?,
    onTranslateClick: () -> Unit,
    onAddWordToVocabDeck: (word: ReferenceWordItem, existingDeckId: Long?, newDeckTitle: String?) -> Unit,
    onClearVocabSaveMessage: () -> Unit
) {
    val isJapanese = remember(referenceText) {
        referenceText.stripFuriganaAnnotations().containsJapaneseText()
    }
    val hasTranslation = translationEntry != null
    val successColor = MaterialTheme.extraColorScheme.success

    var showFullTranslation by remember(referenceText) { mutableStateOf(false) }
    val expandedSentences = remember(referenceText) { mutableStateMapOf<Int, Boolean>() }
    var selectedWordForPopup by remember { mutableStateOf<ReferenceWordItem?>(null) }

    val uniqueWords = remember(translationEntry) {
        val raw = translationEntry?.words.orEmpty()
        val deduped = linkedMapOf<String, ReferenceWordItem>()
        for (word in raw) {
            val surface = word.surface.stripFuriganaAnnotations().trim()
            if (surface.isEmpty()) continue
            val normalizedKey = surface.lowercase()
            val alreadyByBase = word.baseForm.length >= 2 && deduped.values.any {
                it.surface.equals(surface, ignoreCase = true) ||
                    (it.baseForm.equals(word.baseForm, ignoreCase = true) && it.reading == word.reading)
            }
            if (!deduped.containsKey(normalizedKey) && !alreadyByBase) {
                deduped[normalizedKey] = word.copy(surface = surface)
            }
        }
        deduped.values.toList()
    }

    val animatedProgress by animateFloatAsState(
        targetValue = if (hasTranslation && !isTranslating) 1f else translateProgress.coerceIn(0f, 1f),
        label = "reference_translate_progress"
    )

    selectedWordForPopup?.let { word ->
        ReferenceWordPopupDialog(
            word = word,
            vocabDecks = vocabDecks,
            onDismiss = { selectedWordForPopup = null },
            onAddWord = { deckId, newDeckTitle ->
                onAddWordToVocabDeck(word, deckId, newDeckTitle)
                selectedWordForPopup = null
            }
        )
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("learn_reference_card"),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (hasTranslation) successColor.copy(alpha = 0.5f)
            else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header Row: "Reference" + inline status/error text + single fixed-size Translate / Real|Trans slot
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Reference",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )

                // Compact live progress / error status right next to the toggle (no extra row below)
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    when {
                        isTranslating -> {
                            val pct = (animatedProgress * 100).toInt()
                            Text(
                                text = "${translatePhase.label.ifBlank { "Processing..." }} $pct%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.End
                            )
                        }

                        !errorMessage.isNullOrBlank() -> {
                            Text(
                                text = errorMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.End
                            )
                        }
                    }
                }

                if (isJapanese) {
                    ReferenceActionSlot(
                        hasTranslation = hasTranslation,
                        isTranslating = isTranslating,
                        progress = animatedProgress,
                        showTrans = showFullTranslation,
                        onTranslateClick = onTranslateClick,
                        onSelectTrans = { showFullTranslation = it }
                    )
                }
            }

            // Body: Full Trans mode vs Interactive Real mode (no separate green Kotoba boxes)
            AnimatedContent(
                targetState = showFullTranslation && hasTranslation,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "reference_mode_content"
            ) { isTransMode ->
                if (isTransMode && translationEntry != null) {
                    Text(
                        text = translationEntry.fullTranslation,
                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 23.sp),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                } else {
                    val sentences = remember(referenceText, translationEntry) {
                        translationEntry?.sentences?.takeIf { it.isNotEmpty() }
                            ?: ReferenceTranslationHelper.splitSentences(referenceText)
                                .map { ReferenceSentenceTranslation(it, "") }
                    }

                    if (!hasTranslation || sentences.isEmpty()) {
                        FuriganaLearnText(
                            text = referenceText,
                            showFurigana = showFurigana,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            sentences.forEachIndexed { idx, sentence ->
                                val isExpanded = expandedSentences[idx] == true

                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isExpanded) {
                                        MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
                                    } else {
                                        MaterialTheme.colorScheme.surface.copy(alpha = 0.35f)
                                    },
                                    border = BorderStroke(
                                        width = if (isExpanded) 1.dp else 0.5.dp,
                                        color = if (isExpanded) {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                        }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { expandedSentences[idx] = !isExpanded }
                                        .testTag("reference_sentence_$idx")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        InteractiveUnderlinedSentenceText(
                                            text = sentence.original,
                                            showFurigana = showFurigana,
                                            words = uniqueWords,
                                            underlineColor = successColor,
                                            style = MaterialTheme.typography.bodyMedium,
                                            onWordSelected = { selectedWordForPopup = it }
                                        )

                                        AnimatedVisibility(visible = isExpanded && sentence.translation.isNotBlank()) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(
                                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                                                        shape = RoundedCornerShape(8.dp)
                                                    )
                                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .width(3.dp)
                                                        .heightIn(min = 18.dp)
                                                        .background(
                                                            color = MaterialTheme.colorScheme.primary,
                                                            shape = RoundedCornerShape(2.dp)
                                                        )
                                                )
                                                Text(
                                                    text = sentence.translation,
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        lineHeight = 20.sp
                                                    ),
                                                    color = MaterialTheme.colorScheme.onSurface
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

            // Saved-to-deck feedback banner
            if (!vocabSaveMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = successColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, successColor.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = vocabSaveMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onClearVocabSaveMessage,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("OK")
                        }
                    }
                }
            }
        }
    }
}

/**
 * Single fixed-size action slot shared identically by:
 * 1) Initial "Translate" button
 * 2) Translating state (progress bar inside the toggle bounds, zero height jump)
 * 3) Completed "Real | Trans" toggle (green border signals saved translation)
 */
@Composable
private fun ReferenceActionSlot(
    hasTranslation: Boolean,
    isTranslating: Boolean,
    progress: Float,
    showTrans: Boolean,
    onTranslateClick: () -> Unit,
    onSelectTrans: (Boolean) -> Unit
) {
    val successColor = MaterialTheme.extraColorScheme.success
    val borderColor by animateColorAsState(
        targetValue = when {
            isTranslating -> MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
            hasTranslation -> successColor.copy(alpha = 0.65f)
            else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
        },
        label = "reference_action_border"
    )
    val containerColor by animateColorAsState(
        targetValue = when {
            hasTranslation || isTranslating -> MaterialTheme.colorScheme.surface
            else -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
        },
        label = "reference_action_bg"
    )

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .width(FixedActionWidth)
            .height(FixedActionHeight)
            .testTag(
                when {
                    hasTranslation || isTranslating -> "learn_reference_real_trans_toggle"
                    else -> "learn_reference_translate_button"
                }
            )
    ) {
        when {
            isTranslating -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    // Subtle faded Real | Trans behind an internal progress bar
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Real",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "Trans",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 5.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                    )
                }
            }

            hasTranslation -> {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TogglePill(
                        label = "Real",
                        selected = !showTrans,
                        onClick = { onSelectTrans(false) },
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    TogglePill(
                        label = "Trans",
                        selected = showTrans,
                        onClick = { onSelectTrans(true) },
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
            }

            else -> {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onTranslateClick() }
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Translate,
                        contentDescription = "AI Translate",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "Translate",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun TogglePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary
        else Color.Transparent,
        label = "real_trans_pill_bg"
    )
    val fgColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimary
        else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "real_trans_pill_fg"
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(RoundedCornerShape(7.dp))
            .background(bgColor)
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = fgColor,
            maxLines = 1
        )
    }
}

private sealed interface InteractiveToken {
    data class Plain(val text: String, val word: ReferenceWordItem?) : InteractiveToken
    data class Ruby(val base: String, val reading: String, val word: ReferenceWordItem?) : InteractiveToken
}

private fun buildInteractiveSentenceTokens(
    rawSentence: String,
    words: List<ReferenceWordItem>
): List<InteractiveToken> {
    val segments = parseLearnRubySegments(rawSentence)
    if (segments.isEmpty()) return emptyList()

    // Reconstruct plain sentence string while keeping ruby segments aligned
    val plainBuilder = StringBuilder()
    val segRanges = segments.map { seg ->
        val start = plainBuilder.length
        when (seg) {
            is LearnRubySegment.Plain -> plainBuilder.append(seg.text)
            is LearnRubySegment.Ruby -> plainBuilder.append(seg.base)
        }
        start until plainBuilder.length
    }
    val plain = plainBuilder.toString()
    val charWords = arrayOfNulls<ReferenceWordItem>(plain.length)

    if (words.isNotEmpty() && plain.isNotEmpty()) {
        val sorted = words
            .filter { it.surface.isNotBlank() }
            .sortedByDescending { it.surface.length }
        for (word in sorted) {
            val surface = word.surface
            var searchFrom = 0
            while (searchFrom <= plain.length - surface.length) {
                val idx = plain.indexOf(surface, startIndex = searchFrom)
                if (idx < 0) break
                val end = idx + surface.length
                var occupied = false
                for (pos in idx until end) {
                    if (charWords[pos] != null) {
                        occupied = true
                        break
                    }
                }
                if (!occupied) {
                    for (pos in idx until end) {
                        charWords[pos] = word
                    }
                }
                searchFrom = end
            }
        }
    }

    val tokens = mutableListOf<InteractiveToken>()
    segments.forEachIndexed { segIndex, seg ->
        val range = segRanges[segIndex]
        when (seg) {
            is LearnRubySegment.Ruby -> {
                val word = range.firstNotNullOfOrNull { pos -> charWords.getOrNull(pos) }
                tokens.add(InteractiveToken.Ruby(seg.base, seg.reading, word))
            }

            is LearnRubySegment.Plain -> {
                val text = seg.text
                if (text.isEmpty()) return@forEachIndexed
                var runStart = 0
                var currentWord = charWords.getOrNull(range.first)
                for (i in 1 until text.length) {
                    val w = charWords.getOrNull(range.first + i)
                    if (w !== currentWord) {
                        val sub = text.substring(runStart, i)
                        appendPlainTokens(sub, currentWord, tokens)
                        runStart = i
                        currentWord = w
                    }
                }
                appendPlainTokens(text.substring(runStart), currentWord, tokens)
            }
        }
    }
    return tokens
}

private fun appendPlainTokens(
    text: String,
    word: ReferenceWordItem?,
    out: MutableList<InteractiveToken>
) {
    if (text.isEmpty()) return
    if (word != null) {
        // Keep translated plain word intact with single underline span
        out.add(InteractiveToken.Plain(text, word))
        return
    }
    var buf = StringBuilder()
    fun flush() {
        if (buf.isNotEmpty()) {
            out.add(InteractiveToken.Plain(buf.toString(), null))
            buf = StringBuilder()
        }
    }
    for (ch in text) {
        val c = ch.code
        val isCjk = c in 0x3040..0x30FF || c in 0x4E00..0x9FFF ||
            c in 0x3400..0x4DBF || c in 0xFF00..0xFFEF ||
            ch == '々' || ch == 'ー' || ch == '・' || ch == '、' || ch == '。'
        if (isCjk) {
            flush()
            if ((ch == '、' || ch == '。' || ch == '！' || ch == '？' || ch == '」' || ch == '』' || ch == '）') &&
                out.isNotEmpty() && out.last() is InteractiveToken.Plain && (out.last() as InteractiveToken.Plain).word == null
            ) {
                val prev = out.removeAt(out.lastIndex) as InteractiveToken.Plain
                out.add(InteractiveToken.Plain(prev.text + ch, null))
            } else {
                out.add(InteractiveToken.Plain(ch.toString(), null))
            }
        } else {
            buf.append(ch)
            if (ch == ' ' || ch == '\t' || ch == ',' || ch == '.' || ch == '/' || ch == '-') {
                flush()
            }
        }
    }
    flush()
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun InteractiveUnderlinedSentenceText(
    text: String,
    showFurigana: Boolean,
    words: List<ReferenceWordItem>,
    underlineColor: Color,
    style: TextStyle,
    onWordSelected: (ReferenceWordItem) -> Unit
) {
    val tokens = remember(text, words) { buildInteractiveSentenceTokens(text, words) }
    val baseFontSize = if (style.fontSize.value > 0f && !style.fontSize.value.isNaN()) {
        style.fontSize
    } else {
        15.sp
    }
    val baseInlineStyle = style.copy(
        fontSize = baseFontSize,
        lineHeight = (baseFontSize.value * 1.32f).sp
    )
    val rubyFontSize = (baseFontSize.value * 0.50f).coerceIn(8.5f, 12f).sp
    val rubyStyle = style.copy(
        fontSize = rubyFontSize,
        lineHeight = (rubyFontSize.value * 1.08f).sp,
        letterSpacing = 0.sp,
        fontWeight = FontWeight.Normal,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        tokens.forEach { token ->
            when (token) {
                is InteractiveToken.Plain -> {
                    val word = token.word
                    val mod = Modifier
                        .align(Alignment.Bottom)
                        .then(
                            if (word != null) {
                                Modifier
                                    .drawBehind {
                                        val strokePx = 2.dp.toPx()
                                        val y = size.height - strokePx / 2f
                                        drawLine(
                                            color = underlineColor,
                                            start = Offset(0f, y),
                                            end = Offset(size.width, y),
                                            strokeWidth = strokePx
                                        )
                                    }
                                    .combinedClickable(
                                        onClick = { onWordSelected(word) },
                                        onLongClick = { onWordSelected(word) }
                                    )
                                    .padding(bottom = 1.dp)
                                    .testTag("ref_word_${word.surface}")
                            } else {
                                Modifier.padding(bottom = 1.dp)
                            }
                        )
                    Text(
                        text = token.text,
                        style = baseInlineStyle,
                        maxLines = 1,
                        softWrap = false,
                        modifier = mod
                    )
                }

                is InteractiveToken.Ruby -> {
                    val word = token.word
                    val colMod = Modifier
                        .align(Alignment.Bottom)
                        .then(
                            if (word != null) {
                                Modifier
                                    .drawBehind {
                                        val strokePx = 2.dp.toPx()
                                        val y = size.height - strokePx / 2f
                                        drawLine(
                                            color = underlineColor,
                                            start = Offset(0f, y),
                                            end = Offset(size.width, y),
                                            strokeWidth = strokePx
                                        )
                                    }
                                    .combinedClickable(
                                        onClick = { onWordSelected(word) },
                                        onLongClick = { onWordSelected(word) }
                                    )
                                    .padding(bottom = 1.dp)
                                    .testTag("ref_word_${word.surface}")
                            } else {
                                Modifier.padding(bottom = 1.dp)
                            }
                        )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom,
                        modifier = colMod
                    ) {
                        if (showFurigana) {
                            Text(
                                text = token.reading,
                                style = rubyStyle,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        Text(
                            text = token.base,
                            style = baseInlineStyle,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReferenceWordPopupDialog(
    word: ReferenceWordItem,
    vocabDecks: List<VocabDeck>,
    onDismiss: () -> Unit,
    onAddWord: (existingDeckId: Long?, newDeckTitle: String?) -> Unit
) {
    var showDeckPicker by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableIntStateOf(if (vocabDecks.isNotEmpty()) 0 else 1) }
    var selectedDeckId by remember { mutableStateOf(vocabDecks.firstOrNull()?.id) }
    var newDeckTitle by remember { mutableStateOf("") }
    val successColor = MaterialTheme.extraColorScheme.success

    // Note: MultiplatformDialog already wraps content in verticalScroll — do NOT nest verticalScroll here.
    MultiplatformDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = word.surface,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (word.reading.isNotBlank()) {
                        Text(
                            text = word.reading + if (word.baseForm.isNotBlank() && word.baseForm != word.surface) {
                                "  ·  bentuk dasar: ${word.baseForm}"
                            } else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (word.fromAppDb) successColor.copy(alpha = 0.16f)
                    else MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = if (word.fromAppDb) "App DB" else "AI",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (word.fromAppDb) successColor
                        else MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        },
        content = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!showDeckPicker) {
                    if (word.partOfSpeech.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = word.partOfSpeech,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    if (word.meaning.isNotBlank()) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Arti",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = word.meaning,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    if (word.explanation.isNotBlank() && word.explanation != word.meaning) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Penjelasan",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = word.explanation,
                                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    TabRow(selectedTabIndex = selectedTab) {
                        Tab(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            text = { Text("Deck Ada", maxLines = 1) }
                        )
                        Tab(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            text = { Text("Deck Baru", maxLines = 1) }
                        )
                    }

                    if (selectedTab == 0) {
                        if (vocabDecks.isEmpty()) {
                            Text(
                                text = "Belum ada Vocab deck. Buat deck baru di tab \"Deck Baru\".",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                vocabDecks.forEach { deck ->
                                    val selected = selectedDeckId == deck.id
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { selectedDeckId = deck.id }
                                            .padding(horizontal = 4.dp)
                                    ) {
                                        RadioButton(
                                            selected = selected,
                                            onClick = { selectedDeckId = deck.id }
                                        )
                                        Text(
                                            text = deck.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = newDeckTitle,
                            onValueChange = { newDeckTitle = it },
                            label = { Text("Nama Vocab Deck Baru") },
                            placeholder = { Text("Mis. Kosakata Referensi") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp)
                                .testTag("reference_new_vocab_deck_input")
                        )
                    }
                }
            }
        },
        buttons = {
            if (!showDeckPicker) {
                TextButton(onClick = onDismiss) {
                    Text("Tutup")
                }
                Button(
                    onClick = { showDeckPicker = true },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("reference_word_add_to_deck_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Tambah ke Deck")
                }
            } else {
                TextButton(onClick = { showDeckPicker = false }) {
                    Text("Kembali")
                }
                Button(
                    enabled = if (selectedTab == 0) selectedDeckId != null else newDeckTitle.isNotBlank(),
                    onClick = {
                        if (selectedTab == 0) {
                            onAddWord(selectedDeckId, null)
                        } else {
                            onAddWord(null, newDeckTitle.trim())
                        }
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("reference_word_confirm_add_button")
                ) {
                    Text("Simpan")
                }
            }
        }
    )
}
