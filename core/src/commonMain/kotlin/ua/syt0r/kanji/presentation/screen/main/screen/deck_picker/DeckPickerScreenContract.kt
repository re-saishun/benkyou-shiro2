package ua.syt0r.kanji.presentation.screen.main.screen.deck_picker

import kotlinx.coroutines.flow.StateFlow
import ua.syt0r.kanji.core.learn.PackSourceTab
import ua.syt0r.kanji.core.packs.RemoteStudyPack
import ua.syt0r.kanji.presentation.screen.main.screen.deck_picker.data.DeckPickerCategory
import ua.syt0r.kanji.presentation.screen.main.screen.deck_picker.data.DeckPickerScreenConfiguration

interface DeckPickerScreenContract {

    interface ViewModel {
        val state: StateFlow<ScreenState>
        val packsCatalogState: StateFlow<PacksCatalogState>
        val packSource: StateFlow<PackSourceTab>
        fun loadData(configuration: DeckPickerScreenConfiguration)
        fun setPackSource(source: PackSourceTab)
        fun loadPacksCatalog(forceRefresh: Boolean = false)
        fun downloadPack(pack: RemoteStudyPack)
    }

    sealed class ScreenState {

        object Loading : ScreenState()

        data class Loaded(
            val categories: List<DeckPickerCategory>
        ) : ScreenState()

    }

    sealed class PacksCatalogState {
        object Idle : PacksCatalogState()
        object Loading : PacksCatalogState()
        data class Error(val message: String) : PacksCatalogState()
        data class Loaded(
            val packs: List<RemoteStudyPack>,
            val downloadingIds: Set<String> = emptySet(),
            val error: String? = null
        ) : PacksCatalogState()
    }

}
