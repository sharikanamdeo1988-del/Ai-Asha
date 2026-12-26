package com.example.ui

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiProductionService
import com.example.data.StudioRepository
import com.example.media.AudioSynthEngine
import com.example.media.MediaFileHelper
import com.example.media.VideoExportEngine
import com.example.model.AgentPipelineStep
import com.example.model.AgentStageStatus
import com.example.model.AspectRatioPreset
import com.example.model.ColorGradePreset
import com.example.model.ExportRecord
import com.example.model.ExportResolution
import com.example.model.MusicMood
import com.example.model.ProjectStatus
import com.example.model.SubtitleStyle
import com.example.model.TransitionStyle
import com.example.model.UiState
import com.example.model.VideoProject
import com.example.model.VideoScene
import com.example.model.VoiceStyle
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val TAG = "StudioViewModel"
private const val STOP_TIMEOUT_MS = 5_000L

data class ExportUiProgress(
    val running: Boolean = false,
    val progress: Float = 0f,
    val stageLabel: String = "",
    val lastCompletedUri: String? = null,
    val error: String? = null,
)

class StudioViewModel(
    private val appContext: Application,
    private val repository: StudioRepository,
    private val aiService: AiProductionService,
    private val currentUserId: String,
) : ViewModel() {

    val projectsState: StateFlow<UiState<List<VideoProject>>> =
        repository.observeProjects(currentUserId)
            .map<List<VideoProject>, UiState<List<VideoProject>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing projects", root)
                emit(UiState.Error(root.message ?: "Failed to load projects."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading,
            )

    val exportsState: StateFlow<UiState<List<ExportRecord>>> =
        repository.observeExports(currentUserId)
            .map<List<ExportRecord>, UiState<List<ExportRecord>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing exports", root)
                emit(UiState.Error(root.message ?: "Failed to load exports."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading,
            )

    private val _activeProjectId = MutableStateFlow<String?>(null)
    val activeProjectId: StateFlow<String?> = _activeProjectId.asStateFlow()

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val activeScenes: StateFlow<List<VideoScene>> =
        _activeProjectId.flatMapLatest { pid ->
            if (pid.isNullOrBlank()) flowOf(emptyList())
            else repository.observeScenes(currentUserId, pid)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    Log.w(TAG, "Error observing scenes", firestoreError ?: error)
                    emit(emptyList())
                }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptyList(),
        )

    // Composer inputs
    private val _pickedImageUris = MutableStateFlow<List<String>>(emptyList())
    val pickedImageUris: StateFlow<List<String>> = _pickedImageUris.asStateFlow()

    private val _pipelineSteps = MutableStateFlow<List<AgentPipelineStep>>(emptyList())
    val pipelineSteps: StateFlow<List<AgentPipelineStep>> = _pipelineSteps.asStateFlow()

    private val _pipelineRunning = MutableStateFlow(false)
    val pipelineRunning: StateFlow<Boolean> = _pipelineRunning.asStateFlow()

    private val _pipelineError = MutableStateFlow<String?>(null)
    val pipelineError: StateFlow<String?> = _pipelineError.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _exportProgress = MutableStateFlow(ExportUiProgress())
    val exportProgress: StateFlow<ExportUiProgress> = _exportProgress.asStateFlow()

    private val _musicWaveform = MutableStateFlow<List<Float>>(emptyList())
    val musicWaveform: StateFlow<List<Float>> = _musicWaveform.asStateFlow()

    private val _voiceWaveform = MutableStateFlow<List<Float>>(emptyList())
    val voiceWaveform: StateFlow<List<Float>> = _voiceWaveform.asStateFlow()

    private val _busySceneId = MutableStateFlow<String?>(null)
    val busySceneId: StateFlow<String?> = _busySceneId.asStateFlow()

    private val _busyAudioAction = MutableStateFlow(false)
    val busyAudioAction: StateFlow<Boolean> = _busyAudioAction.asStateFlow()

    fun selectProject(projectId: String?) {
        _activeProjectId.value = projectId
        _exportProgress.value = ExportUiProgress()
        val proj = (projectsState.value as? UiState.Success)?.data?.firstOrNull { it.id == projectId }
        if (proj != null) refreshWaveforms(proj)
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun clearPipelineError() {
        _pipelineError.value = null
    }

    fun addPickedImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val copied = withContext(Dispatchers.IO) {
                uris.take(6).mapNotNull { MediaFileHelper.copyPickedUriToInternal(appContext, it) }
            }
            if (copied.isNotEmpty()) {
                _pickedImageUris.value = (_pickedImageUris.value + copied).distinct().take(6)
            }
        }
    }

    fun removePickedImage(uri: String) {
        _pickedImageUris.value = _pickedImageUris.value.filterNot { it == uri }
    }

    fun clearPickedImages() {
        _pickedImageUris.value = emptyList()
    }

    fun launchAutonomousProduction(
        prompt: String,
        aspectRatio: AspectRatioPreset,
        resolution: ExportResolution,
        preferredGrade: ColorGradePreset,
        preferredMood: MusicMood,
        preferredVoice: VoiceStyle,
        generateAiFrames: Boolean,
        generateAiVoice: Boolean,
        onProjectReady: (String) -> Unit,
    ) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isBlank()) {
            _pipelineError.value = "Describe your video story or idea first."
            return
        }
        if (_pipelineRunning.value) return

        val attachedUris = _pickedImageUris.value
        _pipelineRunning.value = true
        _pipelineError.value = null
        _pipelineSteps.value = listOf(
            AgentPipelineStep("director", "Director Agent", "Analyzing images & story with Gemini"),
            AgentPipelineStep("visuals", "3D Visual Agent", if (generateAiFrames) "Generating 3D keyframes & camera motion" else "Mapping uploaded frames to 3D timeline"),
            AgentPipelineStep("audio", "Beat Audio Agent", "Synthesizing beat-synced soundtrack"),
            AgentPipelineStep("voice", "Voice Agent", if (generateAiVoice) "Synthesizing AI story voiceover" else "Skipping voiceover (optional)"),
            AgentPipelineStep("save", "Sync Agent", "Saving project & timeline to cloud"),
        )

        viewModelScope.launch {
            try {
                // Step 1: Director Agent (Gemini 4 Hydrogen -> 3.5 Flash-Lite fallback)
                updateStep("director", AgentStageStatus.ACTIVE, "Analyzing prompt & ${attachedUris.size} reference image(s)...")
                val refBitmaps = withContext(Dispatchers.IO) {
                    attachedUris.take(4).mapNotNull { MediaFileHelper.decodeScaledBitmap(appContext, it, maxDim = 768) }
                }
                val planResult = aiService.generateProductionPlan(
                    prompt = cleanPrompt,
                    sourceBitmaps = refBitmaps,
                    aspectRatio = aspectRatio,
                    preferredGrade = preferredGrade,
                    preferredMood = preferredMood,
                    preferredVoice = preferredVoice,
                )
                refBitmaps.forEach { it.recycle() }

                val plan = planResult.getOrElse { err ->
                    updateStep("director", AgentStageStatus.ERROR, err.message ?: "Director planning failed")
                    _pipelineError.value = err.message ?: "AI director failed. Check connection and retry."
                    _pipelineRunning.value = false
                    return@launch
                }
                updateStep("director", AgentStageStatus.DONE, "${plan.scenes.size} shots · ${plan.colorGradePreset.label} · ${plan.musicBpm} BPM")

                // Create draft project document in Firestore
                val totalDurSec = (plan.scenes.sumOf { it.durationMs } / 1000L).coerceIn(4L, 300L)
                val initialProject = VideoProject(
                    userId = currentUserId,
                    title = plan.title,
                    prompt = cleanPrompt,
                    status = ProjectStatus.GENERATING.name,
                    aspectRatio = aspectRatio.wireValue,
                    resolution = resolution.wireValue,
                    colorGradePreset = plan.colorGradePreset.name,
                    colorContrast = plan.colorContrast,
                    colorSaturation = plan.colorSaturation,
                    colorWarmth = plan.colorWarmth,
                    colorExposure = plan.colorExposure,
                    transitionStyle = plan.transitionStyle.name,
                    subtitleStyle = plan.subtitleStyle.name,
                    musicMood = plan.musicMood.name,
                    musicBpm = plan.musicBpm.toLong(),
                    voiceStyle = plan.voiceStyle.name,
                    narrationScript = plan.narrationScript,
                    directorNotes = plan.directorNotes,
                    totalDurationSec = totalDurSec,
                    scenesCount = plan.scenes.size.toLong(),
                    thumbnailUri = attachedUris.firstOrNull(),
                )
                val projectId = repository.createProject(initialProject).getOrElse { err ->
                    updateStep("save", AgentStageStatus.ERROR, err.message ?: "Could not save project")
                    _pipelineError.value = "Failed to save project: ${err.message}"
                    _pipelineRunning.value = false
                    return@launch
                }

                // Step 2: 3D Visual Agent
                updateStep("visuals", AgentStageStatus.ACTIVE, "Building ${plan.scenes.size} animated 3D keyframes...")
                var aiFramesSucceeded = 0
                var lastVisualWarning: String? = null
                val builtScenes = plan.scenes.mapIndexed { idx, planned ->
                    val uploadedUri = attachedUris.getOrNull(idx % maxOf(attachedUris.size, 1))
                        ?.takeIf { attachedUris.isNotEmpty() }
                    var finalUri = uploadedUri
                    var enhanced = false
                    if (generateAiFrames && idx < 2) {
                        val refBmp = uploadedUri?.let {
                            withContext(Dispatchers.IO) { MediaFileHelper.decodeScaledBitmap(appContext, it, maxDim = 768) }
                        }
                        val imgResult = aiService.generateOrTransformSceneImage(
                            visualPrompt = planned.visualPrompt,
                            colorGrade = plan.colorGradePreset,
                            aspectRatio = aspectRatio,
                            referenceBitmap = refBmp,
                        )
                        refBmp?.recycle()
                        imgResult.onSuccess { generatedBmp ->
                            val saved = withContext(Dispatchers.IO) {
                                MediaFileHelper.saveBitmapToProject(appContext, projectId, "scene_${idx}.jpg", generatedBmp)
                            }
                            generatedBmp.recycle()
                            finalUri = saved
                            enhanced = true
                            aiFramesSucceeded++
                        }.onFailure { err ->
                            lastVisualWarning = err.message ?: "3D frame model unavailable"
                        }
                    }
                    VideoScene(
                        userId = currentUserId,
                        projectId = projectId,
                        orderIndex = idx.toLong(),
                        title = planned.title,
                        visualPrompt = planned.visualPrompt,
                        narrationLine = planned.narrationLine,
                        subtitleText = planned.subtitleText,
                        cameraMotion = planned.cameraMotion.name,
                        transitionOut = planned.transitionOut.name,
                        durationMs = planned.durationMs,
                        colorAccentHex = planned.colorAccentHex,
                        beatSyncEmphasis = planned.beatSyncEmphasis,
                        localImageUri = finalUri,
                        aiEnhanced = enhanced,
                    )
                }
                if (generateAiFrames && aiFramesSucceeded == 0 && lastVisualWarning != null) {
                    updateStep("visuals", AgentStageStatus.WARNING, "Using timeline frames ($lastVisualWarning)")
                } else {
                    updateStep(
                        "visuals",
                        AgentStageStatus.DONE,
                        if (aiFramesSucceeded > 0) "$aiFramesSucceeded AI 3D frame(s) rendered" else "${builtScenes.size} shots staged with 3D motion"
                    )
                }

                // Step 3: Beat-Synced Audio Agent
                updateStep("audio", AgentStageStatus.ACTIVE, "Generating ${plan.musicMood.label} @ ${plan.musicBpm} BPM...")
                val markers = mutableListOf<Long>()
                var acc = 0L
                for (s in builtScenes) {
                    acc += s.durationMs
                    markers += acc
                }
                val musicFile = AudioSynthEngine.generateBeatSyncedMusicWav(
                    context = appContext,
                    projectId = projectId,
                    mood = plan.musicMood,
                    bpm = plan.musicBpm,
                    durationSec = totalDurSec.toInt(),
                    sceneBeatMarkersMs = markers,
                )
                updateStep("audio", AgentStageStatus.DONE, "Beat-synced track ready (${plan.musicBpm} BPM)")

                // Step 4: Voice Narration Agent (Gemini TTS)
                var voicePath: String? = null
                if (generateAiVoice && plan.narrationScript.isNotBlank()) {
                    updateStep("voice", AgentStageStatus.ACTIVE, "Recording ${plan.voiceStyle.label} narration...")
                    val voiceResult = aiService.generateStoryVoice(plan.narrationScript, plan.voiceStyle)
                    voiceResult.onSuccess { audio ->
                        val wavFile = withContext(Dispatchers.IO) {
                            if (audio.isWavWrapped) {
                                val f = File(MediaFileHelper.projectDir(appContext, projectId), "story_voice.wav")
                                f.writeBytes(audio.bytes)
                                f
                            } else {
                                AudioSynthEngine.savePcmToWav(appContext, projectId, audio.bytes)
                            }
                        }
                        voicePath = wavFile.absolutePath
                        updateStep("voice", AgentStageStatus.DONE, "Story voice synthesized (${plan.voiceStyle.geminiVoiceName})")
                    }.onFailure { err ->
                        updateStep("voice", AgentStageStatus.WARNING, err.message ?: "AI voice unavailable — retry in Audio Lab")
                    }
                } else {
                    updateStep("voice", AgentStageStatus.DONE, "Skipped (generate anytime in Audio Lab)")
                }

                // Step 5: Persist scenes & finalized project state
                updateStep("save", AgentStageStatus.ACTIVE, "Committing storyboard to cloud...")
                repository.replaceScenes(projectId, builtScenes)
                val coverUri = builtScenes.firstOrNull { !it.localImageUri.isNullOrBlank() }?.localImageUri
                repository.updateProjectFields(
                    projectId,
                    mapOf(
                        "status" to ProjectStatus.READY.name,
                        "thumbnailUri" to coverUri,
                        "musicAudioPath" to musicFile.absolutePath,
                        "voiceAudioPath" to voicePath,
                    )
                )
                updateStep("save", AgentStageStatus.DONE, "Production pipeline complete")

                _activeProjectId.value = projectId
                _pickedImageUris.value = emptyList()
                _musicWaveform.value = withContext(Dispatchers.IO) { AudioSynthEngine.extractWaveformBars(musicFile) }
                _voiceWaveform.value = withContext(Dispatchers.IO) {
                    voicePath?.let { AudioSynthEngine.extractWaveformBars(File(it)) } ?: emptyList()
                }
                _pipelineRunning.value = false
                _statusBanner.value = "${plan.title} is ready in Studio."
                onProjectReady(projectId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Autonomous production pipeline failed", e)
                _pipelineError.value = e.localizedMessage ?: "Pipeline encountered an error."
                _pipelineRunning.value = false
            }
        }
    }

    fun refreshWaveforms(project: VideoProject) {
        viewModelScope.launch {
            val musicBars = withContext(Dispatchers.IO) {
                project.musicAudioPath?.let { AudioSynthEngine.extractWaveformBars(File(it)) } ?: emptyList()
            }
            val voiceBars = withContext(Dispatchers.IO) {
                project.voiceAudioPath?.let { AudioSynthEngine.extractWaveformBars(File(it)) } ?: emptyList()
            }
            _musicWaveform.value = musicBars
            _voiceWaveform.value = voiceBars
        }
    }

    fun updateColorGrade(projectId: String, preset: ColorGradePreset) {
        viewModelScope.launch {
            repository.updateProjectFields(
                projectId,
                mapOf(
                    "colorGradePreset" to preset.name,
                    "colorContrast" to preset.defaultContrast,
                    "colorSaturation" to preset.defaultSaturation,
                    "colorWarmth" to preset.defaultWarmth,
                    "colorExposure" to preset.defaultExposure,
                )
            )
        }
    }

    fun updateGradeSliders(
        projectId: String,
        contrast: Double,
        saturation: Double,
        warmth: Double,
        exposure: Double,
    ) {
        viewModelScope.launch {
            repository.updateProjectFields(
                projectId,
                mapOf(
                    "colorContrast" to contrast.coerceIn(0.5, 2.0),
                    "colorSaturation" to saturation.coerceIn(0.0, 2.0),
                    "colorWarmth" to warmth.coerceIn(-1.0, 1.0),
                    "colorExposure" to exposure.coerceIn(-1.0, 1.0),
                )
            )
        }
    }

    fun updateTransitionAndSubtitle(
        projectId: String,
        transition: TransitionStyle,
        subtitle: SubtitleStyle,
    ) {
        viewModelScope.launch {
            repository.updateProjectFields(
                projectId,
                mapOf(
                    "transitionStyle" to transition.name,
                    "subtitleStyle" to subtitle.name,
                )
            )
            // Keep scenes in sync with global transition choice
            activeScenes.value.forEach { scene ->
                repository.updateSceneFields(
                    projectId,
                    scene.id,
                    mapOf("transitionOut" to transition.name)
                )
            }
        }
    }

    fun regenerateSceneWithAi(project: VideoProject, scene: VideoScene) {
        if (_busySceneId.value != null) return
        _busySceneId.value = scene.id
        viewModelScope.launch {
            try {
                val refBmp = scene.localImageUri?.let {
                    withContext(Dispatchers.IO) { MediaFileHelper.decodeScaledBitmap(appContext, it, maxDim = 768) }
                }
                val result = aiService.generateOrTransformSceneImage(
                    visualPrompt = scene.visualPrompt,
                    colorGrade = project.colorGradeEnum,
                    aspectRatio = project.aspectRatioEnum,
                    referenceBitmap = refBmp,
                )
                refBmp?.recycle()
                result.onSuccess { bmp ->
                    val uri = withContext(Dispatchers.IO) {
                        MediaFileHelper.saveBitmapToProject(
                            appContext,
                            project.id,
                            "scene_${scene.orderIndex}_${System.currentTimeMillis()}.jpg",
                            bmp
                        )
                    }
                    bmp.recycle()
                    repository.updateSceneFields(
                        project.id,
                        scene.id,
                        mapOf("localImageUri" to uri, "aiEnhanced" to true)
                    )
                    if (scene.orderIndex == 0L) {
                        repository.updateProjectFields(project.id, mapOf("thumbnailUri" to uri))
                    }
                    _statusBanner.value = "Updated ${scene.title} with a fresh 3D AI frame."
                }.onFailure { err ->
                    _statusBanner.value = "AI frame error: ${err.message}"
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _busySceneId.value = null
            }
        }
    }

    fun regenerateMusicBed(project: VideoProject, mood: MusicMood, bpm: Int) {
        if (_busyAudioAction.value) return
        _busyAudioAction.value = true
        viewModelScope.launch {
            try {
                val scenes = activeScenes.value
                val markers = mutableListOf<Long>()
                var acc = 0L
                scenes.forEach { acc += it.durationMs; markers += acc }
                val file = AudioSynthEngine.generateBeatSyncedMusicWav(
                    context = appContext,
                    projectId = project.id,
                    mood = mood,
                    bpm = bpm,
                    durationSec = project.totalDurationSec.toInt().coerceIn(6, 90),
                    sceneBeatMarkersMs = markers,
                )
                repository.updateProjectFields(
                    project.id,
                    mapOf(
                        "musicMood" to mood.name,
                        "musicBpm" to bpm.toLong(),
                        "musicAudioPath" to file.absolutePath,
                    )
                )
                _musicWaveform.value = withContext(Dispatchers.IO) { AudioSynthEngine.extractWaveformBars(file) }
                _statusBanner.value = "Beat-synced ${mood.label} soundtrack generated at $bpm BPM."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _statusBanner.value = "Audio error: ${e.message}"
            } finally {
                _busyAudioAction.value = false
            }
        }
    }

    fun synthesizeVoiceForProject(project: VideoProject, script: String, voiceStyle: VoiceStyle) {
        if (_busyAudioAction.value) return
        _busyAudioAction.value = true
        viewModelScope.launch {
            try {
                val result = aiService.generateStoryVoice(script, voiceStyle)
                result.onSuccess { audio ->
                    val wavFile = withContext(Dispatchers.IO) {
                        if (audio.isWavWrapped) {
                            val f = File(MediaFileHelper.projectDir(appContext, project.id), "story_voice.wav")
                            f.writeBytes(audio.bytes)
                            f
                        } else {
                            AudioSynthEngine.savePcmToWav(appContext, project.id, audio.bytes)
                        }
                    }
                    repository.updateProjectFields(
                        project.id,
                        mapOf(
                            "narrationScript" to script.take(4000),
                            "voiceStyle" to voiceStyle.name,
                            "voiceAudioPath" to wavFile.absolutePath,
                        )
                    )
                    _voiceWaveform.value = withContext(Dispatchers.IO) { AudioSynthEngine.extractWaveformBars(wavFile) }
                    _statusBanner.value = "Real AI voiceover ready (${voiceStyle.label})."
                }.onFailure { err ->
                    _statusBanner.value = "Voice error: ${err.message}"
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _busyAudioAction.value = false
            }
        }
    }

    fun rewriteScriptWithAi(project: VideoProject, voiceStyle: VoiceStyle, onResult: (String) -> Unit) {
        if (_busyAudioAction.value) return
        _busyAudioAction.value = true
        viewModelScope.launch {
            try {
                val res = aiService.rewriteNarrationScript(project.prompt, project.narrationScript, voiceStyle)
                res.onSuccess { script ->
                    repository.updateProjectFields(
                        project.id,
                        mapOf("narrationScript" to script.take(4000), "voiceStyle" to voiceStyle.name)
                    )
                    onResult(script)
                    _statusBanner.value = "Script rewritten for ${voiceStyle.label}."
                }.onFailure { err ->
                    _statusBanner.value = "Script error: ${err.message}"
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _busyAudioAction.value = false
            }
        }
    }

    fun updateSceneSubtitle(projectId: String, sceneId: String, subtitle: String) {
        viewModelScope.launch {
            repository.updateSceneFields(
                projectId,
                sceneId,
                mapOf("subtitleText" to subtitle.take(400))
            )
        }
    }

    fun attachScenePhoto(projectId: String, sceneId: String, uri: Uri) {
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                MediaFileHelper.copyPickedUriToInternal(appContext, uri, destPrefix = "shot")
            } ?: return@launch
            repository.updateSceneFields(
                projectId,
                sceneId,
                mapOf("localImageUri" to saved)
            )
            _statusBanner.value = "Replaced scene frame from Photo Picker."
        }
    }

    fun exportProject(project: VideoProject, resolution: ExportResolution) {
        if (_exportProgress.value.running) return
        _exportProgress.value = ExportUiProgress(running = true, progress = 0.02f, stageLabel = "Preparing audio mix...")
        viewModelScope.launch {
            try {
                val scenes = activeScenes.value
                val voiceFile = project.voiceAudioPath?.let { File(it) }?.takeIf { it.exists() }
                val musicFile = project.musicAudioPath?.let { File(it) }?.takeIf { it.exists() }
                    ?: AudioSynthEngine.generateBeatSyncedMusicWav(
                        context = appContext,
                        projectId = project.id,
                        mood = project.musicMoodEnum,
                        bpm = project.musicBpm.toInt(),
                        durationSec = project.totalDurationSec.toInt().coerceIn(6, 90),
                    )
                val mixedFile = File(MediaFileHelper.projectDir(appContext, project.id), "mixed_export.wav")
                val finalMix = AudioSynthEngine.mixVoiceAndMusicWav(voiceFile, musicFile, mixedFile)

                val result = VideoExportEngine.exportProjectMp4(
                    context = appContext,
                    project = project,
                    scenes = scenes,
                    mixedAudioWav = finalMix,
                    requestedResolution = resolution,
                ) { p, label ->
                    _exportProgress.value = ExportUiProgress(running = true, progress = p, stageLabel = label)
                }

                result.onSuccess { exp ->
                    val actualRes = when {
                        exp.width >= 3000 || exp.height >= 3000 -> ExportResolution.R_4K
                        exp.width >= 2000 || exp.height >= 2000 -> ExportResolution.R_2K
                        else -> ExportResolution.R_1080P
                    }
                    repository.recordExport(
                        ExportRecord(
                            userId = currentUserId,
                            projectId = project.id,
                            projectTitle = project.title,
                            resolution = actualRes.wireValue,
                            width = exp.width.toLong(),
                            height = exp.height.toLong(),
                            fps = exp.fps.toLong(),
                            durationSec = exp.durationSec.toLong(),
                            fileSizeBytes = exp.fileSizeBytes,
                            outputUri = exp.outputUri,
                            codec = exp.codec,
                            hasNarration = exp.hasNarration,
                            hasBeatAudio = exp.hasBeatAudio,
                        )
                    )
                    repository.updateProjectFields(
                        project.id,
                        mapOf(
                            "status" to ProjectStatus.EXPORTED.name,
                            "resolution" to actualRes.wireValue,
                            "lastExportUri" to exp.outputUri,
                        )
                    )
                    _exportProgress.value = ExportUiProgress(
                        running = false,
                        progress = 1f,
                        stageLabel = "Saved ${exp.width}×${exp.height} MP4 to Gallery",
                        lastCompletedUri = exp.outputUri,
                    )
                    _statusBanner.value = "Exported ${exp.width}×${exp.height} MP4 to Movies/CineForgeAI."
                }.onFailure { err ->
                    _exportProgress.value = ExportUiProgress(
                        running = false,
                        error = err.localizedMessage ?: "Export failed.",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Export failed", e)
                _exportProgress.value = ExportUiProgress(running = false, error = e.localizedMessage ?: "Export error.")
            }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            repository.deleteProject(projectId).onSuccess {
                if (_activeProjectId.value == projectId) _activeProjectId.value = null
                _statusBanner.value = "Project deleted."
            }.onFailure {
                _statusBanner.value = "Could not delete project."
            }
        }
    }

    fun deleteExport(exportId: String) {
        viewModelScope.launch {
            repository.deleteExport(exportId)
        }
    }

    private fun updateStep(id: String, status: AgentStageStatus, detail: String) {
        _pipelineSteps.value = _pipelineSteps.value.map { step ->
            if (step.id == id) step.copy(status = status, detail = detail) else step
        }
    }
}
