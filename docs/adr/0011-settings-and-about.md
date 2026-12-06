# 0011 Settings and About: generated transparency, consent you can withdraw, the app's language

Status: accepted (2026-12-03, M1 step 7). Builds on [0002](0002-plugin-api.md), [0004](0004-endpoints-and-terms.md) and [0010](0010-plugin-host.md).

## Context
A release has to say several things: what leaves the phone, whose data the map is made of, under
which licences the app and its libraries come, and how accessible it is. The person using the
app needs three controls: withdrawing a consent they gave, turning a failing plugin back on, and
choosing the app's language. Two parts are written by hand elsewhere and drift: privacy statements
and attribution lists. Here they should come from the same declarations the app runs on.

## Decision
- **Settings, in this order:**
  - Work offline and Offline maps;
  - Hiking pace (a slider, snapping to 5 %, as in Ridge Light's own app), Map turning (a switch and an angle slider), High-contrast lines and Language;
  - a "Plugins" heading with one row per plugin;
  - About.
- **Text behind ⓘ:** rows carry a label and a control; their explanations (Work offline, pace, map turning, high-contrast lines) are behind an ⓘ next to the label. The ⓘ text itself is one or two short lines: only what matters while using the screen and isn't obvious (2026-12-06); fuller descriptions belong in later documentation. A plugin section's title has no ⓘ.
- **High-contrast lines** (off by default): darker data colours that reach 3:1 against the map and a dash pattern per class, on the map line, the profiles, the bars and the legend marks. The default look is Ridge Light's own; an accessibility measure that worsens it is an opt-in (CLAUDE.md).
- **Work offline is stored** (`work.offline` in settings). It is read at start with the saved map
  view, before any map shows (maps wait for `mapViewReady`), so nothing is requested while it was on.
- **Plugin pages are generated** from the descriptor and status (`PluginCard`):
  - what the plugin adds, and where;
  - for each connector: its purpose, what it sends (data categories), to which host and when
    (trigger);
  - a consent switch where a category needs consent. It is the only place to change consent, and
    Privacy links to it;
  - its terrain downloads and version;
  - a switch to turn it off: it then neither runs nor shows its section, and nothing of it is downloaded; turning it on again restores it;
  - why it is off.

  "Turn on again" (`PluginEntry.turnOn`) resets the failure count of a plugin turned off for failing
  and asks it for a fresh analysis, as a restart would,
  in Settings or in the trail's section. The section then runs again. A plugin outside the API range
  stays off.

  The Settings row names where a plugin may send data while consent is given ("may send to
  open-meteo.com").
- **Privacy is generated** (`privacyRecipients`):
  - the map's sources (OpenFreeMap tiles; Mapterhorn terrain, also around the trails plugins analyse);
  - every plugin connector with its consent state;
  - what every request carries;
  - that Work offline stops them all;
  - what Android's backup includes.

  A test keeps the list equal to the gateway's hosts: a host the app may contact is never missing.
- **Attribution:**
  - OpenStreetMap, OpenMapTiles, OpenFreeMap (with the Liberty style's MIT and BSD notices),
    Natural Earth and Open-Meteo, written once in Sources;
  - Mapterhorn's elevation sources, all of them, bundled from its `attribution.json` (it gives no
    coverage areas, so "only the sources of this area" isn't possible);
  - the map's own (i) can't credit Mapterhorn yet: maplibre-compose 0.20 lists only the base
    style's tile set credits, not those of sources the map adds (the hillshade). About does.
- **Open-source libraries:** the AboutLibraries Gradle plugin (Android variant) lists the release
  build's libraries with their licences into a raw resource at build time, in offline mode: no
  network, reproducible. The app shows the list with its own screen (no UI dependency).
- **Language:** an in-app choice (the phone's language, English, Deutsch) through Android's
  per-app language (`LocaleManager`, `localeConfig`). It is the same setting as the phone's app
  settings, and Android keeps it. On Android 8–12 the row isn't shown and the app follows the phone.
- **Accessibility statement:**
  - the target (WCAG 2.2 AA) and how and when it was checked (by the developers);
  - what works and the known gap (the map is one element for TalkBack);
  - where to report problems (GitHub issues).
- **Motion and text size on the map:**
  - With "Remove animations" on, Compose's motion scale is 0, and camera moves jump instead of easing.
    The scale is read from the coroutine context of the camera call.
  - Labels follow the phone's text size: the style's `text-size` outputs are scaled by how much
    12 sp grows. MapLibre ignores the setting, maplibre-native #3057.

## Consequences
- A new connector or plugin appears in Settings, on its page and in Privacy without new text.
  Its data categories need words (`DataCategory.words`) if they are new.
- A new host in the gateway fails the privacy test until the statement covers it.
- A new plugin's data source still needs a line in Sources (no attribution in descriptors yet).
- Updating Mapterhorn's source list is a manual refresh of `mapterhorn-sources.json`.
- The statements live in the app only. A copy for the store and the repository comes with
  release preparation (step 8).
