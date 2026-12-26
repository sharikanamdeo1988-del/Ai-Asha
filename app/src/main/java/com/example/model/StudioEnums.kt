package com.example.model

import androidx.compose.ui.graphics.Color

enum class ProjectStatus(val label: String) {
    DRAFT("Draft"),
    PLANNING("Planning"),
    GENERATING("Rendering AI"),
    READY("Ready"),
    EXPORTED("Exported"),
    FAILED("Needs Retry");

    companion object {
        fun from(raw: String?): ProjectStatus =
            entries.firstOrNull { it.name == raw } ?: DRAFT
    }
}

enum class AspectRatioPreset(
    val wireValue: String,
    val label: String,
    val ratioFloat: Float,
    val w4k: Int,
    val h4k: Int,
    val w2k: Int,
    val h2k: Int,
    val w1080: Int,
    val h1080: Int,
) {
    WIDE_16_9("16:9", "16:9 Cinema", 16f / 9f, 3840, 2160, 2560, 1440, 1920, 1080),
    VERTICAL_9_16("9:16", "9:16 Reel", 9f / 16f, 2160, 3840, 1440, 2560, 1080, 1920),
    SQUARE_1_1("1:1", "1:1 Square", 1f, 2160, 2160, 1440, 1440, 1080, 1080);

    fun dimensionsFor(res: ExportResolution): Pair<Int, Int> = when (res) {
        ExportResolution.R_4K -> w4k to h4k
        ExportResolution.R_2K -> w2k to h2k
        ExportResolution.R_1080P -> w1080 to h1080
    }

    companion object {
        fun fromWire(raw: String?): AspectRatioPreset =
            entries.firstOrNull { it.wireValue == raw } ?: WIDE_16_9
    }
}

enum class ExportResolution(val wireValue: String, val label: String, val badge: String) {
    R_4K("4K", "4K Ultra HD", "3840×2160"),
    R_2K("2K", "2K QHD", "2560×1440"),
    R_1080P("1080P", "1080p Full HD", "1920×1080");

    companion object {
        fun fromWire(raw: String?): ExportResolution =
            entries.firstOrNull { it.wireValue == raw } ?: R_4K
    }
}

enum class ColorGradePreset(
    val label: String,
    val tagline: String,
    val defaultContrast: Double,
    val defaultSaturation: Double,
    val defaultWarmth: Double,
    val defaultExposure: Double,
    val tintColor: Color,
    val shadowColor: Color,
) {
    CINEMA_TEAL_AMBER(
        "Teal & Amber", "Hollywood blockbuster split-tone",
        1.18, 1.15, 0.14, 0.04,
        Color(0xFFF59E0B), Color(0xFF0891B2)
    ),
    ANAMORPHIC_GOLD(
        "Anamorphic Gold", "Warm sunset halation & rich blacks",
        1.14, 1.22, 0.34, 0.08,
        Color(0xFFFBBF24), Color(0xFF451A03)
    ),
    CYBER_NEON(
        "Cyber Neon", "Electric cyan shadows, magenta highlights",
        1.28, 1.38, -0.22, 0.02,
        Color(0xFF22D3EE), Color(0xFFDB2777)
    ),
    NORDIC_SLATE(
        "Nordic Slate", "Cool desaturated steel & crisp skin tones",
        1.08, 0.78, -0.28, 0.05,
        Color(0xFF94A3B8), Color(0xFF0F172A)
    ),
    VINTAGE_KODAK(
        "Kodak 2383", "Analog film roll warmth & lifted shadows",
        1.10, 0.96, 0.26, 0.06,
        Color(0xFFD97706), Color(0xFF1E293B)
    ),
    OBSIDIAN_MONO(
        "Obsidian Noir", "High-contrast silver gelatin monochrome",
        1.35, 0.0, 0.0, 0.02,
        Color(0xFFE2E8F0), Color(0xFF090A0D)
    );

    companion object {
        fun from(raw: String?): ColorGradePreset =
            entries.firstOrNull { it.name == raw } ?: CINEMA_TEAL_AMBER
    }
}

