import type { DatabaseSync } from 'node:sqlite';
import { getPreference, setPreference } from './preferences.js';
import type { Movie, Series } from './services/arr.js';
import type { Service } from './titles.js';

export const SEARCH_INDEX_VERSION = 1;

export type SearchName = { name: string; weight: number };

export type SearchInputs = {
  sortTitle: string;
  names: SearchName[];
  votes: number | null;
  releasedAt: number | null;
  nextReleaseAt: number | null;
};

export type SearchCandidate = SearchInputs & {
  key: string;
  owned: boolean;
  type: 'tv' | 'movie';
  service: Service;
  libraryId: number;
};

const ARTICLES = new Set(['the', 'a', 'an', 'le', 'la', 'les', 'el', 'der', 'die', 'das']);
const ROMAN: Record<string, string> = { ii: '2', iii: '3', iv: '4', v: '5', vi: '6', vii: '7', viii: '8', ix: '9', x: '10' };

// The one cleaning step for stored names and typed text, so both sides of a match are written the same way.
export const cleanSearchText = (text: string): string => text.normalize('NFKD').replace(/\p{M}/gu, '').toLowerCase()
  .replace(/&/g, ' and ').replace(/[^\p{L}\p{N}]+/gu, ' ').trim();

export const withoutArticle = (name: string): string => {
  const words = name.split(' ');
  return words.length > 1 && ARTICLES.has(words[0]) ? words.slice(1).join(' ') : name;
};

export const digitForm = (name: string): string => name.split(' ').map((word) => (Object.hasOwn(ROMAN, word) ? ROMAN[word] : word)).join(' ');

// Stored records come from earlier parser versions too, so every field is checked rather than trusted.
const text = (value: unknown): string | null => (typeof value === 'string' ? value : null);
const integer = (value: unknown): number | null => (Number.isInteger(value) ? value as number : null);
const field = (value: unknown, name: string): unknown => (
  typeof value === 'object' && value !== null ? (value as Record<string, unknown>)[name] : undefined
);
const time = (value: unknown): number | null => {
  if (typeof value !== 'string') return null;
  const parsed = Date.parse(value);
  return Number.isNaN(parsed) ? null : parsed;
};
const votesOf = (value: unknown): number | null => (
  typeof value === 'number' && Number.isFinite(value) ? Math.trunc(value) : null
);

// Every cleaned form a name is found by, each at the highest weight of the names it comes from.
export const nameForms = (sources: SearchName[]): SearchName[] => {
  const weights = new Map<string, number>();
  for (const source of sources) {
    const cleaned = cleanSearchText(source.name);
    const forms = [cleaned, digitForm(cleaned)];
    forms.push(...forms.map(withoutArticle));
    forms.push(...forms.map((form) => form.replaceAll(' ', '')));
    for (const form of forms) {
      if (form !== '' && (weights.get(form) ?? -1) < source.weight) weights.set(form, source.weight);
    }
  }
  return [...weights].map(([name, weight]) => ({ name, weight }));
};

export const searchInputs = (service: Service, record: Series | Movie): SearchInputs => {
  const fields = record as unknown as Record<string, unknown>;
  const sources: SearchName[] = [];
  const main = text(fields.title);
  if (main !== null) sources.push({ name: main, weight: 1 });
  const original = service === 'radarr' ? text(fields.originalTitle) : null;
  if (original !== null) sources.push({ name: original, weight: 0.9 });
  if (Array.isArray(fields.alternateTitles)) {
    for (const alternate of fields.alternateTitles) if (typeof alternate === 'string') sources.push({ name: alternate, weight: 0.7 });
  }

  let votes: number | null;
  let releasedAt: number | null;
  let nextReleaseAt: number | null;
  if (service === 'sonarr') {
    votes = votesOf(fields.ratingVotes);
    releasedAt = time(fields.firstAired);
    nextReleaseAt = time(fields.nextAiring);
  } else {
    const ratings = fields.ratings;
    votes = votesOf(field(field(ratings, 'imdb'), 'votes')) ?? votesOf(field(field(ratings, 'tmdb'), 'votes'));
    const dates = [fields.inCinemas, fields.digitalRelease, fields.physicalRelease].map(time)
      .filter((date): date is number => date !== null);
    releasedAt = dates.length === 0 ? null : Math.min(...dates);
    const latest = dates.length === 0 ? null : Math.max(...dates);
    nextReleaseAt = latest !== releasedAt ? latest : null;
  }

  return {
    sortTitle: withoutArticle(cleanSearchText(main ?? '')),
    names: nameForms(sources),
    votes,
    releasedAt,
    nextReleaseAt,
  };
};

const removeKey = (database: DatabaseSync, key: string) => {
  database.prepare('DELETE FROM search_names WHERE title_key = ?').run(key);
  database.prepare('DELETE FROM search_titles WHERE key = ?').run(key);
};

const storedKeys = (database: DatabaseSync, service: Service, id: number): string[] => (
  database.prepare('SELECT key FROM search_titles WHERE service = ? AND library_id = ?').all(service, id)
    .map((row) => String(row.key))
);

