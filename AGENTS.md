# Orbit Duel - AGENTS.md

Repo-specific contract for **Orbit Duel**. Workspace rules in [../AGENTS.md](../AGENTS.md) and [../common_ui/STANDARDS.md](../common_ui/STANDARDS.md) also apply.

## Identity
- **Package ID:** `com.happypuppy.orbitduel`
- **Stack:** libGDX `1.14.2` (Kotlin, JVM `17` target, Gradle `9.9.2`, AGP `9.5.2`); `minSdk = 26`, `compileSdk = 36`, `targetSdk = 36`; `sensorLandscape` (`ExtendViewport(960f, 540f)` UI + dynamic-zoom world `OrthographicCamera`, Y-up); zero `INTERNET` permission.

## Architecture & Invariants
- Every file under `app/src/main/java/com/happypuppy/orbitduel/sim/` and `ui/StartupSplashController.kt` MUST have zero `android.*` or `com.badlogic.gdx.*` imports so `./gradlew :app:testDebugUnitTest` executes deterministically on the JVM.
- Always call `GameUiPrimitives.enableAlphaBlend()` after `SpriteBatch.end()` before drawing translucent `ShapeRenderer` geometry.
- Flush/end active `SpriteBatch` or `ShapeRenderer` batches before `ScissorStack.pushScissors()` / `ScissorStack.popScissors()`.
- Keep `render()` allocation-free and dispose all GPU/audio resources in `ApplicationAdapter.dispose()`.
- Preserve core gameplay & UX invariants: `1600 x 1100` toroidal arena with central gravity well & Gravity Whip slingshot momentum, drifting destructible asteroids, 90s Gravity Surge + 135s Overload anti-stall timers, 6 asymmetric original-IP ships (`Vanguard`, `Aegis`, `Titan`, `Mirage`, `Viper`, `Leech`), 6-state utility AI (`Cadet` / `Veteran` / `Ace`), `Quick Duel` / `Squad Clash (3v3)` / `Arcade Gauntlet` modes, `Twin-Thumb` & `Classic Buttons` side-wing touch controls + keyboard/gamepad bindings, colorblind-safe cyan/amber faction rings, Option A dark-first UI (`#0B1020`), and clean auto-pause + `thruster_loop.wav` silencing on `onPause()`.
- Clean-room original IP only: zero third-party franchise terms, sprites, audio, or GPLv2/CC-BY-NC-SA code/assets.

## Build & Verify
- Run Gradle with `JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"`.
- Target `-s emulator-5564` (`Pixel_10`) for emulator smoke tests; never run bare `adb` or touch physical devices.

## Agent Execution

- Use subagents (`invoke_subagent`, `run_workflow`, `/swarm`) and/or Rex panes running separate `agy` instances (`rex split` / `rex window new ... -- agy -i "..."` or `agy -p "..."`) as needed when parallelism, context isolation, or a live monitorable session makes sense. Skip delegation for trivial edits; isolate concurrent writers via `workspace: "share"` or `git worktree add`, and follow `/Users/guy/dev/android/AGENTS.md` (Section 4) and `android-orchestration`.
- Prompt the user **one decision or action at a time** (multiple choice via `ask_question` when available, with `(Recommended)` first and a brief reason; see `/Users/guy/dev/android/AGENTS.md` Section 5).
- **UI Controls:** Prefer clear, recognizable icons over text labels in buttons, toolbars, and compact controls whenever the meaning is obvious (pair icon-only controls with localized `contentDescription`, tooltips where helpful, and `>= 48.dp` touch targets; keep concise text only when an icon alone would be ambiguous).
