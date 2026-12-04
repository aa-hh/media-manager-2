import type { Meta, StoryObj } from '@storybook/react-vite';
import { expect } from 'storybook/test';
import { WatchButton } from '@/components/ui/watch-button';

const meta = {
  title: 'Actions & inputs/WatchButton',
  component: WatchButton,
  tags: ['autodocs'],
  parameters: { design: { type: 'figma', url: 'https://www.figma.com/design/dFQMjELOx6ObLS0qOG3NCF?node-id=133-15432' } },
  args: { href: '/' },
} satisfies Meta<typeof WatchButton>;

export default meta;
type Story = StoryObj<typeof meta>;

// Turns red if WatchButton goes back to rendering through Button, which adds role="button" to the link.
export const Default: Story = {
  play: async ({ canvas }) => {
    const link = canvas.getByRole('link', { name: 'Watch' });
    await expect(link.tagName).toBe('A');
    await expect(link).toHaveAttribute('href', '/');
    await expect(link).not.toHaveAttribute('role');
    await expect(link).not.toHaveAttribute('aria-current');
  },
};

export const Current: Story = {
  args: { current: true },
  play: async ({ canvas }) => {
    const link = canvas.getByRole('link', { name: 'Watch' });
    await expect(link).not.toHaveAttribute('role');
    await expect(link).toHaveAttribute('aria-current', 'page');
  },
};
