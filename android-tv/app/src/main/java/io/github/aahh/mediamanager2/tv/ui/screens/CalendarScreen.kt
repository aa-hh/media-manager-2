package io.github.aahh.mediamanager2.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import io.github.aahh.mediamanager2.tv.api.ApiResult
import io.github.aahh.mediamanager2.tv.api.CalendarEntry
import io.github.aahh.mediamanager2.tv.api.CalendarReply
import io.github.aahh.mediamanager2.tv.api.HeroAnswer
import io.github.aahh.mediamanager2.tv.api.LibraryApi
import io.github.aahh.mediamanager2.tv.api.ServerClient
import io.github.aahh.mediamanager2.tv.downloads.DownloadsFeed
import io.github.aahh.mediamanager2.tv.downloads.DownloadsState
import io.github.aahh.mediamanager2.tv.downloads.buildRows
import io.github.aahh.mediamanager2.tv.downloads.subjectProgress
import io.github.aahh.mediamanager2.tv.ui.DiscoverRoute
import io.github.aahh.mediamanager2.tv.ui.Route
import io.github.aahh.mediamanager2.tv.ui.Tokens
import io.github.aahh.mediamanager2.tv.ui.browse.CalendarRow
import io.github.aahh.mediamanager2.tv.ui.browse.EmptyRails
import io.github.aahh.mediamanager2.tv.ui.browse.Hero
import io.github.aahh.mediamanager2.tv.ui.browse.HomeRowsPage
import io.github.aahh.mediamanager2.tv.ui.browse.Rail
import io.github.aahh.mediamanager2.tv.ui.browse.RailItem
import io.github.aahh.mediamanager2.tv.ui.browse.calendarDayLine
import io.github.aahh.mediamanager2.tv.ui.browse.calendarLaterDates
import io.github.aahh.mediamanager2.tv.ui.browse.calendarNote
import io.github.aahh.mediamanager2.tv.ui.browse.calendarOpeningFocus
import io.github.aahh.mediamanager2.tv.ui.browse.calendarPastDates
import io.github.aahh.mediamanager2.tv.ui.browse.calendarRails
import io.github.aahh.mediamanager2.tv.ui.browse.calendarResult
import io.github.aahh.mediamanager2.tv.ui.browse.calendarRows
import io.github.aahh.mediamanager2.tv.ui.browse.calendarWindows
import io.github.aahh.mediamanager2.tv.ui.browse.downloadKey
import io.github.aahh.mediamanager2.tv.ui.browse.heroOf
import io.github.aahh.mediamanager2.tv.ui.browse.openRoute
import io.github.aahh.mediamanager2.tv.ui.components.LocalServerImages
import io.github.aahh.mediamanager2.tv.ui.components.TvText
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

private class KeptCalendar(val client: ServerClient, val reply: CalendarReply, val posters: Map<String, String?>?)

// The last good read, kept in memory so coming back from a title page draws at once.
private var kept: KeptCalendar? = null

private enum class ReadProblem { None, Offline, Failed }

// Download percent by episode or film key.
private fun downloadPercents(state: DownloadsState?): Map<String, Int?> =
    (state as? DownloadsState.Ready)?.snapshot?.let { s -> subjectProgress(s, buildRows(s)).mapValues { it.value.percent } }.orEmpty()

/**
 * The Calendar: Home's rows page with one row per day that has something from today to 13 days ahead, then one row,
 * Later, for days 14 to 45, under This past week. The open row's title is a line of day names; each card has one corner tag and nothing under it; the words at the
 * top follow the focused card. OK opens the show's or film's page, and nothing here edits. While nothing is shown it is
 * still blocks; a failed read says so with Try again, an offline one tries again every 30 seconds, and with nothing in
 * range it offers Discover. FINAL frames: T08 · Calendar 175:54336 (screens 175:54341, 175:54397, 175:54444, 175:54498,
 * 175:54539).
 */
