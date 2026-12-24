package ua.syt0r.kanji.core.grammar

import ua.syt0r.kanji.core.learn.LearnContentType
import ua.syt0r.kanji.core.learn.LearnPointExtras
import ua.syt0r.kanji.core.user_data.database.GrammarPoint
import ua.syt0r.kanji.core.user_data.database.GrammarQuiz
import ua.syt0r.kanji.core.user_data.preferences.PreferencesContentLanguage
import ua.syt0r.kanji.presentation.common.ui.stripFuriganaAnnotations
import ua.syt0r.kanji.presentation.common.ui.truncatePreservingFurigana
import kotlin.random.Random

data class GeneratedGrammarQuizItem(
    val point: GrammarPoint,
    val quiz: GrammarQuiz
)

/**
 * Automatically builds a varied, comprehension-focused multiple-choice quiz session
 * (default 20 questions) tailored to each Learn content type:
 * - General: Cloze fill-in-the-blank, distilled key-point comprehension, True/False verification, Odd-one-out
 * - Grammar: Sentence cloze completion, usage/nuance scenario, formation check, True/False function check
 * - Culture: Situational DO/DON'T judgment, True/False etiquette check, example-to-rule matching
 *
 * All prompts respect [PreferencesContentLanguage] (Indonesian / English) and preserve inline furigana.
 */
object GrammarQuizAutoGenerator {

    const val DEFAULT_QUIZ_QUESTION_COUNT = 20

    private val SENTENCE_SPLIT_REGEX = Regex("""(?<=[。！？!?])\s*|\n+""")
    private val LATEX_OR_TILDE_PREFIX = Regex("""^[〜～~・\s]+|[〜～~・\s]+$""")
    private val PARENTHETICAL_REGEX = Regex("""[（(][^)）]*[)）]""")

