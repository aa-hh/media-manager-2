package io.github.aahh.mediamanager2.tv.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaybackPreferencesTest {
    private class MapStore : PreferenceStore {
        val values = mutableMapOf<String, String>()
        override fun read(key: String): String? = values[key]
        override fun write(key: String, value: String) {
            values[key] = value
        }
    }

    // Changing a default, or picking the larger size on a tie in nearestSubtitleScale, turns this red.
    @Test
    fun emptyStoreGivesDefaultsAndFollowsTheCaptionScale() {
        val empty = PlaybackPreferences(MapStore()) { 1f }
        assertEquals("en", empty.audioLanguage)
        assertNull(empty.subtitleLanguage)
        assertNull(empty.maxVideoKbps)
        val table = listOf(0.25f to 0.5f, 0.5f to 0.5f, 1.0f to 1.0f, 1.5f to 1.25f, 2.0f to 2.0f, 0.625f to 0.5f)
        for ((caption, expected) in table) {
            assertEquals("caption $caption", expected, PlaybackPreferences(MapStore()) { caption }.subtitleScale, 0f)
        }
    }

    // Reading the caption scale before the saved subtitle scale turns this red.
    @Test
    fun savedSubtitleScaleBeatsTheCaptionScale() {
        val store = MapStore()
        PlaybackPreferences(store) { 1f }.subtitleScale = 2f
        assertEquals(2f, PlaybackPreferences(store) { 0.5f }.subtitleScale, 0f)
    }

    // Writing a value under a different key than it is read from, or storing Off or Original in a form the getter does
    // not read back as null, turns this red.
    @Test
    fun choicesSurviveARestart() {
        val store = MapStore()
        val first = PlaybackPreferences(store) { 1f }
        first.subtitleScale = 0.75f
        first.audioLanguage = "ja"
        first.subtitleLanguage = "fr"
        first.maxVideoKbps = 4000
        val second = PlaybackPreferences(store) { 1f }
        assertEquals(0.75f, second.subtitleScale, 0f)
        assertEquals("ja", second.audioLanguage)
        assertEquals("fr", second.subtitleLanguage)
        assertEquals(4000, second.maxVideoKbps)
        first.subtitleLanguage = null
        first.maxVideoKbps = null
        val third = PlaybackPreferences(store) { 1f }
        assertNull(third.subtitleLanguage)
        assertNull(third.maxVideoKbps)
    }

    // Returning a stored value without checking it against the sizes, languages or quality steps turns this red.
    @Test
    fun invalidStoredValuesReadAsDefaults() {
        for ((scale, language, kbps) in listOf(Triple("3", "xx", "999"), Triple("junk", "junk", "junk"))) {
            val store = MapStore()
            store.values["subtitle_scale"] = scale
            store.values["audio_language"] = language
            store.values["subtitle_language"] = language
            store.values["max_video_kbps"] = kbps
            val preferences = PlaybackPreferences(store) { 1.25f }
            assertEquals(1.25f, preferences.subtitleScale, 0f)
            assertEquals("en", preferences.audioLanguage)
            assertNull(preferences.subtitleLanguage)
            assertNull(preferences.maxVideoKbps)
        }
    }

    // Printing "2.0 Mbps", switching to Mbps below 1000 kbps or taking the height from the wrong step turns this red.
    @Test
    fun qualityLabels() {
        assertEquals("Original", qualityLabel(null))
        assertEquals("320p · 720 kbps", qualityLabel(720))
        assertEquals("480p · 1.5 Mbps", qualityLabel(1500))
        assertEquals("720p · 2 Mbps", qualityLabel(2000))
        assertEquals("1080p · 20 Mbps", qualityLabel(20000))
    }
}