@Composable
fun CalendarScreen(library: LibraryApi, downloads: DownloadsFeed?, onNavigate: (Route) -> Unit) {
    val restored = remember(library) { kept?.takeIf { it.client === library.client } }
    var reply by remember { mutableStateOf(restored?.reply) }
    var posters by remember { mutableStateOf(restored?.posters) }
    var problem by remember { mutableStateOf(ReadProblem.None) }
    var reads by remember { mutableIntStateOf(0) }
    var reading by remember { mutableStateOf(false) }
    val zone = remember { ZoneId.systemDefault() }
    var now by remember { mutableStateOf(Instant.now()) }
    val today = remember(now, zone) { now.atZone(zone).toLocalDate() }
    var opened by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            now = Instant.now()
        }
    }

    // Download percent by episode or film key; a download event that changes no whole percent recomposes nothing.
    // It starts from what the feed already holds, so a downloading card does not open as "Missing".
    val progress by remember(downloads) {
        downloads?.state?.map(::downloadPercents)?.distinctUntilChanged() ?: flowOf(emptyMap())
    }.collectAsState(remember(downloads) { downloadPercents(downloads?.state?.value) })

    LaunchedEffect(reads, today) {
        reading = true
        val (near, far) = calendarWindows(today, zone)
        coroutineScope {
            val early = if (posters == null) async { library.titles() } else null
            val first = async { library.calendar(near.first, near.second) }
            val second = async { library.calendar(far.first, far.second) }
            val result = calendarResult(first.await(), second.await())
            reading = false
            when (result) {
                is ApiResult.Ok -> {
                    reply = result.value
                    problem = ReadProblem.None
                }
                is ApiResult.Error -> if (result.status != 401 && reply == null) problem = ReadProblem.Failed
                is ApiResult.Failed -> if (reply == null) problem = ReadProblem.Offline
            }
            val read = (result as? ApiResult.Ok)?.value
            val held = posters
            val titles = early?.await()
                ?: if (read != null && held != null && read.entries.any { titleKey(it) !in held }) library.titles() else null
            (titles as? ApiResult.Ok)?.value?.let { found -> posters = found.titles.associate { "${it.service}:${it.id}" to (it.smallPosterUrl ?: it.posterUrl) } }
            if (read != null) kept = KeptCalendar(library.client, read, posters)
        }
    }

    val waitingOffline = reply == null && problem == ReadProblem.Offline
    LaunchedEffect(waitingOffline) {
        if (!waitingOffline) return@LaunchedEffect
        while (true) {
            delay(30_000)
            reads += 1
        }
    }

    // A download that left the map has finished (or gone), so the reply's hasFile is stale: read again.
    val lastKeys = remember { mutableSetOf<String>() }
    LaunchedEffect(progress) {
        val gone = lastKeys - progress.keys
        lastKeys.clear()
        lastKeys.addAll(progress.keys)
        if (gone.isNotEmpty() && reply?.entries?.any { downloadKey(it) in gone } == true) reads += 1
    }

    val shown = reply
    val rows = remember(shown, today, zone) { shown?.let { calendarRows(it.entries, today, zone) } }
    val note = remember(shown) { calendarNote(shown?.services) }
    // Only the percents of titles on this page, so another title's download rebuilds no row.
    val shownProgress = remember(shown, progress) {
        val keys = shown?.entries.orEmpty().map(::downloadKey).toSet()
        progress.filterKeys { it in keys }
    }
    val rails = remember(rows, shownProgress, posters, today, now, zone) { rows?.let { calendarRails(it, shownProgress, posters.orEmpty(), today, now, zone) } }

    // Logos and pictures by title, so several cards of one show share them; heroes by card, for the rows page.
    val art = remember { mutableStateMapOf<String, HeroAnswer>() }
    val heroes = remember { mutableStateMapOf<String, Hero>() }
    val images = LocalServerImages.current
    val logoSize = with(LocalDensity.current) { IntSize(300.dp.roundToPx(), 64.dp.roundToPx()) }
    // Logos prefetched on this screen and logos being prefetched now; neither is drawn. A logo joins prefetched only
    // once it loaded, so a cancelled or failed one is tried again.
    val prefetched = remember { mutableSetOf<String>() }
    val prefetching = remember { mutableSetOf<String>() }
    val titleKeys = remember(rails) {
        rails.orEmpty().asSequence().flatMap { it.items }.filterIsInstance<RailItem.Tagged>().map { "${it.service}:${it.id}" }.distinct().take(300).toList()
    }

    // One heroes read for every title once the rows are known, and one more after 5 s for the logos it still had loading.
    LaunchedEffect(titleKeys) {
        if (titleKeys.isEmpty()) return@LaunchedEffect
        val logoSlots = Semaphore(4)

        suspend fun ask(asked: List<String>): List<String> {
            val answers = (library.heroes(asked) as? ApiResult.Ok)?.value?.heroes.orEmpty()
            for (key in asked) {
                val answer = answers[key] ?: continue
                if (answer.logo == "loading" && art[key]?.let { it.logo != "loading" } == true) continue
                art[key] = answer
            }
            for (key in asked) {
                val path = answers[key]?.logoUrl ?: continue
                if (images == null || path in prefetched || !prefetching.add(path)) continue
                launch {
                    try {
                        if (logoSlots.withPermit { images.prefetch(path, logoSize.width, logoSize.height, fill = false, kind = "logo") }) {
                            prefetched.add(path)
                        }
                    } finally {
                        prefetching.remove(path)
                    }
                }
            }
            return asked.filter { answers[it]?.logo == "loading" }
        }

        val loading = ask(titleKeys)
        if (loading.isNotEmpty()) {
            delay(5_000)
            ask(loading)
        }
    }

    val answers = art.toMap()
    LaunchedEffect(rails, answers) {
        for (rail in rails.orEmpty()) {
            for (item in rail.items) {
                if (item !is RailItem.Tagged) continue
                val answer = answers["${item.service}:${item.id}"] ?: continue
                val hero = heroOf(item, answer)
                if (heroes[item.key] != hero) heroes[item.key] = hero
            }
        }
    }

    val heroFor = remember<suspend (RailItem) -> Hero>(library) {
        { item ->
            if (item is RailItem.Tagged) {
                val answer = if (item.service == "sonarr") {
                    (library.series(item.id) as? ApiResult.Ok)?.value?.let { artAnswer(it.heroBackdropUrl, it.logoUrl) }
                } else {
                    (library.movie(item.id) as? ApiResult.Ok)?.value?.let { artAnswer(it.heroBackdropUrl, it.logoUrl) }
                } ?: HeroAnswer(logo = "none")
                art["${item.service}:${item.id}"] = answer
                heroOf(item, answer)
            } else {
                heroOf(item).copy(logoPending = false)
            }
        }
    }

    when {
        // These are the words of the Can't reach Media Manager block (T03d C1), which replaces this call once it is in the app.
        shown == null && problem == ReadProblem.Offline -> EmptyRails(
            "Can’t reach Media Manager",
            "Check that your server is running and this TV is online. Trying again every 30 seconds.",
            action = if (reading) "Trying again…" else "Try again",
            onAction = { reads += 1 },
        )
        (shown == null && problem == ReadProblem.Failed) || (rows?.isEmpty() == true && note != null) -> EmptyRails(
            "Couldn’t load the calendar",
            "Your shows and films couldn’t be reached just now.",
            action = if (reading) "Trying again…" else "Try again",
            onAction = { reads += 1 },
        )
        shown == null || rows == null || rails == null -> LoadingBlocks()
        rows.isEmpty() -> EmptyRails(
            "Nothing coming up",
            "Nothing you follow airs or comes out in the next 45 days, and nothing arrived this past week.",
            action = "Go to Discover",
            onAction = { onNavigate(DiscoverRoute) },
        )
        else -> {
            val initialFocus = remember { calendarOpeningFocus(rows, opened) }
            HomeRowsPage(
                rails = rails,
                library = library,
                onOpen = { item ->
                    opened = item.key
                    openRoute(item)?.let(onNavigate)
                },
                onChanged = {},
                heroFor = heroFor,
                heroes = heroes,
                initialFocus = initialFocus,
                rowTitle = { rail, open, modifier -> CalendarRowTitle(rail, open, modifier, rows, today, note) },
            )
        }
    }
}

