package ua.syt0r.kanji.desktopApp

import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.painterResource
import org.koin.core.context.GlobalContext
import org.koin.core.context.loadKoinModules
import org.koin.core.context.startKoin
import org.koin.dsl.module
import ua.syt0r.kanji.core.speak.SpeakVoiceCallBridge
import ua.syt0r.kanji.di.appModules
import ua.syt0r.kanji.presentation.KanjiDojoApp
import ua.syt0r.kanji.presentation.multiplatformViewModel
import ua.syt0r.kanji.presentation.screen.main.features.DeepLinkHandler
import ua.syt0r.kanji.presentation.screen.main.screen.account.AccountScreenContract
import ua.syt0r.kanji.presentation.screen.main.screen.credits.GetCreditLibrariesUseCase
import ua.syt0r.kanji.presentation.screen.main.screen.sponsor.SponsorScreenContract
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import javax.swing.JOptionPane

val desktopAppModule = module {
    factory<GetCreditLibrariesUseCase> { JvmGetCreditLibrariesUseCase }
    single<AccountScreenContract.Content> { DesktopAccountScreenContent }
    single<SponsorScreenContract.Content> { DesktopSponsorScreenContent }
    multiplatformViewModel<DesktopAccountScreenContract.ViewModel> {
        DesktopAccountScreenViewModel(
            coroutineScope = it.component1(),
            accountManager = get(),
            supabaseService = get(),
            appPreferences = get(),
            liveTestHistoryRepository = get()
        )
    }
    desktopBackupScreenComponents()
}

@OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
fun main(args: Array<String>) {
    try {
        val deepLinkArg = args.firstOrNull { it.startsWith("kanji-dojo://", ignoreCase = true) }
        if (deepLinkArg != null && SingleInstanceDeepLinkBridge.tryForwardToRunningInstance(deepLinkArg)) {
            return
        }

        if (GlobalContext.getOrNull() == null) {
            val koinModuleList = appModules.plus(desktopAppModule)
            startKoin { loadKoinModules(koinModuleList) }
        }
        registerOAuthProtocolHandler()
        val deepLinkHandler = GlobalContext.get().get<DeepLinkHandler>()

        SingleInstanceDeepLinkBridge.startServer { incomingLink ->
            deepLinkHandler.notifyDeepLink(incomingLink)
        }

        deepLinkArg?.let(deepLinkHandler::notifyDeepLink)

        application {
            val windowState = rememberWindowState(
                size = DpSize(1100.dp, 720.dp)
            )

            Window(
                onCloseRequest = {
                    runCatching {
                        runBlocking {
                            GlobalContext.get().get<SpeakVoiceCallBridge>().stopCall()
                        }
                    }
                    SingleInstanceDeepLinkBridge.stopServer()
                    exitApplication()
                },
                state = windowState,
                title = "勉強 Shiro!",
                icon = painterResource(Res.drawable.windowIcon)
            ) {
                KanjiDojoApp(
                    windowSizeClass = calculateWindowSizeClass(),
                    deepLinkHandler = deepLinkHandler
                )
            }
        }
    } catch (t: Throwable) {
        val logFile = runCatching {
            File(System.getProperty("user.home"), ".kanji-dojo/startup-error.log").apply {
                parentFile?.mkdirs()
                writeText(t.stackTraceToString())
            }
        }.getOrNull()
        runCatching {
            JOptionPane.showMessageDialog(
                null,
                "Failed to launch 勉強 Shiro!:\n${t.message ?: t::class.simpleName}" +
                    (logFile?.let { "\n\nLog saved to:\n${it.absolutePath}" } ?: ""),
                "勉強 Shiro! Startup Error",
                JOptionPane.ERROR_MESSAGE
            )
        }
        t.printStackTrace()
    }
}

private object SingleInstanceDeepLinkBridge {

    private val portFile: File
        get() = File(System.getProperty("user.home"), ".kanji-dojo/ipc.port")

    @Volatile
    private var serverSocket: ServerSocket? = null

    fun tryForwardToRunningInstance(link: String): Boolean {
        val file = portFile
        if (!file.exists()) return false
        val port = file.readText().trim().toIntOrNull() ?: return false
        return runCatching {
            Socket(InetAddress.getByName("127.0.0.1"), port).use { socket ->
                socket.soTimeout = 1500
                socket.getOutputStream().bufferedWriter().use { writer ->
                    writer.write(link)
                    writer.newLine()
                    writer.flush()
                }
            }
            true
        }.getOrDefault(false)
    }

    fun startServer(onDeepLink: (String) -> Unit) {
        if (serverSocket != null) return
        runCatching {
            val socket = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
            serverSocket = socket
            portFile.parentFile?.mkdirs()
            portFile.writeText(socket.localPort.toString())

            Thread({
                while (!socket.isClosed) {
                    runCatching {
                        socket.accept().use { client ->
                            val line = client.getInputStream().bufferedReader().readLine()?.trim()
                            if (!line.isNullOrBlank()) {
                                onDeepLink(line)
                            }
                        }
                    }
                }
            }, "kanji-dojo-deeplink-ipc").apply {
                isDaemon = true
                start()
            }
        }
    }

    fun stopServer() {
        runCatching { serverSocket?.close() }
        serverSocket = null
        runCatching { portFile.delete() }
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
        listOf("reg.exe", "add", registryPath, "/ve", "/d", "URL:Benkyou Shiro OAuth callback", "/f"),
        listOf("reg.exe", "add", registryPath, "/v", "URL Protocol", "/d", "", "/f"),
        listOf(
            "reg.exe", "add", "$registryPath\\shell\\open\\command", "/ve",
            "/d", "\"$executable\" \"%1\"", "/f"
        )
    )
    commands.forEach { command ->
        runCatching { ProcessBuilder(command).start().waitFor() }
    }
}
