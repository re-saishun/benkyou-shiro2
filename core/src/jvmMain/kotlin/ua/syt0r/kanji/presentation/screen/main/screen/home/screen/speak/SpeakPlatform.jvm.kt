package ua.syt0r.kanji.presentation.screen.main.screen.home.screen.speak

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image as SkiaImage
import ua.syt0r.kanji.core.speak.SpeakCameraFraming
import ua.syt0r.kanji.core.speak.SpeakCharacter
import ua.syt0r.kanji.core.speak.VrmGlbParser
import ua.syt0r.kanji.presentation.common.theme.appCardBorder
import ua.syt0r.kanji.presentation.common.theme.appColors
import java.io.File
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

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
    val currentOnLoaded by rememberUpdatedState(onModelLoaded)
    val currentOnError by rememberUpdatedState(onModelError)
    val currentOnTouched by rememberUpdatedState(onCharacterTouched)

    var thumbnailBitmap by remember(modelFilePath) { mutableStateOf<ImageBitmap?>(null) }
    var modelTitle by remember(modelFilePath) { mutableStateOf(character.displayName) }

    LaunchedEffect(modelFilePath) {
        val parsed = withContext(Dispatchers.IO) {
            val file = File(modelFilePath)
            VrmGlbParser.parse(file)
        }
        if (parsed == null) {
            currentOnError("Could not read local VRM model file.")
            return@LaunchedEffect
        }
        val decodedThumb = withContext(Dispatchers.Default) {
            parsed.thumbnailBytes?.let { bytes ->
                runCatching { SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull()
            }
        }
        thumbnailBitmap = decodedThumb
        if (parsed.title.isNotBlank()) {
            modelTitle = parsed.title
        }
        currentOnLoaded()
    }

    val appColors = MaterialTheme.appColors
    val infinite = rememberInfiniteTransition(label = "desktop_avatar_motion")
    val breathPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "breath"
    )
    val voicePulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900),
            repeatMode = RepeatMode.Restart
        ),
        label = "voice_pulse"
    )

    var dragYaw by remember { mutableFloatStateOf(0f) }
    var dragPitch by remember { mutableFloatStateOf(0f) }
    var scrollZoom by remember { mutableFloatStateOf(1f) }
    var reactionImpulse by remember { mutableFloatStateOf(0f) }
    var reactionKind by remember { mutableStateOf("none") }
    var viewportHeightPx by remember { mutableFloatStateOf(400f) }

    LaunchedEffect(reactionImpulse) {
        if (reactionImpulse > 0f) {
            delay(1100L)
            reactionImpulse = 0f
            reactionKind = "none"
        }
    }

    val framingZoom by animateFloatAsState(
        targetValue = when (framing) {
            SpeakCameraFraming.Bust -> 1.24f
            SpeakCameraFraming.WaistUp -> 1.04f
            SpeakCameraFraming.FullBody -> 0.88f
        } * scrollZoom,
        animationSpec = spring(stiffness = 260f),
        label = "framing_zoom"
    )
    val smoothVolume by animateFloatAsState(
        targetValue = if (isSpeaking) audioVolume.coerceIn(0.05f, 1f) else 0f,
        animationSpec = tween(durationMillis = 90),
        label = "voice_vol"
    )
    val animatedReaction by animateFloatAsState(
        targetValue = reactionImpulse,
        animationSpec = spring(dampingRatio = 0.52f, stiffness = 280f),
        label = "reaction"
    )

    val emotionAccent = when (emotion.lowercase()) {
        "happy", "encouraging" -> Color(0xFF4CAF50)
        "surprised" -> Color(0xFFFF9800)
        "thinking" -> Color(0xFF3F51B5)
        "relaxed" -> Color(0xFF009688)
        "sad" -> Color(0xFF607D8B)
        "angry" -> Color(0xFFE53935)
        else -> appColors.accent
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { viewportHeightPx = it.height.toFloat().coerceAtLeast(1f) }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDrag = { change, dragAmount ->
                        change.consume()
                        dragYaw = (dragYaw + dragAmount.x * 0.14f).coerceIn(-22f, 22f)
                        dragPitch = (dragPitch - dragAmount.y * 0.10f).coerceIn(-14f, 14f)
                    },
                    onDragEnd = {
                        dragYaw = 0f
                        dragPitch = 0f
                    }
                )
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = {
                        dragYaw = 0f
                        dragPitch = 0f
                        scrollZoom = 1f
                    },
                    onTap = { offset ->
                        val relY = offset.y / viewportHeightPx
                        val region = when {
                            relY < 0.38f -> "headpat"
                            relY > 0.70f -> "bow"
                            else -> "wave"
                        }
                        reactionKind = region
                        reactionImpulse = 1f
                        currentOnTouched(region)
                    }
                )
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type == PointerEventType.Scroll) {
                            val dy = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                            if (dy != 0f) {
                                scrollZoom = (scrollZoom - dy * 0.08f).coerceIn(0.75f, 1.6f)
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        val breathY = sin(breathPhase) * 5f + (if (reactionKind == "bow") animatedReaction * 14f else -animatedReaction * 8f)
        val tiltRoll = when (emotion.lowercase()) {
            "thinking" -> 5.5f
            "happy", "encouraging" -> sin(voicePulse) * 2.5f
            else -> sin(breathPhase * 0.5f) * 1.4f
        } + (if (reactionKind == "headpat") animatedReaction * 7f else 0f)

        // Ambient glow and audio-reactive rings
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height * 0.46f)
            val baseRadius = size.minDimension * 0.27f * framingZoom.coerceIn(0.85f, 1.3f)

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        emotionAccent.copy(alpha = if (isCallLive) 0.24f else 0.12f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = baseRadius * 1.9f
                ),
                radius = baseRadius * 1.9f,
                center = center
            )

            if (isCallLive) {
                val ringAlpha = (0.25f + smoothVolume * 0.55f).coerceIn(0.2f, 0.85f)
                val expand = 1f + smoothVolume * 0.22f + (if (isListening) 0.04f * sin(voicePulse) else 0f)
                drawCircle(
                    color = emotionAccent.copy(alpha = ringAlpha),
                    radius = baseRadius * expand,
                    center = center,
                    style = Stroke(width = (3.dp.toPx() + smoothVolume * 5.dp.toPx()))
                )
                if (isSpeaking) {
                    drawCircle(
                        color = appColors.accent.copy(alpha = 0.22f * smoothVolume),
                        radius = baseRadius * (expand + 0.14f),
                        center = center,
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
            }
        }

        // Character portrait medallion / stage
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .offset { IntOffset(0, breathY.roundToInt()) }
                .graphicsLayer {
                    scaleX = framingZoom
                    scaleY = framingZoom
                    rotationY = dragYaw
                    rotationX = dragPitch
                    rotationZ = tiltRoll
                }
        ) {
            val frameSize = 210.dp
            Box(
                modifier = Modifier
                    .size(frameSize)
                    .clip(CircleShape)
                    .background(appColors.card)
                    .border(
                        width = if (isSpeaking) 4.dp else 2.dp,
                        color = if (isSpeaking) emotionAccent else appColors.progressTrack,
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                val bmp = thumbnailBitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp,
                        contentDescription = modelTitle,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    StylizedAvatarFallback(
                        character = character,
                        isSpeaking = isSpeaking,
                        speakingVolume = smoothVolume,
                        emotion = emotion,
                        accent = emotionAccent,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Subtle speaking waveform bar overlay at bottom of portrait when thumbnail is shown
                if (bmp != null && (isSpeaking || isListening)) {
                    Canvas(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 14.dp)
                            .size(width = 76.dp, height = 22.dp)
                    ) {
                        val bars = 7
                        val barWidth = size.width / (bars * 2f - 1f)
                        for (i in 0 until bars) {
                            val dist = kotlin.math.abs(i - bars / 2f) / (bars / 2f)
                            val wave = 0.35f + 0.65f * kotlin.math.abs(sin(voicePulse * 2f + i * 0.9f))
                            val energy = if (isSpeaking) smoothVolume else 0.18f
                            val h = (size.height * (0.25f + (1f - dist * 0.45f) * wave * energy))
                                .coerceIn(3f, size.height)
                            val x = i * barWidth * 2f
                            val y = (size.height - h) / 2f
                            drawLine(
                                color = emotionAccent,
                                start = Offset(x + barWidth / 2f, y),
                                end = Offset(x + barWidth / 2f, y + h),
                                strokeWidth = barWidth,
                                cap = StrokeCap.Round
                            )
                        }
                    }
                }
            }

            if (isCallLive || emotion.lowercase() != "neutral" || mood != 0) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = appColors.card.copy(alpha = 0.88f),
                    border = appCardBorder()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(emotionAccent)
                        )
                        val moodSuffix = if (mood != 0) " • ${if (mood > 0) "+$mood" else mood}" else ""
                        Text(
                            text = emotion.replaceFirstChar { it.uppercase() } + moodSuffix,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = appColors.textPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StylizedAvatarFallback(
    character: SpeakCharacter,
    isSpeaking: Boolean,
    speakingVolume: Float,
    emotion: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val bgTop = if (character == SpeakCharacter.Megumi) Color(0xFFFFECEF) else Color(0xFFE8EEF7)
    val bgBottom = if (character == SpeakCharacter.Megumi) Color(0xFFFBD3E0) else Color(0xFFCFDCEB)
    val hairColor = if (character == SpeakCharacter.Megumi) Color(0xFF3E2B38) else Color(0xFF253245)

    Canvas(
        modifier = modifier.background(Brush.verticalGradient(listOf(bgTop, bgBottom)))
    ) {
        val cx = size.width / 2f
        val cy = size.height * 0.46f
        val headR = size.minDimension * 0.25f

        // Shoulders
        drawArc(
            color = accent.copy(alpha = 0.82f),
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = true,
            topLeft = Offset(cx - headR * 1.55f, cy + headR * 0.85f),
            size = Size(headR * 3.1f, headR * 2.2f)
        )

        // Back hair & head silhouette
        drawCircle(color = hairColor, radius = headR * 1.12f, center = Offset(cx, cy - headR * 0.08f))
        drawCircle(color = Color(0xFFFFE5D6), radius = headR * 0.92f, center = Offset(cx, cy + headR * 0.04f))

        // Eyes
        val eyeY = cy + headR * 0.04f
        val eyeDx = headR * 0.36f
        val eyeR = headR * 0.11f
        if (emotion.equals("happy", ignoreCase = true) || emotion.equals("relaxed", ignoreCase = true)) {
            drawArc(
                color = hairColor,
                startAngle = 195f,
                sweepAngle = 150f,
                useCenter = false,
                topLeft = Offset(cx - eyeDx - eyeR, eyeY - eyeR * 0.5f),
                size = Size(eyeR * 2f, eyeR * 1.4f),
                style = Stroke(width = 3.5f, cap = StrokeCap.Round)
            )
            drawArc(
                color = hairColor,
                startAngle = 195f,
                sweepAngle = 150f,
                useCenter = false,
                topLeft = Offset(cx + eyeDx - eyeR, eyeY - eyeR * 0.5f),
                size = Size(eyeR * 2f, eyeR * 1.4f),
                style = Stroke(width = 3.5f, cap = StrokeCap.Round)
            )
        } else {
            drawCircle(color = hairColor, radius = eyeR, center = Offset(cx - eyeDx, eyeY))
            drawCircle(color = hairColor, radius = eyeR, center = Offset(cx + eyeDx, eyeY))
        }

        // Reactive mouth
        val mouthY = cy + headR * 0.44f
        val mouthOpen = if (isSpeaking) (headR * 0.28f * (0.25f + speakingVolume)).coerceAtLeast(4f) else 0f
        if (mouthOpen > 1f) {
            drawOval(
                color = Color(0xFFD16670),
                topLeft = Offset(cx - headR * 0.16f, mouthY - mouthOpen * 0.5f),
                size = Size(headR * 0.32f, mouthOpen)
            )
        } else {
            drawArc(
                color = Color(0xFFB55D66),
                startAngle = 20f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(cx - headR * 0.18f, mouthY - headR * 0.12f),
                size = Size(headR * 0.36f, headR * 0.22f),
                style = Stroke(width = 3.2f, cap = StrokeCap.Round)
            )
        }
    }
}
