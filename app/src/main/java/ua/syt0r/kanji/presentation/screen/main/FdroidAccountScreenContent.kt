package ua.syt0r.kanji.presentation.screen.main

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Login
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format
import kotlinx.datetime.toLocalDateTime
import ua.syt0r.kanji.core.AccountManager
import ua.syt0r.kanji.core.AccountState
import ua.syt0r.kanji.core.ApiRequestIssue
import ua.syt0r.kanji.core.SubscriptionInfo
import ua.syt0r.kanji.core.format
import ua.syt0r.kanji.core.supabase.SupabaseAuthState
import ua.syt0r.kanji.core.supabase.SupabaseGoogleLoginOutcome
import ua.syt0r.kanji.core.supabase.SupabaseRuntimeConfig
import ua.syt0r.kanji.core.supabase.SupabaseService
import ua.syt0r.kanji.core.user_data.database.LiveTestHistoryRecord
import ua.syt0r.kanji.core.user_data.database.LiveTestHistoryRepository
import ua.syt0r.kanji.core.user_data.preferences.PreferencesContract
import ua.syt0r.kanji.presentation.common.CommonDateTimeFormat
import ua.syt0r.kanji.presentation.common.MultiplatformBackHandler
import ua.syt0r.kanji.presentation.common.clickable
import ua.syt0r.kanji.presentation.common.resources.string.resolveString
import ua.syt0r.kanji.presentation.common.theme.appCardBorder
import ua.syt0r.kanji.presentation.common.theme.appColors
import ua.syt0r.kanji.presentation.getMultiplatformViewModel
import ua.syt0r.kanji.presentation.screen.main.FdroidAccountScreenContract.ScreenState
import ua.syt0r.kanji.presentation.screen.main.screen.account.AccountScreenContract

object FdroidAccountScreenContent : AccountScreenContract.Content {

    @Composable
    override fun invoke(
        state: MainNavigationState,
        data: AccountScreenContract.ScreenData?
    ) {
        val viewModel = getMultiplatformViewModel<FdroidAccountScreenContract.ViewModel>()
        val uriHandler = LocalUriHandler.current

        LaunchedEffect(data) {
            if (data != null) viewModel.signIn(data)
        }

        FdroidAccountScreenUI(
            state = viewModel.state.collectAsState(),
            supabaseState = viewModel.supabaseState.collectAsState(),
            runtimeConfig = viewModel.runtimeConfig.collectAsState(),
            configMessage = viewModel.configMessage.collectAsState(),
            configError = viewModel.configError.collectAsState(),
            isMigratingLegacy = viewModel.isMigratingLegacy.collectAsState(),
            legacyMigrationMessage = viewModel.legacyMigrationMessage.collectAsState(),
            userDisplayName = viewModel.userDisplayName.collectAsState(),
            testHistory = viewModel.testHistory.collectAsState(),
            onDeleteTestHistory = { viewModel.deleteTestHistoryRecord(it) },
            onUpdateUserDisplayName = { viewModel.updateUserDisplayName(it) },
            onUpClick = { state.navigateBack() },
            onGoogleSupabaseSignIn = {
                viewModel.signInWithGoogleSupabase { url -> uriHandler.openUri(url) }
            },
            onSaveSupabaseConfig = { url, anonKey, googleClientId ->
                viewModel.saveSupabaseConfig(url, anonKey, googleClientId)
            },
            onResetSupabaseConfig = { viewModel.resetSupabaseConfig() },
            onSupabaseUpload = { viewModel.uploadSupabaseBackup() },
            onSupabaseRestore = { viewModel.restoreSupabaseBackup() },
            onSupabaseSignOut = { viewModel.signOutSupabase() },
            onLegacySignInClick = { uriHandler.openUri(AccountScreenContract.DEEP_LINK_AUTH_URL) },
            onLegacySignOutClick = { viewModel.signOut() }
        )
    }

}

interface FdroidAccountScreenContract {

    interface ViewModel {
        val state: StateFlow<ScreenState>
        val supabaseState: StateFlow<SupabaseAuthState>
        val runtimeConfig: StateFlow<SupabaseRuntimeConfig>
        val configMessage: StateFlow<String?>
        val configError: StateFlow<String?>
        val isMigratingLegacy: StateFlow<Boolean>
        val legacyMigrationMessage: StateFlow<String?>
        val userDisplayName: StateFlow<String>
        val testHistory: StateFlow<List<LiveTestHistoryRecord>>
        fun updateUserDisplayName(name: String)
        fun deleteTestHistoryRecord(id: Long)
        fun signIn(data: AccountScreenContract.ScreenData)
        fun signOut()
        fun refresh()
        fun signInWithGoogleSupabase(onOpenBrowser: (String) -> Unit)
        fun saveSupabaseConfig(url: String, anonKey: String, googleWebClientId: String)
        fun resetSupabaseConfig()
        fun signOutSupabase()
        fun uploadSupabaseBackup()
        fun restoreSupabaseBackup()
        fun migrateLegacyToSupabase()
    }

