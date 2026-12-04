import type { Meta, StoryObj } from '@storybook/react-vite';
import art from '@/assets/logos/media-manager-2.png';
import { WatchTile } from '@/components/ui/watch-tile';

const meta = {
  title: 'Cards & posters/WatchTile',
  component: WatchTile,
  tags: ['autodocs'],
  parameters: { design: { type: 'figma', url: 'https://www.figma.com/design/dFQMjELOx6ObLS0qOG3NCF?node-id=133-15437' } },
  args: { href: '/watch/show/1', poster: art, title: 'The Quiet Hours' },
} satisfies Meta<typeof WatchTile>;

export default meta;
type Story = StoryObj<typeof meta>;

export const Plain: Story = {};

export const Continue: Story = { args: { status: 'S2 E5 · 31 min left', watched: 40 } };

export const NoPoster: Story = { args: { poster: undefined } };

export const LongTitle: Story = { args: { title: 'The Extraordinarily Long and Winding Chronicle of the Lighthouse Keepers of the Northern Sea' } };
