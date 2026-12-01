package ua.syt0r.kanji.core.supabase

import io.ktor.client.request.forms.ChannelProvider
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import ua.syt0r.kanji.core.AppSecretsConfig
import ua.syt0r.kanji.core.NetworkClients
import ua.syt0r.kanji.core.backup.BackupManager
import ua.syt0r.kanji.core.file.PlatformFileHandler
import ua.syt0r.kanji.core.logger.Logger
import ua.syt0r.kanji.core.sync.SyncBackupFileProvider
import ua.syt0r.kanji.core.sync.use_case.ApplyRemoteSyncDataUseCase
import ua.syt0r.kanji.core.sync.use_case.ApplySyncResult
import ua.syt0r.kanji.core.time.TimeUtils
import ua.syt0r.kanji.core.user_data.preferences.PreferencesContract

data class SupabaseRuntimeConfig(
    val url: String = "",
    val anonKey: String = "",
    val googleWebClientId: String = "",
    val isCustomOverride: Boolean = false
) {
    val isConfigured: Boolean
        get() = url.isNotBlank() && anonKey.isNotBlank()
}

sealed interface SupabaseAuthState {
    data object NotConfigured : SupabaseAuthState
    data object Loading : SupabaseAuthState
    data class SignedOut(val lastError: String? = null) : SupabaseAuthState
    data class SignedIn(
        val userId: String,
        val email: String,
        val lastSyncTimestamp: Long?,
        val isSyncing: Boolean = false,
        val syncMessage: String? = null,
        val syncError: String? = null
    ) : SupabaseAuthState
}

sealed interface SupabaseGoogleLoginOutcome {
    data object SignedIn : SupabaseGoogleLoginOutcome
    data object OpenBrowserOAuth : SupabaseGoogleLoginOutcome
    data object Cancelled : SupabaseGoogleLoginOutcome
    data class Error(val message: String) : SupabaseGoogleLoginOutcome
}

interface SupabaseService {
    val state: StateFlow<SupabaseAuthState>
    val runtimeConfig: StateFlow<SupabaseRuntimeConfig>
    val isConfigured: Boolean

    fun buildGoogleOAuthUrl(): String?
    suspend fun signInWithGoogle(): SupabaseGoogleLoginOutcome
    suspend fun handleAuthDeepLink(url: String): Result<Unit>
    suspend fun signOut()
    suspend fun uploadBackup(): Result<Unit>
    suspend fun restoreBackup(): Result<Unit>
    suspend fun migrateFromLegacyAccount(): Result<String>

    suspend fun updateRuntimeConfig(
        url: String,
        anonKey: String,
        googleWebClientId: String
    ): Result<Unit>

    suspend fun resetRuntimeConfig()
    suspend fun getValidAccessToken(forceRefresh: Boolean = false): Result<String>

    companion object {
        const val REDIRECT_URI = "kanji-dojo://supabase-auth"
        private const val BACKUP_BUCKET = "user-backups"
    }
}