    sealed interface ScreenState {
        data object Loading : ScreenState
        data object SignedOut : ScreenState
        data class SignedIn(
            val email: String,
            val subscriptionInfo: SubscriptionInfo,
            val issue: ApiRequestIssue?
        ) : ScreenState

        data class Error(
            val issue: ApiRequestIssue
        ) : ScreenState
    }

}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FdroidAccountScreenUI(
    state: State<ScreenState>,
    supabaseState: State<SupabaseAuthState>,
    runtimeConfig: State<SupabaseRuntimeConfig>,
    configMessage: State<String?>,
    configError: State<String?>,
    isMigratingLegacy: State<Boolean>,
    legacyMigrationMessage: State<String?>,
    userDisplayName: State<String>,
    testHistory: State<List<LiveTestHistoryRecord>>,
    onDeleteTestHistory: (Long) -> Unit,
    onUpdateUserDisplayName: (String) -> Unit,
    onUpClick: () -> Unit,
    onGoogleSupabaseSignIn: () -> Unit,
    onSaveSupabaseConfig: (url: String, anonKey: String, googleClientId: String) -> Unit,
    onResetSupabaseConfig: () -> Unit,
    onSupabaseUpload: () -> Unit,
    onSupabaseRestore: () -> Unit,
    onSupabaseSignOut: () -> Unit,
    onLegacySignInClick: () -> Unit,
    onLegacySignOutClick: () -> Unit
) {
    MultiplatformBackHandler(onBack = onUpClick)

    val appColors = MaterialTheme.appColors
    val cardBorder = appCardBorder()
    val sState = supabaseState.value
    val isSupabaseSignedIn = sState is SupabaseAuthState.SignedIn
    val legacyState = state.value

    var showConfigEditor by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(resolveString { account.title }) },
                navigationIcon = {
                    IconButton(
                        onClick = onUpClick,
                        modifier = Modifier.testTag("account_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showConfigEditor = !showConfigEditor },
                        modifier = Modifier.testTag("supabase_toggle_config_top_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "Supabase Settings"
                        )
                    }
                }
            )
        }
    ) { paddingValues ->

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .wrapContentWidth()
                .widthIn(max = 460.dp)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = appColors.card,
                border = cardBorder,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Row 1: Name input (weight 1f) + Sign out / Sign in button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = userDisplayName.value,
                            onValueChange = onUpdateUserDisplayName,
                            label = { Text("Name") },
                            placeholder = { Text("Enter your name") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("account_name_input")
                        )

                        OutlinedButton(
                            onClick = {
                                if (isSupabaseSignedIn) {
                                    onSupabaseSignOut()
                                } else {
                                    onGoogleSupabaseSignIn()
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .height(56.dp)
                                .testTag("account_sign_out_button")
                        ) {
                            Icon(
                                imageVector = if (isSupabaseSignedIn) Icons.AutoMirrored.Outlined.Logout else Icons.AutoMirrored.Outlined.Login,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.size(6.dp))
                            Text(
                                text = if (isSupabaseSignedIn) resolveString { account.signOutButton } else "Sign in"
                            )
                        }
                    }

                    // Sync & error status messages
                    if (sState is SupabaseAuthState.SignedIn) {
                        sState.lastSyncTimestamp?.let { ts ->
                            val formatted = Instant.fromEpochMilliseconds(ts)
                                .toLocalDateTime(TimeZone.currentSystemDefault())
                                .format(CommonDateTimeFormat)
                            Text(
                                text = resolveString { account.supabaseLastSyncTemplate }.format(formatted),
                                style = MaterialTheme.typography.bodySmall,
                                color = appColors.textMuted
                            )
                        }

                        sState.syncMessage?.let { msg ->
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = appColors.accent
                            )
                        }
                        sState.syncError?.let { err ->
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    } else if (sState is SupabaseAuthState.SignedOut) {
                        val errorMsg = sState.lastError
                        if (!errorMsg.isNullOrBlank()) {
                            Text(
                                text = errorMsg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }

                    // Row 2: Upload Backup and Restore Backup in a single row divided into two
                    val isSyncing = (sState as? SupabaseAuthState.SignedIn)?.isSyncing == true
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = onSupabaseUpload,
                            enabled = !isSyncing,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = appColors.accent,
                                contentColor = appColors.onAccent
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("supabase_upload_button")
                        ) {
                            if (isSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = appColors.onAccent,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    Icons.Outlined.CloudUpload,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(Modifier.size(8.dp))
                            Text(
                                text = "Upload",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }

                        OutlinedButton(
                            onClick = onSupabaseRestore,
                            enabled = !isSyncing,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("supabase_restore_button")
                        ) {
                            Icon(
                                Icons.Outlined.CloudDownload,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.size(8.dp))
                            Text(
                                text = "Restore",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }

                    // Below the upload-restore row: small text link for Legacy Account
                    HorizontalDivider(color = appColors.progressTrack.copy(alpha = 0.5f))

                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        when (legacyState) {
                            is ScreenState.SignedIn -> {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (isMigratingLegacy.value) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(14.dp),
                                                color = appColors.accent,
                                                strokeWidth = 2.dp
                                            )
                                            Text(
                                                text = "Menyimpan data legacy...",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = appColors.accent
                                            )
                                        }
                                    } else {
                                        legacyMigrationMessage.value?.let { msg ->
                                            Text(
                                                text = msg,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = appColors.accent,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }

                                    Text(
                                        text = "Sign out Legacy Akun (${legacyState.email})",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            textDecoration = TextDecoration.Underline
                                        ),
                                        color = appColors.textMuted,
                                        modifier = Modifier
                                            .clickable(action = onLegacySignOutClick)
                                            .padding(vertical = 4.dp)
                                            .testTag("legacy_sign_out_link")
                                    )
                                }
                            }

                            ScreenState.Loading -> {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = appColors.accent,
                                    strokeWidth = 2.dp
                                )
                            }

                            else -> {
                                Text(
                                    text = "Login ke Legacy Akun (Kanji Dojo)",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        textDecoration = TextDecoration.Underline
                                    ),
                                    color = appColors.textMuted,
                                    modifier = Modifier
                                        .clickable(action = onLegacySignInClick)
                                        .padding(vertical = 4.dp)
                                        .testTag("legacy_login_link")
                                )
                            }
                        }
                    }

                    // Optional collapsible config editor
                    AnimatedVisibility(visible = showConfigEditor) {
                        SupabaseConfigEditor(
                            currentConfig = runtimeConfig.value,
                            savedMessage = configMessage.value,
                            errorMessage = configError.value,
                            onSave = onSaveSupabaseConfig,
                            onReset = onResetSupabaseConfig
                        )
                    }
                }
            }

            SavedTestHistoryCard(
                records = testHistory.value,
                onDelete = onDeleteTestHistory
            )

            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SavedTestHistoryCard(
    records: List<LiveTestHistoryRecord>,
    onDelete: (Long) -> Unit
) {
    val appColors = MaterialTheme.appColors
    val strings = resolveString { liveTest }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = appColors.card,
        border = appCardBorder(),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("account_test_history_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.accountTestHistoryTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = appColors.textPrimary
                )
                if (records.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = appColors.progressTrack
                    ) {
                        Text(
                            text = records.size.toString(),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFeatureSettings = "tnum"
                            ),
                            color = appColors.textMuted,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            if (records.isEmpty()) {
                Text(
                    text = strings.accountTestHistoryEmpty,
                    style = MaterialTheme.typography.bodySmall,
                    color = appColors.textMuted
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    records.forEachIndexed { idx, record ->
                        if (idx > 0) {
                            HorizontalDivider(color = appColors.progressTrack.copy(alpha = 0.6f))
                        }
                        val formattedDate = record.recordedAt
                            .toLocalDateTime(TimeZone.currentSystemDefault())
                            .format(CommonDateTimeFormat)
                        val scoreText = if (record.rank > 0) {
                            strings.saveResultScoreRankValue(
                                record.points,
                                record.rank,
                                record.totalParticipants
                            )
                        } else {
                            strings.saveResultHostSpectatorValue(record.totalParticipants)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = appColors.accent.copy(alpha = 0.14f)
                                    ) {
                                        Text(
                                            text = record.roomCode,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontFamily = FontFamily.Monospace,
                                                letterSpacing = 1.sp
                                            ),
                                            fontWeight = FontWeight.Bold,
                                            color = appColors.accent,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                    Text(
                                        text = record.roomName.ifBlank { "${record.category} • ${record.subMode}" },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = appColors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                }
                                Text(
                                    text = scoreText,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFeatureSettings = "tnum"
                                    ),
                                    fontWeight = FontWeight.SemiBold,
                                    color = appColors.textPrimary
                                )
                                Text(
                                    text = "$formattedDate  •  v${record.appVersion}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = appColors.textMuted
                                )
                            }
                            IconButton(
                                onClick = { onDelete(record.id) },
                                modifier = Modifier.testTag("delete_test_history_${record.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Delete,
                                    contentDescription = strings.accountTestHistoryDeleteDesc,
                                    tint = appColors.textMuted
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SupabaseConfigEditor(
    currentConfig: SupabaseRuntimeConfig,
    savedMessage: String?,
    errorMessage: String?,
    onSave: (url: String, anonKey: String, googleClientId: String) -> Unit,
    onReset: () -> Unit
) {
    val appColors = MaterialTheme.appColors
    var urlInput by remember(currentConfig.url) { mutableStateOf(currentConfig.url) }
    var keyInput by remember(currentConfig.anonKey) { mutableStateOf(currentConfig.anonKey) }
    var googleClientInput by remember(currentConfig.googleWebClientId) {
        mutableStateOf(currentConfig.googleWebClientId)
    }
    var showKey by remember { mutableStateOf(false) }

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        HorizontalDivider(color = appColors.progressTrack)

        Text(
            text = resolveString { account.supabaseConfigTitle },
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = appColors.textPrimary
        )

        OutlinedTextField(
            value = urlInput,
            onValueChange = { urlInput = it },
            singleLine = true,
            label = { Text(resolveString { account.supabaseUrlLabel }) },
            placeholder = { Text(resolveString { account.supabaseUrlPlaceholder }) },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("supabase_url_input")
        )

        OutlinedTextField(
            value = keyInput,
            onValueChange = { keyInput = it },
            singleLine = true,
            label = { Text(resolveString { account.supabasePublishableKeyLabel }) },
            placeholder = { Text(resolveString { account.supabasePublishableKeyPlaceholder }) },
            visualTransformation = if (showKey) {
                VisualTransformation.None
            } else {
                PasswordVisualTransformation()
            },
            trailingIcon = {
                IconButton(onClick = { showKey = !showKey }) {
                    Icon(
                        imageVector = if (showKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        contentDescription = null
                    )
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("supabase_key_input")
        )

        OutlinedTextField(
            value = googleClientInput,
            onValueChange = { googleClientInput = it },
            singleLine = true,
            label = { Text(resolveString { account.supabaseGoogleClientIdLabel }) },
            placeholder = { Text(resolveString { account.supabaseGoogleClientIdPlaceholder }) },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("supabase_google_client_id_input")
        )

        errorMessage?.let { err ->
            Text(
                text = err,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
        savedMessage?.let { msg ->
            Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = appColors.accent
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (currentConfig.isCustomOverride) {
                OutlinedButton(
                    onClick = onReset,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("supabase_reset_config_button")
                ) {
                    Text(resolveString { account.supabaseConfigResetButton })
                }
            }
            Spacer(Modifier.weight(1f))
            Button(
                onClick = { onSave(urlInput, keyInput, googleClientInput) },
                enabled = urlInput.isNotBlank() && keyInput.isNotBlank(),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = appColors.accent,
                    contentColor = appColors.onAccent
                ),
                modifier = Modifier.testTag("supabase_save_config_button")
            ) {
                Text(resolveString { account.supabaseConfigSaveButton })
            }
        }
    }
}

class FdroidAccountScreenViewModel(
    private val coroutineScope: CoroutineScope,
    private val accountManager: AccountManager,
    private val supabaseService: SupabaseService,
    private val appPreferences: PreferencesContract.AppPreferences,
    private val liveTestHistoryRepository: LiveTestHistoryRepository
) : FdroidAccountScreenContract.ViewModel {

    private val _state = MutableStateFlow<ScreenState>(ScreenState.Loading)
    override val state: StateFlow<ScreenState> = _state

    override val supabaseState: StateFlow<SupabaseAuthState> = supabaseService.state
    override val runtimeConfig: StateFlow<SupabaseRuntimeConfig> = supabaseService.runtimeConfig

    private val _configMessage = MutableStateFlow<String?>(null)
    override val configMessage: StateFlow<String?> = _configMessage

    private val _configError = MutableStateFlow<String?>(null)
    override val configError: StateFlow<String?> = _configError

    private val _isMigratingLegacy = MutableStateFlow(false)
    override val isMigratingLegacy: StateFlow<Boolean> = _isMigratingLegacy

    private val _legacyMigrationMessage = MutableStateFlow<String?>(null)
    override val legacyMigrationMessage: StateFlow<String?> = _legacyMigrationMessage

    private val _userDisplayName = MutableStateFlow("")
    override val userDisplayName: StateFlow<String> = _userDisplayName

    private val _testHistory = MutableStateFlow<List<LiveTestHistoryRecord>>(emptyList())
    override val testHistory: StateFlow<List<LiveTestHistoryRecord>> = _testHistory

    private var hasAutoMigratedLegacy = false

    init {
        coroutineScope.launch {
            _userDisplayName.value = appPreferences.userDisplayName.get()
        }

        coroutineScope.launch {
            _testHistory.value = runCatching { liveTestHistoryRepository.getAll() }.getOrDefault(emptyList())
        }

        liveTestHistoryRepository.changesFlow
            .onEach {
                _testHistory.value = runCatching { liveTestHistoryRepository.getAll() }.getOrDefault(emptyList())
            }
            .launchIn(coroutineScope)

        accountManager.state
            .onEach {
                _state.value = when (it) {
                    AccountState.Loading -> ScreenState.Loading
                    AccountState.LoggedOut -> {
                        hasAutoMigratedLegacy = false
                        ScreenState.SignedOut
                    }
                    is AccountState.LoggedIn -> {
                        if (!hasAutoMigratedLegacy) {
                            hasAutoMigratedLegacy = true
                            migrateLegacyToSupabase()
                        }
                        ScreenState.SignedIn(
                            email = it.email,
                            subscriptionInfo = it.subscriptionInfo,
                            issue = it.issue
                        )
                    }

                    is AccountState.Error -> ScreenState.Error(it.issue)
                }
            }
            .launchIn(coroutineScope)
    }

    override fun updateUserDisplayName(name: String) {
        _userDisplayName.value = name
        coroutineScope.launch {
            appPreferences.userDisplayName.set(name)
        }
    }

    override fun deleteTestHistoryRecord(id: Long) {
        coroutineScope.launch {
            runCatching { liveTestHistoryRepository.deleteById(id) }
        }
    }

    override fun signIn(data: AccountScreenContract.ScreenData) {
        accountManager.signIn(data.refreshToken, data.idToken)
    }

    override fun signOut() {
        accountManager.signOut()
    }

    override fun refresh() {
        accountManager.refreshUserData()
    }

    override fun signInWithGoogleSupabase(onOpenBrowser: (String) -> Unit) {
        coroutineScope.launch {
            when (supabaseService.signInWithGoogle()) {
                SupabaseGoogleLoginOutcome.OpenBrowserOAuth -> {
                    supabaseService.buildGoogleOAuthUrl()?.let(onOpenBrowser)
                }

                else -> Unit
            }
        }
    }

    override fun saveSupabaseConfig(
        url: String,
        anonKey: String,
        googleWebClientId: String
    ) {
        coroutineScope.launch {
            _configMessage.value = null
            _configError.value = null
            supabaseService.updateRuntimeConfig(url, anonKey, googleWebClientId)
                .onSuccess { _configMessage.value = "Supabase connection saved." }
                .onFailure { _configError.value = it.message ?: "Invalid Supabase settings." }
        }
    }

    override fun resetSupabaseConfig() {
        coroutineScope.launch {
            _configMessage.value = null
            _configError.value = null
            supabaseService.resetRuntimeConfig()
        }
    }

    override fun signOutSupabase() {
        coroutineScope.launch {
            supabaseService.signOut()
        }
    }

    override fun uploadSupabaseBackup() {
        coroutineScope.launch {
            supabaseService.uploadBackup()
        }
    }

    override fun restoreSupabaseBackup() {
        coroutineScope.launch {
            supabaseService.restoreBackup()
        }
    }

    override fun migrateLegacyToSupabase() {
        if (_isMigratingLegacy.value) return
        coroutineScope.launch {
            _isMigratingLegacy.value = true
            _legacyMigrationMessage.value = null
            val result = supabaseService.migrateFromLegacyAccount()
            _legacyMigrationMessage.value = result.getOrElse { it.message ?: "Migration failed" }
            _isMigratingLegacy.value = false
        }
    }

}
