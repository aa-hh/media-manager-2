import type { DatabaseSync } from 'node:sqlite';
import { Hono } from 'hono';
import { adviseRemoval } from './advice.js';
import type { Assignment } from './assignments.js';
import { createConnectionRoutes } from './connections.js';
import { createTrackerRoutes } from './trackerSettings.js';
import { createFlaggedRoutes, type Flagged } from './flagged.js';
import { listGrabs, listQueue, type Service } from './torrentGrabs.js';
import { createHealthRoutes, type Health } from './health.js';
import type { createManualImport } from './manualImport.js';
import { createHistoryRoutes, type History } from './history.js';
import { type Blocklist, createBlocklistRoutes, createHistoryFailedRoute, recordBlocklistMark } from './blocklist.js';
import type { DownloadOrder } from './downloadOrder.js';
import { listOpenProblems, type SubjectType, subjectHistory } from './problems.js';
import { listTorrents } from './torrents.js';
import type { ArrServices, Result } from './services/arr.js';
import type { TrackerAccounts } from './services/trackerAccounts.js';

export type ApiActions = {
  arr: ArrServices;
  refresh(service: Service): Promise<void>;
  manualImport: ReturnType<typeof createManualImport>;
  health?: Health;
  flagged?: Flagged;
  history?: History;
  blocklist?: Blocklist;
  trackers?: TrackerAccounts;
  downloadOrder?: DownloadOrder;
};

const subjectTypes = new Set<SubjectType>(['movie', 'episode', 'torrent', 'tracker', 'dependency']);

// The agreed removal choices: the release can be kept, blocklisted, or blocklisted with a new search.
// rTorrent is never asked to remove anything from here, so seeding always continues.
const choices = { keep: 'nothing', blocklist: 'block', blocklist_search: 'block_and_search' } as const;

const isRecord = (value: unknown): value is Record<string, unknown> => (
  typeof value === 'object' && value !== null && !Array.isArray(value)
);
const isIdList = (value: unknown): value is number[] => Array.isArray(value) && value.every((id) => Number.isSafeInteger(id));
const nullableId = (value: unknown) => value === null || Number.isSafeInteger(value);

const readAssignments = (body: unknown): Assignment[] | undefined => {
  if (!isRecord(body) || !Array.isArray(body.files) || body.files.length > 500) return undefined;
  const assignments: Assignment[] = [];
  for (const file of body.files) {
    if (!isRecord(file) || typeof file.path !== 'string' || !isIdList(file.episodeIds) || !isIdList(file.languageIds)
      || !nullableId(file.movieId) || !nullableId(file.qualityId)) return undefined;
    assignments.push({
      path: file.path,
      episodeIds: file.episodeIds,
      movieId: file.movieId as number | null,
      qualityId: file.qualityId as number | null,
      languageIds: file.languageIds,
    });
  }
  return assignments;
};
const downloadPattern = /^[0-9A-F]{40}$/;

const liveTorrents = (database: DatabaseSync) => listTorrents(database).filter((torrent) => torrent.goneAt === null);

// The grabs the browser still has a use for: not yet imported or failed (progress), or still in rTorrent (seeding facts).
// Everything else stays in the database for history and would only make the Downloads list grow for ever.
export const listDownloadGrabs = (database: DatabaseSync) => {
  const seeding = new Set(liveTorrents(database).map((torrent) => torrent.hash));
  return listGrabs(database).filter((grab) => (grab.importedAt === null && grab.failedAt === null) || seeding.has(grab.hash));
};

// How far each movie and episode has downloaded, for title views and the calendar; finished imports drop out.
export const listProgress = (database: DatabaseSync) => {
  const torrents = new Map(liveTorrents(database).map((torrent) => [torrent.hash, torrent]));
  return listGrabs(database).flatMap((grab) => {
    const torrent = torrents.get(grab.hash);
    if (torrent === undefined || grab.importedAt !== null || grab.failedAt !== null) return [];
    const percent = torrent.sizeBytes > 0 ? Math.floor((torrent.completedBytes / torrent.sizeBytes) * 100) : 0;
    const subjects = grab.service === 'radarr'
      ? (grab.movieId === null ? [] : [{ type: 'movie' as const, id: grab.movieId }])
      : grab.episodeIds.map((id) => ({ type: 'episode' as const, id }));
    return subjects.map((subject) => ({ service: grab.service, ...subject, hash: grab.hash, percent, downRate: torrent.downRate }));
  });
};

