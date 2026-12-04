import type { DatabaseSync } from 'node:sqlite';
import { classify, isRecord, notConfigured, type Result, unreachable } from './arr/result.js';
import { type ConnectionStatus, readSetting, requestWithTimeout, type ServiceOptions } from './connection.js';

const LABEL = 'Trakt';
const BASE_URL = 'https://api.trakt.tv';
// A public list needs only the Client ID, so one movie of it proves the ID works. Trakt answers 403 to an unknown ID.
const CHECK_URL = `${BASE_URL}/movies/trending?limit=1`;
const DEFAULT_WAIT_SECONDS = 60;

export type TraktPeriod = 'daily' | 'weekly' | 'monthly' | 'all';
export type TraktFilters = { genres?: string[]; years?: [number, number]; ratings?: [number, number]; tmdbRatings?: [number, number]; languages?: string[]; countries?: string[]; runtimes?: [number, number]; certifications?: string[]; networkIds?: number[]; status?: string[] };
export type TraktListRequest =
  | { type: 'movie'; kind: 'trending' | 'popular' | 'anticipated' | 'played' | 'watched' | 'collected' | 'favorited' | 'boxoffice'; period?: TraktPeriod; filters?: TraktFilters; limit: number }
  | { type: 'tv'; kind: 'trending' | 'popular' | 'anticipated' | 'played' | 'watched' | 'collected' | 'favorited'; period?: TraktPeriod; filters?: TraktFilters; limit: number };
export type TraktTitle = { type: 'movie' | 'tv'; tmdbId: number | null; tvdbId: number | null; title: string | null; year: number | null; date: string | null; rating: number | null };
export type TraktGenre = { name: string; slug: string };

export type TraktDeviceCode = { deviceCode: string; userCode: string; verificationUrl: string; expiresIn: number; interval: number };
export type TraktTokens = { accessToken: string; refreshToken: string; expiresIn: number };
export type TraktDeviceToken = Result<TraktTokens> | { kind: 'pending' | 'slow_down' | 'expired' | 'denied' };
export type TraktWatchlistItem = { type: 'movie' | 'tv'; tmdbId: number | null; imdbId: string | null; tvdbId: number | null; title: string | null; year: number | null; listedAt: number | null };

const number = (value: unknown) => (typeof value === 'number' && Number.isFinite(value) ? value : null);
const range = ([low, high]: [number, number]) => (low === high ? `${low}` : `${low}-${high}`);
const parseTokens = (body: unknown): TraktTokens | undefined => {
  if (!isRecord(body)) return undefined;
  const { access_token: accessToken, refresh_token: refreshToken, expires_in: expiresIn } = body;
  if (typeof accessToken !== 'string' || accessToken === '' || typeof refreshToken !== 'string' || refreshToken === '') return undefined;
  return typeof expiresIn === 'number' && Number.isFinite(expiresIn) && expiresIn > 0 ? { accessToken, refreshToken, expiresIn } : undefined;
};
const periodKinds = new Set(['played', 'watched', 'collected', 'favorited']);

const filterQuery = (filters: TraktFilters): Array<[string, string]> => {
  const entries: Array<[string, string | undefined]> = [
    ['genres', filters.genres?.join(',')],
    ['years', filters.years && range(filters.years)],
    ['ratings', filters.ratings && range(filters.ratings)],
    ['tmdb_ratings', filters.tmdbRatings && range(filters.tmdbRatings)],
    ['languages', filters.languages?.join(',')],
    ['countries', filters.countries?.join(',')],
    ['runtimes', filters.runtimes && range(filters.runtimes)],
    ['certifications', filters.certifications?.join(',')],
    ['network_ids', filters.networkIds?.join(',')],
    ['status', filters.status?.join(',')],
  ];
  return entries.flatMap(([name, value]) => (value === undefined || value === '' ? [] : [[name, value] as [string, string]]));
};

