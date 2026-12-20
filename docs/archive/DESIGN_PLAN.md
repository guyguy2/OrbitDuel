# Orbit Duel - 16-Bit Asymmetric 2-Ship Gravity-Well Arena Combat Design & Technical Specification

## 1. Executive Summary & Owner Sign-Off Decisions

**Orbit Duel** is a clean-room, original-IP, 16-bit 2D asymmetric 2-ship gravity-well arena combat game built for Android in **libGDX 1.14.2 (Kotlin)**. Inspired by classic Newtonian gravity-well space dueling (*Spacewar!* lineage and early-1990s asymmetric fleet combat researched in `/Users/guy/dev/android/_archive/plans/star-control-melee-research.md`), it distills high-tension 20-60 second tactical dogfights into a crisp, offline-first mobile experience with zero third-party IP overlap.

### Locked Owner Decisions (Signed Off)
- **Game Title:** `Orbit Duel`
- **Android Package ID:** `com.happypuppy.orbitduel` (`cicd/apps.json` alias: `orbitduel`)
- **Repository Directory:** `/Users/guy/dev/android/games/orbit-duel/`
- **Engine & Language:** `libGDX 1.14.2` + Kotlin (JVM `17` target)
  - *Rationale (per `games/AGENTS.md`):* Matches the active HappyPuppyApps 2D games stack (sub-5 MB R8 APK, ~700 ms cold start, 16 KB ELF alignment, sub-second pure-Kotlin JVM unit tests for deterministic 60 Hz physics and AI), and directly reuses the proven toroidal math, `#FF00FF` 16-bit sprite pipeline, normalized `.wav` audio stack, and `ExtendViewport` dual-control architecture from `meteor-blitz`.

### Build, Play & Workspace Compliance
- **Toolchain:** Gradle `9.9.2`, Android Gradle Plugin `9.5.2` (built-in Kotlin; do NOT apply `org.jetbrains.kotlin.android`), `gradle/gradle-daemon-jvm.properties` pinned to JDK `21`, `Test` tasks configured with JDK `21` toolchain.
- **SDK & ABI:** `minSdk = 26`, `compileSdk = 36`, `targetSdk = 36` (enforced via `androidComponents` release policy gate), `abiFilters += listOf("arm64-v8a", "x86_64")`.
- **16 KB Page Alignment:** Extract `natives-arm64-v8a` and `natives-x86_64` `.so` libraries into git-ignored `app/src/main/jniLibs/` via `:app:copyAndroidNatives` with `packaging.jniLibs.useLegacyPackaging = false`.
- **Release Optimization:** `isMinifyEnabled = true`, `isShrinkResources = true`, `app/proguard-rules.pro` keeping `com.badlogic.gdx.**` and native methods, `ndk.debugSymbolLevel = "SYMBOL_TABLE"`.
- **Orientation & Viewport:** `sensorLandscape`, UI layer on `ExtendViewport(960f, 540f)` (Y-up), world layer on a dedicated dynamic-zoom `OrthographicCamera`.
- **Offline-First Privacy:** Zero `INTERNET` permission in `AndroidManifest.xml`, no ads, no IAP, no analytics, no telemetry.
- **Dependencies:** `androidx.core:core-splashscreen:1.2.0`, `com.badlogicgames.gdx:gdx:1.14.2`, `com.badlogicgames.gdx:gdx-backend-android:1.14.2`, `junit:junit:4.13.2`.
- **Workspace Contract:** MIT `LICENSE` (`Copyright (c) 2026 guyguy2`), `AGENTS.md` + `CLAUDE.md -> AGENTS.md` symlink, shared skills synced via `bash /Users/guy/dev/android/android-hub/scripts/sync-skills.sh --repo /Users/guy/dev/android/games/orbit-duel`.
- **Canonical Emulator:** `Pixel_10` on `-s emulator-5564` (never run bare `adb`, never install test builds on physical phones, pass `-read-only` for parallel instances).

### Reference Templates
- `/Users/guy/dev/android/games/meteor-blitz/` (toroidal math, dual touch controls, libGDX `1.14.2` / Gradle `9.9.2` / AGP `9.5.2` build & R8 setup)
- `/Users/guy/dev/android/games/root-beer-rush/` (16-bit `#FF00FF` sprite alpha-cut + normalized `.wav` audio pipeline)
- `/Users/guy/dev/android/games/common_ui/STANDARDS.md`, `/Users/guy/dev/android/games/common_ui/ASSET_PIPELINE.md`, `/Users/guy/dev/android/games/common_ui/libgdx/LIBGDX_GUIDE.md`

---

## 2. Core Physics, Toroidal Arena & Dynamic Zoom Camera

All physics, toroidal geometry, weapons, specials, AI, match rules, and persistence codecs live in 100% pure Kotlin under `app/src/main/java/com/happypuppy/orbitduel/sim/` with zero `android.*` or `com.badlogic.gdx.*` imports.

### 2.1 Fixed-Timestep Simulation & Toroidal Space (`OrbitEngine.kt`, `ToroidalMath.kt`)
- **Fixed Step:** `STEP = 1f / 60f` (`60 Hz`), `rawDt` clamped to `<= 0.05f`, maximum `4` substeps per render frame.
- **Deterministic PRNG:** Pure-Kotlin `SplitMix64` seeded per match/round so warp-in angles, asteroid spawns, Blink fallbacks, and AI jitter are 100% reproducible in JVM tests.
- **Arena Bounds:**
  - `WORLD_W = 1600f`, `WORLD_H = 1100f` (coordinates `x in [0f, 1600f)`, `y in [0f, 1100f)`).
  - Central Planet coordinates: `(PLANET_X, PLANET_Y) = (800f, 550f)`.
  - Maximum shortest toroidal separation between any two points: `sqrt(800^2 + 550^2) = 970.8 u`.
- **Toroidal Helpers (`ToroidalMath`):**
  - `wrapX(x) = ((x % WORLD_W) + WORLD_W) % WORLD_W`
  - `wrapY(y) = ((y % WORLD_H) + WORLD_H) % WORLD_H`
  - `toroidalDeltaX(fromX, toX)` in `[-800f, +800f]`
  - `toroidalDeltaY(fromY, toY)` in `[-550f, +550f]`
  - `toroidalDist(x1, y1, x2, y2)` and `toroidalDistSq(...)`
  - `shortestAngleDelta(fromDeg, toDeg)` in `[-180f, +180f]`
  - `segmentCircleIntersectToroidal(...)` for hitscan beams against asteroids and enemy ships across wrap seams.

### 2.2 Central Gravity Well, Gravity Whip & Planet Collisions (`PhysicsAndGravitySystem.kt`)

| Constant | Value | Purpose |
|---|---|---|
| `PLANET_RADIUS` | `58f u` | Solid planetary core collision radius |
| `GRAVITY_MAX_RADIUS` | `460f u` | Outer distance where gravity tapers smoothly to `0` |
| `GRAVITY_SOFTEN_MIN_D` | `76f u` | Minimum clamped radius (`PLANET_RADIUS + 18f`) preventing singularity spikes |
| `GRAVITY_MU` | `2_400_000f` | Gravitational strength parameter (`u^3 / s^2`) |
| `WHIP_RING_INNER` / `OUTER` | `82f` / `155f u` | Visual dashed orbital slingshot skim halo |
| `STANDARD_DRAG_PER_SEC` | `0.965f` | Near-vacuum inertial retention (`vel *= pow(drag, dt)`) |
| `MIRAGE_DRAG_PER_SEC` | `0.06f` | Active micro-thruster stop-on-a-dime braking for `Mirage Skiff` |
| `SLINGSHOT_COAST_DECAY` | `0.72f` | Gentle per-second decay applied ONLY to speed exceeding `effectiveMaxSpeed` while coasting |
| `SLINGSHOT_THRUST_DECAY` | `0.35f` | Faster decay toward `effectiveMaxSpeed` if holding thrust above speed cap |
| `HARD_SPEED_CAP` | `680f u/s` | Absolute anti-tunneling velocity ceiling |
| `PLANET_BOUNCE_MIN_SPEED` | `195f u/s` | Minimum radial outward bounce speed on planet impact |
| `PLANET_IMPACT_DAMAGE` | `2` crew | Crew damage per planet collision (`0` if `Aegis` Energy Shield is active) |
| `PLANET_GRACE_SEC` | `0.45f s` | Post-bounce damage invulnerability window preventing multi-frame hits |

