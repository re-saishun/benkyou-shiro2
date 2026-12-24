package ua.syt0r.kanji.presentation.screen.main.screen.practice_grammar

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.Instant
import ua.syt0r.kanji.core.grammar.GrammarPointQuizStat
import ua.syt0r.kanji.core.grammar.GrammarQuizAutoGenerator
import ua.syt0r.kanji.core.grammar.GrammarTestGenerator
import ua.syt0r.kanji.core.grammar.GrammarTestQuestion
import ua.syt0r.kanji.core.grammar.ReferenceTranslatePhase
import ua.syt0r.kanji.core.grammar.ReferenceTranslationEntry
import ua.syt0r.kanji.core.grammar.ReferenceTranslationHelper
import ua.syt0r.kanji.core.grammar.ReferenceWordItem
import ua.syt0r.kanji.core.learn.LearnContentType
import ua.syt0r.kanji.core.learn.LearnPointExtras
import ua.syt0r.kanji.core.srs.SrsAnswer
import ua.syt0r.kanji.core.srs.SrsAnswers
import ua.syt0r.kanji.core.srs.SrsCard
import ua.syt0r.kanji.core.srs.SrsCardKey
import ua.syt0r.kanji.core.srs.SrsCardRepository
import ua.syt0r.kanji.core.srs.SrsPracticeType
import ua.syt0r.kanji.core.srs.SrsScheduler
import ua.syt0r.kanji.core.time.TimeUtils
import ua.syt0r.kanji.core.user_data.database.GrammarPoint
import ua.syt0r.kanji.core.user_data.database.GrammarPracticeRepository
import ua.syt0r.kanji.core.user_data.database.GrammarQuiz
import ua.syt0r.kanji.core.user_data.database.ReviewHistoryItem
import ua.syt0r.kanji.core.user_data.database.ReviewHistoryRepository
import ua.syt0r.kanji.core.user_data.database.VocabCardData
import ua.syt0r.kanji.core.user_data.database.VocabDeck
import ua.syt0r.kanji.core.user_data.database.VocabPracticeRepository
import ua.syt0r.kanji.core.user_data.preferences.PreferencesContentLanguage
import ua.syt0r.kanji.core.user_data.preferences.PreferencesContract
import ua.syt0r.kanji.presentation.common.ScreenGrammarPracticeType
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeAnswer
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeAnswers
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeQueueProgress
import ua.syt0r.kanji.presentation.screen.main.screen.practice_grammar.GrammarPracticeScreenContract.ReviewStep
import ua.syt0r.kanji.presentation.screen.main.screen.practice_grammar.GrammarPracticeScreenContract.ScreenState
import ua.syt0r.kanji.presentation.screen.main.screen.practice_grammar.GrammarPracticeScreenContract.SummaryItem
import ua.syt0r.kanji.presentation.screen.main.screen.practice_grammar.data.GrammarPracticeScreenConfiguration
import ua.syt0r.kanji.presentation.screen.main.screen.practice_grammar.data.GrammarReadMode
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.days