enum class TransitionStyle(val label: String, val tagline: String) {
    CROSS_DISSOLVE("Cross Dissolve", "Silky cinema opacity blend"),
    WHIP_PAN("Whip Pan", "High-velocity horizontal motion blur"),
    ZOOM_WARP("Zoom Warp", "3D lens punch-in beat transition"),
    GLITCH_CUT("Glitch Cut", "Chromatic RGB split strobe"),
    LIGHT_LEAK("Light Leak", "Warm anamorphic flare sweep"),
    MORPH_3D("3D Morph", "Perspective card tilt & depth flip");

    companion object {
        fun from(raw: String?): TransitionStyle =
            entries.firstOrNull { it.name == raw } ?: ZOOM_WARP
    }
}

enum class SubtitleStyle(val label: String, val tagline: String) {
    KINETIC_POP("Kinetic Pop", "Word-by-word beat-synced bounce"),
    CINEMA_LOWER("Cinema Lower", "Clean wide-tracked film subtitles"),
    NEON_KARAOKE("Neon Karaoke", "Glowing cyan active word highlight"),
    MINIMAL_SERIF("Editorial", "Refined translucent lower-third bar"),
    BOLD_BOX("Bold Caption", "High-contrast social punch box");

    companion object {
        fun from(raw: String?): SubtitleStyle =
            entries.firstOrNull { it.name == raw } ?: KINETIC_POP
    }
}

enum class MusicMood(val label: String, val defaultBpm: Int, val rootFreqHz: Double, val tagline: String) {
    CINEMATIC_PULSE("Cinematic Pulse", 118, 110.0, "Driving sub-bass & shimmering arps"),
    SYNTHWAVE_DRIVE("Synthwave Drive", 128, 130.81, "Retro analog bass & crisp claps"),
    AMBIENT_HORIZON("Ambient Horizon", 82, 98.0, "Wide lush pads & gentle heartbeat"),
    EPIC_PERCUSSION("Epic Percussion", 136, 92.5, "Trailer taiko hits & brass swells"),
    LOFI_NOCTURNE("Lo-Fi Nocturne", 90, 146.83, "Warm Rhodes chords & dusty snare"),
    TRAP_TRAILER("Trap Trailer", 142, 82.41, "808 sub drops & crisp hi-hat rolls");

    companion object {
        fun from(raw: String?): MusicMood =
            entries.firstOrNull { it.name == raw } ?: CINEMATIC_PULSE
    }
}

enum class VoiceStyle(val label: String, val geminiVoiceName: String, val tonePrompt: String) {
    NARRATOR_DEEP("Deep Narrator", "Charon", "Deep, resonant cinematic narrator with calm gravity"),
    STORYTELLER_WARM("Warm Storyteller", "Aoede", "Warm, expressive storyteller with natural pacing"),
    DOCUMENTARY_CRISP("Documentary", "Orus", "Crisp, authoritative documentary voice"),
    TRAILER_DRAMATIC("Epic Trailer", "Fenrir", "Dramatic movie trailer voice with suspenseful pauses"),
    FRIENDLY_GUIDE("Modern Creator", "Puck", "Engaging, upbeat modern creator narration");

    companion object {
        fun from(raw: String?): VoiceStyle =
            entries.firstOrNull { it.name == raw } ?: NARRATOR_DEEP
    }
}

enum class CameraMotion(val label: String) {
    DOLLY_IN("3D Dolly In"),
    ORBIT_3D("3D Orbit"),
    PAN_RIGHT("Parallax Pan"),
    CRANE_UP("Crane Reveal"),
    PARALLAX_ZOOM("Depth Zoom"),
    DUTCH_DRIFT("Dutch Drift");

    companion object {
        fun from(raw: String?): CameraMotion =
            entries.firstOrNull { it.name == raw } ?: DOLLY_IN
    }
}