// The caller holds the transaction. search_names rows are deleted and inserted, never updated (see the migration).
export const indexTitle = (database: DatabaseSync, service: Service, record: Series | Movie, at: number): void => {
  const fields = record as unknown as Record<string, unknown>;
  const libraryId = integer(fields.id);
  const id = integer(service === 'sonarr' ? fields.tvdbId : fields.tmdbId);
  const key = id === null ? null : `${service === 'sonarr' ? 'tvdb' : 'tmdb'}:${id}`;
  const stale = libraryId === null ? [] : storedKeys(database, service, libraryId);
  for (const old of new Set(key === null ? stale : [...stale, key])) removeKey(database, old);
  if (key === null || libraryId === null) return;

  const inputs = searchInputs(service, record);
  database.prepare(`INSERT INTO search_titles (key, type, service, library_id, tmdb_id, tvdb_id, imdb_id, path, file_path, title,
    sort_title, year, votes, released_at, next_release_at, added_at, last_watched_at, last_downloaded_at, updated_at)
    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NULL, NULL, ?)`).run(
    key,
    service === 'sonarr' ? 'tv' : 'movie',
    service,
    libraryId,
    integer(fields.tmdbId),
    service === 'sonarr' ? integer(fields.tvdbId) : null,
    text(fields.imdbId),
    text(fields.path),
    service === 'radarr' ? text(field(fields.file, 'path')) : null,
    text(fields.title) ?? '',
    inputs.sortTitle,
    integer(fields.year),
    inputs.votes,
    inputs.releasedAt,
    inputs.nextReleaseAt,
    time(fields.added),
    at,
  );
  const insert = database.prepare('INSERT INTO search_names (title_key, name, weight) VALUES (?, ?, ?)');
  for (const { name, weight } of inputs.names) insert.run(key, name, weight);
};

// The caller holds the transaction.
export const unindexTitle = (database: DatabaseSync, service: Service, id: number): void => {
  for (const key of storedKeys(database, service, id)) removeKey(database, key);
};

export const rebuildSearchIndexIfNeeded = (database: DatabaseSync): void => {
  const hasRows = database.prepare('SELECT 1 FROM search_titles LIMIT 1').get() !== undefined;
  if (hasRows && getPreference(database, 'search.indexVersion') === String(SEARCH_INDEX_VERSION)) return;
  database.exec('BEGIN IMMEDIATE;');
  try {
    // A plain DELETE fires the delete trigger for each row, which clears both full-text tables.
    database.exec('DELETE FROM search_names; DELETE FROM search_titles;');
    const rows = database.prepare('SELECT service, title, detail, fetched_at FROM titles').all() as {
      service: Service; title: string; detail: string; fetched_at: number;
    }[];
    for (const row of rows) {
      const record = { ...JSON.parse(row.detail) as Record<string, unknown>, title: row.title } as unknown as Series | Movie;
      indexTitle(database, row.service, record, row.fetched_at);
    }
    setPreference(database, 'search.indexVersion', String(SEARCH_INDEX_VERSION));
    database.exec('COMMIT;');
  } catch (error) {
    database.exec('ROLLBACK;');
    throw error;
  }
};

export const findCandidates = (database: DatabaseSync, cleaned: string): SearchCandidate[] => {
  if (cleaned === '') return [];
  const keys = new Set<string>();
  const collect = (table: 'search_words' | 'search_trigrams', query: string) => {
    for (const row of database.prepare(`SELECT search_names.title_key FROM ${table}
      JOIN search_names ON search_names.id = ${table}.rowid WHERE ${table} MATCH ?`).all(query)) keys.add(String(row.title_key));
  };
  collect('search_words', cleaned.split(' ').map((word) => `"${word}"*`).join(' '));
  if (keys.size < 10 && cleaned.length >= 3) {
    const runs = new Set<string>();
    for (let index = 0; index + 3 <= cleaned.length; index += 1) runs.add(cleaned.slice(index, index + 3));
    collect('search_trigrams', [...runs].map((run) => `"${run}"`).join(' OR '));
  }

  const titleRow = database.prepare(`SELECT type, service, library_id, sort_title, votes, released_at, next_release_at
    FROM search_titles WHERE key = ?`);
  const nameRows = database.prepare('SELECT name, weight FROM search_names WHERE title_key = ? ORDER BY id');
  const candidates: SearchCandidate[] = [];
  for (const key of keys) {
    const row = titleRow.get(key);
    if (row === undefined) continue;
    candidates.push({
      key,
      owned: true,
      type: row.type as 'tv' | 'movie',
      service: row.service as Service,
      libraryId: Number(row.library_id),
      sortTitle: String(row.sort_title),
      names: nameRows.all(key).map((name) => ({ name: String(name.name), weight: Number(name.weight) })),
      votes: row.votes === null ? null : Number(row.votes),
      releasedAt: row.released_at === null ? null : Number(row.released_at),
      nextReleaseAt: row.next_release_at === null ? null : Number(row.next_release_at),
    });
  }
  return candidates;
};
