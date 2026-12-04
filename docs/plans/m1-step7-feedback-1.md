# M1 step 7, feedback round 1: Ridge Light as in its own app, fewer buttons, less text

Status: approved by the user on 2026-12-04, from the sketch in the conversation ("A is fine for
now, but might want to change it later"; the map credit "less annoying"). Choices the sketch left
open are marked **(my call)**.

## Why
The user tried v0.1.0-dev.7 on the phone and compared Ridge Light with the standalone companion
app (`../ridge_light/companion-app`), whose design they like:
- Fernweh's version had other colours, dash patterns, a wall of text and half the features;
- the cloud forecast "didn't seem to work";
- the trail sheet and map carried buttons that belong in a menu.

Accessibility measures that make the default look worse for most people go behind an opt-in
setting (the user's rule, recorded in memory).

## Findings that shaped it
- **Clouds work, but nothing showed it.** On the test AVD the forecast loads. In Fernweh, clouds only
  changed one grey line of text: profile, map line and numbers stayed the same. The companion app
  recolours the profile and the headline.
- **The companion app's amber has about 1.8:1 contrast against the map** (WCAG 1.4.11 asks 3:1).
  The dash patterns were what kept classes apart without colour.
- **OpenStreetMap's attribution guideline** (OSMF, 2021) lets the credit collapse after it was
  shown: after 5 s, on the first map interaction, or on dismissal. Licence details may then live in
  an About page. OsmAnd shows none on the map; the user asked for it "less annoying" if it must be
  there.
- **Trails without elevations get no profile.** Ridge Light computes heights from terrain, so its
  profile can show one.

## Decisions
1. **Ridge Light draws its own section and profile (approach A)**, ported from the companion app.
   It is a first-party panel behind `@InternalPluginApi` (ADR 0002).
   - It mirrors the companion app's design:
     - the profile coloured by light, with clouds drawn behind it by height;
     - "Terrain" and "Clouds" bars, and full hours along the bottom;
     - breaks as rings, and a readout with "Break here";
     - a plan row (Date | Start – back | Breaks);
     - the headline ("4 h 10 +1 h 20 in sun") with one status line and the Clouds switch;
     - ⓘ popups for the colours and the clouds;
     - "Start times" and "Which day?" tiles, opening full pages.
   - Once a trail is analysed, Ridge Light's profile replaces the app's profile on the sheet. That
     includes trails without elevations, whose heights come from terrain. Before that, the app's
     plain profile shows.
   - The app still draws the map line from the plugin's data (stretches and colour tokens).
   - The user may later want the app to draw everything from data instead (approach B), so the
     port stays inside the plugin module. Its inputs are the engine's results, not the app's types.
2. **Colours.**
   - The default is the companion app's look, in solid lines on the map and in the profile:
     - sun #F0A830;
     - sun between clouds #D9BC7E;
     - behind clouds #9AA3AD;
     - terrain shade #3F6FB5;
     - sun below the horizon #6A4C93;
     - unknown #8A8A8A.
   - **High-contrast lines** (Settings, off by default) brings back the dark colours that reach 3:1
     against the map, and a dash pattern per class. It applies to the map line, the profile, the
     bars and the legend dots.
   - The plugin API gains the tokens `PARTLY_SUN` and `CLOUDED`, and the patterns `LONG_DASH` and
     `DASH_DOT_DOT`.
   - CLAUDE.md, ADR 0002/0011 and the accessibility statement say that meaning never rests on colour
     alone *with High-contrast lines on*. By default, the readout, the ⓘ legend and the spoken
     profile carry it in words.
3. **Clouds change what you see.** With clouds on:
   - stretches, map line and profile use the combined classes (sun, sun between clouds, behind
     clouds, shade, below horizon);
   - the headline adds the sun between clouds.

   The forecast covers the whole forecast period in one request, which "Which day?" needs. It
   sends the same six places, rounded to 0.01°. It is cached per trail for three hours.
4. **Breaks** belong to Ridge Light's plan per trail (place along the trail, and minutes). The
   walking time in the sheet header stays without breaks.
5. **Text behind ⓘ.** Removed from screens:
   - the estimate note, the inputs list ("Back", "Terrain", "Clouds") and the clouds help line;
   - the legend rows with durations (now in the profile's ⓘ);
   - the terrain note before the first run (now in the section's ⓘ);
   - the hints under Work offline, pace and map turning.

   The consent dialog stays. It is the place that says what is sent.
6. **Trail sheet.**
   - The header holds the name, ⋮ and ✕.
   - ⋮ holds Share…, Make available offline (or Remove offline map), Rename and Delete. The
     buttons at the bottom of the sheet go. The Library's row menu gets the same four items.
   - Share… opens a dialog with one switch, "Hide start, end and times" (the former "Share
     safely"), and Cancel / Share. The switch is on by default for recordings and off for imported
     trails **(my call)**.
7. **Map buttons.**
   - "Show whole trail" is a round button above "My location" while a trail is selected.
   - The "Download area" button leaves the map. Settings → Offline maps → Download area stays.
8. **Map credit.**
   - MapLibre's expanding attribution bar is replaced by a small "© OpenStreetMap" line in the map's
     corner, without a background bar. It shows when the map first appears, and disappears for the
     rest of the session after 5 s or at the first touch on the map.
   - About → Sources keeps the full list, including OpenMapTiles, OpenFreeMap and Mapterhorn.
   - The MapLibre logo, compass and scale stay **(my call)**.
9. **Settings.**
   - **Default walking pace** is a slider from 0.60 to 1.60 in steps of 0.05, as in the companion
     app. Its value is named where a preset sits ("Relaxed ×1.2"), otherwise "×1.15". Fast and
     Leisurely mark the ends.
   - **Turn map with two fingers** is a switch, plus a slider for the twist angle before the map
     turns (3° to 30°, "Easily" to "Clear twist"). The slider is greyed out while the switch is off.
   - Existing values are read as before: presets by name; Off, Clear twist and Easy as off, 25° and
     3°.
   - A plugin's switch sits on its Settings row and its page.
10. **Pace per trail.** Tapping the walking time opens the companion app's pace dialog:
    - "Default", then the five presets, each with this trail's time;
    - the slider with its factor and time;
    - Cancel and Done, with the DIN 33466 rule behind ⓘ.

    A trail's pace may be any factor.
11. **Plugins can be turned off.**
    - The setting is `plugin.<id>.on` (default on).
    - While off, the plugin:
      - shows no section on the sheet and no colours on the map;
      - makes no requests;
      - adds no terrain to offline maps.
    - Its plans and data stay. Turning it on again works like a restart: a fresh analysis.

## Non-goals
- The companion app's time zone menu and "Show on OsmAnd".
- Making the header's walking time agree with Ridge Light's for trails without elevations. The
  header counts distance only; Ridge Light uses terrain (deferred).
- An app-drawn version of Ridge Light's profile (approach B), until a second plugin needs it.

## Constraints
- CLAUDE.md:
  - en/de strings, informal "du", non-breaking spaces in values with units;
  - no `java.*` in commonMain (the port replaces `java.time` with the plugin's platform functions);
  - plugins have no network code;
  - only `:net` opens connections;
  - versions pinned.
- Ridge Light's engine is unchanged; the AWS bench checksum stays `49526569eb0d5b33`.
- Accessibility always on:
  - 48 dp targets;
  - the spoken profile (adjustable, next change of light, next break);
  - live regions for status;
  - every dialog reachable without dragging.

## Approaches (decision 1)
- **A, chosen:** port the companion app's UI into the plugin as a first-party panel and profile.
  It is an exact mirror, needs little API, and works for trails without elevations. Cost: two
  profile charts in the code, and later plugins don't get these extras.
- **B:** the app draws everything from data (named bars, height shading, hour ticks, markers).
  It reuses well, but the API grows by about five structures before a second plugin needs them,
  and it is about 1.5× the work. Kept as the later path.

## For the builder
- **Engine state for the panel.**
  - `RidgeLightPlugin` keeps a `StateFlow` of the shown trail's engine state for the first-party UI:
    - the result and sky report;
    - the sweep and days;
    - the forecast's age and status;
    - the trail ↔ route distance map.
  - The analysis writes it; the panel and profile read it.
  - The public `AnalysisResult` stays the channel for the map line and the spoken summary.
- **Sweep and days.**
  - Computed after the main result, in the same run, under the engine lock.
  - The sweep has departures every 30 minutes, from an hour before sunrise to half an hour before
    sunset.
  - Days covers each forecast day from today.
- **Cursor.** The profile reports a distance along the trail, so the app's map cursor follows. A
  cursor at a break's place reads out the break.
- **Detail pages** are full-screen dialogs owned by the plugin. Back closes them.
- **Port, don't redesign.** Strings come from the companion app's resources, en and de, informal
  German as in Fernweh.
