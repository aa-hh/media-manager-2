package io.github.aahh.mediamanager2.tv.ui.browse

import io.github.aahh.mediamanager2.tv.api.ApiResult
import io.github.aahh.mediamanager2.tv.api.CalendarEntry
import io.github.aahh.mediamanager2.tv.api.CalendarOutcome
import io.github.aahh.mediamanager2.tv.api.CalendarReply
import io.github.aahh.mediamanager2.tv.api.CalendarServices
import io.github.aahh.mediamanager2.tv.ui.components.CardTag
import io.github.aahh.mediamanager2.tv.ui.components.TagTone
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

// The Calendar's rows, tags and words worked out from the server's reply. FINAL frames: T08 · Calendar 175:54336. Pure,
// so it is tested without a screen. Words are English and times 24-hour whatever the TV's own setting, as drawn.

private val TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)
private val WEEKDAY = DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH)
private val LONG_DAY = DateTimeFormatter.ofPattern("EEEE d MMM", Locale.ENGLISH)
private val ROW_DAY = DateTimeFormatter.ofPattern("EEE d", Locale.ENGLISH)
private val ROW_DAY_MONTH = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
private val DAY_MONTH = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

/**
 * The read's two windows, each from a start of day to a start of day in [zone]: the seventh day before [today] to day 14
 * (This past week and the day rows), then day 14 to day 46 (Later, days 14 to 45). Two, because the server takes at
 * most 45 days per request.
 */
fun calendarWindows(today: LocalDate, zone: ZoneId): List<Pair<Instant, Instant>> = listOf(
    today.minusDays(7).atStartOfDay(zone).toInstant() to today.plusDays(14).atStartOfDay(zone).toInstant(),
    today.plusDays(14).atStartOfDay(zone).toInstant() to today.plusDays(46).atStartOfDay(zone).toInstant(),
)

/**
 * The two reads as one: the first that is not Ok, else one reply with [first]'s entries then [second]'s, an entry both
 * returned kept once. Each service's outcome is [first]'s, unless only [second] says it failed or [first] has none.
 */
fun calendarResult(first: ApiResult<CalendarReply>, second: ApiResult<CalendarReply>): ApiResult<CalendarReply> {
    if (first !is ApiResult.Ok) return first
    if (second !is ApiResult.Ok) return second
    fun failed(outcome: CalendarOutcome?) = outcome?.kind == "unreachable" || outcome?.kind == "rejected"
    fun pick(a: CalendarOutcome?, b: CalendarOutcome?) = if (a == null || (failed(b) && !failed(a))) b else a
    val a = first.value
    val b = second.value
    val services = CalendarServices(pick(a.services?.sonarr, b.services?.sonarr), pick(a.services?.radarr, b.services?.radarr))
    return ApiResult.Ok(first.status, CalendarReply((a.entries + b.entries).distinct(), services))
}

/** One card: one show's episodes on one local [date], or one film release. [time] is its earliest entry's instant. */
data class CalendarCard(val key: String, val date: LocalDate, val time: Instant, val entries: List<CalendarEntry>)

/** One row: a day, or, when [date] is null, This past week or Later; the [key] (`past` or `later`) tells them apart. */
data class CalendarRow(val key: String, val date: LocalDate?, val cards: List<CalendarCard>)

/**
 * This past week (the seven days before [today], newest first; left out when empty), then one row per day from [today] to
 * 13 days ahead that has a card, earliest first, then Later (days 14 to 45, earliest first; left out when empty). Days
 * are cut in [zone]. An entry that does not parse, is neither an episode nor a film, or falls outside those days is
 * dropped.
 */
