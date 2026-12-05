package io.github.aahh.mediamanager2.tv.settings

import android.content.SharedPreferences
import io.github.aahh.mediamanager2.tv.api.QualityStep

/** Where [PlaybackPreferences] keeps its text values; tests pass a map. */
interface PreferenceStore {
    fun read(key: String): String?
    fun write(key: String, value: String)
}

class SharedPreferenceStore(private val preferences: SharedPreferences) : PreferenceStore {
    override fun read(key: String): String? = preferences.getString(key, null)
    override fun write(key: String, value: String) {
        preferences.edit().putString(key, value).apply()
    }
}

data class SubtitleSize(val label: String, val scale: Float)

val SUBTITLE_SIZES = listOf(
    SubtitleSize("Tiny", 0.5f),
    SubtitleSize("Small", 0.75f),
    SubtitleSize("Normal", 1f),
    SubtitleSize("Large", 1.25f),
    SubtitleSize("Huge", 2f),
)

data class PlaybackLanguage(val code: String, val label: String)

val PLAYBACK_LANGUAGES = listOf(
    PlaybackLanguage("en", "English"),
    PlaybackLanguage("zh", "Chinese"),
    PlaybackLanguage("fr", "French"),
    PlaybackLanguage("de", "German"),
    PlaybackLanguage("it", "Italian"),
    PlaybackLanguage("ja", "Japanese"),
    PlaybackLanguage("ko", "Korean"),
    PlaybackLanguage("pt", "Portuguese"),
    PlaybackLanguage("es", "Spanish"),
)

/** The desktop player's quality steps (`src/server/playback.ts`), lowest first. */
val QUALITY_STEPS: List<QualityStep> = listOf(
    QualityStep(2, 720, 320),
    QualityStep(3, 1500, 480),
    QualityStep(4, 2000, 720),
    QualityStep(5, 3000, 720),
    QualityStep(6, 4000, 720),
    QualityStep(7, 8000, 1080),
    QualityStep(8, 10000, 1080),
    QualityStep(9, 12000, 1080),
    QualityStep(10, 20000, 1080),
)

/** The size in [SUBTITLE_SIZES] nearest to Android's caption scale; on a tie the smaller. */
fun nearestSubtitleScale(captionScale: Float): Float =
    SUBTITLE_SIZES.minWith(compareBy<SubtitleSize> { kotlin.math.abs(it.scale - captionScale) }.thenBy { it.scale }).scale

/** "Original", or a step as "720p · 2 Mbps" / "320p · 720 kbps". */
fun qualityLabel(kbps: Int?): String {
    if (kbps == null) return "Original"
    val height = QUALITY_STEPS.firstOrNull { it.kbps == kbps }?.height
    val rate = if (kbps >= 1000) {
        val mbps = kbps / 1000.0
        "${if (mbps % 1.0 == 0.0) mbps.toInt().toString() else mbps.toString()} Mbps"
    } else {
        "$kbps kbps"
    }
    return "${height}p · $rate"
}

/**
 * The TV's playback settings: subtitle size, audio language, subtitle language and default quality. They stay on the TV
 * and are never written to Plex. The player reads them at each start once it is built.
 */
class PlaybackPreferences(private val store: PreferenceStore, private val captionScale: () -> Float) {
    val captionSubtitleScale: Float get() = nearestSubtitleScale(captionScale())

    var subtitleScale: Float
        get() = store.read(KEY_SUBTITLE_SCALE)?.toFloatOrNull()?.takeIf { s -> SUBTITLE_SIZES.any { it.scale == s } } ?: captionSubtitleScale
        set(value) = store.write(KEY_SUBTITLE_SCALE, value.toString())

    var audioLanguage: String
        get() = store.read(KEY_AUDIO_LANGUAGE)?.takeIf(::isLanguage) ?: "en"
        set(value) = store.write(KEY_AUDIO_LANGUAGE, value)

    /** null is Off. */
    var subtitleLanguage: String?
        get() = store.read(KEY_SUBTITLE_LANGUAGE)?.takeIf(::isLanguage)
        set(value) = store.write(KEY_SUBTITLE_LANGUAGE, value ?: OFF)

    /** null is Original. */
    var maxVideoKbps: Int?
        get() = store.read(KEY_MAX_VIDEO_KBPS)?.toIntOrNull()?.takeIf { k -> QUALITY_STEPS.any { it.kbps == k } }
        set(value) = store.write(KEY_MAX_VIDEO_KBPS, value?.toString() ?: ORIGINAL)

    private fun isLanguage(code: String) = PLAYBACK_LANGUAGES.any { it.code == code }

    private companion object {
        const val KEY_SUBTITLE_SCALE = "subtitle_scale"
        const val KEY_AUDIO_LANGUAGE = "audio_language"
        const val KEY_SUBTITLE_LANGUAGE = "subtitle_language"
        const val KEY_MAX_VIDEO_KBPS = "max_video_kbps"
        const val OFF = "off"
        const val ORIGINAL = "original"
    }
}
