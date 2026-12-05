package io.github.aahh.mediamanager2.tv.ui.browse

import io.github.aahh.mediamanager2.tv.api.ContinueWatchingItem
import io.github.aahh.mediamanager2.tv.api.DiscoverHome
import io.github.aahh.mediamanager2.tv.api.DiscoverResult
import io.github.aahh.mediamanager2.tv.api.DiscoverRow
import io.github.aahh.mediamanager2.tv.api.EpisodeRef
import io.github.aahh.mediamanager2.tv.api.HeroAnswer
import io.github.aahh.mediamanager2.tv.api.LibraryTitle
import io.github.aahh.mediamanager2.tv.api.LibraryTitles
import io.github.aahh.mediamanager2.tv.api.LibraryServices
import io.github.aahh.mediamanager2.tv.api.LibraryWatch
import io.github.aahh.mediamanager2.tv.api.MovieDetail
import io.github.aahh.mediamanager2.tv.api.MovieFlags
import io.github.aahh.mediamanager2.tv.api.Playlist
import io.github.aahh.mediamanager2.tv.api.Playlists
import io.github.aahh.mediamanager2.tv.api.RecentlyAddedItem
import io.github.aahh.mediamanager2.tv.api.SeriesDetail
import io.github.aahh.mediamanager2.tv.api.ServiceOutcome
import io.github.aahh.mediamanager2.tv.api.TitleWatch
import io.github.aahh.mediamanager2.tv.api.TrendingRows
import io.github.aahh.mediamanager2.tv.api.TvCounts
import io.github.aahh.mediamanager2.tv.api.UpcomingMovies
import io.github.aahh.mediamanager2.tv.downloads.LibraryDownload
import io.github.aahh.mediamanager2.tv.downloads.LibraryDownloadState
import io.github.aahh.mediamanager2.tv.ui.FilmRoute
import io.github.aahh.mediamanager2.tv.ui.PlexListRoute
import io.github.aahh.mediamanager2.tv.ui.ShowRoute
import io.github.aahh.mediamanager2.tv.ui.components.focusAfterChange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private val show = LibraryTitle(type = "tv", service = "sonarr", id = 7, title = "The Quiet Year", year = 2026, tv = TvCounts(10, 12, 12, 2))
private val film = LibraryTitle(type = "movie", service = "radarr", id = 3, title = "Night Harbour", year = 2025)

private fun found(id: Int, type: String = "movie", libraryId: Int? = null) = DiscoverResult(tmdbId = id, type = type, title = "T$id", year = 2024, libraryId = libraryId)
private fun row(vararg ids: Int, pending: Boolean = false, failed: Boolean = false, id: String? = null, label: String? = null) =
    DiscoverRow(results = ids.map { found(it) }, pending = pending, failed = failed, id = id, label = label)

class RailsTest {
    // Home's Plex rows come in the order the owner set (T03a A6 notes), with Continue watching's episode and time left
    // under the card. Reordering the rows, or losing the episode line, turns this red.
    @Test
    fun plexRowsComeInTheOwnersOrderWithTheContinueLine() {
        val titles = LibraryTitles(
            titles = listOf(show, film),
            watch = LibraryWatch(
                kind = "ok",
                continueWatching = listOf(
                    ContinueWatchingItem("sonarr", 7, viewOffsetMs = 600_000, durationMs = 2_460_000, episode = EpisodeRef(1, 5)),
                    ContinueWatchingItem("radarr", 3, viewOffsetMs = 60_000, durationMs = 120_000),
                    ContinueWatchingItem("radarr", 99),
                ),
                recentlyAddedTv = listOf(RecentlyAddedItem("sonarr", 7, 1)),
                recentlyAddedFilms = listOf(RecentlyAddedItem("radarr", 3, 1)),
            ),
        )
        val rails = plexRails(titles, Playlists("ok", listOf(Playlist("12", "Friday films", itemCount = 24))))

        assertEquals(listOf("Continue watching", "Recently added TV", "Recently added films", "Playlists"), rails.map { it.label })
        val continuing = rails[0].items.map { it as RailItem.Title }
        assertEquals("a title no longer in the library is left out", 2, continuing.size)
        assertEquals("S1 E5 · 31 min left", continuing[0].subtitle)
        assertEquals("1 min left", continuing[1].subtitle)
        assertEquals(600_000f / 2_460_000, continuing[0].progress!!, 0.0001f)
        assertTrue(continuing.all { it.inContinueWatching })
        assertEquals("TV · 2026", (rails[1].items.single() as RailItem.Title).subtitle)
        assertEquals("Movie · 2025", (rails[2].items.single() as RailItem.Title).subtitle)
    }

