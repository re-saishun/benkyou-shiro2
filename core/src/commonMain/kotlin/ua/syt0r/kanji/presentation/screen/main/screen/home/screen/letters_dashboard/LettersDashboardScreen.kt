package ua.syt0r.kanji.presentation.screen.main.screen.home.screen.letters_dashboard

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import ua.syt0r.kanji.presentation.getMultiplatformViewModel
import ua.syt0r.kanji.presentation.screen.main.MainDestination
import ua.syt0r.kanji.presentation.screen.main.MainNavigationState
import ua.syt0r.kanji.presentation.screen.main.screen.deck_details.data.DeckDetailsScreenConfiguration
import ua.syt0r.kanji.presentation.screen.main.screen.deck_edit.DeckEditScreenConfiguration
import ua.syt0r.kanji.presentation.screen.main.screen.deck_picker.data.DeckPickerScreenConfiguration
import ua.syt0r.kanji.presentation.screen.main.screen.practice_letter.data.LetterPracticeScreenConfiguration

@Composable
fun LettersDashboardScreen(
    mainNavigationState: MainNavigationState,
    viewModel: LettersDashboardScreenContract.ViewModel = getMultiplatformViewModel()
) {

    LettersDashboardScreenUI(
        state = viewModel.state,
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
        navigateToDeckDetails = {
            val configuration = DeckDetailsScreenConfiguration.LetterDeck(it.deckId)
            mainNavigationState.navigate(MainDestination.DeckDetails(configuration))
        },
        navigateToDeckEdit = {
            val configuration = DeckEditScreenConfiguration.LetterDeck.Edit(it.title, it.deckId)
            mainNavigationState.navigate(MainDestination.DeckEdit(configuration))
        },
        startQuickPractice = { item, practiceType, letters, meta ->
            val destination = MainDestination.LetterPractice(
                configuration = LetterPracticeScreenConfiguration(
                    cards = letters.map { LetterPracticeScreenConfiguration.Card(it, item.deckId) },
                    practiceType = practiceType,
                    deckTitle = item.title,
                    creatorName = meta?.creator.orEmpty(),
                    isShared = meta?.isShared == true
                )
            )
            mainNavigationState.navigate(destination)
        },
        startGroupPractice = { group, practiceType ->
            val cards = group.decks.flatMap { deck ->
                val progress = deck.studyProgress.getValue(practiceType)
                val target = (progress.dailyNew + progress.dailyDue).ifEmpty { progress.all }
                target.map { LetterPracticeScreenConfiguration.Card(it, deck.deckId) }
            }
            if (cards.isNotEmpty()) {
                val destination = MainDestination.LetterPractice(
                    configuration = LetterPracticeScreenConfiguration(
                        cards = cards,
                        practiceType = practiceType,
                        deckTitle = group.title,
                        creatorName = group.creator,
                        isShared = group.isShared
                    )
                )
                mainNavigationState.navigate(destination)
            }
        },
        navigateToDeckPicker = {
            val destination = MainDestination.DeckPicker(DeckPickerScreenConfiguration.Letters)
            mainNavigationState.navigate(destination)
        }
    )

}
