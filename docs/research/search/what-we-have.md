# Search: every data source the app already has

Checked against the code at `fa3a2e8` on 4 Dec 2026. Paths are relative to the repo root.

## What search does today

- `parseSearchQuery` (`src/server/search.ts`) reads `tt…`, `tmdb:N` and `tvdb:N` as id lookups; anything else is a name.
- A name goes to two live calls only: Sonarr `lookupSeries` and Radarr `lookupMovies`. Each returns at most 20 results.
- `merge` interleaves shows and movies by their position in each service's own list, then moves library titles to the top. There is no scoring of its own.
- `withFiles` reads the local `titles` table only to count files, because Sonarr's lookup sends zero counts.
- Answers stream as one JSON line per finished service. Sonarr usually answers about a second after Radarr.
- Results are cached for 10 minutes per exact typed text (`search_lookups`), with each record saved in the title store.
- The result sent to clients has `rating` but no vote count, popularity, genres or other titles, although the raw records carry them.
- Web client (`src/client/Search.tsx`): waits 250 ms after typing stops, has TV/Movies filter tabs, and splits results into "In your library" and "From Sonarr and Radarr". A server ranking that mixes the two would be split again here.

Why owned titles show up late: Sonarr and Radarr's lookup is a remote metadata search. It does not match partial words well, and nothing searches the local library copy, so an owned title appears only once the remote search returns it.

## Sources, one by one

### 1. `titles` table: the library copy (main local source)
- Table in `src/server/database.ts`: service, id, title, year, `detail` (JSON of the parsed Sonarr/Radarr record), fetched_at.
- `detail` holds, for every owned title: main title, other titles (`alternateTitles`), original title and language (movies), year, genres, keywords, certification, rating with vote counts (Sonarr `ratingVotes`; Radarr per-site votes for IMDb, TMDB, Metacritic, Rotten Tomatoes, Trakt), studio or network, collection (movies), date added, release and air dates, status.
- Refreshed every 5 minutes by the `title-refresh` job and on Sonarr/Radarr webhooks (`src/server/titles.ts`).
- Shared by the household. Local, so free to search. Served to all three apps.
- Search uses it today only for file counts.

### 2. `episodes` table
- Air date, has-file and monitored per episode. Synced with each Sonarr title change.
- Useful for "new episode out" or "partly downloaded" boosts.

### 3. Sonarr and Radarr lookups (remote)
- `lookupSeries` (`src/server/services/arr/series.ts`), `lookupMovies` (`src/server/services/arr/movies.ts`).
- Same fields as the `titles` table. Radarr's raw record also carries a `popularity` number that the parser drops (not checked against a live reply). Neither carries cast.
- For titles outside the library, other titles are often empty (not checked against a live reply).
- Raw records are kept in the title store parts `sonarr-lookup` and `radarr-lookup` with no expiry.
- One remote call per new typed text. Slow, especially Sonarr.

### 4. Plex watch data (`src/server/watchStatus.ts`, `src/server/services/plex.ts`)
- Per movie: play count, last watched, resume point. Per show: episodes total and watched, last watched. Also Continue Watching, On Deck, recently added.
- Built in memory from the owner's Plex token, cached 60 seconds, rebuilt on Plex webhooks. Never stored in the database.
- On only when the media server is Plex. Jellyfin installs get no watch data (`src/server/services/jellyfin.ts` sends `EnableUserData: 'false'`).
- Plex's raw items likely also carry genre, director, cast and original title; the app does not read them.
- Not called: Plex `/hubs/search` and Plex's play history.

### 5. TMDB (`src/server/services/tmdb.ts`)
- Has: `trending` (day or week; only week is used), `discover`, `details` (genres, keywords, recommendations, cast without crew), watch providers, collections.
- Has no search call of any kind (`/search/multi`, `/search/person`, `/find`) and does not request alternative titles.
- Popularity and rating are saved per title in the `tmdbSummary` part (7 days) for every title Discover has shown. Details are saved in `tmdbDetails` (7 days) when a title page opens.

