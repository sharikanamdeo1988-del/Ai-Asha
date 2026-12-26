package com.example.media

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.example.model.AspectRatioPreset
import com.example.model.CameraMotion
import com.example.model.ColorGradePreset
import com.example.model.ExportResolution
import com.example.model.SubtitleStyle
import com.example.model.TransitionStyle
import com.example.model.VideoProject
import com.example.model.VideoScene
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val TAG = "VideoExportEngine"

data class ExportResult(
    val outputUri: String,
    val width: Int,
    val height: Int,
    val fps: Int,
    val durationSec: Int,
    val fileSizeBytes: Long,
    val codec: String,
    val hasNarration: Boolean,
    val hasBeatAudio: Boolean,
)

/**
 * Hardware-accelerated MP4 exporter using MediaCodec (H.264/AVC + AAC audio) + MediaMuxer.
 * Applies 3D camera motion (dolly, orbit, parallax, crane, zoom, dutch drift),
 * custom transitions, automatic color-grading ColorMatrix LUTs, dynamic subtitles,
 * and mixes the Gemini narration voice + beat-synced background music bed.
 * Automatically steps down gracefully from 4K UHD if a device hardware encoder rejects 3840x2160.
 */
object VideoExportEngine {

    suspend fun exportProjectMp4(
        context: Context,
        project: VideoProject,
        scenes: List<VideoScene>,
        mixedAudioWav: File?,
        requestedResolution: ExportResolution,
        onProgress: (Float, String) -> Unit,
    ): Result<ExportResult> = withContext(Dispatchers.Default) {
        try {
            val activeScenes = scenes.ifEmpty {
                return@withContext Result.failure(IllegalStateException("Add at least one scene before exporting."))
            }
            val aspect = project.aspectRatioEnum
            // Try requested resolution first, gracefully fall back only if encoder refuses 4K/2K surface size
            val resolutionCandidates = when (requestedResolution) {
                ExportResolution.R_4K -> listOf(
                    aspect.dimensionsFor(ExportResolution.R_4K),
                    aspect.dimensionsFor(ExportResolution.R_2K),
                    aspect.dimensionsFor(ExportResolution.R_1080P),
                    1280 to 720,
                )
                ExportResolution.R_2K -> listOf(
                    aspect.dimensionsFor(ExportResolution.R_2K),
                    aspect.dimensionsFor(ExportResolution.R_1080P),
                    1280 to 720,
                )
                ExportResolution.R_1080P -> listOf(
                    aspect.dimensionsFor(ExportResolution.R_1080P),
                    1280 to 720,
                )
            }.map { (w, h) ->
                if (aspect == AspectRatioPreset.VERTICAL_9_16 && w > h) h to w
                else if (aspect == AspectRatioPreset.WIDE_16_9 && h > w) h to w
                else w to h
            }.distinct()

            onProgress(0.05f, "Loading scene keyframes...")
            val loadedBitmaps = activeScenes.map { scene ->
                scene.localImageUri?.let { MediaFileHelper.decodeScaledBitmap(context, it, maxDim = 1440) }
            }

            val outDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val safeName = project.title.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "cineforge" }
            val tempMp4 = File(outDir, "${safeName}_${System.currentTimeMillis()}.mp4")

            var chosenWidth = 0
            var chosenHeight = 0
            var chosenCodec: MediaCodec? = null
            var chosenSurface: android.view.Surface? = null
            var bitrate = 12_000_000
            val fps = 24

            for ((w, h) in resolutionCandidates) {
                val alignedW = (w / 16) * 16
                val alignedH = (h / 16) * 16
                val targetBitrate = when {
                    alignedW >= 3000 || alignedH >= 3000 -> 28_000_000
                    alignedW >= 2000 || alignedH >= 2000 -> 16_000_000
                    else -> 8_000_000
                }
                val candidateFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, alignedW, alignedH).apply {
                    setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                    setInteger(MediaFormat.KEY_BIT_RATE, targetBitrate)
                    setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                    setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                }
                val codec = try {
                    MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC).apply {
                        configure(candidateFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Encoder rejected ${alignedW}x${alignedH}, stepping down", e)
                    null
                }
                if (codec != null) {
                    chosenWidth = alignedW
                    chosenHeight = alignedH
                    bitrate = targetBitrate
                    chosenCodec = codec
                    chosenSurface = codec.createInputSurface()
                    break
                }
            }

            val videoEncoder = chosenCodec
                ?: return@withContext Result.failure(IllegalStateException("No H.264 hardware encoder available on this device."))
            val inputSurface = chosenSurface!!

            val muxer = MediaMuxer(tempMp4.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var videoTrackIndex = -1
            var audioTrackIndex = -1
            var muxerStarted = false

            // Prepare optional AAC audio encoder if WAV exists
            val wavPcm = mixedAudioWav?.takeIf { it.exists() }?.let { AudioSynthEngine.readWavPcm16(it) }
            val hasAudio = wavPcm != null && wavPcm.isNotEmpty()
            val audioEncoder = if (hasAudio) {
                try {
                    val audioFormat = MediaFormat.createAudioFormat(
                        MediaFormat.MIMETYPE_AUDIO_AAC,
                        AUDIO_SAMPLE_RATE,
                        1
                    ).apply {
                        setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                        setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
                        setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
                    }
                    MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
                        configure(audioFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                        start()
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "AAC encoder unavailable, exporting video-only", e)
                    null
                }
            } else null

            videoEncoder.start()
            val videoBufferInfo = MediaCodec.BufferInfo()
            val audioBufferInfo = MediaCodec.BufferInfo()

            val totalDurationMs = activeScenes.sumOf { it.durationMs.coerceIn(1000L, 15000L) }
            val totalFrames = ((totalDurationMs / 1000.0) * fps).toInt().coerceAtLeast(fps)
            val colorFilter = buildColorMatrixFilter(
                preset = project.colorGradeEnum,
                contrast = project.colorContrast.toFloat(),
                saturation = project.colorSaturation.toFloat(),
                warmth = project.colorWarmth.toFloat(),
                exposure = project.colorExposure.toFloat(),
            )

            // Precompute scene timeline boundaries
            val sceneStarts = mutableListOf<Long>()
            var running = 0L
            for (s in activeScenes) {
                sceneStarts += running
                running += s.durationMs.coerceIn(1000L, 15000L)
            }

            // Encode frame loop
            var frameIndex = 0
            while (frameIndex < totalFrames) {
                val timeMs = (frameIndex * 1000L) / fps
                val sceneIdx = findSceneIndex(sceneStarts, timeMs)
                val scene = activeScenes[sceneIdx]
                val sceneStart = sceneStarts[sceneIdx]
                val sceneDur = scene.durationMs.coerceIn(1000L, 15000L)
                val localProgress = ((timeMs - sceneStart).toFloat() / sceneDur.toFloat()).coerceIn(0f, 1f)
                val nextBitmap = loadedBitmaps.getOrNull(sceneIdx + 1)
                val currBitmap = loadedBitmaps.getOrNull(sceneIdx)

                val canvas = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    inputSurface.lockHardwareCanvas()
                } else {
                    inputSurface.lockCanvas(null)
                }
                try {
                    drawCinemaFrame(
                        canvas = canvas,
                        width = chosenWidth,
                        height = chosenHeight,
                        bitmap = currBitmap,
                        nextBitmap = nextBitmap,
                        scene = scene,
                        localProgress = localProgress,
                        timeMs = timeMs,
                        bpm = project.musicBpm.toInt(),
                        colorFilter = colorFilter,
                        gradePreset = project.colorGradeEnum,
                        subtitleStyle = project.subtitleEnum,
                        transitionStyle = scene.transitionOutEnum,
                    )
                } finally {
                    inputSurface.unlockCanvasAndPost(canvas)
                }

                // Drain video encoder
                var draining = true
                while (draining) {
                    val outIdx = videoEncoder.dequeueOutputBuffer(videoBufferInfo, 10_000)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> draining = false
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            videoTrackIndex = muxer.addTrack(videoEncoder.outputFormat)
                            if (audioEncoder == null && !muxerStarted) {
                                muxer.start()
                                muxerStarted = true
                            } else if (audioEncoder != null && audioTrackIndex >= 0 && !muxerStarted) {
                                muxer.start()
                                muxerStarted = true
                            }
                        }
                        outIdx >= 0 -> {
                            val outBuf = videoEncoder.getOutputBuffer(outIdx)
                            if (outBuf != null && muxerStarted && (videoBufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && videoBufferInfo.size > 0) {
                                outBuf.position(videoBufferInfo.offset)
                                outBuf.limit(videoBufferInfo.offset + videoBufferInfo.size)
                                videoBufferInfo.presentationTimeUs = (frameIndex * 1_000_000L) / fps
                                muxer.writeSampleData(videoTrackIndex, outBuf, videoBufferInfo)
                            }
                            videoEncoder.releaseOutputBuffer(outIdx, false)
                        }
                    }
                }

                // Pump audio track format early if needed
                if (audioEncoder != null && audioTrackIndex < 0) {
                    val aIdx = audioEncoder.dequeueOutputBuffer(audioBufferInfo, 0)
                    if (aIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        audioTrackIndex = muxer.addTrack(audioEncoder.outputFormat)
                        if (videoTrackIndex >= 0 && !muxerStarted) {
                            muxer.start()
                            muxerStarted = true
                        }
                    } else if (aIdx >= 0) {
                        audioEncoder.releaseOutputBuffer(aIdx, false)
                    }
                }

                if (frameIndex % 6 == 0) {
                    val p = 0.08f + (frameIndex.toFloat() / totalFrames.toFloat()) * 0.68f
                    onProgress(p, "Rendering ${chosenWidth}×${chosenHeight} frame ${frameIndex + 1}/$totalFrames")
                }
                frameIndex++
            }

