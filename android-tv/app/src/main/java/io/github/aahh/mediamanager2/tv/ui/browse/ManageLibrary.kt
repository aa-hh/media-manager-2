package io.github.aahh.mediamanager2.tv.ui.browse

import io.github.aahh.mediamanager2.tv.api.LibraryTitle
import io.github.aahh.mediamanager2.tv.api.LibraryTitles
import io.github.aahh.mediamanager2.tv.downloads.LibraryDownload
import io.github.aahh.mediamanager2.tv.downloads.LibraryDownloadState
import java.util.Locale

// The Library page's chips, marks and line wording, worked out from the titles reply and the downloads. Pure, so it is
// tested without a screen.

enum class LibraryChip(val label: String) {
    NeedsAttention("Needs attention"),
    Downloading("Downloading"),
    NotOutYet("Not out yet"),
    NotMonitored("Not monitored"),
    All("All"),
}

/** The one mark a card shows, the most urgent that applies. */
sealed interface LibraryMark {
    data class DownloadProblem(val percent: Int?) : LibraryMark
    data class Downloading(val percent: Int?) : LibraryMark
    data class MissingEpisodes(val count: Int) : LibraryMark
    data object MissingFilm : LibraryMark
    data object NotOutYet : LibraryMark
    data object NotMonitored : LibraryMark
}

data class LibraryEntry(val title: LibraryTitle, val download: LibraryDownload?, val mark: LibraryMark?) {
    val key get() = "${title.service}:${title.id}"
}

/** Every chip's titles (all five keys), each title by key, the Downloading chip's tag and the counts the lines use. */
data class LibraryView(
    val chips: Map<LibraryChip, List<LibraryEntry>>,
    val byKey: Map<String, LibraryEntry>,
    val tag: String?,
    val missing: Int,
    val stalled: Int,
    val blocked: Int,
    val shows: Int,
    val films: Int,
)

enum class LineTone { Plain, Warning, Problem }

data class LinePart(val text: String, val tone: LineTone = LineTone.Plain)

data class StateLine(val title: String, val facts: String, val state: List<LinePart>)

/** A to Z by title, ignoring case; a leading "The" counts. */
fun sortedLibrary(titles: List<LibraryTitle>): List<LibraryTitle> =
    titles.sortedWith(compareBy<LibraryTitle, String>(String.CASE_INSENSITIVE_ORDER) { it.title }.thenBy { it.service }.thenBy { it.id })

private fun isLive(title: LibraryTitle) = title.monitored && title.status != "deleted"

private fun missingEpisodes(title: LibraryTitle, download: LibraryDownload?): Int {
    val tv = title.tv ?: return 0
    if (!isLive(title)) return 0
    return maxOf(0, tv.episodeCount - tv.episodeFileCount - (download?.episodes ?: 0))
}

private fun isMissingFilm(title: LibraryTitle, download: LibraryDownload?): Boolean {
    val movie = title.movie ?: return false
    return title.tv == null && isLive(title) && !movie.hasFile && movie.isAvailable && download == null
}

private fun isNotOutYet(title: LibraryTitle, download: LibraryDownload?): Boolean {
    if (!isLive(title) || download != null) return false
    return if (title.tv != null) title.status == "upcoming" else title.movie?.let { !it.hasFile && !it.isAvailable } == true
}

private fun hasProblem(download: LibraryDownload?) =
    download?.state == LibraryDownloadState.Stalled || download?.state == LibraryDownloadState.Blocked

fun libraryMark(title: LibraryTitle, download: LibraryDownload?): LibraryMark? {
    val missing = missingEpisodes(title, download)
    return when {
        download != null && hasProblem(download) -> LibraryMark.DownloadProblem(download.percent)
        download != null -> LibraryMark.Downloading(download.percent)
        missing > 0 -> LibraryMark.MissingEpisodes(missing)
        isMissingFilm(title, download) -> LibraryMark.MissingFilm
        isNotOutYet(title, download) -> LibraryMark.NotOutYet
        !title.monitored -> LibraryMark.NotMonitored
        else -> null
    }
}

