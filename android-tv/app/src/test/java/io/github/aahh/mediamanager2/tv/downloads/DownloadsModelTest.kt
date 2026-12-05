package io.github.aahh.mediamanager2.tv.downloads

import io.github.aahh.mediamanager2.tv.api.RemovalAdvice
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

// Cases ported from tests/production.test.mjs (the web's downloads model and title-page progress), so the TV and the
// web say the same thing about a download.
class DownloadsModelTest {
    private val hash = "CD".repeat(20)
    private fun torrent(
        hash: String = this.hash,
        completedBytes: Long = 400,
        downRate: Long = 0,
        started: Boolean = true,
        active: Boolean = true,
        complete: Boolean = false,
        message: String = "",
        seedersConnected: Int = 2,
        goneAt: Long? = null,
    ) = Torrent(hash, "Movie.2024.1080p", 1000, completedBytes, downRate, 0, started, active, complete, message, 0, seedersConnected, "tracker.example", 0, goneAt)

    private fun item(
        service: String = "radarr",
        queueId: Long = 5,
        downloadId: String? = hash,
        movieId: Int? = 7,
        episodeId: Int? = null,
        label: String = "Movie (2024)",
        status: String = "downloading",
        trackedState: String = "downloading",
        statusMessages: List<StatusMessage> = emptyList(),
    ) = QueueItem(service, queueId, downloadId, movieId, episodeId, null, "Movie.2024.1080p", label, status, "ok", trackedState, statusMessages)

    private fun problem(
        id: Long = 1,
        kind: String = "stalled",
        subject: ProblemSubject = ProblemSubject("torrent", null, this.hash),
        hash: String? = this.hash,
        state: String = "handling",
    ) = Problem(id, kind, subject, hash, state, "No seeders.")

    private fun statusOf(torrent: Torrent, queue: List<QueueItem> = listOf(item()), problems: List<Problem> = emptyList()) =
        buildRows(Snapshot(listOf(torrent), queue, emptyList(), problems))[0].status

    // Reading the wrong state first shows a blocked or stalled download as fine, or a fine one as at risk.
    @Test
    fun aTorrentRowSaysTheMostUrgentThingAboutItsDownload() {
        val blockedItem = item(trackedState = "importBlocked", statusMessages = listOf(StatusMessage("x", listOf("No matching movie."))))
        val cases = listOf(
            Triple(statusOf(torrent(), problems = listOf(problem())), "stalled", "risk"),
            Triple(statusOf(torrent(message = "Tracker: timeout")), "error", "risk"),
            Triple(statusOf(torrent(complete = true), listOf(blockedItem)), "import blocked", "risk"),
            Triple(statusOf(torrent(complete = true), listOf(item(trackedState = "importing"))), "importing", "normal"),
            Triple(statusOf(torrent(complete = true), listOf(item(trackedState = "importPending"))), "waiting to import", "normal"),
            Triple(statusOf(torrent(complete = true), emptyList()), "seeding", "normal"),
            Triple(statusOf(torrent(started = false)), "paused", "normal"),
            Triple(statusOf(torrent(active = false)), "queued", "normal"),
            Triple(statusOf(torrent(downRate = 2000)), "downloading", "normal"),
            Triple(statusOf(torrent(seedersConnected = 0)), "waiting for peers", "risk"),
        )
        cases.forEachIndexed { index, (status, word, tone) -> assertEquals("case $index", word to tone, status.word to status.tone) }
        assertEquals("No matching movie.", statusOf(torrent(complete = true), listOf(blockedItem)).detail)
    }

