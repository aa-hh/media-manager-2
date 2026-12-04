import type { Meta, StoryObj } from '@storybook/react-vite';
import { LogOut, Settings } from 'lucide-react';
import type { CSSProperties } from 'react';
import { expect, fn, waitFor } from 'storybook/test';
import { AppBarDesktop, AppBarNavItem } from '@/components/ui/app-bar';
import { Button } from '@/components/ui/button';
import { InputSearch } from '@/components/ui/input-search';
import { StatusInline } from '@/components/ui/status-inline';
import { WatchButton } from '@/components/ui/watch-button';

const navItems = [
  { label: 'Library', path: '/library', count: undefined, risk: false },
  { label: 'Discover', path: '/discover', count: undefined, risk: false },
  { label: 'Calendar', path: '/calendar', count: undefined, risk: false },
  { label: 'Downloads', path: '/downloads', count: 3, risk: false },
  { label: 'Flagged', path: '/flagged', count: 2, risk: true },
  { label: 'History', path: '/history', count: undefined, risk: false },
  { label: 'Health', path: '/health', count: 1, risk: false },
];

const nav = (current: string, disabled = false) => navItems.map((item) => (
  <AppBarNavItem
    key={item.path}
    href={item.path}
    current={item.path === current}
    count={item.count}
    countRisk={item.risk}
    aria-disabled={disabled || undefined}
    onClick={(event) => event.preventDefault()}
  >
    {item.label}
  </AppBarNavItem>
));

const search = (
  <form role="search" className="flex min-w-0 flex-1" onSubmit={(event) => event.preventDefault()}>
    <InputSearch
      type="search"
      aria-label="Search library, Sonarr and Radarr"
      placeholder="Search..."
      defaultValue=""
      onClear={fn()}
      kbd="/"
      wrapperClassName="w-full min-w-0 2xl:w-160"
    />
  </form>
);

const watch = (current = false) => <WatchButton href="/" current={current} onClick={(event) => event.preventDefault()} />;

const actions = (signOut = 'Sign out', problem?: string) => (
  <>
    <Button variant="ghost" iconOnly icon={<Settings />} aria-label="Settings" className="text-muted-foreground [&>svg]:size-4.5" />
    {problem !== undefined && <StatusInline status="failed" role="alert">{problem}</StatusInline>}
    <Button variant="ghost" disabled={signOut === 'Signing out…'}>{signOut}</Button>
  </>
);

const meta = {
  title: 'Headers & navigation/AppBar',
  component: AppBarDesktop,
  tags: ['autodocs'],
  parameters: { design: { type: 'figma', url: 'https://www.figma.com/design/xXlrfBjHLkPumAfRzEFXtO/media-manager-2----design-library?node-id=13-240' }, layout: 'fullscreen' },
  args: {
    productName: <h1>media-manager-2</h1>,
    search,
    watch: watch(),
    nav: nav('/library'),
    actions: actions(),
  },
} satisfies Meta<typeof AppBarDesktop>;

export default meta;
type Story = StoryObj<typeof meta>;

export const Default: Story = {};

export const DownloadsCurrent: Story = { args: { nav: nav('/downloads') } };

export const NavDisabled: Story = { args: { nav: nav('/', true) } };

export const SigningOut: Story = { args: { actions: actions('Signing out…') } };

export const SignOutFailed: Story = { args: { actions: actions('Try sign out again', 'Sign-out failed. Your session may still be active.') } };

// The setup wizard's bar: no search or navigation, a ghost Sign out with the log-out icon.
export const Setup: Story = {
  args: {
    search: undefined,
    watch: undefined,
    nav: undefined,
    actions: <Button variant="ghost" icon={<LogOut />}>Sign out</Button>,
  },
};

export const SignedOut: Story = { args: { signedOut: true } };

// Home is showing: Watch is lit and no navigation item is current.
export const OnHome: Story = { args: { watch: watch(true), nav: nav('/') } };

// A 375 px box with the phone's 16 px margins. The bar's layout follows the window width, not this box: below 1536 px it
// stacks into three rows with the navigation scrolling sideways, so story checks (run 1200 px wide) show every bar story stacked.
const phone: Story['render'] = (args) => (
  <div className="w-93.75" style={{ '--page-margin': 'var(--page-margin-phone)' } as CSSProperties}>
    <AppBarDesktop {...args} />
  </div>
);

// Turns red if the stacked bar stops growing to fit its rows, a button runs past its right edge, or --topbar stops
// following the bar's measured height.
const fitsInBar: Story['play'] = async ({ canvasElement }) => {
  const header = canvasElement.querySelector('header')!;
  const box = header.getBoundingClientRect();
  await expect(canvasElement.querySelector('nav')!.getBoundingClientRect().bottom).toBeLessThanOrEqual(box.bottom);
  for (const button of header.querySelectorAll('button')) {
    await expect(button.getBoundingClientRect().right).toBeLessThanOrEqual(box.right);
  }
  await waitFor(() => expect(Math.round(parseFloat(getComputedStyle(document.documentElement).getPropertyValue('--topbar'))))
    .toBe(Math.round(header.getBoundingClientRect().height)));
};

export const Phone: Story = { args: OnHome.args, render: phone, play: fitsInBar };

// Home's sign-out failure on a phone: the message and "Try sign out again" wrap inside the bar.
export const PhoneSignOutFailed: Story = {
  args: { ...OnHome.args, actions: actions('Try sign out again', 'Sign-out failed. Your session may still be active.') },
  render: phone,
  play: fitsInBar,
};
