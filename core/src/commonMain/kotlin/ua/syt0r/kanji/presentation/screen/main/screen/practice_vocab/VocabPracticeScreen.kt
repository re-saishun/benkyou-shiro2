package ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import ua.syt0r.kanji.presentation.getMultiplatformViewModel
import ua.syt0r.kanji.presentation.screen.main.MainDestination
import ua.syt0r.kanji.presentation.screen.main.MainNavigationState
import ua.syt0r.kanji.presentation.screen.main.screen.feedback.FeedbackScreen
import ua.syt0r.kanji.presentation.screen.main.screen.feedback.FeedbackTopic
import ua.syt0r.kanji.presentation.screen.main.screen.info.InfoScreenData
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.CreatorCreditOverlay
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.VocabPracticeScreenConfiguration

@Composable
fun VocabPracticeScreen(
    configuration: VocabPracticeScreenConfiguration,
    mainNavigationState: MainNavigationState,
    viewModel: VocabPracticeScreenContract.ViewModel = getMultiplatformViewModel()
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

    VocabPracticeScreenUI(
        state = viewModel.state.collectAsState(),
        onSaveConfiguration = { viewModel.saveConfiguration() },
        onConfigured = {
            if (configuration.isShared && configuration.creatorName.isNotBlank()) {
                showCreatorSplash = true
            } else {
                viewModel.configure()
            }
        },
        onFlashcardAnswerRevealClick = { viewModel.revealFlashcard() },
        onReadingPickerAnswerSelected = { viewModel.submitReadingPickerAnswer(it) },
        onNext = { viewModel.next(it) },
        onInfoClick = { mainNavigationState.navigate(MainDestination.Info(it.vocabReference)) },
        onCharacterInfoClick = { mainNavigationState.navigate(MainDestination.Info(InfoScreenData.Letter(it))) },
        onSummaryItemClick = { mainNavigationState.navigate(MainDestination.Info(it.vocabReference)) },
        onFeedback = {
            mainNavigationState.navigate(
                MainDestination.Feedback(
                    FeedbackTopic.Expression(it.id, FeedbackScreen.VocabPractice)
                )
            )
        },
        navigateBack = { mainNavigationState.navigateBack() },
        finishPractice = { viewModel.finishPractice() }
    )

}