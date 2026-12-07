# Pocket Lagoon: Cozy Fishing

A cozy, short-session Android fishing game built with **Kotlin**, **Jetpack Compose (Material 3)**, **Room**, **Preferences DataStore**, and **Jetpack Glance**.

## Screenshots

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/01-dock.png" width="240" alt="Dock start menu"><br><sub>Dock: coins, rank, tackle box &amp; fishing spots</sub></td>
    <td align="center"><img src="docs/screenshots/02-fishing-idle.png" width="240" alt="Fishing scene"><br><sub>2.5D water scene with patrolling fish shadows</sub></td>
    <td align="center"><img src="docs/screenshots/03-drag-cast.png" width="240" alt="Drag-and-drop cast"><br><sub>Drag-and-drop cast with distance &amp; depth readout</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/04-waiting-for-bite.png" width="240" alt="Waiting for a bite"><br><sub>Bobber drifting, waiting for a bite</sub></td>
    <td align="center"><img src="docs/screenshots/05-tackle-store.png" width="240" alt="Tackle Store"><br><sub>Tackle Store: baits, lures, rods &amp; widget themes</sub></td>
    <td align="center"><img src="docs/screenshots/06-trophy-room.png" width="240" alt="Trophy Room"><br><sub>Trophy Room, PB Locker &amp; Species Dex</sub></td>
  </tr>
</table>

<sub>Captured on a Pixel 7 Pro from `main` @ 9777384.</sub>

## Features
- **6 Unlockable Florida/Southeast Biomes:** Freshwater Canal, Lily Pads & Swamp, Deep River Springs, Brackish Estuary & Mangroves, Grass Flats, and Offshore Reef & Pier.
- **113 Native Species & 250 Color Morphs:** Biologically grounded color variations (`assets/species_catalog.json`) with verified binomial scientific names and field-guide descriptions.
- **Drag-and-Drop + Hold-and-Slide Casting:** Drag and drop the bobber anywhere across the water (`8 ft` to `52 ft`) or hold and slide the Cast button (`-45°` to `+45°`).
- **Underwater Silhouette AI & Weight-Scaled Reeling:** Patrolling depth-layered shadows that approach, inspect, nibble, or reject tackle (`?`), with snappy reeling for small panfish and multi-surge fights for trophies.
- **Cascading Natural Baits vs. Filtering Artificial Lures:** Consumable baits (`-25%` faster bites) vs. reusable lures (Tier 3–4 bycatch filtering, snag risk, 50%-off replacement) plus a 3-hour passive Crab Trap.
- **PB Locker, Trophy Room & Home Screen Tank Widget:** Stash catches for later, browse Personal Bests and the Species Dex, and pin any catch to a 4-theme **Jetpack Glance** home screen widget (`LIVE_TANK`, `WOOD_PLAQUE`, `REEF_TANK`, `NIGHT_GLOW`).
- **Tactile Vibrations:** Custom Android vibration waveforms for casts, nibbles, bites, surges, high tension, and catches (toggleable on the Dock screen).

## Build & Test
- **Min SDK:** 26 | **Compile/Target SDK:** 35 | **Java:** 17
- Build debug APK & run unit tests:
  ```bash
  ./gradlew testDebugUnitTest assembleDebug --no-daemon
  ```
- On Windows PowerShell (if `PATH` contains quoted entries):
  ```powershell
  $env:PATH = $env:PATH.Replace('"', ''); .\gradlew.bat testDebugUnitTest assembleDebug --no-daemon
  ```
