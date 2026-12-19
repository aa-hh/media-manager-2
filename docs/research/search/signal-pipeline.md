# Search ranking: how each signal reaches the ranking

Checked against the code at `fa3a2e8` on 4 Dec 2026. Paths are relative to the repo root. Read-only research: no files changed. Spot-checked by the main session: the existing `search_log` table, the `title` events in `src/server/titles.ts`, no write to `titles` outside that file, `rows.read`, and Jellyfin's `EnableUserData: 'false'`.

Note from the main session: this report uses a 1.28 multiplier for the past-picks confidence bound (one pick in one visit scores about 0.38). [ranking-spec.md](ranking-spec.md) uses the 95% bound, a multiplier of 1.96 (one pick scores 0.21). The spec's value stands until changed there.

## Summary

- Keep every boost input as a number or a timestamp in one new per-title table, `search_titles`. Each search reads those columns through the full-text match. No JSON is parsed and nothing outside the app is called while a keystroke is being answered.
- Work out time decay when the search runs, from the stored timestamps. No reason found to store decayed values, except for the past-picks counts, which also decay when they are written (see "Search log").
- Fill `search_titles` and the names table from the `title` events that `src/server/titles.ts` already publishes. Every write to `titles` happens in that file.
- Fill the watched, downloaded and trending inputs from events and jobs that already exist. Two new jobs are needed: one for signal upkeep, one to settle the search log.
- Trending fits ADR 0004 without any new TMDB or Trakt caller. Search becomes one more reader of the saved Trending row. Each read marks the row as read, so the existing `discover-refresh` job keeps rebuilding it.
- One name clash: a table called `search_log` already exists (`src/server/database.ts:158-161`). It holds the automatic-search scheduler's bookkeeping, written by `recordOwnerSearch` (`src/server/searches.ts:73-79`). The new log needs other table names.

## How this repo adds tables

- Migrations are one array of SQL strings, `applicationMigrations` (`src/server/database.ts:28`). A change is a new string appended to the end, with a comment above it saying why (for example lines 389-391).
- `migrateDatabase` (`src/server/database.ts:515-546`) runs every pending string inside one `BEGIN IMMEDIATE` transaction and sets `PRAGMA user_version` to the array index. Nothing is ever edited in place.
- New columns are added with `ALTER TABLE … ADD COLUMN` (lines 150, 176, 319, 401-405). Data fixes are `INSERT … SELECT` or `UPDATE` inside the same string (lines 323-334, 380-388).
- Every table is `STRICT`, and `CHECK` constraints carry the allowed values (for example `titles`, lines 224-233).
- Foreign keys are declared but not enforced: there is no `PRAGMA foreign_keys` anywhere in `src/server`. So deletes must remove child rows themselves, as `deleteTitle` does for `episodes` (`src/server/titles.ts:245`).
- The database runs in WAL mode with `synchronous = NORMAL` (`src/server/database.ts:580-584`). A commit does not force a disk sync; the comment there puts a rollback-journal commit at about 200 ms on the Whatbox disk.
- The names cannot be cleaned up in SQL: accent removal, Roman numerals, dropping "The" and removing spaces all need TypeScript. So the migration only creates the empty tables, and the server fills them at startup. Keep a version number in the `preferences` table (`src/server/database.ts:177-180`). When the clean-up function changes, bump the number and startup rebuilds everything.

## The names table and the full-text index

### Every place `titles` is written

All writes are in `src/server/titles.ts`. Nothing else in `src`, `scripts` or `tests` writes the table, apart from the schema itself (`src/server/database.ts`) and a read in `tests/production.test.mjs`.

| Path | Code | Publishes |
|---|---|---|
| Insert or update (the fingerprint changed) | `upsertTitle`, `src/server/titles.ts:217-241` (SQL at 230-235) | `title` / `updated` at line 239 |
| Unchanged fingerprint | lines 224-228: no write | nothing |
| Episodes changed, title unchanged | `refresh`, lines 259-263 | `title` / `updated` at line 262 |
| Delete | `deleteTitle`, lines 243-250 | `title` / `deleted` at line 249, only when a row was removed |
| Callers of the delete | Sonarr or Radarr answers "not found" (line 256); the 5-minute check finds an id no longer listed (lines 281-283); `SeriesDelete` / `MovieDelete` webhook (lines 304-307) | |
| Callers of the upsert | `title-refresh` job every 5 minutes (`TITLE_REFRESH_INTERVAL_MS`, line 13; registered at `src/server/index.ts:145`); Sonarr and Radarr webhooks (`src/server/titles.ts:295-303`, wired at `src/server/index.ts:263-270`) | |
| Clear-cache button | `src/server/clearCache.ts:10` | Does not touch `titles`. It wipes `title_store_parts` and `discover_rows`, so no signal may depend on those rows staying put |
| Restore from backup | replaces the whole database file | The index travels inside the file |

