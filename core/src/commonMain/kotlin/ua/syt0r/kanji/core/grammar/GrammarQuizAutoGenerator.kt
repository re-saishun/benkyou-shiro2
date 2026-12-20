package ua.syt0r.kanji.core.grammar

import ua.syt0r.kanji.core.user_data.database.GrammarPoint
import ua.syt0r.kanji.core.user_data.database.GrammarQuiz
import kotlin.random.Random

data class GeneratedGrammarQuizItem(
    val point: GrammarPoint,
    val quiz: GrammarQuiz
)

/**
 * Automatically builds a fixed-size multiple-choice quiz session (default 20 questions)
 * from a grammar deck's existing material (curated quiz + meaning/structure/example/nuance items).
 */
object GrammarQuizAutoGenerator {

    const val DEFAULT_QUIZ_QUESTION_COUNT = 20

    fun buildQuizSession(
        deckPoints: List<GrammarPoint>,
        allPoints: List<GrammarPoint>,
        targetCount: Int = DEFAULT_QUIZ_QUESTION_COUNT,
        random: Random = Random.Default
    ): List<GeneratedGrammarQuizItem> {
        if (deckPoints.isEmpty()) return emptyList()
        val distractorPool = (deckPoints + allPoints).distinctBy { it.itemKey }
        val candidates = mutableListOf<GeneratedGrammarQuizItem>()

        // 1. Include all curated quiz questions attached to points
        deckPoints.forEach { point ->
            point.data.quiz?.let { quiz ->
                if (quiz.question.isNotBlank() && quiz.options.size >= 2) {
                    candidates.add(GeneratedGrammarQuizItem(point, quiz))
                }
            }
        }

        // 2. Meaning recognition: "What is the meaning of [title]?"
        deckPoints.forEach { point ->
            val correct = point.data.meaning.trim()
            if (correct.isNotEmpty()) {
                val distractors = distractorPool
                    .filter { it.itemKey != point.itemKey }
                    .map { it.data.meaning.trim() }
                    .filter { it.isNotEmpty() && !it.equals(correct, ignoreCase = true) }
                    .distinct()
                    .shuffled(random)
                    .take(3)
                if (distractors.isNotEmpty()) {
                    candidates.add(
                        buildShuffledItem(
                            point = point,
                            question = "Choose the meaning of 「${point.data.title}」:",
                            correct = correct,
                            distractors = distractors,
                            explanation = buildExplanation(point),
                            random = random
                        )
                    )
                }
            }
        }

        // 3. Pattern matching: "Which grammar point matches: [meaning]?"
        deckPoints.forEach { point ->
            val correct = point.data.title.trim()
            if (correct.isNotEmpty() && point.data.meaning.isNotBlank()) {
                val distractors = distractorPool
                    .filter { it.itemKey != point.itemKey }
                    .map { it.data.title.trim() }
                    .filter { it.isNotEmpty() && it != correct }
                    .distinct()
                    .shuffled(random)
                    .take(3)
                if (distractors.isNotEmpty()) {
                    candidates.add(
                        buildShuffledItem(
                            point = point,
                            question = "Which grammar pattern expresses: \"${point.data.meaning}\"?",
                            correct = correct,
                            distractors = distractors,
                            explanation = buildExplanation(point),
                            random = random
                        )
                    )
                }
            }
        }

        // 4. Structure matching: "What is the formation/structure for [title]?"
        deckPoints.forEach { point ->
            val correct = point.data.structure.trim()
            if (correct.isNotEmpty()) {
                val distractors = distractorPool
                    .filter { it.itemKey != point.itemKey }
                    .map { it.data.structure.trim() }
                    .filter { it.isNotEmpty() && it != correct }
                    .distinct()
                    .shuffled(random)
                    .take(3)
                if (distractors.isNotEmpty()) {
                    candidates.add(
                        buildShuffledItem(
                            point = point,
                            question = "Select the correct structure for 「${point.data.title}」:",
                            correct = correct,
                            distractors = distractors,
                            explanation = buildExplanation(point),
                            random = random
                        )
                    )
                }
            }
        }

        // 5. Example sentence recognition
        deckPoints.forEach { point ->
            val example = point.data.examples.firstOrNull {
                it.japanese.isNotBlank() && it.translation.isNotBlank()
            } ?: return@forEach
            val correct = point.data.title.trim()
            val distractors = distractorPool
                .filter { it.itemKey != point.itemKey }
                .map { it.data.title.trim() }
                .filter { it.isNotEmpty() && it != correct }
                .distinct()
                .shuffled(random)
                .take(3)
            if (correct.isNotEmpty() && distractors.isNotEmpty()) {
                candidates.add(
                    buildShuffledItem(
                        point = point,
                        question = "Which grammar point is used in:\n${example.japanese}\n(\"${example.translation}\")",
                        correct = correct,
                        distractors = distractors,
                        explanation = buildExplanation(point),
                        random = random
                    )
                )
            }
        }

        if (candidates.isEmpty()) return emptyList()

        // Deduplicate by question text, prioritize balanced coverage, then fill up to targetCount
        val uniqueCandidates = candidates.distinctBy { it.quiz.question }.shuffled(random)
        val result = mutableListOf<GeneratedGrammarQuizItem>()

        // Round-robin pick across distinct points first
        val grouped = uniqueCandidates.groupBy { it.point.itemKey }.values.map { it.toMutableList() }
        var round = 0
        while (result.size < targetCount) {
            var addedAny = false
            for (bucket in grouped) {
                if (bucket.isNotEmpty() && result.size < targetCount) {
                    result.add(bucket.removeAt(0))
                    addedAny = true
                }
            }
            if (!addedAny) break
            round++
        }

        // If fewer than targetCount unique questions exist (tiny deck), cycle with freshly shuffled options
        var cycleIdx = 0
        while (result.size < targetCount && uniqueCandidates.isNotEmpty()) {
            val base = uniqueCandidates[cycleIdx % uniqueCandidates.size]
            val correctOption = base.quiz.options.getOrElse(base.quiz.correctIndex) { "" }
            val shuffledOptions = base.quiz.options.shuffled(random)
            val newIndex = shuffledOptions.indexOf(correctOption).coerceAtLeast(0)
            result.add(
                base.copy(
                    quiz = base.quiz.copy(
                        options = shuffledOptions,
                        correctIndex = newIndex
                    )
                )
            )
            cycleIdx++
        }

        return result.take(targetCount)
    }

    private fun buildShuffledItem(
        point: GrammarPoint,
        question: String,
        correct: String,
        distractors: List<String>,
        explanation: String,
        random: Random
    ): GeneratedGrammarQuizItem {
        val options = (listOf(correct) + distractors).distinct().shuffled(random)
        val correctIndex = options.indexOf(correct).coerceAtLeast(0)
        return GeneratedGrammarQuizItem(
            point = point,
            quiz = GrammarQuiz(
                question = question,
                options = options,
                correctIndex = correctIndex,
                explanation = explanation
            )
        )
    }

    private fun buildExplanation(point: GrammarPoint): String {
        return buildString {
            append("${point.data.title}: ${point.data.meaning}")
            if (point.data.structure.isNotBlank()) {
                append("\n${point.data.structure}")
            }
            if (point.data.nuance.isNotBlank()) {
                append("\n${point.data.nuance}")
            }
        }
    }
}