    // Not watched yet leads Home, since the top of the page helps most on titles not started: titles in Plex never
    // started, newest added first. A started or watched title, or one Plex lacks, in that row turns this red.
    @Test
    fun notWatchedYetLeadsWithNewestUnstartedTitles() {
        val newShow = show.copy(id = 1, added = "2026-11-10", watch = TitleWatch("show", "a", leafCount = 8))
        val newFilm = film.copy(id = 2, added = "2026-11-12", watch = TitleWatch("movie", "b"))
        val started = film.copy(id = 4, added = "2026-11-14", watch = TitleWatch("movie", "c", viewOffsetMs = 60_000))
        val halfSeen = show.copy(id = 5, added = "2026-11-15", watch = TitleWatch("show", "d", leafCount = 8, viewedLeafCount = 2))
        val notInPlex = film.copy(id = 6, added = "2026-11-16")
        val titles = LibraryTitles(listOf(newShow, newFilm, started, halfSeen, notInPlex), LibraryWatch(kind = "ok"))

        val first = plexRails(titles, null).first()

        assertEquals("Not watched yet", first.label)
        assertEquals(listOf(2, 1), first.items.map { (it as RailItem.Title).title.id })
    }

    // An empty or failed row is hidden (plan T16a), and Plex being off or unavailable hides Playlists. Showing an empty
    // heading turns this red.
    @Test
    fun emptyOrMissingRowsAreHidden() {
        val empty = LibraryTitles(titles = listOf(show), watch = LibraryWatch(kind = "off"))
        assertEquals(emptyList<Rail>(), plexRails(empty, Playlists("off")))
        assertEquals(emptyList<Rail>(), plexRails(null, Playlists("ok", emptyList())))
        assertEquals(emptyList<Rail>(), traktRails(null, everyRow = true))
    }

    // Discover keeps the desktop's order with every row; Home keeps its short list. Rows still building or failed are
    // hidden. Dropping a row, or showing a pending one, turns this red.
    @Test
    fun discoverHasEveryRowAndHomeTheShortList() {
        val home = DiscoverHome(
            trending = TrendingRows(all = row(1)),
            popularMovies = row(2),
            popularTv = row(3, pending = true),
            upcomingMovies = UpcomingMovies(days30 = row(40), days90 = row(4)),
            upcomingTv = row(5, failed = true),
            services = listOf(DiscoverRow(results = listOf(found(6)), providerId = 8, name = "Netflix")),
            extraRows = listOf(row(7, id = "most-anticipated", label = "Most anticipated"), row(8, id = "box-office", label = "Weekend box office")),
        )
        assertEquals(
            listOf("Trending", "Popular movies", "Upcoming movies", "Netflix", "Most anticipated", "Weekend box office"),
            traktRails(home, everyRow = true).map { it.label },
        )
        assertEquals(listOf("Trending", "Popular movies", "Upcoming movies", "Most anticipated"), traktRails(home, everyRow = false).map { it.label })
        assertEquals("the 90-day upcoming row", 4, (traktRails(home, everyRow = false)[2].items.single() as RailItem.Found).result.tmdbId)
    }

    // OK opens the right page: Sonarr titles are shows, Trakt cards open only when in the library and otherwise offer
    // the add dialog for the right service. Mixing up the ids, offering to add a title already in the library, or a
    // page's own card opening the wrong page, turns this red.
    @Test
    fun okOpensTheRightPage() {
        assertEquals(ShowRoute(7), openRoute(RailItem.Title(show, "")))
        assertEquals(FilmRoute(3), openRoute(RailItem.Title(film, "")))
        assertEquals(PlexListRoute("12", "Friday films"), openRoute(RailItem.PlexList(Playlist("12", "Friday films"))))
        assertEquals(ShowRoute(70), openRoute(RailItem.Found(found(1, type = "tv", libraryId = 70))))
        assertNull(openRoute(RailItem.Found(found(1))))
        assertEquals(AddTarget("sonarr", 2, "T2"), addTarget(RailItem.Found(found(2, type = "tv"))))
        assertNull(addTarget(RailItem.Found(found(2, type = "tv", libraryId = 70))))
        assertEquals(ShowRoute(7), openRoute(RailItem.Tagged("k", "sonarr", 7, "x", null)))
        assertEquals(FilmRoute(3), openRoute(RailItem.Tagged("k", "radarr", 3, "x", null)))
    }

    // The top line and the card marks follow Plex's counts; marking a half-watched show as played, or counting episodes
    // on a show nobody has started, turns this red.
    @Test
    fun overlineAndMarks() {
        assertEquals("Series · 2026 · 2 seasons", overline(RailItem.Title(show, "")))
        assertEquals("Movie · 2025", overline(RailItem.Title(film, "")))
        assertEquals("Plex list · 1 item", overline(RailItem.PlexList(Playlist("1", "x", itemCount = 1))))
        assertTrue(played(TitleWatch("movie", "1", viewCount = 1)))
        assertTrue(played(TitleWatch("show", "1", leafCount = 3, viewedLeafCount = 3)))
        assertFalse(played(TitleWatch("show", "1", leafCount = 3, viewedLeafCount = 2)))
        assertEquals(1, unwatched(TitleWatch("show", "1", leafCount = 3, viewedLeafCount = 2)))
        assertEquals("an unstarted show shows no count", 0, unwatched(TitleWatch("show", "1", leafCount = 3)))
    }

