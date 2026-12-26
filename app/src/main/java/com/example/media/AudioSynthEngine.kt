package com.example.media

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Log
import com.example.model.MusicMood
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh

private const val TAG = "AudioSynthEngine"
const val AUDIO_SAMPLE_RATE = 24000

object AudioSynthEngine {

    /**
     * Generates a beat-synced stereo-like (mono 16-bit PCM WAV) cinematic music bed
     * matching the AI-selected mood, BPM, and scene beat emphasis timings.
     */
    suspend fun generateBeatSyncedMusicWav(
        context: Context,
        projectId: String,
        mood: MusicMood,
        bpm: Int,
        durationSec: Int,
        sceneBeatMarkersMs: List<Long> = emptyList(),
    ): File = withContext(Dispatchers.Default) {
        val safeBpm = bpm.coerceIn(60, 180)
        val safeSec = durationSec.coerceIn(4, 90)
        val totalSamples = AUDIO_SAMPLE_RATE * safeSec
        val beatSec = 60.0 / safeBpm.toDouble()
        val samples = ShortArray(totalSamples)

        // Musical minor scale ratios relative to root
        val scale = when (mood) {
            MusicMood.SYNTHWAVE_DRIVE -> doubleArrayOf(1.0, 1.189, 1.335, 1.498, 1.782)
            MusicMood.EPIC_PERCUSSION -> doubleArrayOf(1.0, 1.122, 1.189, 1.498, 1.587)
            MusicMood.LOFI_NOCTURNE -> doubleArrayOf(1.0, 1.26, 1.498, 1.888, 2.0)
            MusicMood.TRAP_TRAILER -> doubleArrayOf(1.0, 1.059, 1.335, 1.498, 1.587)
            MusicMood.AMBIENT_HORIZON -> doubleArrayOf(1.0, 1.26, 1.498, 1.682, 2.0)
            MusicMood.CINEMATIC_PULSE -> doubleArrayOf(1.0, 1.189, 1.498, 1.682, 2.0)
        }
        val chordProgression = doubleArrayOf(1.0, 0.7937, 0.8909, 0.6674) // i - VI - VII - iv feel
        val root = mood.rootFreqHz
        val markerSecSet = sceneBeatMarkersMs.map { it / 1000.0 }

        var rng = 42197L
        fun noise(): Double {
            rng = (rng * 1103515245L + 12345L) and 0x7fffffffL
            return (rng.toDouble() / 0x3fffffffL) - 1.0
        }

        for (i in 0 until totalSamples) {
            val t = i.toDouble() / AUDIO_SAMPLE_RATE
            val beatIndex = (t / beatSec).toInt()
            val beatPhase = (t % beatSec) / beatSec
            val beatLocalSec = t % beatSec
            val barIndex = beatIndex / 4
            val chordMult = chordProgression[barIndex % chordProgression.size]
            val chordRoot = root * chordMult

            // 1. Sub Kick / Heartbeat synced strictly to beat grid
            val kickEvery = when (mood) {
                MusicMood.AMBIENT_HORIZON -> beatIndex % 2 == 0
                MusicMood.EPIC_PERCUSSION -> true
                else -> true
            }
            var kick = 0.0
            if (kickEvery && beatLocalSec < 0.28) {
                val pitchEnv = 145.0 * exp(-beatLocalSec * 24.0) + 42.0
                val ampEnv = exp(-beatLocalSec * (if (mood == MusicMood.TRAP_TRAILER) 10.0 else 15.0))
                kick = sin(2.0 * PI * pitchEnv * beatLocalSec) * ampEnv * when (mood) {
                    MusicMood.AMBIENT_HORIZON -> 0.30
                    MusicMood.LOFI_NOCTURNE -> 0.36
                    else -> 0.52
                }
            }

            // 2. Snare / Clap on backbeat (beats 1 & 3)
            var snare = 0.0
            if ((beatIndex % 2 == 1) && beatLocalSec < 0.14 && mood != MusicMood.AMBIENT_HORIZON) {
                val env = exp(-beatLocalSec * 30.0)
                val tone = sin(2.0 * PI * 195.0 * beatLocalSec) * 0.25
                snare = (noise() * 0.55 + tone) * env * 0.28
            }

            // 3. Hi-hat pulse on 8th / 16th subdivisions
            val hatSub = if (mood == MusicMood.TRAP_TRAILER || mood == MusicMood.SYNTHWAVE_DRIVE) 4.0 else 2.0
            val hatLocal = (t * hatSub / beatSec) % 1.0
            val hat = if (mood != MusicMood.AMBIENT_HORIZON) {
                noise() * exp(-hatLocal * 28.0) * 0.075
            } else 0.0

            // 4. Warm harmonic pad chord bed
            val padAmp = if (mood == MusicMood.AMBIENT_HORIZON) 0.20 else 0.13
            val pad = (
                sin(2.0 * PI * chordRoot * t) * 0.55 +
                    sin(2.0 * PI * chordRoot * 1.498 * t) * 0.30 +
                    sin(2.0 * PI * chordRoot * 2.0 * t + sin(2.0 * PI * 0.25 * t) * 0.4) * 0.20
                ) * padAmp * (0.75 + 0.25 * sin(2.0 * PI * (beatIndex / 4.0) * 0.25))

            // 5. Arpeggio melody synced to eighth notes
            val eighthIdx = (t * 2.0 / beatSec).toInt()
            val eighthLocal = (t * 2.0 / beatSec) % 1.0
            val arpNote = chordRoot * 2.0 * scale[(eighthIdx + barIndex) % scale.size]
            val arpEnv = exp(-eighthLocal * (if (mood == MusicMood.AMBIENT_HORIZON) 3.0 else 6.5))
            val arpGain = when (mood) {
                MusicMood.EPIC_PERCUSSION -> 0.14
                MusicMood.LOFI_NOCTURNE -> 0.10
                else -> 0.16
            }
            val arp = (
                sin(2.0 * PI * arpNote * t) +
                    0.25 * sin(2.0 * PI * arpNote * 2.0 * t)
                ) * arpEnv * arpGain

            // 6. Scene-transition cinematic riser / impact chime
            var transitionImpact = 0.0
            for (marker in markerSecSet) {
                val delta = t - marker
                if (delta in 0.0..0.65) {
                    val impactEnv = exp(-delta * 6.5)
                    transitionImpact += (
                        sin(2.0 * PI * 68.0 * delta) * 0.45 +
                            sin(2.0 * PI * 523.25 * delta) * 0.12
                        ) * impactEnv
                }
            }

            // Master fade-in & fade-out + soft saturation limiter
            val fadeIn = (t / 0.8).coerceIn(0.0, 1.0)
            val fadeOut = ((safeSec - t) / 1.5).coerceIn(0.0, 1.0)
            val duck = 1.0 - (0.12 * (1.0 - beatPhase))
            val mixed = tanh((kick + snare + hat + (pad + arp) * duck + transitionImpact) * 1.15) * fadeIn * fadeOut
            samples[i] = (mixed * 29000.0).toInt().coerceIn(-32767, 32767).toShort()
        }

        val outFile = File(MediaFileHelper.projectDir(context, projectId), "music_bed_${mood.name.lowercase()}_${safeBpm}bpm.wav")
        writePcm16Wav(outFile, samples, AUDIO_SAMPLE_RATE, channels = 1)
        outFile
    }

