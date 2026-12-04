# Covering titles you don't own: remote search, a local copy, or both

Research date: 4 Dec 2026. Builds on [README.md](README.md) and parts C and D of [matching-and-ranking.md](matching-and-ranking.md). Every fact is marked **verified** (measured, or read in code or official docs during this research) or **inferred** (reasoning, or a source not confirmed). Spot-checked by the main session: SkyHook's answer for "brea" (20 shows, no Breaking Bad).

## Answer

Use both. Keep a local copy of about 60,000 to 200,000 popular films and shows in SQLite, refreshed weekly, and search it in the same pass as the owned library. Call remote search only from 3 letters, after the existing 250 ms wait. Add remote rows only below the local ones, and only titles the local list doesn't already show.

- **The local copy is faster.** Measured on this Mac: 0.02 to 0.3 ms per search, against 0.5 to 1.6 s per remote call.
- **It ranks better on short searches.** Sonarr's and Radarr's metadata servers rank 1 to 4 letter searches without popularity. For "brea", Sonarr's server returned 20 shows (Bref., Bread, La Brea) and no Breaking Bad. The local copy put Breaking Bad first from "br".
- **It covers most of what people look for.** Titles with 1,000+ IMDb votes hold 96.6% of all film and show votes; titles with 100+ votes hold 99.4%. Vote share stands in for real searches until the search log exists (**inferred**).
- **Remote search still covers the rest:** unreleased titles (Avengers: Doomsday and Dune: Part Three have 0 IMDb votes today) and obscure ones.

## Correction to earlier notes

The README said Sonarr's and Radarr's lookups match whole words only. That was wrong. Sonarr's metadata server (SkyHook) does match partial words: "brea" returned Bread, La Brea, Big Break and Prison Break. The problem is ranking: short searches come back as 20 obscure matches in no popularity order, so Breaking Bad never makes the 20 (**verified**, live calls on 4 Dec 2026). The README is corrected.

## What adding a title needs (from the code)

- `addSeries(tvdbId)` and `addMovie(tmdbId)` in `src/server/add.ts`: shows need a TVDB id, films a TMDB id (**verified**).
- Both call `lookupTitle` (`src/server/search.ts:176`), which looks the title up by id at the moment you add it (**verified**).
- The app already sends `imdb:tt…` searches to both services (`search.ts:136`). Sonarr accepts `imdb:`, `tmdb:` and `tvdb:` searches (`SkyHookProxy.cs` lines 74–120 in Sonarr/Sonarr) (**verified**).
- So a local-copy row needs only one id. An IMDb id resolved to Breaking Bad's TVDB id in 0.47 to 0.57 s on SkyHook; Radarr's server resolved an IMDb id in 0.55 s (**verified**). That wait happens on the click, not while typing.
- Each install supplies its own TMDB key: the `tmdb.apiKey` setting, `src/server/services/tmdb.ts:141` (**verified**).

## Option a: a remote call on each keystroke after a short wait

Measured from this Mac, keyless (**verified**):

