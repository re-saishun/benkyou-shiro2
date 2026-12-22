package ua.syt0r.kanji.presentation.screen.main.screen.home.screen.grammar_dashboard

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import ua.syt0r.kanji.core.learn.LearnContentType
import ua.syt0r.kanji.core.learn.LearnPointExtras
import ua.syt0r.kanji.core.user_data.database.GrammarExample
import ua.syt0r.kanji.core.user_data.database.GrammarPointData
import ua.syt0r.kanji.core.user_data.database.GrammarQuiz
import ua.syt0r.kanji.presentation.common.ui.hasFuriganaAnnotations
import ua.syt0r.kanji.presentation.common.ui.truncatePreservingFurigana

internal class LearnExampleDraft(val id: Int) {
    var japanese by mutableStateOf("")
    var reading by mutableStateOf("")
    var translation by mutableStateOf("")

    fun toGrammarExample(): GrammarExample? {
        val jp = japanese.trim()
        val rd = reading.trim()
        val tr = translation.trim()
        if (jp.isEmpty() && tr.isEmpty()) return null
        return GrammarExample(japanese = jp, reading = rd, translation = tr)
    }

    fun hasContent(): Boolean = japanese.isNotBlank() || reading.isNotBlank() || translation.isNotBlank()
}

internal class LearnPageDraft(val id: Int) {
    var title by mutableStateOf("")

    // General
    var read by mutableStateOf("")
    var clue by mutableStateOf("")

    // Grammar
    var structure by mutableStateOf("")
    var meaning by mutableStateOf("")
    var nuance by mutableStateOf("")

    // Culture
    var situation by mutableStateOf("")
    var dosText by mutableStateOf("")
    var dontsText by mutableStateOf("")
    var note by mutableStateOf("")

    // Examples (Grammar & Culture)
    var nextExampleId by mutableIntStateOf(2)
    val examples = mutableStateListOf(LearnExampleDraft(1))

    // Optional Quiz (all types)
    var includeQuiz by mutableStateOf(false)
    var quizQuestion by mutableStateOf("")
    var quizOption0 by mutableStateOf("")
    var quizOption1 by mutableStateOf("")
    var quizOption2 by mutableStateOf("")
    var quizOption3 by mutableStateOf("")
    var quizCorrectIndex by mutableIntStateOf(0)
    var quizExplanation by mutableStateOf("")

    // Optional Reference (all types, JP or ID)
    var reference by mutableStateOf("")

    fun addExample() {
        examples.add(LearnExampleDraft(nextExampleId++))
    }

    fun removeExample(example: LearnExampleDraft) {
        if (examples.size > 1) {
            examples.remove(example)
        } else {
            example.japanese = ""
            example.reading = ""
            example.translation = ""
        }
    }

    fun hasAnyContent(contentType: LearnContentType): Boolean {
        if (title.isNotBlank() || reference.isNotBlank()) return true
        if (includeQuiz && quizQuestion.isNotBlank()) return true
        return when (contentType) {
            LearnContentType.General -> read.isNotBlank() || clue.isNotBlank()
            LearnContentType.Grammar -> structure.isNotBlank() || meaning.isNotBlank() ||
                nuance.isNotBlank() || examples.any { it.hasContent() }
            LearnContentType.Culture -> situation.isNotBlank() || dosText.isNotBlank() ||
                dontsText.isNotBlank() || note.isNotBlank() || examples.any { it.hasContent() }
        }
    }

    fun hasQuiz(): Boolean {
        if (!includeQuiz || quizQuestion.isBlank()) return false
        val opts = listOf(quizOption0, quizOption1, quizOption2, quizOption3)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        return opts.size >= 2
    }

    fun hasFurigana(contentType: LearnContentType): Boolean {
        val texts = mutableListOf(title, reference)
        when (contentType) {
            LearnContentType.General -> {
                texts.add(read)
                texts.add(clue)
            }
            LearnContentType.Grammar -> {
                texts.add(structure)
                texts.add(meaning)
                texts.add(nuance)
                examples.forEach { texts.add(it.japanese); texts.add(it.translation) }
            }
            LearnContentType.Culture -> {
                texts.add(situation)
                texts.add(dosText)
                texts.add(dontsText)
                texts.add(note)
                examples.forEach { texts.add(it.japanese); texts.add(it.translation) }
            }
        }
        if (includeQuiz) {
            texts.add(quizQuestion)
            texts.add(quizOption0)
            texts.add(quizOption1)
            texts.add(quizOption2)
            texts.add(quizOption3)
            texts.add(quizExplanation)
        }
        return texts.any { it.hasFuriganaAnnotations() }
    }