    // A row slides one pitch per card until its last card's right edge reaches x 912, and a row that fits never slides.
    // Dropping the clamp, or getting the 792 wide space wrong, turns this red.
    @Test
    fun rowSlideStopsAtTheRowEnd() {
        assertEquals(0f, rowSlide(4, 5, 112f, 124f), 0f)
        assertEquals(0f, rowSlide(0, 9, 112f, 124f), 0f)
        assertEquals(248f, rowSlide(2, 9, 112f, 124f), 0f)
        for (card in 3..8) assertEquals(312f, rowSlide(card, 9, 112f, 124f), 0f)
        assertEquals("the last card's right edge", 912f, 120f + 8 * 124f - rowSlide(8, 9, 112f, 124f) + 112f, 0f)
    }

    // The open row sits 12 into the rows' area, the next row's title at page y 460, the row above 183 out of sight.
    // Changing the 195 or 47 heights turns this red.
    @Test
    fun rowTopsFollowTheOpenRow() {
        assertEquals(12, rowTop(2, 2))
        assertEquals(254, rowTop(3, 2))
        assertEquals(460, 206 + rowTop(3, 2))
        assertEquals(-183, rowTop(1, 2))
    }

    // Each row keeps its own card across Up and Down, presses stop at the ends, and a row that got shorter reads as its
    // last card. Resetting a row's card on Up or Down, or letting focus run past an end, turns this red.
    @Test
    fun moveFocusKeepsEachRowsCard() {
        fun rail(key: String, size: Int) = Rail(key, key, (1..size).map { RailItem.Title(film.copy(id = it), "") })
        val rails = listOf(rail("a", 5), rail("b", 3))

        var focus = HomeFocus()
        focus = moveFocus(rails, focus, Move.Left)
        assertEquals("the first card stops Left", 0, focus.cardIn(rails[0]))
        repeat(2) { focus = moveFocus(rails, focus, Move.Right) }
        focus = moveFocus(rails, focus, Move.Down)
        assertEquals(1, focus.open)
        assertEquals("a row first opened starts at its first card", 0, focus.cardIn(rails[1]))
        repeat(5) { focus = moveFocus(rails, focus, Move.Right) }
        assertEquals("the last card stops Right", 2, focus.cardIn(rails[1]))
        focus = moveFocus(rails, focus, Move.Down)
        assertEquals("the last row stops Down", 1, focus.open)
        focus = moveFocus(rails, focus, Move.Up)
        assertEquals(0, focus.open)
        assertEquals("the first row kept its card", 2, focus.cardIn(rails[0]))
        focus = moveFocus(rails, focus, Move.Up)
        assertEquals("the first row stops Up", 0, focus.open)

        val shorter = listOf(rail("a", 2))
        assertEquals(1, HomeFocus(open = 3, cards = mapOf("a" to 4)).cardIn(shorter[0]))
        assertEquals("a gone row reads as the last row", 0, HomeFocus(open = 3).openIn(shorter))
        assertEquals("Left from past the end lands one before the last", 0, moveFocus(shorter, HomeFocus(cards = mapOf("a" to 4)), Move.Left).cardIn(shorter[0]))
    }

    // The top's facts line is year, length or seasons, and first genre, and the picture is always the 16:9 one. Reading
    // backdropUrl, formatting the length wrong, or a page's own card losing its own words or taking the answer's
    // overview, turns this red.
    @Test
    fun heroFactsAndPicture() {
        val filmCard = RailItem.Title(film.copy(year = 2014), "")
        val filmDetail = MovieDetail(
            id = 3, title = "Night Harbour", runtime = 118, genres = listOf("Thriller", "Drama"), overview = "A pilot.",
            backdropUrl = "/wide.jpg", heroBackdropUrl = "/hero.jpg", logoUrl = "/logo.png",
        )
        assertEquals(Hero("Night Harbour", "2014 · 1h 58m · Thriller", "A pilot.", "/logo.png", "/hero.jpg"), heroOf(filmCard, film = filmDetail))
        assertEquals("2014 · 2h 0m · Thriller", heroOf(filmCard, film = filmDetail.copy(runtime = 120)).facts)
        assertEquals("2014 · 57m · Thriller", heroOf(filmCard, film = filmDetail.copy(runtime = 57)).facts)

        val showCard = RailItem.Title(show.copy(year = 2022), "")
        val showDetail = SeriesDetail(id = 7, title = "The Quiet Year", genres = listOf("Drama"), backdropUrl = "/wide.jpg", heroBackdropUrl = "/hero.jpg")
        assertEquals("2022 · 2 seasons · Drama", heroOf(showCard, show = showDetail).facts)
        assertEquals("/hero.jpg", heroOf(showCard, show = showDetail).backdropPath)
        assertEquals(Hero("The Quiet Year", "2022 · 2 seasons", null, null, null, logoPending = true), heroOf(showCard))

        val trakt = RailItem.Found(found(9).copy(genres = listOf("Comedy", "Drama"), overview = "Fun.", backdropUrl = "/wide.jpg", heroBackdropUrl = "/hero.jpg"))
        assertEquals(Hero("T9", "2024 · Comedy", "Fun.", null, "/hero.jpg", logoPending = true), heroOf(trakt))

        assertEquals(Hero("x", "Plex list · 1 item", null, null, null), heroOf(RailItem.PlexList(Playlist("1", "x", itemCount = 1))))

        val entry = RailItem.Tagged("k", "sonarr", 7, "x", null, facts = "f", summary = "s")
        assertEquals(Hero("x", "f", "s", null, null, logoPending = true), heroOf(entry))
        assertEquals(Hero("x", "f", "s", "/l.png", "/b.jpg"), heroOf(entry, HeroAnswer(heroBackdropUrl = "/b.jpg", logoUrl = "/l.png", logo = "ready")))
    }

