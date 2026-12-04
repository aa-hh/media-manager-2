// v2/WatchButton — https://www.figma.com/design/dFQMjELOx6ObLS0qOG3NCF?node-id=133-15432
import { Play } from 'lucide-react';
import type { ComponentProps } from 'react';
import { cn } from '@/lib/utils';

type WatchButtonProps = ComponentProps<'a'> & {
  /** Home is showing: the lime fill with the ink label, kept on hover and pressed. */
  current?: boolean;
};

/**
 * The top bar's Watch link to Home, drawn as the default Button with the Play icon. A plain <a> carrying the Button's
 * default classes, because Button rendered as a link adds role="button", so screen readers would announce a button.
 */
function WatchButton({ current = false, className, ...props }: WatchButtonProps) {
  return (
    <a
      aria-current={current ? 'page' : undefined}
      className={cn(
        'group relative isolate inline-flex shrink-0 items-center justify-center font-ui font-semibold whitespace-nowrap',
        'transition-colors duration-(--duration-fast) ease-out active:duration-0 focus-ring',
        // The fill lives on ::before so hover can grow it 2px each side without moving neighbours, as in Button.
        'before:absolute before:inset-0 before:-z-10 before:rounded-[inherit]',
        'before:transition-[inset,border-radius,background-color,border-color] before:duration-(--duration-fast) before:ease-out active:before:duration-0 motion-reduce:before:transition-none',
        'hover:before:-inset-0.5 hover:focus-visible:outline-offset-4',
        'h-(--control-h-default) gap-2 rounded-(--button-radius) hover:before:rounded-(--button-radius-hover) px-(--control-px-default) text-(length:--control-text-default) [&>svg]:size-(--control-icon-default)',
        current
          ? 'text-best-foreground before:bg-live'
          : 'text-action-foreground before:bg-action hover:before:bg-action-hover active:before:bg-action-pressed',
        className,
      )}
      {...props}
    >
      <Play />
      <span>Watch</span>
    </a>
  );
}

export { WatchButton };
