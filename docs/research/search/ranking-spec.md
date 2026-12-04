# Search ranking: the approach

Written 4 Dec 2026 from the research in this folder. This is the one place that says how a typed text becomes an ordered list. Each rule is marked **decided** (Alec's call) or **proposed** (starting value, to be tuned from the search log).

## Goal

Cut the time from the first keystroke to the click on the right result. The same ranking runs on the server for the web app, the desktop app and the Android TV app. **Decided.**

## From typed text to ordered list

1. **Clean the text** the same way the index was cleaned (below).
2. **Find candidates**: titles where every typed word starts a word of one of the title's names; if fewer than 10 are found, add titles that share 3-letter runs with the text (the typo fallback).
3. **Measure each candidate's match** against its best-matching name: share of typed words matched, match level, text similarity.
4. **Add the boosts**, each between 0 and 1, times its weight.
5. **Sort**, in this order, each step deciding only between candidates the step before left tied:
   1. share of typed words matched, highest first;
   2. owned before not owned (**decided** 4 Dec 2026);
   3. score, highest first;
   4. sort title, A to Z;
   5. id.
6. **Merge remote results** (titles not in the library) with the same scoring.
7. **Send** local results at once, remote ones as they arrive, without moving any row above the one the keyboard or remote is on.

## Cleaning the text (index and query alike)

**Proposed**, all tested in a prototype:
- Remove accents, lowercase. "Amélie" matches "amelie".
- "&" becomes "and". Any run of punctuation or spaces becomes one space: "Spider-Man: No Way Home" becomes "spider man no way home".
- Roman numerals ii to x become digits when they stand alone: "Rocky II" matches "rocky 2". A lone "i" stays ("I, Robot").
- Each name is indexed up to three ways: as written; without a leading article (the, a, an, le, la, les, el, der, die, das); without spaces ("spiderman").
- Names indexed per title: main title, original title, every alternate title from Sonarr or Radarr.

## Match levels

**Proposed.** One level is worth 1.0 in the score.

| Level | Value | Meaning | Example for "brea" |
|---|---|---|---|
| Exact | 4 | The cleaned text equals a cleaned name | "Brea" |
| Starts with | 3 | A name starts with the text | "Breaking Bad" |
| Word starts | 2 | Every typed word starts some word of the name | "Prison Break" |
| Inside | 1 | The text appears inside a word | "Daybreak" |
| Typo only | 0 | Found only through shared 3-letter runs | "breking bad" finding Breaking Bad |

"Share of typed words matched" counts a typed word as matched if a name word starts with it, or is within the typo allowance: none under 4 letters, one wrong letter for 4 to 6 letters, two for 7 or more.

## The score

```
score = match level                      (0 to 4)
      + 0.35 × text similarity           (0 to 1)
      + boosts                           (0 to 1.45)
      − 0.10 × length penalty            (0 to 1)
```

- **Text similarity**: share of 3-letter runs the typed text and the name have in common (Dice coefficient: twice the shared runs divided by the total runs of both), times a name weight: main title 1.0, original title 0.9, alternate title 0.7. **Proposed.**
- **Length penalty**: (name length − text length) ÷ name length. Shorter names win ties. **Proposed.**
- **Limit**: the boosts together add at most 1.45 and text similarity at most 0.35, so among titles with the same owned status a title can climb past one match level but never two: a loose match never beats an exact one. **Proposed.**

## Owned titles first

**Decided** 4 Dec 2026: an owned title always ranks above a title that isn't owned. It is a sort step of its own, not a boost, so no weight can undo it.

One limit: it comes after "share of typed words matched". For "ofice spce", Office Space (both words matched, not owned) stays above an owned The Office (one word matched). Otherwise a half-matched owned title would bury the one the person spelled out.

A result of this rule: an owned title found only by the typo fallback ranks above a not-owned exact match. If you own Dunkirk but not Dune, "dune" shows Dunkirk first, because "dune" is one letter away from "dunk". Kept on purpose (**decided** 4 Dec 2026).

## Boosts

Weights **decided** 4 Dec 2026 as starting values, to be tuned from the search log; formulas **proposed**. "Fades by half every N days" means the value is 2^(−days ÷ N), computed at search time from a stored date.

| Boost | Value from 0 to 1 | Weight | Source | Build phase |
|---|---|---|---|---|
| Recently watched | Fades by half every 30 days from the last play | 0.30 | Plex watch data; Jellyfin watch history (decided 4 Dec 2026) | 1 |
| Popularity | ln(1 + votes) ÷ ln(1,000,001), at most 1. TMDB popularity p for titles without votes: ln(1 + p) ÷ ln(301) | 0.30 | Vote counts in Sonarr/Radarr records; TMDB | 1 for owned, 2 for the rest |
| Your past picks for these letters | See below | 0.20 | New search log | 3 |
| Watchlist | 1 if on a watchlist | 0.20 | Plex, Trakt or Letterboxd; none yet | 4 |
| Recently downloaded | Fades by half every 30 days from the latest grab or queue add | 0.15 | `torrent_grabs`, `grabs`, `arr_queue` | 3 |
| Trending | 1 − (position − 1) ÷ list length on the trending list, else 0 | 0.10 | TMDB and Trakt trending | 2 |
| New or upcoming | Fades by half every 180 days either side of the release or air date | 0.10 | Dates in `titles` and TMDB | 1 |
| Director or cast you own | Shared directors or lead actors with owned titles, ÷ 3, at most 1 | 0.10 | TMDB credits, not stored yet | Last |

None of the sources studied publishes weights to copy, so these are starting values. The weights add up to 1.45. Owned is not a boost; it is a sort step (above).

### Past picks for these letters

From Netflix's 2022 patent and Raycast. **Proposed.**
- A pick is a result opened from search. It counts 1 if a play or an add follows within 24 hours, 0.5 otherwise.
- Each pick is credited to the text typed and to every shorter version of it: opening Severance after "sev" counts for "s", "se" and "sev".
- Each credit fades by half every 90 days.
- For text p and title t, value = the lower end of a 95% confidence interval (Wilson interval) for t's share of all picks after p. One pick out of one gives 0.21, not 1; five out of five gives 0.57; twenty out of twenty gives 0.84. So a habit counts and a one-off doesn't take over.

## Short searches and people or genre rows

- For searches under 4 characters, titles rank above people and genres (Emby's rule). **Proposed.**
- A person or genre row appears only when the search is broad: when the top title holds less than half of the summed scores of the top 10 (Netflix's 2022 patent, threshold ours). Otherwise it's a title search: one list, Enter opens row 1. **Proposed.**

## Titles not in the library

- **Decided:** every show and film that exists can appear, with a way to add it. No related titles in place of a missing one.
- Remote results get the same score. Owned, watched, downloaded and picks are 0 unless the same id is in the library, in which case the two become one row that opens the library copy. **Proposed.**
- A remote result our own text check can't explain (for example, matched on a foreign title we don't have) goes in at level 0 with text similarity 1 ÷ (1 + its position in that source's list). **Proposed.**
- Popular titles come from a local copy searched on every keystroke; rare and unreleased ones from TMDB search after a pause. See [implementation.md](implementation.md).

## Keeping the list still

**Proposed.**
- Local results go out first and fast; remote rows are added below, never above the row the keyboard or remote is on.
- Rows have a fixed height and a stable key (`tmdb:…`, `tvdb:…`), so an added row doesn't shift the one in view.
- The next keystroke re-ranks everything from scratch.

## Before typing

Shows the 20 titles most recently opened from search, newest first, with a Clear button (Emby). **Proposed.**

## Worked example: "war"

With the proposed weights. Star Wars is owned, watched 10 days ago, 1.4 million votes. The other three are not owned. All four match the one typed word, so owned decides first, then the score.

| Title | Owned | Level | Text | Boosts | Length | Score |
|---|---|---|---|---|---|---|
| Star Wars | yes | 2 word starts | +0.09 | watched 0.24, popularity 0.30 = 0.54 | −0.07 | 2.56 |
| War (2007), 90k votes | no | 4 exact | +0.35 | popularity 0.25 | 0 | 4.60 |
| War Horse, 190k votes | no | 3 starts with | +0.09 | popularity 0.26 | −0.07 | 3.28 |
| A little-known title starting with "War", 500 votes | no | 3 starts with | +0.09 | popularity 0.13 | −0.07 | 3.16 |

## Tuning

1. Log every search visit: a visit id, every text sent with what was shown and each title's boost values, the click and its position, time to click, and whether a play or add followed.
2. Replay the log offline to compare new weights before shipping them.
3. Once a few hundred searches ended in a click, fit the weights from "the clicked title beat the titles shown above it", corrected for people clicking higher rows more.
4. Measures: time from first keystroke to click; fewest keystrokes before the clicked title was first; how often the clicked title was first or in the top 3; searches ending with no click.
