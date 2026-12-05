import type { Meta, StoryObj } from '@storybook/react-vite';
import { Ellipsis, List, Play, Search } from 'lucide-react';
import { fn } from 'storybook/test';
import { Badge } from '@/components/ui/badge';
import { SectionLabel } from '@/components/ui/section-label';
import { Button } from '@/components/ui/button';
import { Fact } from '@/components/ui/fact';
import { HeaderPlayLine, HeaderTitle } from '@/components/ui/header-title';
import { StatusInline } from '@/components/ui/status-inline';

// Sample artwork as inline SVG; the app gets poster and backdrop URLs from Sonarr or Radarr.
const svg = (width: number, height: number, from: string, to: string) => `data:image/svg+xml,${encodeURIComponent(
  `<svg xmlns="http://www.w3.org/2000/svg" width="${width}" height="${height}"><defs><linearGradient id="g" x2="1" y2="1"><stop offset="0" stop-color="${from}"/><stop offset="1" stop-color="${to}"/></linearGradient></defs><rect width="100%" height="100%" fill="url(#g)"/></svg>`,
)}`;
const posterUrl = svg(420, 630, '#1d4e5f', '#c9d8c5');
const backdropUrl = svg(1280, 720, '#7fa7b5', '#e8efe9');

const meta = {
  title: 'Headers & navigation/HeaderTitle',
  component: HeaderTitle,
  tags: ['autodocs'],
  parameters: { design: { type: 'figma', url: 'https://www.figma.com/design/xXlrfBjHLkPumAfRzEFXtO/media-manager-2----design-library?node-id=12-4118' }, layout: 'fullscreen' },
  args: {
    title: 'Severance',
    posterUrl,
    backdropUrl,
    section: <SectionLabel label="TV" place="Library" href="/library" onClick={fn()} />,
    bookmark: { state: 'all', onToggle: fn() },
    meta: 'TV · Apple TV+ · 2022 · Continuing · TV-MA · ★ 8.7 · 2 seasons · 19 episodes',
    badges: (
      <>
        <Badge variant="strong">In library</Badge>
        <Badge variant="warning">Missing 3 episodes</Badge>
      </>
    ),
    overview: 'Mark leads a team of office workers whose memories have been surgically divided between their work and personal lives.',
    primary: <Button size="large" icon={<Search />} onClick={fn()}>Search automatically</Button>,
    secondary: <Button variant="outline" size="large" icon={<List />} onClick={fn()}>Pick a release</Button>,
    more: <Button variant="outline" size="large" iconOnly icon={<Ellipsis />} aria-label="More actions" />,
    facts: (
      <>
        <Fact label="Next episode">Fri 24 Jan</Fact>
        <Fact label="Size on disk">142.6 GB</Fact>
        <Fact label="Quality profile">HD-1080p</Fact>
        <Fact label="Seasons">2 · 19 episodes</Fact>
      </>
    ),
  },
} satisfies Meta<typeof HeaderTitle>;

export default meta;
type Story = StoryObj<typeof meta>;

export const Default: Story = {};

// The title page layout the app uses: backdrop fills the header, actions at the right, no overview or facts.
export const ActionsRight: Story = {
  // The tall backdrop sits at -z-10; the app's main is isolated so it stays visible, and this wrapper does the same.
  decorators: [(Story) => <main className="isolate"><Story /></main>],
  args: { actionsRight: true },
};

// The scrolled header has no Play line, so Search stays the filled main button even on a title that can play.
export const Compact: Story = {
  args: {
    compact: true,
    more: <Button variant="ghost" size="large" iconOnly icon={<Ellipsis />} aria-label="More actions" />,
  },
};

export const NotMonitored: Story = { args: { bookmark: { state: 'none', onToggle: fn() } } };

export const PartlyMonitored: Story = { args: { bookmark: { state: 'mixed', onToggle: fn() } } };

export const MonitorRefused: Story = {
  args: { status: <StatusInline status="failed">Sonarr didn't answer.</StatusInline> },
};

export const NotAdded: Story = {
  args: {
    title: 'Dune: Part Two',
    section: <SectionLabel label="Search" place="“dune”" href="/search" onClick={fn()} />,
    bookmark: { state: 'none' },
    meta: 'Movie · Legendary Pictures · 2024 · Released · PG-13 · ★ 8.2',
    badges: <Badge>Not in library</Badge>,
    overview: 'Paul Atreides unites with Chani and the Fremen while on a warpath of revenge against the conspirators who destroyed his family.',
    primary: <Button size="large" onClick={fn()}>Add to Radarr</Button>,
    secondary: undefined,
    more: undefined,
    facts: undefined,
  },
};

export const WithoutArtwork: Story = { args: { posterUrl: undefined, backdropUrl: undefined } };

// title.pen NIjoo: the Play line under the badges with a saved position; Search missing and Pick a release move to outline.
export const PlayLineResume: Story = {
  decorators: [(Story) => <main className="isolate"><Story /></main>],
  args: {
    actionsRight: true,
    play: (
      <HeaderPlayLine
        action={<Button size="large" icon={<Play />} onClick={fn()}>Resume S2 E4</Button>}
        line1="Stopped at 21:00 · S2 E4 · Woe’s Hollow"
        line2="31 min left of 52 min"
      />
    ),
    primary: <Button variant="outline" size="large" icon={<Search />} onClick={fn()}>Search missing</Button>,
  },
};

// Download order state 1 (dFQMjELOx6ObLS0qOG3NCF 116:70148): nothing can play and the next season has no files, so Play is disabled.
export const PlayLineNotDownloaded: Story = {
  decorators: [(Story) => <main className="isolate"><Story /></main>],
  args: {
    actionsRight: true,
    play: <HeaderPlayLine disabledLabel="Play S2 E1" line1="Season 2 isn't downloaded yet" line2="Pick a season pack below to start" />,
  },
};

// p6VuR: a movie with two versions and no saved position; Play starts the highest quality at once.
export const PlayLineMovie: Story = {
  decorators: [(Story) => <main className="isolate"><Story /></main>],
  args: {
    actionsRight: true,
    title: 'Dune: Part Two',
    bookmark: undefined,
    meta: 'Movie · 2024 · ★ 8.2 · 2 h 46 min',
    badges: <Badge variant="strong">In library</Badge>,
    play: (
      <HeaderPlayLine
        action={<Button size="large" icon={<Play />} onClick={fn()}>Play</Button>}
        line1="2 h 46 min · plays 2160p WEB-DL"
        line2="Highest quality of 2 versions; the 1080p one is in the ••• menu"
      />
    ),
    primary: undefined,
  },
};
