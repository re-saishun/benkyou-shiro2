package ua.syt0r.kanji.presentation.screen.main.screen.home.screen.search.use_case

import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import ua.syt0r.kanji.core.app_data.AppDataRepository
import ua.syt0r.kanji.core.japanese.isKana
import ua.syt0r.kanji.core.japanese.toSearchQueryVariants
import ua.syt0r.kanji.presentation.common.PaginatableJapaneseWordList
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.search.SearchScreenContract

class SearchScreenProcessInputUseCase(
    private val appDataRepository: AppDataRepository
) : SearchScreenContract.ProcessInputUseCase {

    override suspend fun process(
        input: String
    ): SearchScreenContract.ScreenState = coroutineScope {
        val variants = input.toSearchQueryVariants()

        val knownCharactersDeferred = async {
            val charSource = variants.firstOrNull { it != input } ?: input
            val distinctStrings = charSource.map { it.toString() }.distinct()
            if (distinctStrings.isEmpty()) return@async emptyList()

            val strokeCounts = appDataRepository.getStrokeCounts(distinctStrings)
            val charactersWithStrokes = strokeCounts.keys
            val nonKanaWithStrokes = distinctStrings
                .filter { it.length == 1 && !it[0].isKana() && it in charactersWithStrokes }
            val charactersWithReadings = if (nonKanaWithStrokes.isEmpty()) {
                emptySet()
            } else {
                appDataRepository.getCharactersWithReadings(nonKanaWithStrokes)
            }

            val knownSet = distinctStrings.filter { ch ->
                ch in charactersWithStrokes &&
                        ((ch.length == 1 && ch[0].isKana()) || ch in charactersWithReadings)
            }.toSet()

            charSource.map { it.toString() }.filter { it in knownSet }
        }

        val wordsDeferred = async {
            if (variants.isEmpty()) {
                0 to emptyList()
            } else {
                val limit = SearchScreenContract.InitialWordsCount
                val merged = linkedMapOf<Long, ua.syt0r.kanji.core.app_data.data.JapaneseWord>()
                var totalCount = 0
                // Prefer converted kana variants first for romaji queries so Japanese matches rise to top
                val orderedVariants = if (variants.size > 1) {
                    variants.drop(1) + variants.first()
                } else {
                    variants
                }
                for (variant in orderedVariants) {
                    val count = appDataRepository.getWordsWithTextCount(variant)
                    totalCount = maxOf(totalCount, count)
                    if (merged.size < limit) {
                        val batch = appDataRepository.getWordsWithText(
                            text = variant,
                            limit = limit
                        )
                        for (word in batch) {
                            merged.putIfAbsent(word.id, word)
                            if (merged.size >= limit) break
                        }
                    }
                }
                val finalCount = if (orderedVariants.size == 1) totalCount else maxOf(totalCount, merged.size)
                finalCount to merged.values.toList()
            }
        }

        val (wordsCount, words) = wordsDeferred.await()

        SearchScreenContract.ScreenState(
            isLoading = false,
            characters = knownCharactersDeferred.await(),
            words = mutableStateOf(PaginatableJapaneseWordList(wordsCount, words)),
            query = input
        )
    }

}
