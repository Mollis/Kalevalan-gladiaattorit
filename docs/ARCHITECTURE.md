# Kalevalan Gladiaattorit — Technical Architecture & Roadmap

## 1. Guiding Principles

1. **Pure Kotlin Core Engine (Zero Android Dependencies):**
   - All game rules—`48×48` sub-grid math, multi-ray Line of Sight (LoS), deterministic WeGo turn resolution, collision physics, Runolaulu channeling, AI planner, calendar, leagues, aging/retirement—live in a pure Kotlin JVM module (`:core`).
   - **Benefits:** Instant JVM unit tests (no emulator needed to test combat math), deterministic replays, and clean readiness for future asynchronous PvP (submit `TurnOrders` JSON → run deterministic `WeGoResolver`).
2. **Native Android + Google Filament 3D + Jetpack Compose:**
   - **3D Rendering:** Google Filament (`filament-android`, `filament-utils-android`, `gltfio-android`) hosted in a `SurfaceView` / `TextureView` embedded smoothly inside Jetpack Compose (`AndroidView`).
   - **UI / HUD / Meta-Screens:** Jetpack Compose (Material 3 + custom Epic Kalevala dark iron/gold/birch theme), designed exclusively for **Portrait** one-handed ergonomics.
3. **Localization & Language Pack Ready from Day 1:**
   - Default language: **English (`en`)**.
   - All UI text, class/race names, spell descriptions, telegraph barks, and narrative events use structured translation keys backed by Android string resources + JSON-loadable language packs (`assets/lang/en.json`, future `fi.json`, etc.).
4. **Offline-First Local Persistence:**
   - Campaign saves stored locally using Kotlin Serialization (JSON snapshots) and/or Room DB, supporting multiple dynasty save slots and quick battle autosave.

---

## 2. Multi-Module Gradle Project Structure

```text
areena/
├── docs/
│   ├── GDD.md                    # Game Design Document
│   └── ARCHITECTURE.md           # This document
├── core/                         # Pure Kotlin JVM module (no Android SDK deps)
│   └── src/main/kotlin/com/kalevala/gladiators/core/
│       ├── grid/                 # 16x16 major tiles, 48x48 sub-grid, pathfinding, spacing
│       ├── los/                  # Multi-ray LoS, partial cover %, obstacle intersection
│       ├── combat/               # WeGo resolver, reach tiers, collisions, INT telegraphs
│       ├── magic/                # Väki, spells, Runolaulu channeling & Mahtisäe escalation
│       ├── model/                # Gladiators, 12 classes, 6 races, items, arenas, status effects
│       ├── ai/                   # Tactical WeGo AI planner
│       ├── campaign/             # 24-tick calendar, divisions 10->1->Champ, Kalevala specials
│       ├── meta/                 # Aging, injuries, retirement, legacies, legend research, shop
│       └── i18n/                 # Language pack key definitions & interpolation
├── app/                          # Android Application module
│   └── src/main/
│       ├── assets/
│       │   ├── lang/en.json      # English language pack (base)
│       │   ├── data/             # Classes, races, spells, items, arenas JSON tables
│       │   ├── models/           # .glb / .gltf 3D assets (Filament gltfio)
│       │   └── environments/     # IBL / skybox KTX lighting assets for Filament
│       └── kotlin/com/kalevala/gladiators/
│           ├── render/           # FilamentSceneController, ArenaRenderer, CameraController, PathOverlay
│           ├── input/            # Drag-to-move raycasting, target picking, pinch-zoom & orbit
│           ├── ui/
│           │   ├── arena/        # Portrait Battle HUD, Action Bar, Telegraph Banner
│           │   ├── camp/         # Guild Camp, Roster, Training, Shop, Calendar
│           │   ├── league/       # Division Standings, Kalevala Tournament brackets
│           │   └── theme/        # Epic Kalevala Compose typography & colors
│           └── data/             # SaveRepository, SettingsRepository, AssetLoader
└── gradle/
```

---

## 3. Core Simulation Architecture (`:core`)

### 3.1 Coordinate System (`48×48` Sub-Grid)
- Major tile `(tx, ty)` ∈ `[0..15] × [0..15]`.
- Sub-cell `(sx, sy)` ∈ `[0..47] × [0..47]`, where `tx = sx / 3`, `ty = sy / 3`.
- World space mapping in Filament: `1 major tile = 1.5m`, `1 sub-cell = 0.5m` → Arena floor is `24m × 24m`, giving crisp silhouettes and clear visual spacing at elevated camera angles.
- Spacing invariant: for two standard `1×1` characters at `(x1, y1)` and `(x2, y2)`:
  `max(|x1 - x2|, |y1 - y2|) >= 2` (at least 1 empty sub-cell between them).

### 3.2 Deterministic WeGo Resolver
```kotlin
data class TurnOrders(
    val turnNumber: Int,
    val orders: Map<GladiatorId, GladiatorOrder>
)

data class GladiatorOrder(
    val action: CombatAction,        // Strike, RangedShot, Spell, Runolaulu, Block, Charge, ParryStepIn, Prepare, None
    val movePath: List<SubCell>,     // Plotted by drag-to-move (validated against max range & obstacles)
    val facingHint: SubCell? = null  // Visual facing only
)
```
`WeGoResolver.resolve(state: BattleState, playerOrders: TurnOrders, enemyOrders: TurnOrders, rng: SeededRng): TurnResolutionResult`

