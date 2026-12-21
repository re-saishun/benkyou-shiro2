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
import ua.syt0r.kanji.CoreBuildConfig
import ua.syt0r.kanji.core.multiplayer.LiveAnswer
import ua.syt0r.kanji.core.multiplayer.LiveMultiplayerRepository
import ua.syt0r.kanji.core.multiplayer.LiveQuestion
import ua.syt0r.kanji.core.multiplayer.LiveRating
import ua.syt0r.kanji.core.multiplayer.LiveRoomBundle
import ua.syt0r.kanji.core.multiplayer.LiveRoomStatus
import ua.syt0r.kanji.core.multiplayer.LiveSubMode
import ua.syt0r.kanji.core.stroke_evaluator.DefaultKanjiStrokeEvaluator
import ua.syt0r.kanji.core.stroke_evaluator.KanjiStrokeEvaluator
import ua.syt0r.kanji.core.supabase.SupabaseAuthState
import ua.syt0r.kanji.core.supabase.SupabaseService
import ua.syt0r.kanji.core.user_data.database.LiveTestHistoryRecord
import ua.syt0r.kanji.core.user_data.database.LiveTestHistoryRepository
import ua.syt0r.kanji.presentation.common.ui.kanji.parseKanjiStrokes
import kotlin.math.max

