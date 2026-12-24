package ua.syt0r.kanji.presentation.screen.main.screen.practice_letter.data

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Path
import kotlinx.serialization.Serializable
import ua.syt0r.kanji.core.app_data.data.CharacterRadical
import ua.syt0r.kanji.core.app_data.data.JapaneseWord
import ua.syt0r.kanji.core.japanese.CharacterClassification
import ua.syt0r.kanji.core.japanese.KanaReading
import ua.syt0r.kanji.core.user_data.preferences.PreferencesLetterPracticeWritingInputMode
import ua.syt0r.kanji.core.user_data.preferences.PreferencesLetterPromptMode
import ua.syt0r.kanji.presentation.common.Paginateable
import ua.syt0r.kanji.presentation.common.ScreenLetterPracticeType
import ua.syt0r.kanji.presentation.common.resources.string.StringResolveScope
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.CharacterWriterState
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.DisplayableEnum
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeAnswers
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeConfigurationCard
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeConfigurationCardsSelectorState
import ua.syt0r.kanji.presentation.screen.main.screen.practice_letter.use_case.LetterPracticeCardConfigurationData
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.SelectedReadingAnswer

@Serializable
data class LetterPracticeScreenConfiguration(
    val practiceType: ScreenLetterPracticeType,
    val cards: List<Card>,
    val deckTitle: String = "",
    val creatorName: String = "",
    val isShared: Boolean = false
) {

    @Serializable
    data class Card(
        val letter: String,
        val deckId: Long
    ) : PracticeConfigurationCard

}

enum class LetterPromptMode(
    override val titleResolver: StringResolveScope<String>,
    val prefType: PreferencesLetterPromptMode
) : DisplayableEnum {
    Character({ letterPractice.promptCharacter }, PreferencesLetterPromptMode.Character),
    Reading({ letterPractice.promptReading }, PreferencesLetterPromptMode.Reading),
    Romaji({ letterPractice.promptRomaji }, PreferencesLetterPromptMode.Romaji),
    Meaning({ letterPractice.promptMeaning }, PreferencesLetterPromptMode.Meaning);

    companion object {
        fun from(prefType: PreferencesLetterPromptMode): LetterPromptMode =
            entries.first { it.prefType == prefType }
    }
}

fun resolveDifferentLetterPrompt(
    selected: LetterPromptMode,
    other: LetterPromptMode,
    allowedOther: List<LetterPromptMode> = LetterPromptMode.entries
): LetterPromptMode {
    if (selected != other && other in allowedOther) return other
    return allowedOther.firstOrNull { it != selected } ?: allowedOther.first()
}

sealed interface LetterPracticeConfiguration {

    val practiceType: ScreenLetterPracticeType
    val selectorState: PracticeConfigurationCardsSelectorState
    val unfilteredResultCardsList: State<List<LetterPracticeCardConfigurationData>>
    val shareModes: MutableState<Set<String>>

    data class Writing(
        override val selectorState: PracticeConfigurationCardsSelectorState,
        override val unfilteredResultCardsList: State<List<LetterPracticeCardConfigurationData>>,
        val questionMode: MutableState<LetterPromptMode>,
        val answerMode: MutableState<LetterPromptMode>,
        val hintMode: MutableState<WritingPracticeHintMode>,
        val inputMode: MutableState<WritingPracticeInputMode>,
        val useRomajiForKanaWords: MutableState<Boolean>,
        val noTranslationsLayout: MutableState<Boolean>,
        val leftHandedMode: MutableState<Boolean>,
        val altStrokeEvaluatorEnabled: MutableState<Boolean>,
        override val shareModes: MutableState<Set<String>>
    ) : LetterPracticeConfiguration {
        override val practiceType: ScreenLetterPracticeType = ScreenLetterPracticeType.Writing
    }

    data class Reading(
        override val selectorState: PracticeConfigurationCardsSelectorState,
        override val unfilteredResultCardsList: State<List<LetterPracticeCardConfigurationData>>,
        val questionMode: MutableState<LetterPromptMode>,
        val answerMode: MutableState<LetterPromptMode>,
        val useRomajiForKanaWords: MutableState<Boolean>,
        override val shareModes: MutableState<Set<String>>
    ) : LetterPracticeConfiguration {
        override val practiceType: ScreenLetterPracticeType = ScreenLetterPracticeType.Reading
    }

    data class ReadingPicker(
        override val selectorState: PracticeConfigurationCardsSelectorState,
        override val unfilteredResultCardsList: State<List<LetterPracticeCardConfigurationData>>,
        val questionMode: MutableState<LetterPromptMode>,
        val answerMode: MutableState<LetterPromptMode>,
        val showMeaning: MutableState<Boolean>,
        val useRomajiForKanaWords: MutableState<Boolean>,
        override val shareModes: MutableState<Set<String>>
    ) : LetterPracticeConfiguration {
        override val practiceType: ScreenLetterPracticeType = ScreenLetterPracticeType.ReadingPicker
    }

}

sealed interface LetterPracticeLayoutConfiguration {

    val kanaAutoPlay: MutableState<Boolean>

    data class WritingLayoutConfiguration(
        val noTranslationsLayout: Boolean,
        val radicalsHighlight: MutableState<Boolean>,
        override val kanaAutoPlay: MutableState<Boolean>,
        val leftHandedMode: Boolean,
        val questionMode: LetterPromptMode = LetterPromptMode.Meaning,
        val answerMode: LetterPromptMode = LetterPromptMode.Character
    ) : LetterPracticeLayoutConfiguration

