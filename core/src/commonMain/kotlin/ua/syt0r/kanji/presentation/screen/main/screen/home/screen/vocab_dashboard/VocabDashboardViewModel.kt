package ua.syt0r.kanji.presentation.screen.main.screen.home.screen.vocab_dashboard

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.IO
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ua.syt0r.kanji.core.RefreshableData
import ua.syt0r.kanji.core.analytics.AnalyticsManager
import ua.syt0r.kanji.core.deck_organization.DeckExtraMetadata
import ua.syt0r.kanji.core.deck_organization.DeckOrganizationRepository
import ua.syt0r.kanji.core.deck_organization.DeckOrganizationSnapshot
import ua.syt0r.kanji.core.deck_organization.DeckScope
import ua.syt0r.kanji.core.deck_organization.deckMetaKey
import ua.syt0r.kanji.core.packs.StudyPackCategory
import ua.syt0r.kanji.core.packs.StudyPacksService
import ua.syt0r.kanji.core.user_data.database.VocabPracticeRepository
import ua.syt0r.kanji.core.user_data.preferences.PreferencesContract
import ua.syt0r.kanji.presentation.LifecycleAwareViewModel
import ua.syt0r.kanji.presentation.LifecycleState
import ua.syt0r.kanji.presentation.common.ScreenVocabPracticeType
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.DeckDashboardListMode
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.DeckDashboardListState
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.DecksMergeRequestData
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.DecksSortRequestData
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.VocabDeckDashboardPracticeTypeItem
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.vocab_dashboard.VocabDashboardScreenContract.ScreenState
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.vocab_dashboard.use_case.SubscribeOnDashboardVocabDecksUseCase
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.vocab_dashboard.use_case.UpdateVocabDecksOrderUseCase
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.vocab_dashboard.use_case.VocabDashboardScreenData
import kotlin.time.Duration.Companion.seconds

