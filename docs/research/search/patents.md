# How Netflix and Disney rank title search: what their patents say

Research date: 4 Dec 2026. Patents first (Google Patents, the European Patent Office), company blogs and papers only to confirm or date them. Netflix's published papers already in [competitors.md](competitors.md) are not repeated.

A patent shows what a company claimed, not what it shipped. Each entry ends with a judgement of how likely it shipped. "Inferred" marks a reading, not the source's words.

Spot-checked by the main session: US 2023/0334055 A1 is Netflix's (inventors Sudeep Das and others), and its text states both the prefix credit, with the "game of thornes" example, and the relevance score R(Q, e) built from text similarity L and engagement B.

## Summary

- Netflix holds a small, steady line of search-ranking patents from 2012 to 2024. Disney and Hulu hold almost none for title search; BAMTech (the Disney arm that built Disney+) holds none.
- The most useful is Netflix's 2022 query-intent patent: score = text match × engagement after this query, with every click credited to every prefix the user typed on the way.
- Netflix's 2012 patents score a title by how much more often it is played after a query than its usual rate, with a statistical lower bound so a few plays can't dominate.
- Netflix's 2024 patent behind its UniCoRn paper names the risk of personal history pushing query matches down, which supports our "text match decides first" rule.
- Disney's only streaming-search filings: an image-and-text search with Hulu (rejected by the US office in May 2026) and a voice-transcript correction method.

## Netflix

### Query intent: text match times engagement, credited to every prefix
**US 2023/0334055 A1**, granted as **US 12,748,762 B2**. Provisional 13 Apr 2022, filed 12 Apr 2023, granted 29 Sep 2026. https://patents.google.com/patent/US20230334055A1/en
- Search runs on every keystroke; the older approach was TF-IDF text scoring (rare words count more).
- Things that can match: titles (in and out of the catalogue), people (actors, directors, producers) and collections (genres).
- **Score:** R(Q,e) = c0 + c1·L + c2·B + c3·L·B + c4·L² + c5·B², where L is text similarity and B is engagement with that title after users typed that query, per country and language. The simplest version given is **R = L × B**. A trained model can replace the formula.
- **Prefix credit:** "interactions attributed to a given query are also attributed to any prefixes of the query." Plays after "game of thrones", and after the misspelling "game of thornes", also count for "game of".
- **Cutting the tail:** normalise scores, give each result a confidence equal to its own score plus all lower scores, drop those below a threshold (0.98 in the example). A narrow query ("squid gam") leaves a few results; a broad one ("horror") leaves many.
- **Intent:** sum the remaining scores per kind (title, person, genre); the highest sum is the intent.
- **Granted claim:** when the intent is a title outside the catalogue, the answer says so and offers similar titles that are in it.
- **Shipped?** Likely, at least the out-of-catalogue handling (Netflix measured 13% of searches as out-of-catalogue). The exact formula isn't confirmed outside the patent.

### Plays after search, against the title's usual rate
**US 9,454,530 B2** and **US 9,817,827 B2**. Filed 4 Oct 2012, granted 2016 and 2017; also filed in Europe, Canada and Australia. https://patents.google.com/patent/US9454530B2/en
- Score = P(title | query) / P(title): how much more likely the title is to be played after this query than after any query.
- Each score is reduced to a 95% lower confidence bound based on how many plays it rests on; scores below a threshold are dropped.
- Options: time decay, counting minutes watched instead of plays, only counting searches made while the title was available.
- A second score compares, across users, who played the title with who searched the query.
- Scores are combined by weighted sum.
- **Shipped?** Likely in some form (inferred from the continuation and the four filing regions).

