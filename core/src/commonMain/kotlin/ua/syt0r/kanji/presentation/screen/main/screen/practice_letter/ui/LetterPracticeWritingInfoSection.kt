package ua.syt0r.kanji.presentation.screen.main.screen.practice_letter.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ua.syt0r.kanji.core.app_data.data.CharacterRadical
import ua.syt0r.kanji.core.app_data.data.formattedFurigana
import ua.syt0r.kanji.core.app_data.data.withEncodedText
import ua.syt0r.kanji.core.getUnicodeHex
import ua.syt0r.kanji.core.japanese.KanaReading
import ua.syt0r.kanji.core.japanese.kanaToRomaji
import ua.syt0r.kanji.presentation.common.resolveString
import ua.syt0r.kanji.presentation.common.resources.string.resolveString
import ua.syt0r.kanji.presentation.common.ui.FuriganaText
import ua.syt0r.kanji.presentation.common.ui.kanji.Kanji
import ua.syt0r.kanji.presentation.common.ui.kanji.KanjiReadingsContainer
import ua.syt0r.kanji.presentation.common.ui.kanji.RadicalKanji
import ua.syt0r.kanji.presentation.common.ui.kanji.getColoredKanjiStrokes
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.CharacterWriterConfiguration
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.CharacterWritingProgress
import ua.syt0r.kanji.presentation.screen.main.screen.practice_letter.data.LetterPracticeExampleWord
import ua.syt0r.kanji.presentation.screen.main.screen.practice_letter.data.LetterPracticeItemData
import ua.syt0r.kanji.presentation.screen.main.screen.practice_letter.data.LetterPracticeLayoutConfiguration
import ua.syt0r.kanji.presentation.screen.main.screen.practice_letter.data.LetterPracticeReviewState
import ua.syt0r.kanji.presentation.screen.main.screen.practice_letter.data.LetterPromptMode
import kotlin.math.min

private const val NoTranslationLayoutPreviewWordsLimit = 5

data class WritingPracticeInfoSectionData(
    val characterData: LetterPracticeItemData.WritingData,
    val isStudyMode: Boolean,
    val revealCharacter: Boolean,
    val layoutConfiguration: LetterPracticeLayoutConfiguration.WritingLayoutConfiguration
)

@Composable
fun State<LetterPracticeReviewState.Writing>.asInfoSectionState(
    layoutConfiguration: LetterPracticeLayoutConfiguration.WritingLayoutConfiguration
): State<WritingPracticeInfoSectionData> {
    return remember {
        derivedStateOf {
            val currentState = value
            val writerState = currentState.writerState.value
            val revealCharacter = writerState.progress.value !is CharacterWritingProgress.Writing

            when (val configuration = writerState.configuration) {
                CharacterWriterConfiguration.CharacterInput -> {
                    WritingPracticeInfoSectionData(
                        characterData = currentState.itemData,
                        isStudyMode = false,
                        revealCharacter = revealCharacter,
                        layoutConfiguration = layoutConfiguration
                    )
                }

                is CharacterWriterConfiguration.StrokeInput -> {
                    WritingPracticeInfoSectionData(
                        characterData = currentState.itemData,
                        isStudyMode = configuration.isStudyMode,
                        revealCharacter = revealCharacter,
                        layoutConfiguration = layoutConfiguration
                    )
                }
            }
        }
    }
}

private val MaxTransitionSlideDistance = 200.dp

