// v2/DownloadOrder/Pick — https://www.figma.com/design/dFQMjELOx6ObLS0qOG3NCF?node-id=116-69361
import { DownloadOrderEpisode, type DownloadOrderLook } from '@/components/ui/download-order-episode';
import { ToggleGroup, ToggleGroupItem } from '@/components/ui/toggle-group';
import { cn } from '@/lib/utils';

type DownloadOrderChoice = 'all' | 'order';

type DownloadOrderPickProps = {
  /** list: on top of the season-pack list; dialog: under Replace or Keep in "Season N is already in your library". */
  place: 'list' | 'dialog';
  value: DownloadOrderChoice;
  onValueChange: (value: DownloadOrderChoice) => void;
  /** The episode number In order starts at. */
  startEpisode: number;
  /** Shows "Same as last time for this show" under the label. */
  hint?: boolean;
  boxes: Array<{ episodeNumber: number; look: DownloadOrderLook }>;
  sentence: string;
  disabled?: boolean;
};

/** The download order choice before a season pack grab: label, the two-item toggle, a preview of the boxes and one sentence. */
function DownloadOrderPick({ place, value, onValueChange, startEpisode, hint = false, boxes, sentence, disabled = false }: DownloadOrderPickProps) {
  const label = (
    <div className="flex flex-col gap-0.5 whitespace-nowrap">
      <span className="font-ui text-sm font-semibold text-foreground">Download order</span>
      {hint && <span className="font-data text-[13px] text-muted-foreground">Same as last time for this show</span>}
    </div>
  );
  const toggle = (
    <ToggleGroup
      size={place === 'list' ? 'default' : 'row'}
      aria-label="Download order"
      value={value}
      onValueChange={(next) => onValueChange(next as DownloadOrderChoice)}
      disabled={disabled}
    >
      <ToggleGroupItem value="all">All at once</ToggleGroupItem>
      <ToggleGroupItem value="order">{`In order from E${String(startEpisode).padStart(2, '0')}`}</ToggleGroupItem>
    </ToggleGroup>
  );
  // 22 boxes stay on one line; the row wraps past about 40.
  const row = (
    <div className="flex max-w-[63rem] flex-wrap gap-0.5">
      {boxes.map((box) => <DownloadOrderEpisode key={box.episodeNumber} episodeNumber={box.episodeNumber} look={box.look} />)}
    </div>
  );
  const words = <p className={cn('font-data text-[13px] text-muted-foreground', place === 'dialog' && 'leading-[1.35]')}>{sentence}</p>;

  if (place === 'dialog') {
    return (
      <div className="flex flex-col items-start gap-2 border-t border-border pt-4">
        <div className="flex w-full items-center justify-between gap-4">
          {label}
          {toggle}
        </div>
        {row}
        {words}
      </div>
    );
  }
  return (
    <div className="flex w-full items-center gap-6 border-b border-border bg-background py-3.5 pl-2.5">
      {label}
      {toggle}
      <div className="flex min-w-0 flex-1 flex-col gap-1.5">
        {row}
        {words}
      </div>
    </div>
  );
}

export { DownloadOrderPick };
export type { DownloadOrderChoice };
