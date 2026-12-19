import type { DatabaseSync } from 'node:sqlite';
import { classify, isRecord, notConfigured, type Result, unreachable } from './arr/result.js';
import { type ConnectionStatus, readSetting, requestWithTimeout, type ServiceOptions } from './connection.js';

const BASE_URL = 'https://api.themoviedb.org/3';
const LABEL = 'TMDB';
const LIST_TTL_MS = 5 * 60_000;
const REFERENCE_TTL_MS = 24 * 60 * 60_000;
// TMDB allows about 50 requests a second per address; a cold Discover load asks for a few hundred summaries at once.
const MAX_IN_FLIGHT = 20;
const MAX_BACKDROPS = 20;
const DEFAULT_RETRY_AFTER_SECONDS = 2;
const MAX_RETRY_AFTER_SECONDS = 10;

export type TmdbMediaType = 'movie' | 'tv';
export type TmdbDiscoverParams = Partial<Record<
  | 'page' | 'sort_by' | 'with_genres' | 'without_genres' | 'with_keywords' | 'without_keywords'
  | 'with_watch_providers' | 'watch_region' | 'with_watch_monetization_types' | 'with_original_language'
  | 'primary_release_date.gte' | 'primary_release_date.lte' | 'first_air_date.gte' | 'first_air_date.lte'
  | 'vote_average.gte' | 'vote_count.gte' | 'with_runtime.gte' | 'with_runtime.lte' | 'include_adult',
  string | number | boolean
>>;
export type TmdbListItem = {
  id: number;
  mediaType: TmdbMediaType | null;
  title: string | null;
  overview: string | null;
  posterPath: string | null;
  backdropPath: string | null;
  date: string | null;
  voteAverage: number | null;
  genreIds: number[];
  popularity: number | null;
};
export type TmdbPage = { page: number; totalPages: number; totalResults: number; results: TmdbListItem[] };
export type TmdbSearchItem = {
  id: number;
  mediaType: TmdbMediaType;
  title: string;
  originalTitle: string | null;
  overview: string | null;
  posterPath: string | null;
  date: string | null;
  popularity: number | null;
  voteCount: number | null;
  voteAverage: number | null;
};
export type TmdbSearchPage = { totalPages: number; results: TmdbSearchItem[] };
export type TmdbGenre = { id: number; name: string };
export type TmdbRegion = { code: string; name: string };
export type TmdbProvider = { id: number; name: string; logoPath: string | null };
export type TmdbCastMember = { id: number; name: string; character: string | null; profilePath: string | null };
export type TmdbDetails = {
  id: number;
  mediaType: TmdbMediaType;
  tvdbId: number | null;
  title: string | null;
  overview: string | null;
  tagline: string | null;
  posterPath: string | null;
  backdropPath: string | null;
  logoPath: string | null;
  backdropPaths: string[];
  date: string | null;
  runtime: number | null;
  status: string | null;
  voteAverage: number | null;
  genres: TmdbGenre[];
  keywords: TmdbGenre[];
  recommendations: TmdbListItem[];
  cast: TmdbCastMember[];
};

const text = (value: unknown) => (typeof value === 'string' && value !== '' ? value : null);
const number = (value: unknown) => (typeof value === 'number' && Number.isFinite(value) ? value : null);
const records = (value: unknown) => (Array.isArray(value) ? value.filter(isRecord) : []);
const named = (value: unknown): TmdbGenre[] => records(value).flatMap((item) => {
  const id = number(item.id);
  const name = text(item.name);
  return id === null || name === null ? [] : [{ id, name }];
});

// Movies carry title and release_date, shows name and first_air_date; trending mixes both and marks each.
const listItem = (item: Record<string, unknown>, fallback: TmdbMediaType | null): TmdbListItem | undefined => {
  const id = number(item.id);
  if (id === null) return undefined;
  const mediaType = item.media_type === 'movie' || item.media_type === 'tv' ? item.media_type : fallback;
  return {
    id,
    mediaType,
    title: text(item.title) ?? text(item.name),
    overview: text(item.overview),
    posterPath: text(item.poster_path),
    backdropPath: text(item.backdrop_path),
    date: text(item.release_date) ?? text(item.first_air_date),
    voteAverage: number(item.vote_average),
    genreIds: Array.isArray(item.genre_ids) ? item.genre_ids.filter((genre): genre is number => typeof genre === 'number') : [],
    popularity: number(item.popularity),
  };
};
const listItems = (value: unknown, fallback: TmdbMediaType | null) => records(value).flatMap((item) => listItem(item, fallback) ?? []);

