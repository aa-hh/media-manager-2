import { isAbsolute, join } from 'node:path';
import type { DatabaseSync } from 'node:sqlite';
import type { DownloadOrder } from './downloadOrder.js';
import { getPreference } from './preferences.js';
import type { ArrServices } from './services/arr.js';
import type { XmlRpcParam } from './services/rtorrent.js';
import { findGrab } from './torrentGrabs.js';
import { listTorrents } from './torrents.js';

type XmlRpcCall = (method: string, params: readonly XmlRpcParam[]) => Promise<unknown>;

const switchedOn = (database: DatabaseSync) => getPreference(database, 'earlyImport') === 'on';

// Each finished episode of a season pack still downloading is imported on its own, behind the earlyImport preference.
// Invariants: only a file rTorrent reports finished on a read just before sending is imported, only by Sonarr's
// DownloadedEpisodesScan on that one file with the torrent's hash and copy mode, and each file is sent once.
export const createEarlyImport = (options: {
  database: DatabaseSync;
  rtorrent: { call: XmlRpcCall };
  arr: ArrServices;
  downloadOrder: DownloadOrder;
  markImported: (hash: string, at: number) => void;
  now?: () => number;
}) => {
  const { database, arr, downloadOrder, markImported } = options;
  const now = options.now ?? Date.now;

  const liveIncomplete = () => listTorrents(database).filter((torrent) => torrent.goneAt === null && !torrent.complete);
  // A torrent the stall fix handed over is no longer the owner's pack.
  const replaced = (hash: string) => database.prepare('SELECT 1 FROM stall_watch WHERE hash = ? AND replaced_at IS NOT NULL').get(hash) !== undefined;

  const check = async () => {
    const packs = database.prepare("SELECT hash FROM download_orders WHERE version = 'tracked' ORDER BY created_at, hash").all()
      .map((pack) => String(pack.hash)).filter((hash) => !replaced(hash));
    // A completed pack whose every episode imported early gets no further import from Sonarr, so its grab is closed here,
    // with the switch on or off.
    const complete = new Set(listTorrents(database).filter((torrent) => torrent.goneAt === null && torrent.complete).map((torrent) => torrent.hash));
    for (const hash of packs.filter((item) => complete.has(item))) {
      if (findGrab(database, hash)?.importedAt !== null) continue;
      const rows = database.prepare('SELECT COUNT(*) AS total, COUNT(imported_at) AS imported FROM download_order_files WHERE hash = ?').get(hash);
      if (rows !== undefined && Number(rows.total) > 0 && rows.total === rows.imported) markImported(hash, now());
    }
    if (!switchedOn(database)) return;
    const directories = new Map(liveIncomplete().filter((torrent) => isAbsolute(torrent.directory))
      .map((torrent) => [torrent.hash, torrent.directory]));
    for (const hash of packs) {
      const directory = directories.get(hash);
      if (directory === undefined) continue;
      // A file holding two episodes has two rows; it is sent only while none of them was sent or imported.
      const files = database.prepare(`SELECT o.file_index, t.path FROM download_order_files o
        JOIN torrent_files t ON t.hash = o.hash AND t."index" = o.file_index
        WHERE o.hash = ? AND o.completed_chunks = o.size_chunks
        GROUP BY o.file_index HAVING COUNT(o.import_sent_at) = 0 AND COUNT(o.imported_at) = 0
        ORDER BY o.file_index`).all(hash);
      for (const file of files) {
        const index = Number(file.file_index);
        const fresh = (await downloadOrder.readCompletion(hash))[index];
        if (fresh === undefined || fresh.completed !== fresh.size) continue;
        const answer = await arr.sonarr.importFile(join(directory, String(file.path)), hash);
        // A refusal (hardlinks off) or an outage stops the whole run; the next check tries again.
        if (answer.kind !== 'ok') return;
        database.prepare('UPDATE download_order_files SET import_sent_at = ? WHERE hash = ? AND file_index = ?').run(now(), hash, index);
        downloadOrder.changed(hash);
      }
    }
  };

  // True while the hash is a pack still downloading, so the grab is not yet marked imported as a whole.
  const episodesImported = (hash: string, episodeIds: number[], at: number) => {
    if (database.prepare('SELECT 1 FROM download_orders WHERE hash = ?').get(hash) === undefined) return false;
    const update = database.prepare('UPDATE download_order_files SET imported_at = ? WHERE hash = ? AND episode_id = ? AND imported_at IS NULL');
    for (const episodeId of episodeIds) update.run(at, hash, episodeId);
    downloadOrder.changed(hash);
    return liveIncomplete().some((torrent) => torrent.hash === hash);
  };

  // The episodes of a Keep pack whose files rTorrent reports finished now, so their second versions import early.
  const finishedEpisodes = async (hash: string) => {
    if (!switchedOn(database)) return new Set<number>();
    if (database.prepare("SELECT 1 FROM download_orders WHERE hash = ? AND version = 'second'").get(hash) === undefined) return new Set<number>();
    const completion = await downloadOrder.readCompletion(hash);
    return new Set(database.prepare('SELECT file_index, episode_id FROM download_order_files WHERE hash = ?').all(hash)
      .filter((row) => {
        const file = completion[Number(row.file_index)];
        return file !== undefined && file.completed === file.size;
      })
      .map((row) => Number(row.episode_id)));
  };

  return { check, episodesImported, finishedEpisodes };
};
