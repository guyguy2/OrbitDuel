# Orbit Duel

**Orbit Duel** is an offline-first, 16-bit 2D asymmetric gravity-well space arena combat game for Android built with **libGDX 1.14.2 (Kotlin)**. Two distinct spacecraft duel in a toroidal orbital arena around a central planet, mastering slingshot Gravity Whip maneuvers, shared energy management, and rock-paper-scissors ship counters across **Quick Duel (1v1)**, **Squad Clash (3v3)**, and **Arcade Gauntlet**.

## Features

- **Newtonian Toroidal Arena & Gravity Whip:** `60 Hz` fixed-timestep physics (`1600 x 1100` wrap-around space), central gravity well with Oberth slingshot momentum boosts (`+35% to +65%` past engine speed cap), planetary bounce damage, drifting destructible asteroids, and anti-stall **Gravity Surge (`90 s`)** + **Overload (`135 s`)** escalation.
- **Smooth Dynamic Zoom Camera:** Continuously tracks both ships and the central planet (`0.72..1.48` zoom) with seamless 3x3 ghost-wrap rendering across edges, readable minimum ship scale, and off-screen directional chevrons.
- **6 Asymmetric Original Ships:** Each ship features unique movement physics, crew HP, shared energy battery, signature primary weapon, and rule-breaking special ability:
  - **Vanguard Cruiser (`14 pts`):** Homing Torpedo + Auto Point-Defense Laser
  - **Aegis Interceptor (`20 pts`):** Twin Ion Cannons + Timed Energy Shield
  - **Titan Carrier (`26 pts`):** Heavy Plasma Lance + Autonomous Micro-Drones (crew-launched, return-dock heal)
  - **Mirage Skiff (`16 pts`):** Gravity-immune low-inertia chassis, Short-Range Arc Beam + Blink Teleport (breaks locks & sheds Snares)
  - **Viper Striker (`18 pts`):** High-speed kiter, Forward Dart Blaster + Rear-Tracking Tail Torpedo
  - **Leech Frigate (`16 pts`):** Close warp-in ambusher, Focused Beam + Slowing Snare Drones (up to 5 stacks)
- **Per-Archetype Utility AI:** 6-state machine (`AVOID_PLANET`, `DEFEND`, `CONSERVE`, `KITE`, `ORBIT`, `ENGAGE`) across `Cadet`, `Veteran`, and `Ace` tiers.
- **3 Offline Game Modes:** `Quick Duel (1v1)`, `Squad Clash (3v3)` with a `60`-point budget, 4 presets, carry-over crew repair, and CPU counter-picking, plus `Arcade Gauntlet` (6-bout escalating ladder unlocking per-ship Gold Star badges).
- **Accessible Mobile Controls & Option A UI:** Pointer-isolated `Twin-Thumb` directional stick with radial energy-readiness arcs on `FIRE`/`SPEC`, optional `Classic Buttons` layout, hardware keyboard/gamepad support, colorblind-safe cyan/amber shape-differentiated faction rings, `Reduced Motion` mode, and zero `INTERNET` permission.

## Screenshots

| Title Screen | Ship Select | Live Arena Duel |
|---|---|---|
| ![Title Screen](screenshots/01_title.png) | ![Quick Select](screenshots/02_quick_select.png) | ![Duel Gameplay](screenshots/03_duel_gameplay.png) |

| Squad Clash (3v3) Draft | Classic Buttons & Dynamic Zoom | Settings |
|---|---|---|
| ![Squad Draft](screenshots/08_squad_draft.png) | ![Classic Controls](screenshots/07_classic_controls.png) | ![Settings](screenshots/05_settings.png) |

## Controls

- **Twin-Thumb Stick (Default):** Tilt the left thumb stick to steer and thrust (release to coast for Gravity Whip slingshots); tap **FIRE** (Cyan) for Primary and **SPEC** (Amber) for Special.
- **Classic Buttons (Toggle in Settings):** Dedicated `ROT L`, `ROT R`, `THR`, `FIRE`, and `SPEC` pads anchored cleanly in `ExtendViewport` side-wings.
- **Keyboard & Gamepad:** `A`/`D` or `Left`/`Right` rotate, `W`/`Up` thrust, `Space`/`Z`/`J` or `BUTTON_A`/`R1` Primary, `Shift`/`X`/`K` or `BUTTON_B`/`X`/`L1` Special, `P`/`Esc`/`BACK`/`START` Pause.

## Architecture

```text
app/src/main/java/com/happypuppy/orbitduel/
├── AndroidLauncher.kt          # Android 12+ splash, edge-to-edge dark bars, ANIMATOR_DURATION_SCALE
├── OrbitDuelGdxGame.kt         # Thin ApplicationAdapter (cameras, auto-pause, lifecycle, dispose)
├── sim/                        # 100% pure Kotlin (zero android.* / com.badlogic.gdx.* imports)
│   ├── OrbitModels.kt
│   ├── ToroidalMath.kt
│   ├── ShipCatalog.kt
│   ├── PhysicsAndGravitySystem.kt
│   ├── WeaponAndSpecialSystem.kt
│   ├── AiController.kt
│   ├── MatchFlowSystem.kt
│   ├── OrbitSimulation.kt
│   ├── OrbitEngine.kt
│   └── OrbitSaveCodec.kt
├── render/                     # OrbitSprites, ArenaCameraController, BackdropRenderer, ArenaRenderer
├── input/                      # OrbitInputController (Twin-Thumb + Classic + Keyboard/Gamepad)
├── audio/                      # OrbitAudioController (22 peak-normalized SFX, 3 BGM tracks, thruster loop)
├── ui/                         # GameUiPrimitives, StartupSplashController, OrbitHudAndModals
└── data/                       # OrbitRepository (offline Preferences storage)
```

## Build & Verify

```bash
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
  ./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
```

## License

Licensed under the [MIT](LICENSE) License.