### Keeping the index in step

- Subscribe to the event hub (`src/server/events.ts:9-31`). On each `title` event, read that one `titles` row again.
  - If the row is there, replace that title's rows in `search_names` and `search_titles` inside one synchronous `BEGIN IMMEDIATE` block, the same pattern as `syncEpisodes` (`src/server/titles.ts:141-166`).
  - If the row is gone, delete that title's rows.
- Re-reading the row makes the order of events harmless. The event fires after the episode and image downloads finish, which involve waits (lines 237-239), so a delete can land in between. Whichever event comes last, the handler copies whatever is in `titles` at that moment.
- This copies the existing race noted at `src/server/titles.ts:214-216`, and no more: a deleted row that a stale fallback list puts back is indexed again until the next run.
- Deletes must remove `search_names` rows by `title_key` explicitly, because foreign keys are off.
- At startup, rebuild in full when `search_titles` is empty or the version number in `preferences` differs.
- The transaction rule holds: "No job holds a transaction across an await" (`src/server/AGENTS.md`, `src/server/jobs.ts:91`). The index write is synchronous.

### Tables (new migration string)

```sql
-- One row per library title, holding every number search ranks on, so a keystroke parses no JSON. key is the
-- search result key the clients already use (tvdb:N for shows, tmdb:N for movies; src/server/search.ts:94, 117).
CREATE TABLE search_titles (
  key TEXT PRIMARY KEY,
  type TEXT NOT NULL CHECK (type IN ('movie', 'tv')),
  service TEXT NOT NULL CHECK (service IN ('sonarr', 'radarr')),
  library_id INTEGER NOT NULL,
  tmdb_id INTEGER, tvdb_id INTEGER, imdb_id TEXT,
  path TEXT, file_path TEXT,            -- for matching Plex and Jellyfin items, as watchStatus.ts:211-230 does
  title TEXT NOT NULL, sort_title TEXT NOT NULL, year INTEGER,
  votes INTEGER,                        -- Radarr ratings.imdb.votes (else tmdb), Sonarr ratingVotes
  released_at INTEGER,                  -- ms; movie inCinemas/digitalRelease, series firstAired
  next_release_at INTEGER,              -- ms; series nextAiring, movie's next release date still to come
  added_at INTEGER,                     -- ms; the record's own `added`
  last_watched_at INTEGER,              -- ms; Plex or Jellyfin
  last_downloaded_at INTEGER,           -- ms; newest torrent_grabs.grabbed_at
  updated_at INTEGER NOT NULL
) STRICT;
CREATE INDEX search_titles_library ON search_titles (service, library_id);
CREATE INDEX search_titles_tmdb ON search_titles (type, tmdb_id);
CREATE INDEX search_titles_imdb ON search_titles (imdb_id);
-- One row per name a title can be found by, already cleaned up (accents, &, Roman numerals); weight is
-- 1.0 main, 0.9 original, 0.7 alternate.
CREATE TABLE search_names (
  id INTEGER PRIMARY KEY,
  title_key TEXT NOT NULL,
  name TEXT NOT NULL,
  weight REAL NOT NULL
) STRICT;
CREATE INDEX search_names_title ON search_names (title_key);
CREATE VIRTUAL TABLE search_words USING fts5(name, content='search_names', content_rowid='id',
  tokenize='unicode61 remove_diacritics 2', prefix='1 2 3');
CREATE VIRTUAL TABLE search_trigrams USING fts5(name, content='search_names', content_rowid='id',
  tokenize='trigram remove_diacritics 1');
-- Triggers keep both full-text tables in step with search_names (FTS5 docs §4.4.3):
CREATE TRIGGER search_names_ai AFTER INSERT ON search_names BEGIN
  INSERT INTO search_words (rowid, name) VALUES (new.id, new.name);
  INSERT INTO search_trigrams (rowid, name) VALUES (new.id, new.name);
END;
CREATE TRIGGER search_names_ad AFTER DELETE ON search_names BEGIN
  INSERT INTO search_words (search_words, rowid, name) VALUES ('delete', old.id, old.name);
  INSERT INTO search_trigrams (search_trigrams, rowid, name) VALUES ('delete', old.id, old.name);
END;
```

