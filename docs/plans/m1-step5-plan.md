# M1 step 5: recording, implementation plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Record hikes from the map: a foreground service writes every accepted GPS point to the database at once; a panel on the map shows the numbers and the pause-first controls; finishing turns the recording into a library trail.

**Architecture:** The database is the single source of truth. `Recordings` (`:data`) holds the recording in progress (`recording`, `recording_point`); the Android `RecordingService` follows its state (recording, paused, gone) and appends filtered points; the `:ui` view model derives the panel from the same tables plus the service's status. Pure rules (point filter, recording time, stats) live in `:core`.

**Tech Stack:** Kotlin 2.4.21, Compose Multiplatform 1.12.2, Room 3.0.3, kotlinx-coroutines, Android `LocationManager` + foreground service (type location), `AltitudeConverter` (API 34).

**Spec:** `docs/plans/m1-step5-design.md`

## Global Constraints
- Build with `JAVA_HOME=/usr/lib/jvm/java-21-openjdk`; `./gradlew check` stays green; detekt rules hold.
- No Google Play services; `LocationManager.GPS_PROVIDER`, one update per second.
- Point filter: accuracy ≤ 30 m; keep at ≥ 5 m from the last kept point; ≥ 60 s without a fix → new segment.
- Elevation above sea level only (API 34+ `AltitudeConverter`); below API 34, no elevation.
- Recording time excludes pauses; `TrackStats.durationMs` = sum of the parts' spans.
- Controls 56–64 dp; tabular figures for live numbers; strings in Compose resources, en and de (informal "du"), units joined with `&#160;`.
- Finish/Discard only when paused; Discard asks (`action.confirm`), names distance and time.
- No background location permission; the service starts only from the screen.
- Points never leave the phone.
- Emulator `RidgeLight_API34` only; restore its settings (sync and wait before killing it).

## Review Focus
1. The app's process dies mid-recording → no point lost; next start shows "Recording stopped at …" with Resume/Finish (Task 2 test `aNewInstanceSeesTheRecordingAndItsPoints`, Task 3 test `recordingWithoutItsServiceIsInterrupted`, emulator in Task 8).
2. Only approximate location granted → recording must not start on coarse fixes; the app asks for precise (Task 3 test `approximateLocationAsksForPrecise`).
3. Finish with no point at all → no empty trail; the recording is discarded (Task 2 test `finishingWithoutPointsLeavesNoTrail`).
4. GPS gap and pause → the saved GPX has separate segments, no line across (Task 1 `aLongGapStartsANewSegment`, Task 2 `finishWritesOneSegmentPerPart`).
5. Notifications refused → recording still runs; the panel says the notification is hidden (Task 3 test `refusedNotificationsStillRecord`).

---

### Task 1: Core rules (point filter, recording time, per-part duration)

**Files:**
- Create: `core/src/commonMain/kotlin/net/fernweh/core/record/PointFilter.kt`, `core/src/commonMain/kotlin/net/fernweh/core/record/RecordingTime.kt`
- Modify: `core/src/commonMain/kotlin/net/fernweh/core/track/TrackStats.kt`
- Test: `core/src/commonTest/kotlin/net/fernweh/core/record/RecordTest.kt`, `core/src/commonTest/.../TrackStatsTest` (existing file)

**Interfaces:**
- Produces: `data class GpsFix(val lat: Double, val lon: Double, val ele: Double?, val time: Long, val accuracyM: Double?)`; `enum class FixDecision { SKIP, KEEP, KEEP_NEW_SEGMENT }`; `object PointFilter { const val MAX_ACCURACY_M = 30.0; const val MIN_STEP_M = 5.0; const val GAP_MS = 60_000L; fun decide(fix: GpsFix, last: GpsFix?): FixDecision }`; `fun recordingTimeMs(activeMs: Long, segmentStartedAt: Long?, now: Long): Long`.

- [ ] **Step 1: failing tests** — `inaccurateFixesAreSkipped` (accuracy 31 → SKIP; null accuracy → judged by distance), `smallStepsAreSkipped` (4 m → SKIP, 6 m → KEEP), `firstFixIsKept`, `aLongGapStartsANewSegment` (61 s after last, 50 m away → KEEP_NEW_SEGMENT), `pausesDontCount` (`recordingTimeMs(600_000, 1_000, 61_000) == 660_000`; paused: `recordingTimeMs(600_000, null, x) == 600_000`), `durationIsTheSumOfPartSpans` (two parts 10 min each, 2 h apart → 20 min).
- [ ] **Step 2: run, expect FAIL** — `./gradlew :core:jvmTest`
- [ ] **Step 3: implement** (distance via `Geo.distance`).
- [ ] **Step 4: run, expect PASS** (existing TrackStats tests adjusted only where they assumed first→last spans over gaps).
- [ ] **Step 5: commit** `core: point filter, recording time, duration per part`.

