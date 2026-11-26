# Accessibility best practices for map-centric and data-visualisation-heavy mobile apps (outdoor/hiking, KMP + Compose Multiplatform + MapLibre Native)

_Research date: 2026-11-25. Scope: Kotlin Multiplatform + Compose Multiplatform (Android first), MapLibre Native, elevation profiles, coloured track overlays, avalanche/slope layers, drag route planning, GPS recording._

## 1. Standards and legal context (WCAG 2.2 / WCAG2Mobile / WCAG 3, EN 301 549, European Accessibility Act, platform guidelines)

### Takeaway
WCAG 2.2 Level AA (W3C Recommendation, Oct 2023) is the technical baseline. W3C's WCAG2Mobile draft note (May 2025) applies it to native apps, and EN 301 549 v4.1.1 (published 2 Sep 2026) also requires it. v4.1.1 is not yet cited in the Official Journal; that is expected around Jan 2027. A free, non-commercial open-source hiking app is very likely outside the EAA's scope. It is not one of the listed services, the Act explicitly excludes "online maps and mapping services" as long as essential navigation information is accessible, and microenterprises that provide services are exempt. WCAG 2.2 AA is still the right engineering target, and the map exclusion's condition points to the same design (a textual equivalent of essential route information).

### Cited Findings
- WCAG 2.2 became a W3C Recommendation on 5 Oct 2023. It adds 2.4.11 Focus Not Obscured (Minimum, AA), 2.5.7 Dragging Movements (AA), 2.5.8 Target Size (Minimum, AA), 3.2.6 Consistent Help (A), 3.3.7 Redundant Entry (A) and 3.3.8 Accessible Authentication (Minimum, AA). — [W3C: What's New in WCAG 2.2](https://www.w3.org/WAI/standards-guidelines/wcag/new-in-22/)
- 2.5.7 says: "All functionality that uses a dragging movement for operation can be achieved by a single pointer without dragging", unless dragging is essential. W3C's example is a user with hand tremor who cannot drag list items; the fix is up/down arrow buttons. — [W3C: What's New in WCAG 2.2](https://www.w3.org/WAI/standards-guidelines/wcag/new-in-22/)
- 2.5.8 says: "The size of the target for pointer inputs is at least 24 by 24 CSS pixels". Smaller targets are allowed if 24-px-diameter circles centred on them do not intersect another target or another undersized target's circle. — [W3C: What's New in WCAG 2.2](https://www.w3.org/WAI/standards-guidelines/wcag/new-in-22/)
- 2.4.11 says a focused component must not be "entirely hidden due to author-created content"; W3C's example is a sticky banner. This applies directly to bottom sheets and overlays on top of a map. — [W3C: What's New in WCAG 2.2](https://www.w3.org/WAI/standards-guidelines/wcag/new-in-22/)
- "Guidance on Applying WCAG 2.2 to Mobile Applications (WCAG2Mobile)" is a W3C Group Draft Note dated 6 May 2025, written by the Mobile Accessibility Task Force. It covers WCAG 2.2 A/AA for native, mobile-web and hybrid apps, builds on WCAG2ICT, and replaces the 2015 mobile note. — [W3C news 2025-05-06](https://www.w3.org/WAI/news/2025-05-06/wcag2mobile); [WCAG2Mobile TR](https://www.w3.org/TR/wcag2mobile/); [W3C Mobile Accessibility page](https://www.w3.org/WAI/standards-guidelines/mobile)
- What WCAG2Mobile says on specific criteria:
  - 1.3.4: "It is considered a best practice to support all available orientations".
  - 1.4.4 Resize Text, 1.4.10 Reflow and 1.4.11 Non-text Contrast are still marked "Work In Progress".
  - On text scaling, a WCAG2ICT-derived note says that where the platform cannot scale text to 200%, "authors are encouraged to meet user needs by scaling text to the extent supported by user settings in the platform".
  - Maps and diagrams are cited as content that may need a two-dimensional layout under Reflow.
  - It has no map- or chart-specific guidance under 1.1.1.
  - — [WCAG2Mobile TR](https://www.w3.org/TR/wcag2mobile/)
- WCAG 3: W3C published Working Drafts in March 2026 and September 2026 (the Explainer is dated 10 Sep 2026) and aims for two drafts a year. W3C says it is "not expected to be a completed W3C standard for a few more years", and WCAG 2.2 remains the applicable standard. — [W3C WCAG 3 Introduction](https://www.w3.org/WAI/WCAG3); [W3C news 2026-03-03](https://www.w3.org/WAI/news/2026-03-03/wcag3); [WCAG 3 Explainer 2026-09-10](https://www.w3.org/TR/2026/DNOTE-wcag-3.0-explainer-20260910/). A secondary source says a Candidate Recommendation is planned for Q4 2027 and nothing will be final before 2028; I did not find this on a W3C page. — [AbilityNet](https://abilitynet.org.uk/resources/digital-accessibility/what-expect-wcag-30-web-content-accessibility-guidelines)
- EN 301 549 v4.1.1 was published by ETSI on 2 Sep 2026. Compared with v3.2.1 it:
  - adds the six new WCAG 2.2 A/AA criteria (2.4.11, 2.5.7, 2.5.8, 3.2.6, 3.3.7, 3.3.8),
  - "significantly reworked" its User Preferences requirements,
  - adds EAA mappings in its annexes.
  
  Deque says: "Meeting WCAG 2.2 Level AA is not the same as meeting EN 301 549 v4.1.1." The OJEU citation that gives presumption of conformity was first projected for about 30 Nov 2026 and then moved to 22 Jan 2027. — [Deque, 8 Sep 2026](https://www.deque.com/blog/en-301-549-v4-1-1-is-final-what-changed-what-it-means-and-what-you-should-do/)
- v3.2.1 (based on WCAG 2.1) remains the cited harmonised standard until v4.1.1 is cited in the OJEU. — [Deque](https://www.deque.com/blog/en-301-549-v4-1-1-is-final-what-changed-what-it-means-and-what-you-should-do/); [BrowserStack](https://www.browserstack.com/blog/what-en-301-549-v4-1-1-means-for-your-accessibility-strategy/); [EC: standards and harmonisation](https://digital-strategy.ec.europa.eu/en/policies/web-accessibility-directive-standards-and-harmonisation)
- EAA (Directive (EU) 2019/882), verbatim from EUR-Lex:
  - It applies to services provided to consumers after 28 June 2025. Art. 2(2) lists e-commerce services as point (f).
  - Art. 3(30) defines e-commerce as "services provided at a distance, through websites and mobile device-based services by electronic means … at the individual request of a consumer with a view to concluding a consumer contract".
  - A microenterprise is one that "employs fewer than 10 persons and which has an annual turnover not exceeding EUR 2 million" (or meets the balance-sheet test).
  - Art. 4(5): "Microenterprises providing services shall be exempt from complying with the accessibility requirements".
  - Art. 2(4)(c) excludes "online maps and mapping services, if essential information is provided in an accessible digital manner in the case of maps intended for navigational use".
  - Art. 2(2)(c)(ii) lists "mobile device-based services including mobile applications" only as an element of passenger transport services.
  - — [EUR-Lex 32019L0882](https://eur-lex.europa.eu/legal-content/EN/TXT/?uri=CELEX:32019L0882)
- Law-firm summaries list the in-scope services as e-commerce, consumer banking, passenger transport (websites, apps, e-tickets), e-books, electronic communications and audiovisual media access. They give transition dates up to 28 June 2030 for some existing services; the sources differ on the exact transition rules. — [GT Law](https://www.gtlaw.com/en/insights/2025/7/european-accessibility-act-compliance-what-businesses-in-the-eu-market-need-to-know); [iubenda](https://www.iubenda.com/en/help/179096-eaa-compliance)
- Besides the microenterprise exemption, the EAA has "disproportionate burden" and "fundamental alteration" exemptions. The microenterprise exemption covers services but not products. — [Taylor Wessing](https://www.taylorwessing.com/en/interface/2025/accessibility/key-eu-accessibility-act-exemptions-and-the-challenges-they-pose)

### Inferences
- **EAA applicability:** A free OSS hiking app with no purchase flow is not an e-commerce, banking, transport, telecom, media or e-book service, so it is out of scope. If a paid tier or in-app purchase is added later, the purchase flow could count as an "e-commerce service" (a consumer contract concluded at a distance through a mobile app). A solo developer or small team would then most likely fall under the microenterprise exemption. This is not legal advice; national transpositions (for example Germany's BFSG) should be checked if the project ever commercialises.
- **The map exclusion matches good design:** The Art. 2(4)(c) carve-out only holds if essential navigation information is available accessibly. A text route summary, a segment list and accessible turn and waypoint announcements are exactly what an in-scope service would need, so building them keeps the project safe either way.
- **Recommended conformance target:** WCAG 2.2 A+AA as interpreted by WCAG2Mobile, plus EN 301 549 v4.1.1 clause 11 (software) items that WCAG does not cover. That means honouring platform user preferences (font size, contrast, colour inversion, reduce motion) rather than overriding them. Track WCAG 3 only for its direction (outcomes, the APCA-style contrast debate); do not design to it yet.
- **Testable artefact:** a public accessibility statement in the repo (what is supported, known limitations such as MapLibre canvas content, a feedback channel). It is not required, but it is cheap and matches EAA Annex V practice.

### Gaps
- I did not read the EAA's Annex I Section IV (service requirements), Art. 32 (transitional measures), or EN 301 549 v4.1.1's clause 11 and "User Preferences" text (the ETSI PDF was not fetched). Their exact obligations are unverified here.
- The WCAG2Mobile text for 2.5.4, 2.5.7 and 2.5.8 sat beyond the part of the page that was read. Its mobile-specific wording for drag and target size is not captured.
- I did not fetch Apple HIG (Accessibility, VoiceOver) or the Android/Material accessibility guideline pages this session, so platform guideline specifics such as Material's 48dp minimum are not re-verified here.

## 2. Accessible maps: how leading apps handle screen readers, techniques, and MapLibre Native's limits

### Takeaway
No map SDK makes rendered vector-map content meaningful to a screen reader. Apps that blind users actually rely on (Soundscape, BlindSquare, Lazarillo, Google Maps' Lens/detailed walking guidance, OsmAnd's accessibility plugin) replace the visual map with:
- lists of nearby features,
- distance and direction announcements,
- spatial-audio beacons,
- spoken turn and route guidance that keeps working with the screen locked.

MapLibre Native's own accessibility is minimal. An iOS VoiceOver bug with annotation views has been open since 2023 and a request to respect font scale has been open since 2024. The app should therefore treat the map canvas as a visual aid and build its accessible layer in Compose.

### Cited Findings
- **Soundscape (Microsoft Research):** spatial-audio cues about nearby places. It is "less turn-by-turn navigation, and more 'here is where you are now'", with user-placed audio beacons. Microsoft ended the project and released the iOS-only code on GitHub; existing installs worked until the end of August 2023. — [Microsoft Research: Soundscape](https://www.microsoft.com/en-us/research/product/soundscape/); [Microsoft Research blog: community-driven approach](https://www.microsoft.com/en-us/research/?p=905550); [TechCrunch 2022-12-13](https://techcrunch.com/2022/12/13/microsoft-sunsets-soundscape-3d-audio-app-but-will-open-source-the-code)
- **Soundscape Community** is a consortium-run continuation, iPhone-only on the App Store. — [App Store](https://apps.apple.com/app/id6449701760); [AppleVis](https://www.applevis.com/apps/ios/navigation/soundscape-community). The source is at [microsoft/soundscape](https://github.com/microsoft/soundscape); the [rcos fork](https://github.com/rcos/soundscape) notes it had to remove third-party sources and proprietary code.
- **BlindSquare:** on launch it announces nearby POIs and street crossings, within a user-adjustable radius. It does no turn-by-turn routing itself and hands destinations to Apple Maps, Google Maps or other apps. It is paid (about US$39.99). — [App Store](https://apps.apple.com/app/id500557255); [Wikipedia: GPS for the visually impaired](https://en.wikipedia.org/wiki/GPS_for_the_visually_impaired)
- **Lazarillo:** announces nearby places and street intersections as you move and works with the screen off. It is free and uses data from Google Maps, OpenStreetMap and Foursquare. — [App Store](https://apps.apple.com/app/id1139331874). One AppleVis user found it gave less speech output than BlindSquare. — [AppleVis forum](https://applevis.com/comment/129819)
- **Google Maps:**
  - In 2024 the screen-reader mode of "Lens in Maps" expanded to Android and iOS globally. It announces the name, category and distance of nearby places (ATMs, restaurants, transit). Maps had accessibility information for more than 50 million places. — [Google blog, GAAD 2024](https://blog.google/outreach-initiatives/accessibility/ai-accessibility-update-gaad-2024/)
  - "Detailed voice guidance" for walking, available since Oct 2019, gives prompts when you are heading in the right direction, approaching a busy intersection, or being rerouted. — [Google blog](https://blog.google/products/maps/better-maps-for-people-with-vision-impairments)
- **Google Maps SDK for Android** documents built-in TalkBack support: focus moves between UI elements and their names are read. — [Google Maps SDK: Enhancing Accessibility](https://developers.google.com/maps/documentation/android-sdk/accessibility)
- **OsmAnd:** an Android-only Accessibility plugin integrates with TalkBack for spoken navigation and menu guidance. Audio and haptic feedback continue with the screen off or locked, and speech rate is adjustable from 50% to 200%. On iOS, OsmAnd relies on VoiceOver. Without TalkBack it gives only on-screen text notifications. — [OsmAnd docs: Accessibility plugin](https://docs.osmand.net/docs/user/plugins/accessibility). An older community fork for blind users ("OsmAnd access") said the official app was "far from the stage of fully accessible application". — [poretsky.github.io](https://poretsky.github.io/android/osmand); see also [OSM wiki: Software/Accessibility](https://wiki.openstreetmap.org/wiki/Software/Accessibility) and [OSM wiki: Blind](https://wiki.openstreetmap.org/wiki/Blind)
- **Navia:** an Android project described as "a touchable offline map for TalkBack users", with the developer asking for feedback. The page returned HTTP 403, so only the title is verified. — [AppleVis forum](https://applevis.com/forum/android/navia-touchable-offline-map-talkback-users-developer-feedback-welcome)
- **Mapbox Maps SDK for iOS** (a proprietary relative of MapLibre) has an official VoiceOver example that manages accessibility elements for visible annotations, the user-location puck and route shields, and exposes park details. — [Mapbox docs: VoiceOver accessibility](https://docs.mapbox.com/ios/maps/examples/voice-over-accessibility/)
- **Apple MapKit:** annotations and the current-location marker are exposed to VoiceOver by default, and WWDC guidance recommends custom rotors for moving between annotations. — [accessibility-dev list, 2022](https://lists.apple.com/archives/accessibility-dev/2022/Jul/msg00000.html). Custom `MKAnnotationView`s have been reported as skipped by Full Keyboard Access even though VoiceOver works. — [Apple Developer Forums](https://developer.apple.com/forums/thread/837171)
- **MapLibre Native accessibility issues** (search of the GitHub tracker for "accessibility"; titles and metadata only):
  - [#1229 "AnnotationView VoiceOver Support"](https://github.com/maplibre/maplibre-native/issues/1229): iOS, open since Jun 2023.
  - [#3057 "Respect accessibility font scale"](https://github.com/maplibre/maplibre-native/issues/3057): Android and iOS, open since Nov 2024.
  - [#3058 "Cannot exclude compassView from VoiceOver when map is not north"](https://github.com/maplibre/maplibre-native/issues/3058): closed Dec 2024.
  - [#3923 "Accessibility Annotation Crash"](https://github.com/maplibre/maplibre-native/issues/3923): closed Nov 2025.
  - No issue mentioned TalkBack or content descriptions on Android. — [GitHub issue search](https://github.com/maplibre/maplibre-native/issues?q=is%3Aissue+accessibility)

### Inferences (concrete, testable recommendations)
1. **Treat the MapLibre view as one summarised node.** Give it a single contentDescription that updates on demand, such as "Map, centred 1.2 km north-east of Hütte X, route shown, avalanche layer on". Draw MapLibre's built-in ornaments (compass, attribution, logo) yourself as Compose overlay buttons. That avoids #3057/#3058-type problems and gives one semantics source on Android and, later, iOS via Compose Multiplatform. *Test:* a semantics test asserts exactly one node for the map plus labelled controls for zoom in/out, recenter, layers and compass/north-up.
2. **A route summary paragraph** (focusable, one swipe): distance, ascent/descent, estimated time, highest point, steepest section, share of sun/shade, avalanche-relevant exposure. This is the "essential information in an accessible digital manner" the EAA map exclusion assumes. *Test:* string snapshot test per locale.
3. **A segment list ("explore the route by swiping")**: a LazyColumn with one item per meaningful segment (by terrain or light change), e.g. "km 3.2 to 4.1, climbing 180 m, slope up to 32°, shaded until 10:40". Mark items as list items, and add custom actions that jump to the segment on the map and on the profile. This generalises the predecessor's "next change of light" action. *Test:* each item has a non-empty description, and its custom actions exist and run.
4. **"What's around me / along the route" list** (BlindSquare, Lazarillo, Lens in Maps and Soundscape patterns): POIs and junctions sorted by distance, with a direction relative to heading ("2 o'clock") or a compass point. A user setting picks clock-face or cardinal directions. A radius filter mirrors BlindSquare. Data comes from local offline OSM, which fits the local-first design.
5. **A "Where am I?" action**, reachable from any screen and also as a TalkBack custom action on the map node: elevation, nearest named feature, distance along and off the route, remaining ascent, current heading. Announce on demand; avoid chatty live regions.
6. **Recording and navigation cues that work with the screen locked** (the OsmAnd precedent): off-route, waypoint-reached and turn alerts as speech plus distinct vibration patterns from a foreground service, independent of TalkBack being on. OsmAnd's "voice only with TalkBack" limitation is a known anti-pattern. *Test:* an instrumented test that an off-route event fires both a TTS utterance and a vibration effect while the activity is stopped.
7. **Route planning without drag** (2.5.7): add waypoints by search, from a POI list, or by tapping (tap is not drag), and move them by selecting one and using nudge buttons (N/E/S/W with a step size). Reorder waypoints with up/down buttons, the exact fix W3C gives. *Test:* a Compose test builds a 3-waypoint route with only `performClick` and `performTextInput`.
8. **iOS later:** MapLibre iOS will sit inside a `UIKitView` interop container, and annotation VoiceOver (#1229) is unreliable. Keep all accessible content in Compose, outside the native map, so iOS inherits it through Compose Multiplatform's semantics mapping.
9. **Inspiration only, not required for v1:** Soundscape-style spatial-audio beacons for a waypoint or summit, using head-tracked or stereo-panned audio. The open-source Soundscape code is iOS/Swift, so it is a design reference rather than reusable code.

### Gaps
- I found no accessibility statements or screen-reader documentation for AllTrails, Komoot or Organic Maps. Their behaviour is unverified.
- Apple Maps' VoiceOver behaviour (for example, how it announces heading) was not researched this session.
- I found no source on how MapLibre Native Android's MapView (a SurfaceView/TextureView) behaves under TalkBack beyond the tracker search. I recall, unverified, that MapLibre iOS inherited Mapbox GL Native iOS's `…AccessibilityElement` classes for annotations, roads and places; check the source before relying on it.
- Navia's interaction design (forum page 403) and the FOSS4G 2026 talk "talks.osgeo.org/foss4g-2026/talk/QMWJTZ" (an accessibility-related search hit, content unread) could be worth a follow-up.
- Whether Soundscape Community has an Android version or roadmap in 2025–26 is unconfirmed.

## 3. Accessible charts: sonification, data tables, summaries, adjustable controls, Compose semantics on Canvas

### Takeaway
iOS has a system sonification and chart-description API (AXChart/AXChartDescriptor, iOS 15+, exposed as VoiceOver "Audio Graphs"). Android has no equivalent, and I found no Compose-native sonification library. The cross-platform answer is semantics, which Compose Multiplatform maps to both TalkBack and VoiceOver:
- a key-takeaways summary,
- an adjustable or "slider-like" node with meaningful steps and custom actions,
- an optional table or list view,
- optional custom sonification.

Research with blind smartphone users shows that following a line by touch stays hard even with audio and haptics, so discrete navigation and summaries matter more than free tracing.

### Cited Findings
- **Apple's API:** adopt the `AXChart` protocol and set `accessibilityChartDescriptor` to an `AXChartDescriptor` holding a title, axes, data series and a summary of key takeaways. — [Apple: Representing chart data as an audio graph](https://developer.apple.com/documentation/accessibility/representing-chart-data-as-an-audio-graph)
- **Audio graphs** typically map the x-axis to time and the y-axis to pitch. — [Apple: Audio graphs](https://developer.apple.com/documentation/accessibility/audio-graphs). WWDC21 session 10122 "Bring accessibility to charts in your app" covers audio graphs and chart descriptors, with higher pitch meaning higher values. — [WWDC21 10122](https://developer.apple.com/videos/play/wwdc2021/10122/)
- `AXChart` arrived in iOS 15; a React Native wrapper supports only x and y axes. — [react-native-ax-chart README](https://cdn.jsdelivr.net/npm/react-native-ax-chart@0.3.0/README.md)
- Audio Graphs and VoiceOver do not run in the iOS Simulator, so a physical device is needed. — [Kodeco tutorial](https://www.kodeco.com/31561694-ios-accessibility-in-swiftui-create-accessible-charts-using-audio-graphs)
- Compose gives custom layouts and Canvas drawings no automatic semantics; they must be added with semantics modifiers. — [freeCodeCamp: Accessibility in Jetpack Compose](https://www.freecodecamp.org/news/accessibility-in-jetpack-compose-comprehensive-tutorial/). A 2023 Droidcon series makes a Compose line graph accessible with focusable per-point `Box`es labelled through `Modifier.semantics { contentDescription }`. — [Droidcon: More accessible graphs with Jetpack Compose, Part 1](https://www.droidcon.com/2023/07/31/more-accessible-graphs-with-jetpack-compose-part-1-adding-content-description/)
- **ChartA11y** (University of Washington, ASSETS 2024) is a touch-based chart-exploration system designed with blind smartphone users. Its authors found that "even with immediate feedback like audio and haptics, BLVIs still frequently face challenges when following visual traces like the curve of a line". — [arXiv 2410.20545](https://arxiv.org/html/2410.20545v1); [PDF](https://faculty.washington.edu/wobbrock/pubs/assets-24.03.pdf)
- **Android, View-based prior art:** `chart-a11y` plays frequencies while dragging along a line chart, inspired by Yahoo Finance. — [GitHub amolgupta/chart-a11y](https://github.com/amolgupta/chart-a11y). I found no Compose-native sonification library and no official Android audio-graph guidance (search, Nov 2026).
- Compose Multiplatform maps semantics to native iOS accessibility objects, automatically for most Material widgets. — [Kotlin docs: iOS accessibility](https://kotlinlang.org/docs/multiplatform/compose-ios-accessibility.html)

### Inferences (concrete, testable recommendations)
1. **Elevation profile as one adjustable node.** This keeps the predecessor's pattern (`progressBarRangeInfo` + `setProgress`) and is cross-platform through Compose Multiplatform semantics.
   - `stateDescription` example: "km 4.2 of 12.5, 1,840 m, climbing 18 %, in shade until 10:40".
   - Step size should mean something (for example 100 m of distance or one segment). Avoid 1% steps on a 30 km route.
   - Custom actions: next/previous change of light, next steep section (above a threshold), highest point, next avalanche-exposed slope, next waypoint.
   - *Test:* the node has `SemanticsProperties.ProgressBarRangeInfo` and `SemanticsActions.SetProgress`, and its custom action labels match string resources. Running each action changes `stateDescription` as expected.
2. **Key-takeaways summary**, modelled on `AXChartDescriptor.summary`: the chart's contentDescription or a heading above it, for example "Elevation profile, 12.5 km, 1,120 m ascent, high point 2,340 m at km 7.8, steepest 35 % at km 6.1." Generate it from the same data model as the chart and unit-test it as plain Kotlin in commonTest.
3. **Table/list alternative:** a "Show as list" toggle that renders segments (distance, elevation, gradient, sun/shade, danger level) as rows with heading semantics. It also helps sighted users in bright sunlight and people with low vision at 200% font scale.
4. **Coloured overlays on the profile** (sun/shade, avalanche exposure) must also appear in `stateDescription` and in the list. Never encode them only as fill colour (WCAG 1.4.1 Use of Color; normative text not re-fetched this session).
5. **Optional sonification, as a later enhancement:**
   - Android: play a pitch-mapped elevation sweep (for example with `AudioTrack` or a short synthesised tone sequence), started by a custom action "Play elevation as sound".
   - iOS: implement `AXChart` on the hosting `UIViewController` via expect/actual to get native Audio Graphs.
   - Treat sonification as additive, never the only alternative, given the ChartA11y findings.
6. **Drag-to-scrub on the profile** must keep a non-drag path (2.5.7): tap a position, use step buttons, or use the adjustable semantics node.

### Gaps
- I found no evaluated comparison of sonification against tables against summaries specifically for elevation profiles.
- Accessibility of popular Compose chart libraries (for example Vico) was not researched.
- Whether Compose Multiplatform's iOS semantics mapping exposes `progressBarRangeInfo`/`setProgress` as an adjustable VoiceOver element (swipe up/down) was not confirmed. Test it on a device.
- A third-party note that Swift Charts gets an automatic Audio Graph rotor came from a low-quality source; check it against Apple's docs if it matters.

## 4. Colour and contrast: CVD-safe categorical colouring, fixed EAWS danger colours, patterns, sunlight, dark mode, dynamic colour

### Takeaway
The official EAWS colours are a hue-only encoding with almost no luminance contrast against light basemaps or between neighbouring levels (levels 1 vs 2: 1.08:1). They cannot meet WCAG 1.4.11's 3:1 for meaningful graphics on their own. Keep the hues for recognisability, but always add redundant cues:
- the level number (1–5),
- the official EAWS icons,
- dark outlines,
- optional pattern fills.

Use the same approach for sun/shade and slope colouring: luminance and dash differences first, hue second, plus a text legend and tap-to-query.

### Cited Findings
- Official EAWS danger-scale colours: Low #ccff66, Moderate #ffff00, Considerable #ff9900, High #ff0000. The downloads page lists no separate Very High colour; its icons group "High – Very high" as "Danger level 4/5". It offers dry- and wet-snow icon sets for levels 1, 2, 3, 4/5 and "No Rating" (SVG/PNG/JPG). It gives no guidance on colour vision deficiency or on combining colour, icon and number. — [EAWS downloads](https://www.avalanches.org/downloads/); [EAWS danger scale](https://www.avalanches.org/avalanche-danger-scale)
- **Level 5 (Very High):** one educational page labels it "5 VERY HIGH (checkerboard)", suggesting a pattern rather than a single colour. This is secondary; the official colours were not confirmed. — [avalanche-center.org](https://avalanche-center.org/Education/danger/eudanger.php). EAWS publishes level definitions (matrix, Aug 2025). — [EAWS matrix definitions (PDF)](https://www.avalanches.org/wp-content/uploads/2025/08/EAWS_matrix_definitions_EN.pdf). A non-official proposal document uses #800000 for a top level and should not be used. — [proposal (Google Doc)](https://docs.google.com/document/d/1iu7U-KPZbXrHc11WKatMbas-0Daph9uZ/export?format=pdf)
- **Computed for these notes** with the WCAG 2.x relative-luminance formula on the hex values above:

  | Level (colour) | vs white | vs black | vs OSM-style land #f2efe9 |
  |---|---|---|---|
  | Low (#ccff66) | 1.16:1 | 18.06:1 | 1.01:1 |
  | Moderate (#ffff00) | 1.07:1 | 19.56:1 | 1.07:1 |
  | Considerable (#ff9900) | 2.14:1 | 9.81:1 | 1.87:1 |
  | High (#ff0000) | 4.00:1 | 5.25:1 | 3.48:1 |

  Adjacent levels against each other: 1 vs 2 = 1.08:1, 2 vs 3 = 1.99:1, 3 vs 4 = 1.87:1. WCAG 1.4.11 asks for 3:1 for graphical objects needed to understand content (normative text not re-fetched this session).
- **Engeset et al. (2022, *International Journal of Disaster Risk Reduction*)** tested traffic-light palettes, map legends and map patterns for Norway's Varsom.no with participants with and without colour vision deficiency. As reported in search summaries, the Meteoalarm palette worked best, paired with symbols for colour-blind users. The full text could not be fetched (HTTP 403). — [UiT Munin record](https://munin.uit.no/handle/10037/26161); [PreventionWeb entry](https://preventionweb.net/quick/71700)
- A GIS study of EAWS forecast maps notes that colour choices significantly affect interpretation and accessibility, especially with colour vision impairment, and used contrast analysis and simulated colour-blind proofs. — [GIM International](https://www.gim-international.com/content/article/gis-based-cartographic-representation-of-avalanche-forecasts). An ISSW 2024 paper reviews colour and cartography in avalanche danger visualisation (title only seen). — [ISSW 2024 item](https://arc.lib.montana.edu/snow-science/item/1122)
- SLF (Switzerland) ran a public consultation in 2025 to make the avalanche danger scale easier to understand. — [SLF blog 2025](https://www.slf.ch/en/avalanche-bulletin-and-snow-situation/avablog/2025/26/join-in-help-make-the-avalanche-danger-scale-easier-to-understand/)
- Compose Multiplatform's Material3 `ColorScheme` has no built-in high-contrast colours. JetBrains recommends custom high-contrast light and dark palettes, switched on iOS via `UIAccessibilityDarkerSystemColorsEnabled` and its change notification, with contrast of at least 4.5:1 (7:1 suggested for custom colours and small text). — [Kotlin docs: iOS accessibility](https://kotlinlang.org/docs/multiplatform/compose-ios-accessibility.html)

### Inferences (concrete, testable recommendations)
1. **Avalanche danger layer:**
   - Keep the official EAWS hues as a semi-transparent fill, since users know them.
   - Add a dark outline around each polygon (black reaches at least 5.25:1 against every EAWS colour, which satisfies 3:1).
   - Put a level-number label ("3") at polygon label points, with a halo.
   - Offer an optional "patterns" setting with hatching that gets denser with level, using MapLibre `fill-pattern` sprites (style-spec feature, not re-verified this session).
   - The legend always shows number, term ("3 – Considerable") and the EAWS icon.
   - Tap or "describe" gives text such as "Danger level 3, considerable, above 2,000 m, dry snow".
   - *Test:* a style unit test checks each danger feature renders a label and an outline layer; contrast unit test: outline against fill ≥ 3:1.
2. **Sun/shade track colouring:** encode light by luminance and line style rather than hue alone. For example, sun is a light warm solid line and shade is a dark cool dashed line (`line-dasharray`), both with a casing (halo) line so the track keeps 3:1 against any basemap, satellite or hillshade. *Test:* compute contrast for each track colour against a set of reference basemap colours (light land, forest green, rock grey, dark-mode background, satellite mid-tone) in both themes. This extends the predecessor's WCAG contrast checks.
3. **Slope-angle layer** (conventional 30/35/40/45° bands are hue-coded): provide a numeric legend, tap-to-query ("slope 37°"), and an option for a CVD-friendlier sequential ramp. Keep band boundaries identical in every palette so the meaning doesn't change.
4. **Categorical palettes:** use a CVD-validated categorical set (for example Okabe–Ito or Paul Tol's palettes, which are well-known but not re-sourced this session) for user-chosen track and category colours. Combine colour with glyphs or dashes, and check with Android's developer option "Simulate color space" (deuteranomaly, protanomaly, tritanomaly) as a manual step.
5. **Dynamic colour (Material You):** use it only for app chrome. Never derive data encodings (danger, slope, sun/shade, track) from the wallpaper-based scheme, or contrast becomes untestable. Keep data colours as fixed tokens with explicit light and dark values and assert their contrast in tests.
6. **Outdoor sunlight:** offer a "high visibility" mode independent of system settings, with thicker lines and casings, higher-contrast basemap styling, larger labels and no low-alpha overlays. Also honour the platform contrast settings (Android high-contrast text; iOS Increase Contrast via the API JetBrains names).
7. **Dark mode:** EAWS yellows and greens read well on dark backgrounds (18–19:1 against black), but outlines must switch to light or casings to keep 3:1. Test both themes.

### Gaps
- The official Level 5 (Very High) colours are not on the EAWS downloads page. A secondary source confirms a checkerboard depiction, but not its colours (often shown as red/black), so this remains unverified. If it is a pattern, it is a precedent for using patterns, not only colour, in the danger encoding.
- The detailed recommendations of Engeset et al. (legend placement, which symbols) could not be read.
- I found no peer-reviewed thresholds for readable contrast in direct sunlight on phone screens.
- I found no source documenting Material You dynamic-colour contrast failures. Recommendation 5 is an engineering inference.

## 5. Motor and cognitive accessibility: drag alternatives, target size, timeouts, language, reduced motion, large fonts, one-handed and glove use

### Takeaway
WCAG 2.2's 2.5.7 (single-pointer alternative to every drag) and 2.5.8 (24×24 minimum; the platform's 48dp is the practical floor) apply directly to route planning by drag, profile scrubbing, map panning and sheet resizing. Android 14+ scales fonts non-linearly up to 200%. Compose `sp` handles that automatically, but layouts must be tested at maximum scale. MapLibre map labels do not follow the system font scale yet (issue #3057 is open).

### Cited Findings
- 2.5.7 Dragging Movements (single-pointer alternative; W3C's example fix is up/down reorder buttons) and 2.5.8 Target Size (24×24 CSS px, with a spacing exception). — [W3C: What's New in WCAG 2.2](https://www.w3.org/WAI/standards-guidelines/wcag/new-in-22/)
- 3.3.7 Redundant Entry: previously entered information must be auto-populated or selectable. 3.3.8 Accessible Authentication: no cognitive-function test such as memorising a password without an alternative; password managers and paste must work. — [W3C: What's New in WCAG 2.2](https://www.w3.org/WAI/standards-guidelines/wcag/new-in-22/)
- WCAG2Mobile covers 2.5.4 Motion Actuation ("provide alternatives for device motion") and 1.3.4 Orientation (supporting all orientations is "best practice"). — [WCAG2Mobile TR](https://www.w3.org/TR/wcag2mobile/)
- Android 14 non-linear font scaling:
  - It supports font scaling "up to 200%" on a non-linear curve, so large text grows less than small text.
  - Text in `sp` gets this automatically.
  - Don't use `sp` for padding: "4sp + 20sp might not equal 24sp".
  - Convert with `TypedValue.applyDimension()` / `deriveDimension()`, and avoid `Configuration.fontScale` and `DisplayMetrics.scaledDensity` maths ("no longer accurate").
  - Define line height in `sp`.
  - Test with the maximum font size enabled.
  - — [Android 14 features: Non-linear font scaling](https://developer.android.com/about/versions/14/features#non-linear-font-scaling)
- MapLibre Native issue [#3057 "Respect accessibility font scale"](https://github.com/maplibre/maplibre-native/issues/3057) (Android and iOS) is open, so map label text currently ignores the system font setting.
- Compose Multiplatform on iOS supports Full Keyboard Access (Tab to move, Space to activate) and AssistiveTouch with a mouse or trackpad. — [Kotlin docs: iOS accessibility](https://kotlinlang.org/docs/multiplatform/compose-ios-accessibility.html)
- OsmAnd lets users set speech rate from 50% to 200% for spoken guidance, a precedent for user-controlled announcement pacing. — [OsmAnd docs](https://docs.osmand.net/docs/user/plugins/accessibility)

### Inferences (concrete, testable recommendations)
1. **Drag inventory with a single-pointer alternative for each:**
   - Map pan/zoom: on-screen zoom +/- buttons, "centre on me", "fit route", search-to-location. Tap-based panning is optional.
   - Route planning: tap to add, search or POI list to add, select-then-nudge or "move to my location" to move a waypoint, up/down buttons to reorder.
   - Profile scrubbing: tap, step buttons, and the adjustable semantics node.
   - Bottom sheet: tap the handle to cycle states, with expand/collapse semantics actions.
   - Map rotation and tilt: a "north up" button.
   - *Test:* a Compose test per feature completes the task using only clicks, text input and semantics actions, with no `performTouchInput { swipe… }`.
2. **Targets:** 48dp minimum for all controls; primary recording controls (start/pause/stop, waypoint) 56–64dp and widely spaced for glove and cold-hand use. Map features that are too small to tap get the "equivalent control" route through the POI/segment lists. ATF's touch-target check (section 6) enforces the 48dp floor. The glove-specific sizes are an inference; I found no source.
3. **Large fonts:** test every screen at 200% on Android 14+ and at the largest iOS accessibility Dynamic Type size later. In Compose tests, override the font scale (for example `DeviceConfigurationOverride.FontScale(2f)` in compose ui-test; API name from memory, verify) and assert there is no truncation on critical text and that the content scrolls.

   Because of MapLibre #3057, scale map label size yourself in the style (`text-size` multiplied by a factor derived from the platform font setting). The predecessor's large-font layouts carry over.
4. **Timeouts:** no auto-dismissing toasts or snackbars for safety-relevant information (off-route, low battery, danger level). Use Android's recommended accessibility timeout (`AccessibilityManager.getRecommendedTimeoutMillis`; recalled, not verified this session) for any transient UI. Recording must never time out.
5. **Reduced motion:** when the system's "remove animations" (Android) or Reduce Motion (iOS) is on, replace animated camera fly-tos with instant jumps and disable decorative transitions. *Test:* a unit test that the camera move strategy depends on the reduce-motion flag. Platform APIs not fetched this session.
6. **Cognitive load and simple language:**
   - Use the official EAWS terms (Low, Moderate, Considerable, High, Very high) with numbers.
   - Write plain-language summaries ("Steep and in shade until 11:00 – icy risk") alongside technical values.
   - Keep the layout predictable, with consistent placement of help and "About" (3.2.6).
   - Avoid jargon in German and English strings.
   - Confirm destructive actions (delete track) with an undo option instead of extra dialogs.
7. **One-handed use:** put primary actions in the bottom third. Volume keys already adjust the focused profile node under TalkBack. Support landscape and portrait (1.3.4) without losing the recording controls.
8. **Motion actuation (2.5.4):** if "shake to report" or compass-by-device-orientation is ever added, provide a button alternative and a way to turn motion off.

### Gaps
- I found no authoritative source on target sizes for glove use or cold, wet hands.
- The exact Compose API names for font-scale override in tests and Android's recommended-timeout API were not re-verified this session.
- No research was found on cognitive accessibility specifically for avalanche or terrain risk communication beyond the SLF 2025 consultation.

## 6. Testing: Compose semantics tests, ATF, Accessibility Scanner, Espresso checks, Compose Multiplatform on iOS (VoiceOver status), manual testing, involving disabled users

### Takeaway
Use a layered approach:
1. Semantics assertions in Compose UI tests, which can live in commonTest with `runComposeUiTest`.
2. Accessibility Test Framework checks through `enableAccessibilityChecks()` (Compose 1.8+, instrumented, API 34+, not Robolectric).
3. iOS `XCUIApplication.performAccessibilityAudit()` once the iOS target exists.
4. Manual Accessibility Scanner passes.
5. Scripted TalkBack and VoiceOver walkthroughs on real devices.
6. Feedback from blind, low-vision and motor-impaired hikers.

Compose Multiplatform's iOS accessibility works for basic VoiceOver reading and navigation but is officially described as early-stage, so plan device testing rather than trusting parity.

### Cited Findings
- **Compose and ATF:**
  - Add the `ui-test-junit4-accessibility` dependency, then call `enableAccessibilityChecks()` on the `AndroidComposeTestRule`. Checks run on actions, or explicitly with `tryPerformAccessibilityChecks()`. Available from Compose 1.8.0. — [Android: Compose accessibility testing](https://developer.android.com/develop/ui/compose/accessibility/testing)
  - The validator runs before every action expected to change the UI, needs API 34+, and "currently does not work on Robolectric". — [androidx.compose.ui.test.junit4.accessibility reference](https://developer.android.com/reference/kotlin/androidx/compose/ui/test/junit4/accessibility/package-summary); [androidx.compose.ui.test.accessibility reference](https://developer.android.com/reference/kotlin/androidx/compose/ui/test/accessibility/package-summary)
  - For the `runComposeUiTest` API there is `ComposeUiTest.enableAccessibilityChecks(accessibilityValidator)`. — [ComposeUiTest reference](https://developer.android.com/reference/kotlin/androidx/compose/ui/test/ComposeUiTest)
- **View-based testing** (Espresso `AccessibilityChecks`, Accessibility Scanner) is documented separately. — [Android: Test your app's accessibility (Views)](https://developer.android.com/guide/topics/ui/accessibility/views/testing-views) (page seen in search results, not fetched)
- **Compose Multiplatform on iOS:**
  - iOS accessibility support arrived in CMP 1.6.0, which mapped semantics into the iOS accessibility tree; the same release brought common UI testing. — [JetBrains blog: CMP 1.6.0](https://blog.jetbrains.com/kotlin/2024/02/compose-multiplatform-1-6-0-release/)
  - VoiceOver can read CMP UI with native gestures. `testTag` maps to `accessibilityIdentifier` for XCTest. `XCUIApplication().performAccessibilityAudit()` audits a screen "just as the Accessibility Inspector does". There are high-contrast and Full Keyboard Access notes. `AccessibilitySyncOptions` has `Never`, `WhenRequiredByAccessibilityServices` (default) and `Always`, plus an `AccessibilityDebugLogger`; the docs say CMP 1.8.0 moved to lazy tree synchronisation and removed that option. — [Kotlin docs: Support for iOS accessibility features (22 Jul 2025)](https://kotlinlang.org/docs/multiplatform/compose-ios-accessibility.html)
  - CMP 1.8.0 (May 2025) syncs the semantics tree with the iOS accessibility tree lazily, adds text-field traits (a field is marked editable when focused), and updates component accessibility properties "to match the expected behavior of UIKit components". CMP 1.8.2 adds accessibility support for right-to-left languages. These release notes were seen in search summaries, not read in full, and I found no release-note entry about mapping custom actions or the adjustable trait to iOS. — [What's new in Compose Multiplatform 1.8.0](https://kotlinlang.org/docs/multiplatform/whats-new-compose-180.html); [JetBrains blog: CMP 1.8.0 released](https://blog.jetbrains.com/kotlin/2025/05/compose-multiplatform-1-8-0-released)
  - A JetBrains help page calls iOS accessibility support "in the early stages of development". — [JetBrains help](https://jetbrains.com/help/kotlin-multiplatform-dev/compose-ios-accessibility.html)
  - A developer reported a composable inside a sheet being invisible to VoiceOver. — [Kotlin Slack archive](https://slack-chats.kotlinlang.org/t/23123908/i-m-having-an-issue-with-voiceover-accessibility-on-ios-wher)
  - A droidcon NYC 2024 talk examined CMP accessibility internals; it was summarised as finding the iOS side younger than Android's and missing some semantic kinds. — [Speaker Deck: Unpacking Compose Multiplatform Accessibility](https://speakerdeck.com/cmarsch/droidcon-nyc-2024-unpacking-compose-multiplatform-accessibility)
- Audio Graphs and VoiceOver are unavailable in the iOS Simulator; testing needs a device. — [Kodeco](https://www.kodeco.com/31561694-ios-accessibility-in-swiftui-create-accessible-charts-using-audio-graphs)
- ChartA11y is an example of designing chart interaction together with blind smartphone users (iterative studies), which is the kind of user involvement recommended for map and chart alternatives. — [arXiv 2410.20545](https://arxiv.org/html/2410.20545v1)

### Inferences (concrete, testable recommendations)
1. **Semantics contract tests**, mostly in commonTest via `runComposeUiTest` so they cover both platforms' shared UI:
   - every clickable node has a label (`hasClickAction() and !hasContentDescription() and !hasText()` → fail);
   - the map node is a single summarised node;
   - profile node assertions as listed in section 3;
   - custom action labels are localised (EN/DE);
   - headings (`semantics { heading() }`) exist on detail pages;
   - traversal order is sensible (`isTraversalGroup` / `traversalIndex`, Compose 1.5+, from memory).
2. **ATF in instrumented tests:** turn on `enableAccessibilityChecks()` in every Android instrumented UI test, on an API 34+ emulator in CI. It catches touch-target size, contrast of text, missing labels and duplicate descriptions. Suppress specific known false positives with matchers instead of disabling the checks wholesale.
3. **Non-drag task tests** (section 5) as regression guards for 2.5.7.
4. **Contrast unit tests** over design tokens and data-encoding colours in both themes and the high-visibility mode (section 4). Pure Kotlin, so they run in commonTest.
5. **Font-scale screenshot tests** at 1.0, 1.3, 2.0 (Compose preview screenshot testing or Roborazzi/Paparazzi). Assert no clipped critical text.
6. **iOS (when added):** XCUITest with `performAccessibilityAudit()` per main screen, run on a real device for VoiceOver and Audio Graphs. Use `AccessibilityDebugLogger` while debugging tree sync. Explicitly test sheets, given the reported sheet invisibility bug.
7. **Manual protocol** (a release checklist in the repo), run with TalkBack on Android and VoiceOver on iOS, screen curtain on:
   1. Find a route to a named hut by search.
   2. Hear the summary.
   3. Step through segments and the profile, including the "next change of light" action.
   4. Toggle the avalanche layer and query a danger level.
   5. Start and stop recording with the screen locked and hear an off-route alert.
   6. Repeat the core flow with Switch Access, keyboard navigation, 200% font and "remove animations".
   7. Run Accessibility Scanner on each screen.
8. **Involve disabled users:** recruit testers through blind and visually impaired associations and adaptive-outdoor clubs, and through the F-Droid/OSS community. Offer an in-app accessibility feedback link. Treat the map alternatives (sections 2–3) as hypotheses to validate, as ChartA11y did. I found no specific source for recruiting channels in the hiking domain.

### Gaps
- CMP release notes after 1.8.x (1.9–1.10, 2025–26) were not checked. I found no official statement on whether `progressBarRangeInfo`/`setProgress`, `customActions`, `heading()` and live regions map to iOS adjustable, custom-action, header and announcement behaviour. This is the key open risk for an iOS port; prototype it on a device early.
- I did not fetch the Android Accessibility Scanner or Espresso `AccessibilityChecks` docs; their behaviour is from search listings only.
- I found no published evaluation of real-world VoiceOver usability for Compose Multiplatform apps.
- I found no documented community programme of blind hikers testing outdoor apps; recruiting channels are an inference.
