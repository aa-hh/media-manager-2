# TV app: speed measurements, 4 and 5 Dec 2026

Frame times and cold starts of the TV app on the Google TV Streamer, across six builds. The numbers come from six measurement reports written on 4 and 5 Dec 2026; every table figure below was checked against the raw dumps those reports came from. `scripts/tv-measure.sh` repeats the same method.

## How they were measured

- Device: Google TV Streamer, Android 14, over adb at 192.168.4.100. Package `io.github.aahh.mediamanager2.tv`, signed release build, signed in, no dialog open during any measured run.
- Each run presses one fixed key sequence, 0.35 s between presses. Before it, the app's frame counters are reset (`dumpsys gfxinfo <package> reset`); after it, `dumpsys gfxinfo` is read.
- Each figure is the median of 3 runs (11d589e, 0a783aa, the speed-fix build, ec2da91) or 6 runs (ffb655a, bd1eca6).
- Frame times are in milliseconds. At 60 frames a second each frame has 16.7 ms.
- p50, p90, p99: half, 9 in 10, and 99 in 100 frames are this fast or faster.
- Janky %: Android's own count of frames that missed their deadline, as a share of all frames.
- Over 33 ms: frames that took longer than two screen refreshes, counted from Android's histogram of every frame since the reset. The per-frame list (`framestats`) keeps only the last 120 frames, which cut off most runs, so it was not used for counts.
- Compile state is how much of the app Android has turned into machine code ahead of time, read from `dumpsys package dexopt`. `speed`: all of it. `speed-profile`: the code named in the profile that ships with the app. `verify`: none; code runs slower until Android compiles it later.

## Builds

| Build | What it is | Compile state when measured | Runs |
|---|---|---|---|
| 11d589e | Starting point. Discover is the old Discover page. | `speed`, found that way, not recompiled | 3 |
| 0a783aa | Branch `claude/tv-all-screens`; Discover rebuilt on Home's rows | `speed` | 3 |
| speed-fix build | Home and Discover row speed fix (`results-speed-fix.md`; commit not recorded) | `speed` (`compile -m speed -f`) | 3 |
| ec2da91 | Ships a profile beside the app; measured in three compile states | `speed-profile`, `speed`, `verify` | 3 |
| ffb655a | A row that moves is complete at once; off-screen rows build one card a frame with no wait | `speed-profile` (as installed) | 6 |
| bd1eca6 | ffb655a with off-screen rows back to "wait 220 ms after the slide, then two cards a frame" | `speed-profile` (as installed) | 6 |

The first three builds were measured fully compiled; from ec2da91 on, the main rows are the state the app ships in (`speed-profile`). The two are close for this app (see "Compile state" below), but not identical.

## Frame times

### Home, along the first row: 12 RIGHT, then 12 LEFT

| Build | RIGHT p50 | p90 | p99 | over 33 | LEFT p50 | p90 | p99 | over 33 |
|---|---|---|---|---|---|---|---|---|
| 11d589e | 13 | 24 | 32 | 1 | 13 | 23 | 32 | 1 |
| 0a783aa | 13 | 17 | 53 | 18 | 13 | 17 | 53 | 18 |
| speed-fix build | 12 | 15 | 22 | 0 | 12 | 15 | 22 | 0 |
| ec2da91 speed-profile | 12 | 15 | 22 | 0 | 12 | 15 | 22 | 0 |
| ec2da91 speed | 12 | 15 | 22 | 0 | 12 | 15 | 22 | 0 |
| ffb655a | 12 | 15 | 22 | 0 | 12 | 15 | 21 | 0 |
| bd1eca6 | 12 | 15 | 22 | 0.5 | 12 | 15 | 22 | 0 |

### Home, between rows: 6 DOWN, then 6 UP

