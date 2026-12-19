package io.github.aahh.mediamanager2.tv.ui.title

import io.github.aahh.mediamanager2.tv.api.AddOptions
import io.github.aahh.mediamanager2.tv.api.Added
import io.github.aahh.mediamanager2.tv.api.ApiResult
import io.github.aahh.mediamanager2.tv.api.LastChoice
import io.github.aahh.mediamanager2.tv.api.QualityProfile
import io.github.aahh.mediamanager2.tv.api.RootFolder
import io.github.aahh.mediamanager2.tv.api.ShowPreview
import io.github.aahh.mediamanager2.tv.api.TitleLinks
import io.github.aahh.mediamanager2.tv.api.Airing
import io.github.aahh.mediamanager2.tv.api.AiringSeason
import io.github.aahh.mediamanager2.tv.api.CollectionSize
import io.github.aahh.mediamanager2.tv.api.FilmPreview
import io.github.aahh.mediamanager2.tv.api.ReleaseDates
import java.io.IOException
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private val hd = QualityProfile(1, "HD-1080p")
private val uhd = QualityProfile(2, "Ultra-HD")
private val options = AddOptions(listOf(hd, uhd), listOf(RootFolder("/tv"), RootFolder("/tv2")))

class AddModelTest {
    // The add keeps the last add's profile and folder only while the service still lists them; ignoring lastChoice, or
    // sending a profile or folder the service no longer has, turns this red.
    @Test
    fun defaultsTakeTheLastChoiceWhenStillListed() {
        val remembered = options.copy(lastChoice = LastChoice(2, "/tv2"))
        assertEquals(2, defaultSeriesChoices(remembered).qualityProfileId)
        assertEquals("/tv2", defaultMovieChoices(remembered).rootFolderPath)
        val stale = options.copy(lastChoice = LastChoice(9, "/gone"))
        assertEquals(1, defaultSeriesChoices(stale).qualityProfileId)
        assertEquals("/tv", defaultMovieChoices(stale).rootFolderPath)
        assertEquals("all", defaultSeriesChoices(options).monitor)
        assertEquals("movieOnly", defaultMovieChoices(options).monitor)
    }

    // OK on the profile button steps through every profile and back to the first; stopping at the last turns this red.
    @Test
    fun nextProfileWraps() {
        assertEquals(uhd, nextProfile(options, 1))
        assertEquals(hd, nextProfile(options, 2))
    }

    // Each failure code gets the web’s words, a 409 shows Sonarr or Radarr’s own reason, and only a 404 or a missing id
    // reads as a show TheTVDB lacks; swapping a code’s words, hiding a reason behind the fallback, or offering a retry
    // after a lost add reply without the may-have-gone-through warning, turns this red.
    @Test
    fun problemsAreWordedPerCode() {
        assertNull(optionsProblem("Sonarr", ApiResult.Ok(200, options)))
        assertEquals("Sonarr has no quality profile. Create one in Sonarr to add shows.", optionsProblem("Sonarr", ApiResult.Ok(200, options.copy(qualityProfiles = emptyList()))))
        assertEquals("Radarr has no root folder. Add one in Radarr to add movies.", optionsProblem("Radarr", ApiResult.Ok(200, options.copy(rootFolders = emptyList()))))
        assertEquals("Sonarr isn’t connected. Add it in Settings.", optionsProblem("Sonarr", ApiResult.Error(503, "not_configured")))
        assertEquals("Couldn’t load Sonarr’s quality profiles and root folders.", optionsProblem("Sonarr", ApiResult.Failed(IOException())))

        assertNull(addProblem("Radarr", ApiResult.Ok(201, Added(5))))
        assertEquals("Already in Radarr.", addProblem("Radarr", ApiResult.Error(409, "refused", "Already in Radarr.")))
        assertEquals("Radarr didn’t add it.", addProblem("Radarr", ApiResult.Error(409, "refused")))
        assertEquals("Sonarr refused the API key. Check the key in Settings.", addProblem("Sonarr", ApiResult.Error(502, "rejected")))
        assertEquals("Sonarr didn’t answer. Check it’s running, then try again.", addProblem("Sonarr", ApiResult.Error(502, "unreachable")))
        assertEquals("Lost contact with Media Manager. The add may have gone through, so check the library before trying again.", addProblem("Sonarr", ApiResult.Failed(IOException())))

        assertNull(lookupProblem(ApiResult.Ok(200, ShowPreview(TitleLinks(tvdbId = 121361)))))
        assertEquals("Couldn’t find this show on TheTVDB.", lookupProblem(ApiResult.Ok(200, ShowPreview())))
        assertEquals("Couldn’t find this show on TheTVDB.", lookupProblem(ApiResult.Error(404, "not_found")))
        assertEquals("Sonarr isn’t connected. Add it in Settings.", lookupProblem(ApiResult.Error(503, "not_configured")))
        assertEquals("TMDB isn’t set up for the show preview.", lookupProblem(ApiResult.Error(503, "not_configured", "TMDB isn’t set up for the show preview.")))
    }

