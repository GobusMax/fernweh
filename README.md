# Fernweh (working name)

A local-first outdoor app: plan, view, explore, record and share routes with no account and no
server. Everything works offline once an area is downloaded. Plugins add analyses and layers;
the first is [Ridge Light](../ridge_light), which estimates direct sun and terrain shade along a hike.
Connectors to trail databases (wanderer first) are optional and come later.

**Status:** milestone 1 in progress (see `docs/plans/m1.md`). The skeleton builds and shows an empty screen.

## Principles
- **Offline after one download.** No account and no server of our own.
- **Declared network use, enforced by the app.** Plugins have no network code of their own, and a global offline switch stops everything.
- **Lossless, portable data.** GPX in and out, and originals kept unchanged.
- **Accessibility target:** WCAG 2.2 AA.
- **Free software:** GPL-3.0-or-later, no trackers.

## Building
Needs JDK 21, the Android SDK (platform 37), and a checkout of `ridge_light` next to this repository.

```sh
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk
./gradlew check
./gradlew :androidApp:assembleDebug
```

## Layout
See `ARCHITECTURE.md` for the modules and their rules, `docs/adr/` for decisions, and
`docs/research/` for the research behind them.

## Licence
GPL-3.0-or-later; see `LICENSE`.