### Task 2: Data (schema 4, `Recordings`)

**Files:**
- Create: `data/src/commonMain/kotlin/net/fernweh/data/Recordings.kt` (entities, DAO, class)
- Modify: `FernwehDatabase.kt` (version 4, `AutoMigration(3, 4)`, entities), `Library.kt` (`import(bytes, fileName, origin: Origin = Origin.IMPORT)`)
- Test: `data/src/jvmTest/kotlin/net/fernweh/data/RecordingsTest.kt`, migration test in `SettingsTest`

**Interfaces:**
- Consumes: `GpsFix` (Task 1).
- Produces: `enum class RecordingState { RECORDING, PAUSED }`; `data class ActiveRecording(val id: String, val startedAt: Long, val state: RecordingState, val segment: Int, val activeMs: Long, val segmentStartedAt: Long?)`; `data class RecordedPoint(val segment: Int, val lat: Double, val lon: Double, val ele: Double?, val time: Long)`; `class Recordings(db: FernwehDatabase, library: Library, now: () -> Long)` with `val active: Flow<ActiveRecording?>`, `fun points(id: String): Flow<List<RecordedPoint>>`, `suspend fun lastPoint(): RecordedPoint?`, `suspend fun start(): String`, `suspend fun append(fix: GpsFix, newSegment: Boolean)`, `suspend fun pause()`, `suspend fun resume()`, `suspend fun discard()`, `suspend fun finish(name: String): String?`; `fun List<RecordedPoint>.parts(): List<List<GpxPoint>>`.

- [ ] **Step 1: failing tests** — `startAppendPauseResume` (resume increments segment, activeMs grows by the closed span), `finishWritesOneSegmentPerPart` (trail origin RECORDING, GPX has 2 `trkseg`, name as given, recording rows gone), `finishingWithoutPointsLeavesNoTrail` (returns null, no trail, no recording), `discardRemovesEverything`, `aNewInstanceSeesTheRecordingAndItsPoints` (second `Recordings` on the same file DB), `appendWithoutRecordingIsIgnored`, migration `migratesVersionThreeAddingRecordingTables`.
- [ ] **Step 2: run, expect FAIL** — `./gradlew :data:jvmTest`
- [ ] **Step 3: implement** — `finish` builds a `GpxDocument` (creator "Fernweh", one track named `name`, a segment per part, points with ele/time), writes it with `GpxWriter`, imports it with `Origin.RECORDING`, then deletes the recording in one go.
- [ ] **Step 4: run, expect PASS**; schema `4.json` exported.
- [ ] **Step 5: commit** `data: recordings (schema 4)`.

### Task 3: Recording view model and host contract

**Files:**
- Create: `ui/src/commonMain/kotlin/net/fernweh/ui/record/RecorderHost.kt`, `.../record/RecordingViewModel.kt`
- Modify: `AppGraph.kt` (`recordings`, `recorder: RecorderHost` parameter, default `NoRecorder`)
- Test: `ui/src/jvmTest/kotlin/net/fernweh/ui/RecordingViewModelTest.kt`

**Interfaces:**
- Consumes: `Recordings` (Task 2), `recordingTimeMs`, `TrackStats` (Task 1).
- Produces: `enum class RecorderStatus { STOPPED, WAITING_FOR_FIX, RECORDING, GPS_LOST, LOCATION_OFF }`; `interface RecorderHost { val status: StateFlow<RecorderStatus>; fun startService(); fun notificationsAllowed(): Boolean; suspend fun askNotifications(): Boolean; fun openLocationSettings() }`; `sealed interface RecordingUi { data object Idle; data class Active(val state: RecordingState, val timeMs: Long, val distanceM: Double, val ascentM: Double?, val elevationM: Double?, val problem: RecorderStatus?, val notificationsOff: Boolean, val track: List<List<LatLon>>); data class Interrupted(val at: Long, val distanceM: Double) }`; `sealed interface RecordingAction { Start(precise: Boolean); Pause; Resume; Finish(name: String); Discard }`; `val finished: Flow<String>` (trail id).

