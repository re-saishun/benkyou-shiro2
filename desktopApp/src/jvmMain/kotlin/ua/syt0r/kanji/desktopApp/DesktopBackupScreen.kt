package ua.syt0r.kanji.desktopApp

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.datetime.Instant
import org.koin.compose.koinInject
import org.koin.core.module.Module
import ua.syt0r.kanji.core.backup.BackupManager
import ua.syt0r.kanji.core.file.PlatformFile
import ua.syt0r.kanji.core.toLocalDateTime
import ua.syt0r.kanji.core.user_data.db.UserDataDatabase
import ua.syt0r.kanji.presentation.getMultiplatformViewModel
import ua.syt0r.kanji.presentation.multiplatformViewModel
import ua.syt0r.kanji.presentation.screen.main.MainNavigationState
import ua.syt0r.kanji.presentation.screen.main.screen.backup.BackupScreenContract
import ua.syt0r.kanji.presentation.screen.main.screen.backup.BackupScreenContract.ScreenState
import ua.syt0r.kanji.presentation.screen.main.screen.backup.BackupScreenUI
import ua.syt0r.kanji.presentation.screen.main.screen.backup.getDefaultBackupFileName
import java.io.File
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter

fun Module.desktopBackupScreenComponents() {
    single<BackupScreenContract.Content> { DesktopBackupScreenContent }
    multiplatformViewModel {
        DesktopBackupScreenViewModel(
            coroutineScope = it.component1(),
            backupManager = get()
        )
    }
}

private object DesktopBackupScreenContent : BackupScreenContract.Content {
    @Composable
    override fun invoke(navigationState: MainNavigationState) {
        val viewModel = getMultiplatformViewModel<DesktopBackupScreenViewModel>()
        val filePicker = remember {
            object {
                fun save() {
                    val chooser = JFileChooser().apply {
                        dialogTitle = "Save backup"
                        selectedFile = File(getDefaultBackupFileName())
                        fileFilter = FileNameExtensionFilter("ZIP backup", "zip")
                    }
                    if (chooser.showSaveDialog(null) == JFileChooser.APPROVE_OPTION) {
                        viewModel.createBackup(PlatformFile(chooser.selectedFile.toURI()))
                    }
                }

                fun open() {
                    val chooser = JFileChooser().apply {
                        dialogTitle = "Open backup"
                        fileFilter = FileNameExtensionFilter("ZIP backup", "zip")
                    }
                    if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                        viewModel.readBackupInfo(PlatformFile(chooser.selectedFile.toURI()))
                    }
                }
            }
        }
        BackupScreenUI(
            state = viewModel.state.collectAsState(),
            onUpButtonClick = navigationState::navigateBack,
            createBackup = filePicker::save,
            readBackup = filePicker::open,
            restoreFromBackup = viewModel::restoreFromBackup
        )
    }
}

private class DesktopBackupScreenViewModel(
    private val coroutineScope: CoroutineScope,
    private val backupManager: BackupManager
) {
    private val mutableState = MutableStateFlow<ScreenState>(ScreenState.Idle)
    val state: StateFlow<ScreenState> = mutableState

    fun createBackup(file: PlatformFile) {
        mutableState.value = ScreenState.UninterruptibleLoading
        coroutineScope.launch {
            mutableState.value = runCatching {
                backupManager.backupTo(file)
                ScreenState.ActionCompleted
            }.getOrElse { ScreenState.Error(it.message) }
        }
    }

    fun readBackupInfo(file: PlatformFile) {
        mutableState.value = ScreenState.Loading
        coroutineScope.launch {
            mutableState.value = runCatching {
                val info = backupManager.readInfoFrom(file)
                val schemaVersion = UserDataDatabase.Schema.version
                require(info.databaseVersion <= schemaVersion) {
                    "Backup schema ${info.databaseVersion} is newer than this app's schema $schemaVersion."
                }
                ScreenState.RestoreConfirmation(
                    file = file,
                    currentDbVersion = schemaVersion,
                    backupDbVersion = info.databaseVersion,
                    backupCreateTimestamp = Instant
                        .fromEpochMilliseconds(info.backupCreateTimestamp)
                        .toLocalDateTime()
                )
            }.getOrElse { ScreenState.Error(it.message) }
        }
    }

    fun restoreFromBackup() {
        val confirmation = mutableState.value as? ScreenState.RestoreConfirmation ?: return
        mutableState.value = ScreenState.UninterruptibleLoading
        coroutineScope.launch {
            mutableState.value = runCatching {
                backupManager.restoreFrom(confirmation.file)
                ScreenState.ActionCompleted
            }.getOrElse { ScreenState.Error(it.message) }
        }
    }
}
