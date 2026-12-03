package ua.syt0r.kanji.di

import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module
import ua.syt0r.kanji.AndroidAppSecretsConfig
import ua.syt0r.kanji.auth.AndroidGoogleSignInBridge
import ua.syt0r.kanji.auth.CurrentActivityTracker
import ua.syt0r.kanji.core.AppSecretsConfig
import ua.syt0r.kanji.core.speak.SpeakVoiceCallBridge
import ua.syt0r.kanji.core.speak.SpeakVrmManager
import ua.syt0r.kanji.core.supabase.GoogleSignInBridge
import ua.syt0r.kanji.presentation.screen.AndroidGetCreditLibrariesUseCase
import ua.syt0r.kanji.presentation.screen.main.screen.credits.GetCreditLibrariesUseCase
import ua.syt0r.kanji.speak.AndroidKokoroTtsEngine
import ua.syt0r.kanji.speak.AndroidSpeakVrmManager
import ua.syt0r.kanji.speak.SupabaseLiveVoiceCallBridge

val appComponentsModule = module {

    single<AppSecretsConfig> { AndroidAppSecretsConfig() }

    single { CurrentActivityTracker() }

    single<GoogleSignInBridge> {
        AndroidGoogleSignInBridge(
            activityTracker = get()
        )
    }

    single {
        AndroidKokoroTtsEngine(
            context = androidContext(),
            engineFactory = get()
        )
    }

    single<SpeakVrmManager> {
        AndroidSpeakVrmManager(
            context = androidContext(),
            supabaseService = get(),
            engineFactory = get()
        )
    }

    single<SpeakVoiceCallBridge> {
        SupabaseLiveVoiceCallBridge(
            context = androidContext(),
            supabaseService = get(),
            networkClients = get(),
            engineFactory = get(),
            kokoroEngine = get()
        )
    }

    factory<GetCreditLibrariesUseCase> {
        AndroidGetCreditLibrariesUseCase(
            context = androidContext()
        )
    }

}