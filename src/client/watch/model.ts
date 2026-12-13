// Pure rules for the watch screens (show and film). Runtime imports are library/watch.ts and title/playLine.ts only,
// so the tests can load this file from source with those two imports swapped.
import type { EpisodeDetail, MovieWatch, Playable, SeriesDetail, SeriesWatch } from '../library/api';
import { minutesText } from '../library/watch';
import { itemMarks, nextEpisode, playableEpisode } from '../title/playLine';

export type EpisodeState = 'not-aired' | 'not-on-disk' | 'partly' | 'watched' | 'unwatched';

/** One episode's card state, first match wins; `now` is injected so the tests need no clock. The air date is Sonarr's full UTC time;
 *  an episode with none counts as not aired only when Plex cannot play it. */
export const episodeState = (episode: EpisodeDetail, watch: SeriesWatch, now: Date = new Date()): EpisodeState => {
  const playable = playableEpisode(episode, watch);
  if (episode.airDate === null ? playable === undefined : Date.parse(episode.airDate) > now.getTime()) return 'not-aired';
  if (playable === undefined) return 'not-on-disk';
  if (itemMarks(playable).watched !== undefined) return 'partly';
  return playable.viewCount > 0 ? 'watched' : 'unwatched';
};

/** Numbered seasons ascending, specials (season 0) last. */
export const seasonOrder = (episodes: Array<Pick<EpisodeDetail, 'seasonNumber'>>): number[] =>
  [...new Set(episodes.map((episode) => episode.seasonNumber))].sort((a, b) => (a === 0 ? 1 : 0) - (b === 0 ? 1 : 0) || a - b);

export const seasonName = (seasonNumber: number) => (seasonNumber === 0 ? 'Specials' : `Season ${seasonNumber}`);

/** Every episode in one row: seasons in `seasonOrder`, episodes by number within each. */
export const episodesInOrder = (episodes: EpisodeDetail[]): EpisodeDetail[] => {
  const order = seasonOrder(episodes);
  return [...episodes].sort((a, b) => order.indexOf(a.seasonNumber) - order.indexOf(b.seasonNumber) || a.episodeNumber - b.episodeNumber);
};

/** Only an episode Plex can play takes over the hero; a dimmed one (not aired, not on disk) does not. */
export const mayTakeHero = (state: EpisodeState | undefined) => state === 'watched' || state === 'partly' || state === 'unwatched';

/** The episode a season name selects: the season's first playable episode, else its first episode. `episodes` is in row order. */
export const seasonEpisode = (episodes: EpisodeDetail[], states: Map<number, EpisodeState>, seasonNumber: number): EpisodeDetail | undefined => {
  const inSeason = episodes.filter((episode) => episode.seasonNumber === seasonNumber);
  return inSeason.find((episode) => mayTakeHero(states.get(episode.id))) ?? inSeason[0];
};

/** An episode not watched at all keeps its summary behind "Show description" until revealed. */
export const descriptionHidden = (state: EpisodeState | undefined, revealed: boolean) => state !== 'watched' && state !== 'partly' && !revealed;

/** The episode the screen opens on: the address's ?season=&episode=, else Plex's next episode, else the first one in season order. */
export const openingEpisode = (episodes: EpisodeDetail[], watch: SeriesWatch, search: string): EpisodeDetail | undefined => {
  const params = new URLSearchParams(search);
  const season = params.get('season');
  const number = params.get('episode');
  if (season !== null && number !== null) {
    const named = episodes.find((episode) => String(episode.seasonNumber) === season && String(episode.episodeNumber) === number);
    if (named !== undefined) return named;
  }
  const next = nextEpisode(episodes, watch);
  if (next !== undefined) return next;
  return episodesInOrder(episodes)[0];
};

/** The main button's words, and whether "Play from start" is offered (only when partly watched). */
export type PlayButton = { label: string; resume: boolean };

const leftText = (playable: Playable, runtimeMinutes: number | null) => {
  const total = playable.durationMs ?? (runtimeMinutes !== null && runtimeMinutes > 0 ? runtimeMinutes * 60_000 : null);
  return total === null ? null : `${minutesText(total - playable.viewOffsetMs!)} left`;
};

/** "Resume S2 E5 · 31 min left" when partly watched, else "Play S1 E1". */
export const episodeButton = (episode: EpisodeDetail, playable: Playable): PlayButton => {
  const code = `S${episode.seasonNumber} E${episode.episodeNumber}`;
  if (itemMarks(playable).watched === undefined) return { label: `Play ${code}`, resume: false };
  const left = leftText(playable, episode.runtime);
  return { label: left === null ? `Resume ${code}` : `Resume ${code} · ${left}`, resume: true };
};

