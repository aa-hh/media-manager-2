// Figma: v2/Watch/Ratings/Web — https://www.figma.com/design/dFQMjELOx6ObLS0qOG3NCF/?node-id=98-7196
import type { ComponentProps } from 'react';
import { Logo, type LogoName } from '@/components/ui/logo';
import { cn } from '@/lib/utils';
import type { RatingEntry } from '@/watch/model';

// Rotten Tomatoes' own rule: fresh (critics) and upright (audience) at 60% or above.
const fresh = (text: string) => Number.parseFloat(text) >= 60;

const logoFor = (entry: RatingEntry): LogoName | undefined => {
  switch (entry.site) {
    case 'imdb': return 'imdb';
    case 'rottenTomatoes': return fresh(entry.text) ? 'rotten-tomatoes-fresh' : 'rotten-tomatoes-rotten';
    case 'rottenTomatoesAudience': return fresh(entry.text) ? 'rotten-tomatoes-audience-upright' : 'rotten-tomatoes-audience-spilled';
    case 'metacritic': return 'metacritic';
    case 'tmdb': return 'tmdb';
    case 'trakt': return 'trakt';
    default: return undefined;
  }
};

// Wordmarks are wider than tall; the rest sit in a 28 px square.
const logoSize: Partial<Record<LogoName, string>> = { imdb: 'h-7 w-9', tmdb: 'h-7 w-12' };

/** Each score after its rating site's own logo, 24 px apart. A site with no logo file is left out rather than given a made-up mark. */
function WatchRatings({ ratings, className, ...props }: ComponentProps<'ul'> & { ratings: RatingEntry[] }) {
  const shown = ratings.flatMap((entry) => {
    const logo = logoFor(entry);
    return logo === undefined ? [] : [{ ...entry, logo }];
  });
  if (shown.length === 0) return null;
  return (
    <ul className={cn('flex flex-wrap items-center gap-x-6 gap-y-2', className)} {...props}>
      {shown.map((entry) => (
        <li key={entry.site} className="flex items-center gap-2">
          <Logo name={entry.logo} className={logoSize[entry.logo] ?? 'size-7'} />
          <span className="font-data text-[20px] font-semibold text-foreground">{entry.text}</span>
        </li>
      ))}
    </ul>
  );
}

export { WatchRatings };
