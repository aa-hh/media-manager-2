import type { DatabaseSync } from 'node:sqlite';
import { setImmediate, setTimeout } from 'node:timers/promises';
import { getPreference, setPreference } from './preferences.js';
import { cleanSearchText, digitForm, nameForms, SEARCH_INDEX_VERSION, type SearchName, withoutArticle } from './searchIndex.js';
import { popularityValue } from './searchRanking.js';
import type { Result } from './services/arr/result.js';
import type { createTmdb, TmdbMediaType, TmdbSearchItem, TmdbSearchPage } from './services/tmdb.js';

type Tmdb = Pick<ReturnType<typeof createTmdb>, 'configured' | 'popularPage' | 'dailyPage'>;

export type PopularTitle = {
  id: number;
  key: string;
  type: TmdbMediaType;
  tmdbId: number;
  title: string;
  originalTitle: string | null;
  year: number | null;
  releasedAt: number | null;
  popularity: number | null;
  votes: number | null;
  rating: number | null;
  posterPath: string | null;
  sortTitle: string;
  names: SearchName[];
};

const DAY_MS = 24 * 60 * 60_000;
const CLEAR_AFTER_MS = 180 * DAY_MS;
const REBUILD_AFTER_MS = 7 * DAY_MS;
const DAILY_AFTER_MS = DAY_MS;
const FIRST_YEAR = 1874;
const MIN_VOTES: Record<TmdbMediaType, number> = { movie: 6, tv: 3 };
// TMDB refuses any page past 500.
const MAX_PAGES = 500;
const WORKERS = 12;
const TRIES = 3;
const RETRY_WAIT_MS = 5000;
const TITLES_PER_TRANSACTION = 250;
const DAILY_PAGES = 5;
// Ids below this are kept for daily additions, so they sort ahead of the whole copy.
const FIRST_BUILT_ID = 10_000;
const NAMES_PER_TITLE = 64;
const FIND_LIMIT = 500;
const EXACT_LIMIT = 20;

const BUILT_AT = 'search.popularBuiltAt';
const DAILY_AT = 'search.popularDailyAt';
const VERSION = 'search.popularVersion';

export const releaseTime = (date: string | null): number | null => {
  const parsed = date === null ? Number.NaN : Date.parse(date);
  return Number.isNaN(parsed) ? null : parsed;
};

const year = (date: string | null): number | null => {
  const parsed = date === null ? Number.NaN : Number.parseInt(date.slice(0, 4), 10);
  return Number.isNaN(parsed) ? null : parsed;
};

const nullable = <T>(value: unknown, read: (value: unknown) => T): T | null => (value === null ? null : read(value));

