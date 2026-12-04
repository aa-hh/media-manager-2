# Importing finished episodes from a season pack that is still downloading

Researched 2026-12-04. Question: if rTorrent downloads a season pack in episode order, can the app get each finished episode into Plex before the whole torrent finishes?

## Answer

Yes. Sonarr never does this by itself, but its `DownloadedEpisodesScan` command imports one file on request, and the app can send it for each file rTorrent reports complete. If the command carries the torrent's hash, Sonarr records the import against that download. When the whole pack finishes, Sonarr then skips the episodes already imported and marks the download imported.

The app's existing import by hand (the `ManualImport` command) is the wrong tool here. Its file list and its command both read a Sonarr field that is only set once the torrent is complete, so for a torrent still downloading the list comes back empty or errors, and the command fails halfway (details below).

Sonarr source below is the `main` branch at commit [`bc54afb`](https://github.com/Sonarr/Sonarr/tree/bc54afbdd0e38bdb0fca4785fcf7d7a6af77bf9a), read on 4 Dec 2026. Links abbreviate it as `S:`, meaning `https://github.com/Sonarr/Sonarr/blob/bc54afbdd0e38bdb0fca4785fcf7d7a6af77bf9a/src/`. The version on the slot was not checked.

## 1. Sonarr

### Sonarr only imports a whole torrent on its own

- The download check returns early unless the download client reports the item `Completed` (`S:NzbDrone.Core/Download/CompletedDownloadService.cs` L66-73).
- For rTorrent, `Completed` means `d.complete` is true, the whole torrent (`S:NzbDrone.Core/Download/Clients/rTorrent/RTorrent.cs` L172-178).
- Only then does Sonarr set the download's `ImportItem`, the record of where the finished files are (`CompletedDownloadService.cs` L73 and L290-293). Nothing else sets it: `TrackedDownloadService.cs` never touches `ImportItem`.
- The wiki describes the same flow for torrents: Sonarr watches the client, and files are imported once complete and left in place to seed ([Servarr wiki source, `sonarr/settings.md` L766-772](https://github.com/Servarr/Wiki/blob/master/sonarr/settings.md)).

So Sonarr never imports part of an in-progress download unless asked.

### The manual import list and command, for a torrent still downloading

`GET /api/v3/manualimport?downloadId=…` looks up the tracked download and reads `trackedDownload.ImportItem.OutputPath` (`S:NzbDrone.Core/MediaFiles/EpisodeImport/Manual/ManualImportService.cs` L113-125). While the torrent downloads, `ImportItem` is null, so this request should fail with a server error. **Unconfirmed at runtime**; it follows from the source.

`GET /api/v3/manualimport?folder=<path>` without `downloadId` works on any folder (`ManualImportService.cs` L127-138). Sonarr does not check whether a file is complete: no import check looks at partial files. `NotUnpackingSpecification` only covers Usenet unpack folders. rTorrent creates files at full size, so a half-downloaded episode looks like a full one. **The app must decide completeness from rTorrent, never from Sonarr's list.**

`POST /api/v3/command` with `{ name: 'ManualImport', files, importMode }`:
- A file with a `downloadId` is imported against that download (`ManualImportService.cs` L514-561), and history records the hash.
- After importing, the command reads `trackedDownload.ImportItem.OutputPath` again (L587-591). For an unfinished torrent that is null, so the command should fail *after* the files are already in the library. **Unconfirmed at runtime.**
- Without `downloadId`, the import is treated as untracked (L546-548). History then has no hash unless Sonarr guesses it from grab history (`S:NzbDrone.Core/History/HistoryService.cs` L95-134, which only works when exactly one grab is outstanding for those episodes). That causes the re-import problem described below.

### The command that fits: `DownloadedEpisodesScan`

`POST /api/v3/command` with `{ name: 'DownloadedEpisodesScan', path: '<one episode file>', downloadClientId: '<hash>', importMode: 'copy' }`. The fields are listed in `S:NzbDrone.Core/MediaFiles/Commands/DownloadedEpisodesScanCommand.cs` and marked "used by third-party apps, do not modify".

- With a known hash it calls `ProcessPath(path, importMode, series, trackedDownload.DownloadItem)` (`S:NzbDrone.Core/MediaFiles/DownloadedEpisodesCommandService.cs` L48-61). It uses `DownloadItem`, which rTorrent fills in for downloading torrents too (`RTorrent.cs` L152-156), not the empty `ImportItem`.
- A single file path goes to `ProcessFile`, which runs Sonarr's normal import checks and imports with `newDownload = true` (`S:NzbDrone.Core/MediaFiles/DownloadedEpisodesImportService.cs` L76-101, L249-306). Unlike a manual import, rejections still apply, so a sample or an unmatched file is refused.
- The import event carries the hash (`S:NzbDrone.Core/MediaFiles/Events/EpisodeImportedEvent.cs` L26-27), and history stores it as `DownloadFolderImported` (`HistoryService.cs` L190-214).
- Afterwards it calls `VerifyImport` (`DownloadedEpisodesCommandService.cs` L58). With one episode of a season imported, neither "all episodes imported" test passes (`CompletedDownloadService.cs` L200-270), so the queue item stays downloading.
- If every episode gets imported before rTorrent reports the torrent complete (subtitles or an `.nfo` still downloading, say), `VerifyImport` marks the download imported early. That looks harmless: removal still waits for rTorrent to finish and seed.

### Import modes

`ImportMode` has three values: `Auto`, `Move`, `Copy` (`S:NzbDrone.Core/MediaFiles/EpisodeImport/ImportMode.cs`). Sonarr has no separate hardlink mode:
- `Copy` makes a hardlink when "Use Hardlinks instead of Copy" is on, otherwise a real copy (`S:NzbDrone.Core/MediaFiles/EpisodeFileMovingService.cs` L100-107). With the setting on but a hardlink impossible (different drives), Sonarr silently falls back to a full copy ([wiki L772](https://github.com/Servarr/Wiki/blob/master/sonarr/settings.md)).
- `Auto` on a single file copies only when the client says files can't be moved (`S:NzbDrone.Core/MediaFiles/EpisodeImport/ImportApprovedEpisodes.cs` L139-150). On a folder with no download attached it means **move** (`DownloadedEpisodesImportService.cs` L206). A move ends seeding.
- **Always send `importMode: 'copy'`.** The app already does this for its manual import (`src/server/services/arr/commands.ts:99`) and refuses to run unless Sonarr has hardlinks on (`commands.ts:41-48`).

### What happens when the pack finishes

Sonarr runs its normal import over the whole folder (`CompletedDownloadService.cs` L145-151).

- **Early imports carried the hash.** `AlreadyImportedSpecification` refuses each episode whose history has a `DownloadFolderImported` row for this hash newer than the grab: "Episode file already imported" (`S:NzbDrone.Core/MediaFiles/EpisodeImport/Specifications/AlreadyImportedSpecification.cs` L25-77). The remaining episodes import. `VerifyImport` then finds every episode's latest history row for this hash is an import and marks the download imported (`CompletedDownloadService.cs` L236-266; `S:NzbDrone.Core/Download/TrackedDownloads/TrackedDownloadAlreadyImported.cs` L23-50). The queue item ends cleanly.
- **Early imports had no hash.** The already-imported check passes them. `UpgradeSpecification` refuses only lower quality, lower revision or lower custom-format score, and accepts an equal file (`S:NzbDrone.Core/MediaFiles/EpisodeImport/Specifications/UpgradeSpecification.cs` L43-89). Sonarr then imports the same episode again: it deletes the library file, to the recycle bin if one is set, and hardlinks the download file back in (`S:NzbDrone.Core/MediaFiles/UpgradeMediaFileService.cs` L55-81). Expect an "upgrade" in history, a delete-for-upgrade and an import webhook per episode, and a recycle-bin hardlink that keeps the space used after the torrent is deleted. This is the reason to send the hash.

## 2. rTorrent

- A file is complete when `f.completed_chunks` equals `f.size_chunks`. `f.size_chunks` counts chunks the file only partly sits in, and `f.completed_chunks` counts that file's finished chunks ([rTorrent command reference, f.* commands](https://rtorrent-docs.readthedocs.io/en/latest/cmd-ref.html)). A chunk only counts as finished after its hash checks out, so equal counts mean every byte of the file is verified.
- Read it per torrent with `f.multicall <hash> '' f.path= f.size_bytes= f.completed_chunks= f.size_chunks=`.
- File priorities: `f.priority.set` takes 0 (off), 1 (normal) or 2 (high), and `d.update_priorities` must follow (same page). With three levels, "episode order" means moving the high mark from file to file as each finishes. Setting files to off is not needed and risks a partly downloaded torrent.
- **A hardlink to a finished file while the rest downloads.** A hardlink is a second name for the same data on disk; rTorrent keeps reading and writing by its own path and sees no difference. A finished file's chunks, including chunks it shares with the next file, are already verified, so rTorrent has nothing left to write there. **Unconfirmed from an rTorrent source**: this follows from how hardlinks work and from the chunk counts. The app already relies on hardlinking files that rTorrent is seeding (`src/server/versionImport.ts:221-255`, `src/server/relink.ts:104`).
- One known side effect: a hash recheck of the torrent reads the hardlinked data; it does not change it.

## 3. What the app already has

| Need | Existing code |
|---|---|
| Read per-file completion | `src/server/stalls.ts:140` already reads `f.completed_chunks=` and finds untouched files |
| Set file priorities | `src/server/stalls.ts:147-148` (`f.priority.set` then `d.update_priorities`) |
| File list per torrent | `src/server/torrents.ts:43` `parseFileList`; `torrents.ts:190-199` reads lists, but only for torrents with no stored list yet (`torrents.ts:221`), so completion needs a new periodic read for torrents being imported early |
| Full path of a torrent file | `src/server/torrentFiles.ts:70` (`d.directory` joined with `f.path`); the app reads these paths on its own disk, so it assumes rTorrent, Sonarr and the app see the same paths |
| Send a Sonarr command | `src/server/services/arr/commands.ts:17` `command()` |
| Refuse without hardlinks | `src/server/services/arr/commands.ts:41-48` `checkHardlinks` |
| Exclude samples | `src/server/services/arr/commands.ts:51-54` |
| Grab record (hash, series, episode ids) | `findGrab` in `src/server/torrentGrabs.ts`, used at `src/server/manualImport.ts:71` |
| Problems after an accepted import | `src/server/imports.ts:62` `recordHandImport`; `src/server/AGENTS.md`: an accepted command is only queued |
| Plex scan of one folder | `src/server/versionImport.ts:258-279` `scan`, calling `src/server/services/plex.ts:69-70` (`/library/sections/{id}/refresh?path=`) |
| Sonarr's import webhook | `src/server/protection.ts:262` sets `onDownload: true`; received at `src/server/app.ts:553` |

Not reusable for this: `src/server/manualImport.ts` and `src/client/downloads/ImportPanel.tsx`. Both list files through `manualimport?downloadId=` (`manualImport.ts:89`, `:160`) and send `ManualImport`, which section 1 shows fails for an unfinished torrent. `src/server/replace.ts:65` has the same dependency. The 64 KB body limit at `src/server/app.ts:259-264` only concerns the hand-import route.

## 4. Plex

- Sonarr's Plex Media Server connection updates the library on every import (`OnDownload`), not only when a download completes (`S:NzbDrone.Core/Notifications/Plex/Server/PlexServer.cs` L35-42, L68-86). Each single-file import raises that event, since `newDownload` is true (`S:NzbDrone.Core/Notifications/NotificationService.cs` L171-183). It runs a partial scan of the series folder (`S:NzbDrone.Core/Notifications/Plex/Server/PlexServerService.cs` L115; `PlexServerProxy.cs` L65).
- Whether the slot's Sonarr has a Plex connection with "Update Library" on was not checked.
- The app sets up only its own webhook in Sonarr (`src/server/protection.ts:241-300`), not a Plex connection. Its own Plex scan exists only for second versions (`versionImport.ts:258`). On the same webhook (`app.ts:553`) the app could call that `scan` for the series folder when the slot has no Plex connection.
- Plex's own "scan automatically" folder watching on the slot: **unconfirmed**.

## 5. Risks

- **Seeding / hit-and-run.** Hardlinks leave the torrent untouched. The danger is a move: `Auto` on a folder means move (`DownloadedEpisodesImportService.cs` L206). Always send `copy`, keep `checkHardlinks`, and never pass a folder path.
- **Silent full copy.** With hardlinks on but the library on another drive, Sonarr copies instead, with no error. Each early import then doubles disk use for that episode. The app's `link` already detects this for second versions by the `EXDEV` error (`versionImport.ts:244-251`). For Sonarr imports, compare the inode of the library file and the download file after import, the way `torrentFiles.ts` classifies `linked` vs `copied`.
- **Importing a partial file.** Sonarr won't stop it. Import only after rTorrent's chunk counts match, and re-read them just before sending the command.
- **Re-import when the pack finishes.** Avoided only when every early import carries `downloadClientId` (section 1). If one slips through without it, Sonarr imports that episode a second time.
- **Queue item marked imported early** when all episodes finish before extras do. Removal still waits for rTorrent to finish and seed (`RTorrent.cs` L188-208), so the torrent keeps seeding. The app's import fix (`imports.ts`) should treat this as normal.
- **Different path views.** `path` in the command must be the path as Sonarr sees it. The app joins rTorrent's `d.directory` and `f.path` (`torrentFiles.ts:70`), which only works if Sonarr has no remote path mapping and runs on the same filesystem.
- **Sonarr refusals stay in force.** Sample, unmatched episode, lower quality than an existing file: the command reports "unsuccessful" (`DownloadedEpisodesCommandService.cs` L82-88). Those episodes wait for the normal import at the end.

## Recommendation

Feasible, and small. Simplest approach:

1. For a season-pack torrent with early import on, read `f.multicall … f.path= f.completed_chunks= f.size_chunks=` on the live poll.
2. When a video file's counts match and it isn't a sample, send `DownloadedEpisodesScan` with `path` = that one file, `downloadClientId` = the hash, `importMode: 'copy'`, after `checkHardlinks` passes. Send it once per file and record that it was sent.
3. Let Sonarr's Plex connection scan. If the slot has none, run the existing `scan` (`versionImport.ts:258`) on the series folder when the import webhook arrives.
4. Leave the end of the download to Sonarr. It skips the early episodes and closes the queue item.

Verify on the real slot, with one small season pack:
- `GET /api/v3/manualimport?downloadId=<unfinished hash>` really errors. This confirms why `ManualImport` is avoided.
- `DownloadedEpisodesScan` with `downloadClientId` imports one file of an unfinished torrent, and history shows `downloadFolderImported` with that hash.
- The library file has the same inode as the download file (a hardlink, not a copy).
- rTorrent keeps downloading and later seeds the whole pack, ratio counting as before.
- When the pack completes, Sonarr logs "Episode file already imported" for the early episodes, imports the rest, and the queue item clears without an upgrade or a recycle-bin entry.
- Plex shows the episode within a minute or two of the import.
- The slot's Sonarr version matches the source read here.
