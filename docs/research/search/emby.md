# How Emby Server 4.10.2.0 searches and ranks

Research date: 4 Dec 2026. Static analysis only; the Emby server was never started. Target: the official netcore build (`embyserver-netcore_4.10.2.0.zip`, from github.com/MediaBrowser/Emby.Releases), unpacked on the Space drive at `/Volumes/Space/search-re/emby/extracted/system`. Working files (tool output, bytecode dumps, helper scripts) are in `/Volumes/Space/search-re/emby/`.

Each claim is tagged:
- **Observed**: read directly from the shipped files.
- **Inferred**: drawn from observed code plus SQLite's documented full-text search behaviour. Not seen running.

Spot-checked by the main session: the full-text table definition, the `DateLastSearchedInt` index, the 700 ms wait in `searchfields.js`, the "two characters required" message and the recently-searched request in `search.js`.

## How the evidence was produced

1. The reverse-engineering tool (`npx -y rea-agents@6.7.0 inspect-managed-members`) dumped every method, call, field access and string of four assemblies into `/Volumes/Space/search-re/emby/rea/`: Emby.Server.Implementations.dll, Emby.Api.dll, Emby.Sqlite.dll, MediaBrowser.Controller.dll.
2. No .NET decompiler is installed, and the tool's instruction list leaves out instructions without operands. So the subagent wrote a small decoder (`/Volumes/Space/search-re/emby/tools/il.py`) that reads each method's .NET bytecode at the offsets the tool reports. Dumps of every method quoted here are in `/Volumes/Space/search-re/emby/il/`. The C# shapes below are readings of that bytecode.
3. Web client files in `dashboard-ui/search/` were read as plain text.

## 1. Server search path

### Endpoints
- **Observed:** `/Search/Hints` is dead in 4.10. `Emby.Api.Obsolete.SearchService::Get` returns `Array.Empty`.
- **Observed:** all search goes through the ordinary item query, `/Items?SearchTerm=`, in `Emby.Server.Implementations.Data.SqliteItemRepository`. There is no separate search engine class. The web client also calls `/ItemTypes` with the same query to learn which item types have hits.
- **Observed:** three search-history endpoints: `/Users/{UserId}/SearchedItems/`, `/Users/{Id}/RecentlySearched`, `/Users/{Id}/RecentlySearched/Delete`.

### The index: SQLite FTS5 (full-text search)
- **Observed**, `SqliteItemRepository::Initialize`:
  `CREATE VIRTUAL TABLE IF NOT EXISTS fts_search9 USING FTS5 (Name, OriginalTitle, SeriesName, Album, tokenize="unicode61 remove_diacritics 2", prefix='1 2 3 4')`
- **Observed:** older tables `fts_search` to `fts_search8` and FTS3/FTS4 triggers are dropped, so Emby moved from FTS3 to FTS4 to FTS5 over time. The table is now kept up to date from C# on every item insert, update and delete.
- **Observed: four columns only.** Name, OriginalTitle, SeriesName (episodes and seasons), Album. Not indexed: sort name, overview, people, genres, studios, tags, provider ids, file path.

### Clean-up of text (index and query)
- **Observed:** apostrophes removed ("Grey's" becomes "Greys"), double quotes escaped.
- **Observed:** dotted acronyms collapse ("S.H.I.E.L.D." becomes "SHIELD"; "Mr.Robot" becomes "Mr Robot"). The one-time bulk fill instead deletes dots ("MrRobot"), so the two paths disagree until an item is saved again.
- **Inferred** from SQLite's docs: the `remove_diacritics 2` tokenizer folds accents and case ("pokemon" finds "Pokémon").
- **Observed by absence:** no transliteration, no synonyms, no typo tolerance.

### Turning typed text into a full-text query
`SqliteItemRepository::CreateSearchTerm`, observed:
- The text is split into words (or quoted phrases). Each word is wrapped in quotes. Only the **last** word gets a `*`, which makes it a prefix match. `star wa` becomes `"star" "wa"*`.
- **Inferred** from SQLite's docs: every word must match (implicit AND); earlier words must be whole words, so `sta wa` does not find Star Wars; matches start at word starts only, so `wars` does not find "Starwars". A word can match in any of the four columns.
- **Observed:** the `MatchAnyWord` option never produces an OR query; it only keeps stop words.
- **Observed stop words:** a word is dropped if it is one ASCII letter or digit, or one of 63 short words in several languages: `an the ye la le les un une de dei den det ei ein eit en et ett el els una das dem den der des die ein eine einem einen einer eines as os um uma yr het az egy al unei unui een eene gl gli il lo una uno la las los for of or it on in how pour`. If every word is dropped (a search for just "the"), all words are kept. So "lord of the rings" searches `"lord" "rings"*`.

