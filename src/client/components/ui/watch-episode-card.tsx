// Figma: v2/Web/EpisodeCard and the states sheet — https://www.figma.com/design/dFQMjELOx6ObLS0qOG3NCF/?node-id=98-6516, node-id=101-8970
import { Check, Play } from 'lucide-react';
import type { ComponentProps } from 'react';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import { cn } from '@/lib/utils';
import type { EpisodeState } from '@/watch/model';

type WatchEpisodeCardProps = ComponentProps<'div'> & {
  state: EpisodeState;
  /** "5 · Drowned Bell". */
  title: string;
  /** The line under the title: "49 min", "31 min left", "Not downloaded", "Not aired yet". */
  meta: string;
  /** The episode's own still once watched or partly watched; show fan art otherwise, never the unwatched episode's still. */
  image?: string | null;
  /** The picture's loading: eager for the cards first in view, lazy for the rest; left out, the browser's default. */
  imageLoading?: 'eager' | 'lazy';
  /** Partly watched: how far in, 0 to 100, for the watch bar. */
  watchedPercent?: number;
  /** The next episode to watch: the "Up next" tag. */
  upNext?: boolean;
  /** Not aired: the banner's words, such as "Airs Fri 21 Nov". */
  airDate?: string;
  /** Watched, partly watched and unwatched cards play on click. */
  onPlay?: () => void;
  /** Not on disk: the Manage button opens the title's management page. */
  onManage?: () => void;
};

const playable = new Set<EpisodeState>(['watched', 'partly', 'unwatched']);

/**
 * 256 wide: a 144 tall picture, radius 12, then the title and its line. Hover and keyboard focus show the play mark on cards
 * that play. Not on disk and not aired are dimmed: not on disk shows Manage on hover and focus (always on touch screens);
 * not aired takes no focus and carries the air date in a banner. Hover and focus events on the root let the hero follow.
 */
function WatchEpisodeCard({ state, title, meta, image, imageLoading, watchedPercent, upNext = false, airDate, onPlay, onManage, className, ...props }: WatchEpisodeCardProps) {
  const dimmed = !playable.has(state);
  const picture = (
    <span className="relative block h-36 w-full overflow-hidden rounded-sm bg-card">
      {image != null && <img src={image} alt="" loading={imageLoading} className="absolute inset-0 size-full object-cover" />}
      {dimmed && <span className="absolute inset-0 bg-background/62" />}
      {!dimmed && (
        <>
          <span className="absolute inset-0 bg-black/8 opacity-0 transition-opacity duration-(--duration-fast) ease-out group-hover/episode:opacity-100 group-focus-visible/episode:opacity-100" />
          <span className="absolute top-12 left-1/2 flex size-12 -translate-x-1/2 items-center justify-center rounded-full bg-white/92 text-black opacity-0 transition-opacity duration-(--duration-fast) ease-out group-hover/episode:opacity-100 group-focus-visible/episode:opacity-100">
            <Play aria-hidden="true" className="size-5" />
          </span>
        </>
      )}
      {state === 'watched' && (
        <span className="absolute top-2 right-2 flex size-6 items-center justify-center rounded-full bg-poster-mark">
          <Check aria-hidden="true" className="size-3.5 text-white" />
          <span className="sr-only">Watched</span>
        </span>
      )}
      {state === 'partly' && watchedPercent !== undefined && (
        <span className="absolute inset-x-2 bottom-2 h-1 overflow-hidden rounded-[2px] bg-black/60">
          <span style={{ width: `${Math.min(100, Math.max(0, watchedPercent))}%` }} className="block h-full bg-watch-bar" />
        </span>
      )}
      {upNext && !dimmed && <Badge variant="strong" className="absolute top-2 left-2">Up next</Badge>}
      {state === 'not-aired' && airDate !== undefined && (
        <span className="absolute inset-x-0 bottom-0 flex h-13 items-center justify-center bg-bar font-ui text-[20px] font-bold text-foreground">{airDate}</span>
      )}
    </span>
  );
  const words = (
    <>
      <span className={cn('truncate font-ui text-[15px] leading-5 font-semibold', dimmed ? 'text-subtle-foreground' : 'text-foreground')}>{title}</span>
      <span className={cn('truncate font-ui text-[13px] leading-[18px]', dimmed ? 'text-subtle-foreground' : 'text-muted-foreground')}>{meta}</span>
    </>
  );
  const column = 'flex w-full flex-col gap-2.5 text-left';
  return (
    <div className={cn('group/card relative w-64 shrink-0', className)} {...props}>
      {playable.has(state) ? (
        <button type="button" onClick={onPlay} className={cn(column, 'group/episode cursor-pointer rounded-sm focus-ring')}>
          {picture}
          {words}
        </button>
      ) : (
        <div className={column}>
          {picture}
          {words}
        </div>
      )}
      {state === 'not-on-disk' && (
        <Button
          aria-label={`Manage ${title}`}
          onClick={onManage}
          className={cn(
            'absolute top-[54px] left-1/2 -translate-x-1/2',
            'text-primary-foreground before:bg-primary not-data-disabled:hover:before:bg-primary-hover not-data-disabled:active:before:bg-primary-pressed',
            'opacity-0 group-hover/card:opacity-100 focus-visible:opacity-100 [@media(hover:none)]:opacity-100',
          )}
        >
          Manage
        </Button>
      )}
    </div>
  );
}

export { WatchEpisodeCard };
export type { WatchEpisodeCardProps };
