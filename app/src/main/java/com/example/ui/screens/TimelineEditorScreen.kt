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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults.SecondaryIndicator
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.media.AudioSynthEngine
import com.example.model.ColorGradePreset
import com.example.model.ExportResolution
import com.example.model.SubtitleStyle
import com.example.model.TransitionStyle
import com.example.model.VideoProject
import com.example.model.VideoScene
import com.example.ui.ExportUiProgress
import com.example.ui.components.CinemaPreviewPlayer
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.CyanPrism
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.MintReady
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PulseCoral
import kotlinx.coroutines.delay
import java.io.File

@Composable
fun TimelineEditorScreen(
    project: VideoProject,
    scenes: List<VideoScene>,
    busySceneId: String?,
    exportProgress: ExportUiProgress,
    onBack: () -> Unit,
    onSelectColorPreset: (ColorGradePreset) -> Unit,
    onUpdateSliders: (contrast: Double, saturation: Double, warmth: Double, exposure: Double) -> Unit,
    onUpdateTransitionSubtitle: (TransitionStyle, SubtitleStyle) -> Unit,
    onUpdateSubtitleText: (sceneId: String, text: String) -> Unit,
    onRegenerateScene: (VideoScene) -> Unit,
    onAttachScenePhoto: (sceneId: String, uri: Uri) -> Unit,
    onStartExport: (ExportResolution) -> Unit,
) {
    BackHandler { onBack() }
    val context = LocalContext.current

    var selectedTab by remember { mutableIntStateOf(0) }
    var playing by remember { mutableStateOf(true) }
    var muted by remember { mutableStateOf(false) }
    var playbackMs by remember { mutableLongStateOf(0L) }
    val totalDurationMs = remember(scenes, project.totalDurationSec) {
        if (scenes.isNotEmpty()) scenes.sumOf { it.durationMs.coerceIn(1000L, 15000L) }
        else (project.totalDurationSec * 1000L).coerceAtLeast(4000L)
    }

    var musicPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var voicePlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    fun stopPlayers() {
        musicPlayer?.run { runCatching { stop() }; release() }
        voicePlayer?.run { runCatching { stop() }; release() }
        musicPlayer = null
        voicePlayer = null
    }

    DisposableEffect(project.id) {
        onDispose { stopPlayers() }
    }

    // Playback loop with synchronized audio beds
    LaunchedEffect(playing, muted, project.musicAudioPath, project.voiceAudioPath, totalDurationMs) {
        stopPlayers()
        if (playing && !muted) {
            val musicFile = project.musicAudioPath?.let { File(it) }?.takeIf { it.exists() }
            val voiceFile = project.voiceAudioPath?.let { File(it) }?.takeIf { it.exists() }
            if (musicFile != null) {
                musicPlayer = AudioSynthEngine.playWavFile(musicFile) {}?.apply {
                    isLooping = true
                    setVolume(if (voiceFile != null) 0.35f else 0.75f, if (voiceFile != null) 0.35f else 0.75f)
                    runCatching { seekTo((playbackMs % duration.coerceAtLeast(1)).toInt()) }
                }
            }
            if (voiceFile != null && playbackMs < totalDurationMs) {
                voicePlayer = AudioSynthEngine.playWavFile(voiceFile) {}?.apply {
                    setVolume(1f, 1f)
                    if (playbackMs < duration) runCatching { seekTo(playbackMs.toInt()) }
                }
            }
        }
        if (playing) {
            while (true) {
                delay(33L)
                val next = playbackMs + 33L
                playbackMs = if (next >= totalDurationMs) 0L else next
            }
        }
    }

    var pendingPhotoSceneId by remember { mutableStateOf<String?>(null) }
    val shotPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val sid = pendingPhotoSceneId
        if (uri != null && sid != null) {
            onAttachScenePhoto(sid, uri)
        }
        pendingPhotoSceneId = null
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Top App Bar
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("editor_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = project.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                        )
                        Text(
                            text = "${project.colorGradeEnum.label} · ${project.transitionEnum.label} · ${project.musicBpm} BPM",
                            style = MaterialTheme.typography.labelSmall,
                            color = CyanPrism,
                        )
                    }
                    Surface(
                        color = CinemaAmber.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.clickable { selectedTab = 3 },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.HighQuality,
                                contentDescription = stringResource(R.string.cd_export_4k),
                                tint = CinemaAmber,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = project.resolutionEnum.wireValue,
                                style = MaterialTheme.typography.labelSmall,
                                color = CinemaAmber,
                            )
                        }
                    }
                }
            }

            // Live 3D Cinema Preview
            item {
                CinemaPreviewPlayer(
                    project = project,
                    scenes = scenes,
                    playbackMs = playbackMs,
                    totalDurationMs = totalDurationMs,
                    playing = playing,
                    muted = muted,
                    onTogglePlay = { playing = !playing },
                    onToggleMute = { muted = !muted },
                    onSeek = { target ->
                        playbackMs = target
                        musicPlayer?.let { mp -> runCatching { mp.seekTo((target % mp.duration.coerceAtLeast(1)).toInt()) } }
                        voicePlayer?.let { vp -> if (target < vp.duration) runCatching { vp.seekTo(target.toInt()) } }
                    },
                )
            }

            // Multi-track Timeline Beat Strip
            item {
                if (scenes.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        scenes.forEachIndexed { idx, scene ->
                            Surface(
                                color = CardSurface,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .border(1.dp, CyanPrism.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                                    .clickable {
                                        var target = 0L
                                        for (i in 0 until idx) target += scenes[i].durationMs
                                        playbackMs = target
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "S${idx + 1}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CyanPrism,
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "${scene.durationMs / 1000f}s",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = InkSecondary,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Inspector Tabs
            item {
                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = CardSurface,
                    contentColor = CyanPrism,
                    indicator = { positions ->
                        SecondaryIndicator(
                            modifier = Modifier.tabIndicatorOffset(positions[selectedTab]),
                            color = CyanPrism,
                        )
                    },
                    modifier = Modifier.clip(RoundedCornerShape(14.dp)),
                ) {
                    val tabs = listOf(
                        "Shots" to Icons.Rounded.Layers,
                        "Color" to Icons.Rounded.ColorLens,
                        "FX & Subs" to Icons.Rounded.Subtitles,
                        "Export" to Icons.Rounded.HighQuality,
                    )
                    tabs.forEachIndexed { idx, (label, icon) ->
                        Tab(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            text = { Text(label, style = MaterialTheme.typography.labelLarge) },
                            icon = { Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            selectedContentColor = CyanPrism,
                            unselectedContentColor = InkSecondary,
                        )
                    }
                }
            }

            // Tab Content
            when (selectedTab) {
                0 -> {
                    // Shots Inspector
                    scenes.forEachIndexed { idx, scene ->
                        item(key = scene.id.ifBlank { "sc_$idx" }) {
                            SceneEditorCard(
                                index = idx,
                                scene = scene,
                                isBusy = busySceneId == scene.id,
                                onRegenerate = { onRegenerateScene(scene) },
                                onReplacePhoto = {
                                    pendingPhotoSceneId = scene.id
                                    shotPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                onSaveSubtitle = { newText -> onUpdateSubtitleText(scene.id, newText) },
                            )
                        }
                    }
                }
                1 -> {
                    // Automatic Color Grading Studio
                    item {
                        ColorGradingPanel(
                            project = project,
                            onSelectPreset = onSelectColorPreset,
                            onUpdateSliders = onUpdateSliders,
                        )
                    }
                }
                2 -> {
                    // Transitions & Dynamic Subtitles
                    item {
                        TransitionsAndSubtitlesPanel(
                            project = project,
                            onUpdate = onUpdateTransitionSubtitle,
                        )
                    }
                }
                3 -> {
                    // 4K Hardware MP4 Export Engine
                    item {
                        ExportPanel(
                            project = project,
                            progress = exportProgress,
                            onStartExport = onStartExport,
                            onShareUri = { uriStr ->
                                runCatching {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "video/mp4"
                                        putExtra(Intent.EXTRA_STREAM, Uri.parse(uriStr))
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share CineForge Video"))
                                }
                            },
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun SceneEditorCard(
    index: Int,
    scene: VideoScene,
    isBusy: Boolean,
    onRegenerate: () -> Unit,
    onReplacePhoto: () -> Unit,
    onSaveSubtitle: (String) -> Unit,
) {
    var subtitleDraft by remember(scene.id, scene.subtitleText) { mutableStateOf(scene.subtitleText) }

    Surface(
        color = CardSurface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, HairlineBorder, RoundedCornerShape(16.dp)),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AsyncImage(
                    model = scene.localImageUri?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
                        ?: R.drawable.img_sample_cinema,
                    contentDescription = "Shot ${index + 1} preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(12.dp)),
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "SHOT ${index + 1} · ${scene.cameraMotionEnum.label.uppercase()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = CyanPrism,
                    )
                    Text(
                        text = scene.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = scene.visualPrompt,
                        style = MaterialTheme.typography.bodyMedium,
                        color = InkMuted,
                        maxLines = 2,
                    )
                }
            }

            OutlinedTextField(
                value = subtitleDraft,
                onValueChange = {
                    subtitleDraft = it
                    onSaveSubtitle(it)
                },
                label = { Text("Dynamic Subtitle") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CyanPrism,
                    unfocusedBorderColor = HairlineBorder,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onReplacePhoto,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Swap Photo")
                }
                Button(
                    onClick = onRegenerate,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyanPrism,
                        contentColor = ObsidianVoid,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("regenerate_scene_${index}"),
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(Modifier.size(16.dp), ObsidianVoid, strokeWidth = 2.dp)
                    } else {
                        Icon(
                            Icons.Rounded.AutoAwesome,
                            contentDescription = stringResource(R.string.cd_regenerate_scene),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isBusy) "Rendering…" else "AI 3D Frame")
                }
            }
        }
    }
}

@Composable
private fun ColorGradingPanel(
    project: VideoProject,
    onSelectPreset: (ColorGradePreset) -> Unit,
    onUpdateSliders: (contrast: Double, saturation: Double, warmth: Double, exposure: Double) -> Unit,
) {
    var contrast by remember(project.id, project.colorContrast) { mutableStateOf(project.colorContrast.toFloat()) }
    var saturation by remember(project.id, project.colorSaturation) { mutableStateOf(project.colorSaturation.toFloat()) }
    var warmth by remember(project.id, project.colorWarmth) { mutableStateOf(project.colorWarmth.toFloat()) }
    var exposure by remember(project.id, project.colorExposure) { mutableStateOf(project.colorExposure.toFloat()) }

    Surface(
        color = CardSurface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, HairlineBorder, RoundedCornerShape(18.dp)),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("LUT Presets", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ColorGradePreset.entries.forEach { preset ->
                    val active = project.colorGradeEnum == preset
                    Surface(
                        color = if (active) preset.tintColor.copy(alpha = 0.2f) else ObsidianVoid,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .border(
                                if (active) 2.dp else 1.dp,
                                if (active) preset.tintColor else HairlineBorder,
                                RoundedCornerShape(14.dp),
                            )
                            .clickable { onSelectPreset(preset) },
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(preset.shadowColor, preset.tintColor)))
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(preset.label, style = MaterialTheme.typography.labelSmall, color = Color.White)
                        }
                    }
                }
            }

            GradeSlider("Contrast", contrast, 0.7f..1.6f) {
                contrast = it
                onUpdateSliders(contrast.toDouble(), saturation.toDouble(), warmth.toDouble(), exposure.toDouble())
            }
            GradeSlider("Saturation", saturation, 0f..1.8f) {
                saturation = it
                onUpdateSliders(contrast.toDouble(), saturation.toDouble(), warmth.toDouble(), exposure.toDouble())
            }
            GradeSlider("Warmth", warmth, -0.6f..0.6f) {
                warmth = it
                onUpdateSliders(contrast.toDouble(), saturation.toDouble(), warmth.toDouble(), exposure.toDouble())
            }
            GradeSlider("Exposure", exposure, -0.4f..0.4f) {
                exposure = it
                onUpdateSliders(contrast.toDouble(), saturation.toDouble(), warmth.toDouble(), exposure.toDouble())
            }
        }
    }
}

@Composable
private fun GradeSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
            Text("%.2f".format(value), style = MaterialTheme.typography.labelSmall, color = CyanPrism)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = CinemaAmber,
                activeTrackColor = CinemaAmber,
                inactiveTrackColor = HairlineBorder,
            ),
        )
    }
}

