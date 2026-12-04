# How media apps rank search results

Research date: 4 Dec 2026. Goal metric for our app: time from first keystroke to click on the right result.

Every claim names its source. "Inferred" marks my own reading, not something a source states. "Observed" marks a live request I sent on 4 Dec 2026 (no login, no personal data).

---

## 1. Plex

### 1a. What the desktop client sends (static read of the bundled web client)

Source: `/Applications/Plex.app/Contents/Resources/web-client/js/main-8792-e90a21a5fe7ae941e8eb-plex-4.160.0-75ddd7b.js` (web client 4.160.0). Module numbers below are webpack module ids inside that file, so they can be grepped.

- **Two kinds of source per search.** For each connected server and each provider, the client starts one request in parallel (search saga around `function*rP`).
  - Your own server: `GET <search feature key>` with `query`, `limit=100`, `includeCollections=1`, `includeExternalMedia=1`, and `searchTypes` when the server offers the newer "universal search" feature. The key is `/hubs/search` on older servers (module defining `LegacyLibraryProviderModel`).
  - Plex's cloud Discover provider (`tv.plex.provider.discover`, module 34041): `query`, `limit=30` (constant `FC=30`, module 44048), `searchTypes`, `searchProviders`, `includeMetadata=1`, `filterPeople=1`. Live TV goes in a separate request with `searchProviders=plexFAST`.
- **Provider names** the client can ask for: `discover`, `plexAVOD`, `plexFAST`, `plexTVOD`, `tidal` (module 61940 enum). Users toggle them under "Sources to Search"; the choice is saved with `PUT /settings/searchProviders` (`disabledIdentifiers`).
- **One-character queries skip the cloud.** `1===t.length&&l.isCloud` returns empty results for cloud sources, so a single letter only searches your own servers.
- **Debounce 500 ms.** The search trigger runs through a `setTimeout` debounce hook (module 60237) with delay `dk=500` (module 44048).
- **Partial results.** The client polls every 250 ms and marks results "populated" once at least half of the sources have answered (`e.length/s.length>=.5`), so slow sources do not hold back the list.
- **Each result keeps its own `score`** (`score:Number(t.score)`). Responses arrive in three shapes (legacy `Hub` list, `SearchResults` groups, flat `SearchResult`); hub items are flattened into one list with `score` and `reason`.
- **Adult titles** from the cloud are dropped (`isAdult`).

### 1b. How the client merges and orders results (module 53134)

1. Concatenate all sources, Discover first, then each group's results sorted by `score` descending.
2. Drop anything with `score < 0`.
3. **Collapse duplicates into one row.** Two items join the same row when they share `guid`, or when type, subtype, normalised title, parent title, grandparent title and year all match. A show and an episode of that show also join. The title normaliser (module 64320) turns ` & ` into ` and `, turns `-` into a space, strips punctuation and accents, collapses spaces and lowercases.
4. **Inside a row, the copy on your own server comes first**, then copies that have media files, then by server order; Discover copies go last. Clicking the row opens `items[0]`, so it opens your library copy whenever one exists.
5. **Row score = best score from your servers + best score from online sources** (the third argument `!0` switches on this sum). A title you own that Discover also returns therefore outranks a title found in only one place. Whether the two score scales are comparable is not visible from the client (inferred: they are not designed to be added, but the sum works as an ownership boost).
6. Sort rows by score descending; the quick-search dropdown keeps the top 10 (`yM=10`) and appends a "see all results" row.
7. Each row shows where it lives: your server's name for local items; "More Ways to Watch", "Free On Demand", "Available to Rent", "Available to Buy" or "Available to Rent or Buy" for cloud items (module 26506).
8. Plex staff builds have a "Show result scores" developer flag (`showResultScores`), employee-only.

### 1c. Before typing and keyboard behaviour

- **Recent searches**, at most 5 (`Dy=5`), newest first, de-duplicated case-insensitively per filter tab (module 93556). Each can be deleted with an x. A search is saved when the user picks a result or opens the full results page.
- The dropdown uses the Downshift library: arrows move, Enter selects. **The default highlighted row is "see all results", not the top hit** (`defaultHighlightedIndex:k` where `k` is that row). So Enter after typing opens the full page rather than the first result.
- Filter tabs ("pivots"): Top Results, Movies & TV, Shows, Movies, Episodes, People, Live TV, Music, Photos, and more (module 61940).
- Discover returns `suggestedTerms` (query completions), but no file in the bundle reads that field: the desktop client ignores it.

