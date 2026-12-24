package ua.syt0r.kanji.core.jisho

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

data class JishoWordEntry(
    val slug: String,
    val kanji: String?,
    val kana: String,
    val meanings: List<String>,
    val partsOfSpeech: List<String>,
    val jlpt: List<String>,
    val isCommon: Boolean
) {
    val primaryDisplay: String get() = kanji ?: kana
    val primaryMeaning: String get() = meanings.joinToString("; ")
}

@Serializable
private data class JishoApiResponse(
    val data: List<JishoApiData> = emptyList()
)

@Serializable
private data class JishoApiData(
    val slug: String = "",
    @SerialName("is_common") val isCommon: Boolean = false,
    val jlpt: List<String> = emptyList(),
    val japanese: List<JishoJapanese> = emptyList(),
    val senses: List<JishoSense> = emptyList()
)

@Serializable
private data class JishoJapanese(
    val word: String? = null,
    val reading: String? = null
)

@Serializable
private data class JishoSense(
    @SerialName("english_definitions") val englishDefinitions: List<String> = emptyList(),
    @SerialName("parts_of_speech") val partsOfSpeech: List<String> = emptyList()
)

object JishoApiClient {

    private const val SEARCH_URL = "https://jisho.org/api/v1/search/words"

    private val json = Json {
        ignoreUnknownKeys = true
    }

    suspend fun search(
        httpClient: HttpClient,
        keyword: String,
        limit: Int = 15
    ): Result<List<JishoWordEntry>> = withContext(Dispatchers.IO) {
        val clean = keyword.trim()
        if (clean.isEmpty()) return@withContext Result.success(emptyList())

        runCatching {
            val response = httpClient.get(SEARCH_URL) {
                parameter("keyword", clean)
            }
            if (!response.status.isSuccess()) {
                error("HTTP ${response.status.value}")
            }
            val parsed = json.decodeFromString<JishoApiResponse>(response.bodyAsText())
            parsed.data.take(limit).mapNotNull { item ->
                val jp = item.japanese.firstOrNull()
                val kana = jp?.reading?.takeIf { it.isNotBlank() }
                    ?: jp?.word?.takeIf { it.isNotBlank() }
                    ?: item.slug.takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                val kanji = jp?.word?.takeIf { it.isNotBlank() && it != kana }
                val meanings = item.senses
                    .flatMap { it.englishDefinitions }
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()
                val pos = item.senses
                    .flatMap { it.partsOfSpeech }
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()
                JishoWordEntry(
                    slug = item.slug,
                    kanji = kanji,
                    kana = kana,
                    meanings = meanings,
                    partsOfSpeech = pos,
                    jlpt = item.jlpt,
                    isCommon = item.isCommon
                )
            }
        }
    }
}
