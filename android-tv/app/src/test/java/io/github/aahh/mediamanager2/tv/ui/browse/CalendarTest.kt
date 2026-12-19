package io.github.aahh.mediamanager2.tv.ui.browse

import io.github.aahh.mediamanager2.tv.api.ApiResult
import io.github.aahh.mediamanager2.tv.api.CalendarEntry
import io.github.aahh.mediamanager2.tv.api.CalendarOutcome
import io.github.aahh.mediamanager2.tv.api.CalendarReply
import io.github.aahh.mediamanager2.tv.api.CalendarServices
import io.github.aahh.mediamanager2.tv.ui.components.CardTag
import io.github.aahh.mediamanager2.tv.ui.components.TagTone
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class CalendarTest {
    // Berlin is one hour ahead of UTC in December; 4 Dec 2026 is a Friday.
    private val zone = ZoneId.of("Europe/Berlin")
    private val today = LocalDate.of(2026, 12, 4)
    private val now = Instant.parse("2026-12-04T19:30:00Z")
    private var nextId = 1000

    private fun episode(
        series: Int,
        at: String,
        id: Int = nextId++,
        season: Int = 3,
        number: Int = 1,
        title: String? = null,
        seriesTitle: String? = null,
        hasFile: Boolean = false,
        monitored: Boolean = true,
        finale: String? = null,
    ) = CalendarEntry(
        kind = "episode", id = id, at = at, seriesId = series, seriesTitle = seriesTitle, seasonNumber = season,
        episodeNumber = number, title = title, hasFile = hasFile, monitored = monitored, finaleType = finale,
    )

    private fun film(
        id: Int,
        release: String,
        at: String,
        year: Int? = 2026,
        hasFile: Boolean = false,
        available: Boolean = false,
        monitored: Boolean = true,
    ) = CalendarEntry(kind = "movie", id = id, at = at, title = "F$id", year = year, release = release, hasFile = hasFile, monitored = monitored, isAvailable = available)

    // The one card these entries make.
    private fun card(vararg entries: CalendarEntry) = calendarRows(entries.toList(), today, zone).flatMap { it.cards }.single()

    private fun tag(card: CalendarCard, downloads: Map<String, Int?> = emptyMap(), at: Instant = now) =
        calendarTag(card, calendarStatus(card, downloads, at), downloads, zone)

    private fun whenLine(card: CalendarCard, downloads: Map<String, Int?> = emptyMap(), at: Instant = now) =
        calendarWhen(card, calendarStatus(card, downloads, at), today, at, zone)

    private fun weekEntries() = listOf(
        episode(12, "2026-11-26T22:00:00Z"),
        episode(12, "2026-11-26T23:30:00Z"),
        episode(7, "2026-12-01T20:00:00Z"),
        film(5, "cinema", "2026-12-02T00:00:00Z"),
        episode(10, "2026-12-03T23:30:00Z"),
        film(3, "digital", "2026-12-04T00:00:00Z"),
        episode(7, "2026-12-04T20:00:00Z", number = 2, title = "The Crossing", seriesTitle = "Northbound"),
        episode(7, "2026-12-05T20:00:00Z", id = 104, number = 3),
        episode(7, "2026-12-05T20:30:00Z", id = 105, number = 4),
        film(4, "physical", "2026-12-08T00:00:00Z"),
        episode(12, "2026-12-24T20:00:00Z"),
        episode(12, "2026-12-24T23:30:00Z"),
    )

    // Red when days are cut in UTC instead of the TV's zone, the range or the past row's order changes, a show's
    // episodes on one day stop sharing a card, or the two windows change or one exceeds the server's 45 days.
    @Test
    fun entriesBecomeOneRowPerDayWithThePastWeekFirst() {
        assertEquals(
            listOf(
                Instant.parse("2026-11-26T23:00:00Z") to Instant.parse("2026-12-17T23:00:00Z"),
                Instant.parse("2026-12-17T23:00:00Z") to Instant.parse("2027-01-18T23:00:00Z"),
            ),
            calendarWindows(today, zone),
        )
        val rows = calendarRows(weekEntries(), today, zone)
        assertEquals(listOf("past", "day:2026-12-04", "day:2026-12-05", "day:2026-12-08", "later"), rows.map { it.key })
        assertEquals(listOf("2026-12-02/radarr:5/cinema", "2026-12-01/sonarr:7", "2026-11-27/sonarr:12"), rows[0].cards.map { it.key })
        assertEquals(listOf("2026-12-04/sonarr:10", "2026-12-04/radarr:3/digital", "2026-12-04/sonarr:7"), rows[1].cards.map { it.key })
        assertEquals(listOf("2026-12-05/sonarr:7"), rows[2].cards.map { it.key })
        assertEquals(listOf(104, 105), rows[2].cards.single().entries.map { it.id })
        assertEquals(listOf("2026-12-24/sonarr:12", "2026-12-25/sonarr:12"), rows.last().cards.map { it.key })
    }

    // Red when day 13 moves into Later, day 14 gets its own row, or the 45-day end moves.
    @Test
    fun laterHoldsDays14To45() {
        val rows = calendarRows(
            listOf(
                episode(21, "2026-12-17T20:00:00Z"),
                episode(22, "2026-12-18T20:00:00Z"),
                episode(23, "2027-01-18T20:00:00Z"),
                episode(24, "2027-01-19T20:00:00Z"),
            ),
            today,
            zone,
        )
        assertEquals(listOf("day:2026-12-17", "later"), rows.map { it.key })
        assertEquals(listOf("2026-12-18/sonarr:22", "2027-01-18/sonarr:23"), rows[1].cards.map { it.key })
        assertEquals("18 Dec to 18 Jan", calendarLaterDates(today))
    }

    // Red when a Later card shows the air time, or a film in Later loses its kind.
    @Test
    fun aLaterCardShowsItsDate() {
        fun laterTag(card: CalendarCard) = calendarTag(card, calendarStatus(card, emptyMap(), now), emptyMap(), zone, later = true)
        assertEquals(CardTag("22 Dec"), laterTag(card(episode(7, "2026-12-22T20:00:00Z"))))
        assertEquals(CardTag("Cinemas"), laterTag(card(film(1, "cinema", "2026-12-22T00:00:00Z"))))
        assertEquals(CardTag("Here", tick = true), laterTag(card(episode(7, "2026-12-01T20:00:00Z", hasFile = true))))
    }

    // Red when the order of the five rules changes, a cinema date reads missing, or a second tag rule is added.
    @Test
    fun aCardCarriesOneTagByPriority() {
        val aired = episode(7, "2026-12-01T20:00:00Z", id = 201)
        assertEquals(CardTag("Missing", TagTone.Red), tag(card(aired)))
        assertEquals(CardTag("62%", TagTone.Lime), tag(card(aired), mapOf("episode:201" to 62)))
        assertEquals(CardTag("0%", TagTone.Lime), tag(card(aired), mapOf("episode:201" to null)))
        assertEquals(CardTag("62%", TagTone.Lime), tag(card(aired.copy(hasFile = true)), mapOf("episode:201" to 62)))
        assertEquals(CardTag("Here", tick = true), tag(card(aired.copy(hasFile = true))))
        assertEquals(CardTag("Not monitored"), tag(card(episode(7, "2026-12-06T20:00:00Z", monitored = false))))
        assertEquals(CardTag("21:00"), tag(card(episode(7, "2026-12-04T20:00:00Z"))))
        assertEquals(CardTag("Cinemas"), tag(card(film(1, "cinema", "2026-12-08T00:00:00Z"))))
        assertEquals(CardTag("Digital"), tag(card(film(1, "digital", "2026-12-08T00:00:00Z"))))
        assertEquals(CardTag("Disc"), tag(card(film(1, "physical", "2026-12-08T00:00:00Z"))))
        assertEquals(CardTag("Cinemas"), tag(card(film(1, "cinema", "2026-12-02T00:00:00Z", available = true))))
        assertEquals(CardTag("Missing", TagTone.Red), tag(card(film(1, "digital", "2026-12-02T00:00:00Z", available = true))))
        assertEquals(CardTag("Digital"), tag(card(film(1, "digital", "2026-12-02T00:00:00Z"))))

        val first = episode(9, "2026-12-01T20:00:00Z", id = 301, number = 1, hasFile = true)
        val second = episode(9, "2026-12-01T21:00:00Z", id = 302, number = 2)
        assertEquals(CardTag("Missing", TagTone.Red), tag(card(first, second)))
        assertEquals(CardTag("60%", TagTone.Lime), tag(card(first.copy(hasFile = false), second), mapOf("episode:301" to 40, "episode:302" to 81)))
    }

    // Red when a wording changes, the 18:00 line between Today and Tonight moves, the finale stops coming last, or a time
    // is printed in UTC.
    @Test
    fun theWordsSayWhatAndWhen() {
        assertEquals("Season 3 · Episode 2 · The Crossing", calendarFacts(card(episode(7, "2026-12-04T20:00:00Z", number = 2, title = "The Crossing"))))
        assertEquals("Season 2 · Episode 1", calendarFacts(card(episode(7, "2026-12-04T20:00:00Z", season = 2))))
        assertEquals("Season 3 · Episodes 3 to 4", calendarFacts(card(episode(7, "2026-12-04T20:00:00Z", number = 3), episode(7, "2026-12-04T20:00:00Z", number = 4))))
        assertEquals("2 episodes", calendarFacts(card(episode(7, "2026-12-04T20:00:00Z", number = 3), episode(7, "2026-12-04T20:00:00Z", number = 5))))
        assertEquals("Specials · Episode 1", calendarFacts(card(episode(7, "2026-12-04T20:00:00Z", season = 0))))
        assertEquals("Film · 2026", calendarFacts(card(film(1, "digital", "2026-12-04T00:00:00Z"))))
        assertEquals("Film", calendarFacts(card(film(1, "digital", "2026-12-04T00:00:00Z", year = null))))

        assertEquals("Tonight at 21:00 · season finale", whenLine(card(episode(7, "2026-12-04T20:00:00Z", finale = "season"))))
        assertEquals("Today at 13:00", whenLine(card(episode(7, "2026-12-04T12:00:00Z")), at = Instant.parse("2026-12-04T08:00:00Z")))
        assertEquals("Aired today at 03:00 · here", whenLine(card(episode(7, "2026-12-04T02:00:00Z", hasFile = true))))
        assertEquals("Aired today at 19:00 · downloading", whenLine(card(episode(7, "2026-12-04T18:00:00Z", id = 401)), mapOf("episode:401" to 30)))
        assertEquals("Aired yesterday · here · series finale", whenLine(card(episode(7, "2026-12-03T20:00:00Z", hasFile = true, finale = "series"))))
        assertEquals("Aired Tuesday · missing", whenLine(card(episode(7, "2026-12-01T20:00:00Z"))))
        assertEquals("Aired Friday 27 Nov · here", whenLine(card(episode(7, "2026-11-26T23:30:00Z", hasFile = true))))
        assertEquals("Tomorrow at 21:00", whenLine(card(episode(7, "2026-12-05T20:00:00Z"))))
        assertEquals("Sunday at 21:00 · not monitored, won’t download", whenLine(card(episode(7, "2026-12-06T20:00:00Z", monitored = false))))
        assertEquals("Thursday 17 Dec at 21:00 · midseason finale", whenLine(card(episode(7, "2026-12-17T20:00:00Z", finale = "midseason"))))

        assertEquals("Today · out at home to buy or rent", whenLine(card(film(1, "digital", "2026-12-04T00:00:00Z"))))
        assertEquals("Tuesday · out on disc", whenLine(card(film(1, "physical", "2026-12-08T00:00:00Z"))))
        assertEquals("Friday 11 Dec · in cinemas", whenLine(card(film(1, "cinema", "2026-12-11T00:00:00Z"))))
        assertEquals("Out at home since Tuesday · here", whenLine(card(film(1, "digital", "2026-12-01T00:00:00Z", hasFile = true))))
        assertEquals("In cinemas since yesterday", whenLine(card(film(1, "cinema", "2026-12-03T00:00:00Z"))))
        assertEquals("On disc since Wednesday", whenLine(card(film(1, "physical", "2026-12-02T00:00:00Z"))))
    }

    // Red when the line stops showing the open day's own week, an empty day loses its mark, or the month is dropped across
    // a month end.
    @Test
    fun rowNamesAndTheLineOfDayNames() {
        assertEquals("Today", calendarRowName(LocalDate.of(2026, 12, 4), today))
        assertEquals("Tomorrow", calendarRowName(LocalDate.of(2026, 12, 5), today))
        assertEquals("Sun 6", calendarRowName(LocalDate.of(2026, 12, 6), today))
        assertEquals("Thu 24", calendarRowName(LocalDate.of(2026, 12, 24), today))
        assertEquals("Fri 1 Jan", calendarRowName(LocalDate.of(2027, 1, 1), LocalDate.of(2026, 12, 28)))
        assertEquals("27 Nov to 3 Dec", calendarPastDates(today))

        val rows = listOf(4, 5, 6, 8, 10).map { CalendarRow("day:$it", LocalDate.of(2026, 12, it), emptyList()) }
        val line = calendarDayLine(LocalDate.of(2026, 12, 8), today, rows)
        assertEquals(listOf("Today", "Tomorrow", "Sun 6", "Mon 7", "Tue 8", "Wed 9", "Thu 10"), line.map { it.text })
        assertEquals(listOf("Tue 8"), line.filter { it.open }.map { it.text })
        assertEquals(listOf("Mon 7", "Wed 9"), line.filter { it.empty }.map { it.text })
        val second = calendarDayLine(LocalDate.of(2026, 12, 11), today, rows)
        assertEquals("Fri 11" to "Thu 17", second.first().text to second.last().text)
    }

    // Red when the page opens on This past week while a later day has something, or coming back from a title page loses
    // the card, or the page opens on This past week while Later has something.
    @Test
    fun thePageOpensOnTodayOrTheNextDayWithSomething() {
        fun row(key: String, date: LocalDate?, count: Int = 1) =
            CalendarRow(key, date, (0 until count).map { CalendarCard("$key/$it", date ?: today, now, emptyList()) })
        val past = row("past", null)
        val week = listOf(past, row("day:2026-12-04", today, 3), row("day:2026-12-05", today.plusDays(1)))
        assertEquals(HomeFocus(1, mapOf("day:2026-12-04" to 0)), calendarOpeningFocus(week, null))
        assertEquals(HomeFocus(1, mapOf("day:2026-12-06" to 0)), calendarOpeningFocus(listOf(past, row("day:2026-12-06", today.plusDays(2))), null))
        assertEquals(HomeFocus(0, mapOf("past" to 0)), calendarOpeningFocus(listOf(past), null))
        assertEquals(HomeFocus(1, mapOf("later" to 0)), calendarOpeningFocus(listOf(past, row("later", null)), null))
        assertEquals(HomeFocus(), calendarOpeningFocus(emptyList(), null))
        assertEquals(HomeFocus(1, mapOf("day:2026-12-04" to 2)), calendarOpeningFocus(week, "day:2026-12-04/2"))
        assertEquals(calendarOpeningFocus(week, null), calendarOpeningFocus(week, "gone"))
    }

    // Red when a card opens the episode's id instead of the show's, or loses its poster, tag or words.
    @Test
    fun railsCarryEachCardsPosterTagAndWords() {
        val rows = calendarRows(weekEntries(), today, zone)
        val rails = calendarRails(rows, emptyMap(), mapOf("sonarr:7" to "/p7.jpg"), today, now, zone)
        assertEquals(listOf("This past week", "Today", "Tomorrow", "Tue 8", "Later"), rails.map { it.label })
        assertEquals(CardTag("24 Dec"), (rails.last().items.first() as RailItem.Tagged).tag)
        assertEquals(
            RailItem.Tagged("2026-12-04/sonarr:7", "sonarr", 7, "Northbound", "/p7.jpg", CardTag("21:00"), "Season 3 · Episode 2 · The Crossing", "Tonight at 21:00"),
            rails[1].items.last(),
        )
        val disc = rails[3].items.single() as RailItem.Tagged
        assertEquals("radarr" to 4, disc.service to disc.id)
        assertNull(disc.posterPath)
    }

    // Red when a Sonarr or Radarr that is not set up is reported as a failure, or a failed one goes unsaid.
    @Test
    fun aServiceThatDidNotAnswerIsNamed() {
        fun note(sonarr: String, radarr: String) = calendarNote(CalendarServices(CalendarOutcome(sonarr), CalendarOutcome(radarr)))
        assertEquals("Shows couldn’t load", note("unreachable", "ok"))
        assertEquals("Films couldn’t load", note("ok", "rejected"))
        assertEquals("Shows and films couldn’t load", note("unreachable", "rejected"))
        assertNull(note("ok", "not_configured"))
        assertNull(calendarNote(null))
    }

    // Red when a failed second request is ignored and the page shows without Later, a repeated entry is kept, or a
    // service that failed in only one request goes unsaid.
    @Test
    fun theTwoReadsBecomeOneReply() {
        fun services(sonarr: String) = CalendarServices(CalendarOutcome(sonarr), CalendarOutcome("ok"))
        val shared = episode(7, "2026-12-17T23:00:00Z")
        val near = episode(7, "2026-12-10T20:00:00Z")
        val far = episode(8, "2026-12-20T20:00:00Z")
        val first = ApiResult.Ok(200, CalendarReply(listOf(near, shared), services("ok")))
        val second = ApiResult.Ok(200, CalendarReply(listOf(shared, far), services("unreachable")))
        assertEquals(ApiResult.Ok(200, CalendarReply(listOf(near, shared, far), services("unreachable"))), calendarResult(first, second))

        val failed = ApiResult.Failed(IOException("offline"))
        assertSame(failed, calendarResult(first, failed))
        val error = ApiResult.Error(500, null)
        assertSame(error, calendarResult(error, second))
    }
}
