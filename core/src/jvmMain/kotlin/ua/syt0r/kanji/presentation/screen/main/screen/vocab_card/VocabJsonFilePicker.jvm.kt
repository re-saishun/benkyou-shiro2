package ua.syt0r.kanji.presentation.screen.main.screen.vocab_card

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import javax.swing.JFileChooser

@Composable
actual fun rememberJsonFilePicker(
    onFileLoaded: (content: String) -> Unit,
    onError: (message: String) -> Unit
): () -> Unit = remember(onFileLoaded, onError) {
    {
        val chooser = JFileChooser()
        if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
            runCatching { chooser.selectedFile.readText(Charsets.UTF_8) }
                .onSuccess(onFileLoaded)
                .onFailure { onError(it.message ?: "Failed to open file") }
        }
    }
}
