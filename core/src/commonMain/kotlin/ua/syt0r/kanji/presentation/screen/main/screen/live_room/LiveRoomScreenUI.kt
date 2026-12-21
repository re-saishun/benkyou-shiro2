package ua.syt0r.kanji.presentation.screen.main.screen.live_room

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format
import kotlinx.datetime.toLocalDateTime
import ua.syt0r.kanji.core.multiplayer.LiveAnswer
import ua.syt0r.kanji.core.multiplayer.LiveParticipant
import ua.syt0r.kanji.core.multiplayer.LiveQuestion
import ua.syt0r.kanji.core.multiplayer.LiveRating
import ua.syt0r.kanji.core.multiplayer.LiveRoom
import ua.syt0r.kanji.core.multiplayer.LiveRoomStatus
import ua.syt0r.kanji.core.multiplayer.LiveSubMode
import ua.syt0r.kanji.core.multiplayer.QrCodeCanvas
import ua.syt0r.kanji.presentation.common.CommonDateTimeFormat
import ua.syt0r.kanji.presentation.common.MultiplatformDialog
import ua.syt0r.kanji.presentation.common.resources.string.LiveTestStrings
import ua.syt0r.kanji.presentation.common.resources.string.resolveString
import ua.syt0r.kanji.presentation.common.theme.appCardBorder
import ua.syt0r.kanji.presentation.common.theme.appColors
import ua.syt0r.kanji.presentation.common.ui.FancyLoading
import ua.syt0r.kanji.presentation.common.ui.kanji.Kanji
import ua.syt0r.kanji.presentation.common.ui.kanji.KanjiBackground
import ua.syt0r.kanji.presentation.common.ui.kanji.StrokeInput

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveRoomScreenUI(
    state: State<LiveRoomScreenContract.ScreenState>,
    fallbackCode: String,
    snackbarHostState: SnackbarHostState,
    showLeaveDialog: Boolean,
    onRequestLeave: () -> Unit,
    onDismissLeave: () -> Unit,
    onConfirmLeave: () -> Unit,
    onBackHome: () -> Unit,
    onCopyCode: (String) -> Unit,
    onShareWebLink: (String) -> Unit,
    onUpdateHostNickname: (String) -> Unit,
    onToggleHostParticipation: (Boolean) -> Unit,
    onStartGame: () -> Unit,
    onSubmitChoice: (Int, String) -> Unit,
    onAddStroke: (Path) -> Unit,
    onUndoStroke: () -> Unit,
    onRevealVersus: () -> Unit,
    onRateVersus: (LiveRating) -> Unit,
    onAdvanceToLeaderboard: () -> Unit,
    onAdvanceToNextQuestion: () -> Unit,
    onFinishSession: () -> Unit,
    onSaveTestResult: () -> Unit,
    onSkipSaveTestResult: () -> Unit,
    onDismissError: () -> Unit
) {
    val appColors = MaterialTheme.appColors
    val strings = resolveString { liveTest }
    val currentState = state.value

    Scaffold(
        containerColor = appColors.background,
        snackbarHost = {
            SnackbarHost(snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = appColors.dialogSurface,
                    contentColor = appColors.textPrimary
                )
            }
        },
        topBar = {
            val active = currentState as? LiveRoomScreenContract.ScreenState.Active
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = appColors.background,
                    titleContentColor = appColors.textPrimary
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onRequestLeave,
                        modifier = Modifier.testTag("live_room_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = strings.cancelButton
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = active?.room?.roomName ?: strings.lobbyTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val codeText = active?.room?.code ?: fallbackCode
                        Text(
                            text = codeText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 1.5.sp
                            ),
                            color = appColors.textMuted
                        )
                    }
                },
                actions = {
                    active?.myParticipant?.let { me ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = appColors.accent.copy(alpha = 0.14f),
                            modifier = Modifier.padding(end = 12.dp)
                        ) {
                            Text(
                                text = strings.pointsLabel(me.score),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFeatureSettings = "tnum"
                                ),
                                fontWeight = FontWeight.Bold,
                                color = appColors.accent,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .navigationBarsPadding()
                .imePadding()
        ) {
            when (currentState) {
                LiveRoomScreenContract.ScreenState.Loading -> {
                    FancyLoading(Modifier.fillMaxSize())
                }

                is LiveRoomScreenContract.ScreenState.Error -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ErrorOutline,
                            contentDescription = currentState.message,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = currentState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = appColors.textPrimary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(20.dp))
                        Button(
                            onClick = onBackHome,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(strings.backToHomeButton)
                        }
                    }
                }

                is LiveRoomScreenContract.ScreenState.Active -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        currentState.actionError?.let { err ->
                            Surface(
                                color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onDismissError() }
                            ) {
                                Text(
                                    text = err,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                )
                            }
                        }

                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            AnimatedContent(
                                targetState = currentState.room.parsedStatus,
                                transitionSpec = { fadeIn() togetherWith fadeOut() }
                            ) { status ->
                                when (status) {
                                    LiveRoomStatus.Waiting -> WaitingLobbyContent(
                                        state = currentState,
                                        strings = strings,
                                        onCopyCode = { onCopyCode(currentState.room.code) },
                                        onShareLink = { onShareWebLink(currentState.shareUrl) },
                                        onUpdateHostNickname = onUpdateHostNickname,
                                        onToggleHostParticipation = onToggleHostParticipation,
                                        onStartGame = onStartGame
                                    )

                                    LiveRoomStatus.Playing -> PlayingContent(
                                        state = currentState,
                                        strings = strings,
                                        onSubmitChoice = onSubmitChoice,
                                        onAddStroke = onAddStroke,
                                        onUndoStroke = onUndoStroke,
                                        onRevealVersus = onRevealVersus,
                                        onRateVersus = onRateVersus
                                    )

                                    LiveRoomStatus.Leaderboard,
                                    LiveRoomStatus.Finished -> StandingsContent(
                                        state = currentState,
                                        strings = strings,
                                        isFinal = status == LiveRoomStatus.Finished,
                                        onNextQuestion = onAdvanceToNextQuestion,
                                        onFinishSession = onFinishSession,
                                        onSaveTestResult = onSaveTestResult,
                                        onSkipSaveTestResult = onSkipSaveTestResult,
                                        onBackHome = onBackHome
                                    )
                                }
                            }
                        }

                        if (currentState.isHost && currentState.room.parsedStatus == LiveRoomStatus.Playing) {
                            HostFloatingControlBar(
                                state = currentState,
                                strings = strings,
                                onLeaderboard = onAdvanceToLeaderboard,
                                onNextQuestion = onAdvanceToNextQuestion,
                                onFinishSession = onFinishSession
                            )
                        }
                    }
                }
            }
        }
    }

    if (showLeaveDialog) {
        val isHost = activeRoomStateOrFalse(currentState)
        MultiplatformDialog(
            onDismissRequest = onDismissLeave,
            title = { Text(strings.leaveRoomTitle) },
            content = {
                Text(
                    text = if (isHost) strings.leaveRoomHostMessage else strings.leaveRoomGuestMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = appColors.textMuted
                )
            },
            buttons = {
                TextButton(
                    onClick = onDismissLeave,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text(strings.cancelButton)
                }
                Button(
                    onClick = onConfirmLeave,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text(strings.leaveConfirmButton)
                }
            }
        )
    }
}

