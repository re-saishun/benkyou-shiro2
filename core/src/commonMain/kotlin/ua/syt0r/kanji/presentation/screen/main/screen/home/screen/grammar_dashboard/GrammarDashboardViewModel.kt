package ua.syt0r.kanji.presentation.screen.main.screen.home.screen.grammar_dashboard

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ua.syt0r.kanji.core.RefreshableData
import ua.syt0r.kanji.core.grammar.GrammarCatalogService
import ua.syt0r.kanji.core.grammar.RemoteGrammarPack
import ua.syt0r.kanji.core.refreshableDataProducerFlow
import ua.syt0r.kanji.core.srs.GrammarPracticeType
import ua.syt0r.kanji.core.srs.GrammarSrsManager
import ua.syt0r.kanji.core.user_data.database.GrammarPracticeRepository
import ua.syt0r.kanji.core.user_data.database.ReviewHistoryRepository
import ua.syt0r.kanji.core.user_data.preferences.PreferencesContract
import ua.syt0r.kanji.presentation.LifecycleAwareViewModel
import ua.syt0r.kanji.presentation.LifecycleState
import ua.syt0r.kanji.presentation.common.ScreenGrammarPracticeType
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.grammar_dashboard.GrammarDashboardScreenContract.CatalogState
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.grammar_dashboard.GrammarDashboardScreenContract.ScreenState
import ua.syt0r.kanji.presentation.screen.main.screen.practice_grammar.data.GrammarPracticeScreenConfiguration