            // Signal EOS on video encoder & drain remaining frames
            videoEncoder.signalEndOfInputStream()
            var videoDone = false
            while (!videoDone) {
                val outIdx = videoEncoder.dequeueOutputBuffer(videoBufferInfo, 10_000)
                when {
                    outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> videoDone = true
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (videoTrackIndex < 0) {
                            videoTrackIndex = muxer.addTrack(videoEncoder.outputFormat)
                            if (audioEncoder == null && !muxerStarted) {
                                muxer.start()
                                muxerStarted = true
                            }
                        }
                    }
                    outIdx >= 0 -> {
                        val outBuf = videoEncoder.getOutputBuffer(outIdx)
                        if (outBuf != null && muxerStarted && (videoBufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && videoBufferInfo.size > 0) {
                            outBuf.position(videoBufferInfo.offset)
                            outBuf.limit(videoBufferInfo.offset + videoBufferInfo.size)
                            muxer.writeSampleData(videoTrackIndex, outBuf, videoBufferInfo)
                        }
                        videoEncoder.releaseOutputBuffer(outIdx, false)
                        if ((videoBufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            videoDone = true
                        }
                    }
                }
            }

            // Encode mixed audio WAV to AAC into muxer
            if (audioEncoder != null && wavPcm != null) {
                onProgress(0.80f, "Muxing narration voice & beat-synced audio...")
                encodeAndMuxAudio(audioEncoder, audioBufferInfo, wavPcm, totalDurationMs, muxer, { fmt ->
                    if (audioTrackIndex < 0) audioTrackIndex = muxer.addTrack(fmt)
                    if (!muxerStarted && videoTrackIndex >= 0 && audioTrackIndex >= 0) {
                        muxer.start()
                        muxerStarted = true
                    }
                }, { audioTrackIndex }, { muxerStarted })
            }

            videoEncoder.stop()
            videoEncoder.release()
            audioEncoder?.stop()
            audioEncoder?.release()
            inputSurface.release()
            if (muxerStarted) muxer.stop()
            muxer.release()
            loadedBitmaps.forEach { it?.recycle() }

            onProgress(0.92f, "Saving MP4 to device Gallery...")
            val finalUri = saveMp4ToGallery(context, tempMp4, "${safeName}_${chosenWidth}x${chosenHeight}.mp4")
                ?: Uri.fromFile(tempMp4).toString()

            val fileSize = tempMp4.length()
            onProgress(1f, "Export complete")

            Result.success(
                ExportResult(
                    outputUri = finalUri,
                    width = chosenWidth,
                    height = chosenHeight,
                    fps = fps,
                    durationSec = (totalDurationMs / 1000L).toInt().coerceAtLeast(1),
                    fileSizeBytes = fileSize,
                    codec = "H.264 AVC (${bitrate / 1_000_000} Mbps)",
                    hasNarration = !project.voiceAudioPath.isNullOrBlank(),
                    hasBeatAudio = !project.musicAudioPath.isNullOrBlank() || wavPcm != null,
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "MP4 export failed", e)
            Result.failure(e)
        }
    }

