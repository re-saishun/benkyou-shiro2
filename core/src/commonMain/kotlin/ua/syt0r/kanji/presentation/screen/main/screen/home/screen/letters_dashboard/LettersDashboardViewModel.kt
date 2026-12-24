package ua.syt0r.kanji.presentation.screen.main.screen.home.screen.letters_dashboard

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
import ua.syt0r.kanji.core.logger.Logger
import ua.syt0r.kanji.core.packs.StudyPackCategory
import ua.syt0r.kanji.core.packs.StudyPacksService
import ua.syt0r.kanji.core.user_data.database.LetterPracticeRepository
import ua.syt0r.kanji.core.user_data.preferences.PreferencesContract
import ua.syt0r.kanji.presentation.LifecycleAwareViewModel
import ua.syt0r.kanji.presentation.LifecycleState
import ua.syt0r.kanji.presentation.common.ScreenLetterPracticeType
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.DeckDashboardListMode
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.DeckDashboardListState
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.DecksMergeRequestData
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.DecksSortRequestData
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common.LetterDeckDashboardPracticeTypeItem
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.letters_dashboard.LettersDashboardScreenContract.ScreenState
import kotlin.time.Duration.Companion.seconds

@OptIn(FlowPreview::class)
class LettersDashboardViewModel(
    private val viewModelScope: CoroutineScope,
    loadDataUseCase: LettersDashboardScreenContract.LoadDataUseCase,
    private val updateSortUseCase: LettersDashboardScreenContract.UpdateSortUseCase,
    private val appPreferences: PreferencesContract.AppPreferences,
    private val letterPracticeRepository: LetterPracticeRepository,
    private val deckOrganizationRepository: DeckOrganizationRepository,
    private val studyPacksService: StudyPacksService,
    private val analyticsManager: AnalyticsManager
) : LettersDashboardScreenContract.ViewModel, LifecycleAwareViewModel {

    override val lifecycleState: MutableStateFlow<LifecycleState> =
        MutableStateFlow(LifecycleState.Hidden)

    private val sortRequestsChannel = Channel<DecksSortRequestData>()

    override val state = mutableStateOf<ScreenState>(ScreenState.Loading)

    private val _showArchived = MutableStateFlow(false)
    override val showArchived: StateFlow<Boolean> = _showArchived.asStateFlow()

    private val _shareBusy = MutableStateFlow(false)
    override val shareBusy: StateFlow<Boolean> = _shareBusy.asStateFlow()

    private val _shareMessage = MutableStateFlow<String?>(null)
    override val shareMessage: StateFlow<String?> = _shareMessage.asStateFlow()

    private var lastLoadedRaw: LettersDashboardScreenData? = null

    init {
        viewModelScope.launch(Dispatchers.IO) {
            deckOrganizationRepository.getSnapshot()
        }

        combine(
            loadDataUseCase.load(lifecycleState),
            deckOrganizationRepository.state,
            _showArchived
        ) { refreshable, orgSnap, archivedOnly ->
            Triple(refreshable, orgSnap, archivedOnly)
        }
            .onEach { (refreshable, orgSnap, archivedOnly) ->
                when (refreshable) {
                    is RefreshableData.Loading -> {
                        if (lastLoadedRaw == null) {
                            state.value = ScreenState.Loading
                        }
                    }

                    is RefreshableData.Loaded -> {
                        lastLoadedRaw = refreshable.value
                        state.value = buildLoadedState(refreshable.value, orgSnap, archivedOnly)
                    }
                }
            }
            .launchIn(viewModelScope)

        sortRequestsChannel.consumeAsFlow()
            .debounce(1.seconds)
            .onEach { updateSortUseCase.update(it) }
            .launchIn(viewModelScope)
    }

    private suspend fun buildLoadedState(
        screenData: LettersDashboardScreenData,
        orgSnap: DeckOrganizationSnapshot,
        archivedOnly: Boolean
    ): ScreenState.Loaded {
        val sortByTimeEnabled = appPreferences.letterDashboardSortByTime.get()
        val archivedIds = orgSnap.archivedDecks[DeckScope.LETTERS].orEmpty().toSet()
        val itemsById = screenData.items.associateBy { it.deckId }

        val groups = orgSnap.groups
            .filter { it.scope == DeckScope.LETTERS && it.isArchived == archivedOnly }
            .mapNotNull { grp ->
                val members = grp.deckIds.mapNotNull { itemsById[it] }
                if (members.isEmpty()) return@mapNotNull null
                LetterAccordionGroupItem(
                    id = grp.id,
                    title = grp.title,
                    decks = members,
                    isArchived = grp.isArchived,
                    creator = grp.creator,
                    isShared = grp.isShared
                )
            }

        val allGroupedIds = orgSnap.groups
            .filter { it.scope == DeckScope.LETTERS }
            .flatMap { it.deckIds }
            .toSet()

        val standaloneItems = screenData.items.filter { item ->
            item.deckId !in allGroupedIds && (item.deckId in archivedIds) == archivedOnly
        }

        val deckMeta = mutableMapOf<Long, DeckExtraMetadata>()
        screenData.items.forEach { item ->
            orgSnap.deckMetadata[deckMetaKey(DeckScope.LETTERS, item.deckId)]?.let {
                deckMeta[item.deckId] = it
            }
        }

        val listState = DeckDashboardListState(
            items = standaloneItems,
            sortByReviewTime = sortByTimeEnabled,
            showDailyNewIndicator = screenData.dailyLimitEnabled,
            mode = mutableStateOf(DeckDashboardListMode.Browsing)
        )

        val practiceTypeItems = ScreenLetterPracticeType.values()
            .map { practiceType ->
                val hasPendingReviews = screenData.items.any {
                    it.studyProgress.getValue(practiceType).run {
                        dailyNew.isNotEmpty() || dailyDue.isNotEmpty()
                    }
                }
                LetterDeckDashboardPracticeTypeItem(
                    practiceType = practiceType,
                    hasPendingReviews = hasPendingReviews
                )
            }

        val practiceType = ScreenLetterPracticeType.from(
            appPreferences.letterDashboardPracticeType.get()
        )
        val selectedItemState = mutableStateOf(
            practiceTypeItems.first { it.practiceType == practiceType }
        )

        snapshotFlow { selectedItemState.value }
            .map { it.practiceType.preferencesType }
            .onEach { appPreferences.letterDashboardPracticeType.set(it) }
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
        Logger.d("createAccordionGroup[$data]")
        if (data.title.isBlank() || data.deckIds.size < 2) return
        viewModelScope.launch(Dispatchers.IO) {
            deckOrganizationRepository.createGroup(
                scope = DeckScope.LETTERS,
                title = data.title,
                deckIds = data.deckIds
            )
        }
    }

    override fun sortDecks(data: DecksSortRequestData) {
        Logger.d("data[$data]")
        state.value = ScreenState.Loading
        viewModelScope.launch { sortRequestsChannel.send(data) }
    }

    override fun deleteDecks(deckIds: List<Long>) {
        if (deckIds.isEmpty()) return
        state.value = ScreenState.Loading
        viewModelScope.launch(Dispatchers.IO) {
            deckIds.distinct().forEach { id ->
                letterPracticeRepository.deleteDeck(id)
                deckOrganizationRepository.removeDeckReferences(DeckScope.LETTERS, id)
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
            deckOrganizationRepository.setDeckArchived(DeckScope.LETTERS, deckId, archived)
        }
    }

    override fun setGroupArchived(groupId: String, archived: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            deckOrganizationRepository.setGroupArchived(groupId, archived)
        }
    }

    override suspend fun exportDeckJson(deckId: Long): String? = withContext(Dispatchers.IO) {
        val deck = runCatching { letterPracticeRepository.getDeck(deckId) }.getOrNull() ?: return@withContext null
        val chars = letterPracticeRepository.getDeckCharacters(deckId)
        val meta = deckOrganizationRepository.getDeckMetadata(DeckScope.LETTERS, deckId)
        studyPacksService.exportLettersDeckJson(
            title = deck.name,
            characters = chars,
            creator = meta?.creator.orEmpty()
        )
    }

    override suspend fun exportGroupJson(groupId: String): String? = withContext(Dispatchers.IO) {
        val snap = deckOrganizationRepository.getSnapshot()
        val group = snap.groups.firstOrNull { it.id == groupId } ?: return@withContext null
        val decks = group.deckIds.mapNotNull { id ->
            val deck = runCatching { letterPracticeRepository.getDeck(id) }.getOrNull() ?: return@mapNotNull null
            deck.name to letterPracticeRepository.getDeckCharacters(id)
        }
        if (decks.isEmpty()) return@withContext null
        studyPacksService.exportLettersAccordionJson(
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
                    val chars = letterPracticeRepository.getDeckCharacters(deckId)
                    require(chars.isNotEmpty()) { "Deck has no characters" }
                    val payload = studyPacksService.exportLettersDeckJson(title, chars, creator)
                    studyPacksService.shareToDatabase(
                        category = StudyPackCategory.Letters,
                        title = title,
                        creator = creator,
                        description = "${chars.size} characters",
                        level = "Community",
                        isGroup = false,
                        itemCount = chars.size,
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
                    val decks = group.deckIds.mapNotNull { id ->
                        val deck = runCatching { letterPracticeRepository.getDeck(id) }.getOrNull()
                            ?: return@mapNotNull null
                        deck.name to letterPracticeRepository.getDeckCharacters(id)
                    }
                    require(decks.isNotEmpty()) { "Group has no decks" }
                    val payload = studyPacksService.exportLettersAccordionJson(title, decks, creator)
                    val totalChars = decks.sumOf { it.second.size }
                    studyPacksService.shareToDatabase(
                        category = StudyPackCategory.Letters,
                        title = title,
                        creator = creator,
                        description = "${decks.size} decks",
                        level = "Community",
                        isGroup = true,
                        itemCount = totalChars,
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