### 6. Trakt (`src/server/services/trakt.ts`)
- Client ID only, no sign-in, so no watchlist, history or recommendations.
- Lists: trending, popular, anticipated, played, watched, collected, favorited, box office.
- Keeps ids, title, year, date and rating; drops watcher, vote and play counts.

### 7. Discover rows (`src/server/discover/`)
- Trending = Trakt trending (weight 0.65) plus TMDB trending week (0.35), merged by weighted rank fusion. Also Popular, Upcoming, Most anticipated, Most watched, Most collected, Most favorited, Box office, one row per chosen streaming service.
- Saved in `discover_rows` with TMDB popularity per item. Refreshed every 10 minutes, but only rows read in the last day; rows unread for 7 days are deleted. So trending data exists only while someone opens Discover.
- Chosen streaming services live in the web browser's local storage only, not on the server or TV.

### 8. MDBList (`src/server/services/mdblist.ts`)
- Show ratings only (IMDb, Rotten Tomatoes, Metacritic) with votes. Fetched per show page, cached 7 days. Free tier is 1,000 requests a day, so too costly to call per search.

### 9. fanart.tv
- Images only. No ranking use.

### 10. Download and grab history (local)
- `torrent_grabs`: per title, when it was grabbed, whether by hand, when imported, when failed. Filled from Sonarr/Radarr history every 5 minutes. Never pruned.
- `grabs`: grabs made by hand in this app. Never pruned.
- `arr_queue`: what is downloading now, with its added date.
- `second_versions`, `protected_items` (titles the owner chose to keep): weak signs of interest.
- `title_events`: deleted titles, with title text and time.

### 11. Title store parts
- `sonarr-lookup` and `radarr-lookup` raw records of every title ever shown in search, with fetch time. The fetch time mixes "shown in results" and "opened".

## Every database table

Ranking-relevant ones in bold.

- `settings`, `torrents`, `dependency_status`, `grab_checkpoints`, `problems`, `problem_steps`, `release_attempts`, `tracker_cooldowns`, `torrent_issues`, `stall_watch`, `search_log`, `availability_seen`, `search_backlog`, `missing_seen`, `season_search_log` (automatic-search bookkeeping, not user searches), `import_handling`, `preferences`, `release_searches`, `backup_runs`, `title_images`, `tmdb_images`, `blocklist_marks`, `torrent_files`, `version_events`, `sessions`, `owner`, `device_logs`: no ranking use.
- **`titles`**: main local source.
- **`episodes`**: air dates and files.
- **`torrent_grabs`**, **`grabs`**: what was downloaded and when.
- **`arr_queue`**: downloading now (weak).
- **`protected_items`**, **`second_versions`**, **`title_events`**: weak.
- **`title_store`**, **`title_store_parts`**: lookup records, TMDB popularity and details.
- **`search_lookups`**: typed text from the last 10 minutes only (weak).
- **`discover_rows`**: trending and popular order, TMDB popularity.

## What is not recorded

- No table logs searches, title opens or adds. Server logs record API paths without the search text.
- There is one viewer, the owner: sign-in refuses any other Plex account (`src/server/auth.ts`). Nothing is kept per person.
- No watchlists: Trakt has no sign-in, Letterboxd has no code, Plex's watchlist is not read.
- No cast or crew for library titles in bulk. Movie credits come live from Radarr per title page; TMDB show cast is saved only for shows someone opened; TMDB crew (directors) is dropped.

## The three apps

- **Web:** the `/` shortcut is in `src/client/Home.tsx`; it is ignored while typing in a field and focuses the header search box, which goes to `/search?q=`.
- **Desktop:** Electron loads the owner's web address, so it uses the same `Search.tsx`. No search code of its own.
- **Android TV:** `SearchScreen.kt` is a placeholder. `BrowseApi.search` in `Browse.kt` already streams `/api/search`, and the TV's JSON reader ignores unknown fields, so new fields in the response are safe.
- All ranking signals above are on the server, so ranking done in `/api/search` reaches all three apps.
