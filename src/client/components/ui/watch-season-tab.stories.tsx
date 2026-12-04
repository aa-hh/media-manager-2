import type { Meta, StoryObj } from '@storybook/react-vite';
import { Tabs, TabsList } from '@/components/ui/tabs-trigger';
import { WatchSeasonTab } from '@/components/ui/watch-season-tab';

const meta = {
  title: 'Watch/WatchSeasonTab',
  component: WatchSeasonTab,
  parameters: { design: { type: 'figma', url: 'https://www.figma.com/design/dFQMjELOx6ObLS0qOG3NCF/?node-id=100-8225' } },
  // Watch screens are always dark.
  globals: { theme: 'dark' },
  tags: ['autodocs'],
  decorators: [(Story) => <div className="bg-background p-6"><Story /></div>],
  args: { name: 'Season 1', value: 1 },
} satisfies Meta<typeof WatchSeasonTab>;

export default meta;
type Story = StoryObj<typeof meta>;

// W2: three seasons, Season 3 selected.
export const Selected: Story = {
  render: () => (
    <Tabs defaultValue={3}>
      <TabsList className="gap-1">
        <WatchSeasonTab name="Season 1" value={1} />
        <WatchSeasonTab name="Season 2" value={2} />
        <WatchSeasonTab name="Season 3" value={3} />
      </TabsList>
    </Tabs>
  ),
};

// One season still shows its name; specials come last.
export const OneSeasonAndSpecials: Story = {
  render: () => (
    <div className="flex flex-col gap-6">
      <Tabs defaultValue={1}>
        <TabsList className="gap-1">
          <WatchSeasonTab name="Season 1" value={1} />
        </TabsList>
      </Tabs>
      <Tabs defaultValue={1}>
        <TabsList className="gap-1">
          <WatchSeasonTab name="Season 1" value={1} />
          <WatchSeasonTab name="Specials" value={0} />
        </TabsList>
      </Tabs>
    </div>
  ),
};

// Keyboard focus: the ring on the selected season.
export const Focused: Story = {
  render: Selected.render,
  play: async ({ userEvent }) => {
    await userEvent.tab();
  },
};
