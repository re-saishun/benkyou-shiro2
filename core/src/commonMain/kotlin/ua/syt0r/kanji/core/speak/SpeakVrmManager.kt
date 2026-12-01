package ua.syt0r.kanji.core.speak

import kotlinx.coroutines.flow.StateFlow

enum class VrmModelStatus {
    NotDownloaded,
    Checking,
    Downloading,
    Ready,
    Error
}

data class VrmCharacterInfo(
    val character: SpeakCharacter,
    val isDownloaded: Boolean = false,
    val fileSizeBytes: Long = 0L,
    val remoteAvailable: Boolean? = null,
    val remoteSizeBytes: Long? = null,
    val statusDetail: String = "Belum diunduh"
)

data class VrmManagerState(
    val activeCharacter: SpeakCharacter = SpeakCharacter.Megumi,
    val activeStatus: VrmModelStatus = VrmModelStatus.NotDownloaded,
    val activeFilePath: String? = null,
    val downloadProgress: Float = 0f,
    val errorMessage: String? = null,
    val isCheckingAll: Boolean = false,
    val statusMessage: String? = null,
    val characterInfos: Map<SpeakCharacter, VrmCharacterInfo> = SpeakCharacter.entries.associateWith {
        VrmCharacterInfo(character = it)
    }
)

interface SpeakVrmManager {
    val state: StateFlow<VrmManagerState>
    suspend fun ensureLoaded(character: SpeakCharacter)
    suspend fun checkAllModels()
    suspend fun downloadModel(character: SpeakCharacter)
    suspend fun downloadAllMissingModels()
    suspend fun deleteDownloadedModels()
}
