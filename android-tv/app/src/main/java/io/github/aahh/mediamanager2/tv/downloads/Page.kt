package io.github.aahh.mediamanager2.tv.downloads

import io.github.aahh.mediamanager2.tv.api.RemovalAdvice
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * What the TV's Downloads page shows: one list of downloads, problems first, each with its status in words, a one-sentence
 * reason for a stalled or import-blocked download, the heading sentence, and the choices OK offers on a row.
 * FINAL frames: T06 · Downloads 175:55984. This is the TV's own view, built on [buildRows]; it is not a port of the web.
 */

enum class DownloadKind { Stalled, ImportBlocked, Importing, Downloading, Queued, Searching, Delayed, Finished }

/** A library title by `"<service>:<id>"`: its name, year and poster. */
data class DownloadTitle(val name: String, val year: Int?, val posterPath: String?)

/**
 * One row of the Downloads page. [line] is "S2 E9" or "Film · 2024"; [fullName] is the title with an episode code. [hash]
 * is the torrent's info hash, for the tracker advice; [subject] is `sonarr:episode:<id>` or `radarr:movie:<id>`.
 */
data class DownloadItem(
    val key: String,
    val kind: DownloadKind,
    val title: String,
    val line: String,
    val fullName: String,
    val posterPath: String?,
    val status: String,
    val timeLeft: String?,
    val minutesLeft: Int?,
    val finishedAgo: String?,
    val reason: String,
    val startsAt: String?,
    val service: String?,
    val titleId: Int?,
    val queueId: Long?,
    val hash: String?,
    val subject: String?,
)

/** What changes about a running download every second: its share done and "1.9 of 2.4 GB · 3.4 MB/s". */
data class DownloadLive(val fraction: Float, val detail: String)

/** The heading: [problems] in the stalled colour, then [rest]. */
data class HeadingSentence(val problems: String, val rest: String)

enum class DownloadChoice { Leave, RemoveAndSearch, KeepWaiting, GrabNow, Open }

/** The tracker line in the confirm step; [risk] draws it in the stalled colour. */
data class AdviceLine(val text: String, val risk: Boolean)

private val HOUR_MINUTE = DateTimeFormatter.ofPattern("HH:mm")
private val MORE = Regex(" and (\\d+) more$")
private val EPISODE = Regex("^(.*) S(\\d+)E(\\d+)$")
private val FILM = Regex("^(.*) \\((\\d{4})\\)$")
private const val DAY_MS = 86_400_000L

private class Ranked(val item: DownloadItem, val group: Int, val order: Long)

/** The page's kind for a download in [state] whose row word is [word]; the title pages read it for their bar's colour. */
fun downloadKind(state: LibraryDownloadState, word: String): DownloadKind = when {
    state == LibraryDownloadState.Blocked -> DownloadKind.ImportBlocked
    state == LibraryDownloadState.Stalled -> DownloadKind.Stalled
    state == LibraryDownloadState.Adding -> DownloadKind.Importing
    word == "delayed" -> DownloadKind.Delayed
    state == LibraryDownloadState.Downloading -> DownloadKind.Downloading
    else -> DownloadKind.Queued
}

/**
 * The page's list from [snapshot], in the page's order. [titles] names and pictures the rows; [searching] holds the rows
 * this visit removed and searched again, with the subject each was about, until a new download for it is listed.
 */