/** [sorted] is [sortedLibrary]'s output; [downloads] is keyed as `libraryDownloads` keys it. */
fun libraryView(sorted: List<LibraryTitle>, downloads: Map<String, LibraryDownload>): LibraryView {
    val all = ArrayList<LibraryEntry>(sorted.size)
    val byKey = HashMap<String, LibraryEntry>(sorted.size * 2)
    val notMonitored = mutableListOf<LibraryEntry>()
    val notOutYet = mutableListOf<LibraryEntry>()
    val attentionProblems = mutableListOf<LibraryEntry>()
    val attentionRest = mutableListOf<LibraryEntry>()
    val downloadingProblems = mutableListOf<LibraryEntry>()
    val downloadingRest = mutableListOf<LibraryEntry>()
    var missing = 0
    var stalled = 0
    var blocked = 0
    var shows = 0
    for (title in sorted) {
        val download = downloads["${title.service}:${title.id}"]
        val entry = LibraryEntry(title, download, libraryMark(title, download))
        all += entry
        byKey[entry.key] = entry
        if (title.tv != null) shows += 1
        if (!title.monitored) notMonitored += entry
        if (isNotOutYet(title, download)) notOutYet += entry
        val problem = hasProblem(download)
        when (download?.state) {
            LibraryDownloadState.Stalled -> stalled += 1
            LibraryDownloadState.Blocked -> blocked += 1
            else -> {}
        }
        if (download != null) (if (problem) downloadingProblems else downloadingRest).add(entry)
        val isMissing = missingEpisodes(title, download) > 0 || isMissingFilm(title, download)
        if (isMissing) missing += 1
        if (problem) attentionProblems += entry else if (isMissing) attentionRest += entry
    }
    val tag = when {
        stalled > 0 && blocked > 0 -> "$stalled stalled, $blocked blocked"
        stalled > 0 -> "$stalled stalled"
        blocked > 0 -> "$blocked blocked"
        else -> null
    }
    val chips = mapOf(
        LibraryChip.NeedsAttention to attentionProblems + attentionRest,
        LibraryChip.Downloading to downloadingProblems + downloadingRest,
        LibraryChip.NotOutYet to notOutYet,
        LibraryChip.NotMonitored to notMonitored,
        LibraryChip.All to all,
    )
    return LibraryView(chips, byKey, tag, missing, stalled, blocked, shows, sorted.size - shows)
}

private fun plural(n: Int, one: String, many: String) = if (n == 1) "1 $one" else "${countText(n)} $many"

fun entryLine(entry: LibraryEntry): StateLine {
    val title = entry.title
    val show = title.tv != null
    val facts = (if (show) "Show" else "Film") + (title.year?.let { " · $it" } ?: "")
    val d = entry.download
    val m = if (title.monitored) " · monitored" else " · not monitored"
    val p = d?.percent
    val why = LinePart(" · the Downloads page says why")
    val missing = missingEpisodes(title, d)
    val state = when {
        d?.state == LibraryDownloadState.Stalled -> listOf(LinePart(if (p == null) "Stalled" else "Stalled at $p%", LineTone.Problem), why)
        d?.state == LibraryDownloadState.Blocked -> listOf(LinePart("Downloaded but not added", LineTone.Problem), why)
        d?.state == LibraryDownloadState.Downloading && !show -> listOf(LinePart((if (p == null) "Downloading" else "Downloading $p%") + m))
        d?.state == LibraryDownloadState.Downloading ->
            listOf(LinePart("Downloading ${plural(d.episodes, "episode", "episodes")}" + (if (p == null) "" else " · $p%") + m))
        d?.state == LibraryDownloadState.Adding -> listOf(LinePart("Downloaded, being added to the library"))
        d?.state == LibraryDownloadState.Waiting -> listOf(LinePart("Waiting to download$m"))
        missing > 0 -> {
            val total = title.tv!!.episodeCount
            listOf(LinePart("$missing of $total ${if (total == 1) "episode" else "episodes"} missing", LineTone.Warning), LinePart(" · monitored"))
        }
        isMissingFilm(title, d) -> listOf(LinePart("Out, not here yet", LineTone.Warning), LinePart(" · monitored"))
        isNotOutYet(title, d) -> listOf(LinePart("Not out yet · monitored"))
        !title.monitored && show -> listOf(LinePart("Not monitored · ${title.tv.episodeFileCount} of ${title.tv.totalEpisodeCount} episodes here"))
        !title.monitored -> listOf(LinePart(if (title.movie?.hasFile == true) "Not monitored · here" else "Not monitored · not here"))
        show -> {
            val f = title.tv.episodeFileCount
            listOf(LinePart(when (f) {
                0 -> "No episodes here · monitored"
                1 -> "1 episode here · monitored"
                else -> "All $f episodes here · monitored"
            }))
        }
        else -> listOf(LinePart(if (title.movie?.hasFile == true) "Here · monitored" else "Not here · monitored"))
    }
    return StateLine(title.title, facts, state)
}

