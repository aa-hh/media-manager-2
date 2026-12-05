package io.github.aahh.mediamanager2.tv.downloads

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToLong
import kotlinx.serialization.Serializable

// A port of src/client/downloads/model.ts (shapes, applyEvent, buildRows) and src/client/library/progress.ts
// (subjectProgress), so the TV says exactly what the web says about a download. Only the fields the TV shows are kept;
// unknown fields are ignored. Keep the two in step: a change to the web's rules belongs here too.

@Serializable
data class Torrent(
    val hash: String,
    val name: String = "",
    val sizeBytes: Long = 0,
    val completedBytes: Long = 0,
    val downRate: Long = 0,
    val upRate: Long = 0,
    val started: Boolean = false,
    val active: Boolean = false,
    val complete: Boolean = false,
    val message: String = "",
    val ratioThousandths: Long = 0,
    val seedersConnected: Int = 0,
    val trackerHost: String? = null,
    val seedingSeconds: Long = 0,
    val goneAt: Long? = null,
    val finishedAtSeconds: Long = 0,
)

@Serializable
data class StatusMessage(val title: String = "", val messages: List<String> = emptyList())

@Serializable
data class QueueItem(
    val service: String,
    val queueId: Long,
    val downloadId: String? = null,
    val movieId: Int? = null,
    val episodeId: Int? = null,
    val seriesId: Int? = null,
    val title: String = "",
    val label: String = "",
    val status: String = "",
    val trackedStatus: String = "",
    val trackedState: String = "",
    val statusMessages: List<StatusMessage> = emptyList(),
    val errorMessage: String = "",
    val indexer: String = "",
    val quality: String = "",
    val estimatedCompletion: String? = null,
)

@Serializable
data class Grab(
    val hash: String,
    val service: String,
    val movieId: Int? = null,
    val episodeIds: List<Int> = emptyList(),
    val seriesId: Int? = null,
    val importedAt: Long? = null,
    val failedAt: Long? = null,
    val byHand: Boolean = false,
)

@Serializable
data class ProblemSubject(val type: String, val service: String? = null, val id: String)

@Serializable
data class ProblemStep(val at: Long = 0, val kind: String = "", val text: String = "")

/** `state` is `handling`, `needs_you` or `resolved`. */
@Serializable
data class Problem(
    val id: Long,
    val kind: String,
    val subject: ProblemSubject,
    val hash: String? = null,
    val state: String,
    val summary: String = "",
    val openedAt: Long = 0,
    val steps: List<ProblemStep> = emptyList(),
)

/** `GET /api/downloads`. */
@Serializable
data class Snapshot(
    val torrents: List<Torrent> = emptyList(),
    val queue: List<QueueItem> = emptyList(),
    val grabs: List<Grab> = emptyList(),
    val problems: List<Problem> = emptyList(),
)

@Serializable
data class TorrentsEvent(val changed: List<Torrent> = emptyList(), val gone: List<String> = emptyList())

@Serializable
data class QueueEvent(val service: String, val items: List<QueueItem> = emptyList())

/** A parsed live event; the stream's types are `torrents`, `queue`, `grab` and `problem`. */
sealed interface LiveEvent {
    data class Torrents(val value: TorrentsEvent) : LiveEvent
    data class Queue(val value: QueueEvent) : LiveEvent
    data class GrabChanged(val value: Grab) : LiveEvent
    data class ProblemChanged(val value: Problem) : LiveEvent
}

/** `tone` is `normal` or `risk`. */
data class Status(val word: String, val tone: String, val detail: String)

/**
 * One download, as the web's Downloads row: [progress] is null while the release is not in rTorrent yet. [complete] is
 * true for a torrent rTorrent has finished.
 */
data class Row(
    val key: String,
    val label: String,
    val progress: Int?,
    val timeLeft: String,
    val status: Status,
    val problems: List<Problem>,
    val queueItem: QueueItem?,
    val downRate: Long,
    val downloading: Boolean,
    val complete: Boolean,
)

