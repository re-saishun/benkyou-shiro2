package ua.syt0r.kanji.presentation.screen.main.screen.live_room

import androidx.compose.ui.graphics.Path
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import ua.syt0r.kanji.core.multiplayer.LiveMultiplayerRepository
import ua.syt0r.kanji.core.multiplayer.LiveQuestion
import ua.syt0r.kanji.core.multiplayer.LiveRating
import ua.syt0r.kanji.core.multiplayer.LiveRoomBundle
import ua.syt0r.kanji.core.multiplayer.LiveRoomStatus
import ua.syt0r.kanji.core.multiplayer.LiveSubMode
import ua.syt0r.kanji.core.stroke_evaluator.DefaultKanjiStrokeEvaluator
import ua.syt0r.kanji.core.stroke_evaluator.KanjiStrokeEvaluator
import ua.syt0r.kanji.presentation.common.ui.kanji.parseKanjiStrokes
import kotlin.math.max

class LiveRoomViewModel(
    private val viewModelScope: CoroutineScope,
    private val repository: LiveMultiplayerRepository
) : LiveRoomScreenContract.ViewModel {

    private val strokeEvaluator: KanjiStrokeEvaluator = DefaultKanjiStrokeEvaluator()

    private val _state = MutableStateFlow<LiveRoomScreenContract.ScreenState>(
        LiveRoomScreenContract.ScreenState.Loading
    )
    override val state: StateFlow<LiveRoomScreenContract.ScreenState> = _state

    private var initializedRoomId: String? = null
    private var isHostFlag: Boolean = false
    private var observerJob: Job? = null
    private var timerJob: Job? = null

    private var latestBundle: LiveRoomBundle? = null
    private var hostParticipatesDraft: Boolean = false
    private var hostNicknameDraft: String = "Host"
    private var hostNicknameDirty: Boolean = false
    private var hostNicknameUpdateJob: Job? = null
    private var isTogglingHostParticipation: Boolean = false
    private var actionError: String? = null
    private var isBusy: Boolean = false

    private var trackedQuestionIndex: Int = -1
    private var writingActiveCharIndex: Int = 0
    private var writingDrawnStrokes: List<Path> = emptyList()
    private var writingCompletedCharsMistakes: MutableList<Int> = mutableListOf()
    private var writingIsEvaluating: Boolean = false

    override fun initialize(roomId: String, isHost: Boolean) {
        if (initializedRoomId == roomId) return
        initializedRoomId = roomId
        isHostFlag = isHost

        viewModelScope.launch {
            val savedName = repository.getSavedDisplayName()
            if (savedName.isNotBlank() && !hostNicknameDirty) {
                hostNicknameDraft = savedName
                publishActiveState()
            }
        }

        observerJob?.cancel()
        observerJob = viewModelScope.launch {
            try {
                repository.observeRoomBundle(roomId).collect { bundle ->
                    latestBundle = bundle
                    if (isHostFlag) {
                        if (!isTogglingHostParticipation) {
                            hostParticipatesDraft = bundle.room.hostPlays
                        }
                        val remoteNick = bundle.myParticipant?.nickname
                        if (!remoteNick.isNullOrBlank()) {
                            if (!hostNicknameDirty) {
                                hostNicknameDraft = remoteNick
                            } else if (remoteNick == hostNicknameDraft.trim()) {
                                hostNicknameDirty = false
                            }
                        }
                    }
                    resetQuestionInputsIfAdvanced(bundle)
                    publishActiveState()
                }
            } catch (t: Throwable) {
                if (latestBundle == null) {
                    _state.value = LiveRoomScreenContract.ScreenState.Error(
                        t.message ?: "Unable to connect to live room"
                    )
                }
            }
        }

        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (isActive) {
                delay(250L)
                if (latestBundle != null) {
                    publishActiveState()
                }
            }
        }
    }

    private fun resetQuestionInputsIfAdvanced(bundle: LiveRoomBundle) {
        val room = bundle.room
        if (room.parsedStatus == LiveRoomStatus.Playing && trackedQuestionIndex != room.currentIndex) {
            trackedQuestionIndex = room.currentIndex
            writingActiveCharIndex = 0
            writingDrawnStrokes = emptyList()
            writingCompletedCharsMistakes.clear()
            writingIsEvaluating = false
        } else if (room.parsedStatus != LiveRoomStatus.Playing) {
            trackedQuestionIndex = -1
            writingActiveCharIndex = 0
            writingDrawnStrokes = emptyList()
            writingCompletedCharsMistakes.clear()
            writingIsEvaluating = false
        }
    }

    private fun publishActiveState() {
        val bundle = latestBundle ?: return
        val room = bundle.room
        val currentQ = room.questions.getOrNull(room.currentIndex)

        val (remainingSec, timeUp) = computeTimer(
            timerSeconds = room.timerSeconds,
            startedAtIso = room.questionStartedAt,
            status = room.parsedStatus
        )

        val writingState = if (
            room.parsedStatus == LiveRoomStatus.Playing &&
            room.parsedSubMode == LiveSubMode.Writing &&
            currentQ != null &&
            currentQ.writingChars.isNotEmpty()
        ) {
            val safeIdx = writingActiveCharIndex.coerceIn(0, currentQ.writingChars.lastIndex)
            val activeChar = currentQ.writingChars[safeIdx]
            val priorDrawn = currentQ.writingChars.take(safeIdx).sumOf { it.strokeCount }
            LiveRoomScreenContract.ActiveWritingState(
                activeCharIndex = safeIdx,
                totalChars = currentQ.writingChars.size,
                drawnStrokes = writingDrawnStrokes,
                expectedStrokesForActiveChar = activeChar.strokeCount,
                totalDrawnStrokes = priorDrawn + writingDrawnStrokes.size,
                totalExpectedStrokes = currentQ.expectedStrokeCount,
                isEvaluating = writingIsEvaluating
            )
        } else null

        _state.value = LiveRoomScreenContract.ScreenState.Active(
            room = room,
            participants = bundle.participants,
            answers = bundle.answers,
            myParticipant = bundle.myParticipant,
            isHost = isHostFlag,
            shareUrl = repository.buildShareLink(room.code),
            remainingSeconds = remainingSec,
            isTimeUp = timeUp,
            hostParticipatesDraft = hostParticipatesDraft,
            hostNicknameDraft = hostNicknameDraft,
            actionError = actionError,
            isBusy = isBusy,
            writingState = writingState
        )
    }

    private fun effectiveNow(): Instant {
        val offsetMs = latestBundle?.serverClockOffsetMs ?: 0L
        return Instant.fromEpochMilliseconds(Clock.System.now().toEpochMilliseconds() - offsetMs)
    }

    private fun computeTimer(
        timerSeconds: Int,
        startedAtIso: String?,
        status: LiveRoomStatus
    ): Pair<Int?, Boolean> {
        if (status != LiveRoomStatus.Playing || timerSeconds <= 0 || startedAtIso.isNullOrBlank()) {
            return null to false
        }
        val started = runCatching { Instant.parse(startedAtIso) }.getOrNull() ?: return timerSeconds to false
        val elapsedSec = (effectiveNow() - started).inWholeSeconds.toInt().coerceAtLeast(0)
        val remaining = (timerSeconds - elapsedSec).coerceAtLeast(0)
        return remaining to (remaining <= 0)
    }

    private fun currentResponseMs(): Int {
        val room = latestBundle?.room ?: return 0
        val started = room.questionStartedAt?.let { runCatching { Instant.parse(it) }.getOrNull() }
            ?: return 0
        return (effectiveNow() - started).inWholeMilliseconds.toInt().coerceAtLeast(0)
    }

    override fun updateHostNicknameDraft(nickname: String) {
        val clean = nickname.take(24)
        hostNicknameDirty = true
        hostNicknameDraft = clean
        publishActiveState()

        hostNicknameUpdateJob?.cancel()
        hostNicknameUpdateJob = viewModelScope.launch {
            delay(550L)
            val trimmed = clean.trim()
            if (trimmed.isNotEmpty()) {
                repository.saveDisplayName(trimmed)
                if (hostParticipatesDraft) {
                    val roomId = latestBundle?.room?.id ?: return@launch
                    repository.setHostParticipation(roomId, true, trimmed)
                }
            }
        }
    }

    override fun toggleHostParticipation(participates: Boolean) {
        val roomId = latestBundle?.room?.id ?: return
        isTogglingHostParticipation = true
        hostParticipatesDraft = participates
        actionError = null
        isBusy = true
        publishActiveState()
        viewModelScope.launch {
            repository.setHostParticipation(roomId, participates, hostNicknameDraft)
                .onSuccess { refreshOnce(roomId) }
                .onFailure {
                    hostParticipatesDraft = !participates
                    actionError = it.message
                }
            isTogglingHostParticipation = false
            isBusy = false
            publishActiveState()
        }
    }

    override fun startGame() {
        val bundle = latestBundle ?: return
        if (bundle.participants.isEmpty()) {
            actionError = "Waiting for at least one participant before starting."
            publishActiveState()
            return
        }
        if (bundle.room.parsedSubMode == LiveSubMode.Flashcard && bundle.participants.size < 2) {
            actionError = "Flashcard Versus requires at least 2 participants."
            publishActiveState()
            return
        }
        isBusy = true
        actionError = null
        publishActiveState()
        viewModelScope.launch {
            repository.advanceRoom(bundle.room.id, LiveRoomStatus.Playing, 0)
                .onSuccess { refreshOnce(bundle.room.id) }
                .onFailure { actionError = it.message }
            isBusy = false
            publishActiveState()
        }
    }

    override fun submitChoiceAnswer(optionIndex: Int, optionText: String) {
        val bundle = latestBundle ?: return
        val room = bundle.room
        val me = bundle.myParticipant ?: return
        val currentQ = room.questions.getOrNull(room.currentIndex) ?: return

        val alreadyAnswered = bundle.answers.any {
            it.participantId == me.id && it.questionIndex == room.currentIndex
        }
        if (alreadyAnswered || isBusy) return
        val (_, isTimeUp) = computeTimer(room.timerSeconds, room.questionStartedAt, room.parsedStatus)
        if (isTimeUp) return

        val isCorrect = if (currentQ.correctIndex != null) {
            optionIndex == currentQ.correctIndex
        } else {
            optionText == currentQ.correctAnswer
        }
        val responseMs = currentResponseMs()

        isBusy = true
        actionError = null
        publishActiveState()
        viewModelScope.launch {
            repository.submitAnswer(
                roomId = room.id,
                participantId = me.id,
                questionIndex = room.currentIndex,
                answerText = optionText,
                isCorrect = isCorrect,
                responseMs = responseMs
            ).onSuccess {
                refreshOnce(room.id)
            }.onFailure {
                actionError = it.message
            }
            isBusy = false
            publishActiveState()
        }
    }

    override fun addWritingStroke(path: Path) {
        val bundle = latestBundle ?: return
        val room = bundle.room
        val me = bundle.myParticipant ?: return
        val currentQ = room.questions.getOrNull(room.currentIndex) ?: return
        if (room.parsedStatus != LiveRoomStatus.Playing || room.parsedSubMode != LiveSubMode.Writing) return

        val alreadyAnswered = bundle.answers.any {
            it.participantId == me.id && it.questionIndex == room.currentIndex
        }
        if (alreadyAnswered || writingIsEvaluating) return
        val (_, isTimeUp) = computeTimer(room.timerSeconds, room.questionStartedAt, room.parsedStatus)
        if (isTimeUp) return

        val charSpec = currentQ.writingChars.getOrNull(writingActiveCharIndex) ?: return
        val updatedStrokes = writingDrawnStrokes + path
        writingDrawnStrokes = updatedStrokes

        if (updatedStrokes.size < charSpec.strokeCount) {
            publishActiveState()
            return
        }

        // Reached the final stroke for the active character: lock & evaluate immediately!
        writingIsEvaluating = true
        publishActiveState()

        viewModelScope.launch {
            val charMistakes = withContext(Dispatchers.IO) {
                val targetPaths = parseKanjiStrokes(charSpec.strokes)
                val count = max(targetPaths.size, updatedStrokes.size)
                var mistakes = 0
                for (i in 0 until count) {
                    val expected = targetPaths.getOrNull(i)
                    val user = updatedStrokes.getOrNull(i)
                    if (expected == null || user == null || !strokeEvaluator.areStrokesSimilar(expected, user)) {
                        mistakes++
                    }
                }
                mistakes
            }

            writingCompletedCharsMistakes.add(charMistakes)

            if (writingActiveCharIndex < currentQ.writingChars.lastIndex) {
                writingActiveCharIndex += 1
                writingDrawnStrokes = emptyList()
                writingIsEvaluating = false
                publishActiveState()
            } else {
                // Final stroke of the entire question -> auto-submit answer once!
                val isCorrect = evaluateQuestionCorrectness(currentQ, writingCompletedCharsMistakes)
                val responseMs = currentResponseMs()
                repository.submitAnswer(
                    roomId = room.id,
                    participantId = me.id,
                    questionIndex = room.currentIndex,
                    answerText = currentQ.correctAnswer,
                    isCorrect = isCorrect,
                    responseMs = responseMs
                ).onSuccess {
                    refreshOnce(room.id)
                }.onFailure {
                    actionError = it.message
                }
                writingIsEvaluating = false
                publishActiveState()
            }
        }
    }

    private fun evaluateQuestionCorrectness(
        question: LiveQuestion,
        mistakesPerChar: List<Int>
    ): Boolean {
        if (question.writingChars.isEmpty() || mistakesPerChar.isEmpty()) return false
        return question.writingChars.zip(mistakesPerChar).all { (charSpec, mistakes) ->
            when (charSpec.strokeCount) {
                1 -> mistakes == 0
                2, 3 -> mistakes < 2
                else -> mistakes <= 2
            }
        }
    }

    override fun undoWritingStroke() {
        val bundle = latestBundle ?: return
        val currentQ = bundle.room.questions.getOrNull(bundle.room.currentIndex) ?: return
        val activeChar = currentQ.writingChars.getOrNull(writingActiveCharIndex) ?: return
        if (writingIsEvaluating || writingDrawnStrokes.isEmpty()) return
        if (writingDrawnStrokes.size < activeChar.strokeCount) {
            writingDrawnStrokes = writingDrawnStrokes.dropLast(1)
            publishActiveState()
        }
    }

    override fun revealVersusCard() {
        val bundle = latestBundle ?: return
        val me = bundle.myParticipant ?: return
        isBusy = true
        actionError = null
        publishActiveState()
        viewModelScope.launch {
            repository.versusRevealCard(bundle.room.id, me.id)
                .onSuccess { refreshOnce(bundle.room.id) }
                .onFailure { actionError = it.message }
            isBusy = false
            publishActiveState()
        }
    }

    override fun rateVersusTurn(rating: LiveRating) {
        val bundle = latestBundle ?: return
        val me = bundle.myParticipant ?: return
        isBusy = true
        actionError = null
        publishActiveState()
        viewModelScope.launch {
            repository.versusGradeTurn(bundle.room.id, me.id, rating)
                .onSuccess { refreshOnce(bundle.room.id) }
                .onFailure { actionError = it.message }
            isBusy = false
            publishActiveState()
        }
    }

    override fun advanceToLeaderboard() {
        val room = latestBundle?.room ?: return
        isBusy = true
        publishActiveState()
        viewModelScope.launch {
            repository.advanceRoom(room.id, LiveRoomStatus.Leaderboard, room.currentIndex)
                .onSuccess { refreshOnce(room.id) }
                .onFailure { actionError = it.message }
            isBusy = false
            publishActiveState()
        }
    }

    override fun advanceToNextQuestion() {
        val room = latestBundle?.room ?: return
        val nextIndex = room.currentIndex + 1
        val nextStatus = if (nextIndex >= room.questions.size) {
            LiveRoomStatus.Finished
        } else {
            LiveRoomStatus.Playing
        }
        isBusy = true
        publishActiveState()
        viewModelScope.launch {
            repository.advanceRoom(room.id, nextStatus, nextIndex)
                .onSuccess { refreshOnce(room.id) }
                .onFailure { actionError = it.message }
            isBusy = false
            publishActiveState()
        }
    }

    override fun finishSession() {
        val room = latestBundle?.room ?: return
        isBusy = true
        publishActiveState()
        viewModelScope.launch {
            repository.advanceRoom(room.id, LiveRoomStatus.Finished, room.currentIndex)
                .onSuccess { refreshOnce(room.id) }
                .onFailure { actionError = it.message }
            isBusy = false
            publishActiveState()
        }
    }

    override fun finishSessionAndLeave(onDone: () -> Unit) {
        val room = latestBundle?.room
        if (room == null) {
            onDone()
            return
        }
        isBusy = true
        publishActiveState()
        viewModelScope.launch {
            repository.advanceRoom(room.id, LiveRoomStatus.Finished, room.currentIndex)
            isBusy = false
            onDone()
        }
    }

    override fun dismissActionError() {
        actionError = null
        publishActiveState()
    }

    private suspend fun refreshOnce(roomId: String) {
        repository.fetchRoomBundle(roomId).onSuccess { bundle ->
            latestBundle = bundle
            resetQuestionInputsIfAdvanced(bundle)
        }
    }

}
