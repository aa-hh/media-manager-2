import type { EventHub } from './events.js';
import type { Episode, Movie, Series } from './services/arr.js';
import { isInsideFolder } from './services/connection.js';
import type { createPlex } from './services/plex.js';

type Item = Record<string, unknown>;
type Service = 'sonarr' | 'radarr';
type Off = { kind: 'unavailable' } | { kind: 'off' };

export type TitleWatch =
  | { kind: 'movie'; ratingKey: string; viewOffsetMs: number | null; durationMs: number | null; viewCount: number; lastViewedAt: number | null }
  | { kind: 'show'; ratingKey: string; leafCount: number; viewedLeafCount: number; lastViewedAt: number | null }
  | null;

export type ContinueWatchingItem = {
  service: Service;
  id: number;
  viewOffsetMs: number | null;
  durationMs: number | null;
  lastViewedAt: number | null;
  episode: { seasonNumber: number; episodeNumber: number; title: string | null } | null;
};

export type RecentlyAddedItem = { service: Service; id: number; addedAt: number };

export type LibraryWatch = {
  kind: 'ok';
  machineIdentifier: string;
  continueWatching: ContinueWatchingItem[];
  // Newest first, at most RECENT_LIMIT each: a show by its newest episode's addedAt, a film by its own.
  recentlyAddedTv: RecentlyAddedItem[];
  recentlyAddedFilms: RecentlyAddedItem[];
} | Off;

export type Playlist = { id: string; title: string; smart: boolean; itemCount: number };

export type PlaylistItem = {
  service: Service;
  id: number;
  episode: { seasonNumber: number; episodeNumber: number; title: string | null } | null;
};

type Playable = {
  ratingKey: string;
  mediaIndex: number;
  partId: number;
  versions: Array<{ mediaIndex: number; partId: number; file: string; label: string }>;
  viewOffsetMs: number | null;
  durationMs: number | null;
  viewCount: number;
  lastViewedAt: number | null;
};

export type SeriesWatch = {
  kind: 'ok';
  machineIdentifier: string;
  ratingKey: string;
  leafCount: number;
  viewedLeafCount: number;
  nextEpisode: { seasonNumber: number; episodeNumber: number } | null;
  episodes: Record<string, Playable>;
} | null | Off;

export type MovieWatch = ({ kind: 'ok'; machineIdentifier: string } & Playable) | null | Off;

export type WatchStatus = ReturnType<typeof createWatchStatus>;

export type WatchAction = 'ok' | 'not_found' | 'unavailable' | 'off';

type Snapshot = {
  machineIdentifier: string;
  maxUploadBitrate: number | null;
  moviesByFile: Map<string, Item>;
  moviesByGuid: Map<string, Item>;
  showsByKey: Map<string, Item>;
  showsByGuid: Map<string, Item>;
  // A file holding several episodes lists one Plex item per episode.
  episodesByFile: Map<string, Item[]>;
  episodesByNumber: Map<string, Item>;
  // Each folder holding a Plex episode file, to its show's ratingKey.
  episodeFolders: Map<string, string>;
  continueWatching: Item[];
  movies: Item[];
  // Each show's ratingKey to the addedAt of its newest episode.
  showAddedAt: Map<string, number>;
};

const RECENT_LIMIT = 20;
const CACHE_MS = 60_000;
// Plex webhook events that change what the app shows: a saved position (pause, stop), a watched mark (scrobble), and the
// top of Continue Watching (play). Resume changes nothing a pause did not.
const WATCH_EVENTS = new Set(['media.play', 'media.pause', 'media.stop', 'media.scrobble']);
// A listing this old no longer answers at once, and a failed rebuild no longer keeps it.
const OLD_LISTING_MS = 300_000;
// With no listing, or one OLD_LISTING_MS old, a load holds a page up to this long for the rebuild before falling back to
// the old listing or none; forSeries also waits up to this long for Plex's On Deck episode.
const WATCH_WAIT_MS = 1500;