| Build | DOWN p50 | p90 | p99 | over 33 | UP p50 | p90 | p99 | over 33 |
|---|---|---|---|---|---|---|---|---|
| 11d589e | 32 | 65 | 85 | 78 | 34 | 53 | 69 | 101 |
| 0a783aa | 27 | 38 | 57 | 49 | 24 | 32 | 40 | 15 |
| speed-fix build | 16 | 24 | 32 | 1 | 16 | 22 | 29 | 0 |
| ec2da91 speed-profile | 16 | 24 | 38 | 2 | 16 | 23 | 30 | 0 |
| ec2da91 speed | 16 | 24 | 32 | 1 | 16 | 23 | 29 | 0 |
| ffb655a | 14 | 27 | 48 | 2 | 13 | 25.5 | 34 | 2 |
| bd1eca6 | 16 | 24 | 33 | 1.5 | 16 | 24 | 33 | 1.5 |

Janky % for 6 DOWN went from 21.9 (11d589e) to 3.21 (0a783aa) to 1.02 (speed-fix build).

### Home, side menu: LEFT and RIGHT in turn, 10 presses (5 opens and 5 closes)

| Build | p50 | p90 | p99 | over 33 |
|---|---|---|---|---|
| 11d589e | 22 | 32 | 38 | 6 |
| 0a783aa | 23 | 32 | 38 | 10 |
| speed-fix build | 19 | 32 | 38 | 8 |
| ec2da91 speed-profile | 18 | 31 | 36 | 7 |
| ec2da91 speed | 17 | 22 | 34 | 5 |
| ffb655a | 23 | 32 | 37 | 6.5 |
| bd1eca6 | 19 | 32 | 36 | 6 |

### Discover, along the first row: 12 RIGHT, then 12 LEFT

| Build | RIGHT p50 | p90 | p99 | over 33 | LEFT p50 | p90 | p99 | over 33 |
|---|---|---|---|---|---|---|---|---|
| 11d589e (old page) | 13 | 16 | 25 | 1 | 14 | 16 | 22 | 0 |
| 0a783aa | 17 | 27 | 61 | 20 | 16 | 24 | 57 | 20 |
| speed-fix build | 14 | 19 | 30 | 1 | 15 | 19 | 29 | 0 |
| ec2da91 speed-profile | 14 | 19 | 30 | 0 | 15 | 19 | 29 | 0 |
| ec2da91 speed | 14 | 18 | 28 | 0 | 14 | 18 | 28 | 0 |
| ffb655a | 14.5 | 20 | 30 | 1 | 14.5 | 19 | 29.5 | 0 |
| bd1eca6 | 14.5 | 23.5 | 30.5 | 1.5 | 14.5 | 19 | 30 | 0 |

On 11d589e some LEFT presses were lost: one run moved 10 cards for 12 presses. From 0a783aa on, every LEFT run ended on the first card.

### Discover, between rows: 4 DOWN, then 4 UP

| Build | DOWN p50 | p90 | p99 | over 33 | UP p50 | p90 | p99 | over 33 |
|---|---|---|---|---|---|---|---|---|
| 11d589e (old page) | 16 | 36 | 97 | 6 | 14 | 30 | 61 | 7 |
| 0a783aa | 29 | 38 | 57 | 28 | 29 | 36 | 48 | 20 |
| speed-fix build | 18 | 26 | 34 | 2 | 24 | 30 | 38 | 2 |
| ec2da91 speed-profile | 18 | 26 | 34 | 4 | 17 | 26 | 32 | 0 |
| ec2da91 speed | 18 | 25 | 34 | 2 | 22 | 29 | 38 | 2 |
| ffb655a | 21.5 | 31 | 36 | 7 | 28 | 31 | 38 | 8 |
| bd1eca6 | 22.5 | 28.5 | 41 | 4.5 | 20.5 | 28.5 | 35 | 3 |

The old page drew far fewer frames per run (median 58 for 4 DOWN against 139 to 142.5 on the rebuilt page), so its rows are not the same screen.

## Cold start

`am force-stop`, then `am start -W -n io.github.aahh.mediamanager2.tv/.MainActivity`, three times; every run reported `LaunchState: COLD`. TotalTime is Android's time for the app to show its first frame; WaitTime adds the system's own share of the launch. Milliseconds, median with the three runs in brackets.

