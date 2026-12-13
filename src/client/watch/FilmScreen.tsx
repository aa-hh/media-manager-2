// A film's watch screen (W4): https://www.figma.com/design/dFQMjELOx6ObLS0qOG3NCF/?node-id=101-7910
import { Check, CircleCheck, Play, RotateCcw, RotateCw, Settings } from 'lucide-react';
import { use, useCallback, useEffect, useLayoutEffect, useState, type ReactNode } from 'react';
import { Button } from '@/components/ui/button';
import { Callout } from '@/components/ui/callout';
import { WatchCast } from '@/components/ui/watch-cast';
import { WatchHero } from '@/components/ui/watch-hero';
import { WatchRatings } from '@/components/ui/watch-ratings';
import { Arrival } from '../Arrival';
import { inDesktopApp } from '../desktopBridge';
import { useWatchChange } from '../downloads/useDownloads';
import { getJson, type MovieWatch, type OwnedMovieDetail } from '../library/api';
import { plexWebUrl, type StartFrom } from '../library/watch';
import { forceDarkTheme } from '../lib/theme';
import { MediaServerContext } from '../mediaServer';
import { preloadImages, useLocation, useScreenReady } from '../navigation';
import { titlePlayMode } from '../title/playLine';
import { startOnPage } from '../title/TitlePlay';
import { castPhotoUrl, movieButton, movieRatings, movieWatched, pickedVersion } from './model';
import { followLink, PlaybackSettings, useMarkWatched, usePlay, watchSkeleton } from './ShowScreen';

type Detail = OwnedMovieDetail & { watch: MovieWatch };
type Load = { kind: 'loading' } | { kind: 'failed'; message: string } | { kind: 'ready'; detail: Detail };

// The same number of people a show's cast carries.
const CAST_SHOWN = 10;

const failureText = (error: unknown) => {
  const reason = error instanceof Error ? error.message : '';
  if (reason === 'not_configured') return "Radarr isn't connected yet.";
  if (reason === 'rejected') return 'Radarr refused the API key.';
  if (reason === 'not_found') return "Radarr doesn't know this film.";
  return "Radarr didn't answer.";
};

