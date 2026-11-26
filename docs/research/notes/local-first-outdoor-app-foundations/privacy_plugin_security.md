# Privacy and Security Models for App Plugins, and Privacy-by-Design for a Local-First Outdoor App

> Legend: sources marked "(not re-fetched in this session)" are well-established primary documents cited from prior knowledge. Their URLs and gist are reliable, but the exact wording was not re-checked on 2026-11-25.

## 1. How mature plugin ecosystems handle permissions and trust: what worked, what failed

### Takeaway
Ecosystems that run plugins in-process (VS Code, Obsidian, Home Assistant custom integrations) do not sandbox them at all. They rely on store scanning, publisher trust, kill switches and "restricted mode" defaults, and supply-chain attacks on publisher accounts and update channels (Cyberhaven 2024, GlassWorm 2025–26) repeatedly get through. Real enforcement only happens where all I/O must pass through a host-controlled boundary: Deno flags, WASM/Extism `allowed_hosts`, wanderer connectors, browser host permissions. Two models fit this app's "declare hosts + what is sent" idea closely: wanderer's connector manifest and Firefox's 2025 `data_collection_permissions`.

### Cited Findings

**Browser extensions (Chrome MV3, Firefox)**
- MV3 separates `permissions`, `optional_permissions`, `host_permissions` and `optional_host_permissions`. Optional ones are granted by the user at runtime after install. Google advises: "Consider using optional permissions wherever the functionality of your extension permits." Adding or changing match patterns triggers a warning, and "Users are more likely to trust an extension with limited warnings or when permissions are explained to them." — [Chrome: Declare permissions](https://developer.chrome.com/docs/extensions/develop/concepts/declare-permissions)
- `fetch()` from the extension service worker requires matching `host_permissions`, so network reach is tied to declared host patterns. — [Chrome: Declare permissions](https://developer.chrome.com/docs/extensions/develop/concepts/declare-permissions)
- MV3 bans remotely hosted code: "all of your extension's logic must be part of the extension package". `eval()`/`new Function()` are no longer allowed outside sandboxed iframes, and Google gives the reason as being "required to improve the security of extensions" so that reviewed code equals executed code. — [Chrome: Improve security in MV3](https://developer.chrome.com/docs/extensions/develop/migrate/improve-security)
- Since Chrome 70, users can restrict an extension's host access to "on click", "on specific sites" or "on all sites", whatever the manifest requests. — [Chromium Blog, Oct 2018: Trustworthy Chrome Extensions, by default](https://blog.chromium.org/2018/10/trustworthy-chrome-extensions-by-default.html) (not re-fetched in this session)
- **Firefox data-collection consent (most relevant precedent):** from 3 Nov 2025, all *new* Firefox extensions must declare in `manifest.json` (`browser_specific_settings.gecko.data_collection_permissions`) whether they collect or transmit personal data. Once an extension adopts the key, it must keep using it. Supported from Firefox desktop 140 and Firefox for Android 142. — [Mozilla Add-ons Blog, 23 Oct 2025](https://blog.mozilla.org/addons/2025/10/23/data-collection-consent-changes-for-new-firefox-extensions/)
- The Firefox categories include `locationInfo` ("Region, GPS coordinates, nearby things"), `authenticationInfo` (passwords, usernames), `personallyIdentifyingInfo`, `healthInfo` (e.g., heart rate), `technicalAndInteraction` (device info, usage, crash reports), plus `none`. **Required** categories appear in the install prompt and cannot be refused without cancelling the install. **Optional** categories are not shown at install and must be asked for via `permissions.request()` from a user action, and can be changed later in `about:addons`. An extension that collects nothing declares `"required": ["none"]`. — [Extension Workshop: Firefox built-in data consent](https://extensionworkshop.com/documentation/develop/firefox-builtin-data-consent/)

**VS Code**
- "The extension host has the same permissions as VS Code itself". Extensions can read/write files, make network requests and run processes. There is no sandbox. — [VS Code: Extension runtime security](https://code.visualstudio.com/docs/configure/extensions/extension-runtime-security)
- Marketplace defences:
  - every new extension and update is scanned by several AV engines and only published once the scan is clean
  - dynamic analysis in a sandboxed VM
  - verified publishers (domain ownership plus 6 months in good standing)
  - name-squatting protection
  - signature verification at install
  - secret scanning that blocks publishing
  - a blocklist: "If the extension has been installed, it's automatically uninstalled by VS Code"
  - from VS Code 1.97, a publisher-trust prompt on first install from a third-party publisher

  — [VS Code: Extension runtime security](https://code.visualstudio.com/docs/configure/extensions/extension-runtime-security)
- Workspace Trust decides "whether code in a project folder can be executed by VS Code and extensions without explicit approval" (Restricted Mode). — [VS Code: Extension runtime security](https://code.visualstudio.com/docs/configure/extensions/extension-runtime-security)

**Obsidian**
- "By default, Obsidian runs in Restricted Mode to prevent third-party code execution." Plugins are not sandboxed: "Obsidian cannot reliably restrict plugins to specific permissions or access levels". Plugins can access files, connect to the internet and install programs. — [Obsidian Help: Plugin security](https://obsidian.md/help/plugin-security)
- Obsidian now "automatically scans every plugin version for security vulnerabilities, code quality issues, and malware". Popular, featured and flagged plugins still get manual review, and results appear as a safety scorecard on each plugin page. For sensitive data it advises an independent audit. — [Obsidian Help: Plugin security](https://obsidian.md/help/plugin-security)

**Home Assistant**
- Custom integrations "are not created and/or maintained by Home Assistant" and users install them at their own risk. In January 2021 directory-traversal flaws were disclosed in HACS (fixed in 1.10.0/1.10.1) and other custom integrations. — [Home Assistant security disclosure, Jan 2021](https://www.home-assistant.io/blog/2021/01/22/security-disclosure)
- The "not tested by Home Assistant" log warning is a support disclaimer, not a review. Community members point out that HA does not review third-party integration code. — [HA community thread](https://community.home-assistant.io/t/risks-involved-with-hacs/671049); [HA community thread on warning](https://community.home-assistant.io/t/you-are-using-a-custom-integration-for-which-has-not-been-tested-by-home-assistant-this-component-might-cause-stability-problems-be-sure-to-disable-it-if-you-do-experience-issues-with-home-assistan/128929)
- One bulletin notes the issue applies to custom components loaded in-process, not to add-ons, which talk to HA through the API. That shows the in-process vs out-of-process trust boundary. — [HA Security Bulletin thread](https://community.home-assistant.io/t/security-bulletin/268456)

**Deno**
- Deno denies access by default: "a program run with Deno has no access to sensitive APIs, such as file system access, network connectivity, or environment access".
  - `--allow-net=example.com` scopes network access to listed hosts.
  - `--deny-*` overrides `--allow-*`.
  - Interactive prompts appear when a flag is missing, and a refusal throws `NotCapable`.
  - `Deno.permissions` can query, request and *revoke* permissions at runtime, so a program can drop privileges before running dependency code.

  — [Deno docs: Security and permissions](https://docs.deno.com/runtime/fundamentals/security/)
- Known escape hatches:
  - subprocesses run with their own permissions (`--allow-run=deno` lets a child start with `--allow-all`)
  - FFI runs native code in-process
  - write access plus run access allows binary replacement
  - `eval`/dynamic import run at the caller's privilege
  - the static import graph loads without permission checks
  - `-A` "turns the sandbox off entirely"

  — [Deno docs: Security and permissions](https://docs.deno.com/runtime/fundamentals/security/)

**WASM / Extism**
- In the Extism manifest, `allowed_hosts` lists the hosts a plugin may reach via the HTTP host function. "If this is empty then no hosts may be accessed." Wildcards are allowed. `allowed_paths` maps host directories to guest paths for WASI. Requests to non-matching hosts are rejected by the runtime. — [extism-manifest source (docs.rs)](https://docs.rs/extism-manifest/1.12.0/src/extism_manifest/lib.rs.html); [OCaml extism-manifest docs](https://ocaml.org/p/extism-manifest/latest/doc/Extism_manifest/index.html)
- Host functions are the only way a WASM plugin gains new capabilities. They are passed separately from the manifest when the plugin is created. — [Extism Go SDK docs](https://pkg.go.dev/github.com/extism/go-sdk)

**wanderer (closest domain match: a self-hosted trail app)**
- Each plugin ships `plugin.json` plus `plugin.wasm`. The manifest is "the security and capability contract used by the host". Key fields: `capabilities[]` (e.g., `list_routes.v1`, `get_route_detail.v1`), `permissions.network.connectors[]`, `permissions.downloads` (`maxBytes`, `contentTypes`), `auth.contexts`, `configSchema` and `hostConfig`. — [wanderer: Plugin system](https://wanderer.to/develop/plugin-system/)
- Plugins never send absolute URLs ("Absolute provider URLs are not part of the request ABI"). They name a connector and a relative path. There are two connector types:
  - `public_api`: a fixed `fixedBaseURL`, which must not include credentials, query or fragment
  - `configured`: the user or host supplies the base URL, for self-hosted services

  `allowedPathPrefixes` limits paths and defaults to `/` when empty. Optional capabilities such as `supportsCustomTLS` must be declared. — [wanderer: Plugin system](https://wanderer.to/develop/plugin-system/)
- The host validates "scheme, host, effective port, base path, path prefixes, redirect targets, TLS policy, and IP policy". "`allowPrivate`, custom CA bundles, and storage origins are host-owned settings; plugin output can never enable private-network access". Certificate verification is never disabled. — [wanderer: Plugin system](https://wanderer.to/develop/plugin-system/)
- Credentials:
  - The host does the OAuth2 flow, token exchange, storage and refresh. The plugin may get a short-lived access token, but "refresh tokens and client secrets are not included in normal sync capability input".
  - API keys are injected by the host via `placement`/`name`.
  - "Host config is never passed to plugin exports".
  - The backend "remains the only process that holds connector policy, decrypted host auth, custom CA bundles, and HTTP execution logic".

  — [wanderer: Plugin system](https://wanderer.to/develop/plugin-system/)
- Limits: `limits.maxItems` is enforced (the call fails rather than truncating), and response size and content type are bounded. Plugins run in a worker process that "protects the backend from plugin crashes and hangs" but "is not an OS-level sandbox for outbound network access". Distribution is a tar.gz plus `SHA256SUMS`, with no signature verification or trust-approval step described. — [wanderer: Plugin system](https://wanderer.to/develop/plugin-system/)

**Flatpak**
- Network access is a static all-or-nothing `--share=network`. The default is "No access to the network", but the permission is declared by the packager and the user is not prompted. — [Flatpak docs: Sandbox permissions](https://docs.flatpak.org/en/latest/sandbox-permissions.html); [LWN discussion](https://lwn.net/Articles/900551/)
- Static permissions are criticised as invisible and hard to change, and broad grants (`filesystem=home`, `filesystem=host`, `device=all`) are common. Portals give dynamic, user-mediated access, and GNOME's Alexander Larsson argues they are "the important part". — [Linux Journal](https://www.linuxjournal.com/index%2Ephp/node/1341350); [KDE Discuss](https://discuss.kde.org/t/how-would-you-like-flatpak-permissions-to-be-dealt-with/3160); [Alexander Larsson blog](https://blogs.gnome.org/alexl/?p=692)

**Android's own model**
- `INTERNET` is a normal (install-time, auto-granted) permission, so stock Android gives users no network toggle. GrapheneOS adds a user-revocable "Network" permission toggle per app. — [Android Manifest.permission reference](https://developer.android.com/reference/android/Manifest.permission#INTERNET); [GrapheneOS features: Network permission toggle](https://grapheneos.org/features#network-permission-toggle) (both not re-fetched in this session)

**Failures: permission fatigue and supply chain**
- Felt et al. (SOUPS '12): only 17% of participants paid attention to permissions during installation, 42% of lab participants did not know permissions existed, and only 3% of survey respondents answered all comprehension questions correctly. The authors concluded install-time warnings do not help most users decide well. — [Felt et al., Berkeley TR EECS-2012-26](https://www2.eecs.berkeley.edu/Pubs/TechRpts/2012/EECS-2012-26.html); [Google Research summary](https://research.google/pubs/android-permissions-user-attention-comprehension-and-behavior/)
- Habituation grows with each exposure, so limiting how often warnings appear is a direct countermeasure. — [eScholarship habituation paper](https://escholarship.org/content/qt0zm6t1dg/qt0zm6t1dg.pdf?t=mlbb0a)
- **Cyberhaven (Dec 2024):**
  - A phishing mail posing as Chrome Web Store support led to a malicious OAuth app ("Privacy Policy Extension") that got publish rights. No password theft was needed.
  - A malicious build (v24.10.4) was pushed on 25 Dec as a normal auto-update.
  - Public developer emails allowed mass targeting.
  - Scope figures conflict: 16 extensions / 600k users versus ~36 extensions / 2.6M users.

  — [TechCrunch](https://techcrunch.com/2024/12/27/cyberhaven-says-it-was-hacked-to-publish-a-malicious-update-to-its-chrome-extension); [SecurityWeek](https://www.securityweek.com/several-chrome-extensions-compromised-in-supply-chain-attack/); [TechTarget](https://www.techtarget.com/cybersecurity/news/366617636/Dozens-of-Chrome-extensions-hacked-in-threat-campaign)
- **GlassWorm (Oct 2025 → 2026):** a self-propagating campaign on Open VSX and the VS Code marketplace.
  - It hid code with invisible Unicode characters, stole Open VSX/GitHub/npm tokens and crypto wallets, and republished infected extensions with stolen credentials.
  - Waves: 7 extensions / 35.8k downloads in Oct 2025, more in Nov 2025, 4 established extensions via a hijacked publisher account in Jan 2026, 72+ more and 73 "sleeper" extensions in 2026.
  - Open VSX disputes calling it a "worm".
  - Researchers criticise Open VSX's lack of documented pre-publication scanning.

  — [Palo Alto Networks](https://www.paloaltonetworks.com/blog/security-operations/glassworm-first-self-propagating-worm-using-invisible-code-hits-openvsx-marketplace/); [SecurityWeek](https://www.securityweek.com/open-vsx-publisher-account-hijacked-in-fresh-glassworm-attack/amp/); [The Hacker News, Mar 2026](https://thehackernews.com/2026/03/glassworm-supply-chain-attack-abuses-72.html?hl=en); [CSA research note](https://labs.cloudsecurityalliance.org/research/csa-research-note-glassworm-open-vsx-transitive-dependency-a/)

### Inferences
- **The pattern:** declarative manifests only work when the host owns the I/O primitive. Chrome (host permissions gate `fetch`), Deno (runtime gates syscalls), Extism (the HTTP host function checks `allowed_hosts`) and wanderer (host executes all HTTP) enforce. VS Code, Obsidian and Home Assistant cannot, because plugins share the process and the runtime APIs.
- **Kotlin built-in modules in the same process cannot be sandboxed at runtime.** The JVM Security Manager is gone. JEP 486 (delivered in JDK 24) makes "Enabling the Security Manager in JDK 24 … an error". OpenJDK notes the permission scheme was "so complex that the Security Manager has always been disabled by default, and its use is exceedingly rare" — [JEP 486](https://openjdk.org/jeps/486). Android never offered it as a sandbox either (inference). For v1 built-in plugins, enforcement has to be *architectural*: plugin modules get no HTTP client, only a host `NetworkGateway(connectorId, path, …)` API. Back this with build-time checks: a Gradle dependency rule or ArchUnit/Konsist test forbidding Ktor/OkHttp/`java.net` imports in plugin modules. This is honest enforcement against bugs and drift, not against malice. That is fine while all plugins are first-party.
- **Adopt the wanderer connector model almost verbatim:**
  - `public_api` (fixed base URL) vs `user_configured` (user-supplied base URL: wanderer instance, own tile server)
  - path prefixes, max bytes, content types
  - host-owned TLS/private-network/redirect policy (redirects re-checked against the connector)
  - host-held credentials
- **Add Firefox-style data categories per connector.** Examples: `location.coarse`, `location.precise`, `route.geometry`, `credentials`, `none`. Mark each as required for the plugin's core function or optional, add a `trigger` (user-initiated vs automatic/background), and add a human-readable `purpose`. The host renders the settings disclosure from this manifest, so the UI can't drift from what the code actually does.
- **Future third-party plugins: two enforceable options.**
  - **(a) Separate APK over AIDL.** This fits the user's companion-app direction. The host checks via `PackageManager` that the plugin APK does *not* hold `android.permission.INTERNET`, and refuses to bind if it does, so all network calls must go through the host's gateway. This is OS-enforced (an inference from how Android gates sockets by the INTERNET permission; the PackageManager check is not verified here). Plugins should also be pinned to a signing-certificate allowlist.
  - **(b) WASM via a JVM WASM runtime** (e.g., Extism-style `allowed_hosts` plus host functions). This is capability-based and Play-compatible (interpreter exception), but F-Droid requires opt-in consent for downloaded code (see §2).
- **Supply-chain lesson:** the update channel is the attack vector, not the first install. Permission prompts did nothing against Cyberhaven or GlassWorm, because the malicious updates kept already-granted permissions. Countermeasures for a plugin registry:
  - signed plugins with publisher key pinning (a key change needs reinstall or explicit consent)
  - re-consent when an update widens hosts or data categories (Chrome-style)
  - reproducible builds
  - a remote kill/blocklist (VS Code)
  - 2FA plus no OAuth-delegated publishing for maintainers
- **Permission fatigue argues against a prompt per host.** Group prompts by plugin and purpose, show them once, just in time, at the first real use, and keep the full detail one tap away rather than in the dialog.

### Gaps
- No primary source fetched on VS Code Workspace Trust's exact Restricted Mode behaviour.
- No current (2025–26) quantitative data on Chrome Web Store malicious-extension rates.
- No primary documentation of Extism's Java/JVM (Chicory) SDK or its maturity on Android. Its suitability for KMP/Android was not verified.
- Home Assistant: no current official doc found. Sources are 2021 advisories and forum posts.
- Flatpak network portal status: not found.

## 2. Signing, review and distribution of plugins: curated vs open registries, F-Droid policy and Anti-Features, Google Play and Apple rules on downloaded code

### Takeaway
F-Droid and Google Play both allow built-in plugins without issue. Downloaded plugins are allowed on F-Droid only with explicit, opt-in, easy-to-decline consent and a warning that F-Droid's checks are bypassed. On Play, only interpreted or VM code (JS/WASM-in-interpreter) may be downloaded, never dex/JAR/.so. Apple 2.5.2 forbids downloaded code that changes functionality, except for the narrow 4.7 "HTML5/JS mini apps and plug-ins" route, which needs per-instance consent before any privacy permission is shared. F-Droid labels network use by *dependency and promotion*, not by network use itself. An app that keeps services opt-in, off by default and configurable can avoid most Anti-Features.

### Cited Findings

**F-Droid Anti-Features**
- Definitions:
  - **NonFreeNet**: the app "promote[s] or depend[s] entirely on a proprietary network service"
  - **TetheredNet**: "depends entirely on a service which is impossible (or not easy) to replace". Not applied when "a simple configuration option that allows pointing the app to a running instance" of a self-hostable alternative exists.
  - **Tracking**: "tracks you and/or reports your activity to somewhere". Not applied if the feature is opt-in, disabled by default, with informed consent and minimal personal data.
  - Others: **NonFreeAdd** ("promotes other Non-Free applications or plugins"), **NonFreeDep** (e.g., needs Google Maps), **Ads**, **KnownVuln**, **NonFreeAssets**, **DisabledAlgorithm**, **NoSourceSince**.

  Network use alone triggers no label. — [F-Droid: Anti-Features](https://f-droid.org/docs/Anti-Features/)

**F-Droid Inclusion Policy**
- Requirements:
  - all apps must be FLOSS
  - F-Droid builds from source with a fully FLOSS toolchain
  - "proprietary ad/tracking SDKs are strictly forbidden"
  - prebuilt binaries only from trusted sources

  — [F-Droid: Inclusion Policy](https://f-droid.org/docs/Inclusion_Policy/)
- **Downloaded code:** "Applications must not download additional executable binary files" without explicit consent. Consent must be opt-in, "it must not be harder to decline than to accept", and users must be clearly told that activating it bypasses F-Droid's checks. — [F-Droid: Inclusion Policy](https://f-droid.org/docs/Inclusion_Policy/)
- F-Droid "does not sign up for any API keys". Undisclosed anti-features lead to rejection, while disclosed ones are "warning indicators … without necessarily disqualifying applications". — [F-Droid: Inclusion Policy](https://f-droid.org/docs/Inclusion_Policy/)
- With reproducible builds, the F-Droid recipe points `Binaries` at the upstream APK and pins the key with `AllowedAPKSigningKeys`. "Publishing only takes place if there is a proper match", F-Droid "will never attempt to publish APKs signed by F-Droid" in this mode, and a version that doesn't verify is skipped. Alternatively, developer signatures can be extracted (`fdroid signatures`) into fdroiddata and copied onto F-Droid's unsigned build. Either way, the developer-signed APK keeps one signing key across F-Droid and Play. — [F-Droid: Reproducible Builds](https://f-droid.org/docs/Reproducible_Builds/)

**Google Play**
- Device and Network Abuse: "an app may not download executable code (such as dex, JAR, .so files) from a source other than Google Play". This "does not apply to code that runs in a virtual machine or an interpreter where either provides indirect access to Android APIs" (e.g., JS in a WebView). Interpreted code loaded at runtime (JavaScript, Python, Lua, etc.) must not "allow potential violations of Google Play policies". Third-party SDKs that download executable code are also forbidden. — [Google Play: Device and Network Abuse](https://support.google.com/googleplay/android-developer/answer/9888379)

**Apple App Store**
- **2.5.2:** apps may not "download, install, or execute code which introduces or changes features or functionality of the app". — [App Review Guidelines](https://developer.apple.com/app-store/review/guidelines/)
- **4.7:** apps may offer "HTML5 and JavaScript mini apps and mini games … and plug-ins", but the developer is responsible for that software's compliance. Sub-rules:
  - **4.7.1:** follow 5.1 privacy rules, and provide content filtering/reporting
  - **4.7.2:** "may not extend or expose native platform APIs or technologies to the software without prior permission from Apple"
  - **4.7.3:** "may not share data or privacy permissions to any individual software offered in your app without explicit user consent in each instance"
  - **4.7.4:** provide an index of the offered software with universal links
  - **4.7.5:** age-rating handling

  — [App Review Guidelines](https://developer.apple.com/app-store/review/guidelines/)

**Curated vs open registry examples**
- VS Code Marketplace: scanned, signed, verified publishers, kill switch.
- Obsidian: every version scanned, scorecard, manual review only for popular or flagged plugins.
- wanderer: tarball plus SHA256SUMS, no signature verification.
- Open VSX: criticised for no documented pre-publication scanning.

— see §1 sources: [VS Code](https://code.visualstudio.com/docs/configure/extensions/extension-runtime-security), [Obsidian](https://obsidian.md/help/plugin-security), [wanderer](https://wanderer.to/develop/plugin-system/), [CSA note](https://labs.cloudsecurityalliance.org/research/csa-research-note-glassworm-open-vsx-transitive-dependency-a/)

### Inferences
- **v1 (built-in modules only)** creates no downloaded-code issue on F-Droid, Play or iOS. Every plugin is part of the reviewed, reproducibly built APK, which is the MV3 "all logic in the package" stance.
- **Likely F-Droid labelling:**
  - *Tracking*: none, if there is no telemetry and connectors are opt-in.
  - *NonFreeNet*: plausibly applied if any built-in plugin promotes or depends on a proprietary service (e.g., a commercial tile provider, proprietary webcam aggregators, Strava/Komoot-style connectors). Avalanche bulletins from public agencies and Open-Meteo are less clear-cut. The label is a reviewer judgment.
  - *TetheredNet*: avoided by making every endpoint configurable (tile URL templates, Open-Meteo base URL, wanderer instance URL).
  - Any API-key service must take a user-supplied key, because F-Droid won't sign up for keys.

  Declaring anti-features up front in the F-Droid metadata avoids rejection. The user's repo already has F-Droid metadata.
- **Third-party plugin distribution paths:**
  - **(a) Separate FLOSS plugin APKs, each published on F-Droid.** F-Droid reviews and builds them, plugins are pinned by signing certificate, and there is no downloaded-code problem on any store. This is the cleanest path.
  - **(b) A WASM/JS plugin catalogue fetched at runtime.** Allowed on Play under the interpreter exception. On F-Droid it needs opt-in consent with a "bypasses F-Droid's checks" notice. On iOS it fits only through 4.7: no native API exposure without Apple's permission, and per-instance consent before passing location to a plugin.
- If a runtime catalogue is ever built, follow VS Code and Firefox rather than wanderer or Open VSX:
  - signed manifests plus code
  - publisher key pinning
  - re-consent on scope widening
  - a remote blocklist
  - a reproducible-build attestation for each plugin
  - review of every version (Obsidian-style automated plus manual for popular ones)

### Gaps
- Not verified: whether F-Droid reviewers apply NonFreeNet to official public-agency data feeds (avalanche services such as EAWS/SLF) or to Open-Meteo. No case examples found.
- Not verified: whether Apple would treat WASM run by an embedded interpreter as allowed under 4.7, which names "HTML5 and JavaScript" only.

## 3. Privacy by design for location data: minimisation, precision reduction, storage encryption, credential storage, backups, GDPR rights, privacy labels

### Takeaway
Treat every coordinate leaving the device as personal data. Play counts sending location to a weather API as *collection* (possibly "ephemeral"), and Open-Meteo's own server logs may hold coordinates and IPs for 90 days. So send rounded, sparse points; keep tracks on-device; encrypt secrets with Keystore-backed keys (`EncryptedSharedPreferences` is deprecated); exclude secrets and keys from Auto Backup; and hold OAuth tokens in the host with PKCE via an external browser. MASVS v2.1's PRIVACY controls (minimise, prevent identification, transparency, user control) are the checklist to verify against.

### Cited Findings

**Standards**
- OWASP MASVS v2.1.0 (Jan 2024) added the **MASVS-PRIVACY** category:
  - PRIVACY-1: minimise access to sensitive data and resources
  - PRIVACY-2: prevent identification of the user
  - PRIVACY-3: transparency about data collection and usage
  - PRIVACY-4: user control over their data

  Alongside these, STORAGE-1 requires secure storage of sensitive data and STORAGE-2 requires preventing its leakage. One third-party site says v2.1.0 was still current in Nov 2026. — [OWASP MAS: MASVS-PRIVACY](https://mas.owasp.org/checklists/MASVS-PRIVACY); [OWASP MASVS releases](https://github.com/OWASP/owasp-masvs/releases); [NowSecure on MASVS-PRIVACY](https://www.nowsecure.com/blog/2024/10/16/essential-owasp-masvs-privacy-guidelines-every-mobile-app-developer-should-know/)

**Third-party API exposure**
- **Open-Meteo terms:**
  - free use is non-commercial, capped at under 10k calls/day, 5k/hour and 600/minute
  - "we keep webserver log files that may contain sensitive information such as geographical coordinates", and IPs may be collected to prevent misuse
  - free-service logs are deleted "after a period of 90 days"
  - no cookies or tracking
  - data is under CC-BY 4.0, so attribution is required

  — [Open-Meteo Terms](https://open-meteo.com/en/terms)

**Precision reduction**
- Android approximate location is accurate to roughly 3 km², versus 3–50 m for precise. — [Android Authority](https://www.androidauthority.com/android-16-density-based-coarse-locations-3614048/)
- Android 17 (announced 26 Mar 2026) replaces the fixed 2 km grid ("in low-population areas may not be sufficiently private") with density-based coarse regions. It also adds a Jetpack **location button** for one-time, session-based precise access, a clearer Precise/Approximate choice in the dialog, and a persistent indicator when a non-system app accesses location. — [Android Developers Blog, Mar 2026](https://android-developers.googleblog.com/2026/03/location-privacy.html)

**Store rules on location**
- Apple 5.1.1(iii): "only request access to data relevant to the core functionality … only collect and use data that is required". — [App Review Guidelines](https://developer.apple.com/app-store/review/guidelines/)
- Apple 5.1.5: "notify and obtain consent before collecting, transmitting, or using location data". — [App Review Guidelines](https://developer.apple.com/app-store/review/guidelines/)
- Apple 5.1.2: disclose third-party sharing and get explicit permission. Apps may not require location services to use unrelated functionality, and data collected for one purpose may not be repurposed without further consent. — [App Review Guidelines](https://developer.apple.com/app-store/review/guidelines/)

**Local storage encryption**
- `EncryptedSharedPreferences` and `EncryptedFile` (androidx.security:security-crypto) are deprecated as of 1.1.0. The official reference points to plain SharedPreferences/File, with keys from `javax.crypto.KeyGenerator` using the `AndroidKeyStore` provider. Community migration guides use DataStore plus Google Tink, and a community fork keeps the old API. — [androidx.security.crypto reference](https://developer.android.com/reference/androidx/security/crypto/package-summary); [ProAndroidDev 2026 migration guide](https://proandroiddev.com/goodbye-encryptedsharedpreferences-a-2026-migration-guide-4b819b4a537a); [ed-george fork](https://github.com/ed-george/encrypted-shared-preferences)
- Android Keystore keys are non-exportable, can be hardware-backed (TEE/StrongBox), and can require user authentication. — [Android Keystore system](https://developer.android.com/privacy-and-security/keystore) (not re-fetched in this session)
- SQLCipher for Android (Zetetic, BSD-licensed community edition) provides full-database AES encryption and works with Room via a `SupportOpenHelperFactory`. — [sqlcipher-android](https://github.com/sqlcipher/sqlcipher-android) (not re-fetched in this session)

**Auto Backup**
- By default Auto Backup (Android 6+) backs up shared prefs, `getFilesDir()`, databases and `getExternalFilesDir()` to the user's Google Drive, up to 25 MB, end-to-end encrypted from Android 9 when a screen lock is set. Cache, code-cache and `getNoBackupFilesDir()` are always excluded. — [Android: Auto Backup](https://developer.android.com/identity/data/autobackup)
- `android:dataExtractionRules` (targeting API 31+) has separate sections:
  - `<cloud-backup disableIfNoEncryptionCapabilities="true">`
  - `<device-transfer>`
  - `<cross-platform-transfer platform="ios">` (Android 16 QPR2+)

  A missing section means that mode is fully enabled. With API 31+, `allowBackup="false"` on some OEMs disables cloud backup but **not** device-to-device transfer. Credentials: "don't store them in shared preferences or a file", use Block Store. Device-specific identifiers should be excluded. — [Android: Auto Backup](https://developer.android.com/identity/data/autobackup)

**Credentials and OAuth**
- RFC 8252 (OAuth 2.0 for Native Apps): native apps must use an external user-agent (system browser or Custom Tabs, not an embedded WebView), and public clients must use PKCE. — [RFC 8252](https://datatracker.ietf.org/doc/html/rfc8252) (not re-fetched in this session)
- RFC 9700 (OAuth 2.0 Security BCP, BCP 240, Jan 2025): "Public clients MUST use PKCE" (§2.1.1). Clients "SHOULD NOT use the implicit grant" (§2.1.2). The resource owner password credentials grant "MUST NOT be used" because it exposes the user's credentials to the client (§2.4). — [RFC 9700](https://datatracker.ietf.org/doc/html/rfc9700)
- wanderer's host-held-credential model (refresh tokens and client secrets never reach plugins) is described in §1. — [wanderer: Plugin system](https://wanderer.to/develop/plugin-system/)

**Play Data safety**
- "'Collect' means transmitting data from your app off a user's device". This includes SDKs. "Sharing" means transfer to a third party.
- Exemptions:
  - on-device-only processing
  - ephemeral processing ("stored in memory and retained for no longer than necessary to service the specific request in real-time"); profiling is never ephemeral
  - user-initiated transfers the user expects
  - end-to-end-encrypted data
  - service providers acting on the developer's instructions
- The page's own weather example: an app sending location to get weather "can treat its transient use of location as ephemeral". It is still declared on the form but not shown on the store listing.
- Apps that collect nothing must still complete the form and link a privacy policy.

— [Play Console Help: Data safety](https://support.google.com/googleplay/android-developer/answer/10787469)

**GDPR**
- GDPR does not apply to processing by a natural person in a purely personal or household activity. Recital 18 adds that it *does* apply to controllers or processors that provide the means for such processing. — [GDPR Recital 18](https://gdpr-info.eu/recitals/no-18/) (not re-fetched in this session)

### Inferences
- **Weather/avalanche minimisation recipe:**
  - Round coordinates before sending, e.g., to 2 decimals (~1.1 km latitude) or 1 decimal (~11 km) depending on model resolution.
  - Dedupe to a grid so repeated requests for the same area hit the local cache.
  - Sample a route into a few grid cells instead of sending the polyline, and mix the order or batch requests so the provider's log does not reconstruct the planned route and start time.
  - Never send altitude or time-of-day beyond what the forecast needs.

  This matters because Open-Meteo keeps coordinate logs for up to 90 days (cited above). The rounding thresholds are engineering judgment, not sourced.
- **Avalanche bulletins:** download by region or the whole bulletin (they are published per region) instead of querying by coordinate. Then zero location leaves the device. Apply the same to trail databases where bulk regional downloads exist.
- **Tiles:** tile requests inherently leak the viewed area and zoom. Mitigations:
  - offline packs (download a whole bounding box once)
  - a configurable tile server
  - disclose in the connector manifest as `location.area`
- **Permissions:** prefer approximate location plus the Android 17 location button for one-off "weather here" tasks. Precise location is only needed for recording and navigation.
- **Storage:**
  - The track and route database is the most sensitive asset. Use SQLCipher with a Keystore-wrapped random key, or at minimum rely on Android's file-based encryption and document that choice.
  - Connector secrets: AES-GCM with a non-exportable Keystore key (or Tink), stored in a `no_backup` location or excluded via `dataExtractionRules`. Keystore keys are not backed up, so restored ciphertext would be undecryptable anyway (inference). Block Store depends on Google Play services and is not an option for the F-Droid build.
- **Auto Backup policy:** decide explicitly. Either set `allowBackup=false` and provide the app's own export/import (a local, user-controlled archive), or allow backup of tracks with `disableIfNoEncryptionCapabilities="true"` and exclude credentials, caches and network logs. Write both `fullBackupContent` (≤ Android 11) and `dataExtractionRules`, including `<device-transfer>`, since a missing section means "everything".
- **OAuth connectors (e.g., wanderer, if it supports OAuth; otherwise session or API key):**
  - AppAuth-style Custom Tabs plus PKCE plus a claimed `https` redirect or private-use scheme
  - tokens held by the host
  - plugins get only short-lived access tokens, or better, the host injects auth headers and the plugin never sees the token (wanderer's API-key model)
- **GDPR:** for a local-only app with no server, the developer is likely not a controller of on-device data (inference from the household exemption plus the fact that no data reaches the developer). The third-party API operators are controllers of what they receive. Still implement:
  - export of all data (GPX/GeoJSON plus settings JSON)
  - "delete everything" (data, caches, credentials, network log)
  - per-connector "forget credentials"
  - a privacy policy naming each third-party endpoint and what it receives (required by Play even when nothing is collected)
- **Play Data safety:** most likely "Location — approximate (and/or precise) — collected, ephemeral, not shared", if third-party APIs count as service providers or user-initiated. Credentials go only to the service the user chose, which is a user-initiated transfer. Third-party API classification is a judgment call (see Gaps).
- **Apple privacy label (later):** Apple's "collect" means data transmitted off-device and retained longer than needed to serve the request. A similar "Data Not Collected" or "Location — not linked to you" outcome is plausible. Not verified this session.

### Gaps
- Apple privacy nutrition label definitions (App Store Connect "App privacy details") were not fetched.
- Whether Play treats requests to a *user-chosen* third-party API (weather, trail DB) as "sharing" or as exempt: the page does not settle it.
- No empirical source found on optimal coordinate rounding for weather APIs, or on Open-Meteo model grid resolutions (not fetched).
- SQLCipher performance impact on large track databases on Android: not researched.
- KMP-specific secure storage libraries (multiplatform-settings, KSafe, KVault, etc.) were not evaluated. An iOS Keychain counterpart is needed.

## 4. Network transparency UX: showing what is sent where, offline toggles, avoiding dark patterns in consent

### Takeaway
The best precedents are Firefox's install-time data-category prompt plus optional runtime requests, and Apple's App Privacy Report (a 7-day, per-app list of contacted domains). Research shows raw domain lists confuse users, so a network log needs to show *purpose and data category*, not just hostnames. F-Droid's own rule, that declining must not be harder than accepting, is a concrete anti-dark-pattern standard to adopt for every consent prompt.

### Cited Findings
- **Apple App Privacy Report** shows App Network Activity (domains each app contacted in the past 7 days), Website Network Activity and Most Contacted Domains. Developers can mark connections as app-initiated or user-initiated via attribution APIs. — [Apple Support: About App Privacy Report](https://support.apple.com/102188); [Apple Developer: Indicating the source of network activity](https://developer.apple.com/documentation/network/indicating-the-source-of-network-activity)
- A 2025 NDSS paper found participants "were confused about what it meant for an app to contact a domain, why there were so many domains contacted, and what the broader implications were". — [NDSS 2025 paper](https://ndss-symposium.org/wp-content/uploads/2025-81-paper.pdf)
- **Firefox:**
  - the install prompt lists *required* data categories
  - an extension declaring `none` shows "collects no data"
  - optional categories are requested at runtime from a user gesture and can be toggled later in `about:addons`
  - `technicalAndInteraction` must be optional and can be toggled in the install flow

  — [Extension Workshop: Firefox built-in data consent](https://extensionworkshop.com/documentation/develop/firefox-builtin-data-consent/)
- Chrome recommends optional permissions requested at runtime, and notes trust rises when warnings are few and explained. — [Chrome: Declare permissions](https://developer.chrome.com/docs/extensions/develop/concepts/declare-permissions)
- Android 17 adds a persistent location-access indicator that users can tap to review recent access. — [Android Developers Blog, Mar 2026](https://android-developers.googleblog.com/2026/03/location-privacy.html)
- **F-Droid consent standard:** opt-in, "it must not be harder to decline than to accept", and a clear explanation of consequences. — [F-Droid: Inclusion Policy](https://f-droid.org/docs/Inclusion_Policy/)
- Apple 5.1.2: apps "may not require users to enable system functionalities (such as … location services …) in order to access functionality" unrelated to them, and data "collected for one purpose may not be repurposed without further consent". — [App Review Guidelines](https://developer.apple.com/app-store/review/guidelines/)
- **Organic Maps** gives only a blanket statement ("DOES NOT TRACK YOU", "no collection of location or statistical or personal data"). The policy (effective 2021-04-24) does not enumerate the network requests the app makes (map downloads, servers, Wikipedia, etc.). — [Organic Maps privacy policy](https://organicmaps.app/privacy/)
- Permission-warning habituation increases with exposure (see §1). — [eScholarship](https://escholarship.org/content/qt0zm6t1dg/qt0zm6t1dg.pdf?t=mlbb0a); [Felt et al.](https://www2.eecs.berkeley.edu/Pubs/TechRpts/2012/EECS-2012-26.html)

### Inferences

**Recommended UX for the app** (synthesis of the precedents above)
1. **Per-plugin "Data & network" card** in settings, rendered from the manifest:
   - for each connector: host (or "your server: <configured URL>"), what is sent (data-category chips: "approximate location (~1 km)", "route area", "your wanderer login", "nothing personal"), when it is sent (on tap vs automatically), and a purpose sentence
   - a link to the provider's privacy policy and licence (Open-Meteo CC-BY attribution belongs here too)
2. **Just-in-time consent at first network use per plugin**, not at install or onboarding:
   - two equally weighted buttons, "Allow" and "Not now", same size and style
   - no pre-checked boxes, no "Allow all"
   - "Not now" leaves the plugin usable offline where possible
   - Remember the decision. Re-ask only if the manifest's scope widens after an update (new host or new data category), which mirrors Chrome's re-consent on permission increases.
3. **Global "Offline mode" / "No network" switch** reachable from the main screen or quick settings. It hard-blocks the host's NetworkGateway for all plugins. This is the app-level equivalent of the GrapheneOS Network toggle that stock Android lacks.
4. **Local network log**: a ring buffer of the last 7–30 days showing time, plugin, host, path *without* query values (or with coordinates shown rounded), bytes, trigger (user/automatic) and the data category.
   - Show purpose next to each entry, to avoid the "why so many domains?" confusion found in the NDSS 2025 study.
   - Keep it local, excluded from backup, clearable, and exportable for audits or bug reports.
5. **Privacy statement** that, unlike Organic Maps' blanket wording, enumerates every endpoint built-in plugins can contact and what each receives. It can be generated from the plugin manifests at build time, so the store listing, F-Droid metadata and in-app card all share one source of truth.
6. **Generic User-Agent** (e.g., `AppName/<version>`, no device model, no install ID). No stable identifiers, no analytics or crash SDKs. If crash reports are ever added, use an opt-in, user-reviewed share-sheet export rather than automatic upload. That also avoids the F-Droid *Tracking* label.

### Gaps
- Brave's and Mozilla's in-product network-transparency UIs (other than Firefox extension consent) were not researched. Mozilla Lean Data Practices was not fetched.
- OsmAnd's privacy statement and its F-Droid anti-feature labels were not fetched.
- No usability studies found on per-app network logs specifically in Android apps.
- The EDPB guidelines on deceptive design patterns (03/2022) were not fetched. They would be the authoritative EU reference for consent-dialog design.

## 5. Threat model specifics for an outdoor app: shared GPX, home location, timestamps, EXIF, privacy zones, sharing links

### Takeaway
The main real-world leak for outdoor apps is a shared track revealing home or work. Circular "privacy zones" around a fixed point are demonstrably weak: an inference attack recovered the protected location for up to 85% of Strava endpoint privacy zones, using leaked distance metadata and street-grid entry points. Protection has to happen at export time: trim *and* recompute metadata, strip timestamps, sensor data and EXIF, and avoid predictable zone geometry.

### Cited Findings
- **Strava "Edit Map Visibility"** (renamed from Privacy Zones, Aug 2021):
  - hide up to 1 mile around a chosen address (applies to past and future activities)
  - hide a set distance at the start/end of every activity wherever it starts (future uploads only)
  - hide the whole map, which also removes the activity from the Global Heatmap
  - a newer guide mentions multiple zones (home, work, friends)

  — [road.cc](https://road.cc/content/tech-news/strava-adds-privacy-features-hiding-data-285549); [Android Authority](https://androidauthority.com/how-to-hide-start-location-strava-3234283); [BikeRumor](https://bikerumor.com/strava-privacy-zones-expand-with-new-edit-map-visibility-functions/); [Tom's Guide](https://www.tomsguide.com/wellness/fitness/how-to-adjust-your-strava-privacy-settings)
- **Dhondt, Le Pochat, Voulimeneas, Joosen, Volckaert (KU Leuven), CCS 2022, "A Run a Day Won't Keep the Hacker Away":**
  - endpoint privacy zones remain vulnerable to inference attacks that combine distance information leaked in activity metadata, street-grid data and the points where routes enter the zone
  - on 1.4 M Strava activities, the attack found the protected location for up to 85% of zones
  - larger zones reduce attack performance, while sparse street grids (rural areas) make it easier

  — [Paper PDF](https://lepoch.at/files/epz-inference-attacks-ccs22.pdf); [TU Delft repository](https://repository.tudelft.nl/record/uuid:8618bbb7-f817-4ac6-a8af-5fc52104e8ce); [Dark Reading](https://www.darkreading.com/application-security/popular-fitness-apps-leak-location-data-even-when-users-set-privacy-zones); [Cycling Weekly](https://www.cyclingweekly.com/news/hackers-can-find-your-home-on-strava-even-if-you-use-privacy-settings-researchers-find)
- Hassan, Hussain and Bates (USENIX Security 2018) found 16.5% of Strava users in a month-long snapshot used endpoint privacy zones, and that the implementation was vulnerable to automated inference. Mink et al. (2022) showed humans can visually infer such zones. — [USENIX Security 2018 paper](https://www.usenix.org/conference/usenixsecurity18/presentation/hassan) (Mink et al. finding as reported in the CCS 2022 paper's related work, via the search summary)
- **Photos:** on Android 10+, location EXIF from MediaStore URIs is redacted unless the app holds `ACCESS_MEDIA_LOCATION` *and* calls `MediaStore.setRequireOriginal()`. The Android Photo Picker strips location EXIF by default. — [CommonsWare: EXIF metadata redaction](https://commonsware.com/Q/pages/chap-location-002); [Ente blog](https://ente.com/blog/tech/photo-location-on-android/); [Android Authority: Photo Picker location](https://www.androidauthority.com/android-photo-picker-location-3683074/)
- Android 17's density-based coarse location exists because a 2 km grid "in low-population areas may not be sufficiently private". The same rural-sparsity effect makes trail-based inference easier. — [Android Developers Blog, Mar 2026](https://android-developers.googleblog.com/2026/03/location-privacy.html)

### Inferences

**Threat model, ranked for this app**
1. **Shared GPX/GeoJSON** reveals home or accommodation via start/end points, daily routine via timestamps, and identity via `<metadata><author>`, device name and the `creator` attribute. Heart-rate and cadence extensions add health data.
2. **Photos attached to waypoints** leak precise EXIF GPS and capture time, and possibly the camera serial number.
3. **Third-party API logs** (weather, tiles, trail DBs) let the operator correlate IP, coordinates and time into a movement profile (Open-Meteo retains logs up to 90 days, see §3).
4. **Backups and device transfer** move the full track history to cloud storage (§3).
5. **Credential leakage** of connector tokens via logs, backups or plugin bugs.
6. **Sharing links** to trail-database instances (e.g., wanderer) expose the public or unlisted state of uploaded trails. This is the remote service's concern, but the app should show the visibility state before uploading.
7. **Physical device access:** mitigated by OS encryption, optionally by SQLCipher or an app lock.

**Recommended export/share features**
- A "Share safely" export preset, on by default:
  - trim the first and last *N* m (user-set, default ≥ 500 m)
  - strip timestamps, or shift them to relative time
  - drop HR/cadence/temperature extensions
  - drop author/device/creator metadata
  - recompute distance, duration and elevation from the *trimmed* geometry. The CCS 2022 attack used leaked distance metadata, so totals that still include hidden segments give the location away.
- **Prefer randomised, non-centred hiding:**
  - Trim a random extra distance per export (jitter).
  - If address-based zones exist, put the zone centre at a random offset from the real address and use a generous radius (≥ 1 km in rural areas, since sparse street grids help the attacker).
  - Do not hide only a circle that ends exactly at the zone boundary in a fixed pattern.
- **Photos:** use the Photo Picker. Strip EXIF on export unless the user explicitly chooses to keep location, and show what will be shared.
- **Previews:** show the exact trimmed map and the remaining metadata before any share-sheet handoff. Make "share full precision" an explicit, non-default choice.
- **Uploads to trail-database connectors:** default the remote visibility to private, show it in the upload dialog, and apply the same trimming option.

### Gaps
- Komoot's privacy-zone and "hide start/end" documentation was not fetched. Strava's current (2025–26) settings could not be confirmed. The newest sources are 2021 news plus an undated guide.
- The exact mitigation recommendations in the CCS 2022 paper were not read in the full text.
- No research found on de-anonymisation from timestamped GPX shared outside social platforms (e.g., forum posts), or on how effective timestamp shifting is.
- Strava Global Heatmap incidents (e.g., the 2018 military base exposure) were not re-sourced in this session.
