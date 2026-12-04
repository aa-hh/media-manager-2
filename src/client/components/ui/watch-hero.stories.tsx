import type { Meta, StoryObj } from '@storybook/react-vite';
import { Ellipsis, Play } from 'lucide-react';
import { useState } from 'react';
import { fn } from 'storybook/test';
import { Button } from '@/components/ui/button';
import { WatchHero } from '@/components/ui/watch-hero';
import { WatchRatings } from '@/components/ui/watch-ratings';

const picture = (top: string, bottom: string) => `data:image/svg+xml,${encodeURIComponent(
  `<svg xmlns="http://www.w3.org/2000/svg" width="1600" height="900"><defs><linearGradient id="g" x2="0" y2="1"><stop offset="0" stop-color="${top}"/><stop offset="1" stop-color="${bottom}"/></linearGradient></defs><rect width="1600" height="900" fill="url(#g)"/><circle cx="1000" cy="380" r="220" fill="#f3d3a4" opacity="0.8"/></svg>`,
)}`;

const lettering = `data:image/svg+xml,${encodeURIComponent(
  '<svg xmlns="http://www.w3.org/2000/svg" width="400" height="90"><text x="0" y="78" font-family="Impact, sans-serif" font-size="88" fill="#f6ead7">HOLLOW CREEK</text></svg>',
)}`;

const seasonTwo = picture('#e7a36d', '#3a2333');
const seasonThree = picture('#7f8fc9', '#141826');

const actions = (
  <>
    <Button size="large" icon={<Play />} onClick={fn()}>Resume S2 E5 · 31 min left</Button>
    <Button size="large" variant="outline" iconOnly icon={<Ellipsis />} aria-label="Playback settings" onClick={fn()} />
  </>
);

const meta = {
  title: 'Watch/WatchHero',
  component: WatchHero,
  parameters: { layout: 'fullscreen', design: { type: 'figma', url: 'https://www.figma.com/design/dFQMjELOx6ObLS0qOG3NCF/?node-id=100-7588' } },
  // Watch screens are always dark.
  globals: { theme: 'dark' },
  tags: ['autodocs'],
  decorators: [(Story) => <div className="min-h-[640px] w-[1440px] bg-background pb-10"><Story /></div>],
  args: {
    title: 'Hollow Creek',
    logoUrls: [lettering],
    pictureUrl: seasonTwo,
    subtitle: 'S2 E5 · Drowned Bell',
    ratings: <WatchRatings ratings={[{ site: 'imdb', text: '8.1' }, { site: 'rottenTomatoes', text: '94%' }, { site: 'metacritic', text: '79' }]} />,
    summary: 'Mae takes a night crossing for a stranger who pays in old coins, and June hears the church bell ringing under the water.',
    actions,
  },
} satisfies Meta<typeof WatchHero>;

export default meta;
type Story = StoryObj<typeof meta>;

// W1: a show, the episode line under the lettering.
export const Show: Story = {};

// W4: a film, scores then the facts line, no episode line.
export const Film: Story = {
  args: {
    title: 'Pale Fire',
    subtitle: undefined,
    facts: '2025 · Thriller · 15',
    pictureUrl: picture('#7a2a3a', '#1a1216'),
    summary: 'A glassblower who restores church windows is hired to mend one the parish swears was never broken.',
    actions: <Button size="large" icon={<Play />} onClick={fn()}>Play</Button>,
  },
};

// The first lettering address fails, so the second one shows.
export const LetteringFallsThrough: Story = { args: { logoUrls: ['/missing-lettering.png', lettering] } };

// Every lettering address fails: the plain title.
export const PlainTitle: Story = { args: { logoUrls: ['/missing-lettering.png'] } };

// No picture: the page colour only.
export const NoPicture: Story = { args: { pictureUrl: null } };

// Changing season changes the picture: the old one dims, the new one fades in from 1.03 scale.
export const PictureChange: Story = {
  render: function Render(args) {
    const [season, setSeason] = useState(2);
    return (
      <WatchHero {...args} pictureUrl={season === 2 ? seasonTwo : seasonThree} subtitle={`Season ${season}`}>
        <div className="mt-8">
          <Button variant="outline" onClick={() => setSeason(season === 2 ? 3 : 2)}>Switch season</Button>
        </div>
      </WatchHero>
    );
  },
};
