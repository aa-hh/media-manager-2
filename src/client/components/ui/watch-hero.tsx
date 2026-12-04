// Figma: v2/Watch/HeroPicture and the W2 hero — https://www.figma.com/design/dFQMjELOx6ObLS0qOG3NCF/?node-id=98-6276, node-id=100-8200
import { type ReactNode, useCallback, useEffect, useState } from 'react';
import { cn } from '@/lib/utils';

type WatchHeroProps = {
  /** The title's plain name: the heading screen readers hear, and the words shown when no lettering loads. */
  title: string;
  /** Title lettering addresses, tried in order; one that fails to load falls through to the next, then to the plain title. */
  logoUrls?: string[];
  /** The 16:9 picture; a new address fades in over the old one. */
  pictureUrl?: string | null;
  /** The line under the title, such as "S2 E5 · Drowned Bell". */
  subtitle?: ReactNode;
  /** The scores line, a WatchRatings. */
  ratings?: ReactNode;
  /** A small facts line, such as "2025 · Thriller · 15". */
  facts?: ReactNode;
  /** Two lines at most. */
  summary?: ReactNode;
  /** The buttons row. */
  actions?: ReactNode;
  /** Whatever sits over the picture under the buttons, such as the season names and episode row. */
  children?: ReactNode;
  className?: string;
};

// Fade stops from tv-home-hero-rules.md, to the page colour.
const shade = (percent: number) => `color-mix(in srgb, var(--background) ${percent}%, transparent)`;
const fades = [
  `linear-gradient(90deg, var(--background) 0%, ${shade(97)} 18%, ${shade(80)} 34%, ${shade(32)} 54%, transparent 70%)`,
  `linear-gradient(180deg, transparent 42%, ${shade(55)} 70%, ${shade(92)} 90%, var(--background) 100%)`,
].join(', ');

/** Title lettering fitted whole in a 480 × 96 box, bottom left; the plain title stays the heading's text. */
function HeroTitle({ title, logoUrls }: { title: string; logoUrls: string[] }) {
  const listKey = logoUrls.join('\n');
  const [tried, setTried] = useState({ listKey, index: 0 });
  if (tried.listKey !== listKey) setTried({ listKey, index: 0 });
  const index = tried.listKey === listKey ? tried.index : 0;
  const url = logoUrls[index];
  if (url === undefined) return <h1 className="text-title-hero leading-tight text-foreground">{title}</h1>;
  return (
    <h1 className="flex h-24 max-w-[480px] items-end">
      <span className="sr-only">{title}</span>
      <img key={url} src={url} alt="" className="max-h-full max-w-full object-contain object-[left_bottom]" onError={() => setTried({ listKey, index: index + 1 })} />
    </h1>
  );
}

type Layers = { wanted: string | null; current: string | null; next: string | null; loaded: boolean };

// The new picture's fade; the swap waits this long after it loads, which also outlasts the shorter reduced-motion fade.
const FADE_MS = 600;

/**
 * The picture pinned right at 70% of the width, cover fit and centred, under two straight fades to the page colour.
 * While a new picture loads the old one dims to 55%; the new one fades in over 600 ms, settling from 1.03 scale
 * (a `duration-fast` fade with no scale under reduced motion), and replaces the old one once that time has passed.
 * A picture already loaded replaces it at once. A new picture that fails to load is dropped and the old one comes back.
 */
function HeroPicture({ url }: { url: string | null }) {
  const [layers, setLayers] = useState<Layers>({ wanted: url, current: url, next: null, loaded: false });
  if (layers.wanted !== url) {
    // A pending picture that has loaded is already showing, so it becomes the one the next change fades over.
    const shown = layers.next !== null && layers.loaded ? layers.next : layers.current;
    setLayers(url === null
      ? { wanted: url, current: null, next: null, loaded: false }
      : { wanted: url, current: shown, next: url === shown ? null : url, loaded: false });
  }
  const { current, next, loaded } = layers;
  // Only the picture still pending moves up; a newer change has already replaced any other.
  const promote = useCallback((incoming: string) => setLayers((now) => (now.next === incoming ? { ...now, current: incoming, next: null, loaded: false } : now)), []);
  useEffect(() => {
    if (next === null || !loaded) return undefined;
    const timer = window.setTimeout(() => promote(next), FADE_MS);
    return () => window.clearTimeout(timer);
  }, [next, loaded, promote]);
  // Runs when the new picture's element mounts (it is keyed by address), so a later re-render after it loads cannot skip the fade.
  const promoteIfCached = useCallback((img: HTMLImageElement | null) => {
    if (img !== null && next !== null && img.complete && img.naturalWidth > 0) promote(next);
  }, [next, promote]);
  const picture = 'absolute inset-0 size-full object-cover object-center';
  if (current === null && next === null) return null;
  return (
    <div aria-hidden="true" className="pointer-events-none absolute top-0 right-0 -z-10 aspect-video w-[70%] overflow-hidden">
      {current !== null && (
        <img
          key={current}
          src={current}
          alt=""
          className={cn(picture, 'transition-opacity duration-(--duration-slow) ease-out', next !== null && 'opacity-55')}
        />
      )}
      {next !== null && (
        <img
          key={next}
          ref={promoteIfCached}
          src={next}
          alt=""
          onLoad={() => setLayers((now) => ({ ...now, loaded: true }))}
          onError={() => setLayers((now) => ({ ...now, next: null, loaded: false }))}
          className={cn(
            picture,
            'transition-[opacity,scale] duration-[600ms] ease-out motion-reduce:transition-opacity motion-reduce:duration-(--duration-fast)',
            loaded ? 'scale-100 opacity-100' : 'scale-[1.03] opacity-0 motion-reduce:scale-100',
          )}
        />
      )}
      <div className="absolute inset-0" style={{ backgroundImage: fades }} />
    </div>
  );
}

/** The top of a watch screen: picture and fades behind, the title and its lines in a column on the left. Drawn for the dark theme. */
function WatchHero({ title, logoUrls = [], pictureUrl = null, subtitle, ratings, facts, summary, actions, children, className }: WatchHeroProps) {
  return (
    <section className={cn('relative isolate px-10 pt-8', className)}>
      <HeroPicture url={pictureUrl} />
      <HeroTitle title={title} logoUrls={logoUrls} />
      <div className="mt-4 flex max-w-[540px] flex-col gap-3">
        {subtitle !== undefined && <p className="font-ui text-[22px] leading-7 font-semibold text-foreground">{subtitle}</p>}
        {ratings}
        {facts !== undefined && <p className="font-ui text-[13px] leading-[18px] text-muted-foreground">{facts}</p>}
        {summary !== undefined && <p className="line-clamp-2 font-ui text-base leading-6 text-foreground/85">{summary}</p>}
      </div>
      {actions !== undefined && <div className="mt-5 flex items-center gap-3">{actions}</div>}
      {children}
    </section>
  );
}

export { WatchHero };
export type { WatchHeroProps };