    private fun encodeAndMuxAudio(
        encoder: MediaCodec,
        bufferInfo: MediaCodec.BufferInfo,
        pcm: ShortArray,
        totalDurationMs: Long,
        muxer: MediaMuxer,
        onFormat: (MediaFormat) -> Unit,
        getTrackIndex: () -> Int,
        isMuxerStarted: () -> Boolean,
    ) {
        val maxSamples = ((totalDurationMs / 1000.0) * AUDIO_SAMPLE_RATE).toInt().coerceAtMost(pcm.size)
        var sampleCursor = 0
        var eosSent = false
        var eosReceived = false
        val chunkSamples = 1024

        while (!eosReceived) {
            if (!eosSent) {
                val inIdx = encoder.dequeueInputBuffer(10_000)
                if (inIdx >= 0) {
                    val inBuf = encoder.getInputBuffer(inIdx) ?: continue
                    inBuf.clear()
                    if (sampleCursor >= maxSamples) {
                        encoder.queueInputBuffer(inIdx, 0, 0, (sampleCursor * 1_000_000L) / AUDIO_SAMPLE_RATE, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        eosSent = true
                    } else {
                        val count = minOf(chunkSamples, maxSamples - sampleCursor)
                        val bytes = ByteBuffer.allocate(count * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN)
                        for (i in 0 until count) bytes.putShort(pcm[sampleCursor + i])
                        inBuf.put(bytes.array())
                        encoder.queueInputBuffer(inIdx, 0, count * 2, (sampleCursor * 1_000_000L) / AUDIO_SAMPLE_RATE, 0)
                        sampleCursor += count
                    }
                }
            }

            val outIdx = encoder.dequeueOutputBuffer(bufferInfo, 10_000)
            when {
                outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> onFormat(encoder.outputFormat)
                outIdx >= 0 -> {
                    val outBuf = encoder.getOutputBuffer(outIdx)
                    if (outBuf != null && isMuxerStarted() && getTrackIndex() >= 0 && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && bufferInfo.size > 0) {
                        outBuf.position(bufferInfo.offset)
                        outBuf.limit(bufferInfo.offset + bufferInfo.size)
                        muxer.writeSampleData(getTrackIndex(), outBuf, bufferInfo)
                    }
                    encoder.releaseOutputBuffer(outIdx, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) eosReceived = true
                }
                outIdx == MediaCodec.INFO_TRY_AGAIN_LATER && eosSent -> eosReceived = true
            }
        }
    }

    private fun saveMp4ToGallery(context: Context, source: File, displayName: String): String? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/CineForgeAI")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return null
                resolver.openOutputStream(uri)?.use { os ->
                    FileInputStream(source).use { it.copyTo(os) }
                }
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                uri.toString()
            } else {
                val destDir = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "CineForgeAI").apply { mkdirs() }
                val dest = File(destDir, displayName)
                source.copyTo(dest, overwrite = true)
                Uri.fromFile(dest).toString()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Gallery save failed, returning cache file URI", e)
            null
        }
    }

    private fun findSceneIndex(starts: List<Long>, timeMs: Long): Int {
        for (i in starts.indices.reversed()) {
            if (timeMs >= starts[i]) return i
        }
        return 0
    }

    private fun buildColorMatrixFilter(
        preset: ColorGradePreset,
        contrast: Float,
        saturation: Float,
        warmth: Float,
        exposure: Float,
    ): ColorMatrixColorFilter {
        val cm = ColorMatrix()
        cm.setSaturation(saturation.coerceIn(0f, 2f))

        val c = contrast.coerceIn(0.5f, 2f)
        val t = (-0.5f * c + 0.5f) * 255f + exposure * 65f
        val rWarm = 1f + warmth * 0.22f
        val bWarm = 1f - warmth * 0.22f
        val gShift = if (preset == ColorGradePreset.CYBER_NEON) 0.94f else 1f
        val contrastMatrix = ColorMatrix(
            floatArrayOf(
                c * rWarm, 0f, 0f, 0f, t,
                0f, c * gShift, 0f, 0f, t,
                0f, 0f, c * bWarm, 0f, t,
                0f, 0f, 0f, 1f, 0f,
            )
        )
        cm.postConcat(contrastMatrix)
        return ColorMatrixColorFilter(cm)
    }

    private fun drawCinemaFrame(
        canvas: Canvas,
        width: Int,
        height: Int,
        bitmap: Bitmap?,
        nextBitmap: Bitmap?,
        scene: VideoScene,
        localProgress: Float,
        timeMs: Long,
        bpm: Int,
        colorFilter: ColorMatrixColorFilter,
        gradePreset: ColorGradePreset,
        subtitleStyle: SubtitleStyle,
        transitionStyle: TransitionStyle,
    ) {
        canvas.drawColor(Color.parseColor("#0A0B0F"))

        val beatPeriodMs = (60_000f / bpm.coerceIn(60, 180)).coerceAtLeast(300f)
        val beatPhase = ((timeMs % beatPeriodMs.toLong()) / beatPeriodMs)
        val beatPulse = (1f - beatPhase).let { it * it } * 0.025f * scene.beatSyncEmphasis.toFloat()

        // 3D camera motion transform
        val baseScale = when (scene.cameraMotionEnum) {
            CameraMotion.DOLLY_IN -> 1.04f + localProgress * 0.14f
            CameraMotion.ORBIT_3D -> 1.12f + sin(localProgress * PI).toFloat() * 0.05f
            CameraMotion.PARALLAX_ZOOM -> 1.18f - localProgress * 0.14f
            CameraMotion.PAN_RIGHT -> 1.12f
            CameraMotion.CRANE_UP -> 1.10f + localProgress * 0.05f
            CameraMotion.DUTCH_DRIFT -> 1.14f
        } + beatPulse

        val tx = when (scene.cameraMotionEnum) {
            CameraMotion.PAN_RIGHT -> (localProgress - 0.5f) * -width * 0.08f
            CameraMotion.ORBIT_3D -> cos(localProgress * PI).toFloat() * width * 0.045f
            else -> 0f
        }
        val ty = when (scene.cameraMotionEnum) {
            CameraMotion.CRANE_UP -> (0.5f - localProgress) * height * 0.07f
            else -> 0f
        }
        val rot = when (scene.cameraMotionEnum) {
            CameraMotion.DUTCH_DRIFT -> (localProgress - 0.5f) * 3.5f
            CameraMotion.ORBIT_3D -> sin(localProgress * PI * 2).toFloat() * 1.2f
            else -> 0f
        }

        val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            this.colorFilter = colorFilter
        }

        if (bitmap != null) {
            drawBitmapCover(canvas, bitmap, width, height, baseScale, tx, ty, rot, imgPaint)
        } else {
            val grad = Paint().apply {
                shader = LinearGradient(
                    0f, 0f, width.toFloat(), height.toFloat(),
                    intArrayOf(Color.parseColor("#0A0B0F"), Color.parseColor("#112233"), Color.parseColor("#1F1B12")),
                    null, Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), grad)
        }

        // Transition out in last 18% of shot
        if (localProgress > 0.82f) {
            val tr = ((localProgress - 0.82f) / 0.18f).coerceIn(0f, 1f)
            when (transitionStyle) {
                TransitionStyle.LIGHT_LEAK -> {
                    val leakPaint = Paint().apply {
                        shader = LinearGradient(
                            -width * 0.3f + tr * width * 1.3f, 0f,
                            tr * width * 1.3f, height.toFloat(),
                            intArrayOf(Color.TRANSPARENT, Color.argb((tr * 210).toInt(), 245, 158, 11), Color.TRANSPARENT),
                            null, Shader.TileMode.CLAMP
                        )
                    }
                    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), leakPaint)
                }
                TransitionStyle.CROSS_DISSOLVE, TransitionStyle.MORPH_3D -> {
                    if (nextBitmap != null) {
                        val fadePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                            this.colorFilter = colorFilter
                            alpha = (tr * 255).toInt()
                        }
                        drawBitmapCover(canvas, nextBitmap, width, height, 1.08f - tr * 0.04f, 0f, 0f, 0f, fadePaint)
                    }
                }
                TransitionStyle.WHIP_PAN -> {
                    val wipePaint = Paint().apply {
                        color = Color.argb((tr * 200).toInt(), 10, 11, 15)
                    }
                    canvas.drawRect(0f, 0f, width * tr, height.toFloat(), wipePaint)
                }
                TransitionStyle.ZOOM_WARP -> {
                    val flash = Paint().apply {
                        color = Color.argb((sin(tr * PI) * 140).toInt(), 34, 211, 238)
                    }
                    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), flash)
                }
                TransitionStyle.GLITCH_CUT -> {
                    val glitchPaint = Paint().apply {
                        color = Color.argb((tr * 180).toInt(), 251, 113, 133)
                    }
                    canvas.drawRect(0f, height * 0.28f, width.toFloat(), height * 0.34f, glitchPaint)
                    glitchPaint.color = Color.argb((tr * 180).toInt(), 34, 211, 238)
                    canvas.drawRect(0f, height * 0.64f, width.toFloat(), height * 0.70f, glitchPaint)
                }
            }
        }

        // Subtle cinema vignette for grade depth
        val vignette = Paint().apply {
            shader = LinearGradient(
                0f, height * 0.62f, 0f, height.toFloat(),
                Color.TRANSPARENT, Color.argb(185, 10, 11, 15), Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), vignette)

        // Dynamic subtitle overlay
        val text = scene.subtitleText.ifBlank { scene.narrationLine }.trim()
        if (text.isNotEmpty()) {
            drawSubtitle(canvas, width, height, text, localProgress, subtitleStyle, gradePreset)
        }
    }

    private fun drawBitmapCover(
        canvas: Canvas,
        bitmap: Bitmap,
        width: Int,
        height: Int,
        scaleBoost: Float,
        tx: Float,
        ty: Float,
        rotationDeg: Float,
        paint: Paint,
    ) {
        val baseScale = maxOf(width.toFloat() / bitmap.width, height.toFloat() / bitmap.height)
        val finalScale = baseScale * scaleBoost
        val matrix = Matrix().apply {
            postTranslate(-bitmap.width / 2f, -bitmap.height / 2f)
            postScale(finalScale, finalScale)
            postRotate(rotationDeg)
            postTranslate(width / 2f + tx, height / 2f + ty)
        }
        canvas.drawBitmap(bitmap, matrix, paint)
    }

    private fun drawSubtitle(
        canvas: Canvas,
        width: Int,
        height: Int,
        text: String,
        progress: Float,
        style: SubtitleStyle,
        gradePreset: ColorGradePreset,
    ) {
        val words = text.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty()) return
        val activeIdx = (progress * words.size).toInt().coerceIn(0, words.lastIndex)
        val fontSize = (height * 0.048f).coerceIn(28f, 112f)
        val yBase = height * 0.86f
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = fontSize
            typeface = if (style == SubtitleStyle.MINIMAL_SERIF) Typeface.SERIF else Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            setShadowLayer(fontSize * 0.25f, 0f, fontSize * 0.06f, Color.argb(210, 0, 0, 0))
        }

        val displayChunk = if (words.size > 7) {
            val start = (activeIdx / 5) * 5
            words.subList(start, minOf(words.size, start + 5))
        } else words
        val line = displayChunk.joinToString(" ")
        val lineWidth = textPaint.measureText(line)

        if (style == SubtitleStyle.BOLD_BOX || style == SubtitleStyle.MINIMAL_SERIF) {
            val padX = fontSize * 0.55f
            val padY = fontSize * 0.35f
            val rect = RectF(
                width / 2f - lineWidth / 2f - padX,
                yBase - fontSize - padY * 0.4f,
                width / 2f + lineWidth / 2f + padX,
                yBase + padY,
            )
            val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (style == SubtitleStyle.BOLD_BOX) Color.argb(225, 10, 11, 15) else Color.argb(145, 10, 11, 15)
            }
            canvas.drawRoundRect(rect, fontSize * 0.3f, fontSize * 0.3f, bg)
        }

        textPaint.color = when (style) {
            SubtitleStyle.NEON_KARAOKE -> Color.parseColor("#22D3EE")
            SubtitleStyle.KINETIC_POP -> if (gradePreset == ColorGradePreset.ANAMORPHIC_GOLD) Color.parseColor("#FBBF24") else Color.WHITE
            else -> Color.WHITE
        }
        canvas.drawText(line, width / 2f, yBase, textPaint)
    }
}
