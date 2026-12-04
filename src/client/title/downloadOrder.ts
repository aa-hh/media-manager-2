// The words and box looks of a season pack's download order, on the title page and at the pick. No runtime imports, so
// the tests load this file from source.
import type { Pack, PackEpisode } from '../downloads/model';
import type { EpisodeDetail, SeriesDetail, SeriesWatch } from '../library/api';
import type { HeaderPlay } from './playLine';

export type BoxLook = 'ready' | 'owned' | 'first' | 'next' | 'later' | 'even' | 'unavailable';

const code = (episodeNumber: number) => `E${String(episodeNumber).padStart(2, '0')}`;

const joined = (parts: string[]) => (parts.length <= 1 ? parts.join('') : `${parts.slice(0, -1).join(', ')} and ${parts[parts.length - 1]}`);

/** "E04", "E09 and E10", "E01, E03 and E05"; three or more in a row read "E20 to E22". Keeps the given order. */
export const episodeList = (numbers: number[]): string => {
  const parts: string[] = [];
  for (let start = 0; start < numbers.length;) {
    let end = start;
    while (end + 1 < numbers.length && numbers[end + 1] === numbers[end] + 1) end += 1;
    if (end - start >= 2) {
      parts.push(`${code(numbers[start])} to ${code(numbers[end])}`);
      start = end + 1;
    } else {
      parts.push(code(numbers[start]));
      start += 1;
    }
  }
  return joined(parts);
};

// An imported episode plays once Plex lists it; with no Plex watch data (Jellyfin, Plex off or unreachable) it plays once imported.
// null means Plex answered but has no entry for the show yet, so it waits for Plex like a missing episode.
const plays = (watch: SeriesWatch, episodeId: number) => watch !== null && (watch.kind !== 'ok' || watch.episodes[String(episodeId)] !== undefined);

/** The box for one episode of a live pack. A finished episode Plex cannot play yet stays dark in order mode. */
export const boxLook = (pack: Pack, episode: PackEpisode, watch: SeriesWatch): BoxLook => {
  if (episode.owned) return 'owned';
  if (episode.state === 'unavailable') return 'unavailable';
  if (episode.state === 'imported' && plays(watch, episode.episodeId)) return 'ready';
  if (episode.state === 'imported' || episode.state === 'adding' || episode.state === 'downloaded') return pack.mode === 'order' ? 'first' : 'even';
  return episode.state;
};

/** Only an episode still downloading can be got first. */
export const canGetFirst = (episode: PackEpisode) => ['even', 'first', 'next', 'later'].includes(episode.state);

export type RowStatus = { label: string; variant: 'best' | 'neutral' | 'live'; percent?: number };

/** The episode row's status while its pack is live; null keeps today's status (owned and unavailable episodes). */
export const rowStatus = (episode: PackEpisode, watch: SeriesWatch): RowStatus | null => {
  if (episode.owned || episode.state === 'unavailable') return null;
  if (episode.state === 'imported' && plays(watch, episode.episodeId)) return { label: 'Ready to play', variant: 'best' };
  if (episode.state === 'imported' || episode.state === 'adding') return { label: 'Adding to Plex', variant: 'neutral' };
  if (episode.state === 'downloaded') return { label: 'Downloaded, plays when the season finishes', variant: 'neutral' };
  return episode.percent === null ? { label: 'Downloading', variant: 'live' } : { label: `Downloading ${episode.percent}%`, variant: 'live', percent: episode.percent };
};

/** N: boxes drawn ready or owned. M: episodes not unavailable. */
const counts = (pack: Pack, watch: SeriesWatch) => ({
  ready: pack.episodes.filter((episode) => ['ready', 'owned'].includes(boxLook(pack, episode, watch))).length,
  total: pack.episodes.filter((episode) => episode.state !== 'unavailable').length,
});

const capital = (text: string) => text.charAt(0).toUpperCase() + text.slice(1);