/** What a title page shows for an episode or film: the row's status word and tone, its percent and speed. */
data class SubjectProgress(val word: String, val tone: String, val percent: Int?, val downRate: Long, val state: LibraryDownloadState?)

val SubjectProgress.label: String? get() = downloadWord(state, word)

private val UNITS = listOf("B", "KB", "MB", "GB", "TB")

fun formatBytes(bytes: Long): String {
    var value = bytes.toDouble()
    var unit = 0
    while (value >= 1000 && unit < UNITS.size - 1) {
        value /= 1000
        unit += 1
    }
    val number = if (value >= 100 || unit == 0) value.roundToLong().toString() else String.format(java.util.Locale.ROOT, "%.1f", value)
    return "$number ${UNITS[unit]}"
}

fun formatSpeed(bytesPerSecond: Long) = "${formatBytes(bytesPerSecond)}/s"

fun formatDuration(milliseconds: Double): String {
    val minutes = maxOf(0L, ceil(milliseconds / 60_000).toLong())
    if (minutes < 60) return "${minutes}m"
    val hours = minutes / 60
    if (hours < 48) return "${hours}h ${minutes % 60}m"
    return "${hours / 24}d ${hours % 24}h"
}

// Sonarr and Radarr name blocked imports in their status messages; the first line says why in their own words.
private fun queueReason(item: QueueItem) = item.statusMessages.flatMap { it.messages }.firstOrNull() ?: item.errorMessage

private fun labelFor(items: List<QueueItem>, fallback: String): String {
    val labels = items.map { it.label }.filter { it.isNotEmpty() }.distinct()
    return when (labels.size) {
        0 -> fallback
        1 -> labels[0]
        else -> "${labels[0]} and ${labels.size - 1} more"
    }
}

private fun torrentStatus(torrent: Torrent, items: List<QueueItem>, problems: List<Problem>): Status {
    if (problems.any { it.kind == "stalled" }) return Status("stalled", "risk", "${torrent.seedersConnected} seeders connected")
    if (torrent.message.isNotEmpty()) return Status("error", "risk", torrent.message)
    val blocked = items.firstOrNull {
        it.trackedState == "importBlocked" || it.trackedState == "failedPending" || (it.trackedStatus == "warning" && torrent.complete)
    }
    if (blocked != null) return Status("import blocked", "risk", queueReason(blocked))
    if (items.any { it.trackedState == "importing" }) return Status("importing", "normal", "into the library folder")
    if (torrent.complete) {
        if (items.any { it.trackedState == "importPending" }) return Status("waiting to import", "normal", "")
        return Status("seeding", "normal", if (torrent.upRate > 0) "${formatSpeed(torrent.upRate)} up" else "")
    }
    if (!torrent.started) return Status("paused", "normal", "")
    if (!torrent.active) return Status("queued", "normal", "in rTorrent's queue")
    if (torrent.downRate > 0) return Status("downloading", "normal", formatSpeed(torrent.downRate))
    return Status("waiting for peers", if (torrent.seedersConnected == 0) "risk" else "normal", "${torrent.seedersConnected} seeders connected")
}

private fun problemKeysFor(service: String, items: List<QueueItem>, grab: Grab?): Set<String> {
    val keys = mutableSetOf<String>()
    for (item in items) {
        item.movieId?.let { keys += "movie:$service:$it" }
        item.episodeId?.let { keys += "episode:$service:$it" }
    }
    grab?.movieId?.let { keys += "movie:$service:$it" }
    grab?.episodeIds?.forEach { keys += "episode:$service:$it" }
    return keys
}

private val CAMEL = Regex("([a-z])([A-Z])")

/**
 * One row per download: a torrent in rTorrent with what Sonarr or Radarr know of it, or a queue entry rTorrent doesn't
 * have yet. Each open problem joins the row it is about; problems about no download get a row of their own.
 */