### Searches that are refused or trimmed
All observed in `QueryItemsInTransaction` and helpers:
- **A single ASCII letter or digit returns nothing.** A single non-ASCII letter (one CJK character) is allowed.
- **No total count for searches under 4 characters.**
- **Types left out while searching:** Folder, Channel, Season, CollectionFolder, UserView, LiveTVSeries.
- **People appear only in searches**, and (inferred) only people credited on something the user can see.
- **Live TV programs that have ended are hidden.**
- **Libraries can opt out** with the `ExcludeFromSearch` library option.
- **Movies are not folded into box sets** while searching.

### The SQL
**Observed:** `… from MediaItems join fts_search9 on MediaItems.Id = fts_search9.RowId and fts_search9 match @SearchTerm … where <access and type filters> ORDER BY <list> LIMIT <n>`. The server logs both forms at Info level: `Original search term: {0}. Bound search term: {1}`.

### Ranking
Observed in `GetOrderBy`:
1. **The caller's sort order is thrown away** whenever a search term is set.
2. **Only for searches under 4 characters:** genres, people, studios, tags, folders, channels and live TV programs are pushed below real titles (movies, series, episodes, songs, albums, artists, books). Then people go last.
3. **Then `Rank` ascending.** **Inferred** from SQLite's docs and the absence of any rank setting: this is FTS5's default bm25 score with equal weight on all four columns (a standard text-relevance score: rarer words and shorter rows score higher). A movie whose original title equals its name contains the word twice and is short, so the series "Friends" should rank above its episodes.
4. **Then programme start date**, for live TV.
5. **No further tie-break.** Equal scores come back in whatever order SQLite produces.

**Observed:** no popularity, play count, last played, favourite, rating or date added in search ranking, although user data is joined in the same query.

### "Recently searched": items the user opened from search
All observed:
- Opening any result from search posts its id to `/Users/{UserId}/SearchedItems`. The server stores one timestamp per user per item (`UserDatas.DateLastSearchedInt`, with its own index).
- It records which items were opened, never the typed text.
- Before typing, the newest 20 are shown. A Clear button wipes them (`Update UserDatas set DateLastSearchedInt=null where UserId=?`).
- New in 4.10; Jellyfin has nothing like it.

## 2. Web client (`dashboard-ui/search/`)

All observed:
- **Waits 700 ms** after the last keystroke. Voice input searches at once.
- **Cancels the previous request** on each new search.
- Box: at most 60 characters. Shows "two characters required" when a 1-character search returns nothing.
- **Before typing:** the "Recently searched" list (newest 20 opened items, with Clear). On older servers: 20 favourites or random items, as in Jellyfin.
- **Results:** a "Top results" row of 16 mixed items in server rank order, then one row per item type that had hits (from `/ItemTypes`), 16 items each. Unlike Jellyfin, types with no hits get no row.
- **TV layouts:** on-screen letter picker, keys typed anywhere go into the box, voice input. No arrow-key or Enter handling found in the search files; focus is left to the app's general focus manager.

## 3. Worth copying

1. FTS5 with prefix indexes for 1 to 4 characters. Matching only at word starts keeps 2-character searches tight: "ma" finds The Matrix and Mad Max, not Batman.
2. Last word as a prefix, earlier words whole, all required.
3. A coarse "what kind of thing is this" sort before text relevance, only while the search is under 4 characters. The closest existing pattern to putting owned titles first after 1 to 3 characters.
4. No total count on short searches.
5. Recently searched built from what was opened, one timestamp per item, with a Clear button. Private (no typed text kept) and fills the empty state with the user's own titles.
6. Drop leading articles and short words, falling back to the full text if nothing is left.
7. One clean-up function for both the index and the query (Emby's two paths disagree on dots).
8. Abort the previous request on each keystroke.

Don't copy: refusing 1-character searches, the 700 ms wait, the missing tie-break, and ranking that ignores popularity, plays and favourites.

## 4. Emby compared with Jellyfin

| | Emby 4.10.2 | Jellyfin 10.9 | Jellyfin 12.x |
|---|---|---|---|
| Matching | SQLite FTS5, last word a prefix | `LIKE` on name, original title, tags, genres, people | `LIKE` contains on name, original title, sort name |
| Match inside a word | No | Yes | Yes |
| Stop words | 63-word list | No | No |
| Score | bm25; non-titles pushed down under 4 characters; people last | Summed points | Fixed tiers 100 / 80 / 75 / 50 |
| Tie-break | None | Sort name | Item id |
| 1 character | Empty (ASCII) | Starts-with only | Not stated |
| Popularity, plays, favourites | No | No | No |
| Before typing | Items opened from search, newest 20 | Favourites then random | Same as 10.9 |
| Wait after typing | 700 ms | 500 ms | 500 ms |
| Result layout | Top results + a row per matching type | Fixed type sections | Fixed type sections |

## 5. Unknowns

- Order of the per-type rows (depends on a grouping path not traced to the end).
- Exact bm25 behaviour and real scores: inferred, never observed with a live database.
- Native Emby apps (Android, iOS, TV, Emby Theater) were not examined.
- Plugins could change search; only the core assemblies were read.
- The rule for which people appear was seen only in part.
