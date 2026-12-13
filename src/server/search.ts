import type { DatabaseSync } from 'node:sqlite';
import { type Context, Hono } from 'hono';
import { stream } from 'hono/streaming';
import { type ArrServices, type Image, type Movie, parseMovie, parseSeries, type Result, type Series } from './services/arr.js';
import { cleanSearchText, findCandidates, type SearchInputs, searchInputs } from './searchIndex.js';
import { pastPickValues, recordSearchClick, recordSearchText, type SearchLogKey, type ShownRow } from './searchLog.js';
import { type RankedCandidate, rankSearch, type SearchCandidate as RankingCandidate } from './searchRanking.js';
import type { Title, TitleStore } from './titleStore.js';
import { readTitle } from './titles.js';

export type SearchQuery =
  | { kind: 'name'; term: string }
  | { kind: 'imdb'; id: string }
  | { kind: 'tmdb'; id: string }
  | { kind: 'tvdb'; id: string };

export type SearchResult = {
  type: 'tv' | 'movie';
  service: 'sonarr' | 'radarr';
  key: string;
  title: string;
  year: number | null;
  network: string | null;
  status: string | null;
  rating: number | null;
  overview: string | null;
  posterUrl: string | null;
  inLibrary: boolean;
  libraryId: number | null;
  files: number | null;
  tvdbId: number | null;
  tmdbId: number | null;
  imdbId: string | null;
};

export type ServiceOutcome =
  | { kind: 'ok'; count: number }
  | { kind: 'pending' }
  | { kind: 'skipped' }
  | { kind: 'not_configured' }
  | { kind: 'unreachable' }
  | { kind: 'rejected' };

export type SearchResponse = {
  results: SearchResult[];
  services: { sonarr: ServiceOutcome; radarr: ServiceOutcome };
};

const MAX_QUERY_LENGTH = 200;
const MAX_RESULTS_PER_SERVICE = 20;
const MAX_LOCAL_RESULTS = 20;
// The search log keeps what the first rows of each answer were and why they ranked there.
const MAX_SHOWN = 10;
export const REMOTE_SEARCH_DELAY_MS = 250;

const positiveInteger = (value: unknown) => (
  typeof value === 'number' && Number.isInteger(value) && value > 0 ? value : null
);

export const parseSearchQuery = (input: string): SearchQuery | undefined => {
  const term = input.trim().replace(/\s+/g, ' ');
  if (term === '' || term.length > MAX_QUERY_LENGTH) return undefined;
  const imdb = /^(?:imdb:\s*)?(tt\d{5,10})$/i.exec(term);
  if (imdb) return { kind: 'imdb', id: imdb[1].toLowerCase() };
  const prefixed = /^(tmdb|tvdb):\s*(\d{1,10})$/i.exec(term);
  if (prefixed) return { kind: prefixed[1].toLowerCase() as 'tmdb' | 'tvdb', id: String(Number(prefixed[2])) };
  return { kind: 'name', term };
};