- **Gravitational Acceleration Formula:**
  - For any body with `gravityScale > 0f` at toroidal distance `d < GRAVITY_MAX_RADIUS` from `(800f, 550f)`:
    ```kotlin
    val taper = 1f - (d / GRAVITY_MAX_RADIUS) * (d / GRAVITY_MAX_RADIUS)
    val dClamped = max(d, GRAVITY_SOFTEN_MIN_D)
    val accel = (GRAVITY_MU / (dClamped * dClamped)) * taper * surgeGravityMultiplier * gravityScale
    ```
  - Sample pull magnitudes (at `surgeGravityMultiplier = 1.0f`, `gravityScale = 1.0f`):
    - `d = 90 u`: `285 u/s^2` (strong slingshot acceleration)
    - `d = 150 u`: `95 u/s^2` (smooth orbital curve)
    - `d = 260 u`: `24 u/s^2` (gentle inward tug)
    - `d >= 460 u`: `0 u/s^2` (open space)
- **Slingshot ("Gravity Whip") Momentum Rule:**
  1. Engine thrust adds `effectiveAccel * STEP` along the ship's facing vector.
  2. If `thrusting == true` and current `speed <= effectiveMaxSpeed`, the new velocity magnitude is clamped to `effectiveMaxSpeed`.
  3. Gravity, planet bounce, and weapon knockback are applied **after** engine thrust and are **never clamped** to `effectiveMaxSpeed` (only capped at `HARD_SPEED_CAP = 680f`).
  4. When `speed > effectiveMaxSpeed`:
     - **Coasting (`thrusting == false`):** Excess velocity above `effectiveMaxSpeed` decays gently (`excess *= pow(0.72f, dt)`), letting a ship skim the Gravity Whip ring (`r <= 155 u`) and slingshot `+35% to +65%` faster than its engine cap across the arena.
     - **Thrusting (`thrusting == true`):** Engine thrust still steers velocity direction, while excess speed settles back toward `effectiveMaxSpeed` faster (`excess *= pow(0.35f, dt)`).
  5. Whenever a ship exits `r <= 170 u` with `speed >= effectiveMaxSpeed * 1.18f` and `whipCooldown <= 0f`, emit `SimEvent.GravityWhipBoost(shipSlot)` (triggers `gravity_whip.wav` + slipstream glow trail, `1.5 s` event cooldown).
- **Planet Collision Resolution:**
  - When `d < PLANET_RADIUS + ship.radius`:
    - Resolve position to `PLANET_RADIUS + ship.radius + 2f` along outward unit normal `n`.
    - Decompose velocity into radial `vRad = dot(v, n)` and tangential `vTan = v - n * vRad`.
    - Set `v = vTan * 0.75f + n * max(abs(vRad) * 0.75f, PLANET_BOUNCE_MIN_SPEED)`.
    - If `planetGraceTimer <= 0f`: apply `PLANET_IMPACT_DAMAGE = 2` (blocked to `0` if `Aegis` Shield is active), set `planetGraceTimer = 0.45f`, emit `SimEvent.PlanetBounce(shipSlot, appliedDamage)`.

### 2.3 Drifting Destructible Asteroids
- **Population:** `4` active drifting asteroids (`2 Medium` radius `24 u`, `3 HP`, mass `3.0`; `2 Small` radius `15 u`, `1 HP`, mass `1.5`).
- **Drift & Gravity:** Initial speed `38..72 u/s`, gentle spin `+-25..70 deg/s`, `gravityScale = 0.25f` (bounces elastically off the planet without taking damage).
- **Respawn:** Destroyed asteroids respawn `6.0 s` later at a random perimeter point `>= 240 u` from both ships and the planet (disabled once Gravity Surge begins).
- **Combat & Ship Interactions:**
  - Projectiles (`Torpedo`, `Ion Bolt`, `Plasma Lance`, `Dart`, `Tail Torpedo`, `Snare Drone`) collide with asteroids, expire, and deal their normal damage to asteroid HP.
  - Hitscan beams (`Point-Defense`, `Arc Beam`, `Focused Beam`) stop at the first intersecting asteroid along the beam segment and deal `1` damage to the rock.
  - Ship-vs-asteroid collision resolves with mass-weighted elastic impulse; deals **`1` crew damage** only if relative closing speed `>= 185 u/s` (`0.35 s` asteroid-damage grace; blocked by active `Aegis` Shield).

### 2.4 Anti-Stall Gravity Surge Timer (`90 s`)
To prevent indefinite kiting stalemates while preserving tactical pacing:
- **`0.0 .. 74.9 s`:** Standard arena rules (`surgeGravityMultiplier = 1.0f`, `surgeRegenMultiplier = 1.0f`, `surgeDamageMultiplier = 1.0f`).
- **`75.0 s`:** HUD displays an amber `"GRAVITY SURGE IN 15s"` warning chip and emits `SimEvent.SurgeWarning` (`surge_warning.wav`).
- **`90.0 s` (Gravity Surge Active):**
  - `surgeGravityMultiplier` ramps linearly from `1.0f` to `1.85f` over `20 s`.
  - Both ships gain `+35%` energy regeneration (`surgeRegenMultiplier = 1.35f`) to reward aggressive exchanges.
  - Asteroid respawning halts so cover gradually thins out.
  - Every `8.0 s`, a visual pulsing Solar Flare ring sweeps outward from the planet core (`r: 58 -> 460 u`) applying a gentle `45 u/s` inward pull nudge to ships outside `320 u`.
- **`135.0 s` (Overload Sudden Death):** All weapon and beam damage increases by `+50%` (rounded up, minimum `+1`) so every 1v1 round resolves decisively within `~2.5` minutes.

### 2.5 Smooth Dynamic Zoom Camera & Readability Bounds (`ArenaCameraController.kt`)
- **Dual Camera Architecture:**
  - **World Camera:** Dedicated `OrthographicCamera` sized to `(540f * screenAspect, 540f)` base units, scaled by continuous `camZoom`.
  - **UI Camera:** `ExtendViewport(960f, 540f)` (Y-up) rendering the Option A Top HUD Bar, modal overlays, and side-wing touch controls at crisp fixed scale independent of world zoom.
- **Toroidal Midpoint & Framing:**
  - Compute shortest toroidal offset `(dx, dy) = (toroidalDeltaX(p1.x, p2.x), toroidalDeltaY(p1.y, p2.y))`.
  - Ship midpoint: `mid = wrap(p1 + 0.5 * (dx, dy))`.
  - When both ships are within `420 u` of the planet, blend camera target `15%` toward `(PLANET_X, PLANET_Y)` along shortest toroidal delta so the gravity well remains clearly framed during orbital chases.
  - **Vertical HUD / Thumb Bias:** Offset camera center by `-16f * camZoom` on Y (shifting world action slightly downward in camera-center terms, i.e., visually higher away from bottom thumbs and centered beneath the `52 u` Top HUD Bar).
- **Zoom Bounds & Minimum Readable Ship Scale:**
  - `needW = abs(dx) + 340f`
  - `needH = abs(dy) + 280f`
  - `targetZoom = clamp(max(needW / (540f * screenAspect), needH / 540f), MIN_ZOOM, MAX_ZOOM)`
  - **`MIN_ZOOM = 0.72f`:** Tight dogfight view (`~691 x 389 u` on `16:9`, `~864 x 389 u` on `20:9`). Ships render large and expressive (`~58-74` virtual px).
  - **`MAX_ZOOM = 1.48f`:** Wide tactical view (`~1421 x 799 u` on `16:9`, `~1776 x 799 u` on `20:9`). Guarantees minimum readable ship scale (`>= 30` virtual px hull + `>= 37` virtual px high-contrast faction ring on a 6-inch screen) - ships never collapse into tiny specks!
  - **Exponential Damping:**
    - `camZoom += (targetZoom - camZoom) * (1f - exp(-5.5f * dt))` (`4.0f` in `reducedMotion`).
    - Camera position tracks target along shortest toroidal delta with `1f - exp(-7.0f * dt)` (zero discontinuity across wrap edges).