/** The sentence on the line under a downloading season. */
export const lineSentence = (pack: Pack, watch: SeriesWatch): string => {
  const { ready, total } = counts(pack, watch);
  if (pack.mode === 'all') {
    if (pack.automatic && ready === 0) return 'Found automatically, so it uses what this show had last time. Every aired episode is downloading side by side.';
    return `${ready === 0 ? 'Nothing ready yet.' : `${ready} of ${total} ready to watch.`} All ${total} aired episodes are downloading side by side.`;
  }
  const opening = ready === 0 ? 'Nothing ready yet.' : `${ready} of ${total} ready to watch.`;
  const onHigh = (verb: 'first' | 'next') => (pack.first.length === 0 ? 'Every episode still downloads.'
    : `${episodeList(pack.first)} ${pack.first.length === 1 ? 'comes' : 'come'} ${verb}; every episode still downloads.`);
  const adding = pack.episodes
    .filter((episode) => !episode.owned && (episode.state === 'adding' || (episode.state === 'imported' && !plays(watch, episode.episodeId))))
    .map((episode) => episode.episodeNumber);
  if (adding.length > 0) return `${opening} ${episodeList(adding)} ${adding.length === 1 ? 'is' : 'are'} being added to Plex. ${onHigh('next')}`;
  const hint = total > 12 ? '' : ' Click an episode to get it first.';
  if (pack.clicked || total > 12) return `${opening} ${capital(onHigh('first'))}${hint}`;
  return `${opening} Darker episodes come first; every episode still downloads.${hint}`;
};

/** The season row while its pack is live: "Downloading 3 of 8" and "10 episodes · 8 aired · 3 on disk". */
export const seasonLine = (pack: Pack, watch: SeriesWatch, episodes: Array<Pick<EpisodeDetail, 'airDate'>>, onDisk: number, now: number) => {
  const { ready, total } = counts(pack, watch);
  const aired = episodes.filter((episode) => episode.airDate !== null && Date.parse(episode.airDate) <= now).length;
  return { status: `Downloading ${ready} of ${total}`, counts: `${episodes.length} episodes · ${aired} aired · ${onDisk} on disk` };
};

/** The header's Play line for an episode in a live pack's season: "Episode 1 is ready · The Keeper's Log · 52 min". */
export const packHeaderLine = (play: HeaderPlay, episode: Pick<EpisodeDetail, 'episodeNumber' | 'title'>, pack: Pack | undefined, watch: SeriesWatch): HeaderPlay => {
  if (pack === undefined || play.resumeAtMs !== null) return play;
  const { ready, total } = counts(pack, watch);
  return { ...play, line1: [`Episode ${episode.episodeNumber} is ready`, episode.title, play.line2].filter((part) => part != null && part !== '').join(' · '), line2: `${ready} of ${total} ready to watch` };
};

/**
 * The header when nothing on the page can play and the next episode Plex's watch data names sits in a season with no
 * files: a disabled "Play S2 E1", "Season 2 isn't downloaded yet". Null when it does not apply, and always without
 * Plex watch data.
 */
export const notDownloadedPlay = (
  episodes: Array<Pick<EpisodeDetail, 'id' | 'seasonNumber' | 'episodeNumber' | 'hasFile'>>,
  watch: SeriesWatch,
  packs: Pack[],
  canPlay: boolean,
): { label: string; line1: string; line2: string } | null => {
  const plexNext = watch !== null && watch.kind === 'ok' ? watch.nextEpisode : null;
  if (canPlay || plexNext === null) return null;
  const next = episodes.find((episode) => episode.seasonNumber === plexNext.seasonNumber && episode.episodeNumber === plexNext.episodeNumber);
  if (next === undefined || episodes.some((episode) => episode.seasonNumber === next.seasonNumber && episode.hasFile)) return null;
  const pack = packs.find((candidate) => candidate.seasonNumber === next.seasonNumber);
  const packEpisode = pack?.episodes.find((episode) => episode.episodeId === next.id);
  const ready = pack !== undefined && packEpisode !== undefined && boxLook(pack, packEpisode, watch) === 'ready';
  return {
    label: `Play S${next.seasonNumber} E${next.episodeNumber}`,
    line1: `Season ${next.seasonNumber} isn't downloaded yet`,
    line2: pack !== undefined && !ready ? 'Nothing ready yet' : 'Pick a season pack below to start',
  };
};

export type PickEpisode = { episodeNumber: number; aired: boolean; inPack: boolean; owned: boolean };