fun calendarRows(entries: List<CalendarEntry>, today: LocalDate, zone: ZoneId): List<CalendarRow> {
    val groups = LinkedHashMap<String, MutableList<Pair<CalendarEntry, Instant>>>()
    val dates = HashMap<String, LocalDate>()
    for (entry in entries) {
        val instant = runCatching { Instant.parse(entry.at) }.getOrNull() ?: continue
        val day = instant.atZone(zone).toLocalDate()
        val n = ChronoUnit.DAYS.between(today, day)
        if (n < -7 || n > 45) continue
        val key = when {
            isEpisode(entry) -> "$day/sonarr:${entry.seriesId}"
            entry.kind == "movie" -> "$day/radarr:${entry.id}/${entry.release}"
            else -> continue
        }
        groups.getOrPut(key) { mutableListOf() }.add(entry to instant)
        dates[key] = day
    }
    val cards = groups.map { (key, group) ->
        val sorted = group.sortedWith(compareBy({ it.first.seasonNumber }, { it.first.episodeNumber }))
        CalendarCard(key, dates.getValue(key), group.minOf { it.second }, sorted.map { it.first })
    }
    return buildList {
        val past = cards.filter { it.date < today }.sortedByDescending { it.time }
        if (past.isNotEmpty()) add(CalendarRow("past", null, past))
        val later = today.plusDays(14)
        cards.filter { it.date >= today && it.date < later }.sortedBy { it.time }.groupBy { it.date }.toSortedMap().forEach { (day, dayCards) ->
            add(CalendarRow("day:$day", day, dayCards))
        }
        val laterCards = cards.filter { it.date >= later }.sortedBy { it.time }
        if (laterCards.isNotEmpty()) add(CalendarRow("later", null, laterCards))
    }
}

enum class CalendarStatus { Missing, Downloading, Here, NotMonitored, Waiting }

/**
 * The first that applies: Missing (an entry has aired, is monitored, has no file, is not downloading, and is an episode
 * or a film out at home that Radarr calls available; a cinema date is never missing), Downloading, Here (every entry has
 * its file), NotMonitored, Waiting. [downloads] is download percent by `episode:<id>` or `movie:<id>`.
 */
fun calendarStatus(card: CalendarCard, downloads: Map<String, Int?>, now: Instant): CalendarStatus {
    val entries = card.entries
    return when {
        entries.any {
            !Instant.parse(it.at).isAfter(now) && it.monitored && !it.hasFile && downloadKey(it) !in downloads &&
                (it.kind == "episode" || (it.release != "cinema" && it.isAvailable))
        } -> CalendarStatus.Missing
        entries.any { downloadKey(it) in downloads } -> CalendarStatus.Downloading
        entries.all { it.hasFile } -> CalendarStatus.Here
        entries.none { it.monitored } -> CalendarStatus.NotMonitored
        else -> CalendarStatus.Waiting
    }
}

/**
 * The card's one corner tag for its [status]; a download shows the mean percent of its downloading entries. A waiting
 * episode shows its air time, or its date ("22 Dec") when the card is in Later ([later]).
 */
fun calendarTag(card: CalendarCard, status: CalendarStatus, downloads: Map<String, Int?>, zone: ZoneId, later: Boolean = false): CardTag = when (status) {
    CalendarStatus.Missing -> CardTag("Missing", TagTone.Red)
    CalendarStatus.Downloading -> {
        val percents = card.entries.map(::downloadKey).filter { it in downloads }.map { downloads[it] ?: 0 }
        CardTag("${percents.sum() / percents.size}%", TagTone.Lime)
    }
    CalendarStatus.Here -> CardTag("Here", tick = true)
    CalendarStatus.NotMonitored -> CardTag("Not monitored")
    CalendarStatus.Waiting -> if (isFilm(card)) {
        CardTag(
            when (card.entries.first().release) {
                "cinema" -> "Cinemas"
                "digital" -> "Digital"
                else -> "Disc"
            },
        )
    } else {
        CardTag(if (later) DAY_MONTH.format(card.date) else TIME.format(card.time.atZone(zone)))
    }
}

