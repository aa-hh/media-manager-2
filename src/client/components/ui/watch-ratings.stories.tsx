import type { Meta, StoryObj } from '@storybook/react-vite';
import { WatchRatings } from '@/components/ui/watch-ratings';

const meta = {
  title: 'Watch/WatchRatings',
  component: WatchRatings,
  parameters: { design: { type: 'figma', url: 'https://www.figma.com/design/dFQMjELOx6ObLS0qOG3NCF/?node-id=98-7196' } },
  // Watch screens are always dark.
  globals: { theme: 'dark' },
  tags: ['autodocs'],
  decorators: [(Story) => <div className="bg-background p-6"><Story /></div>],
  args: {
    ratings: [
      { site: 'imdb', text: '8.1' },
      { site: 'rottenTomatoes', text: '94%' },
      { site: 'rottenTomatoesAudience', text: '88%' },
      { site: 'metacritic', text: '79' },
    ],
  },
} satisfies Meta<typeof WatchRatings>;

export default meta;
type Story = StoryObj<typeof meta>;

// A show: IMDb, Rotten Tomatoes critics and audience at 60% or above (fresh, upright), Metacritic.
export const Show: Story = {};

// Under 60%: the rotten tomato and the spilled popcorn.
export const BelowSixty: Story = {
  args: { ratings: [{ site: 'imdb', text: '5.2' }, { site: 'rottenTomatoes', text: '41%' }, { site: 'rottenTomatoesAudience', text: '55%' }, { site: 'metacritic', text: '38' }] },
};

// A film also carries TMDB and Trakt.
export const Film: Story = {
  args: { ratings: [{ site: 'imdb', text: '7.6' }, { site: 'tmdb', text: '74%' }, { site: 'trakt', text: '81%' }, { site: 'rottenTomatoes', text: '88%' }, { site: 'metacritic', text: '74' }] },
};

// A site with no logo file is left out.
export const UnknownSiteLeftOut: Story = { args: { ratings: [{ site: 'imdb', text: '8.1' }, { site: 'letterboxd', text: '3.9' }] } };
