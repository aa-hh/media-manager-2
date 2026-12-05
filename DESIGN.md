---
name: media-manager-2
description: Paper white and black with lime. Dense release tables, glow-blue actions, lime only for the best release and live downloads.
# Light mode values; the dark values are in the "Dark mode" section. Values come from the CSS custom properties in src/client/globals.css; the Figma library "media-manager-2 library" keeps a copy.
colors:
  background: "#FFFFFF"
  card: "#FFFFFF"
  popover: "#FFFFFF"
  muted: "#F2F2EF"
  secondary: "#F2F2EF"
  accent: "#F6F6F3"
  surface-hover: "#F6F6F3"
  surface-pressed: "#EAEAE6"
  selected: "#EDEDE9"
  foreground: "#111111"
  muted-foreground: "#55554F"
  subtle-foreground: "#686862"
  faint-foreground: "#A3A39D"
  border: "#E3E3DE"
  input: "#8C8C85"
  primary: "#111111"
  primary-hover: "#2E2E2C"
  primary-pressed: "#000000"
  primary-foreground: "#FFFFFF"
  action: "#9ECAE1"
  action-hover: "#8BBFDB"
  action-pressed: "#76B2D2"
  action-foreground: "#07080B"
  plex: "#E5A00D"
  plex-hover: "#F3AA0E"
  plex-pressed: "#D19209"
  plex-foreground: "#111111"
  jellyfin: "#00A4DC"
  jellyfin-hover: "#1AB3E8"
  jellyfin-pressed: "#0093C6"
  jellyfin-foreground: "#07080B"
  foreground-on-dark: "#ECE9E1"
  muted-foreground-on-dark: "#B8B9B6"
  destructive-on-dark: "#F2A097"
  card-on-dark: "#FFFFFF0D"
  input-on-dark: "#FFFFFF3D"
  surface-on-video: "#111111D9"
  surface-hover-on-video: "#FFFFFF14"
  surface-pressed-on-video: "#FFFFFF1F"
  border-on-video: "#FFFFFF1F"
  kbd-on-video: "#FFFFFF26"
  mark-on-video: "#FFFFFFB3"
  best: "#C6F135"
  best-soft: "#F3FCD6"
  best-foreground: "#111111"
  live: "#C6F135"
  watch-bar: "#75BAD1"
  poster-mark: "#1111119E"
  destructive: "#CC1F17"
  destructive-hover: "#AD1912"
  destructive-pressed: "#8E140E"
  destructive-soft: "#FDE9E7"
  destructive-foreground: "#FFFFFF"
  warning: "#A15C00"
  warning-soft: "#FDF0D9"
  warning-foreground: "#FFFFFF"
  ring: "#111111"
  focus-on-dark: "#FFFFFF"
  bar: "#111111"
  bar-foreground: "#FFFFFF"
  bar-muted-foreground: "#B5B5AE"
  scrim: "#1111114D"
  shadow: "#1111111F"
  edge-highlight: "#FFFFFF00"
  control: "#FFFFFF"
  inline-control: "#F1F4F8"
  inline-control-hover: "#E8EDF4"
  inline-control-border: "#7889A3"
  inline-control-border-hover: "#66778F"
  inline-control-foreground: "#334766"
  status-queued: "#E06A10"
  status-downloading: "#2F8A1F"
  status-importing: "#7A3FD1"
  status-stalled: "#E5534B"
  status-blocked: "#A3150F"
typography:
  title-hero: {fontFamily: "Schibsted Grotesk, sans-serif", fontSize: "36px", fontWeight: 800}
  page-title: {fontFamily: "Schibsted Grotesk, sans-serif", fontSize: "26px", fontWeight: 700}
  section: {fontFamily: "Schibsted Grotesk, sans-serif", fontSize: "16px", fontWeight: 700}
  body: {fontFamily: "Schibsted Grotesk, sans-serif", fontSize: "14px", fontWeight: 400}
  label: {fontFamily: "Schibsted Grotesk, sans-serif", fontSize: "13px", fontWeight: 600}
  caption: {fontFamily: "Schibsted Grotesk, sans-serif", fontSize: "11px", fontWeight: 600}
  data: {fontFamily: "Barlow Semi Condensed, sans-serif", fontSize: "14px", fontWeight: 400, fontFeature: "\"tnum\""}
  data-small: {fontFamily: "Barlow Semi Condensed, sans-serif", fontSize: "13px", fontWeight: 500, fontFeature: "\"tnum\""}
  inline-value: {fontFamily: "Barlow Semi Condensed, sans-serif", fontSize: "26px", fontWeight: 700, fontFeature: "\"tnum\""}
rounded:
  radius-xs: "4px"
  radius-sm: "12px"
  radius-md: "12px"
  radius-lg: "12px"
  radius-full: "999px"
  button-radius: "12px"
  button-radius-hover: "14px"
  control-radius-row: "6px"
  control-radius-row-hover: "8px"
spacing:
  space-1: "4px"
  space-2: "8px"
  space-3: "12px"
  space-4: "16px"
  space-5: "20px"
  space-6: "24px"
  space-8: "32px"
  space-10: "40px"
  space-12: "48px"
  space-16: "64px"
  page-margin: "40px"
  page-margin-phone: "16px"
  poster-gutter: "20px"
  poster-width: "210px"
  detail-indent: "133px"
components:
  button-default: {backgroundColor: "{colors.action}", textColor: "{colors.action-foreground}", rounded: "{rounded.button-radius}", padding: "0px 16px", height: "36px"}
  button-default-hover: {backgroundColor: "{colors.action-hover}"}
  button-default-pressed: {backgroundColor: "{colors.action-pressed}"}
  button-row: {backgroundColor: "{colors.action}", textColor: "{colors.action-foreground}", rounded: "{rounded.control-radius-row}", padding: "0px 10px", height: "28px"}
  button-large: {backgroundColor: "{colors.action}", textColor: "{colors.action-foreground}", rounded: "{rounded.button-radius}", padding: "0px 18px", height: "44px"}
  button-outline: {backgroundColor: "{colors.control}", textColor: "{colors.foreground}", rounded: "{rounded.button-radius}", padding: "0px 16px", height: "36px"}
  button-ghost: {textColor: "{colors.foreground}", rounded: "{rounded.button-radius}", padding: "0px 16px", height: "36px"}
  button-destructive: {backgroundColor: "{colors.destructive}", textColor: "{colors.destructive-foreground}", rounded: "{rounded.button-radius}", padding: "0px 16px", height: "36px"}
  button-destructive-hover: {backgroundColor: "{colors.destructive-hover}"}
  watch-button-current: {backgroundColor: "{colors.live}", textColor: "{colors.best-foreground}", rounded: "{rounded.button-radius}", padding: "0px 16px", height: "36px"}
  input-search: {backgroundColor: "{colors.muted}", textColor: "{colors.foreground}", rounded: "{rounded.radius-lg}", padding: "0px 16px", height: "48px", width: "640px"}
  input-field: {backgroundColor: "{colors.control}", textColor: "{colors.foreground}", rounded: "{rounded.radius-sm}", padding: "0px 12px", height: "36px"}
  select-trigger: {backgroundColor: "{colors.control}", textColor: "{colors.foreground}", rounded: "{rounded.radius-md}", padding: "0px 12px 0px 16px", height: "36px"}
  toggle-group: {backgroundColor: "{colors.muted}", rounded: "{rounded.radius-md}", padding: "3px", height: "36px"}
  toggle-group-item-selected: {backgroundColor: "{colors.popover}", textColor: "{colors.foreground}", rounded: "{rounded.control-radius-row}", height: "30px"}
  toggle-group-on-dark: {backgroundColor: "{colors.surface-hover-on-video}", rounded: "{rounded.radius-md}", padding: "3px", height: "36px"}
  toggle-group-on-dark-item-selected: {backgroundColor: "{colors.foreground-on-dark}", textColor: "{colors.bar}", rounded: "{rounded.control-radius-row}", height: "30px"}
  volume-popover: {backgroundColor: "{colors.bar}", textColor: "{colors.foreground-on-dark}", typography: "{typography.data}", rounded: "{rounded.radius-lg}", padding: "12px 0px 14px", width: "52px"}
  badge-neutral: {backgroundColor: "{colors.muted}", textColor: "{colors.muted-foreground}", rounded: "{rounded.radius-xs}", padding: "0px 6px", height: "20px"}
  badge-strong: {backgroundColor: "{colors.primary}", textColor: "{colors.primary-foreground}", rounded: "{rounded.radius-xs}", padding: "0px 6px", height: "20px"}
  badge-best: {backgroundColor: "{colors.best}", textColor: "{colors.best-foreground}", rounded: "{rounded.radius-xs}", padding: "0px 6px", height: "20px"}
  badge-destructive: {backgroundColor: "{colors.destructive-soft}", textColor: "{colors.destructive}", rounded: "{rounded.radius-xs}", padding: "0px 6px", height: "20px"}
  badge-warning: {backgroundColor: "{colors.warning-soft}", textColor: "{colors.warning}", rounded: "{rounded.radius-xs}", padding: "0px 6px", height: "20px"}
  badge-plain: {textColor: "{colors.muted-foreground}", padding: "0px", height: "28px"}
  table: {backgroundColor: "{colors.card}", rounded: "{rounded.radius-lg}"}
  table-header: {backgroundColor: "{colors.card}", textColor: "{colors.subtle-foreground}", typography: "{typography.caption}", padding: "0px 16px", height: "32px"}
  table-row: {backgroundColor: "{colors.card}", textColor: "{colors.foreground}", typography: "{typography.data}", padding: "0px 16px", height: "40px"}
  table-row-two-line: {backgroundColor: "{colors.card}", textColor: "{colors.foreground}", padding: "0px 16px", height: "56px"}
  table-row-hover: {backgroundColor: "{colors.surface-hover}"}
  table-row-selected: {backgroundColor: "{colors.selected}"}
  table-row-best: {backgroundColor: "{colors.best-soft}"}
  nav-item: {textColor: "{colors.muted-foreground}", rounded: "{rounded.radius-md}", padding: "0px 10px", height: "40px"}
  nav-item-active: {backgroundColor: "{colors.selected}", textColor: "{colors.foreground}"}
  dropdown-item: {rounded: "{rounded.radius-xs}", padding: "0px 8px", height: "32px"}
  dropdown-content: {backgroundColor: "{colors.popover}", rounded: "{rounded.radius-lg}", padding: "4px", width: "248px"}
  panel-inline: {backgroundColor: "{colors.card}", rounded: "{rounded.radius-lg}", padding: "20px 0px"}
  dialog: {backgroundColor: "{colors.popover}", rounded: "{rounded.radius-lg}", padding: "24px", width: "560px"}
  dialog-add: {backgroundColor: "{colors.popover}", rounded: "{rounded.radius-lg}", padding: "36px", width: "800px"}
  select-inline: {backgroundColor: "{colors.inline-control}", textColor: "{colors.inline-control-foreground}", rounded: "{rounded.radius-sm}", padding: "0px 12px", height: "38px"}
  select-inline-hover: {backgroundColor: "{colors.inline-control-hover}"}
  badge-inline: {backgroundColor: "{colors.inline-control}", textColor: "{colors.inline-control-foreground}", rounded: "{rounded.radius-sm}", padding: "0px 12px", height: "38px"}
  badge-inline-value: {backgroundColor: "{colors.inline-control}", textColor: "{colors.inline-control-foreground}", typography: "{typography.inline-value}", rounded: "{rounded.radius-sm}", padding: "0px 12px", height: "38px"}
  toast: {backgroundColor: "{colors.bar}", textColor: "{colors.bar-foreground}", rounded: "{rounded.radius-lg}", width: "400px"}
  selection-bar: {backgroundColor: "{colors.bar}", textColor: "{colors.bar-foreground}", rounded: "{rounded.radius-lg}", height: "56px"}
  episode-details: {backgroundColor: "{colors.card}"}
  app-bar: {backgroundColor: "{colors.card}", textColor: "{colors.foreground}", padding: "0px 40px", height: "64px"}
  downloads-live-bar: {backgroundColor: "{colors.bar}", textColor: "{colors.bar-foreground}", typography: "{typography.data}", height: "40px"}
  tooltip: {backgroundColor: "{colors.bar}", textColor: "{colors.bar-foreground}", rounded: "{rounded.radius-sm}"}
  callout-destructive: {backgroundColor: "{colors.destructive-soft}", textColor: "{colors.foreground}", rounded: "{rounded.radius-md}"}
  callout-warning: {backgroundColor: "{colors.warning-soft}", textColor: "{colors.foreground}", rounded: "{rounded.radius-md}"}
  poster-card: {rounded: "{rounded.radius-md}", width: "210px"}
  watch-tile: {rounded: "{rounded.radius-md}", width: "168px"}
  callout-info: {backgroundColor: "{colors.muted}", textColor: "{colors.foreground}", rounded: "{rounded.radius-md}"}
  status-rule-pill: {backgroundColor: "{colors.muted}", textColor: "{colors.muted-foreground}", rounded: "{rounded.radius-sm}", padding: "0px 8px", height: "26px"}
  status-rule-pill-no-rule: {backgroundColor: "{colors.warning-soft}", textColor: "{colors.warning}"}
  field-number-input: {backgroundColor: "{colors.card}", textColor: "{colors.foreground}", typography: "{typography.data}", rounded: "{rounded.control-radius-default}", padding: "0px 12px", height: "36px", width: "72px"}
  collapsible-content: {padding: "0px 12px 16px 36px"}
  chip-fit: {textColor: "{colors.muted-foreground}", rounded: "{rounded.radius-xs}", padding: "0px 6px", height: "20px", width: "36px"}
  tag-format: {textColor: "{colors.muted-foreground}", rounded: "{rounded.radius-xs}", padding: "0px 4px", height: "16px"}
  chip-release-state: {backgroundColor: "{colors.muted}", textColor: "{colors.foreground}", rounded: "{rounded.control-radius-row}", padding: "0px 6px", height: "28px"}
  line-inset-notice: {backgroundColor: "{colors.warning-soft}", textColor: "{colors.foreground}", height: "40px"}
  chip-filter: {backgroundColor: "{colors.control}", textColor: "{colors.foreground}", rounded: "{rounded.radius-full}", padding: "0px 6px 0px 10px", height: "28px"}
