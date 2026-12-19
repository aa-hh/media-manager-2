# Search: how to build it

Written 4 Dec 2026 from four research reports in this folder:
- [infra-measurements.md](infra-measurements.md): what a keystroke costs today, measured on the live server.
- [remote-catalogue.md](remote-catalogue.md): how to cover titles you don't own.
- [engine-and-placement.md](engine-and-placement.md): where the index runs, with benchmarks.
- [signal-pipeline.md](signal-pipeline.md): how each ranking input reaches the search, with tables and jobs.

The ranking itself is in [ranking-spec.md](ranking-spec.md).

## The short answer

Today every keystroke waits 250 ms, then asks Sonarr and Radarr, which ask their own metadata servers. First results take about 0.45 s and the full list about 1.3 s, with 10 s timeouts in the bad case. Sonarr's server answers "brea" with 20 obscure shows and no Breaking Bad.

Fast search needs the titles on our own server, indexed. The plan is two local indexes in the SQLite file the app already uses, searched on every keystroke in a few milliseconds, with the remote lookup moved out of the way:

| | Today | Planned |
|---|---|---|
| Your library | Only found when Sonarr or Radarr return it | Local index, every keystroke, owned first |
| Popular titles you don't own | Sonarr/Radarr lookup, no popularity order | Local copy of about 190,000 popular titles, refreshed weekly |
| Rare and unreleased titles | Same lookup | TMDB search from 3 letters, added below the local rows |
| Sonarr and Radarr lookups | On every search | Only when you add a title |
| First results on screen, from home | About 450 ms | About 50 to 70 ms (one round trip of 25 to 45 ms, plus drawing) |

Nothing new to install: SQLite's full-text search (FTS5) is built into the Node the server already runs. Measured on the live server: Node 24.22.3 with SQLite 3.53.4, FTS5 and its trigram tokenizer both work. The minimum supported Node, 22.16, has them too.

Results won't jump around: local rows (library and popular titles) come first and stay put. Remote rows only add titles not already shown, below a divider, never above the highlighted row.

## The pieces

### 1. Library index (owned titles)

- Tables `search_titles` (one row per owned title, every ranking input as a number or date) and `search_names` (one row per cleaned-up name), plus two full-text tables over the names: a word table (`prefix='1 2 3 4'`) and a trigram table for typos. Schemas in [signal-pipeline.md](signal-pipeline.md).
- No cap on candidates: at today's 179 titles, or even 5,000, scoring every match takes under 6 ms at the median.
- Kept in step inside `upsertTitle` and `deleteTitle` (`src/server/titles.ts`), in the same transaction as the `titles` row. Every write to `titles` happens there. Name rows are only ever deleted and re-inserted, never updated in place: an in-place update silently breaks the full-text index (measured).
- Personal inputs (recently watched, downloaded, past picks) only apply to owned titles in practice, and this index is never capped, so they always count.

### 2. Local copy of popular titles (not owned)

- About 190,000 titles (decided 4 Dec 2026: the larger size), roughly 150,000 films and 45,000 shows, matching the IMDb count at 100+ votes. The most-voted on TMDB, fetched with the install's own TMDB key. Each row: English title (the app sends TMDB no language, and has no language setting), original title, year, type, popularity, vote count, TMDB id.
- Refreshed weekly: about 10,000 TMDB list pages at 20 titles each, about 4 minutes at the 47 calls a second measured with 40 in parallel (see "TMDB's 500-page limit" under Check before building); the job sends 12 at once, so its own time is not measured yet. TMDB's trending and upcoming pages are added daily, so unreleased titles appear.
- Stored in popularity order, so a search can stop at the first 500 matches: 0.02 to 0.08 ms for 1 to 4 letters at 190,000 titles (measured on an IMDb-built copy), and under 10 ms at the median for every kind of search at 200,000 with the typo fallback in the same order (measured on generated titles). The cap costs nothing for owned titles, which live in the library index. It only drops low-popularity not-owned titles, which remote search can still bring.
- About 82 MB in the database file (see "Size of the copy" under Check before building).
- Adding a show from the copy needs its TVDB id: a show from the copy or from TMDB search opens at `/title/tmdb-tv/<id>`, and the server gets its TVDB id from TMDB on the click, as Discover cards already do.
- TMDB's terms allow caching for up to 6 months and require its logo and a "not endorsed" notice. IMDb's free files are the fallback source; they allow only personal use, need a credit line, and each install would download its own copy.

### 3. Remote search (rare and unreleased titles)

- TMDB `/search/multi` from 3 letters, after a 250 ms pause in typing (decided 4 Dec 2026: replaces Sonarr and Radarr lookups while typing). Its results get the same score; titles already shown are dropped; the rest go below a divider.
- Sonarr and Radarr lookups leave the typing path entirely. They stay for adding a title and for `tmdb:`, `tvdb:` and `imdb:` searches.
- Installs without a TMDB key keep today's Sonarr and Radarr lookup as the remote source, and have no popular-titles copy. Their library search is still local and instant.

### 4. Ranking

One TypeScript module on the server, used for the web app, the desktop app and the TV. Clients only draw what it sends. See [ranking-spec.md](ranking-spec.md).