class DefaultSupabaseService(
    private val appSecretsConfig: AppSecretsConfig,
    private val appPreferences: PreferencesContract.AppPreferences,
    private val networkClients: NetworkClients,
    private val googleSignInBridge: GoogleSignInBridge,
    private val backupManager: BackupManager,
    private val syncBackupFileProvider: SyncBackupFileProvider,
    private val platformFileHandler: PlatformFileHandler,
    private val applyRemoteSyncDataUseCase: ApplyRemoteSyncDataUseCase,
    private val timeUtils: TimeUtils
) : SupabaseService {

    private val scope = CoroutineScope(Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }
    private val refreshMutex = Mutex()
    private val configMutex = Mutex()

    private val _runtimeConfig = MutableStateFlow(
        SupabaseRuntimeConfig(
            url = appSecretsConfig.supabaseUrl.trim().trimEnd('/'),
            anonKey = appSecretsConfig.supabaseAnonKey.trim(),
            googleWebClientId = appSecretsConfig.googleWebClientId.trim(),
            isCustomOverride = false
        )
    )
    override val runtimeConfig: StateFlow<SupabaseRuntimeConfig> = _runtimeConfig

    private val _state = MutableStateFlow<SupabaseAuthState>(SupabaseAuthState.Loading)
    override val state: StateFlow<SupabaseAuthState> = _state

    override val isConfigured: Boolean
        get() = _runtimeConfig.value.isConfigured

    init {
        scope.launch {
            loadRuntimeConfigFromPreferences()
            refreshLocalState()
        }
    }

    private suspend fun loadRuntimeConfigFromPreferences(): SupabaseRuntimeConfig {
        val customUrl = appPreferences.customSupabaseUrl.get().trim().trimEnd('/')
        val customKey = appPreferences.customSupabaseAnonKey.get().trim()
        val customClientId = appPreferences.customGoogleWebClientId.get().trim()

        val hasCustomUrlOrKey = customUrl.isNotBlank() && customKey.isNotBlank()
        val effectiveUrl = if (hasCustomUrlOrKey) {
            customUrl
        } else {
            appSecretsConfig.supabaseUrl.trim().trimEnd('/')
        }
        val effectiveKey = if (hasCustomUrlOrKey) {
            customKey
        } else {
            appSecretsConfig.supabaseAnonKey.trim()
        }
        val effectiveClientId = customClientId.ifBlank {
            appSecretsConfig.googleWebClientId.trim()
        }

        val resolved = SupabaseRuntimeConfig(
            url = effectiveUrl,
            anonKey = effectiveKey,
            googleWebClientId = effectiveClientId,
            isCustomOverride = hasCustomUrlOrKey || customClientId.isNotBlank()
        )
        _runtimeConfig.value = resolved
        return resolved
    }

    private suspend fun ensureRuntimeConfigLoaded(): SupabaseRuntimeConfig {
        return configMutex.withLock {
            loadRuntimeConfigFromPreferences()
        }
    }

    override suspend fun updateRuntimeConfig(
        url: String,
        anonKey: String,
        googleWebClientId: String
    ): Result<Unit> = runCatching {
        configMutex.withLock {
            val normalizedUrl = url.trim().trimEnd('/')
            val normalizedKey = anonKey.trim()
            val normalizedClientId = googleWebClientId.trim()

            require(normalizedUrl.isNotBlank() && normalizedKey.isNotBlank()) {
                "Supabase URL and Publishable Key are required."
            }
            require(
                normalizedUrl.startsWith("https://", ignoreCase = true) ||
                    normalizedUrl.startsWith("http://", ignoreCase = true)
            ) {
                "Supabase URL must start with https:// or http://"
            }

            val previousUrl = _runtimeConfig.value.url
            appPreferences.customSupabaseUrl.set(normalizedUrl)
            appPreferences.customSupabaseAnonKey.set(normalizedKey)
            appPreferences.customGoogleWebClientId.set(normalizedClientId)

            if (previousUrl.isNotBlank() && previousUrl != normalizedUrl) {
                clearStoredSessionInternal()
            }

            loadRuntimeConfigFromPreferences()
            refreshLocalState()
        }
    }

    override suspend fun resetRuntimeConfig() {
        configMutex.withLock {
            val previousUrl = _runtimeConfig.value.url
            appPreferences.customSupabaseUrl.set("")
            appPreferences.customSupabaseAnonKey.set("")
            appPreferences.customGoogleWebClientId.set("")

            val updated = loadRuntimeConfigFromPreferences()
            if (previousUrl != updated.url) {
                clearStoredSessionInternal()
            }
            refreshLocalState()
        }
    }

    override suspend fun getValidAccessToken(forceRefresh: Boolean): Result<String> = runCatching {
        val config = ensureRuntimeConfigLoaded()
        require(config.isConfigured) {
            "Supabase URL and Publishable Key are not configured. Set them in Account settings."
        }

        val currentBeforeLock = appPreferences.supabaseAccessToken.get()?.takeIf { it.isNotBlank() }
        val isCurrentExpired = currentBeforeLock?.let { isTokenExpired(it) } ?: true
        if (!forceRefresh && currentBeforeLock != null && !isCurrentExpired) {
            return@runCatching currentBeforeLock
        }

        refreshMutex.withLock {
            val latest = appPreferences.supabaseAccessToken.get()?.takeIf { it.isNotBlank() }
            val isLatestExpired = latest?.let { isTokenExpired(it) } ?: true
            if (!forceRefresh && latest != null && !isLatestExpired) {
                return@withLock latest
            }
            if (forceRefresh && latest != null && latest != currentBeforeLock && !isLatestExpired) {
                return@withLock latest
            }
            refreshAccessTokenOrThrow(config)
        }
    }

    private suspend fun clearStoredSessionInternal() {
        appPreferences.supabaseAccessToken.set(null)
        appPreferences.supabaseRefreshToken.set(null)
        appPreferences.supabaseUserId.set(null)
        appPreferences.supabaseUserEmail.set(null)
        appPreferences.supabaseLastSyncTimestamp.set(null)
    }

    private suspend fun refreshLocalState(lastError: String? = null) {
        if (!_runtimeConfig.value.isConfigured) {
            _state.value = SupabaseAuthState.NotConfigured
            return
        }
        val accessToken = appPreferences.supabaseAccessToken.get()
        val userId = appPreferences.supabaseUserId.get()
        val email = appPreferences.supabaseUserEmail.get()
        val lastSync = appPreferences.supabaseLastSyncTimestamp.get()

        _state.value = if (!accessToken.isNullOrBlank() && !userId.isNullOrBlank() && !email.isNullOrBlank()) {
            SupabaseAuthState.SignedIn(
                userId = userId,
                email = email,
                lastSyncTimestamp = lastSync
            )
        } else {
            SupabaseAuthState.SignedOut(lastError = lastError)
        }
    }

    override fun buildGoogleOAuthUrl(): String? {
        val config = _runtimeConfig.value
        if (!config.isConfigured) return null
        val redirect = SupabaseService.REDIRECT_URI
        return "${config.url}/auth/v1/authorize?provider=google&redirect_to=$redirect"
    }

    override suspend fun signInWithGoogle(): SupabaseGoogleLoginOutcome {
        val config = ensureRuntimeConfigLoaded()
        if (!config.isConfigured) {
            return SupabaseGoogleLoginOutcome.Error(
                "Enter your Supabase URL and Publishable Key in Account settings first."
            )
        }

        _state.value = SupabaseAuthState.Loading
        return when (val credResult = googleSignInBridge.signIn(config.googleWebClientId)) {
            is GoogleSignInResult.Success -> {
                val exchange = exchangeGoogleIdToken(config, credResult.idToken)
                exchange.fold(
                    onSuccess = {
                        SupabaseGoogleLoginOutcome.SignedIn
                    },
                    onFailure = { err ->
                        val msg = err.message ?: "Supabase authentication failed"
                        _state.value = SupabaseAuthState.SignedOut(msg)
                        SupabaseGoogleLoginOutcome.Error(msg)
                    }
                )
            }

            GoogleSignInResult.Cancelled -> {
                refreshLocalState()
                SupabaseGoogleLoginOutcome.Cancelled
            }

            GoogleSignInResult.NotConfigured -> {
                refreshLocalState()
                SupabaseGoogleLoginOutcome.OpenBrowserOAuth
            }

            is GoogleSignInResult.Error -> {
                Logger.d("Native Google Sign-In unavailable (${credResult.message}), falling back to OAuth browser flow")
                refreshLocalState()
                SupabaseGoogleLoginOutcome.OpenBrowserOAuth
            }
        }
    }

    private suspend fun exchangeGoogleIdToken(
        config: SupabaseRuntimeConfig,
        idToken: String
    ): Result<Unit> = runCatching {
        val url = "${config.url}/auth/v1/token?grant_type=id_token"
        val payload = buildJsonObject {
            put("provider", "google")
            put("id_token", idToken)
        }
        val response = networkClients.unauthenticatedClient.post(url) {
            header("apikey", config.anonKey)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(JsonObject.serializer(), payload))
        }
        val bodyText = response.bodyAsText()
        if (!response.status.isSuccess()) {
            throw IllegalStateException(extractSupabaseError(bodyText, response.status))
        }
        persistSessionFromAuthJson(config, bodyText)
    }

    override suspend fun handleAuthDeepLink(url: String): Result<Unit> = runCatching {
        val config = ensureRuntimeConfigLoaded()
        if (!config.isConfigured) {
            throw IllegalStateException("Supabase is not configured")
        }
        _state.value = SupabaseAuthState.Loading

        val params = parseUrlAndFragmentParams(url)
        val accessToken = params["access_token"]
        val refreshToken = params["refresh_token"]
        val errorDesc = params["error_description"] ?: params["error"]

        if (!errorDesc.isNullOrBlank()) {
            throw IllegalStateException(errorDesc)
        }
        if (accessToken.isNullOrBlank()) {
            throw IllegalStateException("Missing access token in Supabase callback")
        }

        val userInfo = fetchUserInfo(config, accessToken)
        appPreferences.supabaseAccessToken.set(accessToken)
        appPreferences.supabaseRefreshToken.set(refreshToken)
        appPreferences.supabaseUserId.set(userInfo.first)
        appPreferences.supabaseUserEmail.set(userInfo.second)
        refreshLocalState()
    }.onFailure { err ->
        _state.value = SupabaseAuthState.SignedOut(err.message)
    }

    override suspend fun signOut() {
        appPreferences.supabaseAccessToken.set(null)
        appPreferences.supabaseRefreshToken.set(null)
        appPreferences.supabaseUserId.set(null)
        appPreferences.supabaseUserEmail.set(null)
        refreshLocalState()
    }

    override suspend fun uploadBackup(): Result<Unit> {
        val current = _state.value as? SupabaseAuthState.SignedIn
            ?: return Result.failure(IllegalStateException("Not signed in to Supabase"))
        val config = ensureRuntimeConfigLoaded()
        if (!config.isConfigured) {
            return Result.failure(IllegalStateException("Supabase is not configured"))
        }

        _state.value = current.copy(isSyncing = true, syncMessage = null, syncError = null)
        val tempFile = syncBackupFileProvider()

        return runCatching {
            backupManager.backupTo(tempFile)
            val objectPath = "${config.url}/storage/v1/object/user-backups/${current.userId}/backup.zip"

            suspend fun attemptUpload(accessToken: String): HttpResponse {
                return networkClients.unauthenticatedClient.post(objectPath) {
                    header("apikey", config.anonKey)
                    header(HttpHeaders.Authorization, "Bearer $accessToken")
                    header("x-upsert", "true")
                    contentType(ContentType.Application.Zip)
                    setBody(platformFileHandler.read(tempFile))
                }
            }

            var token = getValidAccessToken(forceRefresh = false).getOrThrow()
            var response = attemptUpload(token)
            if (!response.status.isSuccess()) {
                val firstErrBody = response.bodyAsText()
                if (isAuthOrTokenError(response.status, firstErrBody)) {
                    token = getValidAccessToken(forceRefresh = true).getOrThrow()
                    response = attemptUpload(token)
                    if (!response.status.isSuccess()) {
                        val retryErrBody = response.bodyAsText()
                        throw IllegalStateException(extractSupabaseError(retryErrBody, response.status))
                    }
                } else {
                    throw IllegalStateException(extractSupabaseError(firstErrBody, response.status))
                }
            }

            val nowMs = timeUtils.now().toEpochMilliseconds()
            val localMs = appPreferences.localDataTimestamp.get()?.toEpochMilliseconds() ?: 0L
            val syncTs = maxOf(nowMs, localMs)
            appPreferences.supabaseLastSyncTimestamp.set(syncTs)
            _state.value = current.copy(
                lastSyncTimestamp = syncTs,
                isSyncing = false,
                syncMessage = "Backup uploaded to Supabase",
                syncError = null
            )
        }.also {
            platformFileHandler.delete(tempFile)
        }.onFailure { err ->
            Logger.e("Supabase upload failed: ${err.message}")
            _state.value = current.copy(
                isSyncing = false,
                syncMessage = null,
                syncError = err.message ?: "Supabase upload failed"
            )
        }
    }

    override suspend fun restoreBackup(): Result<Unit> {
        val current = _state.value as? SupabaseAuthState.SignedIn
            ?: return Result.failure(IllegalStateException("Not signed in to Supabase"))
        val config = ensureRuntimeConfigLoaded()
        if (!config.isConfigured) {
            return Result.failure(IllegalStateException("Supabase is not configured"))
        }

        _state.value = current.copy(isSyncing = true, syncMessage = null, syncError = null)
        val tempFile = syncBackupFileProvider()

        return runCatching {
            val objectPath = "${config.url}/storage/v1/object/user-backups/${current.userId}/backup.zip"

            suspend fun attemptDownload(accessToken: String): HttpResponse {
                return networkClients.unauthenticatedClient.get(objectPath) {
                    header("apikey", config.anonKey)
                    header(HttpHeaders.Authorization, "Bearer $accessToken")
                }
            }

            var token = getValidAccessToken(forceRefresh = false).getOrThrow()
            var response = attemptDownload(token)
            if (!response.status.isSuccess()) {
                val firstErrBody = response.bodyAsText()
                if (isAuthOrTokenError(response.status, firstErrBody)) {
                    token = getValidAccessToken(forceRefresh = true).getOrThrow()
                    response = attemptDownload(token)
                    if (!response.status.isSuccess()) {
                        val retryErrBody = response.bodyAsText()
                        throw IllegalStateException(extractSupabaseError(retryErrBody, response.status))
                    }
                } else {
                    throw IllegalStateException(extractSupabaseError(firstErrBody, response.status))
                }
            }

            platformFileHandler.write(tempFile, response.bodyAsChannel())
            backupManager.restoreFrom(tempFile)

            val nowMs = timeUtils.now().toEpochMilliseconds()
            val localMs = appPreferences.localDataTimestamp.get()?.toEpochMilliseconds() ?: 0L
            val syncTs = maxOf(nowMs, localMs)
            appPreferences.supabaseLastSyncTimestamp.set(syncTs)
            _state.value = current.copy(
                lastSyncTimestamp = syncTs,
                isSyncing = false,
                syncMessage = "Progress restored from Supabase",
                syncError = null
            )
        }.also {
            platformFileHandler.delete(tempFile)
        }.onFailure { err ->
            Logger.e("Supabase restore failed: ${err.message}")
            _state.value = current.copy(
                isSyncing = false,
                syncMessage = null,
                syncError = err.message ?: "Supabase restore failed"
            )
        }
    }

    override suspend fun migrateFromLegacyAccount(): Result<String> {
        return when (val pullResult = applyRemoteSyncDataUseCase()) {
            ApplySyncResult.Success -> {
                if (_state.value is SupabaseAuthState.SignedIn) {
                    val uploadResult = uploadBackup()
                    uploadResult.fold(
                        onSuccess = { Result.success("Legacy cloud progress pulled and synced to Supabase!") },
                        onFailure = { err ->
                            Result.failure(
                                IllegalStateException(
                                    "Legacy progress was restored locally, but Supabase upload failed: ${err.message}"
                                )
                            )
                        }
                    )
                } else {
                    Result.success("Legacy progress pulled to this device. Sign in with Google (Supabase) above to upload it!")
                }
            }

            is ApplySyncResult.Fail -> {
                Result.failure(
                    IllegalStateException("Could not download legacy cloud data (${pullResult.issue::class.simpleName})")
                )
            }
        }
    }

    private suspend fun persistSessionFromAuthJson(
        config: SupabaseRuntimeConfig,
        bodyText: String
    ) {
        val obj = json.decodeFromString<JsonObject>(bodyText)
        val accessToken = obj["access_token"]?.jsonPrimitive?.contentOrNull
            ?: throw IllegalStateException("Supabase response missing access_token")
        val refreshToken = obj["refresh_token"]?.jsonPrimitive?.contentOrNull
        val userObj = obj["user"]?.jsonObject

        val userId: String
        val email: String
        if (userObj != null) {
            userId = userObj["id"]?.jsonPrimitive?.contentOrNull
                ?: fetchUserInfo(config, accessToken).first
            email = userObj["email"]?.jsonPrimitive?.contentOrNull
                ?: fetchUserInfo(config, accessToken).second
        } else {
            val fetched = fetchUserInfo(config, accessToken)
            userId = fetched.first
            email = fetched.second
        }

        appPreferences.supabaseAccessToken.set(accessToken)
        if (!refreshToken.isNullOrBlank()) {
            appPreferences.supabaseRefreshToken.set(refreshToken)
        }
        appPreferences.supabaseUserId.set(userId)
        appPreferences.supabaseUserEmail.set(email)
        refreshLocalState()
    }

    private suspend fun fetchUserInfo(
        config: SupabaseRuntimeConfig,
        accessToken: String
    ): Pair<String, String> {
        val url = "${config.url}/auth/v1/user"
        val response = networkClients.unauthenticatedClient.get(url) {
            header("apikey", config.anonKey)
            header(HttpHeaders.Authorization, "Bearer $accessToken")
        }
        val body = response.bodyAsText()
        if (!response.status.isSuccess()) {
            throw IllegalStateException(extractSupabaseError(body, response.status))
        }
        val obj = json.decodeFromString<JsonObject>(body)
        val id = obj["id"]?.jsonPrimitive?.contentOrNull
            ?: throw IllegalStateException("Supabase user missing id")
        val email = obj["email"]?.jsonPrimitive?.contentOrNull ?: id
        return id to email
    }

    private suspend fun refreshAccessTokenOrThrow(config: SupabaseRuntimeConfig): String {
        val refreshToken = appPreferences.supabaseRefreshToken.get()
            ?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Supabase session expired, please sign in again")

        val url = "${config.url}/auth/v1/token?grant_type=refresh_token"
        val payload = buildJsonObject { put("refresh_token", refreshToken) }
        val response = networkClients.unauthenticatedClient.post(url) {
            header("apikey", config.anonKey)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(JsonObject.serializer(), payload))
        }
        val bodyText = response.bodyAsText()
        if (!response.status.isSuccess()) {
            if (response.status == HttpStatusCode.BadRequest || response.status == HttpStatusCode.Unauthorized) {
                signOut()
            }
            throw IllegalStateException(extractSupabaseError(bodyText, response.status))
        }
        persistSessionFromAuthJson(config, bodyText)
        return appPreferences.supabaseAccessToken.get()
            ?: throw IllegalStateException("Missing refreshed access token")
    }

    private fun parseUrlAndFragmentParams(rawUrl: String): Map<String, String> {
        val result = mutableMapOf<String, String>()
        runCatching {
            val parsed = Url(rawUrl)
            parsed.parameters.forEach { key, values ->
                values.firstOrNull()?.let { result[key] = it }
            }
        }
        val fragment = rawUrl.substringAfter('#', "")
        if (fragment.isNotBlank()) {
            fragment.split('&').forEach { pair ->
                val eqIdx = pair.indexOf('=')
                if (eqIdx > 0) {
                    val key = pair.substring(0, eqIdx)
                    val value = pair.substring(eqIdx + 1)
                    result[key] = value
                }
            }
        }
        return result
    }

    private fun extractSupabaseError(body: String, status: HttpStatusCode): String {
        val parsed = runCatching {
            val obj = json.decodeFromString<JsonObject>(body)
            obj["error_description"]?.jsonPrimitive?.contentOrNull
                ?: obj["msg"]?.jsonPrimitive?.contentOrNull
                ?: obj["message"]?.jsonPrimitive?.contentOrNull
                ?: obj["error"]?.jsonPrimitive?.contentOrNull
        }.getOrNull()
        return parsed ?: "HTTP ${status.value} ${status.description}"
    }

    private fun isAuthOrTokenError(status: HttpStatusCode, errorBody: String): Boolean {
        if (status == HttpStatusCode.Unauthorized || status == HttpStatusCode.Forbidden) return true
        val lower = errorBody.lowercase()
        return lower.contains("exp") ||
                lower.contains("claim") ||
                lower.contains("token") ||
                lower.contains("jwt") ||
                lower.contains("unauthorized") ||
                lower.contains("invalid signature")
    }

    @OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)
    private fun isTokenExpired(jwt: String, clockSkewSeconds: Long = 120): Boolean {
        return runCatching {
            val parts = jwt.split('.')
            if (parts.size < 2) return true
            val payload = parts[1]
            val decodedBytes = runCatching {
                kotlin.io.encoding.Base64.UrlSafe.decode(payload)
            }.getOrElse {
                val padded = when (payload.length % 4) {
                    2 -> "$payload=="
                    3 -> "$payload="
                    else -> payload
                }.replace('-', '+').replace('_', '/')
                kotlin.io.encoding.Base64.Default.decode(padded)
            }
            val decodedJson = decodedBytes.decodeToString()
            val jsonObject = json.decodeFromString<JsonObject>(decodedJson)
            val exp = jsonObject["exp"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: return false
            val nowSeconds = timeUtils.now().toEpochMilliseconds() / 1000
            nowSeconds >= (exp - clockSkewSeconds)
        }.getOrDefault(false)
    }

}
