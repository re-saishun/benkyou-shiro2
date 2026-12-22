package ua.syt0r.kanji.presentation.screen.main.screen.home.screen.search.use_case

import androidx.compose.runtime.MutableState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import ua.syt0r.kanji.core.app_data.AppDataRepository
import ua.syt0r.kanji.core.japanese.toSearchQueryVariants
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.search.SearchScreenContract

class SearchScreenLoadMoreWordsUseCase(
    private val appDataRepository: AppDataRepository
) : SearchScreenContract.LoadMoreWordsUseCase {

    override suspend fun loadMore(state: SearchScreenContract.ScreenState) {
        val wordsState = state.words as MutableState
        val currentWords = wordsState.value
        val variants = state.query.toSearchQueryVariants()
        val primaryQuery = if (variants.size > 1) variants[1] else state.query
        wordsState.value = withContext(Dispatchers.IO) {
            val existingIds = currentWords.items.mapTo(mutableSetOf()) { it.id }
            val loaded = appDataRepository.getWordsWithText(
                text = primaryQuery,
                offset = currentWords.items.size,
                limit = SearchScreenContract.LoadMoreWordsCount
            ).filter { existingIds.add(it.id) }
            currentWords.copy(items = currentWords.items + loaded)
        }
    }

}