### 1d. Plex Media Server `/hubs/search` (official docs)

Source: https://developer.plex.tv/pms/ (Search > Search Hub).

- Searches all sections or one, returns hubs split by type. It "performs spell checking, looks for partial matches, and orders the hubs based on quality of results."
- Returns related matches too: a genre or actor match brings in titles with that genre or actor, tagged with `reason` (`section`, or a hub id such as `actor`), `reasonTitle` (e.g. "Arnold Schwarzenegger") and `reasonID`.
- `sectionId` "gives context to the search, and can result in re-ordering of search result hubs". `limit` is per hub, default 3.
- "This request is intended to be very fast, and called as the user types."
- Separate `/hubs/search/voice` uses Levenshtein distance (edit distance: the number of single-letter changes between two strings), is slower, and returns a `distance` per result.
- How the server computes `score` is not documented. Plex Media Server is closed source.

### 1e. Plex Discover search, observed behaviour

Observed: `GET https://discover.provider.plex.tv/library/search?query=…&limit=8&searchTypes=movies,tv&searchProviders=discover&includeMetadata=1&filterPeople=1` works without a login. Scores run 0 to 1.

| Query | Top results (score) | Reading |
|---|---|---|
| `dun` | Dune 2021 (0.86), Dune: Part Two (0.76), Dune: Part Three (0.76), Dune: Prophecy (0.65), Dunkirk (0.61) | Prefix match from 3 letters; popular titles first |
| `dune` | Dune 2021 (0.93), Part Two (0.77), Part Three (0.77), Dune 1984 (0.68) | Exact title match plus popularity: 2021 beats 1984 |
| `brekaing` (typo) | Breaking Bad (0.62), Breaking Up (0.49) | Typo tolerance |
| `breaking ba` | Breaking Bad (0.71), El Camino: A Breaking Bad Movie (0.48) | Prefix on the last word |
| `lord of` | Lord of War (0.76), three Lord of the Rings films (0.70) | Shorter exact-prefix title wins over more popular longer titles |
| `dune` | ... Revenge of a Blonde (0.44) | Inferred: matches an alternate or foreign title |

Results come in one group, id `external`, titled "More Ways To Watch", plus `suggestedTerms` (e.g. for `dun`: "dune", "Dunkirk", "Dunki", "dundee"...).

---

## 2. Jellyfin (open source)

### 2a. Server ranking, current releases (v12.x)

Search was rebuilt into pluggable "search providers" in commit `07a802d8` "Implement search providers" (3 May 2026); the code is in the v12.0 and v12.4 tags (checked via the GitHub API). Both `/Items?searchTerm=` and `/Search/Hints` go through it.

- **Built-in provider** `SqlSearchProvider`: https://github.com/jellyfin/jellyfin/blob/master/Emby.Server.Implementations/Library/Search/SqlSearchProvider.cs
  - Matches when `CleanName` contains the term, or `OriginalTitle` contains it (case-insensitive LIKE), or `SortName` contains it. `CleanName` is a lowercased, accent-stripped copy of the name. The `SortName` match is commented as a "great benefit for users with metadata in non-latin script since SortName is ... stored transliterated".
  - **Four score tiers, no popularity, no typo tolerance:** exact name 100, name starts with term 80, a word in the name starts with term 75 (implemented as "contains term + space"), anything else 50. Ties break by item id. Limit 100.
  - Hides alternate versions of the same movie when the main version also matched.
  - Applies user access rules (parental rating, hidden libraries) inside the query.
- **Plugins can add providers**: `SearchManager` runs every external provider and the built-in one in parallel, keeps each item's best score, and uses the built-in provider only when external providers return nothing. https://github.com/jellyfin/jellyfin/blob/master/Emby.Server.Implementations/Library/Search/SearchManager.cs
- **Final ordering for `/Items`**: `OrderMapper.MapSearchRelevanceOrder` sorts exact match (on `CleanName` or `OriginalTitle`) before "starts with term + space", before "starts with term", before everything else. https://github.com/jellyfin/jellyfin/blob/master/Jellyfin.Server.Implementations/Item/OrderMapper.cs
- **Typo tolerance needs a plugin.** The Meilisearch plugin (345 stars, active Nov 2026) sends search to a Meilisearch instance for "fuzzy matching, typos": https://github.com/arnesacnussem/jellyfin-plugin-meilisearch

### 2b. Older ranking (10.9, SQLite)