fun buildRows(snapshot: Snapshot): List<Row> {
    val grabs = snapshot.grabs.associateBy { it.hash }
    val torrentHashes = snapshot.torrents.filter { it.goneAt == null }.map { it.hash }.toSet()
    val queueByHash = LinkedHashMap<String, MutableList<QueueItem>>()
    val queueWithoutTorrent = mutableListOf<List<QueueItem>>()
    val looseByDownload = LinkedHashMap<String, MutableList<QueueItem>>()
    for (item in snapshot.queue) {
        val download = item.downloadId
        when {
            download != null && download in torrentHashes -> queueByHash.getOrPut(download) { mutableListOf() } += item
            download != null -> looseByDownload.getOrPut("${item.service}:$download") { mutableListOf() } += item
            else -> queueWithoutTorrent += listOf(item)
        }
    }
    queueWithoutTorrent += looseByDownload.values

    val unclaimed = LinkedHashMap<Problem, String>()
    for (problem in snapshot.problems) {
        if (problem.state != "resolved") unclaimed[problem] = "${problem.subject.type}:${problem.subject.service ?: ""}:${problem.subject.id}"
    }
    fun claim(hash: String?, keys: Set<String>): List<Problem> {
        val found = mutableListOf<Problem>()
        val iterator = unclaimed.entries.iterator()
        while (iterator.hasNext()) {
            val (problem, subjectKey) = iterator.next()
            val byHash = hash != null && (problem.hash == hash || (problem.subject.type == "torrent" && problem.subject.id == hash))
            if (byHash || subjectKey in keys) {
                found += problem
                iterator.remove()
            }
        }
        return found
    }

    val rows = mutableListOf<Row>()
    for (torrent in snapshot.torrents) {
        if (torrent.goneAt != null) continue
        val items = queueByHash[torrent.hash].orEmpty()
        val grab = grabs[torrent.hash]
        val service = items.firstOrNull()?.service ?: grab?.service
        val problems = claim(torrent.hash, if (service == null) emptySet() else problemKeysFor(service, items, grab))
        val remaining = torrent.sizeBytes - torrent.completedBytes
        rows += Row(
            key = "torrent:${torrent.hash}",
            label = labelFor(items, torrent.name),
            progress = if (torrent.sizeBytes > 0) floor(torrent.completedBytes.toDouble() / torrent.sizeBytes * 100).toInt() else 0,
            timeLeft = when {
                torrent.complete -> ""
                torrent.downRate > 0 -> formatDuration(remaining.toDouble() / torrent.downRate * 1000)
                else -> "–"
            },
            status = torrentStatus(torrent, items, problems),
            problems = problems,
            queueItem = items.firstOrNull(),
            downRate = torrent.downRate,
            downloading = !torrent.complete && torrent.started,
            complete = torrent.complete,
        )
    }
    for (items in queueWithoutTorrent) {
        val item = items.first()
        val grab = item.downloadId?.let { grabs[it] }
        rows += Row(
            key = "queue:${item.service}:${item.queueId}",
            label = labelFor(items, item.title),
            progress = null,
            timeLeft = "",
            status = when {
                item.status == "delay" -> Status("delayed", "normal", "")
                item.trackedStatus == "warning" || item.trackedStatus == "error" ->
                    Status(if (item.status == "failed") "failed" else "warning", "risk", queueReason(item))
                else -> Status(item.status.replace(CAMEL, "$1 $2").lowercase(), "normal", "")
            },
            problems = claim(item.downloadId, problemKeysFor(item.service, items, grab)),
            queueItem = item,
            downRate = 0,
            downloading = false,
            complete = false,
        )
    }
    for (problem in unclaimed.keys) {
        val subject = problem.subject
        val service = when (subject.service) {
            null -> ""
            "sonarr" -> "Sonarr "
            else -> "Radarr "
        }
        rows += Row(
            key = "problem:${problem.id}",
            label = if (subject.type == "dependency" || subject.type == "tracker") subject.id else "$service${subject.type} ${subject.id}",
            progress = null,
            timeLeft = "",
            status = Status(problem.kind.replace('_', ' '), "risk", ""),
            problems = listOf(problem),
            queueItem = null,
            downRate = 0,
            downloading = false,
            complete = false,
        )
    }
    return rows
}

