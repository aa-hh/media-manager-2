// Figma: Dialog — https://www.figma.com/design/xXlrfBjHLkPumAfRzEFXtO/media-manager-2----design-library?node-id=10-7741
import { Dialog as DialogPrimitive } from '@base-ui/react/dialog';
import { X } from 'lucide-react';
import type { ReactNode } from 'react';
import { Button } from '@/components/ui/button';
import { Scrim } from '@/components/ui/scrim';
import { cn } from '@/lib/utils';

type DialogProps = {
  open: boolean;
  /** Called with false on Esc, a scrim click or Close. */
  onOpenChange: (open: boolean) => void;
  title: ReactNode;
  /** What the action touches, such as "S02E04 · 720p · 1.4 GB". */
  subject?: ReactNode;
  /** Card/choice options inside a RadioGroup. */
  children?: ReactNode;
  /** A Callout under the options, inside the scrolling middle. */
  callout?: ReactNode;
  /** A Callout fixed between the middle and the actions, so it stays visible while the middle scrolls. */
  footerCallout?: ReactNode;
  /**
   * Long content (v2 "Delete show, dialog scrolls"): the subject stays fixed under the title and `children` scroll between a 1px line and a faint inner shadow
   * at the top and bottom edge, with 16px above and below and 20px between sections. Always drawn, not only while overflowing.
   */
  scrollEdges?: boolean;
  /** Right-aligned buttons: an outline or ghost Cancel, then the large main action. */
  actions: ReactNode;
  closeLabel?: string;
  closeDisabled?: boolean;
  /** dialog-add: 800px, 36px padding, 36px title; no key hints. */
  wide?: boolean;
  /** A Cancel in `actions` carries the Esc hint, so the close button shows none. */
  escOnCancel?: boolean;
};

/**
 * Centred confirmation over the scrim for rare, destructive or lossy actions.
 * Scrim and dialog fade in and the dialog scales from --motion-scale-dialog to 1 (duration-base, ease-out); the reverse at duration-fast, ease-in.
 */
function Dialog({ open, onOpenChange, title, subject, children, callout, footerCallout, scrollEdges = false, actions, closeLabel = 'Close', closeDisabled = false, wide = false, escOnCancel = false }: DialogProps) {
  const motion = 'duration-(--duration-base) ease-out data-ending-style:duration-(--duration-fast) data-ending-style:ease-in';
  return (
    <DialogPrimitive.Root open={open} onOpenChange={(next) => onOpenChange(next)}>
      <DialogPrimitive.Portal>
        <DialogPrimitive.Backdrop
          render={<Scrim />}
          className={cn('transition-opacity data-starting-style:opacity-0 data-ending-style:opacity-0', motion)}
        />
        <DialogPrimitive.Popup
          className={cn(
            'fixed top-1/2 left-1/2 z-50 flex max-h-[calc(100dvh-5rem)] max-w-[calc(100vw-2rem)] -translate-1/2 flex-col rounded-lg border border-border bg-popover outline-hidden',
            wide ? 'w-200 p-9' : 'w-140 p-6',
            'shadow-float',
            'transition-[opacity,scale]',
            'data-starting-style:scale-(--motion-scale-dialog) data-starting-style:opacity-0',
            'data-ending-style:scale-(--motion-scale-dialog) data-ending-style:opacity-0',
            motion,
          )}
        >
          <div className="flex w-full items-start gap-4">
            <DialogPrimitive.Title
              className={cn('min-w-0 flex-1 font-ui [overflow-wrap:anywhere] text-foreground', wide ? 'text-4xl font-normal tracking-[-0.6px]' : 'text-lg font-bold')}
            >
              {title}
            </DialogPrimitive.Title>
            <DialogPrimitive.Close
              disabled={closeDisabled}
              render={<Button variant="ghost" icon={<X />} kbd={wide || escOnCancel ? undefined : 'Esc'} aria-label={closeLabel} data-cancel="" className="px-2.5 [&>svg]:text-muted-foreground" />}
            />
          </div>
          {scrollEdges && subject !== undefined && (
            <DialogPrimitive.Description className="w-full pt-2 font-ui text-sm leading-normal font-normal [overflow-wrap:anywhere] text-muted-foreground">{subject}</DialogPrimitive.Description>
          )}
          <div
            className={cn(
              'min-h-0 w-full flex-1 overflow-y-auto',
              // Dark shades the edges with the shadow colour: its foreground is off-white.
              scrollEdges &&
                'border-y border-border shadow-[inset_0_8px_10px_color-mix(in_srgb,var(--foreground)_8%,transparent),inset_0_-8px_10px_color-mix(in_srgb,var(--foreground)_8%,transparent)] dark:shadow-[inset_0_8px_10px_color-mix(in_srgb,var(--shadow)_66%,transparent),inset_0_-8px_10px_color-mix(in_srgb,var(--shadow)_66%,transparent)]',
            )}
          >
            {!scrollEdges && subject !== undefined && (
              <DialogPrimitive.Description className="pt-2 font-ui text-sm leading-normal font-normal [overflow-wrap:anywhere] text-muted-foreground">{subject}</DialogPrimitive.Description>
            )}
            {children !== undefined && <div className={cn('flex w-full flex-col', scrollEdges ? 'gap-5 py-4' : 'gap-2 pt-5')}>{children}</div>}
            {callout !== undefined && <div className="w-full pt-3">{callout}</div>}
          </div>
          {footerCallout !== undefined && <div className="w-full pt-3">{footerCallout}</div>}
          <div className="flex w-full items-center justify-end gap-2 pt-6">{actions}</div>
        </DialogPrimitive.Popup>
      </DialogPrimitive.Portal>
    </DialogPrimitive.Root>
  );
}

export { Dialog };
