// v2/DownloadOrder/Episode — https://www.figma.com/design/dFQMjELOx6ObLS0qOG3NCF?node-id=116-69361
import { Tooltip } from '@/components/ui/tooltip';
import { cn } from '@/lib/utils';

type DownloadOrderLook = 'ready' | 'owned' | 'first' | 'next' | 'later' | 'even' | 'unavailable';

const looks: Record<DownloadOrderLook, string> = {
  // Lime means only this: a new download Plex can play.
  ready: 'border-best bg-best text-best-foreground',
  owned: 'border-foreground bg-muted text-foreground',
  first: 'border-foreground bg-foreground text-primary-foreground',
  next: 'border-subtle-foreground bg-subtle-foreground text-background',
  // Light with an outline, so a later episode never reads as skipped.
  later: 'border-faint-foreground bg-background text-foreground',
  even: 'border-subtle-foreground bg-subtle-foreground text-background',
  // Subtle, not faint: faint grey on muted fails the 4.5:1 contrast check.
  unavailable: 'border-transparent bg-muted text-subtle-foreground',
};

type DownloadOrderEpisodeProps = {
  episodeNumber: number;
  look: DownloadOrderLook;
  /** Given only when the episode can be got first: the box becomes a button that reads "7, Get E07 first". */
  onClick?: () => void;
  disabled?: boolean;
};

/** One numbered box in a season pack's download order: 18 high, 20 wide (24 from E10), radius 3, 11/600 number. */
function DownloadOrderEpisode({ episodeNumber, look, onClick, disabled = false }: DownloadOrderEpisodeProps) {
  const box = cn(
    'inline-flex h-[18px] shrink-0 items-center justify-center rounded-[3px] border font-ui text-[11px] font-semibold',
    episodeNumber < 10 ? 'w-5' : 'w-6',
    looks[look],
  );
  if (onClick === undefined) return <span className={box}>{episodeNumber}</span>;
  const label = `Get E${String(episodeNumber).padStart(2, '0')} first`;
  return (
    <Tooltip text={label}>
      <button
        type="button"
        disabled={disabled}
        onClick={onClick}
        className={cn(box, 'cursor-pointer transition-opacity duration-(--duration-fast) ease-out hover:opacity-80 focus-ring disabled:cursor-default disabled:hover:opacity-100')}
      >
        {episodeNumber}
        {/* The spoken name keeps the visible number first, as the label-content-name check requires. */}
        <span className="sr-only">, {label}</span>
      </button>
    </Tooltip>
  );
}

export { DownloadOrderEpisode };
export type { DownloadOrderLook };