    data class ReadingLayoutConfiguration(
        override val kanaAutoPlay: MutableState<Boolean>,
        val questionMode: LetterPromptMode = LetterPromptMode.Character,
        val answerMode: LetterPromptMode = LetterPromptMode.Reading
    ) : LetterPracticeLayoutConfiguration

}


sealed interface LetterPracticeReviewState {

    val layout: LetterPracticeLayoutConfiguration
    val itemData: LetterPracticeItemData

    data class Writing(
        override val layout: LetterPracticeLayoutConfiguration.WritingLayoutConfiguration,
        override val itemData: LetterPracticeItemData.WritingData,
        val answers: PracticeAnswers,
        val studyWriterState: CharacterWriterState?,
        val reviewWriterState: CharacterWriterState
    ) : LetterPracticeReviewState {
        val isStudyMode = mutableStateOf(value = studyWriterState != null)
        val writerState: State<CharacterWriterState> = derivedStateOf {
            if (isStudyMode.value) studyWriterState!! else reviewWriterState
        }
    }

    data class Reading(
        override val layout: LetterPracticeLayoutConfiguration.ReadingLayoutConfiguration,
        override val itemData: LetterPracticeItemData.ReadingData,
        val answers: PracticeAnswers,
        val revealed: MutableState<Boolean> = mutableStateOf(false)
    ) : LetterPracticeReviewState

    data class ReadingPicker(
        override val layout: LetterPracticeLayoutConfiguration.ReadingLayoutConfiguration,
        override val itemData: LetterPracticeItemData.ReadingPickerData,
        val answers: PracticeAnswers,
        val showMeaning: Boolean,
        val selectedAnswer: MutableState<SelectedReadingAnswer?> = mutableStateOf(null)
    ) : LetterPracticeReviewState

}

enum class WritingPracticeHintMode(
    override val titleResolver: StringResolveScope<String>,
) : DisplayableEnum {
    OnlyNew(
        titleResolver = { letterPractice.hintStrokeNewOnlyMode }
    ),
    All(
        titleResolver = { letterPractice.hintStrokeAllMode }
    ),
    None(
        titleResolver = { letterPractice.hintStrokeNoneMode }
    )
}

enum class WritingPracticeInputMode(
    override val titleResolver: StringResolveScope<String>,
    val repoType: PreferencesLetterPracticeWritingInputMode
) : DisplayableEnum {
    Stroke(
        titleResolver = { letterPractice.inputModeStroke },
        repoType = PreferencesLetterPracticeWritingInputMode.Stroke
    ),
    Character(
        titleResolver = { letterPractice.inputModeCharacter },
        repoType = PreferencesLetterPracticeWritingInputMode.Character
    )
}

fun PreferencesLetterPracticeWritingInputMode.toScreenType(): WritingPracticeInputMode =
    WritingPracticeInputMode.entries.first { it.repoType == this }

interface LetterPracticeItemData {

    interface KanaData : LetterPracticeItemData {
        val kanaSystem: CharacterClassification.Kana
        val reading: KanaReading
    }

    interface KanjiData : LetterPracticeItemData {
        val radicals: List<CharacterRadical>
        val on: List<String>
        val kun: List<String>
        val meanings: List<String>
        val variants: String?
    }

    sealed interface WritingData : LetterPracticeItemData {
        val strokes: List<Path>
    }

    sealed interface ReadingData : LetterPracticeItemData

    sealed interface ReadingPickerData : LetterPracticeItemData {
        val promptText: String
        val answers: List<String>
        val correctAnswer: String
    }

    val character: String
    val examples: Paginateable<LetterPracticeExampleWord>

    data class KanaWritingData(
        override val character: String,
        override val strokes: List<Path>,
        override val examples: Paginateable<LetterPracticeExampleWord>,
        override val kanaSystem: CharacterClassification.Kana,
        override val reading: KanaReading
    ) : WritingData, KanaData

    data class KanaReadingData(
        override val character: String,
        override val examples: Paginateable<LetterPracticeExampleWord>,
        override val kanaSystem: CharacterClassification.Kana,
        override val reading: KanaReading
    ) : ReadingData, KanaData

    data class KanjiWritingData(
        override val character: String,
        override val strokes: List<Path>,
        override val examples: Paginateable<LetterPracticeExampleWord>,
        override val radicals: List<CharacterRadical>,
        override val on: List<String>,
        override val kun: List<String>,
        override val meanings: List<String>,
        override val variants: String?
    ) : WritingData, KanjiData

    data class KanjiReadingData(
        override val character: String,
        override val examples: Paginateable<LetterPracticeExampleWord>,
        override val radicals: List<CharacterRadical>,
        override val on: List<String>,
        override val kun: List<String>,
        override val meanings: List<String>,
        override val variants: String?
    ) : ReadingData, KanjiData

    data class KanaReadingPickerData(
        override val character: String,
        override val examples: Paginateable<LetterPracticeExampleWord>,
        override val kanaSystem: CharacterClassification.Kana,
        override val reading: KanaReading,
        override val promptText: String,
        override val answers: List<String>,
        override val correctAnswer: String
    ) : ReadingPickerData, KanaData

    data class KanjiReadingPickerData(
        override val character: String,
        override val examples: Paginateable<LetterPracticeExampleWord>,
        override val radicals: List<CharacterRadical>,
        override val on: List<String>,
        override val kun: List<String>,
        override val meanings: List<String>,
        override val variants: String?,
        override val promptText: String,
        override val answers: List<String>,
        override val correctAnswer: String
    ) : ReadingPickerData, KanjiData

}

data class LetterPracticeExampleWord(
    val word: JapaneseWord,
    val romaji: String?
)
