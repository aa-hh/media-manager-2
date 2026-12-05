import type { DatabaseSync } from 'node:sqlite';
import { Hono } from 'hono';
import type { TmdbChips } from './library.js';
import type { Result } from './services/arr/result.js';
import type { createTmdb, TmdbDetails, TmdbMediaType } from './services/tmdb.js';
import type { Title, TitleStore } from './titleStore.js';
import { libraryIdsByTmdbId } from './titles.js';

const PART = 'tmdbDetails';
const MAX_AGE_MS = 7 * 24 * 60 * 60_000;
const MAX_CAST = 10;
const MAX_SIMILAR = 20;
// The title page waits this long for TMDB's genre and keyword ids before showing its chips as plain labels.
const CHIPS_WAIT_MS = 1500;
// How long a logo answer that could not be saved is trusted: a show TMDB knows no TVDB id for, or a failed load.
const UNSAVED_LOGO_MS = 60 * 60_000;
const FAILED_LOGO_MS = 5 * 60_000;

type Tmdb = Pick<ReturnType<typeof createTmdb>, 'details' | 'tvAiring' | 'collection'>;

export type SimilarTitle = {
  tmdbId: number;
  type: TmdbMediaType;
  title: string;
  year: number | null;
  posterUrl: string | null;
  libraryId: number | null;
};
// Movies get similar titles only: their cast and keywords come from Radarr.
export type TmdbTitleData =
  | { cast: Array<{ name: string; character: string | null; photoUrl: string | null }>; keywords: string[]; similar: SimilarTitle[] }
  | { similar: SimilarTitle[] };

const posterUrl = (path: string | null | undefined) => (typeof path === 'string' && path !== '' ? `/api/images/tmdb/w342/${path.replace(/^\//, '')}` : null);
const photoUrl = (path: string | null | undefined) => (typeof path === 'string' && path !== '' ? `/api/images/tmdb/w185/${path.replace(/^\//, '')}` : null);
const yearOf = (date: string | null | undefined) => {
  const year = typeof date === 'string' ? Number.parseInt(date.slice(0, 4), 10) : Number.NaN;
  return Number.isNaN(year) ? null : year;
};