    // Offering "entire collection" for a film outside a collection, or offering "specific seasons", turns this red.
    @Test
    fun theTvOffersTheWebsMonitorWords() {
        assertEquals(
            listOf("all" to "all episodes", "future" to "future episodes", "lastSeason" to "newest season", "none" to "no episodes"),
            monitorChoices(tv = true, inCollection = false),
        )
        assertEquals(
            listOf("movieOnly" to "just the movie", "movieAndCollection" to "entire collection", "none" to "nothing"),
            monitorChoices(tv = false, inCollection = true),
        )
        assertEquals(listOf("movieOnly" to "just the movie", "none" to "nothing"), monitorChoices(tv = false, inCollection = false))
    }

    // A monitor choice getting another choice's sentence, or a count losing its singular, turns this red.
    @Test
    fun whatHappensSaysWhatTheSearchCovers() {
        val today = LocalDate.of(2026, 12, 4)
        fun film(monitor: String, film: FilmPreview?, collection: CollectionSize? = null) = whatHappens(false, monitor, film, null, collection, today)
        fun show(monitor: String, airing: Airing?) = whatHappens(true, monitor, null, airing, null, today)
        val seasons = Airing(listOf(AiringSeason(0, 4), AiringSeason(1, 8), AiringSeason(2, 4), AiringSeason(3, 6)), "2026-12-10")
        val fresh = Airing(listOf(AiringSeason(1, 0)), "2027-03-06")
        val single = Airing(listOf(AiringSeason(1, 1)))

        assertEquals("adds it without searching.", film("none", FilmPreview(status = "released")))
        assertEquals("starts searching as soon as you add it.", film("movieOnly", FilmPreview(releaseDates = ReleaseDates(digital = "2026-11-02"))))
        assertEquals("starts searching as soon as you add it.", film("movieOnly", FilmPreview(status = "released")))
        assertEquals("searches once it is out at home, 14 Jan 2027.", film("movieOnly", FilmPreview(releaseDates = ReleaseDates("2026-11-20", "2027-01-14"))))
        assertEquals("searches once it is out at home.", film("movieOnly", FilmPreview(status = "inCinemas")))
        assertEquals("searches once it is out at home.", film("movieOnly", null))
        assertEquals("searches up to 3 films once each is out at home.", film("movieAndCollection", null, CollectionSize(3)))
        assertEquals("searches up to 1 film once each is out at home.", film("movieAndCollection", null, CollectionSize(1)))
        assertEquals("searches the collection’s films once each is out at home.", film("movieAndCollection", null))

        assertEquals("adds it without searching.", show("none", seasons))
        assertEquals("searches the aired episodes now, then each new one as it airs.", show("all", null))
        assertEquals("searches from 6 Mar 2027; nothing has aired yet.", show("all", fresh))
        assertEquals("searches once the first episode airs; nothing has aired yet.", show("all", Airing(listOf(AiringSeason(1, 0)))))
        assertEquals("searches the 18 aired episodes now, then each new one as it airs.", show("all", seasons))
        assertEquals("searches the 1 aired episode now, then each new one as it airs.", show("all", single))
        assertEquals("skips the aired episodes and searches each new one as it airs.", show("future", null))
        assertEquals("searches each new episode as it airs.", show("future", fresh))
        assertEquals("skips the 18 aired episodes and searches each new one as it airs.", show("future", seasons))
        assertEquals("skips the 1 aired episode and searches each new one as it airs.", show("future", single))
        assertEquals("searches the newest season’s aired episodes now, then the rest as they air.", show("lastSeason", null))
        assertEquals("searches season 1 as its episodes air.", show("lastSeason", fresh))
        assertEquals("searches season 3’s 6 aired episodes now, then the rest as they air.", show("lastSeason", seasons))
        assertEquals("searches season 1’s 1 aired episode now, then the rest as they air.", show("lastSeason", single))
    }
}
