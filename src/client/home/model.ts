// Pure rules for the Home rows and the featured card. The only runtime import is library/watch so the tests can load this file from source.
import type { ContinueWatchingItem, LibraryTitle, LibraryWatch, TitleWatch } from '../library/api';
import { continueMeta, minutesText, watchMarks } from '../library/watch';

export type HomeTile = { title: LibraryTitle; item?: ContinueWatchingItem; path: string; status?: string; watched?: number };
export type HomeRow = { key: 'continue' | 'recent' | 'not-watched'; heading: string; tiles: HomeTile[] };

const ROW_LIMIT = 20;

/** A show opens its watch page, at the episode when Continue watching names one; a film opens its own. */
export const detailsPath = (title: LibraryTitle, item?: ContinueWatchingItem): string => {
  if (title.type === 'movie') return `/watch/movie/${title.id}`;
  const episode = item?.episode;
  return `/watch/show/${title.id}${episode ? `?season=${episode.seasonNumber}&episode=${episode.episodeNumber}` : ''}`;
};

// The TV app's rule: in Plex and never started.
const notStarted = (watch: TitleWatch): boolean =>
  watch === null ? false
    : watch.kind === 'show' ? watch.leafCount > 0 && watch.viewedLeafCount === 0
      : watch.viewCount === 0 && watch.viewOffsetMs === null;

export const homeRows = (titles: LibraryTitle[], watch: LibraryWatch): HomeRow[] => {
  if (watch.kind !== 'ok') return [];
  const byKey = new Map(titles.map((title) => [`${title.service}:${title.id}`, title]));

  const seen = new Set<string>();
  const continueTiles = watch.continueWatching.flatMap((item): HomeTile[] => {
    const key = `${item.service}:${item.id}`;
    const title = byKey.get(key);
    if (title === undefined || seen.has(key)) return [];
    seen.add(key);
    return [{ title, item, path: detailsPath(title, item), status: continueMeta(item), watched: watchMarks(title.watch, item).watched ?? 0 }];
  });

  const recentTiles = [...watch.recentlyAddedTv, ...watch.recentlyAddedFilms]
    .sort((a, b) => b.addedAt - a.addedAt)
    .flatMap((entry): HomeTile[] => {
      const title = byKey.get(`${entry.service}:${entry.id}`);
      return title === undefined ? [] : [{ title, path: detailsPath(title) }];
    })
    .slice(0, ROW_LIMIT);

  const notWatchedTiles = titles
    .filter((title) => notStarted(title.watch))
    .sort((a, b) => (a.added === null ? 1 : 0) - (b.added === null ? 1 : 0) || (b.added ?? '').localeCompare(a.added ?? ''))
    .slice(0, ROW_LIMIT)
    .map((title): HomeTile => ({ title, path: detailsPath(title) }));

  const rows: HomeRow[] = [
    { key: 'continue', heading: 'Continue watching', tiles: continueTiles },
    { key: 'recent', heading: 'Recently added', tiles: recentTiles },
    { key: 'not-watched', heading: 'Not watched yet', tiles: notWatchedTiles },
  ];
  return rows.filter((row) => row.tiles.length > 0);
};

/** The featured card: the first thing being watched, else the newest addition. */
export const featuredTile = (rows: HomeRow[]): HomeTile | null =>
  rows.find((row) => row.key === 'continue')?.tiles[0] ?? rows.find((row) => row.key === 'recent')?.tiles[0] ?? null;

/** "S2 E5 · Lamp Room · 31 min left", "1 h 4 min left"; without an episode entry, the year. */
export const featuredLine = (tile: HomeTile): string | undefined => {
  const { item } = tile;
  if (item === undefined) return tile.title.year === null ? undefined : String(tile.title.year);
  const resumed = item.viewOffsetMs !== null && item.viewOffsetMs > 0 && item.durationMs !== null && item.durationMs > 0;
  const time = item.durationMs === null ? null
    : resumed ? `${minutesText(item.durationMs - item.viewOffsetMs!)} left` : minutesText(item.durationMs);
  const parts = [
    item.episode === null ? null : `S${item.episode.seasonNumber} E${item.episode.episodeNumber}`,
    item.episode?.title ?? null,
    time,
  ].filter((part) => part !== null);
  return parts.length === 0 ? undefined : parts.join(' · ');
};
