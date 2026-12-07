# Pocket Lagoon: Cozy Fishing — Multi-Agent Handoff & Review Brief

Welcome to the **Android Game** wmux workspace (`ws-bad73ef9-6dff-4cce-afb5-36154592ece2`, `D:\Android Game`).
This handoff summarizes everything built so far and defines the A2A review mission for **Claude Code**, **Antigravity CLI (agy)**, **Codex CLI**, and **Grok**.

---

## 1. App Overview
- **Title:** Pocket Lagoon: Cozy Fishing (`app_name`: `Pocket Lagoon`, widget: `Pocket Lagoon Tank`)
- **Application ID / Namespace:** `com.dreamscoping.pocketlagoon`
- **GitHub Repository:** `https://github.com/psijico/pocket-lagoon` (Private, default branch `main`, remote `origin`)
- **Tech Stack:** Kotlin, Jetpack Compose (Material 3), Navigation Compose, Room v4 (KSP), Preferences DataStore, Jetpack Glance (`glance-appwidget`), Android `Vibrator`/`VibratorManager` haptics.
- **SDK / Toolchain:** Min SDK 26, Compile/Target SDK 35, Java 17, Gradle 8.11.1 (`gradlew.bat`).

### Current Feature Set
1. **Dock Start Menu (`ui/menu/HomeMenuScreen.kt`) — Launch Screen:**
   - Coastal lagoon-themed Dock hub with Coins, Trophy Tokens, Rank/XP progress bar, and persisted **Vibe ON/OFF** toggle.
   - 3 colorful quick tiles (**Store**, **Trophies**, **Crab Trap** 3-hour passive reward).
   - Quick **Tackle Box** (Baits / Lures toggle, unlocked Rod chips, emergency free worms).
   - 6 large (`166.dp`) scenic **Fishing Location** cards using biome background art (`FRESHWATER_CANAL` R1, `LILY_PADS_SWAMP` R3, `DEEP_RIVER_SPRINGS` R5, `BRACKISH_ESTUARY` R7, `GRASS_FLATS` R9, `OFFSHORE_REEF_PIER` R12).
2. **Fishing Gameplay & 2.5D Water Scene (`ui/fishing/FishingScreen.kt`, `WaterSceneCanvas.kt`, `game/`):**
   - Minimal single-row top HUD + 1-tap horizontal **Bait & Lure bar** while idle + `QuickTacklePickerDialog`.
   - **Full-Water Drag-and-Drop Bobber Casting** (`8 ft` to `52 ft`, near dock to far horizon) + **Hold & Slide Cast Button** (`-45°..+45°` symmetrical angle + power meter).
   - 4–6 patrolling dark fish silhouettes (`ActiveShadow`) across `SURFACE`, `MID_COLUMN`, and `BOTTOM` with `PATROLLING → APPROACHING → INSPECTING → NIBBLING → BITING / REJECTED (?)` AI (`game/WaterScene.kt`).
   - Weight- and difficulty-scaled reeling mini-game (`FishingEngine.computeReelingProfile`) so small panfish reel in briskly (~2–3s) while heavy trophies deliver multi-surge fights.
   - **Caught Modal:** Sell (Coins + XP), Release (+1.5x XP + Trophy Tokens), or **Keep in PB Locker** (`isInLocker = true`), plus universal **Pin to Home Tank** toggle.
   - **Vibrations (`game/HapticManager.kt`):** Distinct waveforms for cast release, nibbles, bites, hook set, reel ticks, surges, high tension warnings, catch celebration, line snaps, and UI taps.
3. **Category-Sorted Store (`ui/tackle/TackleShopScreen.kt`):**
   - Sticky 4-category tabs (**Baits**, **Lures**, **Rods**, **Themes**) + depth filters (`All Depths`, `Topwater`, `Mid`, `Deep`).
   - Consumable cascading Natural Baits (`<= tier`, -25% inspect/bite time) vs. reusable Artificial Lures (Tier 3 skips Common, Tier 4 skips Common & Uncommon, 1.75x target boost, cover snagging & 35% tension break-off with 50%-off replacement).
4. **Trophy Room, PB Locker & Species Dex (`ui/trophy/TrophyLogScreen.kt`):**
   - Personal Bests, Stashed PB Locker (cash in or release later, prompting pin resolution if pinned), Species Dex with binomial `latinName` & 2–3 sentence field-guide descriptions, and universal **Display on Widget** pinning.
5. **Home Screen Widget (`widget/TrophyWidget.kt`):**
   - Jetpack Glance widget with 4 unlockable themes (`LIVE_TANK`, `WOOD_PLAQUE`, `REEF_TANK`, `NIGHT_GLOW`), 640px `RGB_565` tinted fish composite, weight/length/location/Latin name (responsive width), and `"TRAP FULL!"` badge.