- [ ] **Step 1: failing tests** — `startsAndShowsWaitingForAFix`, `clockTicksOnlyWhileRecording` (virtual time), `statsFollowThePoints`, `recordingWithoutItsServiceIsInterrupted` (state RECORDING, status STOPPED, not started here → Interrupted; resume → new segment + `startService`), `approximateLocationAsksForPrecise` (Start(precise=false) → no recording, event asking for precise), `refusedNotificationsStillRecord`, `finishEmitsTheTrail`.
- [ ] **Step 2–4: RED, implement, GREEN** — `./gradlew :ui:jvmTest`
- [ ] **Step 5: commit** `ui: recording view model`.

### Task 4: Track on the map

**Files:** `designsystem/.../TrailColors.kt` (`recording` colour), `ContrastTest`; `maps/.../TrailOverlay.kt` (`recording: List<List<LatLon>>`, layer above the selected trail, below labels); `TrailStyle.recording`; `TrailOverlayTest`.

- [ ] Tests first: `recordingColourStandsOutOnTheMap` (≥ 3:1 against the basemap references, distinct from line/selected), `recordingTrackGeoJson` (one LineString per part). RED → implement → GREEN; commit `maps: recording track`.

### Task 5: Panel, Record button, permission flow (`:ui`)

**Files:** Create `ui/.../record/RecordingPanel.kt`, `ui/.../record/RecordingTexts.kt` (notification texts for the service, from Compose resources); modify `MapScreen.kt` (button bottom-start, panel instead of the sheet, follow on start, finished → select the trail), strings en/de.

- [ ] Panel per the design sketch; Pause 64 dp; Resume/Finish row; Discard apart in the error colour with the confirmation dialog; problem rows with their ways out; live region for status; tabular figures; screen-reader labels ("Recording, 1 hour 24 minutes, 5.2 kilometres").
- [ ] Permission flow: reason dialog → location (precise) → notifications (API 33+, via `RecorderHost.askNotifications`) → `Start`.
- [ ] Pure parts tested first (`recordingName(startedAt)` → "Hike 1 Dec, 14:32"; spoken summary); then emulator in Task 8. Commit `ui: recording panel`.

### Task 6: Android service and host

**Files:** Create `androidApp/.../RecordingService.kt`, `androidApp/.../AndroidRecorderHost.kt`; modify `AndroidManifest.xml` (`FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_LOCATION`, `POST_NOTIFICATIONS`, `<service android:foregroundServiceType="location" android:exported="false">`), `FernwehApplication`/`MainActivity` (host wiring, notification permission launcher).

- [ ] Service: `onStartCommand` with null intent (system restart) → `stopSelf`, `START_NOT_STICKY`; otherwise `startForeground(…, FOREGROUND_SERVICE_TYPE_LOCATION)`; collect `recordings.active`: RECORDING → `requestLocationUpdates(GPS_PROVIDER, 1000, 0f)`, PAUSED → remove, null → stop. Each fix → MSL altitude (API 34+, worker thread) → `PointFilter.decide` → `append`. Status: no fix yet → WAITING_FOR_FIX; ≥ 30 s without fix → GPS_LOST; provider off → LOCATION_OFF.
- [ ] Notification channel "Recording" (low, silent), chronometer from `recordingTimeMs`, distance text, Pause/Resume action (writes the state), content intent opens the app.
- [ ] No unit tests (Android framework); verified on the emulator (Task 8). Commit `android: recording service`.

### Task 7: Naming a finished recording

**Files:** `Library.kt` (`rename(id, name, onlyIfNamed: String? = null)`), `LibraryTest`; `MapScreen.kt` (after finishing: show the trail, then name it from `placeNameIn(bounds)`, else keep the time name).

- [ ] Test first: `renameOnlyIfStillNamed` (renames when the current name equals `onlyIfNamed`, keeps a name the user changed). RED → GREEN; commit `ui: name recordings after the place`.

### Task 8: ADR, emulator, review

- [ ] ADR 0009 (recording: DB as source of truth, service follows state, segments, MSL altitude, start only on screen); ADR 0001 opt-ins if any; README index.
- [ ] Emulator: geo-fix walk (≥ 20 points), pause/resume, notification actions, kill the process mid-recording (no point lost, interrupted panel), location off, permissions refused, German/dark/2×, TalkBack labels; restore settings.
- [ ] `./gradlew check :androidApp:assembleRelease`; `code-review` high on the step's range; fixes with tests; commit; APK to the user.
