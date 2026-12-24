package ua.syt0r.kanji.core.user_data.preferences

import androidx.compose.ui.text.intl.Locale
import ua.syt0r.kanji.core.suspended_property.BooleanSuspendedPropertyType
import ua.syt0r.kanji.core.suspended_property.EnumSuspendedPropertyType.Companion.enumSuspendedPropertyType
import ua.syt0r.kanji.core.suspended_property.SuspendedProperty
import ua.syt0r.kanji.core.suspended_property.SuspendedPropertyCreatorScope
import ua.syt0r.kanji.core.suspended_property.jsonPojoSuspendedPropertyType

class PracticePreferences(
    suspendedPropertyCreatorScope: SuspendedPropertyCreatorScope,
    private val isSystemLanguageJapanese: Boolean = Locale.current.language == "ja"
) : PreferencesContract.PracticePreferences,
    SuspendedPropertyCreatorScope by suspendedPropertyCreatorScope {

    override val shuffle: SuspendedProperty<Boolean> = createProperty(
        type = BooleanSuspendedPropertyType,
        key = "shuffle",
        initialValue = { true }
    )

    override val newCardsOrder: SuspendedProperty<PreferencesNewCardsOrder> = createProperty(
        type = enumSuspendedPropertyType<PreferencesNewCardsOrder>(),
        key = "new_cards_order",
        initialValue = { PreferencesNewCardsOrder.First }
    )

    override val noTranslationLayout: SuspendedProperty<Boolean> = createProperty(
        type = BooleanSuspendedPropertyType,
        key = "no_trans_layout_enabled",
        initialValue = { isSystemLanguageJapanese }
    )

    override val leftHandMode: SuspendedProperty<Boolean> = createProperty(
        type = BooleanSuspendedPropertyType,
        key = "left_handed_mode",
        initialValue = { false }
    )

    override val altStrokeEvaluator: SuspendedProperty<Boolean> = createProperty(
        type = BooleanSuspendedPropertyType,
        key = "use_alt_stroke_evaluator",
        initialValue = { false }
    )

    override val kanaAutoPlay: SuspendedProperty<Boolean> = createProperty(
        type = BooleanSuspendedPropertyType,
        key = "practice_kana_auto_play",
        initialValue = { true }
    )

    override val highlightRadicals: SuspendedProperty<Boolean> = createProperty(
        type = BooleanSuspendedPropertyType,
        key = "highlight_radicals",
        initialValue = { true }
    )

    override val writingInputMethod = createProperty(
        type = enumSuspendedPropertyType<PreferencesLetterPracticeWritingInputMode>(),
        key = "writing_input_method",
        initialValue = { PreferencesLetterPracticeWritingInputMode.Stroke }
    )

    override val writingRomajiInsteadOfKanaWords: SuspendedProperty<Boolean> = createProperty(
        type = BooleanSuspendedPropertyType,
        key = "writing_kana_words_romaji",
        initialValue = { true }
    )

    override val readingRomajiFuriganaForKanaWords: SuspendedProperty<Boolean> = createProperty(
        type = BooleanSuspendedPropertyType,
        key = "reading_kana_words_romaji",
        initialValue = { true }
    )

    override val vocabFlashcardMeaningInFront: SuspendedProperty<Boolean> = createProperty(
        type = BooleanSuspendedPropertyType,
        key = "vocab_flashcard_meaning_in_front",
        initialValue = { false }
    )

    override val vocabFlashcardQuestionMode: SuspendedProperty<PreferencesVocabQuestionMode> = createProperty(
        type = enumSuspendedPropertyType<PreferencesVocabQuestionMode>(),
        key = "vocab_flashcard_question_mode",
        initialValue = { PreferencesVocabQuestionMode.Kana }
    )

    override val vocabFlashcardAnswerMode: SuspendedProperty<PreferencesVocabQuestionMode> = createProperty(
        type = enumSuspendedPropertyType<PreferencesVocabQuestionMode>(),
        key = "vocab_flashcard_answer_mode",
        initialValue = { PreferencesVocabQuestionMode.Meaning }
    )

    override val vocabReadingPickerShowMeaning: SuspendedProperty<Boolean> = createProperty(
        type = BooleanSuspendedPropertyType,
        key = "vocab_show_meaning",
        initialValue = { true }
    )

    override val vocabReadingPickerQuestionMode: SuspendedProperty<PreferencesVocabQuestionMode> = createProperty(
        type = enumSuspendedPropertyType<PreferencesVocabQuestionMode>(),
        key = "vocab_reading_picker_question_mode",
        initialValue = { PreferencesVocabQuestionMode.Kana }
    )

    override val vocabReadingPickerAnswerMode: SuspendedProperty<PreferencesVocabQuestionMode> = createProperty(
        type = enumSuspendedPropertyType<PreferencesVocabQuestionMode>(),
        key = "vocab_reading_picker_answer_mode",
        initialValue = { PreferencesVocabQuestionMode.Meaning }
    )

    override val vocabWritingQuestionMode: SuspendedProperty<PreferencesVocabQuestionMode> = createProperty(
        type = enumSuspendedPropertyType<PreferencesVocabQuestionMode>(),
        key = "vocab_writing_question_mode",
        initialValue = { PreferencesVocabQuestionMode.Meaning }
    )

    override val vocabWritingAnswerMode: SuspendedProperty<PreferencesVocabQuestionMode> = createProperty(
        type = enumSuspendedPropertyType<PreferencesVocabQuestionMode>(),
        key = "vocab_writing_answer_mode",
        initialValue = { PreferencesVocabQuestionMode.Word }
    )

    override val letterReadingPickerShowMeaning: SuspendedProperty<Boolean> = createProperty(
        type = BooleanSuspendedPropertyType,
        key = "letter_reading_picker_show_meaning",
        initialValue = { true }
    )

    override val letterWritingQuestionMode: SuspendedProperty<PreferencesLetterPromptMode> = createProperty(
        type = enumSuspendedPropertyType<PreferencesLetterPromptMode>(),
        key = "letter_writing_question_mode",
        initialValue = { PreferencesLetterPromptMode.Meaning }
    )

    override val letterWritingAnswerMode: SuspendedProperty<PreferencesLetterPromptMode> = createProperty(
        type = enumSuspendedPropertyType<PreferencesLetterPromptMode>(),
        key = "letter_writing_answer_mode",
        initialValue = { PreferencesLetterPromptMode.Character }
    )

    override val letterReadingQuestionMode: SuspendedProperty<PreferencesLetterPromptMode> = createProperty(
        type = enumSuspendedPropertyType<PreferencesLetterPromptMode>(),
        key = "letter_reading_question_mode",
        initialValue = { PreferencesLetterPromptMode.Character }
    )

    override val letterReadingAnswerMode: SuspendedProperty<PreferencesLetterPromptMode> = createProperty(
        type = enumSuspendedPropertyType<PreferencesLetterPromptMode>(),
        key = "letter_reading_answer_mode",
        initialValue = { PreferencesLetterPromptMode.Reading }
    )

    override val letterReadingPickerQuestionMode: SuspendedProperty<PreferencesLetterPromptMode> = createProperty(
        type = enumSuspendedPropertyType<PreferencesLetterPromptMode>(),
        key = "letter_reading_picker_question_mode",
        initialValue = { PreferencesLetterPromptMode.Character }
    )

    override val letterReadingPickerAnswerMode: SuspendedProperty<PreferencesLetterPromptMode> = createProperty(
        type = enumSuspendedPropertyType<PreferencesLetterPromptMode>(),
        key = "letter_reading_picker_answer_mode",
        initialValue = { PreferencesLetterPromptMode.Reading }
    )

    override val vocabWritingShowKanaReading: SuspendedProperty<Boolean> = createProperty(
        type = BooleanSuspendedPropertyType,
        key = "vocab_writing_show_kana_reading",
        initialValue = { false }
    )

    override val vocabWritingHintMode: SuspendedProperty<PreferencesWritingHintMode> = createProperty(
        type = enumSuspendedPropertyType<PreferencesWritingHintMode>(),
        key = "vocab_writing_hint_mode",
        initialValue = { PreferencesWritingHintMode.OnlyNew }
    )

    override val vocabFlashcardCleanMode: SuspendedProperty<Boolean> = createProperty(
        type = BooleanSuspendedPropertyType,
        key = "vocab_flashcard_clean_mode",
        initialValue = { false }
    )

    override val vocabReadingPickerCleanMode: SuspendedProperty<Boolean> = createProperty(
        type = BooleanSuspendedPropertyType,
        key = "vocab_reading_picker_clean_mode",
        initialValue = { false }
    )

    override val vocabWritingCleanMode: SuspendedProperty<Boolean> = createProperty(
        type = BooleanSuspendedPropertyType,
        key = "vocab_writing_clean_mode",
        initialValue = { false }
    )

    override val vocabFlashcardShareModes: SuspendedProperty<Set<String>> = createProperty(
        type = jsonPojoSuspendedPropertyType(),
        key = "vocab_flashcard_share_modes",
        initialValue = { emptySet() }
    )

    override val vocabReadingPickerShareModes: SuspendedProperty<Set<String>> = createProperty(
        type = jsonPojoSuspendedPropertyType(),
        key = "vocab_reading_picker_share_modes",
        initialValue = { emptySet() }
    )

    override val vocabWritingShareModes: SuspendedProperty<Set<String>> = createProperty(
        type = jsonPojoSuspendedPropertyType(),
        key = "vocab_writing_share_modes",
        initialValue = { emptySet() }
    )

    override val letterWritingShareModes: SuspendedProperty<Set<String>> = createProperty(
        type = jsonPojoSuspendedPropertyType(),
        key = "letter_writing_share_modes",
        initialValue = { emptySet() }
    )

    override val letterReadingShareModes: SuspendedProperty<Set<String>> = createProperty(
        type = jsonPojoSuspendedPropertyType(),
        key = "letter_reading_share_modes",
        initialValue = { emptySet() }
    )

    override val letterReadingPickerShareModes: SuspendedProperty<Set<String>> = createProperty(
        type = jsonPojoSuspendedPropertyType(),
        key = "letter_reading_picker_share_modes",
        initialValue = { emptySet() }
    )

}