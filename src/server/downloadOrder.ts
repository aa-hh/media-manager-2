import { basename } from 'node:path';
import type { DatabaseSync } from 'node:sqlite';
import type { EventHub } from './events.js';
import { getPreference, setPreference } from './preferences.js';
import type { ArrServices } from './services/arr.js';
import type { XmlRpcParam } from './services/rtorrent.js';
import { findGrab } from './torrentGrabs.js';
import { listTorrents } from './torrents.js';
import { episodeCodes, isVideo } from './versionImport.js';

type XmlRpcCall = (method: string, params: readonly XmlRpcParam[]) => Promise<unknown>;
type Mode = 'all' | 'order';

export type PackEpisode = {
  episodeId: number;
  episodeNumber: number;
  owned: boolean;
  state: 'unavailable' | 'even' | 'first' | 'next' | 'later' | 'downloaded' | 'adding' | 'imported';
  percent: number | null;
};

export type Pack = {
  hash: string;
  seriesId: number;
  seasonNumber: number;
  mode: Mode;
  version: 'tracked' | 'second';
  automatic: boolean;
  startEpisode: number;
  first: number[];
  clicked: boolean;
  episodes: PackEpisode[];
};

type Order = {
  hash: string;
  seriesId: number;
  seasonNumber: number;
  version: 'tracked' | 'second';
  mode: Mode;
  automatic: boolean;
  startEpisode: number;
  queue: number[];
  seasonEpisodes: { episodeId: number; episodeNumber: number }[];
};

type OrderFile = {
  fileIndex: number;
  episodeId: number;
  episodeNumber: number;
  owned: boolean;
  completed: number;
  size: number;
  importSentAt: number | null;
  importedAt: number | null;
};

type Completion = { completed: number; size: number; priority: number };

const ADDING_MS = 10 * 60_000;
const choiceKey = (seriesId: number) => `downloadOrder.${seriesId}`;

const finished = (file: { completed: number; size: number }) => file.completed === file.size;

// Matched episode numbers ascending from the start, wrapping to lower numbers, with owned ones moved to the end.
const defaultQueue = (numbers: number[], start: number, owned: Set<number>) => {
  const sorted = [...new Set(numbers)].sort((a, b) => a - b);
  const rotated = [...sorted.filter((number) => number >= start), ...sorted.filter((number) => number < start)];
  return [...rotated.filter((number) => !owned.has(number)), ...rotated.filter((number) => owned.has(number))];
};

const readOrder = (row: Record<string, unknown>): Order => ({
  hash: String(row.hash),
  seriesId: Number(row.series_id),
  seasonNumber: Number(row.season_number),
  version: row.version as Order['version'],
  mode: row.mode as Mode,
  automatic: row.automatic === 1,
  startEpisode: Number(row.start_episode),
  queue: JSON.parse(String(row.queue)) as number[],
  seasonEpisodes: JSON.parse(String(row.season_episodes)) as Order['seasonEpisodes'],
});

const readFile = (row: Record<string, unknown>): OrderFile => ({
  fileIndex: Number(row.file_index),
  episodeId: Number(row.episode_id),
  episodeNumber: Number(row.episode_number),
  owned: row.owned === 1,
  completed: Number(row.completed_chunks),
  size: Number(row.size_chunks),
  importSentAt: row.import_sent_at === null ? null : Number(row.import_sent_at),
  importedAt: row.imported_at === null ? null : Number(row.imported_at),
});

