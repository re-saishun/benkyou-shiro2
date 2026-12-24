package ua.syt0r.kanji.presentation.screen.main.screen.practice_grammar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import ua.syt0r.kanji.presentation.getMultiplatformViewModel
import ua.syt0r.kanji.presentation.screen.main.MainNavigationState
import ua.syt0r.kanji.presentation.screen.main.screen.practice_grammar.data.GrammarPracticeScreenConfiguration

@Composable
fun GrammarPracticeScreen(
    configuration: GrammarPracticeScreenConfiguration,
    mainNavigationState: MainNavigationState,
    viewModel: GrammarPracticeScreenContract.ViewModel = getMultiplatformViewModel()
) {

    LaunchedEffect(Unit) {
        viewModel.initialize(configuration)
    }

    GrammarPracticeScreenUI(
        state = viewModel.state.collectAsState(),
        onDismissCreatorCredit = { viewModel.dismissCreatorCredit() },
        onPreviousRead = { viewModel.previousReadItem() },
        onNextRead = { viewModel.nextReadItem() },
        onQuizOptionSelected = { viewModel.selectQuizOption(it) },
        onTestOptionSelected = { viewModel.selectTestOption(it) },
        onRetryTestGeneration = { viewModel.retryTestGeneration() },
        onTranslateReference = { viewModel.translateReference(it) },
        onAddWordToVocabDeck = { word, deckId, newTitle ->
            viewModel.addWordToVocabDeck(word, deckId, newTitle)
        },
        onClearVocabSaveMessage = { viewModel.clearVocabSaveMessage() },
        onNext = { viewModel.next() },
        onFinishPractice = { viewModel.finishPractice() },
        navigateBack = { mainNavigationState.navigateBack() }
    )

}
