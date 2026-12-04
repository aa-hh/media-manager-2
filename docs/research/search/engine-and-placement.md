# Where search runs, and with what

Research date: 4 Dec 2026. Repo checked at `fa3a2e8`. Builds on [matching-and-ranking.md](matching-and-ranking.md) and does not repeat its engine comparison or its 10,000-row FTS5 numbers.

Note from the main session: the network numbers here were measured from a Mac whose traffic goes through a VPN (182 ms per round trip). The owner's browser logs about 25 to 45 ms per round trip from home without it ([infra-measurements.md](infra-measurements.md)). Read every "182 ms" below with that in mind.

## Recommendation

- **Rank on the server only, in one TypeScript implementation.** Every app shows the same order because only the server puts titles in order. This is option A plus option C below.
- **Use FTS5 in `node:sqlite`.** Node 22.16 has it, trigram tokenizer included. At library size (5,000 titles) score every match with no candidate cap: one-letter searches take 5 ms at the median, measured.
- **First two letters cost no network trip (option C).** The server works out the top 10 for every 1- and 2-character prefix. Each app downloads that table and fetches it again when the server's event stream says it changed. Measured: 0.3 s to build at 5,000 titles, 14 KB gzipped with the fields a row needs.
- **From the third letter, one request per keystroke** over the HTTP/2 connection already open, cancelling the one in flight as `Search.tsx` already does. Each answer also carries the top 10 for every possible next character: 1 to 4 ms of server time and 0.2 KB gzipped at the median, measured. When the next key comes later than one network trip, it shows with no wait.
- **No WebSocket, no compression for search answers, no index on the TV.** Reasons below.
- **If a local catalogue of 50,000+ titles is added,** store its name rows in order of their fixed boosts (popularity, trending), cap candidates at 500, and run the typo fallback in that same order. That keeps every search under 10 ms at the median at 200,000 titles, at the cost shown under "What the cap costs".

## How it was measured

- Apple M1, 16 GB, macOS. Node v26.10.0 (SQLite 3.54.0); spot check on Node v22.23.2 (SQLite 3.51.3). Node 22.16 facts come from Node's source at the `v22.16.0` tag.
- Title sets were generated: 5,000, 50,000 and 200,000 titles, each including 186 real titles (Breaking Bad, Severance, Amélie, Rocky II…) plus generated ones with original titles, 0 to 3 alternate titles, votes, owned, last played, past picks and trending flags. About 5.3 to 5.6 names per title after variants. The generator draws from about 300 words, so fewer 2-letter prefixes occur than in a real catalogue.
- Scoring: the formula in matching-and-ranking.md, written once and used for every engine. If the all-words prefix search finds fewer than 10 titles, an any-word prefix search and a trigram search are added.
- Timing: one warm-up run, then 5 runs per query; p50 and p95 over 100 runs per category. Times include the JavaScript scoring.
- Accuracy of a cap: the capped top 10 compared with the uncapped top 10 for the same 20 queries.
- Packages installed into a scratch folder only: `minisearch` 7.2.0, `flexsearch` 0.8.212, `@orama/orama` 3.1.18, `quickjs-emscripten` 0.32.0.

## 1. FTS5 in node:sqlite

### Does Node 22.16 have it?

Yes, from Node's source at the `v22.16.0` tag: `deps/sqlite/sqlite3.h` has SQLite 3.49.1; `deps/sqlite/sqlite.gyp` defines `SQLITE_ENABLE_FTS3`, `SQLITE_ENABLE_FTS5` and `SQLITE_ENABLE_MATH_FUNCTIONS`. The trigram tokenizer arrived in SQLite 3.34.0. `database.function()` arrived in v22.13.0. Measured on Node v22.23.2: FTS5 listed in `pragma_compile_options`, and a trigram table creates without error. The live server runs Node 24.22.3 with SQLite 3.53.4, where FTS5 and trigram also work ([infra-measurements.md](infra-measurements.md)).

