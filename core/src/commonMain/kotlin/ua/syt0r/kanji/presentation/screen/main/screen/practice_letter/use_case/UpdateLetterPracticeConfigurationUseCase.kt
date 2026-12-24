package ua.syt0r.kanji.presentation.screen.main.screen.practice_letter.use_case

import ua.syt0r.kanji.core.user_data.preferences.PreferencesContract
import ua.syt0r.kanji.presentation.screen.main.screen.practice_letter.data.LetterPracticeConfiguration

interface UpdateLetterPracticeConfigurationUseCase {
    suspend operator fun invoke(configuration: LetterPracticeConfiguration)
}

class DefaultUpdateLetterPracticeConfigurationUseCase(
    private val practicePreferences: PreferencesContract.PracticePreferences
) : UpdateLetterPracticeConfigurationUseCase {

    override suspend fun invoke(
        configuration: LetterPracticeConfiguration
    ) = practicePreferences.run {
        shuffle.set(configuration.selectorState.shuffle.value)
        newCardsOrder.set(configuration.selectorState.newCardsOrder.value)

        when (configuration) {
            is LetterPracticeConfiguration.Writing -> {
                letterWritingQuestionMode.set(configuration.questionMode.value.prefType)
                letterWritingAnswerMode.set(configuration.answerMode.value.prefType)
                noTranslationLayout.set(configuration.noTranslationsLayout.value)
                leftHandMode.set(configuration.leftHandedMode.value)
                writingRomajiInsteadOfKanaWords.set(configuration.useRomajiForKanaWords.value)
                writingInputMethod.set(configuration.inputMode.value.repoType)
                altStrokeEvaluator.set(configuration.altStrokeEvaluatorEnabled.value)
                letterWritingShareModes.set(configuration.shareModes.value)
            }

            is LetterPracticeConfiguration.Reading -> {
                letterReadingQuestionMode.set(configuration.questionMode.value.prefType)
                letterReadingAnswerMode.set(configuration.answerMode.value.prefType)
                readingRomajiFuriganaForKanaWords.set(configuration.useRomajiForKanaWords.value)
                letterReadingShareModes.set(configuration.shareModes.value)
            }

            is LetterPracticeConfiguration.ReadingPicker -> {
                letterReadingPickerQuestionMode.set(configuration.questionMode.value.prefType)
                letterReadingPickerAnswerMode.set(configuration.answerMode.value.prefType)
                letterReadingPickerShowMeaning.set(configuration.showMeaning.value)
                readingRomajiFuriganaForKanaWords.set(configuration.useRomajiForKanaWords.value)
                letterReadingPickerShareModes.set(configuration.shareModes.value)
            }
        }
    }
}