class GrammarDashboardViewModel(
    private val viewModelScope: CoroutineScope,
    private val grammarSrsManager: GrammarSrsManager,
    private val catalogService: GrammarCatalogService,
    private val repository: GrammarPracticeRepository,
    private val reviewHistoryRepository: ReviewHistoryRepository,
    private val appPreferences: PreferencesContract.AppPreferences
) : GrammarDashboardScreenContract.ViewModel,
    LifecycleAwareViewModel {

    override val lifecycleState = MutableStateFlow(LifecycleState.Hidden)

    private val _screenState = MutableStateFlow<ScreenState>(ScreenState.Loading)
    override val screenState: StateFlow<ScreenState> = _screenState

    private val _catalogState = MutableStateFlow<CatalogState>(CatalogState.Idle)
    override val catalogState: StateFlow<CatalogState> = _catalogState

    private val _geminiApiKey = MutableStateFlow("")
    override val geminiApiKey: StateFlow<String> = _geminiApiKey

    private var catalogJob: Job? = null

    init {
        viewModelScope.launch(Dispatchers.IO) {
            _geminiApiKey.value = appPreferences.grammarGeminiApiKey.get()
        }

        refreshableDataProducerFlow<ScreenState.Loaded>(
            dataChangeFlow = grammarSrsManager.dataChangeFlow,
            lifecycleState = lifecycleState,
            producer = {
                val state = withContext(Dispatchers.IO) { produceState() }
                send(state)
            }
        )
            .onEach {
                when (it) {
                    is RefreshableData.Loading -> _screenState.value = ScreenState.Loading
                    is RefreshableData.Loaded -> _screenState.value = it.value
                }
            }
            .launchIn(viewModelScope)
    }

    override fun loadCatalog(forceRefresh: Boolean) {
        catalogJob?.cancel()
        catalogJob = viewModelScope.launch {
            _catalogState.value = CatalogState.Loading
            withContext(Dispatchers.IO) { catalogService.fetchCatalog(forceRefresh = forceRefresh) }
                .onSuccess { _catalogState.value = CatalogState.Loaded(it) }
                .onFailure {
                    _catalogState.value = CatalogState.Error(it.message ?: "Error")
                }
        }
    }

    override fun downloadPack(pack: RemoteGrammarPack) {
        val current = _catalogState.value as? CatalogState.Loaded ?: return
        val packId = pack.entry.id
        if (packId in current.downloadingIds) return

        _catalogState.value = current.copy(
            downloadingIds = current.downloadingIds + packId,
            error = null
        )

        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { catalogService.downloadPack(pack) }

            if (result.isSuccess) {
                val refreshed = withContext(Dispatchers.IO) {
                    catalogService.fetchCatalog(forceRefresh = false)
                }
                _catalogState.update { state ->
                    if (state !is CatalogState.Loaded) return@update state
                    state.copy(
                        packs = refreshed.getOrDefault(state.packs),
                        downloadingIds = state.downloadingIds - packId
                    )
                }
            } else {
                val message = result.exceptionOrNull()?.message ?: "Error"
                _catalogState.update { state ->
                    if (state !is CatalogState.Loaded) return@update state
                    state.copy(
                        downloadingIds = state.downloadingIds - packId,
                        error = message
                    )
                }
            }
        }
    }

    override fun createEmptyDeck(title: String) {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            repository.createEmptyDeck(trimmed)
        }
    }

    override fun deleteDeck(deckId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteDeck(deckId)
        }
    }

    override fun deleteDecks(deckIds: List<Long>) {
        if (deckIds.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            deckIds.distinct().forEach { repository.deleteDeck(it) }
        }
    }

    override fun mergeDecks(title: String, deckIds: List<Long>) {
        val trimmed = title.trim()
        if (trimmed.isEmpty() || deckIds.size < 2) return
        _screenState.value = ScreenState.Loading
        viewModelScope.launch(Dispatchers.IO) {
            repository.mergeDecks(trimmed, deckIds)
        }
    }

    override fun sortDecks(reorderedDeckIds: List<Long>, sortByReviewTime: Boolean) {
        _screenState.value = ScreenState.Loading
        viewModelScope.launch(Dispatchers.IO) {
            appPreferences.grammarDashboardSortByTime.set(sortByReviewTime)
            if (!sortByReviewTime && reorderedDeckIds.isNotEmpty()) {
                val maxPos = reorderedDeckIds.size
                val positionMap = reorderedDeckIds.mapIndexed { index, id ->
                    id to (maxPos - index)
                }.toMap()
                repository.updateDeckPositions(positionMap)
            }
            val updated = produceState()
            _screenState.value = updated
        }
    }

    override fun saveGeminiApiKey(apiKey: String) {
        val trimmed = apiKey.trim()
        _geminiApiKey.value = trimmed
        viewModelScope.launch(Dispatchers.IO) {
            appPreferences.grammarGeminiApiKey.set(trimmed)
        }
    }

    private suspend fun produceState(): ScreenState.Loaded {
        val decksData = grammarSrsManager.getDecks()
        val sortByTime = appPreferences.grammarDashboardSortByTime.get()
        val allPracticeTypeIds = GrammarPracticeType.entries.map { it.srsPracticeType.value }

        val deckEntries = decksData.decks.map { srsDeck ->
            val quizProgress = srsDeck.progressMap.getValue(GrammarPracticeType.Quiz)
            val isQuizCompleted = quizProgress.itemsData.isNotEmpty() && quizProgress.new.isEmpty()
            val hasCachedTest = repository.getTestCache(srsDeck.id) != null
            val lastReview = if (sortByTime) {
                reviewHistoryRepository.getDeckLastReview(srsDeck.id, allPracticeTypeIds)
            } else {
                null
            }

            val item = GrammarDeckItem(
                deckId = srsDeck.id,
                title = srsDeck.title,
                level = srsDeck.deck.level,
                description = srsDeck.deck.description,
                pointCount = srsDeck.items.size,
                position = srsDeck.position,
                isQuizCompletedForChapter = isQuizCompleted,
                hasCachedTest = hasCachedTest,
                practiceItems = GrammarPracticeType.entries.map { practiceType ->
                    val progress = srsDeck.progressMap.getValue(practiceType)
                    val totalReps = progress.itemsData.values.sumOf { it.repeats }
                    GrammarDeckPracticeItem(
                        practiceType = ScreenGrammarPracticeType.from(practiceType),
                        newCards = progress.dailyNew.map {
                            GrammarPracticeScreenConfiguration.Card(it, srsDeck.id)
                        },
                        dueCards = progress.dailyDue.map {
                            GrammarPracticeScreenConfiguration.Card(it, srsDeck.id)
                        },
                        allCards = progress.itemsData.keys.map {
                            GrammarPracticeScreenConfiguration.Card(it, srsDeck.id)
                        },
                        totalReps = totalReps
                    )
                }
            )
            item to lastReview
        }

        val sortedItems = if (sortByTime) {
            deckEntries.sortedByDescending { it.second?.toEpochMilliseconds() ?: Long.MIN_VALUE }
                .map { it.first }
        } else {
            deckEntries.map { it.first }
        }

        return ScreenState.Loaded(
            decks = sortedItems,
            sortByReviewTime = sortByTime
        )
    }

}
