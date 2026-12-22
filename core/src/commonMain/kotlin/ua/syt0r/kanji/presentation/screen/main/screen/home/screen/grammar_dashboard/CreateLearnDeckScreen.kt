package ua.syt0r.kanji.presentation.screen.main.screen.home.screen.grammar_dashboard

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.Clock
import org.koin.compose.koinInject
import ua.syt0r.kanji.core.deck_organization.DeckExtraMetadata
import ua.syt0r.kanji.core.deck_organization.DeckOrganizationRepository
import ua.syt0r.kanji.core.learn.LearnContentType
import ua.syt0r.kanji.core.user_data.database.GrammarPracticeRepository
import ua.syt0r.kanji.presentation.common.MultiplatformBackHandler
import ua.syt0r.kanji.presentation.common.MultiplatformDialog
import ua.syt0r.kanji.presentation.common.theme.appCardBorder
import ua.syt0r.kanji.presentation.common.theme.appColors
import ua.syt0r.kanji.presentation.common.ui.FuriganaLearnText
import ua.syt0r.kanji.presentation.screen.main.MainNavigationState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CreateLearnDeckScreen(
    contentType: LearnContentType,
    initialTitle: String,
    mainNavigationState: MainNavigationState
) {
    val repository = koinInject<GrammarPracticeRepository>()
    val deckOrganizationRepository = koinInject<DeckOrganizationRepository>()
    val scope = rememberCoroutineScope()

    var deckTitle by remember { mutableStateOf(initialTitle) }
    var level by remember {
        mutableStateOf(
            when (contentType) {
                LearnContentType.Grammar -> "N5"
                LearnContentType.General,
                LearnContentType.Culture -> "Must Know"
            }
        )
    }
    var description by remember { mutableStateOf("") }
    var nextPageId by remember { mutableIntStateOf(2) }
    val pages = remember { mutableStateListOf(LearnPageDraft(1)) }

    // 0 = Deck Info, 1..pages.size = Content Pages, pages.size + 1 = Review & Save
    var currentStep by remember { mutableIntStateOf(0) }
    val reviewStepIndex = pages.size + 1

    var showDiscardDialog by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }

    val hasUnsavedChanges = deckTitle != initialTitle ||
        description.isNotBlank() ||
        pages.any { it.hasAnyContent(contentType) }

    val requestExit: () -> Unit = {
        if (hasUnsavedChanges && !isSaving) {
            showDiscardDialog = true
        } else if (!isSaving) {
            mainNavigationState.navigateBack()
        }
    }

    MultiplatformBackHandler(onBack = requestExit)

    val saveDeck: () -> Unit = {
        val trimmedTitle = deckTitle.trim()
        if (trimmedTitle.isEmpty()) {
            currentStep = 0
            saveError = "Please enter a deck title first."
        } else if (!isSaving) {
            isSaving = true
            saveError = null
            val points = pages.mapIndexedNotNull { index, draft ->
                draft.toPointData(contentType, index)
            }
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val remoteId = "local-${Clock.System.now().toEpochMilliseconds()}"
                        val savedId = repository.savePack(
                            remoteId = remoteId,
                            title = trimmedTitle,
                            level = level.trim(),
                            description = description.trim(),
                            sourceUrl = "",
                            version = 1,
                            points = points
                        )
                        deckOrganizationRepository.setDeckMetadata(
                            scope = contentType.deckScope,
                            deckId = savedId,
                            metadata = DeckExtraMetadata(contentType = contentType.apiValue)
                        )
                    }
                }
                isSaving = false
                result.onSuccess {
                    mainNavigationState.navigateBack()
                }.onFailure { err ->
                    saveError = err.message ?: "Failed to save deck."
                }
            }
        }
    }

    val addContentPage: () -> Unit = {
        pages.add(LearnPageDraft(nextPageId++))
        currentStep = pages.size
    }

    val removeCurrentPage: () -> Unit = {
        if (currentStep in 1..pages.size) {
            val idx = currentStep - 1
            if (pages.size > 1) {
                pages.removeAt(idx)
                currentStep = currentStep.coerceAtMost(pages.size)
            } else {
                pages[0] = LearnPageDraft(nextPageId++)
            }
        }
    }

    if (showDiscardDialog) {
        MultiplatformDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text("Discard draft?") },
            content = {
                Text(
                    text = "Your new ${contentType.label} deck hasn't been saved yet. Leaving now will discard your draft.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            buttons = {
                TextButton(onClick = { showDiscardDialog = false }) {
                    Text("Keep Editing")
                }
                Button(
                    onClick = {
                        showDiscardDialog = false
                        mainNavigationState.navigateBack()
                    }
                ) {
                    Text("Discard")
                }
            }
        )
    }

    val stepTitle = when {
        currentStep == 0 -> "Deck Info"
        currentStep in 1..pages.size -> "${contentType.label} Page $currentStep / ${pages.size}"
        else -> "Review & Save"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "New ${contentType.label} Deck",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stepTitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = requestExit,
                        modifier = Modifier.testTag("create_learn_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    TextButton(
                        onClick = saveDeck,
                        enabled = deckTitle.isNotBlank() && !isSaving,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("create_learn_topbar_save_button")
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text("Save")
                        }
                    }
                }
            )
        },
        bottomBar = {
            EditorBottomBar(
                currentStep = currentStep,
                pageCount = pages.size,
                isSaving = isSaving,
                canSave = deckTitle.isNotBlank(),
                onPrevious = { if (currentStep > 0) currentStep -= 1 },
                onNext = {
                    if (currentStep < reviewStepIndex) {
                        currentStep += 1
                    }
                },
                onAddPage = addContentPage,
                onSave = saveDeck
            )
        },
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            PageStepStrip(
                pageCount = pages.size,
                currentStep = currentStep,
                onSelectStep = { currentStep = it },
                onAddPage = addContentPage
            )

            HorizontalDivider()

            saveError?.let { errorMsg ->
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorMsg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                    )
                }
            }

            AnimatedContent(
                targetState = currentStep,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                modifier = Modifier.weight(1f)
            ) { step ->
                val scrollState = rememberScrollState()
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        when {
                            step == 0 -> DeckInfoPageContent(
                                contentType = contentType,
                                title = deckTitle,
                                onTitleChange = {
                                    deckTitle = it
                                    if (saveError != null) saveError = null
                                },
                                level = level,
                                onLevelChange = { level = it },
                                description = description,
                                onDescriptionChange = { description = it }
                            )

                            step in 1..pages.size -> ContentEntryPage(
                                contentType = contentType,
                                pageNumber = step,
                                totalPages = pages.size,
                                draft = pages[step - 1],
                                onRemovePage = removeCurrentPage
                            )

                            else -> ReviewAndSavePage(
                                contentType = contentType,
                                title = deckTitle,
                                level = level,
                                description = description,
                                pages = pages,
                                onEditStep = { currentStep = it },
                                onAddPage = addContentPage
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun PageStepStrip(
    pageCount: Int,
    currentStep: Int,
    onSelectStep: (Int) -> Unit,
    onAddPage: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilterChip(
            selected = currentStep == 0,
            onClick = { onSelectStep(0) },
            label = { Text("Info") },
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("create_learn_step_info")
        )
        for (i in 1..pageCount) {
            FilterChip(
                selected = currentStep == i,
                onClick = { onSelectStep(i) },
                label = { Text("Page $i") },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("create_learn_step_page_$i")
            )
        }
        FilterChip(
            selected = false,
            onClick = onAddPage,
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Add page",
                    modifier = Modifier.size(18.dp)
                )
            },
            label = { Text("Add Page") },
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("create_learn_strip_add_page")
        )
        FilterChip(
            selected = currentStep == pageCount + 1,
            onClick = { onSelectStep(pageCount + 1) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            },
            label = { Text("Review") },
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("create_learn_step_review")
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeckInfoPageContent(
    contentType: LearnContentType,
    title: String,
    onTitleChange: (String) -> Unit,
    level: String,
    onLevelChange: (String) -> Unit,
    description: String,
    onDescriptionChange: (String) -> Unit
) {
    val appColors = MaterialTheme.appColors
    val levelPresets = remember(contentType) {
        when (contentType) {
            LearnContentType.Grammar -> listOf("JFT A1", "JFT A2", "N5", "N4", "N3", "N2", "N1")
            LearnContentType.General,
            LearnContentType.Culture -> listOf("Must Know", "Useful", "Optional")
        }
    }
    val structureSummary = remember(contentType) {
        when (contentType) {
            LearnContentType.General -> "Each page holds: Read, Clue, optional Quiz, and optional Reference (JP / ID)."
            LearnContentType.Grammar -> "Each page holds: Structure / Pattern, Meaning, Nuance, Examples, optional Quiz, and optional Reference (JP / ID)."
            LearnContentType.Culture -> "Each page holds: Situation, Do's & Don'ts, Note, Examples, optional Quiz, and optional Reference (JP / ID)."
        }
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = appColors.card,
        border = appCardBorder(),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = contentType.badge,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "${contentType.label} Deck",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = structureSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    OutlinedTextField(
        value = title,
        onValueChange = onTitleChange,
        label = { Text("Deck Title *") },
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("create_learn_deck_title_input")
    )

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = if (contentType == LearnContentType.Grammar) "Level" else "Urgency Tier",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            levelPresets.forEach { preset ->
                FilterChip(
                    selected = level.equals(preset, ignoreCase = true),
                    onClick = { onLevelChange(preset) },
                    label = { Text(preset) },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }
        OutlinedTextField(
            value = level,
            onValueChange = onLevelChange,
            label = {
                Text(
                    if (contentType == LearnContentType.Grammar) "Custom Level (Optional)"
                    else "Custom Tier (Optional)"
                )
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    }

    OutlinedTextField(
        value = description,
        onValueChange = onDescriptionChange,
        label = { Text("Description (Optional)") },
        minLines = 2,
        modifier = Modifier.fillMaxWidth()
    )

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp).padding(top = 2.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Furigana Format",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "You can write furigana in any field using 漢字[かんじ], {漢字|かんじ}, or <ruby>漢字<rt>かんじ</rt></ruby>. Read, Quiz, and Test will all display it automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ContentEntryPage(
    contentType: LearnContentType,
    pageNumber: Int,
    totalPages: Int,
    draft: LearnPageDraft,
    onRemovePage: () -> Unit
) {
    var showPreview by remember(draft.id) { mutableStateOf(true) }
    val hasFurigana = draft.hasFurigana(contentType)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text(
                text = "Page $pageNumber of $totalPages",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "${contentType.label} structure · Furigana: 漢字[かんじ]",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        IconButton(
            onClick = onRemovePage,
            modifier = Modifier.testTag("create_learn_delete_page_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = if (totalPages > 1) "Delete page" else "Clear page",
                tint = MaterialTheme.colorScheme.error
            )
        }
    }

    OutlinedTextField(
        value = draft.title,
        onValueChange = { draft.title = it },
        label = { Text("Title (Optional — auto-filled if blank)") },
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("create_learn_page_title_input")
    )

    when (contentType) {
        LearnContentType.General -> {
            OutlinedTextField(
                value = draft.read,
                onValueChange = { draft.read = it },
                label = { Text("Read") },
                placeholder = { Text("Main Japanese text or key reading...") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = draft.clue,
                onValueChange = { draft.clue = it },
                label = { Text("Clue") },
                placeholder = { Text("Hint, meaning, or key takeaway...") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
        }

        LearnContentType.Grammar -> {
            OutlinedTextField(
                value = draft.structure,
                onValueChange = { draft.structure = it },
                label = { Text("Structure / Pattern") },
                placeholder = { Text("e.g. V-て + みます") },
                minLines = 1,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = draft.meaning,
                onValueChange = { draft.meaning = it },
                label = { Text("Meaning") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = draft.nuance,
                onValueChange = { draft.nuance = it },
                label = { Text("Nuance (Optional)") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            ExamplesEditorSection(draft = draft)
        }

        LearnContentType.Culture -> {
            OutlinedTextField(
                value = draft.situation,
                onValueChange = { draft.situation = it },
                label = { Text("Situation") },
                placeholder = { Text("When does this etiquette rule apply?") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = draft.dosText,
                onValueChange = { draft.dosText = it },
                label = { Text("Do's (one per line)") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = draft.dontsText,
                onValueChange = { draft.dontsText = it },
                label = { Text("Don'ts (one per line)") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = draft.note,
                onValueChange = { draft.note = it },
                label = { Text("Note (Optional)") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            ExamplesEditorSection(draft = draft)
        }
    }

    // Reference field for all 3 Learn types
    OutlinedTextField(
        value = draft.reference,
        onValueChange = { draft.reference = it },
        label = { Text("Reference (Optional, JP / ID)") },
        placeholder = { Text("Source text, original Japanese quote, or Indonesian note...") },
        minLines = 2,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("create_learn_page_reference_input")
    )

    // Optional Quiz section
    QuizEditorSection(draft = draft)

    // Live Furigana preview
    AnimatedVisibility(visible = hasFurigana) {
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
            ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Visibility,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Furigana Preview",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Switch(
                        checked = showPreview,
                        onCheckedChange = { showPreview = it }
                    )
                }
                val previewLines = buildList {
                    if (draft.title.isNotBlank()) add(draft.title)
                    when (contentType) {
                        LearnContentType.General -> {
                            if (draft.read.isNotBlank()) add(draft.read)
                            if (draft.clue.isNotBlank()) add(draft.clue)
                        }
                        LearnContentType.Grammar -> {
                            if (draft.structure.isNotBlank()) add(draft.structure)
                            if (draft.meaning.isNotBlank()) add(draft.meaning)
                            draft.examples.firstOrNull { it.japanese.isNotBlank() }?.let { add(it.japanese) }
                        }
                        LearnContentType.Culture -> {
                            if (draft.situation.isNotBlank()) add(draft.situation)
                            if (draft.note.isNotBlank()) add(draft.note)
                            draft.examples.firstOrNull { it.japanese.isNotBlank() }?.let { add(it.japanese) }
                        }
                    }
                    if (draft.reference.isNotBlank()) add(draft.reference)
                }
                previewLines.take(4).forEach { line ->
                    FuriganaLearnText(
                        text = line,
                        showFurigana = showPreview,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
    }
}

@Composable
private fun ExamplesEditorSection(draft: LearnPageDraft) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Examples (Optional)",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            TextButton(
                onClick = { draft.addExample() },
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("Add Example", modifier = Modifier.padding(start = 4.dp))
            }
        }
        draft.examples.forEachIndexed { idx, ex ->
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Example #${idx + 1}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        IconButton(onClick = { draft.removeExample(ex) }) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Remove example",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    OutlinedTextField(
                        value = ex.japanese,
                        onValueChange = { ex.japanese = it },
                        label = { Text("Japanese (supports furigana)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = ex.reading,
                        onValueChange = { ex.reading = it },
                        label = { Text("Reading (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = ex.translation,
                        onValueChange = { ex.translation = it },
                        label = { Text("Translation") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun QuizEditorSection(draft: LearnPageDraft) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { draft.includeQuiz = !draft.includeQuiz }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Quiz,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Custom Quiz Question (Optional)",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (draft.includeQuiz) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (draft.includeQuiz) "Collapse" else "Expand"
                )
            }
            AnimatedVisibility(visible = draft.includeQuiz) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "If left empty, Quiz questions will still be auto-generated from your page content.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = draft.quizQuestion,
                        onValueChange = { draft.quizQuestion = it },
                        label = { Text("Question (supports furigana)") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    listOf(
                        draft.quizOption0 to { v: String -> draft.quizOption0 = v },
                        draft.quizOption1 to { v: String -> draft.quizOption1 = v },
                        draft.quizOption2 to { v: String -> draft.quizOption2 = v },
                        draft.quizOption3 to { v: String -> draft.quizOption3 = v }
                    ).forEachIndexed { idx, (value, setter) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            RadioButton(
                                selected = draft.quizCorrectIndex == idx,
                                onClick = { draft.quizCorrectIndex = idx }
                            )
                            OutlinedTextField(
                                value = value,
                                onValueChange = setter,
                                label = {
                                    Text(
                                        if (draft.quizCorrectIndex == idx) "Option ${idx + 1} (Correct)"
                                        else "Option ${idx + 1}"
                                    )
                                },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    OutlinedTextField(
                        value = draft.quizExplanation,
                        onValueChange = { draft.quizExplanation = it },
                        label = { Text("Explanation (Optional)") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun ReviewAndSavePage(
    contentType: LearnContentType,
    title: String,
    level: String,
    description: String,
    pages: List<LearnPageDraft>,
    onEditStep: (Int) -> Unit,
    onAddPage: () -> Unit
) {
    val filledPages = pages.mapIndexedNotNull { idx, draft ->
        if (draft.hasAnyContent(contentType)) idx to draft else null
    }
    val refCount = filledPages.count { it.second.reference.isNotBlank() }
    val quizCount = filledPages.count { it.second.hasQuiz() }
    val furiganaCount = filledPages.count { it.second.hasFurigana(contentType) }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.appColors.card,
        border = appCardBorder(),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.MenuBook,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title.ifBlank { "Untitled ${contentType.label} Deck" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = listOfNotNull(
                            contentType.label,
                            level.takeIf { it.isNotBlank() }
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                TextButton(
                    onClick = { onEditStep(0) },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Edit Info")
                }
            }
            if (description.isNotBlank()) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            HorizontalDivider()
            Text(
                text = "${filledPages.size} content page(s) · $refCount with Reference · $quizCount custom Quiz · $furiganaCount with Furigana",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (filledPages.isEmpty()) {
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "No content pages filled yet",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "You can still save this as an empty ${contentType.label} deck, or tap Add Page to enter your first material.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = onAddPage,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Text("Add Page", modifier = Modifier.padding(start = 6.dp))
                }
            }
        }
    } else {
        pages.forEachIndexed { idx, draft ->
            if (!draft.hasAnyContent(contentType)) return@forEachIndexed
            val tags = buildList {
                if (draft.reference.isNotBlank()) add("Reference")
                if (draft.hasQuiz()) add("Quiz")
                if (draft.hasFurigana(contentType)) add("Furigana")
            }
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.appColors.card,
                border = appCardBorder(),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .clickable { onEditStep(idx + 1) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "${idx + 1}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        FuriganaLearnText(
                            text = draft.previewLabel(contentType, idx),
                            showFurigana = true,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                        if (tags.isNotEmpty()) {
                            Text(
                                text = tags.joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = "Edit",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun EditorBottomBar(
    currentStep: Int,
    pageCount: Int,
    isSaving: Boolean,
    canSave: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onAddPage: () -> Unit,
    onSave: () -> Unit
) {
    val reviewStep = pageCount + 1
    Surface(
        tonalElevation = 3.dp,
        shadowElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onPrevious,
                enabled = currentStep > 0 && !isSaving,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("create_learn_prev_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Text("Previous", modifier = Modifier.padding(start = 6.dp))
            }

            if (currentStep in 1..pageCount) {
                OutlinedButton(
                    onClick = onAddPage,
                    enabled = !isSaving,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("create_learn_bottom_add_page_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add page", modifier = Modifier.size(18.dp))
                }
            }

            if (currentStep < reviewStep) {
                Button(
                    onClick = onNext,
                    enabled = !isSaving && (currentStep != 0 || canSave),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("create_learn_next_button")
                ) {
                    Text(
                        text = if (currentStep == pageCount) "Review" else "Next",
                        modifier = Modifier.padding(end = 6.dp)
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
            } else {
                Button(
                    onClick = onSave,
                    enabled = canSave && !isSaving,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("create_learn_deck_confirm_button")
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Text("Save Deck", modifier = Modifier.padding(start = 6.dp))
                    }
                }
            }
        }
    }
}