### Schema used

- `search_names(rowid, title_id, weight, text)`: one row per name variant, text already cleaned in JavaScript.
- Word table: `fts5(text, content='search_names', content_rowid='rowid', tokenize='unicode61 remove_diacritics 2', prefix='1 2 3 4', detail='none')`.
- Trigram table: `fts5(text, content='search_names', content_rowid='rowid', tokenize='trigram', detail='none')`.
- `detail='none'` makes the index smaller and rules out phrase queries and column filters, which this design doesn't use.
- No `remove_diacritics` on the trigram table, because the text is cleaned first; with it set, trigram tables also lose indexed LIKE and GLOB (FTS5 docs).

### Build time and size (measured)

| Titles | Name rows | Write name rows | Build word index | Build trigram index | File on disk | Name rows + titles | Word index | Trigram index |
|---|---|---|---|---|---|---|---|---|
| 5,000 | 26,410 | 59 ms | 18 ms | 21 ms | 2.5 MB | 1.3 MB | 0.56 MB | 0.62 MB |
| 50,000 | 277,736 | 873 ms | 197 ms | 249 ms | 26.4 MB | 14.4 MB | 5.5 MB | 6.2 MB |
| 200,000 | 1,117,455 | 4,255 ms | 1,031 ms | 1,235 ms | 107 MB | 59.2 MB | 22.0 MB | 25.0 MB |

### Query time, p50 / p95 in ms, including scoring (measured)

"No cap" scores every match. "Cap 500" takes the first 500 matches, with rows stored in order of their fixed boosts.

| Query | 5k no cap | 5k cap 500 | 50k no cap | 50k cap 500 | 200k no cap | 200k cap 500 |
|---|---|---|---|---|---|---|
| 1 letter | 5.1 / 13.6 | 1.1 / 1.3 | 60 / 161 | 1.8 / 3.0 | 347 / 1,136 | 1.1 / 1.6 |
| 2 letters | 1.4 / 12.4 | 1.1 / 1.3 | 18 / 141 | 1.5 / 2.7 | 70 / 621 | 1.3 / 1.7 |
| 3 letters | 0.3 / 12.6 | 0.3 / 1.5 | 2.7 / 144 | 1.4 / 6.0 | 12 / 627 | 1.2 / 18 |
| 5 letters | 0.4 / 12.8 | 0.4 / 5.7 | 4.6 / 165 | 2.0 / 56 | 18 / 706 | 2.4 / 241 |
| Two words | 6.6 / 58 | 4.6 / 12 | 77 / 661 | 17 / 105 | 313 / 2,919 | 64 / 415 |
| Typos | 3.5 / 16 | 2.9 / 7.7 | 36 / 204 | 13 / 82 | 182 / 876 | 56 / 358 |

- Without a cap, scoring dominates: at 50,000, one-letter searches spend 13.6 ms in SQL and the rest scoring about 23,000 candidate rows.
- High p95 values without a cap come from garbage-collection pauses.
- Two-word and typo searches stay slow with a cap because the trigram fallback sorted by relevance reads every trigram match before sorting.

Cheaper fallbacks at 200,000 (p50 / p95 ms; first result right, then identical top 10, out of 20):

| Fallback | Two words | Typos |
|---|---|---|
| Trigram sorted by relevance, cap 500 | 62 / 428; 19/20; 10/20 | 55 / 356; 20/20; 18/20 |
| Trigram in fixed-boost order, cap 500 | 4.8 / 8.2; 20/20; 10/20 | 2.4 / 6.9; 18/20; 14/20 |
| Trigram only for words that matched nothing, by relevance | 2.7 / 7.5; 19/20; 8/20 | 45 / 431; 20/20; 17/20 |

At 50,000 the fixed-boost-order fallback took 5.2 ms for two words and 2.7 ms for typos, with 18/20 typos right first.