/** [leftOut] is [leftOutLine]'s output, added to the end of every chip's line. */
fun chipLine(chip: LibraryChip, view: LibraryView, leftOut: String?): StateLine {
    val size = view.chips.getValue(chip).size
    val s = view.stalled
    val b = view.blocked
    val state = mutableListOf<LinePart>()
    if (size > 0) when (chip) {
        LibraryChip.NeedsAttention -> {
            if (view.missing > 0) state += LinePart("${view.missing} missing something")
            if (s + b > 0) {
                if (state.isNotEmpty()) state += LinePart(" · ")
                state += LinePart(
                    when {
                        b == 0 -> if (s == 1) "1 download stalled" else "$s downloads stalled"
                        s == 0 -> if (b == 1) "1 download blocked" else "$b downloads blocked"
                        else -> "${s + b} downloads stalled or blocked"
                    },
                    LineTone.Problem,
                )
            }
        }
        LibraryChip.Downloading -> if (s + b > 0) {
            val text = when {
                b == 0 -> if (s == 1) "1 has stalled" else "$s have stalled"
                s == 0 -> if (b == 1) "1 is blocked" else "$b are blocked"
                else -> "${s + b} are stalled or blocked"
            }
            state += LinePart(text, LineTone.Problem)
            state += LinePart(" · the Downloads page says why")
        } else {
            state += LinePart("all moving")
        }
        LibraryChip.NotOutYet -> {}
        LibraryChip.NotMonitored -> state += LinePart("Sonarr and Radarr won’t look for new files for these")
        LibraryChip.All -> state += LinePart("${plural(view.shows, "show", "shows")} and ${plural(view.films, "film", "films")}")
    }
    if (leftOut != null) {
        if (state.isNotEmpty()) state += LinePart(" · ")
        state += LinePart(leftOut, LineTone.Warning)
    }
    return StateLine(chip.label, plural(size, "title", "titles"), state)
}

/** What every chip's line ends with when one of Sonarr and Radarr did not answer; null otherwise. */
fun leftOutLine(titles: LibraryTitles): String? {
    val s = serviceProblem(titles, "tv")
    val r = serviceProblem(titles, "movie")
    return when {
        s != null && r == null -> "${s.heading}, so shows are left out"
        r != null && s == null -> "${r.heading}, so films are left out"
        else -> null
    }
}

fun bothServicesOut(titles: LibraryTitles): Boolean = serviceProblem(titles, "tv") != null && serviceProblem(titles, "movie") != null

/** What the grid's place says for a chip with no titles; [total] is the size of the whole library. */
fun emptyChipLine(chip: LibraryChip, total: Int): String {
    val nothingYet = "Nothing in your library yet. Discover finds something to add."
    if (total == 0) return nothingYet
    return when (chip) {
        LibraryChip.NeedsAttention -> "Nothing missing, nothing stalled"
        LibraryChip.Downloading -> "Nothing is downloading."
        LibraryChip.NotOutYet -> "Nothing you monitor is waiting for a release date."
        LibraryChip.NotMonitored -> "Everything is monitored."
        LibraryChip.All -> nothingYet
    }
}

/** 2140 → "2,140". */
fun countText(n: Int): String = String.format(Locale.ENGLISH, "%,d", n)
