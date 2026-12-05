# Apple TV app: App Store approval, direct play and distribution

Researched 5 Dec 2026 with the deep-research workflow: 26 sources fetched, 25 claims put to three independent checkers each, 22 kept, 3 voted down. Research only: no app code was written.

Builds on [tv-apps-google-tv-and-apple-tv.md](tv-apps-google-tv-and-apple-tv.md) (31 Oct). That doc says to avoid the App Store because guideline 5.2.3 bars apps that "facilitate illegal file sharing". This round's checkers voted that reading down 1-2: they could not tie a rejection of this kind of app to that guideline. The App Store is a realistic route for the watching part of the app, as set out below.

## Short answer

- **A Plex client for watching is very likely to be approved.** Dusk for Plex, an independent Apple TV Plex client, is on the App Store now.
- **Finding titles and adding them to Sonarr and Radarr is a moderate risk.** Ruddarr passed review on iPhone, iPad and Mac, but no Apple TV example was found.
- **Torrent, seedbox and seeding-rule screens are the highest risk.** No approved or rejected example was found either way. Keep them out of the store build.
- **Direct play needs MPV (through libmpv), not Apple's own player (AVPlayer).** AVPlayer cannot play MKV files or TrueHD, DTS and DTS-HD audio.
- **No Apple TV player plays Dolby Vision profile 7 fully.** The best available is converting it to profile 8.1 during playback.
- **If the App Store refuses:** use TestFlight (a new build every 90 days, still reviewed once), or install it yourself with Xcode or atvloadly. EU alternative app stores do not cover Apple TV.

## App Store approval

### Precedents