- **3x3 Ghost-Wrap Rendering & Edge-Wrap Indicators:**
  - World renderer iterates toroidal offsets `ox in {-1600f, 0f, +1600f}`, `oy in {-1100f, 0f, +1100f}`, culling any offset outside camera frustum `+ 120f` margin so wrap seams are completely seamless.
  - Whenever an opponent ship or the central planet lies outside the current frustum (possible only near extreme vertical separation at `MAX_ZOOM = 1.48f`), render a high-contrast directional **edge-wrap chevron** clamped `26 u` inside the safe viewport bounds (`#22D3EE` cyan for P1, `#F59E0B` amber for P2, `#A78BFA` violet-gold for Planet) with distance chevrons (`1-3` bars).

---

## 3. Roster Specification: 6 Balanced Original Ships (`ShipCatalog.kt`)

Every ship pairs a distinct movement profile, shared energy battery, signature primary weapon, and rule-breaking special ability. All 6 ships use 100% original names, factions, and silhouettes.

### 3.1 Master Ship Stats Table

| Ship (`ShipId`) | Archetype | Pts | Crew (HP) | Max Energy | Energy Regen (`/s`) | Mass | Max Speed (`u/s`) | Thrust Accel (`u/s^2`) | Turn Rate (`deg/s`) | Hull Radius (`u`) | Special Physics Trait |
|---|---|---|---|---|---|---|---|---|---|---|---|
| **Vanguard Cruiser** (`VANGUARD`) | Balanced Cruiser | `14` | `20` | `20` | `2.6` | `6.0` | `235` | `300` | `185` | `21` | Standard inertia (`drag 0.965`) |
| **Aegis Interceptor** (`AEGIS`) | Agile Shield Brawler | `20` | `20` | `14` | `3.4` | `4.5` | `305` | `430` | `245` | `18` | Standard inertia (`drag 0.965`) |
| **Titan Carrier** (`TITAN`) | Heavy Drone Juggernaut | `26` | `38` | `36` | `4.2` | `10.0` | `200` | `250` | `125` | `26` | Heavy momentum (`drag 0.965`) |
| **Mirage Skiff** (`MIRAGE`) | Low-Inertia Trickster | `16` | `8` | `20` | `3.6` | `1.8` | `285` | `580` | `340` | `14` | `gravityScale = 0.0f`, low-inertia (`drag 0.06`) |
| **Viper Striker** (`VIPER`) | High-Speed Kiter | `18` | `26` | `14` | `3.2` | `4.0` | `355` | `460` | `255` | `17` | Highest engine speed (`drag 0.965`) |
| **Leech Frigate** (`LEECH`) | Anti-Speed Controller | `16` | `22` | `32` | `3.0` | `7.5` | `185` | `260` | `175` | `20` | Close warp-in (`340 u` vs standard `460 u`) |

### 3.2 Weapon & Special Ability Exact Parameters (`WeaponAndSpecialSystem.kt`)

| Ship | Primary Weapon | Primary Cost / CD / Specs | Special Ability | Special Cost / CD / Specs |
|---|---|---|---|---|
| **Vanguard Cruiser** | **Homing Torpedo** | Cost `8`, CD `0.75 s`, max `2` active. Speed `315 u/s`, homing turn `135 deg/s`, lifetime `3.4 s` (~`1070 u`), radius `7 u`, `1 HP`, **`4` dmg** + `95 u/s` knockback. | **Auto Point-Defense Laser** | Cost `4`, CD `0.28 s`, range `195 u`, `0.12 s` hitscan beam. Auto-targets nearest hostile ordnance/drone (`2 dmg` instant clear), or enemy ship (`1 dmg`) if no ordnance is in range. |
| **Aegis Interceptor** | **Twin Ion Cannons** | Cost `2`, CD `0.20 s`. Twin parallel bolts (`+-11 u` offset), speed `560 u/s`, lifetime `0.58 s` (~`325 u`), radius `5 u`, **`1` dmg each** (`2` max per volley). | **Timed Energy Shield** | Cost `4`, CD `0.45 s` (total cycle: `0.38 s` active + `0.07 s` minimum gap). Hex barrier (`r = 26 u`) blocks **100%** of weapon, beam, snare, asteroid, and planet damage; pushes touching ships/drones out at `140 u/s`. |
| **Titan Carrier** | **Heavy Plasma Lance** | Cost `6`, CD `0.48 s`. Speed `460 u/s`, lifetime `1.35 s` (~`620 u`), radius `10 u`, **`6` dmg** + `150 u/s` knockback. | **Autonomous Micro-Drones** | Cost `8` energy + `2` crew (launches `2` drones; if `crew == 2`, costs `1` crew for `1` drone; blocked if `crew <= 1`), CD `0.60 s`, max `6` active. Drones: `1 HP`, `290 u/s`, `220 deg/s` turn, orbit at `110..150 u`, zap every `0.95 s` (`1 dmg`, `165 u` range). Return after `6.5 s` (max `9.0 s` TTL); docking restores **`+1` crew**. |
| **Mirage Skiff** | **Short-Range Arc Beam** | Cost `2`, CD `0.26 s`. Range `180 u` with `+-55 deg` forward auto-aim cone, `0.11 s` hitscan electric arc, **`1` dmg** (blocked by Shield or asteroid). | **Blink Teleport** | Cost `5`, CD `0.70 s`. `0.10 s` phase invulnerability, zeroes velocity, breaks missile locks, **sheds `1` Snare stack**, teleports `320 u` along stick/heading if steering is held (else safe random point `260..480 u` from opponent), always clamped `>= 113 u` from planet center and `>= 45 u` from asteroids. |
| **Viper Striker** | **Forward Dart Blaster** | Cost `2`, CD `0.22 s`. Speed `580 u/s`, lifetime `0.62 s` (~`360 u`), radius `4.5 u`, **`1` dmg**. | **Rear-Tracking Tail Torpedo** | Cost `3`, CD `0.42 s`, max `3` active. Fires aft (`angle + 180 deg`) at `270 u/s`, homing turn `165 deg/s`, **strict capped lifetime `2.35 s`** (~`635 u` max range to prevent infinite stalling), radius `6.5 u`, `1 HP`, **`2` dmg**. |
| **Leech Frigate** | **Focused Beam** | Cost `2`, CD `0.22 s`. Range `240 u` (`+-6 deg` touch aim-assist cone), `0.13 s` hitscan beam, **`2` dmg** (`~9.1` sustained DPS on snared targets). | **Slowing Snare Drones** | Cost `3`, CD `0.45 s`, max `4` free-flying. Speed `175 u/s`, turn `130 deg/s`, lifetime `4.8 s`, radius `8 u`, `1 HP`. Latches onto target up to **`5` stacks** (`12.0 s` per stack): per stack reduces max speed `-13%` (floor `38%`), accel `-12%` (floor `42%`), turn rate `-12%` (floor `40%`). |