### What the cap costs in accuracy (measured)

Share of 20 queries with the same first result, then an identical top 10.

| Query | 5k cap 500 | 50k cap 500 | 200k cap 500 | 200k cap 200 |
|---|---|---|---|---|
| 1 letter | 90% / 60% | 100% / 70% | 100% / 70% | 100% / 65% |
| 2 letters | 95% / 90% | 95% / 60% | 95% / 35% | 90% / 35% |
| 3 letters | 100% / 95% | 100% / 75% | 100% / 70% | 95% / 70% |
| 5 letters | 100% / 100% | 95% / 65% | 90% / 65% | 80% / 60% |
| Two words | 95% / 75% | 95% / 55% | 95% / 50% | 95% / 50% |
| Typos | 100% / 100% | 100% / 95% | 100% / 90% | 100% / 85% |

- Row order decides whether a cap works. With rows in arbitrary order, a cap of 200 found the right first result for 0 of 20 one-letter searches at 50,000.
- Sorting by fixed boost in SQL (`ORDER BY prior LIMIT 500`) gives the same answers as storing rows in that order but costs far more: 8.3 ms against 0.4 ms at 50,000 for one letter.
- The cap misses because personal boosts (recently watched, past picks) and match type are not in the stored order.
- At 5,000 titles no cap is needed, so nothing is lost.

## 2. In-memory JavaScript indexes (could a client hold the index?)

Each library in its own process. Memory is heap growth after a forced garbage collection. "Load" is rebuilding the index from its saved form, which a client pays at start-up. All measured.

| Library, titles | Build | Memory | Saved size raw / gzip / brotli | Load |
|---|---|---|---|---|
| MiniSearch 5k | 46 ms | 13.7 MB | 2.8 / 0.57 / 0.32 MB | 34 ms |
| MiniSearch 50k | 569 ms | 153 MB | 31.2 / 6.0 / 2.4 MB | 359 ms |
| MiniSearch 200k | 2,659 ms | 614 MB | 129 / 24.5 / 10.3 MB | 2,893 ms |
| FlexSearch 5k | 66 ms | 7.6 MB | 2.2 / 0.46 / 0.27 MB | 9 ms |
| FlexSearch 50k | 773 ms | 31 MB | 25.0 / 5.5 / 2.3 MB | 57 ms |
| FlexSearch 200k | 2,653 ms | 106 MB | 106 / 31.3 / 10.0 MB | 250 ms |
| Orama 5k | 795 ms | 22.3 MB | 6.9 / 1.6 / 0.76 MB | 57 ms |
| Orama 50k | 10,213 ms | 237 MB | 76.5 / 16.3 / 7.1 MB | 937 ms |

Query time, p50 ms, lookup plus the same scoring, no cap:

| Library, titles | 1 letter | 3 letters | 5 letters | Two words | Typos |
|---|---|---|---|---|---|
| MiniSearch 5k | 5.6 | 0.05 | 0.26 | 3.7 | 0.05 |
| MiniSearch 50k | 75 | 0.11 | 3.3 | 34 | 0.05 |
| MiniSearch 200k | 309 | 0.13 | 6.9 | 121 | 0.06 |
| FlexSearch 5k | 4.1 | 0.22 | 0.02 | 1.9 | misses |
| FlexSearch 50k | 50 | 1.8 | 0.05 | 20 | misses |
| FlexSearch 200k | 204 | 5.5 | 0.04 | 84 | misses |
| Orama 5k | 8.6 | 11.3 | 6.6 | 9.0 | 6.6 |
| Orama 50k | 81 | 62 | 7.9 | 72 | 7.0 |

- MiniSearch and Orama put the right title first for all five typo samples; FlexSearch found nothing for `sevrance` and `spidrman` (no edit-distance matching).
- A client index of a 5,000-title library is practical (about 0.5 MB gzipped, 8 to 14 MB of memory, 10 to 35 ms to load). A 50,000+ catalogue is not, for a web page or a TV.

