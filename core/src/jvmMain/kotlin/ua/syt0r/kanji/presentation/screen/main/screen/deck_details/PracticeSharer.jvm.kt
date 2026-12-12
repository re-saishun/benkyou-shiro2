package ua.syt0r.kanji.presentation.screen.main.screen.deck_details

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection

@Composable
actual fun rememberPracticeSharer(snackbarHostState: SnackbarHostState): PracticeSharer {
    val scope = rememberCoroutineScope()
    return remember(snackbarHostState, scope) {
        object : PracticeSharer {
            override fun share(data: String) {
                Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(data), null)
                scope.launch { snackbarHostState.showSnackbar("Copied to clipboard") }
            }
        }
    }
}
