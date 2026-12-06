# M1 step 7, feedback round 2 — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** The trail sheet leaves the map visible at Half, lines up with its content, keeps its handle while a trail is selected, and Ridge Light's controls and ⓘ texts are short and clear.

**Architecture:** `MapSheet` (designsystem) gains a handle-only height and a fixed surface height; the map screen measures Peek/Half without extra padding. Ridge Light's first-party UI splits into the half part (profile, reading) and the full part (time in sun, plan row, Clouds row, tiles). Texts change in Compose resources only.

**Tech Stack:** Kotlin 2.4 / Compose Multiplatform 1.12, Material 3, compose ui-test (jvmTest).

**Spec:** docs/plans/m1-step7-feedback-2.md

## Global Constraints
- Strings in Compose resources, en and de (informal "du"); units joined with `&#160;`.
- WCAG 2.2 AA: touch targets ≥ 48 dp, every drag has a non-drag way, data colours named in words (the profile ⓘ legend stays).
- No `java.*`/`android.*` in commonMain; detekt and ABI checks pass (`./gradlew check`).
- `../ridge_light` untouched (bench checksum 49526569eb0d5b33).

## Review Focus
- A trail selected from the handle-only height opens at Half; deselecting from it hides the sheet completely.
- Back at the handle height clears the selection (and leaves nothing half-open).
- A route restored with sheet "HANDLE" (from another tab) returns there.
- At 2× text, Half still ends at the reading's edge and stays ≤ 75 %.
- The Clouds row is one switch for TalkBack ("Clouds, switch, on"), the ⓘ a separate button.

---

### Task 1: The sheet: handle-only height, heights that line up, nothing cut off at Full

**Files:** Modify `designsystem/.../MapSheet.kt`, `ui/.../map/MapScreen.kt`, `ui/.../map/TrailSheet.kt`, `docs/adr/0008-map-screen.md`. Test: `designsystem/src/jvmTest/.../MapSheetTest.kt`.

**Interfaces:** Produces `SheetHeight.HANDLE` (between HIDDEN and PEEK); `MapSheet(..., keepHandle: Boolean = false, ...)`; `MapSheetState.stepDown()` gives HANDLE below PEEK while `keepHandle`; `val SHEET_HANDLE: Dp = 48.dp` (public, for measuring); `internal fun sheetSurfaceHeight(container: Float, topInset: Float): Float`.

- [ ] Tests: `withAHandleKeptDraggingDownStopsAtTheHandle` (keepHandle, swipe down from PEEK → `current == HANDLE`, `visibleHeight ≈ 48 dp`, onHidden not called); `stepDownKeepsTheHandleThenHides` (PEEK→HANDLE→HIDDEN with keepHandle; PEEK→HIDDEN without); `tappingTheHandleOpensPeek` (HANDLE → PEEK); `theSheetIsNoTallerThanTheSpaceBelowTheStatusBar` (`sheetSurfaceHeight(600f, 24f) == 576f`). Run, see them fail.
- [ ] Implement: HANDLE anchor at `container - SHEET_HANDLE` only while `keepHandle` (no HIDDEN anchor then, so drags and flings stop there); Surface height `container - topInset`; `stepUp(HANDLE) = PEEK`.
- [ ] Map screen: `keepHandle = state.showsTrail`; onHidden only deselects when not keeping the handle; Peek = `SHEET_HANDLE` + header (the header column carries its own 8 dp bottom space), Half = `SHEET_HANDLE` + measured column; the header is hidden from screen readers at HANDLE; a new selection from HANDLE opens Half; Back: down to HANDLE, then deselect.
- [ ] ADR 0008: the heights and Back. `./gradlew :designsystem:jvmTest :ui:jvmTest` green. Commit.

### Task 2: Ridge Light: profile at Half, the rest at Full; one Clouds toggle; no Refresh

**Files:** Modify `plugins/ridgelight/.../ui/SunCard.kt`, `RidgeLightSection.kt`, strings (en/de). Test: `ReadingsTest.kt` stays green.

**Interfaces:** `RidgeLightProfile(...)` (same signature) draws Busy, the chart with its ⓘ, the reading; `RidgeLightSection(...)` (same signature) draws the time in sun, the plan row, the Clouds row with its status, the tiles.

- [ ] Split `SunCard` into `SunProfile` (chart + reading) and `SunSummary` (headline) and `CloudsRow` (label + switch as one `toggleable(role = Switch)`, ⓘ, status text).
- [ ] Clouds ⓘ: one line naming Open-Meteo.com and, when ready, the forecast time; no Refresh button; no fog/above/trust texts.
- [ ] `./gradlew :plugins:ridgelight:jvmTest` green; commit.

### Task 3: Short ⓘ texts; no ⓘ on the plugin section's title

**Files:** plugin strings and `SunCard.kt`, `Pages.kt`, `PlanDialogs.kt`; ui strings, `AnalysisSection.kt`, `SettingsScreen.kt`, `PaceDialog.kt`.

- [ ] Profile ⓘ: legend rows and the clouds-bar swatches, no sentences. Start times / Which day? ⓘ: "Sun; after “+”: sun between clouds. ★ most sun." (terrain only: "★ most sun."), Which day? adds "Greyed: more than a week ahead, a rough forecast." Breaks ⓘ: "To add one at a place, tap the profile, then “Break here”." The add-a-break dialog's ⓘ goes.
- [ ] Settings: Work offline, pace (also the trail pace dialog), map turning, high-contrast lines: one line each.
- [ ] AnalysisSection: the title's ⓘ goes. Unused strings deleted (en and de).
- [ ] `./gradlew check` green; commit.

### Task 4: Emulator, review, release
- [ ] RidgeLight_API34, release build: en light 1×, de dark 2×: Peek/Half/Full edges, handle-only (drag, tap, Back, restore from Library tab), Full's bottom, Clouds row toggling by label, every ⓘ. Restore settings, power off.
- [ ] `code-review` at high over the round; Important findings fixed test-first.
- [ ] Commit; `scripts/publish-release.sh v0.1.0-dev.7.2 …`; send the arm64 APK.