### 5. The request

- Same route, `GET /api/search`, one JSON object per line as today.
- Line 1: library and popular-title results, written at once.
- Line 2: remote results, if any.
- Add the header `X-Accel-Buffering: no`. Whatbox puts nginx in front of the app, and nginx holds streamed replies by default; this header makes it pass each line straight through.
- The web app sends a request on every keystroke with no wait and cancels the one in flight (it already cancels). The server waits 250 ms before starting the remote lookup, and skips it if the request was cancelled meanwhile.
- No WebSocket (nginx can't carry them over the HTTP/2 connection already open), no compression for these small replies.

### 6. Ranking inputs and the search log

As in [signal-pipeline.md](signal-pipeline.md), with two differences from that report, following the spec: owned is a sort step, not a boost; and a plain click on a result gets half credit as a past pick, while a click followed by a play or add within 24 hours gets full credit. The past-picks confidence bound is 95%, as the spec says.

- Recently watched: copied into `search_titles` whenever the Plex listing rebuilds; Jellyfin polled every 10 minutes (needs a new Jellyfin call; decided 4 Dec 2026).
- Recently downloaded: from the `grab` event.
- Trending: search reads Discover's saved Trending row, which keeps it refreshed. No new TMDB or Trakt caller.
- Search log: four new tables (`search_visits`, `search_texts`, `search_prefixes`, `search_prefix_picks`; `search_log` is already taken by automatic searches), a click route, and a job that settles clicks and prunes the log after 90 days.

## What it needs, all in

| Kind | What |
|---|---|
| Software to install | Nothing |
| New tables | `search_titles`, `search_names`, two full-text tables over them; the same four for the popular-titles copy; four search-log tables |
| New jobs | `search-signals` (every 10 min), `search-log` (every 5 min), popular-titles refresh (weekly, plus daily trending and upcoming) |
| New routes | `POST /api/search/click` |
| Outside calls | About 10,000 TMDB calls a week, plus one TMDB search per pause in typing. Fewer Sonarr and Radarr calls than today |
| Disk | About 82 MB for the popular-titles copy (one copy, rebuilt in place) plus the library index, and up to about 22 MB of search log at 90 days. Backups grow by the same |
| Memory | A few MB while searching. The weekly refresh holds about 197,000 titles in memory for the 4 or so minutes it fetches |

## Order of work

1. **Library index and ranking.** Index, cleaning, match levels, owned-first, the nginx header, no client wait. Fixes "I own it but it doesn't show". No outside calls change.
2. **Search log and click route.** Start collecting data early: it tunes every weight later and feeds past picks.
3. **Popular-titles copy (about 190,000 titles) and TMDB search.** Sonarr and Radarr lookups move to add time.
4. **Ranking inputs.** Recently watched, downloaded, trending, Jellyfin watch data.
5. **TV search screen** on the same route (built 4 Dec 2026 against today's lines; it groups rows by whether the library holds them, not by line).
6. **Later:** watchlist boost (Trakt first), then the director/cast boost; fitting the weights from the log; and, only if measured as needed, a precomputed answer table for every 1 and 2 letter search held on each client.

On step 6: with a 25 to 45 ms round trip from home, the first results already land well under the 100 ms that feels instant. The precomputed table pays off mainly on the TV and on slow connections, so it waits for real numbers from the search log.

## Rejected, and why

- **A search index on each client** (web and TV): two rankings to keep in agreement, and a 190,000-title copy is too big for a web page or a TV (5 to 31 MB compressed, 31 to 614 MB of memory, measured).
- **One ranking compiled for every platform** (JavaScript on the TV, Kotlin Multiplatform, Rust): works, but a second runtime or language for no gain over ranking on the server.
- **A separate search server** (Meilisearch, Typesense): another program to install, update and back up, for a library of a few thousand titles.
- **Fetching every 1 to 3 letter search from Sonarr and Radarr ahead of time**: 18,278 searches per service, storing the same badly ranked lists.

## Check before building

- **nginx holding streamed lines.** Add the header either way; confirm with one signed-in request.
- **TMDB search speed and ranking.** `/search/multi` takes about 106 ms from the server and ranks 1 to 4 letter searches poorly.
- **TMDB's 500-page limit.** TMDB refuses page 501 ("Pages start at 1 and max at 500") and caps `total_results` at 20,001 per listing. Split by year, no year exceeds 10,000 titles (largest about 5,500). Films with 6+ votes are 153,830 and shows with 3+ votes 43,838 (13 Dec 2026). About 10,000 pages at about 47 calls a second with 40 in parallel and no 429s, about 4 minutes.
- **Whether the server sees a cancelled request.** `c.req.raw.signal` is set on a client abort with `@hono/node-server` 2.1.4 (verified by test), so the 250 ms server-side wait works.
- **Size of the copy.** One copy, rebuilt in place after the whole fetch succeeds. Measured on 197,668 generated titles: about 82 MB storing the cleaned name and its digit form, 144 MB with the no-article and no-spaces forms, which is why those are built in memory when ranking. The write takes about 15 s of work, during which the copy is partial.
- **Timings on a real Google TV.**