/**
 * A row's title. Closed, its name as Home draws it. Open, a day row shows the line of day names 20 apart (the open day
 * large, days with nothing at 45%) and This past week and Later show their dates 12 after their name; either ends with [note], 20
 * after the last text, when a service did not answer.
 */
@Composable
private fun CalendarRowTitle(rail: Rail, open: Boolean, modifier: Modifier, rows: List<CalendarRow>, today: LocalDate, note: String?) {
    if (!open) {
        Text(rail.label, style = TvText.rowTitle, color = Tokens.foreground, maxLines = 1, modifier = modifier)
        return
    }
    val row = rows.first { it.key == rail.key }
    Row(modifier) {
        val date = row.date
        if (date != null) {
            calendarDayLine(date, today, rows).forEachIndexed { index, day ->
                Text(
                    day.text,
                    Modifier.alignByBaseline().padding(start = if (index == 0) 0.dp else 20.dp),
                    style = if (day.open) TvText.rowTitle else TvText.outlineLabel,
                    color = when {
                        day.open -> Tokens.foreground
                        day.empty -> Tokens.mutedForeground.copy(alpha = 0.45f)
                        else -> Tokens.mutedForeground
                    },
                    maxLines = 1,
                )
            }
        } else {
            Text(rail.label, Modifier.alignByBaseline(), style = TvText.rowTitle, color = Tokens.foreground, maxLines = 1)
            Text(if (row.key == "later") calendarLaterDates(today) else calendarPastDates(today), Modifier.alignByBaseline().padding(start = 12.dp), style = TvText.outlineLabel, color = Tokens.mutedForeground, maxLines = 1)
        }
        if (note != null) {
            Text(note, Modifier.alignByBaseline().padding(start = 20.dp), style = TvText.outlineLabel, color = Tokens.mutedForeground, maxLines = 1)
        }
    }
}

// Five open-row and six closed-row card blocks where the rows will be: still, with no words and nothing focusable.
@Composable
private fun LoadingBlocks() {
    Box(Modifier.fillMaxSize().background(Tokens.background)) {
        repeat(5) { Box(Modifier.offset(x = (120 + it * 124).dp, y = 266.dp).size(112.dp, 168.dp).background(Tokens.card, RoundedCornerShape(12.dp))) }
        repeat(6) { Box(Modifier.offset(x = (120 + it * 100).dp, y = 496.dp).size(90.dp, 135.dp).background(Tokens.card, RoundedCornerShape(10.dp))) }
    }
}

private fun artAnswer(backdrop: String?, logo: String?) = HeroAnswer(heroBackdropUrl = backdrop, logoUrl = logo, logo = if (logo != null) "ready" else "none")

private fun titleKey(entry: CalendarEntry) = if (entry.kind == "episode") "sonarr:${entry.seriesId}" else "radarr:${entry.id}"
