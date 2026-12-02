# 0009 Recording: the database is the truth, the service follows it

Status: accepted (2026-12-02, M1 step 5; design in `docs/plans/m1-step5-design.md`)

## Context
Step 5 records hikes. The user chose to record on the map (a panel takes the sheet's place),
not on a tab of its own. A recording must survive Android ending the app's process, must never
run without a visible sign, and must not need background location ("Allow all the time").

## Decision
- **Source of truth:** the recording in progress lives in the library database (schema 4):
  `recording` (state, segment, recording time of closed segments, start of the open one) and the
  append-only `recording_point`. Every accepted point is written the moment it arrives.
- **Service follows state:** the foreground service (type `location`) observes the recording and
  does what its state says: recording → GPS updates once a second; paused → no GPS, notification
  kept; no recording → stops. The panel and the notification's Pause/Resume only write the state.
- **Started only on screen:** the service starts from the app (Record, Resume), as Android's
  while-in-use rules require. A restart by the system in the background is refused; the
  recording waits in the database and the panel shows "Recording stopped at …" with Resume and
  Finish.
- **Points:** platform `LocationManager` (GPS provider, no Play services); accuracy ≤ 30 m, a step
  of ≥ 5 m; a fix after ≥ 60 s without one starts a new segment, as does every resume, so no line
  crosses a gap. Elevation above sea level from Android 14's `AltitudeConverter`; none below it.
- **Time:** recording time excludes pauses; `TrackStats.durationMs` sums the parts' spans, so the
  saved trail agrees with the clock (this also drops gaps between segments of imported files).
- **Finishing:** only after a pause (or for an interrupted recording); the points become a GPX
  (one segment per part) imported as a trail of origin Recording; without points, nothing is
  saved. The name is the start time until the map names the place along the track.
- **Discarding:** only after a pause, after a confirmation naming distance and time.
- **Permissions:** precise location (approximate can't record), the reason shown first;
  notifications asked once (Android 13+); refused, recording still runs and the panel says so.
- **Notification:** a standard ongoing one (silent, low importance), chronometer and distance,
  Pause/Resume; no Finish or Discard there (pause-first).

## Consequences
- `:ui` defines `RecorderHost` (service, permissions); `:androidApp` implements it
  (`AndroidRecorderHost`, `RecordingService`). Desktop and tests use `NoRecorder`.
- The service and the screen share one `Recordings` instance through the app graph.
- Interrupted recordings are found on the next start, not resumed silently.
- Not yet: navigation alerts, auto-pause, barometric elevation, Live Updates.
