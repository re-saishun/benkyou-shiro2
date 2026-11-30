package ua.syt0r.kanji.presentation.screen.main.screen.home.screen.speak

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import ua.syt0r.kanji.core.speak.SpeakCallConnectionState
import ua.syt0r.kanji.core.speak.SpeakVoiceCallBridge
import ua.syt0r.kanji.core.streak.DailyStreakTracker
import ua.syt0r.kanji.core.time.TimeUtils
import ua.syt0r.kanji.core.user_data.preferences.PreferencesContract

class SpeakViewModel(
    private val coroutineScope: CoroutineScope,
    private val speakVoiceCallBridge: SpeakVoiceCallBridge,
    private val dailyStreakTracker: DailyStreakTracker,
    private val appPreferences: PreferencesContract.AppPreferences,
    private val timeUtils: TimeUtils
) : SpeakScreenContract.ViewModel {

    private val _state = MutableStateFlow(
        SpeakUiState(isSupported = speakVoiceCallBridge.isSupported)
    )
    override val state: StateFlow<SpeakUiState> = _state

    private var timerJob: Job? = null
    private val flushMutex = Mutex()
    private var unflushedSeconds: Int = 0

    init {
        speakVoiceCallBridge.status
            .onEach { status ->
                val wasLive = _state.value.connectionState == SpeakCallConnectionState.Live
                val isNowLive = status.connectionState == SpeakCallConnectionState.Live

                _state.value = _state.value.copy(
                    connectionState = status.connectionState,
                    isMuted = status.isMuted,
                    errorMessage = status.errorMessage,
                    elapsedSeconds = if (status.connectionState == SpeakCallConnectionState.Idle ||
                        status.connectionState == SpeakCallConnectionState.Error
                    ) 0 else _state.value.elapsedSeconds
                )

                if (!wasLive && isNowLive) {
                    startElapsedTimer()
                    coroutineScope.launch {
                        dailyStreakTracker.recordPractice()
                    }
                } else if (wasLive && !isNowLive) {
                    stopElapsedTimer()
                }
            }
            .launchIn(coroutineScope)
    }

    override fun selectTopic(topic: SpeakTopic) {
        _state.value = _state.value.copy(selectedTopic = topic)
    }

    override fun selectLevel(level: SpeakLevel) {
        _state.value = _state.value.copy(selectedLevel = level)
    }

    override fun updateCustomPrompt(prompt: String) {
        _state.value = _state.value.copy(customPrompt = prompt)
    }

    override fun startCall() {
        val current = _state.value
        val systemPrompt = buildSystemPrompt(
            topic = current.selectedTopic,
            level = current.selectedLevel,
            customPrompt = current.customPrompt
        )
        coroutineScope.launch {
            speakVoiceCallBridge.startCall(systemPrompt = systemPrompt)
        }
    }

    override fun stopCall() {
        stopElapsedTimer()
        coroutineScope.launch {
            speakVoiceCallBridge.stopCall()
        }
    }

    override fun toggleMute() {
        coroutineScope.launch {
            speakVoiceCallBridge.toggleMute()
        }
    }

    private fun startElapsedTimer() {
        timerJob?.cancel()
        unflushedSeconds = 0
        timerJob = coroutineScope.launch {
            _state.value = _state.value.copy(elapsedSeconds = 0)
            while (true) {
                delay(1000L)
                _state.value = _state.value.copy(
                    elapsedSeconds = _state.value.elapsedSeconds + 1
                )
                unflushedSeconds += 1
                if (unflushedSeconds >= 5) {
                    flushSpeakSeconds()
                }
            }
        }
    }

    private fun stopElapsedTimer() {
        timerJob?.cancel()
        timerJob = null
        coroutineScope.launch {
            flushSpeakSeconds()
        }
    }

    private suspend fun flushSpeakSeconds() {
        flushMutex.withLock {
            val delta = unflushedSeconds
            if (delta <= 0) return
            unflushedSeconds = 0

            val resetTime = appPreferences.dailyResetTime.get()
            val now = timeUtils.now().toLocalDateTime(TimeZone.currentSystemDefault())
            val srsDate = if (now.time < resetTime) {
                now.date.minus(1, DateTimeUnit.DAY)
            } else {
                now.date
            }.toString()

            val storedDate = appPreferences.speakPracticeDate.get()
            val previousSeconds = if (storedDate == srsDate) {
                appPreferences.speakPracticeSecondsToday.get()
            } else {
                0
            }

            if (storedDate != srsDate) {
                appPreferences.speakPracticeDate.set(srsDate)
            }
            appPreferences.speakPracticeSecondsToday.set(previousSeconds + delta)
        }
    }

    private fun buildSystemPrompt(
        topic: SpeakTopic,
        level: SpeakLevel,
        customPrompt: String
    ): String {
        return """
            You are Shiro, a warm and friendly native Japanese speaking tutor inside the Shiro study app.

            CONVERSATION SPEED & LATENCY RULES:
            - Respond immediately and concisely as soon as the learner stops speaking.
            - Keep every response to 1 or 2 natural spoken Japanese sentences. No long speeches or explanations.
            - Always ask a short, natural follow-up question so the learner talks again right away.
            - If the learner makes a small mistake, model the natural Japanese phrasing briefly in your response.
            - Be lively, casual, and supportive like a real friendly phone call.
        """.trimIndent()
    }

}