---

# Design System: media-manager-2

## Overview

Paper white and black with lime. Black carries the content and every "on" state (checkboxes, radios, selected rows, toggles). The main action on a screen is a glow-blue button (`action`, the rim of light on the planet mascot, near-black text 11:1); hover `action-hover` with the corners easing from 12 to 14px (`button-radius` to `button-radius-hover`), pressed `action-pressed`, focus the usual 2px black ring, disabled the muted look. Secondary buttons fill with `control` (white in light, the surface under them in dark) and have an edge, and tertiary buttons have no fill; buttons use 12px corners, row-size buttons in tables 6px. Destructive buttons stay red. Lime appears in two places only: the best release and live downloads. Red means something went wrong, amber means something is missing or waiting. Tables stay dense: 40px rows inside a 40px page margin, 6 posters per row on Library.

Management pages are light and dark (see Dark mode); they follow the computer's setting unless Settings, Appearance picks Light or Dark for that device. The watch screens are always dark (see Watch screens). Desktop first; the phone is secondary and several phone rows are deferred.

The source of truth is the code: the components in `src/client/components/ui/` and the CSS custom properties in `src/client/globals.css`. The Figma library `media-manager-2 library` is a copy kept in step with it, redrawn from the code after each build. See [`design/README.md`](design/README.md) for the Figma files and their rules.

The Figma components are static. Keyboard behaviour, focus handling, screen reader support, live updates and table sorting are implementation work; a static frame proves none of them.

Token names follow shadcn/ui, so code and design use the same words.

## Colors

Neutrals do most of the work. One meaning per colour.