Outputs:
- `nextState: BattleState`
- `timelineEvents: List<BattleEvent>` — structured animation & log events (`AttackEvent`, `LoSCritThroughCoverEvent`, `RunolauluVerseEvent`, `MovementStepEvent`, `CollisionKnockdownEvent`, `CollisionTripEvent`, `TelegraphWarningEvent`, etc.) that the Filament 3D layer animates smoothly in sequence/parallel!

### 3.3 Multi-Ray Line of Sight (`los/`)
- Casts `N` rays (e.g., 9 rays across the target's sub-cell / visual volume) from shooter center to target sample points using 2D DDA / Bresenham grid traversal against obstacle height/opacity flags.
- `visibilityRatio = clearRays / totalRays` (`0.0f .. 1.0f`).
- `effectiveHitChance = baseHitChance * visibilityCurve(visibilityRatio)`.
- If `visibilityRatio > 0f` (or narrow gap): a **Critical Hit** roll can trigger `NeedleEyeBypass`, dealing crit damage even when partial cover would normally cause a miss.
- Obstacle model includes `destructible: Boolean`, `maxHp: Int`, `currentHp: Int`, `coverHeight: CoverHeight` from Day 1 for future destructibility.

### 3.4 Google Filament 3D Layer (`app/.../render/`)
- **Phase 1 (Milestone 1 — Playable Vertical Slice):**
  - Procedurally generated clean PBR meshes in Filament (carved stone/timber 16×16 arena tiles with subtle 3×3 sub-grid lines on selection, 3D stone pillars/boulders/braziers, stylized 3D gladiator pawns/figures with distinct weapons/shields/auras, glowing 3D drag-path ribbons, LoS preview beam with hit% badge, Rune circles on the ground).
- **Phase 2+ (Visual Polish):**
  - Replace procedural pawns with bespoke low-poly/stylized `.glb` animated character models & Epic Kalevala arena props via `gltfio-android` without changing a single line of `:core`!
- **Camera Controller:**
  - Orbit + pitch camera anchored behind the currently selected gladiator (`yaw`, `pitch` clamped e.g. `25°..65°`, `distance` pinch-zoomable), smooth interpolation when switching active gladiator.
  - Screen-to-ground plane raycasting converts finger drags directly into `48×48` sub-cell paths.

---

## 4. Phased Development Roadmap

### Milestone 1 — Core Engine & Playable 3D WeGo Arena (Vertical Slice)
- Initialize native Android Gradle project (Kotlin, Jetpack Compose, Google Filament, pure `:core` module).
- Implement `:core` 48×48 sub-grid, spacing rules, reach tiers, multi-ray LoS + cover crit, WeGo resolution (Phase 1 Actions → Phase 2 Movement & Collisions), Runolaulu channeling + concentration checks, and INT telegraph warnings + unit test suite.
- Build Google Filament 3D arena (16×16 / 48×48), behind-character adjustable camera, drag-to-move range line, and Portrait Jetpack Compose Battle HUD.
- Playable 1v1 and 3v3 skirmish matches against AI with starter archetypes (Shieldbearer, Spearwarden, Blade Skirmisher, Longbow Marksman, Rune-Singer, Battle-Priest).

### Milestone 2 — All 12 Classes, 6 Races & Full Runolaulu / Item Foundation
- Complete all 12 classes and 6 races with distinct abilities, reach counters (Parry+Step-In+Shove, Charge), and escalating *Mahtisäe* verses.
- Basic Shop (weapons, shields, armor, spell scrolls) and equipment stats (HP + Armor).
- Multiple arena layouts with varied obstacle setups.

### Milestone 3 — Dynasty Meta-Game, Calendar & Division Ladder
- 24-tick bi-weekly calendar loop with scheduled matches and holiday/rest weeks.
- Recruitment (ages 18–26), aging, injuries (1–4 months) & scars (weeks), retirement (40–60) with 50% gear gold + Legacies.
- Roster management (3 active, up to 6 reserve) and training grounds.
- Divisions 10 → 1 → Championship League with promotion & relegation + persistent saves.

### Milestone 4 — Kalevala Special Tournaments, Legends & Deep Meta
- Main story arc & the 5 Kalevala Special Tournaments (*Village Ring → Sacred Grove → Smith's Forge → Pohjola's Ice → Tuonela / Sampo's Hall*).
- Legend Research (6–12 month projects → 3–6 month blessings/artifacts/spells).
- Jobs, Side Adventures (3–6 gladiators), Magic Components (*Taikaosat*), crafting, and advanced item modifiers (`+10% magic dmg`, etc.).

### Milestone 5 — Epic Visual Polish, Audio, Localization & PvP Exploration
- Custom `.glb` Epic Kalevala 3D character models, animations, VFX particles, and kantele/runolaulu soundscapes.
- Finnish (`fi`) and additional language packs.
- Explore asynchronous PvP using the deterministic `TurnOrders` protocol.
