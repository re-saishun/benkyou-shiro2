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
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ua.syt0r.kanji.core.grammar.ReferenceTranslatePhase
import ua.syt0r.kanji.core.grammar.ReferenceTranslationEntry
import ua.syt0r.kanji.core.grammar.ReferenceTranslationHelper
import ua.syt0r.kanji.core.grammar.ReferenceWordItem
import ua.syt0r.kanji.core.japanese.containsJapaneseText
import ua.syt0r.kanji.core.user_data.database.VocabDeck
import ua.syt0r.kanji.presentation.common.MultiplatformDialog
import ua.syt0r.kanji.presentation.common.theme.extraColorScheme
import ua.syt0r.kanji.presentation.common.ui.FuriganaLearnText
import ua.syt0r.kanji.presentation.common.ui.stripFuriganaAnnotations

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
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

    val animatedProgress by animateFloatAsState(
        targetValue = if (hasTranslation && !isTranslating) 1f else translateProgress.coerceIn(0f, 1f),
        label = "reference_translate_progress"
    )
    val translateBtnContainer by animateColorAsState(
        targetValue = when {
            hasTranslation -> successColor.copy(alpha = 0.16f)
            else -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
        },
        label = "reference_translate_btn_bg"
    )
    val translateBtnContent by animateColorAsState(
        targetValue = when {
            hasTranslation -> successColor
            else -> MaterialTheme.colorScheme.onPrimaryContainer
        },
        label = "reference_translate_btn_fg"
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
            color = if (hasTranslation) successColor.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header Row: Label + Translate button + Real/Trans toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Reference",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f, fill = false)
                )

                if (isJapanese) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Translate button (turns green once translated & saved)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = translateBtnContainer,
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (hasTranslation) successColor.copy(alpha = 0.5f)
                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = !isTranslating) { onTranslateClick() }
                                .testTag("learn_reference_translate_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = if (hasTranslation) Icons.Rounded.CheckCircle
                                    else Icons.Rounded.Translate,
                                    contentDescription = if (hasTranslation) "Translated" else "AI Translate",
                                    tint = translateBtnContent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = when {
                                        isTranslating -> "AI..."
                                        hasTranslation -> "Saved"
                                        else -> "Translate"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = translateBtnContent,
                                    maxLines = 1
                                )
                            }
                        }

                        // Real | Trans Toggle (appears during translation with progress OR after translation completes)
                        AnimatedVisibility(visible = isTranslating || hasTranslation) {
                            RealTransToggle(
                                showTrans = showFullTranslation,
                                isTranslating = isTranslating,
                                progress = animatedProgress,
                                enabled = hasTranslation && !isTranslating,
                                onSelect = { showFullTranslation = it }
                            )
                        }
                    }
                }
            }

            // Live step label during AI translation
            AnimatedVisibility(visible = isTranslating) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = translatePhase.label.ifBlank { "Processing..." },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "${(animatedProgress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    LinearProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                    )
                }
            }

            // Hint bar in Real mode when rich translation is ready
            if (hasTranslation && !showFullTranslation && !isTranslating) {
                Text(
                    text = "Tap kalimat untuk terjemahan · Tahan kata untuk arti & tambah ke Vocab",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Body: Full Trans mode vs Interactive Real mode
            AnimatedContent(
                targetState = showFullTranslation && hasTranslation,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "reference_mode_content"
            ) { isTransMode ->
                if (isTransMode && translationEntry != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = translationEntry.fullTranslation,
                            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 23.sp),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (translationEntry.words.isNotEmpty()) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                            )
                            Text(
                                text = "Kotoba (${translationEntry.words.size})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                translationEntry.words.forEach { word ->
                                    KotobaChip(
                                        word = word,
                                        onClick = { selectedWordForPopup = word },
                                        onLongClick = { selectedWordForPopup = word }
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // Real Mode: sentence-by-sentence interactive layer + long-press word popup
                    val sentences = remember(referenceText, translationEntry) {
                        translationEntry?.sentences?.takeIf { it.isNotEmpty() }
                            ?: ReferenceTranslationHelper.splitSentences(referenceText)
                                .map { ua.syt0r.kanji.core.grammar.ReferenceSentenceTranslation(it, "") }
                    }
                    val allWords = translationEntry?.words.orEmpty()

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
                                val cleanSentence = remember(sentence.original) {
                                    sentence.original.stripFuriganaAnnotations()
                                }
                                val matchedWords = remember(cleanSentence, allWords) {
                                    allWords.filter { w ->
                                        w.surface.isNotBlank() && cleanSentence.contains(w.surface)
                                    }
                                }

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
                                        .combinedClickable(
                                            onClick = {
                                                expandedSentences[idx] = !isExpanded
                                            },
                                            onLongClick = {
                                                matchedWords.firstOrNull()?.let {
                                                    selectedWordForPopup = it
                                                }
                                            }
                                        )
                                        .testTag("reference_sentence_$idx")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        FuriganaLearnText(
                                            text = sentence.original,
                                            showFurigana = showFurigana,
                                            style = MaterialTheme.typography.bodyMedium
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

                                        // Per-word interactive chips inside this sentence (tap or long-press for popup)
                                        if (matchedWords.isNotEmpty() && isExpanded) {
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                                modifier = Modifier.padding(top = 2.dp)
                                            ) {
                                                matchedWords.forEach { word ->
                                                    KotobaChip(
                                                        word = word,
                                                        onClick = { selectedWordForPopup = word },
                                                        onLongClick = { selectedWordForPopup = word }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Quick-access long-press kotoba row below sentences
                            if (allWords.isNotEmpty()) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                                )
                                Text(
                                    text = "Tahan / ketuk kata (${allWords.size})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    allWords.forEach { word ->
                                        KotobaChip(
                                            word = word,
                                            onClick = { selectedWordForPopup = word },
                                            onLongClick = { selectedWordForPopup = word }
                                        )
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
                            .padding(horizontal = 12.dp, vertical = 6.dp),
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

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun RealTransToggle(
    showTrans: Boolean,
    isTranslating: Boolean,
    progress: Float,
    enabled: Boolean,
    onSelect: (Boolean) -> Unit
) {
    val successColor = MaterialTheme.extraColorScheme.success
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (isTranslating) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
            else successColor.copy(alpha = 0.4f)
        ),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag("learn_reference_real_trans_toggle")
    ) {
        Column(
            modifier = Modifier.width(IntrinsicSize.Max),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(2.dp)
            ) {
                TogglePill(
                    label = "Real",
                    selected = !showTrans && !isTranslating,
                    enabled = enabled,
                    onClick = { onSelect(false) }
                )
                TogglePill(
                    label = "Trans",
                    selected = showTrans && !isTranslating,
                    enabled = enabled,
                    onClick = { onSelect(true) }
                )
            }
            if (isTranslating) {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .padding(horizontal = 4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                )
                Spacer(Modifier.height(2.dp))
            }
        }
    }
}

@Composable
private fun TogglePill(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.surface,
        label = "real_trans_pill_bg"
    )
    val fgColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimary
        else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "real_trans_pill_fg"
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun KotobaChip(
    word: ReferenceWordItem,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val successColor = MaterialTheme.extraColorScheme.success
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (word.fromAppDb) successColor.copy(alpha = 0.10f)
        else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
        border = BorderStroke(
            width = 1.dp,
            color = if (word.fromAppDb) successColor.copy(alpha = 0.35f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        ),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .testTag("kotoba_chip_${word.surface}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = word.surface,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (word.reading.isNotBlank() && word.reading != word.surface) {
                Text(
                    text = word.reading,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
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
