package ua.syt0r.kanji.presentation.screen.main.screen.info

import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ua.syt0r.kanji.core.NetworkClients
import ua.syt0r.kanji.core.analytics.AnalyticsManager
import ua.syt0r.kanji.core.app_data.AppDataRepository
import ua.syt0r.kanji.core.japanese.isKanji
import ua.syt0r.kanji.core.jisho.CustomVocabDetailsStore
import ua.syt0r.kanji.core.jisho.JishoWordEntry
import ua.syt0r.kanji.core.user_data.preferences.PreferencesContract
import ua.syt0r.kanji.presentation.screen.main.screen.info.InfoScreenContract.ScreenState
import ua.syt0r.kanji.presentation.screen.main.screen.info.use_case.InfoLoadVocabStateUseCase

class InfoScreenViewModel(
    private val viewModelScope: CoroutineScope,
    private val screenData: InfoScreenData,
    private val loadLetterStateUseCase: InfoScreenContract.LoadLetterStateUseCase,
    private val loadVocabStateUseCase: InfoScreenContract.LoadVocabStateUseCase,
    private val analyticsManager: AnalyticsManager,
    private val appDataRepository: AppDataRepository,
    private val appPreferences: PreferencesContract.AppPreferences,
    private val networkClients: NetworkClients
) : InfoScreenContract.ViewModel {

    override val state = mutableStateOf<ScreenState>(ScreenState.Loading)
    override val addingJishoSlug = mutableStateOf<String?>(null)
    override val jishoSaveNotice = mutableStateOf<String?>(null)

    init {
        viewModelScope.launch {
            state.value = withContext(Dispatchers.IO) { screenData.toState() }
        }
    }

    override fun clearJishoSaveNotice() {
        jishoSaveNotice.value = null
    }

    override fun addJishoEntryToDetail(entry: JishoWordEntry, onSaved: () -> Unit) {
        if (addingJishoSlug.value != null) return
        val vocabLookup = when (val data = screenData) {
            is InfoScreenData.Vocab -> data.kanjiReading to data.kanaReading
            is InfoScreenData.Letter -> {
                val asVocab = data.asVocabData()
                asVocab.kanjiReading to asVocab.kanaReading
            }
        }
        viewModelScope.launch {
            addingJishoSlug.value = entry.slug
            runCatching {
                val result = CustomVocabDetailsStore.saveTranslatedFromJisho(
                    lookupKanji = vocabLookup.first,
                    lookupKana = vocabLookup.second,
                    jishoEntry = entry,
                    networkClients = networkClients,
                    appPreferences = appPreferences
                )
                val loadedState = withContext(Dispatchers.IO) {
                    InfoLoadVocabStateUseCase.buildCustomVocabState(
                        entry = result.entry,
                        appDataRepository = appDataRepository,
                        coroutineScope = viewModelScope
                    )
                }
                state.value = loadedState
                jishoSaveNotice.value = result.noticeMessage
                onSaved()
            }.onFailure { err ->
                jishoSaveNotice.value = err.message ?: "Failed to save vocab detail"
            }
            addingJishoSlug.value = null
        }
    }

    private suspend fun InfoScreenData.toState(): ScreenState {
        return when (this) {
            is InfoScreenData.Letter -> {
                if (letter.length == 1) {
                    reportLetter(letter)
                    loadLetterStateUseCase(letter, viewModelScope)
                } else {
                    loadVocabStateUseCase(asVocabData(), viewModelScope)
                }
            }

            is InfoScreenData.Vocab -> {
                loadVocabStateUseCase(this, viewModelScope)
            }
        }
    }

    private fun InfoScreenData.Letter.asVocabData(): InfoScreenData.Vocab {
        val kanjiReading: String?
        val kanaReading: String?

        when {
            letter.any { it.isKanji() } -> {
                kanjiReading = letter
                kanaReading = null
            }

            else -> {
                kanjiReading = null
                kanaReading = letter
            }
        }

        return InfoScreenData.Vocab(
            id = null,
            kanjiReading = kanjiReading,
            kanaReading = kanaReading
        )
    }

    private fun reportLetter(letter: String) {
        analyticsManager.sendEvent("kanji_info_open") { put("character", letter) }
    }

}
