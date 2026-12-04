# Search ranking: research summary

Research date: 4 Dec 2026. Goal: cut the time from the first keystroke to the click on the right result, in the web and desktop apps first, with ranking on the server so the Android TV app gets it too.

The ranking itself, rule by rule, is in [ranking-spec.md](ranking-spec.md). How to build it is in [implementation.md](implementation.md).

Detail lives in these files:
- [what-we-have.md](what-we-have.md): every data source the app holds today, with paths.
- [competitors.md](competitors.md): how Plex, Jellyfin, Seerr, Stremio, Kodi, Netflix, Apple TV, Spotify, IMDb, JustWatch, Trakt and command palettes rank search. Every claim has a source URL.
- [matching-and-ranking.md](matching-and-ranking.md): search engines and libraries compared, the starting formula, measurements, logging and metrics, outside data sources and their terms.
- [emby.md](emby.md) and [infuse.md](infuse.md): Emby Server 4.10.2 and Infuse 8.5.11 for Mac, reverse engineered from the shipped files.
- [patents.md](patents.md): Netflix's and Disney's search patents.
- [netflix-web.md](netflix-web.md): Netflix's web app, observed live and read from its code.
- [infra-measurements.md](infra-measurements.md): what one keystroke costs today, measured on the live server.
- [remote-catalogue.md](remote-catalogue.md): covering titles you don't own.
- [engine-and-placement.md](engine-and-placement.md): where the index runs, with benchmarks.
- [signal-pipeline.md](signal-pipeline.md): how each ranking input reaches the search.

## Why owned titles show up late

Search sends the typed text to Sonarr's and Radarr's remote lookup and nothing else (`src/server/search.ts`). Those lookups do match partial words, but rank short searches without popularity: for "brea", Sonarr's metadata service returns 20 obscure shows (Bref., Bread, La Brea) and no Breaking Bad ([remote-catalogue.md](remote-catalogue.md)). The app already keeps a local copy of the whole library, with alternate titles, in the `titles` table, but search never looks in it. There is no ranking of the app's own: results come in whatever order Sonarr and Radarr return them, interleaved, with library titles moved up.

## What competitors do

- **Plex** searches your servers and its online catalogue at the same time, merges copies of the same title into one row, opens your own copy, and adds the library score to the online score so owned titles rise. It skips the online catalogue for one-letter queries and keeps 5 recent searches. (Read from the web client bundled in `/Applications/Plex.app`; Plex Media Server's own scoring is closed source.)
- **Jellyfin** scores by match type only: exact title 100, title starts with the text 80, a word starts with it 75, contains it 50. No popularity, no typo tolerance without a plugin.
- **Seerr** (Overseerr's successor) shows TMDB's search order unchanged and marks owned titles with a badge only.
- **Stremio** searches about 20,000 popular titles on the device in milliseconds, allows one typo, and multiplies the text score by up to about 2.7 times for popularity and rating.
- **IMDb** keeps every title whose name matches above titles that match less well, then sorts by popularity inside each group: for "dun", all the Dune titles come before the more popular Dunkirk.
- **Netflix**: the median search on a TV is 3 characters, and about 75% of searches look for one known title.
- **Apple TV** (July 2026 paper): adding the viewer's watch history improved ranking most on 1-3 character searches (+8.63%, against +1.46% on longer ones).
- **Raycast** ranks by match type, then by how often and how recently you picked each result for those same letters.
- **Emby** (reverse engineered) uses the same SQLite full-text search we recommend, matching word starts with the last word as a partial word. No popularity or personal signals. Before typing it shows the 20 items you most recently opened from search. It returns nothing for one letter and waits 700 ms.
- **Infuse** (reverse engineered) searches on the device from the first letter with no wait, but does no ranking at all: anything containing the letters, in your library's alphabetical order. It also matches file names, so unmatched files are findable.
- **Netflix's patents** score a title as text match × how often people engaged with it after the same search, and credit every pick to every shorter version of what was typed ("game of" gets credit for plays after "game of thrones", even misspelled). A 2024 Netflix patent warns that personal history can push the actual match down.
- **Netflix's web app** (observed live and read from its code, 4 Dec 2026) sends a search on every keystroke and cancels the one in flight, tolerates typos ("brekaing bad" finds Breaking Bad), and shows a row of suggested searches above a grid of up to 300 titles. Clicking a suggestion narrows the search instead of replacing the text. It logs every text it sends plus the clicked result's position, which is the data its prefix-credit patent needs. No recent searches.
- **Disney+** has no published or patented method for typed title search.

The pattern across all of them: match type decides first, popularity and personal history only reorder titles that match equally well.

## Recommended approach

1. **Search the local library on every keystroke.** Use SQLite's built-in full-text search (FTS5), already in Node: no new dependency. Measured at 10,000 titles: 0.2 to 1.7 ms per search. Search from the first letter (Emby refuses one letter; Infuse doesn't). One table matches word starts as you type, with prefix indexes for 1 to 4 letters as Emby has, so short searches are as fast as whole words; a second matches any 3-letter run inside a word and catches typos ("breking bad", "sevrance", "pokr face" all found the right title first). Index the main, original and alternate titles, with accents removed, "&" read as "and", Roman numerals read as digits ("rocky 2" finds Rocky II), a copy without the leading "The", and a copy without spaces ("spiderman" finds Spider-Man).
2. **Rank in three steps.** First by the share of typed words that matched. Then owned titles before titles that aren't owned (decided 4 Dec 2026). Then by one score: how well the text matched, plus weighted boosts from the sources below. The boosts can lift a title past one match type at most, so a loose match never beats an exact one. For searches under 4 characters, titles rank above people and genres (Emby's rule). Break remaining ties on sort title, then id, so the same search always gives the same order (Emby has no tie-break, so equal scores come back in any order).
3. **Send local results first, then remote ones.** The search route already streams one line per answer. Make the local results the first line, sent without the 250 ms wait. Keep the wait, and a 3-character minimum, for remote lookups. Add remote rows below the local ones, never above the row the keyboard is on.
4. **Search on every keystroke and cancel the one in flight** (Infuse and Netflix's web app both do). Keep the last 10 results of the current search visit so backspacing shows them at once, and show a reply only if its text matches the box (Netflix's web app).
5. **Merge duplicates by id.** A library title and a lookup result with the same TMDB, TVDB or IMDb id become one row that opens the library copy.
6. **Show a person or genre row only for broad searches.** If the top title holds most of the total score, it's a title search: one list, Enter opens row 1. If scores are spread out, the search is broad, so add a person or genre row (Netflix's 2022 patent).
7. **Log searches from day one** so the weights can be tuned against the real goal later (see "Measuring it").

