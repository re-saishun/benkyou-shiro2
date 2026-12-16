package ua.syt0r.kanji.core.packs

import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.encodeURLParameter
import io.ktor.http.isSuccess
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import ua.syt0r.kanji.core.NetworkClients
import ua.syt0r.kanji.core.logger.Logger
import ua.syt0r.kanji.core.security.SecureStorage
import ua.syt0r.kanji.core.supabase.SupabaseService
import ua.syt0r.kanji.core.user_data.database.LetterPracticeRepository
import ua.syt0r.kanji.core.user_data.database.VocabCardData
import ua.syt0r.kanji.core.user_data.database.VocabPracticeRepository

enum class StudyPackCategory(
    val queryParam: String,
    val cacheKey: String,
    val installedMetaKey: String
) {
    Letters(
        queryParam = "letters",
        cacheKey = "letters_catalog_v1",
        installedMetaKey = "letters_installed_packs_v1"
    ),
    Vocab(
        queryParam = "vocab",
        cacheKey = "vocab_catalog_v1",
        installedMetaKey = "vocab_installed_packs_v1"
    )
}

@Serializable
data class StudyPackCatalogEntry(
    val id: String,
    val title: String,
    val level: String = "",
    val description: String = "",
    val version: Int = 1,
    val url: String,
    val itemCount: Int = 0
)

@Serializable
private data class InstalledStudyPackMeta(
    val deckId: Long,
    val version: Int
)

enum class StudyPackStatus {
    NotDownloaded,
    Downloaded,
    UpdateAvailable
}

data class RemoteStudyPack(
    val entry: StudyPackCatalogEntry,
    val status: StudyPackStatus
)

interface StudyPacksService {
    suspend fun fetchCatalog(
        category: StudyPackCategory,
        forceRefresh: Boolean = false
    ): Result<List<RemoteStudyPack>>

    suspend fun downloadPack(
        category: StudyPackCategory,
        pack: RemoteStudyPack
    ): Result<Unit>
}

