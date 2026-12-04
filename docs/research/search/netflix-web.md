# How Netflix's web app searches

Research date: 4 Dec 2026. Two sources:
- **Live capture** in the owner's own Chrome, signed in, with a small recorder in the page that logged keystrokes and server requests with timestamps.
- **Static reading** of the app's code, downloaded from Netflix's asset server (`assets.nflxext.com`) to `/Volumes/Space/search-re/netflix/bundles/`. The main file, `akiraClient.38437cf7194541fdf3bf.js`, is 18.5 MB. A subagent pretty-printed it, cut out the 19 search modules, ran the reverse-engineering tool over them (the whole file exhausted its memory), and decoded the search query text. Working files are in `/Volumes/Space/search-re/netflix/work/`.

Ranking runs on Netflix's servers; this covers what the app decides, sends and logs. Labels: **observed** (seen live or read in the code), **inferred**.

Spot-checked by the main session in the code: the `enablePreSearch` flag (default off) choosing between the two search pages, the 250 ms default, `maxTotalSections:24`, `maxTotalEntities:300`, `abortPreviousId`, `search-sessionid-expires`, `desiredValue` logging and `suggestionTitlesResults`.

## What was seen live

- **Observed:** every search is a `POST /graphql` with `operationName: "SearchPageQueryResults"` and the full text so far.
- **Typing slowly** ("s", "e", "v", 3 s apart): each key sent a request 37 to 138 ms later.
- **Typing fast** ("brea", keys about 25 ms apart): four requests for "b", "br", "bre", "brea". Only "brea" got a reply, about 600 ms later (104 KB).
- **"sev":** a row of suggested searches (Seven, Severance, Seven Deadly Sins, Seven Pounds…) above a grid starting with the Seven Deadly Sins titles. Severance was a suggestion, not in the grid's first row.
- **"brea":** suggestions (Breakthrough, Breaking Bad Collection, Breakfast at Tiffany's, Breaking Dawn…), then a "Movies & TV" grid of up to 300: The Breakfast Club, Breaking Bad, the Twilight Breaking Dawn films…
- **"brekaing bad" (misspelled):** no suggestions; Breaking Bad first, then related and popular shows (Better Call Saul, YOU, Vikings, Stranger Things, El Camino…).
- **Before typing:** opening the search box showed nothing new.

## From keystroke to request (code)

- **Two search pages ship.** A test flag, `enablePreSearch` (default off), picks between a search box in the header with no page before typing, and a full search page with a page shown before typing. This account got the header box.
- **Header box:** a 250 ms wait that sends the first change at once. Each sent change rewrites the URL's `?q=`, and the URL change resets the wait, so in practice every keystroke goes out immediately (inferred from the code; matches the live capture).
- **Full search page:** a normal 250 ms wait after typing stops; Enter sends at once.
- **No minimum length.** Leading spaces trimmed, at most 80 characters, an empty box returns to the previous page.
- **Cancelling:** the app keeps one cancel handle per request kind and cancels the previous search (and any before-typing request) before sending the next. Cancelled requests show no error.
- **Caching:** the last 10 searches of the current search visit are kept, so backspacing to an earlier text shows its results at once. A reply is shown only if its text and visit id match the current ones.
- **URL:** `?q=` holds the text; the first change adds a history entry so Back returns to where you were, later changes replace it.

## The request and the reply (code)

- The app tells the server what it can draw: at most 24 sections; a grid of up to 300 titles, 48 per page; rows of 18 cards (150 at most); a suggestion list of up to 100 items, which can be phrases, films, shows, episodes, characters, genres, people or collections.
- **Section kinds:** suggestions (`PinotListSection`), a grid (`PinotGallerySection`), rows (`PinotCarouselSection`), and empty-state versions of each.
- **No score, rank or reason field** in the reply. Per page there is a `requestId`; per section a `trackId` and `sectionLoggingId`; per card a `contextualMetadataToken`.
- **Clicking a suggestion keeps the typed text** and adds `suggestionId` to the URL. A different query runs with that suggestion's id plus the typed text, and the suggestions stay on screen, so it narrows the search like a filter. Clicking the selected suggestion again removes it.
- A test-controlled list (`searchResultsFilterIds`) can hide specific titles in the app.
- Empty results show a "no results" message with suggestions; there is no special "not on Netflix" display. The related titles for a misspelling arrive as ordinary grid cards from the server.

## Before typing (code)

- On the default header box: nothing. An empty search page sends you back to browsing.
- On the full search page (test flag): one request per visit for a page of suggestions, rows (including Top 10 and Continue Watching) or a grid, never cached. It carries the search visit id, which fits Netflix's 2022 paper on recommendations shaped by the current visit (inferred).
- **No recent searches** anywhere in the code.

## What the app reports back to Netflix (code)

- **Every sent change** is logged as a `ChangeValueCommand` with the text (`desiredValue`), inside a "Search" session that ends when results arrive or is cancelled when the text changes. So Netflix can rebuild every shorter version typed before a click, which is what the prefix-credit patent needs (inferred; the crediting runs on the server).
- **A search visit id** (random, in the browser's session storage, with an expiry the server sets) goes with every search.
- **Each suggestion shown** and **each card** carries row, rank, requestId, trackId and section id; plays from search are tagged `titlesResults` or `suggestionTitlesResults`.
- **Time to render:** a timer starts when the text changes and stops when the result images have drawn.
- **Request timing** for every query, with a trace id.

## Test flags touching search (code, default values)

`enablePreSearch` false · `enableSearchContentBar` true (suggestions as a filter bar) · `enableSearchDestinationCard` false (collection cards) · `enableSearchEDD` false (live card updates) · `searchResultsFilterIds` empty · `searchPlaceholderVariant` "control" · games and live-channel flags. Which test ids map to which flags is decided on the server.

## Worth copying

1. Search on every keystroke and cancel the request still in flight. Our local search takes about 1 ms, so it needs no wait; if a remote lookup needs one, use 250 ms after typing stops, with Enter sending at once.
2. Keep the text in the URL; add one history entry on the first change, then replace it.
3. Keep the last 10 results of a search visit for instant backspacing, and only show a reply whose text matches the box.
4. Return typed sections: suggestions (people, collections, genres) plus one list with "in library" first and "not in library, add" after. Never related-title stand-ins (decided 4 Dec 2026).
5. Make suggestions narrow the search instead of replacing the typed text.
6. Log a search visit id, each sent text, and the click with its position. This is exactly what the "past picks for these letters" boost and the time-to-click goal need.
7. No minimum length, 80-character cap, trim leading spaces only.

## Unknowns

- Server ranking, and what decides suggestions versus grid.
- Which test ids map to which flags, and whether this account has the full search page.
- The wait-reset behaviour is read from code, not run.
- Whether standard grid cards log "shown" events the same way as collection cards.
