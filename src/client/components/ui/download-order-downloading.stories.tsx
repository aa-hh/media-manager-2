import type { Meta, StoryObj } from '@storybook/react-vite';
import { fn } from 'storybook/test';
import { DownloadOrderDownloading } from '@/components/ui/download-order-downloading';
import type { DownloadOrderLook } from '@/components/ui/download-order-episode';

const url = 'https://www.figma.com/design/dFQMjELOx6ObLS0qOG3NCF?node-id=116-69361';

// Boxes still downloading take a click; ready, owned and not-aired ones do not.
const clickable: DownloadOrderLook[] = ['even', 'first', 'next', 'later'];
const boxes = (looks: DownloadOrderLook[]) => looks.map((look, index) => ({ episodeNumber: index + 1, look, onClick: clickable.includes(look) ? fn() : undefined }));

const meta = {
  title: 'Rows — titles & releases/DownloadOrderDownloading',
  component: DownloadOrderDownloading,
  tags: ['autodocs'],
  parameters: { design: { type: 'figma', url } },
  args: {
    value: 'all',
    onValueChange: fn(),
    startEpisode: 1,
    boxes: boxes([...Array<DownloadOrderLook>(8).fill('even'), 'unavailable', 'unavailable']),
    sentence: 'Nothing ready yet. All 8 aired episodes are downloading side by side.',
  },
  decorators: [(Story) => <div className="w-340"><Story /></div>],
} satisfies Meta<typeof DownloadOrderDownloading>;

export default meta;
type Story = StoryObj<typeof meta>;

export const AllAtOnce: Story = {};

export const Automatic: Story = {
  args: { sentence: 'Found automatically, so it uses what this show had last time. Every aired episode is downloading side by side.' },
};

export const InOrder: Story = {
  args: {
    value: 'order',
    boxes: boxes(['ready', 'ready', 'ready', 'first', 'first', 'first', 'next', 'next', 'unavailable', 'unavailable']),
    sentence: '3 of 8 ready to watch. E04 is being added to Plex. E05 and E06 come next; every episode still downloads.',
  },
};

// After a click on E07: it joins E03 on high.
export const Clicked: Story = {
  args: {
    value: 'order',
    boxes: boxes(['ready', 'ready', 'first', 'next', 'next', 'later', 'first', 'later', 'unavailable', 'unavailable']),
    sentence: '2 of 8 ready to watch. E07 and E03 come first; every episode still downloads. Click an episode to get it first.',
  },
};

export const Sending: Story = { args: { disabled: true } };

export const Failed: Story = { args: { failure: "rTorrent didn't answer." } };

export const TwentyTwoEpisodes: Story = {
  args: {
    value: 'order',
    boxes: boxes(['first', 'first', 'next', 'next', ...Array<DownloadOrderLook>(18).fill('later')]),
    sentence: 'Nothing ready yet. E01 and E02 come first; every episode still downloads.',
  },
};