    // The heroes read's answer gives the same top as the detail read, and only a `loading` answer leaves the logo box empty.
    // Building the facts differently from the detail form, or reading `none` as pending, turns this red.
    @Test
    fun heroFromTheHeroesReadMatchesTheDetailForm() {
        val filmCard = RailItem.Title(film.copy(year = 2014), "")
        val filmDetail = MovieDetail(id = 3, title = "Night Harbour", runtime = 118, genres = listOf("Thriller"), overview = "A pilot.", heroBackdropUrl = "/hero.jpg", logoUrl = "/logo.png")
        val filmAnswer = HeroAnswer("A pilot.", "Thriller", 118, "/hero.jpg", "/logo.png", "ready")
        assertEquals(heroOf(filmCard, film = filmDetail), heroOf(filmCard, filmAnswer))

        val showCard = RailItem.Title(show.copy(year = 2022), "")
        val showDetail = SeriesDetail(id = 7, title = "The Quiet Year", genres = listOf("Drama"), overview = "Calm.", heroBackdropUrl = "/hero.jpg")
        assertEquals(heroOf(showCard, show = showDetail), heroOf(showCard, HeroAnswer("Calm.", "Drama", 50, "/hero.jpg", null, "none")))
        assertEquals("a show's length never joins its facts", "2022 · 2 seasons · Drama", heroOf(showCard, HeroAnswer(genre = "Drama", runtime = 50, logo = "none")).facts)

        assertTrue(heroOf(filmCard, HeroAnswer(logo = "loading")).logoPending)
        assertFalse(heroOf(filmCard, filmAnswer).logoPending)

        val trakt = RailItem.Found(found(9).copy(overview = "Fun.", heroBackdropUrl = "/hero.jpg"))
        assertEquals(heroOf(trakt).copy(logoPath = "/l.png", logoPending = false), heroOf(trakt, HeroAnswer(overview = "x", logoUrl = "/l.png", logo = "ready")))
        assertTrue(heroOf(trakt, HeroAnswer()).logoPending)
        val list = RailItem.PlexList(Playlist("1", "x"))
        assertEquals(heroOf(list), heroOf(list, HeroAnswer(logoUrl = "/l.png", logo = "ready")))
    }

    // The heroes read asks for library and Trakt cards in row order, each once; dropping the de-duplication, or sending a
    // Plex list (which the server answers 400), turns this red.
    @Test
    fun heroKeysAreLibraryAndTraktCardsOnce() {
        val rails = listOf(
            Rail("a", "A", listOf(RailItem.Title(show, ""), RailItem.Found(found(5)), RailItem.PlexList(Playlist("1", "x")))),
            Rail("b", "B", listOf(RailItem.Found(found(5)), RailItem.Title(film, ""), RailItem.Found(found(6, type = "tv")))),
        )
        assertEquals(listOf("sonarr:7", "movie:5", "radarr:3", "tv:6"), heroKeys(rails))
    }

    // Only the cards near the screen are composed, in either row layout plus two each side; a wrong edge or pitch in the
    // window sum turns this red.
    @Test
    fun cardWindowCoversTheCardsOnScreen() {
        assertEquals(0..10, cardWindow(0, 20))
        assertEquals(7..19, cardWindow(10, 20))
        assertEquals(9..19, cardWindow(19, 20))
        assertEquals(0..4, cardWindow(4, 5))
    }

    // Pictures load early for two cards each side and the remembered cards above and below; dropping a neighbour or
    // reading the other rows' first card instead of their remembered one turns this red.
    @Test
    fun picturesNearTheFocusedCard() {
        fun rail(key: String, first: Int, size: Int) = Rail(key, key, (first until first + size).map { RailItem.Title(film.copy(id = it), "") })
        val rails = listOf(rail("up", 10, 5), rail("open", 20, 6), rail("down", 30, 5))
        val focus = HomeFocus(open = 1, cards = mapOf("up" to 2, "open" to 3, "down" to 1))
        assertEquals(
            listOf(rails[1].items[1], rails[1].items[2], rails[1].items[4], rails[1].items[5], rails[0].items[2], rails[2].items[1]),
            picturesNear(rails, focus),
        )
    }