class GrammarPracticeViewModel(
    private val viewModelScope: CoroutineScope,
    private val grammarRepository: GrammarPracticeRepository,
    private val grammarTestGenerator: GrammarTestGenerator,
    private val srsCardRepository: SrsCardRepository,
    private val srsScheduler: SrsScheduler,
    private val reviewHistoryRepository: ReviewHistoryRepository,
    private val timeUtils: TimeUtils,
    private val appPreferences: PreferencesContract.AppPreferences,
    private val vocabPracticeRepository: VocabPracticeRepository
) : GrammarPracticeScreenContract.ViewModel {

    private class QueueItem(
        val point: GrammarPoint,
        val srsKey: SrsCardKey,
        val card: SrsCard,
        val repeats: Int = 0,
        val quiz: GrammarQuiz? = null,
        val testQuestion: GrammarTestQuestion? = null
    ) {
        fun copyAfterAnswer(answer: SrsAnswer) = QueueItem(
            point = point,
            srsKey = srsKey,
            card = answer.card,
            repeats = repeats + 1,
            quiz = quiz,
            testQuestion = testQuestion
        )
    }

    private class SummaryEntry(
        val title: String,
        val reviews: Int,
        val card: SrsCard
    )

    private val _state = MutableStateFlow<ScreenState>(ScreenState.Loading)
    override val state: StateFlow<ScreenState> = _state

    private var initialized = false
    private lateinit var configuration: GrammarPracticeScreenConfiguration
    private lateinit var practiceType: ScreenGrammarPracticeType
    private var readMode: GrammarReadMode = GrammarReadMode.Notebook
    private var contentType: LearnContentType = LearnContentType.Grammar
    private lateinit var practiceStart: Instant
    private lateinit var reviewStart: Instant

    private val queue = mutableListOf<QueueItem>()
    private val readItems = mutableListOf<QueueItem>()
    private var readIndex = 0
    private val recordedReadKeys = mutableSetOf<String>()
    private var waitingForCreatorCredit = false

    private val summary = linkedMapOf<String, SummaryEntry>()
    private var totalReviews = 0
    private var totalSessionQuestions = 0
    private var correctAnswersCount = 0
    private var answeredQuestionsCount = 0
    private var isCachedTest = false
    private var furiganaEnabled = true
    private var contentLanguage = PreferencesContentLanguage.English
    private val referenceTranslationCache = mutableMapOf<String, ReferenceTranslationEntry>()
    private var vocabDecks: List<VocabDeck> = emptyList()
    private var currentAnswers: SrsAnswers? = null

    override fun initialize(configuration: GrammarPracticeScreenConfiguration) {
        if (initialized) return
        initialized = true
        this.configuration = configuration
        practiceType = configuration.practiceType
        // Always use Notebook format for Learn
        readMode = GrammarReadMode.Notebook
        contentType = LearnContentType.fromApiValue(configuration.contentType)
        practiceStart = timeUtils.now()

        waitingForCreatorCredit = practiceType == ScreenGrammarPracticeType.Read &&
            configuration.isShared &&
            configuration.creatorName.isNotBlank()

        startSession()
    }

    override fun dismissCreatorCredit() {
        if (!waitingForCreatorCredit) return
        waitingForCreatorCredit = false
        if (practiceType == ScreenGrammarPracticeType.Read) {
            presentCurrentReadItem()
        } else {
            presentCurrent()
        }
    }

    override fun retryTestGeneration() {
        if (!initialized || practiceType != ScreenGrammarPracticeType.Test) return
        startSession()
    }

    override fun translateReference(rawReference: String) {
        val current = _state.value as? ScreenState.Review ?: return
        val trimmed = rawReference.trim()
        if (trimmed.isEmpty() || current.isTranslatingReference) return
        val key = ReferenceTranslationHelper.sourceKeyFor(trimmed)

        val cached = referenceTranslationCache[key]
        if (cached != null) {
            _state.value = current.copy(
                referenceTranslation = cached,
                isTranslatingReference = false,
                referenceTranslatePhase = ReferenceTranslatePhase.Done,
                referenceTranslateProgress = 1f,
                referenceTranslationError = null
            )
            return
        }

        _state.value = current.copy(
            isTranslatingReference = true,
            referenceTranslatePhase = ReferenceTranslatePhase.ScanningDatabase,
            referenceTranslateProgress = 0.08f,
            referenceTranslationError = null
        )
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                grammarTestGenerator.translateReferenceRich(
                    text = trimmed,
                    onProgress = { phase, progress ->
                        val active = _state.value as? ScreenState.Review ?: return@translateReferenceRich
                        if (active.point.key == current.point.key && active.isTranslatingReference) {
                            _state.value = active.copy(
                                referenceTranslatePhase = phase,
                                referenceTranslateProgress = progress
                            )
                        }
                    }
                )
            }
            val latest = _state.value as? ScreenState.Review ?: return@launch
            if (latest.point.key != current.point.key) return@launch
            result.onSuccess { entry ->
                referenceTranslationCache[key] = entry
                launch(Dispatchers.IO) {
                    runCatching {
                        appPreferences.referenceTranslationHistoryJson.set(
                            ReferenceTranslationHelper.encodeHistory(referenceTranslationCache)
                        )
                    }
                }
                _state.value = latest.copy(
                    referenceTranslation = entry,
                    isTranslatingReference = false,
                    referenceTranslatePhase = ReferenceTranslatePhase.Done,
                    referenceTranslateProgress = 1f,
                    referenceTranslationError = null
                )
            }.onFailure { err ->
                _state.value = latest.copy(
                    isTranslatingReference = false,
                    referenceTranslatePhase = ReferenceTranslatePhase.Idle,
                    referenceTranslateProgress = 0f,
                    referenceTranslationError = err.message ?: "Failed to translate reference."
                )
            }
        }
    }

    override fun addWordToVocabDeck(
        word: ReferenceWordItem,
        existingDeckId: Long?,
        newDeckTitle: String?
    ) {
        val display = word.baseForm.ifBlank { word.surface }.trim()
        val kana = word.reading.ifBlank { display }.trim()
        if (display.isEmpty() || kana.isEmpty()) return
        val kanji = if (display != kana) display else null
        val cardData = VocabCardData(
            kanjiReading = kanji,
            kanaReading = kana,
            meaning = word.meaning.ifBlank { word.explanation }.trim().ifEmpty { null },
            dictionaryId = word.dictionaryId
        )

        viewModelScope.launch {
            val outcome = runCatching {
                withContext(Dispatchers.IO) {
                    val targetDeckName: String
                    if (!newDeckTitle.isNullOrBlank()) {
                        targetDeckName = newDeckTitle.trim()
                        vocabPracticeRepository.createDeck(targetDeckName, listOf(cardData))
                    } else if (existingDeckId != null) {
                        val deck = vocabDecks.firstOrNull { it.id == existingDeckId }
                        targetDeckName = deck?.title ?: "Vocab Deck"
                        vocabPracticeRepository.addCard(existingDeckId, cardData)
                    } else {
                        throw IllegalArgumentException("Pilih deck atau masukkan nama deck baru.")
                    }
                    vocabDecks = vocabPracticeRepository.getDecks()
                    targetDeckName
                }
            }
            val latest = _state.value as? ScreenState.Review ?: return@launch
            outcome.onSuccess { deckName ->
                _state.value = latest.copy(
                    vocabDecks = vocabDecks,
                    vocabSaveMessage = "\"$display\" ditambahkan ke \"$deckName\"."
                )
            }.onFailure { err ->
                _state.value = latest.copy(
                    vocabSaveMessage = err.message ?: "Gagal menambahkan kata ke deck."
                )
            }
        }
    }

    override fun clearVocabSaveMessage() {
        val latest = _state.value as? ScreenState.Review ?: return
        if (latest.vocabSaveMessage != null) {
            _state.value = latest.copy(vocabSaveMessage = null)
        }
    }

    private fun startSession() {
        queue.clear()
        readItems.clear()
        readIndex = 0
        recordedReadKeys.clear()
        summary.clear()
        totalReviews = 0
        correctAnswersCount = 0
        answeredQuestionsCount = 0
        totalSessionQuestions = 0
        isCachedTest = false

        viewModelScope.launch {
            furiganaEnabled = runCatching { grammarTestGenerator.isFuriganaEnabled() }.getOrDefault(true)
            contentLanguage = runCatching { grammarTestGenerator.getContentLanguage() }
                .getOrDefault(PreferencesContentLanguage.English)
            withContext(Dispatchers.IO) {
                val savedJson = runCatching { appPreferences.referenceTranslationHistoryJson.get() }.getOrDefault("")
                referenceTranslationCache.clear()
                referenceTranslationCache.putAll(ReferenceTranslationHelper.decodeHistory(savedJson))
                vocabDecks = runCatching { vocabPracticeRepository.getDecks() }.getOrDefault(emptyList())
            }
            when (practiceType) {
                ScreenGrammarPracticeType.Read -> {
                    _state.value = ScreenState.Loading
                    val items = withContext(Dispatchers.IO) { loadReadQueue() }
                    readItems.addAll(items)
                    totalSessionQuestions = items.size
                    if (readItems.isEmpty()) {
                        _state.value = ScreenState.Empty
                    } else if (waitingForCreatorCredit) {
                        _state.value = ScreenState.CreatorCredit(
                            deckTitle = configuration.deckTitle.ifBlank { "Shared Deck" },
                            creatorName = configuration.creatorName
                        )
                    } else {
                        presentCurrentReadItem()
                    }
                }

                ScreenGrammarPracticeType.Quiz -> {
                    _state.value = ScreenState.Loading
                    val items = withContext(Dispatchers.IO) { loadQuizQueue() }
                    queue.addAll(items)
                    totalSessionQuestions = items.size
                    if (queue.isEmpty()) _state.value = ScreenState.Empty
                    else presentCurrent()
                }

                ScreenGrammarPracticeType.Test -> {
                    loadOrGenerateTestSession()
                }
            }
        }
    }

    private suspend fun loadReadQueue(): List<QueueItem> {
        val targetDeckId = configuration.deckId ?: configuration.cards.firstOrNull()?.deckId
        val points = when {
            configuration.isReplay && targetDeckId != null -> grammarRepository.getPoints(targetDeckId)
            configuration.cards.isNotEmpty() -> {
                val pointsByKey = grammarRepository.getAllPoints().associateBy { it.itemKey }
                configuration.cards.mapNotNull { pointsByKey[it.itemKey] }
            }
            targetDeckId != null -> grammarRepository.getPoints(targetDeckId)
            else -> emptyList()
        }

        return points.map { point ->
            val key = ScreenGrammarPracticeType.Read.dataType.toSrsKey(point.itemKey)
            QueueItem(
                point = point,
                srsKey = key,
                card = srsCardRepository.get(key) ?: srsScheduler.newCard()
            )
        }
    }

    private suspend fun loadQuizQueue(): List<QueueItem> {
        val allPoints = grammarRepository.getAllPoints()
        val pointsByKey = allPoints.associateBy { it.itemKey }
        val targetDeckId = configuration.deckId ?: configuration.cards.firstOrNull()?.deckId
        val deckPoints = when {
            targetDeckId != null -> allPoints.filter { it.deckId == targetDeckId }
            else -> configuration.cards.mapNotNull { pointsByKey[it.itemKey] }
        }
        if (deckPoints.isEmpty()) return emptyList()

        val generatedItems = GrammarQuizAutoGenerator.buildQuizSession(
            deckPoints = deckPoints,
            allPoints = allPoints,
            targetCount = GrammarQuizAutoGenerator.DEFAULT_QUIZ_QUESTION_COUNT,
            language = contentLanguage
        )

        val cardCache = mutableMapOf<String, SrsCard>()
        return generatedItems.map { generated ->
            val key = ScreenGrammarPracticeType.Quiz.dataType.toSrsKey(generated.point.itemKey)
            val card = cardCache.getOrPut(generated.point.itemKey) {
                srsCardRepository.get(key) ?: srsScheduler.newCard()
            }
            QueueItem(
                point = generated.point,
                srsKey = key,
                card = card,
                quiz = generated.quiz
            )
        }
    }

    private suspend fun loadOrGenerateTestSession() {
        val targetDeckId = configuration.deckId ?: configuration.cards.firstOrNull()?.deckId
        if (targetDeckId == null) {
            _state.value = ScreenState.Empty
            return
        }

        val deck = withContext(Dispatchers.IO) { grammarRepository.getDeck(targetDeckId) }
        val deckPoints = withContext(Dispatchers.IO) { grammarRepository.getPoints(targetDeckId) }
        if (deck == null || deckPoints.isEmpty()) {
            _state.value = ScreenState.Empty
            return
        }

        val cached = withContext(Dispatchers.IO) { grammarRepository.getTestCache(targetDeckId) }
        val cachedQuestions = cached?.let {
            grammarTestGenerator.decodeCachedQuestions(it.questionsJson)
        }.orEmpty()

        val questions = if (cachedQuestions.isNotEmpty()) {
            isCachedTest = true
            cachedQuestions
        } else {
            _state.value = ScreenState.GeneratingTest(deckTitle = deck.title)
            val stats = withContext(Dispatchers.IO) { buildChapterQuizStats(targetDeckId, deckPoints) }
            val effectiveContentType = stats.firstOrNull()?.contentType ?: contentType
            val result = grammarTestGenerator.generateTest(
                deckTitle = deck.title,
                stats = stats,
                contentType = effectiveContentType,
                questionCount = GrammarTestGenerator.DEFAULT_QUESTION_COUNT
            )
            val generated = result.getOrElse { err ->
                _state.value = ScreenState.TestError(
                    err.message ?: "Failed to generate AI test."
                )
                return
            }
            withContext(Dispatchers.IO) {
                grammarRepository.saveTestCache(
                    deckId = targetDeckId,
                    questionsJson = generated.serializedJson,
                    generatedAt = timeUtils.now().toEpochMilliseconds(),
                    generatedBy = generated.generatedBy
                )
            }
            isCachedTest = false
            generated.questions
        }

        val items = withContext(Dispatchers.IO) {
            val pointsByShortKey = deckPoints.associateBy { it.data.key }
            val pointsByItemKey = deckPoints.associateBy { it.itemKey }
            val fallbackPoint = deckPoints.first()
            val cardCache = mutableMapOf<String, SrsCard>()

            questions.map { q ->
                val matchedPoint = pointsByShortKey[q.pointKey]
                    ?: pointsByItemKey[q.pointKey]
                    ?: fallbackPoint
                val key = ScreenGrammarPracticeType.Test.dataType.toSrsKey(matchedPoint.itemKey)
                val card = cardCache.getOrPut(matchedPoint.itemKey) {
                    srsCardRepository.get(key) ?: srsScheduler.newCard()
                }
                QueueItem(
                    point = matchedPoint,
                    srsKey = key,
                    card = card,
                    testQuestion = q
                )
            }
        }

        queue.addAll(items)
        totalSessionQuestions = items.size
        if (queue.isEmpty()) _state.value = ScreenState.Empty
        else presentCurrent()
    }

    private suspend fun buildChapterQuizStats(
        deckId: Long,
        deckPoints: List<GrammarPoint>
    ): List<GrammarPointQuizStat> {
        val now = timeUtils.now()
        val quizReviews = reviewHistoryRepository.getReviews(
            start = Instant.fromEpochMilliseconds(0),
            end = now
        ).filter { it.deckId == deckId && it.practiceType == SrsPracticeType.GrammarQuiz.value }

        val reviewsByKey = quizReviews.groupBy { it.key }

        return deckPoints.map { point ->
            val pointReviews = reviewsByKey[point.itemKey].orEmpty()
            val totalAttempts = pointReviews.size
            val mistakes = pointReviews.sumOf { it.mistakes }
            val incorrectReviews = pointReviews.count { it.mistakes > 0 || it.grade == 0 }
            val quizSrsKey = ScreenGrammarPracticeType.Quiz.dataType.toSrsKey(point.itemKey)
            val srsCard = srsCardRepository.get(quizSrsKey)
            val lapses = srsCard?.fsrsCard?.lapses ?: 0
            val accuracyPercent = if (totalAttempts > 0) {
                (((totalAttempts - incorrectReviews).toDouble() / totalAttempts) * 100.0)
                    .roundToInt()
                    .coerceIn(0, 100)
            } else {
                0
            }
            val extras = LearnPointExtras.decode(point.data.nuance)
            val pointContentType = extras?.parsedType ?: contentType
            val cleanNuance = LearnPointExtras.plainTextPreview(point.data.nuance)
            GrammarPointQuizStat(
                pointKey = point.data.key,
                title = point.data.title,
                structure = point.data.structure,
                meaning = point.data.meaning,
                nuance = cleanNuance,
                examples = point.data.examples,
                totalAttempts = totalAttempts,
                mistakes = mistakes,
                lapses = lapses,
                accuracyPercent = accuracyPercent,
                contentType = pointContentType,
                read = extras?.read.orEmpty().ifBlank { point.data.structure },
                clue = extras?.clue.orEmpty().ifBlank { point.data.meaning },
                situation = extras?.situation.orEmpty().ifBlank { point.data.structure },
                dos = extras?.dos.orEmpty(),
                donts = extras?.donts.orEmpty(),
                note = extras?.note.orEmpty().ifBlank { point.data.meaning },
                reference = extras?.reference.orEmpty()
            )
        }
    }

    override fun reveal() {
        val review = _state.value as? ScreenState.Review ?: return
        val step = review.step as? ReviewStep.Read ?: return
        if (step.revealed) return
        _state.value = review.copy(step = ReviewStep.Read(revealed = true))
    }

    override fun submitGrade(answer: PracticeAnswer) {
        if (practiceType == ScreenGrammarPracticeType.Read) {
            nextReadItem()
        }
    }

    override fun previousReadItem() {
        if (practiceType != ScreenGrammarPracticeType.Read || readItems.isEmpty()) return
        if (readIndex <= 0) return
        readIndex -= 1
        presentCurrentReadItem()
    }

    override fun nextReadItem() {
        if (practiceType != ScreenGrammarPracticeType.Read || readItems.isEmpty()) return
        val currentItem = readItems.getOrNull(readIndex) ?: return
        markReadCompletedQuietly(currentItem)
        if (readIndex >= readItems.lastIndex) {
            _state.value = buildSummary()
        } else {
            readIndex += 1
            presentCurrentReadItem()
        }
    }

    private fun markReadCompletedQuietly(item: QueueItem) {
        if (!recordedReadKeys.add(item.srsKey.itemKey)) return
        val now = timeUtils.now()
        val duration = now - reviewStart
        val goodAnswer = srsScheduler.answers(item.card, now).good

        totalReviews++
        summary[item.srsKey.itemKey] = SummaryEntry(
            title = item.point.data.title,
            reviews = 1,
            card = goodAnswer.card
        )

        val historyItem = ReviewHistoryItem(
            key = item.srsKey.itemKey,
            practiceType = item.srsKey.practiceType,
            timestamp = reviewStart,
            duration = duration,
            grade = goodAnswer.grade,
            mistakes = 0,
            deckId = item.point.deckId
        )
        viewModelScope.launch(Dispatchers.IO) {
            srsCardRepository.update(item.srsKey, goodAnswer.card)
            reviewHistoryRepository.addReview(historyItem)
        }
    }

    private fun presentCurrentReadItem() {
        val item = readItems.getOrNull(readIndex)
        if (item == null) {
            _state.value = buildSummary()
            return
        }
        val now = timeUtils.now()
        val answers = srsScheduler.answers(item.card, now)
        currentAnswers = answers
        reviewStart = now

        val decodedExtras = LearnPointExtras.decode(item.point.data.nuance)
        val decodedType = decodedExtras?.parsedType ?: contentType
        val refText = decodedExtras?.reference.orEmpty().trim()
        val refKey = if (refText.isNotEmpty()) ReferenceTranslationHelper.sourceKeyFor(refText) else ""
        val savedEntry = if (refKey.isNotEmpty()) referenceTranslationCache[refKey] else null

        _state.value = ScreenState.Review(
            point = item.point.data,
            practiceType = ScreenGrammarPracticeType.Read,
            readMode = GrammarReadMode.Notebook,
            contentType = decodedType,
            progress = PracticeQueueProgress(
                pending = (readItems.size - readIndex - 1).coerceAtLeast(0),
                repeats = 0,
                completed = recordedReadKeys.size
            ),
            answers = PracticeAnswers(
                again = PracticeAnswer(answers.again),
                hard = PracticeAnswer(answers.hard),
                good = PracticeAnswer(answers.good),
                easy = PracticeAnswer(answers.easy)
            ),
            step = ReviewStep.Read(revealed = true),
            questionNumber = readIndex + 1,
            totalQuestions = readItems.size,
            canGoPrevious = readIndex > 0,
            isLastReadItem = readIndex >= readItems.lastIndex,
            furiganaEnabled = furiganaEnabled,
            referenceTranslation = savedEntry,
            referenceTranslatePhase = if (savedEntry != null) ReferenceTranslatePhase.Done else ReferenceTranslatePhase.Idle,
            referenceTranslateProgress = if (savedEntry != null) 1f else 0f,
            vocabDecks = vocabDecks
        )
    }

    override fun selectQuizOption(index: Int) {
        val review = _state.value as? ScreenState.Review ?: return
        if (review.step != ReviewStep.QuizQuestion) return
        val quiz = review.activeQuiz ?: return
        _state.value = review.copy(
            step = ReviewStep.QuizResult(
                selectedIndex = index,
                isCorrect = index == quiz.correctIndex
            )
        )
    }

    override fun selectTestOption(index: Int) {
        val review = _state.value as? ScreenState.Review ?: return
        if (review.step != ReviewStep.TestQuestion) return
        val testQ = review.activeTestQuestion ?: return
        _state.value = review.copy(
            step = ReviewStep.TestResult(
                selectedIndex = index,
                isCorrect = index == testQ.correctIndex
            )
        )
    }

    override fun next() {
        val review = _state.value as? ScreenState.Review ?: return
        val answers = currentAnswers ?: return
        val isCorrect = when (val step = review.step) {
            is ReviewStep.QuizResult -> step.isCorrect
            is ReviewStep.TestResult -> step.isCorrect
            else -> return
        }
        answeredQuestionsCount++
        if (isCorrect) {
            correctAnswersCount++
            recordAnswer(answers.good, mistakes = 0, requeueShortTerm = false)
        } else {
            recordAnswer(answers.again, mistakes = 1, requeueShortTerm = false)
        }
    }

    override fun finishPractice() {
        _state.value = buildSummary()
    }

    private fun recordAnswer(
        answer: SrsAnswer,
        mistakes: Int,
        requeueShortTerm: Boolean
    ) {
        val item = queue.removeFirstOrNull() ?: return
        val now = timeUtils.now()
        val duration = now - reviewStart
        val updated = item.copyAfterAnswer(answer)

        totalReviews++
        val title = item.point.data.title
        val previous = summary[item.srsKey.itemKey]
        summary[item.srsKey.itemKey] = SummaryEntry(
            title = title,
            reviews = (previous?.reviews ?: 0) + 1,
            card = answer.card
        )

        if (requeueShortTerm && answer.card.interval < 1.days) {
            val position = min(queue.size, REPEAT_QUEUE_POSITION)
            queue.add(position, updated)
        }

        val historyItem = ReviewHistoryItem(
            key = item.srsKey.itemKey,
            practiceType = item.srsKey.practiceType,
            timestamp = reviewStart,
            duration = duration,
            grade = answer.grade,
            mistakes = mistakes,
            deckId = item.point.deckId
        )
        viewModelScope.launch(Dispatchers.IO) {
            srsCardRepository.update(item.srsKey, answer.card)
            reviewHistoryRepository.addReview(historyItem)
        }

        presentCurrent()
    }

    private fun presentCurrent() {
        val item = queue.firstOrNull()
        if (item == null) {
            _state.value = buildSummary()
            return
        }

        val now = timeUtils.now()
        val answers = srsScheduler.answers(item.card, now)
        currentAnswers = answers
        reviewStart = now

        val isMcq = practiceType != ScreenGrammarPracticeType.Read
        val qNum = if (isMcq) (answeredQuestionsCount + 1).coerceAtMost(totalSessionQuestions) else 0
        val decodedExtras = LearnPointExtras.decode(item.point.data.nuance)
        val decodedType = decodedExtras?.parsedType ?: contentType
        val refText = decodedExtras?.reference.orEmpty().trim()
        val refKey = if (refText.isNotEmpty()) ReferenceTranslationHelper.sourceKeyFor(refText) else ""
        val savedEntry = if (refKey.isNotEmpty()) referenceTranslationCache[refKey] else null

        _state.value = ScreenState.Review(
            point = item.point.data,
            practiceType = practiceType,
            readMode = GrammarReadMode.Notebook,
            contentType = decodedType,
            progress = PracticeQueueProgress(
                pending = queue.count { it.repeats == 0 },
                repeats = queue.count { it.repeats > 0 },
                completed = if (isMcq) answeredQuestionsCount
                else summary.values.count { it.card.interval >= 1.days }
            ),
            answers = PracticeAnswers(
                again = PracticeAnswer(answers.again),
                hard = PracticeAnswer(answers.hard),
                good = PracticeAnswer(answers.good),
                easy = PracticeAnswer(answers.easy)
            ),
            step = when (practiceType) {
                ScreenGrammarPracticeType.Read -> ReviewStep.Read(revealed = true)
                ScreenGrammarPracticeType.Quiz -> ReviewStep.QuizQuestion
                ScreenGrammarPracticeType.Test -> ReviewStep.TestQuestion
            },
            activeQuiz = item.quiz,
            activeTestQuestion = item.testQuestion,
            questionNumber = qNum,
            totalQuestions = totalSessionQuestions,
            isCachedTest = isCachedTest,
            furiganaEnabled = furiganaEnabled,
            referenceTranslation = savedEntry,
            referenceTranslatePhase = if (savedEntry != null) ReferenceTranslatePhase.Done else ReferenceTranslatePhase.Idle,
            referenceTranslateProgress = if (savedEntry != null) 1f else 0f,
            vocabDecks = vocabDecks
        )
    }

    private fun buildSummary(): ScreenState.Summary {
        val isMcq = practiceType != ScreenGrammarPracticeType.Read
        return ScreenState.Summary(
            practiceDuration = timeUtils.now() - practiceStart,
            reviewsCount = totalReviews,
            correctCount = if (isMcq) correctAnswersCount else null,
            totalCount = if (isMcq) answeredQuestionsCount else null,
            items = summary.values.map {
                SummaryItem(
                    title = it.title,
                    reviews = it.reviews,
                    nextInterval = it.card.interval
                )
            },
            furiganaEnabled = furiganaEnabled
        )
    }

    companion object {
        private const val REPEAT_QUEUE_POSITION = 3
    }

}
