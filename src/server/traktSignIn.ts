import type { DatabaseSync } from 'node:sqlite';
import { Hono } from 'hono';
import { readSetting } from './services/connection.js';
import type { Trakt, TraktTokens } from './services/trakt.js';
import { deleteSetting, setSetting } from './settings.js';

type FailureReason = 'expired' | 'denied' | 'rejected' | 'unreachable' | 'refresh_refused';
type Waiting = { deviceCode: string; userCode: string; verificationUrl: string; expiresAt: number; intervalMs: number; nextPollAt: number };

export type TraktSignInStatus =
  | { state: 'code'; userCode: string; verificationUrl: string; expiresAt: number }
  | { state: 'connected'; username: string | null }
  | { state: 'failed'; reason: FailureReason }
  | { state: 'signed_out' };

const REFRESH_BEFORE_MS = 60 * 60_000;
const savedKeys = ['trakt.accessToken', 'trakt.refreshToken', 'trakt.tokenExpiresAt', 'trakt.username'] as const;

// The code being waited on and the last failure live in memory only, so a restart forgets both.
export const createTraktSignIn = ({ database, trakt, now, onChange }: {
  database: DatabaseSync;
  trakt: Trakt;
  now: () => number;
  onChange: () => void;
}) => {
  let waiting: Waiting | undefined;
  let failure: FailureReason | undefined;
  let polling: Promise<void> | undefined;
  let refreshing: Promise<string | undefined> | undefined;

  const saved = (key: (typeof savedKeys)[number]) => readSetting(database, 'credentials', key);

  // One synchronous transaction, so the access token, refresh token and expiry are never saved apart.
  const inTransaction = (write: () => void) => {
    database.exec('BEGIN IMMEDIATE;');
    try {
      write();
      database.exec('COMMIT;');
    } catch (error) {
      database.exec('ROLLBACK;');
      throw error;
    }
  };

  const saveTokens = (tokens: TraktTokens) => inTransaction(() => {
    setSetting(database, 'credentials', 'trakt.accessToken', tokens.accessToken);
    setSetting(database, 'credentials', 'trakt.refreshToken', tokens.refreshToken);
    setSetting(database, 'credentials', 'trakt.tokenExpiresAt', String(now() + tokens.expiresIn * 1000));
  });

  const forget = () => inTransaction(() => {
    for (const key of savedKeys) deleteSetting(database, 'credentials', key);
  });

  const connected = () => saved('trakt.refreshToken') !== undefined;

  const poll = async (code: Waiting) => {
    const result = await trakt.deviceToken(code.deviceCode);
    // A newer code or a disconnect replaced this one while Trakt answered.
    if (waiting !== code) return;
    if (result.kind === 'ok') {
      saveTokens(result.value);
      waiting = undefined;
      failure = undefined;
      const account = await trakt.account(result.value.accessToken);
      const username = account.kind === 'ok' ? account.value.username : null;
      if (saved('trakt.refreshToken') === result.value.refreshToken) {
        if (username === null) deleteSetting(database, 'credentials', 'trakt.username');
        else setSetting(database, 'credentials', 'trakt.username', username);
      }
      onChange();
    } else if (result.kind === 'expired' || result.kind === 'denied' || result.kind === 'rejected') {
      waiting = undefined;
      failure = result.kind;
    } else {
      code.nextPollAt = now() + code.intervalMs * (result.kind === 'slow_down' ? 2 : 1);
    }
  };

  const status = async (): Promise<TraktSignInStatus> => {
    if (waiting !== undefined && now() >= waiting.expiresAt) {
      waiting = undefined;
      failure = 'expired';
    }
    if (waiting !== undefined && now() >= waiting.nextPollAt) {
      polling ??= poll(waiting).finally(() => { polling = undefined; });
    }
    if (polling !== undefined) await polling;
    if (waiting !== undefined) return { state: 'code', userCode: waiting.userCode, verificationUrl: waiting.verificationUrl, expiresAt: waiting.expiresAt };
    if (connected()) return { state: 'connected', username: saved('trakt.username') ?? null };
    return failure === undefined ? { state: 'signed_out' } : { state: 'failed', reason: failure };
  };

  // Saved tokens stay until a new code is approved.
  const start = async (): Promise<{ kind: 'ok'; status: TraktSignInStatus } | { kind: 'not_configured' | 'rejected' | 'unreachable' }> => {
    if (readSetting(database, 'credentials', 'trakt.clientId') === undefined || readSetting(database, 'credentials', 'trakt.clientSecret') === undefined) {
      return { kind: 'not_configured' };
    }
    const result = await trakt.deviceCode();
    if (result.kind !== 'ok') return { kind: result.kind === 'rejected' ? 'rejected' : 'unreachable' };
    const at = now();
    const { deviceCode, userCode, verificationUrl, expiresIn, interval } = result.value;
    waiting = { deviceCode, userCode, verificationUrl, expiresAt: at + expiresIn * 1000, intervalMs: interval * 1000, nextPollAt: at + interval * 1000 };
    failure = undefined;
    return { kind: 'ok', status: await status() };
  };

  const refresh = async (refreshToken: string): Promise<string | undefined> => {
    const result = await trakt.refreshTokens(refreshToken);
    // A disconnect or a new sign-in during the request owns the saved values now; leave them alone.
    if (saved('trakt.refreshToken') !== refreshToken) return saved('trakt.accessToken');
    if (result.kind === 'ok') {
      saveTokens(result.value);
      return result.value.accessToken;
    }
    if (result.kind === 'rejected') {
      forget();
      failure = 'refresh_refused';
      onChange();
      return undefined;
    }
    return now() < Number(saved('trakt.tokenExpiresAt')) ? saved('trakt.accessToken') : undefined;
  };

  // Callers that arrive during a refresh share its one request.
  const accessToken = async (force = false): Promise<string | undefined> => {
    const refreshToken = saved('trakt.refreshToken');
    if (refreshToken === undefined) return undefined;
    const token = saved('trakt.accessToken');
    if (!force && token !== undefined && Number(saved('trakt.tokenExpiresAt')) - now() > REFRESH_BEFORE_MS) return token;
    refreshing ??= refresh(refreshToken).finally(() => { refreshing = undefined; });
    return refreshing;
  };

  // Deletes the saved tokens without telling Trakt.
  const disconnect = () => {
    forget();
    waiting = undefined;
    failure = undefined;
    onChange();
  };

  return { connected, start, status, accessToken, disconnect };
};

export type TraktSignIn = ReturnType<typeof createTraktSignIn>;

// No reply carries a token, the device code or the Client Secret.
export const createTraktSignInRoutes = (signIn: TraktSignIn) => {
  const routes = new Hono();
  routes.get('/trakt/sign-in', async (context) => context.json(await signIn.status()));
  routes.post('/trakt/sign-in', async (context) => {
    const result = await signIn.start();
    if (result.kind === 'ok') return context.json(result.status);
    if (result.kind === 'not_configured') return context.json({ error: 'not_configured' }, 409);
    return context.json({ error: result.kind }, 502);
  });
  routes.delete('/trakt/sign-in', (context) => {
    signIn.disconnect();
    return context.body(null, 204);
  });
  return routes;
};