    // Ported from tests/production.test.mjs ("library filters, watch marks and the card Play follow Plex watch status").
    // A tab that ignores the page's type, a rule that drifts from the web's, or Continue watching following the library's
    // order instead of Plex's turns this red.
    @Test
    fun libraryTabsFilterOneTypeAndKeepPlexsOrder() {
        fun aShow(id: Int, files: Int, viewed: Int) =
            show.copy(id = id, tv = TvCounts(files, 10, 10, 1), watch = TitleWatch("show", "S", leafCount = 10, viewedLeafCount = viewed), status = "continuing")
        fun aFilm(id: Int, hasFile: Boolean = true, watch: TitleWatch? = null) =
            film.copy(id = id, movie = MovieFlags(hasFile, true), watch = watch, status = "released")
        val titles = LibraryTitles(
            titles = listOf(
                aShow(1, files = 10, viewed = 4),
                aShow(2, files = 7, viewed = 10),
                aShow(3, files = 10, viewed = 10),
                aFilm(4, watch = TitleWatch("movie", "M", viewCount = 1)),
                aFilm(5, watch = TitleWatch("movie", "M")),
                aFilm(6, hasFile = false),
            ),
            watch = LibraryWatch(
                kind = "ok",
                continueWatching = listOf(ContinueWatchingItem("radarr", 5), ContinueWatchingItem("sonarr", 1), ContinueWatchingItem("sonarr", 99)),
            ),
        )
        val downloads = mapOf(
            "radarr:5" to LibraryDownload(LibraryDownloadState.Downloading, 40, 0, "Downloading"),
            "sonarr:2" to LibraryDownload(LibraryDownloadState.Downloading, 40, 1, "Downloading"),
        )
        fun ids(type: String, tab: LibraryTab, from: LibraryTitles = titles, live: Map<String, LibraryDownload> = downloads) =
            libraryCards(from, type, tab, live).map { it.item.title.id }

        val expected = mapOf(
            LibraryTab.All to (listOf(1, 2, 3) to listOf(4, 5, 6)),
            LibraryTab.ContinueWatching to (listOf(1) to listOf(5)),
            LibraryTab.Unwatched to (listOf(1) to listOf(5)),
            LibraryTab.Missing to (listOf(2) to listOf(6)),
            LibraryTab.Downloading to (listOf(2) to listOf(5)),
        )
        for ((tab, both) in expected) {
            assertEquals("$tab on the TV page", both.first, ids("tv", tab))
            assertEquals("$tab on the Films page", both.second, ids("movie", tab))
        }
        val deleted = titles.copy(titles = titles.titles.map { if (it.id == 6) it.copy(status = "deleted") else it })
        assertEquals("a deleted film is not missing", emptyList<Int>(), ids("movie", LibraryTab.Missing, deleted))
        val queued = downloads + ("radarr:6" to LibraryDownload(LibraryDownloadState.Waiting, null, 0, "Queued"))
        assertEquals("a queued film is not missing", emptyList<Int>(), ids("movie", LibraryTab.Missing, live = queued))
        assertEquals(listOf(5, 6), ids("movie", LibraryTab.Downloading, live = queued))

        // A show whose only download Sonarr is delaying (no percent yet) covers its one missing episode. Reading the tab,
        // its tag or Missing from anything but libraryDownloads' entry leaves it untagged or on Missing, and turns this red.
        val delayedOnly = titles.copy(titles = listOf(aShow(9, files = 9, viewed = 0)))
        val delay = mapOf("sonarr:9" to LibraryDownload(LibraryDownloadState.Waiting, null, 1, "Delayed"))
        assertEquals(emptyList<Int>(), ids("tv", LibraryTab.Missing, delayedOnly, delay))
        val card = libraryCards(delayedOnly, "tv", LibraryTab.Downloading, delay).single()
        assertEquals(Triple(9, 0, "Delayed"), Triple(card.item.title.id, card.downloadingPercent, card.downloadWord))
    }

    // Offering Continue watching or Unwatched without Plex's answer turns this red.
    @Test
    fun libraryTabsHideWithoutPlexsAnswer() {
        assertEquals(
            listOf(LibraryTab.All, LibraryTab.ContinueWatching, LibraryTab.Unwatched, LibraryTab.Missing, LibraryTab.Downloading),
            libraryTabs("ok"),
        )
        for (kind in listOf("unavailable", "off")) assertEquals(listOf(LibraryTab.All, LibraryTab.Missing, LibraryTab.Downloading), libraryTabs(kind))
    }

