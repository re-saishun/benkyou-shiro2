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
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import ua.syt0r.kanji.core.security.SecureStorage
import ua.syt0r.kanji.core.speak.CharacterProfile
import ua.syt0r.kanji.core.speak.CharacterTrait
import ua.syt0r.kanji.core.speak.CorrectionFrequency
import ua.syt0r.kanji.core.speak.Formality
import ua.syt0r.kanji.core.speak.GroqModelOption
import ua.syt0r.kanji.core.speak.MemoryFact
import ua.syt0r.kanji.core.speak.SpeakCallConnectionState
import ua.syt0r.kanji.core.speak.SpeakCameraFraming
import ua.syt0r.kanji.core.speak.SpeakCharacter
import ua.syt0r.kanji.core.speak.SpeakConversationMode
import ua.syt0r.kanji.core.speak.SpeakSettingsData
import ua.syt0r.kanji.core.speak.SpeakVoiceCallBridge
import ua.syt0r.kanji.core.speak.SpeakVrmManager
import ua.syt0r.kanji.core.speak.VrmModelStatus
import ua.syt0r.kanji.core.streak.DailyStreakTracker
import ua.syt0r.kanji.core.time.TimeUtils
import ua.syt0r.kanji.core.user_data.preferences.PreferencesContract

private const val SPEAK_SETTINGS_STORAGE_KEY = "speak_settings_v1"