// The grabs worth keeping, as the server chooses them for /api/downloads: still downloading, or still seeding in rTorrent.
private fun stillWanted(grab: Grab, liveHashes: Set<String>) = (grab.importedAt == null && grab.failedAt == null) || grab.hash in liveHashes

private fun liveHashesOf(torrents: List<Torrent>) = torrents.filter { it.goneAt == null }.map { it.hash }.toSet()

fun applyEvent(snapshot: Snapshot, event: LiveEvent): Snapshot = when (event) {
    is LiveEvent.Torrents -> {
        val byHash = LinkedHashMap<String, Torrent>()
        snapshot.torrents.forEach { byHash[it.hash] = it }
        event.value.changed.forEach { byHash[it.hash] = it }
        event.value.gone.forEach { byHash.remove(it) }
        val torrents = byHash.values.toList()
        val liveHashes = liveHashesOf(torrents)
        snapshot.copy(torrents = torrents, grabs = snapshot.grabs.filter { stillWanted(it, liveHashes) })
    }
    is LiveEvent.Queue -> snapshot.copy(queue = snapshot.queue.filter { it.service != event.value.service } + event.value.items)
    is LiveEvent.GrabChanged -> {
        val others = snapshot.grabs.filter { it.hash != event.value.hash }
        snapshot.copy(grabs = if (stillWanted(event.value, liveHashesOf(snapshot.torrents))) others + event.value else others)
    }
    is LiveEvent.ProblemChanged -> {
        val others = snapshot.problems.filter { it.id != event.value.id }
        snapshot.copy(problems = if (event.value.state == "resolved") others else others + event.value)
    }
}

/** Progress keyed `episode:<id>` and `movie:<id>` (Sonarr and Radarr ids), from the queue and the open grabs. */
fun subjectProgress(snapshot: Snapshot, rows: List<Row>): Map<String, SubjectProgress> {
    val byKey = rows.associateBy { it.key }
    val result = LinkedHashMap<String, SubjectProgress>()
    val grabHashes = snapshot.grabs.map { it.hash }.toSet()
    fun set(key: String, row: Row) {
        result[key] = SubjectProgress(row.status.word, row.status.tone, row.progress, row.downRate, downloadState(row, grabHashes))
    }
    for (item in snapshot.queue) {
        val row = item.downloadId?.let { byKey["torrent:$it"] }
            ?: byKey["queue:${item.service}:${item.queueId}"]
            ?: rows.firstOrNull { item.downloadId != null && it.queueItem?.service == item.service && it.queueItem.downloadId == item.downloadId }
            ?: continue
        item.episodeId?.let { set("episode:$it", row) }
        item.movieId?.let { set("movie:$it", row) }
    }
    for (grab in snapshot.grabs) {
        if (grab.importedAt != null || grab.failedAt != null) continue
        val row = byKey["torrent:${grab.hash}"] ?: continue
        grab.episodeIds.forEach { set("episode:$it", row) }
        grab.movieId?.let { set("movie:$it", row) }
    }
    return result
}

/** A show's episodes downloading right now, and their mean percent. */
data class ShowDownloading(val episodes: Int, val percent: Int)

/** What the Films and TV pages mark as downloading: films by Radarr id (percent null until rTorrent has it), shows by Sonarr id. */
data class TitleDownloads(
    val films: Map<Int, Int?> = emptyMap(),
    val shows: Map<Int, ShowDownloading> = emptyMap(),
    /** The printed word per title, keyed `radarr:<movie id>` and `sonarr:<series id>`; a show takes its most urgent episode's. */
    val labels: Map<String, String> = emptyMap(),
    /** The titles on the Downloading tab, keyed as [labels]: those [libraryDownloads] keeps, as Library's Downloading chip does. */
    val downloading: Set<String> = emptySet(),
)