    fun buildQuizSession(
        deckPoints: List<GrammarPoint>,
        allPoints: List<GrammarPoint>,
        targetCount: Int = DEFAULT_QUIZ_QUESTION_COUNT,
        language: PreferencesContentLanguage = PreferencesContentLanguage.English,
        random: Random = Random.Default
    ): List<GeneratedGrammarQuizItem> {
        if (deckPoints.isEmpty()) return emptyList()
        val isId = language == PreferencesContentLanguage.Indonesian
        val distractorPool = (deckPoints + allPoints).distinctBy { it.itemKey }
        val candidates = mutableListOf<GeneratedGrammarQuizItem>()

        // 1. Include curated quiz questions attached to points (strip any stray metadata)
        deckPoints.forEach { point ->
            point.data.quiz?.let { quiz ->
                if (quiz.question.isNotBlank() && quiz.options.size >= 2) {
                    val cleanExplanation = LearnPointExtras.stripMeta(quiz.explanation)
                        .ifBlank { buildExplanation(point, isId) }
                    candidates.add(
                        GeneratedGrammarQuizItem(
                            point = point,
                            quiz = quiz.copy(
                                question = LearnPointExtras.stripMeta(quiz.question),
                                options = quiz.options.map { LearnPointExtras.stripMeta(it) },
                                explanation = cleanExplanation
                            )
                        )
                    )
                }
            }
        }

        // 2. Generate rich, type-specific questions for every point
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
                LearnContentType.General -> addGeneralQuestions(point, extras, sameTypePool, isId, candidates, random)
                LearnContentType.Culture -> addCultureQuestions(point, extras, sameTypePool, isId, candidates, random)
                LearnContentType.Grammar -> addGrammarQuestions(point, sameTypePool, isId, candidates, random)
            }
        }

        if (candidates.isEmpty()) return emptyList()

        // Deduplicate by question text, prioritize diverse question styles across all points
        val uniqueCandidates = candidates
            .distinctBy { it.quiz.question.stripFuriganaAnnotations().trim().lowercase() }
            .shuffled(random)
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
        isId: Boolean,
        out: MutableList<GeneratedGrammarQuizItem>,
        random: Random
    ) {
        val rawRead = LearnPointExtras.stripMeta(extras?.read.orEmpty().ifBlank { point.data.structure }).trim()
        val rawClue = LearnPointExtras.stripMeta(extras?.clue.orEmpty().ifBlank { point.data.meaning }).trim()
        val title = LearnPointExtras.stripMeta(point.data.title).trim()
        val explanation = buildExplanation(point, isId)

        val coreClue = distillSentence(rawClue, maxChars = 110)
        val coreRead = distillSentence(rawRead, maxChars = 120)
        val allTitles = pool.map { LearnPointExtras.stripMeta(it.data.title).trim() }
            .filter { it.isNotEmpty() && !it.equals(title, ignoreCase = true) }
            .distinct()

        // 1. Cloze fill-in-the-blank inside read passage or clue
        if (title.isNotEmpty() && rawRead.isNotEmpty()) {
            val masked = maskKeywordInText(rawRead, title)
            if (masked != null && allTitles.isNotEmpty()) {
                val prompt = if (isId) {
                    "Lengkapi bagian kosong pada bacaan berikut:\n「${masked.truncatePreservingFurigana(170)}」"
                } else {
                    "Fill in the blank in this passage:\n「${masked.truncatePreservingFurigana(170)}」"
                }
                out.add(
                    buildShuffledItem(
                        point = point,
                        question = prompt,
                        correct = title,
                        distractors = allTitles.shuffled(random).take(3),
                        explanation = explanation,
                        random = random
                    )
                )
            }
        }

        // 2. Cloze keyword from clue (if not already exact title)
        if (title.isNotEmpty() && rawClue.isNotEmpty()) {
            val maskedClue = maskKeywordInText(rawClue, title)
            if (maskedClue != null && allTitles.isNotEmpty()) {
                val prompt = if (isId) {
                    "Istilah apa yang tepat untuk melengkapi penjelasan ini?\n\"${maskedClue.truncatePreservingFurigana(170)}\""
                } else {
                    "Which term best completes this explanation?\n\"${maskedClue.truncatePreservingFurigana(170)}\""
                }
                out.add(
                    buildShuffledItem(
                        point = point,
                        question = prompt,
                        correct = title,
                        distractors = allTitles.shuffled(random).take(3),
                        explanation = explanation,
                        random = random
                    )
                )
            }
        }

        // 3. Comprehension: distilled clue -> topic
        if (title.isNotEmpty() && coreClue.isNotEmpty() && allTitles.isNotEmpty()) {
            val prompt = if (isId) {
                "Topik mana yang paling sesuai dengan inti pembahasan berikut?\n\"$coreClue\""
            } else {
                "Which topic best matches this key takeaway?\n\"$coreClue\""
            }
            out.add(
                buildShuffledItem(
                    point = point,
                    question = prompt,
                    correct = title,
                    distractors = allTitles.shuffled(random).take(3),
                    explanation = explanation,
                    random = random
                )
            )
        }

        // 4. Reverse comprehension: topic -> distilled core clue (never raw wall of text)
        if (title.isNotEmpty() && coreClue.isNotEmpty()) {
            val clueDistractors = pool
                .map { p ->
                    val pExtras = LearnPointExtras.decode(p.data.nuance)
                    val raw = LearnPointExtras.stripMeta(pExtras?.clue.orEmpty().ifBlank { p.data.meaning })
                    distillSentence(raw, maxChars = 95)
                }
                .filter { it.isNotEmpty() && !it.equals(coreClue, ignoreCase = true) }
                .distinct()
                .shuffled(random)
                .take(3)
            if (clueDistractors.isNotEmpty()) {
                val prompt = if (isId) {
                    "Manakah kesimpulan yang PALING TEPAT untuk topik 「$title」?"
                } else {
                    "Which summary BEST describes 「$title」?"
                }
                out.add(
                    buildShuffledItem(
                        point = point,
                        question = prompt,
                        correct = coreClue,
                        distractors = clueDistractors,
                        explanation = explanation,
                        random = random
                    )
                )
            }
        }

        // 5. True / False statement verification
        if (title.isNotEmpty() && coreClue.isNotEmpty()) {
            val wrongClue = pool
                .map { p ->
                    val pExtras = LearnPointExtras.decode(p.data.nuance)
                    distillSentence(
                        LearnPointExtras.stripMeta(pExtras?.clue.orEmpty().ifBlank { p.data.meaning }),
                        maxChars = 95
                    )
                }
                .firstOrNull { it.isNotEmpty() && !it.equals(coreClue, ignoreCase = true) }
            val makeTrue = wrongClue == null || random.nextBoolean()
            val shownStatement = if (makeTrue) coreClue else wrongClue!!
            val trueLabel = if (isId) "BENAR (Sesuai materi)" else "TRUE (Accurate)"
            val falseLabel = if (isId) "SALAH (Tidak sesuai)" else "FALSE (Inaccurate)"
            val prompt = if (isId) {
                "Evaluasi pernyataan untuk 「$title」:\n\"$shownStatement\"\nBenar atau salah?"
            } else {
                "Evaluate this statement about 「$title」:\n\"$shownStatement\"\nTrue or false?"
            }
            out.add(
                buildShuffledItem(
                    point = point,
                    question = prompt,
                    correct = if (makeTrue) trueLabel else falseLabel,
                    distractors = listOf(if (makeTrue) falseLabel else trueLabel),
                    explanation = explanation,
                    random = random
                )
            )
        }

        // 6. Odd-one-out / NOT matching statement
        if (title.isNotEmpty() && pool.size >= 3 && coreClue.isNotEmpty()) {
            val trueChoices = pool.map { p ->
                val pExtras = LearnPointExtras.decode(p.data.nuance)
                distillSentence(
                    LearnPointExtras.stripMeta(pExtras?.clue.orEmpty().ifBlank { p.data.meaning }),
                    maxChars = 90
                )
            }.filter { it.isNotEmpty() && !it.equals(coreClue, ignoreCase = true) }.distinct().shuffled(random)
            if (trueChoices.size >= 2) {
                val prompt = if (isId) {
                    "Manakah pernyataan yang TIDAK berkaitan dengan topik lain, melainkan milik 「$title」?"
                } else {
                    "Which takeaway belongs specifically to 「$title」 (unlike the others)?"
                }
                if (coreRead.isNotEmpty() && !coreRead.equals(coreClue, ignoreCase = true)) {
                    out.add(
                        buildShuffledItem(
                            point = point,
                            question = prompt,
                            correct = coreRead,
                            distractors = trueChoices.take(3),
                            explanation = explanation,
                            random = random
                        )
                    )
                }
            }
        }
    }

    private fun addCultureQuestions(
        point: GrammarPoint,
        extras: LearnPointExtras?,
        pool: List<GrammarPoint>,
        isId: Boolean,
        out: MutableList<GeneratedGrammarQuizItem>,
        random: Random
    ) {
        val rawSituation = LearnPointExtras.stripMeta(extras?.situation.orEmpty().ifBlank { point.data.structure }).trim()
        val situation = distillSentence(rawSituation, maxChars = 115)
        val dos = extras?.dos.orEmpty().map { LearnPointExtras.stripMeta(it).trim() }.filter { it.isNotEmpty() }
        val donts = extras?.donts.orEmpty().map { LearnPointExtras.stripMeta(it).trim() }.filter { it.isNotEmpty() }
        val rawNote = LearnPointExtras.stripMeta(extras?.note.orEmpty().ifBlank { point.data.meaning }).trim()
        val note = distillSentence(rawNote, maxChars = 105)
        val title = LearnPointExtras.stripMeta(point.data.title).trim()
        val explanation = buildExplanation(point, isId)

        val allTitles = pool.map { LearnPointExtras.stripMeta(it.data.title).trim() }
            .filter { it.isNotEmpty() && !it.equals(title, ignoreCase = true) }
            .distinct()

        // 1. Situational DO judgment
        if (dos.isNotEmpty() && (title.isNotEmpty() || situation.isNotEmpty())) {
            val correctDo = dos.random(random)
            val otherDonts = pool.flatMap { p ->
                LearnPointExtras.decode(p.data.nuance)?.donts.orEmpty()
            }.map { LearnPointExtras.stripMeta(it).trim() }.filter { it.isNotEmpty() }
            val distractors = (donts + otherDonts)
                .filter { !it.equals(correctDo, ignoreCase = true) }
                .distinct()
                .shuffled(random)
                .take(3)
            if (distractors.isNotEmpty()) {
                val context = if (situation.isNotEmpty()) situation else title
                val prompt = if (isId) {
                    "Dalam situasi: \"$context\"\nTindakan mana yang SEBAIKNYA dilakukan?"
                } else {
                    "In this situation: \"$context\"\nWhich action is RECOMMENDED (DO)?"
                }
                out.add(
                    buildShuffledItem(
                        point = point,
                        question = prompt,
                        correct = correctDo,
                        distractors = distractors,
                        explanation = explanation,
                        random = random
                    )
                )
            }
        }

        // 2. Situational DON'T spotting
        if (donts.isNotEmpty() && (title.isNotEmpty() || situation.isNotEmpty())) {
            val correctDont = donts.random(random)
            val otherDos = pool.flatMap { p ->
                LearnPointExtras.decode(p.data.nuance)?.dos.orEmpty()
            }.map { LearnPointExtras.stripMeta(it).trim() }.filter { it.isNotEmpty() }
            val distractors = (dos + otherDos)
                .filter { !it.equals(correctDont, ignoreCase = true) }
                .distinct()
                .shuffled(random)
                .take(3)
            if (distractors.isNotEmpty()) {
                val prompt = if (isId) {
                    "Pada etika 「$title」, sikap mana yang sebaiknya DIHINDARI?"
                } else {
                    "Regarding 「$title」, which behavior should you AVOID (DON'T)?"
                }
                out.add(
                    buildShuffledItem(
                        point = point,
                        question = prompt,
                        correct = correctDont,
                        distractors = distractors,
                        explanation = explanation,
                        random = random
                    )
                )
            }
        }

        // 3. True/False etiquette judgment
        if ((dos.isNotEmpty() || donts.isNotEmpty()) && title.isNotEmpty()) {
            val pickDo = if (dos.isNotEmpty() && donts.isNotEmpty()) random.nextBoolean() else dos.isNotEmpty()
            val action = if (pickDo) dos.random(random) else donts.random(random)
            val doLabel = if (isId) "TEPAT dilakukan (DO)" else "Appropriate (DO)"
            val dontLabel = if (isId) "KURANG TEPAT / Hindari (DON'T)" else "Inappropriate / Avoid (DON'T)"
            val prompt = if (isId) {
                "Saat menghadapi 「$title」, bagaimana penilaian Anda terhadap tindakan ini?\n\"$action\""
            } else {
                "During 「$title」, how would you classify this behavior?\n\"$action\""
            }
            out.add(
                buildShuffledItem(
                    point = point,
                    question = prompt,
                    correct = if (pickDo) doLabel else dontLabel,
                    distractors = listOf(if (pickDo) dontLabel else doLabel),
                    explanation = explanation,
                    random = random
                )
            )
        }

        // 4. Example -> Cultural rule
        val example = point.data.examples.firstOrNull {
            it.japanese.isNotBlank() && it.translation.isNotBlank()
        }
        if (example != null && title.isNotEmpty() && allTitles.isNotEmpty()) {
            val cleanJp = LearnPointExtras.stripMeta(example.japanese).truncatePreservingFurigana(120)
            val cleanTr = distillSentence(LearnPointExtras.stripMeta(example.translation), maxChars = 95)
            val prompt = if (isId) {
                "Aturan etika mana yang tercermin pada contoh berikut?\n$cleanJp\n(\"$cleanTr\")"
            } else {
                "Which etiquette rule is illustrated by this example?\n$cleanJp\n(\"$cleanTr\")"
            }
            out.add(
                buildShuffledItem(
                    point = point,
                    question = prompt,
                    correct = title,
                    distractors = allTitles.shuffled(random).take(3),
                    explanation = explanation,
                    random = random
                )
            )
        }

        // 5. Title -> Distilled cultural note
        if (note.isNotEmpty() && title.isNotEmpty()) {
            val noteDistractors = pool
                .map { p ->
                    val pExtras = LearnPointExtras.decode(p.data.nuance)
                    distillSentence(
                        LearnPointExtras.stripMeta(pExtras?.note.orEmpty().ifBlank { p.data.meaning }),
                        maxChars = 95
                    )
                }
                .filter { it.isNotEmpty() && !it.equals(note, ignoreCase = true) }
                .distinct()
                .shuffled(random)
                .take(3)
            if (noteDistractors.isNotEmpty()) {
                val prompt = if (isId) {
                    "Apa catatan penting utama dari budaya 「$title」?"
                } else {
                    "What is the key cultural takeaway of 「$title」?"
                }
                out.add(
                    buildShuffledItem(
                        point = point,
                        question = prompt,
                        correct = note,
                        distractors = noteDistractors,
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
        isId: Boolean,
        out: MutableList<GeneratedGrammarQuizItem>,
        random: Random
    ) {
        val title = LearnPointExtras.stripMeta(point.data.title).trim()
        val rawMeaning = LearnPointExtras.stripMeta(point.data.meaning).trim()
        val meaning = distillSentence(rawMeaning, maxChars = 95)
        val structure = LearnPointExtras.stripMeta(point.data.structure).trim()
        val nuance = distillSentence(LearnPointExtras.plainTextPreview(point.data.nuance), maxChars = 100)
        val explanation = buildExplanation(point, isId)

        val allTitles = pool.map { LearnPointExtras.stripMeta(it.data.title).trim() }
            .filter { it.isNotEmpty() && !it.equals(title, ignoreCase = true) }
            .distinct()

        // 1. Cloze sentence completion using real examples (best quality grammar question!)
        point.data.examples
            .filter { it.japanese.isNotBlank() }
            .take(2)
            .forEach { example ->
                val jp = LearnPointExtras.stripMeta(example.japanese).trim()
                val tr = LearnPointExtras.stripMeta(example.translation).trim()
                val masked = maskGrammarPattern(jp, title)
                if (masked != null && allTitles.isNotEmpty()) {
                    val prompt = buildString {
                        if (isId) {
                            append("Pilih pola yang tepat untuk melengkapi kalimat berikut:\n")
                        } else {
                            append("Choose the best grammar pattern to complete this sentence:\n")
                        }
                        append(masked.truncatePreservingFurigana(150))
                        if (tr.isNotEmpty()) {
                            append("\n(\"")
                            append(distillSentence(tr, 95))
                            append("\")")
                        }
                    }
                    out.add(
                        buildShuffledItem(
                            point = point,
                            question = prompt,
                            correct = title,
                            distractors = allTitles.shuffled(random).take(3),
                            explanation = explanation,
                            random = random
                        )
                    )
                }
            }

        // 2. Context / Meaning scenario -> pattern
        if (title.isNotEmpty() && meaning.isNotEmpty() && allTitles.isNotEmpty()) {
            val contextHint = if (nuance.isNotEmpty() && !nuance.equals(meaning, ignoreCase = true)) {
                " ($nuance)"
            } else ""
            val prompt = if (isId) {
                "Jika ingin mengungkapkan makna \"$meaning\"$contextHint, pola mana yang paling tepat?"
            } else {
                "Which pattern best expresses \"$meaning\"$contextHint?"
            }
            out.add(
                buildShuffledItem(
                    point = point,
                    question = prompt,
                    correct = title,
                    distractors = allTitles.shuffled(random).take(3),
                    explanation = explanation,
                    random = random
                )
            )
        }

        // 3. Pattern -> concise meaning/function
        if (title.isNotEmpty() && meaning.isNotEmpty()) {
            val distractors = pool
                .map { distillSentence(LearnPointExtras.stripMeta(it.data.meaning), maxChars = 90) }
                .filter { it.isNotEmpty() && !it.equals(meaning, ignoreCase = true) }
                .distinct()
                .shuffled(random)
                .take(3)
            if (distractors.isNotEmpty()) {
                val prompt = if (isId) {
                    "Apa fungsi utama pola 「$title」 dalam kalimat?"
                } else {
                    "What is the primary function of 「$title」?"
                }
                out.add(
                    buildShuffledItem(
                        point = point,
                        question = prompt,
                        correct = meaning,
                        distractors = distractors,
                        explanation = explanation,
                        random = random
                    )
                )
            }
        }

        // 4. Structure / Formation check
        if (structure.isNotEmpty() && title.isNotEmpty()) {
            val distractors = pool
                .map { LearnPointExtras.stripMeta(it.data.structure).trim() }
                .filter { it.isNotEmpty() && it != structure }
                .distinct()
                .shuffled(random)
                .take(3)
            if (distractors.isNotEmpty()) {
                val prompt = if (isId) {
                    "Bagaimana rumus pembentukan/sambungan yang benar untuk 「$title」?"
                } else {
                    "Which formation/connection rule applies to 「$title」?"
                }
                out.add(
                    buildShuffledItem(
                        point = point,
                        question = prompt,
                        correct = structure.truncatePreservingFurigana(90),
                        distractors = distractors.map { it.truncatePreservingFurigana(90) },
                        explanation = explanation,
                        random = random
                    )
                )
            }
        }

        // 5. True/False function verification
        if (title.isNotEmpty() && meaning.isNotEmpty()) {
            val wrongMeaning = pool
                .map { distillSentence(LearnPointExtras.stripMeta(it.data.meaning), maxChars = 90) }
                .firstOrNull { it.isNotEmpty() && !it.equals(meaning, ignoreCase = true) }
            val makeTrue = wrongMeaning == null || random.nextBoolean()
            val shownMeaning = if (makeTrue) meaning else wrongMeaning!!
            val trueLabel = if (isId) "BENAR" else "TRUE"
            val falseLabel = if (isId) "SALAH" else "FALSE"
            val prompt = if (isId) {
                "Benar atau salah: pola 「$title」 digunakan untuk menyatakan \"$shownMeaning\"."
            } else {
                "True or false: 「$title」 is used to express \"$shownMeaning\"."
            }
            out.add(
                buildShuffledItem(
                    point = point,
                    question = prompt,
                    correct = if (makeTrue) trueLabel else falseLabel,
                    distractors = listOf(if (makeTrue) falseLabel else trueLabel),
                    explanation = explanation,
                    random = random
                )
            )
        }
    }

    /**
     * Distills a potentially long paragraph into its single clearest sentence/clause
     * so options stay crisp and readable instead of pasting raw source blocks.
     */
    private fun distillSentence(raw: String, maxChars: Int): String {
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) return ""
        val firstSentence = SENTENCE_SPLIT_REGEX.split(cleaned)
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() }
            ?: cleaned
        return firstSentence.truncatePreservingFurigana(maxChars)
    }

    /**
     * Replaces a grammar pattern (or its core stem without `〜`) inside a Japanese sentence
     * with a clean blank marker `（　　　）`. Returns null if no match is found.
     */
    private fun maskGrammarPattern(sentence: String, patternTitle: String): String? {
        val cleanTitle = patternTitle.stripFuriganaAnnotations().trim()
        val candidates = buildList {
            // Handle slash-separated alternatives like "〜ながら / 〜つつ"
            cleanTitle.split('/', '・', '／', '|').forEach { part ->
                val stripped = part.replace(PARENTHETICAL_REGEX, "")
                    .replace(LATEX_OR_TILDE_PREFIX, "")
                    .trim()
                if (stripped.length >= 2) add(stripped)
            }
            val whole = cleanTitle.replace(PARENTHETICAL_REGEX, "")
                .replace(LATEX_OR_TILDE_PREFIX, "")
                .trim()
            if (whole.length >= 2 && whole !in this) add(whole)
        }.sortedByDescending { it.length }

        for (stem in candidates) {
            // First try direct replacement on raw text
            val directIdx = sentence.indexOf(stem)
            if (directIdx >= 0) {
                return sentence.replaceRange(directIdx, directIdx + stem.length, "（　　　）")
            }
            // Fallback: match against furigana-stripped sentence
            val plain = sentence.stripFuriganaAnnotations()
            val plainIdx = plain.indexOf(stem)
            if (plainIdx >= 0) {
                return plain.replaceRange(plainIdx, plainIdx + stem.length, "（　　　）")
            }
        }
        return null
    }

    /**
     * Masks a topic keyword/title inside General reading/clue text so the quiz tests recall
     * rather than copying the whole prompt verbatim.
     */
    private fun maskKeywordInText(text: String, keyword: String): String? {
        val candidates = buildList {
            val clean = keyword.stripFuriganaAnnotations().trim()
            if (clean.length >= 2) add(clean)
            clean.split(' ', '　', '・', '/', '(', ')', '（', '）')
                .map { it.trim() }
                .filter { it.length >= 3 }
                .forEach { add(it) }
        }.distinct().sortedByDescending { it.length }

        for (term in candidates) {
            val directIdx = text.indexOf(term, ignoreCase = true)
            if (directIdx >= 0) {
                return text.replaceRange(directIdx, directIdx + term.length, "（　　　）")
            }
            val plain = text.stripFuriganaAnnotations()
            val plainIdx = plain.indexOf(term, ignoreCase = true)
            if (plainIdx >= 0) {
                return plain.replaceRange(plainIdx, plainIdx + term.length, "（　　　）")
            }
        }
        return null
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

    private fun buildExplanation(point: GrammarPoint, isId: Boolean): String {
        val extras = LearnPointExtras.decode(point.data.nuance)
        val contentType = extras?.parsedType ?: LearnContentType.Grammar
        val title = LearnPointExtras.stripMeta(point.data.title).trim()
        return when (contentType) {
            LearnContentType.General -> {
                val readText = LearnPointExtras.stripMeta(extras?.read.orEmpty().ifBlank { point.data.structure }).trim()
                val clueText = LearnPointExtras.stripMeta(extras?.clue.orEmpty().ifBlank { point.data.meaning }).trim()
                buildString {
                    append(title)
                    if (readText.isNotEmpty()) append("\n${if (isId) "Bacaan" else "Read"}: $readText")
                    if (clueText.isNotEmpty()) append("\n${if (isId) "Inti" else "Clue"}: $clueText")
                }
            }

            LearnContentType.Culture -> {
                val situation = LearnPointExtras.stripMeta(extras?.situation.orEmpty().ifBlank { point.data.structure }).trim()
                val note = LearnPointExtras.stripMeta(extras?.note.orEmpty().ifBlank { point.data.meaning }).trim()
                buildString {
                    append(title)
                    if (situation.isNotEmpty()) append("\n${if (isId) "Situasi" else "Situation"}: $situation")
                    if (note.isNotEmpty()) append("\n${if (isId) "Catatan" else "Note"}: $note")
                }
            }

            LearnContentType.Grammar -> {
                val cleanNuance = LearnPointExtras.plainTextPreview(point.data.nuance).trim()
                val meaning = LearnPointExtras.stripMeta(point.data.meaning).trim()
                val structure = LearnPointExtras.stripMeta(point.data.structure).trim()
                buildString {
                    append("$title: $meaning")
                    if (structure.isNotEmpty()) {
                        append("\n${if (isId) "Pola" else "Structure"}: $structure")
                    }
                    if (cleanNuance.isNotEmpty()) {
                        append("\n$cleanNuance")
                    }
                }
            }
        }
    }
}