export const createTmdbTitles = (options: { database: DatabaseSync; tmdb: Tmdb; store: TitleStore }) => {
  const { database, tmdb, store } = options;
  const titleOf = (type: TmdbMediaType, tmdbId: number, tvdbId: number | null | undefined): Title | undefined => {
    if (type === 'movie') return { type, tmdbId };
    return typeof tvdbId === 'number' ? { type, tvdbId, tmdbId } : undefined;
  };

  // First loads of titles with no saved copy, so two callers of one title share one TMDB request.
  const firstLoads = new Map<string, Promise<Result<Partial<TmdbDetails>>>>();
  // Logos of titles whose last load saved nothing, so the TV Home hero batch can answer them without asking TMDB again.
  const unsavedLogos = new Map<string, { logoPath: string | null; until: number }>();
  const unsavedLogo = (type: TmdbMediaType, tmdbId: number) => {
    const entry = unsavedLogos.get(`${type}:${tmdbId}`);
    return entry !== undefined && store.now() < entry.until ? entry : undefined;
  };

  // A saved copy is served at once; a stale one is refetched in the background for the next request.
  const details = async (type: TmdbMediaType, tmdbId: number): Promise<Result<Partial<TmdbDetails>>> => {
    const load = () => tmdb.details(type, tmdbId);
    // Both arms match: the ternary only narrows the type for TitleRef.
    const saved = store.get<Partial<TmdbDetails>>(type === 'movie' ? { type, tmdbId } : { type, tmdbId }, PART);
    if (saved !== undefined) {
      const title = titleOf(type, tmdbId, saved.value.tvdbId);
      // A copy saved before logos or backdrop lists were read lacks that key, so it is refetched like a stale one.
      if (title !== undefined && (store.now() - saved.fetchedAt >= MAX_AGE_MS || !('logoPath' in saved.value) || !('backdropPaths' in saved.value))) {
        void store.fetch(title, PART, 0, load).catch(() => undefined);
      }
      return { kind: 'ok', value: saved.value };
    }
    const key = `${type}:${tmdbId}`;
    const running = firstLoads.get(key);
    if (running !== undefined) return running;
    const loading = (async (): Promise<Result<Partial<TmdbDetails>>> => {
      const result = await load();
      if (result.kind !== 'ok') {
        unsavedLogos.set(key, { logoPath: null, until: store.now() + FAILED_LOGO_MS });
        return result;
      }
      // razor: a show TMDB knows no TVDB id for cannot be saved, so it is fetched on every visit; only its logo is kept, in memory.
      const title = titleOf(type, tmdbId, result.value.tvdbId);
      if (title !== undefined) store.put(title, PART, result.value);
      else unsavedLogos.set(key, { logoPath: result.value.logoPath ?? null, until: store.now() + UNSAVED_LOGO_MS });
      return result;
    })().finally(() => firstLoads.delete(key));
    firstLoads.set(key, loading);
    return loading;
  };

  return {
    async title(type: TmdbMediaType, tmdbId: number): Promise<TmdbTitleData> {
      const result = await details(type, tmdbId);
      const found = result.kind === 'ok' ? result.value : undefined;
      const picks = (found?.recommendations ?? []).filter((item) => item.title !== null).slice(0, MAX_SIMILAR);
      const owned = {
        movie: libraryIdsByTmdbId(database, 'radarr', picks.filter((item) => (item.mediaType ?? type) === 'movie').map((item) => item.id)),
        tv: libraryIdsByTmdbId(database, 'sonarr', picks.filter((item) => (item.mediaType ?? type) === 'tv').map((item) => item.id)),
      };
      const similar = picks.map((item): SimilarTitle => {
        const itemType = item.mediaType ?? type;
        return {
          tmdbId: item.id,
          type: itemType,
          title: item.title as string,
          year: yearOf(item.date),
          posterUrl: posterUrl(item.posterPath),
          libraryId: owned[itemType].get(item.id) ?? null,
        };
      });
      if (type === 'movie') return { similar };
      return {
        cast: (found?.cast ?? []).slice(0, MAX_CAST).map(({ name, character, profilePath }) => ({ name, character, photoUrl: photoUrl(profilePath) })),
        keywords: (found?.keywords ?? []).map((keyword) => keyword.name),
        similar,
      };
    },

    // A saved copy answers at once; a first load past the wait still finishes and is saved for the next visit.
    async chips(type: TmdbMediaType, tmdbId: number): Promise<TmdbChips> {
      let timer: NodeJS.Timeout | undefined;
      const wait = new Promise<undefined>((resolve) => {
        timer = setTimeout(() => resolve(undefined), CHIPS_WAIT_MS);
      });
      const result = await Promise.race([details(type, tmdbId).catch(() => undefined), wait]);
      clearTimeout(timer);
      return result?.kind === 'ok' ? { genres: result.value.genres ?? [], keywords: result.value.keywords ?? [] } : null;
    },

    // A TMDB failure is passed on so it is not mistaken for a show TMDB has no TVDB id for.
    async tvdbIdOf(tmdbId: number): Promise<Result<number | null>> {
      const found = await details('tv', tmdbId);
      if (found.kind !== 'ok') return found;
      return { kind: 'ok', value: typeof found.value.tvdbId === 'number' ? found.value.tvdbId : null };
    },

    // A title with no saved details gets null now (the page keeps the fanart) and the load runs in the background, so waiting on TMDB never holds the page.
    async backdropPath(type: TmdbMediaType, tmdbId: number): Promise<string | null> {
      const saved = store.get<Partial<TmdbDetails>>(type === 'movie' ? { type, tmdbId } : { type, tmdbId }, PART);
      void details(type, tmdbId).catch(() => undefined);
      return saved?.value.backdropPath ?? null;
    },

    // Same as backdropPath, for the title logo. With no saved copy, a logo remembered from an unsaved load answers and
    // starts no load until it expires.
    async logoPath(type: TmdbMediaType, tmdbId: number): Promise<string | null> {
      const saved = store.get<Partial<TmdbDetails>>(type === 'movie' ? { type, tmdbId } : { type, tmdbId }, PART);
      const remembered = saved === undefined ? unsavedLogo(type, tmdbId) : undefined;
      if (remembered !== undefined) return remembered.logoPath;
      void details(type, tmdbId).catch(() => undefined);
      return saved?.value.logoPath ?? null;
    },

    // True when saved details were read with logos, or an unsaved load's logo is still remembered, so a null logoPath
    // means there is none for now. Starts no load.
    logoKnown(type: TmdbMediaType, tmdbId: number): boolean {
      const saved = store.get<Partial<TmdbDetails>>(type === 'movie' ? { type, tmdbId } : { type, tmdbId }, PART);
      return (saved !== undefined && 'logoPath' in saved.value) || unsavedLogo(type, tmdbId) !== undefined;
    },

    // Waits for TMDB: the TV asks for it only when the hero batch had no answer for a Trakt card.
    async logo(type: TmdbMediaType, tmdbId: number): Promise<{ logoUrl: string | null }> {
      const result = await details(type, tmdbId).catch(() => undefined);
      const path = result?.kind === 'ok' ? result.value.logoPath : null;
      return { logoUrl: path === null || path === undefined ? null : `/api/images/tmdb/w500/${path.replace(/^\//, '')}` };
    },

    // The show's saved TMDB backdrops at once, and the load starts in the background when none is saved; a copy saved before they were kept answers empty.
    async backdropPaths(tmdbId: number): Promise<string[]> {
      const saved = store.get<Partial<TmdbDetails>>({ type: 'tv', tmdbId }, PART);
      void details('tv', tmdbId).catch(() => undefined);
      return saved?.value.backdropPaths ?? [];
    },

    async airing(tmdbId: number): Promise<{ seasons: Array<{ seasonNumber: number; aired: number }> | null; nextAirDate: string | null }> {
      const result = await tmdb.tvAiring(tmdbId);
      return result.kind === 'ok' ? result.value : { seasons: null, nextAirDate: null };
    },

    async collectionSize(collectionTmdbId: number): Promise<{ collection: { films: number; allReleased: boolean } | null }> {
      const result = await tmdb.collection(collectionTmdbId);
      return { collection: result.kind === 'ok' ? result.value : null };
    },
  };
};