// `shows` ports downloadingByShow from src/client/library/progress.ts: an episode counts once per show, and only once it
// has a percent. The web shows only the count; the mean percent is the TV's own figure, so it is not part of the port.
fun titleDownloads(snapshot: Snapshot): TitleDownloads {
    val progress = subjectProgress(snapshot, buildRows(snapshot))
    val films = LinkedHashMap<Int, Int?>()
    val labels = LinkedHashMap<String, String>()
    for ((key, value) in progress) {
        if (!key.startsWith("movie:")) continue
        val id = key.removePrefix("movie:").toInt()
        films[id] = value.percent
        value.label?.let { labels["radarr:$id"] = it }
    }
    val episodes = LinkedHashMap<Int, LinkedHashMap<Int, Int>>()
    fun add(seriesId: Int?, episodeId: Int?) {
        if (seriesId == null || episodeId == null) return
        val percent = progress["episode:$episodeId"]?.percent ?: return
        episodes.getOrPut(seriesId) { LinkedHashMap() }[episodeId] = percent
    }
    for (item in snapshot.queue) add(item.seriesId, item.episodeId)
    for (grab in snapshot.grabs) grab.episodeIds.forEach { add(grab.seriesId, it) }
    val shows = episodes.mapValues { (_, percents) -> ShowDownloading(percents.size, percents.values.sum() / percents.size) }
    for ((seriesId, value) in mostUrgentEpisodes(snapshot, progress)) value.label?.let { labels["sonarr:$seriesId"] = it }
    return TitleDownloads(films, shows, labels, libraryDownloads(snapshot, progress).keys)
}

/**
 * Each show's most urgent download by Sonarr id: of its episodes with a percent and a state, in the queue then the open
 * grabs, the one whose state comes first in [LibraryDownloadState]'s order (the first such episode on a tie).
 */
fun mostUrgentEpisodes(snapshot: Snapshot, progress: Map<String, SubjectProgress>): Map<Int, SubjectProgress> {
    val result = LinkedHashMap<Int, SubjectProgress>()
    fun add(seriesId: Int?, episodeId: Int?) {
        if (seriesId == null || episodeId == null) return
        val value = progress["episode:$episodeId"] ?: return
        if (value.percent == null) return
        val state = value.state ?: return
        val current = result[seriesId]?.state
        if (current == null || state < current) result[seriesId] = value
    }
    for (item in snapshot.queue) add(item.seriesId, item.episodeId)
    for (grab in snapshot.grabs) grab.episodeIds.forEach { add(grab.seriesId, it) }
    return result
}

// The one download state every TV page reads, most urgent first; null means not a download any more.
enum class LibraryDownloadState { Stalled, Blocked, Downloading, Adding, Waiting }

/** [label] is the printed word of the first download in [state], from [downloadWord]. */
data class LibraryDownload(val state: LibraryDownloadState, val percent: Int?, val episodes: Int, val label: String)

/** Keyed `radarr:<movie id>` and `sonarr:<series id>`; a title with nothing downloading is left out. */
fun libraryDownloads(snapshot: Snapshot, progress: Map<String, SubjectProgress> = subjectProgress(snapshot, buildRows(snapshot))): Map<String, LibraryDownload> {
    val subjects = LinkedHashMap<String, LinkedHashMap<String, SubjectProgress>>()
    for ((key, value) in progress) {
        if (key.startsWith("movie:")) subjects.getOrPut("radarr:${key.removePrefix("movie:")}") { LinkedHashMap() }[key] = value
    }
    fun add(seriesId: Int?, episodeId: Int?) {
        if (seriesId == null || episodeId == null) return
        val value = progress["episode:$episodeId"] ?: return
        subjects.getOrPut("sonarr:$seriesId") { LinkedHashMap() }["episode:$episodeId"] = value
    }
    for (item in snapshot.queue) add(item.seriesId, item.episodeId)
    for (grab in snapshot.grabs) grab.episodeIds.forEach { add(grab.seriesId, it) }

    val result = LinkedHashMap<String, LibraryDownload>()
    for ((title, byKey) in subjects) {
        val kept = byKey.mapNotNull { (key, value) -> value.state?.let { Triple(key, it, value) } }
        val state = kept.minOfOrNull { it.second } ?: continue
        val inState = kept.filter { it.second == state }
        val percents = inState.mapNotNull { it.third.percent }
        val percent = if (percents.isEmpty()) null else percents.sum() / percents.size
        result[title] = LibraryDownload(state, percent, kept.count { it.first.startsWith("episode:") }, inState.first().third.label!!)
    }
    return result
}