    // Losing the join shows a download twice, drops a problem, or shows a resolved one.
    @Test
    fun queueItemsAndProblemsJoinTheirDownloadAndTheRestGetRowsOfTheirOwn() {
        val delayed = item(queueId = 6, downloadId = null, movieId = 8, label = "Other (2025)", status = "delay")
        val rows = buildRows(Snapshot(
            torrents = listOf(torrent(), torrent(hash = "EF".repeat(20), goneAt = 1)),
            queue = listOf(item(), delayed),
            grabs = listOf(Grab(hash, "radarr", movieId = 7, byHand = true)),
            problems = listOf(
                problem(id = 2, kind = "import_failed", subject = ProblemSubject("movie", "radarr", "7"), hash = null, state = "needs_you"),
                problem(id = 3, kind = "missing", subject = ProblemSubject("movie", "radarr", "8"), hash = null),
                problem(id = 4, kind = "tracker_down", subject = ProblemSubject("tracker", null, "tracker.example"), hash = null),
                problem(id = 5, state = "resolved"),
            ),
        ))
        assertEquals(
            listOf(
                Triple("torrent:$hash", "Movie (2024)", listOf(2L)),
                Triple("queue:radarr:6", "Other (2025)", listOf(3L)),
                Triple("problem:4", "tracker.example", listOf(4L)),
            ),
            rows.map { Triple(it.key, it.label, it.problems.map { open -> open.id }) },
        )
        assertEquals(5L, rows[0].queueItem?.queueId)
        assertEquals(40, rows[0].progress)
        assertEquals("delayed", rows[1].status.word)
        assertNull(rows[1].progress)
        assertNull(rows[2].queueItem)
    }

    // Applying an event to the wrong service, or keeping a resolved problem, leaves the screen out of date.
    @Test
    fun liveEventsUpdateOnlyWhatTheyName() {
        val snapshot = Snapshot(listOf(torrent()), listOf(item(), item(service = "sonarr", queueId = 9)), emptyList(), listOf(problem()))
        assertEquals(emptyList<Torrent>(), applyEvent(snapshot, LiveEvent.Torrents(TorrentsEvent(gone = listOf(hash)))).torrents)
        assertEquals(listOf(9L), applyEvent(snapshot, LiveEvent.Queue(QueueEvent("radarr"))).queue.map { it.queueId })
        assertEquals(emptyList<Problem>(), applyEvent(snapshot, LiveEvent.ProblemChanged(problem(state = "resolved"))).problems)
        val changed = torrent(completedBytes = 900)
        assertEquals(listOf(changed), applyEvent(snapshot, LiveEvent.Torrents(TorrentsEvent(changed = listOf(changed)))).torrents)
        val imported = Grab(hash, "radarr", movieId = 7, importedAt = 1)
        assertEquals("a grab seeding in rTorrent stays", listOf(imported), applyEvent(snapshot, LiveEvent.GrabChanged(imported)).grabs)
        val gone = applyEvent(snapshot.copy(grabs = listOf(imported)), LiveEvent.Torrents(TorrentsEvent(gone = listOf(hash))))
        assertEquals("an imported grab goes with its torrent", emptyList<Grab>(), gone.grabs)
        assertSame(snapshot.problems, applyEvent(snapshot, LiveEvent.Queue(QueueEvent("radarr"))).problems)
    }

    // Mapping only the first episode of a grab, or keeping imported grabs, turns this red.
    @Test
    fun aGrabGivesEachOfItsEpisodesTheTorrentRowWordAndPercent() {
        val showHash = "EF".repeat(20)
        val downloading = torrent(hash = showHash, downRate = 2000, seedersConnected = 3)
        val grab = Grab(showHash, "sonarr", episodeIds = listOf(11, 12), seriesId = 5)
        fun progressFor(snapshot: Snapshot) = subjectProgress(snapshot, buildRows(snapshot))

        val live = progressFor(Snapshot(torrents = listOf(downloading), grabs = listOf(grab)))
        for (id in listOf(11, 12)) assertEquals(SubjectProgress("downloading", "normal", 40, 2000, LibraryDownloadState.Downloading), live["episode:$id"])
        assertEquals("an imported grab is not live", 0, progressFor(Snapshot(torrents = listOf(downloading), grabs = listOf(grab.copy(importedAt = 1)))).size)
        val delayed = progressFor(Snapshot(queue = listOf(item(service = "sonarr", queueId = 3, downloadId = null, movieId = null, episodeId = 13, status = "delay"))))["episode:13"]
        assertEquals("delayed" to null, delayed?.word to delayed?.percent)
    }