fun downloadItems(snapshot: Snapshot, titles: Map<String, DownloadTitle>, searching: Map<String, String?>, now: Long, zone: ZoneId): List<DownloadItem> {
    val grabHashes = snapshot.grabs.map { it.hash }.toSet()
    val grabs = snapshot.grabs.associateBy { it.hash }
    val torrents = snapshot.torrents.filter { it.goneAt == null }.associateBy { it.hash }
    val ranked = mutableListOf<Ranked>()
    for (row in buildRows(snapshot)) {
        val state = downloadState(row, grabHashes)
        if (row.key.startsWith("problem:") && state == null) continue
        val t = if (row.key.startsWith("torrent:")) torrents[row.key.removePrefix("torrent:")] else null
        val g = when {
            t != null -> grabs[t.hash]
            row.key.startsWith("problem:") -> row.problems.single().hash?.let { grabs[it] }
            else -> null
        }
        val q = row.queueItem
        val word = row.status.word
        val start = if (word == "delayed") q?.estimatedCompletion?.let(::parseTime) else null
        val kind = when {
            row.key in searching -> DownloadKind.Searching
            state == null -> {
                val finished = t?.finishedAtSeconds ?: 0
                if (finished > 0 && now - finished * 1000 < DAY_MS) DownloadKind.Finished else continue
            }
            else -> downloadKind(state, word)
        }

        val service = q?.service ?: g?.service
        val titleId = when (service) {
            "sonarr" -> q?.seriesId ?: g?.seriesId
            "radarr" -> q?.movieId ?: g?.movieId
            else -> null
        }
        val subject = when (service) {
            "sonarr" -> (q?.episodeId ?: g?.episodeIds?.firstOrNull())?.let { "sonarr:episode:$it" }
            "radarr" -> (q?.movieId ?: g?.movieId)?.let { "radarr:movie:$it" }
            else -> null
        }
        val known = titleId?.let { titles["$service:$it"] }
        val more = MORE.find(row.label)
        val base = if (more != null) row.label.substring(0, more.range.first) else row.label
        val episode = if (service == "sonarr") EPISODE.find(base) else null
        val film = if (service == "radarr") FILM.find(row.label) else null
        val title = known?.name ?: episode?.groupValues?.get(1) ?: film?.groupValues?.get(1) ?: row.label
        val line = when (service) {
            "sonarr" -> when {
                episode != null -> "S${episode.groupValues[2].toInt()} E${episode.groupValues[3].toInt()}" +
                    (more?.let { " and ${it.groupValues[1]} more" } ?: "")
                else -> when (val count = g?.episodeIds?.size ?: 0) {
                    0 -> ""
                    1 -> "1 episode"
                    else -> "$count episodes"
                }
            }
            "radarr" -> {
                val year = known?.year?.toString() ?: film?.groupValues?.get(2)
                if (year != null) "Film · $year" else "Film"
            }
            else -> ""
        }
        val fullName = if (line.length > 1 && line[0] == 'S' && line[1].isDigit()) "$title $line" else title

        val minutes = if (kind == DownloadKind.Downloading && t != null && t.downRate > 0) {
            val remaining = (t.sizeBytes - t.completedBytes).coerceAtLeast(0)
            maxOf(1, ceil(remaining.toDouble() / t.downRate / 60).toInt())
        } else {
            null
        }
        val startsAt = start?.atZoneSameInstant(zone)?.format(HOUR_MINUTE)
        val status = when (kind) {
            DownloadKind.Stalled, DownloadKind.ImportBlocked, DownloadKind.Importing, DownloadKind.Queued -> downloadWord(state, word)!!
            DownloadKind.Searching -> "Searching again"
            DownloadKind.Delayed -> if (startsAt != null) "Delayed until $startsAt" else "Delayed"
            DownloadKind.Finished -> if (t?.started == true) "Seeding" else "Done"
            DownloadKind.Downloading -> if (minutes != null) "" else "Waiting for peers"
        }
        val finishedAgo = if (kind == DownloadKind.Finished && t != null) {
            val elapsed = now - t.finishedAtSeconds * 1000
            if (elapsed < 3_600_000) "done ${maxOf(1, elapsed / 60_000)} min ago" else "done ${elapsed / 3_600_000} h ago"
        } else {
            null
        }
        val reason = when (kind) {
            DownloadKind.Stalled -> row.problems.firstOrNull { it.kind == "stalled" }?.let { stalledReason(it, now) } ?: sentence(row.status.detail)
            DownloadKind.ImportBlocked -> listOf(sentence(row.status.detail), "Import it by hand on the web.").filter { it.isNotEmpty() }.joinToString(" ")
            else -> ""
        }

        val item = DownloadItem(
            key = row.key,
            kind = kind,
            title = title,
            line = line,
            fullName = fullName,
            posterPath = known?.posterPath,
            status = status,
            timeLeft = minutes?.let(::minutesText),
            minutesLeft = minutes,
            finishedAgo = finishedAgo,
            reason = reason,
            startsAt = startsAt,
            service = service,
            titleId = titleId,
            queueId = q?.queueId,
            hash = q?.downloadId ?: t?.hash,
            subject = subject,
        )
        val (group, order) = when (kind) {
            DownloadKind.Stalled, DownloadKind.ImportBlocked -> 0 to 0L
            DownloadKind.Importing -> 1 to 0L
            DownloadKind.Downloading -> 2 to (minutes?.toLong() ?: Long.MAX_VALUE)
            DownloadKind.Queued, DownloadKind.Searching -> 3 to 0L
            DownloadKind.Delayed -> 4 to (start?.toInstant()?.toEpochMilli() ?: Long.MAX_VALUE)
            DownloadKind.Finished -> 5 to -(t?.finishedAtSeconds ?: 0)
        }
        ranked += Ranked(item, group, order)
    }
    // A row searched again goes once another listed row is about the same episode or film.
    val listed = ranked.filterNot { entry ->
        entry.item.kind == DownloadKind.Searching && searching[entry.item.key]?.let { wanted ->
            ranked.any { it.item.key != entry.item.key && it.item.subject == wanted }
        } == true
    }
    return listed.sortedWith(compareBy<Ranked>({ it.group }, { it.order })).map { it.item }
}