## Where the sources disagree

- **Add or multiply.** Netflix's patents multiply text match by engagement. We add capped boosts after sorting by match type, because Netflix's own 2024 patent warns that personal history can push the actual match down. Engagement still counts, through the past-picks boost.
- **Recent searches.** Emby shows the 20 items most recently opened from search; Netflix's web app and Infuse show none. We follow Emby, because a recently opened title is one keystroke-free click away.

## Sources and proposed weights

The weights below are starting values for discussion, not settled. None of the sources studied publishes weights to copy: Emby and Infuse use no popularity or personal signals at all, and Netflix fits its weights from click data. So these get tuned from our own search log. Each boost runs from 0 to 1 before weighting. Text match counts for 1.0 per match type (exact, starts with, every word starts a title word, appears inside, typo only).

| Signal | Where it comes from | Have it today? | Proposed weight | Notes |
|---|---|---|---|---|
| Text match | Local index over `titles` (main, original and alternate titles) | Data yes, index no | Decides first | Main title counts fully, original title 0.9, alternate titles 0.7 |
| Owned | `titles` table | Yes | Sort step, not a weight | Decided 4 Dec 2026: owned always ranks above not owned, after share of typed words matched |
| Recently watched | Plex watch data (in memory) | Yes, Plex only | 0.30 | Fades by half every 30 days. Jellyfin installs get nothing until its watch data is read |
| Your past picks for these letters | New search log | No | 0.20 | Fades by half every 90 days. Raycast's approach. Credit each pick to every shorter version of what was typed (Netflix patent): opening Severance after "sev" also counts for "s" and "se". Count a pick only if something was watched or added, and use a lower confidence bound so one pick doesn't count as certain |
| Recently downloaded or downloading | `torrent_grabs`, `grabs`, `arr_queue` | Yes | 0.15 (suggested) | Fades by half every 30 days. Not in the tested formula; added because you named it |
| Popularity | Vote counts in Sonarr/Radarr records; TMDB popularity for titles not owned | Yes for owned titles; TMDB popularity only for titles Discover has shown | 0.30 | Logarithm of votes, because votes span six orders of magnitude |
| Trending now | TMDB trending week (already called by Discover) and Trakt trending | Only while Discover is opened | 0.10 (suggested) | Search would read TMDB's trending list itself, cached, so it doesn't depend on Discover being open |
| New or upcoming | Release and air dates in `titles` and TMDB | Yes | 0.10 | Fades by half every 180 days either side of release |
| Watchlist | Plex watchlist, Trakt (needs sign-in), Letterboxd | No | 0.20 (suggested) | No code for any of them. Your 16 Nov answer asked for Trakt and Letterboxd watchlists on Home; the same data would serve search |
| Director or cast you already own | TMDB credits per owned title | No: crew is dropped today | 0.10 (suggested) | Needs one TMDB call per owned title, cached. Your example; lowest certainty of any signal |
| Long title penalty | Title length | Yes | -0.10 | Shorter titles win ties ("Lord of War" over "The Lord of the Rings" for "lord of") |

