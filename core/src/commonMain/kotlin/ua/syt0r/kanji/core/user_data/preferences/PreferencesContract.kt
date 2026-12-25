package ua.syt0r.kanji.core.user_data.preferences

import kotlinx.datetime.Instant
import kotlinx.datetime.LocalTime
import kotlinx.serialization.Serializable
import ua.syt0r.kanji.core.streak.DailyStreakData
import ua.syt0r.kanji.core.suspended_property.SuspendedProperty


interface PreferencesContract {

    interface AppPreferences {

        val refreshToken: SuspendedProperty<String?>
        val idToken: SuspendedProperty<String?>
        val userInfo: SuspendedProperty<PreferencesUserInfo?>
        val subscriptionAlert: SuspendedProperty<String?>

        val localDataId: SuspendedProperty<String>
        val localDataTimestamp: SuspendedProperty<Instant?>
        val lastSyncedDataInfo: SuspendedProperty<PreferencesSyncDataInfo?>

        val analyticsEnabled: SuspendedProperty<Boolean>

        val practiceType: SuspendedProperty<PreferencesLetterPracticeType>
        val filterNew: SuspendedProperty<Boolean>
        val filterDue: SuspendedProperty<Boolean>
        val filterDone: SuspendedProperty<Boolean>
        val sortOption: SuspendedProperty<PreferencesLetterSortOption>

        val isSortDescending: SuspendedProperty<Boolean>

        val practicePreviewLayout: SuspendedProperty<PreferencesDeckDetailsLetterLayout>

        val kanaGroupsEnabled: SuspendedProperty<Boolean>

        val theme: SuspendedProperty<PreferencesTheme>
        val themePalette: SuspendedProperty<PreferencesThemePalette>

        val dailyLimitEnabled: SuspendedProperty<Boolean>
        val dailyLimitConfigurationJson: SuspendedProperty<String>

        val reminderEnabled: SuspendedProperty<Boolean>
        val reminderTime: SuspendedProperty<LocalTime>

        val defaultHomeTab: SuspendedProperty<PreferencesDefaultHomeTab>

        val lastAppVersionWhenChangesDialogShown: SuspendedProperty<String>
        val tutorialSeen: SuspendedProperty<Boolean>
        val generalDashboardStudyTargets: SuspendedProperty<Map<String, Boolean>>

        val letterDashboardPracticeType: SuspendedProperty<PreferencesLetterPracticeType>
        val letterDashboardSortByTime: SuspendedProperty<Boolean>

        val vocabDashboardPracticeType: SuspendedProperty<PreferencesVocabPracticeType>
        val vocabDashboardSortByTime: SuspendedProperty<Boolean>

        val grammarDashboardSortByTime: SuspendedProperty<Boolean>
        val grammarGeminiApiKey: SuspendedProperty<String>
        val geminiApiUsageJson: SuspendedProperty<String>
        val learnFuriganaEnabled: SuspendedProperty<Boolean>
        val referenceTranslationHistoryJson: SuspendedProperty<String>
        val customVocabDetailsJson: SuspendedProperty<String>

        val dailyResetTime: SuspendedProperty<LocalTime>
        val contentLanguage: SuspendedProperty<PreferencesContentLanguage>
        val uiLanguage: SuspendedProperty<PreferencesUiLanguage>
        val dailyStreak: SuspendedProperty<DailyStreakData>

        val textAnalysisProvider: SuspendedProperty<PreferencesTextAnalysisProvider>
        val textAnalysisGeminiApiKey: SuspendedProperty<String>

        val customSupabaseUrl: SuspendedProperty<String>
        val customSupabaseAnonKey: SuspendedProperty<String>
        val customGoogleWebClientId: SuspendedProperty<String>

        val supabaseAccessToken: SuspendedProperty<String?>
        val supabaseRefreshToken: SuspendedProperty<String?>
        val supabaseUserEmail: SuspendedProperty<String?>
        val supabaseUserId: SuspendedProperty<String?>
        val supabaseLastSyncTimestamp: SuspendedProperty<Long?>

        val speakPracticeSecondsToday: SuspendedProperty<Int>
        val speakPracticeDate: SuspendedProperty<String>

        val userDisplayName: SuspendedProperty<String>
        val deckOrganizationJson: SuspendedProperty<String>
        val pinnedTestHistoryRoomId: SuspendedProperty<String>
    }

    interface PracticePreferences {

        val shuffle: SuspendedProperty<Boolean>
        val newCardsOrder: SuspendedProperty<PreferencesNewCardsOrder>