    // Losing the watch bar outside Continue watching, letting the hold-OK list's Continue Watching entry leak onto other
    // tabs, or a queued film losing its downloading tag turns this red.
    @Test
    fun libraryCardsCarryTheMarksTheirTabShows() {
        val started = show.copy(id = 1)
        val downloading = show.copy(id = 2)
        val resumed = film.copy(id = 4, watch = TitleWatch("movie", "M", viewOffsetMs = 30, durationMs = 120))
        val queued = film.copy(id = 8)
        val titles = LibraryTitles(
            titles = listOf(started, downloading, resumed, queued),
            watch = LibraryWatch(
                kind = "ok",
                continueWatching = listOf(ContinueWatchingItem("sonarr", 1, viewOffsetMs = 600_000, durationMs = 2_400_000, episode = EpisodeRef(1, 5))),
            ),
        )
        val downloads = mapOf(
            "radarr:8" to LibraryDownload(LibraryDownloadState.Waiting, null, 0, "Queued"),
            "sonarr:2" to LibraryDownload(LibraryDownloadState.Waiting, 40, 1, "Paused"),
        )

        val onContinue = libraryCards(titles, "tv", LibraryTab.ContinueWatching, downloads).single().item
        assertTrue(onContinue.inContinueWatching)
        assertEquals(EpisodeRef(1, 5), onContinue.episode)
        assertEquals(0.25f, onContinue.progress)
        val shows = libraryCards(titles, "tv", LibraryTab.All, downloads)
        assertFalse(shows[0].item.inContinueWatching)
        assertNull(shows[0].item.episode)
        assertEquals(0.25f, shows[0].item.progress)
        assertNull("a title in neither map has no tag", shows[0].downloadingPercent)
        assertEquals(40, shows[1].downloadingPercent)
        // Reading the tag's word from anywhere but the title's own label turns this red.
        assertEquals("Paused", shows[1].downloadWord)
        assertNull(shows[0].downloadWord)
        val films = libraryCards(titles, "movie", LibraryTab.All, downloads)
        assertEquals(0.25f, films[0].item.progress)
        assertEquals("a film not in rTorrent yet shows 0%", 0, films[1].downloadingPercent)
    }

    // Showing a failed Sonarr or Radarr read as "Nothing here yet" turns this red.
    @Test
    fun aServiceThatDidNotAnswerIsAProblemNotAnEmptyLibrary() {
        val sonarrDown = LibraryTitles(
            titles = listOf(film),
            watch = LibraryWatch(kind = "ok"),
            services = LibraryServices(sonarr = ServiceOutcome("unreachable"), radarr = ServiceOutcome("ok")),
        )
        assertEquals(LibraryNotice("Sonarr didn’t answer", "Check that Sonarr is running, then try again."), serviceProblem(sonarrDown, "tv"))
        assertNull("a show came back after all", serviceProblem(sonarrDown.copy(titles = listOf(show, film)), "tv"))
        assertNull(serviceProblem(sonarrDown.copy(services = LibraryServices(sonarr = ServiceOutcome("ok"))), "tv"))
        assertNull("an older server sends no services", serviceProblem(sonarrDown.copy(services = null), "tv"))
        assertNull("only Sonarr failed", serviceProblem(sonarrDown.copy(titles = emptyList()), "movie"))
    }

    // A card that left the list dropping focus, or focus jumping to the first card after a re-read, turns this red.
    @Test
    fun focusFollowsTheCardOrKeepsItsPlace() {
        assertEquals("b", focusAfterChange("b", 1, listOf("x", "a", "y", "b")))
        assertEquals("c", focusAfterChange("b", 1, listOf("a", "c", "d")))
        assertEquals("c", focusAfterChange("e", 4, listOf("a", "c")))
        assertNull(focusAfterChange("a", 0, emptyList()))
        assertEquals("a", focusAfterChange(null, 0, listOf("a", "c")))
    }

    private fun managed(id: Int, title: String, status: String?, tv: TvCounts? = null, movie: MovieFlags? = null, monitored: Boolean = true) =
        if (tv != null) LibraryTitle(type = "tv", service = "sonarr", id = id, title = title, year = 2026, monitored = monitored, tv = tv, status = status)
        else LibraryTitle(type = "movie", service = "radarr", id = id, title = title, year = 2025, monitored = monitored, movie = movie, status = status)

    private val wren = managed(1, "Wren", "continuing", tv = TvCounts(8, 10, 10, 1))
    private val longField = managed(2, "The Long Field", "continuing", tv = TvCounts(10, 10, 10, 1))
    private val kestrel = managed(3, "Kestrel", "released", movie = MovieFlags(false, true))
    private val saltmarsh = managed(4, "Saltmarsh", "released", movie = MovieFlags(false, true))
    private val silverLake = managed(5, "Silver Lake", "announced", movie = MovieFlags(false, false))
    private val tallow = managed(6, "Tallow", "upcoming", tv = TvCounts(0, 0, 8, 1))
    private val signalBox = managed(7, "Signal Box", null, movie = MovieFlags(false, true), monitored = false)
    private val appleRoad = managed(8, "apple Road", null, movie = MovieFlags(true, true))
    private val glasshouse = managed(9, "Glasshouse", "deleted", movie = MovieFlags(false, true))
    private val shelf = listOf(wren, longField, kestrel, saltmarsh, silverLake, tallow, signalBox, appleRoad, glasshouse)
    private val shelfDownloads = mapOf(
        "sonarr:2" to LibraryDownload(LibraryDownloadState.Stalled, 31, 1, "Stalled"),
        "radarr:4" to LibraryDownload(LibraryDownloadState.Downloading, 64, 0, "Downloading"),
    )

