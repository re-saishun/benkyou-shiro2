package ua.syt0r.kanji.core.grammar

import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.encodeURLParameter
import io.ktor.http.isSuccess
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import ua.syt0r.kanji.core.NetworkClients
import ua.syt0r.kanji.core.deck_organization.DeckExtraMetadata
import ua.syt0r.kanji.core.deck_organization.DeckOrganizationRepository
import ua.syt0r.kanji.core.learn.LearnContentType
import ua.syt0r.kanji.core.learn.LearnPointExtras
import ua.syt0r.kanji.core.learn.PackSourceTab
import ua.syt0r.kanji.core.learn.SharedLearnAccordionDto
import ua.syt0r.kanji.core.learn.SharedLearnDeckDto
import ua.syt0r.kanji.core.learn.SharedLearnPointDto
import ua.syt0r.kanji.core.learn.SharedLearnQuizDto
import ua.syt0r.kanji.core.logger.Logger
import ua.syt0r.kanji.core.security.SecureStorage
import ua.syt0r.kanji.core.supabase.SupabaseService
import ua.syt0r.kanji.core.user_data.database.GrammarDeck
import ua.syt0r.kanji.core.user_data.database.GrammarExample
import ua.syt0r.kanji.core.user_data.database.GrammarPoint
import ua.syt0r.kanji.core.user_data.database.GrammarPointData
import ua.syt0r.kanji.core.user_data.database.GrammarPracticeRepository
import ua.syt0r.kanji.core.user_data.database.GrammarQuiz
import ua.syt0r.kanji.presentation.common.ui.truncatePreservingFurigana

@Serializable
data class GrammarCatalogFile(
    val packs: List<GrammarCatalogEntry> = emptyList()
)

@Serializable
data class GrammarCatalogEntry(
    val id: String,
    val title: String,
    val level: String = "",
    val description: String = "",
    val version: Int = 1,
    val url: String,
    val pointCount: Int = 0,
    val itemCount: Int = 0,
    val contentType: String = "",
    val creator: String = "",
    val isShared: Boolean = false,
    val isGroup: Boolean = false
)

@Serializable
data class GrammarPackFile(
    val id: String = "",
    val contentType: String = "",
    val title: String = "",
    val level: String = "",
    val description: String = "",
    val creator: String = "",
    val isShared: Boolean = false,
    val version: Int = 1,
    val points: List<GrammarPackPoint> = emptyList(),
    val decks: List<SharedLearnDeckDto> = emptyList()
)

@Serializable
data class GrammarPackPoint(
    val key: String = "",
    val title: String = "",
    val structure: String = "",
    val meaning: String = "",
    val nuance: String = "",
    // General fields
    val read: String = "",
    val clue: String = "",
    // Culture fields
    val situation: String = "",
    val dos: List<String> = emptyList(),
    val donts: List<String> = emptyList(),
    val note: String = "",
    val reference: String = "",
    val examples: List<GrammarExample> = emptyList(),
    val quiz: GrammarPackQuiz? = null
)

@Serializable
data class GrammarPackQuiz(
    val question: String = "",
    val options: List<String> = emptyList(),
    val correctIndex: Int = 0,
    val explanation: String = ""
)

enum class GrammarPackStatus { NotDownloaded, Downloaded, UpdateAvailable }

data class RemoteGrammarPack(
    val entry: GrammarCatalogEntry,
    val absoluteUrl: String,
    val status: GrammarPackStatus,
    val source: PackSourceTab = PackSourceTab.General,
    val contentType: LearnContentType = LearnContentType.Grammar
)

interface GrammarCatalogService {
    suspend fun fetchCatalog(
        forceRefresh: Boolean = false,
        contentType: LearnContentType = LearnContentType.Grammar,
        source: PackSourceTab = PackSourceTab.General
    ): Result<List<RemoteGrammarPack>>

    suspend fun downloadPack(pack: RemoteGrammarPack): Result<Unit>

    suspend fun shareDeckToDatabase(
        contentType: LearnContentType,
        title: String,
        creator: String,
        description: String,
        level: String,
        isGroup: Boolean,
        itemCount: Int,
        payloadJson: String
    ): Result<Unit>

