package ua.syt0r.kanji.presentation.screen.main.screen.live_room

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import kotlinx.coroutines.launch
import ua.syt0r.kanji.presentation.common.MultiplatformBackHandler
import ua.syt0r.kanji.presentation.common.resources.string.resolveString
import ua.syt0r.kanji.presentation.getMultiplatformViewModel
import ua.syt0r.kanji.presentation.screen.main.MainNavigationState
import ua.syt0r.kanji.presentation.screen.main.screen.deck_details.rememberPracticeSharer

@Composable
fun LiveRoomScreen(
    roomId: String,
    code: String,
    isHost: Boolean,
    mainNavigationState: MainNavigationState,
    viewModel: LiveRoomScreenContract.ViewModel = getMultiplatformViewModel()
) {
    LaunchedEffect(roomId, isHost) {
        viewModel.initialize(roomId = roomId, isHost = isHost)
    }

    val state = viewModel.state.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val clipboardManager = LocalClipboardManager.current
    val sharer = rememberPracticeSharer(snackbarHostState)
    val coroutineScope = rememberCoroutineScope()
    val strings = resolveString { liveTest }

    var showLeaveDialog by remember { mutableStateOf(false) }

    val activeRoomState = state.value as? LiveRoomScreenContract.ScreenState.Active
    val isFinished = activeRoomState?.room?.parsedStatus == ua.syt0r.kanji.core.multiplayer.LiveRoomStatus.Finished

    MultiplatformBackHandler {
        if (activeRoomState == null || isFinished) {
            mainNavigationState.popUpToHome()
        } else {
            showLeaveDialog = true
        }
    }

    LiveRoomScreenUI(
        state = state,
        fallbackCode = code,
        snackbarHostState = snackbarHostState,
        showLeaveDialog = showLeaveDialog,
        onRequestLeave = {
            if (activeRoomState == null || isFinished) {
                mainNavigationState.popUpToHome()
            } else {
                showLeaveDialog = true
            }
        },
        onDismissLeave = { showLeaveDialog = false },
        onConfirmLeave = {
            showLeaveDialog = false
            if (activeRoomState?.isHost == true && !isFinished) {
                viewModel.finishSessionAndLeave { mainNavigationState.popUpToHome() }
            } else {
                mainNavigationState.popUpToHome()
            }
        },
        onBackHome = { mainNavigationState.popUpToHome() },
        onCopyCode = { roomCode ->
            clipboardManager.setText(AnnotatedString(roomCode))
            coroutineScope.launch { snackbarHostState.showSnackbar(strings.codeCopiedMessage) }
        },
        onShareWebLink = { url ->
            clipboardManager.setText(AnnotatedString(url))
            sharer.share(url)
            coroutineScope.launch { snackbarHostState.showSnackbar(strings.linkCopiedMessage) }
        },
        onUpdateHostNickname = viewModel::updateHostNicknameDraft,
        onToggleHostParticipation = viewModel::toggleHostParticipation,
        onStartGame = viewModel::startGame,
        onSubmitChoice = viewModel::submitChoiceAnswer,
        onAddStroke = viewModel::addWritingStroke,
        onUndoStroke = viewModel::undoWritingStroke,
        onRevealVersus = viewModel::revealVersusCard,
        onRateVersus = viewModel::rateVersusTurn,
        onAdvanceToLeaderboard = viewModel::advanceToLeaderboard,
        onAdvanceToNextQuestion = viewModel::advanceToNextQuestion,
        onFinishSession = viewModel::finishSession,
        onSaveTestResult = viewModel::saveTestResultToAccount,
        onSkipSaveTestResult = viewModel::skipSavingTestResult,
        onDismissError = viewModel::dismissActionError
    )
}