const isRecord = (value: unknown): value is Item => typeof value === 'object' && value !== null && !Array.isArray(value);
const num = (value: unknown) => (typeof value === 'number' && Number.isFinite(value) ? value : null);
const key = (value: unknown) => (typeof value === 'string' || typeof value === 'number' ? String(value) : null);
const media = (item: Item) => (Array.isArray(item.Media) ? item.Media.filter(isRecord) : []);
const partFiles = (item: Item) => media(item).flatMap((entry) => (Array.isArray(entry.Part) ? entry.Part : [])
  .flatMap((part) => (isRecord(part) && typeof part.file === 'string' ? [part.file] : [])));
const guids = (item: Item) => (Array.isArray(item.Guid) ? item.Guid : []).flatMap((guid) => (isRecord(guid) && typeof guid.id === 'string' ? [guid.id] : []));
const episodeNumberKey = (showKey: string, season: unknown, episode: unknown) => `${showKey}/${key(season)}/${key(episode)}`;
const progress = (item: Item) => ({ viewOffsetMs: num(item.viewOffset), durationMs: num(item.duration), lastViewedAt: num(item.lastViewedAt) });
// A version's name for a picker: Plex's resolution ("1080p", "4K", "SD"), then the file's size when Plex lists one.
const versionLabel = (entry: Item, part: Item, height: number) => {
  const resolution = key(entry.videoResolution)?.toLowerCase();
  const name = resolution === '4k' ? '4K'
    : resolution === 'sd' ? 'SD'
      : resolution !== undefined && /^\d+$/.test(resolution) ? `${resolution}p`
        : height > 0 ? `${height}p` : 'Unknown';
  const size = num(part.size);
  if (size === null || size <= 0) return name;
  return `${name} · ${size >= 1_000_000_000 ? `${(size / 1_000_000_000).toFixed(1)} GB` : `${Math.round(size / 1_000_000)} MB`}`;
};

// The tallest version plays by default, the higher bitrate breaking a tie; every version stays listed, best first.
const playable = (item: Item): Playable | null => {
  const ratingKey = key(item.ratingKey);
  const versions = (Array.isArray(item.Media) ? item.Media : []).flatMap((entry, mediaIndex) => {
    const part = isRecord(entry) && Array.isArray(entry.Part) ? entry.Part[0] : undefined;
    return isRecord(entry) && isRecord(part) && typeof part.id === 'number' && typeof part.file === 'string'
      ? [{ mediaIndex, partId: part.id, file: part.file, height: num(entry.height) ?? 0, bitrate: num(entry.bitrate) ?? 0,
        label: versionLabel(entry, part, num(entry.height) ?? 0) }]
      : [];
  });
  versions.sort((a, b) => b.height - a.height || b.bitrate - a.bitrate);
  const best = versions[0];
  if (ratingKey === null || best === undefined) return null;
  return {
    ratingKey,
    mediaIndex: best.mediaIndex,
    partId: best.partId,
    versions: versions.map(({ mediaIndex, partId, file, label }) => ({ mediaIndex, partId, file, label })),
    ...progress(item),
    viewCount: num(item.viewCount) ?? 0,
  };
};

