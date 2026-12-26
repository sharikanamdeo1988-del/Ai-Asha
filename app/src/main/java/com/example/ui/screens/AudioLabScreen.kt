package com.example.ui.screens

import android.media.MediaPlayer
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.media.AudioSynthEngine
import com.example.model.MusicMood
import com.example.model.UiState
import com.example.model.VideoProject
import com.example.model.VoiceStyle
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.CyanPrism
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PulseCoral
import java.io.File

@Composable
fun AudioLabScreen(
    projectsState: UiState<List<VideoProject>>,
    selectedProject: VideoProject?,
    musicWaveform: List<Float>,
    voiceWaveform: List<Float>,
    busyAudio: Boolean,
    onSelectProject: (VideoProject) -> Unit,
    onRewriteScript: (VideoProject, VoiceStyle, (String) -> Unit) -> Unit,
    onSynthesizeVoice: (VideoProject, String, VoiceStyle) -> Unit,
    onGenerateMusic: (VideoProject, MusicMood, Int) -> Unit,
    onGoToStudio: () -> Unit,
) {
    var activePlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var playingTag by remember { mutableStateOf<String?>(null) }

    fun stopAudio() {
        activePlayer?.run { runCatching { stop() }; release() }
        activePlayer = null
        playingTag = null
    }

    DisposableEffect(Unit) {
        onDispose { stopAudio() }
    }

    fun togglePlay(path: String?, tag: String) {
        if (playingTag == tag) {
            stopAudio()
            return
        }
        stopAudio()
        val f = path?.let { File(it) }?.takeIf { it.exists() } ?: return
        playingTag = tag
        activePlayer = AudioSynthEngine.playWavFile(f) {
            playingTag = null
            activePlayer = null
        }
    }

    val projects = (projectsState as? UiState.Success)?.data.orEmpty()
    val project = selectedProject ?: projects.firstOrNull()

    LaunchedEffect(project?.id) {
        if (project != null && selectedProject == null) {
            onSelectProject(project)
        }
    }

    var scriptDraft by remember(project?.id) { mutableStateOf(project?.narrationScript.orEmpty()) }
    var voiceStyle by remember(project?.id) { mutableStateOf(project?.voiceStyleEnum ?: VoiceStyle.NARRATOR_DEEP) }
    var musicMood by remember(project?.id) { mutableStateOf(project?.musicMoodEnum ?: MusicMood.CINEMATIC_PULSE) }
    var bpm by remember(project?.id) { mutableFloatStateOf((project?.musicBpm ?: 118L).toFloat()) }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Column {
                    Text(
                        text = "Audio Lab",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "AI story voiceover & beat-synced music generator",
                        style = MaterialTheme.typography.bodyMedium,
                        color = InkSecondary,
                    )
                }
            }

            if (project == null) {
                item {
                    Surface(
                        color = CardSurface,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, HairlineBorder, RoundedCornerShape(18.dp)),
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Rounded.GraphicEq, null, tint = CyanPrism, modifier = Modifier.size(36.dp))
                            Text("Create a project first", style = MaterialTheme.typography.titleMedium, color = Color.White)
                            Text(
                                "Produce a video in Studio and its voiceover script and beat-synced score will appear here.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = InkSecondary,
                            )
                            Button(
                                onClick = onGoToStudio,
                                colors = ButtonDefaults.buttonColors(containerColor = CyanPrism, contentColor = ObsidianVoid),
                            ) {
                                Text("Go to Studio", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            } else {
                // Project Selector Strip
                item {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        projects.forEach { p ->
                            val active = p.id == project.id
                            Surface(
                                color = if (active) CyanPrism.copy(alpha = 0.18f) else CardSurface,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .border(1.dp, if (active) CyanPrism else HairlineBorder, RoundedCornerShape(12.dp))
                                    .clickable { onSelectProject(p) },
                            ) {
                                Text(
                                    text = p.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (active) CyanPrism else InkSecondary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                )
                            }
                        }
                    }
                }

                // AI Story Voice Studio (Gemini TTS)
                item {
                    Surface(
                        color = CardSurface,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, CinemaAmber.copy(alpha = 0.35f), RoundedCornerShape(20.dp)),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.RecordVoiceOver, null, tint = CinemaAmber, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("AI Story Voiceover (Gemini TTS)", style = MaterialTheme.typography.titleMedium, color = Color.White)
                            }

                            OutlinedTextField(
                                value = scriptDraft,
                                onValueChange = { scriptDraft = it },
                                label = { Text("Narration Script") },
                                minLines = 3,
                                maxLines = 6,
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = CinemaAmber,
                                    unfocusedBorderColor = HairlineBorder,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            )

                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                VoiceStyle.entries.forEach { vs ->
                                    val active = voiceStyle == vs
                                    Surface(
                                        color = if (active) CinemaAmber.copy(alpha = 0.2f) else ObsidianVoid,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .border(1.dp, if (active) CinemaAmber else HairlineBorder, RoundedCornerShape(10.dp))
                                            .clickable { voiceStyle = vs },
                                    ) {
                                        Text(
                                            text = vs.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (active) CinemaAmber else InkSecondary,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        )
                                    }
                                }
                            }

                            // Voice Waveform & Audition
                            WaveformBarRow(
                                bars = voiceWaveform,
                                accent = CinemaAmber,
                                hasFile = !project.voiceAudioPath.isNullOrBlank() && File(project.voiceAudioPath).exists(),
                                isPlaying = playingTag == "voice",
                                emptyHint = "No voiceover synthesized yet",
                                onTogglePlay = { togglePlay(project.voiceAudioPath, "voice") },
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        onRewriteScript(project, voiceStyle) { scriptDraft = it }
                                    },
                                    enabled = !busyAudio,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Rewrite Script")
                                }
                                Button(
                                    onClick = { onSynthesizeVoice(project, scriptDraft, voiceStyle) },
                                    enabled = !busyAudio,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CinemaAmber,
                                        contentColor = ObsidianVoid,
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("synthesize_voice_button"),
                                ) {
                                    if (busyAudio) {
                                        CircularProgressIndicator(Modifier.size(16.dp), ObsidianVoid, strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Rounded.RecordVoiceOver, null, modifier = Modifier.size(16.dp))
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Generate Voice", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                // Beat-Synced Music Generator
                item {
                    Surface(
                        color = CardSurface,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, PulseCoral.copy(alpha = 0.35f), RoundedCornerShape(20.dp)),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.MusicNote, null, tint = PulseCoral, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Beat-Synced Music Generator", style = MaterialTheme.typography.titleMedium, color = Color.White)
                            }

                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                MusicMood.entries.forEach { mood ->
                                    val active = musicMood == mood
                                    Surface(
                                        color = if (active) PulseCoral.copy(alpha = 0.2f) else ObsidianVoid,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .border(1.dp, if (active) PulseCoral else HairlineBorder, RoundedCornerShape(10.dp))
                                            .clickable {
                                                musicMood = mood
                                                bpm = mood.defaultBpm.toFloat()
                                            },
                                    ) {
                                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                            Text(mood.label, style = MaterialTheme.typography.labelLarge, color = if (active) PulseCoral else Color.White)
                                            Text(mood.tagline, style = MaterialTheme.typography.labelSmall, color = InkMuted)
                                        }
                                    }
                                }
                            }

                            Column {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Beat Grid Tempo", style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
                                    Text("${bpm.toInt()} BPM", style = MaterialTheme.typography.labelMedium, color = PulseCoral)
                                }
                                Slider(
                                    value = bpm,
                                    onValueChange = { bpm = it },
                                    valueRange = 64f..170f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = PulseCoral,
                                        activeTrackColor = PulseCoral,
                                        inactiveTrackColor = HairlineBorder,
                                    ),
                                )
                            }

                            WaveformBarRow(
                                bars = musicWaveform,
                                accent = PulseCoral,
                                hasFile = !project.musicAudioPath.isNullOrBlank() && File(project.musicAudioPath).exists(),
                                isPlaying = playingTag == "music",
                                emptyHint = "Tap below to synthesize beat-synced soundtrack",
                                onTogglePlay = { togglePlay(project.musicAudioPath, "music") },
                            )

                            Button(
                                onClick = { onGenerateMusic(project, musicMood, bpm.toInt()) },
                                enabled = !busyAudio,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PulseCoral,
                                    contentColor = ObsidianVoid,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("generate_music_button"),
                            ) {
                                Icon(Icons.Rounded.GraphicEq, null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Generate Beat-Synced Soundtrack", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun WaveformBarRow(
    bars: List<Float>,
    accent: Color,
    hasFile: Boolean,
    isPlaying: Boolean,
    emptyHint: String,
    onTogglePlay: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .background(ObsidianVoid, RoundedCornerShape(12.dp))
            .border(1.dp, HairlineBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onTogglePlay, enabled = hasFile) {
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                contentDescription = if (isPlaying) "Stop audio" else "Play audio",
                tint = if (hasFile) accent else InkMuted,
            )
        }
        if (bars.isEmpty()) {
            Text(
                text = emptyHint,
                style = MaterialTheme.typography.bodyMedium,
                color = InkMuted,
                modifier = Modifier.padding(start = 4.dp),
            )
        } else {
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .padding(end = 8.dp),
            ) {
                val count = bars.size
                val slotW = size.width / count.toFloat()
                val barW = (slotW * 0.56f).coerceAtLeast(2f)
                bars.forEachIndexed { idx, amp ->
                    val barH = (size.height * amp.coerceIn(0.1f, 1f))
                    val top = (size.height - barH) / 2f
                    drawRoundRect(
                        color = if (isPlaying) accent else accent.copy(alpha = 0.6f),
                        topLeft = Offset(idx * slotW + (slotW - barW) / 2f, top),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(4f, 4f),
                    )
                }
            }
        }
    }
}
