// Figma: W2 season names — https://www.figma.com/design/dFQMjELOx6ObLS0qOG3NCF/?node-id=100-8225 (the library's TabsTrigger)
import type { ComponentProps } from 'react';
import { TabsTrigger } from '@/components/ui/tabs-trigger';

type WatchSeasonTabProps = Omit<ComponentProps<typeof TabsTrigger>, 'children' | 'size' | 'icon' | 'count'> & {
  /** "Season 1" or "Specials"; shown even when the show has one season. */
  name: string;
};

/**
 * One season name inside Tabs and TabsList: the selected one is the Tabs value (white 600 label over the underline).
 * Arrow keys move between seasons; Tab leaves the row.
 */
function WatchSeasonTab({ name, ...props }: WatchSeasonTabProps) {
  return <TabsTrigger {...props}>{name}</TabsTrigger>;
}

export { WatchSeasonTab };
export type { WatchSeasonTabProps };
