package ua.syt0r.kanji.presentation.screen.main.screen.vocab_card

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import ua.syt0r.kanji.Res
import ua.syt0r.kanji.core.user_data.database.VocabCardData
import ua.syt0r.kanji.presentation.common.AppCheckBox
import ua.syt0r.kanji.presentation.common.AppDropdownMenu
import ua.syt0r.kanji.presentation.common.AppDropdownMenuItem
import ua.syt0r.kanji.presentation.common.AppListItem
import ua.syt0r.kanji.presentation.common.AppTextField
import ua.syt0r.kanji.presentation.common.resources.string.IndonesianStrings
import ua.syt0r.kanji.presentation.common.resources.string.LocalStrings
import ua.syt0r.kanji.presentation.common.theme.Dimens
import ua.syt0r.kanji.presentation.common.theme.neutralButtonColors
import ua.syt0r.kanji.presentation.common.ui.FancyLoading
import ua.syt0r.kanji.presentation.dialog.JishoSearchDialog
import ua.syt0r.kanji.presentation.dialog.SaveWordDialog
import ua.syt0r.kanji.presentation.getMultiplatformViewModel
import ua.syt0r.kanji.presentation.screen.main.MainNavigationState
import ua.syt0r.kanji.presentation.screen.main.screen.vocab_card.VocabCardScreenContract.ScreenState
import ua.syt0r.kanji.presentation.screen.main.screen.vocab_card.VocabCardScreenContract.VocabCardResultStorage
import ua.syt0r.kanji.vocab_card_action_add
import ua.syt0r.kanji.vocab_card_action_edit
import ua.syt0r.kanji.vocab_card_action_save
import ua.syt0r.kanji.vocab_card_dictionary_meaning
import ua.syt0r.kanji.vocab_card_kana
import ua.syt0r.kanji.vocab_card_kanji
import ua.syt0r.kanji.vocab_card_meaning
import ua.syt0r.kanji.vocab_card_title

