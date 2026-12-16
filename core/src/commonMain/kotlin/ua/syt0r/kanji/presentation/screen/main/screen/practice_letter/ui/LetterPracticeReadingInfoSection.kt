package ua.syt0r.kanji.presentation.screen.main.screen.practice_letter.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ua.syt0r.kanji.core.japanese.KanaReading
import ua.syt0r.kanji.core.japanese.kanaToRomaji
import ua.syt0r.kanji.presentation.common.resolveString
import ua.syt0r.kanji.presentation.common.textDp
import ua.syt0r.kanji.presentation.common.ui.kanji.KanjiReadingsContainer
import ua.syt0r.kanji.presentation.screen.main.screen.practice_letter.data.LetterPracticeItemData
import ua.syt0r.kanji.presentation.screen.main.screen.practice_letter.data.LetterPracticeReviewState
import ua.syt0r.kanji.presentation.screen.main.screen.practice_letter.data.LetterPromptMode

@Composable
fun LetterPracticeReadingInfoSection(
    state: LetterPracticeReviewState.Reading,
    speakKana: (KanaReading) -> Unit,
    modifier: Modifier
) {

    val revealed = rememberUpdatedState(state.revealed.value)
    val alpha = remember { derivedStateOf { if (revealed.value) 1f else 0f } }
    val clickable by remember { derivedStateOf { alpha.value == 1f } }
    val questionMode = state.layout.questionMode
    val answerMode = state.layout.answerMode

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LetterPromptBadgeRow(
            questionMode = questionMode,
            answerMode = answerMode
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 104.dp),
            contentAlignment = Alignment.Center
        ) {
            if (revealed.value || questionMode == LetterPromptMode.Character) {
                Text(
                    text = state.itemData.character,
                    fontSize = 80.textDp
                )
            } else {
                val promptText = when (val data = state.itemData) {
                    is LetterPracticeItemData.KanaReadingData -> {
                        when (questionMode) {
                            LetterPromptMode.Character,
                            LetterPromptMode.Reading -> data.character
                            LetterPromptMode.Romaji -> data.reading.nihonShiki
                            LetterPromptMode.Meaning -> data.kanaSystem.resolveString()
                        }
                    }

                    is LetterPracticeItemData.KanjiReadingData -> {
                        when (questionMode) {
                            LetterPromptMode.Character -> data.character
                            LetterPromptMode.Reading -> {
                                (data.kun + data.on)
                                    .map { it.substringBefore('.').trim('-') }
                                    .filter { it.isNotBlank() }
                                    .distinct()
                                    .take(3)
                                    .joinToString("・")
                                    .ifBlank { data.character }
                            }

                            LetterPromptMode.Romaji -> {
                                (data.kun + data.on)
                                    .map { it.substringBefore('.').trim('-').kanaToRomaji().trim() }
                                    .filter { it.isNotBlank() }
                                    .distinct()
                                    .take(3)
                                    .joinToString("・")
                                    .ifBlank { data.character }
                            }

                            LetterPromptMode.Meaning -> {
                                data.meanings.joinToString().ifBlank { data.character }
                            }
                        }
                    }
                }

                Text(
                    text = promptText,
                    style = when {
                        questionMode == LetterPromptMode.Reading && state.itemData is LetterPracticeItemData.KanaReadingData ->
                            MaterialTheme.typography.displayLarge
                        questionMode == LetterPromptMode.Meaning ->
                            MaterialTheme.typography.headlineMedium
                        else ->
                            MaterialTheme.typography.displaySmall
                    },
                    textAlign = TextAlign.Center
                )
            }
        }

        when (state.itemData) {

            is LetterPracticeItemData.KanaReadingData -> {
                KanaDetails(
                    data = state.itemData,
                    kanaAutoPlay = state.layout.kanaAutoPlay,
                    toggleKanaAutoPlay = {
                        state.layout.run { kanaAutoPlay.value = !kanaAutoPlay.value }
                    },
                    speakKana = speakKana,
                    alpha = alpha,
                    clickable = clickable
                )
            }

            is LetterPracticeItemData.KanjiReadingData -> {
                KanjiDetails(
                    data = state.itemData,
                    answerMode = answerMode,
                    alpha = alpha
                )
            }

        }

    }

}

@Composable
private fun ColumnScope.KanaDetails(
    data: LetterPracticeItemData.KanaReadingData,
    kanaAutoPlay: State<Boolean>,
    toggleKanaAutoPlay: () -> Unit,
    speakKana: (reading: KanaReading) -> Unit,
    alpha: State<Float>,
    clickable: Boolean
) {

    LetterPracticeKanaInfo(
        kanaSystem = data.kanaSystem,
        reading = data.reading,
        modifier = Modifier.align(Alignment.CenterHorizontally).alpha(alpha.value)
    )

    KanaVoiceMenu(
        autoPlayEnabled = kanaAutoPlay,
        clickable = clickable,
        onAutoPlayToggleClick = toggleKanaAutoPlay,
        onSpeakClick = { speakKana(data.reading) },
        modifier = Modifier.align(Alignment.CenterHorizontally).alpha(alpha.value)
    )

}

@Composable
private fun ColumnScope.KanjiDetails(
    data: LetterPracticeItemData.KanjiReadingData,
    answerMode: LetterPromptMode,
    alpha: State<Float>
) {

    if (data.meanings.isNotEmpty()) {
        Text(
            text = data.meanings.joinToString(),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.align(Alignment.CenterHorizontally).alpha(alpha.value)
        )
    }

    if (answerMode == LetterPromptMode.Romaji) {
        val romajiOn = data.on.map { it.substringBefore('.').trim('-').kanaToRomaji().trim() }.filter { it.isNotBlank() }
        val romajiKun = data.kun.map { it.substringBefore('.').trim('-').kanaToRomaji().trim() }.filter { it.isNotBlank() }
        if (romajiOn.isNotEmpty() || romajiKun.isNotEmpty()) {
            KanjiReadingsContainer(
                on = romajiOn,
                kun = romajiKun,
                modifier = Modifier.fillMaxWidth().alpha(alpha.value)
            )
        }
    }

    KanjiReadingsContainer(
        on = data.on,
        kun = data.kun,
        modifier = Modifier.fillMaxWidth().alpha(alpha.value)
    )

    if (data.variants != null) {
        KanjiVariantsRow(
            variants = data.variants,
            modifier = Modifier.alpha(alpha.value)
        )
    }

}
