package ua.syt0r.kanji.presentation.screen.main.screen.home.screen.dashboard_common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.style.TextOverflow
import ua.syt0r.kanji.presentation.common.resources.string.IndonesianStrings
import ua.syt0r.kanji.presentation.common.resources.string.LocalStrings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ua.syt0r.kanji.core.learn.PackSourceTab
import ua.syt0r.kanji.presentation.common.AppDropdownMenu
import ua.syt0r.kanji.presentation.common.AppDropdownMenuItem
import ua.syt0r.kanji.presentation.common.MultiplatformDialog

@Composable
fun PackSourceTabs(
    selectedSource: PackSourceTab,
    onSelectSource: (PackSourceTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PackSourceTab.entries.forEach { tab ->
                val selected = tab == selectedSource
                val containerColor by animateColorAsState(
                    targetValue = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0f)
                    },
                    label = "pack_source_tab_bg"
                )
                val contentColor by animateColorAsState(
                    targetValue = if (selected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    label = "pack_source_tab_fg"
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = containerColor,
                    contentColor = contentColor,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelectSource(tab) }
                        .testTag("packs_tab_${tab.apiValue}")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AccordionDeckGroupCard(
    groupKey: String,
    title: String,
    deckCount: Int,
    creatorName: String = "",
    isArchived: Boolean = false,
    onPlayGroup: (() -> Unit)? = null,
    playLabel: String = "Play All",
    onEdit: (() -> Unit)? = null,
    onUngroup: () -> Unit,
    onToggleArchive: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    var expanded by rememberSaveable(groupKey) { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) -180f else 0f,
        label = "accordion_arrow"
    )

    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .heightIn(min = 56.dp)
                    .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
                    .testTag("accordion_group_header_$groupKey"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.FolderOpen,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    val subtitle = buildString {
                        append("$deckCount deck${if (deckCount == 1) "" else "s"}")
                        if (creatorName.isNotBlank()) {
                            append(" · by $creatorName")
                        }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }

                Icon(
                    imageVector = Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Collapse group" else "Expand group",
                    modifier = Modifier
                        .size(22.dp)
                        .graphicsLayer { rotationZ = arrowRotation }
                )

                Box {
                    IconButton(
                        onClick = { showMenu = true },
                        modifier = Modifier.testTag("accordion_group_menu_$groupKey")
                    ) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Group options")
                    }
                    AppDropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false }
                    ) {
                        if (onEdit != null) {
                            AppDropdownMenuItem(
                                onClick = {
                                    showMenu = false
                                    onEdit()
                                },
                                content = {
                                    Icon(Icons.Default.Edit, contentDescription = null)
                                    Text("Edit")
                                }
                            )
                        }
                        AppDropdownMenuItem(
                            onClick = {
                                showMenu = false
                                onShare()
                            },
                            content = {
                                Icon(Icons.Default.Share, contentDescription = null)
                                Text("Share")
                            }
                        )
                        AppDropdownMenuItem(
                            onClick = {
                                showMenu = false
                                onToggleArchive()
                            },
                            content = {
                                Icon(
                                    imageVector = if (isArchived) Icons.Default.Unarchive else Icons.Default.Archive,
                                    contentDescription = null
                                )
                                Text(if (isArchived) "Unarchive" else "Archive")
                            }
                        )
                        AppDropdownMenuItem(
                            onClick = {
                                showMenu = false
                                onUngroup()
                            },
                            content = {
                                Icon(Icons.Rounded.CallSplit, contentDescription = null)
                                Text("Ungroup")
                            }
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 4.dp, end = 4.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (onPlayGroup != null) {
                        Button(
                            onClick = onPlayGroup,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                                .heightIn(min = 48.dp)
                                .testTag("accordion_play_all_$groupKey"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = playLabel,
                                modifier = Modifier.padding(start = 6.dp)
                            )
                        }
                    }
                    content()
                }
            }
        }
    }
}