@Composable
fun LetterPracticeWritingInfoSection(
    state: State<WritingPracticeInfoSectionData>,
    onExpressionsClick: () -> Unit,
    onExpressionSectionCoordinatesUpdate: (LayoutCoordinates?) -> Unit,
    speakKana: (KanaReading) -> Unit,
    extraBottomPaddingState: State<Dp> = rememberUpdatedState(0.dp),
    modifier: Modifier = Modifier,
) {

    val transition = updateTransition(
        targetState = state.value,
        label = "Content Change Transition"
    )

    val density = LocalDensity.current

    transition.AnimatedContent(
        contentKey = { it.characterData.character to it.isStudyMode },
        modifier = modifier,
        transitionSpec = {
            val enterTransition = slideInHorizontally {
                min(it / 3, with(density) { MaxTransitionSlideDistance.roundToPx() })
            } + fadeIn()
            val exitTransition = slideOutHorizontally {
                -min(it / 3, with(density) { MaxTransitionSlideDistance.roundToPx() })
            } + fadeOut()
            enterTransition togetherWith exitTransition using SizeTransform(clip = false)
        }
    ) { currentSectionData ->

        val scrollStateResetKey = currentSectionData.run { characterData.character to isStudyMode }
        val scrollState = remember(scrollStateResetKey) { ScrollState(0) }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val questionMode = currentSectionData.layoutConfiguration.questionMode
            val answerMode = currentSectionData.layoutConfiguration.answerMode
            val revealInfo = currentSectionData.revealCharacter || currentSectionData.isStudyMode

            LetterPromptBadgeRow(
                questionMode = questionMode,
                answerMode = answerMode
            )

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    when (currentSectionData.characterData) {
                        is LetterPracticeItemData.KanaWritingData -> {
                            val autoPlay = currentSectionData.layoutConfiguration.kanaAutoPlay
                            KanaDetails(
                                details = currentSectionData.characterData,
                                isStudyMode = currentSectionData.isStudyMode,
                                reveal = revealInfo,
                                questionMode = questionMode,
                                answerMode = answerMode,
                                autoPlay = autoPlay,
                                toggleAutoPlay = { autoPlay.value = autoPlay.value.not() },
                                speakKana = speakKana
                            )
                        }

                        is LetterPracticeItemData.KanjiWritingData -> {
                            val highlightRadicals = currentSectionData.layoutConfiguration.radicalsHighlight
                            KanjiDetails(
                                details = currentSectionData.characterData,
                                isStudyMode = currentSectionData.isStudyMode,
                                reveal = revealInfo,
                                questionMode = questionMode,
                                answerMode = answerMode,
                                noTranslationsLayout = currentSectionData.layoutConfiguration.noTranslationsLayout,
                                shouldHighlightRadicals = highlightRadicals,
                                toggleRadicalsHighlight = {
                                    highlightRadicals.value = highlightRadicals.value.not()
                                }
                            )
                        }
                    }
                }
            }

            val examples = currentSectionData.characterData.examples

            if (examples.total != 0) {
                ExpressionsSection(
                    letter = currentSectionData.characterData.character,
                    reveal = currentSectionData.run { revealCharacter || isStudyMode },
                    totalExamplesCount = examples.total,
                    examples = examples.list.value,
                    isNoTranslationLayout = currentSectionData.layoutConfiguration.noTranslationsLayout,
                    onClick = onExpressionsClick,
                    modifier = Modifier.onGloballyPositioned {
                        if (state.value == currentSectionData)
                            onExpressionSectionCoordinatesUpdate(it)
                    }
                )
            } else {
                LaunchedEffect(Unit) {
                    if (state.value == currentSectionData)
                        onExpressionSectionCoordinatesUpdate(null)
                }
            }

            Spacer(modifier = Modifier.height(extraBottomPaddingState.value))

        }

    }

}

