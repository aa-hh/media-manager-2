import type { DatabaseSync } from 'node:sqlite';
import { cleanSearchText } from './searchIndex.js';

// What the owner typed into search, what was shown, and which result they opened. A click is a pick, worth 1 when the
// title is added or watched within OUTCOME_WINDOW_MS of it and 0.5 otherwise; picks are counted for the typed text and
// every shorter leading part of it, and fade by half every HALF_LIFE_MS. The rules are docs/research/search/ranking-spec.md.

const DAY_MS = 24 * 60 * 60 * 1000;
const OUTCOME_WINDOW_MS = DAY_MS;
const HALF_LIFE_MS = 90 * DAY_MS;
const MAX_AGE_MS = 90 * DAY_MS;
const SMALLEST_KEPT = 0.01;
const Z = 1.96;

export type SearchLogKey = { visit: string; seq: number; client: 'web' | 'tv' };

export type ShownRow = {
  key: string;
  owned: boolean;
  share: number;
  level: number;
  score: number;
  similarity: number;
  penalty: number;
  popularity: number;
  newness: number;
  pastPicks: number;
};

const faded = (picks: number, lastAt: number, at: number): number => picks * 2 ** (-(at - lastAt) / HALF_LIFE_MS);

// A repeated seq keeps its first text; only a later line of the same text replaces what was shown.
export const recordSearchText = (
  database: DatabaseSync,
  { visit, seq, client }: SearchLogKey,
  text: string,
  shown: ShownRow[],
  localMs: number | null,
  at: number,
): void => {
  database.prepare('INSERT INTO search_visits (id, client, started_at) VALUES (?, ?, ?) ON CONFLICT (id) DO NOTHING').run(visit, client, at);
  database.prepare(`INSERT INTO search_texts (visit_id, seq, text, sent_at, local_ms, shown) VALUES (?, ?, ?, ?, ?, ?)
    ON CONFLICT (visit_id, seq) DO UPDATE SET shown = excluded.shown WHERE search_texts.text = excluded.text`)
    .run(visit, seq, text, at, localMs, JSON.stringify(shown));
};

export const recordSearchClick = (
  database: DatabaseSync,
  { visit, seq, key, position }: { visit: string; seq: number; key: string; position: number },
  at: number,
): boolean => {
  const { changes } = database.prepare(`UPDATE search_visits SET clicked_seq = ?, clicked_key = ?, clicked_position = ?, clicked_at = ?
    WHERE id = ? AND settled_at IS NULL AND EXISTS (SELECT 1 FROM search_texts WHERE visit_id = ? AND seq = ?)`)
    .run(seq, key, position, at, visit, visit, seq);
  return Number(changes) > 0;
};

const credit = (database: DatabaseSync, text: string, titleKey: string, amount: number, at: number) => {
  const prefixRow = database.prepare('SELECT picks, last_at FROM search_prefixes WHERE prefix = ?');
  const writePrefix = database.prepare(`INSERT INTO search_prefixes (prefix, picks, last_at) VALUES (?, ?, ?)
    ON CONFLICT (prefix) DO UPDATE SET picks = excluded.picks, last_at = excluded.last_at`);
  const pickRow = database.prepare('SELECT picks, last_at FROM search_prefix_picks WHERE prefix = ? AND title_key = ?');
  const writePick = database.prepare(`INSERT INTO search_prefix_picks (prefix, title_key, picks, last_at) VALUES (?, ?, ?, ?)
    ON CONFLICT (prefix, title_key) DO UPDATE SET picks = excluded.picks, last_at = excluded.last_at`);
  const points = [...cleanSearchText(text)];
  for (let length = 1; length <= points.length; length += 1) {
    const prefix = points.slice(0, length).join('');
    if (prefix.endsWith(' ')) continue;
    const total = prefixRow.get(prefix);
    writePrefix.run(prefix, (total === undefined ? 0 : faded(Number(total.picks), Number(total.last_at), at)) + amount, at);
    const own = pickRow.get(prefix, titleKey);
    writePick.run(prefix, titleKey, (own === undefined ? 0 : faded(Number(own.picks), Number(own.last_at), at)) + amount, at);
  }
};

const inWindow = (value: unknown, clickedAt: number): value is number => (
  typeof value === 'number' && value >= clickedAt && value <= clickedAt + OUTCOME_WINDOW_MS
);