https://github.com/jellyfin/jellyfin/blob/v10.9.11/Emby.Server.Implementations/Data/SqliteItemRepository.cs (lines ~2328-2345, 2810-2825)

- A summed `SearchScore`: +10 if name or original title starts with the term, +10 if exact, +10 if it contains the term, plus 1 per tag/genre/person value containing it, 2 per value starting with it, 10 per exact value. Contains-matching only for terms longer than one character. Sort: score descending, then sort name.
- So 10.9 let people and genre matches raise a title; v12 dropped that and matches on names only.

### 2c. Web client

https://github.com/jellyfin/jellyfin-web/tree/master/src/apps/legacy/features/search

- **Debounce 500 ms** (`useDebounceValue(query, 500)` in `routes/search.tsx`).
- **Before typing ("suggestions")**: 20 movies, series or artists, sorted by `IsFavoriteOrLiked` then `Random` (`api/useSearchSuggestions.ts`).
- **One request per type** via `/Items` with `limit=100`, shown in **fixed sections** in this order: Movies, Shows, Episodes, People, Studios, Playlists, Artists, Albums, Songs, ... Collections (`constants/sectionSortOrder.ts`). Relevance only orders items inside a section; the type order never changes. No online results.

### 2d. Emby

Closed source since 2018; I found no published ranking description. Not researched further.

---

## 3. Overseerr, Jellyseerr, now "Seerr"

Overseerr (`sct/overseerr`) is archived; Jellyseerr moved to `seerr-team/seerr` ("Open-source media request and discovery manager for Jellyfin, Plex, and Emby").

- **Search = TMDB `/search/multi`, order untouched.** https://github.com/seerr-team/seerr/blob/develop/server/routes/search.ts. The server then looks up each TMDB id in its own media table and attaches status; it does not re-rank.
- **Status badges, not ranking, mark what you have.** Title cards show a small status badge for Available, Partially Available, Processing, Pending (`src/components/TitleCard/index.tsx`, `StatusBadgeMini`). Seerr keys the lookup by TMDB id **and** media type; old Overseerr keyed by TMDB id alone, so a movie and a show sharing a number could collide.
- **Typed shortcuts** (`server/lib/search.ts`): `tmdb:123`, `imdb:tt…` or `imdb:nm…`, `tvdb:123` jump straight to an item; `year:1999 title` runs movie and TV searches filtered by year and appends TV after movies.
- **Debounce 300 ms** (`src/hooks/useDebouncedState.ts`, `debounceTime = 300`).
- No recent searches; no library-first results.

### TMDB itself

- `/search/multi` takes `query`, `include_adult`, `language`, `page`; the reference page says nothing about ranking. https://developer.themoviedb.org/reference/search-multi
- TMDB's popularity page says popularity "helps us boost search results". Movie popularity is built from daily votes, views, favourites, watchlist adds, release date, total votes and the previous day's score; for TV, the next or last episode date replaces release date. https://developer.themoviedb.org/docs/popularity-and-trending
- Whether TMDB matches alternate titles or prefixes is not documented.

---

## 4. Stremio, Kodi, Infuse

### Stremio (open source)

