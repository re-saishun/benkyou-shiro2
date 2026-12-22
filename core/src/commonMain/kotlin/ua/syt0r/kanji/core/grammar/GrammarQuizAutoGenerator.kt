package ua.syt0r.kanji.core.grammar

import ua.syt0r.kanji.core.learn.LearnContentType
import ua.syt0r.kanji.core.learn.LearnPointExtras
import ua.syt0r.kanji.core.user_data.database.GrammarPoint
import ua.syt0r.kanji.core.user_data.database.GrammarQuiz
import ua.syt0r.kanji.presentation.common.ui.truncatePreservingFurigana
import kotlin.random.Random

data class GeneratedGrammarQuizItem(
    val point: GrammarPoint,
    val quiz: GrammarQuiz
)

/**
 * Automatically builds a fixed-size multiple-choice quiz session (default 20 questions)
 * tailored to each Learn content type:
 * - General: Read & Clue
 * - Grammar: Structure, Meaning, Nuance, Examples
 * - Culture: Situation, Do's & Don'ts, Note, Examples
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

        // 1. Include all curated quiz questions attached to points (strip any stray metadata)
        deckPoints.forEach { point ->
            point.data.quiz?.let { quiz ->
                if (quiz.question.isNotBlank() && quiz.options.size >= 2) {
                    val cleanExplanation = LearnPointExtras.stripMeta(quiz.explanation)
                        .ifBlank { buildExplanation(point) }
                    candidates.add(
                        GeneratedGrammarQuizItem(
                            point = point,
                            quiz = quiz.copy(
                                question = LearnPointExtras.stripMeta(quiz.question),
                                explanation = cleanExplanation
                            )
                        )
                    )
                }
            }
        }

        // 2. Generate type-specific questions for every point
        deckPoints.forEach { point ->
            val extras = LearnPointExtras.decode(point.data.nuance)
            val contentType = extras?.parsedType ?: LearnContentType.Grammar
            val sameTypePool = distractorPool.filter { candidate ->
                if (candidate.itemKey == point.itemKey) return@filter false
                val cType = LearnPointExtras.decode(candidate.data.nuance)?.parsedType
                    ?: LearnContentType.Grammar
                cType == contentType
            }.ifEmpty { distractorPool.filter { it.itemKey != point.itemKey } }

            when (contentType) {
                LearnContentType.General -> addGeneralQuestions(point, extras, sameTypePool, candidates, random)
                LearnContentType.Culture -> addCultureQuestions(point, extras, sameTypePool, candidates, random)
                LearnContentType.Grammar -> addGrammarQuestions(point, sameTypePool, candidates, random)
            }
        }

        if (candidates.isEmpty()) return emptyList()

        // Deduplicate by question text, prioritize balanced coverage, then fill up to targetCount
        val uniqueCandidates = candidates.distinctBy { it.quiz.question }.shuffled(random)
        val result = mutableListOf<GeneratedGrammarQuizItem>()

        val grouped = uniqueCandidates.groupBy { it.point.itemKey }.values.map { it.toMutableList() }
        while (result.size < targetCount) {
            var addedAny = false
            for (bucket in grouped) {
                if (bucket.isNotEmpty() && result.size < targetCount) {
                    result.add(bucket.removeAt(0))
                    addedAny = true
                }
            }
            if (!addedAny) break
        }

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

    private fun addGeneralQuestions(
        point: GrammarPoint,
        extras: LearnPointExtras?,
        pool: List<GrammarPoint>,
        out: MutableList<GeneratedGrammarQuizItem>,
        random: Random
    ) {
        val readText = extras?.read.orEmpty().ifBlank { point.data.structure }.trim()
        val clueText = extras?.clue.orEmpty().ifBlank { point.data.meaning }.trim()
        val title = point.data.title.trim()
        val explanation = buildExplanation(point)

        // Title -> Clue
        if (title.isNotEmpty() && clueText.isNotEmpty()) {
            val distractors = pool
                .map { p ->
                    val pExtras = LearnPointExtras.decode(p.data.nuance)
                    pExtras?.clue.orEmpty().ifBlank { p.data.meaning }.trim()
                }
                .filter { it.isNotEmpty() && !it.equals(clueText, ignoreCase = true) }
                .distinct()
                .shuffled(random)
                .take(3)
            if (distractors.isNotEmpty()) {
                out.add(
                    buildShuffledItem(
                        point = point,
                        question = "Which clue matches 「$title」?",
                        correct = clueText,
                        distractors = distractors,
                        explanation = explanation,
                        random = random
                    )
                )
            }
        }

        // Clue -> Title
        if (title.isNotEmpty() && clueText.isNotEmpty()) {
            val distractors = pool
                .map { it.data.title.trim() }
                .filter { it.isNotEmpty() && it != title }
                .distinct()
                .shuffled(random)
                .take(3)
            if (distractors.isNotEmpty()) {
                out.add(
                    buildShuffledItem(
                        point = point,
                        question = "Which reading topic matches this clue?\n\"$clueText\"",
                        correct = title,
                        distractors = distractors,
                        explanation = explanation,
                        random = random
                    )
                )
            }
        }

        // Read -> Title
        if (title.isNotEmpty() && readText.isNotEmpty()) {
            val distractors = pool
                .map { it.data.title.trim() }
                .filter { it.isNotEmpty() && it != title }
                .distinct()
                .shuffled(random)
                .take(3)
            if (distractors.isNotEmpty()) {
                out.add(
                    buildShuffledItem(
                        point = point,
                        question = "What topic does this passage describe?\n${readText.truncatePreservingFurigana(260)}",
                        correct = title,
                        distractors = distractors,
                        explanation = explanation,
                        random = random
                    )
                )
            }
        }

        // Title -> Read
        if (title.isNotEmpty() && readText.isNotEmpty() && readText != title) {
            val distractors = pool
                .map { p ->
                    val pExtras = LearnPointExtras.decode(p.data.nuance)
                    pExtras?.read.orEmpty().ifBlank { p.data.structure }.trim()
                }
                .filter { it.isNotEmpty() && it != readText }
                .distinct()
                .shuffled(random)
                .take(3)
            if (distractors.isNotEmpty()) {
                out.add(
                    buildShuffledItem(
                        point = point,
                        question = "Select the key reading for 「$title」:",
                        correct = readText,
                        distractors = distractors,
                        explanation = explanation,
                        random = random
                    )
                )
            }
        }
    }

    private fun addCultureQuestions(
        point: GrammarPoint,
        extras: LearnPointExtras?,
        pool: List<GrammarPoint>,
        out: MutableList<GeneratedGrammarQuizItem>,
        random: Random
    ) {
        val situation = extras?.situation.orEmpty().ifBlank { point.data.structure }.trim()
        val dos = extras?.dos.orEmpty().map { it.trim() }.filter { it.isNotEmpty() }
        val donts = extras?.donts.orEmpty().map { it.trim() }.filter { it.isNotEmpty() }
        val note = extras?.note.orEmpty().ifBlank { point.data.meaning }.trim()
        val title = point.data.title.trim()
        val explanation = buildExplanation(point)

        // Situation -> Title
        if (situation.isNotEmpty() && title.isNotEmpty()) {
            val distractors = pool
                .map { it.data.title.trim() }
                .filter { it.isNotEmpty() && it != title }
                .distinct()
                .shuffled(random)
                .take(3)
            if (distractors.isNotEmpty()) {
                out.add(
                    buildShuffledItem(
                        point = point,
                        question = "Which cultural rule applies in this situation?\n\"$situation\"",
                        correct = title,
                        distractors = distractors,
                        explanation = explanation,
                        random = random
                    )
                )
            }
        }

        // DO question (distractors from own Don'ts + other Don'ts)
        if (dos.isNotEmpty() && title.isNotEmpty()) {
            val correctDo = dos.random(random)
            val otherDonts = pool.flatMap { p ->
                LearnPointExtras.decode(p.data.nuance)?.donts.orEmpty()
            }.map { it.trim() }.filter { it.isNotEmpty() }
            val distractors = (donts + otherDonts)
                .filter { !it.equals(correctDo, ignoreCase = true) }
                .distinct()
                .shuffled(random)
                .take(3)
            if (distractors.isNotEmpty()) {
                out.add(
                    buildShuffledItem(
                        point = point,
                        question = "In 「$title」, what SHOULD you do (DO)?",
                        correct = correctDo,
                        distractors = distractors,
                        explanation = explanation,
                        random = random
                    )
                )
            }
        }

        // DON'T question (distractors from own Do's + other Do's)
        if (donts.isNotEmpty() && title.isNotEmpty()) {
            val correctDont = donts.random(random)
            val otherDos = pool.flatMap { p ->
                LearnPointExtras.decode(p.data.nuance)?.dos.orEmpty()
            }.map { it.trim() }.filter { it.isNotEmpty() }
            val distractors = (dos + otherDos)
                .filter { !it.equals(correctDont, ignoreCase = true) }
                .distinct()
                .shuffled(random)
                .take(3)
            if (distractors.isNotEmpty()) {
                out.add(
                    buildShuffledItem(
                        point = point,
                        question = "In 「$title」, what should you AVOID (DON'T)?",
                        correct = correctDont,
                        distractors = distractors,
                        explanation = explanation,
                        random = random
                    )
                )
            }
        }

        // Title -> Note
        if (note.isNotEmpty() && title.isNotEmpty()) {
            val distractors = pool
                .map { p ->
                    val pExtras = LearnPointExtras.decode(p.data.nuance)
                    pExtras?.note.orEmpty().ifBlank { p.data.meaning }.trim()
                }
                .filter { it.isNotEmpty() && !it.equals(note, ignoreCase = true) }
                .distinct()
                .shuffled(random)
                .take(3)
            if (distractors.isNotEmpty()) {
                out.add(
                    buildShuffledItem(
                        point = point,
                        question = "Choose the cultural note for 「$title」:",
                        correct = note,
                        distractors = distractors,
                        explanation = explanation,
                        random = random
                    )
                )
            }
        }

        // Example -> Title
        val example = point.data.examples.firstOrNull {
            it.japanese.isNotBlank() && it.translation.isNotBlank()
        }
        if (example != null && title.isNotEmpty()) {
            val distractors = pool
                .map { it.data.title.trim() }
                .filter { it.isNotEmpty() && it != title }
                .distinct()
                .shuffled(random)
                .take(3)
            if (distractors.isNotEmpty()) {
                out.add(
                    buildShuffledItem(
                        point = point,
                        question = "Which etiquette topic fits this example?\n${example.japanese}\n(\"${example.translation}\")",
                        correct = title,
                        distractors = distractors,
                        explanation = explanation,
                        random = random
                    )
                )
            }
        }
    }

    private fun addGrammarQuestions(
        point: GrammarPoint,
        pool: List<GrammarPoint>,
        out: MutableList<GeneratedGrammarQuizItem>,
        random: Random
    ) {
        val explanation = buildExplanation(point)

        // Meaning recognition
        val meaning = point.data.meaning.trim()
        if (meaning.isNotEmpty()) {
            val distractors = pool
                .map { it.data.meaning.trim() }
                .filter { it.isNotEmpty() && !it.equals(meaning, ignoreCase = true) }
                .distinct()
                .shuffled(random)
                .take(3)
            if (distractors.isNotEmpty()) {
                out.add(
                    buildShuffledItem(
                        point = point,
                        question = "Choose the meaning of 「${point.data.title}」:",
                        correct = meaning,
                        distractors = distractors,
                        explanation = explanation,
                        random = random
                    )
                )
            }
        }

        // Pattern matching
        val title = point.data.title.trim()
        if (title.isNotEmpty() && meaning.isNotEmpty()) {
            val distractors = pool
                .map { it.data.title.trim() }
                .filter { it.isNotEmpty() && it != title }
                .distinct()
                .shuffled(random)
                .take(3)
            if (distractors.isNotEmpty()) {
                out.add(
                    buildShuffledItem(
                        point = point,
                        question = "Which grammar pattern expresses: \"$meaning\"?",
                        correct = title,
                        distractors = distractors,
                        explanation = explanation,
                        random = random
                    )
                )
            }
        }

        // Structure matching
        val structure = point.data.structure.trim()
        if (structure.isNotEmpty()) {
            val distractors = pool
                .map { it.data.structure.trim() }
                .filter { it.isNotEmpty() && it != structure }
                .distinct()
                .shuffled(random)
                .take(3)
            if (distractors.isNotEmpty()) {
                out.add(
                    buildShuffledItem(
                        point = point,
                        question = "Select the correct structure for 「$title」:",
                        correct = structure,
                        distractors = distractors,
                        explanation = explanation,
                        random = random
                    )
                )
            }
        }

        // Example sentence recognition
        val example = point.data.examples.firstOrNull {
            it.japanese.isNotBlank() && it.translation.isNotBlank()
        }
        if (example != null && title.isNotEmpty()) {
            val distractors = pool
                .map { it.data.title.trim() }
                .filter { it.isNotEmpty() && it != title }
                .distinct()
                .shuffled(random)
                .take(3)
            if (distractors.isNotEmpty()) {
                out.add(
                    buildShuffledItem(
                        point = point,
                        question = "Which grammar point is used in:\n${example.japanese}\n(\"${example.translation}\")",
                        correct = title,
                        distractors = distractors,
                        explanation = explanation,
                        random = random
                    )
                )
            }
        }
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
        val extras = LearnPointExtras.decode(point.data.nuance)
        val contentType = extras?.parsedType ?: LearnContentType.Grammar
        return when (contentType) {
            LearnContentType.General -> {
                val readText = extras?.read.orEmpty().ifBlank { point.data.structure }.trim()
                val clueText = extras?.clue.orEmpty().ifBlank { point.data.meaning }.trim()
                buildString {
                    append(point.data.title.trim())
                    if (readText.isNotEmpty()) append("\n$readText")
                    if (clueText.isNotEmpty()) append("\n$clueText")
                }
            }

            LearnContentType.Culture -> {
                val situation = extras?.situation.orEmpty().ifBlank { point.data.structure }.trim()
                val note = extras?.note.orEmpty().ifBlank { point.data.meaning }.trim()
                buildString {
                    append(point.data.title.trim())
                    if (situation.isNotEmpty()) append("\n$situation")
                    if (note.isNotEmpty()) append("\n$note")
                }
            }

            LearnContentType.Grammar -> {
                val cleanNuance = LearnPointExtras.plainTextPreview(point.data.nuance).trim()
                buildString {
                    append("${point.data.title.trim()}: ${point.data.meaning.trim()}")
                    if (point.data.structure.isNotBlank()) {
                        append("\n${point.data.structure.trim()}")
                    }
                    if (cleanNuance.isNotBlank()) {
                        append("\n$cleanNuance")
                    }
                }
            }
        }
    }
}
