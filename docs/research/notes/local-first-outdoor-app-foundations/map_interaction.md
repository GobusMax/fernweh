# Map interaction design and map-centric mobile UX in leading outdoor and mapping apps (2023–2026)

## Q1. Screen architecture: map-first layouts, bottom sheets, floating controls, search, layer pickers, legends

### Takeaway
The leading apps have converged on a full-bleed map with a few floating controls and one non-modal bottom sheet that carries context such as the selected object, route details or the elevation profile. Google Maps moved most of its fullscreen pages into sheets in 2025. The known failure modes are sheets that hide the content the user is looking at and sheets stacked on top of each other.

### Cited Findings
**Platform guidance (Material 3, NN/g)**
- M3 defines **standard** bottom sheets, which let users see and use the sheet and the rest of the screen at once, and **modal** sheets, which sit in front of other UI with a scrim. Modal sheets are for mobile only. On larger screens, standard-sheet content can move into side sheets. — [Material Design: Sheets: bottom](https://material.io/components/sheets-bottom)
- In Compose M3, modal sheets use `ModalBottomSheet`, controlled through `SheetState` (`rememberModalBottomSheetState`, suspending `show()`/`hide()`). Google's docs say to remove the sheet from composition once it is hidden. — [Android Developers: Bottom sheets](https://developer.android.com/develop/ui/compose/components/bottom-sheets)
- NN/g describes bottom sheets as "a type of partial overlay that is especially suited for mobile devices and that makes temporarily important information readily available but also dismissible". They can be modal or nonmodal. Its listed problems are hiding relevant background content and **stacking several sheets**, "one of the biggest issues". It advises letting Back dismiss a sheet. — [NN/g: Bottom Sheets: Definition and UX Guidelines](https://www.nngroup.com/articles/bottom-sheet/)
- eBay's design system documents a **non-modal** sheet next to an interactive map as a named variant. Its default sheet is modal. — [eBay Playbook: Bottom sheet](https://playbook.ebay.com/design-system/components/bottom-sheet)

**Google Maps (the reference "map + sheet" app)**
- In March 2025 the iPhone app replaced most fullscreen screens with sheets and moved the transport-mode switcher to the bottom "for improved reach". — [9to5Google, 2025-03-07](https://9to5google.com/2025/03/07/google-maps-iphone-sheet-redesign/)
- Android received the sheet-based redesign of the "You" and "Contribute" tabs in stable 25.16 (April 2025). Sheets got an X close button in the top right, and a back swipe still closes them. — [9to5Google, 2025-04-24](https://9to5google.com/2025/04/24/google-maps-sheet-redesign-android/); [9to5Google, 2025-01-21](https://9to5google.com/2025/01/21/google-maps-redesign-sheets/)
- Late 2025 (Android 25.39): the my-location button moved into a rounded square and its icon became a compass. The directions FAB got smaller. The circular layers button (satellite, transit, traffic, 3D, air quality, …) gained a "+". This had not reached iOS at the time of reporting. — [9to5Google, 2025-10-01](https://9to5google.com/2025/10/01/google-maps-location-button/)

**Outdoor apps**
- **AllTrails:** the Map Layers button sits in the bottom-right corner of the map screen, below Overlays. The "Terrain" base map is a topo with contour lines. — [AllTrails help: map types, overlays and extras](https://support.alltrails.com/hc/en-us/articles/37228180990228-AllTrails-map-types-overlays-and-extras); [AllTrails map legend](https://support.alltrails.com/hc/en-us/articles/11555324555924-AllTrails-map-legend). AllTrails documents its legend as its own help article.
- **AllTrails Peak tier (summer 2025):** adds an interactive elevation graph (zoom into a section, grade shading, photos along the graph, per-segment stats). Custom routes can be built by tapping points or drawing a line. — [Popular Science](https://www.popsci.com/gear/alltrails-peak-subscription-hiking-app/); [Outdoor Life preview](https://www.outdoorlife.com/gear/alltrails-peak-preview.md)
- **onX Backcountry:** a Layers button opens topo, satellite, hybrid and 3D views. Offline Maps lives in the bottom row of icons, i.e. a bottom tab bar. — [onX avalanche maps](https://www.onxmaps.com/backcountry/app/features/avalanche-maps); [onX: how to use offline maps](https://www.onxmaps.com/backcountry/blog/how-to-use-offline-maps)
- **OsmAnd:** tapping an object opens a context panel at the bottom with a collapsed summary (name, icon, address, distance, direction). Tapping "Details" or swiping up expands it to "Object Info". The action bar shows up to 3 actions, with the rest under "Actions". Tapping empty map or dragging the panel down closes it. — [OsmAnd docs: Map Context Menu](https://docs.osmand.net/docs/user/map/map-context-menu)
- **Komoot (web planner):** left sidebar for planning and waypoints, elevation profile docked at the bottom, and a categories menu inside search to show or hide Highlights and POI types (several at once). Keyboard shortcuts: H hides the sidebar, P hides the profile, holding M hides the route line, W toggles the heatmap, C centres the map. — [Komoot help: Route planner](https://www.komoot.com/help/routeplanner)
- **Strava:** since March 2025, map layers live in the **Maps tab** and also appear when reviewing past activities. — [SnowBrains, 2025-03-18](https://snowbrains.com/strava-launches-powerful-new-3d-mapping-engine-adds-avalanche-and-terrain-layers)
- **FATMAP:** Strava retired it on **1 Oct 2024**. Only some features moved to Strava (3D satellite maps, basic route info, Flyover). Adventures, guidebooks and waypoints did not move. — [TechCrunch, 2024-06-26](https://techcrunch.com/2024/06/26/strava-to-shutter-3d-mapping-platform-fatmap-18-months-after-acquisition); [AlternativeTo](https://alternativeto.net/news/2024/6/strava-to-shut-down-fatmap-by-oct-1st-and-integrates-key-features-into-premium-subscription)
- **Apple Maps (iOS 18, Sept 2024):** topographic maps with contour lines and trail details on iPhone and Apple Watch, **U.S. and Japan only**. Custom hiking and walking routes work worldwide. Hikes can be filtered by route type, length and elevation. The route screen shows distance, estimated time and elevation change, and routes can be saved offline. — [Apple Newsroom 2024-09](https://www.apple.com/newsroom/2024/09/apple-maps-introduces-new-ways-to-explore-the-world/); [9to5Mac (beta hands-on)](https://9to5mac.com/2024/06/14/use-apple-maps-topographic-hiking-trails/)
- **CoMaps** (community fork of Organic Maps, in app stores since July 2025): an "outdoor mode" highlights hiking trails, campsites, water sources, peaks and contour lines, alongside elevation profiles. — [GitHub comaps/comaps](https://github.com/comaps/comaps); [OSM wiki: CoMaps](https://wiki.openstreetmap.org/wiki/CoMaps); [AlternativeTo, 2025-07](https://alternativeto.net/news/2025/7/organic-maps-fork-comaps-launches-on-major-app-stores-for-ios-and-android)
- **wanderer** (self-hosted, AGPLv3): a trail catalogue with a map view of all trails and per-trail pages with map and elevation profile. A release added server-side map clustering via Meilisearch + Supercluster for large trail collections. — [GitHub open-wanderer/wanderer](https://github.com/open-wanderer/wanderer); [releases](https://github.com/open-wanderer/wanderer/releases); [wanderer.to](https://wanderer.to/)

### Inferences
- The consensus layout is a full-bleed map with a few floating controls and **one** non-modal sheet whose content changes with context. Modal sheets fit short, self-contained tasks such as the layer picker or an "add to offline" dialog, not object details.
- Google moving the transport switcher to the bottom "for reach", and onX putting Offline Maps in a bottom tab bar, both suggest putting frequent controls in the bottom third.
- **Recommendation: map screen skeleton for this app**
  - **Top:** a search pill, with the account/settings entry inside it. Keep the top edge light. The compass ornament can sit top-right, and only when the map is rotated.
  - **Right edge, lower half:** a vertical stack of FABs within thumb reach: Layers, then a 3D/tilt toggle (optional; it could also live in the layer sheet), then Locate/follow (three states, see Q2).
  - **Bottom:** one persistent **standard** sheet with three detents.
    - Peek: the selected trail's name and key stats, or nothing when nothing is selected.
    - Half: a mini elevation profile with the sun/shade analysis strip.
    - Full: the trail details page.
    - Selecting a different object **replaces** the sheet content rather than stacking (per NN/g). System Back steps the sheet down a level and then clears the selection.
  - **Camera padding:** pad the map camera by the sheet's current height so the selected trail never ends up behind the sheet. This addresses NN/g's "obscuring background content".
  - **Legends:** show a small chip above the sheet whenever a coloured overlay is active (for example "Sun ☀ / Shade ▒ 14:00"). Tapping it opens the full legend. AllTrails and OsmAnd both treat legends as separate reference content.
  - **Large screens:** move the sheet into a side panel (M3 standard → side sheet).

### Gaps
- I could not fetch the current M3 spec pages (detent heights, drag handle sizes) or the Compose `BottomSheetScaffold` / `sheetPeekHeight` docs. The fetched Android page covered only `ModalBottomSheet`.
- I did not look at the current UI of Outdooractive, alpenvereinaktiv, Bergfex, SwitzerlandMobility, Locus Map or Gaia GPS in detail: help pages were blocked (Gaia help returned HTTP 403) or searches found nothing specific.
- The Apple Newsroom page could not be fetched. Apple details come from search snippets of that page and from the 9to5Mac beta review.

## Q2. Gestures and selection: thin lines, dense POIs, long-press, dragging, tilt/rotate, compass, follow modes, one-handed use

### Takeaway
Thin lines and dense POIs need a hit area larger than what is drawn, plus a short "What's here" list when several features are under the finger. Long-press drops a point. Follow mode is entered with a dedicated button and left as soon as the user pans. maplibre-compose has direct APIs for all of these.

### Cited Findings
**maplibre-compose APIs (directly applicable)**
- `hitPadding` (for example `12.dp`) enlarges a layer's touch target. The docs say this helps with small features such as thin lines. — [maplibre-compose: Handle map input and clicks](https://maplibre.org/maplibre-compose/interaction/)
- A layer's `onClick` receives all features under the click, plus `position` and `screenOffset`. Layers receive clicks **front to back** until one returns `ClickResult.Consume`. `ClickResult.Pass` hands the click on. `callbacks.click.onUnhandled` handles clicks no layer took, for example to clear the selection. `callbacks.longClick` covers long press and secondary mouse click. — [maplibre-compose interaction](https://maplibre.org/maplibre-compose/interaction/)
- `MapInteractions { camera { rotate { enabled = false }; pitch { enabled = false } } }` restricts gestures. `camera.pan.onStart` can be used to **stop following the user's location when they pan**. `camera.rotate.snapping` with `BearingTargets.evenlySpaced(count = 4)` and a tolerance snaps the bearing after rotation. `camera.rotate.haptics` with `notch(...)`/`HapticEmphasis` gives haptic feedback at chosen bearings on Android, iOS and macOS. `MapState` exposes `panBy`, `scaleBy`, `fling` and `click` for custom gestures. — [maplibre-compose interaction](https://maplibre.org/maplibre-compose/interaction/)
- Your own layers and sources are declared inside `MaplibreMap`'s content block on top of the base style and draw above it by default. Layer IDs must be unique, including against base-style IDs. — [maplibre-compose: How the map composes](https://maplibre.org/maplibre-compose/composition/); [Add data to the map](https://maplibre.org/maplibre-compose/layers/)

**MapLibre Native location modes**
- The `LocationComponent` keeps camera mode and render mode separate. Camera modes cover plain tracking, tracking with compass bearing, tracking with GPS bearing (`TRACKING_GPS`) and north-locked variants. Render modes are `COMPASS` (bearing from the compass) and `GPS` (bearing from location, with the larger navigation "puck"). — [MapLibre Native Android: CameraMode](https://maplibre.org/maplibre-native/android/api/-map-libre%20-native%20-android/org.maplibre.android.location.modes/-camera-mode/index.html); [location component guide](https://maplibre.org/maplibre-native/docs/book/android/location-component-guide.html); [Mapbox legacy LocationComponent docs](https://docs.mapbox.com/android/legacy/maps/guides/location-component/). The `TRACKING_COMPASS` name comes from the Mapbox-derived docs; I did not confirm it on the MapLibre page.

**Disambiguation and long-press in practice**
- **OsmAnd:** tapping an object opens its context menu. When "several objects" are under the finger it first shows a **"What's here" list**. For GPX tracks that list shows distance, duration, waypoint count and folder. Tapping a track opens the track context menu. **Long-press on empty map** selects that exact point and opens a menu with address, distance and direction. — [OsmAnd: Map Context Menu](https://docs.osmand.net/docs/user/map/map-context-menu)
- The same pattern appears outside outdoor apps. In Trimble Access, tapping close-together items brings up a list. — [Trimble Access: Selecting items in the map](https://help.fieldsystems.trimble.com/trimble-access/latest/en/map-feature-selection.htm)
- **Komoot route editing:** click to add a waypoint, and "Include on route" inserts it at the best position. **Dragging the route line** creates a new waypoint there. Dragging a waypoint moves it without changing its order. The list can be reordered by drag. Undo/redo are available. Unchecking "Follow ways" draws a straight off-grid segment. — [Komoot help: Route planner](https://www.komoot.com/help/routeplanner)
- **AllTrails Peak:** custom routes by tapping points or drawing a line. — [Popular Science](https://www.popsci.com/gear/alltrails-peak-subscription-hiking-app/)

**Platform differences in selection UI (OsmAnd)**
- Android lets users reorder context-menu actions in settings. QR sharing and audio/video notes are Android-only. Coordinate copying is a long-press on Android and a "Copy" pop-up on iOS. Marker icons differ (flag on Android, arrow on iOS). — [OsmAnd: Map Context Menu](https://docs.osmand.net/docs/user/map/map-context-menu)

**One-handed reach and the follow button**
- Google Maps moved its mode switcher to the bottom for reach (iOS, 2025). Its location button now shows a compass icon. — [9to5Google 2025-03-07](https://9to5google.com/2025/03/07/google-maps-iphone-sheet-redesign/); [9to5Google 2025-10-01](https://9to5google.com/2025/10/01/google-maps-location-button/)

### Inferences
- **Recommendation: selection model**
  - Give every interactive line layer (user trails, plugin route overlays) `hitPadding` of about 12–16 dp.
  - In the topmost interactive layer's `onClick`, collect features across layers. If more than one distinct object is hit, show a compact "What's here" list in the sheet (OsmAnd pattern) with a type icon and key stat per row. If exactly one is hit, select it directly.
  - Use `onUnhandled` to clear the selection.
  - Put the selected object on top and give it a casing or halo (see Q3).
- **Recommendation: long-press** drops a temporary pin and opens the sheet with point actions: "Plan from/to here", "Add waypoint", "Sun & shade here", "Weather here", "Copy coordinates". This follows OsmAnd's long-press menu and Gaia's weather-at-a-tap (Q4).
- **Recommendation: locate/follow FAB with three states**
  1. Off (shows the location dot only).
  2. Follow, north-up (camera `TRACKING`).
  3. Follow with heading (`TRACKING_COMPASS` when standing or walking slowly, `TRACKING_GPS` when moving).
  - Any user pan returns to state 1 via `camera.pan.onStart`, and the FAB icon reflects this so the user can tap to re-enter.
  - Show the compass ornament only when the bearing is not 0. Tapping it resets to north-up. Use bearing snapping to the 4 cardinals with haptic notches at north.
- Consider **disabling pitch in route-editing mode**, where tilt is rarely useful and accidental two-finger tilts disrupt editing, and enabling it in an explicit 3D mode.
- **Route editing:** drag the line to insert a via point, drag waypoints, provide undo and an "off-trail segment" toggle (Komoot model). On touch, waypoint handles need a large hit area. A "magnifier" or offset cursor while dragging is a common answer to finger occlusion, but I did not verify it in a source for this session.
- Platform minimum touch-target guidance (about 48 dp on Android, about 44 pt on iOS) should guide FAB and handle sizes. I did not re-verify this in a source this session.

### Gaps
- I found no published hit-tolerance values from Komoot, Gaia or AllTrails. 12 dp is the only concrete value, taken from the maplibre-compose example.
- I found no source on how Gaia, Komoot or Apple Maps exit and re-enter follow modes beyond Google's button changes.
- Locus Map's on-map multi-select or disambiguation behaviour was not documented in the sources found.

## Q3. Information display: track colouring, legends, profile↔map linking, 3D terrain, contours, labels, dark mode, style switching

### Takeaway
Track colouring by attribute is now standard, and apps choose between relative and fixed colour scales. OsmAnd shows sections with missing data in grey. Two-way linking of elevation profile and map is the expected interaction. 3D terrain helps overview and preliminary planning but is not preferred for navigation or detailed route tasks.

### Cited Findings
**Track colouring (OsmAnd is the most fully documented)**
- **Free colour modes:** solid, speed and altitude. **Pro:** slope, road type, surface, smoothness, winter/ice roads and horse-trail difficulty. Sections without the needed data are drawn **grey**. On iOS each colour mode shows as Enabled, Disabled (data missing) or PRO. — [OsmAnd: Track appearance](https://docs.osmand.net/docs/user/map/tracks/appearance)
- **Gradient palettes:** "Relative" scales from the track's min/avg/max values. "Fixed values" maps to absolute values (for example 50 km/h) and does not rescale between tracks. Palettes can be edited, including an explicit "No data" colour. — [OsmAnd: Track appearance](https://docs.osmand.net/docs/user/map/tracks/appearance); [OsmAnd: Color Schemes](https://osmand.net/docs/user/personal/color-palette-schemes)
- **Width:** Thin, Medium or Bold presets, or a custom 1–24 px. There are optional direction arrows and start/finish icons. Start/finish icons are **switched off automatically on tracks with many segments to protect rendering performance**. — [OsmAnd: Track appearance](https://docs.osmand.net/docs/user/map/tracks/appearance)
- **3D track (paid):** a "wall" whose height comes from altitude, speed or a fixed height, with vertical exaggeration up to ×3 and wall height up to 2000 m. Wall colour can be solid, gradient, altitude, slope or speed. The docs suggest a flat-earth view when showing altitude so GPS errors don't push track sections below the terrain. — [OsmAnd: Track appearance](https://docs.osmand.net/docs/user/map/tracks/appearance)
- **Komoot line semantics:** a solid line means paved or compacted. A dashed border means loose (dirt, gravel). MTB singletracks are black lines with green S0–S5 labels. Holding M hides the route line to reveal the underlying way type. The elevation profile is green on flat sections and red on steep ones. — [Komoot help: Route planner](https://www.komoot.com/help/routeplanner)

**Linking the elevation profile and the map**
- **OsmAnd "Analyze on map":** touching the graph selects a point on the track. Moving the finger along the graph moves it, the matching map location is highlighted with a blue marker, and an info bar or tooltip shows details including distance along the track. — [OsmAnd: Track context menu](https://docs.osmand.net/docs/user/map/tracks/track-context-menu); [OsmAnd: Tracks on map](https://osmand.net/docs/user/map/tracks-on-map/)
- **Komoot web:** click-and-drag on the profile zooms into a section. One search snippet said interacting with the profile highlights the matching route section on the map. The fetched Komoot route-planner page did **not** describe a hover/drag link to the map, so that claim is unverified. — [Komoot help: Route planner](https://www.komoot.com/help/routeplanner)
- **AllTrails Peak (2025):** an interactive elevation graph that zooms the map section, adds grade shading, photos along the graph and per-segment stats. — [Popular Science](https://www.popsci.com/gear/alltrails-peak-subscription-hiking-app/)

**3D terrain: when it helps (research evidence)**
- **TU Wien, Cook 2017** (36 participants, cycling route planning): no overall winner between 2D and 3D. Usability "strongly dependent upon the type of route-planning task". Participants **preferred 2D**, especially the 2D elevation profile. — [Cook 2017, TU Wien (PDF)](https://repositum.tuwien.at/bitstream/20.500.12708/3790/2/Cook%20Myles%20Edward%20-%202017%20-%20An%20empirical%20evaluation%20of%202D%20and%20interactive%203D...pdf)
- **Wood (Scotland):** 3D views were useful for many preliminary route-planning tasks but less popular for ongoing navigation. — [Wood, ICA Coruña (PDF)](https://carto.geogr.msu.ru/cmc/publications/papers/ica_cmc_sessions/4_Coruna_Session_Mountain_Carto/Coruna_18_1_3_MICHAEL_WOOD.pdf)
- **Schobesberger & Patterson** (Zion NP trailhead maps): 2D and 3D have different strengths and weaknesses. — [Univ. Vienna record](https://fgga.univie.ac.at/en/research/publications/publications-detail-view/pure/128dbef4-acf9-416f-820a-31d85b22d28b/show/publ/Pure)
- These studies are older than the 2023–2026 window, and I read them only at abstract level.
- **Industry:** in March 2025 Strava shipped an in-house Map Rendering Engine built on FATMAP technology, with "lifelike 3D terrain", Gradient (0–90°), Avalanche Gradient (25–45°+), Aspect layers and a Winter Map Style. — [SnowBrains, 2025-03-18](https://snowbrains.com/strava-launches-powerful-new-3d-mapping-engine-adds-avalanche-and-terrain-layers); [TechRadar](https://www.techradar.com/health-fitness/strava-has-added-four-new-features-users-will-love-including-a-massive-map-rendering-overhaul)

**Slope-shading legends differ by vendor**
- alpenvereinaktiv's slope layer has six classes in Pro/Pro+ and three in the free version. The Alpine Club warns that every provider uses different degree bands and colours, so the specific product's legend must be checked. — [DAV: measuring slope steepness](https://www.alpenverein.de/artikel/lawinenrisiko-hangsteilheit-messen_923585bc-21b4-46cd-b00a-e544694ff7af)
- onX's slope-angle layer runs from green (low) to purple (steep). — [onX: Avalanche Slope Angle layer](https://www.onxmaps.com/backcountry/app/features/avalanche-slope-angle)

**Contours and topo base maps**
- Apple's topo maps add contour lines and trail details (US and Japan). — [Apple Newsroom](https://www.apple.com/newsroom/2024/09/apple-maps-introduces-new-ways-to-explore-the-world/)
- CoMaps' outdoor mode adds contour lines, peaks and trails. — [GitHub comaps](https://github.com/comaps/comaps)
- AllTrails' "Terrain" base map has contour lines. — [AllTrails help](https://support.alltrails.com/hc/en-us/articles/37228180990228-AllTrails-map-types-overlays-and-extras)

**MapLibre styling primitives relevant to display**
- `line-gradient`: "Can only be used with GeoJSON sources that specify `"lineMetrics": true`." It is disabled by `line-dasharray` and `line-pattern`. Data-driven styling is **"Not supported yet"** in all SDKs, so there is one gradient per layer, not per feature. `line-progress` is supported on Android 6.5.0+ and iOS 4.6.0+. — [MapLibre Style Spec: layers](https://maplibre.org/maplibre-style-spec/layers/); [expressions](https://maplibre.org/maplibre-style-spec/expressions/)
- `line-color` supports data-driven styling. `line-sort-key` draws higher keys above lower ones. `symbol-sort-key` gives lower keys placement priority when overlap is off. `icon-overlap` and `text-overlap` take `never`, `always` or `cooperative`. `symbol-placement: line` places labels along lines. — [MapLibre Style Spec: layers](https://maplibre.org/maplibre-style-spec/layers/)
- Layer types include `hillshade` ("Client-side hillshading visualization based on DEM data") and `color-relief` ("Client-side elevation coloring based on DEM data"). — [MapLibre Style Spec: layers](https://maplibre.org/maplibre-style-spec/layers/)

### Inferences
- **Recommendation: render the sun/shade analysis as per-segment features, not `line-gradient`.** Split each analysed track into short LineString segments carrying a property (for example `exposure: sun|shade|unknown` or a numeric sun fraction) and colour them with a data-driven `line-color` (`match`/`interpolate`). This works on Android and iOS, supports discrete classes, and allows several tracks per source. `line-gradient` fits only a single track with continuous colouring along `line-progress`. It needs `lineMetrics: true`, cannot be data-driven and turns off dashes.
- Use OsmAnd's **grey for "no data / not computed"** convention in analysis overlays (for example sun/shade not yet computed, or beyond the forecast horizon).
- Offer **relative vs fixed scales** for continuous attributes (elevation, steepness). Default to fixed scales for safety-relevant attributes such as steepness classes, because a relative scale makes a gentle track look "steep".
- **Draw order:** hillshade and contours (base), then plugin area overlays (avalanche regions, semi-transparent), then the user's trails, then the analysis-coloured selected trail with a casing, then symbols. Use `line-sort-key` or a separate "selected" layer to keep the selected trail on top.
- **Recommendation: profile↔map linking in both directions.**
  - Scrubbing the profile in the sheet moves a cursor marker along the track on the map, auto-pans if the cursor leaves the visible area, and shows a tooltip with distance, elevation, grade and sun state.
  - Tapping the track on the map sets the profile cursor.
  - Pinch or drag on the profile to zoom to a section, which highlights that section on the map (Komoot and AllTrails style).
  - Put the sun/shade strip as a coloured band under the profile so the analysis reads the same in both views.
- **3D:** an opt-in toggle for previewing or "flying over" a route and for terrain understanding, not the default and not for follow/navigation mode. The studies above favour 2D for detailed planning and navigation. If 3D tracks are shown, drape them on terrain. OsmAnd warns that GPS altitude errors push lines underground.
- **Labels:** give user-trail labels `symbol-placement: line`, prefer base-map peak and hut labels via `symbol-sort-key`, and keep plugin POIs (webcams) collision-aware (`icon-overlap: never` or `cooperative`), with clustering at low zoom (Q6).

### Gaps
- **Dark mode maps:** I found no current (2023–2026) source on how outdoor apps handle dark map styles or when to switch them automatically. This needs dedicated research.
- **Style switching UX** (thumbnails vs list, per-activity presets such as Gaia "Adventure Modes" or onX "Snow Mode") is only partly documented. See Q4.
- No source confirmed the exact behaviour of Komoot's mobile profile↔map linking.

## Q4. Layers & time: toggleable overlays, time sliders, data freshness, attribution, opacity

### Takeaway
The dominant model is one exclusive base map plus stackable overlays with per-layer opacity, sometimes bundled into activity presets (Gaia Map Packs, onX Snow Mode). Time-dependent layers use a bottom timeline with day buttons and a slider (OsmAnd). Good apps also show data freshness and source. OSMF allows map attribution to collapse into an "(i)" button.

### Cited Findings
**Base map vs overlay, order and opacity (Gaia GPS)**
- Base maps are meant to stand alone, while overlays are drawn on top. Sources at the top of the list draw over those below. Dragging the opacity slider under a source changes its transparency. — [Gaia help: Basemap vs overlay](https://help.gaiagps.com/hc/en-us/articles/4405007039511-Maps-101-Basemap-vs-overlay); [Gaia help article 115003525027](https://help.gaiagps.com/hc/en-us/articles/115003525027)
- In "Map Packs", overlays **default to 30% opacity**. Long-pressing an overlay adjusts it. A source at 0% opacity still counts toward the active-layer limit, so moving it to "Inactive" is recommended. — [Gaia help article 17920703785623](https://help.gaiagps.com/hc/en-us/articles/17920703785623)
- Activity presets: [Gaia Adventure Modes](https://www.gaiagps.com/adventuremodes/). In onX Snow Mode the avalanche-forecast layer is on automatically. — [onX help article 360057196271](https://onxor.zendesk.com/hc/en-us/articles/360057196271)
- These Gaia and onX details come from search snippets; the Gaia help pages returned 403 when fetched.

**Time sliders and forecast layers**
- **OsmAnd Weather:** precipitation, temperature, wind, cloud and pressure layers, plus a wind animation.
  - Layers show only at zoom 2–12.
  - A **bottom toolbar with day buttons and a time slider** sets forecast time, with hourly steps up to 7 days ahead.
  - Per-layer visibility runs 0–100%. On iOS a long-tap on a layer icon opens units and visibility.
  - Palettes can be edited and isolines added.
  - Widgets show values at the map-centre crosshair.
  - Source is selectable (GFS by default, or ECMWF). ECMWF has no wind or cloud data, so those values show "–" and their layers are disabled.
  - Data is refreshed every 6 h, usually available around 07:00 UTC.
  - Forecasts can be downloaded per country for offline use. iOS shows "Updated date / Next update / Update frequency (12 h, 24 h, weekly) / Wi-Fi only".
  - — [OsmAnd: Weather plugin](https://www.osmand.net/docs/user/plugins/weather)
- **Gaia weather:** precipitation and snow forecasts are **static images over a fixed window** (for example 48 h), not a scrubbable timeline. Snow data uses NOAA 50th-percentile forecasts. Free users get weather-at-a-tap (current conditions plus forecast for a tapped point). — [Gaia blog: forecast tag](https://blog.gaiagps.com/tag/forecast); [Gaia blog](https://blog.gaiagps.com/?p=4688)
- **SLF White Risk:** the new-snow map takes a time range from 3 days in the past to 3 days in the future, and only in the app. — [SLF: Information about new snow](https://slf.ch/en/avalanche-bulletin-and-snow-situation/snow-maps/information-about-new-snow)
- In Switzerland the avalanche bulletin is distributed through SLF's White Risk app, not the swisstopo app. — [swisstopo: Information about avalanches](https://www.swisstopo.admin.ch/en/information-avalanches); [SLF White Risk](https://www.slf.ch/en/services-and-products/white-risk-app/)

**Avalanche and terrain layers**
- **onX:** avalanche forecasts from local US avalanche centres. Slope-angle, aspect and **ATES** layers (ATES since Dec 2023) work offline. ATES is not a forecast. — [onX avalanche maps](https://www.onxmaps.com/backcountry/app/features/avalanche-maps); [onX: ATES](https://onxmaps.com/backcountry/app/features/avalanche-terrain-exposure-scale); [onX release notes](https://www.onxmaps.com/blog/onx-backcountry-expands-winter-tools-and-content-coverage)
- **Outdooractive:** the current avalanche level can be shown on the map via Map & map layers → Additional layers → Avalanche situation (2019 post; the current path may differ). Its terrain-based avalanche map does **not** account for snowpack stability. — [Outdooractive blog 2019](https://blog.outdooractive.com/2019/02/28/lawinenbericht-fur-outdooractive)
- **Strava:** Gradient, Avalanche Gradient (25–45°+) and Aspect layers in the Maps tab. — [SnowBrains](https://snowbrains.com/strava-launches-powerful-new-3d-mapping-engine-adds-avalanche-and-terrain-layers)
- Slope-angle maps can miss micro-terrain such as small start zones. Apps are no replacement for avalanche training. — [Gaia blog](https://blog.gaiagps.com/?p=4006); [GearJunkie](https://gearjunkie.com/?p=649344)

**Attribution (OSM-based maps)**
- Attribution normally sits in "any corner of the map". It may **collapse after interaction (pan, click, zoom) or after 5 seconds**, or be shown on a splash screen. It must stay findable, for example via an "(i)" button or an About entry. It must name "OpenStreetMap" and indicate ODbL, for example by linking to openstreetmap.org/copyright. Text must be readable (WCAG recommended). Restyled maps may say "Map data from OpenStreetMap". — [OSMF Attribution Guidelines](https://osmfoundation.org/wiki/Licence/Attribution_Guidelines)

**Google Maps layer list**
- The layers button exposes satellite, transit, traffic, 3D, air quality and more. — [9to5Google 2025-10-01](https://9to5google.com/2025/10/01/google-maps-location-button/)

### Inferences
- **Recommendation: layer sheet** (a modal bottom sheet from the Layers FAB):
  1. **Base map**: single choice shown as thumbnails (Topo, Topo-dark, Satellite/hybrid if licensed, Winter).
  2. **Terrain**: hillshade on/off, contours on/off, slope classes. Use a fixed, legend-documented band scheme and state the bands explicitly, because vendors differ.
  3. **My content**: trails, recordings, offline-area outlines.
  4. **Plugin overlays**: avalanche regions, webcams, snow line. Each row has a toggle, an expandable opacity slider (default about 60–70% for area fills; Gaia uses 30% for overlays), an info button (legend, source, licence, last updated), and a status badge (loading, stale, offline-cached, error).
  5. **Presets** such as "Winter touring" turn on several layers at once (onX Snow Mode, Gaia Adventure Modes).
- **Recommendation: one global time control** shown only while a time-dependent layer is active. The sun/shade analysis, forecast layers (snow line, weather) and avalanche bulletins (valid-from/valid-to) all depend on time.
  - Follow OsmAnd's pattern: day chips plus an hourly slider docked above the sheet, with a "Now" reset.
  - Layers whose data does not cover the chosen time grey out or hatch with a note ("Bulletin valid until 17:00").
  - Implementation note: on MapLibre Native, a time value can drive styling through the `global-state` expression (Android 13.7.1+, iOS 7.0.0+) without re-uploading data (see Q6).
- **Freshness and source:** every plugin layer row and each tapped feature's sheet should show "Source · issued/updated time · valid until". OsmAnd's "Updated / Next update" fields and its handling of missing ECMWF wind data (disable plus "–") are good models.
- **Safety framing:** avalanche overlays should carry a fixed disclaimer line in the legend sheet (terrain/slope ≠ forecast; ATES ≠ forecast), following the onX/Gaia/Outdooractive caveats.
- **Attribution:** a compact "(i)" in a corner that opens a combined list of base-map, DEM and plugin-layer sources. It may collapse after the first map interaction (OSMF-compliant). Plugin layers should add their own credits there automatically.

### Gaps
- I could not confirm whether Gaia, Komoot or Apple Maps now have an hourly time slider; the Gaia material available is older.
- I found no source on how avalanche apps (avalanche.report/EUREGIO, alpenvereinaktiv, White Risk) style region polygons, show validity or handle tapping a region. The plugin researcher should cover this.
- I found no UX research on the best default opacity for overlays; 30% is Gaia's default only.

## Q5. Offline UX: coverage on the map, download areas, storage

### Takeaway
There are three download models: predefined regions or countries (Komoot, Organic Maps/CoMaps, OsmAnd), a box or rectangle (Gaia, onX), and the corridor or tiles needed for a saved route (Gaia, Komoot, Apple Maps). The best implementations show tile count and size before downloading and skip tiles already stored. onX adds a "Go Offline" test mode.

### Cited Findings
- **Gaia GPS:**
  - Downloads either rectangular regions or **"all the maps needed for a track/route"**.
  - Tile count and download size are shown and turn **red when they exceed the source's limit** (for example a 10,000-tile limit for some sources).
  - Higher zoom means more detail and a larger size.
  - Overlapping downloads do **not re-fetch** tiles already stored.
  - Offline needs Premium.
  - — [Gaia help 360047131513](https://help.gaiagps.com/hc/en-us/articles/360047131513); [Andrew Skurka guide](https://andrewskurka.com/assignment-download-maps-in-gaia-gps-for-offline-use/); [Gaia: Download Maps](https://gaiagpshelp.zendesk.com/hc/en-us/articles/217965187-Download-Maps)
  - These come from search snippets, and I found no buffer-width setting for route downloads.
- **onX Backcountry:**
  - Offline Maps is in the bottom icon row. New Map → choose resolution → **move a fixed-size box** over the area → Save.
  - Higher resolution gives a smaller area and a bigger file.
  - Per a forum post quoting support, the box shape cannot be changed, only its size. Users tile several adjacent maps for larger areas.
  - Premium storage is limited only by device space.
  - A "Go Offline" mode lets users test downloads before losing signal.
  - — [onX: How to use offline maps](https://www.onxmaps.com/backcountry/blog/how-to-use-offline-maps); [onX Hunt: Offline maps](https://onxmaps.com/hunt/app/features/offline-maps); [Rokslide forum](https://rokslide.com/forums/threads/onx-downloaded-map-size.392301/post-4156640)
- **Komoot:**
  - Profile → Maps → Download next to a region. Premium/World Pack users can browse suggested regions or search.
  - Where no predefined region exists, a **custom area** can be downloaded.
  - Planned routes can be saved offline from Profile → Saved Routes.
  - Downloads work **only in the app**, not on the web.
  - Users are advised to download the whole area including start and return.
  - — [Komoot support: Download routes and maps for offline use](https://support.komoot.com/hc/articles/10356476920986)
- **Apple Maps (iOS 18):** custom routes can be saved offline and synced to Apple Watch. Offline maps are listed under profile → Offline Maps. — [Apple Newsroom](https://www.apple.com/newsroom/2024/09/apple-maps-introduces-new-ways-to-explore-the-world/); [9to5Mac](https://9to5mac.com/2024/06/14/use-apple-maps-topographic-hiking-trails/)
- **Organic Maps / CoMaps:** per-country or per-region downloads with ongoing refinement (for example splitting Tanzania into smaller regions, fixing download-progress calculation). Data is OSM-based and updated about every two weeks. Planning and navigation work fully offline. — [Organic Maps App Store listing](https://apps.apple.com/us/app/organic-maps-offline-map/id1567437057); [OSM wiki: Organic Maps](https://wiki.openstreetmap.org/wiki/Organic_Maps); [itsfoss: CoMaps launch](https://itsfoss.com/news/comaps-launch/)
- **CalTopo:** maps *and analysis layers such as slope-angle shading* can be downloaded for offline use. — [CalTopo App Store](https://apps.apple.com/us/app/caltopo/id1460038458)
- **alpenvereinaktiv:** map sets including the slope layer can be saved offline. — [DAV article](https://www.alpenverein.de/artikel/lawinenrisiko-hangsteilheit-messen_923585bc-21b4-46cd-b00a-e544694ff7af)
- **OsmAnd Weather:** per-country forecast downloads with update scheduling (iOS: 12 h/24 h/weekly, Wi-Fi only). — [OsmAnd Weather](https://www.osmand.net/docs/user/plugins/weather)

### Inferences
- **Recommendation: three entry points that share one download engine.**
  1. **"Make this trail offline"** on any trail sheet: download a corridor around the line (the buffer is user-adjustable, for example 1/2/5 km) plus the analysis inputs (DEM tiles for sun/shade). This is the most natural path for a Komoot-like app and improves on Gaia/Komoot route downloads by letting the user set the corridor width.
  2. **"Download visible area"**: a resizable rectangle with a live size estimate. Turn the estimate red past a limit and show tile count and size (Gaia).
  3. **Predefined regions** (country or region list) for users who want whole areas (Komoot, CoMaps).
  - Include **overlays** in the download choice. Users expect hillshade, slope classes and contours offline (CalTopo, alpenvereinaktiv, onX).
- **Coverage on the map:** an "Offline areas" toggle in the layer sheet draws downloaded areas as outlined, lightly tinted polygons. When the map is panned into uncovered territory while offline, show a non-blocking chip ("Not downloaded — base map may be blank") with a download action. Skip tiles already stored (Gaia).
- **Storage:** a list sorted by size with last-updated date, an update action and per-area delete. Include a "test offline" toggle that simulates airplane mode for the map (onX "Go Offline").
- **Freshness of offline overlays:** time-dependent plugin data (avalanche, snow line) must show its download time when offline, because stale safety data is worse than none. Grey out or hatch it after the valid-until time.

### Gaps
- **How coverage is shown on the map:** I found no source describing how Gaia, Komoot, OsmAnd or CoMaps draw downloaded-area outlines on the main map or warn about uncovered areas. This needs hands-on app review or screenshots.
- I found no source for a route-corridor buffer setting in any app.

## Q6. Performance and rendering: MapLibre best practices (large GeoJSON, data-driven styling, clustering, highlights)

### Takeaway
Keep GeoJSON small, simplified and split into a static source and a dynamic one. Cluster points. Move large trail libraries to vector tiles. The key platform constraint for this app is that MapLibre Native (Android/iOS) **does not support `feature-state`**, so selection and highlights need a filter on a separate layer, a small separate source, or the `global-state` expression.

### Cited Findings
- **MapLibre GL JS "Large data" guide:**
  - Data size: strip unused properties, use about 6 decimal places of coordinate precision (about 1 cm), simplify geometries (Mapshaper), minify and compress.
  - Loading: split data into 2–3 chunks and **separate static from frequently updated data**, load from a URL rather than inline, convert to **vector tiles** (server-side with Martin for very large sets).
  - Points: cluster with `cluster: true`, `clusterMaxZoom` (example 14) and `clusterRadius` (default 50). For point sources, "a maxZoom value of 12 strikes a good balance between precision and speed".
  - Collisions: turn off collision checks via overlap modes where acceptable.
  - Style: use fewer layers and simpler symbology, and set a layer `minzoom` above 0.
  - — [MapLibre GL JS: Optimising for large data](https://maplibre.org/maplibre-gl-js/docs/guides/large-data/)
- **Mapbox guidance (same lineage):** lower the GeoJSON source `maxzoom` below its default (Mapbox says 18), raise `tolerance` to simplify lines and polygons, reduce `buffer`, and prefer vector tilesets over GeoJSON when possible. — [Mapbox: Working with large GeoJSON data](https://docs.mapbox.com/help/troubleshooting/working-with-large-geojson-data/); [Mapbox: GL JS performance](https://docs.mapbox.com/help/troubleshooting/mapbox-gl-js-performance/)
- **Conflict:** the MapLibre guide's summary mentions a default maxZoom of 22, while Mapbox states 18 for GeoJSON sources. Check this against the MapLibre Native `GeoJsonOptions` defaults.
- **geojson-vt:** MapLibre's library for slicing GeoJSON into vector tiles on the fly, which is how GeoJSON sources are rendered internally. — [MapLibre geojson-vt](https://maplibre.org/geojson-vt/)
- **Bridge cost:** the MapLibre Flutter docs note that large GeoJSON must be encoded to JSON before crossing to the native side, which is a cost. The same concern applies to any wrapper that serialises GeoJSON. — [MapLibre Flutter: Performance](https://maplibre.org/flutter-maplibre-gl/advanced/performance/)
- **`feature-state` support:** "Retrieves a property value from the current feature's state." It is supported in GL JS 0.46.0, but **Android and iOS are "Not supported" ([maplibre-native#1698](https://github.com/maplibre/maplibre-native/issues/1698))**. It also cannot be used in filter expressions. — [MapLibre Style Spec: expressions](https://maplibre.org/maplibre-style-spec/expressions/); [layers](https://maplibre.org/maplibre-style-spec/layers/)
- **`global-state`:** "Retrieves a property value from global state that can be set with platform-specific APIs." Supported in GL JS 5.6.0, **Android 13.7.1 and iOS 7.0.0**. — [MapLibre Style Spec: expressions](https://maplibre.org/maplibre-style-spec/expressions/)
- **`line-gradient`** needs `lineMetrics: true` and cannot be data-driven (all SDKs). **`line-progress`** is supported on Android 6.5.0 and iOS 4.6.0. `line-dasharray` data-driven styling is not supported on Android/iOS, and dashes render at the wrong scale with `lineMetrics: true`. — [MapLibre Style Spec: layers](https://maplibre.org/maplibre-style-spec/layers/)
- **Benchmark (ICA 2025 abstract):** for MapLibre/Mapbox GL, higher feature counts mainly matter beyond about 1000 features. These libraries are "much less suitable for rapid rendering of small number of features". — [ICA Abstracts 10/14/2025 (PDF)](https://ica-abs.copernicus.org/articles/10/14/2025/ica-abs-10-14-2025.pdf)
- **Real-world precedents:**
  - wanderer added server-side clustering (Meilisearch + Supercluster) because its map slowed down with large trail sets. — [wanderer releases](https://github.com/open-wanderer/wanderer/releases)
  - OsmAnd turns off start/finish icons on many-segment tracks for performance. — [OsmAnd: Track appearance](https://docs.osmand.net/docs/user/map/tracks/appearance)
  - Strava replaced third-party map providers with its own engine. — [SnowBrains](https://snowbrains.com/strava-launches-powerful-new-3d-mapping-engine-adds-avalanche-and-terrain-layers)
- **maplibre-compose:** sources and layers are declared declaratively in the `MaplibreMap` content block. Feature queries can be restricted by layer IDs. — [maplibre-compose: composition](https://maplibre.org/maplibre-compose/composition/); [layers](https://maplibre.org/maplibre-compose/layers/)

### Inferences
- **Recommendation: source topology.**
  - (a) **`trails-overview`**: all of the user's trails as simplified lines (high `tolerance`, properties stripped down to id, type and colour key) plus a clustered start-point source at low zoom. Set `minzoom` on the line layer.
  - (b) **`trail-selected`**: the full-resolution geometry of the selected trail only, with per-segment analysis features (sun/shade) for data-driven `line-color`.
  - (c) **`cursor`**: a one-point source for the profile-scrub marker and live location extras.
  - Updating (c) at 60 fps never re-serialises (a) or (b), which follows the "separate static from frequently updated" advice and avoids the serialisation cost noted for Flutter.
- **Highlights without feature-state (native):**
  1. A highlight layer over the same source, filtered by `["==", ["get","id"], selectedId]`.
  2. A tiny dedicated source holding only the selected feature.
  3. On MapLibre Native ≥ Android 13.7.1 / iOS 7.0.0, `global-state` (for example `["==", ["get","id"], ["global-state","selectedId"]]` in paint properties) to switch highlights without touching data.
  - Check that maplibre-compose exposes a global-state setter. **Do not design around `feature-state`** on mobile.
- **Time-dependent styling** (sun/shade at hour X, forecast frame): precompute per-segment values for a set of time steps as properties (for example `sun_06`…`sun_20`). Pick the active one with a `global-state` key or by switching the expression, rather than regenerating GeoJSON on every slider move.
- **Large libraries (hundreds of trails, long recordings):** move to local vector tiles (for example generating MBTiles/PMTiles on device or on import) once GeoJSON gets heavy. Downsample recorded tracks for display (Douglas-Peucker, coordinate precision of about 6 dp) and keep the raw track for analysis.
- **Webcams and POIs from plugins:** clustered GeoJSON sources (`cluster: true`, about 50 px radius, `clusterMaxZoom` about 14). Use `symbol-sort-key` to prioritise, and avoid `allow-overlap: true` except for the selected item.
- **3D terrain cost:** enable the DEM terrain source only in 3D mode. Hillshade can use the same DEM tiles client-side (`hillshade` layer) or pre-rendered raster hillshade for low-end devices. Optional `color-relief` can give elevation tinting without extra tiles.

### Gaps
- I found no MapLibre-specific guide for **MapLibre Native** (mobile) GeoJSON limits, such as recommended vertex counts or the effect of `GeoJsonOptions.tolerance` and `buffer` defaults on Android. The GL JS and Mapbox advice is used by analogy.
- I did not verify whether maplibre-compose (current version) exposes `global-state`, `lineMetrics`, cluster options and `setGeoJson`-style incremental updates. Check the maplibre-compose API reference or Context7 before implementation.
- No State of the Map, FOSS4G or MapLibre community talks (2023–2026) on outdoor-app map UX were found within the tool budget.