// An item's own media_type wins over the list's type, so a person in a mixed list is dropped rather than read as a title.
const searchItem = (item: Record<string, unknown>, fallback: TmdbMediaType | null): TmdbSearchItem[] => {
  const id = number(item.id);
  const mediaType = item.media_type ?? fallback;
  const title = text(item.title) ?? text(item.name);
  if (id === null || title === null || (mediaType !== 'movie' && mediaType !== 'tv')) return [];
  return [{
    id,
    mediaType,
    title,
    originalTitle: text(item.original_title) ?? text(item.original_name),
    overview: text(item.overview),
    posterPath: text(item.poster_path),
    date: text(item.release_date) ?? text(item.first_air_date),
    popularity: number(item.popularity),
    voteCount: number(item.vote_count),
    voteAverage: number(item.vote_average),
  }];
};

const searchPage = (body: unknown, fallback: TmdbMediaType | null): TmdbSearchPage => {
  const root = isRecord(body) ? body : {};
  return { totalPages: number(root.total_pages) ?? 0, results: records(root.results).flatMap((item) => searchItem(item, fallback)) };
};

const page = (body: unknown, fallback: TmdbMediaType | null): TmdbPage => {
  const root = isRecord(body) ? body : {};
  return {
    page: number(root.page) ?? 1,
    totalPages: number(root.total_pages) ?? 0,
    totalResults: number(root.total_results) ?? 0,
    results: listItems(root.results, fallback),
  };
};

// TV keywords sit under keywords.results and its cast under aggregate_credits with a list of roles.
// A show's TVDB id comes from external_ids: the title store saves shows under it.
const parseDetails = (body: unknown, mediaType: TmdbMediaType): TmdbDetails | undefined => {
  if (!isRecord(body)) return undefined;
  const id = number(body.id);
  if (id === null) return undefined;
  const keywords = isRecord(body.keywords) ? body.keywords : {};
  const recommendations = isRecord(body.recommendations) ? body.recommendations : {};
  const creditsBody = mediaType === 'movie' ? body.credits : body.aggregate_credits;
  const credits = isRecord(creditsBody) ? creditsBody : {};
  const episodeRuntimes = Array.isArray(body.episode_run_time) ? body.episode_run_time : [];
  const externalIds = isRecord(body.external_ids) ? body.external_ids : {};
  // The logo is the first PNG in English, else the first PNG with no language.
  const logos = records(isRecord(body.images) ? body.images.logos : undefined).filter((logo) => text(logo.file_path)?.endsWith('.png'));
  const logo = logos.find((entry) => entry.iso_639_1 === 'en') ?? logos.find((entry) => entry.iso_639_1 === null || entry.iso_639_1 === undefined);
  return {
    id,
    mediaType,
    tvdbId: number(externalIds.tvdb_id),
    title: text(body.title) ?? text(body.name),
    overview: text(body.overview),
    tagline: text(body.tagline),
    posterPath: text(body.poster_path),
    backdropPath: text(body.backdrop_path),
    logoPath: text(logo?.file_path),
    // A show's pictures with no language text on them, in TMDB's order; films keep their one backdrop.
    backdropPaths: mediaType === 'movie' ? [] : records(isRecord(body.images) ? body.images.backdrops : undefined).filter((image) => image.iso_639_1 === null || image.iso_639_1 === undefined).flatMap((image) => text(image.file_path) ?? []).slice(0, MAX_BACKDROPS),
    date: text(body.release_date) ?? text(body.first_air_date),
    runtime: number(body.runtime) ?? number(episodeRuntimes[0]),
    status: text(body.status),
    voteAverage: number(body.vote_average),
    genres: named(body.genres),
    keywords: named(mediaType === 'movie' ? keywords.keywords : keywords.results),
    recommendations: listItems(recommendations.results, mediaType),
    cast: records(credits.cast).flatMap((member) => {
      const memberId = number(member.id);
      const name = text(member.name);
      if (memberId === null || name === null) return [];
      const character = text(member.character) ?? text(records(member.roles)[0]?.character);
      return [{ id: memberId, name, character, profilePath: text(member.profile_path) }];
    }),
  };
};

