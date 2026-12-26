package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.AgentPipelineStep
import com.example.model.AgentStageStatus
import com.example.model.AspectRatioPreset
import com.example.model.ColorGradePreset
import com.example.model.ExportResolution
import com.example.model.MusicMood
import com.example.model.VoiceStyle
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.CyanPrism
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.MintReady
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PulseCoral

private val PROMPT_STARTERS = listOf(
    "Futuristic coastal highway at twilight with glowing amber lights",
    "Deep-space explorer discovering a crystalline bioluminescent planet",
    "Luxury mechanical watch commercial with macro 3D gold gears",
    "Cyberpunk Tokyo alley in neon rain synced to synthwave beats",
)

@Composable
fun StudioComposerScreen(
    userEmail: String?,
    pickedImageUris: List<String>,
    pipelineSteps: List<AgentPipelineStep>,
    pipelineRunning: Boolean,
    pipelineError: String?,
    onAddImages: (List<Uri>) -> Unit,
    onRemoveImage: (String) -> Unit,
    onLaunchPipeline: (
        prompt: String,
        aspectRatio: AspectRatioPreset,
        resolution: ExportResolution,
        grade: ColorGradePreset,
        mood: MusicMood,
        voice: VoiceStyle,
        genFrames: Boolean,
        genVoice: Boolean,
    ) -> Unit,
    onDismissError: () -> Unit,
    onSignOut: () -> Unit,
) {
    var prompt by remember { mutableStateOf("") }
    var aspectRatio by remember { mutableStateOf(AspectRatioPreset.WIDE_16_9) }
    var resolution by remember { mutableStateOf(ExportResolution.R_4K) }
    var selectedGrade by remember { mutableStateOf(ColorGradePreset.CINEMA_TEAL_AMBER) }
    var selectedMood by remember { mutableStateOf(MusicMood.CINEMATIC_PULSE) }
    var selectedVoice by remember { mutableStateOf(VoiceStyle.TRAILER_DRAMATIC) }
    var generateAiFrames by remember { mutableStateOf(true) }
    var generateAiVoice by remember { mutableStateOf(true) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(6)
    ) { uris ->
        onAddImages(uris)
    }

    val logoPreview = if (LocalInspectionMode.current) painterResource(R.drawable.ic_cineforge_mark) else null

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // Top Studio Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AsyncImage(
                            model = R.drawable.ic_cineforge_mark,
                            contentDescription = stringResource(R.string.cd_app_logo),
                            placeholder = logoPreview,
                            error = logoPreview,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp)),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "CineForge AI",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = userEmail?.substringBefore('@')?.uppercase()?.let { "DIRECTOR · $it" }
                                    ?: "AUTONOMOUS DIRECTOR",
                                style = MaterialTheme.typography.labelSmall,
                                color = CyanPrism,
                            )
                        }
                    }
                    IconButton(
                        onClick = onSignOut,
                        modifier = Modifier.testTag("sign_out_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = stringResource(R.string.cd_sign_out),
                            tint = InkSecondary,
                        )
                    }
                }
            }

            // Hero Editorial Prompt Banner
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    Color(0xFF0E2A36),
                                    CardSurface,
                                    Color(0xFF2B200B),
                                )
                            )
                        )
                        .border(1.dp, CyanPrism.copy(alpha = 0.25f), RoundedCornerShape(22.dp))
                        .padding(18.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "AUTONOMOUS PRODUCTION",
                            style = MaterialTheme.typography.labelSmall,
                            color = CinemaAmber,
                        )
                        Text(
                            text = "Upload images & direct your 3D film",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = "AI plans shots, animates 3D motion, grades color, syncs beats, records voiceover, burns dynamic subtitles, and exports up to 4K.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkSecondary,
                        )
                    }
                }
            }

            // Reference Images Picker (Zero-Permission Photo Picker)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Source Images (${pickedImageUris.size}/6)",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Surface(
                            color = CyanPrism.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                                .testTag("pick_images_button"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AddPhotoAlternate,
                                    contentDescription = stringResource(R.string.cd_add_image),
                                    tint = CyanPrism,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Add Photos",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = CyanPrism,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (pickedImageUris.isEmpty()) {
                            Surface(
                                color = CardSurface,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .width(240.dp)
                                    .height(92.dp)
                                    .border(1.dp, HairlineBorder, RoundedCornerShape(14.dp))
                                    .clickable {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AddPhotoAlternate,
                                        contentDescription = null,
                                        tint = CyanPrism,
                                        modifier = Modifier.size(28.dp),
                                    )
                                    Column {
                                        Text(
                                            text = "Tap to attach images",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = "Optional — or let AI build scenes from prompt",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = InkMuted,
                                        )
                                    }
                                }
                            }
                        } else {
                            pickedImageUris.forEachIndexed { idx, uriStr ->
                                Box(
                                    modifier = Modifier
                                        .size(96.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .border(1.dp, CyanPrism.copy(alpha = 0.4f), RoundedCornerShape(14.dp)),
                                ) {
                                    AsyncImage(
                                        model = Uri.parse(uriStr),
                                        contentDescription = "Selected image ${idx + 1}",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    Surface(
                                        color = ObsidianVoid.copy(alpha = 0.78f),
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(6.dp),
                                    ) {
                                        Text(
                                            text = "#${idx + 1}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = CyanPrism,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .minimumInteractiveComponentSize()
                                            .size(26.dp)
                                            .padding(4.dp)
                                            .clip(CircleShape)
                                            .background(ObsidianVoid.copy(alpha = 0.85f))
                                            .clickable { onRemoveImage(uriStr) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Remove image",
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Story Prompt Input
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Director Prompt",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    OutlinedTextField(
                        value = prompt,
                        onValueChange = { prompt = it },
                        placeholder = {
                            Text(
                                "Describe your story, 3D camera mood, narration tone, and visual energy...",
                                color = InkMuted,
                            )
                        },
                        minLines = 3,
                        maxLines = 5,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CyanPrism,
                            unfocusedBorderColor = HairlineBorder,
                            focusedContainerColor = CardSurface,
                            unfocusedContainerColor = CardSurface,
                            cursorColor = CyanPrism,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("prompt_input"),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PROMPT_STARTERS.forEach { starter ->
                            Surface(
                                color = CardSurface,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .border(1.dp, HairlineBorder, RoundedCornerShape(10.dp))
                                    .clickable { prompt = starter },
                            ) {
                                Text(
                                    text = starter.take(28) + "…",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = InkSecondary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Format & Resolution
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Format & Export Target",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AspectRatioPreset.entries.forEach { ar ->
                            StudioChip(
                                label = ar.label,
                                selected = aspectRatio == ar,
                                onClick = { aspectRatio = ar },
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        ExportResolution.entries.forEach { res ->
                            StudioChip(
                                label = res.wireValue,
                                selected = resolution == res,
                                accent = CinemaAmber,
                                onClick = { resolution = res },
                            )
                        }
                    }
                }
            }

            // Color Grade LUT Mood
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Color Grade LUT",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ColorGradePreset.entries.forEach { preset ->
                            Surface(
                                color = if (selectedGrade == preset) preset.tintColor.copy(alpha = 0.18f) else CardSurface,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .border(
                                        1.dp,
                                        if (selectedGrade == preset) preset.tintColor else HairlineBorder,
                                        RoundedCornerShape(14.dp),
                                    )
                                    .clickable { selectedGrade = preset },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .background(
                                                Brush.linearGradient(listOf(preset.shadowColor, preset.tintColor))
                                            )
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = preset.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selectedGrade == preset) Color.White else InkSecondary,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Music Mood & Voice Persona
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Beat-Synced Score & Voice Persona",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MusicMood.entries.forEach { mood ->
                            StudioChip(
                                label = "${mood.label} · ${mood.defaultBpm}",
                                selected = selectedMood == mood,
                                accent = PulseCoral,
                                onClick = { selectedMood = mood },
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        VoiceStyle.entries.forEach { voice ->
                            StudioChip(
                                label = voice.label,
                                selected = selectedVoice == voice,
                                accent = CinemaAmber,
                                onClick = { selectedVoice = voice },
                            )
                        }
                    }
                }
            }

            // Autonomous Agent Switches
            item {
                Surface(
                    color = CardSurface,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, HairlineBorder, RoundedCornerShape(16.dp)),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        AgentToggleRow(
                            title = "Generate 3D AI Keyframes",
                            subtitle = "Transforms photos or creates new 3D scenes via Gemini Image",
                            checked = generateAiFrames,
                            onCheckedChange = { generateAiFrames = it },
                        )
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(HairlineBorder)
                        )
                        AgentToggleRow(
                            title = "Synthesize AI Story Voice",
                            subtitle = "Records real narration with Gemini TTS synced to video",
                            checked = generateAiVoice,
                            onCheckedChange = { generateAiVoice = it },
                        )
                    }
                }
            }

            // Error Notice
            item {
                AnimatedVisibility(visible = pipelineError != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = PulseCoral,
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = pipelineError.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = onDismissError) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Dismiss error",
                                    tint = PulseCoral,
                                )
                            }
                        }
                    }
                }
            }

            // Primary Autonomous Launch Button
            item {
                Button(
                    onClick = {
                        onLaunchPipeline(
                            prompt,
                            aspectRatio,
                            resolution,
                            selectedGrade,
                            selectedMood,
                            selectedVoice,
                            generateAiFrames,
                            generateAiVoice,
                        )
                    },
                    enabled = !pipelineRunning,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyanPrism,
                        contentColor = ObsidianVoid,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("launch_pipeline_button"),
                ) {
                    if (pipelineRunning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = ObsidianVoid,
                            strokeWidth = 2.5.dp,
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Agents Producing Video…",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Produce 3D Video",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        )
                    }
                }
            }

            // Live Autonomous Multi-Agent Pipeline Card
            item {
                AnimatedVisibility(visible = pipelineSteps.isNotEmpty()) {
                    Surface(
                        color = CardSurface,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, CyanPrism.copy(alpha = 0.28f), RoundedCornerShape(18.dp)),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.MovieCreation,
                                    contentDescription = null,
                                    tint = CyanPrism,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "AUTONOMOUS AGENT PIPELINE",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = CyanPrism,
                                )
                            }
                            pipelineSteps.forEach { step ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    when (step.status) {
                                        AgentStageStatus.ACTIVE -> CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            color = CyanPrism,
                                            strokeWidth = 2.dp,
                                        )
                                        AgentStageStatus.DONE -> Icon(
                                            Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = MintReady,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        AgentStageStatus.WARNING -> Icon(
                                            Icons.Rounded.WarningAmber,
                                            contentDescription = null,
                                            tint = CinemaAmber,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        AgentStageStatus.ERROR -> Icon(
                                            Icons.Rounded.ErrorOutline,
                                            contentDescription = null,
                                            tint = PulseCoral,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        AgentStageStatus.PENDING -> Box(
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clip(CircleShape)
                                                .border(1.5.dp, InkMuted, CircleShape)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = step.agentName,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = step.detail,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = InkSecondary,
                                        )
                                    }
                                }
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
private fun StudioChip(
    label: String,
    selected: Boolean,
    accent: Color = CyanPrism,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = accent.copy(alpha = 0.2f),
            selectedLabelColor = accent,
            containerColor = CardSurface,
            labelColor = InkSecondary,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = HairlineBorder,
            selectedBorderColor = accent,
        ),
    )
}

@Composable
private fun AgentToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = InkMuted)
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = ObsidianVoid,
                checkedTrackColor = CyanPrism,
            ),
        )
    }
}