// Routes for the owner's browser; app.ts mounts them behind the sign-in guard, which also checks every POST's origin.
export const createApiRoutes = (database: DatabaseSync, actions?: ApiActions) => {
  const api = new Hono();
  api.get('/downloads', (context) => context.json({
    torrents: liveTorrents(database),
    queue: listQueue(database),
    grabs: listDownloadGrabs(database),
    problems: listOpenProblems(database),
    orders: actions?.downloadOrder?.list() ?? [],
  }));
  api.get('/progress', (context) => context.json(listProgress(database)));
  api.get('/problems', (context) => context.json(listOpenProblems(database)));
  api.get('/problems/history', (context) => {
    const type = context.req.query('type') as SubjectType | undefined;
    const service = context.req.query('service') ?? '';
    const id = context.req.query('id');
    if (type === undefined || !subjectTypes.has(type) || !['', 'sonarr', 'radarr'].includes(service) || !id) {
      return context.json({ error: 'invalid_request' }, 400);
    }
    return context.json(subjectHistory(database, {
      type,
      service: service === '' ? null : service as 'sonarr' | 'radarr',
      id,
    }));
  });

  api.get('/trackers', async (context) => {
    if (actions?.trackers === undefined) return context.json({ error: 'not_found' }, 404);
    return context.json(await actions.trackers.stats());
  });

  // Whether a torrent can be removed under its tracker's hit and run rule; advice only, nothing is removed here.
  api.get('/advice/:hash', async (context) => {
    const hash = context.req.param('hash');
    if (!downloadPattern.test(hash.toUpperCase())) return context.json({ error: 'invalid_request' }, 400);
    return context.json(await adviseRemoval(database, hash.toUpperCase(), {
      now: Date.now(),
      accountStats: async (host) => {
        const account = await actions?.trackers?.connection(host);
        return account?.kind === 'ok' ? account.stats : null;
      },
    }));
  });

  // Only items media-manager-2 has seen in the queue can be acted on, so a stray id never reaches Sonarr or Radarr.
  const queueItem = (service: string, id: string) => {
    if ((service !== 'sonarr' && service !== 'radarr') || !/^-?\d{1,18}$/.test(id)) return undefined;
    return listQueue(database).find((item) => item.service === service && item.queueId === Number(id));
  };

  const outcome = async (service: Service, act: (arr: ArrServices[Service]) => Promise<Result<unknown>>) => {
    if (actions === undefined) return 'unavailable';
    const result = await act(actions.arr[service]);
    if (result.kind === 'not_configured' || result.kind === 'unreachable') return 'unavailable';
    if (result.kind !== 'ok') return 'refused';
    await actions.refresh(service);
    return 'ok';
  };

  api.post('/queue/:service/:id/grab', async (context) => {
    const item = queueItem(context.req.param('service'), context.req.param('id'));
    if (item === undefined) return context.json({ error: 'not_found' }, 404);
    if (item.status !== 'delay') return context.json({ error: 'not_delayed' }, 409);
    const result = await outcome(item.service, (arr) => arr.grabFromQueue(item.queueId));
    return result === 'ok' ? context.body(null, 204) : context.json({ error: `service_${result}` }, 502);
  });

  api.post('/queue/:service/:id/remove', async (context) => {
    const item = queueItem(context.req.param('service'), context.req.param('id'));
    if (item === undefined) return context.json({ error: 'not_found' }, 404);
    let body: unknown;
    try {
      body = await context.req.json();
    } catch {
      return context.json({ error: 'invalid_request' }, 400);
    }
    const release = isRecord(body) ? body.release : undefined;
    if (typeof release !== 'string' || !Object.hasOwn(choices, release)) return context.json({ error: 'invalid_request' }, 400);
    const choice = choices[release as keyof typeof choices];
    const result = await outcome(item.service, (arr) => arr.removeFromQueue({ queueId: item.queueId }, choice));
    if (result === 'ok' && release !== 'keep') recordBlocklistMark(database, item.service, item.title, 'downloads', Date.now());
    return result === 'ok' ? context.body(null, 204) : context.json({ error: `service_${result}` }, 502);
  });
  const importTarget = (service: string, downloadId: string) => (
    (service === 'sonarr' || service === 'radarr') && downloadPattern.test(downloadId) ? service as Service : undefined
  );

  api.get('/imports/:service/:downloadId', async (context) => {
    const service = importTarget(context.req.param('service'), context.req.param('downloadId'));
    if (service === undefined || actions === undefined) return context.json({ error: 'not_found' }, 404);
    try {
      const view = await actions.manualImport.read(service, context.req.param('downloadId'));
      return view === undefined ? context.json({ error: 'not_found' }, 404) : context.json(view);
    } catch (error) {
      return context.json({ error: 'service_unavailable', reason: error instanceof Error ? error.message : '' }, 502);
    }
  });

  api.post('/imports/:service/:downloadId', async (context) => {
    const service = importTarget(context.req.param('service'), context.req.param('downloadId'));
    if (service === undefined || actions === undefined) return context.json({ error: 'not_found' }, 404);
    let body: unknown;
    try {
      body = await context.req.json();
    } catch {
      return context.json({ error: 'invalid_request' }, 400);
    }
    const assignments = readAssignments(body);
    if (assignments === undefined) return context.json({ error: 'invalid_request' }, 400);
    const result = await actions.manualImport.submit(service, context.req.param('downloadId'), assignments);
    if (result.kind === 'not_found') return context.json({ error: 'not_found' }, 404);
    if (result.kind === 'invalid') return context.json({ error: 'invalid_assignment', reasons: result.reasons }, 400);
    if (result.kind === 'failed') return context.json({ error: 'import_failed', reason: result.reason }, 502);
    await actions.refresh(service);
    return context.body(null, 204);
  });
  const positiveId = (value: unknown) => {
    const id = typeof value === 'string' && /^\d{1,9}$/.test(value) ? Number(value) : value;
    return Number.isSafeInteger(id) && (id as number) > 0 ? id as number : undefined;
  };
  const isMode = (value: unknown): value is 'all' | 'order' => value === 'all' || value === 'order';

  // The per-show choice the grab asks before a season pack; choice comes before :hash so "choice" is never read as a hash.
  api.get('/download-order/choice', (context) => {
    const seriesId = positiveId(context.req.query('seriesId'));
    if (seriesId === undefined) return context.json({ error: 'invalid_request' }, 400);
    if (actions?.downloadOrder === undefined) return context.json({ error: 'not_found' }, 404);
    return context.json(actions.downloadOrder.choice(seriesId));
  });

  api.post('/download-order/choice', async (context) => {
    let body: unknown;
    try {
      body = await context.req.json();
    } catch {
      return context.json({ error: 'invalid_request' }, 400);
    }
    if (!isRecord(body) || Object.keys(body).length !== 2 || typeof body.seriesId !== 'number' || positiveId(body.seriesId) === undefined
      || !isMode(body.choice)) return context.json({ error: 'invalid_request' }, 400);
    if (actions?.downloadOrder === undefined) return context.json({ error: 'not_found' }, 404);
    actions.downloadOrder.setChoice(body.seriesId, body.choice);
    return context.body(null, 204);
  });

  api.post('/download-order/:hash', async (context) => {
    let body: unknown;
    try {
      body = await context.req.json();
    } catch {
      return context.json({ error: 'invalid_request' }, 400);
    }
    const keys = isRecord(body) ? Object.keys(body) : [];
    const value = isRecord(body) && keys.length === 1 ? body[keys[0]] : undefined;
    const mode = keys[0] === 'mode' && isMode(value) ? value : undefined;
    const first = keys[0] === 'first' && typeof value === 'number' ? positiveId(value) : undefined;
    if (mode === undefined && first === undefined) return context.json({ error: 'invalid_request' }, 400);
    const hash = context.req.param('hash').toUpperCase();
    if (actions?.downloadOrder === undefined || !downloadPattern.test(hash)) return context.json({ error: 'not_found' }, 404);
    try {
      if (mode !== undefined) {
        const pack = await actions.downloadOrder.setMode(hash, mode);
        return pack === undefined ? context.json({ error: 'not_found' }, 404) : context.json({ pack });
      }
      const result = await actions.downloadOrder.first(hash, first as number);
      if (result.kind === 'not_found') return context.json({ error: 'not_found' }, 404);
      if (result.kind === 'refused') return context.json({ error: 'refused', reason: result.reason }, 409);
      return context.json({ pack: result.pack });
    } catch {
      return context.json({ error: 'rtorrent_unavailable' }, 502);
    }
  });
  api.route('/', createConnectionRoutes(database, { ownerPlexId: process.env.PLEX_OWNER_ID }));
  api.route('/', createTrackerRoutes(database, process.env, actions?.trackers));
  if (actions?.health !== undefined) api.route('/health', createHealthRoutes(actions.health));
  if (actions?.flagged !== undefined) api.route('/flagged', createFlaggedRoutes(actions.flagged));
  if (actions?.history !== undefined) api.route('/history', createHistoryRoutes(actions.history));
  if (actions?.blocklist !== undefined) {
    api.route('/blocklist', createBlocklistRoutes(actions.blocklist));
    api.post('/history/:service/:id/failed', createHistoryFailedRoute(actions.blocklist));
  }
  return api;
};