// A season pack downloads All at once (every file at priority 1) or In order (the next two unfinished episodes at 2).
// Invariants: priority 0 is never sent, and a file rTorrent holds at 0 is never sent a new priority or counted among the two.
export const createDownloadOrder = (options: {
  database: DatabaseSync;
  rtorrent: { call: XmlRpcCall };
  arr: ArrServices;
  events: EventHub;
  now?: () => number;
}) => {
  const { database, rtorrent, arr, events } = options;
  const now = options.now ?? Date.now;
  // Torrents checked and found not to be packs; never checked again while the server runs.
  const skipped = new Set<string>();
  // Each file's priority at the last read, so the view never counts a file held at 0 among the two on high.
  const priorities = new Map<string, number[]>();
  // The last view published per hash, as JSON.
  const published = new Map<string, string>();

  const orderFor = (hash: string) => {
    const row = database.prepare('SELECT * FROM download_orders WHERE hash = ?').get(hash);
    return row === undefined ? undefined : readOrder(row as Record<string, unknown>);
  };
  const filesFor = (hash: string) => database
    .prepare('SELECT * FROM download_order_files WHERE hash = ? ORDER BY file_index, episode_id')
    .all(hash)
    .map((row) => readFile(row as Record<string, unknown>));
  const liveIncomplete = () => new Set(listTorrents(database)
    .filter((torrent) => torrent.goneAt === null && !torrent.complete)
    .map((torrent) => torrent.hash));
  // A tracked torrent the stall fix handed over is no longer the owner's pack: never adopted, raised, listed or changed.
  // A Keep pack stays, since the stall fix's replacement concerns only the owner's tracked download.
  const replaced = (hash: string) => database.prepare('SELECT 1 FROM stall_watch WHERE hash = ? AND replaced_at IS NOT NULL').get(hash) !== undefined;
  const handedOver = (order: Order) => order.version === 'tracked' && replaced(order.hash);
  // The packs shown and changeable: live, incomplete, not handed over, and only the newest (latest created_at) of a season.
  const visible = () => {
    const live = liveIncomplete();
    const orders = database.prepare('SELECT * FROM download_orders ORDER BY created_at, hash').all()
      .map((row) => readOrder(row as Record<string, unknown>))
      .filter((order) => live.has(order.hash) && !handedOver(order));
    const newest = new Map(orders.map((order) => [`${order.seriesId}:${order.seasonNumber}`, order.hash]));
    return new Map(orders.filter((order) => newest.get(`${order.seriesId}:${order.seasonNumber}`) === order.hash).map((order) => [order.hash, order]));
  };

  const readCompletion = async (hash: string): Promise<Completion[]> => {
    const answer = await rtorrent.call('f.multicall', [hash, '', 'f.completed_chunks=', 'f.size_chunks=', 'f.priority=']);
    if (!Array.isArray(answer)) throw new Error('rTorrent sent a malformed file list.');
    return answer.map((row) => {
      if (!Array.isArray(row) || row.length !== 3 || !row.every((value) => Number.isSafeInteger(value) && value >= 0)) {
        throw new Error('rTorrent sent a malformed file list.');
      }
      return { completed: row[0] as number, size: row[1] as number, priority: row[2] as number };
    });
  };

  // The episodes of the queue on high: the first two with a file that is unfinished and not held at 0.
  const highEpisodes = (order: Order, files: OrderFile[], current: number[] | undefined) => {
    if (order.mode === 'all') return [];
    const high: number[] = [];
    for (const number of order.queue) {
      if (high.length === 2) break;
      if (files.some((file) => file.episodeNumber === number && !finished(file) && current?.[file.fileIndex] !== 0)) high.push(number);
    }
    return high;
  };

  const store = (hash: string, completion: Completion[]) => {
    const update = database.prepare('UPDATE download_order_files SET completed_chunks = ?, size_chunks = ? WHERE hash = ? AND file_index = ?');
    database.exec('BEGIN IMMEDIATE;');
    try {
      completion.forEach((file, index) => update.run(file.completed, file.size, hash, index));
      database.exec('COMMIT;');
    } catch (error) {
      database.exec('ROLLBACK;');
      throw error;
    }
    priorities.set(hash, completion.map((file) => file.priority));
  };

  const apply = async (order: Order, completion?: Completion[]) => {
    const read = completion ?? await readCompletion(order.hash);
    store(order.hash, read);
    const files = filesFor(order.hash);
    const high = new Set(highEpisodes(order, files, priorities.get(order.hash)));
    const raised = new Set(files
      .filter((file) => high.has(file.episodeNumber) && !finished(file) && read[file.fileIndex]?.priority !== 0)
      .map((file) => file.fileIndex));
    let sent = false;
    for (const [index, file] of read.entries()) {
      const wanted = raised.has(index) ? 2 : 1;
      if (file.priority === 0 || file.priority === wanted) continue;
      await rtorrent.call('f.priority.set', [`${order.hash}:f${index}`, wanted]);
      file.priority = wanted;
      sent = true;
    }
    if (sent) {
      await rtorrent.call('d.update_priorities', [order.hash]);
      priorities.set(order.hash, read.map((file) => file.priority));
    }
  };

  const view = (order: Order): Pack => {
    const files = filesFor(order.hash);
    const first = highEpisodes(order, files, priorities.get(order.hash));
    const unfinished = order.queue.filter((number) => !first.includes(number)
      && files.some((file) => file.episodeNumber === number && !finished(file)));
    const next = unfinished.slice(0, 2);
    const versionStates = new Map(order.version === 'second'
      ? database.prepare("SELECT episode_id, state FROM second_versions WHERE upper(hash) = ? AND service = 'sonarr'")
        .all(order.hash.toUpperCase()).map((row): [number, string] => [Number(row.episode_id), String(row.state)])
      : []);
    const at = now();
    const episodes = order.seasonEpisodes.map(({ episodeId, episodeNumber }): PackEpisode => {
      const mine = files.filter((file) => file.episodeId === episodeId);
      if (mine.length === 0) return { episodeId, episodeNumber, owned: false, state: 'unavailable', percent: null };
      const owned = mine.some((file) => file.owned);
      if (mine.every(finished)) {
        const versionState = versionStates.get(episodeId);
        const imported = order.version === 'second' ? versionState === 'imported' : mine.every((file) => file.importedAt !== null);
        const adding = order.version === 'second'
          ? versionState === 'importing'
          : mine.some((file) => file.importSentAt !== null && at - file.importSentAt < ADDING_MS);
        return { episodeId, episodeNumber, owned, state: imported ? 'imported' : adding ? 'adding' : 'downloaded', percent: null };
      }
      const completed = mine.reduce((sum, file) => sum + file.completed, 0);
      const size = mine.reduce((sum, file) => sum + file.size, 0);
      const state = order.mode === 'all' ? 'even'
        : first.includes(episodeNumber) ? 'first' : next.includes(episodeNumber) ? 'next' : 'later';
      return { episodeId, episodeNumber, owned, state, percent: size > 0 ? Math.floor((completed / size) * 100) : 0 };
    });
    const ownedNumbers = new Set(files.filter((file) => file.owned).map((file) => file.episodeNumber));
    const standard = defaultQueue(files.map((file) => file.episodeNumber), order.startEpisode, ownedNumbers);
    return {
      hash: order.hash,
      seriesId: order.seriesId,
      seasonNumber: order.seasonNumber,
      mode: order.mode,
      version: order.version,
      automatic: order.automatic,
      startEpisode: order.startEpisode,
      first,
      clicked: JSON.stringify(standard) !== JSON.stringify(order.queue),
      episodes,
    };
  };

  const current = (hash: string) => {
    const order = visible().get(hash);
    return order === undefined ? null : view(order);
  };

  const publish = (hash: string, pack: Pack | null) => {
    const json = JSON.stringify(pack);
    if ((published.get(hash) ?? 'null') === json) return;
    if (pack === null) published.delete(hash);
    else published.set(hash, json);
    events.publish('download-order', { hash, pack });
  };

  // A live, incomplete torrent becomes a pack when it holds at least two video files of one Sonarr season it was grabbed for.
  const adopt = async (hash: string) => {
    const paths = database.prepare('SELECT "index", path FROM torrent_files WHERE hash = ? ORDER BY "index"').all(hash)
      .map((row) => ({ index: Number(row.index), path: String(row.path) }));
    if (paths.length === 0) return;
    const versions = database.prepare(`SELECT series_id, episode_id FROM second_versions
      WHERE upper(hash) = ? AND service = 'sonarr' AND state IN ('sending', 'downloading', 'importing')`).all(hash.toUpperCase())
      .map((row) => ({ seriesId: Number(row.series_id), episodeId: Number(row.episode_id) }));
    const grab = findGrab(database, hash);
    const version = versions.length > 0 ? 'second' : 'tracked';
    if (version === 'tracked' && replaced(hash)) return;
    let seriesId: number;
    let wanted: Set<number>;
    if (versions.length > 0) {
      seriesId = versions[0].seriesId;
      wanted = new Set(versions.map((row) => row.episodeId));
    } else if (grab !== undefined && grab.service === 'sonarr' && grab.seriesId !== null && grab.episodeIds.length > 0) {
      seriesId = grab.seriesId;
      wanted = new Set(grab.episodeIds);
    } else {
      // A season grab made in this app has no episode ids until Sonarr's history is read, so it is looked at again.
      return;
    }
    const answer = await arr.sonarr.episodes(seriesId);
    if (answer.kind !== 'ok') return;
    const episodes = answer.value;
    const matches = paths.filter((file) => isVideo(file.path)).flatMap((file) => episodeCodes(basename(file.path)).flatMap((code) => {
      const episode = episodes.find((item) => wanted.has(item.id) && item.seasonNumber === code.season && item.episodeNumber === code.episode);
      return episode === undefined ? [] : [{ fileIndex: file.index, episode }];
    }));
    const filesPerSeason = new Map<number, Set<number>>();
    for (const match of matches) {
      const files = filesPerSeason.get(match.episode.seasonNumber) ?? new Set<number>();
      files.add(match.fileIndex);
      filesPerSeason.set(match.episode.seasonNumber, files);
    }
    const [seasonNumber, seasonFiles] = [...filesPerSeason].sort(([a, filesA], [b, filesB]) => filesB.size - filesA.size || a - b)[0]
      ?? [0, new Set<number>()];
    if (seasonFiles.size < 2) {
      skipped.add(hash);
      return;
    }
    const kept = matches.filter((match) => match.episode.seasonNumber === seasonNumber);
    const owned = (match: typeof kept[number]) => version === 'second' && match.episode.hasFile;
    const numbers = kept.map((match) => match.episode.episodeNumber);
    const notOwned = kept.filter((match) => !owned(match)).map((match) => match.episode.episodeNumber);
    const startEpisode = Math.min(...(notOwned.length > 0 ? notOwned : numbers));
    const mode: Mode = getPreference(database, choiceKey(seriesId)) === 'order' ? 'order' : 'all';
    const queue = defaultQueue(numbers, startEpisode, new Set(kept.filter(owned).map((match) => match.episode.episodeNumber)));
    const seasonEpisodes = episodes.filter((episode) => episode.seasonNumber === seasonNumber)
      .sort((a, b) => a.episodeNumber - b.episodeNumber)
      .map((episode) => ({ episodeId: episode.id, episodeNumber: episode.episodeNumber }));
    const completion = await readCompletion(hash);
    database.exec('BEGIN IMMEDIATE;');
    try {
      database.prepare(`INSERT INTO download_orders (hash, series_id, season_number, version, mode, automatic, start_episode, queue, season_episodes, created_at)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`).run(hash, seriesId, seasonNumber, version, mode,
        version === 'tracked' && grab?.byHand === false ? 1 : 0, startEpisode, JSON.stringify(queue), JSON.stringify(seasonEpisodes), now());
      const insertFile = database.prepare(`INSERT INTO download_order_files (hash, file_index, episode_id, episode_number, owned, completed_chunks, size_chunks)
        VALUES (?, ?, ?, ?, ?, ?, ?)`);
      for (const match of kept) {
        const file = completion[match.fileIndex] ?? { completed: 0, size: 0 };
        insertFile.run(hash, match.fileIndex, match.episode.id, match.episode.episodeNumber, owned(match) ? 1 : 0, file.completed, file.size);
      }
      database.exec('COMMIT;');
    } catch (error) {
      database.exec('ROLLBACK;');
      throw error;
    }
    await apply(orderFor(hash) as Order, completion);
  };

  const check = async () => {
    const live = liveIncomplete();
    const present = new Set(listTorrents(database).filter((torrent) => torrent.goneAt === null).map((torrent) => torrent.hash));
    for (const row of database.prepare('SELECT hash FROM download_orders').all()) {
      const hash = String(row.hash);
      if (present.has(hash)) continue;
      database.prepare('DELETE FROM download_order_files WHERE hash = ?').run(hash);
      database.prepare('DELETE FROM download_orders WHERE hash = ?').run(hash);
      priorities.delete(hash);
    }
    for (const hash of live) {
      if (skipped.has(hash) || orderFor(hash) !== undefined) continue;
      try {
        await adopt(hash);
      } catch {
        continue;
      }
    }
    // A pack shadowed by a newer one of its season is hidden but still gets its priorities.
    for (const hash of live) {
      const order = orderFor(hash);
      if (order === undefined || handedOver(order)) continue;
      try {
        await apply(order);
      } catch {
        continue;
      }
    }
    const hashes = new Set([...published.keys(), ...database.prepare('SELECT hash FROM download_orders').all().map((row) => String(row.hash))]);
    for (const hash of hashes) publish(hash, current(hash));
  };

  const list = () => [...visible().values()].map(view);

  const listed = (hash: string) => visible().get(hash);

  // Stores the pack's mode and queue and applies them; if rTorrent fails, the previous ones go back and the error is rethrown.
  const change = async (order: Order, mode: Mode, queue: number[], completion?: Completion[]) => {
    const saved = database.prepare('UPDATE download_orders SET mode = ?, queue = ? WHERE hash = ?');
    const previous = { mode: order.mode, queue: order.queue };
    Object.assign(order, { mode, queue });
    saved.run(mode, JSON.stringify(queue), order.hash);
    try {
      await apply(order, completion);
    } catch (error) {
      Object.assign(order, previous);
      saved.run(previous.mode, JSON.stringify(previous.queue), order.hash);
      throw error;
    }
  };

  const setMode = async (hash: string, mode: Mode) => {
    const order = listed(hash);
    if (order === undefined) return undefined;
    let queue = order.queue;
    if (mode === 'order') {
      const files = filesFor(hash);
      queue = defaultQueue(files.map((file) => file.episodeNumber), order.startEpisode,
        new Set(files.filter((file) => file.owned).map((file) => file.episodeNumber)));
    }
    await change(order, mode, queue);
    setPreference(database, choiceKey(order.seriesId), mode);
    const pack = view(order);
    publish(hash, pack);
    return pack;
  };

  const first = async (hash: string, episodeId: number) => {
    const order = listed(hash);
    if (order === undefined) return { kind: 'not_found' as const };
    const completion = await readCompletion(hash);
    store(hash, completion);
    const mine = filesFor(hash).filter((file) => file.episodeId === episodeId);
    if (mine.length === 0) return { kind: 'refused' as const, reason: 'That episode is not in this download.' };
    if (mine.every(finished)) return { kind: 'refused' as const, reason: 'That episode has already downloaded.' };
    if (mine.some((file) => completion[file.fileIndex]?.priority === 0)) {
      return { kind: 'refused' as const, reason: 'That episode\'s file is set not to download in rTorrent.' };
    }
    const number = mine[0].episodeNumber;
    await change(order, 'order', [number, ...order.queue.filter((item) => item !== number)], completion);
    setPreference(database, choiceKey(order.seriesId), 'order');
    const pack = view(order);
    publish(hash, pack);
    return { kind: 'ok' as const, pack };
  };

  const changed = (hash: string) => publish(hash, current(hash));

  const choice = (seriesId: number) => {
    const saved = getPreference(database, choiceKey(seriesId));
    return { choice: saved === 'order' ? 'order' as const : 'all' as const, remembered: saved !== undefined };
  };

  const setChoice = (seriesId: number, value: Mode) => setPreference(database, choiceKey(seriesId), value);

  return { check, list, setMode, first, choice, setChoice, readCompletion, changed };
};

export type DownloadOrder = ReturnType<typeof createDownloadOrder>;
