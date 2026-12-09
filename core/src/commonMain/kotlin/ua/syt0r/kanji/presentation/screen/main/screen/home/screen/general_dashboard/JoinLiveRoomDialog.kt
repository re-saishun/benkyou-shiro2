package ua.syt0r.kanji.presentation.screen.main.screen.home.screen.general_dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import ua.syt0r.kanji.core.multiplayer.LiveMultiplayerRepository
import ua.syt0r.kanji.presentation.common.MultiplatformDialog
import ua.syt0r.kanji.presentation.common.resources.string.resolveString
import ua.syt0r.kanji.presentation.common.theme.appColors

@Composable
fun JoinLiveRoomDialog(
    onDismissRequest: () -> Unit,
    onJoinedRoom: (roomId: String, code: String, participantId: String?) -> Unit
) {
    val repository = koinInject<LiveMultiplayerRepository>()
    val strings = resolveString { liveTest }
    val appColors = MaterialTheme.appColors
    val coroutineScope = rememberCoroutineScope()

    var roomCode by remember { mutableStateOf("") }
    var nickname by remember { mutableStateOf("") }
    var isJoining by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        val savedName = runCatching { repository.getSavedDisplayName() }.getOrDefault("")
        if (savedName.isNotBlank() && nickname.isBlank()) {
            nickname = savedName
        }
    }

    MultiplatformDialog(
        onDismissRequest = { if (!isJoining) onDismissRequest() },
        title = { Text(strings.joinDialogTitle) },
        contentVerticalArrangement = Arrangement.spacedBy(12.dp),
        content = {
            OutlinedTextField(
                value = roomCode,
                onValueChange = { input ->
                    roomCode = input.uppercase().filter { it.isLetterOrDigit() }.take(6)
                    errorMessage = null
                },
                label = { Text(strings.roomCodeLabel) },
                placeholder = { Text(strings.roomCodeHint) },
                singleLine = true,
                enabled = !isJoining,
                textStyle = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("join_room_code_input")
            )

            OutlinedTextField(
                value = nickname,
                onValueChange = { input ->
                    nickname = input.take(24)
                    errorMessage = null
                },
                label = { Text(strings.nicknameLabel) },
                placeholder = { Text(strings.nicknameHint) },
                singleLine = true,
                enabled = !isJoining,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("join_room_nickname_input")
            )

            errorMessage?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        },
        buttons = {
            TextButton(
                onClick = onDismissRequest,
                enabled = !isJoining,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Text(strings.cancelButton)
            }
            Button(
                onClick = {
                    isJoining = true
                    errorMessage = null
                    coroutineScope.launch {
                        repository.joinRoom(
                            code = roomCode,
                            nickname = nickname
                        ).onSuccess { res ->
                            isJoining = false
                            onJoinedRoom(res.room.id, res.room.code, res.participant?.id)
                        }.onFailure { err ->
                            isJoining = false
                            errorMessage = err.message ?: "Unable to join room"
                        }
                    }
                },
                enabled = !isJoining && roomCode.length == 6 && nickname.trim().isNotEmpty(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = appColors.accent,
                    contentColor = appColors.onAccent
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("join_room_submit_button")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isJoining) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = appColors.onAccent
                        )
                    }
                    Text(strings.joinButton)
                }
            }
        }
    )
}