    // Counting an episode once per queue entry and grab, counting one that is not in rTorrent yet, or dropping a film that
    // is only queued turns this red.
    @Test
    fun aTitlesDownloadsCountEachEpisodeOnce() {
        val grab = Grab(hash, "sonarr", episodeIds = listOf(11, 12), seriesId = 5)
        val queued = item(service = "sonarr", queueId = 3, movieId = null, episodeId = 11).copy(seriesId = 5)
        val one = Snapshot(torrents = listOf(torrent()), queue = listOf(queued), grabs = listOf(grab))
        assertEquals(mapOf(5 to ShowDownloading(2, 40)), titleDownloads(one).shows)

        val otherHash = "EF".repeat(20)
        val two = one.copy(
            torrents = one.torrents + torrent(hash = otherHash, completedBytes = 800),
            grabs = one.grabs + Grab(otherHash, "sonarr", episodeIds = listOf(14), seriesId = 5),
        )
        assertEquals(mapOf(5 to ShowDownloading(3, 53)), titleDownloads(two).shows)
        val delayed = item(service = "sonarr", queueId = 4, downloadId = null, movieId = null, episodeId = 13, status = "delay").copy(seriesId = 5)
        assertEquals(mapOf(5 to ShowDownloading(3, 53)), titleDownloads(two.copy(queue = two.queue + delayed)).shows)

        assertEquals(mapOf(7 to 40), titleDownloads(Snapshot(torrents = listOf(torrent()), queue = listOf(item()))).films)
        val films = titleDownloads(Snapshot(queue = listOf(item(queueId = 6, downloadId = null, movieId = 8, status = "delay")))).films
        assertEquals(true, films.containsKey(8))
        assertNull(films[8])

        // Printing "Downloading" for a download that is not running turns this red.
        assertEquals(mapOf("radarr:7" to "Downloading"), titleDownloads(Snapshot(torrents = listOf(torrent()), queue = listOf(item()))).labels)
        val paused = titleDownloads(Snapshot(torrents = listOf(torrent(started = false)), queue = listOf(item())))
        assertEquals(mapOf("radarr:7" to "Paused"), paused.labels)
        assertEquals(true, paused.films.containsKey(7))
        assertEquals(mapOf("radarr:7" to "Stalled"), titleDownloads(Snapshot(listOf(torrent()), listOf(item()), problems = listOf(problem()))).labels)
        assertEquals(mapOf("radarr:8" to "Delayed"), titleDownloads(Snapshot(queue = listOf(item(queueId = 6, downloadId = null, movieId = 8, status = "delay")))).labels)
        val stalledEpisode = Snapshot(
            torrents = listOf(torrent(), torrent(hash = otherHash)),
            grabs = listOf(Grab(hash, "sonarr", episodeIds = listOf(11), seriesId = 5), Grab(otherHash, "sonarr", episodeIds = listOf(14), seriesId = 5)),
            problems = listOf(problem(subject = ProblemSubject("torrent", null, otherHash), hash = otherHash)),
        )
        assertEquals(mapOf("sonarr:5" to "Stalled"), titleDownloads(stalledEpisode).labels)
        // Picking a show's first episode instead of its most urgent one turns this red.
        assertEquals("Stalled", mostUrgentEpisodes(stalledEpisode, subjectProgress(stalledEpisode, buildRows(stalledEpisode)))[5]?.label)

        // Building the Downloading tab's set from anything but libraryDownloads lists a show or film whose only download
        // has finished (seeding, so no state) and turns this red.
        assertEquals(setOf("sonarr:5"), titleDownloads(stalledEpisode).downloading)
        assertEquals(setOf("radarr:7"), paused.downloading)
        val done = torrent(completedBytes = 1000, complete = true)
        val seedingShow = titleDownloads(Snapshot(torrents = listOf(done), grabs = listOf(Grab(hash, "sonarr", episodeIds = listOf(11), seriesId = 5))))
        assertEquals(mapOf(5 to ShowDownloading(1, 100)), seedingShow.shows)
        assertEquals(emptySet<String>(), seedingShow.downloading)
        assertEquals(emptySet<String>(), titleDownloads(Snapshot(torrents = listOf(done), grabs = listOf(Grab(hash, "radarr", movieId = 7)))).downloading)
    }