export type TmdbTitles = ReturnType<typeof createTmdbTitles>;

// TMDB being unset or down leaves the sections empty with a 200, so the Sonarr or Radarr page is unaffected.
export const createTmdbTitleRoutes = (titles: TmdbTitles) => {
  const routes = new Hono();
  const idOf = (raw: string) => (/^[1-9]\d{0,9}$/.test(raw) ? Number(raw) : null);
  // Registered before the generic route below, which would otherwise match these paths.
  routes.get('/tmdb/tv/:tmdbId/airing', async (context) => {
    const tmdbId = idOf(context.req.param('tmdbId'));
    if (tmdbId === null) return context.json({ error: 'invalid_request' }, 400);
    return context.json(await titles.airing(tmdbId));
  });
  routes.get('/tmdb/collection/:collectionTmdbId', async (context) => {
    const collectionTmdbId = idOf(context.req.param('collectionTmdbId'));
    if (collectionTmdbId === null) return context.json({ error: 'invalid_request' }, 400);
    return context.json(await titles.collectionSize(collectionTmdbId));
  });
  routes.get('/tmdb/:type/:tmdbId/logo', async (context) => {
    const type = context.req.param('type');
    const tmdbId = idOf(context.req.param('tmdbId'));
    if ((type !== 'movie' && type !== 'tv') || tmdbId === null) return context.json({ error: 'invalid_request' }, 400);
    return context.json(await titles.logo(type, tmdbId));
  });
  routes.get('/tmdb/:type/:tmdbId', async (context) => {
    const type = context.req.param('type');
    const tmdbId = idOf(context.req.param('tmdbId'));
    if ((type !== 'movie' && type !== 'tv') || tmdbId === null) return context.json({ error: 'invalid_request' }, 400);
    return context.json(await titles.title(type, tmdbId));
  });
  return routes;
};