@Composable
fun VocabCardScreen(
    navigationState: MainNavigationState,
    screenMode: VocabCardScreenMode,
    cardData: SuggestedVocabCardData
) {

    LaunchedEffect(Unit) {
        VocabCardResultStorage.resetResult()
    }

    val viewModel = getMultiplatformViewModel<VocabCardScreenContract.ViewModel>(
        screenMode,
        cardData
    )
    val screenState = viewModel.state.collectAsState()
    ScreenUI(
        screenState = screenState,
        navigateBack = { navigationState.navigateBack() },
        setResultAndLeave = { result ->
            VocabCardResultStorage.setResult(result)
            navigationState.navigateBack()
        }
    )

}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScreenUI(
    screenState: State<ScreenState>,
    navigateBack: () -> Unit,
    setResultAndLeave: (VocabCardEditResult) -> Unit
) {

    var showImportDialog by remember { mutableStateOf(false) }

    if (showImportDialog) {
        VocabImportDialog(
            onDismissRequest = { showImportDialog = false },
            onImportCards = { cards ->
                if (cards.isNotEmpty()) {
                    val result = VocabCardEditResult.Multiple(cards)
                    setResultAndLeave(result)
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(Res.string.vocab_card_title),
                    )
                },
                navigationIcon = {
                    IconButton(onClick = navigateBack) {
                        Icon(Icons.AutoMirrored.Default.ArrowBack, null)
                    }
                },
                actions = {
                    IconButton(onClick = { showImportDialog = true }) {
                        Icon(
                            imageVector = Icons.Default.FileOpen,
                            contentDescription = "Import JSON"
                        )
                    }
                }
            )
        }
    ) {

        ScreenContent(it, screenState) { screenState ->

            val labelStyle = MaterialTheme.typography.labelMedium
            val textFieldModifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceVariant)

            CompactCheckBoxRow(
                text = stringResource(Res.string.vocab_card_kanji),
                checked = screenState.kanjiEnabled
            )

            AppListItem {
                AppTextField(
                    value = screenState.kanji.value,
                    onValueChange = { screenState.kanji.value = it },
                    readOnly = screenState.kanjiEnabled.value.not(),
                    trailingContent = {
                        ReadingSuggestionButton(
                            fieldValue = screenState.kanji,
                            options = screenState.kanjiOptions,
                            enabled = screenState.kanjiOptions.isNotEmpty()
                        )
                    },
                    modifier = textFieldModifier
                )
            }

            AppListItem {
                Text(
                    text = stringResource(Res.string.vocab_card_kana),
                    style = labelStyle
                )
            }

            AppListItem {
                AppTextField(
                    value = screenState.kana.value,
                    onValueChange = { screenState.kana.value = it },
                    trailingContent = {
                        ReadingSuggestionButton(
                            fieldValue = screenState.kana,
                            options = screenState.kanaOptions,
                            enabled = screenState.kanaOptions.isNotEmpty()
                        )
                    },
                    modifier = textFieldModifier
                )
            }

            AppListItem {
                Text(
                    text = stringResource(Res.string.vocab_card_meaning),
                    style = labelStyle
                )
            }

            AppListItem {
                val meaning = screenState.meaningData.selectedMeaning
                val readOnly = screenState.meaningData.useDictionaryMeaning.value
                AppTextField(
                    value = meaning.value,
                    onValueChange = { meaning.value = it },
                    readOnly = readOnly,
                    trailingContent = {
                        MeaningSuggestionButton(
                            fieldValue = meaning,
                            options = screenState.meaningData.meaningOptions,
                            readOnly = readOnly
                        )
                    },
                    modifier = textFieldModifier
                )
            }

            if (screenState.meaningData.dictionaryMeaning != null) {
                CompactCheckBoxRow(
                    text = stringResource(Res.string.vocab_card_dictionary_meaning),
                    checked = screenState.meaningData.useDictionaryMeaning
                )
            }

            val isIndonesian = LocalStrings.current === IndonesianStrings
            var showJishoDialog by remember { mutableStateOf(false) }

            if (showJishoDialog) {
                val initialQuery = screenState.kanji.value
                    .takeIf { screenState.kanjiEnabled.value && it.isNotBlank() }
                    ?: screenState.kana.value
                JishoSearchDialog(
                    initialQuery = initialQuery,
                    onDismiss = { showJishoDialog = false },
                    onSelectEntry = { entry ->
                        if (entry.kanji != null) {
                            screenState.kanjiEnabled.value = true
                            screenState.kanji.value = entry.kanji
                        } else {
                            screenState.kanjiEnabled.value = false
                            screenState.kanji.value = ""
                        }
                        screenState.kana.value = entry.kana
                        screenState.meaningData.useDictionaryMeaning.value = false
                        screenState.meaningData.selectedMeaning.value =
                            entry.meanings.take(3).joinToString(", ")
                        screenState.selectedJmDictId.value = null
                    },
                    allowSaveToDeck = false
                )
            }

            OutlinedButton(
                onClick = { showJishoDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.ContentPaddingSmall + Dimens.SpacingBig, vertical = Dimens.SpacingMid)
                    .heightIn(min = 48.dp)
                    .testTag("vocab_card_search_jisho_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(Dimens.SpacingMid))
                Text(if (isIndonesian) "Cari di Jisho" else "Search Jisho")
            }

            val detectedMatches = screenState.detectedDictionaryMatches.value
            if (detectedMatches.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Dimens.ContentPaddingSmall + Dimens.SpacingBig),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (isIndonesian) {
                            "Ditemukan di kamus aplikasi (ketuk untuk isi otomatis):"
                        } else {
                            "Found in app dictionary (tap to auto-fill):"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    detectedMatches.forEach { word ->
                        val wKanji = word.reading.kanjiReading
                        val wKana = word.reading.kanaReading
                        val wMeaning = word.combinedGlossary()
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    if (wKanji != null) {
                                        screenState.kanjiEnabled.value = true
                                        screenState.kanji.value = wKanji
                                    } else {
                                        screenState.kanjiEnabled.value = false
                                        screenState.kanji.value = ""
                                    }
                                    screenState.kana.value = wKana
                                    screenState.meaningData.useDictionaryMeaning.value = false
                                    screenState.meaningData.selectedMeaning.value = wMeaning
                                    screenState.selectedJmDictId.value = word.id
                                }
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = if (wKanji != null) "$wKanji ($wKana)" else wKana,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = wMeaning,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            var vocabCardDataForSaving by remember { mutableStateOf<VocabCardData?>(null) }
            vocabCardDataForSaving?.let {
                SaveWordDialog(
                    cardData = it,
                    onDismissRequest = { vocabCardDataForSaving = null },
                    onSaved = navigateBack
                )
            }


            val cardState = screenState.cardState.value

            if (cardState is VocabCardEditState.Invalid) {
                Text(
                    text = stringResource(cardState.message),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .padding(
                            horizontal = Dimens.ContentPadding,
                            vertical = Dimens.SpacingTiny
                        )
                        .fillMaxWidth()
                        .wrapContentWidth()
                )
            }

            Button(
                onClick = {
                    cardState as VocabCardEditState.Valid
                    when (val mode = screenState.mode) {
                        VocabCardScreenMode.Save -> {
                            vocabCardDataForSaving = cardState.cardData
                        }

                        is VocabCardScreenMode.Edit -> {
                            val result = VocabCardEditResult.Existing(
                                cardData = cardState.cardData,
                                dictionaryMeaning = cardState.dictionaryMeaning,
                                index = mode.index
                            )
                            setResultAndLeave(result)
                        }

                        VocabCardScreenMode.New -> {
                            val result = VocabCardEditResult.New(
                                cardData = cardState.cardData,
                                dictionaryMeaning = cardState.dictionaryMeaning
                            )
                            setResultAndLeave(result)
                        }
                    }

                },
                enabled = cardState is VocabCardEditState.Valid,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.ContentPaddingSmall + Dimens.SpacingBig),
                colors = ButtonDefaults.neutralButtonColors(),
                shape = MaterialTheme.shapes.medium
            ) {
                val text = when (screenState.mode) {
                    VocabCardScreenMode.Save -> stringResource(
                        Res.string.vocab_card_action_save
                    )

                    is VocabCardScreenMode.Edit -> stringResource(
                        Res.string.vocab_card_action_edit
                    )

                    VocabCardScreenMode.New -> stringResource(
                        Res.string.vocab_card_action_add
                    )
                }
                Text(text)

            }

        }

    }

}