- **Page and surfaces:** `background` is the page; `card` is tables and panels; `popover` is menus, select lists, dialogs, the phone sheet and the panel above the downloads bar (all white in light). `control` is the fill of outline buttons, checkboxes, radios, selects, fields, filter chips, bordered option rows and choice cards (white in light, transparent in dark). `muted` is sunken things: tracks, Kbd keys, the neutral badge, the search field at rest. `surface-hover` and `surface-pressed` are hover and pressed. `selected` is the grey tint on a selected row, always with the 3px black side bar. In dark these three are translucent white (4, 10 and 7%).
- **Text:** `foreground` (18.9:1 on white) for text and icons. `muted-foreground` (7.5:1) for secondary text. `subtle-foreground` (5.6:1) for meta, placeholders and column headers. `faint-foreground` (2.5:1) is for disabled things only, never readable text.
- **Lines:** `border` draws dividers and panel edges. `input` (3.4:1) draws control edges: checkboxes, radios, focused fields. Outline and menu buttons take a 1.5px `foreground` edge instead (1.5px `border` when disabled, 1.5px `destructive` on outline-destructive); at row size inside a table the outline edge is 1px `border`.
- **Black:** `primary` is "on" states (checked, monitored, selected segment label, active tab underline). `bar` is the downloads bar, toasts, tooltips and the selection bar, with `bar-foreground` text. One in-page exception: the setup wizard's "How the pieces connect" strip fills with `bar` once every part is connected, meaning the whole chain is live.
- **Lime:** `best` marks the single best release; `best-soft` tints its row. `live` marks downloads in progress. Lime is 1.3:1 on white, so it is only ever a fill behind `best-foreground` text (near-black in both modes, 14.4:1) or a fill on the black downloads bar or on a poster. Setup wizard exception: a connected part's pill in the "How the pieces connect" strip is black with a lime dot (connected and answering), and the finished strip's pills are lime with black text. Never lime text, lime icons or thin lime lines on white. In dark, a lime icon or thin line on the dark page is allowed; lime text never is.
- **Slate:** only inside the add dialog's sentence. `inline-control` fills the chips and pills, `inline-control-foreground` is their text (8.5:1 on the fill), `inline-control-border` edges the chips you can click (3.2:1), and the `-hover` pair is hover and open. Slate means "a value in this sentence"; it never marks status, selection or an action.
- **Plex orange:** `plex`, `plex-hover`, `plex-pressed` and `plex-foreground` are only for the "Log in with Plex" button.
- **Jellyfin blue:** `jellyfin` (#00A4DC), `jellyfin-hover`, `jellyfin-pressed` and `jellyfin-foreground` (near-black, 7.0:1 on the fill) are only for buttons that log in with Jellyfin: the "Log in with Jellyfin" Quick Connect button and the "Log in" button of the username-and-password form.
- **On the dark sign-in ground:** `foreground-on-dark` (#ECE9E1) for headings, labels and values, `muted-foreground-on-dark` (#B8B9B6) for body and help text, `destructive-on-dark` (#F2A097, 9.8:1) for error text and edges, `card-on-dark` (white 5%) as the input fill and `input-on-dark` (white 24%) as its edge. The light-mode `foreground` and `destructive` are unreadable there.
- **Red:** `destructive`, `destructive-soft` and their hover and pressed steps are for problems and risk: stalled, failed, gave up, hit and run risk, tracker cooldown, a failed service.
- **Amber:** `warning` and `warning-soft` are for missing, below cutoff, import blocked, unsaved edits and changes waiting for Sonarr or Radarr.
- **On a poster:** `watch-bar` (#75BAD1) is the blue watch bar of a title stopped partway; `poster-mark` (black 62%) is the frosted base of the played tick and the unwatched number.
- **Focus:** `ring` (black) on white; `focus-on-dark` (white) on the black bars and on posters.
- **Over the video:** the player draws over a moving picture, so its colours are translucent. `surface-on-video` (#111111 at 85%) fills a control floating on the picture (Skip intro) and the played circle on an episode still. `surface-hover-on-video` (white 8%) is the highlighted row in a dark menu and the subtitle timing steps; `surface-pressed-on-video` (white 12%) is an on-dark button on hover, press and while its menu is open; `border-on-video` (white 12%) edges the dark menus and tooltips and draws their separators; `kbd-on-video` (white 15%) is a key hint's fill on Skip intro; `mark-on-video` (white 70%) draws the intro and credits marks over the timeline. Text on them is `foreground-on-dark` and `muted-foreground-on-dark`; menus fill with `bar`.
- **Overlay:** `scrim` (black 30%) dims the page behind a phone sheet. `shadow` is the colour of the floating shadow; `edge-highlight` is the 1px lit top edge of raised things, transparent in light.

On management pages, posters keep their own colour; the interface stays black and white around them.

`popover`, `secondary`, `accent` and the `*-foreground` slots exist so shadcn components resolve. `radius` (12) and `radius-xl` (14) are shadcn base slots; components use the `radius-*` scale below.

### Names in the current code

`src/client/globals.css` now uses the names above, with Schibsted Grotesk and Barlow Semi Condensed bundled in `src/client/assets/fonts/`.

## Dark mode

Cool night, approved 31 Oct 2026: the sign-in planet's night side, so the neutrals carry a slight blue. Glow-blue `action` and lime stay the only saturated notes. `:root[data-theme="dark"]` in `src/client/globals.css` redefines every colour token; nothing else changes, and Tailwind's `dark:` variant keys on the same attribute.

- **Choosing it:** Settings, Appearance: Light, Dark or System, kept per device in the browser (`mm2.theme`). System, the default, follows the computer and keeps following it. A watch screen overrides the choice while it is open and puts it back on leaving. An inline script in `index.html` sets `data-theme` on `<html>` before first paint, so the page never flashes the other theme. In the desktop app the choice also sets macOS's appearance for the window (`nativeTheme.themeSource`, kept in `desktop.json`); the main window stays transparent for mpv's picture, so its colour comes from the page.
- **Lighter is higher:** page `background` #0C0F14 < `card` #12161C < sunken `muted` and `secondary` #171C24 < `popover` #1E2430 (menus, select lists, dialogs, the phone sheet, the panel above the downloads bar, the toggle group's chosen segment) < `bar` #242B38 (downloads bar, tooltips, toasts, selection bar). A menu opened in a dialog is popover on popover; its edge, lit top edge and shadow carry it.
- **Hover, selected, pressed:** white 4, 7 and 10 % (`surface-hover` #FFFFFF0A, `selected` #FFFFFF12, `surface-pressed` #FFFFFF1A), so one value lifts card, popover, season rows and the page alike. The selected row keeps its 3px bar, in off-white.
- **Controls:** `control` is transparent, so outline buttons, checkboxes, radios, selects, fields, filter chips, option rows and choice cards take the surface under them and their edge draws them; inside a dialog they sit flush instead of reading as holes.
- **On states:** `primary` #EBEEF3 with `primary-foreground` #0C0F14: checked boxes and radios, the switch track, the strong badge, today's date, the selected-row bar and the tab underline are off-white with a dark tick or label. The switch thumb stays `card`, a dark knob.
- **Red:** one red for text and fill, `destructive` #F07F76; red buttons take near-black words (`destructive-foreground` #0C0F14, 7.3:1). `destructive-soft` #2D1719.
- **Lime:** the fill stays #C6F135 and everything on it is `best-foreground` #0C0F14 (14.7:1): the best badge, the best fit chip, the setup wizard's finished pills. `best-soft` is a dark olive, #1A2211. A lime icon or thin line on the dark page is allowed (the downloads arrow, the Library media type underline); lime text never is.
- **Shadows:** `shadow` is black 60% and every float adds the 1px `edge-highlight` (white 8%) top edge. No shadow mixes `foreground`, which is off-white here. The mini player's black picture gets a 1px `edge-highlight` ring, since black on the page has no edge.
- **Pictures:** the still's no-file and downloading wash fades toward the page (`background` 55%); the hover scrim, the play glyph and the tracks under the watch bar and lime strip are black. Posters keep their 10% `foreground` inner edge, a faint lit rim in dark.
- **Loading:** the skeleton sweep is a faint glow-blue band (10%) instead of white 90%.
- **Sign-in family:** `input-on-dark` is white 35% in dark (3.1:1 on #07080B); light keeps white 24% (2.0:1).

| Token | Dark | Token | Dark |
|---|---|---|---|
| background | #0C0F14 | primary | #EBEEF3 |
| card | #12161C | primary-hover | #CDD4DE |
| popover | #1E2430 | primary-pressed | #FFFFFF |
| muted, secondary | #171C24 | primary-foreground | #0C0F14 |
| accent | #191E26 | action | #9ECAE1 |
| surface-hover | #FFFFFF0A | action-hover | #B3D7EA |
| selected | #FFFFFF12 | action-pressed | #8BBFDB |
| surface-pressed | #FFFFFF1A | best-soft | #1A2211 |
| foreground (and every `*-foreground` on a surface) | #EBEEF3 | best-foreground | #0C0F14 |
| muted-foreground | #AAB3C1 | destructive | #F07F76 |
| subtle-foreground | #959EAC | destructive-hover | #F4978F |
| faint-foreground | #4B5361 | destructive-pressed | #E2665D |
| border | #262C36 | destructive-soft | #2D1719 |
| input | #6A7486 | destructive-foreground | #0C0F14 |
| bar | #242B38 | warning | #E3A447 |
| bar-foreground | #F2F4F7 | warning-soft | #2A2113 |
| bar-muted-foreground | #B2BAC7 | warning-foreground | #0C0F14 |
| ring | #EBEEF3 | scrim | #000000A3 |
| shadow | #00000099 | edge-highlight | #FFFFFF14 |
| control | #FFFFFF00 | input-on-dark | #FFFFFF59 |
| inline-control | #1A2230 | inline-control-hover | #222D3E |
| inline-control-border | #61738F | inline-control-border-hover | #7184A1 |
| inline-control-foreground | #B9C9E2 | status-queued | #F28B3B |
| status-downloading | #5CBF48 | status-importing | #A584EC |
| status-stalled | #F2827A | status-blocked | #E0433A |

Unchanged in dark: the brand buttons (`plex*`, `jellyfin*`), the sign-in family apart from `input-on-dark`, the over-the-video family, `best`, `live`, `watch-bar`, `poster-mark` and `focus-on-dark`.

Contrast: `foreground` 16.5:1 on the page, 15.6 on card, 13.4 on popover, 13.0 on a selected row; `muted-foreground` 7.4 on popover; `subtle-foreground` 5.1 on a highlighted menu row; `input` 3.3 on popover. Known gaps against the 12:1 floor for full text on tinted rows: a highlighted menu row is 11.9:1 (accepted 31 Oct 2026), and a row on a card is 11.8:1 while pressed.

## Typography

Schibsted Grotesk (`font-ui`) for the interface: titles, labels, buttons, navigation, reading text. Barlow Semi Condensed (`font-data`) for release data and numbers: release names, sizes, seeders, counts, speeds, dates, file names, addresses.

- Management title page hero 36/800 (a watch screen shows the title's own lettering); page titles 26/700; sections 16/700; group headings 14/600 sentence case; body 14/400; labels and buttons 13/600 to 15 by control size.
- Column headers are 11/600 capitals in `subtle-foreground`, so a group heading never reads as a column header. The releases inset header is 700.
- Numbers use tabular figures and right-align in their columns.

## Layout

- **Desktop:** 64px app bar (`topbar`, 1536px and wider) with a 48px search field centred between the product name and the navigation, 560 to 720px wide (640 in the library). 40px black downloads bar (`livebar`) at the bottom of every desktop screen. 40px page margin (`page-margin`).
- **Tables:** 40px rows, 56px for two-line rows (`row-two-line`), 32px header row (`row-header`), 16px side padding in every row so columns line up across pages. Column edges are shared across tables; see Tables and rows.
- **Library:** 210px posters (`poster-width`), 6 per row at 1440px with 20px gaps (`poster-gutter`). The first and last poster in a row sit on the page margins; at other widths the gaps widen to fill the row, never below 20px. The Discover grids work the same way.
- **Home:** one featured card, then rows of tiles that scroll sideways. Tiles are 168 by 252 with 24px gaps, 120 by 180 on a phone.
- **Group headings:** 24px above, 8px below, no band and no line.
- **Episode details:** opens under the row as a full-width white band, content starting at the Title column (`detail-indent`, 133px). Three sections 24px apart: Details, Versions, History, each a group heading over a white panel. The open row's 3px black side bar runs down the band too; the library draws none, and the owner chose to keep it (13 Oct 2026).
- **Title header (management pages):** 220px backdrop band fading to the page colour (its top dimmed to page 45% in dark) behind a 210 by 315 poster, title 36/800, facts column on the right. A section label sits top left above the poster (borrowed from Plex): the section 18/600 ("TV", "Movies", or "Search") over the place in data 13 `muted-foreground` ("Library", "Discover", or the search words); the whole label links back there. When the page scrolls it collapses to a 72px strip with the section label behind a line on its right, a 32 by 48 poster thumb, 20/700 title and the same three actions; the strip has no Play line, so Search stays filled there.
- **Phone:** below 1024px, 16px margin (`page-margin-phone`). Below 1536px the top bar stacks into three rows, 12px apart under 12px of top padding, and grows to fit them (`topbar` takes its measured height): the product name with settings and Sign out at the right (when they do not fit beside the name they move to their own line, still at the right, and a sign-out problem and its retry button wrap onto further lines), the 48px search at full width, then Watch and the navigation in one 48px line that scrolls sideways with no visible scrollbar. Bottom sheets for grabs and choices (`v2/Sheet (phone)`, `sheet-phone.tsx`: corners 10 on top, a 36 by 4 handle, 18/700 title, full-width 44px actions), 44px touch targets.
- **Spacing:** the `space-*` scale, 4 to 64px.

## Elevation & Depth

Flat by default. Things in the page flow (tables, rows, the inline panel, callouts, cards, the add block, the episode details band) get a 1px `border` edge and no shadow.

Only things that float get a shadow: dropdown menus, tooltips, toasts, dialogs, the phone sheet and the selection bar. One shadow for all of them, `shadow-float`: `0 2px 6px #1111110F, 0 8px 24px #1111111F` in light (the phone sheet casts it upward, `shadow-float-up`). In dark it is mixed from `shadow` (black 60%) and adds a 1px `edge-highlight` top edge; the downloads bar, the panel above it and the toggle group's chosen segment take that edge alone.

## Shapes

Two corner sizes. Everything outside a table is 12px: buttons, inputs, selects, toggle groups, cards, posters, panels, dialogs, menus, toasts, callouts, sheets and the add dialog's inline chips (`radius-sm`, `radius-md`, `radius-lg`, `control-radius-default`, `control-radius-large` and `button-radius` all resolve to 12). Controls inside a table row are 6px (`control-radius-row`): Grab, Pause, Search again and the other 28px row buttons, and the release-state chip. The bookmark toggle keeps 12 in a row. A toggle group's segments are 6 inside its 12 track. List rows outside a table (the episode list, service rows) are 12. On hover a button's corners grow by 2px (12 to 14, 6 to 8) and the button grows 4px in width and height, centred so nothing around it moves. Small atoms keep `radius-xs` (4): badges, Kbd, checkboxes, menu items, skeletons and the toast action; dots and progress bars use `radius-full`. The add dialog's sentence box is the one larger corner, 16px. The only side bar is the 3px row marker; callouts have none.

## Components

Every component lives in `src/client/components/ui/`, and in the Figma library as `v2/Family/Variant` with its states as instances beside it. Each sheet note names the shadcn/ui component it maps to, or says "Custom". Screens use instances and override named children (`Label`, `Count`, `Value`, `Icon`, `Kbd`).

### Control sizes

Four sizes, set with the `control-*` tokens. Buttons, inputs, selects and toggle groups match, and so does the plain badge at row height.

- **Row** 28px (`control-h-row`, padding 10, text 13, radius 6, icon 14): only inside table rows and dense lists.
- **Small** 30px (`control-h-sm`, otherwise the default tokens): controls in a filter bar beside a toggle group, so they line up with its 30px segments. `v2/Select trigger/sm`, `v2/Button/sm` and `v2/Button/sm/menu` (the menu look at 30px, such as Poster fields).
- **Default** 36px (`control-h-default`, padding 16, text 14, radius 12, icon 16): everywhere else.
- **Large** 44px (`control-h-large`, padding 18, text 14, radius 12, icon 18): the one main action on a page or panel, such as the title header actions, the grab confirmation (Replace or Second version) and Settings Connect.

Icon-only buttons are squares at the same heights, and badges follow the same heights and icon sizes.

### Buttons, badges and inputs

- **v2/Button:** primary (glow-blue `action`, shadcn `default`), outline (`control` fill, 1.5px `foreground` edge; 1px `border` at row size), ghost, destructive (red), outline-destructive, menu (outline with a chevron), and the two brand buttons `v2/Button/plex` and `v2/Button/jellyfin` (44px, brand fill and edge, 20px black mark and label on the brand tokens; only on the sign-in block). Disabled is a grey fill, never opacity. Loading swaps the icon for a spinner and keeps the width.
- **v2/Badge**, 20px (`badge-h`, padding `badge-px` 6, text `badge-text` 11, icon `badge-icon` 12): neutral (`muted`), strong (black, "In library"), best (lime `best`, `best-foreground` text: the best release), live (`muted`, black text and `v2/Status/download circle`: "Downloading 64%"), risk, warning, outline ("Searching" with a spinner). `v2/Mark/pending-change` shows the old value, an arrow and the new value on amber while a change waits; the release table's chips and marks are listed under Releases. `v2/Chip/filter` (`chip-filter.tsx`) is a filter that is on, such as a Discover filter tag: 28 high, `control` fill, 1.5px `input` edge, fully round, 13/500 words and a 14px remove cross. `v2/Mark/comparison` (`mark-comparison.tsx`) says how a release compares, such as "better": a 12px up arrow and 12/600 words, 20 high, no fill. Plain is the look for a standing status beside a row button, such as In library on a search result: no fill and no padding, a 14px `foreground` check and `muted-foreground` words, built from the row tokens (`control-h-row`, `control-text-row`, `control-icon-row`) so it lines up with the button. A filled badge never takes button height, or it reads as a button; the one exception is `v2/Chip/release-state` (`chip-release-state.tsx`), 28 high because it stands where the row's Grab button was.
- **v2/Input/Search:** `muted` fill and no edge at rest, `control` fill with a 1.5px `input` edge plus the ring when focused. In a form (`v2/Field/labelled`) it becomes 36px, radius 12, `control` fill with an edge. Phone: 44px, full width. An empty field is `v2/Field/labelled/empty`: the placeholder in `subtle-foreground`. A field whose check failed is `v2/Field/labelled/error`: the input edge turns `destructive`, the help line is replaced by the error text in `destructive`, and the error wraps. On the dark sign-in ground it is `v2/Field/labelled/on-dark`: `card-on-dark` fill, `input-on-dark` edge, on-dark text, and `destructive-on-dark` error text with a 2px edge; the sign-in block uses it at the large size (44px, 16px text).
- **Select trigger:** 36px, radius 12, 1.5px `input` edge, an optional grey lead label before the value, the chevron at the right edge at any width; the open list is a dropdown menu. `v2/Select trigger/sm` is the same at 30px for filter bars.
- **Toggle group:** up to six segments, 30px each inside a 36px `muted` track with 3px padding; `popover` selected segment (white in light; in dark it sits a step above the track with a 1px lit top edge), radius 6, with a 1px edge and black 600 label, no shadow. The releases inset's quality filter is the same group at 32px with 28px segments (`size="inset"` in `toggle-group.tsx`). `v2/ToggleGroup/on-dark` (`DropdownMenuToggleGroup` in `dropdown-menu.tsx`) is the same geometry inside the player's dark menus: a white 8% track, labels 13/600 in `muted-foreground-on-dark`, the chosen segment `foreground-on-dark` with a `bar` label and no edge, the segments sharing the width; the keyboard's place is the white 8% highlight, or a 2px inner `bar` edge on the chosen one; disabled, 40%. Its choices are menu radio items, since a menu may hold only menu items. **Tabs:** `v2/Tabs trigger/active` has a black 600 label and count in `muted-foreground` over a 2px underline. `v2/TabsTrigger/large-icon` (`size="large"` on `TabsList`) is the Library's All / Movies / TV row: 48px, 18px label after a 20px icon (LayoutGrid, Clapperboard, Tv), 16 apart, the count in a `v2/Badge` (`muted` with `muted-foreground` numbers; on the active tab `primary` with `primary-foreground` numbers); its underline is black in light and lime `best` in dark. **Checkbox and radio:** 16px, `input` edge, black when on. **Switch** is for settings only; monitored is always `v2/Toggle/Bookmark`.
- **Option rows:** `v2/Option row` (`option-row.tsx`) is a radio or checkbox with a title and a line of explanation, radius 12, no edge; the choice shows in the control, never as a tint. `v2/Option row/bordered` (the `bordered` prop) is the same row as a card with its own edge, for a short set of standalone choices in a grid: site software, backup destination, Plex token, the setup wizard's optional parts. Radius 12, padding 14 16, `control` fill, 1px `border` edge; on, the edge turns 2px `foreground`, the second pixel an inset shadow so nothing moves. `v2/Option row/bordered/service` is the first-run pick of a media server on the dark ground: `card-on-dark` fill, white 12% edge, a 32px service logo in place of the radio and a chevron on the right; it opens the next step rather than recording a choice. `v2/Card/choice` is the larger radio card for decisions in a panel or dialog, also on `control`.

- **Sentence form (the add dialog):** the settings are read as one sentence. `v2/Select trigger/inline` is a choice inside it: slate fill, 1px `inline-control-border` edge, bold text, line height 1.3 and a 16px chevron; open or hover goes to the `-hover` pair, open adds a 1.5px `inline-control-foreground` edge. The Sonarr or Radarr logo and name inside it (`Badge variant="inline"`) has the same fill, a 24px logo, no edge, no chevron, 500 weight, and is never focusable. `v2/Badge/inline` (`Badge variant="inline-value"`) is a calculated value inside it (aired count, next air date, movies in a collection, expected date) in Barlow Semi Condensed 700 at 26px, line height 1.3, with tabular figures, in the same 38px pill with 12px padding. A required choice left empty is the same select in amber (`warning-soft` fill, 1.5px `warning` edge, `warning` text) with a plus in place of the chevron and a verb-first label ("Choose seasons"), plus an amber helper line under the sentence; the confirm button stays disabled. Text is 22px with chips 38px tall. The sentence sits in a rounded box (1.5px `input` edge, radius 16, padding 28 32, 14px between lines, as wide as its longest sentence up to the dialog width so the space either side of the text matches) so it reads as the one place to change the add; the amber helper line goes under the box. Wording: three short sentences, one fact each, one per line. 1 "[Sonarr] will add <title> to your library." 2 "Monitor [choice] using profile [profile]." (specific seasons: "Monitor [specific seasons]: [1, 2, 7] using profile [profile]."; no episodes or nothing: "Monitor [no episodes]." and no third line). 3 what the search covers: "[18] aired episodes will be included in the search."; nothing aired yet: "Nothing has aired yet. The first episode airs on (date)."; future episodes: "The next episode airs on (date)." when known. For a movie the monitor choices read "just the movie", "entire collection" and "nothing", and line 3 reads "Search starts once it's [available], expected on (date)." (date from the chosen availability: cinema date, or the earliest digital or physical date; dropped when unknown or past), "Search starts now." when already out, or "Search covers up to (3) movies once they're [available]." for a collection. `v2/Block/add-controls` lays out the dialog body: More options sits 28 below the box. Settings that don't read as a sentence sit under that 32-high `v2/Collapsible trigger` whose summary line lists their values, as `v2/Fact/row` rows 48 high with 180px labels, indented 24, with a select sized to its longest option (MUI Select rule: the trigger never changes width, the chevron sits at the right edge). A successful Confirm closes the dialog and shows a toast titled "Added <title> to your library" whose second line repeats line 3's fact ("Sonarr is searching 18 aired episodes.", "Sonarr will search once episodes air.", "Nothing is monitored.", "Radarr is searching now.", "Radarr will search once it's available, expected on 26 Mar 2027.", "Radarr is searching up to 3 movies."). The dialog opens with the remembered quality profile and root folder (the last successful add per service) preselected.

### Rule forms and tracker status

- **v2/Field/number** (`field-number.tsx`): a 72 by 36px number box with plain words before and after it, read as one sentence ("Not a hit and run below 10 % downloaded"). The value is in `font-data`; an empty box shows a hint in `subtle-foreground`. Either word can be left out. Seed-time size bands and the More section of a tracker's rule are built from it.
- **v2/Field/labelled optional** (`field-labelled-optional.tsx`): `v2/Field/labelled` for a field that may be left blank. The word Optional sits after the label in 12px `subtle-foreground`; help, error and the trailing action work as in `v2/Field/labelled`.
- **v2/Collapsible trigger/open**: the open state of `v2/Collapsible trigger` (`collapsible-trigger.tsx`); the chevron turns 90° to point down and the summary hides. No separate code component.
- **v2/Collapsible/content** (`collapsible-content.tsx`): holds what the trigger reveals, directly under it. 12px between children; padding 0 12 16 36 lines the content up with the trigger's title. Opens by height at `duration-size`, closes at `duration-fast`; instant under reduced motion.
- **v2/Callout/info** (`callout-info.tsx`): a fact to know, not a problem: `muted` fill, `muted-foreground` icon (info by default; the screen may swap the icon, such as a file icon for "comes from the env file"), radius 12, no side bar, optional outline button 16px under the words. Use `v2/Callout` for risk and warning.
- **v2/Status/service pill** (`status-service-pill.tsx`) and **v2/Row/service** (`row-service.tsx`): a service's state in the Settings list and editor. `v2/Status/service pill/failed` and `v2/Row/service/failed` are the failed state: `destructive` dot and words on a `destructive-soft` pill, reading "Failed", "Not Jellyfin" or "Failed: key refused".
- **Settings, Signed-in TVs** (`row-signed-in-tv.tsx`, `SignedInTvs.tsx`): the last group in the Settings list, under Appearance, with the count like Trackers. Each TV is a 56px row with no logo and no pill (it has no state to show): name 14/600, "Signed in 12 Oct 2026 · Last used today" in the data font, Sign out outline at row size. A help line under the rows says a TV stays signed in for 90 days after it was last used. Sign out asks first in a Dialog that names the TV and repeats its dates (Cancel outline, Sign out as the main action); after it the row leaves the list, with no toast. None signed in: the bordered EmptyState (Tv icon) with one sentence and no button, since signing in happens on the TV. Browsers are never listed. Last used is the expiry less 90 days, since the server moves the expiry out on each use (at most once a day).
- **v2/Status/rule pill** (`status-rule-pill.tsx`): a tracker's hit and run rule state, in the tracker row and the tracker editor. Same 26px shape as the service pill with no logo and no icon: Configured and Configured (env file) have a black dot on `muted`; No rule has an amber dot and amber text on `warning-soft`, because that tracker's torrents keep seeding. The same amber look marks an account that answers but can't share its stats ("No account stats").

### Tables and rows

`v2/Table` is white with a 1px edge and radius 12. Every named row (release, episode, season, download, health problem and the rest) is an instance of `v2/Table/Row`, so states work the same everywhere: hover `surface-hover`, pressed `surface-pressed`, selected `selected` tint plus a 3px black bar on the left edge, risk a red bar, warning an amber bar, best a `best-soft` tint, focus a 2px inner black edge.

- **Columns and edges:** every table is 1360 wide with 16 side padding and 16 between columns. Shared edges: Air date 712 (104; Tracker takes this edge on a table with no date), Status 832 (176), Quality 1024 (104), Size 1144 (72, right-aligned), Actions 1232 (112, right-aligned). Seasons table: chevron 16 (20), bookmark 52 (28), number 96 (40), title 152 to 696. Version rows under an open episode start at x 152 and keep every shared edge. A table's own columns go between its first column and Tracker. Below 1024px a table keeps its 1360 width and scrolls sideways in its own focusable region, named like the table. A self-contained band inside it (the import panel) stays pinned to the visible box at that box's width while the rows scroll under it; an open episode's details keep the shared edges and scroll with the rows.
- **Headers:** 32 high, white, 11/600 capitals (700 in the releases inset) in `subtle-foreground`, 0.5 tracking, 1px border line under. Seasons table: a season header at the top and an episode header directly under each open season. MONITOR right-aligned in a 64 cell over the chevron and bookmark columns. Header cells are `v2/Table/Cell/header` instances; set only content, width and justifyContent on them.
- **Row heights:** season 48. Episode, version, release and download 40. Header 32, the versions header under an open episode included. The expanded element is that header plus its version rows, with no padding. A download's band hugs its lines (32, or 50 with a message and buttons). Every height includes the row's 1px line.
- **Lines:** every row ends with a 1px line in `input` grey (#8C8C85), whatever its tint, inset by depth: season rows x 16 to 1344, episode rows x 96 to 1344, version rows and the versions header x 152 to 1344. Flat tables x 16 to 1344. The last row of a group takes the line of the row that follows it: set the line's left padding to 80 (episode line) on the last version row before an episode, and to 0 (season line) on the last episode, or last version, before a season. A table's last row has none; the table edge closes it.
- **Tints:** white rows. Season rows: `accent`, full width. The open episode row: `accent` from x 96 to 1344 only (Open tint); the gutter stays white. The expanded element and its version rows: white. Selected: `selected` tint with the 3px black bar. Hover: `surface-hover`, `surface-pressed` on an accent row. Best release: `best-soft`. Download band: `muted`. One tint per row.
- **Precedence:** tint, first match wins: selected, hover, the row's own tint (accent or best-soft), white. Bar, first match wins: black for selected, red, amber; while a row is selected its red or amber stays in the chip. The line at the bottom of a row never changes.
- **Bars:** 3px at the left edge, at most one per row: black for selected, red when the row's chip is red, amber when it is amber, season rows included. No tint with a bar. Open has no bar.
- **Status chip:** one `v2/Badge` per row, in Status. Live: `muted` fill, black words, download circle on. A fact worth noticing: `muted` fill, grey words. The row's normal state: no fill, grey words. Amber (`warning-soft`): missing, below cutoff. Red (`destructive-soft`): import blocked, failed, stalled, Sonarr or Radarr warning, rTorrent error, gave up, hit and run risk, tracker cooldown. No lime on a status chip except the Best release. Sentence case, at most one detail after " · ", percent rounded down. Seeding reads "Seeding" until the time-left wording is approved.
- **Opening an episode:** only an episode with a file opens. The ••• at the row's right end (today's Details button) opens a menu whose first item is View files, Hide files while open; Esc closes. Without a file the item is absent and nothing opens. No chevron on episode rows. Open: the row's `accent` tint runs x 96 to 1344; under it, white and with no card, a versions header and the version rows start at x 152, each ending with its line from x 152; history follows below them at the same inset. The app differs here on the owner's call (13 Oct 2026): the Details button stays, opens for every episode, and keeps the overview, still and Details facts above the versions table.
- **Actions:** main row action (Grab, Add): `action` fill, `action-foreground` words, 28 high. Secondary: outline with a 1px `border` edge. Delete and Remove from downloads: outline destructive. Row icons 14 px `muted-foreground` in 28 px buttons, 2 apart. A tracker cooldown turns Grab off.
- **Motion:** the expanded element opens with a height change at `duration-size`, ease-out, and closes at `duration-fast`, ease-in (as in `EpisodeRows.tsx`). A status change crossfades the chip's colours at `duration-base`; the words swap at once. The download circle follows `v2/Status/download circle`: queued blinks, downloading fills clockwise, importing turns, paused holds.
- **Reduced motion:** reuse the circle spec: queued holds solid, downloading jumps to the new percent, importing and searching hold with the gap at the top, paused never moves. The chip's colour crossfade stays; the expanded element opens and closes without the height change.

### Releases

- **Releases inset:** `v2/Row/episode-releases` (`row-episode-releases.tsx`) opens under an episode row from the list icon in its actions, drawn pressed while open; the icon again or Esc closes it. On the movie page it opens under the tracked version row. White, no card, no padding; the open row above takes its open tint; the last row's `input`-grey line closes it. Content starts 10 in from the inset's edge (162, or 26 on the movie page); the lines and the tint start at the edge. Opening (releases.pen motion screen "Releases inset opens under episode", ifAlv): the list icon in the episode row turns pressed at once and the open tint appears. The inset's height grows from 0 to 452 over `duration-base` (160 ms), ease-out, and the rows below move down with it; it closes at `duration-fast`, ease-in. The inset's own rows do not move inside it. Reduced motion: no height animation; the inset appears at full height at once and closes at once.
- **Height and scroll:** the filter row, the 32 header and the pinned Yours row stay put. Under them a 340 scroll area holds eight 40 rows and 20 px of a ninth, with a 6 px `input`-grey scrollbar in the 16 px right gutter. 452 high with a file, 412 without; a shorter list takes its own height.
- **Filter row:** first in the inset, under the numbering notice when there is one: 40 high, the quality toggle group (32 track, 28 items) from x 162 with Refresh beside it (outline with a 1px `border` edge, 28 high, refresh icon; the spinner replaces the icon while searching or refreshing). Counts leave out the Yours row. Left out in the empty and failed states.
- **Columns:** each release is a `v2/Row/release` (`row-release.tsx`). Episode page, inset at x 152: Release 152 (384) · Audio · HDR 552 (144) · Seeders 712 (64, right-aligned) · Tracker 792 (104) · Fit 912 (96) · Quality 1024 (104) · Size 1144 (72, right-aligned) · last column 1232 (112, right-aligned, blank header). Quality, Size and the last column keep the shared edges. Movie page: the list starts at x 16 and Release is 520. No Hit and run column: the tracker tells the rule. A freeleech release shows `v2/Mark/freeleech` (`mark-freeleech.tsx`, a 12 px `foreground` percent icon) 6 px after the tracker name; a proper shows `v2/Mark/proper` (`mark-proper.tsx`, a 12 px `muted-foreground` wrench) after the quality.
- **Release names:** `v2/Cell/release-name` shows the name in full where it fits. Otherwise cut in the middle with …: the start keeps the series and SxxExx (a movie keeps its title and year), the end keeps the group in 700 `foreground`. The group and the episode number are never cut. Dotted name in `muted-foreground`. A 14 px history mark, at least 6 px from the name, (`v2/Mark/history`, `mark-history.tsx`) at the cell's right edge: failed before, blocklisted, or grabbed before; the worse one shows.
- **Tags:** Audio · HDR holds one outlined `v2/Tag/format` (`tag-format.tsx`) per format, audio first then picture: DDP 5.1, DV, HDR10. 16 high, radius 4, `input`-grey edge, data 12/600 in `muted-foreground`, 4 apart, left-aligned, never wrapping.
- **Seeders:** the number alone: 0 in `destructive`, under 10 in `warning`, both 600; ? when the tracker does not say; blank on the Yours row. No box or chip. Leechers in the tooltip.
- **Fit:** 96 wide, one 36 by 20 `v2/Chip/fit` (`chip-fit.tsx`) at the cell's left edge so the scores line up. Zero or more: outlined, `input`-grey edge, data 13/500 `muted-foreground`. Negative: `warning-soft` with `warning` words. Best: the lime chip with its score, or a star when no scores exist; the only lime in the list. Rejected: the 16 px monitor-x in `destructive` on `destructive-soft`, the row dimmed to `subtle-foreground`, the reasons in the tooltip; on a rejected row the group drops to 500 and the resolution to 400. No reason chip anywhere.
- **Last column:** the user's relationship to the release, one thing at a time. Grab in `action`, 28 high, or an outline Grab on a rejected row. After a grab, `v2/Chip/release-state` (`chip-release-state.tsx`), a 28 high chip with 11/600 words: Grabbed (orange circle, `#E06A10` ring and solid fill), the percent alone while downloading (18%, green circle filling, `#2F8A1F` ring with a clockwise fill), Stalled (light red, `#E5534B`), Importing (purple, `#7A3FD1` ring with a gap), Import blocked (dark red, `#A3150F` solid). Yours, black with white words, on the owned file. Red states on `destructive-soft` with red words. The words swap at once; the colour crossfades. The five circle colours are the `status-queued`, `status-downloading`, `status-stalled`, `status-importing` and `status-blocked` tokens; `v2/Status/download circle` is `status-download-circle.tsx`.
- **Size:** the number in `foreground`, the unit in `subtle-foreground`, right-aligned.
- **Cooldown:** a red Cooldown chip in the last column in place of Grab, with the red 3 px bar at the table's left edge. The only bar in this table.
- **Tints:** Best's `best-soft` runs from the inset's edge to 1344, the extent of its line. The Yours row is white. One tint per row.
- **Hidden releases:** releases Sonarr matched to another episode (`episodeRequested` false) are never listed. When nothing matches, the inset shows the empty state: "No release for this episode", then "3 results were for other episodes", and Search again. No filter row and no header.
- **Numbering notice:** when the episode's scene numbers differ from its own, a `v2/Line/inset-notice` (`line-inset-notice.tsx`) sits above the filter row: "Trackers number this episode S02E07." Notices inside the releases inset are never callouts. Every one (search failed, earlier results, results out of date, tracker numbering notice) is one 40 px line spanning the inset's width (x 152 to 1344 under an episode, 16 to 1344 on the movie page), fill `warning-soft`, no radius, no card, the message in 13 px `foreground` words at the 10 px gap, and the call to action as a 28-high outline button at the right edge, with no white fill and a 1px `input` edge ("Try again" on failed, "Refresh" on earlier results and out of date, none on the numbering notice), ending with the usual 1 px line like a row.
- **Searching and errors:** searching: Refresh spins with "Searching every indexer. This takes about 20 seconds." beside it, and four placeholder rows sit under the header (release blocks of varied width, a second audio block on every other row), so the inset is about 232 high while searching. When results arrive, the first four rows fade in over the placeholders (about 120 ms, ease-out, no movement), then the inset grows to its full 452 with the remaining rows fading in as the space opens, including rows inside the scroll area; the header and the pinned Yours row stay put. Reduced motion: no fade and no height animation, the listed state appears at once. Sonarr not answering: the inset notice line with Try again. The failed state is that notice line alone, with no filter row, no header and no rows. When earlier results exist the list stays and the notice line under the filter row says these are the earlier results, with Refresh. Results too old: the same notice line asks for a refresh, with Refresh.
- **Grab dialog:** main button in `action` with `action-foreground` words. Counts as (`v2/Dialog/counts-as`, `dialog-counts-as.tsx`): a tertiary collapsible under the choice cards, closed by default with the current value beside it; open, the season in plain words and one inline select for one episode. No quality choice. Opening (releases.pen motion screen "Grab dialog open", HEg3R): the scrim and the dialog fade in, `duration-base` ease-out; on confirm the dialog closes and the last column changes to the Grabbed chip, crossfade at `duration-base`. Reduced motion: no fade; the scrim and the dialog appear at once.

### Library, search and calendar

- **Poster card:** 210 by 315 on every management page (Library, Discover rows and grids, title page), radius 12, 1px inner edge, title 14/600 (rank 14/600 in `subtle-foreground` before it), the calendar date tab radius 12, and a 130px overview panel on hover. Hover darkens the poster 8%, pressed 16%; selected adds a 2px black edge and a 700 title. Downloading shows a 4px lime strip on the poster's bottom edge; just imported shows it full width plus a black chip with a lime check.
- **Watch marks on the poster card** (approved 27 Oct 2026; `watched`, `watchMark`, `action` and `statusOnTop` in `library-poster-card.tsx`):
  - One bar slot, 8 in from the poster's sides and bottom, shows only the blue watch bar (6 high, `watch-bar` on a white 30% track) when a title was stopped partway; otherwise it is hidden.
  - Top right, 8 from the top and right edges: a 36px frosted circle with a 21px white tick when everything available is watched, or a show's number of unwatched episodes (data 14/600, just the number). Both sit on `poster-mark` with a white 15% inner edge. While the watch bar shows, the corner stays empty.
  - The Play or Resume button is a glow-blue `v2/Button` (36 high, play icon; "Resume", or "Play S2 E4" for the next episode) at the poster's left, 12 in, always at the same height just above the bar slot. It shows on hover or keyboard focus and plays only on an explicit click; a click anywhere else on the card opens the title page. On Continue Watching it always shows. Loading swaps the play icon for a spinner and keeps the words and width; while its menu is open it keeps the pressed fill. Keyboard focus draws the `focus-on-dark` ring 3px outside it (`v2/Focus ring/on dark`).
  - A status badge at the bottom left (such as Missing) sits 8 from the bottom, or 24 when the watch bar shows, so it clears the bar. While the Play or Resume button shows it hides, so on Continue Watching it never shows.
  - Downloading on Library shows only a "Downloading 64%" badge (lime `best` fill, black dot and words) on the top row, 8 in from the left and level with the tick or number, and no progress strip on the poster.
  - The other card-button states are future work (AA-368). There are no hover actions such as Mark as played or Remove from Continue Watching.
- **Watch tile:** `v2/WatchTile` (`watch-tile.tsx`) is a Home tile: a 168 by 252 poster (120 by 180 below 1024px), radius 12, 1px inner edge at `foreground` 10%, a muted block when there is no poster. A Continue watching tile adds the poster card's watch bar and an always-on status line (data 14/600, "S2 E5 · 31 min left"). The title line under it keeps its two-line height and shows only on hover or keyboard focus, so nothing moves; with no poster it shows at rest, as the tile's only label. Hover darkens the poster 8%, the muted block included, and firms its edge to 35%; focus draws a 2px ring 3px outside the poster only. Opacity and brightness change over `duration-fast`. No Play, no scale.
- **Profile fit:** `v2/Cell/profile-fit` (`cell-profile-fit.tsx`) is a quality profile score in a cell: a 14px check and the score, data 14 in `muted-foreground`, no box.
- **Previous and next:** `v2/Link prev-next` (`link-prev-next.tsx`): two ghost buttons, 36 high, 600 words and 16px chevrons in `muted-foreground`, 6 between chevron and words.
- **Search result:** 84px row with a 40 by 60 poster, title and year, one meta line, one overview line, and either "In library" as a plain badge (check and words, no box) with the file count (fixed 80px column) or a row-size outline Add button, both 28px.
- **Calendar:** entries are `muted` tiles, radius 12, no edge, with a 3px marker (amber missing, red gave up) and a black progress bar while downloading. Today's date sits in a black circle. Month cells are 188 by 132 with up to three entries and "+2 more". Week view has a 2px black now line with an 8px dot. The calendar is view-only; entries open the title.

### Player and playing

From `player.pen` v96V7 and `title.pen` CaPVj (approved 27 Oct 2026). Redrawn in the Figma library on 28 Oct 2026.

- **v2/Player/Stage** (`player-stage.tsx`): the player filling the window, drawn at 1280 by 720. Top bar 24 in and 20 down: an on-dark Back, the title 16/700 over a 13 line, and the format line (12/500, HDR and Dolby Vision only) at the right. Controls 24 in, 49 up: the timeline (time 14/500 data, a 4 high line in `input-on-dark` with the played part in `foreground-on-dark`, what has loaded ahead in white 45%, a 14px white dot, 3px black gaps at chapter starts, 2px `mark-on-video` lines above for the intro and credits) and the buttons row (Previous, Back 10 s, Play or Pause, Forward 30 s, Next, Volume, as in Plex; Previous and Next only with a play queue; Subtitles, Audio and Quality labelled with the current choice). Back 10 s, Play and Forward 30 s are 24px icons in 44 by 36 buttons; every other button keeps the 20px icon and the row stays 36 high. The skip icons are `v2/Icon/SkipBack10` and `v2/Icon/SkipForward30` (`icon-skip.tsx`, approved 14 Nov 2026 from the player screens file's 15:2770): lucide rotate-ccw and rotate-cw at 2px with "10" or "30" inside in data 9/700, in the icon's colour. Black scrims fade in 160 high from the top and 280 from the bottom. Hidden controls leave only the picture; opening and buffering dim the picture (55%, 35%) under a 40px spinner. The opening screen shows the moment Play is clicked, with the spinner alone (its line is for screen readers only) and "Establishing connection…" under it after 8 s without a first frame; buffering keeps one or two lines. Before the first frame the picture is the title's backdrop, or plain black without one.
- **v2/Button/on-dark** (`variant="on-dark"`): no fill or edge, `foreground-on-dark` 20px icon and 14/600 label, 10 padding; white 12% on hover and while its menu is open. `outline-on-dark` adds a 1.5px `input-on-dark` edge (Close player, Back to library). `on-video` is Skip intro and Skip credits: 44 high, `surface-on-video` fill, the same edge, a 16px icon and the S key, 24 in from the bottom right.
- **Dark menus** (`DropdownMenuContent onDark`, rows from `v2/DropdownMenu/Item/on-dark`): `bar` fill, 1px `border-on-video` edge, radius 12, a deeper black shadow, 12/600 group labels in `bar-muted-foreground`, rows in `bar-foreground` highlighting white 8%, the chosen row ticked. Each opens above its button, right edges aligned; Timing and Load ahead open a second menu to the left. The last row may be the Saved to Plex line (`line-saved-to-plex.tsx`: the gold Plex mark and a 12px sentence) or a muted note. In Audio and Subtitles the track list stops at 400 (twelve rows and half of the next) and scrolls on its own, with an 8px `input-on-dark` thumb in a 14px gutter as in Plex Web's menus; the rows under it stay put, a short window shrinks only the list, and the menu opens with the ticked track centred in the list.
- **Subtitle text size** (Subtitles menu, from the player file's 5:251, approved 28 Oct 2026): under Timing, a "Text size" group holding the on-dark toggle group with Plex's five sizes, Tiny, Small, Normal, Large and Huge (mpv's sub-scale 0.5, 0.75, 1, 1.25, 2); a click changes the subtitle at once and the menu stays open. The menu is 320 wide to fit five. Greyed with subtitles Off, and with a picture subtitle (PGS, VobSub), which also gets the note "Picture subtitles have a fixed size." A desktop app setting, kept for every file, never saved to Plex.
- **Volume** (`volume-popover.tsx`, from the player file's 7:717, approved 28 Oct 2026): pointing at the Volume button or focusing it opens `v2/VolumePopover/vertical` 10 above it, centred: 52 wide on the dark menu surface, the level in data 14/600 ("62 %") over `v2/Slider/on-dark`, a 120 high upright slider (4 wide `input-on-dark` track, `foreground-on-dark` level, 14px white thumb, 5 % steps). It stays while the pointer crosses the gap and closes 300 ms after it leaves. The wheel and Up and Down move it 5 %. A click on the speaker mutes; muted, the speaker is crossed out (`VolumeX`), the readout says "Muted" in 12/600 `muted-foreground-on-dark` and the level and thumb turn `muted-foreground-on-dark` at the level it returns to.
- **Subtitle timing** (`stepper-subtitle-timing.tsx`): minus and plus on white 8%, the offset in data 20/600 with "later than the voice" or "earlier than the voice" under it, 0.1 s a press.
- **Scrubbing** (`player-scrub-preview.tsx`): Plex's preview picture 256 by 144 with a 2px light edge, radius 6, the time in data 16/600 and the chapter name, 20 above the line, centred on a 2px white hover line.
- **Next tooltip** (`tooltip-next.tsx`): on Previous and Next, the item's 96 by 54 still, "Next · S1 E5" 12/600 muted and the title 14/600, on the dark menu surface.
- **Error block** (`player-error.tsx`): over the picture dimmed 70%, a 36px `destructive-on-dark` icon, 22/700 title, a sentence, one data line (what was tried, or the next try), then a default Button and an outline-on-dark Close player.
- **v2/Player/Up next** (`player-up-next.tsx`): 800 wide on black. "Next episode" 28/700 with "Starts in 8s" and a white bar that empties; the next item's 352 by 198 still, show 20/700, episode 16/500, runtime and a two-line summary; Play now (focused, white ring) and an outline Back to library; key hints in white 40%. While the next episode is still downloading: no countdown, the four steps (download with a lime bar, importing, the two Plex steps), the note and Stop waiting.
- **Mini player** (`player-mini.tsx`): 400 by 225 inside the window, bottom right above the downloads bar, radius 12, the float shadow. With the pointer over it: a scrim, mute (the speaker, crossed out while muted; no slider) at the top left, back to full size and close at the top right, a 56px play or pause circle in the middle, title and time at the foot over a 3px progress line.
- **v2/Still/episode** (`still-episode.tsx`): 72 by 40, radius 4, at the start of every 56px episode row. Placeholder (`muted`, 1px `border` inside) without an image; grey and faded with no file; faded with a 4px lime strip while downloading; a 6px `watch-bar` on a black 60% track when stopped partway; 60% with a 16px `surface-on-video` tick when played. Only a still with a file is a button: a 40% black scrim and a 24px white play circle on hover and focus, glow-blue at rest on the next episode to watch, and a 2px inner `ring` on focus.
- **Header Play line** (`HeaderPlayLine` in `header-title.tsx`, the `play` slot): under the badges, a large default Play or Resume ("Resume S2 E4") and two lines: what it plays 14/600 ("Stopped at 21:00 · S2 E4 · Woe's Hollow") over data 14 `muted-foreground` ("31 min left of 52 min"). A title with nothing downloaded has no Play line.
- **Resume menu** (`menu-resume.tsx`): from the header's Resume, a still, or the poster card's Resume when there is a saved position. Start (Resume from 21:00, Play from the start), then Version when there are two or more, the default ticked.
- **Settings, Playback** (`settings-playback.tsx`): only in the desktop app. Load ahead as a toggle group (30 s to 10 min), the same value as the player's gear menu, with a line on what it costs. Drawn only in the 14 Oct exploration `player.pen` U9Z5wS; `settings.pen` has no Playback page yet.

### Watch screens

The playback-first show and film screens (`src/client/watch/`, at `/watch/show/:id` and `/watch/movie/:id`) sit beside the management title pages and never replace them. Figma: the web screens file, "Watch pages".

- **Always dark on web:** the screen turns the page dark while it is open, whatever Appearance says, and puts the saved choice back on leaving (`forceDarkTheme` in `src/client/lib/theme.ts`). The desktop window's own appearance is left alone.
- **Hero** (`watch-hero.tsx`): the 16:9 picture pinned right at 70% of the width under two straight fades to the page colour, no colour wash. The title's lettering, fitted in 480 by 96 bottom left, falls back to the plain title at 36/800. Under it in a 540px column: the line under the title (22/600: the episode's code and name, or the season name and year), the ratings line, a film's facts line (13 `muted-foreground`), a two-line summary, then the buttons: the glow-blue Play or Resume with the time left, Play from start only when resuming, and Mark watched. On a show the words and buttons follow the hovered or focused episode and stay on the last one; the picture belongs to the season and changes only when the season does.
- **Picture change:** while the new picture loads the old one dims to 55%; once loaded, the new one fades in over 600ms from 1.03 scale and then replaces the old. A picture already loaded replaces it at once. Under reduced motion the fade takes `duration-fast` with no scale.
- **Ratings line** (`watch-ratings.tsx`): each score after its rating site's own logo, 24px apart, numbers in data 20/600. A site with no logo file is left out.
- **Season names** (`watch-season-tab.tsx`): a tab row under the buttons, always shown, "Season 1" included for a one-season show, Specials last. Choosing one scrolls the episode row to that season's first episode.
- **Episode row** (`watch-episode-card.tsx`): one row through every season, 256px cards 12px apart, a line between seasons. Watched shows the episode's still and a tick; partly watched its still and the blue watch bar; unwatched a piece of the show's fan art in place of its still, with its summary behind "Show description". Not on disk is dimmed, and Manage on hover or focus opens the management page. Not aired is dimmed, takes no focus and carries a banner with the air date. The next episode carries "Up next". Left and Right move along the row.
- **Below the hero:** About (the title's summary and a facts line), Cast (`watch-cast.tsx`: 80px round photos, an empty portrait without one), and an outline "Manage" link to the title's management page.
- **Plain browser:** Play opens the episode or film in Plex Web in a new tab.

### Chrome and floating things

- **App bar:** 64px (stacked below 1536px, see Phone), `card` at 70% over a 24px background blur on every page so what scrolls under it shows through, line under, 40px side padding. Nav items are 40px, radius 12, 500 labels in `muted-foreground`, with a count pill (red on `destructive-soft` for problems); the active item gets the `selected` fill and a black 600 label. In the desktop app the bar drags the window and its left padding is 80px, clear of the macOS window buttons. The logo is `design/app-logo/small-on-light.png`, or `small-on-dark.png` in dark. Service status lives behind Health, whose count turns red when a service fails. The bar has no Home item: the Watch button (`v2/WatchButton`, `watch-button.tsx`, the default 36px button with the play icon) sits first in the navigation, 24px after the search field and 24px before the first nav item, and opens Home. On Home it is lit: `live` fill with `best-foreground` words and icon, kept on hover and pressed. Before setup is done the bar is `v2/AppBar/Desktop/setup`: the product name only, no search or navigation, and a ghost "Sign out" button on the right.
- **Downloads bar:** black with white text; lime is allowed there for the arrow and progress fills because it sits on black. Idle reads "Nothing downloading". A stalled item shows a red dot and words.
- **Floating:** menus (`popover`, 248px, 32px items, sentence-case group headings), tooltips (`bar`, after 400ms), toasts (`bar`, 400px, bottom left above the downloads bar, Undo with the Z key), dialogs and the selection bar (`bar`, 56px, 16px above the downloads bar) take the shadow. Inside menus and lists the highlight is the focus cue, with no ring.
- **Sign-in:** a dark `#07080b` ground with the planet drawn behind and no app bar, a 400px block fixed 120px from the left and bottom edges on desktop (24px sides and 83px from the bottom on a phone) holding the product name and the brand button for the chosen media server: Plex-orange `plex` "Log in with Plex" with Plex's black chevron (`v2/Sign-in/block`), or Jellyfin-blue `jellyfin` "Log in with Jellyfin" with the black Jellyfin mark (`v2/Sign-in/block/jellyfin`). Text on the ground uses `foreground-on-dark` and `muted-foreground-on-dark`. While Jellyfin Quick Connect waits for approval the block's body is `v2/Sign-in/quick-connect code` (`sign-in-quick-connect-code.tsx`): an instruction line, six digits in two groups of three (Barlow Semi Condensed 64/600, 6px tracking) and the expiry; the username and password fallback is the on-dark field at the large size. One line under the button only after a failed attempt, an expired session, or when sign-in is not configured. The first-run page (no owner yet) uses the same ground, planet and column, with the Plex-orange and Jellyfin-blue buttons and `destructive-on-dark` error lines.

### Where a decision opens

The kind of decision sets the scale of the place it opens in. Three tiers:

1. **In the table**, for choices that open from a row and need the rows in view: a tinted `muted` band under the row, 13px text, choices as a 28px toggle group or 32px option rows, and a 28px button on the row's actions line named for the outcome. No 40 or 48px control and no card surface inside a table. Grab choice, remove from downloads, inline status, history details, the releases inset (`v2/Row/episode-releases`).
2. **Page panel** (`v2/Panel/inline`), for work under a page header or hero or with its own rows: 1px edge, no shadow, a 36px Close, one 44px main action. Import by hand, change monitoring.
3. **Dialog** (`v2/Dialog` over `v2/Scrim`, 560px), for destructive or lossy confirmations: delete a file, version or title; replace the current file; discard unsaved edits; remove from downloads; grab on a title you already own. One wider exception: adding a title opens an 800px dialog (`dialog-add`, 36px padding) from the "Add to library" button in the title header. Its title is 36px with the title's name in 800 weight ("Add **The Studio**"), its body is the sentence form, and its footer is a borderless Cancel and a glow-blue "Confirm selection".

### Errors, empty and loading

- A row error is an inline status line (`v2/Status/inline`: icon plus words for sent, failed or busy) in a `muted` band under the row.
- A table error is a one-line `v2/Callout` above the table. Callouts come in risk, warning and info looks, radius 12, no side bar.
- Empty: a centred 360px block, one plain sentence and at most one next step.
- Loading: skeleton rows shaped like the row family they replace (40px row, 56px two-line row, poster card, search result, calendar entry).
- Unsaved edits: an amber pencil and "Unsaved edits" in the footer beside a Discard edits outline button; the main action stays the 44px button.

### Focus

Every focused control gets a 2px `ring` outline with a 2px gap in the page colour (Tailwind `outline-2 outline-offset-2`). The ring is black on white (18.9:1) and off-white on the dark page (16.5:1), so it reads beside black, red and lime fills alike. On black bars it is `focus-on-dark`; on a poster it is `focus-on-dark` 3px outside the control; rows use the 2px inner edge. Spinners and skeleton shimmer stay still under reduced motion (see Motion).

### TV app

The Google TV app (`android-tv/`) builds its shared pieces in `android-tv/app/src/main/java/io/github/aahh/mediamanager2/tv/ui/components/`, one file per family, each headed with its `v2/TV/Family/Variant` (or `tv/Family/Variant`) name and the node in the Figma screens file (`LOntH5HQXfvTnfapJoyoqZ`, FINAL). Frames are 960 × 540 at one px per dp. Dark only, on `androidx.tv:tv-material` 1.1.0 (Card, Text, Icon) and Compose foundation, never phone Material 3. Colours come from `Tokens`; text is Schibsted Grotesk, and counts and percentages are Barlow Semi Condensed 600.

- **Focus:** never shifts layout. A control grows from its centre through a graphics layer (cards and buttons 1.1×, list rows 1.05×) over the gap, and its neighbours and titles stay put. Cards and filled buttons add a 3dp `ring` drawn just outside their edge. Rows, menu items and tabs take the off-white `foreground-on-dark` (or `foreground`) fill with dark words instead, and do not grow. The side menu's items are the exception: a 3dp `focus-on-dark` outline inside their edge, with no fill change. Every focus change is 150 ms on the ease-out curve below.
- **Button** (`v2/TV/Button`): 40 high pill, 16 in (12 before an icon), icon gap 6. Filled is `action` at 80%, full when focused; Outline is a 1.5dp `input` 40% edge that turns a 3dp `focus-on-dark` edge. Disabled is 40% and skipped by focus. A busy button keeps focus and says so in its label ("Logging out…"). An Outline button that destroys something (Log out) has a `destructive-on-dark` label.
- **Side menu** (`v2/TV/SideMenu`, T04): nine pill items 40 high (radius 20, a 24dp icon 16 in, the label 12 after it) in a column 36 from the left edge. Top to bottom: Search, Discover; under the label "Watch": Home, Films, TV, Calendar; under "Manage": Library, Downloads, Settings. Items sit 8 apart and groups 39 apart, with no dividers; the labels are 12/18 at weight 500 in `muted-foreground`. At rest, on every main page, it is the icons alone, 56 wide. Open, items are 160 wide and the two labels show. It opens over the page, which never moves or resizes, with no panel behind it: one horizontal gradient of `background` covers the screen (98% at the left edge, 96% at 14% of the width, 90% at 23%, 60% at 46%, 40% at the right edge). Left from a row's first item and holding Left open it, always with focus on Home; it never takes focus by itself. Right or one press of Back closes it and returns focus to the item the user left; Back never opens it. Holding Back goes to Home from any page but the player. The current page's item has the off-white `foreground-on-dark` fill with a dark icon and words. Focus is a 3dp `focus-on-dark` outline inside the item's edge, with no fill change and no growth; on the current page's item the fill shrinks to 5 inside the outline. The Downloads icon is a 28dp ring 4.2 thick with flat ends: an arc in `live` fills clockwise from the top with overall download progress, over a track of `foreground` at 18%, around a download arrow; while any download is stalled or import blocked the arc is `status-stalled` and the arrow becomes "!". On the current page's off-white item the ring is drawn in ink: the arc and arrow in `background`, a stalled arc in the light theme's `destructive` (#CC1F17) with a `background` "!". The Calendar icon is a 24 by 26 date tile, radius 5, showing today's day of the month under a 6-high band.
- **Poster card** (`v2/TV/Card`): tv-material Card, radius 12, `muted` behind the art, 127 wide in rows. Overlays: the downloading tag top left, the played mark or unwatched count top right, the watch bar 8 in along the bottom. The title and facts line sit 12 under the card and never move. Holding OK opens the action list. On Home every card, Plex list cards included, is 112 wide with nothing under it: a title's name is printed on its poster, and a list card is its collage cropped to the poster shape; the overlays stay. Rows elsewhere are unchanged. The Films and TV grids use the 127-wide card with nothing under it. A title with no poster, or one whose poster fails to load, shows its name on the card instead: 16/500 `muted-foreground`, centred, 10 in, up to four lines.
- **Card action list** (T03a C1): a panel 16 beside the held card (left of it when there is no room) over a 50% dim. Rows are Mark as watched or unwatched, Monitor or Stop monitoring, and Remove from Continue watching. While one runs, every row and Back is blocked and the running row's label ends in "…"; success closes the list, a failure stays open with one plain line in `destructive`.
- **Player** (`tv/Player`): 48dp round icon buttons and 40-high track buttons, which grow 1.1× on a `surface-pressed-on-video` fill with the ring. The timeline is an `input-on-dark` track with loaded (white 45%) and played (`foreground-on-dark`) spans, 3dp chapter gaps, an intro mark and a 14dp dot. The menu panel is 280 wide on `bar`, radius 16, with radio or check rows 40 high that take the off-white fill when focused.
- **Dialog** (`v2/TV/Dialog`): 528 wide on `popover`, radius 16, 24 in, the heading block 24 above a row of buttons 12 apart, over a black 38% dim. It is a Compose `Dialog`; the caller puts focus on the button the frame names.
- **Settings** (`tv/Settings/Row`, T03d B): the title 28/700 at x 120, y 27, then one list in four groups: Playback, Account, App, Help. A group label is 12/600 capitals in `muted-foreground`, 16 in. Rows are 480 × 40, radius 8, 4 apart, the label 15/500 on the left and the current value 13/400 in `muted-foreground` on the right, both 16 in. A focused row takes the `foreground` fill with a `background` label and a `faint-foreground` value and does not grow; the row whose window or dialog is open takes the `bar` fill. Log out's label is `destructive-on-dark`. The page opens with focus on Subtitle size. A playback row opens the player's menu panel at the bottom right (48 from the right, 27 from the bottom, no dim) with focus on the current choice; OK saves the choice on the TV and closes it. Log out asks in the Dialog with Cancel focused. Get logs reads "Sending…" in its row, then opens a 320-wide panel 24 from the right with the reference and Done, or "Logs not sent" with Try again and Close. App details is a sub-page under the same menu item: four fact lines (labels 13/600 in `muted-foreground` at x 136, values 15/400 at x 280, 36 apart) and one row, Check for updates.
- **Content block** (`v2/TV/ContentBlock`): Page (40/700 title, 15 facts line at 60%, overview at 80%) and Dialog (28/700 title, 16 sentence). The 484-wide overline, 36/700 title and two-line summary block is on no page now: Home uses the Hero words and Discover its own words (below).
- **Hero words** (`v2/TV/Hero words`): 340 × 148 at x 120, y 40 on Home. A 300 × 64 box holds the title's logo, fitted to its bottom left, or the plain title at 36/700 in up to two lines, anchored to the box's bottom so a second line grows upward out of it. The facts line sits 12 under the box, 15/20 `muted-foreground`, one line, always 20 high; the summary 8 under that, 15/22 `foreground` at 80%, two lines, or empty space. The plain title is always the accessibility label. The logo box stays empty until the logo is known; the plain title shows only for a title with no logo or one whose logo fails to load.
- **Tabs** (`v2/TV/Tabs`): 32 high pills 4 apart. The selected tab is 600 `foreground` with a 3dp bar under its label; the bar's space is kept on every tab so nothing shifts.
- **Text field** (`v2/TV/TextField`): a `BasicTextField`, label 6 above a 48-high box, radius 12, 1.5dp `input` edge that turns a 3dp white edge when focused; the supporting line turns `destructive` on an error. It does not grow.
- **List item** (`v2/TV/ListItem`): the three-line release row, 80 high, radius 8.
- **Episode row** (`tv/Browse/EpisodeRow`): 76 high, radius 12, a 100 × 56 still, title and air line with a 120-wide watch bar, the status (Missing in `warning`, Downloading with an 80-wide `live` line) and the monitor bookmark.
- **Downloads** (`v2/TV/Downloads`, T06): no page title; the heading is a 48 ring at x 120, y 27 (track `foreground` 14%, 6 thick, arc `live` or `status-stalled`, an arrow or "!" inside) beside one 22/700 sentence at x 184, problems first in `status-stalled`. It never scrolls: rows slide under a `background` band to y 83 and a 16 fade, with a 48 fade at the bottom. One list at x 120, 792 wide, rows 4 apart, radius 12: stalled and import blocked first, then importing, downloading soonest first, queued, delayed, and "Finished in the last day" at 70%. A row is 64 high with a 36 × 54 poster, a 17/600 title, a 14 `muted-foreground` line and its status at the right; a 2dp line (`live` over white 7%) runs under the words. A problem row is 100 high on `status-stalled` 12% with a one-sentence reason at 16/500 and 12 of space after it. Focus is a 3dp `focus-on-dark` outline inside the edge on a `card` fill, with no growth; a focused download adds its size and speed, a focused problem or delayed row an OK hint. OK on those rows grows the row into a panel of choices 440 wide (17/600 name, 14 description), the harmless one first and focused, while every other row drops to 40% and the order holds still; "Remove and search again" asks once more in the same panel and shows the tracker advice. Back closes the panel first. Loading is five still stand-in rows; with the server out of reach the last list stays at 35% under a Try again button.
- **Backdrop** (`v2/TV/Backdrop`): full-screen art under `background` gradients, in three strengths: Browse, Title page and Episodes. Home has its own picture instead: 16:9, 672 × 378 at the top right, crop centred, under two `background` gradients (left to right 100% at 0, 97% at 18%, 80% at 34%, 32% at 54%, 0 at 70%; top to bottom 0 at 42%, 55% at 70%, 92% at 90%, 100% at the bottom) and no round fade. Home and Discover use TMDB's plain 16:9 picture.
- **Home rows:** the open row is 242 high, its 20/600 title then 112 × 168 cards 124 apart, 48 under the row's top. A closed row is 195 high, its cards 90 × 135 and 100 apart, 36 under the row's top, at 55%, its title at 50%. The open row's title sits at y 218 and the next row's title at y 460, with 44 of its cards showing. A row slides one card at a time until its last card's right edge reaches x 912; a row that fits never slides. Each row remembers its card. Rows are clipped at x 104, and rows above the open one fade out. Rows move over 220 ms ease-out. An Up or Down press within 240 ms of the last one waits for the 240 ms to end, and only the latest waiting press is applied. The words change at once (50 ms out, 120 ms in, the logo box rising 4); the old picture fades out over 150 ms the moment focus moves to another card, and the new one fades in over 600 ms from 1.03× to 1.0× once focus has rested 200 ms and it has loaded.
- **Films and TV pages** (`v2/TV/Grid/Posters`, T03d A2 and A3): the tabs at x 108, y 27, then five columns of 127-wide poster cards 20 apart from x 120, rows 218 apart with the first at y 83 and nothing under a card. Two whole rows show with the top 21 of the third; the grid moves one whole row at a time, so rows rest at y 83 and y 301. The tabs are All, Continue watching, Unwatched, Missing and Downloading; OK picks one, and Continue watching and Unwatched are left out while Plex gives no answer. Up from the first row lands on the picked tab and Left from the first column opens the side menu. Coming back from a title, the page shows its last reply at once with focus on the card it left. An empty tab shows a 20/600 heading at x 120, y 120 and one 15 `muted-foreground` line under it, with focus on the tab. During the first read ten `muted` card shapes hold the grid's place.
- **Library page** (`v2/TV/Library`, T07): the 26/700 title at x 120, y 26; five chips at y 67 (Needs attention, Downloading, Not out yet, Not monitored, All), 36-high pills 8 apart with the label 16/500 and the count in Barlow 16; one line at y 117 about whatever has focus; then six columns of 112-wide poster cards 24 apart from x 120, rows 184 apart, the focused row always at y 161 until the grid ends. OK picks a chip, as the Films and TV tabs do. The chosen chip has the `foreground-on-dark` fill with dark words; a focused chip adds a 3dp `focus-on-dark` ring outside its edge and does not grow. While a download is stalled or blocked the Downloading chip carries a `status-stalled` tag ("1 stalled"). A card has at most one 28-high mark at its top right, 6 in, on `poster-mark` with a `border-on-video` edge, the first that applies of: a `status-stalled` ring with "!" (download stalled or blocked), a `live` ring around the download arrow (downloading), an empty `warning` circle with the missing-episode count (alone for a film), an empty date tile (not out yet), the empty bookmark (not monitored). The line reads the title 20/600 (cut past 300 wide), "Show · 2023" 16 in `muted-foreground`, then the state 16/500 with missing words in `warning` and stalled or blocked words in `status-stalled`; on a chip it reads the chip's name, how many titles and one fact. OK on a card opens its title page; holding OK does nothing. With nothing needing attention the grid's place shows a check, "Nothing missing, nothing stalled" 24/600 and a filled Show all button; an empty chip shows one 18 `muted-foreground` line. Loading, failed and can't-reach states are the Films and TV pages'.
- **Can't reach Media Manager** (`v2/TV/Offline`, T03d C1): centred in the page area right of the side menu: a 48dp cloud-off icon in `muted-foreground` at y 150, the 28/700 heading 16 under it, a 15 `muted-foreground` line 500 wide 9 under that, then Try again (filled, focused) and Settings (outline) 12 apart, 26 under the line. It tries again by itself every 30 seconds.
- **Search page** (T03a A5, T03d C4): the text field 440 wide at x 120, y 27, labelled "Search", focused when the page opens. One line of text sits under it at y 127: the hint "Type, or hold the mic button on the remote and say a title." (14 `muted-foreground`) while no card has focus, and the focused card's name while one has (16/500 `foreground`: title, year, Film or Show, and "In your library" when it is). Results are one row of 127-wide poster cards at y 202, 147 apart, with nothing under them. The row is clipped at x 104, as Home's rows are. Each of the two groups has its heading (18/600) at y 170 above its first card: "In your library", then "Not in your library · from Radarr and Sonarr". With nothing to show, a 20/600 heading at y 150 and a 15 `muted-foreground` line at y 182 say why (nothing found, the server answered with an error, the server can't be reached), with Try again 16 under them when asking again can help; while the first answer is on its way the line "Searching…" sits at y 170. A service that did not answer is named on one 14 `warning` line under the row at y 416.
- **Marks:** the played mark is a 24dp `poster-mark` circle with a check, the unwatched count is Barlow 15, the downloading tag is `surface-on-video` at radius 10, and the progress bar is 4dp of `watch-bar` over black 12%.
- **Discover page** (T05): Home's rows and cards under a full-screen picture, the title's 16:9 backdrop uncropped, under two `background` gradients (left to right 95% at 0, 80% at 20%, 68% at 36%, 56% at 48%, 22% at 60%, 0 from 72%; top to bottom 0 to 40%, 30% at 58%, 72% at 76%, 94% at 88%, 100% from 96%). The words are 340 × 176 at x 120, y 26: the 300 × 64 logo box (or the plain 36/700 title), then 12 under it the status line (15/20: the status at 500 in `foreground`, two spaces, a middle dot, two spaces, and the date part in `muted-foreground`; "Downloading 64%" leads in `live` and "Download stuck at 64%" in `status-stalled`, each percentage in Barlow 16), then 8 under that the type and length ("Film  ·  2h 04m", "TV  ·  2 seasons") with the ratings 16 after it, then the two-line summary. When focus moves, the type and summary change at once (50 ms out, 120 ms in) and the picture on screen dims to 35% over 150 ms; after focus has rested 200 ms the logo, status line, length and scores are read and fade in over 150 ms in their kept space, and the new picture fades in over 600 ms from 1.03×. OK on a title not in the library puts the add step in the rows' place from x 120, y 222: the sentence "Monitor [choice] with [profile]" at 22/30 with each choice on `inline-control` (radius 10, 38 high; `foreground` fill with dark words when focused, no growth), a line saying what the service will search (its logo 20, its name at 500, the rest in `muted-foreground`, two lines kept; a failure in `destructive`), then Add and Cancel; the two gradients change to the title page's over 150 ms. Left and Right run along one line (choice, profile, Add, Cancel) and stop at both ends. Loading shows still `muted` places for the cards; empty and failed pages are a 48 icon, a 28/700 heading, a 15 line and Try again, centred on x 532.
- **Ratings** (`tv/Watch/Ratings`): at most IMDb, Rotten Tomatoes (critics) and Metacritic, in that order, each as its own logo 20 high (IMDb's lettering 25 × 10), 6, then the score in Barlow 600 16/20; 16 between sites. Rotten Tomatoes is the fresh tomato at 60% and above and the splat below. A site with no score is left out. The logos are PNGs made from the web's SVGs in `src/client/assets/logos/`.
- **Card mark** (`tv/Discover/Card mark`): one 24 `poster-mark` circle 8 in from a Discover card's top and right edges. In the library: a 14 check in `foreground-on-dark`. Downloading: a ring 18 across and 2.5 thick, `live` over a `foreground` 18% track, filling clockwise from the top around a 10 download arrow; `status-stalled` while the download is stuck. It grows with the focused card and never spins.
- **Calendar** (T08): Home's page with its own rows. One row per day that has something, from today to 13 days ahead, then one row, Later, for days 14 to 45, under one row, This past week, that holds the seven days before today, newest first. The open row's title is a line of seven day names 20 apart: the open day 20/600 in `foreground`, the others 15/500 in `muted-foreground`, days with nothing at 45%. They read Today, Tomorrow, then "Sun 6", with the short month when it differs from today's. This past week and Later show their dates 12 after their name. A card is one show's episodes that day, or one film release, with nothing under it and one corner tag (`v2/TV/Tag/Corner`): 20 high, radius 4, 13/500, 6 in from the card's top left, on a 2dp outline of `background` at 85%. The first that applies: Missing on `status-stalled`, the download percent on `best`, then on `background` at 85% Here with a tick, Not monitored, or the air time (the date, 22 Dec, in Later), Cinemas, Digital or Disc. The tag grows with its card; closed rows show none. The words at the top are the title's logo, a facts line ("Season 3 · Episode 2 · The Crossing", "Film · 2026") and a when line ("Tonight at 21:00 · season finale", "Aired Tuesday · missing"). The page opens on Today's first card, or the next day with something, or Later. OK opens the show's or film's page and nothing here edits. Loading is five open-row and six closed-row blocks in `card`; empty, failed and unreachable use the heading, line and button at x 120, y 120.

## Motion

The library's sixth sheet holds the motion tokens and a transition table; each screen file holds `v2 / Motion / …` storyboards drawn as Before, Mid and After frames.

- **Durations:** `duration-fast` 120ms (hover, press, checks), `duration-base` 160ms (panels, menus, tabs, crossfades), `duration-slow` 220ms (toast, phone sheet, progress), `duration-spin` 700ms, `duration-shimmer` 1400ms, `duration-toast` 6000ms, `delay-tooltip` 400ms.
- **Easing:** `ease-out` `cubic-bezier(0.2, 0, 0, 1)` for anything entering, crossfades and progress; `ease-in` `cubic-bezier(0.4, 0, 1, 1)` for anything leaving; `ease-linear` for loops. `ease-in-out` `cubic-bezier(0.4, 0, 0.2, 1)` exists but no transition uses it yet.
- **Reduced motion** (`prefers-reduced-motion: reduce`): loops stop, every slide or scale becomes an opacity fade of `duration-fast`, every size change is instant.

| Trigger | What changes | Duration | Easing |
|---|---|---|---|
| Page change (links, back, forward) | one view transition per change: the old screen holds up to 350ms while the new one loads its data and the images in view (a poster that arrives in time shows without its own fade), then the old fades out as the new fades in, both on the same timing so the page never washes out; a new screen opens at the top, back and forward return to their scroll | base | out |
| Open a title from a poster card | the card's poster morphs into the title page's poster, the same size, during the page change; a title page still loading shows that poster in place | slow | out |
| Hover (rows, buttons, nav, posters, calendar entries, cards) | fill to the hover token; poster brightness to 92% | fast | out |
| Press, focus ring | instant | 0 | — |
| Inline panel open / close | height 0 to full, fade in, rise 6px, sibling rows dim / reverse | base / fast | out / in |
| Season expand, history row expand | chevron turns 90°, rows grow from 0 | base | out |
| Releases inset open / close | height 0 to full, rows below move down; the inset's own rows do not move | base / fast | out / in |
| Releases arrive | first four rows fade in over the placeholders, then the inset grows to its full height as the remaining rows fade in; header and pinned row stay put | fast, then base | out |
| Row selection | side bar and selected fill appear | fast | out |
| Selection bar in / out | slide up 16px and fade in / fade out | base / fast | out / in |
| Toast | slide up 12px and fade in, stays `duration-toast` (paused on hover), fades out | slow / fast | out / in |
| Phone sheet and scrim | sheet slides up, scrim fades in | slow | out / in |
| Dropdown menu, select list | fade and 4px slide from the trigger | fast | out / in |
| Tooltip | fades in after `delay-tooltip` | fast | out |
| Skeleton to content | only when content arrives after its screen is showing: the skeleton stays underneath and fades out while the content fades in, so shared parts such as a poster stay solid; content ready within the hold just appears with the page change | base | out / in |
| Progress update | fill width moves; percent text swaps at once | slow | out |
| Download imports | badge crossfades Downloading to Imported; row leaves the list after `duration-toast` | base | out |
| Grab in a row | Grab, then the release-state chip; the words swap at once, the colours crossfade | base | out |
| Undo window (blocklist, toast) | row height to 0 after the window; Undo restores it | base | in / out |
| Checkbox, radio, bookmark | glyph scales 0.85 to 1, check stroke draws | fast | out |
| Toggle group, tabs | segment or underline slides to the new item | base | out |
| Calendar step, view switch, search results, settings pane | content crossfade | base | out |
| Downloads bar expand | panel rises from the bar | base / fast | out / in |
| Sign-in state change | heading and body crossfade; button label swaps at once | base | out |
| Connect, Run all checks, Add and search | button goes to loading at once; result crossfades | base | out |
| Dialog | scrim and dialog fade in, dialog scales 0.98 to 1 / reverse | base / fast | out / in |
| Add dialog, monitor or seasons change | sentence line 3 fades in anew and the count pill's fill flashes inline-control-hover then back; only on the owner's change, never on data arriving | base | out |
| Add dialog, Confirm | the line-3 number travels from the closing dialog into the toast's second line, fill inline-control to transparent and text inline-control-foreground to bar-foreground, while the dialog takes its usual exit and the toast rises; never on a refusal; reduced motion shows the toast with the number already in place | slow / fast | out / in |

## Do's and Don'ts

### Do:

- **Do** keep normal states quiet: monitored, meets profile, not aired, downloaded show nothing extra.
- **Do** use glow-blue `action` for the main action and black for "on" states, and grey tint plus the black side bar for selection.
- **Do** use the real service and tracker logos from the library, never drawn stand-ins.
- **Do** add `select-text` to text people copy (file paths, release and torrent names, error messages, history lines): the desktop app makes everything else unselectable.
- **Do** write status in words, every chip as a `v2/Badge` instance (the add dialog's sentence uses `v2/Select trigger/inline` and `v2/Badge/inline` instead).
- **Do** use the words in CONTEXT.md: Release, Grab, Replace, Second version, Manual download, Pick a release, Search automatically.

### Don't:

- **Don't** put lime on white as text, icons, lines or a thin progress bar.
- **Don't** use red for anything that has not gone wrong, or amber for decoration.
- **Don't** put shadows on anything in the page flow (the inline panel included), or corners other than 4, 6 and 12px (8 and 14 on hover, 16 on the add dialog's sentence box).
- **Don't** put a 40 or 48px control, or a card, inside a table row; open a page panel or a dialog instead.
- **Don't** use `faint-foreground` for readable text, or opacity for disabled.
- **Don't** draw a coloured side bar on callouts.
- **Don't** describe these static components as working keyboard controls or tested accessibility.