### Search results as rows
**US 12,524,485 B2**. Provisional 30 Dec 2021. https://patents.google.com/patent/US12524485B2/en
- Each title gets a text score (n-gram matching) plus a learned probability that the user interacts with it, combined by weighted sum.
- Titles go into predefined rows; the row with the highest summed score goes first; titles already shown higher up are removed from later rows.
- **Shipped?** Probably tested (Netflix's RecSys 2021 paper argues for this); not confirmed in production.

### One model for search and recommendations (UniCoRn)
**US 2025/0371601 A1**. Provisional 3 Jun 2024. https://patents.google.com/patent/US20250371601A1/en
- Inputs: current query, device, location, time of day, viewing history, past searches, clicks.
- States the problem plainly: a personalised model can return results "influenced by the user's viewing history or past preferences, rather than query-relevant results."
- **Shipped?** Likely (the UniCoRn paper reports online "lift or parity").

### Others
- **US 2023/0388596 A1** (2022): what you did in the current visit shapes the search page before typing. Matches the paper already in competitors.md. Shipped unknown.
- **US 2026/0178659 A1** (Dec 2024), generative search: a narrow natural-language query shows one title, a broad one shows many, with language-model explanations. Likely the April 2025 OpenAI-powered test Bloomberg reported.
- **US 11,755,199 B2** (2018): a one-row TV keyboard with space and backspace beside the highlighted letter. Not confirmed shipped.
- **US 10,698,944 B2** (2013): nearest titles by metadata tags, for searches for titles Netflix doesn't carry. Possibly shipped.
- Set aside as not about title search: US 10,482,519 B1, US 2021/0374162 A1, US 2024/0320958 A1, US 2025/0148280 A1, US 2025/0234069 A1.

## Disney, Hulu, BAMTech

No Disney, Hulu or BAMTech patent found covers type-ahead search, autocomplete, prefix matching, typo correction for typed text, or ranking title search by popularity or watch history.

- **US 2024/0220503 A1** (Disney and Hulu, filed Jan 2023): turns a descriptive query into an image-and-text embedding, finds the closest titles, then filters by popularity, watch and search history, time of day, season and newness. No weights. The US office issued a final rejection on 26 May 2026. Any link to Disney+'s August 2026 AI search test is inferred.
- **US 2023/0252994 A1** (Disney, filed Feb 2022): corrects voice transcripts by comparing how they sound against title, character and actor names, then ranks candidate sentences using the user's history. Shipped unknown.
- **US 8,108,393 B2 / US 9,477,721 B2** (Hulu, 2009): a synonym table maps spelling variants to one canonical name and kind (show, performer), then searches only that kind. Likely on the old Hulu site (inferred).
- Set aside: US 11,182,431 B2, US 12,675,471 B2, US 2026/0111496 A1, US 2026/0278002 A1, US 2026/0220177 A1, US 12,547,829 B2, US 11,983,183 B2, US 2022/0300130 A1, US 10,271,103 B2 and others listed in the subagent's working notes.

## What we could copy

1. **Credit each pick to every prefix typed.** When the household opens Severance after typing "sev", store the pick against "s", "se" and "sev". Next time, "se" ranks it first. The cheapest way to fill the "past picks for these letters" signal, and it matters most on TV.
2. **Let engagement multiply the text score without zeroing it:** R = L × (1 + w·B), where B is the fading count of picks for this prefix (inferred adjustment: plain L × B would give zero to anything never picked).
3. **Use a lower confidence bound for picks.** In one household a single pick looks like 100%. Score by the lower end of a 95% interval, and count "watched for more than N minutes after the search" rather than "clicked".
4. **Tell narrow from broad by how fast scores fall.** If the top result holds most of the score, it's a title search: one list, Enter opens row 1. If scores are spread, show a person or genre row.
5. **Label titles we don't own** instead of substituting related titles. Our search covers the whole catalogue, so "not in library, add it" replaces Netflix's out-of-catalogue message (decided 4 Dec 2026: no related-titles fallback).
6. **Keep personal history from overriding the query**, as the UniCoRn patent warns.
7. **TV keyboard:** if the Android TV app gets its own keyboard, put space and backspace beside the focused letter, and measure presses per search rather than copying a layout.
8. **Voice on TV:** when a transcript matches nothing, compare its sound against library titles (for example with Double Metaphone, a standard algorithm that encodes how a word sounds) before going to remote lookups.
9. **A small hand-kept alias list** ("GoT" for Game of Thrones), beyond the alternate titles we already index.

Not worth copying: tag-distance substitutes for missing titles, image-and-text embedding search, and the across-users score (needs many users).

## Summary table

| Company | Patent | Signals | Likely shipped? | Worth copying |
|---|---|---|---|---|
| Netflix | US 12,748,762 B2 (2022) | Text similarity × engagement after query; prefix credit | Likely (out-of-catalogue part) | Yes: prefix credit, score-drop rule |
| Netflix | US 9,454,530 B2 / 9,817,827 B2 (2012) | Plays after query vs usual rate; confidence bound; time decay | Likely in some form | Yes: confidence bound, minutes watched |
| Netflix | US 12,524,485 B2 (2021) | Text match + learned click probability; rows | Probably tested | Only for broad queries |
| Netflix | US 2025/0371601 A1 (2024) | Query, context, history in one model | Likely | As a warning |
| Netflix | US 2026/0178659 A1 (2024) | Query breadth | Likely as beta | Breadth idea only |
| Netflix | US 11,755,199 B2 (2018) | Keyboard layout | Not confirmed | Maybe, TV keyboard |
| Disney + Hulu | US 2024/0220503 A1 (2023) | Image and text embeddings; history filters | Uncertain; rejected May 2026 | No |
| Disney | US 2023/0252994 A1 (2022) | Sound matching against catalogue names | Unknown | Yes, cheaply, for voice |
| Hulu | US 9,477,721 B2 (2009) | Synonym table | Likely, old site | Covered by alternate titles |

## Limits

- Several patent sites refused automated access; Google Patents rate-limited part of the session. Patents published after about mid-2026 may not all be indexed yet.
- The subagent's full list of 30+ search queries is in its report on the drive: `/Volumes/Space/search-re/patents/REPORT.md`.
