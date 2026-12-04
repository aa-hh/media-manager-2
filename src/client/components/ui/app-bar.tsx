// Figma: AppBarDesktop — https://www.figma.com/design/xXlrfBjHLkPumAfRzEFXtO/media-manager-2----design-library?node-id=13-240
// Figma: AppBarNavItem — https://www.figma.com/design/xXlrfBjHLkPumAfRzEFXtO/media-manager-2----design-library?node-id=10-8353
import { type ComponentProps, type ReactNode, useLayoutEffect, useRef } from 'react';
import logo from '@/assets/logos/media-manager-2.png';
import logoOnDark from '@/assets/logos/media-manager-2-on-dark.png';
import { cn } from '@/lib/utils';

type AppBarNavItemProps = ComponentProps<'a'> & {
  /** The page this link opens is showing. */
  current?: boolean;
  /** Count pill; hidden at 0. */
  count?: number;
  /** Red pill on destructive-soft, for problems. */
  countRisk?: boolean;
};

/** One link in the app bar, 40 px. Active: selected fill and a black 600 label. aria-disabled greys it out. */
function AppBarNavItem({ current = false, count, countRisk = false, className, children, ...props }: AppBarNavItemProps) {
  return (
    <a
      aria-current={current ? 'page' : undefined}
      className={cn(
        'group inline-flex h-10 shrink-0 items-center gap-1.5 rounded-(--control-radius-default) px-2.5 font-ui text-sm',
        'transition-colors duration-(--duration-fast) ease-out active:duration-0 focus-ring',
        current
          ? 'bg-selected font-semibold text-foreground'
          : 'font-medium text-muted-foreground hover:bg-surface-hover hover:text-foreground active:bg-surface-pressed active:text-foreground',
        'aria-disabled:pointer-events-none aria-disabled:text-faint-foreground',
        className,
      )}
      {...props}
    >
      {children}
      {count !== undefined && count > 0 && (
        <span
          className={cn(
            'inline-flex h-4.5 items-center rounded-full px-1.5 font-data text-xs font-semibold group-aria-disabled:hidden',
            countRisk ? 'bg-destructive-soft text-destructive' : 'bg-muted text-muted-foreground',
          )}
        >
          {count}
        </span>
      )}
    </a>
  );
}

type AppBarDesktopProps = ComponentProps<'header'> & {
  /** The product name; may be a focusable heading element. */
  productName: ReactNode;
  /** The 48 px InputSearch; it fills the space between the name and the navigation. */
  search?: ReactNode;
  /** The WatchButton, first in the navigation and set apart from the links. */
  watch?: ReactNode;
  /** AppBarNavItem links. */
  nav?: ReactNode;
  navLabel?: string;
  /** Right end: the ghost Sign out button and its problem text. */
  actions?: ReactNode;
  /** Link props that turn the logo and product name into a link home; left out during setup, which has no page to go back to. */
  home?: ComponentProps<'a'>;
  /** Signed out: the product name only. */
  signedOut?: boolean;
};

/**
 * Top bar, 64 px, card at 70% over a 24 px blur so what scrolls under it shows through, a line under, page-margin side padding (80 px on the left in the desktop app). The 28 px logo is the small-size render, design/app-logo/small-on-light.png, or small-on-dark.png in dark mode.
 * Below 1536 px it stacks into three rows: the name with the actions at the right, the search at full width, then the navigation as one line that scrolls sideways. It grows to fit its rows (the actions may wrap); the setup bar, with neither search nor navigation, is one row.
 */
function AppBarDesktop({ productName, search, watch, nav, navLabel = 'Main', actions, signedOut = false, home, className, ...props }: AppBarDesktopProps) {
  const headerRef = useRef<HTMLElement>(null);
  // Title pages and Discover filters read --topbar, so it must equal the bar's real height at every width and font size.
  useLayoutEffect(() => {
    const header = headerRef.current;
    if (header === null) return;
    const root = document.documentElement;
    const measure = () => root.style.setProperty('--topbar', `${header.getBoundingClientRect().height}px`);
    measure();
    const observer = new ResizeObserver(measure);
    observer.observe(header);
    return () => {
      observer.disconnect();
      root.style.removeProperty('--topbar');
    };
  }, []);
  const brand = 'flex shrink-0 items-center gap-2.5 font-ui text-base font-extrabold tracking-[-0.2px] text-foreground max-2xl:mr-auto';
  const mark = (
    <>
      <img src={logo} alt="" width={28} height={28} className="size-7 dark:hidden" />
      <img src={logoOnDark} alt="" width={28} height={28} className="hidden size-7 dark:block" />
      {productName}
    </>
  );
  return (
    <header
      ref={headerRef}
      className={cn(
        'flex h-16 w-full items-center gap-6 border-b border-border bg-card/70 px-(--page-margin) backdrop-blur-[24px]',
        // Phone: DOM order stays name, search, navigation, actions; order puts the actions on the first row.
        'max-2xl:h-auto max-2xl:min-h-16 max-2xl:flex-wrap max-2xl:gap-3 max-2xl:py-3 max-2xl:has-[>nav]:pb-0',
        // Desktop app: the logo starts clear of the macOS window buttons, and the bar drags the window.
        'desktop:pl-20 desktop:[-webkit-app-region:drag] desktop:[&_:is(a,button,input,[role=button])]:[-webkit-app-region:no-drag]',
        className,
      )}
      {...props}
    >
      {home === undefined ? (
        <div className={brand}>{mark}</div>
      ) : (
        <a {...home} className={cn(brand, 'rounded-xs focus-ring', home.className)}>{mark}</a>
      )}
      {!signedOut && (
        <>
          <div className="flex min-w-0 flex-1 max-2xl:order-2 max-2xl:basis-full max-2xl:empty:hidden">{search}</div>
          {(watch !== undefined || nav !== undefined) && (
            <nav
              aria-label={navLabel}
              // Chrome scrolls a focused link into view only when it is wholly hidden; a half-hidden one would keep its ring clipped.
              onFocus={(event) => event.target.scrollIntoView({ block: 'nearest', inline: 'nearest' })}
              className={cn(
                'flex shrink-0 items-center gap-0.5',
                // Phone: one line that scrolls sideways with no scrollbar; 4 px of bleed, a 4 px scroll margin and 48 px of height keep focus rings unclipped.
                'max-2xl:order-3 max-2xl:-mx-1 max-2xl:h-12 max-2xl:w-[calc(100%+8px)] max-2xl:scroll-px-1 max-2xl:overflow-x-auto max-2xl:px-1 max-2xl:[scrollbar-width:none] max-2xl:[&::-webkit-scrollbar]:hidden',
              )}
            >
              {watch !== undefined && <span className="mr-5.5 flex shrink-0 max-2xl:mr-0.5">{watch}</span>}
              {nav}
            </nav>
          )}
          {actions !== undefined && <div className="flex shrink-0 items-center gap-3 max-2xl:order-1 max-2xl:ml-auto max-2xl:min-w-0 max-2xl:shrink max-2xl:flex-wrap max-2xl:justify-end">{actions}</div>}
        </>
      )}
    </header>
  );
}

export { AppBarDesktop, AppBarNavItem };