- The names come from the stored record: `title`, `originalTitle` (movies only; `src/server/services/arr/movies.ts:10`) and `alternateTitles` (`src/server/services/arr/movies.ts:12`, `src/server/services/arr/series.ts:7`).
- Votes come from `ratings` (`src/server/services/arr/movies.ts:5`) and `ratingVotes` (`src/server/services/arr/series.ts:21`).
- Dates come from `inCinemas` / `digitalRelease` / `physicalRelease` (`src/server/services/arr/movies.ts:40-42`) and `firstAired` / `nextAiring` (`src/server/services/arr/series.ts:12, 14`).
- `titles.detail` is `JSON.stringify` of the parsed record (`src/server/titles.ts:220`), so these field names hold.
- Updates are delete-then-insert. That is why there is no update trigger.

### Cost of a query

- One full-text match returns name row ids. Two primary-key joins follow (`search_names`, then `search_titles`). The ranking is done in TypeScript over the few hundred candidates.
- The earlier research measured 0.2 to 1.7 ms for the match at 10,000 rows ([matching-and-ranking.md](matching-and-ranking.md)).
- Today, search reads the library only for file counts: `withFiles` runs `JSON.parse` on a whole `detail` per result row (`src/server/search.ts:230-234`, `src/server/titles.ts:77-84`). Moving the episode file count into a `search_titles` column would remove that parse too.

## Signal by signal

Decay in every row below is `2^(-age / half-life)`, worked out at query time with one `now` shared by the whole query, so the order is stable within a query.

### Owned

Now a sort step, not a boost ([ranking-spec.md](ranking-spec.md)).

| | |
|---|---|
| Where it lives now | `titles` table (`src/server/database.ts:224-233`) |
| How fresh | Sonarr/Radarr webhook within seconds; otherwise the 5-minute `title-refresh` job (`src/server/index.ts:145`) |
| Cost per query | None for a local match: every `search_titles` row is owned. For a remote row, a primary-key lookup on `search_titles` by TMDB, TVDB or IMDb id |
| Precompute? | It is the table itself |
| Updated by | `title` events (above) |

### Recently watched (Plex)

| | |
|---|---|
| Where it lives now | In memory only. `createWatchStatus` (`src/server/watchStatus.ts:136-209`) builds one listing of every Plex movie, show and episode (`build`, lines 146-188, using `listItems` at `src/server/services/plex.ts:102-104`). Shows carry `lastViewedAt` (`src/server/watchStatus.ts:397`), and so do movies (line 107). Plex gives seconds since 1970; store milliseconds |
| How fresh | The cache is 60 seconds (`CACHE_MS`, line 89), but a rebuild only starts when something reads it: the library page, a title page, a playlist, or a Plex webhook (`relist`, lines 253-257, fired by `receiveWebhook` on play, pause, stop and scrobble, lines 284-292). With no reader and no webhook, the listing goes stale. Plex webhooks need Plex Pass (not checked here) |
| Cost per query today | High. A read can wait up to 1.5 s for a rebuild (`WATCH_WAIT_MS`, line 97). Matching a show loops over every episode folder (lines 217-230). Unusable per keystroke |
| Precompute? | Yes: `search_titles.last_watched_at` |
| Updated by | A listener inside `rebuild`'s success branch (`src/server/watchStatus.ts:199-204`). After each successful listing, walk `search_titles` (with `path`, `file_path`, `tmdb_id`, `imdb_id`, `tvdb_id`, the same keys `matchMovie` and `matchShow` use) and write only the rows whose value changed. Webhook relists then update it within seconds |
| Fallback | In the new `search-signals` job: rebuild the listing only when none has been built for an hour. A cheaper Plex play-history call (`/status/sessions/history/all`) exists but was not checked |
| Decay | Query time, 30-day half-life, from `last_watched_at` |

### Recently watched (Jellyfin)