| Call (what the user's Sonarr or Radarr calls behind its lookup) | Time | Reply size (20 results) |
|---|---|---|
| SkyHook `GET /v1/tvdb/search/en/?term=…` | 0.47 to 1.62 s over 9 calls | 36 to 45 KB |
| Radarr `GET api.radarr.video/v1/search?q=…` | 0.88 to 0.95 s | 590 KB (about 26 KB per film, with credits, translations and keywords) |
| TMDB `/search/multi` | not measured (needs a key) | 20 per page |

Short-search quality (**verified**): SkyHook "b" gave B: The Beginning, B&B; "bre" gave Bref., La Brea, Laid Bare. Radarr "bre" gave Shoo Bre, Hayde Bre, and the same list for "breaki" as for "bre". TMDB's short-search quality is untested.

These times come before the user's own Sonarr or Radarr adds its step and before the 250 ms wait. See [infra-measurements.md](infra-measurements.md) for the live numbers.

## Option b: a local copy of popular titles

### Real numbers from IMDb's free files (downloaded 4 Dec 2026, verified)

Totals: 762,688 films, 309,748 series and 74,765 mini-series; 1,739,383 titles have ratings.

| At least | Films | Shows (series + mini-series) | Bytes of main titles | Main + original titles | Original title differs |
|---|---|---|---|---|---|
| 100 votes | 148,613 | 44,054 | 3.1 MB | 4.1 MB | 53,492 |
| 1,000 votes | 49,660 | 13,072 | 0.97 MB | 1.28 MB | 16,894 |
| 10,000 votes | 12,736 | 2,886 | 0.23 MB | 0.27 MB | 2,392 |

Share of all film and show votes covered: 87.0% at 10,000+, 96.6% at 1,000+, 99.4% at 100+.

Alternate titles, from the first 60 MB of title.akas (82,680 of the 192,667 titles): after removing case and accent copies, each title has 8.6 other names at 100+ votes, 15.7 at 1,000+ and 24.4 at 10,000+. Keeping only English-speaking regions, worldwide titles and original titles leaves 1.2, 1.7 and 2.4.

### Size and speed in SQLite (node:sqlite, Node 26.10, verified)

| Build | Titles | Names indexed | File size | Search time (median) |
|---|---|---|---|---|
| 100+ votes, word-start and typo tables, main + original titles | 192,667 | 246,159 | 58.1 MB (24.6 word-start, 24.4 typo, 9.1 rows) | "b" 27 ms, "the" 36 ms, "brea" 0.46 ms |
| 100+ votes, word-start table only, rows numbered by popularity, main + original + English-region alternate titles (sampled) | 192,667 | 317,889 | 31.4 MB | 0.02 to 0.08 ms for 1 to 4 letters; 0.17 to 0.25 ms for two words |
| Same at 1,000+ votes | 62,732 | 118,234 | 11.1 MB | 0.02 to 0.27 ms |
| 100+ votes with every region's alternate titles (sampled) | 192,667 | 950,005 | 209.7 MB | "b" 65 ms |

With English-region alternate titles for every title, about 40 to 45 MB at 100+ votes and about 15 MB at 1,000+ (**inferred**, scaled from the sample).

**One build choice decides short-search speed (verified).** Sorting every match by votes makes 1 to 2 letter searches slow (7 to 65 ms). Instead, give each name a row id of popularity rank × 64 + name number. Then `ORDER BY rowid LIMIT 200` stops after the most popular matches, and 1 to 2 letter searches drop under 0.1 ms. Match-type ranking then re-sorts those 200. Also run one exact-title query, so an unpopular exact match isn't lost (**inferred**).

Right answers (**verified**): "la casa de papel" → Money Heist; "sen to chihiro" → Spirited Away; "amelie" → Amélie; "das boot" → both, film and series; "squid" → Squid Game. Korean "ojingeo" found nothing, because no English-region record carries it.

Build cost: parsing title.basics and title.ratings took 28 s with 737 MB peak memory (a simple script holding all 1.7M vote counts in memory); inserting 192,667 titles took 2.5 s.

### Where a local copy could come from

| Source | What it gives | Bulk access | Terms for an app others install | Verdict |
|---|---|---|---|---|
| **TMDB discover/popular paging** | Title in the user's language, original title, year, popularity, vote count, TMDB id; upcoming titles included | Each install's own key. Up to 500 pages × 20 per query, so split by year to go past 10,000 (cap from TMDB forum posts, not official docs, [forum](https://www.themoviedb.org/talk/66f6d91fb9fd27627950d0b4)) (**inferred**) | Non-commercial; cache at most 6 months; logo and "not endorsed" notice; no "derivatives of … TMDB Content" (clause 1.C, [terms](https://www.themoviedb.org/api-terms-of-use)) (**verified**). A weekly-refreshed search cache looks like caching, not a derivative (**inferred**) | Probably the best main source: the app already uses TMDB under these terms. About 2,500 pages for 50,000 films and 750 for 15,000 shows, about 80 s at TMDB's roughly 40 requests a second (**inferred**). Shows need a TVDB id: get it on click through Sonarr's `tmdb:` search |
| IMDb non-commercial files | Main and original title, year, type, votes; regional titles in title.akas; IMDb id only | Free, no key. 231.5 MB + 8.8 MB per refresh (+526 MB for regional titles), refreshed daily | "personal and non-commercial use" ([data.imdb.com](https://data.imdb.com/non-commercial-datasets/)). IMDb's help page says the data must not be "repurposed" into a film database "except for individual personal use", requires the credit line "Information courtesy of IMDb (https://www.imdb.com). Used with permission.", and permission can be withdrawn ([help page](https://help.imdb.com/article/imdb/general-information/can-i-use-imdb-data-in-my-software/G5JTRESSHJBBHTGX)) | Best measured coverage. Each install downloading for its owner fits "individual personal use" (**inferred**, not legal advice). The app must never ship or host the files. Heavy weekly download |
| TMDB daily id exports | `id`, `original_name`, `popularity` only (TV file: 238,334 rows, 5.2 MB) (**verified**) | Free, no key | TMDB terms | Not usable as a title list: original language only, no year |
| Wikidata | Names in every language; IMDb, TMDB film, TMDB TV and TVDB ids | Join queries timed out; full dump 157.6 GB gzip (**verified**) | CC0 | Too slow and large to be the copy. Good for mapping ids in batches of 100 (sampled 10,000+-vote titles all had a TMDB id; 99/100 shows a TVDB id) (**verified**) |
| SkyHook / api.radarr.video | Full records per title | No bulk endpoint. Radarr has `/v1/list/imdb/popular` (100 films) and `/top250` (**verified**) | No published terms | Not a source |
| Trakt | Lists with TMDB, TVDB and IMDb ids (`src/server/services/trakt.ts:49–50`) | Needs a client id; 1,000 reads per 5 minutes | Not read this time | Only for installs that set up Trakt |
| Stremio's Cinemeta feed | 19,975 titles: name, year, type, IMDb id, rating, popularity | One 3.75 MB file (**verified**) | No terms for use outside Stremio | Shows that 20,000 titles is enough for one big app's instant search. Don't build on it |

**Gap in any copy built from votes:** titles with no votes are missing (**verified**). 2026 has 30,244 titles but only 3,952 with 100+ votes; 2027 has 2,311, none with 100+. Fill it by adding TMDB's upcoming and trending pages each day (**inferred**).

## Option c: reuse shorter searches, fetch common prefixes ahead of time

- **Reusing a shorter search's results rarely applies.** It only works when the shorter search returned less than a full page. SkyHook and Radarr returned a full 20 for "b", "br", "bre" and "breaki" (**verified**).
- **Fetching every 1 to 3 letter prefix ahead costs 18,278 searches per service** and stores the same poor-quality lists (**inferred**).
- Verdict: a local copy does all this better. Keep the existing exact-text cache.

## Comparison

| | a. Remote after a wait | b. Local copy | c. Reuse and fetch ahead | d. b, plus a from 3 letters |
|---|---|---|---|---|
| Time per keystroke | 250 ms wait + 0.5 to 1.6 s (measured) | 0.02 to 0.3 ms (measured) | Instant when cached, else as a | Local rows in about 1 ms; remote rows 0.75 to 2 s later |
| Short-search quality | Poor: no popularity (measured) | Ranked by popularity (measured) | Poor | Good |
| Freshness | Live | Weekly + daily trending and upcoming | Up to 10 min; stale prefixes | Live for the rest |
| Storage | Under 1 MB | 11 MB (60k titles) to about 45 MB (190k) | 18,278 lists × 2 services | Local copy + cache |
| Build or refresh cost | None | TMDB: about 3,000 calls a week (inferred). IMDb: 240 MB download, about 30 s parse | 36,000 calls to fill | As b |
| Terms | Own services | TMDB: fits the 6-month cache rule (inferred). IMDb: personal use plus credit line | Fine | As b |
| Coverage | All titles | 96.6% of votes at 1,000+, 99.4% at 100+; no unreleased titles | As a | All titles |
| Ids for adding | Directly | One id; the other resolved on click (about 0.5 s) | As a | As b for local rows |

## What comparable apps do

- **Seerr / Overseerr / Jellyseerr:** TMDB `/search/multi` after a 300 ms wait, no local catalogue ([competitors.md](competitors.md)).
- **Ombi:** the header box waits 600 ms, then opens a results page; no list as you type (`src/Ombi/ClientApp/src/app/my-nav/nav-search.component.ts` lines 46–51) (**verified**).
- **Plex:** 500 ms wait, no online search for one letter ([competitors.md](competitors.md)). The web client in Plex.app 4.160.0 sends one search request carrying `searchProviders` and `cloudSearchTypes` and labels a section "On Plex" (**verified**, minified file only).
- **Stremio:** searches about 20,000 titles on the device from Cinemeta's feed, re-downloaded when the search screen loads, keeping the old list if the download fails; popularity and IMDb rating each add a boost weighted 0.5 (`src/models/local_search.rs` in stremio-core) (**verified**).

## Adding late results without moving what the user is about to click

| Source | What it does | Where |
|---|---|---|
| VS Code quick open | Shows fast results first; waits up to 200 ms (`SYMBOL_PICKS_MERGE_DELAY`) so fast and slow results can appear together "to reduce flickering"; adds slow results below a divider; keeps the highlighted row if it is still in the fast results (**verified**) | `src/vs/platform/quickinput/browser/pickerQuickAccess.ts`; `src/vs/workbench/contrib/search/browser/anythingQuickAccess.ts` |
| Firefox address bar | Always updates the first row (the Enter target) in place; never reuses a row for a different source; removes the previous search's rows after 400 ms or when the search finishes (**verified**) | `browser/components/urlbar/UrlbarView.sys.mjs` in mozilla/gecko-dev |
| Algolia autocomplete | Waits for every source and replaces the list once; marks the panel "stalled" after 300 ms (**verified**) | `packages/autocomplete-core/src/onInput.ts` |
| Core Spotlight | Delivers results in batches; Apple's tutorial appends each batch (**verified** for the API only) | [CSSearchQuery](https://developer.apple.com/documentation/corespotlight/cssearchquery) |

What to copy:
1. Show local rows (library and local copy) at once.
2. Add remote rows only below them, under a divider, never above the highlighted row (VS Code).
3. Drop remote rows whose id is already shown, so they add titles instead of reordering.
4. Keep the previous rows up to 400 ms while new ones load instead of blanking the list (Firefox).
5. Not Algolia's wait-for-everything: the slowest source would hold up instant local rows.

## Recommendation

1. **Build the local copy from TMDB with the install's own key.** Top films and shows by vote count, split by year to get past the page cap; start with about 50,000 films and 15,000 shows. Store the title in the user's language, original title, year, type, popularity, vote count and TMDB id. Refresh weekly; add TMDB's trending and upcoming pages daily. Same SQLite file and word-start index as the library, rows numbered by popularity. About 11 to 16 MB (**inferred**). IMDb's files are the fallback if TMDB's page cap or call cost proves worse; if used, each install downloads its own copy, the app shows IMDb's credit line, and the data is never shipped.
2. **Get the missing id on click.** For a show, run Sonarr's `tmdb:` search inside `lookupTitle` (about 0.5 s).
3. **Search remotely from 3 letters, after 250 ms**, using TMDB `/search/multi`, with Sonarr and Radarr only for adding. Add rows below the local ones, dropping ids already shown, keeping the highlighted row.
4. **Skip option c.** Keep the 10-minute exact-text cache only.
5. **Measure first.** With a TMDB key, time `/search/multi` and check how it ranks 1 to 4 letter searches. After launch, log how often the clicked title came from the local copy and how often from remote search.

## Not verified

- TMDB search speed and short-search quality (no key used).
- TMDB's 500-page cap, and how many calls a full TMDB copy takes.
- Whether a weekly TMDB search cache counts as a "derivative" under clause 1.C.
- Whether IMDb's "individual personal use" covers an install shared with family or friends.
- Trakt list page limits and terms.
- The real share of searches a local copy would answer.

## Downloads (all deleted after use)

title.ratings.tsv.gz (8.8 MB), title.basics.tsv.gz (231.5 MB) and the first 62.9 MB of title.akas.tsv.gz from datasets.imdbws.com; tv_series_ids_12_04_2026.json.gz (5.2 MB) from files.tmdb.org; Cinemeta's feed.json (3.75 MB); Radarr's `list/imdb/popular` and `list/imdb/top250` (4.9 and 13.6 MB); search replies and source files each under 600 KB.