    // Reading a seeding torrent as a download, a blocked import or an errored torrent as fine, or the calmer episode's
    // state for a show turns this red.
    @Test
    fun aTitlesLibraryDownloadSaysItsMostUrgentState() {
        fun film(state: LibraryDownloadState, percent: Int?, label: String, id: Int = 7) = mapOf("radarr:$id" to LibraryDownload(state, percent, 0, label))
        val done = torrent(completedBytes = 1000, complete = true)
        assertEquals(film(LibraryDownloadState.Downloading, 40, "Downloading"), libraryDownloads(Snapshot(listOf(torrent()), listOf(item()))))
        assertEquals(film(LibraryDownloadState.Stalled, 40, "Stalled"), libraryDownloads(Snapshot(listOf(torrent()), listOf(item()), problems = listOf(problem()))))
        assertEquals(film(LibraryDownloadState.Stalled, 40, "Stalled"), libraryDownloads(Snapshot(listOf(torrent(message = "Tracker gone")), listOf(item()))))
        assertEquals(film(LibraryDownloadState.Blocked, 100, "Import blocked"), libraryDownloads(Snapshot(listOf(done), listOf(item(trackedState = "importBlocked")))))
        assertEquals(film(LibraryDownloadState.Adding, 100, "Importing"), libraryDownloads(Snapshot(listOf(done), listOf(item(trackedState = "importing")))))
        assertEquals(emptyMap<String, LibraryDownload>(), libraryDownloads(Snapshot(listOf(done), listOf(item()))))
        val delayed = item(queueId = 6, downloadId = null, movieId = 8, status = "delay")
        assertEquals(film(LibraryDownloadState.Waiting, null, "Delayed", id = 8), libraryDownloads(Snapshot(queue = listOf(delayed))))

        val otherHash = "EF".repeat(20)
        val show = Snapshot(
            torrents = listOf(torrent(), torrent(hash = otherHash, completedBytes = 800)),
            grabs = listOf(Grab(hash, "sonarr", episodeIds = listOf(11, 12), seriesId = 5), Grab(otherHash, "sonarr", episodeIds = listOf(14), seriesId = 5)),
            problems = listOf(problem(id = 2, subject = ProblemSubject("torrent", null, otherHash), hash = otherHash)),
        )
        assertEquals(mapOf("sonarr:5" to LibraryDownload(LibraryDownloadState.Stalled, 80, 3, "Stalled")), libraryDownloads(show))

        // Calling a stopped torrent stalled for its tracker message when Sonarr and Radarr no longer list it, or wording it
        // other than the Downloads page's "Paused", turns this red.
        val stopped = torrent(started = false, message = "Tracker: timeout")
        assertEquals(film(LibraryDownloadState.Waiting, 40, "Paused"), libraryDownloads(Snapshot(listOf(stopped), grabs = listOf(Grab(hash, "radarr", movieId = 7)))))
        assertEquals(film(LibraryDownloadState.Stalled, 40, "Stalled"), libraryDownloads(Snapshot(listOf(stopped), listOf(item()))))
    }

    // Counting a finished, paused or gone torrent in the side menu's ring, or missing an open stalled problem, turns this red.
    @Test
    fun theSideMenuRingSumsOnlyRunningDownloadsAndMarksAStall() {
        val running = listOf(torrent(), torrent(hash = "EF".repeat(20), completedBytes = 100))
        val finished = torrent(hash = "01".repeat(20), completedBytes = 1000, complete = true)
        val others = listOf(finished, torrent(hash = "02".repeat(20), started = false), torrent(hash = "03".repeat(20), goneAt = 1))
        assertEquals(MenuDownloads(null, false), menuDownloads(Snapshot()))
        assertEquals(0.25f, menuDownloads(Snapshot(torrents = running)).fraction)
        assertEquals(0.25f, menuDownloads(Snapshot(torrents = running + others)).fraction)
        assertNull(menuDownloads(Snapshot(torrents = listOf(finished))).fraction)
        assertEquals(true, menuDownloads(Snapshot(torrents = listOf(torrent()), problems = listOf(problem()))).stalled)
        assertEquals(false, menuDownloads(Snapshot(torrents = listOf(torrent()), problems = listOf(problem(state = "resolved")))).stalled)
        assertEquals(true, menuDownloads(Snapshot(torrents = listOf(torrent(complete = true)), queue = listOf(item(trackedState = "importBlocked")))).stalled)
        assertEquals(false, menuDownloads(Snapshot(torrents = listOf(torrent(seedersConnected = 0)))).stalled)
    }