/** The facts line: "Film · 2026", "Season 3 · Episode 2 · The Crossing", "Season 3 · Episodes 3 to 4" or "2 episodes". */
fun calendarFacts(card: CalendarCard): String {
    val first = card.entries.first()
    if (isFilm(card)) return first.year?.let { "Film · $it" } ?: "Film"
    val season = seasonName(first.seasonNumber!!)
    if (card.entries.size == 1) {
        return listOfNotNull(season, "Episode ${first.episodeNumber}", first.title?.takeIf { it.isNotBlank() }).joinToString(" · ")
    }
    val numbers = card.entries.map { it.episodeNumber!! }
    val oneRun = card.entries.all { it.seasonNumber == first.seasonNumber } && numbers.zipWithNext().all { (a, b) -> b == a + 1 }
    return if (oneRun) "$season · Episodes ${numbers.first()} to ${numbers.last()}" else "${card.entries.size} episodes"
}

/**
 * The when line: when it airs or came out, then what the card's [status] means (nothing while waiting), then the finale,
 * joined with " · ". Episodes say the time in [zone]; films say only the day.
 */
fun calendarWhen(card: CalendarCard, status: CalendarStatus, today: LocalDate, now: Instant, zone: ZoneId): String {
    val n = ChronoUnit.DAYS.between(today, card.date)
    val date = card.date
    val whenPart = if (isFilm(card)) {
        val release = card.entries.first().release
        if (n >= 0) {
            val day = when (n) {
                0L -> "Today"
                1L -> "Tomorrow"
                in 2L..6L -> WEEKDAY.format(date)
                else -> LONG_DAY.format(date)
            }
            day + " · " + when (release) {
                "cinema" -> "in cinemas"
                "digital" -> "out at home to buy or rent"
                else -> "out on disc"
            }
        } else {
            val since = when (release) {
                "cinema" -> "In cinemas since "
                "digital" -> "Out at home since "
                else -> "On disc since "
            }
            since + when (n) {
                -1L -> "yesterday"
                in -6L..-2L -> WEEKDAY.format(date)
                else -> LONG_DAY.format(date)
            }
        }
    } else {
        val local = card.time.atZone(zone)
        val time = TIME.format(local)
        if (card.time.isAfter(now)) {
            when (n) {
                0L -> if (local.hour < 18) "Today at $time" else "Tonight at $time"
                1L -> "Tomorrow at $time"
                in 2L..6L -> "${WEEKDAY.format(date)} at $time"
                else -> "${LONG_DAY.format(date)} at $time"
            }
        } else {
            when (n) {
                0L -> "Aired today at $time"
                -1L -> "Aired yesterday"
                in -6L..-2L -> "Aired ${WEEKDAY.format(date)}"
                else -> "Aired ${LONG_DAY.format(date)}"
            }
        }
    }
    val what = when (status) {
        CalendarStatus.Missing -> "missing"
        CalendarStatus.Downloading -> "downloading"
        CalendarStatus.Here -> "here"
        CalendarStatus.NotMonitored -> "not monitored, won’t download"
        CalendarStatus.Waiting -> null
    }
    val finale = when (card.entries.firstNotNullOfOrNull { it.finaleType }) {
        "season" -> "season finale"
        "series" -> "series finale"
        "midseason" -> "midseason finale"
        else -> null
    }
    return listOfNotNull(whenPart, what, finale).joinToString(" · ")
}

/** A day row's name: "Today", "Tomorrow", else "Sun 6", with the short month when it differs from [today]'s ("Fri 1 Jan"). */
fun calendarRowName(date: LocalDate, today: LocalDate): String = when (ChronoUnit.DAYS.between(today, date)) {
    0L -> "Today"
    1L -> "Tomorrow"
    else -> (if (date.month != today.month) ROW_DAY_MONTH else ROW_DAY).format(date)
}

/** This past week's dates: "27 Nov to 3 Dec". */
fun calendarPastDates(today: LocalDate): String = "${DAY_MONTH.format(today.minusDays(7))} to ${DAY_MONTH.format(today.minusDays(1))}"

