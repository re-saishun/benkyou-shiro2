package ua.syt0r.kanji.core.grammar

import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.encodeURLParameter
import io.ktor.http.isSuccess
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import ua.syt0r.kanji.core.NetworkClients
import ua.syt0r.kanji.core.logger.Logger
import ua.syt0r.kanji.core.security.SecureStorage
import ua.syt0r.kanji.core.supabase.SupabaseService
import ua.syt0r.kanji.core.user_data.database.GrammarExample
import ua.syt0r.kanji.core.user_data.database.GrammarPointData
import ua.syt0r.kanji.core.user_data.database.GrammarPracticeRepository
import ua.syt0r.kanji.core.user_data.database.GrammarQuiz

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
    val pointCount: Int = 0
)

@Serializable
data class GrammarPackFile(
    val id: String = "",
    val title: String = "",
    val level: String = "",
    val description: String = "",
    val version: Int = 1,
    val points: List<GrammarPackPoint> = emptyList()
)

@Serializable
data class GrammarPackPoint(
    val key: String = "",
    val title: String = "",
    val structure: String = "",
    val meaning: String = "",
    val nuance: String = "",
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
    val status: GrammarPackStatus
)

interface GrammarCatalogService {
    suspend fun fetchCatalog(forceRefresh: Boolean = false): Result<List<RemoteGrammarPack>>
    suspend fun downloadPack(pack: RemoteGrammarPack): Result<Unit>
}

class DefaultGrammarCatalogService(
    private val networkClients: NetworkClients,
    private val repository: GrammarPracticeRepository,
    private val supabaseService: SupabaseService,
    private val secureStorage: SecureStorage
) : GrammarCatalogService {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    override suspend fun fetchCatalog(
        forceRefresh: Boolean
    ): Result<List<RemoteGrammarPack>> = runCatching {
        val cachedBody = if (!forceRefresh) {
            runCatching { secureStorage.read(CATALOG_CACHE_KEY) }.getOrNull()
        } else {
            null
        }

        val catalog = cachedBody
            ?.takeIf { it.isNotBlank() }
            ?.let { bodyText ->
                runCatching {
                    val trimmed = bodyText.trim()
                    if (trimmed.startsWith("[")) {
                        GrammarCatalogFile(packs = json.decodeFromString<List<GrammarCatalogEntry>>(trimmed))
                    } else {
                        json.decodeFromString<GrammarCatalogFile>(trimmed)
                    }
                }.getOrNull()?.takeIf { it.packs.isNotEmpty() }
            }
            ?: fetchRemoteCatalogAndCache()

        val localDecks = repository.getDecks().associateBy { it.remoteId }

        catalog.packs.map { entry ->
            val local = localDecks[entry.id]
            RemoteGrammarPack(
                entry = entry,
                absoluteUrl = entry.url,
                status = when {
                    local == null -> GrammarPackStatus.NotDownloaded
                    entry.version > local.version -> GrammarPackStatus.UpdateAvailable
                    else -> GrammarPackStatus.Downloaded
                }
            )
        }
    }

    private suspend fun fetchRemoteCatalogAndCache(): GrammarCatalogFile {
        val config = supabaseService.runtimeConfig.value
        require(config.isConfigured) {
            "Supabase connection is not configured. Open Account settings to enter your Supabase URL and Publishable Key."
        }

        val endpoint = "${config.url}/functions/v1/grammar-packs?action=catalog"
        val response = networkClients.unauthenticatedClient.get(endpoint) {
            header("apikey", config.anonKey)
            header("Accept", "application/json")
        }
        val body = response.bodyAsText()
        if (!response.status.isSuccess()) {
            throw IllegalStateException(extractEdgeError(body, response.status.value))
        }

        val trimmed = body.trim()
        val catalog = if (trimmed.startsWith("[")) {
            val packsList = json.decodeFromString<List<GrammarCatalogEntry>>(trimmed)
            GrammarCatalogFile(packs = packsList)
        } else {
            json.decodeFromString<GrammarCatalogFile>(trimmed)
        }

        runCatching { secureStorage.write(CATALOG_CACHE_KEY, body) }
            .onFailure { Logger.d("Failed to write encrypted grammar catalog cache: ${it.message}") }
        return catalog
    }

    override suspend fun downloadPack(pack: RemoteGrammarPack): Result<Unit> = runCatching {
        val config = supabaseService.runtimeConfig.value
        require(config.isConfigured) {
            "Supabase connection is not configured. Open Account settings to enter your Supabase URL and Publishable Key."
        }

        val pathParam = pack.absoluteUrl.ifBlank { pack.entry.url }.encodeURLParameter()
        val endpoint = "${config.url}/functions/v1/grammar-packs?action=pack&path=$pathParam"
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
                title = pack.entry.title,
                level = pack.entry.level,
                description = pack.entry.description,
                version = pack.entry.version,
                points = pointsList
            )
        } else {
            json.decodeFromString<GrammarPackFile>(trimmed)
        }

        val points = file.points
            .mapIndexed { index, point ->
                val key = point.key.ifBlank { "point-${index + 1}" }
                val title = point.title.ifBlank { point.structure.ifBlank { point.meaning.ifBlank { key } } }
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
                GrammarPointData(
                    key = key,
                    title = title,
                    structure = point.structure,
                    meaning = point.meaning,
                    nuance = point.nuance,
                    examples = point.examples,
                    quiz = quiz
                )
            }
            .filter { it.title.isNotBlank() }
            .distinctBy { it.key }

        require(points.isNotEmpty()) { "Pack has no grammar points" }

        repository.savePack(
            remoteId = pack.entry.id,
            title = pack.entry.title.ifBlank { file.title },
            level = pack.entry.level.ifBlank { file.level },
            description = pack.entry.description.ifBlank { file.description },
            sourceUrl = pack.absoluteUrl,
            version = maxOf(pack.entry.version, file.version),
            points = points
        )
        Unit
    }

    private fun extractEdgeError(body: String, statusCode: Int): String {
        val parsed = runCatching {
            val obj = json.decodeFromString<JsonObject>(body)
            obj["error"]?.jsonPrimitive?.contentOrNull
                ?: obj["message"]?.jsonPrimitive?.contentOrNull
        }.getOrNull()
        return parsed ?: "Failed to load grammar packs (HTTP $statusCode)"
    }

    private companion object {
        const val CATALOG_CACHE_KEY = "grammar_catalog_v1"
    }

}