const tailOf = (episodes: PickEpisode[]) => {
  const notAired = episodes.filter((episode) => !episode.aired).map((episode) => episode.episodeNumber);
  const notInPack = episodes.filter((episode) => episode.aired && !episode.inPack).map((episode) => episode.episodeNumber);
  const isAre = (numbers: number[]) => (numbers.length === 1 ? 'is' : 'are');
  const hasHave = (numbers: number[]) => (numbers.length === 1 ? 'has' : 'have');
  if (notAired.length > 0 && notInPack.length > 0) return ` ${episodeList(notInPack)} ${isAre(notInPack)} not in this pack; ${episodeList(notAired)} ${hasHave(notAired)} not aired.`;
  if (notAired.length > 0) return ` ${episodeList(notAired)} ${hasHave(notAired)} not aired yet.`;
  if (notInPack.length > 0) return ` ${episodeList(notInPack)} ${isAre(notInPack)} not in this pack.`;
  return '';
};

/**
 * The Pick's preview before a grab: where In order starts, the boxes and the sentence. list: none of the season is on
 * disk, so it starts at the lowest aired episode. dialog: Replace starts at the pack's first episode, Keep (second) at the
 * first episode without a file, and draws the files you have as owned.
 */
export const pickPreview = ({ choice, place, version, episodes }: {
  choice: 'all' | 'order';
  place: 'list' | 'dialog';
  version?: 'replace' | 'second';
  episodes: PickEpisode[];
}) => {
  const keep = place === 'dialog' && version === 'second';
  const sorted = [...episodes].sort((a, b) => a.episodeNumber - b.episodeNumber);
  const available = sorted.filter((episode) => episode.aired && episode.inPack);
  const moving = available.filter((episode) => !(keep && episode.owned));
  const start = (keep ? moving[0] : available[0])?.episodeNumber ?? sorted[0]?.episodeNumber ?? 1;
  const ordered = [...moving.filter((episode) => episode.episodeNumber >= start), ...moving.filter((episode) => episode.episodeNumber < start)];
  const rank = new Map(ordered.map((episode, index) => [episode.episodeNumber, index]));
  const boxes = sorted.map((episode): { episodeNumber: number; look: BoxLook } => {
    const look: BoxLook = !(episode.aired && episode.inPack) ? 'unavailable'
      : keep && episode.owned ? 'owned'
        : choice === 'all' ? 'even'
          : rank.get(episode.episodeNumber)! < 2 ? 'first' : rank.get(episode.episodeNumber)! < 4 ? 'next' : 'later';
    return { episodeNumber: episode.episodeNumber, look };
  });
  let sentence: string;
  if (choice === 'all') sentence = 'Every episode downloads side by side, and they finish around the same time.';
  else if (place === 'list') sentence = 'Darker episodes come first. Every episode still downloads; only the order changes.';
  else if (keep) {
    const owned = available.filter((episode) => episode.owned).map((episode) => episode.episodeNumber);
    sentence = moving.length === 0 || owned.length === 0 ? 'Every episode still downloads; only the order changes.'
      : `You have ${episodeList(owned)}, so it starts at ${code(start)}. ${owned.length === 1 ? 'Its new version comes' : 'Their new versions come'} last. Every episode still downloads; only the order changes.`;
  } else {
    const first = ordered.slice(0, 2).map((episode) => episode.episodeNumber);
    sentence = `Replacing starts from scratch, so ${episodeList(first)} ${first.length === 1 ? 'comes' : 'come'} first. Your current files play until their replacements arrive. Every episode still downloads.`;
  }
  return { start, boxes, sentence: `${sentence}${tailOf(sorted)}` };
};

/** The pick saves the show's choice only when it is known: the saved choice was read, or the owner clicked the toggle. */
export const orderChoiceKnown = (answered: boolean, clicked: boolean) => answered || clicked;

type Bookmarks = Pick<SeriesDetail, 'episodes' | 'seasons'>;

/** A re-read of the show brings its files and counts, but each episode and season keeps the page's own monitored bookmark. */
export const keepMonitored = (current: Bookmarks, reread: Bookmarks): Bookmarks => {
  const episodes = new Map(current.episodes.map((episode) => [episode.id, episode.monitored]));
  const seasons = new Map(current.seasons.map((season) => [season.seasonNumber, season.monitored]));
  return {
    episodes: reread.episodes.map((episode) => ({ ...episode, monitored: episodes.get(episode.id) ?? episode.monitored })),
    seasons: reread.seasons.map((season) => ({ ...season, monitored: seasons.get(season.seasonNumber) ?? season.monitored })),
  };
};
