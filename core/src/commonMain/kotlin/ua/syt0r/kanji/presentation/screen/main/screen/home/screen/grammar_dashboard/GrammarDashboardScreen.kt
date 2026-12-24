package ua.syt0r.kanji.presentation.screen.main.screen.home.screen.grammar_dashboard

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import ua.syt0r.kanji.presentation.common.ScreenGrammarPracticeType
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
        furiganaEnabled = viewModel.furiganaEnabled.collectAsState(),
        selectedContentType = viewModel.selectedContentType.collectAsState(),
        catalogSource = viewModel.catalogSource.collectAsState(),
        showArchived = viewModel.showArchived.collectAsState(),
        shareBusy = viewModel.shareBusy.collectAsState(),
        shareMessage = viewModel.shareMessage.collectAsState(),
        onSelectContentType = { viewModel.selectContentType(it) },
        onSelectCatalogSource = { viewModel.setCatalogSource(it) },
        onToggleArchivedView = { viewModel.toggleArchivedView() },
        onCatalogOpened = { viewModel.loadCatalog(forceRefresh = false) },
        onCatalogRefresh = { viewModel.loadCatalog(forceRefresh = true) },
        onDownloadPack = { viewModel.downloadPack(it) },
        onCreateEmptyDeck = { viewModel.createEmptyDeck(it) },
        onCreateStructuredDeck = { title, level, description, points ->
            viewModel.createStructuredDeck(title, level, description, points)
        },
        onOpenCreateEmptyScreen = { contentType, draftTitle ->
            mainNavigationState.navigate(
                MainDestination.CreateLearnDeck(
                    contentType = contentType.apiValue,
                    initialTitle = draftTitle
                )
            )
        },
        onDeleteDeck = { viewModel.deleteDeck(it.deckId) },
        onDeleteDecks = { viewModel.deleteDecks(it) },
        onCreateAccordionGroup = { title, ids -> viewModel.createAccordionGroup(title, ids) },
        onUngroupAccordion = { viewModel.ungroupAccordion(it) },
        onUpdateAccordionGroup = { id, title, deckIds -> viewModel.updateAccordionGroup(id, title, deckIds) },
        onAddDecksToGroup = { groupId, deckIds -> viewModel.addDecksToGroup(groupId, deckIds) },
        onSetDeckArchived = { deckId, archived -> viewModel.setDeckArchived(deckId, archived) },
        onSetGroupArchived = { groupId, archived -> viewModel.setGroupArchived(groupId, archived) },
        onSortDecks = { ids, sortByTime -> viewModel.sortDecks(ids, sortByTime) },
        onSaveLearnSettings = { key, furigana -> viewModel.saveLearnSettings(key, furigana) },
        onExportDeckJson = { viewModel.exportDeckJson(it) },
        onExportGroupJson = { viewModel.exportGroupJson(it) },
        onShareDeckToDatabase = { deckId, title, creator ->
            viewModel.shareDeckToDatabase(deckId, title, creator)
        },
        onShareGroupToDatabase = { groupId, title, creator ->
            viewModel.shareGroupToDatabase(groupId, title, creator)
        },
        onClearShareMessage = { viewModel.clearShareMessage() },
        onStartPractice = { deck, practiceItem ->
            val isCompleted = practiceItem.combinedCards.isEmpty()
            val cardsToPass = if (isCompleted) practiceItem.allCards else practiceItem.combinedCards
            val configuration = GrammarPracticeScreenConfiguration(
                cards = cardsToPass,
                practiceType = practiceItem.practiceType,
                readMode = GrammarReadMode.Notebook,
                deckId = deck.deckId,
                isReplay = isCompleted,
                contentType = deck.contentType.apiValue,
                deckTitle = deck.title,
                creatorName = deck.creator,
                isShared = deck.isShared
            )
            mainNavigationState.navigate(MainDestination.GrammarPractice(configuration))
        },
        onStartGroupRead = { group ->
            val readCards = group.decks.flatMap { deck ->
                deck.practiceItems
                    .firstOrNull { it.practiceType == ScreenGrammarPracticeType.Read }
                    ?.allCards
                    .orEmpty()
            }
            if (readCards.isNotEmpty()) {
                val configuration = GrammarPracticeScreenConfiguration(
                    cards = readCards,
                    practiceType = ScreenGrammarPracticeType.Read,
                    readMode = GrammarReadMode.Notebook,
                    deckId = group.decks.firstOrNull()?.deckId,
                    isReplay = false,
                    contentType = group.contentType.apiValue,
                    deckTitle = group.title,
                    creatorName = group.creator,
                    isShared = group.isShared
                )
                mainNavigationState.navigate(MainDestination.GrammarPractice(configuration))
            }
        }
    )

}