        val noTranslationLayout: SuspendedProperty<Boolean>
        val leftHandMode: SuspendedProperty<Boolean>
        val altStrokeEvaluator: SuspendedProperty<Boolean>

        val highlightRadicals: SuspendedProperty<Boolean>
        val kanaAutoPlay: SuspendedProperty<Boolean>

        val writingInputMethod: SuspendedProperty<PreferencesLetterPracticeWritingInputMode>
        val writingRomajiInsteadOfKanaWords: SuspendedProperty<Boolean>

        val readingRomajiFuriganaForKanaWords: SuspendedProperty<Boolean>

        val vocabFlashcardMeaningInFront: SuspendedProperty<Boolean>
        val vocabFlashcardQuestionMode: SuspendedProperty<PreferencesVocabQuestionMode>
        val vocabFlashcardAnswerMode: SuspendedProperty<PreferencesVocabQuestionMode>
        val vocabReadingPickerShowMeaning: SuspendedProperty<Boolean>
        val vocabReadingPickerQuestionMode: SuspendedProperty<PreferencesVocabQuestionMode>
        val vocabReadingPickerAnswerMode: SuspendedProperty<PreferencesVocabQuestionMode>
        val vocabWritingQuestionMode: SuspendedProperty<PreferencesVocabQuestionMode>
        val vocabWritingAnswerMode: SuspendedProperty<PreferencesVocabQuestionMode>
        val letterReadingPickerShowMeaning: SuspendedProperty<Boolean>
        val letterWritingQuestionMode: SuspendedProperty<PreferencesLetterPromptMode>
        val letterWritingAnswerMode: SuspendedProperty<PreferencesLetterPromptMode>
        val letterReadingQuestionMode: SuspendedProperty<PreferencesLetterPromptMode>
        val letterReadingAnswerMode: SuspendedProperty<PreferencesLetterPromptMode>
        val letterReadingPickerQuestionMode: SuspendedProperty<PreferencesLetterPromptMode>
        val letterReadingPickerAnswerMode: SuspendedProperty<PreferencesLetterPromptMode>
        val vocabWritingShowKanaReading: SuspendedProperty<Boolean>
        val vocabWritingHintMode: SuspendedProperty<PreferencesWritingHintMode>

        val vocabFlashcardCleanMode: SuspendedProperty<Boolean>
        val vocabReadingPickerCleanMode: SuspendedProperty<Boolean>
        val vocabWritingCleanMode: SuspendedProperty<Boolean>

        val vocabFlashcardShareModes: SuspendedProperty<Set<String>>
        val vocabReadingPickerShareModes: SuspendedProperty<Set<String>>
        val vocabWritingShareModes: SuspendedProperty<Set<String>>
        val letterWritingShareModes: SuspendedProperty<Set<String>>
        val letterReadingShareModes: SuspendedProperty<Set<String>>
        val letterReadingPickerShareModes: SuspendedProperty<Set<String>>

    }

}

enum class PreferencesNewCardsOrder { First, Last, Mixed }
enum class PreferencesLetterPracticeType { Writing, Reading, ReadingPicker }
enum class PreferencesLetterSortOption { AddOrder, Frequency, Name, ReviewTime }
enum class PreferencesDeckDetailsLetterLayout { Character, Groups }
enum class PreferencesTheme { System, Light, Dark, Amoled }
enum class PreferencesThemePalette { Shu, Sumi, Matcha, Sakura, Ai, Suna }
enum class PreferencesLetterPracticeWritingInputMode { Stroke, Character }
enum class PreferencesWritingHintMode { OnlyNew, All, None }
enum class PreferencesVocabPracticeType { Flashcard, ReadingPicker, Writing }
enum class PreferencesVocabQuestionMode { Kana, Romaji, Meaning, Word }
enum class PreferencesLetterPromptMode { Character, Reading, Romaji, Meaning }
enum class PreferencesDefaultHomeTab { GeneralDashboard, Grammar, Memorize, Speak }
enum class PreferencesContentLanguage { English, Indonesian }
enum class PreferencesUiLanguage { System, English, Indonesian }
enum class PreferencesTextAnalysisProvider { Automatic, Gemini }

@Serializable
data class PreferencesSyncDataInfo(
    val dataId: String,
    val dataVersion: Long,
    val dataTimestamp: Long?
)


@Serializable
data class PreferencesUserInfo(
    val email: String,
    val subscriptionEnabled: Boolean,
    val subscriptionDue: Long?
)
