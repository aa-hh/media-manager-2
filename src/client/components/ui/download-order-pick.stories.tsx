import type { Meta, StoryObj } from '@storybook/react-vite';
import { fn } from 'storybook/test';
import type { DownloadOrderLook } from '@/components/ui/download-order-episode';
import { DownloadOrderPick } from '@/components/ui/download-order-pick';

const url = 'https://www.figma.com/design/dFQMjELOx6ObLS0qOG3NCF?node-id=116-69361';

const boxes = (looks: DownloadOrderLook[]) => looks.map((look, index) => ({ episodeNumber: index + 1, look }));

const meta = {
  title: 'Actions & inputs/DownloadOrderPick',
  component: DownloadOrderPick,
  tags: ['autodocs'],
  parameters: { design: { type: 'figma', url } },
  args: {
    place: 'list',
    value: 'all',
    onValueChange: fn(),
    startEpisode: 1,
    hint: true,
    boxes: boxes([...Array<DownloadOrderLook>(8).fill('even'), 'unavailable', 'unavailable']),
    sentence: 'Every episode downloads side by side, and they finish around the same time. E09 and E10 have not aired yet.',
  },
  decorators: [(Story) => <div className="w-300"><Story /></div>],
} satisfies Meta<typeof DownloadOrderPick>;

export default meta;
type Story = StoryObj<typeof meta>;

// On top of the season-pack list, set to what this show used last time.
export const List: Story = {};

export const ListInOrder: Story = {
  args: {
    value: 'order',
    boxes: boxes(['first', 'first', 'next', 'next', 'later', 'later', 'later', 'later', 'unavailable', 'unavailable']),
    sentence: 'Darker episodes come first. Every episode still downloads; only the order changes. E09 and E10 have not aired yet.',
  },
};

// A show with no earlier choice has no hint.
export const ListFirstTime: Story = { args: { hint: false } };

export const TwentyTwoEpisodes: Story = {
  args: {
    boxes: boxes([...Array<DownloadOrderLook>(19).fill('even'), 'unavailable', 'unavailable', 'unavailable']),
    sentence: 'Every episode downloads side by side, and they finish around the same time. E20 to E22 have not aired yet.',
  },
};

// Inside "Season 2 is already in your library", under Keep: it starts at the first episode you do not have.
export const DialogKeep: Story = {
  decorators: [(Story) => <div className="w-128"><Story /></div>],
  args: {
    place: 'dialog',
    value: 'order',
    startEpisode: 4,
    boxes: boxes(['owned', 'owned', 'owned', 'first', 'first', 'next', 'next', 'later', 'unavailable', 'unavailable']),
    sentence: 'You have E01 to E03, so it starts at E04. Their new versions come last. Every episode still downloads; only the order changes. E09 and E10 have not aired yet.',
  },
};

export const DialogReplace: Story = {
  decorators: [(Story) => <div className="w-128"><Story /></div>],
  args: {
    place: 'dialog',
    value: 'order',
    boxes: boxes(['first', 'first', 'next', 'next', 'later', 'later', 'later', 'later', 'unavailable', 'unavailable']),
    sentence: 'Replacing starts from scratch, so E01 and E02 come first. Your current files play until their replacements arrive. Every episode still downloads. E09 and E10 have not aired yet.',
  },
};