    // Printing sizes, speeds or times differently from the web turns this red.
    @Test
    fun numbersReadAsOnTheWeb() {
        assertEquals("950 B", formatBytes(950))
        assertEquals("1.5 MB", formatBytes(1_500_000))
        assertEquals("120 GB", formatBytes(120_000_000_000))
        assertEquals("2.0 KB/s", formatSpeed(2000))
        assertEquals("1m", formatDuration(1.0))
        assertEquals("1h 30m", formatDuration(90 * 60_000.0))
        assertEquals("2d 1h", formatDuration(49 * 3_600_000.0))
    }

    private val now = Instant.parse("2026-12-04T20:00:00Z").toEpochMilli()
    private fun hex(pair: String) = pair.repeat(20)
    private fun itemsOf(snapshot: Snapshot, titles: Map<String, DownloadTitle> = emptyMap(), searching: Map<String, String?> = emptyMap()) =
        downloadItems(snapshot, titles, searching, now, ZoneOffset.UTC)
    private fun oneOf(snapshot: Snapshot, titles: Map<String, DownloadTitle> = emptyMap(), searching: Map<String, String?> = emptyMap()) =
        itemsOf(snapshot, titles, searching).single()
    private fun alone(torrent: Torrent) = oneOf(Snapshot(torrents = listOf(torrent)))
    private fun download(kind: DownloadKind, minutes: Int? = null, queueId: Long? = null, service: String? = null, titleId: Int? = null) =
        DownloadItem("k", kind, "T", "", "T", null, "", null, minutes, null, "", null, service, titleId, queueId, null, null)

    // Sorting by anything but kind and then time left, start or finish, or listing a day-old finish or a tracker problem,
    // turns this red; so does frozenOrder following the live sort.
    @Test
    fun theDownloadsPageListsProblemsFirstAndHoldsItsOrderWhenAsked() {
        val (a, b, c, d, e) = listOf("A1", "B2", "C3", "D4", "E5").map(::hex)
        val (f, g, h, i) = listOf("F6", "A7", "B8", "C9").map(::hex)
        val snapshot = Snapshot(
            torrents = listOf(
                torrent(hash = a),
                torrent(hash = h, complete = true, completedBytes = 1000).copy(finishedAtSeconds = (now - 2 * 3_600_000) / 1000),
                torrent(hash = g, active = false),
                torrent(hash = e, downRate = 1),
                torrent(hash = f, seedersConnected = 0),
                torrent(hash = b, complete = true, completedBytes = 1000),
                torrent(hash = d, downRate = 100),
                torrent(hash = i, complete = true, completedBytes = 1000).copy(finishedAtSeconds = (now - 30 * 3_600_000) / 1000),
                torrent(hash = c, complete = true, completedBytes = 1000),
            ),
            queue = listOf(
                item(queueId = 2, downloadId = b, trackedState = "importBlocked"),
                item(queueId = 3, downloadId = c, trackedState = "importing"),
                item(queueId = 8, downloadId = null, status = "delay").copy(estimatedCompletion = "2026-12-04T21:40:00Z"),
            ),
            problems = listOf(
                problem(id = 1, subject = ProblemSubject("torrent", null, a), hash = a),
                problem(id = 9, kind = "tracker_down", subject = ProblemSubject("tracker", null, "tracker.example"), hash = null),
            ),
        )
        val expected = listOf(a, b, c, d, e, f, g).map { "torrent:$it" } + "queue:radarr:8" + "torrent:$h"
        val items = itemsOf(snapshot)
        assertEquals(expected, items.map { it.key })
        val older = expected.dropLast(1).reversed()
        assertEquals(older + "torrent:$h", frozenOrder(items, older + "torrent:gone").map { it.key })
    }

