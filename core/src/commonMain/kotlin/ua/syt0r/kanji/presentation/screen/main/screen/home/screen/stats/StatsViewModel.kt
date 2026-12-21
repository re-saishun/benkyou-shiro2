package ua.syt0r.kanji.presentation.screen.main.screen.home.screen.stats

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import ua.syt0r.kanji.core.RefreshableData
import ua.syt0r.kanji.core.analytics.AnalyticsManager
import ua.syt0r.kanji.core.user_data.database.LiveTestHistoryRepository
import ua.syt0r.kanji.core.user_data.preferences.PreferencesContract
import ua.syt0r.kanji.presentation.LifecycleAwareViewModel
import ua.syt0r.kanji.presentation.LifecycleState
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.stats.StatsScreenContract.ScreenState
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.stats.use_case.SubscribeOnStatsDataUseCase

class StatsViewModel(
    private val viewModelScope: CoroutineScope,
    subscribeOnStatsDataUseCase: SubscribeOnStatsDataUseCase,
    private val liveTestHistoryRepository: LiveTestHistoryRepository,
    private val appPreferences: PreferencesContract.AppPreferences,
    private val analyticsManager: AnalyticsManager,
) : StatsScreenContract.ViewModel, LifecycleAwareViewModel {

    override val lifecycleState: MutableStateFlow<LifecycleState> =
        MutableStateFlow(LifecycleState.Hidden)

    private val _pinnedRoomId = MutableStateFlow("")
    private val _state = MutableStateFlow<ScreenState>(ScreenState.Loading)
    override val state: StateFlow<ScreenState> = _state

    init {
        viewModelScope.launch(Dispatchers.IO) {
            _pinnedRoomId.value = runCatching {
                appPreferences.pinnedTestHistoryRoomId.get()
            }.getOrDefault("")
        }

        combine(
            subscribeOnStatsDataUseCase(lifecycleState),
            _pinnedRoomId
        ) { refreshable, pinnedId ->
            when (refreshable) {
                is RefreshableData.Loading -> ScreenState.Loading
                is RefreshableData.Loaded -> {
                    val data = refreshable.value
                    val activePin = pinnedId.takeIf { id ->
                        id.isNotBlank() && data.testHistory.any { it.roomId == id }
                    }.orEmpty()
                    val orderedHistory = if (activePin.isNotEmpty()) {
                        val pinnedItem = data.testHistory.filter { it.roomId == activePin }
                        val rest = data.testHistory.filterNot { it.roomId == activePin }
                        pinnedItem + rest
                    } else {
                        data.testHistory
                    }
                    ScreenState.Loaded(
                        data.copy(
                            testHistory = orderedHistory,
                            pinnedTestHistoryRoomId = activePin
                        )
                    )
                }
            }
        }
            .onEach { _state.value = it }
            .launchIn(viewModelScope)
    }

    override fun togglePinTestHistory(roomId: String) {
        val currentPin = _pinnedRoomId.value
        val nextPin = if (currentPin == roomId) "" else roomId
        _pinnedRoomId.value = nextPin
        viewModelScope.launch(Dispatchers.IO) {
            appPreferences.pinnedTestHistoryRoomId.set(nextPin)
        }
    }

    override fun deleteTestHistory(id: Long) {
        val currentLoaded = _state.value as? ScreenState.Loaded
        val deletedRoomId = currentLoaded?.stats?.testHistory
            ?.firstOrNull { it.id == id }
            ?.roomId
        if (deletedRoomId != null && deletedRoomId == _pinnedRoomId.value) {
            _pinnedRoomId.value = ""
            viewModelScope.launch(Dispatchers.IO) {
                appPreferences.pinnedTestHistoryRoomId.set("")
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            liveTestHistoryRepository.deleteById(id)
        }
    }

}