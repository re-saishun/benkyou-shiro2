package ua.syt0r.kanji.presentation.screen.main.screen.home.screen.memorize

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ua.syt0r.kanji.core.multiplayer.LiveCategory
import ua.syt0r.kanji.core.multiplayer.LiveDeckOption
import ua.syt0r.kanji.core.multiplayer.LiveLetterPromptMode
import ua.syt0r.kanji.core.multiplayer.LiveMultiplayerRepository
import ua.syt0r.kanji.core.multiplayer.LiveQuestionBuilder
import ua.syt0r.kanji.core.multiplayer.LiveSubMode
import ua.syt0r.kanji.core.multiplayer.LiveTestSetupConfig
import ua.syt0r.kanji.core.multiplayer.LiveVocabPromptMode
import ua.syt0r.kanji.core.srs.LetterSrsManager
import ua.syt0r.kanji.core.srs.VocabSrsManager
import ua.syt0r.kanji.core.user_data.preferences.PreferencesNewCardsOrder
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeConfigurationCardsSelectorState
import ua.syt0r.kanji.presentation.screen.main.screen.practice_letter.data.LetterPromptMode
import ua.syt0r.kanji.presentation.screen.main.screen.practice_letter.data.WritingPracticeHintMode
import ua.syt0r.kanji.presentation.screen.main.screen.practice_letter.data.WritingPracticeInputMode
import ua.syt0r.kanji.presentation.screen.main.screen.practice_letter.data.resolveDifferentLetterPrompt
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.VocabQuestionMode
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.resolveDifferentVocabPrompt

enum class LiveTestSetupStage {
    DeckSelection,
    Configuration
}

data class LiveTestSetupUiState(
    val stage: LiveTestSetupStage = LiveTestSetupStage.DeckSelection,
    val isLoadingDecks: Boolean = true,
    val isLoadingConfig: Boolean = false,
    val category: LiveCategory = LiveCategory.Letters,
    val generalDecks: List<LiveDeckOption> = emptyList(),
    val grammarDecks: List<LiveDeckOption> = emptyList(),
    val cultureDecks: List<LiveDeckOption> = emptyList(),
    val letterDecks: List<LiveDeckOption> = emptyList(),
    val vocabDecks: List<LiveDeckOption> = emptyList(),
    val selectedDeckIds: Set<Long> = emptySet(),
    val subMode: LiveSubMode = LiveSubMode.Writing,
    val previewItems: List<String> = emptyList(),
    val selectorState: PracticeConfigurationCardsSelectorState? = null,
    // Native Letters & Writing options
    val letterQuestionMode: MutableState<LetterPromptMode> = mutableStateOf(LetterPromptMode.Meaning),
    val letterAnswerMode: MutableState<LetterPromptMode> = mutableStateOf(LetterPromptMode.Character),
    val hintMode: MutableState<WritingPracticeHintMode> = mutableStateOf(WritingPracticeHintMode.OnlyNew),
    val inputMode: MutableState<WritingPracticeInputMode> = mutableStateOf(WritingPracticeInputMode.Stroke),
    val useRomajiForKanaWords: MutableState<Boolean> = mutableStateOf(false),
    val noTranslationsLayout: MutableState<Boolean> = mutableStateOf(false),
    val leftHandedMode: MutableState<Boolean> = mutableStateOf(false),
    val altStrokeEvaluatorEnabled: MutableState<Boolean> = mutableStateOf(false),
    val showMeaning: MutableState<Boolean> = mutableStateOf(false),
    // Native Vocab options
    val vocabQuestionMode: MutableState<VocabQuestionMode> = mutableStateOf(VocabQuestionMode.Meaning),
    val vocabAnswerMode: MutableState<VocabQuestionMode> = mutableStateOf(VocabQuestionMode.Word),
    val showKanaReading: MutableState<Boolean> = mutableStateOf(true),
    // Multiplayer Settings popup
    val showMultiplayerDialog: Boolean = false,
    val timerSeconds: Int = 20,
    val roomNameDraft: String = "Live Practice Room",
    val hostNicknameDraft: String = "Host",
    val isCreating: Boolean = false,
    val errorMessage: String? = null
) {
    fun decksFor(cat: LiveCategory): List<LiveDeckOption> = when (cat) {
        LiveCategory.General -> generalDecks
        LiveCategory.Grammar -> grammarDecks
        LiveCategory.Culture -> cultureDecks
        LiveCategory.Letters -> letterDecks
        LiveCategory.Vocab -> vocabDecks
    }

    val availableCategories: List<LiveCategory>
        get() = listOf(
            LiveCategory.General,
            LiveCategory.Grammar,
            LiveCategory.Culture,
            LiveCategory.Letters,
            LiveCategory.Vocab
        ).filter { decksFor(it).isNotEmpty() }

    val activeDecks: List<LiveDeckOption>
        get() = decksFor(category)

    val availableSubModes: List<LiveSubMode>
        get() = when (category) {
            LiveCategory.Letters -> listOf(
                LiveSubMode.Writing,
                LiveSubMode.Reading,
                LiveSubMode.Picker,
                LiveSubMode.Flashcard
            )
            LiveCategory.Vocab -> listOf(
                LiveSubMode.Flashcard,
                LiveSubMode.Picker,
                LiveSubMode.Writing
            )
            LiveCategory.General,
            LiveCategory.Grammar,
            LiveCategory.Culture -> listOf(LiveSubMode.Picker)
        }

    val selectedCountLabel: Int
        get() = activeDecks.filter { it.id in selectedDeckIds }.sumOf { it.itemCount }

    val canProceedToConfig: Boolean
        get() = selectedDeckIds.isNotEmpty() && selectedCountLabel > 0 && !isLoadingConfig

    val canStartSetup: Boolean
        get() = selectedDeckIds.isNotEmpty() && selectedCountLabel > 0 && !isCreating
}

