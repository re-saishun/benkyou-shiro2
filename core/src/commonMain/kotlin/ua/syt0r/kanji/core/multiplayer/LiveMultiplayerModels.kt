package ua.syt0r.kanji.core.multiplayer

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
enum class LiveCategory(val apiValue: String) {
    @SerialName("general")
    General("general"),

    @SerialName("grammar")
    Grammar("grammar"),

    @SerialName("culture")
    Culture("culture"),

    @SerialName("letters")
    Letters("letters"),

    @SerialName("vocab")
    Vocab("vocab")
}

@Serializable
enum class LiveSubMode(val apiValue: String) {
    @SerialName("writing")
    Writing("writing"),

    @SerialName("reading")
    Reading("reading"),

    @SerialName("picker")
    Picker("picker"),

    @SerialName("flashcard")
    Flashcard("flashcard")
}

@Serializable
enum class LiveRoomStatus(val apiValue: String) {
    @SerialName("waiting")
    Waiting("waiting"),

    @SerialName("playing")
    Playing("playing"),

    @SerialName("leaderboard")
    Leaderboard("leaderboard"),

    @SerialName("finished")
    Finished("finished");

    companion object {
        fun fromApi(value: String): LiveRoomStatus {
            return entries.firstOrNull { it.apiValue.equals(value, ignoreCase = true) } ?: Waiting
        }
    }
}

enum class LiveVocabPromptMode(val apiValue: String) {
    Word("word"),
    Kana("kana"),
    Romaji("romaji"),
    Meaning("meaning")
}

enum class LiveLetterPromptMode(val apiValue: String) {
    Character("character"),
    Reading("reading"),
    Romaji("romaji"),
    Meaning("meaning")
}

enum class LiveRating(val apiValue: String) {
    Again("again"),
    Hard("hard"),
    Easy("easy")
}

@Serializable
data class LiveWritingChar(
    val char: String,
    val strokes: List<String> = emptyList(),
    val strokeCount: Int = 0
)

@Serializable
data class LiveQuestion(
    val index: Int,
    val prompt: String,
    val secondaryPrompt: String? = null,
    val reading: String = "",
    val romaji: String = "",
    val meaning: String = "",
    val options: List<String> = emptyList(),
    val correctAnswer: String = "",
    val correctIndex: Int? = null,
    val writingChars: List<LiveWritingChar> = emptyList(),
    val expectedStrokeCount: Int = 0
)

@Serializable
data class LiveVersusState(
    val cardIndex: Int = 0,
    val guesserId: String = "",
    val guesserName: String = "",
    val guesserPlatform: String = "android",
    val evaluatorId: String = "",
    val evaluatorName: String = "",
    val evaluatorPlatform: String = "android",
    val usedGuesserIds: List<String> = emptyList(),
    val answerRevealed: Boolean = false,
    val lastRating: String? = null,
    val roundNumber: Int = 1
)

@Serializable
data class LiveRoom(
    val id: String,
    val code: String,
    @SerialName("room_name")
    val roomName: String,
    @SerialName("host_client_id")
    val hostClientId: String,
    val category: String,
    @SerialName("sub_mode")
    val subMode: String,
    val status: String,
    @SerialName("host_plays")
    val hostPlays: Boolean = false,
    @SerialName("timer_seconds")
    val timerSeconds: Int = 20,
    @SerialName("current_index")
    val currentIndex: Int = 0,
    @SerialName("question_started_at")
    val questionStartedAt: String? = null,
    val questions: List<LiveQuestion> = emptyList(),
    @SerialName("versus_state")
    val versusState: LiveVersusState? = null,
    val settings: JsonObject? = null,
    @SerialName("updated_at")
    val updatedAt: String? = null
) {
    val parsedStatus: LiveRoomStatus
        get() = LiveRoomStatus.fromApi(status)

    val parsedSubMode: LiveSubMode
        get() = LiveSubMode.entries.firstOrNull { it.apiValue.equals(subMode, true) }
            ?: LiveSubMode.Reading

    val parsedCategory: LiveCategory
        get() = LiveCategory.entries.firstOrNull { it.apiValue.equals(category, true) }
            ?: LiveCategory.Letters
}

@Serializable
data class LiveParticipant(
    val id: String,
    @SerialName("room_id")
    val roomId: String,
    @SerialName("client_id")
    val clientId: String,
    val nickname: String,
    val platform: String,
    @SerialName("is_host")
    val isHost: Boolean = false,
    val score: Int = 0,
    val streak: Int = 0,
    @SerialName("joined_at")
    val joinedAt: String = ""
)

@Serializable
data class LiveAnswer(
    val id: String,
    @SerialName("room_id")
    val roomId: String,
    @SerialName("participant_id")
    val participantId: String,
    @SerialName("question_index")
    val questionIndex: Int,
    @SerialName("is_correct")
    val isCorrect: Boolean = false,
    @SerialName("response_ms")
    val responseMs: Int = 0,
    @SerialName("points_awarded")
    val pointsAwarded: Int = 0
)

@Serializable
data class LiveRoomRpcResult(
    val room: LiveRoom,
    val participant: LiveParticipant? = null
)

data class LiveRoomBundle(
    val room: LiveRoom,
    val participants: List<LiveParticipant>,
    val answers: List<LiveAnswer>,
    val myParticipant: LiveParticipant?,
    val serverClockOffsetMs: Long = 0L
)

data class LiveDeckOption(
    val id: Long,
    val title: String,
    val itemCount: Int
)

data class LiveTestSetupConfig(
    val roomName: String,
    val category: LiveCategory,
    val deckIds: List<Long>,
    val subMode: LiveSubMode,
    val questionCount: Int,
    val timerSeconds: Int,
    val vocabPromptMode: LiveVocabPromptMode = LiveVocabPromptMode.Meaning,
    val vocabAnswerMode: LiveVocabPromptMode = LiveVocabPromptMode.Word,
    val letterQuestionMode: LiveLetterPromptMode = LiveLetterPromptMode.Meaning,
    val letterAnswerMode: LiveLetterPromptMode = LiveLetterPromptMode.Reading,
    val shuffle: Boolean = true,
    val useRomajiForKanaWords: Boolean = false,
    val showMeaning: Boolean = false,
    val showKanaReading: Boolean = true,
    val noTranslationsLayout: Boolean = false
)
