// Figma: W2 cast — https://www.figma.com/design/dFQMjELOx6ObLS0qOG3NCF/?node-id=100-8240
import type { ComponentProps } from 'react';
import { cn } from '@/lib/utils';

type WatchCastMember = { name: string; character: string | null; photoUrl: string | null };

/** The empty portrait: a head and shoulders on the card colour. */
function EmptyPortrait() {
  return (
    <svg aria-hidden="true" viewBox="0 0 80 80" className="size-20 shrink-0 rounded-full bg-card fill-faint-foreground">
      <ellipse cx="40" cy="30.4" rx="12.8" ry="14.4" />
      <ellipse cx="40" cy="73.6" rx="28.8" ry="24" />
    </svg>
  );
}

/** A row of people, 110 wide and 40 apart: an 80 px round photo, the name, then the character. Not interactive (no person pages yet). */
function WatchCast({ cast, className, ...props }: ComponentProps<'ul'> & { cast: WatchCastMember[] }) {
  return (
    <ul className={cn('flex flex-wrap gap-x-10 gap-y-6', className)} {...props}>
      {cast.map((member, index) => (
        <li key={`${member.name}-${index}`} className="flex w-[110px] flex-col">
          {member.photoUrl === null
            ? <EmptyPortrait />
            : <img src={member.photoUrl} alt="" loading="lazy" className="size-20 rounded-full bg-card object-cover" />}
          <span className="mt-2.5 truncate font-ui text-sm leading-5 font-semibold text-foreground">{member.name}</span>
          {member.character !== null && <span className="truncate font-ui text-[13px] leading-[18px] text-muted-foreground">{member.character}</span>}
        </li>
      ))}
    </ul>
  );
}

export { WatchCast };
export type { WatchCastMember };