6. **Species & Visual Asset Pipeline:**
   - `app/src/main/assets/species_catalog.json`: **113 unique native Florida/Southeast species** with **250 biologically accurate color morphs** (2–4 per species), strict binomial `latinName`, `description`, `nativeBiomes`, and `depthZone`.
   - `app/src/main/res/drawable-nodpi/`: **65 RGBA PNGs** (16 grayscale fish family bases, 10 pattern/belly/fin tint masks, 3 dark shadows, 6×3 parallax biome layers, 4 widget frames, tank glass overlay, 13 tackle icons) + 6 vector badges in `drawable-anydpi-v24/` + 20 vector fallbacks in `drawable/`.
   - Dynamic multi-layer bitmap tinting in `game/FishSpriteRenderer.kt` & `ui/render/FishSpriteRenderer.kt`.

---

## 2. Codebase Map
- `app/src/main/java/com/dreamscoping/pocketlagoon/data/` — Room v4 (`AppDatabase`, `CatchDao`, `FishCatchEntity`, `CatchRepository`), DataStore (`GamePrefsRepository`), catalogs (`SpeciesCatalog`, `TackleCatalog`, `VisualAssetRegistry`), spawn engine (`WeightedSpawnEngine`), models (`GameModels`, `FishColorVariant`, `FishFormatters`).
- `app/src/main/java/com/dreamscoping/pocketlagoon/game/` — `FishingEngine`, `FishingViewModel`, `WaterScene`, `FishSpriteRenderer`, `HapticManager`.
- `app/src/main/java/com/dreamscoping/pocketlagoon/ui/` — `PocketLagoonAppScreen`, `menu/HomeMenuScreen`, `fishing/FishingScreen`, `fishing/WaterSceneCanvas`, `tackle/TackleShopScreen`, `trophy/TrophyLogScreen`, `render/FishSpriteRenderer`, `theme/Theme`.
- `app/src/main/java/com/dreamscoping/pocketlagoon/widget/` — `TrophyWidget`.
- `app/src/test/java/com/dreamscoping/pocketlagoon/FishingEngineTest.kt` — 12 unit tests covering catalog integrity, spawn math, tackle economy, shadow AI, cast symmetry, reeling profiles, and asset registry.

---

## 3. Build, Test & Deploy Commands (Windows PowerShell)
> **Note:** On this Windows host, `$env:PATH` contains quoted entries that break AGP's forked test JVM unless stripped. Always run:
```powershell
$env:PATH = $env:PATH.Replace('"', ''); .\gradlew.bat testDebugUnitTest assembleDebug --no-daemon
```
- Built APK: `D:\Android Game\app\build\outputs\apk\debug\app-debug.apk`
- Wireless ADB (paired Pixel 7 Pro): `adb connect 192.168.1.43:42025` (or `adb mdns services`) → `adb install -r "d:\Android Game\app\build\outputs\apk\debug\app-debug.apk"` → `adb shell am start -n com.dreamscoping.pocketlagoon/.MainActivity`.

---

## 4. WMUX A2A Team Roster & Review Mission
Workspace: **Android Game** (`ws-bad73ef9-6dff-4cce-afb5-36154592ece2`)

| Agent | Pane Tag | Pane ID | Primary Focus |
|---|---|---|---|
| **Claude Code** | `#w10-1` | `pane-5dea172e-9c20-4054-bb5e-7c2b04b48b9e` | Game Code, Architecture, State Machines & A2A Synthesis |
| **Grok** | `#w10-2` | `pane-f7d7c3f1-5322-436b-bcd0-7219ee8b44d8` | Data Models, Species/Morph Catalog, Economy & Progression |
| **Codex CLI** | `#w10-3` | `pane-31e36f8a-22a2-48d9-9184-e1df25ffdc82` | Physics/Gameplay Loop, Concurrency, Tests & Performance |
| **Antigravity CLI (agy)** | `#w10-5` | `pane-f4d86261-5caf-4041-a720-d2e3bd4f4fd5` | UI/UX, 2.5D Canvas/Visual Models, Sprites & Glance Widget |

### A2A Collaboration Protocol
1. Call `a2a_discover` and `a2a_set_skills` to advertise your role & capabilities.
2. Join/use the shared public channel `pocket-lagoon-review` (Claude creates it if absent; all peers join via `channel_join`).
3. Inspect the actual code & assets in `D:\Android Game` (do **not** modify app code during the review round unless asked by the user).
4. Exchange critiques and cross-check ideas with peers via `send_message` (targeting `to: "ws-bad73ef9-6dff-4cce-afb5-36154592ece2"` with `pane_id: "#w10-1" | "#w10-2" | "#w10-3" | "#w10-5"`) and post summaries to `pocket-lagoon-review`.
5. Produce crisp, actionable, file-referenced recommendations across **UI**, **Game Code**, and **Models** (data models, Room/DataStore models, species/tackle catalog, and 2D/2.5D visual/sprite models).
