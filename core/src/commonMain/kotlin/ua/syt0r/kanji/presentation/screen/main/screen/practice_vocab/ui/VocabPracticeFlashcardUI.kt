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
            when (reviewState.questionMode) {
                VocabQuestionMode.Kana -> {
                    VocabPromptCard(
                        badge = resolveString { vocabPractice.questionModeKana },
                        subtitle = if (isAnswerShown) reviewState.romaji else null
                    ) {
                        VocabAdaptiveFuriganaText(
                            furiganaString = if (isAnswerShown) reviewState.reading else reviewState.noFuriganaReading
                        )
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
                            VocabMeaningCard(
                                meaning = reviewState.meaning,
                                romaji = reviewState.romaji,
                                infoEnabled = true,
                                onInfoClick = onInfoClick
                            )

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

                    if (!isAnswerShown) {
                        reviewState.exampleSentence?.let { sentence ->
                            VocabExampleSentenceCard(
                                text = sentence.text,
                                furigana = sentence.furigana,
                                translation = sentence.translation,
                                showTranslation = false
                            )
                        }
                    }
                }

                VocabQuestionMode.Romaji -> {
                    VocabPromptCard(
                        badge = resolveString { vocabPractice.questionModeRomaji }
                    ) {
                        VocabAdaptiveRomajiText(romaji = reviewState.romaji)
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
                            VocabPromptCard(
                                badge = resolveString { vocabPractice.readingLabel }
                            ) {
                                VocabAdaptiveFuriganaText(furiganaString = reviewState.reading)
                            }

                            VocabMeaningCard(
                                meaning = reviewState.meaning,
                                romaji = reviewState.romaji,
                                infoEnabled = true,
                                onInfoClick = onInfoClick
                            )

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

                VocabQuestionMode.Meaning -> {
                    val displayedMeaning = if (isAnswerShown) {
                        reviewState.meaning
                    } else {
                        sanitizePickerMeaningPrompt(reviewState.meaning, reviewState.romaji)
                    }
                    VocabMeaningCard(
                        meaning = displayedMeaning,
                        romaji = reviewState.romaji,
                        infoEnabled = isAnswerShown,
                        onInfoClick = onInfoClick
                    )

                    AnimatedVisibility(
                        visible = isAnswerShown,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            VocabPromptCard(
                                badge = resolveString { vocabPractice.readingLabel },
                                subtitle = reviewState.romaji
                            ) {
                                VocabAdaptiveFuriganaText(furiganaString = reviewState.reading)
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