### 3.3 Ship-vs-Ship Collision & Warp-In Rules
- **Round Warp-In:** Ships spawn facing tangential/inward safe headings at opposite orbital quadrants (`>= 460 u` apart and `>= 200 u` from planet center). If either ship is `Leech Frigate`, initial separation compresses to `340 u` (Leech's signature ambush opening). Both ships start at `100%` energy (and carried-over crew in Squad Clash / Gauntlet) with a `0.65 s` warp-in shimmer animation before controls unlock.
- **Ship-vs-Ship Collision:** Elastic mass-weighted bounce separating hulls (`minSep = r1 + r2 + 2 u`), dealing `0` hull damage (unless `Aegis` Shield is active, which adds `+140 u/s` knockback repulsion) so brawlers can dogfight tightly without accidental mutual suicide.

### 3.4 Rock-Paper-Scissors Counter Matrix (6x6 Balanced Spread)
Every ship holds an exact **`2` favorable (`+`), `1` even (`=`), `2` unfavorable (`-`)** matchup spread across the other 5 ships, forming interlocking counter triangles:

| Row Ship \ Opponent | **Vanguard (`14`)** | **Aegis (`20`)** | **Titan (`26`)** | **Mirage (`16`)** | **Viper (`18`)** | **Leech (`16`)** | Spread |
|---|---|---|---|---|---|---|---|
| **Vanguard Cruiser** | `=` | **`-`** (Shield deletes 8-energy Torpedoes) | **`+`** (PD permanently kills crewed Drones) | **`-`** (Blink breaks lock & out-trades energy) | **`+`** (PD zaps Tail Torpedoes cleanly) | `=` (Range vs Close-Warp Snare race) | `2+ / 1= / 2-` |
| **Aegis Interceptor** | **`+`** (Shield blocks Torpedo, wins burst) | `=` | **`-`** (Lance + Drones drain 14-energy pool) | **`+`** (Shield + Twin Ion erase 8-HP hull) | `=` (Speed vs Shield timing skill test) | **`-`** (Snares kill mobility on shield slip) | `2+ / 1= / 2-` |
| **Titan Carrier** | **`-`** (PD strips crewed Drones; out-ranged) | **`+`** (Multi-angle pressure drains Shield) | `=` | `=` (Blink dodges Lance; Drones track Skiff) | **`-`** (Outrun by 355 u/s kiting) | **`+`** (620u Lance + Drones overpower slow hull) | `2+ / 1= / 2-` |
| **Mirage Skiff** | **`+`** (Blink breaks missiles; 1.8 DPS Arc) | **`-`** (Rapid Ion volleys shred 8 crew) | `=` (Dodges Lance, must evade Drones) | `=` | **`-`** (26 crew + homing rear shots win trade) | **`+`** (Blink sheds Snares & escapes beam) | `2+ / 1= / 2-` |
| **Viper Striker** | **`-`** (PD neutralizes Tail Torpedoes) | `=` (Kite discipline vs Shield intercept) | **`+`** (355 speed kites 200 speed easily) | **`+`** (High HP + homing rear shots punish Skiff) | `=` | **`-`** (Close warp + Snares cripple 355 speed) | `2+ / 1= / 2-` |
| **Leech Frigate** | `=` (Snare energy edge vs long-range kite) | **`+`** (Close warp + Snares trap Aegis) | **`-`** (High HP + 620u Lance ignore speed slow) | **`-`** (Blink sheds Snares & dodges beam) | **`+`** (Close warp + Snares hard-counter kiting) | `=` | `2+ / 1= / 2-` |

**Core Counter Triangles:**
- `Vanguard > Titan > Aegis > Vanguard`
- `Viper > Titan > Leech > Viper`
- `Mirage > Leech > Aegis > Mirage`
- `Vanguard > Viper > Mirage > Vanguard`

---

## 4. Per-Archetype Utility AI Architecture (`AiController.kt`)

The single-player CPU opponent runs a deterministic, allocation-free **6-State Utility State Machine** parameterized by ship archetype and 3 human-feeling difficulty tiers (`Cadet`, `Veteran`, `Ace`).

### 4.1 The 6 AI Behavioral States (`AiState`)
1. **`AVOID_PLANET` (Highest Priority Safety Override):**
   - Evaluates linearly projected position `pos + vel * avoidHorizonSec` (for ships with `gravityScale > 0f`).
   - Triggers when projected distance `< PLANET_RADIUS + ship.radius + 38f` or current distance `< 112f` with inward radial velocity `< -40 u/s`.
   - Steers tangentially around the planet's closest escape tangent and applies thrust (or coasts briefly on `Ace` once heading clears the horizon to harvest a Gravity Whip boost).
2. **`DEFEND` (Archetype Reflex Defense):**
   - `Aegis`: Triggers `ENERGY_SHIELD` when any incoming projectile/beam threat has ETA `<= 0.25 s` (within `95 u`), or imminent planet impact (`< 90 u` inward).
   - `Vanguard`: Fires `POINT_DEFENSE` when any hostile torpedo, drone, or snare enters `<= 185 u`.
   - `Mirage`: Triggers `BLINK_TELEPORT` perpendicular/away when a high-damage projectile (`dmg >= 4`) closes within `<= 125 u`, when trapped near an asteroid/enemy (`dist < 95 u`), or when `snareStacks >= 1`.
3. **`CONSERVE` (Battery Discipline):**
   - Activates when `energy < maxEnergy * reserveRatio` and opponent is outside lethal finishing range (`enemyCrew > 4`).
   - Holds fire on expensive primary weapons while maintaining evasive thrust/orbit until energy crosses `reserveRatio + 0.20f`.
4. **`KITE` (Hit-and-Run Spacing):**
   - Primary doctrine for `Viper Striker` (`preferredRange = 360..520 u`) and secondary spacing mode for `Vanguard Cruiser` when enemy closes inside `260 u`.
   - Turns away from the opponent along a smooth tangential escape vector, maintains high thrust, and fires `TAIL_TORPEDO` whenever the opponent lies within the aft `+-45 deg` cone (`dist < 560 u`).
5. **`ORBIT` (Flanking & Gravity-Whip Slingshot):**
   - Circles opponent or planet at the ship's optimal engagement band (`Mirage: 135..175 u`, `Aegis: 190..280 u`, `Vanguard: 380..540 u`, `Titan: 300..460 u`, `Leech: 150..225 u`).
   - On `Ace`, intentionally skims the `82..155 u` Whip Ring and releases thrust for `0.6 s` when chasing a faster kiter or escaping a heavy brawler.
6. **`ENGAGE` (Intercept, Lead-Shot & Offensive Specials):**
   - Computes first-order toroidal intercept point: `leadPos = enemyPos + enemyVel * (dist / projSpeed) * aimLeadFactor` (plus deterministic angular jitter `+-aimJitterDeg`).
   - Fires primary weapon whenever target is inside `optimalRange` and facing error `<= fireConeDeg`.
   - Fires offensive specials when conditions match:
     - `Titan`: Launches `MICRO_DRONES` when `crew > 10 && activeDrones < 4 && energy >= 14`.
     - `Leech`: Launches `SNARE_DRONE` when `enemySnareStacks < 3 && dist < 440 u && energy >= 6`.

### 4.2 Difficulty Tier Tuning Matrix (`AiDifficulty`)

| Parameter | `CADET` (Onboarding) | `VETERAN` (Balanced) | `ACE` (Tactical Mastery) |
|---|---|---|---|
| **Decision Re-Eval Interval** | `0.32 s` | `0.16 s` | `0.06 s` (human-like reaction cadence; never 0 ms input-reading) |
| **Aim Lead Factor (`0..1`)** | `0.25` | `0.68` | `0.94` |
| **Aim Angular Jitter** | `+-14.0 deg` | `+-6.0 deg` | `+-2.0 deg` |
| **Defense Reaction Delay** | `0.26 s` | `0.14 s` | `0.08 s` |
| **Special Ability Cadence** | Rare (`25%` roll, `1.8x` extra CD) | Balanced (`75%` roll, `1.15x` extra CD) | Full (`95%` roll, `1.0x` natural CD) |
| **Planet Avoidance Horizon** | `0.40 s` | `0.65 s` | `0.90 s` + deliberate Gravity Whip release |
| **Energy Reserve Ratio** | `0.00` | `0.20` | `0.30` |

---

## 5. Game Modes, Match Flow & Offline Persistence

### 5.1 Three Core Modes (100% Offline, Zero `INTERNET` Permission)
1. **Quick Duel (`QUICK_DUEL` - 1v1 Instant Skirmish):**
   - Select Player 1 ship (or `RANDOM`), CPU opponent ship (or `RANDOM`), and AI difficulty (`Cadet` / `Veteran` / `Ace`).
   - Single round to `0` crew (`20-60 s`). Results card offers instant **`REMATCH`**, **`SWAP SHIPS`**, or **`MAIN MENU`**.
2. **Squad Clash (`SQUAD_CLASH` - 3v3 Point Draft):**
   - **`60`-Point Squad Budget** for `3` ships per side (duplicates allowed within budget, so players cannot stack `3x Titan Carrier = 78 pts`, while strategic trios like `Titan 26 + Viper 18 + Leech 16 = 60` or `3x Aegis = 60` fit cleanly).
   - Includes **4 One-Tap Presets** plus **Custom Draft** and **Random Draft**:
     - `Iron Bastion` (`56 pts`): `Titan Carrier` + `Leech Frigate` + `Vanguard Cruiser`
     - `Velocity Wing` (`54 pts`): `Aegis Interceptor` + `Viper Striker` + `Mirage Skiff`
     - `Balanced Trio` (`52 pts`): `Aegis Interceptor` + `Viper Striker` + `Vanguard Cruiser`
     - `Counter Strike` (`50 pts`): `Viper Striker` + `Leech Frigate` + `Mirage Skiff`
   - **Carry-Over Round Flow:** When a ship explodes, the winning ship stays in the fleet with its **remaining crew + `+2` field repair** (capped at `maxCrew`, energy reset to `100%`, snare stacks cleared). The losing side chooses its next surviving ship on a brief `SHIP_DEPLOY` card (CPU selects its highest-counter surviving ship based on the matchup table!). First side to eliminate all `3` enemy ships wins (`2-5 min` session).
3. **Arcade Gauntlet (`ARCADE_GAUNTLET` - 6-Ship Escalating Ladder):**
   - Pick `1` ship to battle through all `6` rivals in fixed escalating difficulty order:
     - **Bout 1-2:** `Cadet` AI
     - **Bout 3-4:** `Veteran` AI
     - **Bout 5-6:** `Ace` AI (Bout 6 is always the player's mirror-match Ace or top-tier counter boss)
   - Between bouts, player repairs **`+50%` of missing Crew** (minimum `+4` crew, capped at `maxCrew`) with fresh energy and cleared snares.
   - Clearing all 6 bouts records total clear time (`bestGauntletTimeMs`), increments win streak, and permanently unlocks that ship's **Gold Star Gauntlet Badge** on the Ship Select screen.

### 5.2 Canonical Lifecycle State Machine (`GamePhase`)
```text
INTRO -> TITLE -> (QUICK_SELECT | SQUAD_DRAFT | GAUNTLET_SELECT)
                      |
                      v
                 WARP_IN (0.65 s) -> PLAYING <---> PAUSED
                                        |             |
                                        v             v
                                  ROUND_END      (RESUME / RESTART / MENU)
                                   /     \
                                  v       v
                           SHIP_DEPLOY   MATCH_OVER -> (REMATCH / MENU)
```
- **Auto-Pause:** Android `onPause()` and `BACK` key immediately transition `PLAYING -> PAUSED`, silence `thruster_loop.wav` and pause active BGM.
- **Overlay Input Isolation:** Every modal (`TITLE`, `SELECT`, `PAUSED`, `SHIP_DEPLOY`, `MATCH_OVER`, `SETTINGS`, `ABOUT`) consumes 100% of pointer events with zero touch passthrough to gameplay controls.

### 5.3 Corruption-Safe Persistence (`OrbitSaveCodec.kt` & `OrbitRepository.kt`)
Pure-Kotlin key/value codec with bounds clamping and safe defaults (never crashes on missing/malformed storage):
- `duelWins`, `duelLosses`, `squadWins`, `squadLosses` (int `>= 0`)
- `bestGauntletTimeMs` (long, `0L` if uncompleted), `bestGauntletStreak` (int `>= 0`), `gauntletClearedMask` (6-bit int `0..63`, one bit per `ShipId`)
- `selectedDifficulty` (`CADET` / `VETERAN` / `ACE`, default `VETERAN`)
- `controlScheme` (`TWIN_THUMB` / `CLASSIC_BUTTONS`, default `TWIN_THUMB`)
- `savedSquadSlots` (comma-separated 3 `ShipId`s, validated `<= 60 pts`, default `Balanced Trio`)
- `soundEnabled` (`true`), `musicEnabled` (`true`), `hapticsEnabled` (`true`), `reducedMotion` (`false`), `highContrastRings` (`true`)

---

## 6. Mobile Touch Controls, Side-Wings, Option A UI & Accessibility

### 6.1 `ExtendViewport` Side-Wing Touch Controls (`OrbitInputController.kt`)
All UI and touch widgets live in `ExtendViewport(960f, 540f)` Y-up coordinates, anchored dynamically to `(leftX, rightX)` so ultra-wide phones (`Pixel_10` 20:9, `worldW ~= 1200`) place controls cleanly inside the left/right **side-wings** without obscuring the central arena. Every pointer is isolated by `pointerId` so thumb actions never hijack each other.

- **Default Scheme: `TWIN_THUMB` (Directional Virtual Stick + Energy-Arc Buttons):**
  - **Left Thumb Zone (`x < leftX + worldW * 0.42f`):** Floating/anchored directional stick (resting center `(leftX + 104 u, 108 u)`, `outerRadius = 64 u`, knob `r = 24 u`, `12%` deadzone).
    - Tilting the stick smoothly turns the ship toward the stick angle at the ship's exact `turnRate` (`deg/s`).
    - Holding stick magnitude `> 0.28f` applies forward thrust whenever heading error is `<= 68 deg` (prevents unintended backward acceleration during quick 180-deg flips); returning thumb to center cuts thrust immediately for authentic Newtonian drift and Gravity Whip coasts.
    - For `Mirage Skiff`, tapping `SPECIAL` while tilting the stick directs the `320 u` Blink Teleport along the stick vector.
  - **Right Thumb Zone (Two oversized circular pads, `>= 72 u` diameter >> `48 dp` minimum, `>= 16 u` edge gap):**
    - **`FIRE` (Primary):** Center `(rightX - 144 u, 92 u)`, radius `40 u` (`80 u` diameter). Displays a crisp **live radial energy-readiness arc** filled to `min(1f, energy / primaryCost)` - glows electric cyan when ready, dims slate while recharging.
    - **`SPECIAL` (Secondary):** Center `(rightX - 60 u, 158 u)`, radius `36 u` (`72 u` diameter). Displays a **live radial energy-readiness arc** filled to `min(1f, energy / specialCost)` in warm gold/amber (plus `"LOW CREW"` tint on `Titan Carrier` if `crew <= 1`).
- **Optional Purist Scheme: `CLASSIC_BUTTONS` (Toggle in Settings):**
  - Left side-wing: `ROT L` (`68 x 64 u`) and `ROT R` (`68 x 64 u`, `12 u` gap).
  - Right side-wing: `THRUST` (`r = 34 u`), `FIRE` (`r = 36 u` with energy arc), and `SPECIAL` (`r = 34 u` with energy arc).
- **Hardware Keyboard & Bluetooth Gamepad Bindings:**
  - Keyboard: `A`/`D` or `Left`/`Right` rotate, `W`/`Up` thrust, `Space`/`Z`/`J` Primary (`FIRE`), `Shift`/`X`/`K` Special (`SPECIAL`), `P`/`Esc`/Android `BACK` Pause/Resume.
  - Gamepad: Left Stick (directional steer + thrust) or D-Pad (`Left`/`Right`/`Up`), `BUTTON_A` / `R1` Primary, `BUTTON_B` / `BUTTON_X` / `L1` Special, `BUTTON_START` Pause.

### 6.2 HappyPuppyApps Option A Dark-First UI & HUD (`OrbitHudAndModals.kt`)
Follows `/Users/guy/dev/android/games/common_ui/STANDARDS.md`:
- **Shared Palette Tokens (WCAG verified `>= 4.5:1` text / `>= 3.0:1` UI):**
  - `bg_canvas = #0B1020`, `surface_hud = #11182C` (95% alpha), `surface_card_elevated = #18223D`, `border_subtle = #2B3A5C`, `scrim_modal = #070B16` (72% alpha), `text_primary = #F8FAFC`, `text_secondary = #94A3B8`, `accent_p1 = #22D3EE` (Cyan), `accent_p2 = #F59E0B` (Amber), `accent_danger = #FB7185`, `accent_success = #34D399`.
- **Compact Dual-Ship Top HUD Bar (`52 u` height, inset clear of top cutouts):**
  - **Left Wing (Player 1 - Cyan `#22D3EE`):** Ship name + mini crew-pip bar (tabular `20/20` count) + bright energy bar + remaining fleet pips (in Squad Clash) or Gauntlet Bout chip (`BOUT 3/6`).
  - **Center:** Tabular round clock (`01:14`) that pulses amber at `01:15` (`SURGE 15s`) and glows coral-amber during active `GRAVITY SURGE`.
  - **Right Wing (CPU / P2 - Amber `#F59E0B`):** Mirrored ship name + crew bar + energy bar + fleet pips, plus an accessible `>= 48 u` **`PAUSE`** button pinned to the far top-right.
- **Screens & Modals (`radius_lg = 16`, `maxWidth = 460` or `680` for Draft/Select, `72%` dark scrim):**
  1. **System Splash + Studio Intro (`StartupSplashController.kt`):** Android 12+ `#0B1020` splash with `splash_branding_happy_puppy.webp` -> `~1.1 s` tap-to-skip Happy Puppy Presents + Orbit Duel emblem intro.
  2. **Title Screen (`TITLE`):** Full-bleed live animated background duel preview (two AI ships gently orbiting the central planet!), centered Option A card with **`QUICK DUEL`**, **`SQUAD CLASH (3v3)`**, **`ARCADE GAUNTLET`**, **`HOW TO PLAY`**, and **`SETTINGS`**.
  3. **Ship Select / Squad Draft (`QUICK_SELECT` / `SQUAD_DRAFT` / `GAUNTLET_SELECT`):** Clean 6-ship grid showing crisp 16-bit ship sprite, point cost pill, 3 compact stat bars (`CREW`, `ENERGY`, `SPEED`), 1-line Primary + Special summary, Gauntlet Gold Star badge, and `60`-point live budget bar in Squad Clash with 4 preset buttons.
  4. **Settings Modal (Option A Grouped Cards - Every Toggle Wired):**
     - **Audio & Feedback:** Sound Effects (`On/Off`), Music (`On/Off`), Haptics (`On/Off`).
     - **Controls & Gameplay:** Control Layout (`Twin-Thumb Stick` / `Classic Buttons`), Default AI Tier (`Cadet` / `Veteran` / `Ace`).
     - **Accessibility:** Reduced Motion (`Off/On`, OR'd with system `ANIMATOR_DURATION_SCALE == 0`), High-Contrast Faction Rings (`On/Off`, default `On`).
     - **Data & About:** Reset Records (confirmation dialog with safe **`Cancel`** default) and **About Orbit Duel** (`versionName (versionCode)`, Happy Puppy badge, `"Offline-first - No data collected"`, MIT License).

### 6.3 Colorblind Safety & Reduced Motion
- **Redundant Color + Shape Faction Rings:** P1 ships, drones, and edge chevrons pair **Electric Cyan (`#22D3EE`)** with a **solid circular ring**; P2/CPU ships pair **Solar Amber (`#F59E0B`)** with a **dashed/notched diamond-accented ring** so factions stay unmistakable under all forms of color vision deficiency.
- **`reducedMotion` Mode:** Disables trauma screen shake, suppresses hitstop freeze-frames (`0 ms` instead of `35 ms` on heavy hits/kills), clamps explosion white flash alpha to `<= 0.18f`, and slows backdrop starfield drift.

---

## 7. 16-Bit Art & Normalized Audio Manifest

Follow `/Users/guy/dev/android/games/common_ui/ASSET_PIPELINE.md` strictly.

### 7.1 Visual Asset Pipeline (`scripts/process_sprites.py`)
- **Unified Style Prefix (`image-generator` subagents):**
  > `1990s 16-bit SNES/Amiga arcade sci-fi space arena pixel art, crisp dark outlines, clean metallic and emissive shading, unmistakable top-down silhouettes, strictly NO text, NO letters, NO numbers, NO watermarks, NO UI chrome.`
- **Chroma-Key Rules:** All sprites generated `1:1` on flat solid pure magenta (`#FF00FF`) with generous margins, top-down **facing RIGHT (`0 deg`)**, zero cast shadow, and **strictly NO pink or magenta anywhere on hulls, planets, engines, or explosions** (use steel-blue, cyan, cobalt, silver, gold, ochre, crimson, amber, emerald).
- **Automated Alpha-Cut & Contact-Sheet QA:** `scripts/process_sprites.py` runs via `uv run --no-project --with pillow --with numpy` performing corner-seeded 4-neighbor BFS flood-fill, interior magenta cutout pass, 2px edge despill, tight-crop + target-height resize, and dark checkerboard (`#1C1412` / `#2C201C`) contact-sheet export for mandatory visual inspection prior to Phase 3.

### 7.2 Complete Visual Asset Manifest (`app/src/main/assets/`)
- **3 Widescreen `16:9` Arena Backdrops (`sprites/bg_*.png`, `1024 x 576`, `0.68x` brightness + edge vignette, cover-aspect scaled + 3-layer twinkling starfield):**
  - `bg_deep_orbit.png` (deep sapphire-indigo orbital nebula)
  - `bg_amber_rift.png` (warm dusk-amber industrial nebula)
  - `bg_cobalt_void.png` (abyssal teal-cobalt deep space)
- **Arena Bodies (`sprites/`):**
  - `planet_core.png` (`128` h shaded slate-indigo ringed/cratered planetoid)
  - `asteroid_med_1.png`, `asteroid_med_2.png` (`56` h angular basalt/iron boulders)
  - `asteroid_small_1.png` (`34` h drifting rock shard)
- **6 Original-IP Ship Sprites (`sprites/`, `64` h, top-down facing RIGHT):**
  - `ship_vanguard.png` (armored twin-nacelle navy-steel & teal cruiser with forward launch bay)
  - `ship_aegis.png` (swept-wing cobalt & silver delta interceptor with wingtip ion cannons)
  - `ship_titan.png` (broad industrial gunmetal & gold-trim twin-rail dreadnought carrier)
  - `ship_mirage.png` (angular twin-crescent emerald & silver stealth skiff with central phase ring)
  - `ship_viper.png` (needle-nose crimson & amber twin-prong interceptor with aft pod launcher)
  - `ship_leech.png` (asymmetric forward-prong teal & ochre industrial frigate)
- **Ordnance, Drones & Explosion Frames (`sprites/`):**
  - `drone_micro.png` (`24` h Titan autonomous micro-drone)
  - `drone_snare.png` (`24` h Leech claw-pod snare drone)
  - `proj_torpedo.png` (`28` h Vanguard homing torpedo)
  - `proj_plasma_lance.png` (`32` h Titan heavy plasma orb)
  - `proj_tail_torpedo.png` (`24` h Viper aft-tracking torpedo)
  - `fx_explosion_1.png`, `fx_explosion_2.png`, `fx_explosion_3.png` (`64` h 3-frame orange-gold blast)
- **Branding, Fonts & Splash:**
  - `fonts/arcade_ui.fnt` + `fonts/arcade_ui.png` (tabular monospace numerals + crisp UI glyphs)
  - `images/happy_puppy_logo.png` (copied from `/Users/guy/dev/android/common/puppy_logo_w_word.png`)
  - `res/drawable-xxxhdpi/splash_branding_happy_puppy.webp` (`800x320`), `#0B1020` Android 12+ system splash, original adaptive vector launcher icon (glowing orbital gravity ring with twin opposing stylized craft silhouettes).

### 7.3 Audio Asset Manifest (`scripts/generate_audio.py`)
All audio synthesized as `22050 Hz` 16-bit mono PCM `.wav` files and audited via `ffmpeg -af volumedetect` (`-0.7 dB` peak for SFX, `-6.0 dB` peak for BGM):
- **22 Peak-Normalized SFX (`app/src/main/assets/sfx/`, `-0.7 dB` peak, distinct per-ship sound identity):**
  1. `vanguard_torpedo.wav` (deep pneumatic missile ignition whoosh)
  2. `vanguard_pd_laser.wav` (crisp high-frequency point-defense snap-zap)
  3. `aegis_ion_cannon.wav` (rapid twin-pulse metallic ion pew)
  4. `aegis_shield_on.wav` (resonant harmonic barrier activation hum)
  5. `aegis_shield_block.wav` (bright elastic deflection ping)
  6. `titan_plasma_lance.wav` (heavy sub-bass rail-plasma discharge)
  7. `titan_drone_launch.wav` (mechanical hangar release + twin servo chirp)
  8. `titan_drone_zap.wav` (light high-pitched micro-laser tick)
  9. `mirage_arc_beam.wav` (crackling electric phase-arc buzz)
  10. `mirage_blink.wav` (instant crystalline phase-shift shimmer)
  11. `viper_dart.wav` (tight staccato needle-blaster zip)
  12. `viper_tail_torpedo.wav` (descending aft whistle-lock launch)
  13. `leech_beam.wav` (sustained focused plasma beam hum)
  14. `leech_snare_launch.wav` (hollow pneumatic pod thump)
  15. `leech_snare_attach.wav` (metallic clamp-lock + pitch-drop warble)
  16. `thruster_loop.wav` (subtle filtered rocket-exhaust rumble loop; stopped cleanly in `PAUSED`, `ROUND_END`, `onPause()`)
  17. `gravity_whip.wav` (ascending harmonic slingshot whoosh)
  18. `planet_bounce.wav` (heavy resonant hull thud + warning chime)
  19. `asteroid_hit.wav` (crisp rock-fracture crunch)
  20. `ship_explode.wav` (multi-stage dramatic 16-bit detonation)
  21. `surge_warning.wav` (urgent 3-pulse Gravity Surge klaxon)
  22. `ui_click.wav` (clean tactile UI tap)
- **3 Peak-Normalized Music Tracks (`app/src/main/assets/music/`, `-6.0 dB` peak):**
  1. `music/menu_theme.wav` (heroic 16-bit synth/tracker command-deck loop)
  2. `music/duel_theme.wav` (driving high-tempo arcade orbital dogfight loop)
  3. `music/victory_fanfare.wav` (punchy 4-second victory stinger)

---

## 8. Clean-Room IP & Licensing Verification Checklist

**Orbit Duel** implements uncopyrightable high-level arcade mechanics (2-ship inertial gravity-well dueling, toroidal wrap, regenerating shared energy pool, asymmetric primary/special kits, 3v3 fleet drafting) with 100% original creative expression. Every phase MUST satisfy all items below:

- [ ] **Zero Third-Party Trademarks or Lore Terms:** Zero occurrences of `"Star Control"`, `"Super-Melee"`, `"Ur-Quan"`, `"Free Stars"`, `"Kzer-Za"`, `"Kohr-Ah"`, `"Earthling"`, `"Yehat"`, `"Spathi"`, `"Arilou"`, `"Mycon"`, `"VUX"`, `"Chmmr"`, `"Pkunk"`, `"Thraddash"`, `"Orz"`, `"Syreen"`, `"Shofixti"`, `"Melnorme"`, `"Toys for Bob"`, `"Stardock"`, or `"UQM"` anywhere in package ID, code, comments, assets, `strings.xml`, `README.md`, or Play Store listing/keywords.
- [ ] **Zero GPLv2 / CC-BY-NC-SA Code or Assets:** Zero lines copied or adapted from UQM, UQM-HD, UQM-MegaMod, TimeWarp, or Project 6014; zero third-party sprites, fonts, MOD files, or sound effects.
- [ ] **100% Original Visual Silhouettes & Synthesized Audio:** All 6 ships use newly designed top-down silhouettes (`Vanguard Cruiser`, `Aegis Interceptor`, `Titan Carrier`, `Mirage Skiff`, `Viper Striker`, `Leech Frigate`) generated through our clean `#FF00FF` pipeline; all 22 SFX and 3 music tracks synthesized cleanly in `scripts/generate_audio.py`.
- [ ] **MIT License Compliance:** Repository contains root `LICENSE` (`MIT`, `Copyright (c) 2026 guyguy2`) linked from `README.md` as `[MIT](LICENSE)`.
- [ ] **Automated Pre-Commit Audit Command (Run in Phase 4):**
  ```bash
  rg -i "star.?control|super.?melee|ur.?quan|free.?stars|yehat|spathi|arilou|mycon|chmmr|pkunk|thraddash|shofixti|syreen|melnorme|kzer|kohr|vux|uqm" \
    /Users/guy/dev/android/games/orbit-duel/app /Users/guy/dev/android/games/orbit-duel/scripts /Users/guy/dev/android/games/orbit-duel/README.md
  # Expected: exit code 1 (zero matches)
  ```

---

## 9. Exact Kotlin + libGDX Architecture & File Layout

```text
/Users/guy/dev/android/games/orbit-duel/
├── AGENTS.md                                # Repo contract (pure sim/, GL_BLEND hygiene, Pixel_10 gate)
├── CLAUDE.md -> AGENTS.md
├── DESIGN_PLAN.md                           # This specification
├── LICENSE                                  # MIT License (Copyright (c) 2026 guyguy2)
├── README.md
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
├── gradle/
│   └── gradle-daemon-jvm.properties         # Toolchain pinned to JDK 21
├── screenshots/                             # Verified Pixel_10 emulator captures
├── scripts/
│   ├── process_sprites.py                   # Corner BFS alpha-cut, interior cutout, 2px despill, contact sheet
│   └── generate_audio.py                    # 22 SFX (-0.7 dB) + 3 music (-6.0 dB) WAV synthesis + volumedetect
└── app/
    ├── build.gradle.kts                     # libGDX 1.14.2, targetSdk = 36, copyAndroidNatives, R8, 16 KB
    ├── proguard-rules.pro                   # Keep com.badlogic.gdx.** and native JNI methods
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml          # sensorLandscape, exported launcher, ZERO INTERNET permission
        │   ├── assets/
        │   │   ├── fonts/                   # arcade_ui.fnt + arcade_ui.png
        │   │   ├── images/                  # happy_puppy_logo.png
        │   │   ├── music/                   # menu_theme.wav, duel_theme.wav, victory_fanfare.wav
        │   │   ├── sfx/                     # 22 peak-normalized WAV SFX
        │   │   └── sprites/                 # 3 backdrops, planet, 3 asteroids, 6 ships, 5 ordnance/drones, 3 FX
        │   ├── res/                         # Adaptive vector icon + #0B1020 splash + strings.xml
        │   └── java/com/happypuppy/orbitduel/
        │       ├── AndroidLauncher.kt       # Splash hold, edge-to-edge dark bars, ANIMATOR_DURATION_SCALE
        │       ├── OrbitDuelGdxGame.kt      # Thin ApplicationAdapter (cameras, lifecycle, auto-pause, dispose)
        │       ├── sim/                     # 100% PURE KOTLIN (zero android.* / com.badlogic.gdx.* imports)
        │       │   ├── OrbitModels.kt       # GameMode, GamePhase, ShipId, AiDifficulty, ControlScheme, SimEvent, HudSnapshot
        │       │   ├── ToroidalMath.kt      # wrapX/Y, shortest toroidal delta/dist, angle delta, ray-circle wrap
        │       │   ├── ShipCatalog.kt       # Exact 6-ship stat tables, 60-pt squad presets, 6x6 matchup matrix
        │       │   ├── PhysicsAndGravitySystem.kt # Gravity well, Gravity Whip momentum, planet bounce, asteroids, Surge
        │       │   ├── WeaponAndSpecialSystem.kt  # All 6 primaries & specials (Torpedo, PD, Ion, Shield, Lance, Drones, Arc, Blink, Dart, Tail, Beam, Snare)
        │       │   ├── AiController.kt      # 6-state per-archetype utility AI tuned for Cadet / Veteran / Ace
        │       │   ├── MatchFlowSystem.kt   # Quick Duel, 3v3 Squad Clash carry-over & CPU counter-pick, 6-Bout Gauntlet
        │       │   ├── OrbitSimulation.kt   # Core 60 Hz collision, warp-in, Gravity Surge, round resolution loop
        │       │   ├── OrbitEngine.kt       # Fixed-timestep accumulator + event queue + dirty HUD snapshots
        │       │   └── OrbitSaveCodec.kt    # Corruption-safe records, squad slots, & settings codec
        │       ├── render/
        │       │   ├── OrbitSprites.kt      # Centralized Texture loader & dispose()
        │       │   ├── ArenaCameraController.kt # Smooth dynamic zoom (0.72..1.48), toroidal midpoint, trauma shake
        │       │   ├── BackdropRenderer.kt  # Cover-aspect nebula backdrop + 3-layer parallax starfield
        │       │   └── ArenaRenderer.kt     # Strict painter's order, 3x3 ghost-wrap, Whip ring, beams, faction rings, edge chevrons
        │       ├── input/
        │       │   └── OrbitInputController.kt # Pointer-isolated Twin-Thumb stick, energy-arc buttons, Classic pads, keys/gamepad
        │       ├── audio/
        │       │   └── OrbitAudioController.kt # Cooldown-throttled SFX pool, thruster loop lifecycle, BGM, haptics
        │       ├── ui/
        │       │   ├── GameUiPrimitives.kt  # Option A dark-first HUD bar, modal cards, buttons, GL_BLEND helpers
        │       │   ├── StartupSplashController.kt # Tap-to-skip Happy Puppy + Orbit Duel intro controller
        │       │   └── OrbitHudAndModals.kt # Dual-ship HUD, Title, Ship Select, 3v3 Draft, Gauntlet, Deploy, Results, Settings, About
        │       └── data/
        │           └── OrbitRepository.kt   # Local Preferences wrapper backed by OrbitSaveCodec
        └── test/java/com/happypuppy/orbitduel/sim/
            ├── ToroidalAndGravityWhipTest.kt   # Toroidal wrap deltas, gravity curve, Whip > maxSpeed, planet bounce + Shield immunity
            ├── AsteroidAndSurgeTest.kt         # Asteroid drift/HP/beam-block/respawn, 75s warning, 90s Surge ramp, 135s Overload
            ├── VanguardAndAegisWeaponsTest.kt  # Homing Torpedo, PD anti-ordnance priority, Twin Ion, Timed Shield block & gap
            ├── TitanAndMirageWeaponsTest.kt    # Plasma Lance, crew-cost Micro-Drones + return heal, Arc Beam cone, Blink lock-break & snare-shed
            ├── ViperAndLeechWeaponsTest.kt     # Dart Blaster, capped-lifetime Tail Torpedo, Focused Beam, 5-stack Snare debuff & close warp
            ├── AiAndMatchFlowTest.kt           # 6 AI states across Cadet/Veteran/Ace, Squad Clash 60-pt budget + carry-over, 6-bout Gauntlet
            └── SaveCodecAndContrastTest.kt     # Corruption-safe codec + WCAG >= 4.5:1 text / >= 3.0:1 UI contrast checks
```

---

## 10. Phased Implementation & Verification Plan (Hand-Off to Ticket #91)

### Phase 1: Scaffold, Pure-Kotlin Simulation & Deterministic Test Suite (`>= 45` Tests)
1. Scaffold `/Users/guy/dev/android/games/orbit-duel/` with Gradle `9.9.2`, AGP `9.5.2`, JDK `21` `gradle-daemon-jvm.properties`, libGDX `1.14.2`, `targetSdk = 36`, `:app:copyAndroidNatives`, `useLegacyPackaging = false`, `proguard-rules.pro`, `AndroidManifest.xml` (zero `INTERNET`), `AGENTS.md`, `CLAUDE.md -> AGENTS.md`, MIT `LICENSE`, and synced shared skills.
2. Implement all `sim/` modules with zero `android.*` or `com.badlogic.gdx.*` imports.
3. Implement `>= 45` deterministic JUnit tests across the 7 test suites and verify `./gradlew :app:testDebugUnitTest` runs green in `< 1 s`.

### Phase 2: Original 16-Bit Art, Contact-Sheet QA & Normalized Audio
1. Generate all 3 backdrops, planet, 3 asteroids, 6 original ship sprites, 5 drone/ordnance sprites, and 3 explosion frames on `#FF00FF` via parallel `image-generator` subagents using the unified 16-bit style prefix.
2. Run `scripts/process_sprites.py` (corner BFS alpha-cut, interior magenta cutout, 2px edge despill, tight-crop/resize) and visually inspect the dark checkerboard contact sheet before Phase 3.
3. Copy `/Users/guy/dev/android/common/puppy_logo_w_word.png`, wire `arcade_ui.fnt/.png`, `#0B1020` Android 12+ splash (`splash_branding_happy_puppy.webp`), and original adaptive vector launcher icon.
4. Run `scripts/generate_audio.py` to synthesize all `22` SFX (`-0.7 dB` peak) and `3` music tracks (`-6.0 dB` peak) and confirm loudness on every `.wav` via `ffmpeg -af volumedetect`.

### Phase 3: Dynamic Zoom Renderer, Side-Wing Controls, Audio & Option A UI
1. Implement `OrbitSprites.kt`, `ArenaCameraController.kt` (`0.72..1.48` zoom, toroidal midpoint, trauma shake), `BackdropRenderer.kt`, and `ArenaRenderer.kt` (strict painter's order, 3x3 ghost-wrap, Whip Ring glow, cyan/amber faction rings, edge-wrap chevrons, `GL_BLEND` hygiene, zero per-frame allocations).
2. Implement `OrbitInputController.kt` (pointer-isolated `Twin-Thumb` stick + energy-arc `FIRE`/`SPECIAL` in side-wings, `Classic Buttons` toggle, keyboard/gamepad bindings), `OrbitAudioController.kt`, `GameUiPrimitives.kt`, `StartupSplashController.kt`, `OrbitHudAndModals.kt`, `OrbitRepository.kt`, `OrbitDuelGdxGame.kt`, and `AndroidLauncher.kt`.

### Phase 4: Verification Gate, Clean-Room Audit, `Pixel_10` Smoke Test & Local Commit
1. Run full build & verification:
   ```bash
   JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
     ./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
   ```
2. Verify `16 KB` ELF alignment (`align 2**14` or `2**16`) on all `lib/arm64-v8a/*.so` and `x86_64` entries inside `app-release.apk` via `llvm-objdump -p`.
3. Run the Section 8 Clean-Room `rg -i` IP audit across `app/`, `scripts/`, and `README.md` (must return zero matches).
4. Install and smoke-test `app-release.apk` on `Pixel_10` (`-s emulator-5564`):
   - Measure cold start via `am start -W`.
   - Exercise `Quick Duel`, `Squad Clash (3v3)`, `Arcade Gauntlet`, both control schemes (`Twin-Thumb` & `Classic Buttons`), dynamic zoom + Gravity Whip boost, `Pause/Resume` + `HOME` auto-pause (confirming `thruster_loop.wav` silences cleanly), `Settings` (`Reduced Motion`, `High-Contrast Rings`), and `About`.
   - Confirm clean `logcat` (zero crashes, ANRs, or OpenGL errors) and save verified gameplay + menu screenshots into `screenshots/`.
5. Write `README.md` with screenshot gallery, controls overview, 6-ship roster summary, architecture tree, and `[MIT](LICENSE)` link, then commit verified changes locally on `main` (never push to remote or publish to Google Play without explicit approval).