- **Instant suggestions run on the device**, from an index of Cinemeta's popular-title feed, while the full search goes to add-ons. `src/models/local_search.rs` in https://github.com/Stremio/stremio-core (branch `development`).
- The index library (https://github.com/Stremio/local-search) "Able to index and search through 20 000 film titles in a few milliseconds"; it combines tf-idf (rarer words count more), Levenshtein edit distance and a prefix boost. Defaults: max edit distance 1, edit-distance boost 2, prefix boost 1.5, score threshold 0.48 (`src/lib.rs`).
- **Popularity and rating multiply the text score**: `exp(0.5 × rating / max rating) × exp(0.5 × popularity / max popularity)`, so the best-known title gets up to e (about 2.7×) over an unknown one with the same text match.
- Pasting a magnet link skips suggestions.
- Keeps a search history (`src/types/search_history/`), used as recent searches.

### Kodi (open source)

- Library title search is SQL `LIKE '%term%'` on title or original title, no scoring: https://github.com/xbmc/xbmc/blob/master/xbmc/video/VideoDatabase.cpp (`CVideoDatabase::GetMoviesByName`). Result order is not set in that query (inferred: list sorting decides).

### Infuse

- No official description of search. Firecore staff say home-screen search "will only display content from items that are included in Infuse's library": https://community.firecore.com/t/search-function-in-library/18117 . Nothing on ranking.

---

## 5. Big services

### Netflix

- "Challenges in Search on Streaming Services: Netflix Case Study" (SIGIR 2019): https://arxiv.org/abs/1903.04638
  - Instant search: "with every keystroke we provide a set of useful results, instantly."
  - **Median query on TVs is 3 characters**; short partial queries make spell correction hard because a typo and an unfinished word look alike.
  - "roughly 75% of searches" are fetches of a known title; the rest are "find" (a need, no title) and "explore" (broad, e.g. "horror movies").
  - "at least 13% of searches on Netflix are for out-of-catalog videos"; the goal is no "dead-end": show related titles instead.
  - "more than 20% of discovery streaming happens through Search".
  - Users expect a title "prominently placed in results when users query it by a prefix of the title".
- "Augmenting Netflix Search with In-Session Adapted Recommendations" (2022): https://arxiv.org/abs/2206.02254 . The search page before typing (Netflix calls it "pre-query") shows personalised recommendations using titles and genres the member engaged with during the current session; +6% relative on offline ranking metrics over production. No online numbers.
- UniCoRn (2024): https://arxiv.org/abs/2408.10394 . One model serves search, the pre-query page and "More like this". Inputs: user id, query, country, source title, task; features include per-query click counts of each title. Personalising it gave +7% offline for search, +10% for recommendations; online only "lift or parity".

### Apple TV app

- "Personalizing Incremental Video Search with Hybrid Text and ID Embeddings" (Apple, July 2026): https://machinelearning.apple.com/research/personalizing-incremental-video-search
  - Targets "incremental" search: ranking after every keystroke, often with 1-3 characters.
  - Adds the user's recent watch history to a ranker. Offline NDCG@10 (a measure of how high the right results sit in the top 10) +2.99%, MRR (average of 1 / rank of the clicked item) +3.30%.
  - **Gain on 1-3 character queries +8.63% vs +1.46% on longer queries.**
  - Online 3-week test: +1.14% tap-through, +1.23% conversion, clicked item's rank position improved 2.91%.
- Before typing: Apple's user guide says you can "Browse items that appear in trending categories" (https://support.apple.com/en-euro/guide/tv/atvb9d64017d/17.0/tvos). On iPhone, tapping the field shows previous searches (per Apple's iPhone guide, from a search excerpt; I could not open the page text).

### Disney+

- No engineering write-up of search ranking found. Disney's 6 Aug 2026 announcement describes a small beta of AI search where viewers describe what they want by text or voice, or pick suggested prompts: https://thewaltdisneycompany.com/news/ai-powered-search-espn-disney-plus/ . No ranking signals or results given.

### Spotify

- Artist help page lists three ranking factors: "Personal listening history", "Current popularity", "All-time popularity". https://support.spotify.com/artists/article/spotify-search-ranking
- "Search Mindsets" (WWW 2019): https://pchandar.github.io/files/papers/Li2019.pdf
  - Spotify search updates "with each keystroke" and shows "a single top result displayed prominently at the top", then results grouped by type.
  - **65% of searches were "focused"** (looking for one thing).
  - Focused searchers typed more characters, spent longer, and clicked **lower-ranked** results: the item they wanted was not on top.
  - Measured per session: time to first click, rank of first and last click, characters typed and deleted.