## 3. Android TV options for an on-device index

The app's `minSdk` is 28 and `targetSdk` 37 (`android-tv/app/build.gradle.kts`), shipping `arm64-v8a` and `armeabi-v7a`.

| Option | FTS5 + trigram? | Size cost | Source |
|---|---|---|---|
| Android's built-in SQLite | **No**: FTS3 and FTS4 only (`external/sqlite/dist/Android.bp`, `pie-release` and `main`). Version by API level: 28 → 3.22 … 37 → 3.50 | 0 | AOSP source; Android `android.database.sqlite` docs |
| Room 2.8.5 | `@Fts3`, `@Fts4` only | small | Google Maven |
| Room 3 | `androidx-main` has `@Fts5` with a trigram option, through `BundledSQLiteDriver`. First release with it not checked | as bundled driver | `room3/room3-common/.../Fts5.kt` |
| `androidx.sqlite:sqlite-bundled-android` 2.7.1 | **Yes** (`SQLITE_ENABLE_FTS5`) | AAR 2.55 MB, all ABIs | androidx build file; Google Maven |
| requery `sqlite-android` 3.49.0 | **Yes** | AAR 3.70 MB | `Android.mk`; JitPack |
| Plain Kotlin, no index | Not needed at library size: about 26,000 name rows scanned in a loop | 0 | Not measured on a TV; the same loop took 5 ms in JavaScript on the M1 |

## 4. Architecture options

### Network facts (measured from a Mac behind a VPN, 4 Dec 2026)

- Ping to the seedbox (Amsterdam): 177.7 to 181.9 ms. The first hop is a VPN at about 100 ms.
- `curl` on an open connection: 182 ms per request. A new connection: 550 ms (TCP 102 + TLS 267 + request 183).
- The seedbox's nginx speaks HTTP/2 and offers no HTTP/3.
- One top-10 answer line with the fields a row needs: 1,750 bytes raw, 409 gzip, 343 brotli.

### The four options

| Option | First 2 letters | Later letters | One ranking? | Work |
|---|---|---|---|---|
| **A. Server only, one request per keystroke** | One round trip + 1 to 5 ms search | Same | Yes | Smallest; route exists |
| **B. Library index on each client (TypeScript + Kotlin), server for remote** | 1 to 6 ms local on the M1; TV not measured | Library local, remote one round trip | **No**: two scorers must agree, and the merge runs on the client too | Two implementations of cleaning, scoring and merging, plus syncing each client's copy |
| **C. Server ranks, clients hold precomputed 1 to 2 letter answers** | No round trip: a table lookup | One round trip, or none when the next-character answers arrived first | Yes | Small: one table endpoint, one event, one client lookup |
| **D. One ranking core compiled for all clients** | Like B | Like B | Yes in principle | Largest |

**C, measured:**

| Titles | Build the 1 to 2 character table | Prefixes with results | Titles in table | Size, ids only (gzip) | Size, with row fields (gzip) |
|---|---|---|---|---|---|
| 5,000 | 0.30 s | 192 of 1,332 | 1,003 | 3.5 KB | 14.0 KB |
| 50,000 | 3.1 s | 190 | 909 | 3.8 KB | 14.0 KB |
| 200,000 | 13.1 s | 191 | 951 | 4.2 KB | 15.0 KB |

- A real catalogue fills more of the 1,332 possible prefixes; at about 75 bytes gzipped per prefix, a full table stays under about 100 KB gzipped (estimate).
- Answers for every possible next character (a–z, 0–9, space) for one typed prefix, cap 500: p50 1.0 / 3.1 / 3.9 ms server time at 5k / 50k / 200k (p95 3.9 / 7.8 / 14.5 ms); 0.2 KB gzipped at the median, 2.5 KB at most.
- These next-character answers use the plain prefix search only. When a continuation has fewer than 10 results (a likely typo), the client should ask the server.
- Personal boosts change the 1 to 2 letter answers: a play, a pick, a new download. Rebuild the table then and publish an event on `/api/events`, which the web app (`useDownloads.ts`) and the TV (`DownloadsFeed.kt`) already read. 0.3 s at library size, measured.