Not worth adding: MDBList for search (1,000 calls a day), JustWatch (no public API; its terms forbid scraping), TMDB's daily title files (original-language names only, no year), OMDb and TVmaze (nothing over Radarr's IMDb votes). IMDb's free title files are the best offline catalogue if remote lookups stay slow, but they are licensed for personal non-commercial use only, so each install would have to download its own copy.

## Outside catalogue

A local copy of about 190,000 popular titles from TMDB, refreshed weekly, plus TMDB search from 3 letters for rare and unreleased titles. Sonarr and Radarr lookups move to add time. See [implementation.md](implementation.md) and [remote-catalogue.md](remote-catalogue.md).

## Measuring it

Log one row per search visit (a random visit id, which app, final text, clicked title, its position, keystrokes, time to click, and whether something was then watched or added) and one row per text sent (the text, time until results appeared, the top 10 shown with each title's boost values), so new weights can be replayed offline. Netflix's web app logs the same pieces: a visit id, every text sent, the click with its row and position, and time until results draw. The per-text rows are what let a pick be credited to every shorter version of what was typed. Track:
- time from first keystroke to click (the goal);
- fewest keystrokes before the clicked title ranked first;
- how often the clicked title was first, or in the top 3;
- searches that ended with no click.

Later, the weights can be fitted from "clicked title beat the titles shown above it" pairs, corrected for the fact that people click higher rows more. A few hundred clicked searches are enough to move six to eight weights.

## Interface lessons (input for the redesign)

- One ranked list with a small label per row (in library, downloading, not owned), not separate library and Sonarr/Radarr groups. Jellyfin's fixed type sections push an exact show match below every movie.
- Enter opens the top row. Plex sends Enter to "see all results", which costs a step.
- About 10 rows (Baymard's testing; Plex shows 10).
- Before typing: recent searches, recently opened titles, current downloads. Emby's version is worth copying: it records which results you opened (not what you typed), shows the newest 20, and has a Clear button.
- Clicking a suggested person, collection or genre narrows the search and keeps the typed text; clicking it again removes it (Netflix's web app).
- Decided 4 Dec 2026: no "related titles instead" fallback. Netflix shows related titles for the 13% of searches it can't serve, but our search covers the whole catalogue, so every show or film can appear and be added to the library for later. An empty list should only happen when the title doesn't exist anywhere.
- Keep the `/` shortcut and the `tmdb:`, `imdb:`, `tvdb:` shortcuts; Seerr adds `year:`.
- On TV, letters cost several D-pad presses each, so the 1-2 character ranking matters most there.

## Order of work

See [implementation.md](implementation.md).

## Decided 4 Dec 2026

- The plan in [implementation.md](implementation.md) is approved.
- Weights: start with the proposed values in [ranking-spec.md](ranking-spec.md) and tune them from the search log.
- Director or cast boost: kept at 0.10, built last.
- TMDB search replaces Sonarr and Radarr lookups while typing; Sonarr and Radarr are used when adding a title. Installs without a TMDB key keep today's lookup.
- Popular-titles copy: the larger size, about 190,000 titles (100+ votes, about 40 MB).
- Jellyfin installs: read Jellyfin's watch history so "recently watched" works there too.
- Watchlist: Trakt first, with full sign-in (decided earlier on 4 Dec while scoping the web Home screen); Letterboxd later.

## Not verified

- How Plex Media Server scores its own library search (closed source, and the server isn't installed on this Mac).
- How Disney+ and Letterboxd rank results: nothing published or patented; Disney+ was skipped for the web-app check (no account).
- Whether TMDB search matches alternative titles.
- Whether Radarr's lookup record carries popularity, and whether lookups for titles outside the library carry alternate titles (read from code, not from a live reply).
