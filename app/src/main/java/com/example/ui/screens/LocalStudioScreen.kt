package com.example.ui.screens

import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.media.AudioSynthEngine
import com.example.media.ExportResult
import com.example.media.MediaFileHelper
import com.example.media.VideoExportEngine
import com.example.model.AspectRatioPreset
import com.example.model.CameraMotion
import com.example.model.ColorGradePreset
import com.example.model.ExportResolution
import com.example.model.MusicMood
import com.example.model.SubtitleStyle
import com.example.model.TransitionStyle
import com.example.model.VideoProject
import com.example.model.VideoScene
import com.example.ui.components.CinemaPreviewPlayer
import com.example.ui.theme.CyanPrism
import com.example.ui.theme.CyanPrismContainer
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.StudioSurface
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Purely on-device video studio that operates without Firebase Auth, Firestore, or cloud AI.
 * Uses the real Android Photo Picker, CinemaPreviewPlayer, AudioSynthEngine, and
 * hardware-accelerated VideoExportEngine (MediaCodec + MediaMuxer up to 4K).
 */
@Composable
fun LocalStudioScreen(
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var title by remember { mutableStateOf("My 3D Reel") }
    var aspectRatio by remember { mutableStateOf(AspectRatioPreset.VERTICAL_9_16) }
    var colorGrade by remember { mutableStateOf(ColorGradePreset.CINEMA_TEAL_AMBER) }
    var transition by remember { mutableStateOf(TransitionStyle.ZOOM_WARP) }
    var subtitleStyle by remember { mutableStateOf(SubtitleStyle.KINETIC_POP) }
    var musicMood by remember { mutableStateOf(MusicMood.CINEMATIC_PULSE) }
    var musicBpm by remember { mutableIntStateOf(musicMood.defaultBpm) }
    var resolution by remember { mutableStateOf(ExportResolution.R_1080P) }

    val scenes = remember { mutableStateListOf<VideoScene>() }

    var musicFile by remember { mutableStateOf<File?>(null) }
    var generatingAudio by remember { mutableStateOf(false) }

    var playing by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(false) }
    var playbackMs by remember { mutableLongStateOf(0L) }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    var exporting by remember { mutableStateOf(false) }
    var exportProgress by remember { mutableFloatStateOf(0f) }
    var exportMessage by remember { mutableStateOf<String?>(null) }
    var lastExport by remember { mutableStateOf<ExportResult?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val totalDurationMs = remember(scenes.toList()) {
        scenes.sumOf { it.durationMs.coerceIn(1000L, 15000L) }.coerceAtLeast(4000L)
    }

    val previewProject = remember(
        title, aspectRatio, resolution, colorGrade, transition, subtitleStyle, musicMood, musicBpm, totalDurationMs
    ) {
        VideoProject(
            id = "local_studio",
            title = title.ifBlank { "My 3D Reel" },
            aspectRatio = aspectRatio.wireValue,
            resolution = resolution.wireValue,
            colorGradePreset = colorGrade.name,
            colorContrast = colorGrade.defaultContrast,
            colorSaturation = colorGrade.defaultSaturation,
            colorWarmth = colorGrade.defaultWarmth,
            colorExposure = colorGrade.defaultExposure,
            transitionStyle = transition.name,
            subtitleStyle = subtitleStyle.name,
            musicMood = musicMood.name,
            musicBpm = musicBpm.toLong(),
            totalDurationSec = (totalDurationMs / 1000L).coerceAtLeast(4L),
            scenesCount = scenes.size.toLong(),
        )
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 12),
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val added = withContext(Dispatchers.IO) {
                uris.mapIndexedNotNull { idx, uri ->
                    val copied = MediaFileHelper.copyPickedUriToInternal(context, uri, destPrefix = "local")
                        ?: return@mapIndexedNotNull null
                    val order = scenes.size + idx
                    VideoScene(
                        id = "local_${System.currentTimeMillis()}_$order",
                        orderIndex = order.toLong(),
                        title = "Shot ${order + 1}",
                        subtitleText = "",
                        cameraMotion = CameraMotion.entries[order % CameraMotion.entries.size].name,
                        transitionOut = transition.name,
                        durationMs = 4000L,
                        localImageUri = copied,
                    )
                }
            }
            scenes.addAll(added)
            if (added.isNotEmpty()) {
                statusMessage = "Added ${added.size} photo(s) to timeline."
            }
        }
    }

    // Stop playback cleanly on exit
    DisposableEffect(Unit) {
        onDispose {
            try {
                mediaPlayer?.stop()
                mediaPlayer?.release()
            } catch (_: Exception) {}
            mediaPlayer = null
        }
    }

    // Drive preview clock & audio sync
    LaunchedEffect(playing, muted, totalDurationMs, musicFile) {
        if (!playing) {
            try {
                mediaPlayer?.pause()
            } catch (_: Exception) {}
            return@LaunchedEffect
        }
        val audio = musicFile
        if (audio != null && audio.exists() && !muted) {
            try {
                if (mediaPlayer == null) {
                    mediaPlayer = AudioSynthEngine.playWavFile(audio) {}
                } else {
                    mediaPlayer?.seekTo(playbackMs.toInt().coerceAtLeast(0))
                    mediaPlayer?.start()
                }
            } catch (_: Exception) {}
        }
        val tickMs = 50L
        while (playing) {
            delay(tickMs)
            playbackMs = (playbackMs + tickMs) % totalDurationMs
        }
    }

    Scaffold(
        containerColor = ObsidianVoid,
        contentWindowInsets = WindowInsets.statusBars,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .windowInsetsPadding(WindowInsets.navigationBars),
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp)
                    .align(Alignment.TopCenter),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("local_studio_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back),
                                tint = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.local_studio_title),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = stringResource(R.string.local_studio_subtitle),
                                style = MaterialTheme.typography.labelSmall,
                                color = CyanPrism,
                            )
                        }
                    }
                }

                item {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it.take(60) },
                        label = { Text("Project title") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("local_project_title_input"),
                    )
                }

                item {
                    CinemaPreviewPlayer(
                        project = previewProject,
                        scenes = scenes.toList(),
                        playbackMs = playbackMs,
                        totalDurationMs = totalDurationMs,
                        playing = playing,
                        muted = muted,
                        onTogglePlay = { playing = !playing },
                        onToggleMute = {
                            muted = !muted
                            if (muted) {
                                try { mediaPlayer?.pause() } catch (_: Exception) {}
                            }
                        },
                        onSeek = { target ->
                            playbackMs = target
                            try { mediaPlayer?.seekTo(target.toInt()) } catch (_: Exception) {}
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyanPrism,
                                contentColor = ObsidianVoid,
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 50.dp)
                                .testTag("local_add_photos_button"),
                        ) {
                            Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Add Photos", fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = {
                                if (generatingAudio) return@OutlinedButton
                                playing = false
                                generatingAudio = true
                                scope.launch {
                                    try {
                                        val wav = AudioSynthEngine.generateBeatSyncedMusicWav(
                                            context = context,
                                            projectId = "local_studio",
                                            mood = musicMood,
                                            bpm = musicBpm,
                                            durationSec = (totalDurationMs / 1000L).toInt().coerceIn(4, 90),
                                        )
                                        try { mediaPlayer?.release() } catch (_: Exception) {}
                                        mediaPlayer = null
                                        playbackMs = 0L
                                        musicFile = wav
                                        statusMessage = "Beat-synced ${musicMood.label} track ready (${musicBpm} BPM)."
                                    } catch (e: Exception) {
                                        statusMessage = e.localizedMessage ?: "Audio generation failed."
                                    } finally {
                                        generatingAudio = false
                                    }
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 50.dp)
                                .testTag("local_generate_beat_button"),
                        ) {
                            if (generatingAudio) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = CyanPrism)
                            } else {
                                Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp), tint = CyanPrism)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (musicFile != null) "Regen Beat" else "Build Beat")
                            }
                        }
                    }
                }

                if (statusMessage != null) {
                    item {
                        Surface(
                            color = CyanPrismContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = statusMessage.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = CyanPrism,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }
                }

                // Visual style controls
                item {
                    ControlSectionCard(title = "Aspect Ratio & Resolution") {
                        ScrollChipRow(
                            items = AspectRatioPreset.entries,
                            selected = aspectRatio,
                            label = { it.label },
                            onSelect = { aspectRatio = it },
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        ScrollChipRow(
                            items = ExportResolution.entries,
                            selected = resolution,
                            label = { "${it.label} (${it.badge})" },
                            onSelect = { resolution = it },
                        )
                    }
                }

                item {
                    ControlSectionCard(title = "Color Grade LUT") {
                        ScrollChipRow(
                            items = ColorGradePreset.entries,
                            selected = colorGrade,
                            label = { it.label },
                            onSelect = { colorGrade = it },
                        )
                    }
                }

                item {
                    ControlSectionCard(title = "Transitions & Subtitles") {
                        ScrollChipRow(
                            items = TransitionStyle.entries,
                            selected = transition,
                            label = { it.label },
                            onSelect = { transition = it },
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        ScrollChipRow(
                            items = SubtitleStyle.entries,
                            selected = subtitleStyle,
                            label = { it.label },
                            onSelect = { subtitleStyle = it },
                        )
                    }
                }

                item {
                    ControlSectionCard(title = "Beat-Synced Music ($musicBpm BPM)") {
                        ScrollChipRow(
                            items = MusicMood.entries,
                            selected = musicMood,
                            label = { it.label },
                            onSelect = {
                                musicMood = it
                                musicBpm = it.defaultBpm
                            },
                        )
                        Slider(
                            value = musicBpm.toFloat(),
                            onValueChange = { musicBpm = it.toInt() },
                            valueRange = 60f..180f,
                            colors = SliderDefaults.colors(thumbColor = CyanPrism, activeTrackColor = CyanPrism),
                        )
                    }
                }

                if (scenes.isEmpty()) {
                    item {
                        Surface(
                            color = StudioSurface,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(16.dp)),
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "Tap Add Photos above to start",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "Your photos stay on your phone. Add custom subtitles, 3D camera motion, beat-synced audio, and export real MP4 video up to 4K.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = InkSecondary,
                                )
                            }
                        }
                    }
                } else {
                    itemsIndexed(scenes, key = { _, s -> s.id }) { idx, scene ->
                        Surface(
                            color = StudioSurface,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(16.dp)),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    AsyncImage(
                                        model = scene.localImageUri,
                                        contentDescription = scene.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(RoundedCornerShape(10.dp)),
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Shot ${idx + 1}",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = "${scene.cameraMotionEnum.label} · ${scene.durationMs / 1000}s",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = CyanPrism,
                                        )
                                    }
                                    IconButton(
                                        onClick = { scenes.removeAt(idx) },
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Remove shot",
                                            tint = InkSecondary,
                                        )
                                    }
                                }

                                OutlinedTextField(
                                    value = scene.subtitleText,
                                    onValueChange = { text ->
                                        scenes[idx] = scene.copy(subtitleText = text.take(160))
                                    },
                                    label = { Text("Subtitle text") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                )

                                ScrollChipRow(
                                    items = CameraMotion.entries,
                                    selected = scene.cameraMotionEnum,
                                    label = { it.label },
                                    onSelect = { motion ->
                                        scenes[idx] = scene.copy(cameraMotion = motion.name)
                                    },
                                )
                            }
                        }
                    }
                }

                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = {
                                if (exporting || scenes.isEmpty()) return@Button
                                playing = false
                                exporting = true
                                exportProgress = 0f
                                exportMessage = "Starting hardware MP4 encoder..."
                                scope.launch {
                                    val audioToMux = musicFile ?: try {
                                        AudioSynthEngine.generateBeatSyncedMusicWav(
                                            context = context,
                                            projectId = "local_studio",
                                            mood = musicMood,
                                            bpm = musicBpm,
                                            durationSec = (totalDurationMs / 1000L).toInt().coerceIn(4, 90),
                                        ).also { musicFile = it }
                                    } catch (_: Exception) {
                                        null
                                    }
                                    val res = VideoExportEngine.exportProjectMp4(
                                        context = context,
                                        project = previewProject,
                                        scenes = scenes.toList(),
                                        mixedAudioWav = audioToMux,
                                        requestedResolution = resolution,
                                        onProgress = { p, msg ->
                                            exportProgress = p
                                            exportMessage = msg
                                        },
                                    )
                                    exporting = false
                                    res.onSuccess { exported ->
                                        lastExport = exported
                                        exportMessage = "Saved ${exported.width}×${exported.height} MP4 to Movies/CineForge!"
                                    }.onFailure { err ->
                                        exportMessage = err.localizedMessage ?: "Export failed."
                                    }
                                }
                            },
                            enabled = !exporting && scenes.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyanPrism,
                                contentColor = ObsidianVoid,
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("local_export_mp4_button"),
                        ) {
                            Icon(Icons.Rounded.HighQuality, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (exporting) "Exporting ${(exportProgress * 100).toInt()}%..."
                                else "Export ${resolution.label} MP4",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            )
                        }

                        if (exporting) {
                            LinearProgressIndicator(
                                progress = { exportProgress.coerceIn(0f, 1f) },
                                color = CyanPrism,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        if (exportMessage != null) {
                            Text(
                                text = exportMessage.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = CyanPrism,
                            )
                        }

                        val exported = lastExport
                        if (exported != null && !exporting) {
                            OutlinedButton(
                                onClick = {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "video/mp4"
                                        putExtra(Intent.EXTRA_STREAM, Uri.parse(exported.outputUri))
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share exported video"))
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp)
                                    .testTag("local_share_export_button"),
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = stringResource(R.string.cd_share_video), tint = CyanPrism)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Share Exported MP4", color = CyanPrism)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ControlSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Surface(
        color = StudioSurface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(16.dp)),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            content()
        }
    }
}

@Composable
private fun <T> ScrollChipRow(
    items: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEach { item ->
            val isSelected = item == selected
            FilterChip(
                selected = isSelected,
                onClick = { onSelect(item) },
                label = { Text(label(item)) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = CyanPrismContainer,
                    selectedLabelColor = CyanPrism,
                ),
            )
        }
    }
}