    /**
     * Wraps raw PCM16 mono bytes returned by Gemini TTS into a playable RIFF WAV file.
     */
    suspend fun savePcmToWav(
        context: Context,
        projectId: String,
        pcmBytes: ByteArray,
        sampleRate: Int = AUDIO_SAMPLE_RATE,
        fileName: String = "story_voice.wav",
    ): File = withContext(Dispatchers.IO) {
        val outFile = File(MediaFileHelper.projectDir(context, projectId), fileName)
        FileOutputStream(outFile).use { fos ->
            fos.write(wavHeader(pcmBytes.size, sampleRate, channels = 1, bitsPerSample = 16))
            fos.write(pcmBytes)
        }
        outFile
    }

    /**
     * Mixes voice WAV (foreground) with beat-synced music WAV (ducked background)
     * into one combined PCM16 WAV file suitable for MediaCodec AAC encoding.
     */
    suspend fun mixVoiceAndMusicWav(
        voiceFile: File?,
        musicFile: File?,
        outputFile: File,
        musicVolume: Float = 0.34f,
        voiceVolume: Float = 1.0f,
    ): File? = withContext(Dispatchers.Default) {
        val vPcm = voiceFile?.takeIf { it.exists() }?.let { readWavPcm16(it) }
        val mPcm = musicFile?.takeIf { it.exists() }?.let { readWavPcm16(it) }
        if (vPcm == null && mPcm == null) return@withContext null

        val targetLen = maxOf(vPcm?.size ?: 0, mPcm?.size ?: 0)
        val out = ShortArray(targetLen)
        for (i in 0 until targetLen) {
            val v = if (vPcm != null && i < vPcm.size) (vPcm[i] / 32768.0) * voiceVolume else 0.0
            val m = if (mPcm != null && mPcm.isNotEmpty()) (mPcm[i % mPcm.size] / 32768.0) * musicVolume else 0.0
            // Subtle auto-duck music while narrator speaks
            val duck = if (abs(v) > 0.03) 0.55 else 1.0
            val sum = tanh((v + m * duck) * 1.1)
            out[i] = (sum * 31000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        writePcm16Wav(outputFile, out, AUDIO_SAMPLE_RATE, channels = 1)
        outputFile
    }

    fun readWavPcm16(file: File): ShortArray? {
        return try {
            val bytes = file.readBytes()
            if (bytes.size <= 44) return null
            val pcmLen = bytes.size - 44
            val count = pcmLen / 2
            val buf = ByteBuffer.wrap(bytes, 44, count * 2).order(ByteOrder.LITTLE_ENDIAN)
            ShortArray(count) { buf.short }
        } catch (e: Exception) {
            Log.e(TAG, "Failed reading WAV file ${file.name}", e)
            null
        }
    }

    private fun writePcm16Wav(file: File, samples: ShortArray, sampleRate: Int, channels: Int) {
        val dataBytes = ByteArray(samples.size * 2)
        val bb = ByteBuffer.wrap(dataBytes).order(ByteOrder.LITTLE_ENDIAN)
        for (s in samples) bb.putShort(s)
        FileOutputStream(file).use { fos ->
            fos.write(wavHeader(dataBytes.size, sampleRate, channels, bitsPerSample = 16))
            fos.write(dataBytes)
        }
    }

    private fun wavHeader(
        pcmDataSize: Int,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int,
    ): ByteArray {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val chunkSize = 36 + pcmDataSize
        return ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(chunkSize)
            put("WAVE".toByteArray())
            put("fmt ".toByteArray())
            putInt(16) // PCM subchunk size
            putShort(1.toShort()) // AudioFormat PCM
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign.toShort())
            putShort(bitsPerSample.toShort())
            put("data".toByteArray())
            putInt(pcmDataSize)
        }.array()
    }

    /** Computes normalized waveform envelope bars for UI visualization. */
    fun extractWaveformBars(file: File?, barCount: Int = 48): List<Float> {
        if (file == null || !file.exists()) return emptyList()
        val samples = readWavPcm16(file) ?: return emptyList()
        if (samples.isEmpty()) return emptyList()
        val chunk = (samples.size / barCount).coerceAtLeast(1)
        val raw = (0 until barCount).map { idx ->
            val start = idx * chunk
            val end = minOf(samples.size, start + chunk)
            var peak = 0
            for (i in start until end) {
                val a = abs(samples[i].toInt())
                if (a > peak) peak = a
            }
            peak.toFloat()
        }
        val maxPeak = raw.maxOrNull()?.coerceAtLeast(1f) ?: 1f
        return raw.map { (it / maxPeak).coerceIn(0.08f, 1f) }
    }

    fun playWavFile(file: File, onComplete: () -> Unit): MediaPlayer? {
        return try {
            MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(file.absolutePath)
                setOnCompletionListener { onComplete() }
                setOnErrorListener { _, _, _ ->
                    onComplete()
                    true
                }
                prepare()
                start()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed playing WAV file", e)
            onComplete()
            null
        }
    }
}
