package ua.syt0r.kanji.presentation.screen.main.screen.home.screen.speak

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

@Composable
actual fun KeepScreenOn(enabled: Boolean) = Unit

@Composable
actual fun rememberAudioPermissionState(
    onPermissionGranted: () -> Unit
): AudioPermissionState = remember(onPermissionGranted) {
    AudioPermissionState(isGranted = true, requestPermission = onPermissionGranted)
}

@Composable
actual fun VrmAvatarViewport(
    character: SpeakCharacter,
    modelFilePath: String,
    framing: SpeakCameraFraming,
    audioVolume: Float,
    isSpeaking: Boolean,
    isListening: Boolean,
    emotion: String,
    mood: Int,
    isCallLive: Boolean,
    onModelLoaded: () -> Unit,
    onModelError: (String) -> Unit,
    onCharacterTouched: (String) -> Unit,
    modifier: Modifier
) {
    LaunchedEffect(modelFilePath) {
        onModelError("VRM avatar rendering is not available on desktop yet.")
    }
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("VRM avatar rendering is not available on desktop yet.")
    }
}
