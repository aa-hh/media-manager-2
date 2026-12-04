import { useSyncExternalStore } from 'react';

// The set lives outside the components so a panel closed mid-send cannot send again when reopened.
let held: ReadonlySet<string> = new Set();
const subscribers = new Set<() => void>();

const replace = (next: ReadonlySet<string>) => {
  held = next;
  for (const subscriber of subscribers) subscriber();
};

const subscribe = (subscriber: () => void) => {
  subscribers.add(subscriber);
  return () => {
    subscribers.delete(subscriber);
  };
};

export const hold = (key: string): boolean => {
  if (held.has(key)) return false;
  replace(new Set(held).add(key));
  return true;
};

export const release = (key: string): void => {
  const next = new Set(held);
  next.delete(key);
  replace(next);
};

export const useHeld = (): ReadonlySet<string> => useSyncExternalStore(subscribe, () => held);

export const holding = (prefix: string): boolean => [...held].some((key) => key.startsWith(prefix));
