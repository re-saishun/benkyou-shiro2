package ua.syt0r.kanji.presentation.screen.main.screen.live_room

import org.koin.dsl.module
import ua.syt0r.kanji.presentation.multiplatformViewModel
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.memorize.LiveTestSetupViewModel

val liveRoomScreenModule = module {

    multiplatformViewModel<LiveRoomScreenContract.ViewModel> {
        LiveRoomViewModel(
            viewModelScope = it.component1(),
            repository = get(),
            testHistoryRepository = get(),
            supabaseService = get()
        )
    }

    multiplatformViewModel<LiveTestSetupViewModel> {
        LiveTestSetupViewModel(
            viewModelScope = it.component1(),
            questionBuilder = get(),
            repository = get(),
            letterSrsManager = get(),
            vocabSrsManager = get()
        )
    }

}