    fun previewLabel(contentType: LearnContentType, index: Int): String {
        val candidate = when (contentType) {
            LearnContentType.General -> title.trim().ifBlank { read.trim() }
            LearnContentType.Grammar -> title.trim().ifBlank { structure.trim().ifBlank { meaning.trim() } }
            LearnContentType.Culture -> title.trim().ifBlank { situation.trim() }
        }
        return candidate.truncatePreservingFurigana(36).ifBlank { "Page ${index + 1}" }
    }

    private fun buildQuiz(): GrammarQuiz? {
        if (!includeQuiz) return null
        val q = quizQuestion.trim()
        if (q.isEmpty()) return null
        val rawOptions = listOf(quizOption0, quizOption1, quizOption2, quizOption3)
        val indexedNonBlank = rawOptions.mapIndexedNotNull { idx, value ->
            val trimmed = value.trim()
            if (trimmed.isNotEmpty()) idx to trimmed else null
        }
        if (indexedNonBlank.size < 2) return null
        val mappedCorrect = indexedNonBlank.indexOfFirst { it.first == quizCorrectIndex }
            .takeIf { it >= 0 } ?: 0
        return GrammarQuiz(
            question = q,
            options = indexedNonBlank.map { it.second },
            correctIndex = mappedCorrect,
            explanation = quizExplanation.trim()
        )
    }

    fun toPointData(contentType: LearnContentType, index: Int): GrammarPointData? {
        if (!hasAnyContent(contentType)) return null
        val key = "item-${index + 1}"
        val ref = reference.trim()
        val quiz = buildQuiz()

        return when (contentType) {
            LearnContentType.General -> {
                val r = read.trim()
                val c = clue.trim()
                val t = title.trim().ifBlank { r.truncatePreservingFurigana(40) }.ifBlank { "Page ${index + 1}" }
                GrammarPointData(
                    key = key,
                    title = t,
                    structure = r,
                    meaning = c,
                    nuance = LearnPointExtras.encode(
                        LearnPointExtras(
                            contentType = LearnContentType.General.apiValue,
                            read = r,
                            clue = c,
                            reference = ref
                        )
                    ),
                    examples = emptyList(),
                    quiz = quiz
                )
            }

            LearnContentType.Culture -> {
                val sit = situation.trim()
                val dos = dosText.lines().map { it.trim() }.filter { it.isNotEmpty() }
                val donts = dontsText.lines().map { it.trim() }.filter { it.isNotEmpty() }
                val n = note.trim()
                val t = title.trim().ifBlank { sit.truncatePreservingFurigana(40) }.ifBlank { "Page ${index + 1}" }
                val mappedExamples = examples.mapNotNull { it.toGrammarExample() }
                GrammarPointData(
                    key = key,
                    title = t,
                    structure = sit,
                    meaning = n,
                    nuance = LearnPointExtras.encode(
                        LearnPointExtras(
                            contentType = LearnContentType.Culture.apiValue,
                            situation = sit,
                            dos = dos,
                            donts = donts,
                            note = n,
                            reference = ref
                        )
                    ),
                    examples = mappedExamples,
                    quiz = quiz
                )
            }

            LearnContentType.Grammar -> {
                val s = structure.trim()
                val m = meaning.trim()
                val nu = nuance.trim()
                val t = title.trim()
                    .ifBlank { s.ifBlank { m }.truncatePreservingFurigana(40) }
                    .ifBlank { "Page ${index + 1}" }
                val mappedExamples = examples.mapNotNull { it.toGrammarExample() }
                val encodedNuance = if (ref.isNotEmpty()) {
                    LearnPointExtras.encode(
                        LearnPointExtras(
                            contentType = LearnContentType.Grammar.apiValue,
                            note = nu,
                            reference = ref
                        )
                    )
                } else nu
                GrammarPointData(
                    key = key,
                    title = t,
                    structure = s,
                    meaning = m,
                    nuance = encodedNuance,
                    examples = mappedExamples,
                    quiz = quiz
                )
            }
        }
    }
}
