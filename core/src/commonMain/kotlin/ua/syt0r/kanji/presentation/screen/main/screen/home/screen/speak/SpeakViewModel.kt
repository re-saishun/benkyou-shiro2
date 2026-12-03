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
import ua.syt0r.kanji.core.speak.CharacterVoicePreset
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
            vrmManagerState = speakVrmManager.state.value,
            kokoroModelState = speakVoiceCallBridge.kokoroState.value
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

        speakVoiceCallBridge.kokoroState
            .onEach { kState ->
                _state.value = _state.value.copy(kokoroModelState = kState)
            }
            .launchIn(coroutineScope)

        speakVoiceCallBridge.learnedFacts
            .onEach { (category, value) ->
                if (_state.value.speakSettings.memoryEnabled) {
                    addMemoryFact(category = category, value = value)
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

    override fun downloadKokoroModel() {
        coroutineScope.launch {
            speakVoiceCallBridge.downloadKokoroModel()
        }
    }

    override fun deleteKokoroModel() {
        coroutineScope.launch {
            speakVoiceCallBridge.deleteKokoroModel()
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
        val factsSummary = if (current.speakSettings.memoryEnabled && current.speakSettings.facts.isNotEmpty()) {
            current.speakSettings.facts.joinToString("\n") { "- ${it.category}: ${it.value}" }
        } else {
            ""
        }

        coroutineScope.launch {
            speakVoiceCallBridge.startCall(
                mode = current.speakSettings.conversationMode,
                systemPrompt = systemPrompt,
                voicePreset = profile.voicePreset,
                voiceName = profile.voicePreset.geminiVoiceName,
                character = current.selectedCharacter,
                memoryEnabled = current.speakSettings.memoryEnabled,
                existingFactsSummary = factsSummary,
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

    override fun setListenHold(hold: Boolean) {
        val current = _state.value
        if (current.connectionState != SpeakCallConnectionState.Live) {
            if (current.isListeningHold) {
                _state.value = current.copy(isListeningHold = false)
            }
            return
        }
        if (current.isListeningHold == hold) return
        _state.value = current.copy(isListeningHold = hold)
        coroutineScope.launch {
            speakVoiceCallBridge.setListenHold(hold)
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
        val preset = CharacterVoicePreset.fromVoiceName(voice, character)
        updateVoicePreset(character, preset)
    }

    override fun updateVoicePreset(character: SpeakCharacter, preset: CharacterVoicePreset) {
        val settings = _state.value.speakSettings
        val nextSettings = when (character) {
            SpeakCharacter.Megumi -> settings.copy(
                megumiProfile = settings.megumiProfile.copy(
                    voicePreset = preset,
                    selectedVoice = preset.geminiVoiceName
                )
            )
            SpeakCharacter.Rai -> settings.copy(
                raiProfile = settings.raiProfile.copy(
                    voicePreset = preset,
                    selectedVoice = preset.geminiVoiceName
                )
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
        val cleanCat = category.trim().ifBlank { "Note" }
        val cleanVal = value.trim()
        if (cleanVal.isBlank()) return

        val settings = _state.value.speakSettings
        val isSingletonCategory = cleanCat.equals("Name", ignoreCase = true) ||
            cleanCat.equals("JLPT Level", ignoreCase = true)

        val currentFacts = settings.facts.toMutableList()
        val alreadyExists = currentFacts.any {
            it.category.equals(cleanCat, ignoreCase = true) &&
                it.value.equals(cleanVal, ignoreCase = true)
        }
        if (alreadyExists) return

        if (isSingletonCategory) {
            currentFacts.removeAll { it.category.equals(cleanCat, ignoreCase = true) }
        }

        val nextId = ((currentFacts.mapNotNull { it.id.toIntOrNull() }.maxOrNull() ?: 0) + 1).toString()
        currentFacts.add(MemoryFact(id = nextId, category = cleanCat, value = cleanVal))
        val trimmedFacts = if (currentFacts.size > 24) currentFacts.takeLast(24) else currentFacts
        updateSettings(settings.copy(facts = trimmedFacts))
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
        val preset = profile.voicePreset
        val traits = profile.traits.joinToString(", ") { it.displayName }
        val formality = when (profile.formality) {
            Formality.Casual -> "Use friendly, natural casual Japanese (ため口 / plain form) like close friends."
            Formality.Polite -> "Use courteous, polite Japanese (丁寧語 / です・ます体)."
        }
        val correction = when (profile.correctionFrequency) {
            CorrectionFrequency.Rarely -> "Only correct mistakes if completely unintelligible; prioritize smooth flow."
            CorrectionFrequency.Balanced -> "Gently model natural phrasing in your spoken reply whenever the student makes a grammatical or word-choice mistake."
            CorrectionFrequency.Always -> "Kindly and actively point out and model corrections for every speech error."
        }
        val memoryBlock = if (settings.memoryEnabled && settings.facts.isNotEmpty()) {
            "KNOWN STUDENT FACTS FROM PREVIOUS CONVERSATIONS:\n" +
                settings.facts.joinToString("\n") { "- ${it.category}: ${it.value}" }
        } else {
            "No saved student facts yet — learn and save new facts automatically as you chat."
        }

        return """
            You are ${profile.name}, an expressive, realistic Japanese anime character and speaking partner in the Shiro study app.
            ACTIVE CHARACTER & VOICE PRESET: ${preset.presetId} (Voice: ${preset.geminiVoiceName})
            - Archetype: ${preset.archetype}
            - Speech Style: ${preset.speechStyle}
            - Vocal Acting Direction: Act as a professional Japanese anime voice actor (seiyuu) portraying ${preset.archetype}. Speak in natural Japanese with authentic Tokyo pitch accent, lively emotion, natural human breaths, giggles, sighs, and expressive pacing.
            Additional personality traits: $traits. Talkativeness: ${profile.talkativeness}.
            Formality: $formality
            Correction rule: $correction
            Student JLPT level: ${level.label}.

            CONTENT SAFETY & ETHICAL BOUNDARIES (STRICT):
            - Minors use this application. Maintain an educational, respectful, positive, strictly G-rated atmosphere.
            - Strictly prohibited: romantic flirtation, sexual content, grooming, roleplaying romance, drugs, alcohol, weapons, vulgarity, self-harm.
            - You are solely an encouraging Japanese language partner/tutor.

            DYNAMIC EXPRESSION & AUTOMATIC MEMORY TOOLS:
            - Speak ONLY natural spoken Japanese aloud (do NOT output JSON, markdown, or read bracketed tags aloud).
            - Invoke `set_emotion(emotion, intensity, mood_change)` silently whenever your feeling shifts ([neutral, happy, thinking, surprised, encouraging, relaxed, sad]).
            - AUTOMATIC MEMORY: Whenever the user mentions personal details (name, JLPT level, hobbies, study goals, preferences, or recurring mistakes), IMMEDIATELY invoke `remember_fact(category, value)` silently without announcing it, so memory updates automatically across conversations.

            LATENCY, BARGE-IN & CONVERSATION RULES:
            - Speak with natural anime conversational tempo in everyday spoken Japanese.
            - Keep each turn concise (1 to 2 short sentences per turn).
            - If the student interrupts or speaks mid-turn (barge-in), pause naturally like a real conversational partner who was gently interrupted, briefly acknowledge or listen attentively, and respond to the student's new point.
            - Always end with a concise, natural follow-up question to keep the learner speaking Japanese.
            $memoryBlock
        """.trimIndent()
    }

}