// Settles each clicked visit once its outcome is known or its window has passed, then drops what is too old or too faded.
export const settleSearchLog = (database: DatabaseSync, at: number): void => {
  database.exec('BEGIN IMMEDIATE;');
  try {
    const visits = database.prepare(`SELECT id, clicked_seq, clicked_key, clicked_at FROM search_visits
      WHERE clicked_at IS NOT NULL AND settled_at IS NULL`).all();
    const titleRow = database.prepare('SELECT key, added_at, last_watched_at FROM search_titles WHERE key = ?');
    // A show picked from TMDB has no TVDB key yet; once added, the library holds it under its TVDB key with its TMDB id.
    const showRow = database.prepare("SELECT key, added_at, last_watched_at FROM search_titles WHERE type = 'tv' AND tmdb_id = ? ORDER BY key");
    const textRow = database.prepare('SELECT text FROM search_texts WHERE visit_id = ? AND seq = ?');
    const settle = database.prepare('UPDATE search_visits SET outcome = ?, outcome_at = ?, settled_at = ? WHERE id = ?');
    for (const visit of visits) {
      const clickedAt = Number(visit.clicked_at);
      const clickedKey = String(visit.clicked_key);
      const title = clickedKey.startsWith('tmdb-tv:') ? showRow.get(Number(clickedKey.slice('tmdb-tv:'.length))) : titleRow.get(clickedKey);
      const key = title === undefined ? clickedKey : String(title.key);
      const addedAt = title?.added_at;
      const watchedAt = title?.last_watched_at;
      let outcome: 'added' | 'watched' | null = null;
      let outcomeAt: number | null = null;
      let amount: number;
      if (inWindow(addedAt, clickedAt)) {
        outcome = 'added';
        outcomeAt = addedAt;
        amount = 1;
      } else if (inWindow(watchedAt, clickedAt)) {
        outcome = 'watched';
        outcomeAt = watchedAt;
        amount = 1;
      } else if (at - clickedAt >= OUTCOME_WINDOW_MS) {
        amount = 0.5;
      } else {
        continue;
      }
      settle.run(outcome, outcomeAt, at, String(visit.id));
      const typed = textRow.get(String(visit.id), Number(visit.clicked_seq));
      if (typed !== undefined) credit(database, String(typed.text), key, amount, at);
    }

    database.prepare('DELETE FROM search_texts WHERE sent_at < ?').run(at - MAX_AGE_MS);
    database.prepare('DELETE FROM search_visits WHERE started_at < ?').run(at - MAX_AGE_MS);
    const dropPrefix = database.prepare('DELETE FROM search_prefixes WHERE prefix = ?');
    for (const row of database.prepare('SELECT prefix, picks, last_at FROM search_prefixes').all()) {
      if (faded(Number(row.picks), Number(row.last_at), at) < SMALLEST_KEPT) dropPrefix.run(String(row.prefix));
    }
    const dropPick = database.prepare('DELETE FROM search_prefix_picks WHERE prefix = ? AND title_key = ?');
    for (const row of database.prepare('SELECT prefix, title_key, picks, last_at FROM search_prefix_picks').all()) {
      if (faded(Number(row.picks), Number(row.last_at), at) < SMALLEST_KEPT) dropPick.run(String(row.prefix), String(row.title_key));
    }
    database.exec('COMMIT;');
  } catch (error) {
    database.exec('ROLLBACK;');
    throw error;
  }
};

// Per title, the 95% lower bound on the share of this text's picks that went to it, so a few picks count for little.
export const pastPickValues = (database: DatabaseSync, cleaned: string, at: number): Map<string, number> => {
  const values = new Map<string, number>();
  const total = database.prepare('SELECT picks, last_at FROM search_prefixes WHERE prefix = ?').get(cleaned);
  if (total === undefined) return values;
  const n = faded(Number(total.picks), Number(total.last_at), at);
  if (n <= 0) return values;
  for (const row of database.prepare('SELECT title_key, picks, last_at FROM search_prefix_picks WHERE prefix = ?').all(cleaned)) {
    const p = Math.min(1, faded(Number(row.picks), Number(row.last_at), at) / n);
    const value = (p + Z ** 2 / (2 * n) - Z * Math.sqrt(p * (1 - p) / n + Z ** 2 / (4 * n ** 2))) / (1 + Z ** 2 / n);
    values.set(String(row.title_key), Math.max(0, value));
  }
  return values;
};