class DefaultStudyPacksService(
    private val networkClients: NetworkClients,
    private val letterPracticeRepository: LetterPracticeRepository,
    private val vocabPracticeRepository: VocabPracticeRepository,
    private val supabaseService: SupabaseService,
    private val secureStorage: SecureStorage
) : StudyPacksService {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    override suspend fun fetchCatalog(
        category: StudyPackCategory,
        forceRefresh: Boolean
    ): Result<List<RemoteStudyPack>> = runCatching {
        val cachedBody = if (!forceRefresh) {
            runCatching { secureStorage.read(category.cacheKey) }.getOrNull()
        } else {
            null
        }

        val entries = cachedBody
            ?.takeIf { it.isNotBlank() }
            ?.let { runCatching { parseCatalogEntries(it) }.getOrNull() }
            ?.takeIf { it.isNotEmpty() }
            ?: fetchRemoteCatalogAndCache(category)

        val existingDeckIds = when (category) {
            StudyPackCategory.Letters -> letterPracticeRepository.getDecks().map { it.id }.toSet()
            StudyPackCategory.Vocab -> vocabPracticeRepository.getDecks().map { it.id }.toSet()
        }

        val installed = readInstalledMeta(category)
            .filterValues { it.deckId in existingDeckIds }

        entries.map { entry ->
            val meta = installed[entry.id]
            val status = when {
                meta == null -> StudyPackStatus.NotDownloaded
                entry.version > meta.version -> StudyPackStatus.UpdateAvailable
                else -> StudyPackStatus.Downloaded
            }
            RemoteStudyPack(entry = entry, status = status)
        }
    }

    override suspend fun downloadPack(
        category: StudyPackCategory,
        pack: RemoteStudyPack
    ): Result<Unit> = runCatching {
        val config = supabaseService.runtimeConfig.value
        require(config.isConfigured) {
            "Supabase connection is not configured. Open Settings -> Account to configure your URL and key."
        }

        val pathParam = pack.entry.url.encodeURLParameter()
        val endpoint =
            "${config.url}/functions/v1/grammar-packs?action=pack&type=${category.queryParam}&path=$pathParam"
        val response = networkClients.unauthenticatedClient.get(endpoint) {
            header("apikey", config.anonKey)
            header("Authorization", "Bearer ${config.anonKey}")
            header("Accept", "application/json")
        }
        val body = response.bodyAsText()
        if (!response.status.isSuccess()) {
            throw IllegalStateException(extractEdgeError(body, response.status.value))
        }

        val root = json.parseToJsonElement(body.trim())
        val deckTitle = pack.entry.title.ifBlank {
            (root as? JsonObject)?.get("title")?.jsonPrimitive?.contentOrNull.orEmpty()
        }.ifBlank { pack.entry.id }
        val resolvedVersion = maxOf(
            pack.entry.version,
            (root as? JsonObject)?.get("version")?.jsonPrimitive?.intOrNull ?: 1
        )

        val installed = readInstalledMeta(category).toMutableMap()

        when (category) {
            StudyPackCategory.Letters -> {
                val characters = extractLetterCharacters(root)
                require(characters.isNotEmpty()) { "Pack contains no characters" }

                val existingIds = letterPracticeRepository.getDecks().map { it.id }.toSet()
                val currentMeta = installed[pack.entry.id]?.takeIf { it.deckId in existingIds }

                val deckId = if (currentMeta != null) {
                    val existingChars = letterPracticeRepository
                        .getDeckCharacters(currentMeta.deckId)
                        .toSet()
                    val toAdd = characters.filterNot { it in existingChars }
                    letterPracticeRepository.updateDeck(
                        id = currentMeta.deckId,
                        title = deckTitle,
                        charactersToAdd = toAdd,
                        charactersToRemove = emptyList()
                    )
                    currentMeta.deckId
                } else {
                    val uniqueTitle = resolveUniqueTitle(
                        baseTitle = deckTitle,
                        existingTitles = letterPracticeRepository.getDecks().map { it.name }.toSet()
                    )
                    letterPracticeRepository.createDeck(
                        title = uniqueTitle,
                        characters = characters
                    )
                    letterPracticeRepository.getDecks()
                        .lastOrNull { it.name == uniqueTitle }?.id
                        ?: letterPracticeRepository.getDecks().maxBy { it.id }.id
                }

                installed[pack.entry.id] = InstalledStudyPackMeta(
                    deckId = deckId,
                    version = resolvedVersion
                )
            }

            StudyPackCategory.Vocab -> {
                val words = extractVocabWords(root)
                require(words.isNotEmpty()) { "Pack contains no vocabulary cards" }

                val existingIds = vocabPracticeRepository.getDecks().map { it.id }.toSet()
                val currentMeta = installed[pack.entry.id]?.takeIf { it.deckId in existingIds }

                val deckId = if (currentMeta != null) {
                    val existingCards = vocabPracticeRepository.getAllCards()
                        .filter { it.deckId == currentMeta.deckId }
                    val existingKeys = existingCards.map {
                        (it.data.kanjiReading ?: "") to it.data.kanaReading
                    }.toSet()
                    val toAdd = words.filterNot {
                        ((it.kanjiReading ?: "") to it.kanaReading) in existingKeys
                    }
                    vocabPracticeRepository.updateDeck(
                        id = currentMeta.deckId,
                        title = deckTitle,
                        cardsToAdd = toAdd,
                        cardsToUpdate = emptyList(),
                        cardsToRemove = emptyList()
                    )
                    currentMeta.deckId
                } else {
                    val uniqueTitle = resolveUniqueTitle(
                        baseTitle = deckTitle,
                        existingTitles = vocabPracticeRepository.getDecks().map { it.title }.toSet()
                    )
                    vocabPracticeRepository.createDeck(
                        title = uniqueTitle,
                        words = words
                    )
                    vocabPracticeRepository.getDecks()
                        .lastOrNull { it.title == uniqueTitle }?.id
                        ?: vocabPracticeRepository.getDecks().maxBy { it.id }.id
                }

                installed[pack.entry.id] = InstalledStudyPackMeta(
                    deckId = deckId,
                    version = resolvedVersion
                )
            }
        }

        writeInstalledMeta(category, installed)
    }

    private suspend fun fetchRemoteCatalogAndCache(
        category: StudyPackCategory
    ): List<StudyPackCatalogEntry> {
        val config = supabaseService.runtimeConfig.value
        require(config.isConfigured) {
            "Supabase connection is not configured. Open Settings -> Account to configure your URL and key."
        }

        val endpoint =
            "${config.url}/functions/v1/grammar-packs?action=catalog&type=${category.queryParam}"
        val response = networkClients.unauthenticatedClient.get(endpoint) {
            header("apikey", config.anonKey)
            header("Authorization", "Bearer ${config.anonKey}")
            header("Accept", "application/json")
        }
        val body = response.bodyAsText()
        if (!response.status.isSuccess()) {
            throw IllegalStateException(extractEdgeError(body, response.status.value))
        }

        val entries = parseCatalogEntries(body)
        runCatching { secureStorage.write(category.cacheKey, body) }
            .onFailure { Logger.d("Failed to write pack catalog cache: ${it.message}") }
        return entries
    }

    private fun parseCatalogEntries(body: String): List<StudyPackCatalogEntry> {
        val root = json.parseToJsonElement(body.trim())
        val array = when (root) {
            is JsonArray -> root
            is JsonObject -> root["packs"]?.jsonArray ?: JsonArray(emptyList())
            else -> JsonArray(emptyList())
        }
        return array.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val id = obj.string("id") ?: return@mapNotNull null
            val title = obj.string("title") ?: id
            val url = obj.string("url") ?: return@mapNotNull null
            val level = obj.string("level").orEmpty()
            val description = obj.string("description").orEmpty()
            val version = obj.int("version") ?: 1
            val itemCount = obj.int("itemCount")
                ?: obj.int("pointCount")
                ?: obj.int("wordsCount")
                ?: obj.int("characterCount")
                ?: obj.int("count")
                ?: 0
            StudyPackCatalogEntry(
                id = id,
                title = title,
                level = level,
                description = description,
                version = version,
                url = url,
                itemCount = itemCount
            )
        }
    }

    private fun extractLetterCharacters(root: JsonElement): List<String> {
        val array = when (root) {
            is JsonArray -> root
            is JsonObject -> {
                root["characters"] as? JsonArray
                    ?: root["letters"] as? JsonArray
                    ?: root["items"] as? JsonArray
                    ?: JsonArray(emptyList())
            }
            else -> JsonArray(emptyList())
        }
        return array.mapNotNull { item ->
            when (item) {
                is JsonPrimitive -> item.contentOrNull?.trim()
                is JsonObject -> item.string("character")
                    ?: item.string("kanji")
                    ?: item.string("kana")
                    ?: item.string("char")
                    ?: item.string("value")
                else -> null
            }?.takeIf { it.isNotBlank() }
        }.distinct()
    }

    private fun extractVocabWords(root: JsonElement): List<VocabCardData> {
        val array = when (root) {
            is JsonArray -> root
            is JsonObject -> {
                root["words"] as? JsonArray
                    ?: root["cards"] as? JsonArray
                    ?: root["entries"] as? JsonArray
                    ?: root["items"] as? JsonArray
                    ?: JsonArray(emptyList())
            }
            else -> JsonArray(emptyList())
        }
        return array.mapNotNull { item ->
            val obj = item as? JsonObject ?: return@mapNotNull null
            val kanji = (obj.string("kanjiReading")
                ?: obj.string("kanji")
                ?: obj.string("word"))
                ?.takeIf { it.isNotBlank() }
            val kana = (obj.string("kanaReading")
                ?: obj.string("kana")
                ?: obj.string("reading"))
                ?.takeIf { it.isNotBlank() }
                ?: kanji
                ?: return@mapNotNull null
            val meaning = (obj.string("meaning")
                ?: obj.string("gloss")
                ?: obj.string("english"))
                ?.takeIf { it.isNotBlank() }
            val dictionaryId = obj.long("dictionaryId")
                ?: obj.long("wordId")
                ?: obj.long("id")
            VocabCardData(
                kanjiReading = kanji,
                kanaReading = kana,
                meaning = meaning,
                dictionaryId = dictionaryId
            )
        }.distinctBy { (it.kanjiReading ?: "") to it.kanaReading }
    }

    private fun resolveUniqueTitle(baseTitle: String, existingTitles: Set<String>): String {
        if (baseTitle !in existingTitles) return baseTitle
        var suffix = 2
        while ("$baseTitle ($suffix)" in existingTitles) {
            suffix++
        }
        return "$baseTitle ($suffix)"
    }

    private suspend fun readInstalledMeta(
        category: StudyPackCategory
    ): Map<String, InstalledStudyPackMeta> {
        val raw = runCatching { secureStorage.read(category.installedMetaKey) }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: return emptyMap()
        return runCatching {
            json.decodeFromString<Map<String, InstalledStudyPackMeta>>(raw)
        }.getOrDefault(emptyMap())
    }

    private suspend fun writeInstalledMeta(
        category: StudyPackCategory,
        meta: Map<String, InstalledStudyPackMeta>
    ) {
        runCatching {
            secureStorage.write(category.installedMetaKey, json.encodeToString(meta))
        }.onFailure { Logger.d("Failed to write installed pack metadata: ${it.message}") }
    }

    private fun extractEdgeError(body: String, statusCode: Int): String {
        val parsed = runCatching {
            val obj = json.decodeFromString<JsonObject>(body)
            obj["error"]?.jsonPrimitive?.contentOrNull
                ?: obj["message"]?.jsonPrimitive?.contentOrNull
        }.getOrNull()
        return parsed ?: "Failed to load packs (HTTP $statusCode)"
    }

    private fun JsonObject.string(key: String): String? =
        this[key]?.jsonPrimitive?.contentOrNull?.trim()

    private fun JsonObject.int(key: String): Int? =
        this[key]?.jsonPrimitive?.intOrNull

    private fun JsonObject.long(key: String): Long? =
        this[key]?.jsonPrimitive?.longOrNull

}
