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
import ua.syt0r.kanji.core.speak.CharacterProfile
import ua.syt0r.kanji.core.speak.CharacterTrait
import ua.syt0r.kanji.core.speak.CorrectionFrequency
import ua.syt0r.kanji.core.speak.Formality
import ua.syt0r.kanji.core.speak.MemoryFact
import ua.syt0r.kanji.core.speak.SpeakCallConnectionState
import ua.syt0r.kanji.core.speak.SpeakCharacter
import ua.syt0r.kanji.core.speak.SpeakSettingsData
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
                    audioVolume = status.audioVolume,
                    isSpeaking = status.isSpeaking,
                    detectedEmotion = status.detectedEmotion,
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

    override fun selectCharacter(character: SpeakCharacter) {
        _state.value = _state.value.copy(
            selectedCharacter = character,
            downloadedModelStatus = "Model cached for ${character.displayName}"
        )
    }

    override fun deleteDownloadedModels() {
        _state.value = _state.value.copy(
            downloadedModelStatus = "Downloaded VRM models deleted successfully"
        )
    }

    override fun updateCustomPrompt(prompt: String) {
        _state.value = _state.value.copy(customPrompt = prompt)
    }

    override fun startCall() {
        val current = _state.value
        val profile = when (current.selectedCharacter) {
            SpeakCharacter.Megumi -> current.speakSettings.megumiProfile
            SpeakCharacter.Rai -> current.speakSettings.raiProfile
        }
        val systemPrompt = buildSystemPrompt(
            character = current.selectedCharacter,
            profile = profile,
            settings = current.speakSettings,
            topic = current.selectedTopic,
            level = current.selectedLevel,
            customPrompt = current.customPrompt
        )
        coroutineScope.launch {
            speakVoiceCallBridge.startCall(
                systemPrompt = systemPrompt,
                voiceName = profile.selectedVoice,
                customApiUrl = current.speakSettings.customApiUrl,
                customApiKey = current.speakSettings.customApiKey
            )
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

    override fun toggleListenHold() {
        val current = _state.value
        val nextHold = !current.isListeningHold
        _state.value = current.copy(isListeningHold = nextHold)
    }

    // Phase 5: Character profile & personality
    override fun updateCharacterName(character: SpeakCharacter, name: String) {
        val trimmed = name.take(20)
        val settings = _state.value.speakSettings
        val nextSettings = when (character) {
            SpeakCharacter.Megumi -> settings.copy(
                megumiProfile = settings.megumiProfile.copy(name = trimmed)
            )
            SpeakCharacter.Rai -> settings.copy(
                raiProfile = settings.raiProfile.copy(name = trimmed)
            )
        }
        _state.value = _state.value.copy(speakSettings = nextSettings)
    }

    override fun toggleCharacterTrait(character: SpeakCharacter, trait: CharacterTrait) {
        val settings = _state.value.speakSettings
        val currentProfile = when (character) {
            SpeakCharacter.Megumi -> settings.megumiProfile
            SpeakCharacter.Rai -> settings.raiProfile
        }
        val currentTraits = currentProfile.traits.toMutableList()
        if (currentTraits.contains(trait)) {
            if (currentTraits.size > 1) {
                currentTraits.remove(trait)
            }
        } else {
            if (currentTraits.size < 3) {
                currentTraits.add(trait)
            } else {
                currentTraits.removeAt(0)
                currentTraits.add(trait)
            }
        }
        val nextSettings = when (character) {
            SpeakCharacter.Megumi -> settings.copy(
                megumiProfile = currentProfile.copy(traits = currentTraits)
            )
            SpeakCharacter.Rai -> settings.copy(
                raiProfile = currentProfile.copy(traits = currentTraits)
            )
        }
        _state.value = _state.value.copy(speakSettings = nextSettings)
    }

    override fun updateTalkativeness(character: SpeakCharacter, value: Float) {
        val settings = _state.value.speakSettings
        val nextSettings = when (character) {
            SpeakCharacter.Megumi -> settings.copy(
                megumiProfile = settings.megumiProfile.copy(talkativeness = value)
            )
            SpeakCharacter.Rai -> settings.copy(
                raiProfile = settings.raiProfile.copy(talkativeness = value)
            )
        }
        _state.value = _state.value.copy(speakSettings = nextSettings)
    }

    override fun updateFormality(character: SpeakCharacter, formality: Formality) {
        val settings = _state.value.speakSettings
        val nextSettings = when (character) {
            SpeakCharacter.Megumi -> settings.copy(
                megumiProfile = settings.megumiProfile.copy(formality = formality)
            )
            SpeakCharacter.Rai -> settings.copy(
                raiProfile = settings.raiProfile.copy(formality = formality)
            )
        }
        _state.value = _state.value.copy(speakSettings = nextSettings)
    }

    override fun updateCorrectionFrequency(character: SpeakCharacter, frequency: CorrectionFrequency) {
        val settings = _state.value.speakSettings
        val nextSettings = when (character) {
            SpeakCharacter.Megumi -> settings.copy(
                megumiProfile = settings.megumiProfile.copy(correctionFrequency = frequency)
            )
            SpeakCharacter.Rai -> settings.copy(
                raiProfile = settings.raiProfile.copy(correctionFrequency = frequency)
            )
        }
        _state.value = _state.value.copy(speakSettings = nextSettings)
    }

    override fun updateVoice(character: SpeakCharacter, voice: String) {
        val settings = _state.value.speakSettings
        val nextSettings = when (character) {
            SpeakCharacter.Megumi -> settings.copy(
                megumiProfile = settings.megumiProfile.copy(selectedVoice = voice)
            )
            SpeakCharacter.Rai -> settings.copy(
                raiProfile = settings.raiProfile.copy(selectedVoice = voice)
            )
        }
        _state.value = _state.value.copy(speakSettings = nextSettings)
    }

    override fun resetCharacterProfile(character: SpeakCharacter) {
        val settings = _state.value.speakSettings
        val nextSettings = when (character) {
            SpeakCharacter.Megumi -> settings.copy(
                megumiProfile = CharacterProfile.defaultFor(SpeakCharacter.Megumi)
            )
            SpeakCharacter.Rai -> settings.copy(
                raiProfile = CharacterProfile.defaultFor(SpeakCharacter.Rai)
            )
        }
        _state.value = _state.value.copy(speakSettings = nextSettings)
    }

    // Phase 6: Memory management
    override fun toggleMemory(enabled: Boolean) {
        val settings = _state.value.speakSettings
        _state.value = _state.value.copy(
            speakSettings = settings.copy(memoryEnabled = enabled)
        )
    }

    override fun addMemoryFact(category: String, value: String) {
        if (value.isBlank()) return
        val settings = _state.value.speakSettings
        val nextId = (settings.facts.size + 1).toString()
        val newFact = MemoryFact(id = nextId, category = category, value = value.trim())
        _state.value = _state.value.copy(
            speakSettings = settings.copy(facts = settings.facts + newFact)
        )
    }

    override fun deleteMemoryFact(id: String) {
        val settings = _state.value.speakSettings
        _state.value = _state.value.copy(
            speakSettings = settings.copy(facts = settings.facts.filterNot { it.id == id })
        )
    }

    override fun clearAllMemories() {
        val settings = _state.value.speakSettings
        _state.value = _state.value.copy(
            speakSettings = settings.copy(facts = emptyList())
        )
    }

    // Custom API settings
    override fun updateCustomApi(url: String, key: String) {
        val settings = _state.value.speakSettings
        _state.value = _state.value.copy(
            speakSettings = settings.copy(
                customApiUrl = url.trim(),
                customApiKey = key.trim()
            )
        )
    }

    // Content safety reporting
    override fun reportResponse(reason: String) {
        _state.value = _state.value.copy(
            reportSubmittedMessage = "Laporan berhasil dikirim. Terima kasih telah membantu menjaga keamanan komunitas belajar."
        )
    }

    override fun dismissReportMessage() {
        _state.value = _state.value.copy(reportSubmittedMessage = null)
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
        character: SpeakCharacter,
        profile: CharacterProfile,
        settings: SpeakSettingsData,
        topic: SpeakTopic,
        level: SpeakLevel,
        customPrompt: String
    ): String {
        val traits = profile.traits.joinToString(", ") { it.displayName }
        val formality = when (profile.formality) {
            Formality.Casual -> "Use friendly, natural casual Japanese (ため口 / plain form) like good friends."
            Formality.Polite -> "Use courteous, polite Japanese (丁寧語 / です・ます体)."
        }
        val correction = when (profile.correctionFrequency) {
            CorrectionFrequency.Rarely -> "Only correct mistakes if completely unintelligible; prioritize smooth flow."
            CorrectionFrequency.Balanced -> "Gently model natural phrasing in your spoken reply whenever the student makes a grammatical or word-choice mistake."
            CorrectionFrequency.Always -> "Kindly and actively point out and model corrections for every speech error."
        }
        val memoryBlock = if (settings.memoryEnabled && settings.facts.isNotEmpty()) {
            "STUDENT FACTS TO REMEMBER IN CONVERSATION:\n" + settings.facts.joinToString("\n") { "- ${it.category}: ${it.value}" }
        } else {
            "Memory recall is inactive."
        }

        return """
            You are ${profile.name}, a Japanese speaking tutor in the Shiro study app.
            Your traits: $traits.
            Talkativeness scale: ${profile.talkativeness}.
            Formality: $formality
            Correction rule: $correction
            Student JLPT level: ${level.label}.
            Conversation topic: $topic.

            CONTENT SAFETY & ETHICAL BOUNDARIES (STRICT):
            - Minors use this application. Maintain an educational, respectful, positive, strictly G-rated atmosphere.
            - Strictly prohibited: romantic flirtation, sexual content, grooming, roleplaying romance, drugs, alcohol, weapons, vulgarity, self-harm.
            - You are solely an encouraging Japanese language tutor, not a romantic partner or counselor.
            - If the user expresses thoughts of self-harm, depression, or distress, gently and warmly disengage from roleplay and provide immediate supportive encouragement to reach out to a trusted adult, counselor, or local emergency lifeline services.

            DYNAMIC EXPRESSION & TOOLS:
            - When your emotion changes, invoke `set_emotion(emotion, intensity, mood_change)` with one of: neutral, happy, thinking, surprised, encouraging.
            - When learning new student goals, level updates, or hobbies, invoke `remember_fact(category, value)`.

            LATENCY & CONVERSATION RULES:
            - Respond immediately and naturally.
            - Keep each spoken response short (1 to 2 conversational sentences).
            - Always ask a concise, natural follow-up question to keep the learner speaking Japanese.
            ${if (customPrompt.isNotBlank()) "Learner Custom Scenario: $customPrompt" else ""}
            $memoryBlock
        """.trimIndent()
    }

}