@Composable
private fun CompactCheckBoxRow(
    text: String,
    checked: MutableState<Boolean>
) {

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.ContentPaddingSmall)
            .clip(MaterialTheme.shapes.medium)
            .clickable { checked.value = checked.value.not() }
            .padding(horizontal = Dimens.SpacingBig, vertical = Dimens.SpacingMid)
    ) {

        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.weight(1f)
        )

        AppCheckBox(checked = checked.value)

    }
}

@Composable
private fun ReadingSuggestionButton(
    fieldValue: MutableState<String>,
    options: List<VocabCardReadingSuggestion>,
    enabled: Boolean = true
) {

    var expand by remember { mutableStateOf(false) }

    IconButton(
        onClick = { expand = true },
        enabled = options.isNotEmpty() && enabled
    ) {
        Icon(Icons.Default.ArrowDropDown, null)

        AppDropdownMenu(
            expanded = expand,
            onDismissRequest = { expand = false }
        ) {
            options.forEach {
                AppDropdownMenuItem(
                    onClick = {
                        fieldValue.value = it.reading
                        expand = false
                    }
                ) {
                    when {
                        it.matchingReadings.isEmpty() -> Text(it.reading)
                        else -> Text("${it.reading} [${it.matchingReadings.joinToString()}]")
                    }

                }
            }
        }
    }

}

@Composable
private fun MeaningSuggestionButton(
    fieldValue: MutableState<String>,
    options: List<String>,
    readOnly: Boolean
) {

    var expand by remember { mutableStateOf(false) }

    IconButton(
        onClick = { expand = true },
        enabled = options.isNotEmpty() && !readOnly
    ) {
        Icon(Icons.Default.ArrowDropDown, null)

        AppDropdownMenu(
            expanded = expand,
            onDismissRequest = { expand = false }
        ) {
            options.forEach {
                AppDropdownMenuItem(
                    onClick = {
                        fieldValue.value = it
                        expand = false
                    }
                ) {
                    Text(it)
                }
            }
        }
    }

}


@Composable
private fun ScreenContent(
    scaffoldPaddings: PaddingValues,
    state: State<ScreenState>,
    content: @Composable ColumnScope.(ScreenState.Loaded) -> Unit
) {
    Crossfade(
        targetState = state.value,
        modifier = Modifier
            .padding(scaffoldPaddings)
            .fillMaxSize()
    ) {

        when (it) {
            ScreenState.Loading -> FancyLoading(Modifier.fillMaxSize().wrapContentWidth())
            is ScreenState.Loaded -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .wrapContentWidth()
                    .width(Dimens.ScreenWidth)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = Dimens.ContentPadding)
            ) {
                content(it)
            }
        }

    }
}