// Most lists wrap each title as { movie } or { show }; /popular sends the title itself.
const parseTitles = (type: 'movie' | 'tv', body: unknown): TraktTitle[] => (
  (Array.isArray(body) ? body.filter(isRecord) : []).flatMap((entry) => {
    const wrapped = entry[type === 'movie' ? 'movie' : 'show'];
    const record = isRecord(wrapped) ? wrapped : isRecord(entry.ids) ? entry : undefined;
    if (record === undefined) return [];
    const ids = isRecord(record.ids) ? record.ids : {};
    const released = typeof record.released === 'string' ? record.released : record.first_aired;
    return [{
      type,
      tmdbId: number(ids.tmdb),
      tvdbId: number(ids.tvdb),
      title: typeof record.title === 'string' ? record.title : null,
      year: number(record.year),
      date: typeof released === 'string' ? released.slice(0, 10) : null,
      rating: number(record.rating),
    }];
  })
);

const parseGenres = (body: unknown): TraktGenre[] => (
  (Array.isArray(body) ? body.filter(isRecord) : []).flatMap((genre) => (
    typeof genre.name === 'string' && typeof genre.slug === 'string' ? [{ name: genre.name, slug: genre.slug }] : []
  ))
);

export const createTrakt = (database: DatabaseSync, options: ServiceOptions & { now?: () => number } = {}) => {
  const fetchImpl = options.fetch ?? globalThis.fetch;
  const now = options.now ?? Date.now;
  let pausedUntil = 0;

  const headers = (clientId: string, extra: Record<string, string> = {}) => (
    { Accept: 'application/json', ...extra, 'trakt-api-key': clientId, 'trakt-api-version': '2', 'User-Agent': 'media-manager-2' }
  );

  // The Client ID goes only into a request header; no status or error carries it.
  const check = async (): Promise<ConnectionStatus> => {
    const clientId = readSetting(database, 'credentials', 'trakt.clientId');
    if (clientId === undefined) return { kind: 'not_configured' };
    let response: Response;
    try {
      response = await requestWithTimeout(fetchImpl, CHECK_URL, { headers: headers(clientId) });
    } catch {
      return { kind: 'unreachable' };
    }
    if (response.status === 401 || response.status === 403) return { kind: 'rejected' };
    return response.ok ? { kind: 'ok', version: 'key accepted' } : { kind: 'unreachable' };
  };

  // After a 429, list, genres and fanart send nothing until the wait Trakt named has passed. check() is not paused.
  // With an access token a 401 stays refused with its status, so the caller can refresh the token; a 403 still means a bad Client ID.
  const get = async (operation: string, path: string, query: Array<[string, string]>, accessToken?: string): Promise<Result<unknown>> => {
    const clientId = readSetting(database, 'credentials', 'trakt.clientId');
    if (clientId === undefined) return notConfigured(LABEL, operation);
    if (now() < pausedUntil) {
      return { kind: 'refused', status: 429, message: `${LABEL} asked to wait before the next request, so ${operation} did not run.` };
    }
    const url = new URL(BASE_URL + path);
    for (const [name, value] of query) url.searchParams.set(name, value);
    let response: Response;
    let body: unknown;
    try {
      const signedIn: Record<string, string> = accessToken === undefined ? {} : { Authorization: `Bearer ${accessToken}` };
      response = await requestWithTimeout(fetchImpl, url.href, { headers: headers(clientId, { 'Content-Type': 'application/json', ...signedIn }) });
      body = await response.json().catch(() => undefined);
    } catch {
      return unreachable(LABEL, operation);
    }
    if (response.status === 429) {
      const seconds = Number.parseInt(response.headers.get('Retry-After') ?? '', 10);
      pausedUntil = now() + (seconds >= 0 ? seconds : DEFAULT_WAIT_SECONDS) * 1000;
    }
    if (accessToken !== undefined && response.status === 401) {
      return { kind: 'refused', status: 401, message: `${LABEL} refused the sign-in, so ${operation} did not run.` };
    }
    const result = classify(LABEL, operation, { status: response.status, body });
    return result.kind === 'ok' ? { kind: 'ok', value: result.value.body } : result;
  };

  // The three sign-in POSTs neither read nor set the 429 pause. Codes, tokens and the Client Secret go only into request bodies.
  const post = async (path: string, body: Record<string, string>): Promise<{ status: number; body: unknown } | undefined> => {
    try {
      const response = await requestWithTimeout(fetchImpl, BASE_URL + path, {
        method: 'POST',
        headers: headers(body.client_id, { 'Content-Type': 'application/json' }),
        body: JSON.stringify(body),
      });
      return { status: response.status, body: await response.json().catch(() => undefined) };
    } catch {
      return undefined;
    }
  };

  const deviceCode = async (): Promise<Result<TraktDeviceCode>> => {
    const operation = 'the sign-in code request';
    const clientId = readSetting(database, 'credentials', 'trakt.clientId');
    if (clientId === undefined) return notConfigured(LABEL, operation);
    const answer = await post('/oauth/device/code', { client_id: clientId });
    if (answer !== undefined && answer.status >= 400 && answer.status <= 499) return { kind: 'rejected', message: `${LABEL} refused ${operation}.` };
    const body = answer !== undefined && answer.status >= 200 && answer.status <= 299 && isRecord(answer.body) ? answer.body : {};
    const { device_code: code, user_code: userCode, verification_url: verificationUrl, expires_in: expiresIn, interval } = body;
    if (typeof code !== 'string' || typeof userCode !== 'string' || typeof verificationUrl !== 'string' || number(expiresIn) === null || number(interval) === null) {
      return unreachable(LABEL, operation);
    }
    return { kind: 'ok', value: { deviceCode: code, userCode, verificationUrl, expiresIn: expiresIn as number, interval: interval as number } };
  };

  const deviceToken = async (code: string): Promise<TraktDeviceToken> => {
    const operation = 'the sign-in check';
    const clientId = readSetting(database, 'credentials', 'trakt.clientId');
    const clientSecret = readSetting(database, 'credentials', 'trakt.clientSecret');
    if (clientId === undefined || clientSecret === undefined) return notConfigured(LABEL, operation);
    const answer = await post('/oauth/device/token', { code, client_id: clientId, client_secret: clientSecret });
    const waiting = { 400: 'pending', 429: 'slow_down', 410: 'expired', 418: 'denied' } as const;
    if (answer !== undefined && answer.status in waiting) return { kind: waiting[answer.status as keyof typeof waiting] };
    if (answer !== undefined && answer.status >= 400 && answer.status <= 499) return { kind: 'rejected', message: `${LABEL} refused ${operation}.` };
    const tokens = answer !== undefined && answer.status >= 200 && answer.status <= 299 ? parseTokens(answer.body) : undefined;
    return tokens === undefined ? unreachable(LABEL, operation) : { kind: 'ok', value: tokens };
  };

  const refreshTokens = async (refreshToken: string): Promise<Result<TraktTokens>> => {
    const operation = 'the sign-in renewal';
    const clientId = readSetting(database, 'credentials', 'trakt.clientId');
    const clientSecret = readSetting(database, 'credentials', 'trakt.clientSecret');
    if (clientId === undefined || clientSecret === undefined) return notConfigured(LABEL, operation);
    const answer = await post('/oauth/token', {
      refresh_token: refreshToken,
      client_id: clientId,
      client_secret: clientSecret,
      redirect_uri: 'urn:ietf:wg:oauth:2.0:oob',
      grant_type: 'refresh_token',
    });
    if (answer?.status === 400 || answer?.status === 401) return { kind: 'rejected', message: `${LABEL} refused ${operation}.` };
    const tokens = answer !== undefined && answer.status >= 200 && answer.status <= 299 ? parseTokens(answer.body) : undefined;
    return tokens === undefined ? unreachable(LABEL, operation) : { kind: 'ok', value: tokens };
  };

  const watchlist = async (type: 'movie' | 'tv', accessToken: string): Promise<Result<TraktWatchlistItem[]>> => {
    const key = type === 'movie' ? 'movie' : 'show';
    const result = await get('the watchlist', `/sync/watchlist/${type === 'movie' ? 'movies' : 'shows'}`, [], accessToken);
    if (result.kind !== 'ok') return result;
    const items = (Array.isArray(result.value) ? result.value.filter(isRecord) : []).flatMap((entry) => {
      const record = entry[key];
      if (entry.type !== key || !isRecord(record)) return [];
      const ids = isRecord(record.ids) ? record.ids : {};
      const listedAt = typeof entry.listed_at === 'string' ? Date.parse(entry.listed_at) : Number.NaN;
      return [{
        type,
        tmdbId: number(ids.tmdb),
        imdbId: typeof ids.imdb === 'string' ? ids.imdb : null,
        tvdbId: number(ids.tvdb),
        title: typeof record.title === 'string' ? record.title : null,
        year: number(record.year),
        listedAt: Number.isFinite(listedAt) ? listedAt : null,
      }];
    });
    return { kind: 'ok', value: items };
  };

  const account = async (accessToken: string): Promise<Result<{ username: string | null }>> => {
    const result = await get('the account lookup', '/users/settings', [], accessToken);
    if (result.kind !== 'ok') return result;
    const user = isRecord(result.value) && isRecord(result.value.user) ? result.value.user : {};
    return { kind: 'ok', value: { username: typeof user.username === 'string' ? user.username : null } };
  };

  const list = async (request: TraktListRequest): Promise<Result<TraktTitle[]>> => {
    const section = request.type === 'movie' ? 'movies' : 'shows';
    const path = `/${section}/${request.kind}${periodKinds.has(request.kind) ? `/${request.period ?? 'weekly'}` : ''}`;
    const query: Array<[string, string]> = [['extended', 'full']];
    if (request.kind !== 'boxoffice') query.push(['limit', String(request.limit)], ...filterQuery(request.filters ?? {}));
    const result = await get(`the ${request.kind} list`, path, query);
    return result.kind === 'ok' ? { kind: 'ok', value: parseTitles(request.type, result.value) } : result;
  };

  const genres = async (type: 'movie' | 'tv'): Promise<Result<TraktGenre[]>> => {
    const result = await get('the genre list', `/genres/${type === 'movie' ? 'movies' : 'shows'}`, []);
    return result.kind === 'ok' ? { kind: 'ok', value: parseGenres(result.value) } : result;
  };

  // Trakt sends one fanart per title as a path without https://, at 'medium' (1280 wide); 'full' is the 1920 wide copy.
  const fanart = async (type: 'movie' | 'tv', tmdbId: number): Promise<Result<string | null>> => {
    const result = await get('the backdrop lookup', `/search/tmdb/${tmdbId}`, [['type', type === 'movie' ? 'movie' : 'show'], ['extended', 'images']]);
    if (result.kind !== 'ok') return result;
    const entry = (Array.isArray(result.value) ? result.value.filter(isRecord) : [])[0];
    const record = entry?.[type === 'movie' ? 'movie' : 'show'];
    const images = isRecord(record) && isRecord(record.images) ? record.images : {};
    const path = Array.isArray(images.fanart) && typeof images.fanart[0] === 'string' ? images.fanart[0] : '';
    const link = `https://${path.replace(/^https?:\/\//, '').replace('/medium/', '/full/')}`;
    return { kind: 'ok', value: /^https:\/\/[a-z0-9.-]*trakt\.tv\//.test(link) ? link : null };
  };

  return { check, list, genres, fanart, deviceCode, deviceToken, refreshTokens, watchlist, account };
};

export type Trakt = ReturnType<typeof createTrakt>;
