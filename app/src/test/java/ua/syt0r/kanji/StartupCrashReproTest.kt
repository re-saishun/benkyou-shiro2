package ua.syt0r.kanji

import android.app.Application
import android.content.ContentProvider
import android.content.pm.ProviderInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin
import org.koin.core.parameter.parametersOf
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import ua.syt0r.kanji.application.KanjiApplication
import ua.syt0r.kanji.core.app_data.AppDataDatabaseProvider
import ua.syt0r.kanji.core.grammar.GrammarCatalogService
import ua.syt0r.kanji.core.speak.SpeakVoiceCallBridge
import ua.syt0r.kanji.core.srs.GrammarSrsManager
import ua.syt0r.kanji.core.srs.LetterSrsManager
import ua.syt0r.kanji.core.srs.VocabSrsManager
import ua.syt0r.kanji.core.supabase.GoogleSignInBridge
import ua.syt0r.kanji.core.supabase.SupabaseService
import ua.syt0r.kanji.core.user_data.database.GrammarPracticeRepository
import ua.syt0r.kanji.core.user_data.database.UserDataDatabaseContract
import ua.syt0r.kanji.presentation.screen.main.FdroidAccountScreenContract
import ua.syt0r.kanji.presentation.screen.main.MainActivity
import ua.syt0r.kanji.presentation.screen.main.MainContract
import ua.syt0r.kanji.presentation.screen.main.screen.daily_limit.DailyLimitScreenContract
import ua.syt0r.kanji.presentation.screen.main.screen.deck_picker.DeckPickerScreenContract
import ua.syt0r.kanji.presentation.screen.main.screen.home.HomeScreenContract
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.general_dashboard.GeneralDashboardScreenContract
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.grammar_dashboard.GrammarDashboardScreenContract
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.letters_dashboard.LettersDashboardScreenContract
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.search.SearchScreenContract
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.settings.SettingsScreenContract
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.speak.SpeakScreenContract
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.stats.StatsScreenContract
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.vocab_dashboard.VocabDashboardScreenContract
import ua.syt0r.kanji.presentation.screen.main.screen.text_analysis.TextAnalysisViewModel

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = KanjiApplication::class)
class StartupCrashReproTest : KoinComponent {

    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val providerClass = Class.forName("org.jetbrains.compose.resources.AndroidContextProvider")
        val ctor = providerClass.getDeclaredConstructor()
        ctor.isAccessible = true
        val provider = ctor.newInstance() as ContentProvider
        provider.attachInfo(app, ProviderInfo().apply {
            packageName = app.packageName
            authority = "${app.packageName}.resources.AndroidContextProvider"
        })
    }

    @After
    fun tearDown() {
        if (GlobalContext.getOrNull() != null) {
            stopKoin()
        }
    }

    @Test
    fun verifyLauncherIconAndThemeResources() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val icon = ContextCompat.getDrawable(app, R.mipmap.ic_launcher)
        assertNotNull("ic_launcher drawable should inflate", icon)
        val roundIcon = ContextCompat.getDrawable(app, R.mipmap.ic_launcher_round)
        assertNotNull("ic_launcher_round drawable should inflate", roundIcon)
        if (icon is AdaptiveIconDrawable) {
            assertNotNull("Adaptive background", icon.background)
            assertNotNull("Adaptive foreground", icon.foreground)
        }
        val bitmap = Bitmap.createBitmap(108, 108, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        icon!!.setBounds(0, 0, 108, 108)
        icon.draw(canvas)
        roundIcon!!.setBounds(0, 0, 108, 108)
        roundIcon.draw(canvas)
        bitmap.recycle()
    }

    @Test
    fun verifyMainActivityLaunchAndComposeFrame() {
        val controller = Robolectric.buildActivity(MainActivity::class.java)
            .create()
            .start()
            .resume()
            .visible()

        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

        val userDbManager = get<UserDataDatabaseContract.Manager>()
        runBlocking {
            userDbManager.readTransaction {
                getAllLetterDecks().executeAsList()
                getVocabDecks().executeAsList()
            }
            get<GrammarPracticeRepository>().getDecks()
            get<LetterSrsManager>().getDecks()
            get<VocabSrsManager>().getDecks()
            get<GrammarSrsManager>().getDecks()
        }

        val appDataProvider = get<AppDataDatabaseProvider>()
        val appDb = runBlocking { appDataProvider.provideAsync().await() }
        assertNotNull(appDb)
        val strokes = appDb.lettersQueries.getStrokes("日").executeAsList()
        assertTrue("AppDataDatabase should contain strokes for 日", strokes.isNotEmpty())

        assertNotNull(get<SupabaseService>())
        assertNotNull(get<GoogleSignInBridge>())
        assertNotNull(get<SpeakVoiceCallBridge>())
        assertNotNull(get<GrammarCatalogService>())

        val vmScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        try {
            get<MainContract.ViewModel> { parametersOf(vmScope) }
            get<HomeScreenContract.ViewModel> { parametersOf(vmScope) }
            get<GeneralDashboardScreenContract.ViewModel> { parametersOf(vmScope) }
            get<GrammarDashboardScreenContract.ViewModel> { parametersOf(vmScope) }
            get<LettersDashboardScreenContract.ViewModel> { parametersOf(vmScope) }
            get<VocabDashboardScreenContract.ViewModel> { parametersOf(vmScope) }
            get<StatsScreenContract.ViewModel> { parametersOf(vmScope) }
            get<SearchScreenContract.ViewModel> { parametersOf(vmScope) }
            get<SpeakScreenContract.ViewModel> { parametersOf(vmScope) }
            get<SettingsScreenContract.ViewModel> { parametersOf(vmScope) }
            get<FdroidAccountScreenContract.ViewModel> { parametersOf(vmScope) }
            get<DailyLimitScreenContract.ViewModel> { parametersOf(vmScope) }
            get<TextAnalysisViewModel> { parametersOf(vmScope) }
            get<DeckPickerScreenContract.ViewModel> { parametersOf(vmScope) }
        } finally {
            vmScope.cancel()
        }

        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertNotNull(controller.get())
    }

}