// The web has no such figure, so this is not part of the port: the side menu's ring and its mark, which covers stalled
// and import-blocked downloads.
data class MenuDownloads(val fraction: Float?, val stalled: Boolean)

/**
 * Whether a row needs the owner: any risk but waiting for peers. A torrent rTorrent has finished or stopped, that Sonarr
 * and Radarr no longer list, is not a download any more whatever rTorrent's message says, because the server only calls
 * a started, unfinished torrent stalled. A row of its own for a problem counts only for a stalled problem about a
 * download this app grabbed ([grabHashes]).
 */
fun needsAttention(row: Row, grabHashes: Set<String>): Boolean {
    if (row.key.startsWith("problem:")) {
        val problem = row.problems.singleOrNull() ?: return false
        return problem.kind == "stalled" && problem.hash != null && problem.hash in grabHashes
    }
    return row.status.tone == "risk" && row.status.word != "waiting for peers" &&
        !(row.status.word == "error" && !row.downloading && row.queueItem == null)
}

/** The one download state every TV page reads; null means not a download any more. */
fun downloadState(row: Row, grabHashes: Set<String>): LibraryDownloadState? {
    val word = row.status.word
    return when {
        row.key.startsWith("problem:") -> if (needsAttention(row, grabHashes)) LibraryDownloadState.Stalled else null
        word == "import blocked" -> LibraryDownloadState.Blocked
        needsAttention(row, grabHashes) -> LibraryDownloadState.Stalled
        word == "importing" || word == "waiting to import" -> LibraryDownloadState.Adding
        word == "seeding" || (word == "error" && row.complete) -> null
        row.downloading && (word == "downloading" || word == "waiting for peers") -> LibraryDownloadState.Downloading
        else -> LibraryDownloadState.Waiting
    }
}

/** The one word every TV page prints for a download's state; [word] is the row's status word. */
fun downloadWord(state: LibraryDownloadState?, word: String): String? = when (state) {
    null -> null
    LibraryDownloadState.Stalled -> "Stalled"
    LibraryDownloadState.Blocked -> "Import blocked"
    LibraryDownloadState.Adding -> "Importing"
    LibraryDownloadState.Downloading -> "Downloading"
    LibraryDownloadState.Waiting -> when (word) {
        "paused", "error" -> "Paused"
        "delayed" -> "Delayed"
        else -> "Queued"
    }
}

/** Words from [downloadWord] for a download that is over, printed without a percent: a show's percent is a mean of its episodes, so "Import blocked 55%" would mislead (and does not fit a 127 wide card). */
val wordsWithoutPercent = setOf("Import blocked", "Importing")

fun menuDownloads(snapshot: Snapshot): MenuDownloads {
    val downloading = snapshot.torrents.filter { it.goneAt == null && !it.complete && it.started }
    val size = downloading.sumOf { it.sizeBytes }
    val fraction = if (size > 0) (downloading.sumOf { it.completedBytes }.toDouble() / size).toFloat().coerceIn(0f, 1f) else null
    val grabHashes = snapshot.grabs.map { it.hash }.toSet()
    return MenuDownloads(fraction, buildRows(snapshot).any { needsAttention(it, grabHashes) })
}