| App | Platforms | What it does | Listing wording |
|---|---|---|---|
| [Dusk for Plex](https://apps.apple.com/us/app/id6760492635) | Apple TV (tvOS 26+) | Plays from the user's own Plex server; no download controls | "not affiliated with, endorsed by, or associated with Plex, Inc."; for people who "run their own Plex servers" |
| [Ruddarr](https://apps.apple.com/app/ruddarr/id6476240130) | iPhone, iPad, Mac, Vision Pro | Controls Radarr and Sonarr; no playback, no torrent controls; free with a $5.99 in-app upgrade, rated 13+ | Companion app that "does not provide any media"; needs the user's own server; never mentions torrents |

Dusk's listing showed an update 2 days before 5 Dec and a version history back to April.

### Third-party terms

- **Plex** ([terms of service](https://www.plex.tv/about/privacy-legal/plex-terms-of-service/), revised 30 Oct 2025) names "client applications" and allows them. Whoever publishes one must grant Plex a free licence to use and distribute it, include a privacy notice consistent with Plex's privacy policy, and keep a copyright notice in the source. A separate clause bars software that performs "substantially the same functionality" as Plex. That carries some risk for a full Plex client, and Dusk shows Plex has not enforced it against one.
- **Apple guideline 5.2.2** ([review guidelines](https://developer.apple.com/app-store/review/guidelines/)) requires that the app is allowed under every third-party service's terms: "Authorization must be provided upon request." That covers Plex, TMDB and Trakt. TMDB's and Trakt's terms were not checked.

### What to put in the store build

| Feature | Risk | Evidence |
|---|---|---|
| Watching from Plex | Low | Dusk, on Apple TV today |
| Finding titles, adding them to Sonarr and Radarr | Moderate | Ruddarr, on iPhone, iPad and Mac only |
| Torrent downloads, seedbox, hit-and-run seeding rules | High | No precedent found either way |

To improve the odds:

- Make watching the main feature.
- Describe the app as a companion to the user's own server that provides no media, the way Ruddarr's listing does.
- Leave "torrent" and "tracker" out of the store listing.
- Give the reviewer a test server to sign in to.
- Keep torrent and seeding screens in a second build installed outside the store.

Ruddarr's wording passed review. That does not prove the wording is why it passed.

## Direct play

### What Apple TV can play

From [Swiftfin's player documentation](https://github.com/jellyfin/Swiftfin/blob/main/Documentation/players.md), last changed 16 Nov 2026. Swiftfin is the Jellyfin client for Apple TV and ships both players.

| Format | AVPlayer (Apple's built-in player) | MPV |
|---|---|---|
| MKV, MPEG-TS, WebM files | No | Yes |
| TrueHD, DTS, DTS-HD audio | No | Yes: decoded on the Apple TV and sent as uncompressed audio, not passed through untouched |
| Opus audio | Only inside MP4, since iOS 17 | Yes |
| HDR10, HLG | Yes | Yes |
| Dolby Vision profiles 5, 8.1, 8.4 | Yes | Yes |
| HDR10+ | Plays as HDR10 | Plays as HDR10 |
| Dolby Vision profile 7.6 | Base layer only | No: the server converts the colours |

One checker vote held that AVPlayer can open some MKV files in limited cases. All three checkers treated "AVPlayer does not play our MKV files" as true in practice.

### Players

- **MPV through libmpv (recommended).** Swiftfin's default "for the broadest compatibility", with AVPlayer as its second option. MPV's licence terms when built into an App Store app were not checked. Check them before building.
- **KSPlayer ([GitHub](https://github.com/kingslay/KSPlayer)).** Supports tvOS 13 and later. Its free engine, built on FFmpeg, opens every format including MKV. The free version is GPL: "requires open-sourcing your own project code". On Apple TV it ships only as a prebuilt library. The LGPL version and the features below are paid:
  - Dolby Vision metadata for profiles 5, 7, 8 and 10
  - Dolby Atmos over E-AC-3
  - AVPlayer opening MKV files

  GPL code and App Store terms have clashed before: VLC was pulled from the App Store in 2011.
- **Dusk's approach**, from its listing and release notes, has not been tested by anyone independent. It claims "All direct play, zero transcoding" for MKV, HEVC, AV1, 4K HDR, Dolby Vision, DTS, TrueHD and PGS/SRT/ASS subtitles. Its notes describe two methods:
  - Dolby Vision profile 7 is converted to 8.1 during playback.
  - Atmos in MKV files plays after Plex repacks the file into another container without re-encoding it. Plex calls this a remux.

Forum reports ([Infuse community](https://community.firecore.com/t/dolby-vision-profile-7-8-support-ts-mkv-files/19713)) agree that Apple TV cannot show full Dolby Vision profile 7, which uses two video layers.

## Distribution

Ranked by effort, lowest first:

1. **App Store, with the watching-first build.** One review, then normal updates.
2. **TestFlight.** Apple's beta-testing service ([overview](https://developer.apple.com/help/app-store-connect/test-a-beta-version/overview-of-testflight/)) works for Apple TV apps. Testers need tvOS 18 or later. Each build expires 90 days after upload. The first build sent to outside testers goes through App Review against the same guidelines, so TestFlight does not avoid review.
3. **Install it yourself with Xcode or [atvloadly](https://github.com/bitxeno/atvloadly), with the paid developer account ($99 a year).** No review. atvloadly runs on an always-on computer or in Docker and re-signs the app before it expires. The computer must stay on and paired with the Apple TV.
4. **atvloadly with a free Apple account.** Limited to 3 active apps. It changes the app's unique ID, and its README warns the Apple account could be frozen.

[EU alternative app stores](https://developer.apple.com/support/alternative-app-marketplace-in-the-eu) cover iPhone and iPad only, not Apple TV.

## Not settled

- Whether any Apple TV app with Sonarr, Radarr or torrent controls has been approved or rejected, and under which guideline.
- MPV's licence terms when libmpv is built into an App Store app, and how Swiftfin ships it without publishing extra source code.
- How to build it: Swift with SwiftUI, React Native for Apple TV, or something else, and how much code it can share with the web and Android TV apps. This round found nothing solid. The 31 Oct doc covers what is known.
- Whether a paid developer account gives a 1-year signature on Apple TV, and whether AltStore or SideStore support Apple TV.
- App Store listings, review practice and KSPlayer's pricing can change after 5 Dec 2026.
