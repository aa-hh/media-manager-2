import type { Meta, StoryObj } from '@storybook/react-vite';
import { fn } from 'storybook/test';
import { WatchEpisodeCard } from '@/components/ui/watch-episode-card';

const art = (top: string, bottom: string, sun: string) => `data:image/svg+xml,${encodeURIComponent(
  `<svg xmlns="http://www.w3.org/2000/svg" width="512" height="288"><defs><linearGradient id="g" x2="0" y2="1"><stop offset="0" stop-color="${top}"/><stop offset="1" stop-color="${bottom}"/></linearGradient></defs><rect width="512" height="288" fill="url(#g)"/><circle cx="300" cy="110" r="44" fill="${sun}"/></svg>`,
)}`;

// The episode's own still (watched, partly watched) and a piece of show fan art (everything else).
const still = art('#3b2d4a', '#7a4f56', '#f3d3a4');
const fanArt = art('#f0b27a', '#5b3346', '#f6d6b0');

const meta = {
  title: 'Watch/WatchEpisodeCard',
  component: WatchEpisodeCard,
  parameters: { design: { type: 'figma', url: 'https://www.figma.com/design/dFQMjELOx6ObLS0qOG3NCF/?node-id=101-8970' } },
  // Watch screens are always dark.
  globals: { theme: 'dark' },
  tags: ['autodocs'],
  decorators: [(Story) => <div className="bg-background p-6"><Story /></div>],
  args: { state: 'watched', title: '4 · Lantern Night', meta: '49 min', image: still, onPlay: fn(), onManage: fn() },
} satisfies Meta<typeof WatchEpisodeCard>;

export default meta;
type Story = StoryObj<typeof meta>;

// Its own picture and a tick.
export const Watched: Story = {};

// Its own picture and the watch bar.
export const PartlyWatched: Story = { args: { state: 'partly', title: '5 · Drowned Bell', meta: '31 min left', watchedPercent: 40 } };

// Show fan art and the Up next tag.
export const UpNext: Story = { args: { state: 'unwatched', title: '6 · Fog Bell', meta: '49 min', image: fanArt, upNext: true } };

// Show fan art, never its own picture.
export const Unwatched: Story = { args: { state: 'unwatched', title: '7 · The Far Bank', meta: '51 min', image: fanArt } };

// Keyboard focus: the ring and the play mark.
export const UnwatchedFocused: Story = {
  args: Unwatched.args,
  play: async ({ userEvent }) => {
    await userEvent.tab();
  },
};

// Dimmed; Manage appears on hover and focus.
export const NotOnDisk: Story = { args: { state: 'not-on-disk', title: '4 · Ash Ferry', meta: 'Not downloaded', image: still } };

// Keyboard focus reaches Manage.
export const NotOnDiskFocused: Story = {
  args: NotOnDisk.args,
  play: async ({ userEvent }) => {
    await userEvent.tab();
  },
};

// Dimmed, the air date in a large banner, cannot be chosen.
export const NotAired: Story = { args: { state: 'not-aired', title: '5 · Cross Current', meta: 'Not aired yet', image: fanArt, airDate: 'Airs Fri 21 Nov' } };

// No picture yet: the card colour.
export const NoPicture: Story = { args: { state: 'unwatched', title: '8 · Undertow', meta: '55 min', image: null } };