    // Changing a status word, the time-left text, the finish text, or how a title and its episode are read from the
    // label turns this red.
    @Test
    fun eachDownloadSaysItsStatusAndNameInTheTvsWords() {
        fun sized(bytesLeft: Long) = torrent(downRate = 1).copy(sizeBytes = 400 + bytesLeft)
        assertEquals("Stalled", oneOf(Snapshot(listOf(torrent()), problems = listOf(problem()))).status)
        assertEquals("Import blocked", oneOf(Snapshot(listOf(torrent(complete = true)), listOf(item(trackedState = "importBlocked")))).status)
        assertEquals("Importing", oneOf(Snapshot(listOf(torrent(complete = true)), listOf(item(trackedState = "importing")))).status)
        val soon = alone(torrent(completedBytes = 410, downRate = 10))
        assertEquals(Triple("", "1 min", 1), Triple(soon.status, soon.timeLeft, soon.minutesLeft))
        assertEquals("1 h 20 min", alone(sized(80 * 60)).timeLeft)
        assertEquals("2 h", alone(sized(120 * 60)).timeLeft)
        assertEquals("2 d", alone(sized(48 * 3600)).timeLeft)
        val peers = alone(torrent(seedersConnected = 0))
        assertEquals(DownloadKind.Downloading to "Waiting for peers", peers.kind to peers.status)
        assertNull(peers.timeLeft)
        assertEquals("Paused", alone(torrent(started = false)).status)
        assertEquals("Queued", alone(torrent(active = false)).status)
        val delay = item(queueId = 8, downloadId = null, status = "delay")
        val delayed = oneOf(Snapshot(queue = listOf(delay.copy(estimatedCompletion = "2026-12-04T21:40:00+00:00"))))
        assertEquals("Delayed until 21:40" to "21:40", delayed.status to delayed.startsAt)
        val unknown = oneOf(Snapshot(queue = listOf(delay.copy(estimatedCompletion = "soon"))))
        assertEquals("Delayed" to null, unknown.status to unknown.startsAt)
        val seeding = alone(torrent(complete = true, completedBytes = 1000).copy(finishedAtSeconds = (now - 2 * 3_600_000) / 1000))
        assertEquals("Seeding" to "done 2 h ago", seeding.status to seeding.finishedAgo)
        val done = alone(torrent(complete = true, completedBytes = 1000, started = false).copy(finishedAtSeconds = (now - 30 * 60_000) / 1000))
        assertEquals("Done" to "done 30 min ago", done.status to done.finishedAgo)
        assertEquals("Searching again", oneOf(Snapshot(listOf(torrent())), searching = mapOf("torrent:$hash" to "radarr:movie:7")).status)

        fun names(row: DownloadItem) = Triple(row.title, row.line, row.fullName)
        val episode = item(service = "sonarr", movieId = null, episodeId = 21, label = "Harrow Point S02E09").copy(seriesId = 4)
        assertEquals(Triple("Harrow Point", "S2 E9", "Harrow Point S2 E9"), names(oneOf(Snapshot(listOf(torrent()), listOf(episode)))))
        val pack = episode.copy(label = "Harrow Point S02E01 and 2 more")
        assertEquals(Triple("Harrow Point", "S2 E1 and 2 more", "Harrow Point S2 E1 and 2 more"), names(oneOf(Snapshot(listOf(torrent()), listOf(pack)))))
        val heat = oneOf(Snapshot(listOf(torrent()), listOf(item())), titles = mapOf("radarr:7" to DownloadTitle("Heat", 1995, "/poster.jpg")))
        assertEquals(Triple("Heat", "Film · 1995", "Heat"), names(heat))
        assertEquals("/poster.jpg", heat.posterPath)
        assertEquals(Triple("Movie", "Film · 2024", "Movie"), names(oneOf(Snapshot(listOf(torrent()), listOf(item())))))
        val bare = alone(torrent())
        assertEquals(Triple("Movie.2024.1080p", "", "Movie.2024.1080p"), names(bare))
        assertNull(bare.service)
    }

