import type { Meta, StoryObj } from '@storybook/react-vite';
import { WatchCast } from '@/components/ui/watch-cast';

const photo = (colour: string) => `data:image/svg+xml,${encodeURIComponent(
  `<svg xmlns="http://www.w3.org/2000/svg" width="160" height="160"><rect width="160" height="160" fill="${colour}"/><circle cx="80" cy="62" r="28" fill="#f3d3a4"/></svg>`,
)}`;

const meta = {
  title: 'Watch/WatchCast',
  component: WatchCast,
  parameters: { design: { type: 'figma', url: 'https://www.figma.com/design/dFQMjELOx6ObLS0qOG3NCF/?node-id=100-8200' } },
  // Watch screens are always dark.
  globals: { theme: 'dark' },
  tags: ['autodocs'],
  decorators: [(Story) => <div className="w-[1200px] bg-background p-6"><Story /></div>],
  args: {
    cast: [
      { name: 'Ines Calder', character: 'Mae', photoUrl: photo('#5b3346') },
      { name: 'Rhea Vance', character: 'June', photoUrl: photo('#2f4a5e') },
      { name: 'Tomas Reyne', character: 'Sheriff Pike', photoUrl: photo('#4a3b2d') },
      { name: 'Mira Osei', character: 'Dell', photoUrl: photo('#3b4a2d') },
    ],
  },
} satisfies Meta<typeof WatchCast>;

export default meta;
type Story = StoryObj<typeof meta>;

// Photo, name and character.
export const WithPhotos: Story = {};

// W2: no photos, the empty portrait for each.
export const NoPhotos: Story = {
  args: {
    cast: ['Ines Calder', 'Rhea Vance', 'Tomas Reyne', 'Mira Osei', 'Jon Hartle', 'Ada Lusk', 'Pell Morrow', 'Kit Arden'].map((name, index) => ({
      name,
      character: ['Mae', 'June', 'Sheriff Pike', 'Dell', 'Father Alder', 'Young Mae', 'Ferry inspector', 'Hollis'][index],
      photoUrl: null,
    })),
  },
};

// A long name and no character listed.
export const LongNameNoCharacter: Story = { args: { cast: [{ name: 'Bartholomew Featherstonehaugh', character: null, photoUrl: null }] } };