export const createPopularTitles = ({
  database,
  tmdb,
  now = Date.now,
  wait = (ms: number) => setTimeout(ms),
  pause = () => setImmediate(),
}: {
  database: DatabaseSync;
  tmdb: Tmdb;
  now?: () => number;
  wait?: (ms: number) => Promise<unknown>;
  pause?: () => Promise<unknown>;
}) => {
  const timeOf = (key: string): number | undefined => {
    const value = getPreference(database, key);
    return value === undefined ? undefined : Number(value);
  };

  const transaction = (work: () => void) => {
    database.exec('BEGIN IMMEDIATE;');
    try {
      work();
      database.exec('COMMIT;');
    } catch (error) {
      database.exec('ROLLBACK;');
      throw error;
    }
  };

  // Separate statements, preference first: a run cut off part way still leaves the copy marked unfinished.
  const clear = () => {
    database.prepare('DELETE FROM preferences WHERE key = ?').run(BUILT_AT);
    database.exec("INSERT INTO popular_words (popular_words) VALUES ('delete-all');");
    database.exec("INSERT INTO popular_trigrams (popular_trigrams) VALUES ('delete-all');");
    database.exec('DELETE FROM popular_names;');
    database.exec('DELETE FROM popular_titles;');
  };

  const insertTitle = database.prepare(`INSERT INTO popular_titles
    (id, type, tmdb_id, title, original_title, year, released_at, popularity, votes, rating, poster_path)
    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`);
  const insertName = database.prepare('INSERT INTO popular_names (id, name, weight) VALUES (?, ?, ?)');
  const insertWord = database.prepare('INSERT INTO popular_words (rowid, name) VALUES (?, ?)');
  const insertTrigram = database.prepare('INSERT INTO popular_trigrams (rowid, name) VALUES (?, ?)');

  // The caller holds the transaction.
  const insert = (id: number, item: Omit<TmdbSearchItem, 'overview'>) => {
    insertTitle.run(
      id, item.mediaType, item.id, item.title, item.originalTitle, year(item.date), releaseTime(item.date),
      item.popularity, item.voteCount, item.voteAverage, item.posterPath,
    );
    const names: SearchName[] = [];
    const add = (name: string, weight: number) => {
      if (name !== '' && !names.some((stored) => stored.name === name)) names.push({ name, weight });
    };
    const cleaned = cleanSearchText(item.title);
    add(cleaned, 1);
    add(digitForm(cleaned), 1);
    const original = item.originalTitle === null ? cleaned : cleanSearchText(item.originalTitle);
    if (original !== cleaned) {
      add(original, 0.9);
      add(digitForm(original), 0.9);
    }
    names.forEach(({ name, weight }, number) => {
      const nameId = id * NAMES_PER_TITLE + number;
      insertName.run(nameId, name, weight);
      insertWord.run(nameId, name);
      insertTrigram.run(nameId, name);
    });
  };

  const readPage = async (read: () => Promise<Result<TmdbSearchPage>>): Promise<TmdbSearchPage> => {
    for (let attempt = 1; ; attempt += 1) {
      const result = await read();
      if (result.kind === 'ok') return result.value;
      if (attempt === TRIES) throw new Error(result.message);
      await wait(RETRY_WAIT_MS);
    }
  };

  // The job's own workers, so search and Discover never queue behind thousands of pages in the TMDB client.
  const inWorkers = async <T>(tasks: T[], run: (task: T) => Promise<void>) => {
    let next = 0;
    let failed = false;
    await Promise.all(Array.from({ length: WORKERS }, async () => {
      while (!failed && next < tasks.length) {
        const task = tasks[next];
        next += 1;
        try {
          await run(task);
        } catch (error) {
          failed = true;
          throw error;
        }
      }
    }));
  };

  const fetchAll = async (): Promise<Array<Omit<TmdbSearchItem, 'overview'>>> => {
    // The copy never stores an overview, so the minutes of fetching do not hold one per title.
    const items = new Map<string, Omit<TmdbSearchItem, 'overview'>>();
    const keep = (page: TmdbSearchPage) => {
      for (const { overview, ...item } of page.results) items.set(`${item.mediaType}:${item.id}`, item);
    };
    const lastYear = new Date(now()).getUTCFullYear() + 1;
    const years: Array<{ type: TmdbMediaType; year: number }> = [];
    for (const type of ['movie', 'tv'] as const) {
      for (let at = FIRST_YEAR; at <= lastYear; at += 1) years.push({ type, year: at });
    }
    const more: Array<{ type: TmdbMediaType; year: number; page: number }> = [];
    await inWorkers(years, async ({ type, year: at }) => {
      const first = await readPage(() => tmdb.popularPage(type, at, MIN_VOTES[type], 1));
      keep(first);
      for (let page = 2; page <= Math.min(first.totalPages, MAX_PAGES); page += 1) more.push({ type, year: at, page });
    });
    await inWorkers(more, async ({ type, year: at, page }) => {
      keep(await readPage(() => tmdb.popularPage(type, at, MIN_VOTES[type], page)));
    });
    if (items.size === 0) throw new Error('TMDB listed no popular titles.');
    return [...items.values()].sort((a, b) => (
      popularityValue(b.voteCount, b.popularity) - popularityValue(a.voteCount, a.popularity)
      || (b.voteCount ?? 0) - (a.voteCount ?? 0)
      || a.id - b.id
    ));
  };

  // No await inside a transaction: jobs share this connection, so another job's writes would join it.
  const build = async () => {
    const items = await fetchAll();
    clear();
    for (let start = 0; start < items.length; start += TITLES_PER_TRANSACTION) {
      transaction(() => {
        items.slice(start, start + TITLES_PER_TRANSACTION).forEach((item, offset) => insert(FIRST_BUILT_ID + start + offset, item));
      });
      await pause();
    }
    transaction(() => {
      setPreference(database, BUILT_AT, String(now()));
      setPreference(database, DAILY_AT, '0');
      setPreference(database, VERSION, String(SEARCH_INDEX_VERSION));
    });
  };

  const addDaily = async () => {
    const items: TmdbSearchItem[] = [];
    for (const list of ['trending', 'upcoming'] as const) {
      for (let page = 1; page <= DAILY_PAGES; page += 1) {
        const result = await tmdb.dailyPage(list, page);
        if (result.kind !== 'ok') throw new Error(result.message);
        items.push(...result.value.results);
      }
    }
    const listed = database.prepare('SELECT 1 FROM popular_titles WHERE type = ? AND tmdb_id = ?');
    transaction(() => {
      const last = database.prepare('SELECT MAX(id) AS id FROM popular_titles WHERE id < ?').get(FIRST_BUILT_ID)?.id;
      let next = last === null || last === undefined ? 0 : Number(last) + 1;
      for (const item of items) {
        if (next >= FIRST_BUILT_ID) break;
        if (listed.get(item.mediaType, item.id) !== undefined) continue;
        insert(next, item);
        next += 1;
      }
      setPreference(database, DAILY_AT, String(now()));
    });
  };

  const refresh = async () => {
    const builtAt = timeOf(BUILT_AT);
    if (builtAt !== undefined && now() - builtAt > CLEAR_AFTER_MS) clear();
    if (!tmdb.configured()) {
      if (timeOf(BUILT_AT) === undefined && database.prepare('SELECT 1 FROM popular_titles LIMIT 1').get() !== undefined) clear();
      return;
    }
    const built = timeOf(BUILT_AT);
    if (built === undefined || now() - built > REBUILD_AFTER_MS || getPreference(database, VERSION) !== String(SEARCH_INDEX_VERSION)) {
      await build();
      await addDaily();
      return;
    }
    const daily = timeOf(DAILY_AT);
    if (daily === undefined || now() - daily > DAILY_AFTER_MS) await addDaily();
  };

  // Reads whatever the tables hold; while a build writes, that is the most popular titles written so far.
  const find = (cleaned: string): PopularTitle[] => {
    if (cleaned === '' || !tmdb.configured()) return [];
    const ids = new Set<number>();
    const collect = (rows: Array<Record<string, unknown>>) => {
      for (const row of rows) ids.add(Math.floor(Number(row.id) / NAMES_PER_TITLE));
    };
    collect(database.prepare(`SELECT rowid AS id FROM popular_words WHERE popular_words MATCH ? ORDER BY rowid LIMIT ${FIND_LIMIT}`)
      .all(cleaned.split(' ').map((word) => `"${word}"*`).join(' ')));
    if (ids.size < 10 && cleaned.length >= 3) {
      const runs = new Set<string>();
      for (let index = 0; index + 3 <= cleaned.length; index += 1) runs.add(cleaned.slice(index, index + 3));
      collect(database.prepare(`SELECT rowid AS id FROM popular_trigrams WHERE popular_trigrams MATCH ? ORDER BY rowid LIMIT ${FIND_LIMIT}`)
        .all([...runs].map((run) => `"${run}"`).join(' OR ')));
    }
    collect(database.prepare(`SELECT id FROM popular_names WHERE name = ? ORDER BY id LIMIT ${EXACT_LIMIT}`).all(cleaned));

    const titleRow = database.prepare(`SELECT type, tmdb_id, title, original_title, year, released_at, popularity, votes, rating, poster_path
      FROM popular_titles WHERE id = ?`);
    return [...ids].flatMap((id) => {
      const row = titleRow.get(id);
      if (row === undefined) return [];
      const type = row.type as TmdbMediaType;
      const title = String(row.title);
      const originalTitle = nullable(row.original_title, String);
      return [{
        id,
        key: `${type === 'movie' ? 'tmdb' : 'tmdb-tv'}:${Number(row.tmdb_id)}`,
        type,
        tmdbId: Number(row.tmdb_id),
        title,
        originalTitle,
        year: nullable(row.year, Number),
        releasedAt: nullable(row.released_at, Number),
        popularity: nullable(row.popularity, Number),
        votes: nullable(row.votes, Number),
        rating: nullable(row.rating, Number),
        posterPath: nullable(row.poster_path, String),
        sortTitle: withoutArticle(cleanSearchText(title)),
        names: nameForms([{ name: title, weight: 1 }, ...(originalTitle === null ? [] : [{ name: originalTitle, weight: 0.9 }])]),
      }];
    });
  };

  return { refresh, find };
};