// A result row shows its poster 40 px wide, but lookups link the full image (up to 280 KB on TMDB); TMDB's 185 px
// size and TheTVDB's _t thumbnail are 8 to 40 KB. The library asks for w500 for its 210 px posters.
export const thumbnail = (url: URL, tmdbSize = 'w185') => {
  if (url.hostname === 'image.tmdb.org') url.pathname = url.pathname.replace(/^\/t\/p\/original\//, `/t/p/${tmdbSize}/`);
  if (url.hostname === 'artworks.thetvdb.com') url.pathname = url.pathname.replace(/(?<!_t)(\.\w+)$/, '_t$1');
  return url.href;
};

// Lookup images carry a public remoteUrl and a local url; the local one is served by the
// service itself and needs its key, so only an absolute http(s) remoteUrl may reach the browser.
const posterUrl = (images: Image[]): string | null => {
  for (const image of images) {
    if (image.coverType !== 'poster') continue;
    const url = image.remoteUrl;
    if (url === null) continue;
    try {
      const parsed = new URL(url);
      if (parsed.protocol === 'https:' || parsed.protocol === 'http:') return thumbnail(parsed);
    } catch {
      continue;
    }
  }
  return null;
};

const toSeries = (record: Series): SearchResult | undefined => {
  const { title, tvdbId, id: libraryId } = record;
  if (title === '' || tvdbId === null) return undefined;
  return {
    type: 'tv',
    service: 'sonarr',
    key: `tvdb:${tvdbId}`,
    title,
    year: positiveInteger(record.year),
    network: record.network,
    status: record.status,
    rating: record.rating,
    overview: record.overview,
    posterUrl: posterUrl(record.images),
    inLibrary: libraryId !== null,
    libraryId,
    files: null,
    tvdbId,
    tmdbId: record.tmdbId,
    imdbId: record.imdbId,
  };
};

const toMovie = (record: Movie): SearchResult | undefined => {
  const { title, tmdbId, id: libraryId } = record;
  if (title === '' || tmdbId === null) return undefined;
  return {
    type: 'movie',
    service: 'radarr',
    key: `tmdb:${tmdbId}`,
    title,
    year: positiveInteger(record.year),
    network: record.studio,
    status: record.status,
    rating: record.rating,
    overview: record.overview,
    posterUrl: posterUrl(record.images),
    inLibrary: libraryId !== null,
    libraryId,
    files: null,
    tvdbId: null,
    tmdbId,
    imdbId: record.imdbId,
  };
};

const lookupTerm = (query: SearchQuery, service: 'sonarr' | 'radarr'): string | undefined => {
  if (query.kind === 'name') return query.term;
  if (query.kind === 'imdb') return `imdb:${query.id}`;
  if (query.kind === 'tvdb') return service === 'sonarr' ? `tvdb:${query.id}` : undefined;
  return service === 'radarr' ? `tmdb:${query.id}` : undefined;
};

type Service = 'sonarr' | 'radarr';
type Found = { result: SearchResult; record: Record<string, unknown> };
// A service's result with the ranking inputs read from the same record.
type Row = { result: SearchResult; inputs: SearchInputs };

export const LOOKUP_CACHE_MS = 10 * 60_000;

// Per service: the title store part its lookup records are saved under, the record's own id field, and the title
// a record is saved as.
const lookups = {
  sonarr: {
    part: 'sonarr-lookup',
    idField: 'tvdbId',
    title: (id: number, record?: Record<string, unknown>): Title => (
      { type: 'tv', tvdbId: id, tmdbId: typeof record?.tmdbId === 'number' ? record.tmdbId : null }
    ),
    normalize: (record: Record<string, unknown>): Row | undefined => {
      const parsed = parseSeries(record);
      const result = parsed === null ? undefined : toSeries(parsed);
      return parsed === null || result === undefined ? undefined : { result, inputs: searchInputs('sonarr', parsed) };
    },
  },
  radarr: {
    part: 'radarr-lookup',
    idField: 'tmdbId',
    title: (id: number): Title => ({ type: 'movie', tmdbId: id }),
    normalize: (record: Record<string, unknown>): Row | undefined => {
      const parsed = parseMovie(record);
      const result = parsed === null ? undefined : toMovie(parsed);
      return parsed === null || result === undefined ? undefined : { result, inputs: searchInputs('radarr', parsed) };
    },
  },
} as const;

const read = (services: ArrServices, service: Service, term: string) => (
  service === 'sonarr' ? services.sonarr.lookupSeries(term) : services.radarr.lookupMovies(term)
);

// One title outside the library, as Sonarr's or Radarr's own lookup record; the title page and add both read it here.
export const lookupTitle = (services: ArrServices, store: TitleStore, service: Service, id: number) => {
  const { part, idField, title } = lookups[service];
  return store.fetch(title(id), part, LOOKUP_CACHE_MS, async (): Promise<Result<Record<string, unknown>>> => {
    const found = await read(services, service, `${service === 'sonarr' ? 'tvdb' : 'tmdb'}:${id}`);
    if (found.kind !== 'ok') return found;
    const match = found.value.find((record) => record[idField] === id);
    return match === undefined ? { kind: 'not_found', message: 'No such title.' } : { kind: 'ok', value: match };
  });
};

const lookup = async (
  services: ArrServices,
  service: Service,
  term: string | undefined,
): Promise<{ outcome: ServiceOutcome; found: (Found & Row)[] }> => {
  if (term === undefined) return { outcome: { kind: 'skipped' }, found: [] };
  const response = await read(services, service, term);
  if (response.kind === 'not_configured' || response.kind === 'unreachable' || response.kind === 'rejected') {
    return { outcome: { kind: response.kind }, found: [] };
  }
  // A non-2xx answer or a body that is not a list reads as unreachable, as it did before the adapter.
  if (response.kind !== 'ok') return { outcome: { kind: 'unreachable' }, found: [] };
  const seen = new Set<string>();
  const found: (Found & Row)[] = [];
  for (const record of response.value) {
    const row = lookups[service].normalize(record);
    if (row === undefined || seen.has(row.result.key)) continue;
    seen.add(row.result.key);
    found.push({ ...row, record });
    if (found.length === MAX_RESULTS_PER_SERVICE) break;
  }
  return { outcome: { kind: 'ok', count: found.length }, found };
};

// Each service ranks its own results; interleaving by rank keeps both services' best
// matches near the top, and library matches go first without disturbing that order.
const merge = (shows: SearchResult[], movies: SearchResult[]) => {
  const interleaved: SearchResult[] = [];
  for (let index = 0; index < Math.max(shows.length, movies.length); index += 1) {
    if (index < shows.length) interleaved.push(shows[index]);
    if (index < movies.length) interleaved.push(movies[index]);
  }
  return [...interleaved.filter((result) => result.inLibrary), ...interleaved.filter((result) => !result.inLibrary)];
};

const pending = { outcome: { kind: 'pending' } as const, rows: [] };

const shownRow = (key: string, { candidate, share, level, score, inputs }: RankedCandidate<RankingCandidate>): ShownRow => (
  { key, owned: candidate.owned, share, level, score, ...inputs }
);

// A search term keeps only the ids it returned; each title's record lives in the title store, where the title page
// and add reuse it. A term is answered from storage only while it and every one of its records are fresh.
export const createSearch = (database: DatabaseSync, services: ArrServices, store: TitleStore) => {
  const { now } = store;
  // Per answer from local or search, its first rows as the search log records them; never part of the answer itself.
  const shown = new WeakMap<SearchResponse, ShownRow[]>();

  // Sonarr's lookup sends every series count as zero, and a stored lookup can be ten minutes old, so a library title's
  // file count comes from this app's own copy of the library, read at answer time. A Radarr movie has one file at most.
  const withFiles = (result: SearchResult): SearchResult => {
    const detail = result.libraryId === null ? undefined : readTitle(database, result.service, result.libraryId)?.detail;
    if (detail === undefined) return result;
    return { ...result, files: result.service === 'sonarr' ? (detail as Series).statistics.episodeFileCount : (detail as Movie).hasFile ? 1 : 0 };
  };

  const cachedLookup = async (service: Service, term: string | undefined): Promise<{ outcome: ServiceOutcome; rows: Row[] }> => {
    const { part, idField, title, normalize } = lookups[service];
    if (term !== undefined && services[service].configured()) {
      const row = database.prepare('SELECT ids, fetched_at FROM search_lookups WHERE service = ? AND term = ?').get(service, term);
      if (row !== undefined && now() - Number(row.fetched_at) < LOOKUP_CACHE_MS) {
        const stored = (JSON.parse(String(row.ids)) as number[]).map((id) => store.get<Record<string, unknown>>(title(id), part));
        if (stored.every((entry) => entry !== undefined && now() - entry.fetchedAt < LOOKUP_CACHE_MS)) {
          const rows = stored.flatMap((entry) => (entry === undefined ? [] : normalize(entry.value) ?? []));
          return { outcome: { kind: 'ok', count: rows.length }, rows };
        }
      }
    }
    const { outcome, found } = await lookup(services, service, term);
    if (outcome.kind === 'ok' && term !== undefined) {
      const ids = found.map(({ record }) => record[idField] as number);
      found.forEach(({ record }, index) => store.put(title(ids[index], record), part, record));
      // razor: stale terms are purged on each write; titles' parts are kept. Upgrade path: purge old parts on a timer.
      database.prepare('DELETE FROM search_lookups WHERE fetched_at <= ?').run(now() - LOOKUP_CACHE_MS);
      database.prepare('INSERT OR REPLACE INTO search_lookups (service, term, ids, fetched_at) VALUES (?, ?, ?, ?)')
        .run(service, term, JSON.stringify(ids), now());
    }
    return { outcome, rows: found.map(({ result, inputs }) => ({ result, inputs })) };
  };

  // A library title as its own copy of the Sonarr or Radarr record shows it.
  const libraryResult = (service: Service, libraryId: number): SearchResult | undefined => {
    const stored = readTitle(database, service, libraryId);
    if (stored === undefined) return undefined;
    const detail = { ...stored.detail, images: stored.detail.images ?? [] };
    const result = service === 'sonarr' ? toSeries(detail as Series) : toMovie(detail as Movie);
    return result === undefined ? undefined : withFiles(result);
  };

  const indexedResults = (rows: Record<string, unknown>[]) => rows.flatMap((row) => (
    libraryResult(row.service as Service, Number(row.library_id)) ?? []
  ));

  // The library's own answer, from the search index alone: no request leaves the app. Also returns the past-pick values
  // it ranked with, so the services' library rows rank with the same ones.
  const rankLocal = (query: SearchQuery): { response: SearchResponse; picks: Map<string, number> } => {
    let results: SearchResult[];
    let picks = new Map<string, number>();
    let rows: ShownRow[] | undefined;
    if (query.kind === 'name') {
      const cleaned = cleanSearchText(query.term);
      picks = pastPickValues(database, cleaned, now());
      const candidates = findCandidates(database, cleaned).map((candidate) => ({ ...candidate, pastPicks: picks.get(candidate.key) }));
      const found = rankSearch(cleaned, candidates, now()).slice(0, MAX_LOCAL_RESULTS).flatMap((ranked) => {
        const result = libraryResult(ranked.candidate.service, ranked.candidate.libraryId);
        return result === undefined ? [] : [{ result, ranked }];
      });
      results = found.map(({ result }) => result);
      rows = found.slice(0, MAX_SHOWN).map(({ result, ranked }) => shownRow(result.key, ranked));
    } else if (query.kind === 'imdb') {
      results = indexedResults(database.prepare('SELECT service, library_id FROM search_titles WHERE imdb_id = ? ORDER BY key').all(query.id));
    } else {
      results = indexedResults(database.prepare('SELECT service, library_id FROM search_titles WHERE key = ?').all(`${query.kind}:${query.id}`));
    }
    const response = { results, services: { sonarr: pending.outcome, radarr: pending.outcome } };
    if (rows !== undefined) shown.set(response, rows);
    return { response, picks };
  };
  const local = (query: SearchQuery): SearchResponse => rankLocal(query).response;

  // A service's row for a title the library holds is shown as the library's own row.
  const owned = (result: SearchResult): SearchResult | undefined => {
    const row = database.prepare(`SELECT service, library_id FROM search_titles
      WHERE type = ? AND (key = ? OR tmdb_id = ? OR imdb_id = ?) ORDER BY key`).get(result.type, result.key, result.tmdbId, result.imdbId);
    return row === undefined ? undefined : libraryResult(row.service as Service, Number(row.library_id));
  };

  return {
    // An add or delete changes which titles that service has, so its stored lookups would show the old answer.
    forget(service: Service) {
      database.prepare('DELETE FROM search_lookups WHERE service = ?').run(service);
      store.forget(lookups[service].part);
    },
    local,
    // Sonarr often answers a second after Radarr, so the first service to answer with results is passed to onPartial,
    // with the other marked pending, before both are returned. The library's rows lead, in the order local gives them.
    async search(query: SearchQuery, onPartial?: (response: SearchResponse) => void): Promise<SearchResponse> {
      const first = rankLocal(query);
      const library = first.response.results;
      const libraryRows = new Map((shown.get(first.response) ?? []).map((row) => [row.key, row]));
      const answers: Partial<Record<Service, Awaited<ReturnType<typeof cachedLookup>>>> = {};
      // A name of punctuation alone cleans to nothing, which ranks nothing; the services' rows then keep their merged order.
      const cleaned = query.kind === 'name' ? cleanSearchText(query.term) : '';
      const respond = (): SearchResponse => {
        const { sonarr = pending, radarr = pending } = answers;
        const ranked = cleaned !== ''
          ? rankSearch(cleaned, [sonarr.rows, radarr.rows].flatMap((rows) => rows.map(({ result, inputs }, index) => ({
            ...inputs,
            key: result.key,
            owned: result.inLibrary,
            position: index + 1,
            result,
            ...(result.inLibrary ? { pastPicks: first.picks.get(result.key) } : {}),
          }))), now())
          : undefined;
        const ordered = ranked !== undefined
          ? ranked.map(({ candidate }) => candidate.result)
          : merge(sonarr.rows.map(({ result }) => result), radarr.rows.map(({ result }) => result));
        const listed = new Set(library.map(({ key }) => key));
        const results = [...library];
        for (const result of ordered) {
          if (listed.has(result.key)) continue;
          listed.add(result.key);
          results.push(result);
        }
        const response = { results, services: { sonarr: sonarr.outcome, radarr: radarr.outcome } };
        if (ranked !== undefined) {
          const remoteRows = new Map(ranked.map((entry) => [entry.candidate.result.key, shownRow(entry.candidate.result.key, entry)]));
          shown.set(response, results.slice(0, MAX_SHOWN).flatMap(({ key }) => libraryRows.get(key) ?? remoteRows.get(key) ?? []));
        }
        return response;
      };
      await Promise.all((['sonarr', 'radarr'] as const).map(async (service) => {
        const found = await cachedLookup(service, lookupTerm(query, service));
        const answer = { ...found, rows: found.rows.map((row) => ({ ...row, result: owned(row.result) ?? withFiles(row.result) })) };
        answers[service] = answer;
        if ((answers.sonarr === undefined || answers.radarr === undefined) && answer.rows.length > 0) onPartial?.(respond());
      }));
      return respond();
    },
    // Logs a typed name and the rows shown for it; a later answer for the same text replaces what was shown.
    recordShown(log: SearchLogKey, query: SearchQuery, response: SearchResponse, localMs: number | null) {
      if (query.kind !== 'name' || cleanSearchText(query.term) === '') return;
      recordSearchText(database, log, query.term, shown.get(response) ?? [], localMs, now());
    },
    recordClick(click: { visit: string; seq: number; key: string; position: number }): boolean {
      return recordSearchClick(database, click, now());
    },
  };
};

export type Search = ReturnType<typeof createSearch>;

// A visit id is 16 random bytes in base64url, as the browser makes it.
const VISIT = /^[A-Za-z0-9_-]{22}$/;
const TITLE_KEY = /^(tmdb|tvdb):\d{1,10}$/;
const within = (value: unknown, max: number): value is number => (
  typeof value === 'number' && Number.isInteger(value) && value >= 0 && value <= max
);

// The search log's visit, seq and client: undefined when none is given, 'invalid' unless all three are, once each, and valid.
const readLogKey = (context: Context): SearchLogKey | 'invalid' | undefined => {
  const [visits, seqs, clients] = ['visit', 'seq', 'client'].map((name) => context.req.queries(name) ?? []);
  if (visits.length === 0 && seqs.length === 0 && clients.length === 0) return undefined;
  if (visits.length !== 1 || seqs.length !== 1 || clients.length !== 1) return 'invalid';
  const [visit] = visits;
  const [seq] = seqs;
  const [client] = clients;
  if (!VISIT.test(visit) || !/^\d+$/.test(seq) || Number(seq) > 9999 || (client !== 'web' && client !== 'tv')) return 'invalid';
  return { visit, seq: Number(seq), client };
};

// A JSON object with exactly the four keys a click sends, each valid, else undefined.
const readClick = async (context: Context) => {
  let value: unknown;
  try {
    value = await context.req.json();
  } catch {
    return undefined;
  }
  if (typeof value !== 'object' || value === null || Array.isArray(value)) return undefined;
  const record = value as Record<string, unknown>;
  const keys = Object.keys(record);
  if (keys.length !== 4 || !['visit', 'seq', 'key', 'position'].every((key) => keys.includes(key))) return undefined;
  const { visit, seq, key, position } = record;
  if (typeof visit !== 'string' || !VISIT.test(visit) || !within(seq, 9999) || typeof key !== 'string' || !TITLE_KEY.test(key) || !within(position, 199)) {
    return undefined;
  }
  return { visit, seq, key, position };
};

export const createSearchRoutes = (
  search: Search,
  wait = (ms: number) => new Promise<void>((resolve) => { setTimeout(resolve, ms); }),
) => {
  const routes = new Hono();
  routes.get('/', async (context) => {
    const values = context.req.queries('q') ?? [];
    const query = values.length === 1 ? parseSearchQuery(values[0]) : undefined;
    const log = readLogKey(context);
    if (query === undefined || log === 'invalid') return context.json({ error: 'invalid_query' }, 400);
    // A failed log write is only logged; the owner's answer never waits on it or stops for it.
    const record = (response: SearchResponse, localMs: number | null) => {
      if (log === undefined) return;
      try {
        search.recordShown(log, query, response, localMs);
      } catch (error) {
        console.error('Search log write failed.', error);
      }
    };
    // One line of JSON per answer: the first is the library's, and the later lines add Sonarr's and Radarr's.
    context.header('Content-Type', 'application/x-ndjson');
    context.header('X-Accel-Buffering', 'no');
    return stream(context, async (output) => {
      const started = performance.now();
      const first = search.local(query);
      const localMs = performance.now() - started;
      await output.writeln(JSON.stringify(first));
      record(first, localMs);
      await wait(REMOTE_SEARCH_DELAY_MS);
      if (context.req.raw.signal.aborted) return;
      const response = await search.search(query, (partial) => void output.writeln(JSON.stringify(partial)));
      await output.writeln(JSON.stringify(response));
      // writeln swallows a failed write, so only the signal tells whether the browser got this line.
      if (!context.req.raw.signal.aborted) record(response, null);
    });
  });
  // The result the owner opened from the answer to one typed text.
  routes.post('/click', async (context) => {
    const click = await readClick(context);
    if (click === undefined) return context.json({ error: 'invalid_request' }, 400);
    return search.recordClick(click) ? context.body(null, 204) : context.json({ error: 'not_found' }, 404);
  });
  routes.all('/', (context) => context.json({ error: 'method_not_allowed' }, 405));
  return routes;
};