// Plex watch marks for library titles, from one in-memory listing of every Plex movie and show library, kept 60 seconds
// or until Plex's webhook says something was played, paused, stopped or watched.
// Its reads never throw: a Plex that fails with no listing under 5 minutes old reads as unavailable, a Jellyfin owner or
// unset Plex as off. ensureWebhook throws when plex.tv refuses.
export const createWatchStatus = ({ plex, enabled, now, events, webhookUrl, sleep = (ms) => new Promise<void>((resolve) => { setTimeout(resolve, ms); }) }: {
  plex: ReturnType<typeof createPlex>;
  enabled: () => boolean;
  now: () => number;
  events: Pick<EventHub, 'publish'>;
  /** This server's Plex webhook address; undefined until the address and webhook secret are saved. */
  webhookUrl: () => string | undefined;
  sleep?: (ms: number) => Promise<void>;
}) => {
  const capped = <T>(work: Promise<T>) => Promise.race([work, sleep(WATCH_WAIT_MS).then(() => undefined)]);
  const build = async (): Promise<Snapshot> => {
    const [identity, sections, continueWatching] = await Promise.all([plex.identity(), plex.sections(), plex.continueWatching()]);
    const lists = await Promise.all(sections.flatMap((section) => (section.type === 'movie'
      ? [plex.listItems(section.id, 1).then((items) => ({ type: 1, items }))]
      : [plex.listItems(section.id, 2).then((items) => ({ type: 2, items })), plex.listItems(section.id, 4).then((items) => ({ type: 4, items }))])));
    const snapshot: Snapshot = {
      ...identity,
      moviesByFile: new Map(),
      moviesByGuid: new Map(),
      showsByKey: new Map(),
      showsByGuid: new Map(),
      episodesByFile: new Map(),
      episodesByNumber: new Map(),
      episodeFolders: new Map(),
      continueWatching,
      movies: [],
      showAddedAt: new Map(),
    };
    for (const { type, items } of lists) {
      for (const item of items) {
        if (type === 1) {
          snapshot.movies.push(item);
          for (const file of partFiles(item)) snapshot.moviesByFile.set(file, item);
          for (const guid of guids(item)) snapshot.moviesByGuid.set(guid, item);
        } else if (type === 2) {
          const showKey = key(item.ratingKey);
          if (showKey !== null) snapshot.showsByKey.set(showKey, item);
          for (const guid of guids(item)) snapshot.showsByGuid.set(guid, item);
        } else {
          const showKey = key(item.grandparentRatingKey);
          for (const file of partFiles(item)) {
            snapshot.episodesByFile.set(file, [...(snapshot.episodesByFile.get(file) ?? []), item]);
            const folder = file.slice(0, Math.max(file.lastIndexOf('/'), 0));
            if (showKey !== null && !snapshot.episodeFolders.has(folder)) snapshot.episodeFolders.set(folder, showKey);
          }
          if (showKey !== null) snapshot.episodesByNumber.set(episodeNumberKey(showKey, item.parentIndex, item.index), item);
          const addedAt = num(item.addedAt);
          if (showKey !== null && addedAt !== null && addedAt > (snapshot.showAddedAt.get(showKey) ?? -Infinity)) snapshot.showAddedAt.set(showKey, addedAt);
        }
      }
    }
    return snapshot;
  };

  // One rebuild at a time, and every attempt, failed or not, restarts the 60 seconds, so Plex is asked at most once per
  // CACHE_MS besides the rebuilds Plex's webhook asks for. A listing under OLD_LISTING_MS old, counted from when it was built, answers at once while the next one
  // builds in the background; on purpose, a Resume or the first title page after an import within 5 minutes of the last
  // listing can still use that listing. With no listing, or one OLD_LISTING_MS old, a load waits up to WATCH_WAIT_MS for
  // the rebuild and falls back to the old listing only when that wait runs out, which is not cached as a failure. A
  // failed rebuild keeps the old listing only while it is under OLD_LISTING_MS old; after that Plex reads as unavailable.
  let cached: { at: number; builtAt: number; value: Snapshot | undefined } | undefined;
  let building: Promise<Snapshot | undefined> | undefined;
  const recent = () => (cached !== undefined && now() - cached.builtAt < OLD_LISTING_MS ? cached.value : undefined);
  const rebuild = () => (building ??= build().catch(() => undefined).then((value) => {
    const at = now();
    cached = value === undefined ? { at, builtAt: cached?.builtAt ?? at, value: recent() } : { at, builtAt: at, value };
    building = undefined;
    return value;
  }));
  const snapshot = async (): Promise<Snapshot | undefined> => {
    if (cached !== undefined && now() - cached.at < CACHE_MS) return recent();
    const pending = rebuild();
    return recent() ?? (await capped(pending)) ?? cached?.value;
  };

  const matchMovie = (found: Snapshot, movie: Movie) => (
    (movie.file?.path == null ? undefined : found.moviesByFile.get(movie.file.path))
      ?? (movie.tmdbId === null ? undefined : found.moviesByGuid.get(`tmdb://${movie.tmdbId}`))
      ?? (movie.imdbId === null ? undefined : found.moviesByGuid.get(`imdb://${movie.imdbId}`))
  );

  const matchShow = (found: Snapshot, series: Series) => {
    let showKey: string | undefined;
    if (series.path !== null) {
      const root = series.path.replace(/\/+$/, '');
      for (const [folder, candidate] of found.episodeFolders) {
        if (folder.startsWith(root) && isInsideFolder(series.path, folder)) {
          showKey = candidate;
          break;
        }
      }
    }
    return (showKey === undefined ? undefined : found.showsByKey.get(showKey))
      ?? (series.tvdbId === null ? undefined : found.showsByGuid.get(`tvdb://${series.tvdbId}`));
  };

  const start = async (): Promise<Off | Snapshot> => {
    if (!enabled()) return { kind: 'off' };
    return (await snapshot()) ?? { kind: 'unavailable' };
  };
  const isOff = (value: Off | Snapshot): value is Off => 'kind' in value;

  // Each matched Plex movie's and show's ratingKey to its Radarr or Sonarr id.
  const libraryKeys = (found: Snapshot, records: Array<{ service: Service; record: Series | Movie }>) => {
    const movies = new Map<string, number>();
    const shows = new Map<string, number>();
    for (const { service, record } of records) {
      if (record.id === null) continue;
      const item = service === 'sonarr' ? matchShow(found, record as Series) : matchMovie(found, record as Movie);
      const ratingKey = item === undefined ? null : key(item.ratingKey);
      if (ratingKey !== null) (service === 'sonarr' ? shows : movies).set(ratingKey, record.id);
    }
    return { movies, shows };
  };

  // A listing already under way may predate the change, so a new one follows it, uncapped: pages read only once it is
  // in. A failed listing tells no page, so none swaps its marks for the failure.
  const relist = (ratingKey: string) => {
    void Promise.resolve(building).then(rebuild).then((value) => {
      if (value !== undefined) events.publish('watch', { ratingKey });
    });
  };

  // A write waits for a listing however long it takes, rather than failing while the first one builds.
  const act = async (
    title: { service: 'sonarr'; record: Series } | { service: 'radarr'; record: Movie },
    write: (found: Snapshot, item: Item, ratingKey: string) => Promise<boolean>,
  ): Promise<WatchAction> => {
    if (!enabled()) return 'off';
    const found = recent() ?? await rebuild();
    if (found === undefined) return 'unavailable';
    const item = title.service === 'sonarr' ? matchShow(found, title.record) : matchMovie(found, title.record);
    const ratingKey = item === undefined ? null : key(item.ratingKey);
    if (item === undefined || ratingKey === null) return 'not_found';
    try {
      if (!(await write(found, item, ratingKey))) return 'not_found';
    } catch {
      return 'unavailable';
    }
    relist(ratingKey);
    return 'ok';
  };

  // A file holding several episodes is matched by season and number first; a renamed file falls back to the numbers alone.
  const episodeItem = (found: Snapshot, showKey: string, episode: Episode): Item | undefined => {
    const shared = episode.file?.path == null ? undefined : found.episodesByFile.get(episode.file.path);
    return shared?.find((entry) => entry.parentIndex === episode.seasonNumber && entry.index === episode.episodeNumber)
      ?? shared?.[0]
      ?? found.episodesByNumber.get(episodeNumberKey(showKey, episode.seasonNumber, episode.episodeNumber));
  };

  return {
    /**
     * Plex's webhook, from any device. For an event in WATCH_EVENTS the listing is read again, then open pages hear the
     * show's or movie's ratingKey in a 'watch' event and read their watch status again.
     */
    receiveWebhook(payload: unknown): 'ok' | 'ignored' | 'invalid' {
      if (!isRecord(payload) || typeof payload.event !== 'string') return 'invalid';
      if (!WATCH_EVENTS.has(payload.event)) return 'ignored';
      const item = isRecord(payload.Metadata) ? payload.Metadata : undefined;
      const ratingKey = key(item?.type === 'episode' ? item.grandparentRatingKey : item?.type === 'movie' ? item.ratingKey : undefined);
      if (ratingKey === null || !enabled()) return 'ignored';
      relist(ratingKey);
      return 'ok';
    },

    /**
     * Keeps this server's webhook on the owner's plex.tv list, replacing an older one of ours at the same address (a new
     * secret); webhooks other apps added stay. False while the address or secret is unsaved, or Plex is off.
     */
    async ensureWebhook() {
      const url = webhookUrl();
      if (url === undefined || !enabled()) return false;
      const ours = url.slice(0, url.lastIndexOf('/') + 1);
      const listed = await plex.webhooks();
      const mine = listed.filter((entry) => entry.startsWith(ours));
      if (mine.length !== 1 || mine[0] !== url) await plex.setWebhooks([...listed.filter((entry) => !entry.startsWith(ours)), url]);
      return true;
    },

    /** Marks the matched Plex movie or show, every episode of a show, played or unplayed. */
    markWatched(title: { service: 'sonarr'; record: Series } | { service: 'radarr'; record: Movie }, watched: boolean) {
      return act(title, async (_found, _item, ratingKey) => {
        await plex.markWatched(ratingKey, watched);
        return true;
      });
    },

    /** Marks the one matched Plex episode played or unplayed. Not found when Plex holds no item for it. */
    markEpisodeWatched(show: Series, episode: Episode, watched: boolean) {
      return act({ service: 'sonarr', record: show }, async (found, _item, showKey) => {
        const item = episodeItem(found, showKey, episode);
        const ratingKey = item === undefined ? null : key(item.ratingKey);
        if (ratingKey === null) return false;
        await plex.markWatched(ratingKey, watched);
        return true;
      });
    },

    /**
     * Takes the title off Plex's Continue Watching: the movie, or each of the show's episodes listed there. Not found
     * when the title is not in the row, so nothing is written.
     */
    removeFromContinueWatching(title: { service: 'sonarr'; record: Series } | { service: 'radarr'; record: Movie }) {
      return act(title, async (found, _item, ratingKey) => {
        const listed = found.continueWatching.flatMap((entry) => {
          const owner = title.service === 'sonarr'
            ? (entry.type === 'episode' ? key(entry.grandparentRatingKey) : null)
            : (entry.type === 'movie' ? key(entry.ratingKey) : null);
          const entryKey = key(entry.ratingKey);
          return owner === ratingKey && entryKey !== null ? [entryKey] : [];
        });
        if (listed.length === 0) return false;
        await plex.removeFromContinueWatching(listed);
        return true;
      });
    },

    /** The owner's video playlists, in Plex's order. Read from Plex each time; never throws. */
    async playlists(): Promise<{ kind: 'ok'; playlists: Playlist[] } | Off> {
      if (!enabled()) return { kind: 'off' };
      try {
        return { kind: 'ok', playlists: (await plex.playlists()).flatMap((item) => {
          const id = key(item.ratingKey);
          return id === null || typeof item.title !== 'string'
            ? []
            : [{ id, title: item.title, smart: item.smart === true || item.smart === 1, itemCount: num(item.leafCount) ?? 0 }];
        }) };
      } catch {
        return { kind: 'unavailable' };
      }
    },

    /**
     * One playlist's items that are library titles, in playlist order; an episode names its show and its number. Null when
     * Plex has no such playlist.
     */
    async playlist(id: string, records: Array<{ service: Service; record: Series | Movie }>): Promise<{ kind: 'ok'; title: string; items: PlaylistItem[] } | null | Off> {
      const found = await start();
      if (isOff(found)) return found;
      let listed: { title: string; items: Item[] } | null;
      try {
        listed = await plex.playlistItems(id);
      } catch {
        return { kind: 'unavailable' };
      }
      if (listed === null) return null;
      const { movies, shows } = libraryKeys(found, records);
      return { kind: 'ok', title: listed.title, items: listed.items.flatMap((item): PlaylistItem[] => {
        if (item.type === 'movie') {
          const movie = movies.get(key(item.ratingKey) ?? '');
          return movie === undefined ? [] : [{ service: 'radarr', id: movie, episode: null }];
        }
        const show = item.type === 'episode' ? shows.get(key(item.grandparentRatingKey) ?? '') : undefined;
        const season = num(item.parentIndex);
        const number = num(item.index);
        return show === undefined || season === null || number === null
          ? []
          : [{ service: 'sonarr', id: show, episode: { seasonNumber: season, episodeNumber: number, title: typeof item.title === 'string' ? item.title : null } }];
      }) };
    },

    async forLibrary(records: Array<{ service: Service; record: Series | Movie }>): Promise<{ watch: LibraryWatch; byTitle: Map<string, TitleWatch> }> {
      const byTitle = new Map<string, TitleWatch>();
      const found = await start();
      if (isOff(found)) return { watch: found, byTitle };
      const movies = new Map<string, number>();
      const shows = new Map<string, number>();
      for (const { service, record } of records) {
        if (record.id === null) continue;
        const item = service === 'sonarr' ? matchShow(found, record as Series) : matchMovie(found, record as Movie);
        const ratingKey = item === undefined ? null : key(item.ratingKey);
        if (item === undefined || ratingKey === null) continue;
        if (service === 'sonarr') {
          shows.set(ratingKey, record.id);
          byTitle.set(`sonarr:${record.id}`, {
            kind: 'show',
            ratingKey,
            leafCount: num(item.leafCount) ?? 0,
            viewedLeafCount: num(item.viewedLeafCount) ?? 0,
            lastViewedAt: num(item.lastViewedAt),
          });
        } else {
          movies.set(ratingKey, record.id);
          byTitle.set(`radarr:${record.id}`, { kind: 'movie', ratingKey, ...progress(item), viewCount: num(item.viewCount) ?? 0 });
        }
      }
      const continueWatching = found.continueWatching.flatMap((item): ContinueWatchingItem[] => {
        const episode = item.type === 'episode';
        const id = episode ? shows.get(key(item.grandparentRatingKey) ?? '') : movies.get(key(item.ratingKey) ?? '');
        if (id === undefined) return [];
        const season = num(item.parentIndex);
        const number = num(item.index);
        return [{
          service: episode ? 'sonarr' : 'radarr',
          id,
          ...progress(item),
          episode: episode && season !== null && number !== null
            ? { seasonNumber: season, episodeNumber: number, title: typeof item.title === 'string' ? item.title : null }
            : null,
        }];
      });
      const newest = (entries: RecentlyAddedItem[]) => entries.sort((a, b) => b.addedAt - a.addedAt).slice(0, RECENT_LIMIT);
      const recentlyAddedTv = newest([...shows].flatMap(([ratingKey, id]) => {
        const addedAt = found.showAddedAt.get(ratingKey);
        return addedAt === undefined ? [] : [{ service: 'sonarr' as const, id, addedAt }];
      }));
      const recentlyAddedFilms = newest(found.movies.flatMap((item) => {
        const id = movies.get(key(item.ratingKey) ?? '');
        const addedAt = num(item.addedAt);
        return id === undefined || addedAt === null ? [] : [{ service: 'radarr' as const, id, addedAt }];
      }));
      return { watch: { kind: 'ok', machineIdentifier: found.machineIdentifier, continueWatching, recentlyAddedTv, recentlyAddedFilms }, byTitle };
    },

    async forSeries(record: Series, episodes: Episode[]): Promise<SeriesWatch> {
      const found = await start();
      if (isOff(found)) return found;
      const show = matchShow(found, record);
      const showKey = show === undefined ? null : key(show.ratingKey);
      if (show === undefined || showKey === null) return null;
      const next = await capped(plex.onDeck(showKey).catch(() => undefined));
      const nextSeason = next === undefined ? null : num(next.parentIndex);
      const nextEpisode = next === undefined ? null : num(next.index);
      return {
        kind: 'ok',
        machineIdentifier: found.machineIdentifier,
        ratingKey: showKey,
        leafCount: num(show.leafCount) ?? 0,
        viewedLeafCount: num(show.viewedLeafCount) ?? 0,
        nextEpisode: nextSeason === null || nextEpisode === null ? null : { seasonNumber: nextSeason, episodeNumber: nextEpisode },
        episodes: Object.fromEntries(episodes.flatMap((episode) => {
          const item = episodeItem(found, showKey, episode);
          const value = item === undefined ? null : playable(item);
          return value === null ? [] : [[String(episode.id), value]];
        })),
      };
    },

    async forMovie(record: Movie): Promise<MovieWatch> {
      const found = await start();
      if (isOff(found)) return found;
      const item = matchMovie(found, record);
      const value = item === undefined ? null : playable(item);
      return value === null ? null : { kind: 'ok', machineIdentifier: found.machineIdentifier, ...value };
    },
  };
};