/** Later's dates: "18 Dec to 18 Jan". */
fun calendarLaterDates(today: LocalDate): String = "${DAY_MONTH.format(today.plusDays(14))} to ${DAY_MONTH.format(today.plusDays(45))}"

/** One name in the line of day names over the open row; [empty] when no row has that day. */
data class DayName(val text: String, val open: Boolean, val empty: Boolean)

/** The seven days of [open]'s week counted from [today] (days 0 to 6 or 7 to 13), named as the rows are. */
fun calendarDayLine(open: LocalDate, today: LocalDate, rows: List<CalendarRow>): List<DayName> {
    val start = today.plusDays(ChronoUnit.DAYS.between(today, open) / 7 * 7)
    val days = rows.mapNotNull { it.date }.toSet()
    return (0L..6L).map { start.plusDays(it) }.map { DayName(calendarRowName(it, today), it == open, it !in days) }
}

/**
 * Where the page opens: on the card [returnTo] names (coming back from a title page), else on the first card of the first
 * day row (Today, or the next day with something), else Later, else This past week.
 */
fun calendarOpeningFocus(rows: List<CalendarRow>, returnTo: String?): HomeFocus {
    if (returnTo != null) {
        rows.forEachIndexed { r, row ->
            val index = row.cards.indexOfFirst { it.key == returnTo }
            if (index >= 0) return HomeFocus(r, mapOf(row.key to index))
        }
    }
    if (rows.isEmpty()) return HomeFocus()
    val r = rows.indexOfFirst { it.key != "past" }.takeIf { it >= 0 } ?: 0
    return HomeFocus(r, mapOf(rows[r].key to 0))
}

/**
 * Home's rows for the Calendar: each card opens its show (by series id) or film, with its poster from [posters] (keyed
 * `sonarr:<id>` or `radarr:<id>`), its one tag, its facts line and its when line.
 */
fun calendarRails(
    rows: List<CalendarRow>,
    downloads: Map<String, Int?>,
    posters: Map<String, String?>,
    today: LocalDate,
    now: Instant,
    zone: ZoneId,
): List<Rail> = rows.map { row ->
    val items = row.cards.map { card ->
        val status = calendarStatus(card, downloads, now)
        val first = card.entries.first()
        val film = isFilm(card)
        val service = if (film) "radarr" else "sonarr"
        val id = if (film) first.id else first.seriesId!!
        RailItem.Tagged(
            key = card.key,
            service = service,
            id = id,
            name = (if (film) first.title else first.seriesTitle).orEmpty(),
            posterPath = posters["$service:$id"],
            tag = calendarTag(card, status, downloads, zone, later = row.key == "later"),
            facts = calendarFacts(card),
            summary = calendarWhen(card, status, today, now, zone),
        )
    }
    val label = when {
        row.key == "past" -> "This past week"
        row.key == "later" -> "Later"
        else -> calendarRowName(row.date!!, today)
    }
    Rail(row.key, label, items)
}

/** The line added to the open row's title when Sonarr or Radarr did not answer; null when both did or are not set up. */
fun calendarNote(services: CalendarServices?): String? {
    fun failed(outcome: CalendarOutcome?) = outcome?.kind == "unreachable" || outcome?.kind == "rejected"
    val shows = failed(services?.sonarr)
    val films = failed(services?.radarr)
    return when {
        shows && films -> "Shows and films couldn’t load"
        shows -> "Shows couldn’t load"
        films -> "Films couldn’t load"
        else -> null
    }
}

private fun isEpisode(entry: CalendarEntry) =
    entry.kind == "episode" && entry.seriesId != null && entry.seasonNumber != null && entry.episodeNumber != null

private fun isFilm(card: CalendarCard) = card.entries.first().kind == "movie"

/** The entry's key in the downloads map: `episode:<id>` or `movie:<id>`. */
internal fun downloadKey(entry: CalendarEntry) = if (entry.kind == "episode") "episode:${entry.id}" else "movie:${entry.id}"

private fun seasonName(season: Int) = if (season == 0) "Specials" else "Season $season"