@Composable
private fun TransitionsAndSubtitlesPanel(
    project: VideoProject,
    onUpdate: (TransitionStyle, SubtitleStyle) -> Unit,
) {
    Surface(
        color = CardSurface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, HairlineBorder, RoundedCornerShape(18.dp)),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Custom Transitions", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TransitionStyle.entries.forEach { tr ->
                    val selected = project.transitionEnum == tr
                    Surface(
                        color = if (selected) CyanPrism.copy(alpha = 0.14f) else ObsidianVoid,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, if (selected) CyanPrism else HairlineBorder, RoundedCornerShape(12.dp))
                            .clickable { onUpdate(tr, project.subtitleEnum) },
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tr.label, style = MaterialTheme.typography.labelLarge, color = Color.White)
                                Text(tr.tagline, style = MaterialTheme.typography.bodyMedium, color = InkMuted)
                            }
                            if (selected) Icon(Icons.Rounded.CheckCircle, null, tint = CyanPrism, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            Text("Dynamic Subtitles", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SubtitleStyle.entries.forEach { sub ->
                    val selected = project.subtitleEnum == sub
                    Surface(
                        color = if (selected) CinemaAmber.copy(alpha = 0.18f) else ObsidianVoid,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .border(1.dp, if (selected) CinemaAmber else HairlineBorder, RoundedCornerShape(12.dp))
                            .clickable { onUpdate(project.transitionEnum, sub) },
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Text(sub.label, style = MaterialTheme.typography.labelLarge, color = if (selected) CinemaAmber else Color.White)
                            Text(sub.tagline, style = MaterialTheme.typography.labelSmall, color = InkMuted)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExportPanel(
    project: VideoProject,
    progress: ExportUiProgress,
    onStartExport: (ExportResolution) -> Unit,
    onShareUri: (String) -> Unit,
) {
    var chosenRes by remember(project.resolution) { mutableStateOf(project.resolutionEnum) }

    Surface(
        color = CardSurface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, CinemaAmber.copy(alpha = 0.35f), RoundedCornerShape(18.dp)),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Render Master MP4", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(
                "Hardware-encodes H.264 video with 3D camera motion, color grade LUT, dynamic subtitles, transitions, voiceover, and beat-synced music directly to Movies/CineForgeAI.",
                style = MaterialTheme.typography.bodyMedium,
                color = InkSecondary,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ExportResolution.entries.forEach { res ->
                    val active = chosenRes == res
                    Surface(
                        color = if (active) CinemaAmber.copy(alpha = 0.2f) else ObsidianVoid,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .border(1.dp, if (active) CinemaAmber else HairlineBorder, RoundedCornerShape(12.dp))
                            .clickable { chosenRes = res },
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(res.wireValue, style = MaterialTheme.typography.titleMedium, color = if (active) CinemaAmber else Color.White)
                            Text(res.badge, style = MaterialTheme.typography.labelSmall, color = InkMuted)
                        }
                    }
                }
            }

            if (progress.running) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LinearProgressIndicator(
                        progress = { progress.progress.coerceIn(0f, 1f) },
                        color = CinemaAmber,
                        trackColor = HairlineBorder,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(CircleShape),
                    )
                    Text(progress.stageLabel, style = MaterialTheme.typography.labelSmall, color = CinemaAmber)
                }
            }

            if (progress.error != null) {
                Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(12.dp)) {
                    Text(
                        text = progress.error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = PulseCoral,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            Button(
                onClick = { onStartExport(chosenRes) },
                enabled = !progress.running,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = CinemaAmber,
                    contentColor = ObsidianVoid,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("export_mp4_button"),
            ) {
                if (progress.running) {
                    CircularProgressIndicator(Modifier.size(20.dp), ObsidianVoid, strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.HighQuality, contentDescription = null)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (progress.running) "Encoding ${chosenRes.wireValue}…" else "Export ${chosenRes.label} MP4",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                )
            }

            progress.lastCompletedUri?.let { uriStr ->
                OutlinedButton(
                    onClick = { onShareUri(uriStr) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.CheckCircle, null, tint = MintReady, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Saved! Share Exported Video", color = MintReady)
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(Icons.Rounded.Share, stringResource(R.string.cd_share_video), tint = MintReady, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}