@Composable
fun ShareDeckDialog(
    initialTitle: String,
    isGroup: Boolean,
    isSubmitting: Boolean = false,
    onDismiss: () -> Unit,
    onExportJson: () -> Unit,
    onShareToDatabase: (title: String, creator: String) -> Unit
) {
    var modeDatabase by remember { mutableStateOf(false) }
    var shareTitle by remember(initialTitle) { mutableStateOf(initialTitle) }
    var creatorName by remember { mutableStateOf("") }

    MultiplatformDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = {
            Text(
                text = if (modeDatabase) "Share to Database"
                else if (isGroup) "Share Group" else "Share Deck"
            )
        },
        content = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!modeDatabase) {
                    Text(
                        text = "Choose how you want to share \"$initialTitle\".",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                onExportJson()
                                onDismiss()
                            }
                            .testTag("share_export_json_option")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Code,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Export to JSON",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Share JSON text via WhatsApp, Telegram, or clipboard",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { modeDatabase = true }
                            .testTag("share_to_database_option")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CloudUpload,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Share to Database",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Publish to Sharing Deck catalog for other learners",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = "Enter a deck name and your creator credit. It will be published to the Sharing Deck catalog.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = shareTitle,
                        onValueChange = { shareTitle = it.take(80) },
                        label = { Text(if (isGroup) "Group Name" else "Deck Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("share_deck_name_input")
                    )
                    OutlinedTextField(
                        value = creatorName,
                        onValueChange = { creatorName = it.take(48) },
                        label = { Text("Creator Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("share_creator_name_input")
                    )
                }
            }
        },
        buttons = {
            if (!modeDatabase) {
                TextButton(onClick = onDismiss) {
                    Text("Close")
                }
            } else {
                OutlinedButton(
                    onClick = { modeDatabase = false },
                    enabled = !isSubmitting,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Back")
                }
                Button(
                    onClick = {
                        onShareToDatabase(shareTitle.trim(), creatorName.trim())
                    },
                    enabled = !isSubmitting && shareTitle.isNotBlank() && creatorName.isNotBlank(),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("share_publish_button")
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text("Publish")
                    }
                }
            }
        }
    )
}

@Composable
fun EditGroupDialog(
    initialTitle: String,
    memberDecks: List<Pair<Long, String>>,
    onDismiss: () -> Unit,
    onSave: (newTitle: String, keptDeckIds: List<Long>) -> Unit,
    onUngroupAll: () -> Unit
) {
    val isIndonesian = LocalStrings.current === IndonesianStrings
    var groupTitle by remember(initialTitle) { mutableStateOf(initialTitle) }
    var keptIds by remember(memberDecks) { mutableStateOf(memberDecks.map { it.first }.toSet()) }

    MultiplatformDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (isIndonesian) "Edit grup" else "Edit group")
        },
        content = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = groupTitle,
                    onValueChange = { groupTitle = it.take(80) },
                    label = { Text(if (isIndonesian) "Nama grup" else "Group name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_group_title_input")
                )

                Text(
                    text = if (isIndonesian) {
                        "Hapus centang untuk mengeluarkan deck dari grup:"
                    } else {
                        "Uncheck decks to remove them from this group:"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    memberDecks.forEach { (deckId, deckTitle) ->
                        val checked = deckId in keptIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    keptIds = if (checked) keptIds - deckId else keptIds + deckId
                                }
                                .heightIn(min = 48.dp)
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    keptIds = if (isChecked) keptIds + deckId else keptIds - deckId
                                }
                            )
                            Text(
                                text = deckTitle,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                HorizontalDivider()

                OutlinedButton(
                    onClick = {
                        onUngroupAll()
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("edit_group_ungroup_all_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CallSplit,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (isIndonesian) "Pisahkan semua deck" else "Ungroup All",
                        modifier = Modifier.padding(start = 6.dp)
                    )
                }
            }
        },
        buttons = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(if (isIndonesian) "Batal" else "Cancel")
            }
            Button(
                onClick = {
                    onSave(groupTitle.trim(), memberDecks.map { it.first }.filter { it in keptIds })
                    onDismiss()
                },
                enabled = groupTitle.isNotBlank(),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("edit_group_save_button")
            ) {
                Text(if (isIndonesian) "Simpan" else "Save")
            }
        }
    )
}

@Composable
fun AssignToGroupDialog(
    selectedCount: Int,
    existingGroups: List<Pair<String, String>>,
    onDismiss: () -> Unit,
    onAddToGroup: (groupId: String) -> Unit,
    onCreateNewGroup: () -> Unit
) {
    val isIndonesian = LocalStrings.current === IndonesianStrings
    var selectedGroupId by remember(existingGroups) {
        mutableStateOf(existingGroups.firstOrNull()?.first)
    }

    MultiplatformDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isIndonesian) "Masukkan ke grup" else "Add to group"
            )
        },
        content = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = if (isIndonesian) {
                        "Pilih grup untuk $selectedCount deck terpilih:"
                    } else {
                        "Choose a group for $selectedCount selected deck(s):"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                existingGroups.forEach { (groupId, groupTitle) ->
                    val selected = selectedGroupId == groupId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { selectedGroupId = groupId }
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = { selectedGroupId = groupId }
                        )
                        Icon(
                            imageVector = Icons.Default.FolderOpen,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = groupTitle,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (selectedCount > 1) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onCreateNewGroup()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("assign_create_new_group_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (isIndonesian) "Buat grup baru" else "Create new group",
                            modifier = Modifier.padding(start = 6.dp)
                        )
                    }
                }
            }
        },
        buttons = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(if (isIndonesian) "Batal" else "Cancel")
            }
            Button(
                onClick = {
                    val target = selectedGroupId ?: return@Button
                    onAddToGroup(target)
                    onDismiss()
                },
                enabled = selectedGroupId != null,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("assign_confirm_group_button")
            ) {
                Text(if (isIndonesian) "Tambahkan" else "Add")
            }
        }
    )
}

