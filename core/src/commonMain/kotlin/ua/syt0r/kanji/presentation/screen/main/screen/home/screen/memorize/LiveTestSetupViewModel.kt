package ua.syt0r.kanji.presentation.screen.main.screen.home.screen.memorize

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import ua.syt0r.kanji.core.multiplayer.LiveCategory
import ua.syt0r.kanji.core.multiplayer.LiveDeckOption
import ua.syt0r.kanji.core.multiplayer.LiveMultiplayerRepository
import ua.syt0r.kanji.core.multiplayer.LiveQuestionBuilder
import ua.syt0r.kanji.core.multiplayer.LiveSubMode
import ua.syt0r.kanji.core.multiplayer.LiveTestSetupConfig
import ua.syt0r.kanji.core.multiplayer.LiveVocabPromptMode
import ua.syt0r.kanji.core.srs.LetterSrsManager
import ua.syt0r.kanji.core.srs.VocabSrsManager

data class LiveTestSetupUiState(
    val isLoadingDecks: Boolean = true,
    val category: LiveCategory = LiveCategory.Letters,
    val letterDecks: List<LiveDeckOption> = emptyList(),
    val vocabDecks: List<LiveDeckOption> = emptyList(),
    val selectedDeckIds: Set<Long> = emptySet(),
    val subMode: LiveSubMode = LiveSubMode.Picker,
    val questionCount: Int = 10,
    val timerSeconds: Int = 20,
    val vocabPromptMode: LiveVocabPromptMode = LiveVocabPromptMode.Meaning,
    val roomNameDraft: String = "Live Practice Room",
    val hostNicknameDraft: String = "Host",
    val isCreating: Boolean = false,
    val errorMessage: String? = null
) {
    val activeDecks: List<LiveDeckOption>
        get() = if (category == LiveCategory.Letters) letterDecks else vocabDecks

    val selectedCountLabel: Int
        get() = activeDecks.filter { it.id in selectedDeckIds }.sumOf { it.itemCount }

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
            val letters = runCatching { questionBuilder.getLetterDeckOptions() }.getOrDefault(emptyList())
            val vocab = runCatching { questionBuilder.getVocabDeckOptions() }.getOrDefault(emptyList())
            val savedName = runCatching { repository.getSavedDisplayName() }.getOrDefault("")
            val current = _state.value
            val initialDecks = if (current.category == LiveCategory.Letters) letters else vocab
            val defaultSelected = if (current.selectedDeckIds.isEmpty() && initialDecks.isNotEmpty()) {
                setOf(initialDecks.first().id)
            } else current.selectedDeckIds

            _state.value = current.copy(
                isLoadingDecks = false,
                letterDecks = letters,
                vocabDecks = vocab,
                selectedDeckIds = defaultSelected,
                hostNicknameDraft = savedName.ifBlank { "Host" }
            )
        }
    }

    fun selectCategory(category: LiveCategory) {
        val current = _state.value
        if (current.category == category) return
        val nextDecks = if (category == LiveCategory.Letters) current.letterDecks else current.vocabDecks
        _state.value = current.copy(
            category = category,
            selectedDeckIds = nextDecks.firstOrNull()?.let { setOf(it.id) } ?: emptySet(),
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
        _state.value = _state.value.copy(subMode = subMode, errorMessage = null)
    }

    fun selectQuestionCount(count: Int) {
        _state.value = _state.value.copy(questionCount = count)
    }

    fun selectTimerSeconds(seconds: Int) {
        _state.value = _state.value.copy(timerSeconds = seconds)
    }

    fun selectVocabPromptMode(mode: LiveVocabPromptMode) {
        _state.value = _state.value.copy(vocabPromptMode = mode)
    }

    fun updateRoomName(name: String) {
        _state.value = _state.value.copy(roomNameDraft = name.take(40), errorMessage = null)
    }

    fun createRoom(
        onCreated: (roomId: String, code: String, participantId: String?) -> Unit
    ) {
        val current = _state.value
        if (!current.canStartSetup) return

        _state.value = current.copy(isCreating = true, errorMessage = null)
        viewModelScope.launch {
            val config = LiveTestSetupConfig(
                roomName = current.roomNameDraft.trim().ifBlank { "Live Practice Room" },
                category = current.category,
                deckIds = current.selectedDeckIds.toList(),
                subMode = current.subMode,
                questionCount = current.questionCount,
                timerSeconds = current.timerSeconds,
                vocabPromptMode = current.vocabPromptMode
            )

            val questions = runCatching { questionBuilder.buildQuestions(config) }
                .getOrElse {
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
                hostNickname = current.hostNicknameDraft
            ).onSuccess { result ->
                _state.value = _state.value.copy(isCreating = false)
                onCreated(result.room.id, result.room.code, result.participant?.id)
            }.onFailure { err ->
                _state.value = _state.value.copy(
                    isCreating = false,
                    errorMessage = err.message ?: "Could not create live room"
                )
            }
        }
    }

}
