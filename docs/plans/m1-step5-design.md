# M1 step 5: recording, design

Status: approved by the user (2026-12-01: recording on the map, option A; "Start").

## Intent
Start a recording on the phone, put it in the pocket, and find the hike in the library afterwards,
with nothing lost even if Android kills the app. The map stays the main screen: while recording,
the map shows the growing track (and a trail being followed), and a panel at the bottom shows the
numbers and the controls.

## Goals
- Record a track reliably: every accepted point is in the database the moment it arrives.
- Glanceable numbers outdoors: time, distance, ascent, current elevation; tabular figures.
- Controls usable with cold hands or gloves: 56–64 dp, widely spaced.
- No accidental end: finishing or discarding is only possible after pausing; discarding asks.
- Honest states: waiting for GPS, GPS lost, location off, notifications off, interrupted.

## Non-goals (later)
Navigation and off-route alerts, auto-pause, barometric elevation, photos or way points while
recording, Android 16 Live Updates, GPS interval presets, Wear OS.

## Anti-goals
- Losing points, or a recording that silently stops.
- Tracking without a visible sign (the ongoing notification and the panel are always there).
- Asking for "Allow all the time" (background location).

## Constraints
- No Google Play services: the platform `LocationManager` with the GPS provider.
- A foreground service of type `location` (`FOREGROUND_SERVICE_LOCATION`); it can only be
  started while the app is on screen (while-in-use permission), so it is never restarted from
  the background. Precise location is required; approximate is not enough to record.
- Android 13+: notifications need the user's permission. Without it, recording still works and
  the panel says the notification is hidden.
- Elevation above sea level: Android 14+ `AltitudeConverter` (offline, on a worker thread).
  Below Android 14 points are recorded without elevation (the raw GPS altitude is about 50 m off
  in the Alps).
- Points never leave the phone. A finished recording is a trail like any other; "Share safely"
  is already the first share option.

## Approaches
- **A, chosen: on the map.** A "Record" button on the map; while recording, a panel replaces the
  trail sheet. One map shows the track, the followed trail and the numbers together.
- B: a Record tab with big numbers and a small map. Rejected: switching tabs to see where you are.

## Design

### Screen (ui-ux-behaves keys in brackets)
```
Not recording            Recording                 Paused
[● Record] bottom left   ● 1:24:05   5.2 km        ❚❚ 1:24:05  5.2 km
(LabeledFab, 56 dp)      ↑ 310 m    1,820 m        ↑ 310 m   1,820 m
                         [ ❚❚ Pause ]  (64 dp)     [▶ Resume] [■ Finish]
                                                   Discard (error colour, apart)
```
- The panel replaces the trail sheet while a recording exists; a selected trail stays drawn.
  The recording's track is drawn in its own colour (≥ 3:1 against the map) above the trails.
- Starting turns on the position dot and follow-me (north up); panning ends following as usual.
- States: waiting for a fix "Finding your position…" (`status.live`, polite live region);
  GPS lost for ≥ 30 s "No GPS signal since 14:32" (`status.warning`); location off "Location is
  off" + "Open settings" (`status.error`, way out); notifications refused: a quiet note in the
  panel (`page.hint`, once per recording); interrupted (below).
- Discard (`action.confirm`): "Discard this recording?" naming distance and time; buttons
  "Discard" (error colour) and "Keep". Finish needs no confirmation (the trail can be deleted).
- Finish: the recording becomes a trail (origin Recording), is selected on the map and its sheet
  opens. Its name is the start time ("Hike 1 Dec, 14:32"); once the map shows it, the largest
  place labelled along it replaces that name (as for offline areas), unless the user renamed it.

### Notification
Standard ongoing notification (channel "Recording", low importance, no sound): title "Recording"
or "Paused", a chronometer while recording, the distance as text; action Pause or Resume; tap
opens the app. No Finish or Discard in the notification (pause-first interlock).

### Data (`:data`, schema 4, auto-migration)
- `recording`: one row per recording in progress: id, started_at, state (RECORDING, PAUSED),
  segment, active_ms (time of closed segments), segment_started_at.
- `recording_point`: append-only: recording id, sequence, segment, lat, lon, ele, time, accuracy.
- `Recordings`: `active` (flow), `points(id)` (flow), `start`, `append`, `pause`, `resume`
  (new segment), `discard`, `finish(name)` → writes the points as GPX (one track, a segment per
  part) and adds it to the library with origin RECORDING, then deletes the recording rows.

### Core (`:core`)
- `PointFilter`: accepts a fix only if accuracy ≤ 30 m; keeps it when it is ≥ 5 m from the
  last kept point; a fix after ≥ 60 s without one starts a new segment (no line across a GPS gap).
- Recording time = time of closed segments + the running segment (pauses don't count).
- `TrackStats.durationMs` becomes the sum of the parts' spans (a gap between segments isn't
  walking, as for distance), so the live clock and the saved trail agree.

### Service (`:androidApp`)
- `RecordingService` (foreground, type location) follows `Recordings.active`: RECORDING →
  location updates every second from the GPS provider; PAUSED → no updates, notification stays;
  no recording → stops. Accepted points are written at once; it reports its status (running,
  waiting for fix, GPS lost, location off) to the app graph.
- Notification actions write the state (pause/resume) to the database; the service follows it.
- Started only from the screen (Record, Resume). If the process dies, the recording stays in the
  database; on the next start the panel shows "Recording stopped at 14:32" with "Resume" (new
  segment) and "Finish". A restart by the system without the app on screen is not attempted.

### Permissions flow on "Record"
1. Location not granted (or only approximate): a reason first ("Record your track? Fernweh
   needs your precise location while recording. It stays on this phone."), then the system dialog.
2. Android 13+, notifications not yet asked: the system dialog (the reason was in step 1).
3. Start. Refusals: location refused → recording doesn't start, the snackbar offers the settings;
   notifications refused → recording starts, the panel notes it.

## Verification
- JVM tests: point filter, recording clock, `Recordings` (segments, finish → trail with
  segments and origin, discard, survives "process death" = new instance on the same DB),
  view model states, `TrackStats` per-part duration.
- Emulator (`RidgeLight_API34`): a walk fed with `adb emu geo fix`; pause/resume makes a new
  segment; notification actions; killing the app's process loses no points and shows
  "interrupted"; location off; German, dark, 2× text; TalkBack labels of the panel.

## Left to the builder
Exact layout spacing, colours from the theme (the track colour checked by `ContrastTest`),
string wording within the rules above, how the panel's numbers wrap at 2× text.

Builder check: done by reading the design as its builder (no subagent); questions found were
technical and are settled above (MSL altitude, segment on GPS gaps, start-only-on-screen).
