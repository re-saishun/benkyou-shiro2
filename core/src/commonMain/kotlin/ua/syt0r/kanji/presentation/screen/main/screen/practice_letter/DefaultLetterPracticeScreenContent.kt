package ua.syt0r.kanji.presentation.screen.main.screen.practice_letter

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import ua.syt0r.kanji.presentation.screen.main.MainDestination
import ua.syt0r.kanji.presentation.screen.main.MainNavigationState
import ua.syt0r.kanji.presentation.screen.main.screen.feedback.FeedbackScreen
import ua.syt0r.kanji.presentation.screen.main.screen.feedback.FeedbackTopic
import ua.syt0r.kanji.presentation.screen.main.screen.info.InfoScreenData
import ua.syt0r.kanji.presentation.screen.main.screen.info.toInfoScreenData
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.CreatorCreditOverlay
import ua.syt0r.kanji.presentation.screen.main.screen.practice_letter.data.LetterPracticeScreenConfiguration
import ua.syt0r.kanji.presentation.screen.main.screen.practice_letter.ui.LetterPracticeScreenUI

object DefaultLetterPracticeScreenContent : LetterPracticeScreenContract.Content {

    @Composable
    override fun invoke(
        configuration: LetterPracticeScreenConfiguration,
        mainNavigationState: MainNavigationState,
        viewModel: LetterPracticeScreenContract.ViewModel
    ) {
        var showCreatorSplash by remember { mutableStateOf(false) }

        LaunchedEffect(Unit) {
            viewModel.initialize(configuration)
        }

        if (showCreatorSplash) {
            CreatorCreditOverlay(
                deckTitle = configuration.deckTitle,
                creatorName = configuration.creatorName,
                onContinue = {
                    showCreatorSplash = false
                    viewModel.configure()
                }
            )
            return
        }

        LetterPracticeScreenUI(
            state = viewModel.state,
            navigateBack = { mainNavigationState.navigateBack() },
            navigateToWordFeedback = {
                val feedbackTopic = FeedbackTopic.Expression(it.id, FeedbackScreen.WritingPractice)
                val destination = MainDestination.Feedback(feedbackTopic)
                mainNavigationState.navigate(destination)
            },
            onSaveConfiguration = { viewModel.saveConfiguration() },
            onConfigured = {
                if (configuration.isShared && configuration.creatorName.isNotBlank()) {
                    showCreatorSplash = true
                } else {
                    viewModel.configure()
                }
            },
            speakKana = { viewModel.speakKana(it) },
            onNextClick = { viewModel.submitAnswer(it) },
            onWordClick = {
                val destination = MainDestination.Info(it.toInfoScreenData())
                mainNavigationState.navigate(destination)
            },
            onSummaryItemCLick = {
                mainNavigationState.navigate(MainDestination.Info(InfoScreenData.Letter(it.letter)))
            },
            finishPractice = { viewModel.finishPractice() },
            onPracticeCompleted = { mainNavigationState.navigateBack() },
        )

    }

}