class LiveTestSetupViewModel(
    private val viewModelScope: CoroutineScope,
    private val questionBuilder: LiveQuestionBuilder,
    private val repository: LiveMultiplayerRepository,
    private val letterSrsManager: LetterSrsManager,
    private val vocabSrsManager: VocabSrsManager
) {

    private val _state = MutableStateFlow(LiveTestSetupUiState())
    val state: StateFlow<LiveTestSetupUiState> = _state

    init {
        loadDecks()
    }

    fun loadDecks() {
        viewModelScope.launch {
            _state.value = _state.value.copy(isLoadingDecks = true)
            val general = runCatching {
                withContext(Dispatchers.IO) {
                    questionBuilder.getLearnDeckOptions(ua.syt0r.kanji.core.learn.LearnContentType.General)
                }
            }.getOrDefault(emptyList())
            val grammar = runCatching {
                withContext(Dispatchers.IO) {
                    questionBuilder.getLearnDeckOptions(ua.syt0r.kanji.core.learn.LearnContentType.Grammar)
                }
            }.getOrDefault(emptyList())
            val culture = runCatching {
                withContext(Dispatchers.IO) {
                    questionBuilder.getLearnDeckOptions(ua.syt0r.kanji.core.learn.LearnContentType.Culture)
                }
            }.getOrDefault(emptyList())
            val letters = runCatching {
                withContext(Dispatchers.IO) { questionBuilder.getLetterDeckOptions() }
            }.getOrDefault(emptyList())
            val vocab = runCatching {
                withContext(Dispatchers.IO) { questionBuilder.getVocabDeckOptions() }
            }.getOrDefault(emptyList())
            val savedName = runCatching { repository.getSavedDisplayName() }.getOrDefault("")
            val current = _state.value
            val updated = current.copy(
                isLoadingDecks = false,
                generalDecks = general,
                grammarDecks = grammar,
                cultureDecks = culture,
                letterDecks = letters,
                vocabDecks = vocab,
                hostNicknameDraft = savedName.ifBlank { "Host" }
            )
            val available = updated.availableCategories
            val initialCategory = if (current.category in available) {
                current.category
            } else {
                available.firstOrNull() ?: LiveCategory.Letters
            }
            val initialDecks = updated.decksFor(initialCategory)
            val initialSubMode = defaultSubModeFor(initialCategory)
            val defaultSelected = if (current.selectedDeckIds.isEmpty() && initialDecks.isNotEmpty()) {
                setOf(initialDecks.first().id)
            } else {
                current.selectedDeckIds.filter { id -> initialDecks.any { it.id == id } }.toSet()
                    .ifEmpty { initialDecks.firstOrNull()?.let { setOf(it.id) } ?: emptySet() }
            }

            _state.value = updated.copy(
                category = initialCategory,
                subMode = initialSubMode,
                selectedDeckIds = defaultSelected
            )
        }
    }

    private fun defaultSubModeFor(category: LiveCategory): LiveSubMode = when (category) {
        LiveCategory.Letters -> LiveSubMode.Writing
        LiveCategory.Vocab -> LiveSubMode.Flashcard
        LiveCategory.General,
        LiveCategory.Grammar,
        LiveCategory.Culture -> LiveSubMode.Picker
    }

    fun selectCategory(category: LiveCategory) {
        val current = _state.value
        if (current.category == category) return
        val nextDecks = current.decksFor(category)
        val nextSubMode = defaultSubModeFor(category)
        reconcilePromptsForMode(current, category, nextSubMode)
        _state.value = current.copy(
            category = category,
            selectedDeckIds = nextDecks.firstOrNull()?.let { setOf(it.id) } ?: emptySet(),
            subMode = nextSubMode,
            errorMessage = null
        )
    }

    fun toggleDeck(deckId: Long) {
        val current = _state.value
        val next = if (deckId in current.selectedDeckIds) {
            current.selectedDeckIds - deckId
        } else {
            current.selectedDeckIds + deckId
        }
        _state.value = current.copy(selectedDeckIds = next, errorMessage = null)
    }

    fun selectAllDecks() {
        val current = _state.value
        _state.value = current.copy(
            selectedDeckIds = current.activeDecks.map { it.id }.toSet(),
            errorMessage = null
        )
    }

    fun clearAllDecks() {
        _state.value = _state.value.copy(selectedDeckIds = emptySet(), errorMessage = null)
    }

    fun selectSubMode(subMode: LiveSubMode) {
        val current = _state.value
        reconcilePromptsForMode(current, current.category, subMode)
        _state.value = current.copy(subMode = subMode, errorMessage = null)
    }

    private fun reconcilePromptsForMode(
        state: LiveTestSetupUiState,
        category: LiveCategory,
        subMode: LiveSubMode
    ) {
        when (category) {
            LiveCategory.Letters -> {
                if (state.letterQuestionMode.value == state.letterAnswerMode.value) {
                    state.letterAnswerMode.value = resolveDifferentLetterPrompt(
                        selected = state.letterQuestionMode.value,
                        other = state.letterAnswerMode.value
                    )
                }
            }

            LiveCategory.Vocab -> {
                if (state.vocabQuestionMode.value == state.vocabAnswerMode.value) {
                    state.vocabAnswerMode.value = resolveDifferentVocabPrompt(
                        selected = state.vocabQuestionMode.value,
                        other = state.vocabAnswerMode.value
                    )
                }
            }

            LiveCategory.General,
            LiveCategory.Grammar,
            LiveCategory.Culture -> Unit
        }
    }

    fun enterConfiguration() {
        val current = _state.value
        if (!current.canProceedToConfig) return
        val deckIds = current.selectedDeckIds.toList()
        _state.value = current.copy(
            stage = LiveTestSetupStage.Configuration,
            isLoadingConfig = true,
            errorMessage = null
        )
        viewModelScope.launch {
            val items = withContext(Dispatchers.IO) {
                when (current.category) {
                    LiveCategory.Letters -> questionBuilder.getLetterPreviewCharacters(deckIds)
                    LiveCategory.Vocab -> questionBuilder.getVocabPreviewWords(deckIds)
                    LiveCategory.General,
                    LiveCategory.Grammar,
                    LiveCategory.Culture -> questionBuilder.getLearnPreviewTitles(deckIds)
                }
            }
            val selector = PracticeConfigurationCardsSelectorState(
                cardsCount = items.size.coerceAtLeast(1),
                shuffle = mutableStateOf(true),
                newCardsOrder = mutableStateOf(PreferencesNewCardsOrder.Mixed)
            )
            _state.value = _state.value.copy(
                isLoadingConfig = false,
                previewItems = items,
                selectorState = selector
            )
        }
    }

    fun backToDeckSelection() {
        _state.value = _state.value.copy(
            stage = LiveTestSetupStage.DeckSelection,
            isLoadingConfig = false,
            showMultiplayerDialog = false,
            errorMessage = null
        )
    }

    fun openMultiplayerDialog() {
        _state.value = _state.value.copy(
            showMultiplayerDialog = true,
            errorMessage = null
        )
    }

    fun dismissMultiplayerDialog() {
        if (_state.value.isCreating) return
        _state.value = _state.value.copy(
            showMultiplayerDialog = false,
            errorMessage = null
        )
    }

    fun selectTimerSeconds(seconds: Int) {
        _state.value = _state.value.copy(timerSeconds = seconds)
    }

    fun updateRoomName(name: String) {
        _state.value = _state.value.copy(roomNameDraft = name.take(40), errorMessage = null)
    }

    fun updateHostNickname(name: String) {
        _state.value = _state.value.copy(hostNicknameDraft = name.take(24), errorMessage = null)
    }

    fun createRoom(
        onCreated: (roomId: String, code: String, participantId: String?) -> Unit
    ) {
        val current = _state.value
        if (!current.canStartSetup) return

        val questionCount = current.selectorState?.selectedCountIntState?.value
            ?: current.selectedCountLabel.coerceIn(1, 30)
        val shuffle = current.selectorState?.shuffle?.value ?: true
        val vocabPrompt = current.vocabQuestionMode.value.toLiveMode()
        val vocabAnswer = current.vocabAnswerMode.value.toLiveMode()
        val letterPrompt = current.letterQuestionMode.value.toLiveMode()
        val letterAnswer = current.letterAnswerMode.value.toLiveMode()

        _state.value = current.copy(isCreating = true, errorMessage = null)
        viewModelScope.launch {
            val config = LiveTestSetupConfig(
                roomName = current.roomNameDraft.trim().ifBlank { "Live Practice Room" },
                category = current.category,
                deckIds = current.selectedDeckIds.toList(),
                subMode = current.subMode,
                questionCount = questionCount,
                timerSeconds = current.timerSeconds,
                vocabPromptMode = vocabPrompt,
                vocabAnswerMode = vocabAnswer,
                letterQuestionMode = letterPrompt,
                letterAnswerMode = letterAnswer,
                shuffle = shuffle,
                useRomajiForKanaWords = current.useRomajiForKanaWords.value,
                showMeaning = current.showMeaning.value,
                showKanaReading = current.showKanaReading.value,
                noTranslationsLayout = current.noTranslationsLayout.value
            )

            val questions = runCatching {
                withContext(Dispatchers.IO) { questionBuilder.buildQuestions(config) }
            }.getOrElse {
                _state.value = _state.value.copy(
                    isCreating = false,
                    errorMessage = it.message ?: "Failed to build questions"
                )
                return@launch
            }

            if (questions.isEmpty()) {
                _state.value = _state.value.copy(
                    isCreating = false,
                    errorMessage = "No eligible questions found in selected decks."
                )
                return@launch
            }

            repository.createRoom(
                config = config,
                questions = questions,
                hostPlays = false,
                hostNickname = current.hostNicknameDraft.trim().ifBlank { "Host" }
            ).onSuccess { result ->
                _state.value = _state.value.copy(
                    isCreating = false,
                    showMultiplayerDialog = false
                )
                onCreated(result.room.id, result.room.code, result.participant?.id)
            }.onFailure { err ->
                _state.value = _state.value.copy(
                    isCreating = false,
                    errorMessage = err.message ?: "Could not create live room"
                )
            }
        }
    }

    private fun VocabQuestionMode.toLiveMode(): LiveVocabPromptMode = when (this) {
        VocabQuestionMode.Word -> LiveVocabPromptMode.Word
        VocabQuestionMode.Kana -> LiveVocabPromptMode.Kana
        VocabQuestionMode.Romaji -> LiveVocabPromptMode.Romaji
        VocabQuestionMode.Meaning -> LiveVocabPromptMode.Meaning
    }

    private fun LetterPromptMode.toLiveMode(): LiveLetterPromptMode = when (this) {
        LetterPromptMode.Character -> LiveLetterPromptMode.Character
        LetterPromptMode.Reading -> LiveLetterPromptMode.Reading
        LetterPromptMode.Romaji -> LiveLetterPromptMode.Romaji
        LetterPromptMode.Meaning -> LiveLetterPromptMode.Meaning
    }

}