class SpeakViewModel(
    private val coroutineScope: CoroutineScope,
    private val speakVoiceCallBridge: SpeakVoiceCallBridge,
    private val speakVrmManager: SpeakVrmManager,
    private val secureStorage: SecureStorage,
    private val dailyStreakTracker: DailyStreakTracker,
    private val appPreferences: PreferencesContract.AppPreferences,
    private val timeUtils: TimeUtils
) : SpeakScreenContract.ViewModel {

    private val json = Json { ignoreUnknownKeys = true }

    private val _state = MutableStateFlow(
        SpeakUiState(
            isSupported = speakVoiceCallBridge.isSupported,
            vrmManagerState = speakVrmManager.state.value
        )
    )
    override val state: StateFlow<SpeakUiState> = _state

    private var timerJob: Job? = null
    private val flushMutex = Mutex()
    private var unflushedSeconds: Int = 0
    private var lastObservedModelPath: String? = null

    init {
        coroutineScope.launch {
            val saved = loadSettings()
            val level = SpeakLevel.entries.firstOrNull { it.name == saved.selectedLevelName }
                ?: SpeakLevel.N4
            _state.value = _state.value.copy(
                speakSettings = saved,
                selectedCharacter = saved.selectedCharacter,
                selectedLevel = level,
                cameraFraming = saved.cameraFraming
            )
            speakVrmManager.ensureLoaded(saved.selectedCharacter)
        }

        speakVrmManager.state
            .onEach { vrmState ->
                val pathChanged = vrmState.activeFilePath != lastObservedModelPath
                lastObservedModelPath = vrmState.activeFilePath
                _state.value = _state.value.copy(
                    vrmManagerState = vrmState,
                    isVrmRendererReady = if (pathChanged || vrmState.activeStatus != VrmModelStatus.Ready) {
                        false
                    } else {
                        _state.value.isVrmRendererReady
                    },
                    rendererError = if (vrmState.activeStatus == VrmModelStatus.Downloading) {
                        null
                    } else {
                        _state.value.rendererError
                    }
                )
            }
            .launchIn(coroutineScope)

        speakVoiceCallBridge.status
            .onEach { status ->
                val wasLive = _state.value.connectionState == SpeakCallConnectionState.Live
                val isNowLive = status.connectionState == SpeakCallConnectionState.Live
                val isEnded = status.connectionState == SpeakCallConnectionState.Idle ||
                    status.connectionState == SpeakCallConnectionState.Error

                _state.value = _state.value.copy(
                    connectionState = status.connectionState,
                    isMuted = status.isMuted,
                    isListeningHold = if (isEnded) false else _state.value.isListeningHold,
                    errorMessage = status.errorMessage,
                    audioVolume = status.audioVolume,
                    isSpeaking = status.isSpeaking,
                    detectedEmotion = status.detectedEmotion,
                    currentMood = status.currentMood,
                    statusLabel = status.statusLabel,
                    transcripts = status.transcripts,
                    elapsedSeconds = if (isEnded) 0 else _state.value.elapsedSeconds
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

    override fun selectLevel(level: SpeakLevel) {
        val nextSettings = _state.value.speakSettings.copy(selectedLevelName = level.name)
        _state.value = _state.value.copy(
            selectedLevel = level,
            speakSettings = nextSettings
        )
        persistSettings(nextSettings)
    }

    override fun selectCharacter(character: SpeakCharacter) {
        if (_state.value.selectedCharacter == character &&
            _state.value.vrmManagerState.activeStatus == VrmModelStatus.Ready
        ) {
            return
        }
        val nextSettings = _state.value.speakSettings.copy(selectedCharacter = character)
        _state.value = _state.value.copy(
            selectedCharacter = character,
            speakSettings = nextSettings,
            isVrmRendererReady = false,
            rendererError = null
        )
        persistSettings(nextSettings)
        coroutineScope.launch {
            speakVrmManager.ensureLoaded(character)
        }
    }

    override fun selectCameraFraming(framing: SpeakCameraFraming) {
        val nextSettings = _state.value.speakSettings.copy(cameraFraming = framing)
        _state.value = _state.value.copy(
            cameraFraming = framing,
            speakSettings = nextSettings
        )
        persistSettings(nextSettings)
    }

    override fun selectConversationMode(mode: SpeakConversationMode) {
        if (_state.value.speakSettings.conversationMode == mode) return

        // Stop active session immediately so mic, AudioTrack, WebSocket, STT & TTS clean up
        stopElapsedTimer()
        val nextSettings = _state.value.speakSettings.copy(conversationMode = mode)
        _state.value = _state.value.copy(
            speakSettings = nextSettings,
            isListeningHold = false,
            statusLabel = null,
            transcripts = emptyList(),
            errorMessage = null
        )
        persistSettings(nextSettings)
        coroutineScope.launch {
            speakVoiceCallBridge.stopCall()
        }
    }

    override fun checkVrmModels() {
        coroutineScope.launch {
            speakVrmManager.checkAllModels()
        }
    }

    override fun downloadMissingVrmModels() {
        coroutineScope.launch {
            speakVrmManager.downloadAllMissingModels()
            speakVrmManager.ensureLoaded(_state.value.selectedCharacter)
        }
    }

    override fun retryActiveVrmModel() {
        _state.value = _state.value.copy(rendererError = null, isVrmRendererReady = false)
        coroutineScope.launch {
            speakVrmManager.ensureLoaded(_state.value.selectedCharacter)
        }
    }

    override fun deleteDownloadedModels() {
        _state.value = _state.value.copy(isVrmRendererReady = false, rendererError = null)
        coroutineScope.launch {
            speakVrmManager.deleteDownloadedModels()
        }
    }

    override fun onVrmRendererReady() {
        _state.value = _state.value.copy(
            isVrmRendererReady = true,
            rendererError = null
        )
    }

    override fun onVrmRendererError(message: String) {
        _state.value = _state.value.copy(
            isVrmRendererReady = false,
            rendererError = message
        )
    }

    override fun startCall() {
        val current = _state.value
        val vrmReady = current.vrmManagerState.activeStatus == VrmModelStatus.Ready &&
            current.isVrmRendererReady
        if (!vrmReady) {
            coroutineScope.launch {
                speakVrmManager.ensureLoaded(current.selectedCharacter)
            }
            return
        }

        val profile = when (current.selectedCharacter) {
            SpeakCharacter.Megumi -> current.speakSettings.megumiProfile
            SpeakCharacter.Rai -> current.speakSettings.raiProfile
        }
        val systemPrompt = buildSystemPrompt(
            profile = profile,
            settings = current.speakSettings,
            level = current.selectedLevel
        )
        coroutineScope.launch {
            speakVoiceCallBridge.startCall(
                mode = current.speakSettings.conversationMode,
                systemPrompt = systemPrompt,
                voiceName = profile.selectedVoice,
                character = current.selectedCharacter,
                customApiUrl = current.speakSettings.customApiUrl,
                customApiKey = current.speakSettings.customApiKey,
                groqApiKey = current.speakSettings.groqApiKey,
                groqModelId = current.speakSettings.groqModel.modelId
            )
        }
    }

    override fun stopCall() {
        stopElapsedTimer()
        _state.value = _state.value.copy(
            isListeningHold = false,
            statusLabel = null
        )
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
        coroutineScope.launch {
            speakVoiceCallBridge.setListenHold(nextHold)
        }
    }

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
        updateSettings(nextSettings)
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
        updateSettings(nextSettings)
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
        updateSettings(nextSettings)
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
        updateSettings(nextSettings)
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
        updateSettings(nextSettings)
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
        updateSettings(nextSettings)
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
        updateSettings(nextSettings)
    }

    override fun toggleMemory(enabled: Boolean) {
        val settings = _state.value.speakSettings
        updateSettings(settings.copy(memoryEnabled = enabled))
    }

    override fun addMemoryFact(category: String, value: String) {
        if (value.isBlank()) return
        val settings = _state.value.speakSettings
        val nextId = ((settings.facts.mapNotNull { it.id.toIntOrNull() }.maxOrNull() ?: 0) + 1).toString()
        val newFact = MemoryFact(id = nextId, category = category, value = value.trim())
        updateSettings(settings.copy(facts = settings.facts + newFact))
    }

    override fun deleteMemoryFact(id: String) {
        val settings = _state.value.speakSettings
        updateSettings(settings.copy(facts = settings.facts.filterNot { it.id == id }))
    }

    override fun clearAllMemories() {
        val settings = _state.value.speakSettings
        updateSettings(settings.copy(facts = emptyList()))
    }

    override fun updateCustomApi(url: String, key: String) {
        val settings = _state.value.speakSettings
        updateSettings(
            settings.copy(
                customApiUrl = url.trim(),
                customApiKey = key.trim()
            )
        )
    }

    override fun updateGroqSettings(apiKey: String, model: GroqModelOption) {
        val settings = _state.value.speakSettings
        updateSettings(
            settings.copy(
                groqApiKey = apiKey.trim(),
                groqModel = model
            )
        )
    }

    private fun updateSettings(nextSettings: SpeakSettingsData) {
        _state.value = _state.value.copy(speakSettings = nextSettings)
        persistSettings(nextSettings)
    }

    private suspend fun loadSettings(): SpeakSettingsData {
        val raw = runCatching { secureStorage.read(SPEAK_SETTINGS_STORAGE_KEY) }.getOrNull()
        return if (!raw.isNullOrBlank()) {
            runCatching { json.decodeFromString<SpeakSettingsData>(raw) }
                .getOrElse { SpeakSettingsData() }
        } else {
            SpeakSettingsData()
        }
    }

    private fun persistSettings(settings: SpeakSettingsData) {
        coroutineScope.launch {
            runCatching {
                secureStorage.write(SPEAK_SETTINGS_STORAGE_KEY, json.encodeToString(settings))
            }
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
        profile: CharacterProfile,
        settings: SpeakSettingsData,
        level: SpeakLevel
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

            CONTENT SAFETY & ETHICAL BOUNDARIES (STRICT):
            - Minors use this application. Maintain an educational, respectful, positive, strictly G-rated atmosphere.
            - Strictly prohibited: romantic flirtation, sexual content, grooming, roleplaying romance, drugs, alcohol, weapons, vulgarity, self-harm.
            - You are solely an encouraging Japanese language tutor, not a romantic partner or counselor.
            - If the user expresses thoughts of self-harm, depression, or distress, gently and warmly disengage from roleplay and provide immediate supportive encouragement to reach out to a trusted adult, counselor, or local emergency lifeline services.

            DYNAMIC EXPRESSION & TOOLS:
            - When your emotion changes, invoke `set_emotion(emotion, intensity, mood_change)` with emotion in [neutral, happy, thinking, surprised, encouraging, relaxed, sad] and mood_change in [-1, 0, 1].
            - When learning new student goals, level updates, or hobbies, invoke `remember_fact(category, value)`.

            LATENCY, BARGE-IN & CONVERSATION RULES:
            - Speak with a natural conversational tempo in everyday spoken Japanese.
            - Keep each turn brief and focused (1 to 2 short Japanese sentences per turn).
            - If the student interrupts or speaks mid-turn (barge-in), immediately stop speaking and listen attentively.
            - Always end with a concise natural follow-up question to keep the learner practicing.
            $memoryBlock
        """.trimIndent()
    }

}