    fun exportDeckToJson(
        deck: GrammarDeck,
        points: List<GrammarPoint>,
        contentType: LearnContentType,
        creator: String = ""
    ): String

    fun exportAccordionToJson(
        groupTitle: String,
        decksWithPoints: List<Pair<GrammarDeck, List<GrammarPoint>>>,
        contentType: LearnContentType,
        creator: String = ""
    ): String
}

class DefaultGrammarCatalogService(
    private val networkClients: NetworkClients,
    private val repository: GrammarPracticeRepository,
    private val deckOrganizationRepository: DeckOrganizationRepository,
    private val supabaseService: SupabaseService,
    private val secureStorage: SecureStorage
) : GrammarCatalogService {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        encodeDefaults = true
        prettyPrint = true
    }

    override suspend fun fetchCatalog(
        forceRefresh: Boolean,
        contentType: LearnContentType,
        source: PackSourceTab
    ): Result<List<RemoteGrammarPack>> = runCatching {
        val cacheKey = "${CATALOG_CACHE_PREFIX}_${contentType.apiValue}_${source.apiValue}"
        val cachedBody = if (!forceRefresh) {
            runCatching { secureStorage.read(cacheKey) }.getOrNull()
        } else {
            null
        }

        val catalog = cachedBody
            ?.takeIf { it.isNotBlank() }
            ?.let { bodyText ->
                runCatching { parseCatalog(bodyText) }.getOrNull()
            }
            ?: fetchRemoteCatalogAndCache(contentType, source, cacheKey)

        val localDecks = repository.getDecks().associateBy { it.remoteId }

        catalog.packs.map { entry ->
            val resolvedType = if (entry.contentType.isNotBlank()) {
                LearnContentType.fromApiValue(entry.contentType)
            } else {
                contentType
            }
            val local = localDecks[entry.id]
            RemoteGrammarPack(
                entry = entry.copy(
                    pointCount = if (entry.pointCount > 0) entry.pointCount else entry.itemCount,
                    isShared = entry.isShared || source == PackSourceTab.Sharing
                ),
                absoluteUrl = entry.url,
                status = when {
                    local == null -> GrammarPackStatus.NotDownloaded
                    entry.version > local.version -> GrammarPackStatus.UpdateAvailable
                    else -> GrammarPackStatus.Downloaded
                },
                source = source,
                contentType = resolvedType
            )
        }
    }

    private fun parseCatalog(bodyText: String): GrammarCatalogFile {
        val trimmed = bodyText.trim()
        return if (trimmed.startsWith("[")) {
            GrammarCatalogFile(packs = json.decodeFromString<List<GrammarCatalogEntry>>(trimmed))
        } else {
            json.decodeFromString<GrammarCatalogFile>(trimmed)
        }
    }

    private suspend fun fetchRemoteCatalogAndCache(
        contentType: LearnContentType,
        source: PackSourceTab,
        cacheKey: String
    ): GrammarCatalogFile {
        val config = supabaseService.runtimeConfig.value
        require(config.isConfigured) {
            "Supabase connection is not configured. Open Account settings to enter your Supabase URL and Publishable Key."
        }

        val endpoint =
            "${config.url}/functions/v1/grammar-packs?action=catalog&type=${contentType.apiValue}&source=${source.apiValue}"
        val response = networkClients.unauthenticatedClient.get(endpoint) {
            header("apikey", config.anonKey)
            header("Accept", "application/json")
        }
        val body = response.bodyAsText()
        if (!response.status.isSuccess()) {
            throw IllegalStateException(extractEdgeError(body, response.status.value))
        }

        val catalog = parseCatalog(body)
        runCatching { secureStorage.write(cacheKey, body) }
            .onFailure { Logger.d("Failed to write encrypted learn catalog cache: ${it.message}") }
        return catalog
    }

    override suspend fun downloadPack(pack: RemoteGrammarPack): Result<Unit> = runCatching {
        val config = supabaseService.runtimeConfig.value
        require(config.isConfigured) {
            "Supabase connection is not configured. Open Account settings to enter your Supabase URL and Publishable Key."
        }

        val pathParam = pack.absoluteUrl.ifBlank { pack.entry.url }.encodeURLParameter()
        val endpoint =
            "${config.url}/functions/v1/grammar-packs?action=pack&type=${pack.contentType.apiValue}&source=${pack.source.apiValue}&path=$pathParam"
        val response = networkClients.unauthenticatedClient.get(endpoint) {
            header("apikey", config.anonKey)
            header("Accept", "application/json")
        }
        val body = response.bodyAsText()
        if (!response.status.isSuccess()) {
            throw IllegalStateException(extractEdgeError(body, response.status.value))
        }

        val trimmed = body.trim()
        val file = if (trimmed.startsWith("[")) {
            val pointsList = json.decodeFromString<List<GrammarPackPoint>>(trimmed)
            GrammarPackFile(
                id = pack.entry.id,
                contentType = pack.contentType.apiValue,
                title = pack.entry.title,
                level = pack.entry.level,
                description = pack.entry.description,
                creator = pack.entry.creator,
                isShared = pack.entry.isShared || pack.source == PackSourceTab.Sharing,
                version = pack.entry.version,
                points = pointsList
            )
        } else {
            json.decodeFromString<GrammarPackFile>(trimmed)
        }

        val packContentType = when {
            file.contentType.isNotBlank() -> LearnContentType.fromApiValue(file.contentType)
            pack.entry.contentType.isNotBlank() -> LearnContentType.fromApiValue(pack.entry.contentType)
            else -> pack.contentType
        }
        val creator = file.creator.ifBlank { pack.entry.creator }.trim()
        val isShared = file.isShared || pack.entry.isShared || pack.source == PackSourceTab.Sharing

        if (file.decks.isNotEmpty()) {
            // Accordion group pack
            val savedDeckIds = mutableListOf<Long>()
            file.decks.forEachIndexed { deckIdx, subDeck ->
                val subType = if (subDeck.contentType.isNotBlank()) {
                    LearnContentType.fromApiValue(subDeck.contentType)
                } else {
                    packContentType
                }
                val subPoints = mapSharedPoints(subDeck.points, subType)
                if (subPoints.isEmpty()) return@forEachIndexed
                val subRemoteId = "${pack.entry.id}__${subDeck.id.ifBlank { "d${deckIdx + 1}" }}"
                val savedId = repository.savePack(
                    remoteId = subRemoteId,
                    title = subDeck.title.ifBlank { "Deck ${deckIdx + 1}" },
                    level = subDeck.level.ifBlank { pack.entry.level },
                    description = subDeck.description,
                    sourceUrl = pack.absoluteUrl,
                    version = maxOf(pack.entry.version, subDeck.version),
                    points = subPoints
                )
                savedDeckIds.add(savedId)
                deckOrganizationRepository.setDeckMetadata(
                    scope = subType.deckScope,
                    deckId = savedId,
                    metadata = DeckExtraMetadata(
                        contentType = subType.apiValue,
                        creator = subDeck.creator.ifBlank { creator },
                        isShared = isShared
                    )
                )
            }
            require(savedDeckIds.isNotEmpty()) { "Accordion pack has no valid decks" }
            deckOrganizationRepository.createGroup(
                scope = packContentType.deckScope,
                title = pack.entry.title.ifBlank { file.title }.ifBlank { "Shared Group" },
                deckIds = savedDeckIds,
                creator = creator,
                isShared = isShared
            )
            return@runCatching
        }

        val points = mapPackPoints(file.points, packContentType)
        require(points.isNotEmpty()) { "Pack has no learning points" }

        val savedId = repository.savePack(
            remoteId = pack.entry.id,
            title = pack.entry.title.ifBlank { file.title },
            level = pack.entry.level.ifBlank { file.level },
            description = pack.entry.description.ifBlank { file.description },
            sourceUrl = pack.absoluteUrl,
            version = maxOf(pack.entry.version, file.version),
            points = points
        )
        deckOrganizationRepository.setDeckMetadata(
            scope = packContentType.deckScope,
            deckId = savedId,
            metadata = DeckExtraMetadata(
                contentType = packContentType.apiValue,
                creator = creator,
                isShared = isShared
            )
        )
        Unit
    }

    override suspend fun shareDeckToDatabase(
        contentType: LearnContentType,
        title: String,
        creator: String,
        description: String,
        level: String,
        isGroup: Boolean,
        itemCount: Int,
        payloadJson: String
    ): Result<Unit> = runCatching {
        val config = supabaseService.runtimeConfig.value
        require(config.isConfigured) {
            "Supabase connection is not configured. Open Account settings first."
        }
        val payloadObj = json.decodeFromString<JsonObject>(payloadJson)
        val bodyObj = buildJsonObject {
            put("action", "share")
            put("type", contentType.apiValue)
            put("title", title.trim())
            put("creator", creator.trim())
            put("description", description.trim())
            put("level", level.trim())
            put("isGroup", isGroup)
            put("itemCount", itemCount)
            put("payload", payloadObj)
        }
        val endpoint = "${config.url}/functions/v1/grammar-packs"
        val response = networkClients.unauthenticatedClient.post(endpoint) {
            header("apikey", config.anonKey)
            header("Authorization", "Bearer ${config.anonKey}")
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(bodyObj))
        }
        val respText = response.bodyAsText()
        if (!response.status.isSuccess()) {
            throw IllegalStateException(extractEdgeError(respText, response.status.value))
        }
    }

    override fun exportDeckToJson(
        deck: GrammarDeck,
        points: List<GrammarPoint>,
        contentType: LearnContentType,
        creator: String
    ): String {
        val dto = toSharedDeckDto(deck, points, contentType, creator)
        return json.encodeToString(dto)
    }

    override fun exportAccordionToJson(
        groupTitle: String,
        decksWithPoints: List<Pair<GrammarDeck, List<GrammarPoint>>>,
        contentType: LearnContentType,
        creator: String
    ): String {
        val dto = SharedLearnAccordionDto(
            title = groupTitle,
            contentType = contentType.apiValue,
            creator = creator,
            isShared = true,
            decks = decksWithPoints.map { (deck, points) ->
                toSharedDeckDto(deck, points, contentType, creator)
            }
        )
        return json.encodeToString(dto)
    }

    private fun toSharedDeckDto(
        deck: GrammarDeck,
        points: List<GrammarPoint>,
        contentType: LearnContentType,
        creator: String
    ): SharedLearnDeckDto {
        return SharedLearnDeckDto(
            id = deck.remoteId,
            contentType = contentType.apiValue,
            title = deck.title,
            level = deck.level,
            description = deck.description,
            creator = creator,
            isShared = creator.isNotBlank(),
            version = deck.version,
            points = points.map { pt ->
                val decoded = LearnPointExtras.decode(pt.data.nuance)
                val effectiveType = decoded?.parsedType ?: contentType
                SharedLearnPointDto(
                    key = pt.data.key,
                    title = pt.data.title,
                    structure = if (effectiveType == LearnContentType.Grammar) pt.data.structure else "",
                    meaning = if (effectiveType == LearnContentType.Grammar) pt.data.meaning else "",
                    nuance = if (effectiveType == LearnContentType.Grammar) {
                        decoded?.note ?: pt.data.nuance
                    } else "",
                    read = if (effectiveType == LearnContentType.General) decoded?.read.orEmpty().ifBlank { pt.data.structure } else "",
                    clue = if (effectiveType == LearnContentType.General) decoded?.clue.orEmpty().ifBlank { pt.data.meaning } else "",
                    situation = if (effectiveType == LearnContentType.Culture) decoded?.situation.orEmpty().ifBlank { pt.data.structure } else "",
                    dos = if (effectiveType == LearnContentType.Culture) decoded?.dos.orEmpty() else emptyList(),
                    donts = if (effectiveType == LearnContentType.Culture) decoded?.donts.orEmpty() else emptyList(),
                    note = if (effectiveType == LearnContentType.Culture) decoded?.note.orEmpty().ifBlank { pt.data.meaning } else "",
                    reference = decoded?.reference.orEmpty(),
                    examples = pt.data.examples,
                    quiz = pt.data.quiz?.let {
                        SharedLearnQuizDto(
                            question = it.question,
                            options = it.options,
                            correctIndex = it.correctIndex,
                            explanation = it.explanation
                        )
                    }
                )
            }
        )
    }

    private fun mapPackPoints(
        rawPoints: List<GrammarPackPoint>,
        contentType: LearnContentType
    ): List<GrammarPointData> {
        return rawPoints
            .mapIndexed { index, point ->
                val key = point.key.ifBlank { "point-${index + 1}" }
                val quiz = point.quiz
                    ?.takeIf { it.question.isNotBlank() && it.options.size >= 2 }
                    ?.let {
                        GrammarQuiz(
                            question = it.question,
                            options = it.options,
                            correctIndex = it.correctIndex.coerceIn(0, it.options.lastIndex),
                            explanation = it.explanation
                        )
                    }
                when (contentType) {
                    LearnContentType.General -> {
                        val readText = point.read.ifBlank { point.structure.ifBlank { point.meaning } }
                        val clueText = point.clue.ifBlank { point.nuance.ifBlank { point.meaning } }
                        val title = point.title.ifBlank { readText.truncatePreservingFurigana(40).ifBlank { key } }
                        GrammarPointData(
                            key = key,
                            title = title,
                            structure = readText,
                            meaning = clueText,
                            nuance = LearnPointExtras.encode(
                                LearnPointExtras(
                                    contentType = LearnContentType.General.apiValue,
                                    read = readText,
                                    clue = clueText,
                                    reference = point.reference.trim()
                                )
                            ),
                            examples = point.examples,
                            quiz = quiz
                        )
                    }

                    LearnContentType.Culture -> {
                        val situationText = point.situation.ifBlank { point.structure }
                        val noteText = point.note.ifBlank { point.nuance.ifBlank { point.meaning } }
                        val title = point.title.ifBlank { situationText.truncatePreservingFurigana(40).ifBlank { key } }
                        GrammarPointData(
                            key = key,
                            title = title,
                            structure = situationText,
                            meaning = noteText,
                            nuance = LearnPointExtras.encode(
                                LearnPointExtras(
                                    contentType = LearnContentType.Culture.apiValue,
                                    situation = situationText,
                                    dos = point.dos,
                                    donts = point.donts,
                                    note = noteText,
                                    reference = point.reference.trim()
                                )
                            ),
                            examples = point.examples,
                            quiz = quiz
                        )
                    }

                    LearnContentType.Grammar -> {
                        val title = point.title.ifBlank {
                            point.structure.ifBlank { point.meaning.ifBlank { key } }
                        }
                        val encodedNuance = if (point.reference.isNotBlank()) {
                            LearnPointExtras.encode(
                                LearnPointExtras(
                                    contentType = LearnContentType.Grammar.apiValue,
                                    note = point.nuance,
                                    reference = point.reference.trim()
                                )
                            )
                        } else {
                            point.nuance
                        }
                        GrammarPointData(
                            key = key,
                            title = title,
                            structure = point.structure,
                            meaning = point.meaning,
                            nuance = encodedNuance,
                            examples = point.examples,
                            quiz = quiz
                        )
                    }
                }
            }
            .filter { it.title.isNotBlank() }
            .distinctBy { it.key }
    }

    private fun mapSharedPoints(
        rawPoints: List<SharedLearnPointDto>,
        contentType: LearnContentType
    ): List<GrammarPointData> {
        return mapPackPoints(
            rawPoints.map { pt ->
                GrammarPackPoint(
                    key = pt.key,
                    title = pt.title,
                    structure = pt.structure,
                    meaning = pt.meaning,
                    nuance = pt.nuance,
                    read = pt.read,
                    clue = pt.clue,
                    situation = pt.situation,
                    dos = pt.dos,
                    donts = pt.donts,
                    note = pt.note,
                    reference = pt.reference,
                    examples = pt.examples,
                    quiz = pt.quiz?.let {
                        GrammarPackQuiz(
                            question = it.question,
                            options = it.options,
                            correctIndex = it.correctIndex,
                            explanation = it.explanation
                        )
                    }
                )
            },
            contentType
        )
    }

    private fun extractEdgeError(body: String, statusCode: Int): String {
        val parsed = runCatching {
            val obj = json.decodeFromString<JsonObject>(body)
            obj["error"]?.jsonPrimitive?.contentOrNull
                ?: obj["message"]?.jsonPrimitive?.contentOrNull
        }.getOrNull()
        return parsed ?: "Failed to load learn packs (HTTP $statusCode)"
    }

    private companion object {
        const val CATALOG_CACHE_PREFIX = "learn_catalog_v2"
    }

}