| Build | Compile state | TotalTime | WaitTime |
|---|---|---|---|
| 11d589e | `speed` | 525 (508, 525, 543) | 543 (522, 543, 573) |
| 0a783aa | `speed` | 518 (518, 516, 522) | 539 (539, 527, 541) |
| ec2da91 | `speed-profile` | 475 (471, 475, 486) | 496 (488, 496, 501) |
| ec2da91 | `verify` | 467 (643, 449, 467) | 478 (659, 473, 478) |
| ec2da91 | `speed` | 535 (535, 532, 535) | 550 (547, 550, 550) |
| ffb655a | `speed-profile` | 466 (466, 460, 475) | 489 (489, 478, 496) |
| bd1eca6 | `speed-profile` | 485 (485, 470, 486) | 500 (502, 493, 500) |

The speed-fix build had no cold start measured. The 643 ms `verify` run was the first launch after the profiles were cleared.

## Compile state after install

Installing the app with its profile (`adb install-multiple -r tv.apk tv.dm`; the `.dm` file carries the profile) leaves `arm: [status=speed-profile] [reason=install-dm]`. That install took 32 s (ec2da91), 33 s (ffb655a) and 32 s (bd1eca6), and the state stayed the same through each session.

Other states, all on ec2da91:

- Profile cleared and code uncompiled (`compile -f -m verify`, then `pm art clear-app-profiles`): `arm: [status=verify] [reason=cmdline]`.
- The app's own profile install broadcast, then `compile -r bg-dexopt` (27.7 s): `arm: [status=speed-profile] [reason=cmdline]`. The filter is the same as a profile install; the reason reads `cmdline`, not `bg-dexopt`.
- Fully compiled: `arm: [status=speed] [reason=cmdline]`.

What the compile state does to frame times, ec2da91, median p50 / p90 / p99 / over 33:

| Sequence | `verify` | `speed-profile` | `speed` |
|---|---|---|---|
| Home, 6 DOWN | 25 / 65 / 89 / 60 | 16 / 24 / 38 / 2 | 16 / 24 / 32 / 1 |
| Home, 12 RIGHT | 21 / 36 / 65 / 56 | 12 / 15 / 22 / 0 | 12 / 15 / 22 / 0 |
| Discover, 4 DOWN | 28 / 53 / 73 / 36 | 18 / 26 / 34 / 4 | 18 / 25 / 34 / 2 |

The ec2da91 test allowed `speed-profile` to be at most 10% (and at least 2 ms) slower than `speed` in every sequence. Two cells missed: Home 6 DOWN p99 (38 against 32, limit 35.2) and side menu p90 (31 against 22, limit 24.2). Both sit inside the run-to-run spread of `speed` itself, whose runs reached 61 and 32 for those cells.

### A separate measurement, different method

Another session measured 11d589e with 36 quick D-pad presses on Home, not the sequences above, so its numbers do not line up with the tables:

| State | Janky % | p99 | Total time |
|---|---|---|---|
| uncompiled (`status=verify`) | 64 | 450 ms | 10 s |
| after `cmd package compile -m speed -f` | 24 | 133 ms | 4 s |

## What is still slow (bd1eca6)

- Discover, 4 DOWN and 4 UP. Runs split into fast and slow ones. 4 DOWN p50 per run: 27, 19, 18, 26, 16, 27; the three slow runs carry every p99 of 48 to 53 ms. 4 UP p50 per run: 17, 28, 27, 24, 15, 17. ffb655a split the same way on 4 DOWN (28, 16, 15, 28, 16, 27) and was slow in all six 4 UP runs (27 to 28). ec2da91 `speed-profile` had p50 18 and 17 with no split.
- Side menu: p90 32 ms, so 1 frame in 10 takes about two screen refreshes while the menu slides, with about 6 frames over 33 ms per run. Every build has p90 31 or 32 except ec2da91 `speed` (22).
- Home, 6 UP: p99 33 ms, with one of six runs at 53.

## Four row fixes tried and dropped (fc065e2, 5 Dec 2026)

