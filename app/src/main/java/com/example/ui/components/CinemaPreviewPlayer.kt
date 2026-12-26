package com.example.ui.components

import android.net.Uri
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.CameraMotion
import com.example.model.ColorGradePreset
import com.example.model.SubtitleStyle
import com.example.model.TransitionStyle
import com.example.model.VideoProject
import com.example.model.VideoScene
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.CyanPrism
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PulseCoral
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Real-time animated 3D Cinema Preview viewport.
 * Renders 3D camera perspective transforms, beat-synced zoom pulses,
 * ColorMatrix LUT grading, transition overlays, and dynamic kinetic subtitles.
 */
@Composable
fun CinemaPreviewPlayer(
    project: VideoProject,
    scenes: List<VideoScene>,
    playbackMs: Long,
    totalDurationMs: Long,
    playing: Boolean,
    muted: Boolean,
    onTogglePlay: () -> Unit,
    onToggleMute: () -> Unit,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val safeTotal = totalDurationMs.coerceAtLeast(1000L)
    val clampedMs = playbackMs.coerceIn(0L, safeTotal)

    val (activeScene, localProgress, sceneIdx) = remember(scenes, clampedMs) {
        if (scenes.isEmpty()) Triple(null, 0f, 0)
        else {
            var acc = 0L
            var foundIdx = scenes.lastIndex
            var foundStart = 0L
            for (i in scenes.indices) {
                val dur = scenes[i].durationMs.coerceIn(1000L, 15000L)
                if (clampedMs < acc + dur) {
                    foundIdx = i
                    foundStart = acc
                    break
                }
                acc += dur
            }
            val sc = scenes[foundIdx]
            val dur = sc.durationMs.coerceIn(1000L, 15000L)
            val prog = ((clampedMs - foundStart).toFloat() / dur.toFloat()).coerceIn(0f, 1f)
            Triple(sc, prog, foundIdx)
        }
    }

    // Beat pulse synced to BPM
    val beatPeriodMs = (60_000f / project.musicBpm.coerceIn(60L, 180L).toFloat()).coerceAtLeast(300f)
    val beatPhase = ((clampedMs % beatPeriodMs.toLong()) / beatPeriodMs)
    val beatPulse = (1f - beatPhase).let { it * it } * (activeScene?.beatSyncEmphasis?.toFloat() ?: 0.5f)

    // ColorMatrix grading LUT matching VideoExportEngine
    val colorFilter = remember(
        project.colorGradePreset,
        project.colorContrast,
        project.colorSaturation,
        project.colorWarmth,
        project.colorExposure,
    ) {
        val cm = ColorMatrix().apply { setToSaturation(project.colorSaturation.toFloat().coerceIn(0f, 2f)) }
        val c = project.colorContrast.toFloat().coerceIn(0.5f, 2f)
        val t = (-0.5f * c + 0.5f) * 255f + project.colorExposure.toFloat() * 65f
        val rW = 1f + project.colorWarmth.toFloat() * 0.22f
        val bW = 1f - project.colorWarmth.toFloat() * 0.22f
        val gShift = if (project.colorGradeEnum == ColorGradePreset.CYBER_NEON) 0.94f else 1f
        val contrastMatrix = ColorMatrix(
            floatArrayOf(
                c * rW, 0f, 0f, 0f, t,
                0f, c * gShift, 0f, 0f, t,
                0f, 0f, c * bW, 0f, t,
                0f, 0f, 0f, 1f, 0f,
            )
        )
        cm.timesAssign(contrastMatrix)
        ColorFilter.colorMatrix(cm)
    }

    // 3D Camera Motion transforms
    val motion = activeScene?.cameraMotionEnum ?: CameraMotion.DOLLY_IN
    val targetScale = when (motion) {
        CameraMotion.DOLLY_IN -> 1.05f + localProgress * 0.14f
        CameraMotion.ORBIT_3D -> 1.12f + sin(localProgress * PI).toFloat() * 0.05f
        CameraMotion.PARALLAX_ZOOM -> 1.18f - localProgress * 0.13f
        CameraMotion.PAN_RIGHT -> 1.12f
        CameraMotion.CRANE_UP -> 1.10f + localProgress * 0.05f
        CameraMotion.DUTCH_DRIFT -> 1.13f
    } + beatPulse * 0.025f

    val rotY = when (motion) {
        CameraMotion.ORBIT_3D -> (localProgress - 0.5f) * 14f
        CameraMotion.PAN_RIGHT -> (localProgress - 0.5f) * -8f
        else -> 0f
    }
    val rotX = when (motion) {
        CameraMotion.CRANE_UP -> (0.5f - localProgress) * 7f
        CameraMotion.DOLLY_IN -> sin(localProgress * PI).toFloat() * 3f
        else -> 0f
    }
    val rotZ = when (motion) {
        CameraMotion.DUTCH_DRIFT -> (localProgress - 0.5f) * 3.8f
        else -> 0f
    }
    val transX = when (motion) {
        CameraMotion.PAN_RIGHT -> (localProgress - 0.5f) * -36f
        CameraMotion.ORBIT_3D -> cos(localProgress * PI).toFloat() * 20f
        else -> 0f
    }
    val transY = when (motion) {
        CameraMotion.CRANE_UP -> (0.5f - localProgress) * 28f
        else -> 0f
    }

    val transitionOut = activeScene?.transitionOutEnum ?: project.transitionEnum
    val inTransition = localProgress > 0.80f
    val tr = if (inTransition) ((localProgress - 0.80f) / 0.20f).coerceIn(0f, 1f) else 0f
    val nextScene = scenes.getOrNull(sceneIdx + 1)

    val previewFallback = if (LocalInspectionMode.current) painterResource(R.drawable.img_sample_cinema) else null
    val aspectFloat = project.aspectRatioEnum.ratioFloat.coerceIn(0.75f, 1.85f)

    Column(modifier = modifier.fillMaxWidth()) {
        // Video Viewport
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(aspectFloat)
                .clip(RoundedCornerShape(18.dp))
                .background(ObsidianVoid)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp)),
        ) {
            // Current 3D animated frame
            val currModel: Any = activeScene?.localImageUri?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
                ?: R.drawable.img_sample_cinema

            AsyncImage(
                model = currModel,
                contentDescription = stringResource(R.string.cd_scene_preview),
                placeholder = previewFallback,
                error = previewFallback,
                contentScale = ContentScale.Crop,
                colorFilter = colorFilter,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        cameraDistance = 12f * density
                        scaleX = targetScale + (if (transitionOut == TransitionStyle.ZOOM_WARP) tr * 0.22f else 0f)
                        scaleY = targetScale + (if (transitionOut == TransitionStyle.ZOOM_WARP) tr * 0.22f else 0f)
                        rotationX = rotX
                        rotationY = rotY + (if (transitionOut == TransitionStyle.MORPH_3D) tr * 24f else 0f)
                        rotationZ = rotZ
                        translationX = transX + (if (transitionOut == TransitionStyle.WHIP_PAN) -tr * 160f else 0f)
                        translationY = transY
                    },
            )

            // Cross dissolve / morph transition overlay
            if (inTransition && (transitionOut == TransitionStyle.CROSS_DISSOLVE || transitionOut == TransitionStyle.MORPH_3D) && nextScene != null) {
                val nextModel: Any = nextScene.localImageUri?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
                    ?: R.drawable.img_sample_cinema
                AsyncImage(
                    model = nextModel,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    colorFilter = colorFilter,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = tr },
                )
            }

            // Light leak / Zoom warp / Glitch cut transition effects
            if (inTransition) {
                when (transitionOut) {
                    TransitionStyle.LIGHT_LEAK -> Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Color.Transparent,
                                        CinemaAmber.copy(alpha = tr * 0.72f),
                                        Color.Transparent,
                                    )
                                )
                            )
                    )
                    TransitionStyle.ZOOM_WARP -> Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(CyanPrism.copy(alpha = sin(tr * PI).toFloat() * 0.35f))
                    )
                    TransitionStyle.GLITCH_CUT -> Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(16.dp)
                                .background(PulseCoral.copy(alpha = tr * 0.55f))
                        )
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(12.dp)
                                .background(CyanPrism.copy(alpha = tr * 0.55f))
                        )
                    }
                    TransitionStyle.WHIP_PAN -> Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(ObsidianVoid.copy(alpha = tr * 0.55f))
                    )
                    else -> {}
                }
            }

            // Scrim for legible subtitles & badges
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to ObsidianVoid.copy(alpha = 0.45f),
                            0.25f to Color.Transparent,
                            0.62f to Color.Transparent,
                            1.0f to ObsidianVoid.copy(alpha = 0.85f),
                        )
                    )
            )

            // Top HUD telemetry chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp)
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    color = ObsidianVoid.copy(alpha = 0.68f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.border(1.dp, CyanPrism.copy(alpha = 0.35f), RoundedCornerShape(8.dp)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (activeScene?.aiEnhanced == true) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = CyanPrism,
                                modifier = Modifier.size(12.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                        }
                        Text(
                            text = "SHOT ${sceneIdx + 1}/${maxOf(scenes.size, 1)} · ${motion.label.uppercase()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                        )
                    }
                }
                Surface(
                    color = ObsidianVoid.copy(alpha = 0.68f),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text(
                        text = "${project.resolutionEnum.wireValue} · ${project.musicBpm} BPM",
                        style = MaterialTheme.typography.labelSmall,
                        color = CinemaAmber,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            // Dynamic word-by-word kinetic subtitle overlay
            val subText = activeScene?.subtitleText?.ifBlank { activeScene.narrationLine }.orEmpty()
            if (subText.isNotBlank()) {
                DynamicSubtitleOverlay(
                    text = subText,
                    progress = localProgress,
                    style = project.subtitleEnum,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 20.dp, vertical = 20.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Transport Controls + Timeline Scrubber
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onTogglePlay,
                modifier = Modifier.testTag("preview_play_pause_button"),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(CyanPrism),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.cd_play_pause),
                        tint = ObsidianVoid,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            Slider(
                value = clampedMs.toFloat(),
                onValueChange = { onSeek(it.toLong()) },
                valueRange = 0f..safeTotal.toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = CyanPrism,
                    activeTrackColor = CyanPrism,
                    inactiveTrackColor = MaterialTheme.colorScheme.outline,
                ),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp)
                    .testTag("timeline_scrubber"),
            )

            Text(
                text = "${formatTimecode(clampedMs)} / ${formatTimecode(safeTotal)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            IconButton(
                onClick = onToggleMute,
                modifier = Modifier.testTag("preview_mute_button"),
            ) {
                Icon(
                    imageVector = if (muted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                    contentDescription = stringResource(R.string.cd_toggle_mute),
                    tint = if (muted) MaterialTheme.colorScheme.onSurfaceVariant else CyanPrism,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun DynamicSubtitleOverlay(
    text: String,
    progress: Float,
    style: SubtitleStyle,
    modifier: Modifier = Modifier,
) {
    val words = remember(text) { text.split(Regex("\\s+")).filter { it.isNotBlank() } }
    if (words.isEmpty()) return
    val activeIdx = (progress * words.size).toInt().coerceIn(0, words.lastIndex)
    val scaleBounce by animateFloatAsState(
        targetValue = if (style == SubtitleStyle.KINETIC_POP) 1.04f else 1f,
        label = "sub_bounce",
    )

    val boxBg = when (style) {
        SubtitleStyle.BOLD_BOX -> ObsidianVoid.copy(alpha = 0.88f)
        SubtitleStyle.MINIMAL_SERIF -> ObsidianVoid.copy(alpha = 0.56f)
        else -> Color.Transparent
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(boxBg)
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .graphicsLayer { scaleX = scaleBounce; scaleY = scaleBounce },
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val start = if (words.size > 6) (activeIdx / 5) * 5 else 0
            val slice = words.subList(start, minOf(words.size, start + 5))
            slice.forEachIndexed { offset, word ->
                val isCurrent = (start + offset) == activeIdx
                val wordColor = when (style) {
                    SubtitleStyle.NEON_KARAOKE -> if (isCurrent) CyanPrism else Color.White.copy(alpha = 0.72f)
                    SubtitleStyle.KINETIC_POP -> if (isCurrent) CinemaAmber else Color.White
                    else -> Color.White
                }
                Text(
                    text = word + " ",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = if (isCurrent || style == SubtitleStyle.BOLD_BOX) FontWeight.ExtraBold else FontWeight.SemiBold,
                        fontFamily = if (style == SubtitleStyle.MINIMAL_SERIF) FontFamily.Serif else MaterialTheme.typography.titleMedium.fontFamily,
                    ),
                    color = wordColor,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

fun formatTimecode(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val m = totalSec / 60L
    val s = totalSec % 60L
    return "%d:%02d".format(m, s)
}
