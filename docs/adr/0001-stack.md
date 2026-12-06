# 0001 Stack and version policy

Status: accepted (2026-11-26, M1 step 0)

## Context
Fernweh is meant to last for years with a very small team (one developer plus an AI assistant).
The research (`docs/research/`) favoured the most boring stable Kotlin Multiplatform stack and
containing whatever is still moving.

## Decision
| Concern | Choice |
|---|---|
| Toolchain | Gradle 9.8, Kotlin 2.4.21, AGP 9.5.1, JDK 21 (`JAVA_HOME=/usr/lib/jvm/java-21-openjdk`), compileSdk 37, targetSdk 36, minSdk 26. JVM tests run on JDK 27, because maplibre-compose's desktop build needs Java 25+ ([0006](0006-map-plumbing.md)). |
| Targets | Android and JVM for every library module. The JVM target runs common tests fast and keeps a desktop app possible. iOS comes in M5. |
| Module shape | AGP 9's: `:androidApp` (application) plus KMP libraries on `com.android.kotlin.multiplatform.library`. Convention plugins live in `build-logic/`. |
| UI | Compose Multiplatform 1.12.2 with Material 3, plus Compose resources (en, de) |
| Screen state | JetBrains `lifecycle-viewmodel` 2.11.0: one `UiState` per screen, sealed actions, results instead of exceptions from the data layer |
| Navigation | Navigation 3 1.2.0: `sealed Route : NavKey` with explicitly registered serializers; one ViewModel store per back-stack entry (`lifecycle-viewmodel-navigation3` 2.11.0) |
| DI | Hand-written constructor graph. Nothing DI-specific in `:plugin-api`. |
| Database | Room 3 on bundled SQLite (see [0005](0005-database.md)) |
| Network | Ktor client, in the host only |
| Map | maplibre-compose 0.20.x, only behind `:maps`' own facade, with the OpenGL ES runtime ([0006](0006-map-plumbing.md)) |
| Quality | Android lint, detekt 1.23.8, Kotlin ABI validation for `:plugin-api`, and the plugin boundary check |
| Licences | AboutLibraries Gradle plugin 15.3.0 (Android variant, offline mode) lists the release build's libraries for About; no runtime dependency ([0011](0011-settings-and-about.md)) |

**Version policy:**
- Every version is pinned in `gradle/libs.versions.toml`.
- A version must be at least two weeks old when it is added or raised.
- Gradle plugins are applied only through the convention plugins in `build-logic`, so the whole build shares one Kotlin Gradle plugin class loader.

## Experimental and pre-release APIs in use
Keep this list current. Each entry is a place where an upstream release may break us.

- **Kotlin ABI validation** (`@ExperimentalAbiValidation`, `abiValidation()`, `checkKotlinAbi`) in `:plugin-api`.
- **Material 3 for Compose Multiplatform 1.12.2** is `1.12.0-alpha03`, the pairing JetBrains ships (Material3 1.5.0-alpha22). The stable 1.9.0 is a year older.
- **maplibre-compose** is pre-1.0, with breaking changes expected between minor versions. It is used only inside `:maps`.
- **`-Xexpect-actual-classes`** is passed in Room modules, because Room generates the `actual` of the database constructor.
- **Opt-ins in use:**
  - `@ExperimentalMaterial3Api` for TopAppBar, and TimeInput, DatePicker and DatePickerDialog (Ridge Light's start);
  - `@ExperimentalLayoutApi` for FlowRow (trail page, plugin section, recording panel, Ridge Light's sheet parts and dialogs, Settings' default pace);
  - `@ExperimentalTrailAnalysis` (ours, error level) for the trail-analysis extension point, and `@InternalPluginApi` for Ridge Light's panel;
  - `@ExperimentalCoroutinesApi` for `flatMapLatest`;
  - `@ExperimentalTestApi` for Compose UI tests (`runComposeUiTest`, v2) in `:designsystem` and `:plugins:ridgelight`.
- **navigationevent-compose 1.1.0** (`NavigationBackHandler`, for the map sheet's Back) is an early 1.x API from AndroidX.

## Consequences
- **compileSdk 37:** Compose 1.12 and lifecycle 2.11 require it. AGP installed platform 37 automatically, since the SDK licence was already accepted.
- **detekt 1.23.8:**
  - It is built with Kotlin 2.0, so its own classpath is pinned to Kotlin 2.0.21. It only parses sources.
  - It uses two Gradle APIs that Gradle 10 and 11 remove (`Configuration.setVisible`, `ReportingExtension.file`).
  - Move to detekt 2 once it is stable.
- **Gradle 9.8:** Kotlin 2.4 is officially tested up to Gradle 9.5. 9.8 works; watch the warnings.
- **Ridge Light's engine** (`net.ridgelight:core`, JVM target only) comes in through `includeBuild` of `../ridge_light`, overridable with the Gradle property `ridgelight.dir`. That is enough for Android and JVM. iOS needs Apple targets added to the engine (M5). It becomes a submodule once ridge_light has a public remote.
