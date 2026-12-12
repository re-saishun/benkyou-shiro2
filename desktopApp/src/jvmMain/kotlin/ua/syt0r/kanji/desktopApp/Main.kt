package ua.syt0r.kanji.desktopApp

import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import org.koin.core.context.GlobalContext
import org.jetbrains.compose.resources.painterResource
import org.koin.core.context.loadKoinModules
import org.koin.core.context.startKoin
import org.koin.dsl.module
import ua.syt0r.kanji.di.appModules
import ua.syt0r.kanji.presentation.KanjiDojoApp
import ua.syt0r.kanji.presentation.common.resources.string.resolveString
import ua.syt0r.kanji.presentation.screen.main.screen.credits.GetCreditLibrariesUseCase
import ua.syt0r.kanji.presentation.screen.main.features.DeepLinkHandler
import ua.syt0r.kanji.presentation.screen.main.screen.account.AccountScreenContract
import ua.syt0r.kanji.presentation.screen.main.screen.sponsor.SponsorScreenContract
import java.io.File

val desktopAppModule = module {
    factory<GetCreditLibrariesUseCase> { JvmGetCreditLibrariesUseCase }
    single<AccountScreenContract.Content> { DesktopAccountScreenContent }
    single<SponsorScreenContract.Content> { DesktopSponsorScreenContent }
    desktopBackupScreenComponents()
}

@OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
fun main(args: Array<String>) = application {

    val koinModuleList = appModules.plus(desktopAppModule)
    startKoin { loadKoinModules(koinModuleList) }
    registerOAuthProtocolHandler()
    val deepLinkHandler = GlobalContext.get().get<DeepLinkHandler>()
    args.firstOrNull { it.startsWith("kanji-dojo://", ignoreCase = true) }
        ?.let(deepLinkHandler::notifyDeepLink)

    val windowState = rememberWindowState(
        size = DpSize(1000.dp, 600.dp)
    )

    Window(
        onCloseRequest = { exitApplication() },
        state = windowState,
        title = resolveString { appName },
        icon = painterResource(Res.drawable.windowIcon)
    ) {

        KanjiDojoApp(
            windowSizeClass = calculateWindowSizeClass(),
            deepLinkHandler = deepLinkHandler
        )

    }

}

private fun registerOAuthProtocolHandler() {
    if (!System.getProperty("os.name").contains("Windows", ignoreCase = true)) return

    val executable = System.getProperty("jpackage.app-path")
        ?: ProcessHandle.current().info().command().orElse(null)
            ?.takeIf {
                it.endsWith(".exe", ignoreCase = true) &&
                    File(it).name.lowercase() !in setOf("java.exe", "javaw.exe")
            }
        ?: return
    val registryPath = "HKCU\\Software\\Classes\\kanji-dojo"
    val commands = listOf(
        listOf("reg.exe", "add", registryPath, "/ve", "/d", "URL:Kanji Dojo OAuth callback", "/f"),
        listOf("reg.exe", "add", registryPath, "/v", "URL Protocol", "/d", "", "/f"),
        listOf(
            "reg.exe", "add", "$registryPath\\shell\\open\\command", "/ve",
            "/d", "\"$executable\" \"%1\"", "/f"
        )
    )
    commands.forEach { command ->
        val result = ProcessBuilder(command).start().waitFor()
        check(result == 0) { "Failed to register the Kanji Dojo OAuth URL handler." }
    }
}