**D, judged:**
- TypeScript ranking in QuickJS on the TV: scoring 500 rows took 5.3 ms in QuickJS-on-WebAssembly against 0.92 ms in V8 on the M1, 5.7 times slower before a TV's slower CPU. Needs a native library and a bridge.
- `androidx.javascriptengine` 1.1.1: runs JavaScript in a separate process through WebView, behind `JavaScriptSandbox.isSupported()`; Google TV support not tested; every call asynchronous across processes.
- Kotlin Multiplatform (Cash App's Zipline runs Kotlin/JS in QuickJS on Android): one source, but adds Gradle and Kotlin to the server build.
- Rust compiled to WebAssembly plus a JNI library per ABI: a third language and toolchain.
- Feasible, but none beats C, which already gives one ranking with no second runtime.

### Transport

- **Fetch per keystroke over the open HTTP/2 connection.** On an open connection a request costs one round trip; a new one costs three. The `/api/events` stream already keeps a connection warm on web and TV.
- **Cancel the one in flight** with `AbortController` (already in `src/client/Search.tsx`). nginx passes the abort to Node (`proxy_ignore_client_abort` defaults to `off`). Not verified: whether `@hono/node-server` aborts `c.req.raw.signal` when nginx closes the upstream connection.
- **WebSocket: no.** nginx doesn't support WebSockets over HTTP/2 (RFC 8441; Trac ticket #1992 open), so it would need its own HTTP/1.1 connection and still take one round trip per message.
- **HTTP/3: not available.** The seedbox offers none, and OkHttp 5.5.1 on the TV doesn't support it.
- **Compression: skip for answers.** A 1,750-byte answer fits in TCP's first send window (about 14 KB, RFC 6928), so gzip saves no round trip. Hono's `compress()` skips bodies under 1,024 bytes by default. Do compress the 1 to 2 letter table.

### Keystroke to results (calculated from the numbers above)

| | 1st and 2nd letter | 3rd letter on |
|---|---|---|
| A | one round trip + 1 to 5 ms + drawing | same |
| C | table lookup (under 1 ms) + drawing | about 0 when the previous answer brought the next-character answers and the user paused longer than one round trip; else as A |
| B | 1 to 6 ms on the M1 for library titles; TV unknown | library local; remote one round trip, then a merge on the client |

On TV, each letter takes several D-pad presses, so pauses are far longer than one round trip and C's next-character answers nearly always arrive first. On the web, fast typing beats the round trip, and C behaves like A.

## 5. Keeping the index in sync with `titles`

How `titles` is written today (`src/server/titles.ts`): `upsertTitle` writes one row with a single `INSERT … ON CONFLICT … DO UPDATE`, skipping the write when the SHA-256 `fingerprint` of the record is unchanged; `deleteTitle` deletes the row; webhooks call `refresh` for one title; `reconcile` re-reads every title every 5 minutes but writes only changed ones.

- **Recommended:** write the name rows in JavaScript inside `upsertTitle` and `deleteTitle`, in the same transaction as the `titles` row. Names need JavaScript: alternate titles live in the `detail` JSON, and the cleaning needs code SQL lacks.
- Link `search_names` to the two FTS tables with plain SQL triggers, as the FTS5 docs show.
- Don't put triggers on `titles` that call a function registered with `database.function()`: it exists only on the connection that registered it, so a write from another connection would fail.
- No rebuild after each 5-minute refresh: `node:sqlite` is synchronous, so a rebuild blocks every request, and most refreshes change nothing.
- Run `'rebuild'` once in the migration that adds the tables: creating triggers "does not copy existing rows" (FTS5 docs). Backups need nothing extra; the index sits in the same file.
- Per-write updates add rows at the end, breaking the fixed-boost row order. That matters only with a cap, so only for a 50,000+ catalogue; there, rewrite in boost order and rebuild, perhaps nightly (about 1.3 s at 50,000).

Write cost, measured (each title gets one extra alternate title, so its old names are deleted and new ones inserted through the triggers):

| Titles in index | One title per transaction | 500 titles in one transaction | Fixed-boost update only | Full rebuild of both indexes |
|---|---|---|---|---|
| 5,000 | 0.70 ms | 0.31 ms each | under 0.001 ms | 53 ms |
| 50,000 | 1.57 ms | 0.65 ms each | under 0.001 ms | 468 ms |
| 200,000 | 5.41 ms | 0.93 ms each | under 0.001 ms | 2,158 ms |

External-content pitfalls:
- **Changing a content row without updating the index breaks it silently.** Measured: after a plain `UPDATE search_names SET text = …` with no update trigger, the old text still matched and the new text wasn't found; FTS5's `integrity-check` then failed ("database disk image is malformed", "fts5: checksum mismatch"). Never update name rows in place: delete and insert through the triggers, or add the docs' `AFTER UPDATE` trigger.
- **A `'delete'` must pass the exact old text**, or the index is left "in an unpredictable state" (FTS5 docs). Let the trigger pass `old.text`.
- "No job holds a transaction across an await" (`src/server/AGENTS.md`) holds: the names write is synchronous.

## Not verified

- Network time from home without the VPN, and from the TV.
- Any timing on a Google TV device.
- Which Room 3 release first shipped `@Fts5`; the per-ABI share of the bundled SQLite AAR.
- Whether `@hono/node-server` aborts the request signal when nginx drops the upstream connection.
- How many 1 to 2 character prefixes a real catalogue fills.
- Accuracy figures come from generated titles and boosts.

## Sources

- Node v22.16.0 source: https://github.com/nodejs/node/blob/v22.16.0/deps/sqlite/sqlite.gyp, https://github.com/nodejs/node/blob/v22.16.0/deps/sqlite/sqlite3.h, https://github.com/nodejs/node/blob/v22.16.0/doc/api/sqlite.md
- SQLite FTS5: https://www.sqlite.org/fts5.html; SQLite 3.34.0 release log: https://www.sqlite.org/releaselog/3_34_0.html
- Android SQLite versions: https://developer.android.com/reference/android/database/sqlite/package-summary
- AOSP SQLite build flags: https://android.googlesource.com/platform/external/sqlite/+/refs/heads/main/dist/Android.bp
- androidx bundled SQLite: https://github.com/androidx/androidx/blob/androidx-main/sqlite/sqlite-bundled/build.gradle
- Room 3 `@Fts5`: https://github.com/androidx/androidx/blob/androidx-main/room3/room3-common/src/commonMain/kotlin/androidx/room3/Fts5.kt
- requery sqlite-android: https://github.com/requery/sqlite-android
- androidx JavaScriptEngine: https://developer.android.com/jetpack/androidx/releases/javascriptengine
- Zipline: https://github.com/cashapp/zipline
- OkHttp `Protocol.kt`: https://github.com/square/okhttp/blob/master/okhttp/src/commonJvmAndroid/kotlin/okhttp3/Protocol.kt
- nginx `proxy_ignore_client_abort`: https://nginx.org/en/docs/http/ngx_http_proxy_module.html#proxy_ignore_client_abort
- nginx WebSockets over HTTP/2: https://trac.nginx.org/nginx/ticket/1992; RFC 8441
- TCP initial window: RFC 6928
- Hono `compress` threshold (v4.13.13): https://github.com/honojs/hono/blob/v4.13.13/src/middleware/compress/index.ts