private fun parseTime(text: String): OffsetDateTime? = try {
    OffsetDateTime.parse(text)
} catch (error: DateTimeParseException) {
    null
}

private fun minutesText(minutes: Int): String = when {
    minutes < 60 -> "$minutes min"
    minutes < 48 * 60 -> if (minutes % 60 == 0) "${minutes / 60} h" else "${minutes / 60} h ${minutes % 60} min"
    else -> "${minutes / (24 * 60)} d"
}

// The detail as a sentence: trimmed, with a full stop when it has no closing mark.
private fun sentence(detail: String): String {
    val text = detail.trim()
    if (text.isEmpty()) return ""
    return if (text.last() in ".!?") text else "$text."
}

private fun plural(count: Long, one: String) = if (count == 1L) "1 $one" else "$count ${one}s"

private fun stalledReason(problem: Problem, now: Long): String {
    val first = when {
        problem.summary.startsWith("No seeders") -> "No one is seeding it."
        problem.summary.startsWith("Seeders but no download speed") -> "It has seeders but nothing is arriving."
        problem.summary.startsWith("The tracker can't serve this torrent") -> "The tracker can’t serve this torrent."
        else -> null
    }
    val note = problem.steps.lastOrNull()?.text
    val second = when {
        problem.state == "needs_you" && !note.isNullOrBlank() && note != problem.summary -> note
        problem.openedAt > 0 -> {
            val elapsed = now - problem.openedAt
            val span = when {
                elapsed < 3_600_000 -> plural(maxOf(1, elapsed / 60_000), "minute")
                elapsed < 48 * 3_600_000L -> plural(elapsed / 3_600_000, "hour")
                else -> plural(elapsed / DAY_MS, "day")
            }
            "No progress for $span."
        }
        else -> null
    }
    return listOfNotNull(first, second).joinToString(" ")
}

/** Each running download's share done and its size and speed, keyed as its row. */
fun downloadLive(snapshot: Snapshot): Map<String, DownloadLive> =
    snapshot.torrents.filter { it.goneAt == null && !it.complete }.associate { torrent ->
        val fraction = if (torrent.sizeBytes > 0) (torrent.completedBytes.toDouble() / torrent.sizeBytes).toFloat().coerceIn(0f, 1f) else 0f
        val done = formatBytes(torrent.completedBytes)
        val size = formatBytes(torrent.sizeBytes)
        val first = if (done.substringAfter(' ') == size.substringAfter(' ')) done.substringBefore(' ') else done
        val speed = if (torrent.downRate > 0) " · ${formatSpeed(torrent.downRate)}" else ""
        "torrent:${torrent.hash}" to DownloadLive(fraction, "$first of $size$speed")
    }

