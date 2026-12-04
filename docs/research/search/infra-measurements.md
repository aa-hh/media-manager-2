# What one search keystroke costs today

Measured 4 Dec 2026 on the live install (the Whatbox host, deployed commit `ad62d51`) and from the owner's Mac. Every number is labelled **measured** (from a command run for this report, or read from the app's own log) or **inferred** (reasoned from code, docs or other numbers).

The repo is public, so this report leaves out the server's name, the app's public address and port, and the Sonarr and Radarr addresses. On the host, `. ~/.config/media-manager-2/env; printf %s "$APP_ORIGIN"` prints the app's address.

## Summary

- On a typical keystroke, the first results appear about 0.45 s after the user stops typing, and the full list after about 1.3 s (inferred, built from the measured parts below).
- Most of that time goes to two things: the 250 ms client wait, and Sonarr's lookup (median 658 ms; 3 of 35 timed out at 10 s).
- The trip from home to the server is short. The owner's own browser logged a median of 47 ms for a small request.
- The server's own work is 1 to 4 ms.
- Radarr's lookup is fast when its metadata service has the term cached (median 161 ms). When the term isn't cached it is very slow: 0.2 to 9 s before the first byte, and one request ran 76 s.
- A local full-text index works on the host today. Node 24.22.3 ships SQLite 3.53.4, and FTS5 works there with the trigram tokenizer and with `prefix='1 2 3 4'`.

## 1. The live host

| Item | Value | Label |
|---|---|---|
| Node on the host, and the Node the app runs with | v24.22.3, `/usr/bin/node` for both | measured |
| SQLite inside that Node's `node:sqlite` | 3.53.4 | measured |
| `fts5(x, tokenize='trigram')` | works; "eakin" finds "Breaking Bad" | measured |
| `fts5(x, prefix='1 2 3 4')` | works; "br*" finds "Breaking Bad" | measured |
| `tokenize='unicode61 remove_diacritics 2'` with prefixes, and `tokenize='trigram remove_diacritics 1'` | both work | measured |
| CPU count (`nproc`) | 72, shared with other Whatbox users; load average about 8 | measured |
| Memory | 377 GB total, shared | measured |
| `titles` rows | 179: 89 Sonarr, 90 Radarr | measured |
| `episodes` rows | 4,493 | measured |
| Database file | 13.6 MB, plus a 5.1 MB write-ahead log file (the SQLite file that holds recent writes) | measured |
| `title_store_parts` by part | tmdbSummary 960, tmdbDetails 169, radarr-lookup 94, fanartBackdrop 68, plexLogo 53, mdblistRatings 27, fanartSeasonBackdrops 1 | measured |
| `search_lookups` rows | 8, all Radarr (each kept 10 minutes) | measured |
| A `LIKE '%brea%'` scan over `titles` | 0.1 ms on average over 100 runs | measured |

The library is small: 179 titles, about 2% of the 10,000 titles the earlier benchmark used (part D of [matching-and-ranking.md](matching-and-ranking.md)). An index over it costs almost nothing to build or query.

## 2. Server-side remote lookup timing

### What the app logs

- `src/server/log.ts` writes one JSON line per event to stdout. On the host, stdout goes to `~/media-manager-2/server.log`; the previous run's log is `server.log.1` (264 MB, 17 Nov to 4 Dec).
- `requestWithTimeout` (`src/server/services/connection.ts`) logs every call to Sonarr and Radarr as `kind: "upstream"`, with path and ms (no query, no key). Its timeout is 10 s.
- The server logs `kind: "api"` for `/api/search`. That time ends when the stream starts, so it only covers the server's own work before the lookups.
- The browser sends its own resource timings back as `kind: "web"`, `name: "api"` (`src/client/metrics.ts`). For `/api/search` that is the full request as the browser saw it.

### From the logs, 17 Nov to 4 Dec (38 searches from the owner, on 6 days)