| | |
|---|---|
| Where it lives now | Nowhere. The one item listing asks for no watch data (`EnableUserData: 'false'`, `src/server/services/jellyfin.ts:87`). Core Jellyfin sends no webhooks |
| What the client needs | One new method in `src/server/services/jellyfin.ts` calling `GET /Items?userId=<owner user_id>&recursive=true&includeItemTypes=Movie,Episode&sortBy=DatePlayed&sortOrder=Descending&limit=100&fields=ProviderIds,Path&enableUserData=true&enableImages=false`. Keep items whose `UserData.LastPlayedDate` is set. Then one `GET /Items?ids=<SeriesId,…>&fields=ProviderIds` to get each episode's show by its TVDB id |
| Source for the API | Jellyfin `ItemsController.cs` (route `Items`, the query parameters above; the old `Users/{userId}/Items` routes are marked obsolete), `ItemSortBy.cs` (`DatePlayed = 7`), `UserItemDataDto.cs` (`Played`, `PlayCount`, `LastPlayedDate`) |
| Not checked | Whether the saved API key returns another user's data when given `userId`; where never-played items sort under `DatePlayed`. Test both against a live server |
| User id | `owner.user_id` (`src/server/database.ts:407-413`, read by `src/server/owner.ts:12-17`) |
| Cost | Two requests every 10 minutes, roughly 100-200 KB at `limit=100` without images (estimate) |
| Updated by | The `search-signals` job, only when the owner's provider is Jellyfin. Write only changed values |
| Decay | Same as Plex |

### Your past picks for these letters

| | |
|---|---|
| Where it lives now | Nowhere. New search log (below) |
| How fresh | A pick counts once settled: something watched or added within 24 hours of the click |
| Cost per query | One indexed `SELECT … FROM search_prefix_picks WHERE prefix = ?` plus one row from `search_prefixes`, well under 0.1 ms |
| Precompute? | Yes: counts per text are written when a pick is settled, never summed at query time |
| Updated by | The new `search-log` job |
| Decay | Stored as decayed sums with `last_at`. A write multiplies the old sum by `2^(-(now - last_at) / 90 days)`, then adds 1. A read decays it again from `last_at` to now |

### Recently downloaded or downloading

| | |
|---|---|
| Where it lives now | `torrent_grabs` (`src/server/database.ts:63-75`), keyed by library `movie_id` / `series_id`, with `grabbed_at` in ms. Never pruned |
| How fresh | The `Grab` webhook (`src/server/torrentGrabs.ts:292-310`); the 5-minute history read (`RECONCILE_INTERVAL_MS`, line 24; job at `src/server/index.ts:138`); new torrents in rTorrent (lines 330-336) |
| Cost per query today | A `GROUP BY` over a table that only grows, with no index on the title ids |
| Precompute? | Yes: `search_titles.last_downloaded_at` |
| Updated by | The `grab` event (`src/server/torrentGrabs.ts:153`, `160`): set the column to the larger of its old value and `grabbedAt`. The startup rebuild fills it with one `GROUP BY` |
| `grabs`, `arr_queue` | Not needed: hand grabs reach `torrent_grabs` once their download id is known (`src/server/index.ts:152-154`), and anything queued has a `torrent_grabs` row |
| Decay | Query time, 30-day half-life |

### Popularity

| | |
|---|---|
| Library titles | Vote counts inside `titles.detail`, copied into `search_titles.votes` on each `title` event |
| Remote rows | From the remote reply itself: TMDB `/search/multi` returns `popularity` and `vote_count`; Sonarr and Radarr lookup records carry votes. Scored when the remote line is built |
| TMDB popularity in `title_store_parts` | The `tmdbSummary` part (`src/server/discover/orchestrator.ts:172`; kept 7 days, line 13) exists only for titles Discover listed, and the clear-cache button deletes it. Use only as a fallback for a remote row with no votes |
| Decay | None |

### Trending now

| | |
|---|---|
| Where it lives now | `discover_rows`, the Trending recipe row (`src/server/discover/recipes.ts:41-47`): Trakt trending (weight 0.65) plus TMDB trending week (0.35), at most 20 titles (`CAP`, line 30) |
| How fresh | `discover-refresh` runs every 10 minutes (`src/server/index.ts:211`). It rebuilds a Trending row older than 30 minutes (`TRENDING_TTL_MS`, `src/server/discover/recipes.ts:23`) only if the row was read in the last day, and deletes rows unread for 7 days (`src/server/discover/orchestrator.ts:15-17`, `372-384`) |
| Why it goes stale | Only Discover reads rows, and each read is what marks the row as read (`rows.read`, `src/server/discover/rows.ts:82-88`) |
| Minimal fix | The new `search-signals` job calls `rows.read(trendingKey)` every 10 minutes, so `discover-refresh` keeps renewing it. If the row is missing, the job calls `orchestrator.request(trendingKey)`, as a route does (`src/server/discover/routes.ts:76-78`). Ranks are kept in an in-memory map keyed by `tmdb:N` |
| Which key | `rowKey({ kind: 'row', recipe: 'trending', type: 'all', filters })`, empty filters, region `US` (`src/server/discover/routes.ts:26`, `127-132`) |
| ADR 0004 | Fits: routes may read saved rows and ask the orchestrator to fill a missing key. A new job calling `tmdb.trending` directly would break the rule |
| Outside calls | Unchanged per rebuild: about 200 calls a day, far under Trakt's and TMDB's limits |
| Cost per query | A lookup in a map of at most 20 entries |
| Decay | None; value `1 - (rank - 1) / 20` |