    // Rewording a server summary differently, dropping the server's last note, or miscounting the time without progress
    // turns this red.
    @Test
    fun aProblemRowSaysWhyInOneSentence() {
        fun stalled(change: (Problem) -> Problem) = oneOf(Snapshot(listOf(torrent()), problems = listOf(change(problem())))).reason
        assertEquals("No one is seeding it.", stalled { it.copy(summary = "No seeders for an hour. (Movie.2024.1080p)") })
        assertEquals("It has seeders but nothing is arriving.", stalled { it.copy(summary = "Seeders but no download speed, even after asking.") })
        assertEquals("The tracker can’t serve this torrent.", stalled { it.copy(summary = "The tracker can't serve this torrent. (Movie)") })
        val gaveUp = listOf(ProblemStep(1, "problem", "No seeders."), ProblemStep(2, "result", "Gave up after 3 different releases."))
        assertEquals(
            "No one is seeding it. Gave up after 3 different releases.",
            stalled { it.copy(state = "needs_you", steps = gaveUp, openedAt = now - 3_600_000) },
        )
        assertEquals("No one is seeding it. No progress for 2 hours.", stalled { it.copy(openedAt = now - 2 * 3_600_000) })
        assertEquals("", stalled { it.copy(summary = "Something else.") })
        assertEquals("Tracker: timeout.", alone(torrent(message = "Tracker: timeout")).reason)
        val blocked = item(trackedState = "importBlocked", statusMessages = listOf(StatusMessage("x", listOf("No matching movie"))))
        assertEquals("No matching movie. Import it by hand on the web.", oneOf(Snapshot(listOf(torrent(complete = true)), listOf(blocked))).reason)
        val silent = oneOf(Snapshot(listOf(torrent(complete = true)), listOf(item(trackedState = "importBlocked"))))
        assertEquals("Import it by hand on the web.", silent.reason)
    }

    // Counting the wrong kinds, rounding the time differently, or dropping "Nothing stalled." turns this red.
    @Test
    fun theHeadingSentenceCountsProblemsThenTheWait() {
        val four = listOf(6, 14, 22, 48).map { download(DownloadKind.Downloading, it) }
        assertEquals(HeadingSentence("1 stalled.", "4 downloading, about 50 minutes left."), headingSentence(listOf(download(DownloadKind.Stalled)) + four))
        val problems = List(2) { download(DownloadKind.Stalled) } + download(DownloadKind.ImportBlocked)
        assertEquals("2 stalled, 1 import blocked.", headingSentence(problems + four).problems)
        assertEquals(HeadingSentence("", "4 downloading, about 50 minutes left. Nothing stalled."), headingSentence(four))
        assertEquals("1 downloading, about 1 hour left. Nothing stalled.", headingSentence(listOf(download(DownloadKind.Downloading, 57))).rest)
        assertEquals("1 downloading, about 2 hours left. Nothing stalled.", headingSentence(listOf(download(DownloadKind.Downloading, 100))).rest)
        assertEquals("2 downloading. Nothing stalled.", headingSentence(List(2) { download(DownloadKind.Downloading) }).rest)
        val waiting = listOf(DownloadKind.Importing, DownloadKind.Queued, DownloadKind.Searching, DownloadKind.Finished).map { download(it) }
        assertEquals(HeadingSentence("", "Nothing downloading. 1 importing, 2 queued."), headingSentence(waiting))
        assertEquals(HeadingSentence("", "Nothing downloading."), headingSentence(listOf(download(DownloadKind.Finished))))
        assertEquals(HeadingSentence("", "Nothing downloading."), headingSentence(emptyList()))
        // Counting a paused row as queued turns this red.
        assertEquals(HeadingSentence("", "Nothing downloading."), headingSentence(listOf(download(DownloadKind.Queued).copy(status = "Paused"))))
    }

    // Offering an action the server cannot take, putting the harmless choice anywhere but first, or dropping the harmless
    // choice when it is the only one, turns this red.
    @Test
    fun okOffersOnlyTheChoicesThatCanWork() {
        val stalled = download(DownloadKind.Stalled, queueId = 5, service = "sonarr", titleId = 4)
        assertEquals(listOf(DownloadChoice.Leave, DownloadChoice.RemoveAndSearch, DownloadChoice.Open), choicesFor(stalled))
        assertEquals(listOf(DownloadChoice.Leave, DownloadChoice.Open), choicesFor(stalled.copy(queueId = null)))
        assertEquals(listOf(DownloadChoice.Leave), choicesFor(stalled.copy(queueId = null, titleId = null)))
        val delayed = stalled.copy(kind = DownloadKind.Delayed)
        assertEquals(listOf(DownloadChoice.KeepWaiting, DownloadChoice.GrabNow, DownloadChoice.Open), choicesFor(delayed))
        assertEquals(listOf(DownloadChoice.KeepWaiting), choicesFor(delayed.copy(queueId = null, titleId = null)))
        assertEquals(emptyList<DownloadChoice>(), choicesFor(stalled.copy(kind = DownloadKind.Downloading)))
    }

