// What Discover's top says about a title and which mark its card gets, worked out from the server's replies so it is tested without a screen.
package io.github.aahh.mediamanager2.tv.ui.browse

import io.github.aahh.mediamanager2.tv.api.Airing
import io.github.aahh.mediamanager2.tv.api.FilmPreview
import io.github.aahh.mediamanager2.tv.api.ShowPreview
import io.github.aahh.mediamanager2.tv.downloads.LibraryDownloadState
import io.github.aahh.mediamanager2.tv.downloads.Snapshot
import io.github.aahh.mediamanager2.tv.downloads.SubjectProgress
import io.github.aahh.mediamanager2.tv.downloads.buildRows
import io.github.aahh.mediamanager2.tv.downloads.label
import io.github.aahh.mediamanager2.tv.downloads.subjectProgress
import io.github.aahh.mediamanager2.tv.ui.components.RatingSite
import io.github.aahh.mediamanager2.tv.ui.components.Score
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt

/** What arrived for a card after focus rested. A read that failed leaves its field null. */
data class DiscoverDetails(
    val logoPath: String? = null,
    val film: FilmPreview? = null,
    val show: ShowPreview? = null,
    val airing: Airing? = null,
)

private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
private val DAYS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

/**
 * The date in the first 10 characters of [iso], as "14 Jan 2027", without the year when it is [today]'s ("2 Nov"), and
 * with the day's name in front when [weekday] ("Thu 10 Dec"). Null when there is no date. Fixed English names, no locale.
 */
fun discoverDate(iso: String?, today: LocalDate, weekday: Boolean = false): String? = dateOf(iso)?.let { format(it, today, weekday) }

private fun dateOf(iso: String?): LocalDate? =
    iso?.takeIf { it.length >= 10 }?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() }

private fun format(date: LocalDate, today: LocalDate, weekday: Boolean = false): String {
    val day = "${date.dayOfMonth} ${MONTHS[date.monthValue - 1]}" + if (date.year != today.year) " ${date.year}" else ""
    return if (weekday) "${DAYS[date.dayOfWeek.value - 1]} $day" else day
}

enum class StatusTone { Plain, Live, Stalled }

/** The status line: [lead] (with [percent] after it when downloading) in [tone]'s colour, then the grey [rest]. */
data class StatusLine(val lead: String, val percent: Int? = null, val tone: StatusTone = StatusTone.Plain, val rest: String? = null)

// A title's release facts: its status, the date part after it, and the date part used after an owned title's lead.
private data class ReleaseFacts(val status: String, val part: String?, val owned: String?)

/**
 * The status line for [item]: null while [details] has not arrived. A download or a library title leads the line,
 * followed by the owned date part; any other title shows its release status and date part, or null without them.
 */
fun statusLine(item: RailItem.Found, details: DiscoverDetails?, today: LocalDate): StatusLine? {
    if (details == null) return null
    val facts = if (item.result.type == "tv") {
        details.show?.let { showFacts(it, details.airing, today) }
    } else {
        details.film?.let { filmFacts(it, item.result.year, today) }
    }
    val mark = item.mark
    return when {
        mark?.percent != null && mark.stuck -> StatusLine("Download stuck at", mark.percent, StatusTone.Stalled, facts?.owned)
        mark?.percent != null -> StatusLine(mark.word, mark.percent, StatusTone.Live, facts?.owned)
        item.result.libraryId != null -> StatusLine("In your library", rest = facts?.owned)
        facts != null -> StatusLine(facts.status, rest = facts.part)
        else -> null
    }
}

private fun filmFacts(film: FilmPreview, cardYear: Int?, today: LocalDate): ReleaseFacts {
    val dates = film.releaseDates
    val home = listOfNotNull(dateOf(dates?.digital), dateOf(dates?.physical)).minOrNull()
    val cinema = dateOf(dates?.inCinemas)
    val year = film.year ?: cardYear
    return when {
        home != null && !home.isAfter(today) -> {
            val since = if (home.isAfter(today.minusMonths(12))) format(home, today) else home.year.toString()
            ReleaseFacts("Out at home", "since $since", "out at home since $since")
        }
        film.status == "released" -> ReleaseFacts("Out at home", null, null)
        cinema != null && !cinema.isAfter(today) && home != null -> "out at home ${format(home, today)}".let { ReleaseFacts("In cinemas now", it, it) }
        cinema != null && !cinema.isAfter(today) -> ReleaseFacts("In cinemas now", "home release not announced", null)
        cinema != null -> "in cinemas ${format(cinema, today)}".let { ReleaseFacts("Not out yet", it, it) }
        home != null -> "out at home ${format(home, today)}".let { ReleaseFacts("Not out yet", it, it) }
        year != null && year > today.year -> ReleaseFacts("Not out until $year", null, null)
        else -> ReleaseFacts("Not out yet", "release date not announced", null)
    }
}

// Seasons counted without the specials season 0; the newest is the highest numbered.
private fun seasonsOf(show: ShowPreview) = show.seasons.count { it.seasonNumber > 0 }

private fun seasonWords(count: Int) = if (count == 1) "1 season" else "$count seasons"