export const createTmdb = (database: DatabaseSync, options: ServiceOptions & { now?: () => number } = {}) => {
  const fetchImpl = options.fetch ?? globalThis.fetch;
  const now = options.now ?? Date.now;
  // razor: an unbounded in-memory map; discover pages, tvAiring (one key per show id), collection (one key per collection id) and keyword (one key per keyword id) are the growing keys, add eviction if memory shows it.
  const cache = new Map<string, { expiresAt: number; value: unknown }>();

  const apiKey = () => readSetting(database, 'credentials', 'tmdb.apiKey');

  // At most MAX_IN_FLIGHT requests at once; a finished request hands its place straight to the next one waiting.
  let active = 0;
  const waiting: Array<() => void> = [];
  const acquire = () => {
    if (active < MAX_IN_FLIGHT) {
      active += 1;
      return Promise.resolve();
    }
    return new Promise<void>((resolve) => waiting.push(resolve));
  };
  const release = () => {
    const next = waiting.shift();
    if (next === undefined) active -= 1;
    else next();
  };
  const send = async (url: string): Promise<{ status: number; retryAfter: string | null; body: unknown } | undefined> => {
    await acquire();
    try {
      const response = await requestWithTimeout(fetchImpl, url, { headers: { Accept: 'application/json' } });
      const body: unknown = await response.json().catch(() => undefined);
      return { status: response.status, retryAfter: response.headers.get('Retry-After'), body };
    } catch {
      return undefined;
    } finally {
      release();
    }
  };

  // The key goes only into the request URL; no message or cache key carries that URL.
  // A 429 waits for TMDB's Retry-After and tries once more.
  const get = async (operation: string, path: string, query: Record<string, string | number | boolean> = {}): Promise<Result<unknown>> => {
    const key = apiKey();
    if (key === undefined) return notConfigured(LABEL, operation);
    const url = new URL(BASE_URL + path);
    for (const [name, value] of Object.entries(query)) url.searchParams.set(name, String(value));
    url.searchParams.set('api_key', key);
    let answer = await send(url.href);
    if (answer?.status === 429) {
      const seconds = Number.parseInt(answer.retryAfter ?? '', 10);
      // A long Retry-After would hold a row build, so the wait is capped.
      await new Promise((resolve) => setTimeout(resolve, (seconds >= 0 ? Math.min(seconds, MAX_RETRY_AFTER_SECONDS) : DEFAULT_RETRY_AFTER_SECONDS) * 1000));
      answer = await send(url.href);
    }
    if (answer === undefined) return unreachable(LABEL, operation);
    const { status, body } = answer;
    const result = classify(LABEL, operation, { status, body });
    return result.kind === 'ok' ? { kind: 'ok', value: result.value.body } : result;
  };

  const cached = async <T>(
    ttlMs: number,
    operation: string,
    path: string,
    query: Record<string, string | number | boolean>,
    parse: (body: unknown) => T,
  ): Promise<Result<T>> => {
    const cacheKey = `${path}?${new URLSearchParams(Object.entries(query).map(([name, value]): [string, string] => [name, String(value)])).toString()}`;
    const hit = cache.get(cacheKey);
    if (hit !== undefined && hit.expiresAt > now()) return { kind: 'ok', value: hit.value as T };
    const result = await get(operation, path, query);
    if (result.kind !== 'ok') return result;
    const value = parse(result.value);
    cache.set(cacheKey, { expiresAt: now() + ttlMs, value });
    return { kind: 'ok', value };
  };

  const definedParams = (params: TmdbDiscoverParams) => Object.fromEntries(
    Object.entries(params).filter((entry): entry is [string, string | number | boolean] => entry[1] !== undefined),
  );

  const discover = (mediaType: TmdbMediaType, params: TmdbDiscoverParams = {}) => cached(
    LIST_TTL_MS, `the ${mediaType} discover list`, `/discover/${mediaType}`, definedParams(params), (body) => page(body, mediaType),
  );

  const trending = (mediaType: TmdbMediaType | 'all', window: 'day' | 'week', pageNumber = 1) => cached(
    LIST_TTL_MS, 'the trending list', `/trending/${mediaType}/${window}`, { page: pageNumber },
    (body) => page(body, mediaType === 'all' ? null : mediaType),
  );

  const genres = (mediaType: TmdbMediaType) => cached(
    REFERENCE_TTL_MS, 'the genre list', `/genre/${mediaType}/list`, {}, (body) => named(isRecord(body) ? body.genres : undefined),
  );

  // A keyword's id and name, or null when TMDB's reply names none.
  const keyword = (id: number) => cached(REFERENCE_TTL_MS, 'the keyword', `/keyword/${id}`, {}, (body) => named([body])[0] ?? null);

  const regions = () => cached(REFERENCE_TTL_MS, 'the region list', '/watch/providers/regions', {}, (body) => (
    records(isRecord(body) ? body.results : undefined).flatMap((region) => {
      const code = text(region.iso_3166_1);
      const name = text(region.english_name);
      return code === null || name === null ? [] : [{ code, name }];
    })
  ));

  const providers = (mediaType: TmdbMediaType, region: string) => cached(
    REFERENCE_TTL_MS, 'the streaming service list', `/watch/providers/${mediaType}`, { watch_region: region }, (body) => (
      records(isRecord(body) ? body.results : undefined).flatMap((provider) => {
        const id = number(provider.provider_id);
        const name = text(provider.provider_name);
        return id === null || name === null ? [] : [{ id, name, logoPath: text(provider.logo_path) }];
      })
    ),
  );

  // Not cached here: title details are saved in the title store.
  const details = async (mediaType: TmdbMediaType, id: number): Promise<Result<TmdbDetails>> => {
    const operation = `the ${mediaType === 'movie' ? 'movie' : 'show'} details`;
    const append = mediaType === 'movie' ? 'keywords,recommendations,credits,images' : 'keywords,recommendations,aggregate_credits,external_ids,images';
    const result = await get(operation, `/${mediaType}/${id}`, { append_to_response: append, include_image_language: 'en,null' });
    if (result.kind !== 'ok') return result;
    const parsed = parseDetails(result.value, mediaType);
    return parsed === undefined ? { kind: 'refused', status: null, message: `${LABEL} sent no usable ${operation}.` } : { kind: 'ok', value: parsed };
  };

  // Not cached here either: the title store keeps summaries and availability.
  // A single title's reply names its genres as { id, name } instead of a list's genre_ids.
  const summary = async (mediaType: TmdbMediaType, id: number): Promise<Result<TmdbListItem>> => {
    const operation = `the ${mediaType === 'movie' ? 'movie' : 'show'} summary`;
    const result = await get(operation, `/${mediaType}/${id}`);
    if (result.kind !== 'ok') return result;
    const body = isRecord(result.value) ? result.value : {};
    const parsed = listItem(body, mediaType);
    return parsed === undefined
      ? { kind: 'refused', status: null, message: `${LABEL} sent no usable ${operation}.` }
      : { kind: 'ok', value: { ...parsed, genreIds: named(body.genres).map((genre) => genre.id) } };
  };

  // Flatrate provider ids by country code; rent, buy, free and ads entries are not streaming subscriptions.
  const watchProviders = async (mediaType: TmdbMediaType, id: number): Promise<Result<Record<string, number[]>>> => {
    const result = await get(`the ${mediaType === 'movie' ? 'movie' : 'show'} streaming availability`, `/${mediaType}/${id}/watch/providers`);
    if (result.kind !== 'ok') return result;
    const countries = isRecord(result.value) && isRecord(result.value.results) ? result.value.results : {};
    return { kind: 'ok', value: Object.fromEntries(Object.entries(countries).flatMap(([country, entry]) => (
      isRecord(entry) ? [[country, records(entry.flatrate).flatMap((provider) => number(provider.provider_id) ?? [])]] : []
    ))) };
  };

  // Aired episodes per season and the next air date, for the add dialog's sentence.
  const tvAiring = async (id: number): Promise<Result<{ seasons: Array<{ seasonNumber: number; aired: number }>; nextAirDate: string | null }>> => {
    const show = await cached(LIST_TTL_MS, 'the show seasons', `/tv/${id}`, {}, (body) => {
      const record = isRecord(body) ? body : {};
      return {
        seasons: records(record.seasons).flatMap((season) => {
          const seasonNumber = number(season.season_number);
          return seasonNumber === null ? [] : [{ seasonNumber, episodeCount: number(season.episode_count) ?? 0 }];
        }),
        nextAirDate: isRecord(record.next_episode_to_air) ? text(record.next_episode_to_air.air_date) : null,
      };
    });
    if (show.kind !== 'ok') return show;
    const { seasons, nextAirDate } = show.value;
    if (seasons.length === 0) return { kind: 'ok', value: { seasons: [], nextAirDate } };
    // razor: TMDB appends at most 20 sub-requests, so only the 20 highest seasons get exact counts; the rest use episode_count.
    const appended = seasons.map((season) => season.seasonNumber).sort((first, second) => second - first).slice(0, 20);
    const today = new Date(now()).toISOString().slice(0, 10);
    const episodes = await cached(
      LIST_TTL_MS, 'the show episodes', `/tv/${id}`, { append_to_response: appended.map((season) => `season/${season}`).join(',') },
      (body) => new Map(appended.flatMap((season) => {
        const part = isRecord(body) ? body[`season/${season}`] : undefined;
        if (!isRecord(part) || !Array.isArray(part.episodes)) return [];
        const aired = records(part.episodes).filter((episode) => {
          const date = text(episode.air_date);
          return date !== null && date <= today;
        }).length;
        return [[season, aired] as const];
      })),
    );
    if (episodes.kind !== 'ok') return episodes;
    return { kind: 'ok', value: {
      seasons: seasons
        .map((season) => ({ seasonNumber: season.seasonNumber, aired: episodes.value.get(season.seasonNumber) ?? season.episodeCount }))
        .sort((first, second) => first.seasonNumber - second.seasonNumber),
      nextAirDate,
    } };
  };

  // How many films a collection holds and whether every one has come out.
  const collection = (id: number) => cached(LIST_TTL_MS, 'the collection', `/collection/${id}`, {}, (body) => {
    const parts = records(isRecord(body) ? body.parts : undefined);
    const today = new Date(now()).toISOString().slice(0, 10);
    return {
      films: parts.length,
      allReleased: parts.length > 0 && parts.every((part) => {
        const date = text(part.release_date);
        return date !== null && date <= today;
      }),
    };
  });

  const configured = () => apiKey() !== undefined;

  // The next three skip the cache: a full copy reads about 10,000 pages, and typed text never repeats often enough to keep.
  const searchRead = async (operation: string, path: string, query: Record<string, string | number>, fallback: TmdbMediaType | null): Promise<Result<TmdbSearchPage>> => {
    const result = await get(operation, path, query);
    return result.kind === 'ok' ? { kind: 'ok', value: searchPage(result.value, fallback) } : result;
  };

  // One release year of the most-voted titles of one type.
  const popularPage = (mediaType: TmdbMediaType, year: number, minVotes: number, pageNumber: number) => searchRead(
    `the ${mediaType} popular titles`, `/discover/${mediaType}`,
    { sort_by: 'vote_count.desc', 'vote_count.gte': minVotes, page: pageNumber, [mediaType === 'movie' ? 'primary_release_year' : 'first_air_date_year']: year },
    mediaType,
  );

  const dailyPage = (list: 'trending' | 'upcoming', pageNumber: number) => (list === 'trending'
    ? searchRead('the trending list', '/trending/all/day', { page: pageNumber }, null)
    : searchRead('the upcoming list', '/movie/upcoming', { page: pageNumber }, 'movie'));

  const searchMulti = (query: string) => searchRead('the title search', '/search/multi', { query }, null);

  const check = async (): Promise<ConnectionStatus> => {
    const result = await get('the connection check', '/authentication');
    if (result.kind === 'not_configured' || result.kind === 'rejected') return { kind: result.kind };
    if (result.kind !== 'ok' || !isRecord(result.value) || result.value.success !== true) return { kind: 'unreachable' };
    return { kind: 'ok', version: '3' };
  };

  return {
    check, configured, discover, trending, genres, keyword, regions, providers, details, summary, watchProviders, tvAiring, collection,
    popularPage, dailyPage, searchMulti,
  };
};
