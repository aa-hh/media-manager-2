import type { Meta, StoryObj } from '@storybook/react-vite';
import { fn } from 'storybook/test';
import { DownloadOrderEpisode } from '@/components/ui/download-order-episode';

const url = 'https://www.figma.com/design/dFQMjELOx6ObLS0qOG3NCF?node-id=116-69361';

const meta = {
  title: 'Badges, marks & status/DownloadOrderEpisode',
  component: DownloadOrderEpisode,
  tags: ['autodocs'],
  parameters: { design: { type: 'figma', url } },
  args: { episodeNumber: 7, look: 'later' },
} satisfies Meta<typeof DownloadOrderEpisode>;

export default meta;
type Story = StoryObj<typeof meta>;

// A new download Plex can play.
export const Ready: Story = { args: { look: 'ready', episodeNumber: 1 } };

// A file you had before this grab.
export const Owned: Story = { args: { look: 'owned', episodeNumber: 2 } };

// One of the two on high.
export const First: Story = { args: { look: 'first' } };

export const Next: Story = { args: { look: 'next' } };

export const Later: Story = {};

// All at once: every box the same.
export const Even: Story = { args: { look: 'even' } };

// Not aired yet, or not in this pack.
export const Unavailable: Story = { args: { look: 'unavailable', episodeNumber: 10 } };

// A button named "Get E07 first", with the same words in its tooltip.
export const Clickable: Story = { args: { onClick: fn() } };
