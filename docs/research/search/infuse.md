# How Infuse 8.5.11 (Mac) searches the library

Research date: 4 Dec 2026. Static analysis of the Mac App Store build (`com.firecore.infuse`), arm64 slice of `Contents/MacOS/Infuse`. Infuse was never launched. Working files (strings, disassembly, Ghidra project and pseudocode, helper scripts) are on the Space drive in `/Volumes/Space/search-re/infuse/work/`.

- **Observed**: read from the binary (strings, Objective-C class data, disassembly, Ghidra pseudocode of chosen functions).
- **Inferred**: drawn from observed facts, not read directly.

Spot-checked by the main session: the movie search condition string and the "Please enter at least two characters for server-side search." message.

## 1. Where search runs

- **Observed:** on the device, in Infuse's own SQLite database, through its own wrapper ("PLDB"). No Core Data model, no full-text index (no `fts`, `MATCH` or `CREATE VIRTUAL TABLE` strings), no TMDB call.
- **Observed:** entry point `SearchOperation.main()` (Swift). In order:
  1. **Minimum length 1 character** for the local library. If the search scope is a Plex server (protocol 18) or an Emby-family server (21/22), the minimum is 2.
  2. **Chinese variants** (below).
  3. If the scope is a media server, Infuse asks that server (Plex `/hubs/search`) and stops.
  4. Otherwise it queries the local database **five times, once per type**: Other, Series, Movie, Episode, Collection, checking between types whether a newer keystroke cancelled it.
  5. **People** come only from connected Plex or Emby servers, although a local people table exists.
  6. With the "group versions" setting on, several files of one film merge into one result.

## 2. Matching

- **Observed:** a custom SQLite function, `FCNCCONTAINS`, returns whether the field contains the typed text anywhere, ignoring case and accents (`rangeOfString:options:0x81`).
- No word-start rule, no typo tolerance, no score.
- **Fields searched:**

| Type | Fields |
|---|---|
| Movies | file-name label, title, sort title |
| Other (files with no match) | the same three |
| TV shows | series title from the file, series name, sort title |
| Episodes | episode title, sort title |
| Collections | collection name (custom, TMDB, Plex and Emby collections) |

- Matching the file-name label makes files that never matched metadata findable.
- **Not searched (observed by absence):** original or alternate titles, genres, cast, overview.
- **Observed: Chinese.** If the text contains any Chinese character, it is expanded into up to four variants with OpenCC (simplified and traditional, Taiwan and Hong Kong forms). Each is searched and results are merged by item id. Pinyin (Chinese typed in Latin letters) is not supported (inferred).
- The typed text is pasted into the SQL as text, not passed as a parameter.

## 3. Ordering

- **Observed: no ranking.** Each type keeps the user's library sort: title without a leading "the ", date added, or release date. The sort ignores case, accents and character width, and compares numbers by value ("Part 2" before "Part 10").
- No popularity, recently watched, favourites or unwatched-first factor anywhere in search.
- **At most 100 results per type** (per Chinese variant).
- **Fixed section order:** Movies, Collections, TV Shows, Episodes, Other, Cast and Crew. Empty sections are left out.
- Consequence (inferred): "it" lists every title containing "it", alphabetically, so "Little Women" can sit above "It".

## 4. Interface

- **Wait after typing: none on Mac, 0.3 s on iPhone and iPad**, through Infuse's own timer. Each keystroke cancels the running search.
- **Before typing (iPhone/iPad layout):** a list of library shortcuts (Playlists, All Movies, All TV Shows, Recently Added, Unwatched, Collections, By Genre, By Rating, By Date, On Deck and others). They open that category; they don't filter the search.
- **No recent searches and no suggestions** (searched for every likely name; the only hits re-run the current search when the library changes).
- A scope label ("Searching: …") lets the user search the local library or one Plex or Emby server.
- A passcode setting can turn search off.

## 5. Worth copying

- Search owned titles from the first character, with no wait; cancel the previous search on every keystroke.
- Match the file name as well as the title.
- Merge several versions of one film into one result.
- Search every simplified/traditional variant of Chinese text.

Gaps to beat: no ranking at all (matches inside words rank the same as title starts), only English "the" handled, no alternate titles, no typo tolerance, no recent searches.

## Unknowns

- The exact Emby/Jellyfin search request, and the limit sent to Plex.
- Whether protocol 21 is Emby and 22 Jellyfin.
- Which result layout (list or grouped grid) the Mac build uses, and what the Mac shows before typing.
- The exact extra conditions for movies and shows (probably hide disabled and unmatched items).
