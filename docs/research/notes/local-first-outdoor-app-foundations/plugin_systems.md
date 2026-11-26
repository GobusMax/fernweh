# Plugin and Extension System Architectures: Inspiration for a KMP Outdoor App

> Research date: 2026-11-25. About 50 web and curl calls. A usage limit interrupted the run once and it then resumed.
> Bullets marked **(search summary)** come from search-engine summaries of the named page, not from reading the page. They are lower confidence. Everything else comes from fetched pages or files.
> Project context: KMP and Compose Multiplatform, Android first, MapLibre, GPL-3.0, local-first. Plugins start as built-in Kotlin modules behind a stable, versioned API. Planned extension points: TrailAnalysis, MapSource, Router, TrailConnector, MapLayer.

---

## Q1. How mature projects structure extension points, contribution models, manifests, lifecycle and API versioning

### Takeaway
Long-lived systems share one shape:
- A **declarative manifest** gives identity, a host-version range, contributions or capabilities, and permissions.
- **Named, typed extension points** are owned by the host.
- Activation is **lazy and event-driven**.
- Every extension has an **explicit unload and cleanup path**.
- Compatibility is expressed as a **minimum host version**, sometimes with a maximum, and checked by tooling.

The most mature systems (VS Code, IntelliJ, Backstage, wanderer) are **data first**: the host knows what a plugin contributes before running any of its code.

### Cited Findings

