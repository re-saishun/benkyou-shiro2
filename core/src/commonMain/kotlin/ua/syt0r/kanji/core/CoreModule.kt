package ua.syt0r.kanji.core

import kotlinx.serialization.json.Json
import org.koin.dsl.binds
import org.koin.dsl.module
import ua.syt0r.kanji.core.analytics.AnalyticsManager
import ua.syt0r.kanji.core.analytics.PrintAnalyticsManager
import ua.syt0r.kanji.core.app_data.AppDataDatabaseProvider
import ua.syt0r.kanji.core.app_data.AppDataRepository
import ua.syt0r.kanji.core.app_data.SqlDelightAppDataRepository
import ua.syt0r.kanji.core.backup.BackupManager
import ua.syt0r.kanji.core.backup.BackupRestoreCompletionNotifier
import ua.syt0r.kanji.core.backup.BackupRestoreEventsProvider
import ua.syt0r.kanji.core.backup.BackupRestoreObservable
import ua.syt0r.kanji.core.backup.DefaultBackupManager
import ua.syt0r.kanji.core.feedback.DefaultFeedbackManager
import ua.syt0r.kanji.core.feedback.DefaultFeedbackUserDataProvider
import ua.syt0r.kanji.core.feedback.FeedbackManager
import ua.syt0r.kanji.core.feedback.FeedbackUserDataProvider
import ua.syt0r.kanji.core.grammar.DefaultGrammarTestGenerator
import ua.syt0r.kanji.core.grammar.GrammarTestGenerator
import ua.syt0r.kanji.core.japanese.CharacterClassifier
import ua.syt0r.kanji.core.japanese.DefaultCharacterClassifier
import ua.syt0r.kanji.core.multiplayer.DefaultLiveMultiplayerRepository
import ua.syt0r.kanji.core.multiplayer.DefaultLiveQuestionBuilder
import ua.syt0r.kanji.core.multiplayer.LiveMultiplayerRepository
import ua.syt0r.kanji.core.multiplayer.LiveQuestionBuilder
import ua.syt0r.kanji.core.srs.applySrsDefinitions
import ua.syt0r.kanji.core.streak.DailyStreakTracker
import ua.syt0r.kanji.core.streak.DefaultDailyStreakTracker
import ua.syt0r.kanji.core.supabase.DefaultSupabaseService
import ua.syt0r.kanji.core.supabase.SupabaseService
import ua.syt0r.kanji.core.sync.addSyncDefinitions
import ua.syt0r.kanji.core.theme_manager.ThemeManager
import ua.syt0r.kanji.core.time.DefaultTimeUtils
import ua.syt0r.kanji.core.time.TimeUtils
import ua.syt0r.kanji.core.user_data.database.addUserDataDatabaseDefinitions
import ua.syt0r.kanji.core.user_data.preferences.BackupPropertiesHolder
import ua.syt0r.kanji.core.user_data.preferences.DataStorePreferencesManager
import ua.syt0r.kanji.core.user_data.preferences.DefaultPreferencesBackupManager
import ua.syt0r.kanji.core.user_data.preferences.DefaultUserPreferencesMigrationManager
import ua.syt0r.kanji.core.user_data.preferences.PreferencesBackupManager
import ua.syt0r.kanji.core.user_data.preferences.PreferencesContract
import ua.syt0r.kanji.core.user_data.preferences.PreferencesManager
import ua.syt0r.kanji.core.user_data.preferences.UserPreferencesMigrationManager

val coreModule = module {

    applySrsDefinitions()
    addNetworkClientsDefinitions()
    addSyncDefinitions()
    addAccountDefinitions()
    addUserDataDatabaseDefinitions()

    single<AnalyticsManager> { PrintAnalyticsManager() }

    single<AppDataRepository> {
        SqlDelightAppDataRepository(
            databaseProvider = get(),
            appPreferences = get()
        )
    }

    factory<PreferencesBackupManager> {
        DefaultPreferencesBackupManager(
            preferencesManager = get(),
            backupPropertiesHolder = get(),
            timeUtils = get()
        )
    }

    single<UserPreferencesMigrationManager> {
        DefaultUserPreferencesMigrationManager(
            dataStore = get()
        )
    }

    single {
        DataStorePreferencesManager(
            dataStore = get(),
            migrationManager = get(),
            timeUtils = get()
        )
    } binds arrayOf(
        PreferencesManager::class,
        BackupPropertiesHolder::class
    )

    single<PreferencesContract.AppPreferences> { get<PreferencesManager>().appPreferences }

    single<PreferencesContract.PracticePreferences> { get<PreferencesManager>().practicePreferences }

    single { BackupRestoreObservable() } binds arrayOf(
        BackupRestoreCompletionNotifier::class,
        BackupRestoreEventsProvider::class
    )

    factory<BackupManager> {
        DefaultBackupManager(
            userDataDatabaseManager = get(),
            preferencesBackupManager = get(),
            archiveHandler = get(),
            restoreCompletionNotifier = get()
        )
    }

    factory<TimeUtils> { DefaultTimeUtils }

    single<DailyStreakTracker> {
        DefaultDailyStreakTracker(
            appPreferences = get(),
            timeUtils = get(),
            reviewHistoryRepository = get()
        )
    }

    single<ThemeManager> {
        ThemeManager(appPreferences = get())
    }

    single<CharacterClassifier> { DefaultCharacterClassifier(appDataRepository = get()) }

    single<Json> { Json.Default }

    single<NetworkApi> {
        DefaultNetworkApi(
            networkClients = get(),
            json = Json { ignoreUnknownKeys = true }
        )
    }

    factory<FeedbackManager> {
        DefaultFeedbackManager(
            networkApi = get(),
            userDataProvider = get()
        )
    }

    factory<FeedbackUserDataProvider> {
        DefaultFeedbackUserDataProvider()
    }

    single {
        VocabCardResolver(
            vocabPracticeRepository = get(),
            appDataRepository = get()
        )
    }

    single<SupabaseService> {
        DefaultSupabaseService(
            appSecretsConfig = get(),
            appPreferences = get(),
            networkClients = get(),
            googleSignInBridge = get(),
            backupManager = get(),
            syncBackupFileProvider = get(),
            platformFileHandler = get(),
            applyRemoteSyncDataUseCase = get(),
            timeUtils = get()
        )
    }

    factory<LiveQuestionBuilder> {
        DefaultLiveQuestionBuilder(
            letterPracticeRepository = get(),
            vocabPracticeRepository = get(),
            grammarPracticeRepository = get(),
            grammarTestGenerator = get(),
            vocabCardResolver = get(),
            appDataRepository = get(),
            deckOrganizationRepository = get()
        )
    }

    single<LiveMultiplayerRepository> {
        DefaultLiveMultiplayerRepository(
            supabaseService = get(),
            networkClients = get(),
            httpClientEngineFactory = get(),
            secureStorage = get(),
            appPreferences = get()
        )
    }

    single<GrammarTestGenerator> {
        DefaultGrammarTestGenerator(
            networkClients = get(),
            appPreferences = get(),
            supabaseService = get(),
            appDataRepository = get()
        )
    }

    single<ua.syt0r.kanji.core.deck_organization.DeckOrganizationRepository> {
        ua.syt0r.kanji.core.deck_organization.DefaultDeckOrganizationRepository(
            appPreferences = get()
        )
    }

}