| What | n | p50 | p90 | p95 | max | Label |
|---|---|---|---|---|---|---|
| Sonarr `/api/v3/series/lookup`, answered | 32 | 658 ms | 1,331 | 1,611 | 1,698 | measured |
| Sonarr lookup, timed out at 10 s | 3 | 10,487 | | | 11,702 | measured |
| Radarr `/api/v3/movie/lookup`, answered | 34 | 161 ms | 535 | 5,323 | 6,623 | measured |
| Radarr lookup, status 503 | 1 | 229 | | | | measured |
| First service to answer, per search | 37 | 162 ms | 776 | | 10,006 | measured |
| Both services answered, per search | 37 | 992 ms | 5,323 | | 11,702 | measured |
| Searches answered fully from `search_lookups` | 1 of 38 | | | | | measured |
| Server's own work before the stream starts | 38 | 4 ms | 23 | 33 | 38 | measured |
| Browser's full `/api/search` request | 38 | 669 ms | 1,490 | 1,857 | 2,710 | measured |
| App to Sonarr `/system/status` (the cost of reaching Sonarr at all) | 4,889 | 35 ms | 92 | 104 | 2,219 | measured |
| App to Radarr `/system/status` | 4,889 | 37 ms | 98 | 119 | 2,241 | measured |

The browser's numbers are lower than "both services answered" because the two sets are not the same requests. The browser set probably includes searches cut short when the user kept typing (inferred).

### Where Sonarr and Radarr send a search (checked in their source on GitHub)

- Sonarr v4 (`SonarrCloudRequestBuilder.cs`, `SkyHookProxy.SearchForNewSeries`) calls `https://skyhook.sonarr.tv/v1/tvdb/search/en/?term=<lower-cased term>`, then looks up each result in its own database.
- Radarr (`RadarrCloudRequestBuilder.cs`, `SkyHookProxy.SearchForNewMovie`) calls `https://api.radarr.video/v1/search?q=<term with spaces as +>&year=<year or empty>`.

### Timing those services directly

10 terms each: brea, breaking, severance, the office, dune, star, lord of, pokr face, succession, fallout. Each request opened a new connection. Values are p50 / max in ms.

| Service, from | DNS | TCP connect | TLS done | first byte | total | Label |
|---|---|---|---|---|---|---|
| SkyHook, from host | 1 / 17 | 2 / 6 | 16 / 20 | **465 / 2,129** | 474 / 2,142 | measured |
| Radarr API, from host | 1 / 17 | 3 / 10 | 20 / 29 | **129 / 220** | 159 / 248 | measured |
| TMDB connect only, from host | 1 / 11 | 10 / 20 | **22 / 34** | | | measured |
| SkyHook, from this Mac | 2 / 105 | 102 / 208 | 226 / 332 | 598 / 1,447 | 686 / 1,691 | measured |
| Radarr API, from this Mac | 2 / 298 | 102 / 401 | 224 / 523 | 369 / 671 | 744 / 1,213 | measured |
| TMDB connect only, from this Mac | 2 / 107 | 102 / 206 | **225 / 333** | | | measured |

- Both services sit behind Cloudflare. The host reaches Cloudflare's Amsterdam location and pings 1.1.1.1 in 1 ms, so the host is in or near Amsterdam (measured).
- SkyHook is never cached (`cf-cache-status: DYNAMIC`).
- Radarr's API is cached by Cloudflare for a day (`s-maxage=86399`). Popular terms come back in about 130 ms.
- Radarr's API is slow and erratic when the term isn't cached, and partial words are what type-ahead sends. From the host: "sevranc" took 6.6 s to the first byte and 17.8 s in total; "brekin ba" took 9.2 s and 36.9 s; one "poker fac" request ran 76 s; a repeat of "poker fac" returned in 0.2 s. Any of the slow ones would hit the app's 10 s timeout.
- SkyHook takes 1.2 to 2.6 s for some misspelled terms, 0.19 s for nonsense.
- Radarr's API answers are large: up to 1.09 MB for "star". Sonarr's are 16 to 77 KB.
- Sonarr adds roughly 180 ms of its own on top of SkyHook: the log's 658 ms median against SkyHook's 474 ms, from different terms (inferred).

## 3. From home to the server

### What sits in front (measured)