A diagnosis of the Discover split proposed four changes to `HomeRows.kt` and `ServerImage.kt`: A, a poster's fade-in drawn without its own buffer; C, one buffer per faded row instead of one per card; D1, Discover's top switching to the new card one frame after the press; D2, the row that leaves the composed range dropped after focus rests instead of on the press. One signed build carried all four, each switchable off on the TV (`setprop debug.mm2.exp noA,noC,noD1,noD2`, then a restart), so every row below comes from the same installed app, `speed-profile` from `install-dm`. Medians of 6 Discover runs and 3 Home runs.

| Sequence (p50 / p90 / p99 / over 33) | All four off (= 5df3dd9) | All four on | All on but C |
|---|---|---|---|
| Discover, 4 DOWN | 18 / 26 / 35 / 4.5 | 22 / 29 / 36 / 5.5 | 19 / 26 / 33 / 2 |
| Discover, 4 UP | 17 / 28 / 34 / 2.5 | 27 / 30 / 37 / 4.5 | 18 / 26 / 32 / 1 |
| Home, 6 DOWN | 16 / 22 / 32 / 0 | 19 / 24 / 32 / 1 | not run |
| Home, 6 UP | 16 / 23 / 30 / 0 | 19 / 24 / 53 / 2 | not run |
| Home, side menu x10 | 23 / 32 / 38 / 7 | 19 / 32 / 36 / 6 | not run |

Turning A, D1 or D2 off alone left Discover within the spread of the all-on runs. C made Up/Down slower and was also the only fix that changed pixels: at rest on Home, 2.5% of pixels in the faded row under the open one moved by one colour level and 23 to 64 by up to 22 levels (two screenshots of the same setting differ by 0 pixels). No fix earned its place, so all four were reverted.

What the screen shows: in every run of every setting, 114 to 118 of the 119 frames Android keeps per run reached the screen exactly one refresh apart. The fast and slow groups differ in delay, not smoothness: a frame reaches the screen 70 ms after its start in a fast run and 86 ms in a slow one, one refresh later. With all four fixes on, 6 of 12 Discover runs were in the later group; with C off, 2 of 12; with all off, 1 of 12. The side menu's p90 of 32 ms is the same kind of delay; its longer gaps are the pauses between presses. gfxinfo's p50 and p90 count that delay as frame time, so "p90 under 16.7 ms" cannot be met on this TV even when no frame is dropped; janky % and the 50 ms ceiling are the useful limits.

Compiled against uncompiled on the same build (fixes off; compiled: medians of 6 Discover and 3 Home runs, uncompiled: 3 each; `compile -m verify -f`, then `compile -m speed-profile -f` to restore):

| Sequence (janky % / p90 / p99 / over 50) | `speed-profile` | `verify` |
|---|---|---|
| Home, 6 DOWN | 1.52 / 22 / 32 / 0 | 19.17 / 65 / 81 / 40 |
| Home, 12 RIGHT | 1.03 / 15 / 23 / 0 | 6.22 / 36 / 61 / 16 |
| Discover, 4 DOWN | 1.41 / 26 / 35 / 0 | 21.17 / 65 / 81 / 32 |
| Discover, 12 RIGHT | 1.04 / 19.5 / 30.5 / 0 | 8.83 / 53 / 73 / 43 |

Cold start: `speed-profile` 480 ms TotalTime (477, 480, 482), 501 WaitTime; `verify` 473 (633, 462, 473), 482. As on ec2da91, starting the app barely depends on compile state after the first launch; moving around does.

## How to re-run

```sh
sh scripts/tv-measure.sh state                # compile state and version; compare like with like
sh scripts/tv-measure.sh run home 3 mytag     # start with focus on the first card of Home's first row
sh scripts/tv-measure.sh run discover 3 mytag # same start; opens Discover from the side menu, ends with BACK
sh scripts/tv-measure.sh cold 3
sh scripts/tv-measure.sh summarize <dump>     # one saved run, no TV needed
```

`TV_MEASURE_OUT` names the folder for raw dumps (default: a new temporary folder, printed at the start). `ANDROID_TV_DEVICE` (the same setting `scripts/android-tv.sh install` reads), `TV_PKG` and `ADB` pick the device, package and adb. The script stops before a sequence if the app is not in front, the update notice is on screen, or the side menu has focus. ffb655a and bd1eca6 were measured with six runs per sequence (`run home 6`, `run discover 6`).