    // Counting a title not monitored, deleted or already downloading as needing attention, not listing a stalled download
    // first, or sorting other than A to Z ignoring case turns this red.
    @Test
    fun libraryChipsHoldTheRightTitlesInOrder() {
        val view = libraryView(sortedLibrary(shelf), shelfDownloads)
        val expected = mapOf(
            LibraryChip.All to listOf("radarr:8", "radarr:9", "radarr:3", "radarr:4", "radarr:7", "radarr:5", "sonarr:6", "sonarr:2", "sonarr:1"),
            LibraryChip.NeedsAttention to listOf("sonarr:2", "radarr:3", "sonarr:1"),
            LibraryChip.Downloading to listOf("sonarr:2", "radarr:4"),
            LibraryChip.NotOutYet to listOf("radarr:5", "sonarr:6"),
            LibraryChip.NotMonitored to listOf("radarr:7"),
        )
        for ((chip, keys) in expected) assertEquals(chip.label, keys, view.chips.getValue(chip).map { it.key })
        assertEquals(listOf(2, 1, 0, 3, 6), listOf(view.missing, view.stalled, view.blocked, view.shows, view.films))
    }

    // Counting a title in the wrong group, or leaving blocked downloads out of the Downloading chip's tag, turns this red.
    @Test
    fun theStalledTagCountsStalledAndBlockedTitles() {
        fun tag(vararg downloads: Pair<String, LibraryDownloadState>) =
            libraryView(sortedLibrary(shelf), downloads.associate { (key, state) -> key to LibraryDownload(state, 50, 0, "") }).tag
        assertNull(tag("radarr:4" to LibraryDownloadState.Downloading, "radarr:3" to LibraryDownloadState.Waiting))
        assertEquals("1 stalled", tag("sonarr:2" to LibraryDownloadState.Stalled))
        assertEquals("1 blocked", tag("sonarr:2" to LibraryDownloadState.Blocked))
        assertEquals(
            "2 stalled, 1 blocked",
            tag("sonarr:2" to LibraryDownloadState.Stalled, "radarr:4" to LibraryDownloadState.Stalled, "radarr:3" to LibraryDownloadState.Blocked),
        )
    }

    // Checking the marks in another order than stalled, downloading, missing, not out yet, not monitored, or marking a
    // title with nothing to report, turns this red.
    @Test
    fun aLibraryCardShowsOnlyItsMostUrgentMark() {
        val missingTwo = wren
        assertEquals(LibraryMark.DownloadProblem(31), libraryMark(missingTwo, LibraryDownload(LibraryDownloadState.Stalled, 31, 1, "Stalled")))
        assertEquals(LibraryMark.DownloadProblem(100), libraryMark(kestrel, LibraryDownload(LibraryDownloadState.Blocked, 100, 0, "Import blocked")))
        val missingThree = wren.copy(tv = TvCounts(7, 10, 10, 1))
        assertEquals(LibraryMark.Downloading(64), libraryMark(missingThree, LibraryDownload(LibraryDownloadState.Downloading, 64, 1, "Downloading")))
        assertEquals(LibraryMark.MissingEpisodes(2), libraryMark(missingTwo, null))
        assertEquals(LibraryMark.MissingFilm, libraryMark(kestrel, null))
        assertEquals(LibraryMark.NotOutYet, libraryMark(silverLake, null))
        assertEquals(LibraryMark.NotMonitored, libraryMark(silverLake.copy(monitored = false), null))
        assertEquals(LibraryMark.NotMonitored, libraryMark(wren.copy(monitored = false), null))
        assertNull(libraryMark(appleRoad, null))
        assertNull(libraryMark(glasshouse, null))
    }