/**
 * An episode card's second line: "Not aired yet", "Not downloaded", "Not in Plex yet" (Sonarr has the file, Plex has no
 * playable item), "31 min left", else the length ("49 min"); empty when unknown.
 */
export const episodeMeta = (episode: EpisodeDetail, state: EpisodeState, playable: Playable | undefined): string => {
  if (state === 'not-aired') return 'Not aired yet';
  if (state === 'not-on-disk' || playable === undefined) return episode.hasFile ? 'Not in Plex yet' : 'Not downloaded';
  if (state === 'partly') return leftText(playable, episode.runtime) ?? '';
  const total = playable.durationMs ?? (episode.runtime !== null && episode.runtime > 0 ? episode.runtime * 60_000 : null);
  return total === null ? '' : minutesText(total);
};

/** "Resume · 31 min left" when partly watched, else "Play". */
export const movieButton = (watch: MovieWatch, runtimeMinutes: number | null): PlayButton | null => {
  if (watch === null || watch.kind !== 'ok') return null;
  const { kind: _kind, machineIdentifier: _machine, ...playable } = watch; // itemMarks builds its own kind
  if (itemMarks(playable).watched === undefined) return { label: 'Play', resume: false };
  const left = leftText(playable, runtimeMinutes);
  return { label: left === null ? 'Resume' : `Resume · ${left}`, resume: true };
};

/** A film counts as watched when Plex marks it played; a film Plex cannot answer for is not watched. */
export const movieWatched = (watch: MovieWatch): boolean => {
  if (watch === null || watch.kind !== 'ok') return false;
  const { kind: _kind, machineIdentifier: _machine, ...playable } = watch; // itemMarks builds its own kind
  return itemMarks(playable).watchMark === 'played';
};

/** The version Play starts: the one picked on this screen while it is still this item's and still listed, else Plex's default. */
export const pickedVersion = (playable: Playable, picked: { ratingKey: string; mediaIndex: number } | null): number =>
  picked !== null && picked.ratingKey === playable.ratingKey && playable.versions.some((version) => version.mediaIndex === picked.mediaIndex)
    ? picked.mediaIndex
    : playable.mediaIndex;

/** An unwatched episode shows a show picture in place of its still: the list rotated by episode id, else the season's hero. */
export const unwatchedPicture = (episode: Pick<EpisodeDetail, 'id'>, fanArtUrls: string[] | undefined, seasonHeroUrl: string | null | undefined): string | null =>
  fanArtUrls !== undefined && fanArtUrls.length > 0 ? fanArtUrls[episode.id % fanArtUrls.length] : seasonHeroUrl ?? null;

const TMDB_IMAGE = /^https:\/\/image\.tmdb\.org\/t\/p\/[^/]+\/([^/]+)$/;

/** A cast photo at the size it is drawn, through our saved-image route: any TMDB size becomes our w185 copy, as a show's cast already uses. */
export const castPhotoUrl = (url: string | null): string | null => {
  const file = url === null ? undefined : TMDB_IMAGE.exec(url)?.[1];
  return file === undefined ? url : `/api/images/tmdb/w185/${file}`;
};

export type RatingEntry = { site: string; text: string };

// A film has one rating per site; the film's own header prints them the same way (TitleHeader.tsx movieRatingValue).
const siteText = (site: string, value: number) => {
  if (site === 'tmdb') return `${Math.round(value * 10)}%`;
  if (site === 'rottenTomatoes' || site === 'rottenTomatoesAudience') return `${value}%`;
  if (site === 'metacritic') return String(value);
  return value.toFixed(1);
};

const entries = (sites: readonly string[], ratings: Record<string, { value: number } | null>): RatingEntry[] =>
  sites.flatMap((site) => (ratings[site] == null ? [] : [{ site, text: siteText(site, ratings[site].value) }]));

export const showRatings = (ratingsBySite: SeriesDetail['ratingsBySite']): RatingEntry[] =>
  entries(['imdb', 'rottenTomatoes', 'rottenTomatoesAudience', 'metacritic'], ratingsBySite);

export const movieRatings = (ratings: Record<'imdb' | 'tmdb' | 'trakt' | 'rottenTomatoes' | 'metacritic', { value: number } | null>): RatingEntry[] =>
  entries(['imdb', 'tmdb', 'trakt', 'rottenTomatoes', 'metacritic'], ratings);
