# Type-ahead search for media-manager-2: text matching, ranking, data sources, latency

Research date: 4 Dec 2026. Repo checked: `.claude/worktrees/zealous-nightingale-9898dc` at `fa3a2e8`.

## Recommendation

- **Text matching: SQLite FTS5, already in the Node build. Add no new dependency.** Use two FTS5 tables over one table of names: a word table (`unicode61 remove_diacritics 2`, `prefix='1 2 3'`) for typing-as-you-go, and a trigram table (`trigram remove_diacritics 1`) for mid-word matches and typo fallback. Do the final scoring in TypeScript over at most a few hundred candidates.
- **Ranking:** sort first by the share of query words matched, then by one blended score: match level + text similarity + popularity + owned + recently played + past search clicks. Starting weights are in part B.
- **Remote results** (TMDB `/search/multi`, Sonarr and Radarr lookups) go through the same scoring function, removing duplicates by TMDB, TVDB or IMDb id. Use rank fusion only to order remote-only items that our own text check cannot score.
- **Latency:** local results go out on the first line of the existing NDJSON stream (one JSON object per line) with no debounce. Remote results follow after the 250 ms debounce the client already uses, and are added below the local ones without moving them.

Measured on this Mac (Node v26.10.0, SQLite 3.54.0, synthetic 10,000-row table):

| Query | Time per query |
|---|---|
| FTS5 word prefix `dra* thr*` | 0.23 ms |
| FTS5 word prefix, one letter `d*` | 1.7 ms |
| FTS5 trigram substring `rag` | 0.58 ms |
| Trigram OR typo fallback (`breking bad`, `sevrance`, `succesion`, `pokr face`, `amelie`): all found the right title first | 0.2–0.6 ms |
| JS function registered with `db.function()` used in `ORDER BY` | works |
| `spellfix1` / `editdist3` | **not available** ("no such module: spellfix1") |

Compile options in Node's SQLite: `ENABLE_FTS3 ENABLE_FTS5 ENABLE_MATH_FUNCTIONS` (so `ln()` works inside SQL).

Disclosure: to check the TMDB export format I downloaded one file (`movie_ids_12_03_2026.json.gz`, 28 MB, from files.tmdb.org) into a temporary folder, counted it, and deleted it.

---

## What exists today (checked in code)

- `src/server/search.ts`: a name query goes only to Sonarr `lookupSeries` and Radarr `lookupMovies`. The two services are interleaved by their own rank and library titles are moved to the top. There is no local index, no prefix matching and no scoring. Answers are cached 10 minutes per exact term in `search_lookups`.
- The route already streams NDJSON: the first service to answer is sent as a partial line, then the full answer.
- `src/client/Search.tsx`: 250 ms debounce (`SEARCH_DELAY_MS`), aborts superseded fetches with `AbortController`.
- The library is already copied locally: table `titles(service, id, title, year, detail JSON, …)` in `src/server/database.ts`.
- Alternate titles are already parsed: `alternateTitles` on both `Series` and `Movie` (`src/server/services/arr/files.ts` `otherTitles`).
- Popularity signals already in the records: Sonarr `ratingVotes`; Radarr `ratings.{imdb,tmdb,metacritic,rottenTomatoes,trakt}.votes`; both carry `added`.
- `src/server/services/tmdb.ts` has `trending`, `discover`, `details` and a `popularity` field, but **no search call and no alternative-titles call**.
- `src/server/services/trakt.ts` already lists trending, popular, anticipated, played, watched, collected, favorited, boxoffice.
- `src/server/services/mdblist.ts` (`https://api.mdblist.com`) fetches ratings per title.
- Docs note: the current Node docs list `DatabaseSync` as a deprecated alias of `Database` (DEP0210). Node 26.10.0 here still exports only `DatabaseSync`, so nothing to change yet.

---

## A. Text-matching options

### Comparison

Versions, dates and licences come from the npm registry and GitHub API on 4 Dec 2026.

