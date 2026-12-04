// v2/WatchTile — https://www.figma.com/design/dFQMjELOx6ObLS0qOG3NCF?node-id=133-15437
import type { ComponentProps } from 'react';
import { cn } from '@/lib/utils';

type WatchTileProps = ComponentProps<'a'> & {
  /** Poster image address; a muted block stands in without one. */
  poster?: string;
  title: string;
  /** Always-on line under the poster, such as "S2 E5 · 31 min left". */
  status?: string;
  /** Watched percent, 0 to 100: the blue watch bar 8 in from the poster's sides and bottom. */
  watched?: number;
};

/**
 * Home tile: a 168 by 252 poster (120 by 180 below 1024 px), an optional status line, then the title, which keeps its
 * two-line height at rest so nothing moves when hover or keyboard focus shows it; with no poster it shows at rest. Hover darkens the poster 8% and firms
 * its edge from 10% to 35%; focus rings the poster 3 px out. No Play, no scale.
 */
function WatchTile({ poster, title, status, watched, className, ...props }: WatchTileProps) {
  return (
    <a
      className={cn('group flex w-42 flex-col gap-2 outline-none max-lg:w-30', className)}
      {...props}
    >
      <span
        className={cn(
          'relative block h-63 w-full overflow-hidden rounded-md bg-muted max-lg:h-45',
          'group-focus-visible:outline-2 group-focus-visible:outline-offset-3 group-focus-visible:outline-ring',
        )}
      >
        {poster === undefined ? (
          <span className="block size-full bg-muted transition-[filter] duration-(--duration-fast) ease-out group-hover:brightness-92" />
        ) : (
          <img
            src={poster}
            alt=""
            loading="lazy"
            decoding="async"
            className="size-full object-cover transition-[filter] duration-(--duration-fast) ease-out group-hover:brightness-92"
          />
        )}
        {watched !== undefined && (
          <span aria-hidden="true" className="absolute inset-x-2 bottom-2 h-1.5 overflow-hidden rounded-full bg-bar-foreground/30">
            <span style={{ translate: `${Math.min(100, Math.max(0, watched)) - 100}% 0` }} className="block h-full w-full rounded-full bg-watch-bar" />
          </span>
        )}
        <span aria-hidden="true" className="pointer-events-none absolute inset-0 rounded-md ring-1 ring-foreground/10 ring-inset group-hover:ring-foreground/35" />
      </span>
      <span className="flex flex-col gap-0.5 text-sm leading-4.5 max-lg:text-[13px] max-lg:leading-4">
        {/* The title comes first in the page so the link reads title then status; order-first draws the status above it. */}
        <span
          className={cn(
            'line-clamp-2 min-h-9 font-ui transition-opacity duration-(--duration-fast) ease-out [overflow-wrap:anywhere] max-lg:min-h-8',
            // Without a poster the title is the only label, so it stays visible at rest.
            poster !== undefined && 'opacity-0 group-hover:opacity-100 group-focus-visible:opacity-100',
            status === undefined ? 'text-foreground' : 'text-muted-foreground',
          )}
        >
          {title}
        </span>
        {status !== undefined && <span className="order-first truncate font-data font-semibold text-foreground">{status}</span>}
      </span>
    </a>
  );
}

export { WatchTile };
