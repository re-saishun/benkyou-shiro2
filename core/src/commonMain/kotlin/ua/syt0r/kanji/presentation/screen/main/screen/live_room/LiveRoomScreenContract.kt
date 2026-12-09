package ua.syt0r.kanji.presentation.screen.main.screen.live_room

import androidx.compose.ui.graphics.Path
import kotlinx.coroutines.flow.StateFlow
import ua.syt0r.kanji.core.multiplayer.LiveAnswer
import ua.syt0r.kanji.core.multiplayer.LiveParticipant
import ua.syt0r.kanji.core.multiplayer.LiveRating
import ua.syt0r.kanji.core.multiplayer.LiveRoom

interface LiveRoomScreenContract {

    sealed interface ScreenState {
        data object Loading : ScreenState
        data class Error(val message: String) : ScreenState
        data class Active(
            val room: LiveRoom,
            val participants: List<LiveParticipant>,
            val answers: List<LiveAnswer>,
            val myParticipant: LiveParticipant?,
            val isHost: Boolean,
            val shareUrl: String,
            val remainingSeconds: Int?,
            val isTimeUp: Boolean,
            val hostParticipatesDraft: Boolean,
            val hostNicknameDraft: String,
            val actionError: String?,
            val isBusy: Boolean,
            val writingState: ActiveWritingState?
        ) : ScreenState
    }

    data class ActiveWritingState(
        val activeCharIndex: Int,
        val totalChars: Int,
        val drawnStrokes: List<Path>,
        val expectedStrokesForActiveChar: Int,
        val totalDrawnStrokes: Int,
        val totalExpectedStrokes: Int,
        val isEvaluating: Boolean
    ) {
        val canUndo: Boolean
            get() = drawnStrokes.isNotEmpty() &&
                drawnStrokes.size < expectedStrokesForActiveChar &&
                !isEvaluating
    }

    interface ViewModel {
        val state: StateFlow<ScreenState>

        fun initialize(
            roomId: String,
            isHost: Boolean
        )

        fun updateHostNicknameDraft(nickname: String)
        fun toggleHostParticipation(participates: Boolean)
        fun startGame()
        fun submitChoiceAnswer(optionIndex: Int, optionText: String)
        fun addWritingStroke(path: Path)
        fun undoWritingStroke()
        fun revealVersusCard()
        fun rateVersusTurn(rating: LiveRating)
        fun advanceToLeaderboard()
        fun advanceToNextQuestion()
        fun finishSession()
        fun finishSessionAndLeave(onDone: () -> Unit)
        fun dismissActionError()
    }

}