### New or upcoming

| | |
|---|---|
| Where it lives now | Release and air dates in `titles.detail`; episode air dates in `episodes` (`src/server/database.ts:234-246`) |
| Precompute? | Yes: `released_at` and `next_release_at` in ms |
| Decay | Query time: the larger of `2^(-|now - released_at| / 180 days)` and the same for `next_release_at` |

### Watchlist and director or cast

- No data or code today. When built, each becomes one more `search_titles` column, filled by its own job. Credits would be one TMDB call per owned title through a new method in `src/server/services/tmdb.ts`.

### Long-title penalty

- Worked out at query time from the matched name's length and the typed length.

## Search log

### What the clients send

- **Web** (`src/client/Search.tsx`):
  - Make a visit id (16 random bytes, base64url, the same shape as device ids, `src/server/app.ts:617-618`) when the box goes from empty to non-empty. Count `seq` up from 0 for each text sent.
  - Send `&visit=…&seq=…&client=web` on the existing `GET /api/search` (`Search.tsx:95`).
  - On a result click (`onOpen`, wired at `src/client/Home.tsx:213`), send `POST /api/search/click` with `{ visit, seq, key, position }`, copying `metrics.ts`'s fetch (`src/client/metrics.ts:25-29`): `keepalive`, and the `X-Requested-With` header.
- **Server checks:** every signed-in POST must pass `requireBrowserPost` (`src/server/app.ts:272-288`, applied at line 606). The default 1 KB body limit (lines 248-251) is enough.
- **Desktop** loads the same web app, so it sends `client=web`. Telling the two apart was not checked.
- **TV** (`android-tv/`): add the same parameters where `BrowseApi.search` builds the URL (`Browse.kt:182`); the click goes through `client.post`, which already adds the required headers (`ServerClient.kt:61-67`). The TV search screen (`SearchScreen.kt`, `tv/ui/browse/Search.kt`) is built and sends neither yet.

### Tables (one new migration string)

```sql
-- User searches as typed (search_log is the automatic-search scheduler's). One row per visit to the search box.
CREATE TABLE search_visits (
  id TEXT PRIMARY KEY,
  client TEXT NOT NULL CHECK (client IN ('web', 'tv')),
  started_at INTEGER NOT NULL,
  clicked_seq INTEGER, clicked_key TEXT, clicked_position INTEGER, clicked_at INTEGER,
  outcome TEXT CHECK (outcome IN ('watched', 'added')), outcome_at INTEGER,
  settled_at INTEGER                    -- set once credited, or once the 24 hours ran out
) STRICT;
CREATE INDEX search_visits_unsettled ON search_visits (settled_at, started_at);
-- One row per text sent. shown is the top 10 as last sent for that text, each with its key and every input the
-- score used, so new weights can be replayed later.
CREATE TABLE search_texts (
  visit_id TEXT NOT NULL,
  seq INTEGER NOT NULL,
  text TEXT NOT NULL,
  sent_at INTEGER NOT NULL,
  local_ms REAL,
  shown TEXT NOT NULL,
  PRIMARY KEY (visit_id, seq)
) STRICT;
CREATE INDEX search_texts_sent ON search_texts (sent_at);
-- Decayed counts for the past-picks boost.
CREATE TABLE search_prefixes (
  prefix TEXT PRIMARY KEY, visits REAL NOT NULL, last_at INTEGER NOT NULL
) STRICT;
CREATE TABLE search_prefix_picks (
  prefix TEXT NOT NULL, title_key TEXT NOT NULL, picks REAL NOT NULL, last_at INTEGER NOT NULL,
  PRIMARY KEY (prefix, title_key)
) STRICT;
```