    // Calling a finished torrent stalled because of what its tracker says, or hiding an unfinished one, turns this red.
    @Test
    fun aTrackerMessageMakesOnlyAnUnfinishedOrStillQueuedTorrentStalled() {
        val timeout = torrent(message = "Tracker: [Timeout was reached]")
        val unfinished = Snapshot(torrents = listOf(timeout))
        val stuck = oneOf(unfinished)
        assertEquals(DownloadKind.Stalled to "Tracker: [Timeout was reached].", stuck.kind to stuck.reason)
        assertEquals(MenuDownloads(0.4f, true), menuDownloads(unfinished))
        val recent = Snapshot(torrents = listOf(timeout.copy(complete = true, completedBytes = 1000, finishedAtSeconds = (now - 2 * 3_600_000) / 1000)))
        assertEquals(DownloadKind.Finished, oneOf(recent).kind)
        assertFalse(menuDownloads(recent).stalled)
        val old = Snapshot(torrents = listOf(timeout.copy(complete = true, completedBytes = 1000, finishedAtSeconds = (now - 30 * 3_600_000) / 1000)))
        assertEquals(emptyList<DownloadItem>(), itemsOf(old))
        assertEquals(DownloadKind.Stalled, oneOf(recent.copy(queue = listOf(item()))).kind)

        // Removing `!row.downloading` from needsAttention, or counting a paused row as queued, turns this red.
        val hashCheck = "Download registered as completed, but hash check returned unfinished chunks."
        val stopped = Snapshot(torrents = listOf(timeout.copy(started = false, active = false, completedBytes = 0, message = hashCheck)))
        val paused = oneOf(stopped)
        assertEquals(Triple(DownloadKind.Queued, "Paused", ""), Triple(paused.kind, paused.status, paused.reason))
        assertFalse(menuDownloads(stopped).stalled)
        assertEquals(HeadingSentence("", "Nothing downloading."), headingSentence(itemsOf(stopped)))
        val listed = oneOf(stopped.copy(queue = listOf(item())))
        assertEquals(DownloadKind.Stalled to hashCheck, listed.kind to listed.reason)
    }

    // Moving focus to the start, or nowhere, when the focused row goes turns this red.
    @Test
    fun focusTakesThePlaceOfARowThatWent() {
        val before = listOf("a", "b", "c")
        assertEquals("b", focusAfterRemoval(before, "b", listOf("c", "b")))
        assertEquals("c", focusAfterRemoval(before, "b", listOf("a", "c")))
        assertEquals("b", focusAfterRemoval(before, "c", listOf("a", "b")))
        assertNull(focusAfterRemoval(before, "a", emptyList()))
    }

    // Naming the tracker, rounding the time down, or showing a line with no known rule turns this red.
    @Test
    fun theTrackerAdviceIsPlainAndNeverNamesTheTracker() {
        val json = Json { ignoreUnknownKeys = true }
        fun advice(recommendation: String, hoursLeft: String, seededHours: String = "2") = json.decodeFromString(
            RemovalAdvice.serializer(),
            """{"recommendation":"$recommendation","reason":"tracker.example wants 72 h","globalRatio":"tracker.example 1.0",
                "host":"tracker.example","requiredHours":72,"ruleHours":72,"seededHours":$seededHours,"hoursLeft":$hoursLeft,
                "detail":"tracker.example"}""",
        )
        val lines = listOf(
            adviceSentence(advice("safe", "0")),
            adviceSentence(advice("keep", "70.5")),
            adviceSentence(advice("keep", "5.2")),
            adviceSentence(advice("keep", "null")),
        )
        assertEquals(AdviceLine("The torrent keeps seeding. Deleting it later is safe for your tracker.", false), lines[0])
        assertEquals(
            AdviceLine("The torrent keeps seeding. Your tracker wants it seeded for 3 more days, so don’t delete it from rTorrent yet.", true),
            lines[1],
        )
        assertEquals(true, lines[2]?.text?.contains("for 6 more hours,"))
        assertEquals(AdviceLine("The torrent keeps seeding. Your tracker’s rule isn’t met yet, so don’t delete it from rTorrent.", true), lines[3])
        assertNull(adviceSentence(advice("unconfirmed", "null")))
        assertNull(adviceSentence(advice("keep", "10", seededHours = "null")))
        for (line in lines) assertFalse(line!!.text.contains("tracker.example"))
    }
}
