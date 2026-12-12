package ua.syt0r.kanji.desktopApp

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import ua.syt0r.kanji.core.supabase.SupabaseAuthState
import ua.syt0r.kanji.core.supabase.SupabaseGoogleLoginOutcome
import ua.syt0r.kanji.core.supabase.SupabaseService
import ua.syt0r.kanji.core.AccountManager
import ua.syt0r.kanji.presentation.screen.main.MainNavigationState
import ua.syt0r.kanji.presentation.screen.main.screen.account.AccountScreenContract
import ua.syt0r.kanji.presentation.screen.main.screen.sponsor.SponsorScreenContract

object DesktopAccountScreenContent : AccountScreenContract.Content {
    @Composable
    override fun invoke(
        state: MainNavigationState,
        data: AccountScreenContract.ScreenData?
    ) {
        val service = koinInject<SupabaseService>()
        val accountManager = koinInject<AccountManager>()
        val authState by service.state.collectAsState()
        val config by service.runtimeConfig.collectAsState()
        val snackbarHostState = remember { SnackbarHostState() }
        val scope = rememberCoroutineScope()
        val uriHandler = LocalUriHandler.current

        var url by remember { mutableStateOf(config.url) }
        var anonKey by remember { mutableStateOf(config.anonKey) }
        var googleClientId by remember { mutableStateOf(config.googleWebClientId) }
        var isWorking by remember { mutableStateOf(false) }

        LaunchedEffect(config) {
            url = config.url
            anonKey = config.anonKey
            googleClientId = config.googleWebClientId
        }
        LaunchedEffect(data) {
            data?.let { accountManager.signIn(it.refreshToken, it.idToken) }
        }

        fun launchAction(action: suspend () -> Result<Unit>) {
            scope.launch {
                isWorking = true
                val result = action()
                isWorking = false
                result.fold(
                    onSuccess = { snackbarHostState.showSnackbar("Done") },
                    onFailure = { snackbarHostState.showSnackbar(it.message ?: "Request failed") }
                )
            }
        }

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { padding ->
            Column(
                modifier = Modifier
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(onClick = state::navigateBack) { Text("Back") }
                Text("Account and cloud sync", style = MaterialTheme.typography.headlineSmall)
                when (val current = authState) {
                    SupabaseAuthState.Loading -> CircularProgressIndicator()
                    SupabaseAuthState.NotConfigured -> Text("Configure Supabase below to enable sign-in and sync.")
                    is SupabaseAuthState.SignedOut -> {
                        Text(current.lastError ?: "Not signed in")
                        Button(
                            enabled = !isWorking && config.isConfigured,
                            onClick = {
                                scope.launch {
                                    when (val outcome = service.signInWithGoogle()) {
                                        SupabaseGoogleLoginOutcome.SignedIn ->
                                            snackbarHostState.showSnackbar("Signed in")
                                        SupabaseGoogleLoginOutcome.OpenBrowserOAuth -> {
                                            val authUrl = service.buildGoogleOAuthUrl()
                                            if (authUrl == null) {
                                                snackbarHostState.showSnackbar("Supabase is not configured.")
                                            } else {
                                                uriHandler.openUri(authUrl)
                                            }
                                        }
                                        SupabaseGoogleLoginOutcome.Cancelled -> Unit
                                        is SupabaseGoogleLoginOutcome.Error ->
                                            snackbarHostState.showSnackbar(outcome.message)
                                    }
                                }
                            }
                        ) {
                            Text("Sign in with Google")
                        }
                    }
                    is SupabaseAuthState.SignedIn -> {
                        Text("Signed in as ${current.email}")
                        if (current.isSyncing) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CircularProgressIndicator()
                                Text(current.syncMessage ?: "Syncing…")
                            }
                        } else {
                            current.syncError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                            current.syncMessage?.let { Text(it) }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(enabled = !isWorking, onClick = {
                                    launchAction(service::uploadBackup)
                                }) { Text("Back up now") }
                                OutlinedButton(enabled = !isWorking, onClick = {
                                    launchAction(service::restoreBackup)
                                }) { Text("Restore") }
                            }
                        }
                        OutlinedButton(
                            enabled = !isWorking,
                            onClick = {
                                scope.launch {
                                    service.signOut()
                                    accountManager.signOut()
                                }
                            }
                        ) { Text("Sign out") }
                    }
                }

                Spacer(Modifier.height(8.dp))
                Text("Supabase configuration", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Supabase URL") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = anonKey,
                    onValueChange = { anonKey = it },
                    label = { Text("Supabase publishable key") },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = googleClientId,
                    onValueChange = { googleClientId = it },
                    label = { Text("Google web client ID (optional)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = !isWorking, onClick = {
                        scope.launch {
                            isWorking = true
                            val result = service.updateRuntimeConfig(url, anonKey, googleClientId)
                            isWorking = false
                            result.fold(
                                onSuccess = { snackbarHostState.showSnackbar("Configuration saved") },
                                onFailure = { snackbarHostState.showSnackbar(it.message ?: "Could not save configuration") }
                            )
                        }
                    }) { Text("Save") }
                    OutlinedButton(enabled = !isWorking, onClick = {
                        scope.launch { service.resetRuntimeConfig() }
                    }) { Text("Reset") }
                }
            }
        }
    }
}

object DesktopSponsorScreenContent : SponsorScreenContract.Content {
    @Composable
    override fun invoke(state: MainNavigationState) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TextButton(onClick = state::navigateBack) { Text("Back") }
            Text("Support development", style = MaterialTheme.typography.headlineSmall)
            Text("Thank you for supporting 勉強 Shiro!")
        }
    }
}
