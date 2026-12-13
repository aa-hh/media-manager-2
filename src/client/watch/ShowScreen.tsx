// A show's watch screen (W1, W2): https://www.figma.com/design/dFQMjELOx6ObLS0qOG3NCF/?node-id=100-7588, node-id=100-8200
import { Check, CircleCheck, Ellipsis, Play, RotateCcw, RotateCw, Settings } from 'lucide-react';
import { use, useCallback, useEffect, useLayoutEffect, useRef, useState, type KeyboardEvent, type MouseEvent, type ReactNode } from 'react';
import { Button } from '@/components/ui/button';
import { Callout } from '@/components/ui/callout';
import {
  DropdownMenu, DropdownMenuContent, DropdownMenuGroup, DropdownMenuGroupLabel, DropdownMenuRadioGroup, DropdownMenuRadioItem, DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu';
import { Skeleton } from '@/components/ui/skeleton';
import { Tabs, TabsList } from '@/components/ui/tabs-trigger';
import { WatchCast, type WatchCastMember } from '@/components/ui/watch-cast';
import { WatchEpisodeCard } from '@/components/ui/watch-episode-card';
import { WatchHero } from '@/components/ui/watch-hero';
import { WatchRatings } from '@/components/ui/watch-ratings';
import { WatchSeasonTab } from '@/components/ui/watch-season-tab';
import { Arrival } from '../Arrival';
import { inDesktopApp } from '../desktopBridge';
import { useWatchChange } from '../downloads/useDownloads';
import { getJson, postJson, type EpisodeDetail, type Playable, type SeriesDetail, type SeriesWatch } from '../library/api';
import { plexWebUrl, type StartFrom } from '../library/watch';
import { forceDarkTheme } from '../lib/theme';
import { MediaServerContext } from '../mediaServer';
import { navigate, preloadImages, useLocation, useScreenReady } from '../navigation';
import { itemMarks, nextEpisode, playableEpisode, titlePlayMode } from '../title/playLine';
import { relativeAirDate } from '../title/rows';
import { startOnPage } from '../title/TitlePlay';
import {
  descriptionHidden, episodeButton, episodeMeta, episodesInOrder, episodeState, mayTakeHero, openingEpisode, pickedVersion, seasonEpisode, seasonName, seasonOrder, showRatings,
  unwatchedPicture,
} from './model';

type Detail = SeriesDetail & { watch: SeriesWatch };
type Load = { kind: 'loading' } | { kind: 'failed'; message: string } | { kind: 'ready'; detail: Detail; openingId: number | null };
/** The episode the hero shows; `season` when it came from a season name rather than an episode. */
type Hero = { id: number; season: boolean };

// Cards from the opening one onwards that fit a wide window load at once; the rest wait until scrolled near.
const EAGER_CARDS = 6;

const failureText = (error: unknown) => {
  const reason = error instanceof Error ? error.message : '';
  if (reason === 'not_configured') return "Sonarr isn't connected yet.";
  if (reason === 'rejected') return 'Sonarr refused the API key.';
  if (reason === 'not_found') return "Sonarr doesn't know this show.";
  return "Sonarr didn't answer.";
};

/** A link drawn as a button; a modified or middle click is left to the browser, so it still opens in a new tab. */
export const followLink = (path: string) => (event: MouseEvent<HTMLAnchorElement>) => {
  if (event.metaKey || event.ctrlKey || event.shiftKey || event.button !== 0) return;
  event.preventDefault();
  navigate(path);
};

/** Mark watched or unwatched in Plex: one at a time, then the watch status is read again. Returns the error line, if any. */
export const useMarkWatched = (onUnauthenticated: () => void, reread: () => Promise<unknown>) => {
  const busy = useRef(false);
  const [marking, setMarking] = useState(false);
  const [error, setError] = useState<{ key: string; text: string } | null>(null);
  const mark = async (key: string, path: string, watched: boolean) => {
    if (busy.current) return;
    busy.current = true;
    setMarking(true);
    setError(null);
    try {
      const response = await postJson(path, { watched });
      if (response.status === 401) onUnauthenticated();
      else if (!response.ok) setError({ key, text: 'Plex didn’t answer.' });
      else await reread();
    } catch {
      setError({ key, text: 'Can’t reach Media Manager.' });
    } finally {
      busy.current = false;
      setMarking(false);
    }
  };
  return { marking, error, mark };
};

/** One Play at a time: the controller while the desktop player opens; leaving the screen cancels it until the player is up. */
export const usePlay = () => {
  const [running, setRunning] = useState<AbortController | null>(null);
  useEffect(() => () => running?.abort(), [running]);
  const start = (run: (signal: AbortSignal) => Promise<unknown>) => {
    if (running !== null) return;
    const controller = new AbortController();
    setRunning(controller);
    run(controller.signal)
      .catch(() => undefined)
      .finally(() => setRunning((current) => (current === controller ? null : current)));
  };
  return { playing: running !== null, start };
};

/** The hero's ••• button: the Version picker, for an item with two or more versions. Picking closes the menu. */
export function PlaybackSettings({ versions, value, onChange }: {
  versions: Playable['versions'];
  value: number;
  onChange: (mediaIndex: number) => void;
}) {
  return (
    <DropdownMenu>
      <DropdownMenuTrigger render={<Button variant="outline" size="large" iconOnly icon={<Ellipsis />} aria-label="Playback settings" title="Playback settings" />} />
      <DropdownMenuContent>
        <DropdownMenuGroup>
          <DropdownMenuGroupLabel>Version</DropdownMenuGroupLabel>
          <DropdownMenuRadioGroup value={String(value)} onValueChange={(picked) => onChange(Number(picked))}>
            {versions.map((version) => (
              <DropdownMenuRadioItem key={version.mediaIndex} value={String(version.mediaIndex)} closeOnClick>{version.label}</DropdownMenuRadioItem>
            ))}
          </DropdownMenuRadioGroup>
        </DropdownMenuGroup>
      </DropdownMenuContent>
    </DropdownMenu>
  );
}

export const watchSkeleton = (
  <div role="status" aria-label="Loading" className="flex flex-col gap-4 pt-8">
    <Skeleton className="h-24 w-120" />
    <Skeleton className="h-6 w-75" />
    <Skeleton className="w-130" />
    <Skeleton className="w-110" />
  </div>
);

export function ShowScreen({ onUnauthenticated }: { onUnauthenticated: () => void }) {
  const { pathname, search } = useLocation();
  const raw = Number(pathname.split('/')[3]);
  const id = Number.isInteger(raw) && raw > 0 ? raw : null;
  const [load, setLoad] = useState<Load>({ kind: 'loading' });
  const [attempt, setAttempt] = useState(0);
  const [hero, setHero] = useState<Hero | null>(null);
  const [revealed, setRevealed] = useState<number | null>(null);
  const [cast, setCast] = useState<WatchCastMember[]>([]);
  // The hero's picked version: kept only on this screen, and only while the hero shows that item.
  const [picked, setPicked] = useState<{ ratingKey: string; mediaIndex: number } | null>(null);
  const rowRef = useRef<HTMLDivElement>(null);
  const scrolledOnLoad = useRef(false);
  const mediaServer = use(MediaServerContext).name;

  useLayoutEffect(() => forceDarkTheme(), []);

  useEffect(() => {
    if (id === null) {
      setLoad({ kind: 'failed', message: 'This address names no show.' });
      return;
    }
    setLoad({ kind: 'loading' });
    scrolledOnLoad.current = false;
    const controller = new AbortController();
    getJson<Detail>(`/api/library/series/${id}`, onUnauthenticated, controller.signal)
      // razor: waits at most 300 ms for the title lettering and the opening season's picture, so the screen usually arrives drawn.
      .then(async (detail) => {
        const opening = openingEpisode(detail.episodes, detail.watch, search);
        const season = detail.seasons.find((entry) => entry.seasonNumber === opening?.seasonNumber);
        await preloadImages([detail.logoUrls?.[0], season?.heroUrl], 300);
        if (controller.signal.aborted) return;
        setLoad({ kind: 'ready', detail, openingId: opening?.id ?? null });
        setHero(opening === undefined ? null : { id: opening.id, season: false });
      })
      .catch((error: unknown) => {
        if (!controller.signal.aborted) setLoad({ kind: 'failed', message: failureText(error) });
      });
    return () => controller.abort();
  }, [id, search, onUnauthenticated, attempt]);

  const reread = useCallback(() => (id === null ? Promise.resolve() : getJson<{ watch: SeriesWatch }>(`/api/library/series/${id}`, onUnauthenticated)
    .then(({ watch }) => setLoad((current) => (current.kind === 'ready' && current.detail.id === id ? { ...current, detail: { ...current.detail, watch } } : current)))
    .catch(() => undefined)), [id, onUnauthenticated]);

  // Plex's webhook says this show was played, paused, stopped or watched: its watch status is read again.
  const watched = load.kind === 'ready' ? load.detail.watch : null;
  const watchKey = watched !== null && watched.kind === 'ok' ? watched.ratingKey : null;
  useWatchChange(load.kind !== 'loading', (ratingKey) => ratingKey === null || watchKey === null || ratingKey === watchKey, () => void reread());

  // The cast comes after the screen draws; nothing waits for it, and a failure shows no cast.
  const tmdbId = load.kind === 'ready' ? load.detail.links.tmdbId : null;
  useEffect(() => {
    if (tmdbId === null) return undefined;
    const controller = new AbortController();
    getJson<{ cast?: WatchCastMember[] }>(`/api/library/tmdb/tv/${tmdbId}`, onUnauthenticated, controller.signal)
      .then((reply) => setCast(reply.cast ?? []))
      .catch(() => undefined);
    return () => controller.abort();
  }, [tmdbId, onUnauthenticated]);

  useScreenReady(load.kind !== 'loading');

  const scrollToEpisode = (episodeId: number, smooth: boolean) => {
    const row = rowRef.current;
    const card = row?.querySelector<HTMLElement>(`[data-episode-id="${episodeId}"]`);
    if (row == null || card == null) return;
    const reduced = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    row.scrollTo({ left: card.offsetLeft - Number.parseFloat(getComputedStyle(row).paddingLeft), behavior: smooth && !reduced ? 'smooth' : 'auto' });
  };

  // The row scrolls the opening episode first into view when the row element mounts, which is after Arrival swaps out
  // the skeleton, not when the load turns ready; once per load, so a later hero change never scrolls it back.
  const openingId = load.kind === 'ready' ? load.openingId : null;
  const attachRow = (row: HTMLDivElement | null) => {
    rowRef.current = row;
    if (row === null || openingId === null || scrolledOnLoad.current) return;
    scrolledOnLoad.current = true;
    scrollToEpisode(openingId, false);
  };

  const { marking, error: markError, mark } = useMarkWatched(onUnauthenticated, reread);
  const { playing, start } = usePlay();

  let content: ReactNode = null;
  if (load.kind === 'failed') {
    content = (
      <div className="pt-8 pb-10">
        <Callout
          className="max-w-130"
          title={load.message}
          action={id === null ? undefined : <Button variant="outline" icon={<RotateCw />} onClick={() => setAttempt((count) => count + 1)}>Try again</Button>}
        />
      </div>
    );
  } else if (load.kind === 'ready') {
    const { detail } = load;
    const { watch } = detail;
    const order = seasonOrder(detail.episodes);
    const episodes = episodesInOrder(detail.episodes);
    const states = new Map(episodes.map((episode) => [episode.id, episodeState(episode, watch)]));
    const seasonHero = (seasonNumber: number | undefined) => detail.seasons.find((season) => season.seasonNumber === seasonNumber)?.heroUrl ?? null;
    const upNext = nextEpisode(detail.episodes, watch);
    const heroEpisode = hero === null ? undefined : episodes.find((episode) => episode.id === hero.id);
    const heroState = heroEpisode === undefined ? undefined : states.get(heroEpisode.id);
    const heroPlayable = heroEpisode === undefined ? undefined : playableEpisode(heroEpisode, watch);
    const heroVersion = heroPlayable === undefined ? undefined : pickedVersion(heroPlayable, picked);
    const selectedSeason = heroEpisode?.seasonNumber;
    const mode = titlePlayMode(mediaServer, inDesktopApp(), watch, heroPlayable !== undefined);
    // The cards' Play does not depend on the hero episode; a card dims and hides Play itself when its episode cannot play.
    const cardMode = titlePlayMode(mediaServer, inDesktopApp(), watch, true);
    const button = heroEpisode === undefined || heroPlayable === undefined ? null : episodeButton(heroEpisode, heroPlayable);
    const openingIndex = Math.max(0, episodes.findIndex((episode) => episode.id === load.openingId));
    const now = Date.now();

    const play = (episode: EpisodeDetail, from: StartFrom, mediaIndex?: number) => start((signal) => startOnPage({ type: 'tv', detail }, watch, episode, onUnauthenticated)(from, signal, mediaIndex));
    const openInPlex = (episode: EpisodeDetail) => {
      const playable = playableEpisode(episode, watch);
      if (playable !== undefined && watch !== null && watch.kind === 'ok') window.open(plexWebUrl(watch.machineIdentifier, playable.ratingKey), '_blank', 'noopener,noreferrer');
    };
    const follow = (episode: EpisodeDetail) => {
      if (mayTakeHero(states.get(episode.id)) && (hero?.id !== episode.id || hero.season)) setHero({ id: episode.id, season: false });
    };
    const chooseSeason = (seasonNumber: number) => {
      const target = seasonEpisode(episodes, states, seasonNumber);
      if (target === undefined) return;
      setHero({ id: target.id, season: true });
      scrollToEpisode(episodes.find((episode) => episode.seasonNumber === seasonNumber)!.id, true);
    };
    // Left and Right move along the row; Tab still leaves it.
    const onRowKey = (event: KeyboardEvent<HTMLDivElement>) => {
      if (event.key !== 'ArrowLeft' && event.key !== 'ArrowRight') return;
      const controls = [...event.currentTarget.querySelectorAll<HTMLElement>('[data-episode-id] button')];
      const at = controls.findIndex((control) => control.contains(document.activeElement));
      const next = at === -1 ? undefined : controls[at + (event.key === 'ArrowRight' ? 1 : -1)];
      if (next === undefined) return;
      event.preventDefault();
      next.focus();
    };

    let subtitle: string | undefined;
    let summary: ReactNode;
    if (heroEpisode !== undefined && hero !== null) {
      if (hero.season) {
        const year = episodes.find((episode) => episode.seasonNumber === heroEpisode.seasonNumber && episode.airDate !== null)?.airDate?.slice(0, 4);
        subtitle = [seasonName(heroEpisode.seasonNumber), year].filter((part) => part !== undefined).join(' · ');
      } else {
        subtitle = `S${heroEpisode.seasonNumber} E${heroEpisode.episodeNumber} · ${heroEpisode.title}`;
        // Moving to another episode hides a revealed summary again.
        const spoiler = descriptionHidden(heroState, revealed === heroEpisode.id);
        summary = heroEpisode.overview === null ? undefined
          : spoiler ? <Button variant="outline" size="sm" onClick={() => setRevealed(heroEpisode.id)}>Show description</Button>
          : heroEpisode.overview;
      }
    }

    const actions: ReactNode[] = [];
    if (heroEpisode !== undefined && button !== null && mode === 'desktop') {
      actions.push(
        <Button key="play" size="large" icon={<Play aria-hidden="true" />} loading={playing} onClick={() => play(heroEpisode, button.resume ? 'resume' : 'start', heroVersion)}>{button.label}</Button>,
      );
      if (button.resume) {
        actions.push(<Button key="start" variant="outline" size="large" iconOnly icon={<RotateCcw />} aria-label="Play from start" title="Play from start" onClick={() => play(heroEpisode, 'start', heroVersion)} />);
      }
    }
    if (heroEpisode !== undefined && button !== null && mode === 'plex-web' && heroPlayable !== undefined && watch !== null && watch.kind === 'ok') {
      actions.push(
        <Button key="play" size="large" nativeButton={false} render={<a href={plexWebUrl(watch.machineIdentifier, heroPlayable.ratingKey)} target="_blank" rel="noreferrer" />} icon={<Play aria-hidden="true" />}>
          {button.label}
        </Button>,
      );
    }
    if (heroEpisode !== undefined && hero !== null && !hero.season && heroPlayable !== undefined) {
      const isWatched = heroState === 'watched';
      const label = isWatched ? 'Mark unwatched' : 'Mark watched';
      actions.push(
        <Button
          key="mark"
          variant="outline"
          size="large"
          iconOnly
          icon={isWatched ? <CircleCheck /> : <Check />}
          loading={marking}
          aria-label={label}
          title={label}
          onClick={() => void mark(`episode:${heroEpisode.id}`, `/api/library/sonarr/${detail.id}/episodes/${heroEpisode.id}/watched`, !isWatched)}
        />,
      );
    }
    if (mode === 'desktop' && button !== null && heroPlayable !== undefined && heroVersion !== undefined && heroPlayable.versions.length >= 2) {
      actions.push(
        <PlaybackSettings
          key="settings"
          versions={heroPlayable.versions}
          value={heroVersion}
          onChange={(mediaIndex) => setPicked({ ratingKey: heroPlayable.ratingKey, mediaIndex })}
        />,
      );
    }

    content = (
      <div className="-mx-(--page-margin) pb-10">
        <WatchHero
          title={detail.title}
          logoUrls={detail.logoUrls}
          pictureUrl={seasonHero(selectedSeason)}
          subtitle={subtitle}
          ratings={<WatchRatings ratings={showRatings(detail.ratingsBySite)} />}
          summary={summary}
          actions={actions.length === 0 ? undefined : <>{actions}</>}
        >
          {markError !== null && heroEpisode !== undefined && markError.key === `episode:${heroEpisode.id}` && (
            <p role="status" className="mt-3 font-ui text-sm text-destructive">{markError.text}</p>
          )}
          {order.length > 0 && (
            <Tabs value={selectedSeason === undefined ? null : String(selectedSeason)}>
              <TabsList aria-label="Seasons" className="mt-8 gap-1">
                {order.map((seasonNumber) => (
                  <WatchSeasonTab key={seasonNumber} value={String(seasonNumber)} name={seasonName(seasonNumber)} onClick={() => chooseSeason(seasonNumber)} />
                ))}
              </TabsList>
            </Tabs>
          )}
          <div ref={attachRow} role="list" aria-label="Episodes" onKeyDown={onRowKey} className="relative -mx-10 mt-5 flex gap-3 overflow-x-auto px-10 pb-4">
            {episodes.map((episode, index) => {
              const state = states.get(episode.id)!;
              const playable = playableEpisode(episode, watch);
              const firstOfSeason = index === 0 || episodes[index - 1].seasonNumber !== episode.seasonNumber;
              const meta = episodeMeta(episode, state, playable);
              const ownStill = state === 'watched' || state === 'partly';
              return (
                <div key={episode.id} role="listitem" className="flex shrink-0 gap-3">
                  {firstOfSeason && index > 0 && <span aria-hidden="true" className="h-36 w-px bg-border" />}
                  <WatchEpisodeCard
                    data-episode-id={episode.id}
                    state={state}
                    title={`${episode.episodeNumber} · ${episode.title}`}
                    meta={firstOfSeason && episode.seasonNumber !== selectedSeason ? [seasonName(episode.seasonNumber), meta].filter((part) => part !== '').join(' · ') : meta}
                    image={ownStill ? episode.imageUrl : unwatchedPicture(episode, detail.fanArtUrls, seasonHero(episode.seasonNumber))}
                    imageLoading={index >= openingIndex && index < openingIndex + EAGER_CARDS ? 'eager' : 'lazy'}
                    watchedPercent={state === 'partly' && playable !== undefined ? itemMarks(playable).watched : undefined}
                    upNext={upNext?.id === episode.id}
                    airDate={state === 'not-aired' && episode.airDate !== null ? `Airs ${relativeAirDate(episode.airDate, now)}` : undefined}
                    onPlay={cardMode === 'desktop' ? () => play(episode, state === 'partly' ? 'resume' : 'start') : cardMode === 'plex-web' ? () => openInPlex(episode) : undefined}
                    onManage={() => navigate(`/series/${detail.id}`)}
                    onMouseEnter={() => follow(episode)}
                    onFocus={() => follow(episode)}
                  />
                </div>
              );
            })}
          </div>
        </WatchHero>
        <div className="mt-10 flex flex-col gap-10 px-10">
          <section className="flex max-w-[600px] flex-col gap-3">
            <h2 className="font-ui text-[22px] leading-7 font-semibold text-foreground">About {detail.title}</h2>
            {detail.overview !== null && <p className="font-ui text-base leading-6 text-foreground/85">{detail.overview}</p>}
            <p className="font-ui text-[13px] leading-[18px] text-muted-foreground">
              {[
                detail.network,
                detail.genres.join(', ') || null,
                detail.certification,
                `${detail.statistics.seasonCount} ${detail.statistics.seasonCount === 1 ? 'season' : 'seasons'}, ${detail.statistics.totalEpisodeCount} episodes`,
              ].filter((part) => part !== null && part !== '').join(' · ')}
            </p>
          </section>
          {cast.length > 0 && (
            <section className="flex flex-col gap-4">
              <h2 className="font-ui text-base font-semibold text-foreground">Cast</h2>
              <WatchCast cast={cast} />
            </section>
          )}
          <div>
            <Button variant="outline" nativeButton={false} icon={<Settings aria-hidden="true" />} render={<a href={`/series/${detail.id}`} onClick={followLink(`/series/${detail.id}`)} />}>
              Manage {detail.title}
            </Button>
          </div>
        </div>
      </div>
    );
  }

  return <Arrival ready={load.kind !== 'loading'} skeleton={watchSkeleton}>{content}</Arrival>;
}
