// v2/DownloadOrder/Downloading — https://www.figma.com/design/dFQMjELOx6ObLS0qOG3NCF?node-id=116-69361
import { DownloadOrderEpisode, type DownloadOrderLook } from '@/components/ui/download-order-episode';
import type { DownloadOrderChoice } from '@/components/ui/download-order-pick';
import { StatusInline } from '@/components/ui/status-inline';
import { ToggleGroup, ToggleGroupItem } from '@/components/ui/toggle-group';

type DownloadOrderDownloadingProps = {
  /** A box with onClick is a button that gets that episode first. */
  boxes: Array<{ episodeNumber: number; look: DownloadOrderLook; onClick?: () => void }>;
  sentence: string;
  value: DownloadOrderChoice;
  onValueChange: (value: DownloadOrderChoice) => void;
  /** The episode number In order starts at. */
  startEpisode: number;
  /** Why the last change did not take, such as "rTorrent didn't answer." */
  failure?: string;
  /** While a change is on its way: the boxes and the toggle take no clicks. */
  disabled?: boolean;
};

/**
 * The line under a season whose pack is downloading: the boxes from the number column (x 96), one sentence, and the
 * order toggle at the right. One click changes the order; there is no save. 44 high; the boxes wrap past about 40.
 */
function DownloadOrderDownloading({ boxes, sentence, value, onValueChange, startEpisode, failure, disabled = false }: DownloadOrderDownloadingProps) {
  return (
    <div className="flex min-h-11 w-full items-center gap-4 border-b border-border bg-background py-1.5 pr-4 pl-24">
      <div className="flex max-w-[63rem] shrink-0 flex-wrap gap-0.5">
        {boxes.map((box) => <DownloadOrderEpisode key={box.episodeNumber} episodeNumber={box.episodeNumber} look={box.look} onClick={box.onClick} disabled={disabled} />)}
      </div>
      <p className="min-w-0 flex-1 font-data text-sm text-foreground">
        {sentence}
        {failure !== undefined && <StatusInline status="failed" className="ml-2 align-middle">{failure}</StatusInline>}
      </p>
      <ToggleGroup size="row" aria-label="Download order" value={value} onValueChange={(next) => onValueChange(next as DownloadOrderChoice)} disabled={disabled}>
        <ToggleGroupItem value="all">All at once</ToggleGroupItem>
        <ToggleGroupItem value="order">{`In order from E${String(startEpisode).padStart(2, '0')}`}</ToggleGroupItem>
      </ToggleGroup>
    </div>
  );
}

export { DownloadOrderDownloading };