| Option | Latest | Licence | Size (unpacked) | Maintenance | Runs in Node | Can add our own numeric signals? |
|---|---|---|---|---|---|---|
| **SQLite FTS5** (in node:sqlite) | SQLite 3.54.0 | Public domain | 0 (built in) | SQLite project | Yes | Yes: `bm25()` column weights, plus any SQL expression or JS function in `ORDER BY` |
| MiniSearch | 7.2.0, 16 Sep 2025 | MIT | 807 KB, no deps | Active, 6.2k stars | Yes | Yes: `boostDocument(id, term, storedFields) => number` |
| FlexSearch | 0.8.212, 6 Sep 2025 | Apache-2.0 | 2.3 MB | Active | Yes (has an SQLite storage adapter) | Partly: custom `score` function and a resolver `boost`; README examples return id arrays, scores not exposed |
| Orama | 3.1.18, 19 Dec 2025 | Apache-2.0 | 2.1 MB | No release for 11 months | Yes | README lists BM25, typo tolerance and field boosting. Docs pages for sorting and boosting did not load, so blending with a numeric field is unconfirmed |
| Fuse.js | 7.5.0, 13 Jul 2026 | Apache-2.0 | 407 KB | Active | Yes | Only key weights and field-length norm. No index: scans every item on each query |
| uFuzzy | 1.0.19, 22 Aug 2025 | MIT | 131 KB | Active | Yes | Custom `sort` over match stats; no combined score |
| match-sorter | 8.3.2, 25 Nov 2026 | MIT | 185 KB + `@babel/runtime`, `remove-accents` | Active | Yes | `baseSort` breaks ties only within a ranking; no numeric blend |
| Meilisearch (server) | v1.59.0, 30 Nov 2026 | MIT, plus BUSL-1.1 for Enterprise Edition parts | Separate Rust service | Very active, 60k stars | Separate process | Custom ranking rules such as `popularity:desc`, applied after text rules |
| Typesense (server) | v30.2, 19 Apr 2026 | GPL-3.0 | Separate C++ service | Active, 27k stars | Separate process | `sort_by=_text_match(buckets: N):desc,popularity:desc`, `_eval()` boosts |

Speed at about 10k documents: I measured only FTS5 (table above). The JS libraries hold 10k short titles in memory, and their own benchmarks put that in single-digit milliseconds, except Fuse. uFuzzy's author benchmarked 162,000 items: uFuzzy took 434 ms for 86 searches, Fuse.js 33,875 ms (about 394 ms per search; roughly 25 ms per search scaled to 10k). Speed does not separate these options at our size. Ranking control and the extra dependency do.

### How each handles the cases you named

| Case | FTS5 (recommended setup) | MiniSearch | Meilisearch | Typesense | Fuse / uFuzzy / match-sorter |
|---|---|---|---|---|---|
| Prefix as you type | `word*` on every word (prefix index `prefix='1 2 3'` keeps 1–3 letter prefixes fast). `^` anchors to the column's first word | `prefix: true` | Last query word only is a prefix (docs: "Only the last word … is treated as a prefix") | `prefix` default `true` | Fuse and uFuzzy match anywhere; match-sorter ranks "starts with" above "word starts with" above "contains" |
| Typos | None built in. Trigram OR query plus edit distance in JS (tested; part B) | `fuzzy: 0.2` means edit distance 0.2 × term length, capped by `maxFuzzy` (default 6) | 1 typo from 5 letters, 2 from 9 (`minWordSizeForTypos`) | `num_typos` 2, `min_len_1typo` 4, `min_len_2typo` 7 | Fuse: fuzzy score 0–1, `threshold` 0.6. uFuzzy: one error per term in `intraMode: 1`. match-sorter: letters in order only, no typos |
| Word order | Words are matched in any order unless quoted as a phrase | Any order (`combineWith` OR by default, AND optional) | Any order; `proximity` rule ranks closer words higher | Any order | Fuse: order matters within a key (extended search can split words) |
| Accents | `unicode61 remove_diacritics 2` removes all Latin diacritics; trigram `remove_diacritics 1` (tested: `ame` finds `Amélie`) | `processTerm` (you write it) | Built in | Built in | match-sorter strips by default; uFuzzy `latinize()` |
| Leading "The", "A" | Index a second name with the article removed (see normalising, below) | Same, in `processTerm` | Stop words setting | Stop words setting | Same, by hand |
| "2" vs "II" | Normalise both index and query: Roman numerals ii–x to digits (tested: `rocky 2` and `rocky ii` both find Rocky II first) | By hand | Synonyms | Synonyms (`synonym_prefix`) | By hand |
| Alternate / foreign titles | One row per name (main, original, each alternate) pointing at the title | Extra field | Extra attribute | Extra field | Extra key |
| Per-field boosts | `bm25(t, 10, 3)` column weights, or a weight per name row (main 1.0, original 0.9, alternate 0.7) | `boost: { title: 2 }` | `attributeRank` order of `searchableAttributes` | `query_by_weights` | Key `weight` |

