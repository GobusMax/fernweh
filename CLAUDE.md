# Working on Fernweh

## Build and test
```sh
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk      # system java is 8
./gradlew check                                     # tests (JVM, run on JDK 27), lint, detekt, ABI and plugin-boundary checks
./gradlew :androidApp:assembleDebug                 # debug APK
./gradlew :<module>:connectedAndroidDeviceTest      # instrumented tests (emulator must be running)
./gradlew :plugin-api:updateKotlinAbi               # only for deliberate plugin API changes
```
- **Ridge Light's engine:** it is built from `../ridge_light` (Gradle property `ridgelight.dir` to override). Ridge Light's AWS bench checksum `49526569eb0d5b33` must stay unchanged.
- **Emulator:** use `RidgeLight_API34` only. Never touch other AVDs. Restore any settings you change (locale, night mode, font scale).

## Conventions
- **Decisions and plans:** read `ARCHITECTURE.md` and `docs/adr/` before structural changes. A new structural decision gets a new ADR. The current milestone plan is in `docs/plans/`.
- **Network:** only `:net` opens connections (through `Gateway`). New hosts are declared as `HostRule`s, or as connectors for plugins.
- **Versions:** pinned in `gradle/libs.versions.toml`, each at least two weeks old when added. Gradle plugins are applied only through `build-logic` conventions. Keep the list of experimental APIs in ADR 0001 current.
- **Platform-free shared code:** no `java.*` or `android.*` in commonMain, and maplibre-compose types stay inside `:maps` (except `MapState`, which screens hold; ADR 0008).
- **Plugins:**
  - They return data and the host draws.
  - They have no network code. They declare connectors, and the host makes the requests.
- **Text:** user-visible strings are in Compose resources, en and de. German uses informal "du".
  - Values with units use non-breaking spaces (`&#160;`), so they wrap as a unit ("↑&#160;740&#160;m").
- **Text fields:** a field keeps its own text (local state) and reports changes. Never feed a field from asynchronous state, such as a view model's search result: the cursor jumps while typing.
- **One-time messages** (snackbars) from view models go through a buffered `Channel`, never a `SharedFlow` without replay: a message sent while no screen collects would be lost.
- **Buttons with text and icon:** use `LabeledFab`, not `ExtendedFloatingActionButton` directly (Material3 1.12 alpha leaves its label out of the accessibility tree).
- **Platform code for the JVM targets** (java.io, java.time, java.util.zip) goes in `src/jvmShared/kotlin`, compiled into both `androidMain` and `jvmMain`. It sits behind `expect fun`s or interfaces; there are no expect/actual classes.
- **Accessibility:** WCAG 2.2 AA. Every drag has a non-drag alternative, touch targets are at least 48 dp, and custom canvases get semantics.
  - **Colour:** meaning is never carried by colour alone in text, controls and icons. Classed data lines (map line, profiles, bars, legend marks) look like Ridge Light's own app by default; with "High-contrast lines" on (Settings) they also differ by pattern and reach 3:1. By default the readout, the ⓘ legends and the spoken profile say each class in words.
  - **Opt-in:** an accessibility measure that worsens the default look goes behind a Settings switch.
- **Privacy:**
  - Nothing leaves the phone without a declared connector, and consent where data categories need it.
  - The User-Agent is `Fernweh-Android/<version>`, with nothing about the user.
  - No trackers or crash SDKs.
- **Commits:** commit to `main` after each feedback round. Never commit signing material (`~/.android/fernweh-release.*`).
- **Releases:** at the end of each step and feedback round, `scripts/publish-release.sh <tag> <title> <notes>` builds the arm64 release APK, pushes `main` (here and in `../ridge_light`) and publishes a GitHub pre-release (tags `v0.1.0-dev.<step>[.<round>]`). Don't push otherwise.
