package ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ua.syt0r.kanji.presentation.common.resources.string.resolveString
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.FlashcardPracticeAnswerButtonsRow
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeAnswer
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeAnswers
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.VocabQuestionMode
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.VocabReviewState
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.sanitizePickerMeaningPrompt

@Composable
fun VocabPracticeFlashcardUI(
    reviewState: VocabReviewState.Flashcard,
    answers: PracticeAnswers,
    onRevealAnswerClick: () -> Unit,
    onNextClick: (PracticeAnswer) -> Unit,
    onInfoClick: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        val isAnswerShown = reviewState.showAnswer.value

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            VocabPromptBadgeRow(
                questionMode = reviewState.questionMode,
                answerMode = reviewState.answerMode
            )

            val questionTitle = resolveString(reviewState.questionMode.titleResolver)
            val questionBadge = resolveString { commonPractice.questionPromptBadge(questionTitle) }

            when (reviewState.questionMode) {
                VocabQuestionMode.Word -> {
                    VocabPromptCard(
                        badge = questionBadge,
                        subtitle = if (isAnswerShown) reviewState.romaji else null
                    ) {
                        VocabAdaptiveFuriganaText(
                            furiganaString = if (isAnswerShown) reviewState.reading else reviewState.noFuriganaReading
                        )
                    }
                }

                VocabQuestionMode.Kana -> {
                    VocabPromptCard(
                        badge = questionBadge,
                        subtitle = if (isAnswerShown) reviewState.romaji else null
                    ) {
                        VocabAdaptiveFuriganaText(
                            furiganaString = if (isAnswerShown) reviewState.reading else reviewState.kanaOnlyReading
                        )
                    }
                }

                VocabQuestionMode.Romaji -> {
                    VocabPromptCard(
                        badge = questionBadge
                    ) {
                        VocabAdaptiveRomajiText(romaji = reviewState.romaji)
                    }
                }

                VocabQuestionMode.Meaning -> {
                    val displayedMeaning = if (isAnswerShown) {
                        reviewState.meaning
                    } else {
                        sanitizePickerMeaningPrompt(reviewState.meaning, reviewState.romaji)
                    }
                    VocabMeaningCard(
                        meaning = displayedMeaning,
                        romaji = if (isAnswerShown) reviewState.romaji else null,
                        infoEnabled = isAnswerShown,
                        onInfoClick = onInfoClick
                    )
                }
            }

            if (!isAnswerShown &&
                reviewState.questionMode == VocabQuestionMode.Word &&
                reviewState.answerMode == VocabQuestionMode.Meaning
            ) {
                reviewState.exampleSentence?.let { sentence ->
                    VocabExampleSentenceCard(
                        text = sentence.text,
                        furigana = sentence.furigana,
                        translation = sentence.translation,
                        showTranslation = false
                    )
                }
            }

            AnimatedVisibility(
                visible = isAnswerShown,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    val hasReadingCardAbove = reviewState.questionMode == VocabQuestionMode.Word ||
                            reviewState.questionMode == VocabQuestionMode.Kana
                    val hasMeaningCardAbove = reviewState.questionMode == VocabQuestionMode.Meaning
                    val hasRomajiCardAbove = reviewState.questionMode == VocabQuestionMode.Romaji
                    val answerTitle = resolveString(reviewState.answerMode.titleResolver)
                    val answerBadge = resolveString { commonPractice.answerPromptBadge(answerTitle) }

                    val showMeaningBlock: @Composable () -> Unit = {
                        VocabMeaningCard(
                            meaning = reviewState.meaning,
                            romaji = reviewState.romaji,
                            infoEnabled = true,
                            onInfoClick = onInfoClick
                        )
                    }

                    val showFullReadingBlock: @Composable (String) -> Unit = { badge ->
                        VocabPromptCard(
                            badge = badge,
                            subtitle = if (hasRomajiCardAbove) null else reviewState.romaji
                        ) {
                            VocabAdaptiveFuriganaText(furiganaString = reviewState.reading)
                        }
                    }

                    when (reviewState.answerMode) {
                        VocabQuestionMode.Word -> {
                            showFullReadingBlock(answerBadge)
                            if (!hasMeaningCardAbove) showMeaningBlock()
                        }

                        VocabQuestionMode.Kana -> {
                            VocabPromptCard(
                                badge = answerBadge,
                                subtitle = if (hasRomajiCardAbove) null else reviewState.romaji
                            ) {
                                VocabAdaptiveFuriganaText(furiganaString = reviewState.kanaOnlyReading)
                            }
                            if (!hasMeaningCardAbove) showMeaningBlock()
                        }

                        VocabQuestionMode.Romaji -> {
                            VocabPromptCard(
                                badge = answerBadge
                            ) {
                                VocabAdaptiveRomajiText(romaji = reviewState.romaji)
                            }
                            if (!hasReadingCardAbove) {
                                showFullReadingBlock(resolveString { vocabPractice.readingLabel })
                            }
                            if (!hasMeaningCardAbove) showMeaningBlock()
                        }

                        VocabQuestionMode.Meaning -> {
                            if (!hasMeaningCardAbove) showMeaningBlock()
                            if (!hasReadingCardAbove) {
                                showFullReadingBlock(resolveString { vocabPractice.readingLabel })
                            }
                        }
                    }

                    reviewState.exampleSentence?.let { sentence ->
                        VocabExampleSentenceCard(
                            text = sentence.text,
                            furigana = sentence.furigana,
                            translation = sentence.translation,
                            showTranslation = true
                        )
                    }
                }
            }
        }

        FlashcardPracticeAnswerButtonsRow(
            answers = answers,
            showAnswer = reviewState.showAnswer,
            onRevealAnswerClick = onRevealAnswerClick,
            onAnswerClick = { answer ->
                val updatedAnswer = answer.copy(
                    mistakes = if (answer == answers.again) 1 else 0
                )
                onNextClick(updatedAnswer)
            }
        )
    }
}
