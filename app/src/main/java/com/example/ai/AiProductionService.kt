package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.model.AspectRatioPreset
import com.example.model.CameraMotion
import com.example.model.ColorGradePreset
import com.example.model.MusicMood
import com.example.model.PlannedScene
import com.example.model.ProductionPlan
import com.example.model.SubtitleStyle
import com.example.model.TransitionStyle
import com.example.model.VoiceStyle
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AiProductionService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_TIMEOUT_MS = 60_000L
private const val TTS_TIMEOUT_MS = 45_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class GeneratedAudioData(
    val bytes: ByteArray,
    val mimeType: String,
    val isWavWrapped: Boolean,
)

class AiProductionService {

    private val productionSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Short punchy cinematic video title (3-6 words)"),
            "directorNotes" to Schema.string(description = "Concise autonomous editing, pacing, lighting, and beat-sync notes"),
            "narrationScript" to Schema.string(description = "Full compelling voiceover story matching total scene duration"),
            "colorGradePreset" to Schema.enumeration(
                values = ColorGradePreset.entries.map { it.name },
                description = "Best matching color grade LUT preset"
            ),
            "colorContrast" to Schema.double(description = "Contrast multiplier between 0.9 and 1.45"),
            "colorSaturation" to Schema.double(description = "Saturation multiplier between 0.0 and 1.45"),
            "colorWarmth" to Schema.double(description = "Warmth shift between -0.45 and 0.45"),
            "colorExposure" to Schema.double(description = "Exposure shift between -0.2 and 0.25"),
            "transitionStyle" to Schema.enumeration(
                values = TransitionStyle.entries.map { it.name },
                description = "Primary transition style synced to music beats"
            ),
            "subtitleStyle" to Schema.enumeration(
                values = SubtitleStyle.entries.map { it.name },
                description = "Dynamic subtitle presentation style"
            ),
            "musicMood" to Schema.enumeration(
                values = MusicMood.entries.map { it.name },
                description = "Music mood for the beat-synced audio generator"
            ),
            "musicBpm" to Schema.integer(description = "Optimal BPM between 76 and 150"),
            "voiceStyle" to Schema.enumeration(
                values = VoiceStyle.entries.map { it.name },
                description = "Best narration voice persona"
            ),
            "scenes" to Schema.array(
                description = "4 to 5 animated 3D storyboard shots",
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Short shot title"),
                        "visualPrompt" to Schema.string(description = "Detailed 3D cinematic keyframe prompt describing camera lens, lighting, depth, and subject"),
                        "narrationLine" to Schema.string(description = "Spoken story line for this shot"),
                        "subtitleText" to Schema.string(description = "Short dynamic kinetic subtitle (3-8 words)"),
                        "cameraMotion" to Schema.enumeration(
                            values = CameraMotion.entries.map { it.name },
                            description = "3D camera motion preset"
                        ),
                        "transitionOut" to Schema.enumeration(
                            values = TransitionStyle.entries.map { it.name },
                            description = "Transition exiting this shot"
                        ),
                        "durationMs" to Schema.integer(description = "Shot duration in ms between 3000 and 7000"),
                        "colorAccentHex" to Schema.string(description = "Hex accent color like #22D3EE or #F59E0B"),
                        "beatSyncEmphasis" to Schema.double(description = "Beat pulse strength between 0.3 and 1.0"),
                    )
                )
            ),
        )
    )

    private fun planConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = productionSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryPlanModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = planConfig(ThinkingLevel.LOW),
            systemInstruction = content {
                text(
                    "You are CineForge AI, an autonomous Hollywood post-production director, editor, " +
                        "colorist, sound designer, and motion graphics supervisor. Given a user prompt " +
                        "and optional uploaded images, craft a cohesive 3D animated video storyboard " +
                        "with beat-synced pacing, exact narration script, kinetic subtitles, color grading LUT " +
                        "values, and transitions. Produce 4 rich scenes."
                )
            }
        )
    }

    private val fallbackPlanModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = planConfig(ThinkingLevel.MINIMAL),
            systemInstruction = content {
                text(
                    "You are CineForge AI, an autonomous Hollywood post-production director, editor, " +
                        "colorist, sound designer, and motion graphics supervisor. Given a user prompt " +
                        "and optional uploaded images, craft a cohesive 3D animated video storyboard " +
                        "with beat-synced pacing, exact narration script, kinetic subtitles, color grading LUT " +
                        "values, and transitions. Produce 4 rich scenes."
                )
            }
        )
    }

    private val primaryTextModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            }
        )
    }

    private val fallbackTextModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    private val ttsModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.1-flash-tts-preview",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.AUDIO)
            }
        )
    }

    private fun imageModelFor(aspectRatio: AspectRatioPreset): GenerativeModel {
        val ratio = when (aspectRatio) {
            AspectRatioPreset.WIDE_16_9 -> AspectRatio.LANDSCAPE_16x9
            AspectRatioPreset.VERTICAL_9_16 -> AspectRatio.PORTRAIT_9x16
            AspectRatioPreset.SQUARE_1_1 -> AspectRatio.SQUARE_1x1
        }
        return Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
                imageConfig = ImageConfig.builder()
                    .setAspectRatio(ratio)
                    .setImageSize(ImageSize.SIZE_1K)
                    .build()
            }
        )
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model transient failure; failing over to gemini-3.5-flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun generateProductionPlan(
        prompt: String,
        sourceBitmaps: List<Bitmap>,
        aspectRatio: AspectRatioPreset,
        preferredGrade: ColorGradePreset?,
        preferredMood: MusicMood?,
        preferredVoice: VoiceStyle?,
    ): Result<ProductionPlan> = try {
        val instruction = buildString {
            appendLine("Create a complete autonomous 3D video production plan for this prompt:")
            appendLine(prompt.trim())
            appendLine("Target aspect ratio: ${aspectRatio.wireValue}.")
            if (sourceBitmaps.isNotEmpty()) {
                appendLine("The user attached ${sourceBitmaps.size} reference image(s). Analyze their subjects, lighting, and palette so each shot seamlessly evolves them into an animated 3D story.")
            }
            preferredGrade?.let { appendLine("User prefers color grade mood: ${it.name}.") }
            preferredMood?.let { appendLine("User prefers music mood: ${it.name}.") }
            preferredVoice?.let { appendLine("User prefers narration voice: ${it.name}.") }
            appendLine("Keep subtitles punchy (3-8 words), narration cinematic and concise (~16-24 seconds total), and make each visualPrompt richly descriptive for 3D keyframe generation.")
        }

        val inputContent = content {
            text(instruction)
            sourceBitmaps.take(4).forEach { bmp -> image(bmp) }
        }

        val rawJson = runWithFallback(primaryPlanModel, fallbackPlanModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(inputContent).collect { chunk ->
                val text = chunk.text
                if (!text.isNullOrEmpty()) buffer.append(text)
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            Result.failure(IllegalStateException("AI director returned an empty production plan."))
        } else {
            Result.success(parseProductionPlan(rawJson))
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Production planning timed out", e)
        Result.failure(IllegalStateException("AI director timed out. Please try again."))
    } catch (e: Exception) {
        Log.e(TAG, "Production planning failed", e)
        Result.failure(e)
    }

    suspend fun rewriteNarrationScript(
        prompt: String,
        currentScript: String,
        voiceStyle: VoiceStyle,
    ): Result<String> = try {
        val text = runWithFallback(primaryTextModel, fallbackTextModel) { model ->
            val sb = StringBuilder()
            val req = "Rewrite this video narration script to fit a ${voiceStyle.label} tone " +
                "(${voiceStyle.tonePrompt}). Keep it around 35-55 words, cinematic, natural spoken English, " +
                "no stage directions or brackets.\nOriginal prompt: $prompt\nCurrent script: $currentScript"
            model.generateContentStream(req).collect { chunk ->
                chunk.text?.let { sb.append(it) }
            }
            sb.toString().trim()
        }
        if (text.isBlank()) Result.failure(IllegalStateException("AI returned an empty script."))
        else Result.success(text)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Narration script rewrite failed", e)
        Result.failure(e)
    }

    suspend fun generateOrTransformSceneImage(
        visualPrompt: String,
        colorGrade: ColorGradePreset,
        aspectRatio: AspectRatioPreset,
        referenceBitmap: Bitmap?,
    ): Result<Bitmap> = try {
        val model = imageModelFor(aspectRatio)
        val styledPrompt = buildString {
            if (referenceBitmap != null) {
                append("Transform this reference photo into a breathtaking photorealistic 3D cinematic film frame. ")
            } else {
                append("Create a breathtaking photorealistic 3D cinematic film frame. ")
            }
            append(visualPrompt.trim())
            append(". Color grading style: ${colorGrade.label} (${colorGrade.tagline}). ")
            append("Volumetric lighting, anamorphic depth of field, ultra-clean 3D render, no text, no subtitles, no watermarks.")
        }

        val bitmap = withTimeout(IMAGE_TIMEOUT_MS) {
            val response = if (referenceBitmap != null) {
                model.generateContent(
                    content {
                        image(referenceBitmap)
                        text(styledPrompt)
                    }
                )
            } else {
                model.generateContent(styledPrompt)
            }
            response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()?.image
        }

        if (bitmap != null) {
            Result.success(bitmap)
        } else {
            Result.failure(IllegalStateException("Image model did not return a frame."))
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Scene image generation timed out", e)
        Result.failure(IllegalStateException("3D frame generation timed out after 60s."))
    } catch (e: Exception) {
        Log.e(TAG, "Scene image generation failed", e)
        Result.failure(e)
    }

    suspend fun generateStoryVoice(
        script: String,
        voiceStyle: VoiceStyle,
    ): Result<GeneratedAudioData> = try {
        val cleanScript = script.trim()
        if (cleanScript.isBlank()) {
            return Result.failure(IllegalArgumentException("Write a narration script first."))
        }
        val audioResult = withTimeout(TTS_TIMEOUT_MS) {
            val prompt = "Read the following video narration aloud with this delivery style: " +
                "${voiceStyle.tonePrompt} (voice character: ${voiceStyle.geminiVoiceName}). " +
                "Speak naturally and expressively without reading instructions.\n\n$cleanScript"
            val response = ttsModel.generateContent(prompt)
            val part = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<InlineDataPart>()
                ?.firstOrNull()
            part?.let {
                val bytes = it.inlineData
                val mime = it.mimeType.lowercase()
                GeneratedAudioData(
                    bytes = bytes,
                    mimeType = mime,
                    isWavWrapped = mime.contains("wav") || (bytes.size >= 4 && String(bytes.copyOfRange(0, 4)) == "RIFF")
                )
            }
        }
        if (audioResult != null && audioResult.bytes.isNotEmpty()) {
            Result.success(audioResult)
        } else {
            Result.failure(IllegalStateException("TTS model did not return audio data."))
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Voice synthesis timed out", e)
        Result.failure(IllegalStateException("AI voice generation timed out. Please retry."))
    } catch (e: Exception) {
        Log.e(TAG, "Voice synthesis failed", e)
        Result.failure(e)
    }

    private fun parseProductionPlan(jsonString: String): ProductionPlan {
        val json = JSONObject(jsonString)
        val scenesJson = json.optJSONArray("scenes")
        val scenes = buildList {
            if (scenesJson != null) {
                for (i in 0 until scenesJson.length()) {
                    val obj = scenesJson.getJSONObject(i)
                    add(
                        PlannedScene(
                            title = obj.optString("title", "Shot ${i + 1}").take(120),
                            visualPrompt = obj.optString("visualPrompt", "Cinematic 3D camera sweep").take(1500),
                            narrationLine = obj.optString("narrationLine", "").take(1000),
                            subtitleText = obj.optString("subtitleText", obj.optString("title", "")).take(400),
                            cameraMotion = CameraMotion.from(obj.optString("cameraMotion")),
                            transitionOut = TransitionStyle.from(obj.optString("transitionOut")),
                            durationMs = obj.optLong("durationMs", 4500L).coerceIn(2500L, 9000L),
                            colorAccentHex = obj.optString("colorAccentHex", "#22D3EE").take(12),
                            beatSyncEmphasis = obj.optDouble("beatSyncEmphasis", 0.75).coerceIn(0.2, 1.0),
                        )
                    )
                }
            }
        }
        return ProductionPlan(
            title = json.optString("title", "Untitled AI Film").take(120),
            directorNotes = json.optString("directorNotes", "").take(2000),
            narrationScript = json.optString("narrationScript", "").take(4000),
            colorGradePreset = ColorGradePreset.from(json.optString("colorGradePreset")),
            colorContrast = json.optDouble("colorContrast", 1.15).coerceIn(0.5, 2.0),
            colorSaturation = json.optDouble("colorSaturation", 1.15).coerceIn(0.0, 2.0),
            colorWarmth = json.optDouble("colorWarmth", 0.1).coerceIn(-1.0, 1.0),
            colorExposure = json.optDouble("colorExposure", 0.04).coerceIn(-1.0, 1.0),
            transitionStyle = TransitionStyle.from(json.optString("transitionStyle")),
            subtitleStyle = SubtitleStyle.from(json.optString("subtitleStyle")),
            musicMood = MusicMood.from(json.optString("musicMood")),
            musicBpm = json.optInt("musicBpm", 120).coerceIn(60, 180),
            voiceStyle = VoiceStyle.from(json.optString("voiceStyle")),
            scenes = scenes,
        )
    }
}