@OptIn(FlowPreview::class)
class VocabDashboardViewModel(
    private val viewModelScope: CoroutineScope,
    subscribeOnDashboardVocabDecksUseCase: SubscribeOnDashboardVocabDecksUseCase,
    private val updateDecksOrderUseCase: UpdateVocabDecksOrderUseCase,
    private val preferencesRepository: PreferencesContract.AppPreferences,
    private val vocabPracticeRepository: VocabPracticeRepository,
    private val deckOrganizationRepository: DeckOrganizationRepository,
    private val studyPacksService: StudyPacksService,
    private val analyticsManager: AnalyticsManager
) : VocabDashboardScreenContract.ViewModel, LifecycleAwareViewModel {

    private val sortRequestsChannel = Channel<DecksSortRequestData>()

    private val _screenState = MutableStateFlow<ScreenState>(ScreenState.Loading)
    override val screenState: StateFlow<ScreenState> = _screenState

    private val _showArchived = MutableStateFlow(false)
    override val showArchived: StateFlow<Boolean> = _showArchived.asStateFlow()

    private val _shareBusy = MutableStateFlow(false)
    override val shareBusy: StateFlow<Boolean> = _shareBusy.asStateFlow()

    private val _shareMessage = MutableStateFlow<String?>(null)
    override val shareMessage: StateFlow<String?> = _shareMessage.asStateFlow()

    override val lifecycleState: MutableStateFlow<LifecycleState> =
        MutableStateFlow(LifecycleState.Hidden)

    private var hasLoadedOnce = false

    init {
        viewModelScope.launch(Dispatchers.IO) {
            deckOrganizationRepository.getSnapshot()
        }

        combine(
            subscribeOnDashboardVocabDecksUseCase(lifecycleState),
            deckOrganizationRepository.state,
            _showArchived
        ) { data, orgSnap, archivedOnly ->
            Triple(data, orgSnap, archivedOnly)
        }
            .onEach { (data, orgSnap, archivedOnly) ->
                when (data) {
                    is RefreshableData.Loading -> {
                        if (!hasLoadedOnce) _screenState.value = ScreenState.Loading
                    }

                    is RefreshableData.Loaded -> {
                        hasLoadedOnce = true
                        _screenState.value = buildLoadedState(data.value, orgSnap, archivedOnly)
                    }
                }
            }
            .launchIn(viewModelScope)

        sortRequestsChannel.consumeAsFlow()
            .debounce(1.seconds)
            .onEach { updateDecksOrderUseCase.update(it) }
            .launchIn(viewModelScope)
    }

    private suspend fun buildLoadedState(
        screenData: VocabDashboardScreenData,
        orgSnap: DeckOrganizationSnapshot,
        archivedOnly: Boolean
    ): ScreenState.Loaded {
        val sortByTimeEnabled = preferencesRepository.vocabDashboardSortByTime.get()
        val archivedIds = orgSnap.archivedDecks[DeckScope.VOCAB].orEmpty().toSet()
        val itemsById = screenData.decks.associateBy { it.deckId }

        val groups = orgSnap.groups
            .filter { it.scope == DeckScope.VOCAB && it.isArchived == archivedOnly }
            .mapNotNull { grp ->
                val members = grp.deckIds.mapNotNull { itemsById[it] }
                if (members.isEmpty()) return@mapNotNull null
                VocabAccordionGroupItem(
                    id = grp.id,
                    title = grp.title,
                    decks = members,
                    isArchived = grp.isArchived,
                    creator = grp.creator,
                    isShared = grp.isShared
                )
            }

        val allGroupedIds = orgSnap.groups
            .filter { it.scope == DeckScope.VOCAB }
            .flatMap { it.deckIds }
            .toSet()

        val standaloneItems = screenData.decks.filter { item ->
            item.deckId !in allGroupedIds && (item.deckId in archivedIds) == archivedOnly
        }

        val deckMeta = mutableMapOf<Long, DeckExtraMetadata>()
        screenData.decks.forEach { item ->
            orgSnap.deckMetadata[deckMetaKey(DeckScope.VOCAB, item.deckId)]?.let {
                deckMeta[item.deckId] = it
            }
        }

        val listState = DeckDashboardListState(
            items = standaloneItems,
            sortByReviewTime = sortByTimeEnabled,
            showDailyNewIndicator = screenData.dailyLimitEnabled,
            mode = mutableStateOf(DeckDashboardListMode.Browsing)
        )

        val practiceTypeItems = ScreenVocabPracticeType.values()
            .map { practiceType ->
                val hasPendingReviews = screenData.decks.any {
                    it.studyProgress.getValue(practiceType).run {
                        dailyNew.isNotEmpty() || dailyDue.isNotEmpty()
                    }
                }
                VocabDeckDashboardPracticeTypeItem(
                    practiceType = practiceType,
                    hasPendingReviews = hasPendingReviews
                )
            }

        val practiceType = ScreenVocabPracticeType
            .from(preferencesRepository.vocabDashboardPracticeType.get())

        val selectedItemState = mutableStateOf(
            practiceTypeItems.first { it.practiceType == practiceType }
        )

        snapshotFlow { selectedItemState.value }
            .map { it.practiceType.preferencesType }
            .onEach { preferencesRepository.vocabDashboardPracticeType.set(it) }
            .launchIn(viewModelScope)

        return ScreenState.Loaded(
            listState = listState,
            accordionGroups = groups,
            deckMetadata = deckMeta,
            archivedDeckIds = archivedIds,
            practiceTypeItems = practiceTypeItems,
            selectedPracticeTypeItem = selectedItemState
        )
    }

    override fun mergeDecks(data: DecksMergeRequestData) {
        if (data.title.isBlank() || data.deckIds.size < 2) return
        viewModelScope.launch(Dispatchers.IO) {
            deckOrganizationRepository.createGroup(
                scope = DeckScope.VOCAB,
                title = data.title,
                deckIds = data.deckIds
            )
        }
    }

    override fun sortDecks(data: DecksSortRequestData) {
        _screenState.value = ScreenState.Loading
        viewModelScope.launch { sortRequestsChannel.send(data) }
    }

    override fun deleteDecks(deckIds: List<Long>) {
        if (deckIds.isEmpty()) return
        _screenState.value = ScreenState.Loading
        viewModelScope.launch(Dispatchers.IO) {
            deckIds.distinct().forEach { id ->
                vocabPracticeRepository.deleteDeck(id)
                deckOrganizationRepository.removeDeckReferences(DeckScope.VOCAB, id)
            }
        }
    }

    override fun toggleArchivedView() {
        _showArchived.value = !_showArchived.value
    }

    override fun ungroupAccordion(groupId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            deckOrganizationRepository.ungroup(groupId)
        }
    }

    override fun updateAccordionGroup(groupId: String, newTitle: String, deckIds: List<Long>) {
        viewModelScope.launch(Dispatchers.IO) {
            deckOrganizationRepository.updateGroupDecks(groupId, newTitle, deckIds)
        }
    }

    override fun addDecksToGroup(groupId: String, deckIds: List<Long>) {
        viewModelScope.launch(Dispatchers.IO) {
            deckOrganizationRepository.addDecksToGroup(groupId, deckIds)
        }
    }

    override fun setDeckArchived(deckId: Long, archived: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            deckOrganizationRepository.setDeckArchived(DeckScope.VOCAB, deckId, archived)
        }
    }

    override fun setGroupArchived(groupId: String, archived: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            deckOrganizationRepository.setGroupArchived(groupId, archived)
        }
    }

    override suspend fun exportDeckJson(deckId: Long): String? = withContext(Dispatchers.IO) {
        val deck = vocabPracticeRepository.getDecks().firstOrNull { it.id == deckId } ?: return@withContext null
        val words = vocabPracticeRepository.getAllCards()
            .filter { it.deckId == deckId }
            .map { it.data }
        val meta = deckOrganizationRepository.getDeckMetadata(DeckScope.VOCAB, deckId)
        studyPacksService.exportVocabDeckJson(
            title = deck.title,
            words = words,
            creator = meta?.creator.orEmpty()
        )
    }

    override suspend fun exportGroupJson(groupId: String): String? = withContext(Dispatchers.IO) {
        val snap = deckOrganizationRepository.getSnapshot()
        val group = snap.groups.firstOrNull { it.id == groupId } ?: return@withContext null
        val deckMap = vocabPracticeRepository.getDecks().associateBy { it.id }
        val cardsByDeck = vocabPracticeRepository.getAllCards().groupBy { it.deckId }
        val decks = group.deckIds.mapNotNull { id ->
            val deck = deckMap[id] ?: return@mapNotNull null
            val words = cardsByDeck[id].orEmpty().map { it.data }
            deck.title to words
        }
        if (decks.isEmpty()) return@withContext null
        studyPacksService.exportVocabAccordionJson(
            groupTitle = group.title,
            decks = decks,
            creator = group.creator
        )
    }

    override fun shareDeckToDatabase(deckId: Long, title: String, creator: String) {
        if (_shareBusy.value) return
        viewModelScope.launch {
            _shareBusy.value = true
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val words = vocabPracticeRepository.getAllCards()
                        .filter { it.deckId == deckId }
                        .map { it.data }
                    require(words.isNotEmpty()) { "Deck has no vocabulary cards" }
                    val payload = studyPacksService.exportVocabDeckJson(title, words, creator)
                    studyPacksService.shareToDatabase(
                        category = StudyPackCategory.Vocab,
                        title = title,
                        creator = creator,
                        description = "${words.size} words",
                        level = "Community",
                        isGroup = false,
                        itemCount = words.size,
                        payloadJson = payload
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
                    val deckMap = vocabPracticeRepository.getDecks().associateBy { it.id }
                    val cardsByDeck = vocabPracticeRepository.getAllCards().groupBy { it.deckId }
                    val decks = group.deckIds.mapNotNull { id ->
                        val deck = deckMap[id] ?: return@mapNotNull null
                        val words = cardsByDeck[id].orEmpty().map { it.data }
                        deck.title to words
                    }
                    require(decks.isNotEmpty()) { "Group has no decks" }
                    val payload = studyPacksService.exportVocabAccordionJson(title, decks, creator)
                    val totalWords = decks.sumOf { it.second.size }
                    studyPacksService.shareToDatabase(
                        category = StudyPackCategory.Vocab,
                        title = title,
                        creator = creator,
                        description = "${decks.size} decks",
                        level = "Community",
                        isGroup = true,
                        itemCount = totalWords,
                        payloadJson = payload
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

}