### Why FTS5

- It is already in the platform, and the repo already stores the library in the same SQLite file (`titles`).
- An external-content table (`content='names'`) keeps one copy of the text. Keep it in sync with triggers, or call `'rebuild'` after the library sync. ([FTS5 docs §4.4.3](https://www.sqlite.org/fts5.html))
- Limits, and the fix for each:
  - Trigram queries under 3 characters return nothing (tested; docs: "Substrings consisting of fewer than 3 unicode characters do not match any rows"). The word table with its 1–3 letter prefix index covers short input.
  - BM25's `k1` and `b` are fixed at 1.2 and 0.75. That does not matter: BM25 is only one input to our score.
  - `spellfix1` is not compiled in. `loadExtension()` exists (with `allowExtension: true`), but loading it means shipping a native `.so`/`.dylib` per platform. The trigram fallback covers typos without that.
- If FTS5 ever falls short, MiniSearch is the fallback: MIT, no dependencies, and `boostDocument` lets the same signals in. Meilisearch and Typesense would add a second service to install, update and back up. That is not justified for 5,000 titles.

### Normalising (same function for index and query)

Tested in a throwaway prototype script (not kept in the repo):

1. Decompose with NFKD, remove combining marks, lowercase.
2. `&` becomes `and`. Every run of non-letters and non-digits becomes one space (`Spider-Man: No Way Home` becomes `spider man no way home`).
3. Roman numerals `ii`…`x` as whole words become digits. Leave `i` alone (`I, Robot`; `I Am Legend`).
4. Index up to three variants per name: as-is; leading article removed (`the|a|an|le|la|les|el|der|die|das`); spaces removed (`spiderman` finds `Spider-Man`).
5. Names come from: the main title, the original title, Sonarr/Radarr `alternateTitles`, and optionally TMDB `alternative_titles`.

---

## B. Ranking

### How the established engines do it

- **Algolia** sorts by criteria in a fixed order: typo, geo, words, filters, proximity, attribute, exact, then custom. "Each criterion is applied only when all the criteria before it tie." Custom ranking (popularity and the like) comes last. Their advice is to round over-precise values so that later attributes get a chance: "If a custom ranking attribute is too precise, it can prevent other attributes from influencing the ranking." ([ranking criteria](https://www.algolia.com/doc/guides/managing-results/relevance-overview/in-depth/ranking-criteria/), [custom ranking](https://www.algolia.com/doc/guides/managing-results/must-do/custom-ranking/))
- **Meilisearch** default rules: `words`, `typo`, `proximity`, `attributeRank`, `sort`, `wordPosition`, `exactness`. Custom rules such as `popularity:desc` go after these. ([ranking rules](https://www.meilisearch.com/docs/learn/relevancy/ranking_rules))
- **Typesense** lets popularity cross small text differences: `sort_by=_text_match(buckets: 10):desc,popularity:desc` groups results into N text-score groups and treats each group as tied, so popularity orders within it. ([ranking and relevance](https://typesense.org/docs/guide/ranking-and-relevance.html))

All three put "how many query words matched, and with how many typos" ahead of popularity. The prototype showed why: with a purely additive score, an owned, recently watched "The Office" beat "Office Space" for `ofice spce`. Sorting by share of words matched first fixed it.

### Starting formula

Sort by `wordsMatched` descending, then by `score` descending. Drop candidates with `wordsMatched = 0`, except remote items (see merging, below).

```
wordsMatched = share of query words that match a word of the name:
               the name word starts with the query word, or is within the typo budget
               (typo budget per query word: 0 if under 4 letters, 1 for 4–6, 2 for 7+;
                Typesense's defaults; Damerau-Levenshtein distance, also tried against
                the name word cut to the query word's length so a typo in a prefix still counts)

score = matchLevel                       # 4 exact name, 3 name starts with query,
                                         # 2 every query word starts a name word,
                                         # 1 query is a substring (trigram), 0 typo match only
      + 0.35 * text                      # trigram Dice similarity of query and name (0..1)
                                         #   × name weight: main 1.0, original 0.9, alternate 0.7
      + 0.30 * pop                       # min(1, ln(1+votes) / ln(1+1,000,000))
                                         #   votes: Radarr ratings.imdb.votes, Sonarr ratingVotes,
                                         #   or TMDB vote_count; for TMDB popularity use
                                         #   min(1, ln(1+p)/ln(1+300))  (export max today: 264)
      + 0.40 * owned                     # 1 if in Sonarr/Radarr
      + 0.30 * recentPlay                # 2^(-daysSinceLastPlayed / 30)   (Plex/Jellyfin)
      + 0.20 * searchClicks              # min(1, Σ over past clicks of 2^(-ageDays / 90) / 3)
      + 0.10 * releaseRecency            # 2^(-|daysFromRelease| / 180), helps new and upcoming
      - 0.10 * lengthPenalty             # (len(name) - len(query)) / len(name)
```

Design intent:
- One match level is worth 1.0. The non-text signals together can add at most 1.3. An owned, popular, recently watched title can therefore climb **one** level (for `war`, "Star Wars" above an obscure "War …"), never two. This is the same idea as Typesense's text-score groups.
- Time decay uses half-lives: 30 days for playback, 90 for search clicks, 180 for release date. `2^(-t/h)` equals `exp(-ln2 · t/h)`. Time-sensitive autocomplete research ([Shokouhi & Radinsky, SIGIR 2012](https://doi.org/10.1145/2348283.2348364); Whiting & Jose, "Recent and robust query auto-completion", WWW 2014) found recent behaviour predicts better than all-time counts. The half-lives themselves are starting guesses to tune from logs.
- `ln(1+votes)` because votes range over about six orders of magnitude.

Prototype output (9 sample titles; "The Office" US is owned and was played 3 days ago):

| Typed | First result |
|---|---|
| `o`, `of`, `off`, `offi` | The Office (US, owned) > The Office (UK) ≈ Office Space |
| `rocky 2`, `rocky ii` | Rocky II |
| `amel` / `fabuleux` | Amélie (second via alternate title "Le Fabuleux Destin d'Amélie Poulain") |
| `spiderman` | Spider-Man 2 (owned) > Spider-Man: No Way Home |
| `ofice spce` | Office Space (both words matched) > The Office |
| `offcie` | The Office |

### Merging local, TMDB, Sonarr and Radarr lists

- **Preferred: score everything with the formula above.** Remote items carry what the formula needs: TMDB `/search/multi` returns `popularity`, `vote_count`, `release_date`/`first_air_date` and `media_type`; Sonarr and Radarr lookups return ratings with votes and `alternateTitles`. Remove duplicates by TMDB, TVDB or IMDb id; the local record wins.
- **Remote items our text check cannot explain** (for example, TMDB matched a foreign title we don't have) would get `wordsMatched = 0`. Keep them, at `matchLevel 0`, with `text = 1 / (1 + rank in that source)`.
- **Reciprocal rank fusion**, for combining source orderings when scores cannot be compared: `RRF(d) = Σ_r 1 / (k + r(d))`, where `k = 60` "was fixed during a pilot investigation", and "the choice was not critical" ([Cormack, Clarke & Büttcher, SIGIR 2009](https://plg.uwaterloo.ca/~gvcormac/cormacksigir09-rrf.pdf), DOI [10.1145/1571941.1572114](https://doi.org/10.1145/1571941.1572114)). That `k` was tuned on TREC runs about 1,000 results deep. With lists of 20 or fewer, `k = 60` makes first and tenth place nearly equal (1/61 vs 1/70). It also throws away the text-match quality we can compute directly. Use it only to order remote-only items between sources.

### Click logging, metrics, and later learning-to-rank

Minimal logging, two tables:

```
search_sessions(id, started_at, client TEXT /* web|electron|tv */, final_query,
                clicked_key, clicked_rank, keystrokes, ms_to_click, abandoned INTEGER)
search_shown(session_id, seq, query, at_ms, shown JSON /* top 10: key, source, feature values */)
```

One `search_shown` row per answered keystroke, holding the features of what was on screen. With that you can replay any new weights offline. On TV, count letter selections as keystrokes.

Metrics:

| Metric | Definition | Source |
|---|---|---|
| Success@1, Success@3 | Share of sessions where the clicked item was ranked 1st, or in the top 3, when clicked | Cai & de Rijke survey §5.2 (SR@K) |
| MRR | Mean of 1 / clicked rank. Standard in autocomplete work. Hofmann et al. note MRR averages a non-ratio scale, so read it alongside Success@K | [Bar-Yossef & Kraus, WWW 2011](https://doi.org/10.1145/1963405.1963424); [Cai & de Rijke 2016](https://irlab.science.uva.nl/wp-content/papercite-data/pdf/cai-survey-2016.pdf) |
| **Minimal keystrokes (MKS)** | The fewest keypresses before the target is ranked first. Offline: replay prefixes of each logged query and find the shortest one where the clicked title ranks first. This is the main metric for your goal | [Duan & Hsu, WWW 2011](https://doi.org/10.1145/1963405.1963425), as described in Cai & de Rijke §5.2 |
| Time to click | `ms_to_click` from first keystroke | your goal metric |
| pSaved / eSaved | Probability a suggestion is used, and the normalised share of keypresses saved, under a user model | [Kharitonov et al., SIGIR 2013](https://doi.org/10.1145/2484028.2484041) |

Learning-to-rank, later:
- Position bias is strong: users pick higher autocomplete items largely because they are higher ([Hofmann, Mitra, Radlinski & Shokouhi, CIKM 2014](https://doi.org/10.1145/2661829.2661922)). So a raw click is weak evidence.
- Start by treating "clicked item beat every item shown above it" as a pair ([Joachims, KDD 2002](https://doi.org/10.1145/775047.775067)). Fit the weights above with logistic regression on those pairs. With 6–8 features, a few hundred clicked sessions is enough to move weights.
- Correct position bias with inverse propensity weighting ([Joachims, Swaminathan & Schnabel, WSDM 2017](https://arxiv.org/abs/1608.04468)) before trusting fitted weights.
- Gradient-boosted trees ([Burges, "From RankNet to LambdaRank to LambdaMART"](https://www.microsoft.com/en-us/research/publication/from-ranknet-to-lambdarank-to-lambdamart-an-overview/)) only pay off with many more features and clicks than one household produces.
- Personal history is the strongest personalisation signal in autocomplete: [Shokouhi, SIGIR 2013](https://www.microsoft.com/en-us/research/wp-content/uploads/2013/01/SIGIR2013-Shokouhi-PersonalizedQAC.pdf) found long-term history and location gave up to 9% MRR gain over popularity alone. That supports the `recentPlay` and `searchClicks` terms.

---

## C. External data sources

| Source | Signal for search | Cost / limits | Licence / terms | Freshness | Verdict |
|---|---|---|---|---|---|
| **Sonarr `alternateTitles` / Radarr `alternateTitles`** | Alternate and foreign titles, rating votes | Free, local | Your own services | On each library sync | **Use now**: already parsed, not yet indexed |
| **TMDB `/search/multi`** | Remote candidates with `popularity`, `vote_count`, `media_type`, `original_title`/`original_name`; 20 per page | About 40 req/s ("somewhere in the 40 requests per second range"); free API key | Non-commercial; logo attribution plus a "not endorsed" notice; cache at most 6 months ([terms](https://www.themoviedb.org/api-terms-of-use)) | Live | **Add**: probably faster than Sonarr's lookup, which the code notes answers about a second after Radarr. Whether it matches alternative titles is not documented ([reference](https://developer.themoviedb.org/reference/search-multi)) |
| TMDB `/trending/{type}/{day\|week}` | Short-term interest | Same | Same | Daily and weekly windows ([popularity & trending](https://developer.themoviedb.org/docs/popularity-and-trending)) | Already called (`tmdb.ts`); use as a ranking feature for remote items |
| TMDB `popularity` | Lifetime interest, built from daily votes, views, favourites, watchlist adds, release date and the previous day's score | Same | Same | Daily | Use as `pop` for items not in Radarr/Sonarr |
| TMDB `alternative_titles`, people search, keywords | More alternate names; search by actor; themes | Extra call per title | Same | Live | Alternative titles worth fetching once per owned title; people and keyword search are out of scope for title type-ahead |
| TMDB daily ID exports | `id`, `original_title`, `popularity`, `adult`, `video` per line | Free, no key; `files.tmdb.org/p/exports/`; ready by 08:00 UTC; kept 3 months ([docs](https://developer.themoviedb.org/docs/daily-id-exports)) | TMDB terms | Daily | **Not as a title index.** Checked 3 Dec file: 1,281,779 movies, 28 MB gzip, **original-language title only, no English title, no year**. Only 58,775 have popularity above 1, 3,706 above 5, 263 above 20. Good only for a popularity lookup by id |
| IMDb non-commercial datasets | `title.basics` (primary and original title, year, type), `title.akas` (regional titles), `title.ratings` (`numVotes`) | Free; today 231 MB, 526 MB and 8.8 MB gzip at `datasets.imdbws.com` | "personal and non-commercial use" ([data.imdb.com](https://data.imdb.com/non-commercial-datasets/)) | Daily | Best offline title index if remote latency stays a problem. Licence suits one owner running it for himself; each install would download its own copy, and the app must not ship the data |
| Trakt lists | Trending, popular, anticipated, watched, played, collected | GET 1,000 calls per 5 minutes, authenticated or not; writes 1 per second (Trakt's limit table, mirrored at [apis.guru](https://apis.guru/apis/trakt.tv)) | Trakt API terms | Live | Already integrated (`trakt.ts`). Use `trending` and `anticipated` membership as a small boost for remote items |
| MDBList | Combined ratings (IMDb, RT, Metacritic, Letterboxd…) | Free key; 1,000 requests/day per a third-party guide (official page returned 503) | MDBList terms | Live | Already integrated; adds nothing over votes for search |
| Wikidata | Labels and aliases in every language; links IMDb (P345), TMDB movie (P4947) and TMDB TV (P4983) ids | Free SPARQL endpoint, 60 s query timeout | **CC0** ([licensing](https://www.wikidata.org/wiki/Wikidata:Licensing)) | Continuous | Optional source of foreign titles, if Sonarr/Radarr alternate titles prove thin |
| TVmaze | Show search with its own ordering; `/shows/:id/akas` for alternate titles | "at least 20 calls every 10 seconds" per IP | CC BY-SA ([api](https://www.tvmaze.com/api)) | Live | Shows only; no popularity field documented. Skip |
| OMDb | IMDb rating and votes | Free key (daily cap not stated on the page); Poster API for patrons only | CC BY-NC 4.0 ([omdbapi.com](https://www.omdbapi.com/)) | Live | Skip: Radarr already supplies IMDb votes |
| **JustWatch** | Streaming availability | **No public API.** Partner contract only; terms forbid scraping ([partner terms](https://partners.justwatch.com/legal/termsofuse)) | — | — | Not available |
| AniList | Anime titles: romaji, English, native, synonyms | GraphQL, 90 req/min normally, **currently degraded to 30/min** (search result quoting [docs.anilist.co](https://docs.anilist.co/guide/rate-limiting); the page itself returned 403) | AniList terms | Live | Only if anime search proves weak |
| Kitsu | Anime `canonicalTitle`, `abbreviatedTitles`, `popularityRank` | Docs did not load ([apiary](https://kitsu.docs.apiary.io/)); limits not verified | — | Live | Same as AniList |
| anime-offline-database | Merged titles and `synonyms` across MAL, AniList, Kitsu, AniDB and others (41,537 entries) | Free download | ODbL 1.0 + DbCL | **Archived 4 Jul 2026, no longer updated** ([GitHub](https://github.com/manami-project/anime-offline-database)) | Don't build on it |
| Plex / Jellyfin | Personal signals: play counts and last-played dates | Local | Own server | Live | Use for `recentPlay` |

---

## D. Latency

Targets:

| Step | Budget | Basis |
|---|---|---|
| Server local search (SQL plus JS scoring) | under 10 ms at p95 | Measured 0.2–1.7 ms of SQL at 10k rows |
| Keystroke to local results painted, on the home network | under 100 ms | Nielsen: 0.1 s feels instant ([NN/g](https://www.nngroup.com/articles/response-times-3-important-limits/)) |
| Input responsiveness | INP of 200 ms or less | [web.dev INP](https://web.dev/articles/inp) |
| Remote results | whenever they arrive, streamed | Sonarr is the slow one, per the comment in `search.ts` |

Debouncing:
- Local: none. One query costs about 1 ms, so send every keystroke.
- Remote: keep 250 ms and require at least 3 characters. Algolia: "200 ms is the preferred debounce delay"; "Delays of over 300 ms will start degrading the user experience" ([debouncing sources](https://www.algolia.com/doc/ui-libraries/autocomplete/guides/debouncing-sources/)).
- Today the client debounces everything by 250 ms (`SEARCH_DELAY_MS`). Split it: a local-only request on every keystroke, and the full request after the debounce. Or keep one request and have the server write the local line first, before starting remote work.
- Keep aborting superseded requests (already done with `AbortController`). Sonarr cannot cancel a started lookup, so the server just ignores late answers.

Caching:
- Keep the 10-minute exact-term cache (`search_lookups`).
- Add prefix reuse: if a cached shorter query returned fewer results than the limit, a longer query that extends it can only return a subset. Filter and re-score locally; skip the remote call.
- TMDB terms cap any cache at 6 months.

Showing local results first, then merging remote ones without the list jumping:
1. The first NDJSON line carries the local results, scored. The route already streams lines, so this is a new first write.
2. Remote lines arrive later. Score them, but never move a row above the row the keyboard or D-pad focus is on. Insert new rows below the local block (owned titles first, as today), or below the focused row.
3. Give rows a fixed height and stable React `key`s (`tmdb:…`, `tvdb:…`), so inserts don't shift what the user is looking at.
4. When the next keystroke arrives, re-rank everything from scratch. Stability matters only within one query.

For Android TV, letters are entered with the D-pad, so each character costs several presses. Ranking at 1–2 characters matters most there, which is where `owned`, `recentPlay` and `pop` decide the order.

---

## Sources

Engines and libraries:
- SQLite FTS5: https://www.sqlite.org/fts5.html
- SQLite spellfix1 ("not included in the SQLite amalgamation"): https://www.sqlite.org/spellfix1.html
- node:sqlite (`allowExtension`, `loadExtension`, `function`): https://nodejs.org/api/sqlite.html
- MiniSearch: https://lucaong.github.io/minisearch/ and https://lucaong.github.io/minisearch/types/MiniSearch.SearchOptions.html
- FlexSearch: https://github.com/nextapps-de/flexsearch
- Orama: https://github.com/oramasearch/orama
- Fuse.js scoring: https://www.fusejs.io/fuzzy-search.html
- uFuzzy (includes benchmark): https://github.com/leeoniya/uFuzzy
- match-sorter: https://github.com/kentcdodds/match-sorter
- Meilisearch ranking rules: https://www.meilisearch.com/docs/learn/relevancy/ranking_rules
- Meilisearch typo tolerance: https://www.meilisearch.com/docs/learn/relevancy/typo_tolerance_settings
- Meilisearch prefix search: https://www.meilisearch.com/docs/learn/engine/prefix
- Meilisearch licence: https://github.com/meilisearch/meilisearch/blob/main/LICENSE
- Typesense ranking: https://typesense.org/docs/guide/ranking-and-relevance.html
- Typesense search parameters: https://typesense.org/docs/30.1/api/search.html
- Algolia ranking criteria: https://www.algolia.com/doc/guides/managing-results/relevance-overview/in-depth/ranking-criteria/
- Algolia custom ranking: https://www.algolia.com/doc/guides/managing-results/must-do/custom-ranking/
- Algolia debouncing: https://www.algolia.com/doc/ui-libraries/autocomplete/guides/debouncing-sources/

Papers:
- Bar-Yossef & Kraus, Context-sensitive query auto-completion, WWW 2011: https://doi.org/10.1145/1963405.1963424
- Duan & Hsu, Online spelling correction for query completion, WWW 2011: https://doi.org/10.1145/1963405.1963425
- Shokouhi & Radinsky, Time-sensitive query auto-completion, SIGIR 2012: https://doi.org/10.1145/2348283.2348364
- Shokouhi, Learning to personalize query auto-completion, SIGIR 2013: https://www.microsoft.com/en-us/research/wp-content/uploads/2013/01/SIGIR2013-Shokouhi-PersonalizedQAC.pdf
- Kharitonov, Macdonald, Serdyukov & Ounis, User model-based metrics for offline query suggestion evaluation, SIGIR 2013: https://doi.org/10.1145/2484028.2484041
- Hofmann, Mitra, Radlinski & Shokouhi, An eye-tracking study of user interactions with query auto completion, CIKM 2014: https://doi.org/10.1145/2661829.2661922
- Cai & de Rijke, A Survey of Query Auto Completion in Information Retrieval, FnTIR 10(4), 2016: https://irlab.science.uva.nl/wp-content/papercite-data/pdf/cai-survey-2016.pdf
- Cormack, Clarke & Büttcher, Reciprocal rank fusion, SIGIR 2009: https://plg.uwaterloo.ca/~gvcormac/cormacksigir09-rrf.pdf
- Joachims, Optimizing search engines using clickthrough data, KDD 2002: https://doi.org/10.1145/775047.775067
- Joachims, Swaminathan & Schnabel, Unbiased learning-to-rank with biased feedback, WSDM 2017: https://arxiv.org/abs/1608.04468
- Burges, From RankNet to LambdaRank to LambdaMART: https://www.microsoft.com/en-us/research/publication/from-ranknet-to-lambdarank-to-lambdamart-an-overview/

Data sources:
- TMDB daily exports: https://developer.themoviedb.org/docs/daily-id-exports
- TMDB rate limiting: https://developer.themoviedb.org/docs/rate-limiting
- TMDB popularity and trending: https://developer.themoviedb.org/docs/popularity-and-trending
- TMDB search/multi: https://developer.themoviedb.org/reference/search-multi
- TMDB API terms: https://www.themoviedb.org/api-terms-of-use
- IMDb non-commercial datasets: https://data.imdb.com/non-commercial-datasets/
- Trakt limits (mirror of Trakt's table): https://apis.guru/apis/trakt.tv
- TVmaze API: https://www.tvmaze.com/api
- OMDb: https://www.omdbapi.com/
- Wikidata licensing: https://www.wikidata.org/wiki/Wikidata:Licensing
- JustWatch partner terms: https://partners.justwatch.com/legal/termsofuse
- AniList rate limiting: https://docs.anilist.co/guide/rate-limiting
- anime-offline-database: https://github.com/manami-project/anime-offline-database

Latency:
- Nielsen response times: https://www.nngroup.com/articles/response-times-3-important-limits/
- web.dev INP: https://web.dev/articles/inp

Not verified (flagged in the text above): Orama's sorting and boost options; Kitsu's limits; MDBList's official limits; OMDb's free daily cap; whether TMDB search matches alternative titles; the DOI for Whiting & Jose 2014.