### Writes

- **Per text sent:** insert or ignore the `search_visits` row; insert the `search_texts` row after the local results line has been written, so the write never delays it (stream set up at `src/server/search.ts:294-297`); update `shown` when the final merged line goes out.
- **Per click:** one update on `search_visits`.
- **Settling**, by the new `search-log` job every 5 minutes, for clicked visits older than 5 minutes and not yet settled:
  - Watched: `search_titles.last_watched_at` falls within 24 hours after the click.
  - Added: `search_titles.added_at` falls in that window. This also catches adds made from the TV or the title page.
  - On a settled pick, credit `search_prefix_picks` for every distinct cleaned-up text in the visit plus every shorter version of the text at the click.
  - Every visit, clicked or not, adds 1 to `search_prefixes.visits` for each distinct text once it is 24 hours old.
- **Score at query time:** decay `picks` and `visits` to now, then take the Wilson lower bound of `picks / visits` (see the note at the top on which multiplier).

### Retention

| Table | Keep | Size (estimates) |
|---|---|---|
| `search_texts` | 90 days, pruned daily | About 2 KB per text: 20 searches a day at 6 texts each is about 240 KB a day, 22 MB over 90 days |
| `search_visits` | 2 years | About 200 bytes a row |
| `search_prefixes`, `search_prefix_picks` | Until the decayed value falls below 0.01 | Small |

## Memory and write load on the shared seedbox

- `search_titles` is a few thousand short rows (about 1 MB). The names, two full-text tables and prefix indexes add several times the text size: estimate under 15 MB. SQLite's default page cache is enough.
- New memory in Node: the 20-entry Trending map and one Jellyfin reply while it is matched.

| Event | Writes |
|---|---|
| Keystroke | One insert into `search_texts` (plus an update for the remote line), never before the local line is sent. No forced disk sync under WAL with `NORMAL` |
| Title change | Delete and insert of about 5-15 name rows plus one `search_titles` row, only when the fingerprint changed |
| Grab | One row |
| Plex listing, Jellyfin poll | Only changed `last_watched_at` values |
| Trending | No writes beyond the read stamp |
| Settling | About 10 rows per settled pick |

Backups grow by the log size, the main reason to prune `search_texts`.

## New tables and jobs

- `search_titles`: one row per library title with every boost input as a number or timestamp.
- `search_names`: one row per cleaned-up name of a title, with a name weight.
- `search_words`: full-text table for word starts, with short-prefix indexes.
- `search_trigrams`: full-text table for any three-letter run and typos.
- `search_visits`: one row per visit to the search box, with the click and its outcome.
- `search_texts`: one row per text sent, with the top 10 shown and their score inputs.
- `search_prefixes`: decayed count of visits that typed each text.
- `search_prefix_picks`: decayed count of settled picks per text and title.
- `title` event listener: keeps `search_titles` and `search_names` in step with `titles`.
- `grab` event listener: updates `last_downloaded_at`.
- Listener on the Plex listing rebuild: updates `last_watched_at`.
- Job `search-signals`, every 10 minutes: marks the Trending row read and reloads its ranks; polls Jellyfin when the owner uses it; rebuilds the Plex listing if none in the last hour.
- Job `search-log`, every 5 minutes: settles clicks, writes the prefix counts, prunes daily.
- Route `POST /api/search/click`, plus `visit`, `seq` and `client` query parameters on `GET /api/search`.

## Not verified

- Jellyfin: whether the API key returns another user's watch data via `userId`, and the sort position of never-played items. Read from source, not a live server.
- Plex: the play-history endpoint, and whether webhooks need Plex Pass on the owner's account.
- Every size above is an estimate; measure on the live copy before tuning retention.
- Telling the desktop app apart from the browser.

Sources: Jellyfin [`ItemsController.cs`](https://raw.githubusercontent.com/jellyfin/jellyfin/master/Jellyfin.Api/Controllers/ItemsController.cs), [`UserItemDataDto.cs`](https://raw.githubusercontent.com/jellyfin/jellyfin/master/MediaBrowser.Model/Dto/UserItemDataDto.cs), [`ItemSortBy.cs`](https://raw.githubusercontent.com/jellyfin/jellyfin/master/Jellyfin.Data/Enums/ItemSortBy.cs) (master, read 4 Dec 2026); [SQLite FTS5 external content tables](https://www.sqlite.org/fts5.html).
