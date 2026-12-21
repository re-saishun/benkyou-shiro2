package ua.syt0r.kanji.presentation.screen.main.screen.deck_picker

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ua.syt0r.kanji.core.learn.PackSourceTab
import ua.syt0r.kanji.core.packs.RemoteStudyPack
import ua.syt0r.kanji.core.packs.StudyPackCategory
import ua.syt0r.kanji.core.packs.StudyPacksService
import ua.syt0r.kanji.presentation.screen.main.screen.deck_picker.DeckPickerScreenContract.PacksCatalogState
import ua.syt0r.kanji.presentation.screen.main.screen.deck_picker.DeckPickerScreenContract.ScreenState
import ua.syt0r.kanji.presentation.screen.main.screen.deck_picker.data.DeckPickerScreenConfiguration
import ua.syt0r.kanji.presentation.screen.main.screen.deck_picker.use_case.GetDeckPickerCategoriesUseCase

class DeckPickerViewModel(
    private val viewModelScope: CoroutineScope,
    private val getDeckPickerCategoriesUseCase: GetDeckPickerCategoriesUseCase,
    private val studyPacksService: StudyPacksService
) : DeckPickerScreenContract.ViewModel {

    private val _state = MutableStateFlow<ScreenState>(ScreenState.Loading)
    override val state: StateFlow<ScreenState> = _state

    private val _packsCatalogState = MutableStateFlow<PacksCatalogState>(PacksCatalogState.Idle)
    override val packsCatalogState: StateFlow<PacksCatalogState> = _packsCatalogState

    private val _packSource = MutableStateFlow(PackSourceTab.General)
    override val packSource: StateFlow<PackSourceTab> = _packSource.asStateFlow()

    private lateinit var configuration: DeckPickerScreenConfiguration
    private var packsJob: Job? = null

    override fun loadData(configuration: DeckPickerScreenConfiguration) {
        if (::configuration.isInitialized) return
        this.configuration = configuration

        viewModelScope.launch {
            _state.value = ScreenState.Loaded(
                categories = getDeckPickerCategoriesUseCase(configuration)
            )
        }
    }

    override fun setPackSource(source: PackSourceTab) {
        if (_packSource.value == source) return
        _packSource.value = source
        loadPacksCatalog(forceRefresh = false)
    }

    override fun loadPacksCatalog(forceRefresh: Boolean) {
        if (!::configuration.isInitialized) return
        val category = configuration.toStudyPackCategory()
        val source = _packSource.value
        packsJob?.cancel()
        packsJob = viewModelScope.launch {
            _packsCatalogState.value = PacksCatalogState.Loading
            withContext(Dispatchers.IO) {
                studyPacksService.fetchCatalog(
                    category = category,
                    forceRefresh = forceRefresh,
                    source = source
                )
            }
                .onSuccess { packs ->
                    _packsCatalogState.value = PacksCatalogState.Loaded(packs = packs)
                }
                .onFailure { error ->
                    _packsCatalogState.value = PacksCatalogState.Error(error.message ?: "Error")
                }
        }
    }

    override fun downloadPack(pack: RemoteStudyPack) {
        if (!::configuration.isInitialized) return
        val current = _packsCatalogState.value as? PacksCatalogState.Loaded ?: return
        val packId = pack.entry.id
        if (packId in current.downloadingIds) return

        _packsCatalogState.value = current.copy(
            downloadingIds = current.downloadingIds + packId,
            error = null
        )

        val category = configuration.toStudyPackCategory()
        val source = _packSource.value
        viewModelScope.launch {
            val downloadResult = withContext(Dispatchers.IO) {
                studyPacksService.downloadPack(category = category, pack = pack)
            }
            if (downloadResult.isSuccess) {
                val refreshed = withContext(Dispatchers.IO) {
                    studyPacksService.fetchCatalog(
                        category = category,
                        forceRefresh = false,
                        source = source
                    )
                }
                _packsCatalogState.update { state ->
                    if (state !is PacksCatalogState.Loaded) return@update state
                    state.copy(
                        packs = refreshed.getOrDefault(state.packs),
                        downloadingIds = state.downloadingIds - packId
                    )
                }
            } else {
                val message = downloadResult.exceptionOrNull()?.message ?: "Error"
                _packsCatalogState.update { state ->
                    if (state !is PacksCatalogState.Loaded) return@update state
                    state.copy(
                        downloadingIds = state.downloadingIds - packId,
                        error = message
                    )
                }
            }
        }
    }

    private fun DeckPickerScreenConfiguration.toStudyPackCategory(): StudyPackCategory {
        return when (this) {
            DeckPickerScreenConfiguration.Letters -> StudyPackCategory.Letters
            DeckPickerScreenConfiguration.Vocab -> StudyPackCategory.Vocab
        }
    }

}