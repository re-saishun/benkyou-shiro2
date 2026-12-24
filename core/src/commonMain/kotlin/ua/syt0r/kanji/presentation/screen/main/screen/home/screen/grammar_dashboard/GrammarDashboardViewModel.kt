package ua.syt0r.kanji.presentation.screen.main.screen.home.screen.grammar_dashboard

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ua.syt0r.kanji.core.RefreshableData
import ua.syt0r.kanji.core.deck_organization.DeckExtraMetadata
import ua.syt0r.kanji.core.deck_organization.DeckOrganizationRepository
import ua.syt0r.kanji.core.deck_organization.DeckScope
import ua.syt0r.kanji.core.deck_organization.deckMetaKey
import ua.syt0r.kanji.core.grammar.GeminiApiUsageTracker
import ua.syt0r.kanji.core.grammar.GrammarCatalogService
import ua.syt0r.kanji.core.grammar.RemoteGrammarPack
import ua.syt0r.kanji.core.learn.LearnContentType
import ua.syt0r.kanji.core.learn.PackSourceTab
import ua.syt0r.kanji.core.learn.compareNatural
import ua.syt0r.kanji.core.learn.learnLevelSortRank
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
    private val deckOrganizationRepository: DeckOrganizationRepository,
    private val reviewHistoryRepository: ReviewHistoryRepository,
    private val appPreferences: PreferencesContract.AppPreferences
) : GrammarDashboardScreenContract.ViewModel,
    LifecycleAwareViewModel {

    override val lifecycleState = MutableStateFlow(LifecycleState.Hidden)

    private val _screenState = MutableStateFlow<ScreenState>(ScreenState.Loading)
    override val screenState: StateFlow<ScreenState> = _screenState.asStateFlow()

    private val _catalogState = MutableStateFlow<CatalogState>(CatalogState.Idle)
    override val catalogState: StateFlow<CatalogState> = _catalogState.asStateFlow()

    private val _geminiApiKey = MutableStateFlow("")
    override val geminiApiKey: StateFlow<String> = _geminiApiKey.asStateFlow()

    private val _furiganaEnabled = MutableStateFlow(true)
    override val furiganaEnabled: StateFlow<Boolean> = _furiganaEnabled.asStateFlow()

    private val _selectedContentType = MutableStateFlow<LearnContentType?>(null)
    override val selectedContentType: StateFlow<LearnContentType?> = _selectedContentType.asStateFlow()

    private val _catalogSource = MutableStateFlow(PackSourceTab.General)
    override val catalogSource: StateFlow<PackSourceTab> = _catalogSource.asStateFlow()

    private val _showArchived = MutableStateFlow(false)
    override val showArchived: StateFlow<Boolean> = _showArchived.asStateFlow()

    private val _shareBusy = MutableStateFlow(false)
    override val shareBusy: StateFlow<Boolean> = _shareBusy.asStateFlow()

    private val _shareMessage = MutableStateFlow<String?>(null)
    override val shareMessage: StateFlow<String?> = _shareMessage.asStateFlow()

    private var catalogJob: Job? = null

    init {
        viewModelScope.launch(Dispatchers.IO) {
            _geminiApiKey.value = appPreferences.grammarGeminiApiKey.get()
            _furiganaEnabled.value = appPreferences.learnFuriganaEnabled.get()
            GeminiApiUsageTracker.ensureLoaded(appPreferences)
        }

        val combinedRefreshFlow = merge(
            grammarSrsManager.dataChangeFlow,
            deckOrganizationRepository.state.map { }
        )

        refreshableDataProducerFlow<ScreenState.Loaded>(
            dataChangeFlow = combinedRefreshFlow,
            lifecycleState = lifecycleState,
            producer = {
                val state = withContext(Dispatchers.IO) { produceState() }
                send(state)
            }
        )
            .onEach {
                when (it) {
                    is RefreshableData.Loading -> {
                        if (_screenState.value !is ScreenState.Loaded) {
                            _screenState.value = ScreenState.Loading
                        }
                    }

                    is RefreshableData.Loaded -> _screenState.value = it.value
                }
            }
            .launchIn(viewModelScope)
    }

    override fun selectContentType(contentType: LearnContentType?) {
        _selectedContentType.value = contentType
        _showArchived.value = false
        viewModelScope.launch(Dispatchers.IO) {
            _screenState.value = produceState()
        }
    }

    override fun setCatalogSource(source: PackSourceTab) {
        if (_catalogSource.value == source) return
        _catalogSource.value = source
        loadCatalog(forceRefresh = false)
    }

    override fun toggleArchivedView() {
        _showArchived.value = !_showArchived.value
        viewModelScope.launch(Dispatchers.IO) {
            _screenState.value = produceState()
        }
    }

    override fun loadCatalog(forceRefresh: Boolean) {
        catalogJob?.cancel()
        val type = _selectedContentType.value ?: LearnContentType.Grammar
        val source = _catalogSource.value
        catalogJob = viewModelScope.launch {
            _catalogState.value = CatalogState.Loading
            withContext(Dispatchers.IO) {
                catalogService.fetchCatalog(
                    forceRefresh = forceRefresh,
                    contentType = type,
                    source = source
                )
            }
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
                    catalogService.fetchCatalog(
                        forceRefresh = false,
                        contentType = _selectedContentType.value ?: pack.contentType,
                        source = _catalogSource.value
                    )
                }
                _catalogState.update { state ->
                    if (state !is CatalogState.Loaded) return@update state
                    state.copy(
                        packs = refreshed.getOrDefault(state.packs),
                        downloadingIds = state.downloadingIds - packId
                    )
                }
                _screenState.value = withContext(Dispatchers.IO) { produceState() }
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
        createStructuredDeck(
            title = title,
            level = "",
            description = "",
            points = emptyList()
        )
    }

    override fun createStructuredDeck(
        title: String,
        level: String,
        description: String,
        points: List<ua.syt0r.kanji.core.user_data.database.GrammarPointData>
    ) {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) return
        val type = _selectedContentType.value ?: LearnContentType.Grammar
        viewModelScope.launch(Dispatchers.IO) {
            val remoteId = "local-${kotlinx.datetime.Clock.System.now().toEpochMilliseconds()}"
            val savedId = repository.savePack(
                remoteId = remoteId,
                title = trimmed,
                level = level.trim(),
                description = description.trim(),
                sourceUrl = "",
                version = 1,
                points = points
            )
            deckOrganizationRepository.setDeckMetadata(
                scope = type.deckScope,
                deckId = savedId,
                metadata = DeckExtraMetadata(contentType = type.apiValue)
            )
            _screenState.value = produceState()
        }
    }

    override fun deleteDeck(deckId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteDeck(deckId)
            deckOrganizationRepository.removeDeckReferencesAcrossScopes(DeckScope.allLearnScopes(), deckId)
        }
    }

    override fun deleteDecks(deckIds: List<Long>) {
        if (deckIds.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            deckIds.distinct().forEach { id ->
                repository.deleteDeck(id)
                deckOrganizationRepository.removeDeckReferencesAcrossScopes(DeckScope.allLearnScopes(), id)
            }
        }
    }

    override fun createAccordionGroup(title: String, deckIds: List<Long>) {
        val trimmed = title.trim()
        if (trimmed.isEmpty() || deckIds.size < 2) return
        val type = _selectedContentType.value ?: LearnContentType.Grammar
        viewModelScope.launch(Dispatchers.IO) {
            deckOrganizationRepository.createGroup(
                scope = type.deckScope,
                title = trimmed,
                deckIds = deckIds
            )
            _screenState.value = produceState()
        }
    }

    override fun ungroupAccordion(groupId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            deckOrganizationRepository.ungroup(groupId)
            _screenState.value = produceState()
        }
    }

    override fun updateAccordionGroup(groupId: String, newTitle: String, deckIds: List<Long>) {
        viewModelScope.launch(Dispatchers.IO) {
            deckOrganizationRepository.updateGroupDecks(groupId, newTitle, deckIds)
            _screenState.value = produceState()
        }
    }

    override fun addDecksToGroup(groupId: String, deckIds: List<Long>) {
        viewModelScope.launch(Dispatchers.IO) {
            deckOrganizationRepository.addDecksToGroup(groupId, deckIds)
            _screenState.value = produceState()
        }
    }

    override fun setDeckArchived(deckId: Long, archived: Boolean) {
        val type = _selectedContentType.value ?: LearnContentType.Grammar
        viewModelScope.launch(Dispatchers.IO) {
            deckOrganizationRepository.setDeckArchived(type.deckScope, deckId, archived)
            _screenState.value = produceState()
        }
    }

    override fun setGroupArchived(groupId: String, archived: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            deckOrganizationRepository.setGroupArchived(groupId, archived)
            _screenState.value = produceState()
        }
    }

    override fun sortDecks(reorderedDeckIds: List<Long>, sortByReviewTime: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            appPreferences.grammarDashboardSortByTime.set(sortByReviewTime)
            if (!sortByReviewTime && reorderedDeckIds.isNotEmpty()) {
                val maxPos = reorderedDeckIds.size
                val positionMap = reorderedDeckIds.mapIndexed { index, id ->
                    id to (maxPos - index)
                }.toMap()
                repository.updateDeckPositions(positionMap)
            }
            _screenState.value = produceState()
        }
    }

    override fun saveGeminiApiKey(apiKey: String) {
        saveLearnSettings(apiKey, _furiganaEnabled.value)
    }

    override fun saveLearnSettings(apiKey: String, furiganaEnabled: Boolean) {
        val trimmed = apiKey.trim()
        _geminiApiKey.value = trimmed
        _furiganaEnabled.value = furiganaEnabled
        viewModelScope.launch(Dispatchers.IO) {
            appPreferences.grammarGeminiApiKey.set(trimmed)
            appPreferences.learnFuriganaEnabled.set(furiganaEnabled)
        }
    }

    override suspend fun exportDeckJson(deckId: Long): String? = withContext(Dispatchers.IO) {
        val deck = repository.getDeck(deckId) ?: return@withContext null
        val points = repository.getPoints(deckId)
        val snap = deckOrganizationRepository.getSnapshot()
        val (type, meta) = resolveDeckTypeAndMeta(snap, deckId)
        catalogService.exportDeckToJson(
            deck = deck,
            points = points,
            contentType = type,
            creator = meta?.creator.orEmpty()
        )
    }

    override suspend fun exportGroupJson(groupId: String): String? = withContext(Dispatchers.IO) {
        val snap = deckOrganizationRepository.getSnapshot()
        val group = snap.groups.firstOrNull { it.id == groupId } ?: return@withContext null
        val type = LearnContentType.entries.firstOrNull { it.deckScope == group.scope }
            ?: (_selectedContentType.value ?: LearnContentType.Grammar)
        val decksWithPoints = group.deckIds.mapNotNull { id ->
            val deck = repository.getDeck(id) ?: return@mapNotNull null
            deck to repository.getPoints(id)
        }
        if (decksWithPoints.isEmpty()) return@withContext null
        catalogService.exportAccordionToJson(
            groupTitle = group.title,
            decksWithPoints = decksWithPoints,
            contentType = type,
            creator = group.creator
        )
    }

    override fun shareDeckToDatabase(deckId: Long, title: String, creator: String) {
        if (_shareBusy.value) return
        viewModelScope.launch {
            _shareBusy.value = true
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val deck = repository.getDeck(deckId) ?: error("Deck not found")
                    val points = repository.getPoints(deckId)
                    val snap = deckOrganizationRepository.getSnapshot()
                    val (type, _) = resolveDeckTypeAndMeta(snap, deckId)
                    val payloadJson = catalogService.exportDeckToJson(
                        deck = deck.copy(title = title.trim().ifBlank { deck.title }),
                        points = points,
                        contentType = type,
                        creator = creator.trim()
                    )
                    catalogService.shareDeckToDatabase(
                        contentType = type,
                        title = title,
                        creator = creator,
                        description = deck.description,
                        level = deck.level,
                        isGroup = false,
                        itemCount = points.size,
                        payloadJson = payloadJson
                    ).getOrThrow()
                }
            }
            _shareBusy.value = false
            _shareMessage.value = result.fold(
                onSuccess = { "Deck published to Sharing Deck catalog!" },
                onFailure = { it.message ?: "Failed to publish deck" }
            )
        }
    }

    override fun shareGroupToDatabase(groupId: String, title: String, creator: String) {
        if (_shareBusy.value) return
        viewModelScope.launch {
            _shareBusy.value = true
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val snap = deckOrganizationRepository.getSnapshot()
                    val group = snap.groups.firstOrNull { it.id == groupId } ?: error("Group not found")
                    val type = LearnContentType.entries.firstOrNull { it.deckScope == group.scope }
                        ?: (_selectedContentType.value ?: LearnContentType.Grammar)
                    val decksWithPoints = group.deckIds.mapNotNull { id ->
                        val deck = repository.getDeck(id) ?: return@mapNotNull null
                        deck to repository.getPoints(id)
                    }
                    require(decksWithPoints.isNotEmpty()) { "Group has no decks" }
                    val payloadJson = catalogService.exportAccordionToJson(
                        groupTitle = title.trim().ifBlank { group.title },
                        decksWithPoints = decksWithPoints,
                        contentType = type,
                        creator = creator.trim()
                    )
                    val totalPoints = decksWithPoints.sumOf { it.second.size }
                    val firstLevel = decksWithPoints.firstOrNull()?.first?.level.orEmpty()
                    catalogService.shareDeckToDatabase(
                        contentType = type,
                        title = title,
                        creator = creator,
                        description = "${decksWithPoints.size} decks",
                        level = firstLevel,
                        isGroup = true,
                        itemCount = totalPoints,
                        payloadJson = payloadJson
                    ).getOrThrow()
                }
            }
            _shareBusy.value = false
            _shareMessage.value = result.fold(
                onSuccess = { "Group published to Sharing Deck catalog!" },
                onFailure = { it.message ?: "Failed to publish group" }
            )
        }
    }

    override fun clearShareMessage() {
        _shareMessage.value = null
    }

    private fun resolveDeckTypeAndMeta(
        snap: ua.syt0r.kanji.core.deck_organization.DeckOrganizationSnapshot,
        deckId: Long
    ): Pair<LearnContentType, DeckExtraMetadata?> {
        for (type in LearnContentType.entries) {
            val meta = snap.deckMetadata[deckMetaKey(type.deckScope, deckId)]
            if (meta != null) {
                return LearnContentType.fromApiValue(meta.contentType.ifBlank { type.apiValue }) to meta
            }
        }
        return LearnContentType.Grammar to null
    }

    private suspend fun produceState(): ScreenState.Loaded {
        val decksData = grammarSrsManager.getDecks()
        val snap = deckOrganizationRepository.getSnapshot()
        val sortByTime = appPreferences.grammarDashboardSortByTime.get()
        val allPracticeTypeIds = GrammarPracticeType.entries.map { it.srsPracticeType.value }
        val activeCategory = _selectedContentType.value
        val showArchivedOnly = _showArchived.value

        val deckEntries = decksData.decks.map { srsDeck ->
            val (contentType, meta) = resolveDeckTypeAndMeta(snap, srsDeck.id)
            val archivedInScope = snap.archivedDecks[contentType.deckScope].orEmpty().contains(srsDeck.id)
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
                contentType = contentType,
                creator = meta?.creator.orEmpty(),
                isShared = meta?.isShared == true,
                isArchived = archivedInScope,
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

        val sortedAll = if (sortByTime) {
            deckEntries
                .sortedByDescending { it.second?.toEpochMilliseconds() ?: Long.MIN_VALUE }
                .map { it.first }
        } else {
            deckEntries
                .sortedWith { a, b ->
                    val posCmp = (a.first.position * -1).compareTo(b.first.position * -1)
                    if (posCmp != 0) return@sortedWith posCmp
                    val levelCmp = learnLevelSortRank(a.first.level, a.first.contentType)
                        .compareTo(learnLevelSortRank(b.first.level, b.first.contentType))
                    if (levelCmp != 0) return@sortedWith levelCmp
                    compareNatural(a.first.title, b.first.title)
                }
                .map { it.first }
        }

        val hubStats = LearnContentType.entries.associateWith { type ->
            val archivedGroupDeckIds = snap.groups
                .filter { it.scope == type.deckScope && it.isArchived }
                .flatMap { it.deckIds }
                .toSet()
            val activeDecksForType = sortedAll.filter {
                it.contentType == type && !it.isArchived && it.deckId !in archivedGroupDeckIds
            }
            val newCount = activeDecksForType.sumOf { deck ->
                deck.practiceItems.firstOrNull { it.practiceType == ScreenGrammarPracticeType.Read }
                    ?.newCards?.size ?: 0
            }
            val dueCount = activeDecksForType.sumOf { deck ->
                deck.practiceItems.firstOrNull { it.practiceType == ScreenGrammarPracticeType.Read }
                    ?.dueCards?.size ?: 0
            }
            LearnHubCategoryStat(
                deckCount = activeDecksForType.size,
                newCount = newCount,
                dueCount = dueCount
            )
        }

        val targetType = activeCategory ?: LearnContentType.Grammar
        val decksForType = sortedAll.filter { it.contentType == targetType }
        val decksById = decksForType.associateBy { it.deckId }

        val groupsForType = snap.groups
            .filter { it.scope == targetType.deckScope && it.isArchived == showArchivedOnly }
            .mapNotNull { grp ->
                val members = grp.deckIds.mapNotNull { decksById[it] }
                if (members.isEmpty()) return@mapNotNull null
                GrammarAccordionGroupItem(
                    id = grp.id,
                    title = grp.title,
                    contentType = targetType,
                    decks = members,
                    isArchived = grp.isArchived,
                    creator = grp.creator,
                    isShared = grp.isShared
                )
            }

        val groupedIds = snap.groups
            .filter { it.scope == targetType.deckScope }
            .flatMap { it.deckIds }
            .toSet()

        val standaloneDecks = decksForType.filter { deck ->
            deck.deckId !in groupedIds && deck.isArchived == showArchivedOnly
        }

        return ScreenState.Loaded(
            allDecks = sortedAll,
            decks = standaloneDecks,
            accordionGroups = groupsForType,
            hubStats = hubStats,
            sortByReviewTime = sortByTime
        )
    }

}