@Composable
private fun ColumnScope.KanaDetails(
    details: LetterPracticeItemData.KanaWritingData,
    isStudyMode: Boolean,
    reveal: Boolean,
    questionMode: LetterPromptMode,
    answerMode: LetterPromptMode,
    autoPlay: State<Boolean>,
    toggleAutoPlay: () -> Unit,
    speakKana: (KanaReading) -> Unit
) {

    if (isStudyMode || (!reveal && (questionMode == LetterPromptMode.Character || questionMode == LetterPromptMode.Reading))) {
        Kanji(
            strokes = details.strokes,
            modifier = Modifier.size(80.dp).align(Alignment.CenterHorizontally)
        )
    }

    if (reveal) {
        LetterPracticeKanaInfo(
            kanaSystem = details.kanaSystem,
            reading = details.reading,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
    } else {
        when (questionMode) {
            LetterPromptMode.Character -> Unit
            LetterPromptMode.Reading -> {
                Text(
                    text = details.kanaSystem.resolveString(),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
            LetterPromptMode.Romaji -> {
                Text(
                    text = details.reading.nihonShiki,
                    style = MaterialTheme.typography.displaySmall,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                details.reading.alternative?.let { alternativeReadings ->
                    Text(
                        text = resolveString { commonPractice.additionalKanaReadingsNote(alternativeReadings) },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                }
            }
            LetterPromptMode.Meaning -> {
                Text(
                    text = details.kanaSystem.resolveString(),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        }
    }

    if (reveal || answerMode != LetterPromptMode.Romaji) {
        KanaVoiceMenu(
            autoPlayEnabled = autoPlay,
            clickable = true,
            onAutoPlayToggleClick = toggleAutoPlay,
            onSpeakClick = { speakKana(details.reading) }
        )
    }

}

@Composable
private fun ColumnScope.KanjiDetails(
    details: LetterPracticeItemData.KanjiWritingData,
    isStudyMode: Boolean,
    reveal: Boolean,
    questionMode: LetterPromptMode,
    answerMode: LetterPromptMode,
    noTranslationsLayout: Boolean,
    shouldHighlightRadicals: State<Boolean>,
    toggleRadicalsHighlight: () -> Unit,
) {
    val showMeanings = (reveal && (!noTranslationsLayout || answerMode == LetterPromptMode.Meaning)) ||
            (!reveal && !noTranslationsLayout && questionMode == LetterPromptMode.Meaning)
    val showKanjiPreview = isStudyMode || (!reveal && questionMode == LetterPromptMode.Character)

    when {
        !showMeanings -> {
            if (showKanjiPreview) {
                AnimatedKanjiSection(
                    strokes = details.strokes,
                    radicals = details.radicals,
                    shouldHighlightRadicals = shouldHighlightRadicals,
                    toggleRadicalsHighlight = toggleRadicalsHighlight,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            } else if (!reveal && questionMode == LetterPromptMode.Meaning && noTranslationsLayout) {
                Text(
                    text = resolveString { letterPractice.noKanjiTranslationsLabel },
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        }

        else -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (showKanjiPreview) {
                    AnimatedKanjiSection(
                        strokes = details.strokes,
                        radicals = details.radicals,
                        shouldHighlightRadicals = shouldHighlightRadicals,
                        toggleRadicalsHighlight = toggleRadicalsHighlight
                    )
                }

                KanjiMeanings(
                    meanings = details.meanings,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    if (reveal || questionMode == LetterPromptMode.Reading) {
        KanjiReadingsContainer(
            on = details.on,
            kun = details.kun,
            modifier = Modifier.fillMaxWidth()
        )
    }

    if (questionMode == LetterPromptMode.Romaji || (reveal && answerMode == LetterPromptMode.Romaji)) {
        val romajiOn = details.on
            .map { it.substringBefore('.').trim('-').kanaToRomaji().trim() }
            .filter { it.isNotBlank() }
        val romajiKun = details.kun
            .map { it.substringBefore('.').trim('-').kanaToRomaji().trim() }
            .filter { it.isNotBlank() }
        if (romajiOn.isNotEmpty() || romajiKun.isNotEmpty()) {
            KanjiReadingsContainer(
                on = romajiOn,
                kun = romajiKun,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (reveal && details.variants != null) {
        KanjiVariantsRow(details.variants)

        val unicodeHex = details.character.first().getUnicodeHex()
        Text(text = resolveString { letterPractice.unicodeTitle(unicodeHex) })

        Text(text = resolveString { letterPractice.strokeCountTitle(details.strokes.size) })
    } else {
        Text(text = resolveString { letterPractice.strokeCountTitle(details.strokes.size) })
    }

}

@Composable
private fun AnimatedKanjiSection(
    strokes: List<Path>,
    radicals: List<CharacterRadical>,
    shouldHighlightRadicals: State<Boolean>,
    toggleRadicalsHighlight: () -> Unit,
    modifier: Modifier = Modifier
) {

    val radicalsTransition = updateTransition(
        targetState = shouldHighlightRadicals.value,
        label = "Radical highlight transition"
    )

    radicalsTransition.AnimatedContent(
        modifier = modifier
            .size(80.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = toggleRadicalsHighlight),
        transitionSpec = { fadeIn() togetherWith fadeOut() }
    ) { shouldHighlight ->

        when (shouldHighlight) {
            true -> RadicalKanji(
                strokes = getColoredKanjiStrokes(
                    strokes = strokes,
                    radicalToStrokeRangeList = radicals.map {
                        val radicalStrokeRange =
                            it.startPosition until (it.startPosition + it.strokesCount)
                        it.radical to radicalStrokeRange
                    }
                ),
                modifier = Modifier.fillMaxSize()
            )

            false -> Kanji(
                strokes = strokes,
                modifier = Modifier.fillMaxSize()
            )
        }

    }

}

@Composable
private fun KanjiMeanings(
    meanings: List<String>,
    modifier: Modifier = Modifier
) {

    if (meanings.isNotEmpty()) {
        Text(
            text = meanings.joinToString(),
            style = MaterialTheme.typography.headlineSmall,
            modifier = modifier
        )
    }

}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExpressionsSection(
    letter: String,
    reveal: Boolean,
    totalExamplesCount: Int,
    examples: List<LetterPracticeExampleWord>,
    isNoTranslationLayout: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(start = 16.dp, top = 16.dp)
    ) {

        Text(
            text = resolveString { letterPractice.headerWordsMessage(totalExamplesCount) },
            style = MaterialTheme.typography.titleLarge
        )

        Row(verticalAlignment = Alignment.Bottom) {

            FlowRow(
                modifier = Modifier
                    .weight(1f)
                    .padding(bottom = 16.dp, top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                maxLines = 1
            ) {
                if (isNoTranslationLayout) {
                    examples.take(NoTranslationLayoutPreviewWordsLimit).forEach { exampleWord ->
                        when {
                            reveal && exampleWord.romaji != null -> Text(exampleWord.romaji)
                            else -> {
                                val string = exampleWord.word.reading.formattedFurigana()
                                    .let { if (reveal) it else it.withEncodedText(letter) }
                                FuriganaText(string)
                            }
                        }
                    }
                } else {
                    WritingPracticeVocabHeadline(
                        word = examples.first(),
                        reveal = reveal,
                        letter = letter
                    )
                }

            }

            IconButton(
                onClick = onClick,
                modifier = Modifier.padding(bottom = 4.dp)
            ) {
                Icon(Icons.Default.KeyboardArrowDown, null)
            }

        }

    }

}
