// Orders search results for typed text. Pure: no database, no clock; the caller
// passes cleaned text, the titles found and the time to measure release dates from.
// The rules and weights are docs/research/search/ranking-spec.md.

// Only text similarity, length penalty, popularity, new or upcoming and past picks are
// computed so far; the other five add nothing until their inputs exist.
export const SEARCH_WEIGHTS = {
  textSimilarity: 0.35,
  lengthPenalty: 0.10,
  recentlyWatched: 0.30,
  popularity: 0.30,
  pastPicks: 0.20,
  watchlist: 0.20,
  recentlyDownloaded: 0.15,
  trending: 0.10,
  newOrUpcoming: 0.10,
  directorOrCast: 0.10,
} as const;

export type SearchCandidate = {
  key: string;
  owned: boolean;
  sortTitle: string;
  names: { name: string; weight: number }[];
  votes: number | null;
  releasedAt: number | null;
  nextReleaseAt: number | null;
  // The 1-based place a remote service gave it; lets a title our text check cannot explain stay listed.
  position?: number;
  // 0 to 1: how often the owner opened this title after typing this text before.
  pastPicks?: number;
  // TMDB's popularity figure, used only when there are no votes.
  popularity?: number | null;
};

export type RankedCandidate<T extends SearchCandidate> = {
  candidate: T;
  share: number;
  level: number;
  score: number;
  // The values the score used, before their weights.
  inputs: { similarity: number; penalty: number; popularity: number; newness: number; pastPicks: number };
};

const DAY_MS = 24 * 60 * 60 * 1000;
const NEWNESS_HALF_LIFE_MS = 180 * DAY_MS;
const VOTES_FOR_FULL_POPULARITY = 1_000_000;

// Inserted, deleted and replaced letters count one each, and so does a swap of two neighbours.
const distance = (a: string, b: string): number => {
  const rows = Array.from({ length: a.length + 1 }, (_, i) => Array.from({ length: b.length + 1 }, (_, j) => (i === 0 ? j : j === 0 ? i : 0)));
  for (let i = 1; i <= a.length; i += 1) {
    for (let j = 1; j <= b.length; j += 1) {
      const cost = a[i - 1] === b[j - 1] ? 0 : 1;
      rows[i][j] = Math.min(rows[i - 1][j] + 1, rows[i][j - 1] + 1, rows[i - 1][j - 1] + cost);
      if (i > 1 && j > 1 && a[i - 1] === b[j - 2] && a[i - 2] === b[j - 1]) {
        rows[i][j] = Math.min(rows[i][j], rows[i - 2][j - 2] + 1);
      }
    }
  }
  return rows[a.length][b.length];
};

const matches = (typed: string, word: string): boolean => {
  if (word.startsWith(typed)) return true;
  const allowance = typed.length >= 7 ? 2 : typed.length >= 4 ? 1 : 0;
  if (allowance === 0) return false;
  if (distance(typed, word) <= allowance) return true;
  // A dropped or added letter mid-word shifts where the typed part ends, so try the name word cut a little shorter or longer.
  for (let length = typed.length - allowance; length <= typed.length + allowance; length += 1) {
    if (distance(typed, word.slice(0, length)) <= allowance) return true;
  }
  return false;
};

const runs = (text: string): Set<string> => {
  const found = new Set<string>();
  for (let i = 0; i + 3 <= text.length; i += 1) found.add(text.slice(i, i + 3));
  return found;
};

const dice = (a: Set<string>, b: Set<string>): number => {
  if (a.size === 0 || b.size === 0) return 0;
  let shared = 0;
  for (const run of a) if (b.has(run)) shared += 1;
  return (2 * shared) / (a.size + b.size);
};

// 0 to 1: vote counts when there are any, otherwise TMDB's popularity figure, which counts as full at 300.
export const popularityValue = (votes: number | null, popularity: number | null | undefined): number => {
  if (votes !== null && votes > 0) return Math.min(1, Math.log(1 + votes) / Math.log(1 + VOTES_FOR_FULL_POPULARITY));
  if (popularity !== null && popularity !== undefined) return Math.min(1, Math.log(1 + popularity) / Math.log(301));
  return 0;
};

const fade = (now: number, at: number): number => 2 ** (-Math.abs(now - at) / NEWNESS_HALF_LIFE_MS);

export const rankSearch = <T extends SearchCandidate>(text: string, candidates: T[], now: number): RankedCandidate<T>[] => {
  if (text === '') return [];
  const typed = text.split(' ');
  const textRuns = runs(text);
  const ranked: RankedCandidate<T>[] = [];
  for (const candidate of candidates) {
    let best: { share: number; level: number; similarity: number; penalty: number; text: number } | undefined;
    for (const { name, weight } of candidate.names) {
      const words = name.split(' ');
      const share = typed.filter((word) => words.some((nameWord) => matches(word, nameWord))).length / typed.length;
      const level = name === text ? 4
        : name.startsWith(text) ? 3
        : typed.every((word) => words.some((nameWord) => nameWord.startsWith(word))) ? 2
        : name.includes(text) ? 1
        : 0;
      const similarity = dice(textRuns, runs(name)) * weight;
      const penalty = name.length === 0 ? 0 : Math.max(0, (name.length - text.length) / name.length);
      const textScore = level + SEARCH_WEIGHTS.textSimilarity * similarity - SEARCH_WEIGHTS.lengthPenalty * penalty;
      if (best === undefined || share > best.share || (share === best.share && textScore > best.text)) {
        best = { share, level, similarity, penalty, text: textScore };
      }
    }
    if (best === undefined || (best.share === 0 && best.level === 0)) {
      if (candidate.position === undefined) continue;
      best = { share: 0, level: 0, similarity: 1 / (1 + candidate.position), penalty: 0, text: 0 };
    }
    const popularity = popularityValue(candidate.votes, candidate.popularity);
    const dates = [candidate.releasedAt, candidate.nextReleaseAt].filter((at): at is number => at !== null);
    const newness = dates.length === 0 ? 0 : Math.max(...dates.map((at) => fade(now, at)));
    const pastPicks = candidate.pastPicks ?? 0;
    const score = best.level
      + SEARCH_WEIGHTS.textSimilarity * best.similarity
      - SEARCH_WEIGHTS.lengthPenalty * best.penalty
      + SEARCH_WEIGHTS.popularity * popularity
      + SEARCH_WEIGHTS.newOrUpcoming * newness
      + SEARCH_WEIGHTS.pastPicks * pastPicks;
    ranked.push({
      candidate,
      share: best.share,
      level: best.level,
      score,
      inputs: { similarity: best.similarity, penalty: best.penalty, popularity, newness, pastPicks },
    });
  }
  const order = (a: string, b: string) => (a < b ? -1 : a > b ? 1 : 0);
  return ranked.sort((a, b) =>
    b.share - a.share
    || Number(b.candidate.owned) - Number(a.candidate.owned)
    || b.score - a.score
    || order(a.candidate.sortTitle, b.candidate.sortTitle)
    || order(a.candidate.key, b.candidate.key));
};