    // Wording a case differently from the card's mark, or colouring the wrong words, turns this red.
    @Test
    fun theLibraryLineSaysWhatTheCardsMarkShows() {
        fun state(title: LibraryTitle, download: LibraryDownload? = null) = entryLine(LibraryEntry(title, download, null)).state
        fun plain(text: String) = listOf(LinePart(text))
        val why = LinePart(" · the Downloads page says why")
        fun download(state: LibraryDownloadState, percent: Int?, episodes: Int = 0, label: String = "") = LibraryDownload(state, percent, episodes, label)

        assertEquals(listOf(LinePart("Stalled at 31%", LineTone.Problem), why), state(longField, download(LibraryDownloadState.Stalled, 31, 1)))
        assertEquals(listOf(LinePart("Stalled", LineTone.Problem), why), state(longField, download(LibraryDownloadState.Stalled, null, 1)))
        assertEquals(listOf(LinePart("Downloaded but not added", LineTone.Problem), why), state(kestrel, download(LibraryDownloadState.Blocked, 100)))
        assertEquals(plain("Downloading 64% · monitored"), state(saltmarsh, download(LibraryDownloadState.Downloading, 64)))
        assertEquals(plain("Downloading · not monitored"), state(signalBox, download(LibraryDownloadState.Downloading, null)))
        assertEquals(plain("Downloading 3 episodes · 40% · monitored"), state(wren, download(LibraryDownloadState.Downloading, 40, 3)))
        assertEquals(plain("Downloading 1 episode · monitored"), state(wren, download(LibraryDownloadState.Downloading, null, 1)))
        assertEquals(plain("Downloaded, being added to the library"), state(saltmarsh, download(LibraryDownloadState.Adding, 100)))
        // Printing anything but the Downloads page's word for a download that is not running turns this red.
        assertEquals(plain("Paused · monitored"), state(saltmarsh, download(LibraryDownloadState.Waiting, null, label = "Paused")))
        assertEquals(plain("Delayed · not monitored"), state(signalBox, download(LibraryDownloadState.Waiting, null, label = "Delayed")))
        assertEquals(listOf(LinePart("2 of 10 episodes missing", LineTone.Warning), LinePart(" · monitored")), state(wren))
        assertEquals(listOf(LinePart("1 of 1 episode missing", LineTone.Warning), LinePart(" · monitored")), state(wren.copy(tv = TvCounts(0, 1, 1, 1))))
        assertEquals(listOf(LinePart("Out, not here yet", LineTone.Warning), LinePart(" · monitored")), state(kestrel))
        assertEquals(plain("Not out yet · monitored"), state(silverLake))
        assertEquals(plain("Not monitored · 8 of 10 episodes here"), state(wren.copy(monitored = false)))
        assertEquals(plain("Not monitored · not here"), state(signalBox))
        assertEquals(plain("Not monitored · here"), state(signalBox.copy(movie = MovieFlags(true, true))))
        assertEquals(plain("All 30 episodes here · monitored"), state(longField.copy(tv = TvCounts(30, 30, 30, 3))))
        assertEquals(plain("1 episode here · monitored"), state(longField.copy(tv = TvCounts(1, 1, 1, 1))))
        assertEquals(plain("No episodes here · monitored"), state(tallow.copy(status = "continuing")))
        assertEquals(plain("Here · monitored"), state(appleRoad))
        assertEquals(plain("Not here · monitored"), state(glasshouse))

        assertEquals("Show · 2026", entryLine(LibraryEntry(wren, null, null)).facts)
        assertEquals("Film · 2025", entryLine(LibraryEntry(kestrel, null, null)).facts)
        assertEquals("Film", entryLine(LibraryEntry(kestrel.copy(year = null), null, null)).facts)
    }

    // Counting the wrong chip, dropping a part that is not 0, or ending a line without the left-out warning turns this red.
    @Test
    fun theLibraryLineDescribesTheFocusedChip() {
        val view = libraryView(sortedLibrary(shelf), shelfDownloads)
        fun line(chip: LibraryChip, from: LibraryView = view, leftOut: String? = null) = chipLine(chip, from, leftOut)
        assertEquals(
            StateLine("Needs attention", "3 titles", listOf(LinePart("2 missing something"), LinePart(" · "), LinePart("1 download stalled", LineTone.Problem))),
            line(LibraryChip.NeedsAttention),
        )
        assertEquals(
            StateLine("Downloading", "2 titles", listOf(LinePart("1 has stalled", LineTone.Problem), LinePart(" · the Downloads page says why"))),
            line(LibraryChip.Downloading),
        )
        assertEquals(StateLine("Not out yet", "2 titles", emptyList()), line(LibraryChip.NotOutYet))
        assertEquals(StateLine("Not monitored", "1 title", listOf(LinePart("Sonarr and Radarr won’t look for new files for these"))), line(LibraryChip.NotMonitored))
        assertEquals(StateLine("All", "9 titles", listOf(LinePart("3 shows and 6 films"))), line(LibraryChip.All))
        val quiet = libraryView(sortedLibrary(shelf), emptyMap())
        assertEquals(StateLine("Downloading", "0 titles", emptyList()), line(LibraryChip.Downloading, quiet))

        val leftOut = "Sonarr didn’t answer, so shows are left out"
        assertEquals(
            listOf(LinePart("3 shows and 6 films"), LinePart(" · "), LinePart(leftOut, LineTone.Warning)),
            line(LibraryChip.All, leftOut = leftOut).state,
        )
        assertEquals(listOf(LinePart(leftOut, LineTone.Warning)), line(LibraryChip.Downloading, quiet, leftOut).state)

        val filmsOnly = LibraryTitles(
            titles = listOf(kestrel),
            watch = LibraryWatch(kind = "ok"),
            services = LibraryServices(sonarr = ServiceOutcome("unreachable"), radarr = ServiceOutcome("ok")),
        )
        assertEquals(leftOut, leftOutLine(filmsOnly))
        assertNull(leftOutLine(filmsOnly.copy(services = LibraryServices(sonarr = ServiceOutcome("ok"), radarr = ServiceOutcome("ok")))))
        val nothing = filmsOnly.copy(titles = emptyList(), services = LibraryServices(ServiceOutcome("unreachable"), ServiceOutcome("unreachable")))
        assertTrue(bothServicesOut(nothing))
    }
}