export function FilmScreen({ onUnauthenticated }: { onUnauthenticated: () => void }) {
  const { pathname } = useLocation();
  const raw = Number(pathname.split('/')[3]);
  const id = Number.isInteger(raw) && raw > 0 ? raw : null;
  const [load, setLoad] = useState<Load>({ kind: 'loading' });
  const [attempt, setAttempt] = useState(0);
  // The picked version: kept only on this screen, and only while it is this film's.
  const [picked, setPicked] = useState<{ ratingKey: string; mediaIndex: number } | null>(null);
  const mediaServer = use(MediaServerContext).name;

  useLayoutEffect(() => forceDarkTheme(), []);

  useEffect(() => {
    if (id === null) {
      setLoad({ kind: 'failed', message: 'This address names no film.' });
      return;
    }
    setLoad({ kind: 'loading' });
    const controller = new AbortController();
    getJson<Detail>(`/api/library/movie/${id}`, onUnauthenticated, controller.signal)
      // razor: waits at most 300 ms for the title lettering and the picture, so the screen usually arrives drawn.
      .then(async (detail) => {
        await preloadImages([detail.logoUrls[0], detail.heroUrl], 300);
        if (!controller.signal.aborted) setLoad({ kind: 'ready', detail });
      })
      .catch((error: unknown) => {
        if (!controller.signal.aborted) setLoad({ kind: 'failed', message: failureText(error) });
      });
    return () => controller.abort();
  }, [id, onUnauthenticated, attempt]);

  const reread = useCallback(() => (id === null ? Promise.resolve() : getJson<{ watch: MovieWatch }>(`/api/library/movie/${id}`, onUnauthenticated)
    .then(({ watch }) => setLoad((current) => (current.kind === 'ready' && current.detail.id === id ? { kind: 'ready', detail: { ...current.detail, watch } } : current)))
    .catch(() => undefined)), [id, onUnauthenticated]);

  // Plex's webhook says this film was played, paused, stopped or watched: its watch status is read again.
  const watched = load.kind === 'ready' ? load.detail.watch : null;
  const watchKey = watched !== null && watched.kind === 'ok' ? watched.ratingKey : null;
  useWatchChange(load.kind !== 'loading', (ratingKey) => ratingKey === null || watchKey === null || ratingKey === watchKey, () => void reread());

  useScreenReady(load.kind !== 'loading');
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
    const button = movieButton(watch, detail.runtime);
    const ok = watch !== null && watch.kind === 'ok' ? watch : null;
    const mode = titlePlayMode(mediaServer, inDesktopApp(), watch, detail.hasFile && ok !== null);
    const version = ok === null ? undefined : pickedVersion(ok, picked);
    const play = (from: StartFrom) => start((signal) => startOnPage({ type: 'movie', detail }, watch, null, onUnauthenticated)(from, signal, version));
    const manage = (
      <Button key="manage" variant="outline" size={button === null ? 'large' : 'default'} nativeButton={false} icon={<Settings aria-hidden="true" />} render={<a href={`/movie/${detail.id}`} onClick={followLink(`/movie/${detail.id}`)} />}>
        Manage {detail.title}
      </Button>
    );

    const actions: ReactNode[] = [];
    if (button !== null && ok !== null && mode === 'desktop') {
      actions.push(<Button key="play" size="large" icon={<Play aria-hidden="true" />} loading={playing} onClick={() => play(button.resume ? 'resume' : 'start')}>{button.label}</Button>);
      if (button.resume) {
        actions.push(<Button key="start" variant="outline" size="large" iconOnly icon={<RotateCcw />} aria-label="Play from start" title="Play from start" onClick={() => play('start')} />);
      }
    }
    if (button !== null && ok !== null && mode === 'plex-web') {
      actions.push(
        <Button key="play" size="large" nativeButton={false} render={<a href={plexWebUrl(ok.machineIdentifier, ok.ratingKey)} target="_blank" rel="noreferrer" />} icon={<Play aria-hidden="true" />}>
          {button.label}
        </Button>,
      );
    }
    if (ok !== null) {
      const isWatched = movieWatched(watch);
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
          onClick={() => void mark('movie', `/api/library/radarr/${detail.id}/watched`, !isWatched)}
        />,
      );
    }
    if (mode === 'desktop' && button !== null && ok !== null && version !== undefined && ok.versions.length >= 2) {
      actions.push(
        <PlaybackSettings key="settings" versions={ok.versions} value={version} onChange={(mediaIndex) => setPicked({ ratingKey: ok.ratingKey, mediaIndex })} />,
      );
    }
    // With nothing to play, Manage is the first control.
    if (button === null) actions.unshift(manage);

    const director = detail.credits.crew.find((person) => person.job === 'Director')?.name;
    const writers = [...new Set(detail.credits.crew.filter((person) => person.job === 'Screenplay' || person.job === 'Writer').map((person) => person.name))];
    const cast = [...detail.credits.cast]
      .sort((a, b) => (a.order ?? Number.MAX_SAFE_INTEGER) - (b.order ?? Number.MAX_SAFE_INTEGER))
      .slice(0, CAST_SHOWN)
      .map(({ name, character, photoUrl }) => ({ name, character, photoUrl: castPhotoUrl(photoUrl) }));
    const year = detail.year === null ? null : String(detail.year);

    content = (
      <div className="-mx-(--page-margin) pb-10">
        <WatchHero
          title={detail.title}
          logoUrls={detail.logoUrls}
          pictureUrl={detail.heroUrl}
          ratings={<WatchRatings ratings={movieRatings(detail.ratings)} />}
          facts={[year, detail.genres[0] ?? null, detail.certification].filter((part) => part !== null).join(' · ') || undefined}
          summary={detail.overview ?? undefined}
          actions={<>{actions}</>}
        >
          {markError !== null && <p role="status" className="mt-3 font-ui text-sm text-destructive">{markError.text}</p>}
        </WatchHero>
        <div className="mt-16 flex flex-col gap-10 px-10">
          <section className="flex max-w-[600px] flex-col gap-3">
            <h2 className="font-ui text-[22px] leading-7 font-semibold text-foreground">About {detail.title}</h2>
            {detail.overview !== null && <p className="font-ui text-base leading-6 text-foreground/85">{detail.overview}</p>}
            <p className="font-ui text-[13px] leading-[18px] text-muted-foreground">
              {[
                director === undefined ? null : `Directed by ${director}`,
                writers.length === 0 ? null : `Written by ${writers.join(' and ')}`,
                detail.genres.join(', ') || null,
                detail.certification,
              ].filter((part) => part !== null && part !== '').join(' · ')}
            </p>
          </section>
          {cast.length > 0 && (
            <section className="flex flex-col gap-4">
              <h2 className="font-ui text-base font-semibold text-foreground">Cast</h2>
              <WatchCast cast={cast} />
            </section>
          )}
          {button !== null && <div>{manage}</div>}
        </div>
      </div>
    );
  }

  return <Arrival ready={load.kind !== 'loading'} skeleton={watchSkeleton}>{content}</Arrival>;
}
