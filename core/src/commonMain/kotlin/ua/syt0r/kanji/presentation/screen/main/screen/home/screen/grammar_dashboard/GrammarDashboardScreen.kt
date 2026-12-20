package ua.syt0r.kanji.presentation.screen.main.screen.home.screen.grammar_dashboard

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import ua.syt0r.kanji.presentation.getMultiplatformViewModel
import ua.syt0r.kanji.presentation.screen.main.MainDestination
import ua.syt0r.kanji.presentation.screen.main.MainNavigationState
import ua.syt0r.kanji.presentation.screen.main.screen.practice_grammar.data.GrammarPracticeScreenConfiguration
import ua.syt0r.kanji.presentation.screen.main.screen.practice_grammar.data.GrammarReadMode

@Composable
fun GrammarDashboardScreen(
    mainNavigationState: MainNavigationState,
    viewModel: GrammarDashboardScreenContract.ViewModel = getMultiplatformViewModel()
) {

    GrammarDashboardScreenUI(
        screenState = viewModel.screenState.collectAsState(),
        catalogState = viewModel.catalogState.collectAsState(),
        geminiApiKey = viewModel.geminiApiKey.collectAsState(),
        onCatalogOpened = { viewModel.loadCatalog(forceRefresh = false) },
        onCatalogRefresh = { viewModel.loadCatalog(forceRefresh = true) },
        onDownloadPack = { viewModel.downloadPack(it) },
        onCreateEmptyDeck = { viewModel.createEmptyDeck(it) },
        onDeleteDeck = { viewModel.deleteDeck(it.deckId) },
        onDeleteDecks = { viewModel.deleteDecks(it) },
        onMergeDecks = { title, ids -> viewModel.mergeDecks(title, ids) },
        onSortDecks = { ids, sortByTime -> viewModel.sortDecks(ids, sortByTime) },
        onSaveGeminiApiKey = { viewModel.saveGeminiApiKey(it) },
        onStartPractice = { deck, practiceItem, readMode ->
            val isCompleted = practiceItem.combinedCards.isEmpty()
            val cardsToPass = if (isCompleted) practiceItem.allCards else practiceItem.combinedCards
            val configuration = GrammarPracticeScreenConfiguration(
                cards = cardsToPass,
                practiceType = practiceItem.practiceType,
                readMode = readMode,
                deckId = deck.deckId,
                isReplay = isCompleted
            )
            mainNavigationState.navigate(MainDestination.GrammarPractice(configuration))
        }
    )

}