class LiveRoomViewModel(
    private val viewModelScope: CoroutineScope,
    private val repository: LiveMultiplayerRepository,
    private val testHistoryRepository: LiveTestHistoryRepository,
    private val supabaseService: SupabaseService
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

    private var autoAdvancePlayingJob: Job? = null
    private var autoAdvancedPlayingKey: String? = null
    private var leaderboardEnteredKey: String? = null
    private var leaderboardEnteredAt: Instant? = null
    private var autoAdvancedLeaderboardKey: String? = null

    private data class PendingRoomTransition(
        val targetStatus: LiveRoomStatus,
        val targetIndex: Int,
        val expiresAtLocalMs: Long
    )

    private var pendingTransition: PendingRoomTransition? = null
    private var stabilizedClockOffsetMs: Long? = null
    private var lastFetchSequence: Long = 0L
    private var latestAppliedFetchSequence: Long = 0L

    private var testSaveState: LiveRoomScreenContract.TestSaveState = LiveRoomScreenContract.TestSaveState.Idle
    private var sessionFinishedAtMillis: Long? = null
    private var checkedExistingSaveForRoom: Boolean = false
    private var lastTimerKey: Triple<Int?, Boolean, Int?>? = null

    override fun initialize(roomId: String, isHost: Boolean) {
        if (initializedRoomId == roomId) return
        initializedRoomId = roomId
        isHostFlag = isHost
        pendingTransition = null
        stabilizedClockOffsetMs = null
        lastFetchSequence = 0L
        latestAppliedFetchSequence = 0L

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
                    applyIncomingBundle(bundle, fetchSequence = ++lastFetchSequence)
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
                latestBundle?.let { bundle ->
                    checkAutoAdvanceOnAllAnswered(bundle)
                    val (remainingSec, timeUp) = computeTimer(
                        timerSeconds = bundle.room.timerSeconds,
                        startedAtIso = bundle.room.questionStartedAt,
                        status = bundle.room.parsedStatus
                    )
                    val leaderboardRemaining = computeLeaderboardTimer(bundle)
                    val nextKey = Triple(remainingSec, timeUp, leaderboardRemaining)
                    if (nextKey != lastTimerKey) {
                        publishActiveState()
                    }
                }
            }
        }
    }

    private fun statusOrder(status: LiveRoomStatus): Int = when (status) {
        LiveRoomStatus.Waiting -> 0
        LiveRoomStatus.Playing -> 1
        LiveRoomStatus.Leaderboard -> 2
        LiveRoomStatus.Finished -> 3
    }

    private fun applyIncomingBundle(bundle: LiveRoomBundle, fetchSequence: Long) {
        if (fetchSequence < latestAppliedFetchSequence) return
        val current = latestBundle
        val nowLocalMs = Clock.System.now().toEpochMilliseconds()

        val incomingStatus = bundle.room.parsedStatus
        val incomingIndex = bundle.room.currentIndex

        // Update stabilized clock offset smoothly to prevent 1-second HTTP Date swings
        val rawOffset = bundle.serverClockOffsetMs
        val existingOffset = stabilizedClockOffsetMs
        stabilizedClockOffsetMs = when {
            existingOffset == null -> rawOffset
            kotlin.math.abs(rawOffset - existingOffset) > 8_000L -> rawOffset
            else -> ((existingOffset * 4L) + rawOffset) / 5L
        }

        val pending = pendingTransition
        if (pending != null) {
            val reached = incomingIndex > pending.targetIndex ||
                (incomingIndex == pending.targetIndex && statusOrder(incomingStatus) >= statusOrder(pending.targetStatus)) ||
                incomingStatus == LiveRoomStatus.Finished
            if (reached) {
                pendingTransition = null
            } else if (nowLocalMs < pending.expiresAtLocalMs) {
                // Ignore stale snapshot predating our committed host transition
                return
            } else {
                pendingTransition = null
            }
        }

        if (current != null && current.room.id == bundle.room.id) {
            val currentStatus = current.room.parsedStatus
            val currentIndex = current.room.currentIndex
            // Never allow backwards jumps in room phase or question index
            val finishedRegressed = currentStatus == LiveRoomStatus.Finished && incomingStatus != LiveRoomStatus.Finished
            val indexRegressed = currentStatus != LiveRoomStatus.Waiting && incomingStatus != LiveRoomStatus.Waiting &&
                incomingIndex < currentIndex
            val phaseRegressedAtSameIndex = incomingIndex == currentIndex &&
                currentStatus == LiveRoomStatus.Leaderboard && incomingStatus == LiveRoomStatus.Playing
            if (finishedRegressed || indexRegressed || phaseRegressedAtSameIndex) {
                return
            }
        }

        latestAppliedFetchSequence = fetchSequence

        // Preserve any optimistic answer for local participant not yet reflected by server
        val mergedAnswers = if (current != null && current.room.id == bundle.room.id) {
            val myId = bundle.myParticipant?.id ?: current.myParticipant?.id
            val localOptimistic = if (myId != null) {
                current.answers.filter { opt ->
                    opt.participantId == myId &&
                        opt.id.startsWith("optimistic-") &&
                        opt.questionIndex == bundle.room.currentIndex &&
                        bundle.answers.none { srv ->
                            srv.participantId == opt.participantId && srv.questionIndex == opt.questionIndex
                        }
                }
            } else {
                emptyList()
            }
            if (localOptimistic.isEmpty()) bundle.answers else bundle.answers + localOptimistic
        } else {
            bundle.answers
        }

        val acceptedBundle = bundle.copy(
            answers = mergedAnswers,
            serverClockOffsetMs = stabilizedClockOffsetMs ?: rawOffset
        )
        latestBundle = acceptedBundle

        if (isHostFlag) {
            if (!isTogglingHostParticipation) {
                hostParticipatesDraft = acceptedBundle.room.hostPlays
            }
            val remoteNick = acceptedBundle.myParticipant?.nickname
            if (!remoteNick.isNullOrBlank()) {
                if (!hostNicknameDirty) {
                    hostNicknameDraft = remoteNick
                } else if (remoteNick == hostNicknameDraft.trim()) {
                    hostNicknameDirty = false
                }
            }
        }
        resetQuestionInputsIfAdvanced(acceptedBundle)
        checkAutoAdvanceOnAllAnswered(acceptedBundle)
        publishActiveState()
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
            autoAdvancePlayingJob?.cancel()
            autoAdvancePlayingJob = null
        }

        if (room.parsedStatus == LiveRoomStatus.Leaderboard) {
            val lbKey = "${room.id}:${room.currentIndex}:lb"
            if (leaderboardEnteredKey != lbKey) {
                leaderboardEnteredKey = lbKey
                leaderboardEnteredAt = effectiveNow()
            }
        } else {
            leaderboardEnteredKey = null
            leaderboardEnteredAt = null
        }

        if (room.parsedStatus == LiveRoomStatus.Finished) {
            if (sessionFinishedAtMillis == null) {
                sessionFinishedAtMillis = Clock.System.now().toEpochMilliseconds()
            }
            if (!checkedExistingSaveForRoom) {
                checkedExistingSaveForRoom = true
                viewModelScope.launch {
                    val existing = runCatching { testHistoryRepository.getByRoomId(room.id) }.getOrNull()
                    if (existing != null && testSaveState == LiveRoomScreenContract.TestSaveState.Idle) {
                        sessionFinishedAtMillis = existing.recordedAt.toEpochMilliseconds()
                        testSaveState = LiveRoomScreenContract.TestSaveState.Saved(syncedToCloud = false)
                        publishActiveState()
                    }
                }
            }
        }
    }

    private fun checkAutoAdvanceOnAllAnswered(bundle: LiveRoomBundle) {
        if (!isHostFlag || isBusy || pendingTransition != null) return
        val room = bundle.room
        if (room.parsedStatus != LiveRoomStatus.Playing) return
        if (room.parsedSubMode == LiveSubMode.Flashcard) return
        if (bundle.participants.isEmpty()) return

        val answeredIds = bundle.answers
            .asSequence()
            .filter { it.questionIndex == room.currentIndex }
            .map { it.participantId }
            .toSet()

        if (!bundle.participants.all { it.id in answeredIds }) return

        val key = "${room.id}:${room.currentIndex}"
        if (autoAdvancedPlayingKey == key || autoAdvancePlayingJob?.isActive == true) return

        autoAdvancePlayingJob = viewModelScope.launch {
            delay(ALL_ANSWERED_DELAY_MS)
            val current = latestBundle ?: return@launch
            val currentAnsweredIds = current.answers
                .asSequence()
                .filter { it.questionIndex == room.currentIndex }
                .map { it.participantId }
                .toSet()
            if (current.room.id == room.id &&
                current.room.currentIndex == room.currentIndex &&
                current.room.parsedStatus == LiveRoomStatus.Playing &&
                current.participants.isNotEmpty() &&
                current.participants.all { it.id in currentAnsweredIds } &&
                !isBusy &&
                pendingTransition == null &&
                autoAdvancedPlayingKey != key
            ) {
                autoAdvancedPlayingKey = key
                advanceToLeaderboard()
            }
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

        val leaderboardRemaining = computeLeaderboardTimer(bundle)
        lastTimerKey = Triple(remainingSec, timeUp, leaderboardRemaining)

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
            leaderboardRemainingSeconds = leaderboardRemaining,
            leaderboardTotalSeconds = LEADERBOARD_AUTO_ADVANCE_SECONDS,
            hostParticipatesDraft = hostParticipatesDraft,
            hostNicknameDraft = hostNicknameDraft,
            actionError = actionError,
            isBusy = isBusy,
            writingState = writingState,
            testSaveState = testSaveState,
            sessionFinishedAtMillis = sessionFinishedAtMillis,
            appVersion = CoreBuildConfig.versionName
        )

        if (isHostFlag &&
            room.parsedStatus == LiveRoomStatus.Leaderboard &&
            leaderboardRemaining == 0 &&
            !isBusy
        ) {
            val lbKey = "${room.id}:${room.currentIndex}:lb"
            if (autoAdvancedLeaderboardKey != lbKey) {
                autoAdvancedLeaderboardKey = lbKey
                advanceToNextQuestion()
            }
        }
    }

    private fun computeLeaderboardTimer(bundle: LiveRoomBundle): Int? {
        val room = bundle.room
        if (room.parsedStatus != LiveRoomStatus.Leaderboard) return null

        val lbKey = "${room.id}:${room.currentIndex}:lb"
        if (leaderboardEnteredKey != lbKey) {
            leaderboardEnteredKey = lbKey
            leaderboardEnteredAt = effectiveNow()
        }

        val now = effectiveNow()
        val parsedUpdated = room.updatedAt?.let { runCatching { Instant.parse(it) }.getOrNull() }
        val anchor = parsedUpdated?.takeIf {
            val diffSec = (now - it).inWholeSeconds
            diffSec in -2..60
        } ?: leaderboardEnteredAt ?: now

        val elapsedSec = (now - anchor).inWholeSeconds.toInt().coerceAtLeast(0)
        return (LEADERBOARD_AUTO_ADVANCE_SECONDS - elapsedSec)
            .coerceIn(0, LEADERBOARD_AUTO_ADVANCE_SECONDS)
    }

    private fun effectiveNow(): Instant {
        val offsetMs = stabilizedClockOffsetMs ?: latestBundle?.serverClockOffsetMs ?: 0L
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
        pendingTransition = PendingRoomTransition(
            targetStatus = LiveRoomStatus.Playing,
            targetIndex = 0,
            expiresAtLocalMs = Clock.System.now().toEpochMilliseconds() + TRANSITION_LOCK_MS
        )
        publishActiveState()
        viewModelScope.launch {
            repository.advanceRoom(bundle.room.id, LiveRoomStatus.Playing, 0)
                .onSuccess { updatedRoom ->
                    latestBundle?.let { cur ->
                        latestBundle = cur.copy(room = updatedRoom.copy(questions = cur.room.questions))
                        resetQuestionInputsIfAdvanced(latestBundle!!)
                    }
                    refreshOnce(bundle.room.id)
                }
                .onFailure {
                    pendingTransition = null
                    actionError = it.message
                }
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

        val previousBundle = latestBundle
        val optimisticAnswer = LiveAnswer(
            id = "optimistic-${me.id}-${room.currentIndex}",
            roomId = room.id,
            participantId = me.id,
            questionIndex = room.currentIndex,
            isCorrect = isCorrect,
            responseMs = responseMs
        )
        latestBundle = bundle.copy(answers = bundle.answers + optimisticAnswer)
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
            ).onSuccess { saved ->
                latestBundle?.let { cur ->
                    val replaced = cur.answers
                        .filterNot { it.id == optimisticAnswer.id || (it.participantId == saved.participantId && it.questionIndex == saved.questionIndex) } + saved
                    latestBundle = cur.copy(answers = replaced)
                    checkAutoAdvanceOnAllAnswered(latestBundle!!)
                    publishActiveState()
                }
                launch { refreshOnce(room.id); publishActiveState() }
            }.onFailure {
                latestBundle = previousBundle
                actionError = it.message
                publishActiveState()
            }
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
                // Final stroke of the entire question -> auto-submit answer once with optimistic UI update!
                val isCorrect = evaluateQuestionCorrectness(currentQ, writingCompletedCharsMistakes)
                val responseMs = currentResponseMs()
                val previousBundle = latestBundle
                val curBundle = latestBundle ?: bundle
                val optimisticAnswer = LiveAnswer(
                    id = "optimistic-${me.id}-${room.currentIndex}",
                    roomId = room.id,
                    participantId = me.id,
                    questionIndex = room.currentIndex,
                    isCorrect = isCorrect,
                    responseMs = responseMs
                )
                latestBundle = curBundle.copy(answers = curBundle.answers + optimisticAnswer)
                writingIsEvaluating = false
                publishActiveState()

                repository.submitAnswer(
                    roomId = room.id,
                    participantId = me.id,
                    questionIndex = room.currentIndex,
                    answerText = currentQ.correctAnswer,
                    isCorrect = isCorrect,
                    responseMs = responseMs
                ).onSuccess { saved ->
                    latestBundle?.let { cur ->
                        val replaced = cur.answers
                            .filterNot { it.id == optimisticAnswer.id || (it.participantId == saved.participantId && it.questionIndex == saved.questionIndex) } + saved
                        latestBundle = cur.copy(answers = replaced)
                        checkAutoAdvanceOnAllAnswered(latestBundle!!)
                        publishActiveState()
                    }
                    viewModelScope.launch { refreshOnce(room.id); publishActiveState() }
                }.onFailure {
                    latestBundle = previousBundle
                    actionError = it.message
                    publishActiveState()
                }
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
        val previousBundle = bundle
        bundle.room.versusState?.let { vs ->
            latestBundle = bundle.copy(
                room = bundle.room.copy(versusState = vs.copy(answerRevealed = true))
            )
        }
        actionError = null
        publishActiveState()
        viewModelScope.launch {
            repository.versusRevealCard(bundle.room.id, me.id)
                .onSuccess { updatedRoom ->
                    latestBundle?.let { cur ->
                        latestBundle = cur.copy(room = updatedRoom.copy(questions = cur.room.questions))
                        publishActiveState()
                    }
                    launch { refreshOnce(bundle.room.id); publishActiveState() }
                }
                .onFailure {
                    latestBundle = previousBundle
                    actionError = it.message
                    publishActiveState()
                }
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
                .onSuccess { updatedRoom ->
                    latestBundle?.let { cur ->
                        latestBundle = cur.copy(room = updatedRoom.copy(questions = cur.room.questions))
                    }
                    launch { refreshOnce(bundle.room.id); publishActiveState() }
                }
                .onFailure { actionError = it.message }
            isBusy = false
            publishActiveState()
        }
    }

    override fun advanceToLeaderboard() {
        val bundle = latestBundle ?: return
        val room = bundle.room
        if (room.parsedStatus != LiveRoomStatus.Playing) return
        autoAdvancePlayingJob?.cancel()
        autoAdvancePlayingJob = null
        autoAdvancedPlayingKey = "${room.id}:${room.currentIndex}"
        val previousBundle = bundle
        pendingTransition = PendingRoomTransition(
            targetStatus = LiveRoomStatus.Leaderboard,
            targetIndex = room.currentIndex,
            expiresAtLocalMs = Clock.System.now().toEpochMilliseconds() + TRANSITION_LOCK_MS
        )
        latestBundle = bundle.copy(
            room = room.copy(
                status = LiveRoomStatus.Leaderboard.apiValue,
                updatedAt = effectiveNow().toString()
            )
        )
        resetQuestionInputsIfAdvanced(latestBundle!!)
        publishActiveState()
        viewModelScope.launch {
            repository.advanceRoom(room.id, LiveRoomStatus.Leaderboard, room.currentIndex)
                .onSuccess { updatedRoom ->
                    latestBundle?.let { cur ->
                        if (cur.room.currentIndex == updatedRoom.currentIndex) {
                            latestBundle = cur.copy(room = updatedRoom.copy(questions = cur.room.questions))
                            publishActiveState()
                        }
                    }
                    launch { refreshOnce(room.id) }
                }
                .onFailure {
                    pendingTransition = null
                    latestBundle = previousBundle
                    resetQuestionInputsIfAdvanced(previousBundle)
                    actionError = it.message
                    publishActiveState()
                }
        }
    }

    override fun advanceToNextQuestion() {
        val bundle = latestBundle ?: return
        val room = bundle.room
        if (room.parsedStatus != LiveRoomStatus.Leaderboard && room.parsedStatus != LiveRoomStatus.Playing) return
        autoAdvancePlayingJob?.cancel()
        autoAdvancePlayingJob = null
        autoAdvancedLeaderboardKey = "${room.id}:${room.currentIndex}:lb"
        val nextIndex = room.currentIndex + 1
        val nextStatus = if (nextIndex >= room.questions.size) {
            LiveRoomStatus.Finished
        } else {
            LiveRoomStatus.Playing
        }
        val previousBundle = bundle
        pendingTransition = PendingRoomTransition(
            targetStatus = nextStatus,
            targetIndex = nextIndex,
            expiresAtLocalMs = Clock.System.now().toEpochMilliseconds() + TRANSITION_LOCK_MS
        )
        latestBundle = bundle.copy(
            room = room.copy(
                status = nextStatus.apiValue,
                currentIndex = nextIndex,
                questionStartedAt = if (nextStatus == LiveRoomStatus.Playing) effectiveNow().toString() else room.questionStartedAt,
                updatedAt = effectiveNow().toString()
            )
        )
        resetQuestionInputsIfAdvanced(latestBundle!!)
        publishActiveState()
        viewModelScope.launch {
            repository.advanceRoom(room.id, nextStatus, nextIndex)
                .onSuccess { updatedRoom ->
                    latestBundle?.let { cur ->
                        if (updatedRoom.currentIndex >= cur.room.currentIndex) {
                            latestBundle = cur.copy(room = updatedRoom.copy(questions = cur.room.questions))
                            resetQuestionInputsIfAdvanced(latestBundle!!)
                            publishActiveState()
                        }
                    }
                    launch { refreshOnce(room.id) }
                }
                .onFailure {
                    pendingTransition = null
                    latestBundle = previousBundle
                    resetQuestionInputsIfAdvanced(previousBundle)
                    actionError = it.message
                    publishActiveState()
                }
        }
    }

    override fun finishSession() {
        val room = latestBundle?.room ?: return
        autoAdvancePlayingJob?.cancel()
        autoAdvancePlayingJob = null
        isBusy = true
        pendingTransition = PendingRoomTransition(
            targetStatus = LiveRoomStatus.Finished,
            targetIndex = room.currentIndex,
            expiresAtLocalMs = Clock.System.now().toEpochMilliseconds() + TRANSITION_LOCK_MS
        )
        publishActiveState()
        viewModelScope.launch {
            repository.advanceRoom(room.id, LiveRoomStatus.Finished, room.currentIndex)
                .onSuccess { refreshOnce(room.id) }
                .onFailure {
                    pendingTransition = null
                    actionError = it.message
                }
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

    override fun saveTestResultToAccount() {
        val bundle = latestBundle ?: return
        val currentSaveState = testSaveState
        if (currentSaveState is LiveRoomScreenContract.TestSaveState.Saving ||
            currentSaveState is LiveRoomScreenContract.TestSaveState.Saved
        ) {
            return
        }

        val room = bundle.room
        val sortedParticipants = bundle.participants.sortedByDescending { it.score }
        val me = bundle.myParticipant
        val rank = if (me != null) {
            val idx = sortedParticipants.indexOfFirst { it.id == me.id }
            if (idx >= 0) idx + 1 else 0
        } else {
            0
        }
        val points = me?.score ?: 0
        val finishedAtMs = sessionFinishedAtMillis ?: Clock.System.now().toEpochMilliseconds().also {
            sessionFinishedAtMillis = it
        }

        val record = LiveTestHistoryRecord(
            roomId = room.id,
            roomCode = room.code,
            roomName = room.roomName,
            category = room.category,
            subMode = room.subMode,
            points = points,
            rank = rank,
            totalParticipants = sortedParticipants.size,
            appVersion = CoreBuildConfig.versionName,
            recordedAt = Instant.fromEpochMilliseconds(finishedAtMs)
        )

        testSaveState = LiveRoomScreenContract.TestSaveState.Saving
        publishActiveState()

        viewModelScope.launch {
            val localSave = runCatching { testHistoryRepository.saveSession(record) }
            localSave.onFailure { err ->
                testSaveState = LiveRoomScreenContract.TestSaveState.Error(
                    err.message ?: "Unable to save test result"
                )
                publishActiveState()
                return@launch
            }

            if (supabaseService.state.value is SupabaseAuthState.SignedIn) {
                val uploadResult = supabaseService.uploadBackup()
                testSaveState = uploadResult.fold(
                    onSuccess = {
                        LiveRoomScreenContract.TestSaveState.Saved(syncedToCloud = true)
                    },
                    onFailure = { err ->
                        LiveRoomScreenContract.TestSaveState.Saved(
                            syncedToCloud = false,
                            syncNote = err.message
                        )
                    }
                )
            } else {
                testSaveState = LiveRoomScreenContract.TestSaveState.Saved(syncedToCloud = false)
            }
            publishActiveState()
        }
    }

    override fun skipSavingTestResult() {
        if (testSaveState is LiveRoomScreenContract.TestSaveState.Saving) return
        testSaveState = LiveRoomScreenContract.TestSaveState.Skipped
        publishActiveState()
    }

    override fun dismissActionError() {
        actionError = null
        publishActiveState()
    }

    private suspend fun refreshOnce(roomId: String) {
        val seq = ++lastFetchSequence
        repository.fetchRoomBundle(roomId).onSuccess { bundle ->
            applyIncomingBundle(bundle, fetchSequence = seq)
        }
    }

    companion object {
        private const val ALL_ANSWERED_DELAY_MS = 1100L
        private const val LEADERBOARD_AUTO_ADVANCE_SECONDS = 6
        private const val TRANSITION_LOCK_MS = 4500L
    }

}
