package  ua.syt0r.kanji.presentation.screen.main.screen.home

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.runBlocking
import ua.syt0r.kanji.core.logger.Logger
import ua.syt0r.kanji.core.sync.SyncFeatureState
import ua.syt0r.kanji.core.sync.SyncManager
import ua.syt0r.kanji.core.sync.SyncState
import ua.syt0r.kanji.core.user_data.preferences.PreferencesContract
import ua.syt0r.kanji.core.user_data.preferences.PreferencesDefaultHomeTab

import kotlinx.coroutines.launch
import ua.syt0r.kanji.core.supabase.SupabaseAuthState
import ua.syt0r.kanji.core.supabase.SupabaseService

class HomeViewModel(
    private val viewModelScope: CoroutineScope,
    private val appPreferences: PreferencesContract.AppPreferences,
    private val supabaseService: SupabaseService
) : HomeScreenContract.ViewModel {

    override val defaultTab: HomeScreenTab = runBlocking {
        when (appPreferences.defaultHomeTab.get()) {
            PreferencesDefaultHomeTab.GeneralDashboard -> HomeScreenTab.GeneralDashboard
            PreferencesDefaultHomeTab.Grammar -> HomeScreenTab.GrammarDashboard
            PreferencesDefaultHomeTab.Memorize -> HomeScreenTab.Memorize
            PreferencesDefaultHomeTab.Speak -> HomeScreenTab.Speak
        }
    }

    private val _syncIconState = MutableStateFlow(SyncIconState())
    override val syncIconState: StateFlow<SyncIconState> = _syncIconState

    init {
        val localTimestampFlow = appPreferences.localDataTimestamp.onModified
            .onEach { }
            .let { modifiedFlow ->
                kotlinx.coroutines.flow.flow {
                    emit(appPreferences.localDataTimestamp.get())
                    modifiedFlow.collect { emit(it) }
                }
            }

        kotlinx.coroutines.flow.combine(
            supabaseService.state,
            localTimestampFlow
        ) { authState, localTimestamp ->
            when (authState) {
                is SupabaseAuthState.SignedIn -> {
                    val localMs = localTimestamp?.toEpochMilliseconds()
                    val lastSyncMs = authState.lastSyncTimestamp
                    val hasUnsavedChanges = when {
                        lastSyncMs == null -> true
                        localMs != null && localMs > lastSyncMs -> true
                        else -> false
                    }
                    when {
                        authState.isSyncing -> SyncIconState(loading = true)
                        authState.syncError != null -> SyncIconState(loading = false, indicator = SyncIconIndicator.Error)
                        hasUnsavedChanges -> SyncIconState(loading = false, indicator = SyncIconIndicator.PendingUpload)
                        else -> SyncIconState(loading = false, indicator = SyncIconIndicator.UpToDate)
                    }
                }
                SupabaseAuthState.Loading -> SyncIconState(loading = true)
                SupabaseAuthState.NotConfigured,
                is SupabaseAuthState.SignedOut -> SyncIconState(loading = false, indicator = SyncIconIndicator.Disabled)
            }
        }
            .onEach { _syncIconState.value = it }
            .launchIn(viewModelScope)
    }

    override fun trySync(): Boolean {
        val auth = supabaseService.state.value
        return if (auth is SupabaseAuthState.SignedIn) {
            viewModelScope.launch {
                supabaseService.uploadBackup()
            }
            true
        } else {
            false
        }
    }

    private fun SyncFeatureState.toSyncIconStateFlow(): Flow<SyncIconState> {
        return when (this) {
            SyncFeatureState.Disabled -> flowOf(SyncIconState())
            SyncFeatureState.Loading -> flowOf(SyncIconState(true))
            is SyncFeatureState.Error -> flowOf(SyncIconState(false, SyncIconIndicator.Error))
            is SyncFeatureState.Enabled -> toSyncIconStateFlow()
        }
    }

    private fun SyncFeatureState.Enabled.toSyncIconStateFlow(): Flow<SyncIconState> {
        return state.flatMapLatest {
            when (it) {
                SyncState.Refreshing,
                SyncState.Uploading,
                SyncState.Downloading -> flowOf(SyncIconState(true))

                is SyncState.TrackingChanges -> it.uploadAvailable.map { uploadAvailable ->
                    SyncIconState(
                        loading = false,
                        indicator = when {
                            uploadAvailable -> SyncIconIndicator.PendingUpload
                            else -> SyncIconIndicator.UpToDate
                        }
                    )
                }

                SyncState.Canceled -> flowOf(SyncIconState(false, SyncIconIndicator.Canceled))
                is SyncState.Conflict -> flowOf(SyncIconState(false, SyncIconIndicator.Disabled))
                is SyncState.Error -> flowOf(SyncIconState(false, SyncIconIndicator.Error))
            }
        }
    }

}