**VS Code (extension manifest, activation, extension host)**
- `package.json` needs `engines.vscode`, which "Cannot be `*`" (for example `^1.0.0`). Other fields include `contributes` (contribution points), `activationEvents`, `extensionDependencies` (IDs of the form `${publisher}.${name}`), `extensionPack`, and `capabilities` (`untrustedWorkspaces`, `virtualWorkspaces`). — [VS Code: Extension Manifest](https://code.visualstudio.com/api/references/extension-manifest)
- `activate()` is called "only once" when a declared activation event fires. There are about 25 event types, among them `onLanguage`, `onCommand`, `onView`, `onUri`, `onCustomEditor`, `onStartupFinished`, `onChatParticipant` and `onLanguageModelTool`. — [VS Code: Activation Events](https://code.visualstudio.com/api/references/activation-events)
- Since **1.74**, contributing a command, language, view, custom editor or auth provider generates its activation event automatically ("commands contributed by your extension do not require a corresponding `onCommand` activation event declaration"). Tasks followed in 1.76. — [VS Code: Activation Events](https://code.visualstudio.com/api/references/activation-events)
- `"*"` is discouraged. `onStartupFinished` "will not slow down VS Code startup". The stated best practice is to "activate only when a user needs your extension". — [VS Code: Activation Events](https://code.visualstudio.com/api/references/activation-events)
- The Extension Host exists so "misbehaving extensions should not impact the user experience". Extensions are kept from hurting startup, slowing UI operations and modifying the UI. There are three host kinds (local Node, web, remote), and `extensionKind` (`ui` / `workspace`) states where an extension prefers to run. — [VS Code: Extension Host](https://code.visualstudio.com/api/advanced-topics/extension-host)
- UI is contributed only into **host-defined containers**: Activity Bar, Primary and Secondary Sidebars, Editor, Panel and Status Bar. The **items** are Views (tree, welcome, webview), view actions and webviews. Webviews are for "use cases that go beyond VS Code's 'native' API." — [VS Code: UX Guidelines](https://code.visualstudio.com/api/ux-guidelines/overview)
- **Proposed API** is the experimental-API mechanism. It is enabled per extension (`"enabledApiProposals"` plus `vscode.proposed.<name>.d.ts`), works only in Insiders, and is barred from Marketplace extensions. Proposals graduate into the stable API over time. — [VS Code: Using Proposed API](https://code.visualstudio.com/api/advanced-topics/using-proposed-api)

**IntelliJ Platform**
- Extension points are declared in `plugin.xml` `<extensionPoints>` with either an `interface` (plugins supply implementations, usually `@ApiStatus.OverrideOnly`) or a `beanClass` (plugins supply data via `@Attribute` fields). Consumers declare `<depends>` and register under `<extensions defaultExtensionNs=...>`. Lookup goes through `ExtensionPointName.getExtensionList()`. — [IntelliJ: Extension Points](https://plugins.jetbrains.com/docs/intellij/plugin-extension-points.html)
- **Dynamic** extension points (`dynamic="true"`) follow one rule: "extensions are enumerated on every use, and extension instances are not stored anywhere". The alternative is an `ExtensionPointListener`. `PluginException` attributes errors to the plugin that caused them. — [IntelliJ: Extension Points](https://plugins.jetbrains.com/docs/intellij/plugin-extension-points.html)
- Dynamic load and unload without restart requires: no legacy Components; only dynamic extension points; no service `overrides`; no cached state outliving the plugin (use string IDs as map keys, `SmartPsiElementPointer`); services implementing `Disposable`; and `require-restart="true"` for plugins that can't comply (for example native libraries). `DynamicPluginListener` lets a plugin cancel work before unload. Unload failures show up as `PluginClassLoader` leaks in heap dumps: "Every one of them is a memory leak … that needs to be resolved", and in production any unloading problem "will ask the user to restart the IDE". — [IntelliJ: Dynamic Plugins](https://plugins.jetbrains.com/docs/intellij/dynamic-plugins.html)

**Backstage (new frontend system: typed extension tree)**
- Each extension has an ID `[<kind>:][<namespace>][/][<name>]`, **outputs** typed by extension data refs, named **inputs** (slots), an **attachment point** (parent ID plus input), an optional `if` predicate (feature flags or permissions), a **config schema** (Standard Schema/zod), and a **factory** that "should stay lightweight, deferring expensive work through callbacks". — [Backstage: Extensions](https://backstage.io/docs/frontend-system/architecture/extensions)
- "An extension can only be attached to an input that matches its own output." Data flows child to parent. Factories run from the leaves up, and only for active extensions. — [Backstage: Extensions](https://backstage.io/docs/frontend-system/architecture/extensions)
- Most extensions are made from **blueprints**, which core and plugins export as standard shapes. Integrators enable, disable and reorder extensions by ID in `app-config` (`app.extensions`). Extensions can be **disabled by default**. Duplicate IDs are errors. Inputs can be `internal`, so only the same plugin can attach to them. — [Backstage: Extensions](https://backstage.io/docs/frontend-system/architecture/extensions)

**Home Assistant integrations**
- `manifest.json` fields:
  - `domain`: immutable and must match the directory.
  - `version`: "required for custom integrations" and must be parseable by AwesomeVersion (SemVer or CalVer). Core integrations omit it.
  - `dependencies` and `after_dependencies`: integrations to load first, or optional ones to wait for if configured.
  - `requirements`: pip strings; "Custom integrations should only include requirements that are not required by the Core".
  - `config_flow` (UI setup), `single_config_entry`, `iot_class` (`local_polling`, `cloud_push`, …), `integration_type` (`hub`, `device`, `service`, …; defaults to `hub` for custom integrations), `quality_scale`, `loggers` and `codeowners`.

  — [HA: Integration manifest](https://github.com/home-assistant/developers.home-assistant/blob/master/docs/creating_integration_manifest.md)
- The **Integration Quality Scale** has tiers. **Bronze** (UI setup, automated setup tests, basic docs; required for new integrations). **Silver** (handles auth failures, offline devices and connection errors, triggers re-auth automatically, has an active code owner). **Gold** (discovery, translations, UI reconfiguration, full test coverage). **Platinum** (full type annotations, fully async, efficient data handling). Status is tracked per rule in `quality_scale.yaml`, and tiers drop if, for example, the code owner leaves. The **Custom** tier is for community integrations: "The Home Assistant project does not review, security audit, maintain, or support third-party custom integrations." — [HA: Integration Quality Scale](https://github.com/home-assistant/developers.home-assistant/blob/master/docs/core/integration-quality-scale/index.md)

**Obsidian**
- `main.js` default-exports a `Plugin` subclass. Cleanup goes through `registerEvent` ("will automatically detach your event handler when your plugin unloads"), `registerDomEvent` and `registerInterval`. Settings use `loadData`/`saveData`, and views use `registerView`. Required manifest fields are `id`, `name`, `author`, `version`, `minAppVersion`, `description` and `isDesktopOnly` (uses Node or Electron APIs). Dependencies must be bundled. — [obsidian-api README](https://github.com/obsidianmd/obsidian-api)
- The plugin guidelines say: "Any resources created by the plugin, such as event listeners, must be destroyed or released when the plugin unloads". Plugins should use Obsidian's CSS variables, because "hardcoding the styling in the plugin code makes it impossible to modify with themes and snippets". They should avoid `innerHTML` with user input and avoid iterating all files ("inefficient, especially for large vaults"). — [Obsidian: Plugin guidelines](https://docs.obsidian.md/Plugins/Releasing/Plugin+guidelines)

**Joplin**
- On desktop, each plugin runs in its own hidden BrowserWindow process, so "if a plugin freezes or crashes, it doesn't bring down the app with it". On mobile, plugins also run in a separate process, and the editor, renderer and dialogs are WebView-based. The CLI uses Node `vm`, which is in-process. A **sandbox proxy** turns every API call into a plain message over IPC. Functions can't cross the boundary, so callbacks are replaced by string IDs (`RemoteMessenger` on mobile). The API is a thin wrapper over internal services, with platform differences injected via `PlatformImplementation`. The stated rationale is that multi-process is "safer and easier to manage", and a crash identifies which plugin caused it. — [Joplin: Plugin system spec](https://github.com/laurent22/joplin/blob/dev/readme/dev/spec/plugins.md)
- Manifest fields: `app_min_version` (required), `app_min_version_mobile` (optional), and `platforms` (`desktop`/`mobile`; the default is desktop only). — [Joplin: Plugin Manifest](https://joplinapp.org/help/api/references/plugin_manifest) (search summary)

**Logseq**
- `@logseq/libs` loads the SDK "as global namespace". The API is split into proxies (`logseq.app`, `logseq.editor`, …) plus core methods such as `ready` and `provide-ui`. No architecture details (iframe isolation, messaging) were found on the fetched page. — [@logseq/libs README](https://github.com/logseq/logseq/blob/master/libs/README.md)

**JOSM (desktop OSM editor; long-lived, older design)**
- The plugin is a JAR with manifest attributes:
  - `Plugin-Class`.
  - `Plugin-Mainversion`, the lowest JOSM version ("Do not increase … if not necessary").
  - `Plugin-Version`, `Plugin-Requires`, `Plugin-Early` and `Plugin-Stage` (load order, default 50).
  - `Plugin-Minimum-Java-Version`, `Plugin-Platform` and `Plugin-Canloadatruntime`.
  - `<josm_version>_Plugin-Url`, which serves older builds to older JOSM versions.

  The main class is a plain object with a `PluginInformation` constructor and hooks such as `mapFrameInitialized(old,new)` and `getPreferenceSetting()`. In 2017 "Main object was removed and replaced by other more modular API". — [JOSM: Developing Plugins](https://josm.openstreetmap.de/wiki/DevelopersGuide/DevelopingPlugins)

**QGIS (Python plugins, 3.44 docs)**
- `metadata.txt` fields: `qgisMinimumVersion` (required), `qgisMaximumVersion` (the repository defaults it to major.99), `experimental` (per version), `deprecated` (whole plugin), `plugin_dependencies` (pip-like, since 3.8) and `hasProcessingProvider`. Lifecycle is `classFactory(iface)` → `initGui()` → `unload()`, and `unload()` must remove everything `initGui()` added. — [QGIS Cookbook: Plugins](https://docs.qgis.org/latest/en/docs/pyqgis_developer_cookbook/plugins/plugins.html)

**OsmAnd (closest domain analogue)**
- **Built-in plugins** subclass `OsmandPlugin`, a wide in-process base class. Its hook groups:
  - Lifecycle: `init`, `disable`, `onInstall`, `isEnableByDefault`, `isPaid`, `isMarketPlugin`.
  - Map: `registerLayers`, `updateLayers`, `createWidgets`, `updateMapPresentationEnvironment`.
  - Content: `getRendererNames`, `getRouterNames`, `getSuggestedMaps`.
  - Activity: `mapActivityCreate`, `Resume`, `Pause`, `Destroy`.
  - Menus: `registerMapContextMenuActions`, `registerOptionsMenuItems`, `registerConfigureMapCategoryActions`, `buildContextMenuRows`.
  - Tracks and navigation: `getTrackPointsAnalyser`, `getOrderedLineDataSet`, `attachAdditionalInfoToRecordedTrack`, `updateLocation`, `newRouteIsCalculated`, Android Auto session hooks.
  - Search and actions: POI filters, quick actions, key assignments.
  - Preferences: `registerBooleanPreference`, `registerStringPreference`, ….

  State is `isEnabled() && !isLocked()`. — [OsmAnd source: OsmandPlugin.java](https://github.com/osmandapp/OsmAnd/blob/master/OsmAnd/src/net/osmand/plus/plugins/OsmandPlugin.java)
- **External** routes:
  - The **AIDL API** needs OsmAnd installed. It lets external apps add widgets and receive navigation and location callbacks. It is "Always supported, versionned & maintained", but "Limited number of methods" and "Not possible to pass code & UI elements to OsmAnd".
  - The **Full Library SDK** is 70–150 MB under OsmAnd's license, with "No full documentation", and its "API is Not stable".

  — [OsmAnd API & SDK](https://www.osmand.net/docs/technical/osmand-api-sdk/)

**Locus Map**
- The Locus API is "the integration surface for Locus Map on Android", a "bound-service IPC + Parcelable data model". It has two modules: `locus-api-core` ("pure Kotlin and KMP-friendly") and `locus-api-android` (AIDL and Parcelables). Add-ons can read state, push points, tracks and field notes, control recording and navigation, get periodic updates and map previews, and act as sensor adapters (Locus owns BT/USB). Versioning uses an integer `API_CODE` plus a semver `API_VERSION`, with a CHANGELOG. Locus must be installed, and the API does no map rendering. — [asamm/locus-api README](https://github.com/asamm/locus-api/blob/master/README.md)
- Broadcast intents are available for track recording and adding waypoints. — [Locus docs: public intents](https://docs.locusmap.app/doku.php/manual:advanced:locus_api:public_intents) (search summary)

**wanderer (directly relevant to TrailConnector)**
- **The runtime is confirmed as Extism.** The PocketBase backend's `db/go.mod` requires `github.com/extism/go-sdk v1.7.1` (on `tetratelabs/wazero v1.9.0`), and `plugins/sdk/go.mod` requires `github.com/extism/go-pdk v1.1.3`. The docs page itself doesn't name the runtime. — [wanderer db/go.mod](https://github.com/open-wanderer/wanderer/blob/main/db/go.mod), [wanderer plugins/sdk/go.mod](https://github.com/open-wanderer/wanderer/blob/main/plugins/sdk/go.mod)
- A plugin is a directory with `plugin.json`, `plugin.wasm` and an icon under `data/plugins`. Plugins exist so that Strava, komoot and Hammerhead need no provider-specific code in core. Manifest fields: `$schema`, `manifestVersion` ("1.0"), `id`, `type` ("Currently only `trails` is supported"), `name`, `version`, `runtime` (`type: "wasm"`, `entrypoint`), `capabilities`, `permissions`, `auth`, `configSchema`, `hostConfig` and `metadata.icons`. — [wanderer: Plugin System](https://wanderer.to/develop/plugin-system/)
- **Each capability is versioned**: `list_routes.v1`, `get_route_detail.v1`, `list_activities.v1`, `get_activity_detail.v1` and `prepare_trail_send.v1`, each mapped to an export (for example `list_routes_v1`). Sync is two-step (list, then detail), and old one-step list plugins are "no longer compatible". — [wanderer: Plugin System](https://wanderer.to/develop/plugin-system/)
- **The host owns all I/O and auth.** The single host function `wanderer.http_request` takes a named connector, never an absolute URL. Connectors are `public_api` (`fixedBaseURL`, `allowedPathPrefixes`) or `configured`. The host enforces scheme, host, port, path, redirect, TLS and IP policy, and plugin output cannot enable private-network access. OAuth2 refresh happens in the host, and refresh tokens and client secrets never reach normal sync input. State lives in `plugin_instances` (encrypted `auth`, `config.plugin`/`config.host`, `state` cursors, `status`, `last_error`, `retry_not_before`). Errors carry typed codes (`auth_failed`, `rate_limited`, …) and `retryAfterSeconds`. Each job runs in a separate worker process with frame limits and timeouts, though this is "not an OS-level sandbox for outbound network access". The only documented SDK is Go/TinyGo and it is independent of wanderer core. — [wanderer: Plugin System](https://wanderer.to/develop/plugin-system/)

**Grafana**
- "The Grafana server launches each plugin backend as a subprocess and communicates with it over gRPC" (HashiCorp go-plugin). "Plugins can't crash your Grafana process", and "Plugins only have access to the interfaces and arguments given to them". Backend capabilities: query data, resources (custom HTTP), health checks, Prometheus metrics and streaming. The SDK caches instances "until their configuration changes". — [Grafana: Backend plugins](https://grafana.com/developers/plugin-tools/key-concepts/backend-plugins/)
- The frontend sandbox (plugin JS in a separate JS context) was opt-in per plugin ID, off by default, and not applicable to Grafana Labs-signed plugins. The v13.3 docs say the public preview is **deprecated and will be removed in 13.4**. — [Grafana: Plugin frontend sandbox](https://grafana.com/docs/grafana/latest/administration/plugin-management/plugin-frontend-sandbox/), [What's new 2025-01-14](https://grafana.com/whats-new/2025-01-14-plugin-frontend-sandbox/) (search summary)

### Inferences
- **Separate the descriptor from the implementation.** VS Code's 1.74 change (contributions imply activation), Backstage's typed inputs and outputs, and wanderer's capabilities list all let the host reason about a plugin *without executing it*. In Kotlin terms: a `PluginDescriptor` data class (serializable to JSON later) that lists contributions, and a `Plugin` instantiated lazily on first use.
- **Per-capability versions** (wanderer's `.v1`) suit the planned extension points. `TrailConnector.listRoutes.v1` can change independently of `TrailAnalysis.v1`.
- OsmAnd's `OsmandPlugin` shows where a "one wide base class with ~80 hooks into internals" design ends up: powerful, but tied to `MapActivity` and other internals, so it can never leave the process. The external AIDL API is the narrow, stable counterpart. The new app should design its *built-in* API like the narrow one.
- Every system with runtime enable and disable has a host-owned cleanup contract (Obsidian `register*`, QGIS `unload`, IntelliJ `Disposable` plus dynamic-EP rules). IntelliJ's experience shows that cached plugin instances held by the host are the main cause of unload failures.

### Gaps
- `engines.vscode` enforcement behaviour on mismatch, and IntelliJ `since-build`/`until-build` semantics, were not fetched.
- The Logseq architecture (iframe sandbox, messaging) is not documented on the fetched page. The API docs at logseq.github.io/plugins were not checked.
- The Grafana `plugin.json` `grafanaDependency` field and the Angular-plugin deprecation history were not fetched.
- OsmAnd's `PluginsHelper` (registration and enabling) was not fetched.

---

## Q2. Modern approaches: WASM Component Model/WASI, Extism, Chicory/Endive, scripting runtimes, Android and Kotlin-specific options

### Takeaway
- **WASI 0.3 is final** (June 2026), with native async in the Component Model (CM).
- **Chicory is now Endive 1.0** (Bytecode Alliance, June 2026), a pure-JVM runtime that **does not support the Component Model yet**.
- **Extism's Chicory SDK is still "very experimental"**, while Extism itself is proven in production (wanderer uses its Go SDK).
- **Store rules:** Google Play allows downloaded code only if it runs in a VM or interpreter with indirect API access. Apple 2.5.2 forbids downloaded code that changes functionality, and 4.7.2 bars exposing native APIs to plug-ins. **F-Droid forbids downloading executable add-ons** unless the user explicitly opts in.
- **Not plugin systems:** Play Feature Delivery is same-developer and Play-only. AIDL is proven for separate-app add-ons but cannot inject UI.
- **Dynamic Kotlin:** Zipline (Kotlin/JS in QuickJS) works on Android and iOS, but its UI companion **Redwood is no longer under active development**.

### Cited Findings

**Component Model / WASI / WIT**
- WIT defines "only *contracts* between components". **Packages** carry semver IDs (`documentation:example@1.0.1`). **Interfaces** are named groups of types and functions. **Worlds** "describe the contract of a component" via `import` and `export` and can `include` other worlds. Types include records, variants, `list<T>`, `option<T>`, `result<T,E>` and **resources** (handles to "objects that implement an interface"). — [CM book: WIT](https://component-model.bytecodealliance.org/design/wit.html)
- WASI 0.3.0 was released on **11 June 2026**. It adds CM-native `async func`, `stream<T>` and `future<T>`, and removes `wasi:io`. Wasmtime 46 enables CM async by default, and wit-bindgen 0.46+ is needed. 0.3.1 adds `map<K,V>` (adopted 6 Aug 2026). A byteiota article dating 0.3 to Feb 2026 refers to the preview period. — [wasi.dev: WASI P3](https://wasi.dev/releases/wasi-p3), [Bytecode Alliance: WASI 0.3](https://bytecodealliance.org/articles/WASI-0.3) (search summary)

**Chicory → Endive (pure-JVM Wasm)**
- **Endive 1.0** (29 June 2026) is Chicory under the Bytecode Alliance with the "same API, same community, same codebase". Coordinates change from `com.dylibso.chicory` to `run.endive`. It passes the full WasmGC spec testsuite. **The Component Model is not supported yet** (community prototypes exist). Cranelift native compilation is in progress (not pure Java). Users include Trino (Python UDFs), a wasmCloud Java host and Reshapr (via QuickJs4J). — [foojay: Endive 1.0](https://foojay.io/today/endive-1-0-wasm/)
- Chicory supports Android instrumentation tests (API 33+). It has an interpreter, the "slow path", and an **experimental** build-time AOT that turns Wasm into Java bytecode with "competitive performance on any standard JVM". — [dylibso/chicory](https://github.com/dylibso/chicory) (search summary), [InfoQ (May 2024)](https://www.infoq.com/news/2024/05/chicory-wasm-java-interpreter)

**Extism**
- In the Extism model the **host** injects named host functions, which give a plug-in "bi-directional" access to host code. Host SDKs exist for Browser JS, C, C++, Go, Haskell, **Java/Android**, .NET, OCaml, PHP, Perl, Python, Ruby, Rust and Zig. PDKs include Rust, Go, Haskell, AssemblyScript, C, Zig and JS. — [Extism: Host functions](https://extism.org/docs/concepts/host-functions)
- **Manifest** fields:
  - `wasm` sources (`path`, `url` with headers, or raw `data`, each with an optional but "recommended" sha256 `hash`).
  - `memory.max_pages` (64 KiB pages), `max_http_response_bytes` and `max_var_bytes`.
  - Free-form `config`.
  - `allowed_hosts` (empty = block all, `null` = allow all).
  - `allowed_paths` (WASI only; empty means no file access).

  — [Extism: Manifest](https://extism.org/docs/concepts/manifest)
- The Extism **Chicory SDK** says it is "experimental … still very experimental" and recommends the Extism Java SDK for production. It has an Android module (`AndroidHttpConfig`), bytes-in/bytes-out `Plugin#call`, `ExtismHostFunction.of(...)` and per-plugin vars. No releases are published (version `999-SNAPSHOT`). — [extism/chicory-sdk](https://github.com/extism/chicory-sdk)

**Dynamic Kotlin / scripting**
- **Zipline** (Cash App) compiles Kotlin to JS and runs it in embedded **QuickJS** on Kotlin/JVM (Android API 18+) and Kotlin/Native.
  - Bridged interfaces extend `ZiplineService`. Arguments are pass-by-value via kotlinx.serialization, `ZiplineService` arguments are pass-by-reference, and `suspend` functions and `Flow<T>` are supported. Callers must `close()` services, and leaks are detected.
  - `ZiplineLoader` downloads, caches and can embed modules for offline use. The runtime must run on a **single-threaded dispatcher**.
  - **Code signing** uses Ed25519 or ECDSA P-256 with key rotation, but it trusts the host app and build server and has "no mechanism to block older signed versions with known problems".
  - It uses **unstable Kotlin compiler APIs**. Host/runtime compatibility: 0.x needs an exact match, and any 1.x runtime works with a 1.x host.

  — [cashapp/zipline README](https://github.com/cashapp/zipline)
- Cash App has said it plans to move to Wasm ("Zipline 2.0") once Kotlin Wasm support and an engine are ready. Maven Central lists 1.24.0. — [Cash App: Dynamic Kotlin with Zipline](https://code.cash.app/zipline), [Maven Central](https://central.sonatype.com/artifact/app.cash.zipline/zipline) (search summary)
- **Redwood** (Cash App's schema-driven multiplatform UI: `@Widget(id)`/`@Property(id)` data classes, generated displays for Android, iOS and web) states: "**This project is no longer under active development.**" — [cashapp/redwood README](https://github.com/cashapp/redwood)
- `quickjs-kt` is a KMP QuickJS binding (seen in results only; not evaluated). — [dokar3/quickjs-kt](https://github.com/dokar3/quickjs-kt)
- **iOS Wasm:** iOS enforces W^X, which makes JIT runtimes impractical in App Store apps. Interpreters such as **WasmKit** (Swift) and **wasm3** (C) avoid JIT. Secondary sources recommend bundling Wasm modules at submission rather than downloading them, because of 2.5.2. — [Wasm on Apple Platforms guide](https://depasqualeorg.github.io/rust-for-swift-developers/rust-and-webassembly/wasm-on-apple-platforms), [swiftwasm/WasmKit](https://github.com/swiftwasm/WasmKit), [wasm3](https://github.com/wasm3/wasm3) (search summary; secondary)

**Store and distribution rules**
- **Google Play:** "an app may not download executable code (such as dex, JAR, .so files) from a source other than Google Play. This restriction does not apply to code that runs in a virtual machine or an interpreter where either provides indirect access to Android APIs (such as JavaScript in a webview or browser)." Interpreted code "loaded at run time … must not allow potential violations of Google Play policies". An app "may not modify, replace, or update itself using any method other than Google Play's update mechanism." — [Google Play: Device and Network Abuse](https://support.google.com/googleplay/android-developer/answer/9888379?hl=en)
- **Apple 2.5.2:** apps may not "download, install, or execute code which introduces or changes features or functionality of the app, including other apps". **4.7** allows "HTML5 and JavaScript mini apps and mini games, streaming games, chatbots, and plug-ins" not embedded in the binary, with the developer "responsible for all such software". **4.7.2:** "Your app may not extend or expose native platform APIs or technologies to the software without prior permission from Apple." — [App Review Guidelines](https://developer.apple.com/app-store/review/guidelines/)
- In November 2025 Apple clarified that HTML5/JS mini apps are in 4.7 scope. 4.7.4 requires an index or manifest of hosted mini apps. — [Apple developer news](https://developer.apple.com/news/?id=7j1f99yf) (search summary), [dev.to write-up](https://dev.to/arshtechpro/apples-guideline-47-update-what-every-developer-hosting-html5-mini-apps-must-know-90) (secondary)
- **F-Droid:** "Applications must not download additional executable binary files (e.g. add-ons, auto-updates, etc.)" without explicit opt-in consent. Declining must be as easy as accepting, and the flow must explain that the user is "choosing to bypass F-Droid's checks". — [F-Droid Inclusion Policy](https://f-droid.org/docs/Inclusion_Policy/)

**Android-native mechanisms**
- **Play Feature Delivery:** requires an app bundle through Play. Feature modules take signing config and version from the base module and `implementation project(':app')`. 50 or more conditional or on-demand modules "might lead to performance issues", and feature modules shouldn't export activities. It is a size and delivery tool, **not** a third-party plugin path. — [Android: Play Feature Delivery](https://developer.android.com/guide/playcore/feature-delivery)
- **AIDL/Binder limits:** "The Binder transaction buffer has a limited fixed size, currently 1MB, which is shared by all transactions in progress for the process". Big requests should be split, and services should cap result sizes. — [Android: TransactionTooLargeException](https://developer.android.com/reference/android/os/TransactionTooLargeException)
- **Discovery of add-on apps:** on Android 11+ (target API 30+), package visibility is filtered, including "starting another app's service". Apps must declare `<queries>`, and `QUERY_ALL_PACKAGES` is subject to Play approval. — [Android: Package visibility](https://developer.android.com/training/package-visibility)
- **ServiceLoader under R8:** R8 rewrites `ServiceLoader.load(X.class)` call sites in a specific syntactic form into direct instantiation. A keep rule on the service interface disables this, and R8 skips it when the service type is in a dynamic feature split. — [kotlinx.coroutines PR #2880](https://github.com/Kotlin/kotlinx.coroutines/pull/2880), [R8 commit](https://r8.googlesource.com/r8/+/b027e3c0b123bd4a9397ff210e40293c1381d1a8) (search summary)

### Inferences
- **Wasm plugins on Android** are viable on Endive (pure JVM). Host functions make Android API access indirect, which fits Play's VM/interpreter exception. Without CM support on the JVM, start with an **Extism-style ABI** (named exports, bytes or JSON in and out, host functions, manifest limits), which is exactly what wanderer uses. Move to WIT worlds when a JVM CM implementation exists. Write the contract *as if* it were a WIT world (records, variants, results, resources), so the move is mechanical.
- **Reusing wanderer connectors** becomes plausible now that the Extism runtime is confirmed. A Kotlin host that implements `wanderer.http_request` and the manifest and permission model could in principle load wanderer's `plugin.wasm` files (TinyGo plus go-pdk) through an Extism host on Endive. Risks: the Chicory/Endive Extism SDK is experimental, and TinyGo modules may import WASI preview1. This would need a spike.
- **iOS:** separately shipped *code* plugins are effectively off the table under 2.5.2 and 4.7.2. Interpreters such as WasmKit or wasm3 make *bundled* Wasm possible, which is useful only for sharing plugin binaries across platforms. On iOS, plugins stay compiled-in or **data-only**.
- **F-Droid** (Ridge Light already ships F-Droid metadata): any downloadable code-plugin feature must be **off by default, with explicit opt-in and an F-Droid-specific consent text**. Data-only plugins (map-source or layer definitions) are not executable binaries and don't hit this rule (inference; F-Droid doesn't define this boundary).
- Several planned plugins are mostly **data**: MapSource (tile and DEM URLs plus attribution), MapLayer (avalanche bulletin = MapLibre source plus style layers plus legend), webcams (points plus image URLs plus refresh period). A **declarative plugin format** (JSON manifest plus MapLibre style fragments) would be installable at runtime and store-safe on Play, App Store and F-Droid. Only Router, TrailAnalysis (Ridge Light) and connectors with custom parsing truly need code.
- **Zipline is a design reference, not a dependency.** Copy its signed manifests, typed `ZiplineService`-like interfaces with kotlinx.serialization DTOs, explicit `close()`, and single-thread confinement. It relies on unstable compiler APIs, its UI companion Redwood is unmaintained, and its own authors point to Wasm.
- **KMP registries:** ServiceLoader is JVM-only and fragile under R8. For KMP (iOS later), a **generated or explicit registry** is safer: a KSP processor over an `@Plugin` annotation emits `BuiltInPlugins.all`, or a hand-maintained list in the app module (inference; KSP itself not researched here).

### Gaps
- No Android performance numbers for Chicory/Endive (interpreter vs AOT, startup and memory per instance).
- No evidence of a Kotlin `wit-bindgen` generator or a JVM Component Model implementation beyond "community prototypes".
- Lua on Android (LuaJ and similar), Koin or Metro multibindings and KSP registries were not researched.
- No official Apple statement specifically on Wasm interpreters. The iOS findings rest on secondary sources.

---

## Q3. Keeping a plugin API stable over years

### Takeaway
Stable ecosystems combine four things:
1. **Stability tiers in the type system**: experimental opt-in, internal, "call but don't implement", "implement but don't call".
2. **Machine-checked ABI**: API dumps in CI, plus verifiers that test real plugins against new host builds.
3. **Minimum and maximum host-version declarations** in manifests.
4. **Long, staged deprecation windows**, extended when the ecosystem lags.

Kotlin offers 1 and 2 natively (`@RequiresOptIn`, `@SubclassOptInRequired`, KGP ABI validation). ABI validation inside KGP is still marked experimental.

### Cited Findings
- **Kotlin opt-in:** `@RequiresOptIn(level = ERROR|WARNING, message = ...)` markers need BINARY or RUNTIME retention and no parameters. Consumers use `@OptIn`, propagate the marker, or opt in module-wide (`compilerOptions.optIn`). Advice to library authors:
  - **One annotation per independent feature**, and always give a `message`.
  - Use **`@SubclassOptInRequired`** when an API is "stable to call but might gain abstract members".
  - On graduation, remove the markers but keep the annotation classes as `@Deprecated`.

  Opt-in does not propagate automatically, and a signature exposing an opt-in type must itself require opt-in. — [Kotlin: Opt-in requirements](https://kotlinlang.org/docs/opt-in-requirements.html)
- **Kotlin ABI validation:** Kotlin **2.2.0 (released 23 June 2025)** began "experimenting with moving the functionality of the binary compatibility validator into the Kotlin Gradle plugin … we don't recommend using it in production yet". In 2.2.0 the tasks were `checkLegacyAbi` and `updateLegacyAbi`. — [Kotlin: What's new in 2.2.0](https://kotlinlang.org/docs/whatsnew22.html)
- The current docs use `kotlin { abiValidation { … } }` (still `@OptIn(ExperimentalAbiValidation::class)`), with `checkKotlinAbi` (runs with `check`) and `updateKotlinAbi`. Filters use `excluded`/`included` `byNames` and `annotatedWith`. KMP projects infer ABI from available targets unless `keepLocallyUnsupportedTargets = false`. `binariesSource = MAVEN_PUBLICATIONS` doesn't apply to Android or KMP-with-Android projects. — [Kotlin: Binary compatibility validation](https://kotlinlang.org/docs/gradle-binary-compatibility-validation.html)
- The standalone `Kotlin/binary-compatibility-validator` (0.15–0.16 added KLib dumps) is the predecessor. — [BCV releases](https://github.com/Kotlin/binary-compatibility-validator/releases) (search summary)
- **IntelliJ** uses `@ApiStatus.Experimental`, `@ApiStatus.Internal` ("must not be used by plugins"), `@ApiStatus.ScheduledForRemoval`, `@ApiStatus.Obsolete`, `@ApiStatus.NonExtendable` ("must not be extended, implemented, or overridden") and `@ApiStatus.OverrideOnly` ("must not be called directly"), each enforced by an inspection. **Plugin Verifier** checks binary compatibility of plugins against IDE builds in CI, and Marketplace runs it for new IDE versions. `@ApiStatus.AvailableSince` data flags APIs missing in older IDEs within the declared range. — [IntelliJ: Verifying plugin compatibility](https://plugins.jetbrains.com/docs/intellij/verifying-plugin-compatibility.html)
- JetBrains publishes per-release "notable changes" and "incompatible changes" lists (2019.* through 2026.*). — [IntelliJ: Notable API changes](https://plugins.jetbrains.com/docs/intellij/api-notable.html)
- **VS Code** keeps experimental API out of the stable surface: proposed API works only in Insiders and is barred from the Marketplace. — [VS Code: Using Proposed API](https://code.visualstudio.com/api/advanced-topics/using-proposed-api)
- **Home Assistant** deprecation policy: at least **6 months** for user-facing and **12 months** for developer-facing deprecations ("constants, helpers, entity properties, platform APIs used by custom integrations"). A repair issue is raised when user input is needed. — [HA: Deprecating](https://developers.home-assistant.io/docs/deprecating) (search summary)
- HA extends windows when the ecosystem lags: `hass.helpers` removal was pushed six months "due to the large number of custom integrations that still use them and the recent HACS v2 update". It also staggers enforcement: core integrations raise `RuntimeError` now, while custom integrations only log warnings until 2027.8. — [HA dev blog 2024-10-09](https://developers.home-assistant.io/blog/2024/10/09/extend-deprecation-hass-helpers), [HA dev blog 2026-07-21](https://developers.home-assistant.io/blog/2026/07/21/device-registry-single-config-entry) (search summary)
- **Range declarations:** JOSM says keep `Plugin-Mainversion` minimal, and the server serves older builds to older JOSM versions. QGIS auto-caps `qgisMaximumVersion` at major.99, which forces re-certification at a major bump. Locus uses an integer `API_CODE` plus a semver `API_VERSION`. wanderer uses per-capability `.v1` and additive optional fields. Zipline guarantees cross-version host/runtime interop within 1.x. — [JOSM](https://josm.openstreetmap.de/wiki/DevelopersGuide/DevelopingPlugins), [QGIS](https://docs.qgis.org/latest/en/docs/pyqgis_developer_cookbook/plugins/plugins.html), [locus-api](https://github.com/asamm/locus-api/blob/master/README.md), [wanderer](https://wanderer.to/develop/plugin-system/), [zipline](https://github.com/cashapp/zipline)

### Inferences
- **A stability toolkit for the app's `plugin-api` KMP module:**
  - Turn on `abiValidation` from day one (accepting its experimental status). The `.api`/`.klib.api` dump diff becomes a required PR review item even while all plugins are in-tree.
  - **Tiers:**
    - `@ExperimentalTrailAnalysisApi`, `@ExperimentalMapLayerApi` and so on: `RequiresOptIn`, ERROR level, one per extension point.
    - `@InternalPluginApi`, excluded from the dump via `filters.excluded.annotatedWith`.
    - `@SubclassOptInRequired` on extension-point interfaces that may gain members.
    - Prefer interfaces with default methods, and DTOs with defaulted fields, so additions are compatible.
  - **Versioning:** the descriptor carries `apiLevel: Int` (Locus-style) plus per-capability versions (`router.v1`, `trailConnector.listRoutes.v1`). The host disables plugins outside `[minApi, maxApi]` (QGIS/JOSM model) and explains why in the UI.
  - **Deprecation policy:** write it down in HA style. For example, two minor releases for in-tree plugins and 12 months once third-party plugins exist. Stage it warn → error for new plugins → removal, and keep the right to extend.
  - **Verifier analogue:** a CI job that compiles every plugin module against the API (trivial while in-tree). Later, it loads released third-party plugin artifacts against the new host.
- While plugins are compiled in, **binary** compatibility matters little. The *design* discipline (DTO-only boundary, no leaked internals, opt-in markers) is what makes the later out-of-tree step cheap, and the ABI dump enforces it.

### Gaps
- Gradle's `@Incubating` conventions and Kotlin compiler-plugin API stability were not researched.
- Obsidian's handling of breaking API changes is undocumented on the pages fetched. Its README ships types for the "latest" API only.

---

## Q4. How plugins contribute UI, settings, storage, background work and map layers, and the problems projects hit

### Takeaway
There are two families:
- **In-process, arbitrary UI** (OsmAnd built-ins, Obsidian, QGIS, JOSM, IntelliJ) is powerful but produces UI inconsistency, memory leaks on unload, and crashes or freezes that take the host down.
- **Isolated** systems (VS Code extension host, Joplin processes plus webviews, Grafana backend subprocesses, OsmAnd and Locus AIDL, wanderer Wasm workers) protect the host but limit UI to **host-defined containers and declarative contributions**, or to sandboxed webviews.

Modern practice:
- Host-owned slots with typed contributions.
- Host-rendered settings from a schema.
- Host-owned network, auth and scheduling.
- Scoped storage and cancellable lifetimes per plugin.

### Cited Findings
- **Typed slots:** Backstage extensions attach to typed **inputs**, blueprints define the standard shapes, and outputs must match inputs. VS Code limits UI to containers (Activity Bar, Sidebars, Editor, Panel, Status Bar) and items (views, actions, webviews). — [Backstage: Extensions](https://backstage.io/docs/frontend-system/architecture/extensions), [VS Code: UX Guidelines](https://code.visualstudio.com/api/ux-guidelines/overview)
- **IPC add-ons cannot inject UI:** OsmAnd AIDL makes it "Not possible to pass code & UI elements" (widgets and callbacks only). Joplin plugins can't pass functions across IPC, and callbacks become IDs. — [OsmAnd API & SDK](https://www.osmand.net/docs/technical/osmand-api-sdk/), [Joplin plugin spec](https://github.com/laurent22/joplin/blob/dev/readme/dev/spec/plugins.md)
- **In-process map plugins:** OsmAnd built-ins get `registerLayers`/`updateLayers`, `createWidgets`, context-menu rows, `getOrderedLineDataSet` (track charts), `getTrackPointsAnalyser` and preference registration helpers. The granularity is close to the new app's TrailAnalysis and MapLayer points, but bound to internal classes. — [OsmandPlugin.java](https://github.com/osmandapp/OsmAnd/blob/master/OsmAnd/src/net/osmand/plus/plugins/OsmandPlugin.java)
- **Settings from a schema:** wanderer's `configSchema[]` (with `required`) drives the host settings UI. Backstage validates per-extension config schemas. Plugin-built settings UIs: JOSM `getPreferenceSetting()`, Obsidian setting tabs, and OsmAnd `getSettingsScreenType()` plus `register*Preference`. — [wanderer](https://wanderer.to/develop/plugin-system/), [Backstage](https://backstage.io/docs/frontend-system/architecture/extensions), [JOSM](https://josm.openstreetmap.de/wiki/DevelopersGuide/DevelopingPlugins), [OsmandPlugin.java](https://github.com/osmandapp/OsmAnd/blob/master/OsmAnd/src/net/osmand/plus/plugins/OsmandPlugin.java)
- **UI consistency:** Obsidian requires its CSS variables, sentence-case settings and no redundant "settings" headings. Hardcoded styles break themes. — [Obsidian: Plugin guidelines](https://docs.obsidian.md/Plugins/Releasing/Plugin+guidelines)
- **Storage:** wanderer uses a host table `plugin_instances` with encrypted auth, split plugin and host config, and persistent cursors only. Grafana caches plugin instances "until their configuration changes". — [wanderer](https://wanderer.to/develop/plugin-system/), [Grafana backend plugins](https://grafana.com/developers/plugin-tools/key-concepts/backend-plugins/)
- **Background work:** wanderer syncs and uploads run as **host-scheduled jobs** in worker processes with timeouts, typed error codes and `retry_not_before`/`retryAfterSeconds`. HA Silver tier requires handling auth failures, offline devices and connection errors, plus automatic re-auth. — [wanderer](https://wanderer.to/develop/plugin-system/), [HA Quality Scale](https://github.com/home-assistant/developers.home-assistant/blob/master/docs/core/integration-quality-scale/index.md)
- **Crash isolation:** "Plugins can't crash your Grafana process" (subprocess plus gRPC). In Joplin a crash identifies which plugin is at fault. IntelliJ uses `PluginException` for attribution. — [Grafana](https://grafana.com/developers/plugin-tools/key-concepts/backend-plugins/), [Joplin](https://github.com/laurent22/joplin/blob/dev/readme/dev/spec/plugins.md), [IntelliJ](https://plugins.jetbrains.com/docs/intellij/plugin-extension-points.html)
- **Unload leaks:** IntelliJ dynamic unload fails whenever anything retains plugin classes, and every retained reference "is a memory leak". — [IntelliJ: Dynamic Plugins](https://plugins.jetbrains.com/docs/intellij/dynamic-plugins.html)
- **Performance and startup:** VS Code moved to implicit, contribution-driven activation and warns against `*`. Backstage factories must stay lightweight. JOSM exposes `Plugin-Early` and `Plugin-Stage`. Obsidian warns against full-vault iteration. — [VS Code](https://code.visualstudio.com/api/references/activation-events), [Backstage](https://backstage.io/docs/frontend-system/architecture/extensions), [JOSM](https://josm.openstreetmap.de/wiki/DevelopersGuide/DevelopingPlugins), [Obsidian](https://docs.obsidian.md/Plugins/Releasing/Plugin+guidelines)
- **Platform split:** Joplin plugins default to desktop only (`platforms`, `app_min_version_mobile`). Obsidian has `isDesktopOnly`. — [Joplin manifest](https://joplinapp.org/help/api/references/plugin_manifest) (search summary), [obsidian-api](https://github.com/obsidianmd/obsidian-api)
- **Sandboxing in-process UI is hard to sustain:** Grafana's frontend sandbox stayed opt-in, excluded first-party plugins, and is being removed (13.4). — [Grafana frontend sandbox](https://grafana.com/docs/grafana/latest/administration/plugin-management/plugin-frontend-sandbox/) (search summary)
- **Update churn:** HA extended `hass.helpers` removal. JOSM's 2017 `Main` removal forced plugin rewrites. HA quality tiers drop when code owners disappear, so maintenance is part of quality. — [HA blog](https://developers.home-assistant.io/blog/2024/10/09/extend-deprecation-hass-helpers), [JOSM](https://josm.openstreetmap.de/wiki/DevelopersGuide/DevelopingPlugins), [HA Quality Scale](https://github.com/home-assistant/developers.home-assistant/blob/master/docs/core/integration-quality-scale/index.md)
- **IPC payload limits** (relevant for future AIDL add-ons): the Binder buffer is 1 MB per process, shared, so full tracks or DEM tiles can't go in one call. — [TransactionTooLargeException](https://developer.android.com/reference/android/os/TransactionTooLargeException)

### Inferences
Map the planned extension points to **host-rendered, declarative contributions**:
- **TrailAnalysis** (Ridge Light). The plugin returns *data*: per-sample series or segments along the track (for example lit or shaded intervals, sun altitude) plus units, a legend and a summary. The host renders profile overlays (chart series or color bands) and map overlays (line gradient or segments). An optional panel is a small declarative tree: key-value rows, badges, a sentence, a list of time windows. The `getOrderedLineDataSet`/`getTrackPointsAnalyser` hooks in OsmAnd show that the in-process version works. This is the boundary-safe variant.
- **MapLayer and MapSource.** The plugin returns **MapLibre style-spec fragments** (sources plus layers), a legend and attribution. The host inserts them into fixed z-order slots (base, hillshade/terrain, overlay-below-labels, overlay-above-route) and owns the layer switcher and offline cache. This is the most natural declarative UI in a MapLibre app and is plain JSON, so it can later come from a data-only plugin.
- **Router.** `suspend fun route(request): RouteResult`, with profiles listed in the descriptor and the chooser generated by the host. No custom UI.
- **TrailConnector.** Copy wanderer's contract almost verbatim:
  - Two-step list and detail.
  - Typed errors with retry-after.
  - Host-owned cursors and state.
  - **Host-owned HTTP through named connectors with path allowlists**, and **host-owned OAuth**.

  A later sandboxed or Wasm connector then cannot exfiltrate tokens or reach arbitrary hosts, and wanderer-compatible plugins become a possibility.
- **Settings.** The descriptor holds a settings schema (a typed Kotlin DSL that serializes to JSON Schema-like data), rendered by the host's Compose settings screen with consistent design (the Obsidian lesson).
- **Background work.** Plugins **declare** jobs (period, network and charging constraints, max runtime). The host schedules them through WorkManager now and BGTaskScheduler on iOS later. Plugins never touch platform schedulers.
- **Arbitrary `@Composable` contributions.** Allow them only for first-party modules behind `@InternalPluginApi`. Each one is surface that can't cross a process or Wasm boundary, and it invites inconsistency. With Redwood unmaintained, there is no off-the-shelf KMP "UI across a code boundary" protocol. Keep the declarative vocabulary small and owned in-house.
- **Fault containment** while compiled in. A `PluginRuntime` wraps every call: per-plugin `SupervisorJob` scope, timeouts, exception attribution (IntelliJ `PluginException` style), and auto-disable after N failures with a user-visible notice. Never cache plugin instances outside the registry (the IntelliJ unload lesson).

### Gaps
- No primary source on real-world UI-inconsistency or crash statistics for Obsidian or QGIS plugin ecosystems.
- How Locus renders add-on-supplied map content beyond points and tracks was not researched.

---

## Q5. Which pattern best fits "compile-time modules now, separate or third-party plugins later, without a rewrite"?

### Takeaway
Build a **contribution-based, data-first plugin API** in a small KMP `plugin-api` module:
- A descriptor declares contributions, per-capability versions, permissions and a settings schema.
- Extension points exchange **serializable DTOs only**, via `suspend`/`Flow`.
- UI is **host-rendered** from declarative contributions (MapLibre style fragments, chart series, panel descriptors).
- The host owns I/O, auth, storage, scheduling and the lifecycle.

Built-in plugins are just implementations registered at compile time. The same contracts can later be served by:
- **(a)** Android add-on apps over AIDL (OsmAnd and Locus model);
- **(b)** sandboxed Wasm via an Extism-style ABI on Endive (wanderer model; Android only, opt-in for F-Droid);
- **(c)** **data-only declarative plugins** (map sources, layers, webcams), safe on every store including iOS.

None of these requires changing the extension-point interfaces.

### Cited Findings
- Systems that later added isolation without breaking plugins had **declarative contributions plus narrow typed APIs**: VS Code (contributions → activation, extension host), Backstage (typed data refs), Joplin (thin proxy over internal services) and wanderer (manifest capabilities plus one host function). — [VS Code](https://code.visualstudio.com/api/references/activation-events), [Backstage](https://backstage.io/docs/frontend-system/architecture/extensions), [Joplin](https://github.com/laurent22/joplin/blob/dev/readme/dev/spec/plugins.md), [wanderer](https://wanderer.to/develop/plugin-system/)
- "Full internals" APIs are unstable by their owners' own account (OsmAnd Full SDK: "API is Not stable"). JOSM's 2017 rework broke plugins. Narrow IPC APIs are stable but limited (OsmAnd AIDL: "versionned & maintained", no UI injection). — [OsmAnd API & SDK](https://www.osmand.net/docs/technical/osmand-api-sdk/), [JOSM](https://josm.openstreetmap.de/wiki/DevelopersGuide/DevelopingPlugins)
- Locus already splits its API into a **KMP-friendly pure-Kotlin core** and an Android AIDL/Parcelable binding: a common contract with a platform transport. — [locus-api README](https://github.com/asamm/locus-api/blob/master/README.md)
- Zipline shows typed Kotlin interfaces over a serialization boundary (`ZiplineService`, kotlinx.serialization, `suspend`/`Flow`). The same interface style can front an in-process implementation or a sandboxed one. — [zipline README](https://github.com/cashapp/zipline)
- Store and distro constraints: [Google Play policy](https://support.google.com/googleplay/android-developer/answer/9888379?hl=en), [App Review 2.5.2 and 4.7](https://developer.apple.com/app-store/review/guidelines/) and [F-Droid Inclusion Policy](https://f-droid.org/docs/Inclusion_Policy/). Runtime maturity: [Endive 1.0](https://foojay.io/today/endive-1-0-wasm/) (no CM) and [extism/chicory-sdk](https://github.com/extism/chicory-sdk) (experimental).

### Inferences: recommended architecture sketch
1. **Modules.**
   - `:plugin-api`: KMP commonMain only. Interfaces, `@Serializable` DTOs, opt-in annotations, `abiValidation` on.
   - `:plugin-host`: registry, lifecycle, permission checks, `PluginRuntime` fault containment, schema-driven settings UI, MapLibre layer slots, job scheduling bridge.
   - `:plugins:ridge-light`, `:plugins:avalanche`, `:plugins:brouter`, `:plugins:wanderer-connector`, …: each depends **only** on `:plugin-api`.

   Enforce the dependency rule in Gradle. This one rule is what lets a plugin be extracted later.
2. **Descriptor:**
   ```kotlin
   PluginDescriptor(
     id, version, apiLevel: Int, minHostApi, maxHostApi?,
     contributions = listOf(
       TrailAnalysis("sun-shade", v = 1),
       MapLayer("slf-bulletin", v = 1),
       Router("brouter", profiles = …),
       TrailConnector(caps = setOf(ListRoutesV1, GetRouteDetailV1)),
     ),
     permissions = Permissions(network = listOf(Connector("slf", baseUrl, pathPrefixes)), location = …),
     settings = settingsSchema { … },
     platforms = setOf(ANDROID, IOS),
   )
   ```
   The host reads every descriptor at startup without instantiating plugins. Activation is lazy (VS Code and Backstage model): opening an analysis panel, enabling a layer, requesting a route, running a sync.
3. **Registry.** For built-ins, use a KSP-generated or hand-written `BuiltInPlugins` list. Avoid JVM `ServiceLoader` (JVM-only, R8 caveats). Backstage-style "disabled by default" and per-plugin enable flags live in host storage.
4. **Lifecycle.** `discovered → enabled → activated → deactivated → disabled`. Each activation gets a `PluginContext` with:
   - a cancellable `CoroutineScope`,
   - scoped KV/file storage,
   - a logger,
   - `http(connector, …)`,
   - `registerJob(spec)`.

   The host owns every registration and tears it down (Obsidian, QGIS and IntelliJ lessons). No plugin instance is cached outside the registry.
5. **Boundary rules** (so out-of-process or Wasm stays possible):
   - DTOs and `suspend`/`Flow` only; no platform, UI or MapLibre types in `:plugin-api`.
   - UI is declarative: style JSON, series, panel trees.
   - The host owns network, tokens, files and scheduling.
   - Keep payloads chunkable (1 MB Binder limit; wanderer's list/detail split).
6. **Later transports, same contracts.**
   - **AIDL add-on apps (Android):** an adapter serializes the same DTOs. Discovery uses an intent action plus `<queries>`. The team already knows this model from the Ridge Light ↔ OsmAnd companion.
   - **Wasm (Android/desktop):** an Extism-style ABI on Endive. Manifest limits (`max_pages`, `allowed_hosts` → replaced by host connectors), host functions mirroring `PluginContext`, signed bundles (Zipline-style), and F-Droid opt-in consent. Move to WIT worlds when the JVM supports the Component Model. Spike running wanderer's own connector `plugin.wasm` files.
   - **Data-only plugins (all platforms):** JSON manifests for MapSource, MapLayer and webcams, installable from URL or file. Store-safe.
7. **Process.** Every new extension point starts `@Experimental…Api` (ERROR level) and graduates once two plugins use it (for example Ridge Light and the avalanche layer for TrailAnalysis/MapLayer). Review ABI dump diffs in PRs. Publish a written deprecation policy. Optionally define an HA-style quality checklist for plugins: handles offline and auth errors, has tests, has translations, has an owner.

### Gaps
- No source compares this "one contract, multiple transports" approach in another KMP app.
- No measured cost of Endive plus Extism on low-end Android devices.
- Whether a TinyGo-built wanderer `plugin.wasm` runs unchanged on the Extism Chicory/Endive host (WASI preview1 imports, Extism kernel compatibility) is unverified and needs a spike.