private fun activeRoomStateOrFalse(state: LiveRoomScreenContract.ScreenState): Boolean {
    return (state as? LiveRoomScreenContract.ScreenState.Active)?.isHost == true
}

@Composable
private fun WaitingLobbyContent(
    state: LiveRoomScreenContract.ScreenState.Active,
    strings: LiveTestStrings,
    onCopyCode: () -> Unit,
    onShareLink: () -> Unit,
    onUpdateHostNickname: (String) -> Unit,
    onToggleHostParticipation: (Boolean) -> Unit,
    onStartGame: () -> Unit
) {
    val appColors = MaterialTheme.appColors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .wrapContentWidth()
            .widthIn(max = 540.dp)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Invite Card (Code + QR + Share)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = appColors.card,
            border = appCardBorder(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = strings.roomCodeTitle.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = appColors.textMuted
                )
                Text(
                    text = state.room.code,
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 6.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = appColors.accent,
                    modifier = Modifier.testTag("live_lobby_room_code")
                )

                if (state.isHost) {
                    QrCodeCanvas(
                        data = state.shareUrl,
                        modifier = Modifier.size(168.dp)
                    )
                    Text(
                        text = state.shareUrl,
                        style = MaterialTheme.typography.labelSmall,
                        color = appColors.textMuted,
                        textAlign = TextAlign.Center
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onCopyCode,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("live_lobby_copy_code")
                    ) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = strings.copyCodeButton, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.copyCodeButton, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = onShareLink,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("live_lobby_share_link")
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = strings.shareLinkButton, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.shareLinkButton, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        if (state.isHost) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = appColors.card,
                border = appCardBorder(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.hostParticipateToggle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = appColors.textPrimary
                            )
                            Text(
                                text = strings.hostParticipateSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = appColors.textMuted
                            )
                        }
                        Switch(
                            checked = state.hostParticipatesDraft,
                            onCheckedChange = onToggleHostParticipation,
                            enabled = !state.isBusy,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = appColors.onAccent,
                                checkedTrackColor = appColors.accent
                            ),
                            modifier = Modifier.testTag("live_lobby_host_participate_switch")
                        )
                    }

                    if (state.hostParticipatesDraft) {
                        OutlinedTextField(
                            value = state.hostNicknameDraft,
                            onValueChange = onUpdateHostNickname,
                            label = { Text(strings.nicknameLabel) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("live_lobby_host_nickname_input")
                        )
                    }

                    val isVersus = state.room.parsedSubMode == LiveSubMode.Flashcard
                    val canStart = if (isVersus) state.participants.size >= 2 else state.participants.isNotEmpty()

                    if (isVersus && state.participants.size < 2) {
                        Text(
                            text = strings.versusNeedTwoPlayersHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = appColors.accent
                        )
                    }

                    Button(
                        onClick = onStartGame,
                        enabled = canStart && !state.isBusy,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = appColors.accent,
                            contentColor = appColors.onAccent
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("live_lobby_start_game_button")
                    ) {
                        Text(
                            text = strings.startGameButton,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        } else {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = appColors.accent.copy(alpha = 0.10f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = strings.waitingForHostMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = appColors.textPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }

        // Participants List
        Text(
            text = strings.playersSectionTitle(state.participants.size),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = appColors.textPrimary
        )

        if (state.participants.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = appColors.card,
                border = appCardBorder(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = strings.waitingForPlayersMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = appColors.textMuted,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = appColors.card,
                border = appCardBorder(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    state.participants.forEachIndexed { idx, p ->
                        if (idx > 0) HorizontalDivider(color = appColors.progressTrack)
                        ParticipantRow(
                            participant = p,
                            isMe = p.id == state.myParticipant?.id
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ParticipantRow(
    participant: LiveParticipant,
    isMe: Boolean
) {
    val appColors = MaterialTheme.appColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = if (isMe) "${participant.nickname} (You)" else participant.nickname,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (isMe) FontWeight.Bold else FontWeight.Medium,
            color = appColors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        PlatformBadge(participant.platform)
    }
}

@Composable
private fun PlatformBadge(platform: String) {
    val appColors = MaterialTheme.appColors
    val label = if (platform.equals("web", ignoreCase = true)) "Web" else "Android"
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = appColors.progressTrack,
        border = appCardBorder()
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = appColors.textMuted,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun PlayingContent(
    state: LiveRoomScreenContract.ScreenState.Active,
    strings: LiveTestStrings,
    onSubmitChoice: (Int, String) -> Unit,
    onAddStroke: (Path) -> Unit,
    onUndoStroke: () -> Unit,
    onRevealVersus: () -> Unit,
    onRateVersus: (LiveRating) -> Unit
) {
    val room = state.room
    val question = room.questions.getOrNull(room.currentIndex) ?: return
    val myAnswer = state.myParticipant?.let { me ->
        state.answers.firstOrNull { it.participantId == me.id && it.questionIndex == room.currentIndex }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .wrapContentWidth()
            .widthIn(max = 560.dp)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        QuestionHeaderBar(
            currentIndex = room.currentIndex,
            totalQuestions = room.questions.size,
            timerSeconds = room.timerSeconds,
            remainingSeconds = state.remainingSeconds,
            strings = strings
        )

        when (room.parsedSubMode) {
            LiveSubMode.Reading,
            LiveSubMode.Picker -> ChoiceQuestionContent(
                question = question,
                myAnswer = myAnswer,
                isTimeUp = state.isTimeUp,
                canParticipate = state.myParticipant != null,
                isBusy = state.isBusy,
                strings = strings,
                onSubmitChoice = onSubmitChoice
            )

            LiveSubMode.Writing -> WritingQuestionContent(
                question = question,
                writingState = state.writingState,
                myAnswer = myAnswer,
                isTimeUp = state.isTimeUp,
                canParticipate = state.myParticipant != null,
                strings = strings,
                onAddStroke = onAddStroke,
                onUndoStroke = onUndoStroke
            )

            LiveSubMode.Flashcard -> VersusFlashcardContent(
                state = state,
                question = question,
                strings = strings,
                onReveal = onRevealVersus,
                onRate = onRateVersus
            )
        }
    }
}

@Composable
private fun QuestionHeaderBar(
    currentIndex: Int,
    totalQuestions: Int,
    timerSeconds: Int,
    remainingSeconds: Int?,
    strings: LiveTestStrings
) {
    val appColors = MaterialTheme.appColors
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = strings.questionCounter(currentIndex + 1, totalQuestions.coerceAtLeast(1)),
                style = MaterialTheme.typography.labelLarge,
                color = appColors.textMuted,
                modifier = Modifier.weight(1f)
            )
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (remainingSeconds != null && remainingSeconds <= 5) {
                    MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                } else {
                    appColors.progressTrack
                }
            ) {
                Text(
                    text = if (remainingSeconds != null) {
                        strings.timeRemainingSeconds(remainingSeconds)
                    } else {
                        strings.unlimitedTimerLabel
                    },
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFeatureSettings = "tnum"
                    ),
                    fontWeight = FontWeight.Bold,
                    color = if (remainingSeconds != null && remainingSeconds <= 5) {
                        MaterialTheme.colorScheme.error
                    } else {
                        appColors.textPrimary
                    },
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        if (timerSeconds > 0 && remainingSeconds != null) {
            val fraction = (remainingSeconds.toFloat() / timerSeconds.toFloat()).coerceIn(0f, 1f)
            LinearProgressIndicator(
                progress = { fraction },
                color = if (remainingSeconds <= 5) MaterialTheme.colorScheme.error else appColors.accent,
                trackColor = appColors.progressTrack,
                strokeCap = StrokeCap.Round,
                modifier = Modifier.fillMaxWidth().height(6.dp)
            )
        }
    }
}

@Composable
private fun ChoiceQuestionContent(
    question: LiveQuestion,
    myAnswer: LiveAnswer?,
    isTimeUp: Boolean,
    canParticipate: Boolean,
    isBusy: Boolean,
    strings: LiveTestStrings,
    onSubmitChoice: (Int, String) -> Unit
) {
    val appColors = MaterialTheme.appColors

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = appColors.card,
        border = appCardBorder(),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = question.prompt,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = appColors.textPrimary,
                textAlign = TextAlign.Center
            )
            question.secondaryPrompt?.takeIf { it.isNotBlank() }?.let { sec ->
                Text(
                    text = sec,
                    style = MaterialTheme.typography.bodyMedium,
                    color = appColors.textMuted,
                    textAlign = TextAlign.Center
                )
            }
        }
    }

    when {
        myAnswer != null -> AnswerResultBanner(myAnswer, question, strings)
        isTimeUp -> TimeExpiredBanner(question, strings)
    }

    val locked = !canParticipate || myAnswer != null || isTimeUp || isBusy

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        question.options.forEachIndexed { idx, optionText ->
            val isCorrectOption = optionText == question.correctAnswer
            val border = when {
                myAnswer != null && isCorrectOption -> BorderStroke(1.5.dp, appColors.accent)
                else -> appCardBorder()
            }
            val bg = when {
                myAnswer != null && isCorrectOption -> appColors.accent.copy(alpha = 0.12f)
                else -> appColors.card
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = bg,
                border = border,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = !locked) { onSubmitChoice(idx, optionText) }
                    .testTag("live_choice_$idx")
            ) {
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Text(
                        text = optionText,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        color = appColors.textPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun WritingQuestionContent(
    question: LiveQuestion,
    writingState: LiveRoomScreenContract.ActiveWritingState?,
    myAnswer: LiveAnswer?,
    isTimeUp: Boolean,
    canParticipate: Boolean,
    strings: LiveTestStrings,
    onAddStroke: (Path) -> Unit,
    onUndoStroke: () -> Unit
) {
    val appColors = MaterialTheme.appColors

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = appColors.card,
        border = appCardBorder(),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = question.prompt,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = appColors.textPrimary,
                textAlign = TextAlign.Center
            )
            question.secondaryPrompt?.takeIf { it.isNotBlank() }?.let { sec ->
                Text(
                    text = sec,
                    style = MaterialTheme.typography.bodyMedium,
                    color = appColors.textMuted,
                    textAlign = TextAlign.Center
                )
            }
            if (writingState != null && writingState.totalChars > 1) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 6.dp)
                ) {
                    repeat(writingState.totalChars) { idx ->
                        val active = idx == writingState.activeCharIndex
                        val done = idx < writingState.activeCharIndex || myAnswer != null
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = when {
                                done -> appColors.accent
                                active -> appColors.accent.copy(alpha = 0.22f)
                                else -> appColors.progressTrack
                            },
                            modifier = Modifier.size(width = 28.dp, height = 8.dp)
                        ) {}
                    }
                }
            }
        }
    }

    myAnswer?.let { ans ->
        AnswerResultBanner(ans, question, strings)
        return
    }

    if (isTimeUp) {
        TimeExpiredBanner(question, strings)
        return
    }

    if (!canParticipate || writingState == null) {
        return
    }

    // Stroke counter & Undo row (enabled only while drawnStrokes < expectedStrokes)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = strings.strokeCounter(
                writingState.drawnStrokes.size,
                writingState.expectedStrokesForActiveChar
            ),
            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
            color = appColors.textMuted,
            modifier = Modifier.weight(1f)
        )
        OutlinedButton(
            onClick = onUndoStroke,
            enabled = writingState.canUndo,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("live_writing_undo_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Undo,
                contentDescription = strings.undoButton,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(strings.undoButton)
        }
    }

    // Writing Canvas Board
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentWidth()
            .widthIn(max = 340.dp)
            .aspectRatio(1f)
            .clip(RoundedCornerShape(14.dp))
            .background(appColors.card)
            .border(appCardBorder() ?: BorderStroke(1.dp, appColors.progressTrack), RoundedCornerShape(14.dp))
            .testTag("live_writing_canvas")
    ) {
        KanjiBackground(Modifier.fillMaxSize())
        Kanji(
            strokes = writingState.drawnStrokes,
            modifier = Modifier.fillMaxSize()
        )
        if (!writingState.isEvaluating &&
            writingState.drawnStrokes.size < writingState.expectedStrokesForActiveChar
        ) {
            StrokeInput(
                onUserPathDrawn = onAddStroke,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun VersusFlashcardContent(
    state: LiveRoomScreenContract.ScreenState.Active,
    question: LiveQuestion,
    strings: LiveTestStrings,
    onReveal: () -> Unit,
    onRate: (LiveRating) -> Unit
) {
    val appColors = MaterialTheme.appColors
    val versus = state.room.versusState ?: return
    val myId = state.myParticipant?.id
    val isGuesser = myId == versus.guesserId
    val isEvaluator = myId == versus.evaluatorId

    // Roles Strip
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = appColors.card,
        border = appCardBorder(),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = appColors.accent.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = strings.versusRoundBadge(versus.roundNumber),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = appColors.accent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = when {
                        isGuesser -> strings.versusYourTurnGuess
                        isEvaluator -> strings.versusYourTurnEvaluate
                        else -> strings.versusSpectatingTurn
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = appColors.textMuted
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                VersusRoleChip(
                    roleLabel = strings.versusGuesserLabel,
                    playerName = versus.guesserName,
                    isYou = isGuesser,
                    highlight = isGuesser,
                    modifier = Modifier.weight(1f)
                )
                VersusRoleChip(
                    roleLabel = strings.versusEvaluatorLabel,
                    playerName = versus.evaluatorName,
                    isYou = isEvaluator,
                    highlight = isEvaluator,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    // Flashcard Surface
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = appColors.card,
        border = appCardBorder(),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = question.prompt,
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = appColors.textPrimary,
                textAlign = TextAlign.Center
            )
            question.secondaryPrompt?.takeIf { it.isNotBlank() }?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = appColors.textMuted,
                    textAlign = TextAlign.Center
                )
            }

            if (versus.answerRevealed) {
                HorizontalDivider(
                    color = appColors.progressTrack,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
                if (question.correctAnswer.isNotBlank()) {
                    Text(
                        text = strings.answerPromptLabel.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = appColors.textMuted
                    )
                    Text(
                        text = question.correctAnswer,
                        fontSize = if (question.correctAnswer.length <= 8) 38.sp else 26.sp,
                        lineHeight = if (question.correctAnswer.length <= 8) 44.sp else 32.sp,
                        fontWeight = FontWeight.Bold,
                        color = appColors.accent,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("versus_revealed_correct_answer")
                    )
                }
                if (question.reading.isNotBlank()) {
                    Text(
                        text = question.reading,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = appColors.accent,
                        textAlign = TextAlign.Center
                    )
                }
                if (question.romaji.isNotBlank()) {
                    Text(
                        text = question.romaji,
                        style = MaterialTheme.typography.bodyMedium,
                        color = appColors.textMuted,
                        textAlign = TextAlign.Center
                    )
                }
                if (question.meaning.isNotBlank()) {
                    Text(
                        text = question.meaning,
                        style = MaterialTheme.typography.bodyLarge,
                        color = appColors.textPrimary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }

    if (isEvaluator) {
        if (!versus.answerRevealed) {
            Button(
                onClick = onReveal,
                enabled = !state.isBusy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = appColors.accent,
                    contentColor = appColors.onAccent
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("versus_reveal_button")
            ) {
                Icon(Icons.Outlined.Visibility, contentDescription = strings.versusViewButton, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(strings.versusViewButton, fontWeight = FontWeight.SemiBold)
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onRate(LiveRating.Again) },
                    enabled = !state.isBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .testTag("versus_rate_again")
                ) {
                    Text(strings.versusRateAgain, fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = { onRate(LiveRating.Hard) },
                    enabled = !state.isBusy,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .testTag("versus_rate_hard")
                ) {
                    Text(strings.versusRateHard, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = { onRate(LiveRating.Easy) },
                    enabled = !state.isBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = appColors.accent,
                        contentColor = appColors.onAccent
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .testTag("versus_rate_easy")
                ) {
                    Text(strings.versusRateEasy, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun VersusRoleChip(
    roleLabel: String,
    playerName: String,
    isYou: Boolean,
    highlight: Boolean,
    modifier: Modifier = Modifier
) {
    val appColors = MaterialTheme.appColors
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (highlight) appColors.accent.copy(alpha = 0.12f) else appColors.progressTrack,
        border = if (highlight) BorderStroke(1.dp, appColors.accent) else null,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = roleLabel,
                style = MaterialTheme.typography.labelSmall,
                color = if (highlight) appColors.accent else appColors.textMuted
            )
            Text(
                text = if (isYou) "$playerName (You)" else playerName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = appColors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AnswerResultBanner(
    answer: LiveAnswer,
    question: LiveQuestion,
    strings: LiveTestStrings
) {
    val appColors = MaterialTheme.appColors
    val bg = if (answer.isCorrect) {
        appColors.accent.copy(alpha = 0.12f)
    } else {
        MaterialTheme.colorScheme.error.copy(alpha = 0.10f)
    }
    val fg = if (answer.isCorrect) appColors.accent else MaterialTheme.colorScheme.error
    val border = BorderStroke(
        width = 1.dp,
        color = if (answer.isCorrect) appColors.accent.copy(alpha = 0.45f)
        else MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
    )

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bg,
        border = border,
        modifier = Modifier.fillMaxWidth().testTag("live_answer_result_banner")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (answer.isCorrect) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                    contentDescription = strings.answerSubmittedTitle,
                    tint = fg,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = if (answer.isCorrect) {
                        strings.answerCorrectMessage(answer.pointsAwarded)
                    } else {
                        strings.answerIncorrectMessage
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = fg
                )
            }

            if (question.correctAnswer.isNotBlank()) {
                CorrectAnswerLargeBlock(
                    question = question,
                    accentColor = fg,
                    strings = strings
                )
            }
        }
    }
}

@Composable
private fun TimeExpiredBanner(
    question: LiveQuestion,
    strings: LiveTestStrings
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.error.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth().testTag("live_time_expired_banner")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = strings.timeUpMessage,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center
            )
            if (question.correctAnswer.isNotBlank()) {
                CorrectAnswerLargeBlock(
                    question = question,
                    accentColor = MaterialTheme.appColors.textPrimary,
                    strings = strings
                )
            }
        }
    }
}

@Composable
private fun CorrectAnswerLargeBlock(
    question: LiveQuestion,
    accentColor: androidx.compose.ui.graphics.Color,
    strings: LiveTestStrings
) {
    val appColors = MaterialTheme.appColors
    val answerText = question.correctAnswer.trim()
    val fontSize = when {
        answerText.length <= 2 -> 48.sp
        answerText.length <= 6 -> 36.sp
        answerText.length <= 16 -> 28.sp
        else -> 22.sp
    }
    val lineHeight = when {
        answerText.length <= 2 -> 54.sp
        answerText.length <= 6 -> 42.sp
        answerText.length <= 16 -> 34.sp
        else -> 28.sp
    }

    HorizontalDivider(color = appColors.progressTrack.copy(alpha = 0.6f))

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp)
    ) {
        Text(
            text = strings.answerPromptLabel,
            style = MaterialTheme.typography.labelSmall,
            color = appColors.textMuted
        )
        Text(
            text = answerText,
            fontSize = fontSize,
            lineHeight = lineHeight,
            fontWeight = FontWeight.Bold,
            color = accentColor,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag("live_correct_answer_large")
        )
        val extraParts = buildList {
            if (question.reading.isNotBlank() &&
                !question.reading.equals(answerText, ignoreCase = true) &&
                !question.reading.equals(question.prompt, ignoreCase = true)
            ) {
                add(question.reading)
            }
            if (question.romaji.isNotBlank() &&
                !question.romaji.equals(answerText, ignoreCase = true) &&
                !question.romaji.equals(question.prompt, ignoreCase = true)
            ) {
                add(question.romaji)
            }
            if (question.meaning.isNotBlank() &&
                !question.meaning.equals(answerText, ignoreCase = true) &&
                !question.meaning.equals(question.prompt, ignoreCase = true)
            ) {
                add(question.meaning)
            }
        }
        if (extraParts.isNotEmpty()) {
            Text(
                text = extraParts.joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = appColors.textMuted,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun HostFloatingControlBar(
    state: LiveRoomScreenContract.ScreenState.Active,
    strings: LiveTestStrings,
    onLeaderboard: () -> Unit,
    onNextQuestion: () -> Unit,
    onFinishSession: () -> Unit
) {
    val appColors = MaterialTheme.appColors
    val answeredCount = state.answers.count { it.questionIndex == state.room.currentIndex }
    val totalParticipants = state.participants.size

    Surface(
        color = appColors.card,
        border = appCardBorder(),
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = if (state.room.parsedSubMode == LiveSubMode.Flashcard) {
                    "${state.room.currentIndex + 1}/${state.room.questions.size}"
                } else {
                    strings.answeredProgress(answeredCount, totalParticipants)
                },
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                color = appColors.textMuted,
                modifier = Modifier.weight(1f)
            )

            TextButton(
                onClick = onFinishSession,
                enabled = !state.isBusy,
                modifier = Modifier.minimumInteractiveComponentSize().testTag("live_host_end_button")
            ) {
                Text(strings.endSessionButton, color = MaterialTheme.colorScheme.error)
            }

            Button(
                onClick = if (state.room.parsedSubMode == LiveSubMode.Flashcard) {
                    onNextQuestion
                } else {
                    onLeaderboard
                },
                enabled = !state.isBusy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = appColors.accent,
                    contentColor = appColors.onAccent
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("live_host_advance_button")
            ) {
                Text(
                    text = if (state.room.parsedSubMode == LiveSubMode.Flashcard) {
                        strings.nextButton
                    } else {
                        strings.leaderboardButton
                    },
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun StandingsContent(
    state: LiveRoomScreenContract.ScreenState.Active,
    strings: LiveTestStrings,
    isFinal: Boolean,
    onNextQuestion: () -> Unit,
    onFinishSession: () -> Unit,
    onSaveTestResult: () -> Unit,
    onSkipSaveTestResult: () -> Unit,
    onBackHome: () -> Unit
) {
    val appColors = MaterialTheme.appColors
    val sortedParticipants = state.participants.sortedByDescending { it.score }
    val maxScore = (sortedParticipants.firstOrNull()?.score ?: 0).coerceAtLeast(1)
    val hasNext = state.room.currentIndex + 1 < state.room.questions.size
    val lbRemaining = state.leaderboardRemainingSeconds ?: state.leaderboardTotalSeconds
    val lbTotal = state.leaderboardTotalSeconds.coerceAtLeast(1)
    val animatedCountdownFraction by animateFloatAsState(
        targetValue = (lbRemaining.toFloat() / lbTotal.toFloat()).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "lb_countdown_fraction"
    )

    var revealed by remember(state.room.id, isFinal, state.room.currentIndex) { mutableStateOf(false) }
    LaunchedEffect(state.room.id, isFinal, state.room.currentIndex) {
        revealed = true
    }

    val infiniteTransition = rememberInfiniteTransition(label = "leaderboard_pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .wrapContentWidth()
            .widthIn(max = 540.dp)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (isFinal) strings.finalStandingsTitle else strings.leaderboardTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = appColors.textPrimary
                )
                if (!isFinal) {
                    Text(
                        text = strings.questionCounter(
                            state.room.currentIndex + 1,
                            state.room.questions.size.coerceAtLeast(1)
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = appColors.textMuted
                    )
                }
            }
            if (!isFinal) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = appColors.accent.copy(alpha = 0.12f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .alpha(pulseAlpha)
                                .clip(CircleShape)
                                .background(appColors.accent)
                        )
                        Text(
                            text = strings.timeRemainingSeconds(lbRemaining),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFeatureSettings = "tnum"
                            ),
                            fontWeight = FontWeight.Bold,
                            color = appColors.accent
                        )
                    }
                }
            }
        }

        if (!isFinal) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = appColors.card,
                border = appCardBorder(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("live_leaderboard_countdown_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (hasNext) {
                                strings.leaderboardCountdownNext(lbRemaining)
                            } else {
                                strings.leaderboardCountdownFinish(lbRemaining)
                            },
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFeatureSettings = "tnum"
                            ),
                            color = appColors.textPrimary
                        )
                    }
                    LinearProgressIndicator(
                        progress = { animatedCountdownFraction },
                        color = appColors.accent,
                        trackColor = appColors.progressTrack,
                        strokeCap = StrokeCap.Round,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                    )
                }
            }

            state.room.questions.getOrNull(state.room.currentIndex)
                ?.takeIf { it.correctAnswer.isNotBlank() }
                ?.let { currentQuestion ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = appColors.card,
                        border = BorderStroke(1.dp, appColors.accent.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("live_leaderboard_answer_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = currentQuestion.prompt,
                                style = MaterialTheme.typography.titleMedium,
                                color = appColors.textMuted,
                                textAlign = TextAlign.Center
                            )
                            CorrectAnswerLargeBlock(
                                question = currentQuestion,
                                accentColor = appColors.accent,
                                strings = strings
                            )
                        }
                    }
                }
        }

        Column(
            modifier = Modifier.fillMaxWidth().animateContentSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            sortedParticipants.forEachIndexed { rankIdx, p ->
                key(p.id) {
                    val isMe = p.id == state.myParticipant?.id
                    val rankColor = when (rankIdx) {
                        0 -> appColors.accent
                        1 -> MaterialTheme.colorScheme.secondary
                        2 -> MaterialTheme.colorScheme.tertiary
                        else -> appColors.textMuted
                    }
                    val isPodium = rankIdx < 3

                    val animatedScore by animateIntAsState(
                        targetValue = if (revealed) p.score else 0,
                        animationSpec = tween(
                            durationMillis = 720,
                            delayMillis = (rankIdx * 65).coerceAtMost(350),
                            easing = FastOutSlowInEasing
                        ),
                        label = "lb_score_${p.id}"
                    )
                    val targetFraction = if (p.score <= 0) 0f else (p.score.toFloat() / maxScore.toFloat()).coerceIn(0.06f, 1f)
                    val animatedBarFraction by animateFloatAsState(
                        targetValue = if (revealed) targetFraction else 0f,
                        animationSpec = tween(
                            durationMillis = 780,
                            delayMillis = (rankIdx * 65).coerceAtMost(350),
                            easing = FastOutSlowInEasing
                        ),
                        label = "lb_bar_${p.id}"
                    )

                    AnimatedVisibility(
                        visible = revealed,
                        enter = fadeIn(
                            tween(durationMillis = 320, delayMillis = (rankIdx * 55).coerceAtMost(320))
                        ) + slideInVertically(
                            initialOffsetY = { it / 3 },
                            animationSpec = tween(durationMillis = 360, delayMillis = (rankIdx * 55).coerceAtMost(320))
                        )
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = when {
                                isMe -> appColors.accent.copy(alpha = 0.09f)
                                rankIdx == 0 -> appColors.accent.copy(alpha = 0.05f)
                                else -> appColors.card
                            },
                            border = when {
                                isMe -> BorderStroke(1.5.dp, appColors.accent.copy(alpha = 0.6f))
                                rankIdx == 0 -> BorderStroke(1.2.dp, rankColor.copy(alpha = 0.45f))
                                isPodium -> BorderStroke(1.dp, rankColor.copy(alpha = 0.25f))
                                else -> appCardBorder()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (isPodium) {
                                            rankColor.copy(alpha = 0.16f)
                                        } else {
                                            appColors.progressTrack
                                        }
                                    ) {
                                        Text(
                                            text = "#${rankIdx + 1}",
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontFeatureSettings = "tnum"
                                            ),
                                            fontWeight = FontWeight.Bold,
                                            color = rankColor,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (isMe) "${p.nickname} (You)" else p.nickname,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = if (isMe || rankIdx == 0) FontWeight.Bold else FontWeight.SemiBold,
                                            color = appColors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (p.streak > 1) {
                                            Text(
                                                text = strings.streakLabel(p.streak),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = rankColor
                                            )
                                        }
                                    }
                                    PlatformBadge(p.platform)
                                    Text(
                                        text = strings.pointsLabel(animatedScore),
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontFeatureSettings = "tnum"
                                        ),
                                        fontWeight = FontWeight.Bold,
                                        color = if (isPodium) rankColor else appColors.accent
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(CircleShape)
                                        .background(appColors.progressTrack)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(animatedBarFraction)
                                            .height(6.dp)
                                            .clip(CircleShape)
                                            .background(if (isPodium) rankColor else appColors.accent)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (isFinal) {
            SaveTestResultCard(
                state = state,
                sortedParticipants = sortedParticipants,
                strings = strings,
                onSave = onSaveTestResult,
                onSkip = onSkipSaveTestResult
            )

            Button(
                onClick = onBackHome,
                colors = ButtonDefaults.buttonColors(
                    containerColor = appColors.accent,
                    contentColor = appColors.onAccent
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("live_results_back_home_button")
            ) {
                Text(strings.backToHomeButton, fontWeight = FontWeight.SemiBold)
            }
        } else if (state.isHost) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onFinishSession,
                    enabled = !state.isBusy,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("live_leaderboard_finish_button")
                ) {
                    Text(strings.finishButton)
                }
                Button(
                    onClick = onNextQuestion,
                    enabled = !state.isBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = appColors.accent,
                        contentColor = appColors.onAccent
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("live_leaderboard_next_button")
                ) {
                    Text(
                        text = if (hasNext) strings.nextButton else strings.finishButton,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun SaveTestResultCard(
    state: LiveRoomScreenContract.ScreenState.Active,
    sortedParticipants: List<LiveParticipant>,
    strings: LiveTestStrings,
    onSave: () -> Unit,
    onSkip: () -> Unit
) {
    val appColors = MaterialTheme.appColors
    val saveState = state.testSaveState
    val me = state.myParticipant
    val myRank = if (me != null) {
        val idx = sortedParticipants.indexOfFirst { it.id == me.id }
        if (idx >= 0) idx + 1 else 0
    } else {
        0
    }
    val formattedDate = state.sessionFinishedAtMillis?.let { ts ->
        Instant.fromEpochMilliseconds(ts)
            .toLocalDateTime(TimeZone.currentSystemDefault())
            .format(CommonDateTimeFormat)
    } ?: "-"
    val scoreRankText = if (me != null && myRank > 0) {
        strings.saveResultScoreRankValue(me.score, myRank, sortedParticipants.size)
    } else {
        strings.saveResultHostSpectatorValue(sortedParticipants.size)
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = appColors.card,
        border = appCardBorder(),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("live_results_save_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = strings.saveResultPromptTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = appColors.textPrimary
                )
                Text(
                    text = strings.saveResultPromptSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = appColors.textMuted
                )
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = appColors.progressTrack.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SaveMetadataRow(
                        label = strings.saveResultDateLabel,
                        value = formattedDate
                    )
                    SaveMetadataRow(
                        label = strings.saveResultRoomCodeLabel,
                        value = state.room.code,
                        monospace = true
                    )
                    SaveMetadataRow(
                        label = strings.saveResultScoreRankLabel,
                        value = scoreRankText
                    )
                    SaveMetadataRow(
                        label = strings.saveResultAppVersionLabel,
                        value = state.appVersion.ifBlank { "-" }
                    )
                }
            }

            when (saveState) {
                is LiveRoomScreenContract.TestSaveState.Saved -> {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = appColors.accent.copy(alpha = 0.12f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CheckCircle,
                                contentDescription = strings.saveResultPromptTitle,
                                tint = appColors.accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = saveState.syncNote?.let {
                                    "${strings.savedToAccountLocalMessage} ($it)"
                                } ?: if (saveState.syncedToCloud) {
                                    strings.savedToAccountSyncedMessage
                                } else {
                                    strings.savedToAccountLocalMessage
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = appColors.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                LiveRoomScreenContract.TestSaveState.Skipped -> {
                    Text(
                        text = strings.skippedSaveMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = appColors.textMuted
                    )
                }

                LiveRoomScreenContract.TestSaveState.Idle,
                LiveRoomScreenContract.TestSaveState.Saving,
                is LiveRoomScreenContract.TestSaveState.Error -> {
                    if (saveState is LiveRoomScreenContract.TestSaveState.Error) {
                        Text(
                            text = saveState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    val isSaving = saveState is LiveRoomScreenContract.TestSaveState.Saving
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onSkip,
                            enabled = !isSaving,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("live_results_skip_save_button")
                        ) {
                            Text(
                                text = strings.skipSaveResultButton,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Button(
                            onClick = onSave,
                            enabled = !isSaving,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = appColors.accent,
                                contentColor = appColors.onAccent
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("live_results_save_button")
                        ) {
                            if (isSaving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = appColors.onAccent,
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = strings.savingResultLabel,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.CloudUpload,
                                    contentDescription = strings.saveResultButton,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = strings.saveResultButton,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SaveMetadataRow(
    label: String,
    value: String,
    monospace: Boolean = false
) {
    val appColors = MaterialTheme.appColors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = appColors.textMuted
        )
        Text(
            text = value,
            style = if (monospace) {
                MaterialTheme.typography.labelLarge.copy(
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.sp
                )
            } else {
                MaterialTheme.typography.labelLarge.copy(
                    fontFeatureSettings = "tnum"
                )
            },
            fontWeight = FontWeight.SemiBold,
            color = appColors.textPrimary
        )
    }
}
