package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class VideoProject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val prompt: String = "",
    val status: String = ProjectStatus.DRAFT.name,
    val aspectRatio: String = AspectRatioPreset.WIDE_16_9.wireValue,
    val resolution: String = ExportResolution.R_4K.wireValue,
    val colorGradePreset: String = ColorGradePreset.CINEMA_TEAL_AMBER.name,
    val colorContrast: Double = 1.18,
    val colorSaturation: Double = 1.15,
    val colorWarmth: Double = 0.14,
    val colorExposure: Double = 0.04,
    val transitionStyle: String = TransitionStyle.ZOOM_WARP.name,
    val subtitleStyle: String = SubtitleStyle.KINETIC_POP.name,
    val musicMood: String = MusicMood.CINEMATIC_PULSE.name,
    val musicBpm: Long = 118L,
    val voiceStyle: String = VoiceStyle.NARRATOR_DEEP.name,
    val narrationScript: String = "",
    val directorNotes: String = "",
    val totalDurationSec: Long = 18L,
    val scenesCount: Long = 0L,
    val thumbnailUri: String? = null,
    val lastExportUri: String? = null,
    val voiceAudioPath: String? = null,
    val musicAudioPath: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val statusEnum: ProjectStatus get() = ProjectStatus.from(status)
    val aspectRatioEnum: AspectRatioPreset get() = AspectRatioPreset.fromWire(aspectRatio)
    val resolutionEnum: ExportResolution get() = ExportResolution.fromWire(resolution)
    val colorGradeEnum: ColorGradePreset get() = ColorGradePreset.from(colorGradePreset)
    val transitionEnum: TransitionStyle get() = TransitionStyle.from(transitionStyle)
    val subtitleEnum: SubtitleStyle get() = SubtitleStyle.from(subtitleStyle)
    val musicMoodEnum: MusicMood get() = MusicMood.from(musicMood)
    val voiceStyleEnum: VoiceStyle get() = VoiceStyle.from(voiceStyle)
}

@Keep
@IgnoreExtraProperties
data class VideoScene(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val orderIndex: Long = 0L,
    val title: String = "",
    val visualPrompt: String = "",
    val narrationLine: String = "",
    val subtitleText: String = "",
    val cameraMotion: String = CameraMotion.DOLLY_IN.name,
    val transitionOut: String = TransitionStyle.ZOOM_WARP.name,
    val durationMs: Long = 4500L,
    val colorAccentHex: String = "#22D3EE",
    val beatSyncEmphasis: Double = 0.75,
    val localImageUri: String? = null,
    val aiEnhanced: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val cameraMotionEnum: CameraMotion get() = CameraMotion.from(cameraMotion)
    val transitionOutEnum: TransitionStyle get() = TransitionStyle.from(transitionOut)
}

@Keep
@IgnoreExtraProperties
data class ExportRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val projectTitle: String = "",
    val resolution: String = ExportResolution.R_4K.wireValue,
    val width: Long = 3840L,
    val height: Long = 2160L,
    val fps: Long = 30L,
    val durationSec: Long = 18L,
    val fileSizeBytes: Long = 0L,
    val outputUri: String = "",
    val codec: String = "video/avc",
    val hasNarration: Boolean = false,
    val hasBeatAudio: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

data class PlannedScene(
    val title: String,
    val visualPrompt: String,
    val narrationLine: String,
    val subtitleText: String,
    val cameraMotion: CameraMotion,
    val transitionOut: TransitionStyle,
    val durationMs: Long,
    val colorAccentHex: String,
    val beatSyncEmphasis: Double,
)

data class ProductionPlan(
    val title: String,
    val directorNotes: String,
    val narrationScript: String,
    val colorGradePreset: ColorGradePreset,
    val colorContrast: Double,
    val colorSaturation: Double,
    val colorWarmth: Double,
    val colorExposure: Double,
    val transitionStyle: TransitionStyle,
    val subtitleStyle: SubtitleStyle,
    val musicMood: MusicMood,
    val musicBpm: Int,
    val voiceStyle: VoiceStyle,
    val scenes: List<PlannedScene>,
)

enum class AgentStageStatus { PENDING, ACTIVE, DONE, WARNING, ERROR }

data class AgentPipelineStep(
    val id: String,
    val agentName: String,
    val detail: String,
    val status: AgentStageStatus = AgentStageStatus.PENDING,
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