- The app's address is a custom domain on Whatbox Managed Links (Whatbox's HTTPS front for apps on a slot). No Cloudflare: no `cf-ray`, `via` or `alt-svc`.
- Response headers say `server: nginx`, HTTP/2, TLS 1.3. nginx forwards to the app on a local port.
- Sonarr and Radarr have addresses on the same custom domain, through the same front server, and the app reaches them over HTTPS through it: about 22 ms to set up a new TLS connection, then 1 to 5 ms per request on an open one (Sonarr's unauthenticated `/ping`).

### Server cost without the network (measured from the host)

- `GET /api/session` with no cookie, straight to the app's local port: p50 1.3 ms, max 2.3 ms.
- The same request through the public nginx from the host: 22 ms to set up TLS, then 1.5 ms.

### From this Mac (measured, 20 requests each)

This Mac's traffic leaves through a VPN tunnel, so these numbers include a VPN detour. Ping to the server through the VPN is 182 ms; the home router answers in 4 ms.

| Request | New connection each time: connect / TLS done / first byte / total, p50 (max) | Open connection: first byte / total, p50 (max) |
|---|---|---|
| `GET /` (index, 2.7 KB) | 104 / 561 / 744 / 753 (773) | 184 / 190 (258) |
| `GET /api/session`, no cookie (401) | 103 / 563 / 746 / 747 (848) | 183 / 184 (207) |
| `GET /assets/index-*.css` (20 KB compressed) | not run | 184 / 220 (272) |

- On an open connection a request costs one round trip, 183 ms through the VPN; the server's part is 1 to 2 ms.
- A new connection costs about 750 ms through the VPN: TCP, then TLS, then the request.

### The owner's real home path (inferred)

The owner's browser logged its own timings without the VPN detour:
- `/api/session`: p10 27 ms, p25 31 ms, p50 47 ms, n=168 (measured from the log).
- Page time to first byte: p50 64 ms, n=8 (measured from the log).

So one round trip from home is about 25 to 45 ms. A new connection adds 2 round trips plus about 20 ms for the TLS handshake: roughly 80 to 110 ms (inferred).

### Does a streamed response get through without being held back?

- **Not measured.** Every route that streams needs a signed-in session: `/api/search` (one JSON object per line) and `/api/events` (server-sent events).
- nginx documentation: `proxy_buffering` is on by default. With it on, nginx "receives a response from the proxied server as soon as possible, saving it into the buffers". Only with it off is the response "passed to a client synchronously, immediately as it is received". A response can switch buffering off for itself with the header `X-Accel-Buffering: no`. ([nginx proxy module](https://nginx.org/en/docs/http/ngx_http_proxy_module.html))
- Whatbox's Managed Links page documents nothing about buffering or timeouts; it only mentions a WebSockets switch. ([Managed Links](https://whatbox.ca/wiki/Managed_Links)) The host's nginx configuration can't be read.
- The app does not send `X-Accel-Buffering`: neither `stream()` in `src/server/search.ts` nor Hono's `streamSSE` sets it.
- **Inferred:** if Whatbox keeps nginx's default, the first line of `/api/search` can be held until nginx's buffer fills or the response ends, which would erase the head start the first line exists to give.
- **To settle it:** sign in, then send `/api/search` with the session cookie through `curl -N` and time each line's arrival against the server log. Or add `X-Accel-Buffering: no` to the streamed routes, which costs nothing if nginx already passes the stream straight through.

## 4. Client side

### Web and desktop

The desktop app loads the same web app, so it behaves the same.

- Each keystroke updates `query` in `Home.tsx`. `useDebouncedSearch` (`src/client/Search.tsx`) waits until 250 ms (`SEARCH_DELAY_MS`) pass with no further typing. A page opened with `?q=` already set searches at once.
- `run` aborts the request still in flight (`AbortController`) and sends `GET /api/search?q=…`, minimum 1 character.
- While waiting, old results stay on screen at 60% opacity, with a spinner.
- The browser reads the reply line by line; each complete line replaces the results. The server sends a first line when one service has results and a last line when both have. If Sonarr fails, the first line waits for it.
- `useRowMotion` reads every row's layout and runs an animation each time the results change. Not measured; estimated 5 to 20 ms for 40 rows.
- Posters load afterwards, straight from `image.tmdb.org` or `artworks.thetvdb.com` at the small size, lazily.
- Cancelling in the browser does not cancel the work on the server (read from code). The server keeps waiting on both lookups, each with its own 10 s timeout, and stores their answers.
- Over HTTP/2, an abort closes only that request; the connection stays open (inferred).

### Android TV

- `Browse.search` (`android-tv/app/.../tv/api/Browse.kt`) exists and reads the reply line by line. Only tests call it: `ui/screens/SearchScreen.kt` is a 15-line placeholder, so the TV sends no search today.
- HTTP library: OkHttp 5.5.1. `ServerClient` builds on a plain `OkHttpClient()` with a cookie jar, browser-style headers and a 401 watcher, so OkHttp's defaults apply (inferred from OkHttp's documentation): HTTP/2 when offered, 10 s each to connect, read and write, up to 5 idle connections kept 5 minutes.
- The call is a blocking `execute()` inside `withContext(Dispatchers.IO)`. Cancelling the coroutine does not stop a blocking call; that takes `Call.cancel()`. Superseded TV searches would run to the end (inferred).

## Latency budget today

One keystroke, by a user at home on an open connection. Typical means p50.

| Step | Typical | Bad case | Label |
|---|---|---|---|
| Client wait after the last keystroke | 250 ms | 250 ms | from code |
| Network to the server (half a round trip) | 15 to 25 ms | 90 ms through this Mac's VPN | inferred; VPN measured |
| New connection, only if none is open | 0 | 80 to 110 ms from home; about 750 ms through the VPN | inferred; VPN measured |
| Server work before the lookups | 4 ms | 33 ms (p95) | measured |
| App to Sonarr and Radarr, open connection | 1 to 5 ms | 2.2 s (max) | measured |
| Remote lookup, first service answers | 162 ms | 776 ms (p90); 10 s timeout | measured |
| Remote lookup, both services answer | 992 ms | 5.3 s (p90); 10 to 11.7 s timeouts | measured |
|   of which SkyHook, for Sonarr | 465 ms to first byte | 2.1 s | measured from host |
|   of which Radarr's API | 129 ms when cached | 6.6 to 9.2 s, once 76 s, when not cached | measured from host |
| Server writes the line(s) | 1 to 2 ms | unknown if nginx holds the stream | inferred |
| Network back (half a round trip) | 15 to 25 ms | 90 ms through the VPN | inferred; VPN measured |
| Render | 5 to 20 ms | not measured | estimated |
| **First results on screen** | **about 450 ms** | **over 1 s** | inferred sum |
| **All results on screen** | **about 1.3 s** | **5.6 s (p90); 10 s or more on timeouts** | inferred sum |

A local index answers in under 2 ms on the server. The first results would then cost one round trip plus render, about 50 to 70 ms from home with no client wait (inferred).

## Commands to rerun

- Host facts: over ssh, `cat ~/media-manager-2/DEPLOYED; node --version; nproc; readlink /proc/$(cat ~/media-manager-2/server.pid)/exe`.
- Database counts and FTS5 test: copy `~/.local/share/media-manager-2/media-manager.sqlite*` into `d=$(mktemp -d)` (the live file is locked), open the copy read-only with a short `node:sqlite` script, create in-memory `fts5` tables with `tokenize='trigram'` and `prefix='1 2 3 4'`, count `titles` by service, `episodes`, `title_store_parts` by part and `search_lookups` by service, then `rm -rf "$d"`.
- Log timings: a `node` script that streams `server.log.1` and `server.log` and keeps `kind:"upstream"` lines whose path ends `/series/lookup` or `/movie/lookup`, `kind:"api"` lines for `/api/search`, and `kind:"web"` lines for `/api/search` or `/api/session`. Match lookups to searches by looking within 12 s after each `api` line.
- Metadata services: from the host and from the Mac, `curl -s -o /dev/null -w '%{time_namelookup} %{time_connect} %{time_appconnect} %{time_starttransfer} %{time_total} %{http_code}'` against `https://skyhook.sonarr.tv/v1/tvdb/search/en/?term=<t>`, `https://api.radarr.video/v1/search?q=<t>&year=` and `https://api.themoviedb.org/` (connect only). Add `-D -` and read `cf-cache-status` to tell cached from uncached.
- Home to server: the same `-w` against `$APP_ORIGIN/` and `$APP_ORIGIN/api/session`, 20 separate `curl` runs for new connections, and one `curl` with 21 URL pairs for an open connection (drop the first line). On a Mac, check `route -n get default` first for a VPN.
- Server alone: on the host, `curl -s -o /dev/null -w "%{time_total}\n" http://127.0.0.1:$PORT/api/session` with `PORT` from the env file.

## Not verified

- Whether Whatbox's nginx holds back streamed lines (needs a signed-in request).
- The real home round trip without the VPN. The 25 to 45 ms figure comes from the browser's own logged timings.
- Render time in the browser.
- How the Android TV's network compares with the browser's.
