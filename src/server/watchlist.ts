import type { DatabaseSync } from 'node:sqlite';
import { Hono } from 'hono';
import type { LibraryTitle } from './library.js';
import type { Result } from './services/arr/result.js';
import type { Trakt, TraktWatchlistItem } from './services/trakt.js';
import type { TraktSignIn } from './traktSignIn.js';
import type { LibraryWatch } from './watchStatus.js';

type Source = 'trakt' | 'letterboxd';
type Row = { source: Source; type: 'movie' | 'tv'; tmdb_id: number | null };

const refusedSignIn = (result: Result<unknown>) => result.kind === 'refused' && result.status === 401;

// In the library with a file, matched in Plex, and not started: no play or resume point, or no watched episode.
const unstarted = (title: LibraryTitle) => {
  const { watch } = title;
  if (title.service === 'radarr') {
    return title.movie?.hasFile === true && watch?.kind === 'movie' && watch.viewCount === 0 && (watch.viewOffsetMs ?? 0) === 0;
  }
  return (title.tv?.episodeFileCount ?? 0) > 0 && watch?.kind === 'show' && watch.leafCount > 0 && watch.viewedLeafCount === 0;
};

export const createWatchlist = ({ database, trakt, signIn, titles }: {
  database: DatabaseSync;
  trakt: Trakt;
  signIn: TraktSignIn;
  titles: () => Promise<{ titles: LibraryTitle[]; watch: LibraryWatch }>;
}) => {
  let lastFailed = false;

  const ask = async (accessToken: string) => {
    const films = await trakt.watchlist('movie', accessToken);
    const shows = await trakt.watchlist('tv', accessToken);
    return [films, shows] as const;
  };

  // A failed refresh keeps the saved rows; the write is one synchronous transaction.
  const refresh = async () => {
    if (!signIn.connected()) {
      database.prepare("DELETE FROM watchlist_items WHERE source = 'trakt'").run();
      lastFailed = false;
      return;
    }
    let token = await signIn.accessToken();
    if (token === undefined) {
      lastFailed = true;
      return;
    }
    let [films, shows] = await ask(token);
    if (refusedSignIn(films) || refusedSignIn(shows)) {
      token = await signIn.accessToken(true);
      if (token === undefined) {
        lastFailed = true;
        return;
      }
      [films, shows] = await ask(token);
    }
    if (films.kind !== 'ok' || shows.kind !== 'ok') {
      lastFailed = true;
      return;
    }
    const items: TraktWatchlistItem[] = [...films.value, ...shows.value];
    const insert = database.prepare(`INSERT INTO watchlist_items (source, position, type, tmdb_id, imdb_id, tvdb_id, title, year, listed_at)
      VALUES ('trakt', ?, ?, ?, ?, ?, ?, ?, ?)`);
    database.exec('BEGIN IMMEDIATE;');
    try {
      database.prepare("DELETE FROM watchlist_items WHERE source = 'trakt'").run();
      items.forEach((item, position) => insert.run(position, item.type, item.tmdbId, item.imdbId, item.tvdbId, item.title, item.year, item.listedAt));
      database.exec('COMMIT;');
    } catch (error) {
      database.exec('ROLLBACK;');
      throw error;
    }
    lastFailed = false;
  };

  const list = async () => {
    const rows = database.prepare(
      'SELECT source, type, tmdb_id FROM watchlist_items ORDER BY listed_at IS NULL, listed_at DESC, position',
    ).all() as Row[];
    const library = await titles();
    const trakt = !signIn.connected() ? 'signed_out' as const : lastFailed ? 'failed' as const : 'ok' as const;
    if (library.watch.kind !== 'ok') return { items: [], trakt };
    // razor: a show Sonarr holds without a TMDB id is not matched; the saved tvdb_id is the upgrade path.
    const byTmdbId = new Map(library.titles.flatMap((title) => (title.tmdbId === null ? [] : [[`${title.service}:${title.tmdbId}`, title] as const])));
    const listed = new Map<string, { service: 'sonarr' | 'radarr'; id: number; sources: Source[] }>();
    for (const row of rows) {
      const title = row.tmdb_id === null ? undefined : byTmdbId.get(`${row.type === 'movie' ? 'radarr' : 'sonarr'}:${row.tmdb_id}`);
      if (title === undefined || !unstarted(title)) continue;
      const key = `${title.service}:${title.id}`;
      const entry = listed.get(key) ?? { service: title.service, id: title.id, sources: [] };
      if (!entry.sources.includes(row.source)) entry.sources.push(row.source);
      listed.set(key, entry);
    }
    return { items: [...listed.values()], trakt };
  };

  return { refresh, list };
};

export type Watchlist = ReturnType<typeof createWatchlist>;

export const createWatchlistRoutes = (watchlist: Watchlist) => {
  const routes = new Hono();
  routes.get('/watchlist', async (context) => context.json(await watchlist.list()));
  return routes;
};