private fun showFacts(show: ShowPreview, airing: Airing?, today: LocalDate): ReleaseFacts {
    val seasons = seasonsOf(show)
    val next = dateOf(airing?.nextAirDate)
    val counted = airing?.seasons?.filter { it.seasonNumber > 0 }
    val aired = counted?.sumOf { it.aired }
    val newest = counted?.maxByOrNull { it.seasonNumber }
    return when {
        show.ended || show.status == "ended" -> ReleaseFacts("Ended", seasons.takeIf { it > 0 }?.let(::seasonWords), null)
        show.status == "upcoming" || aired == 0 -> {
            val first = next ?: dateOf(show.firstAired)?.takeIf { it.isAfter(today) }
            if (first != null) {
                "first episode ${format(first, today)}".let { ReleaseFacts("Not out yet", it, it) }
            } else {
                ReleaseFacts("Not out yet", "date not announced", null)
            }
        }
        next != null && newest != null && newest.aired == 0 ->
            "season ${newest.seasonNumber} on ${format(next, today)}".let { ReleaseFacts("Returning", it, it) }
        next != null -> "next episode ${format(next, today, weekday = true)}".let { ReleaseFacts("Airing now", it, it) }
        else -> ReleaseFacts("Returning", "date not announced", null)
    }
}

/** The facts line's start: [type] "TV" or "Film", and the [length] ("2h 04m", "52m", "2 seasons") when known. */
data class TypeLine(val type: String, val length: String?)

fun typeLine(item: RailItem.Found, details: DiscoverDetails?): TypeLine = if (item.result.type == "tv") {
    TypeLine("TV", details?.show?.let(::seasonsOf)?.takeIf { it > 0 }?.let(::seasonWords))
} else {
    val length = details?.film?.runtime?.takeIf { it > 0 }?.let {
        if (it < 60) "${it}m" else "${it / 60}h ${(it % 60).toString().padStart(2, '0')}m"
    }
    TypeLine("Film", length)
}

/**
 * The scores to show, always IMDb, Rotten Tomatoes, Metacritic, leaving out a site with no score above 0: IMDb with one
 * decimal ("8.1"), Rotten Tomatoes as a percentage with its fresh logo from 60, Metacritic as a whole number.
 */
fun scores(details: DiscoverDetails?): List<Score> {
    val ratings = details?.film?.ratings ?: details?.show?.ratingsBySite ?: return emptyList()
    return listOfNotNull(
        ratings.imdb?.value?.takeIf { it > 0 }?.let { Score(RatingSite.Imdb, String.format(Locale.ROOT, "%.1f", it)) },
        ratings.rottenTomatoes?.value?.takeIf { it > 0 }?.roundToInt()?.let {
            Score(if (it >= 60) RatingSite.RottenFresh else RatingSite.RottenRotten, "$it%")
        },
        ratings.metacritic?.value?.takeIf { it > 0 }?.let { Score(RatingSite.Metacritic, it.roundToInt().toString()) },
    )
}

/**
 * [rails] with each Discover card given its library id (the feed's, else [added]'s for a title added on this page) and
 * its mark: the download ring while a download for it runs, else the check; no mark outside the library.
 */
fun markedRails(rails: List<Rail>, snapshot: Snapshot?, added: Map<String, Int>): List<Rail> {
    val progress = snapshot?.let { subjectProgress(it, buildRows(it)) }.orEmpty()
    return rails.map { rail ->
        rail.copy(
            items = rail.items.map { item ->
                if (item !is RailItem.Found) return@map item
                val id = item.result.libraryId ?: added[item.key] ?: return@map item.copy(mark = null)
                val running = if (item.result.type == "tv") showProgress(id, snapshot, progress) else progress["movie:$id"]
                val mark = if (running?.percent != null && running.state != null) {
                    val stuck = running.state == LibraryDownloadState.Stalled || running.state == LibraryDownloadState.Blocked
                    FoundMark(running.percent, stuck, running.label!!)
                } else {
                    FoundMark()
                }
                item.copy(result = item.result.copy(libraryId = id), mark = mark)
            },
        )
    }
}

// A show's first unfinished download, over its episodes in the Sonarr queue, then in the open grabs.
private fun showProgress(seriesId: Int, snapshot: Snapshot?, progress: Map<String, SubjectProgress>): SubjectProgress? {
    if (snapshot == null) return null
    val episodes = snapshot.queue.filter { it.service == "sonarr" && it.seriesId == seriesId }.mapNotNull { it.episodeId } +
        snapshot.grabs.filter { it.service == "sonarr" && it.seriesId == seriesId }.flatMap { it.episodeIds }
    return episodes.asSequence().mapNotNull { progress["episode:$it"] }.firstOrNull { it.percent != null && it.state != null }
}

enum class AddControl { Monitor, Profile, Add, Cancel }

/**
 * One arrow press in the add step. Left and Right move along [shown] (in line order) and stop at both ends; Up from a
 * button goes to the profile choice; Down from a choice goes to Add, else Cancel. Anything else stays.
 */
fun addStepMove(focused: AddControl, move: Move, shown: List<AddControl>): AddControl {
    val at = shown.indexOf(focused)
    return when (move) {
        Move.Left -> if (at > 0) shown[at - 1] else focused
        Move.Right -> if (at >= 0 && at < shown.lastIndex) shown[at + 1] else focused
        Move.Up -> if ((focused == AddControl.Add || focused == AddControl.Cancel) && AddControl.Profile in shown) AddControl.Profile else focused
        Move.Down -> when {
            focused != AddControl.Monitor && focused != AddControl.Profile -> focused
            AddControl.Add in shown -> AddControl.Add
            else -> AddControl.Cancel
        }
    }
}
