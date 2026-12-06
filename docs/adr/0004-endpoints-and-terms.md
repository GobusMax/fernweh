# 0004 External data sources and their terms

Status: accepted (2026-11-26)

## Context
Fernweh runs no server, so every external source is someone else's service with its own terms.
Hotlinking or bulk-downloading against those terms is not acceptable, and depending on one free
provider is a risk ("may discontinue it at any time").

## Decision
| Data | Source | Terms that shape the design |
|---|---|---|
| Base map, live and offline | OpenFreeMap (OpenMapTiles schema) | **Live:** no limits. **Offline:** each download is user-started and has ≤ 3,000 tiles, ≤ 50 MB and ≤ 4 parallel requests, with an app-specific User-Agent; larger areas are several downloads, each started by the user. Attribution: © OpenMapTiles, data © OpenStreetMap contributors (OpenFreeMap optional). On the map: a small "© OpenMapTiles © OpenStreetMap" line in the corner when the map appears, gone after 5 s or the first touch, as the OSMF attribution guideline allows; tapping it opens About → Sources, which keeps the full list. |
| Terrain (hillshade, Ridge Light) | Mapterhorn tiles (Terrarium, 512 px WebP, z ≤ 12 used) | Offline storage and caching allowed. No stated volume policy, so we fetch what a trail or area needs, once, and cache it. Attribution: Mapterhorn and all its data sources (from its `attribution.json`, which has no coverage areas) in About ([0011](0011-settings-and-about.md)). |
| Clouds (Ridge Light) | Open-Meteo | CC BY 4.0. Its logs keep coordinates for 90 days, so coordinates are rounded to about 1 km, at most 6 places are sent, only after consent, never while working offline, and the answer is kept per trail for 3 hours (ADR 0010). One request covers the whole 16-day forecast, which "Which day?" compares; after 3 hours, or a failed request's Retry, it is fetched again. |

- **Not used:**
  - Protomaps daily builds: they ask not to be hotlinked.
  - The OSM tile servers: they forbid offline prefetching.
  - VersaTiles bbox extraction: allowed, but suited to country-sized areas. It is a later option for large regions.
- **Configurable:** every endpoint (style, tiles, terrain, weather) can be changed and points to a self-hostable alternative. That avoids F-Droid's TetheredNet label.
- **User-Agent:** `Fernweh-Android/<version>`. It names the app (OpenFreeMap requires that) and nothing about the user.
- **One gate:** all requests, including MapLibre's own, pass through the host's gateway, which checks declared hosts and the offline switch.

## Consequences
- Terms are re-checked before each release. A change of terms is a change of this ADR.