- "Neural Instant Search for Music and Podcast" (KDD 2021, https://dblp.org/rec/conf/kdd/HashemiPTCLC21): adds character-level embeddings so the model can match a typed prefix to an item. Reports it beats strong baselines; I did not read the full paper.

### Letterboxd

- API search has `searchMethod`: `FullText` (default, all fields) or `Autocomplete` ("only searches primary fields"), up to 100 per page. Source: the third-party Rust client mirroring the API, https://docs.rs/letterboxd/latest/letterboxd/struct.SearchRequest.html (the official docs at api-docs.letterboxd.com refused my requests). Ranking not documented.

### Trakt

- API docs: https://trakt.docs.apiary.io/#reference/search/text-query
  - "Results are ordered by the most relevant score"; each result carries `score`.
  - Default fields for movies and shows: `title`, `original_title`, `translations`, `aliases`. Optional: `tagline`, `overview`, `people`.
  - Reserved characters `+ - && || ! ( ) { } [ ] ^ " ~ * ? : /` must be escaped. Inferred: that list is Lucene query syntax, so Trakt runs on Lucene or Elasticsearch.

### JustWatch

- No public write-up. StackShare lists Elasticsearch in their stack.
- Observed (their public GraphQL API, query `popularTitles` with a `searchQuery` filter): `dun` returns Dune 2021, Dune: Part Two, Dune: Part Three, Dunkirk, Dune: Prophecy, Dune 1984 (prefix + popularity). `brekaing` returns nothing: no typo tolerance on this path. Inferred from the query name: results are ordered by popularity.

### IMDb

- Observed: `https://v3.sg.media-imdb.com/suggestion/x/<query>.json` (undocumented). Each result has `rank` (inferred: IMDb's popularity rank, lower = more popular).
  - `dun`: Dune: Part Three (rank 75), Dune 2021 (97), Dune: Part Two (143), Dune: Prophecy (655), Dune 1984 (961), then Dunkirk (775).
  - `brekaing`: Breaking Bad first. Typo tolerant.
  - Inferred: text match tier first, popularity inside the tier (Dunkirk, more popular than Dune 1984, still sits below every "Dune" title).

---

## 6. Command palettes and instant search

- **Linear** (https://linear.app/docs/search): `/` opens search. Before typing it shows "recent searches as well as a list of recent issues". Results order puts unstarted and in-progress issues first, then backlog, completed, cancelled, archived; typing `@` creates filters (team, user, status).
- **Raycast** (https://manual.raycast.com/search-bar): rank order is exact alias match, alias prefix, title fuzzy score, subtitle and keyword matches, then frecency (a blend of how often and how recently you picked it **for that query**). Favourites sit in their own section on top. Before typing: favourites, recent files, today's calendar events. "Reset Ranking" clears learned order for one command.
- **Superhuman** (https://blog.superhuman.com/how-to-build-a-remarkable-command-palette/): "You need fuzzy string matching" so "opn" finds "Open"; add synonyms; use the same score to filter and sort; a default score decides what shows before typing; show the keyboard shortcut so users learn it.
- **Algolia** ranking order (https://www.algolia.com/doc/guides/managing-results/relevance-overview/in-depth/ranking-criteria/): typo count, geo, words, filters, proximity, attribute, exact, then custom (e.g. popularity) only to break ties. Prefix-only matches lose to exact word matches.
- **Algolia recent searches** (https://www.algolia.com/doc/ui-libraries/autocomplete/api-reference/autocomplete-plugin-recent-searches/createLocalStorageRecentSearchesPlugin): stored in local storage; combine with Query Suggestions "to populate the empty screen with recent and popular queries"; suggestions already shown as recent are removed; one shared limit for both.
- **Baymard** (https://baymard.com/blog/autocomplete-design, Aug 2022): at most about 10 suggestions on desktop, 4-8 on mobile; arrow keys move through suggestions and Enter submits the focused one; highlight the active row; no scrollbars; style "scope" suggestions (e.g. "in Movies") differently. Only 19% of tested sites got all details right.

---

## 7. Cross-competitor table

Legend: Y = yes, N = no, P = partly, ? = not documented. Sources as in the sections above.

| Product | Prefix | Typo tolerance | Alternate / original titles | Popularity | Personal history | Owned / available boost | Before typing | Library + catalogue mixing | Debounce |
|---|---|---|---|---|---|---|---|---|---|
| Plex client + server | Y | Y (server spell check) | ? (server) | ? (server) | N in client | **Y**: owned copy listed first, scores summed | 5 recent searches | **One ranked list**, duplicates merged, row labelled by source | 500 ms |
| Plex Discover API | Y (observed) | Y (observed) | P (observed) | Y (observed) | ? | n/a | n/a | n/a | n/a |
| Jellyfin v12 | Y (tiers) | N (plugin adds) | Y (original title, sort name) | N | N | n/a (library only) | 20 favourites/random | Library only, fixed type sections | 500 ms |
| Jellyfin 10.9 | Y | N | Y | N | N | n/a | ? | Library only | ? |
| Seerr | via TMDB | via TMDB | via TMDB | via TMDB | N | **N** (badge only) | none | Catalogue only, badge marks owned | 300 ms |
| Stremio | Y (prefix boost) | Y (1 edit) | N | **Y** (×e max) + rating | N | N | search history | Local suggestions, add-on rows | ? |
| Kodi | contains only | N | Y (original title) | N | N | n/a | ? | Library only | ? |
| Netflix | Y | P (hard on short queries) | Y (many languages) | Y | **Y** | catalogue only; 13% out-of-catalogue searches get related titles | personalised titles | n/a | per keystroke |
| Apple TV | Y | ? | ? | ? | **Y** (watch history; +8.63% on 1-3 chars) | ? | trending categories; recent searches on iPhone | ? | per keystroke |
| Spotify | Y | ? | ? | **Y** (current + all-time) | **Y** | n/a | ? | one top result, then type groups | per keystroke |
| Trakt API | ? | ? (Lucene) | Y (aliases, translations) | ? | N | N | n/a | n/a | n/a |
| TMDB | ? | ? | ? | **Y** ("boost search results") | N | N | n/a | n/a | n/a |
| JustWatch | Y (observed) | N (observed) | ? | Y (inferred) | ? | ? | ? | ? | ? |
| IMDb suggest | Y (observed) | Y (observed) | ? | Y (observed `rank`) | N | n/a | ? | n/a | ? |
| Linear | ? | P ("similar terms") | n/a | n/a | recent | status order | recent searches + recent issues | n/a | ? |
| Raycast | Y | Y (fuzzy) | aliases | n/a | **Y** (per-query frecency) | favourites on top | favourites, recent files | n/a | ? |

---

## 8. Ten takeaways for our app

1. **Search the owned library on every keystroke, locally, before any remote call.** Today an owned title waits for Sonarr/Radarr's remote lookup. Stremio indexes 20,000 titles on the device in milliseconds; a Sonarr plus Radarr library is smaller (inferred), so hold it in memory on the client or server and answer from the first character. Plex does the same by skipping cloud sources for one-character queries.
2. **Score text match in fixed tiers, then break ties.** Copy Jellyfin's tiers: exact title, title starts with query, a word starts with query, contains. Normalise first the way Plex does (`&` to "and", hyphens to spaces, strip punctuation and accents, lowercase). Match original and alternate titles too (Jellyfin uses original title and transliterated sort name; Trakt searches aliases and translations). Check whether our Sonarr/Radarr data already carries alternate titles before adding a source.
3. **Allow one typo, only once the query is long enough.** Stremio allows 1 edit; Plex Discover and IMDb fix "brekaing"; JustWatch and stock Jellyfin do not. Netflix notes that on 3-character queries a typo and an unfinished word look the same, so keep prefix matching first and use edit distance as a lower tier (inferred threshold: 4+ characters).
4. **Use popularity only inside a text tier.** IMDb keeps every "Dune" above the more popular "Dunkirk"; Algolia applies custom ranking only to break ties; Stremio multiplies by at most about 2.7×. We already have TMDB popularity and MDBList ratings to feed this.
5. **Give owned titles a boost and collapse duplicates.** Plex adds the library score to the online score and opens the library copy. We should merge a library hit and a lookup hit for the same TMDB/TVDB id into one row (an id match is safer than Plex's title-plus-year match) and rank it above a catalogue-only result with the same text score.
6. **Show one ranked list with a per-row source label, and make Enter open the top row.** Plex labels each row with its source; Jellyfin's fixed sections push a perfect show match below every movie. Plex defaults Enter to "see all results", which adds a step; Baymard and Raycast send Enter to the highlighted result. Cap the dropdown near 10 rows (Baymard, Plex).
7. **Fill the empty state.** Plex: 5 recent searches. Linear: recent searches plus recent items. Raycast: favourites. Netflix and Apple: personalised or trending titles. For us: recent searches, recently opened titles, and items currently downloading (inferred: the titles a user of this app most often returns to).
8. **Learn from picks.** Raycast ranks by how often and how recently the user picked an item for that query; Spotify uses "whether user has searched this item before"; Apple measured the largest gain (+8.63%) on 1-3 character queries. Store query-prefix-to-chosen-title pairs locally and boost those titles next time.
9. **Show local results at once; debounce only the remote lookup, and do not reshuffle.** Plex and Jellyfin wait 500 ms, Seerr 300 ms. Keep the remote lookup debounced (~250-300 ms) and cancel stale requests, but render local results with no delay. Plex shows results once half the sources answer; when remote results arrive, add them below the local block rather than moving the highlighted row (inferred: moving rows under the cursor causes wrong clicks).
10. **Measure what the metric needs, and never dead-end.** Log first-keystroke time, characters typed, rank of the clicked row, and time to click (the same measures Spotify's study used). Netflix found 13% of searches were for titles it did not have; for us a title that is in neither library nor lookup should still offer the closest catalogue match to add. Typed shortcuts like Seerr's `tmdb:`, `imdb:`, `tvdb:`, `year:` cost little and give power users a direct path.