/** The heading sentence for [items]: problems first, then what is downloading and roughly how long it will take. */
fun headingSentence(items: List<DownloadItem>): HeadingSentence {
    fun count(vararg kinds: DownloadKind) = items.count { it.kind in kinds }
    val problems = listOfNotNull(
        count(DownloadKind.Stalled).takeIf { it > 0 }?.let { "$it stalled" },
        count(DownloadKind.ImportBlocked).takeIf { it > 0 }?.let { "$it import blocked" },
    ).joinToString(", ").let { if (it.isEmpty()) "" else "$it." }
    val downloading = count(DownloadKind.Downloading)
    val rest = if (downloading > 0) {
        val longest = items.filter { it.kind == DownloadKind.Downloading }.mapNotNull { it.minutesLeft }.maxOrNull()
        val head = if (longest == null) {
            "$downloading downloading."
        } else {
            val time = if (longest < 56) {
                "${(longest + 4) / 5 * 5} minutes"
            } else {
                plural(maxOf(1, (longest / 60.0).roundToInt()).toLong(), "hour")
            }
            "$downloading downloading, about $time left."
        }
        if (problems.isEmpty()) "$head Nothing stalled." else head
    } else {
        val waiting = listOfNotNull(
            count(DownloadKind.Importing).takeIf { it > 0 }?.let { "$it importing" },
            (count(DownloadKind.Searching) + items.count { it.kind == DownloadKind.Queued && it.status != "Paused" })
                .takeIf { it > 0 }?.let { "$it queued" },
            count(DownloadKind.Delayed).takeIf { it > 0 }?.let { "$it delayed" },
        )
        if (waiting.isEmpty()) "Nothing downloading." else "Nothing downloading. ${waiting.joinToString(", ")}."
    }
    return HeadingSentence(problems, rest)
}

/** What OK on [item] offers, the harmless choice first, even when it is the only one; empty for a row that is neither a problem nor delayed. */
fun choicesFor(item: DownloadItem): List<DownloadChoice> {
    val actionable = item.queueId != null && item.service != null
    val choices = when (item.kind) {
        DownloadKind.Stalled, DownloadKind.ImportBlocked -> listOfNotNull(
            DownloadChoice.Leave,
            DownloadChoice.RemoveAndSearch.takeIf { actionable },
            DownloadChoice.Open.takeIf { item.titleId != null },
        )
        DownloadKind.Delayed -> listOfNotNull(
            DownloadChoice.KeepWaiting,
            DownloadChoice.GrabNow.takeIf { actionable },
            DownloadChoice.Open.takeIf { item.titleId != null },
        )
        else -> emptyList()
    }
    return choices
}

/** [items] with those named in [keys] held in that order, and every other item after them in its own order. */
fun frozenOrder(items: List<DownloadItem>, keys: List<String>): List<DownloadItem> {
    val byKey = items.associateBy { it.key }
    val held = keys.toSet()
    return keys.mapNotNull { byKey[it] } + items.filter { it.key !in held }
}

/** Where focus goes when the list changes from [before] to [after]: the same row, else the row now in its place, else the last. */
fun focusAfterRemoval(before: List<String>, focused: String, after: List<String>): String? {
    if (after.isEmpty()) return null
    if (focused in after) return focused
    val index = before.indexOf(focused)
    return if (index < 0 || index >= after.size) after.last() else after[index]
}

/**
 * The tracker line in the confirm step, in plain words that never name the tracker; null when no rule is known or the
 * torrent is not in rTorrent. Removing never deletes the torrent, so every line starts by saying it keeps seeding.
 */
fun adviceSentence(advice: RemovalAdvice): AdviceLine? {
    if (advice.recommendation == "unconfirmed" && advice.hoursLeft == null) return null
    if (advice.seededHours == null) return null
    if (advice.recommendation == "safe") return AdviceLine("The torrent keeps seeding. Deleting it later is safe for your tracker.", risk = false)
    val left = advice.hoursLeft
    if (left != null && left > 0) {
        val hours = ceil(left).toLong()
        val span = when {
            hours == 1L -> "1 more hour"
            hours < 48 -> "$hours more hours"
            else -> "${ceil(left / 24).toLong()} more days"
        }
        return AdviceLine("The torrent keeps seeding. Your tracker wants it seeded for $span, so don’t delete it from rTorrent yet.", risk = true)
    }
    return AdviceLine("The torrent keeps seeding. Your tracker’s rule isn’t met yet, so don’t delete it from rTorrent.", risk = true)
}
