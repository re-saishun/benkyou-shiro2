package ua.syt0r.kanji.presentation.dialog

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import ua.syt0r.kanji.core.NetworkClients
import ua.syt0r.kanji.core.jisho.JishoApiClient
import ua.syt0r.kanji.core.jisho.JishoWordEntry
import ua.syt0r.kanji.core.user_data.database.VocabCardData
import ua.syt0r.kanji.presentation.common.MultiplatformDialog
import ua.syt0r.kanji.presentation.common.resources.string.IndonesianStrings
import ua.syt0r.kanji.presentation.common.resources.string.LocalStrings

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JishoSearchDialog(
    initialQuery: String,
    onDismiss: () -> Unit,
    onSelectEntry: ((JishoWordEntry) -> Unit)? = null,
    onAddToDetail: ((JishoWordEntry) -> Unit)? = null,
    addingToDetailSlug: String? = null,
    allowSaveToDeck: Boolean = true
) {
    val networkClients = koinInject<NetworkClients>()
    val clipboardManager = LocalClipboardManager.current
    val coroutineScope = rememberCoroutineScope()
    val isIndonesian = LocalStrings.current === IndonesianStrings

    var query by remember(initialQuery) { mutableStateOf(initialQuery) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<JishoWordEntry>>(emptyList()) }
    var cardToSave by remember { mutableStateOf<VocabCardData?>(null) }

    fun runSearch(target: String) {
        val clean = target.trim()
        if (clean.isEmpty()) return
        coroutineScope.launch {
            isLoading = true
            errorMessage = null
            JishoApiClient.search(networkClients.unauthenticatedClient, clean)
                .onSuccess { results = it }
                .onFailure {
                    results = emptyList()
                    errorMessage = it.message ?: if (isIndonesian) "Gagal memuat dari Jisho" else "Failed to load from Jisho"
                }
            isLoading = false
        }
    }

    LaunchedEffect(initialQuery) {
        if (initialQuery.isNotBlank()) {
            runSearch(initialQuery)
        }
    }

    cardToSave?.let { data ->
        SaveWordDialog(
            cardData = data,
            onDismissRequest = { cardToSave = null },
            onSaved = {
                cardToSave = null
            }
        )
    }

    MultiplatformDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (isIndonesian) "Cari di Jisho" else "Search Jisho")
        },
        content = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        label = { Text(if (isIndonesian) "Kata kunci" else "Keyword") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("jisho_search_input")
                    )
                    IconButton(
                        onClick = { runSearch(query) },
                        enabled = query.isNotBlank() && !isLoading,
                        modifier = Modifier.testTag("jisho_search_submit_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = if (isIndonesian) "Cari" else "Search"
                        )
                    }
                }

                when {
                    isLoading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 120.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(32.dp))
                        }
                    }

                    errorMessage != null -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                            Button(
                                onClick = { runSearch(query) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(if (isIndonesian) "Coba lagi" else "Retry")
                            }
                        }
                    }

                    results.isEmpty() -> {
                        Text(
                            text = if (isIndonesian) "Tidak ada hasil." else "No results found.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 16.dp)
                        )
                    }

                    else -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            results.forEach { entry ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    border = BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable(enabled = onSelectEntry != null) {
                                            onSelectEntry?.invoke(entry)
                                            onDismiss()
                                        }
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = entry.primaryDisplay,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (entry.kanji != null) {
                                                    Text(
                                                        text = entry.kana,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            }

                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                if (onSelectEntry == null) {
                                                    IconButton(
                                                        onClick = {
                                                            clipboardManager.setText(
                                                                AnnotatedString("${entry.primaryDisplay} (${entry.kana}) — ${entry.primaryMeaning}")
                                                            )
                                                        },
                                                        modifier = Modifier.testTag("jisho_copy_button")
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.ContentCopy,
                                                            contentDescription = if (isIndonesian) "Salin" else "Copy",
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                }
                                                if (onAddToDetail != null && onSelectEntry == null) {
                                                    val isSavingThis = addingToDetailSlug == entry.slug
                                                    val anySaving = addingToDetailSlug != null
                                                    IconButton(
                                                        onClick = { onAddToDetail(entry) },
                                                        enabled = !anySaving,
                                                        modifier = Modifier.testTag("jisho_add_to_detail_button")
                                                    ) {
                                                        if (isSavingThis) {
                                                            CircularProgressIndicator(
                                                                modifier = Modifier.size(18.dp),
                                                                strokeWidth = 2.dp
                                                            )
                                                        } else {
                                                            Icon(
                                                                imageVector = Icons.Default.Save,
                                                                contentDescription = if (isIndonesian) "Tambah ke detail" else "Add to detail",
                                                                modifier = Modifier.size(19.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                                if (allowSaveToDeck && onSelectEntry == null) {
                                                    IconButton(
                                                        onClick = {
                                                            cardToSave = VocabCardData(
                                                                kanjiReading = entry.kanji,
                                                                kanaReading = entry.kana,
                                                                meaning = entry.meanings.take(3).joinToString(", "),
                                                                dictionaryId = null
                                                            )
                                                        },
                                                        modifier = Modifier.testTag("jisho_add_to_deck_button")
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.Add,
                                                            contentDescription = if (isIndonesian) "Tambah ke deck" else "Add to deck",
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        if (entry.isCommon || entry.jlpt.isNotEmpty()) {
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                if (entry.isCommon) {
                                                    Surface(
                                                        shape = RoundedCornerShape(6.dp),
                                                        color = MaterialTheme.colorScheme.primaryContainer
                                                    ) {
                                                        Text(
                                                            text = "common",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                                entry.jlpt.take(2).forEach { tag ->
                                                    Surface(
                                                        shape = RoundedCornerShape(6.dp),
                                                        color = MaterialTheme.colorScheme.secondaryContainer
                                                    ) {
                                                        Text(
                                                            text = tag.uppercase(),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        Text(
                                            text = entry.meanings.take(5).joinToString("; "),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )

                                        if (entry.partsOfSpeech.isNotEmpty()) {
                                            Text(
                                                text = entry.partsOfSpeech.take(3).joinToString(" · "),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        buttons = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(if (isIndonesian) "Tutup" else "Close")
            }
        }
    )
}
