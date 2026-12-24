package ua.syt0r.kanji.presentation.screen.main.screen.home.screen.vocab_dashboard

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import ua.syt0r.kanji.presentation.getMultiplatformViewModel
import ua.syt0r.kanji.presentation.screen.main.MainDestination
import ua.syt0r.kanji.presentation.screen.main.MainNavigationState
import ua.syt0r.kanji.presentation.screen.main.screen.deck_details.data.DeckDetailsScreenConfiguration
import ua.syt0r.kanji.presentation.screen.main.screen.deck_edit.DeckEditScreenConfiguration
import ua.syt0r.kanji.presentation.screen.main.screen.deck_picker.data.DeckPickerScreenConfiguration
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.VocabPracticeScreenConfiguration

@Composable
fun VocabDashboardScreen(
    mainNavigationState: MainNavigationState,
    viewModel: VocabDashboardScreenContract.ViewModel = getMultiplatformViewModel()
) {

    VocabDashboardScreenUI(
        screenState = viewModel.screenState.collectAsState(),
        showArchived = viewModel.showArchived.collectAsState(),
        shareBusy = viewModel.shareBusy.collectAsState(),
        shareMessage = viewModel.shareMessage.collectAsState(),
        mergeDecks = { viewModel.mergeDecks(it) },
        sortDecks = { viewModel.sortDecks(it) },
        deleteDecks = { viewModel.deleteDecks(it) },
        onToggleArchivedView = { viewModel.toggleArchivedView() },
        onUngroupAccordion = { viewModel.ungroupAccordion(it) },
        onUpdateAccordionGroup = { id, title, deckIds -> viewModel.updateAccordionGroup(id, title, deckIds) },
        onAddDecksToGroup = { groupId, deckIds -> viewModel.addDecksToGroup(groupId, deckIds) },
        onSetDeckArchived = { id, archived -> viewModel.setDeckArchived(id, archived) },
        onSetGroupArchived = { id, archived -> viewModel.setGroupArchived(id, archived) },
        onExportDeckJson = { viewModel.exportDeckJson(it) },
        onExportGroupJson = { viewModel.exportGroupJson(it) },
        onShareDeckToDatabase = { id, title, creator -> viewModel.shareDeckToDatabase(id, title, creator) },
        onShareGroupToDatabase = { id, title, creator -> viewModel.shareGroupToDatabase(id, title, creator) },
        onClearShareMessage = { viewModel.clearShareMessage() },
        createDeck = {
            val destination = MainDestination.DeckPicker(DeckPickerScreenConfiguration.Vocab)
            mainNavigationState.navigate(destination)
        },
        navigateToDeckDetails = {
            val configuration = DeckDetailsScreenConfiguration.VocabDeck(it.deckId)
            mainNavigationState.navigate(MainDestination.DeckDetails(configuration))
        },
        navigateToDeckEdit = {
            val configuration = DeckEditScreenConfiguration.VocabDeck.Edit(it.title, it.deckId)
            mainNavigationState.navigate(MainDestination.DeckEdit(configuration))
        },
        startQuickPractice = { item, practiceType, words, meta ->
            val configuration = VocabPracticeScreenConfiguration(
                cards = words.map { VocabPracticeScreenConfiguration.Card(it, item.deckId) },
                practiceType = practiceType,
                deckTitle = item.title,
                creatorName = meta?.creator.orEmpty(),
                isShared = meta?.isShared == true
            )
            mainNavigationState.navigate(MainDestination.VocabPractice(configuration))
        },
        startGroupPractice = { group, practiceType ->
            val cards = group.decks.flatMap { deck ->
                val progress = deck.studyProgress.getValue(practiceType)
                val target = (progress.dailyNew + progress.dailyDue).ifEmpty { progress.all }
                target.map { VocabPracticeScreenConfiguration.Card(it, deck.deckId) }
            }
            if (cards.isNotEmpty()) {
                val configuration = VocabPracticeScreenConfiguration(
                    cards = cards,
                    practiceType = practiceType,
                    deckTitle = group.title,
                    creatorName = group.creator,
                    isShared = group.isShared
                )
                mainNavigationState.navigate(MainDestination.VocabPractice(configuration))
            }
        }
    )

}