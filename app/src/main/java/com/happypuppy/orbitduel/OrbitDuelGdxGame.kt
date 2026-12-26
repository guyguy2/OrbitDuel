package com.happypuppy.orbitduel

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputAdapter
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.Texture.TextureFilter
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.Vector2
import com.badlogic.gdx.utils.viewport.ExtendViewport
import com.happypuppy.orbitduel.audio.OrbitAudioController
import com.happypuppy.orbitduel.data.OrbitRepository
import com.happypuppy.orbitduel.input.OrbitInputController
import com.happypuppy.orbitduel.render.ArenaCameraController
import com.happypuppy.orbitduel.render.ArenaRenderer
import com.happypuppy.orbitduel.render.BackdropRenderer
import com.happypuppy.orbitduel.render.OrbitSprites
import com.happypuppy.orbitduel.sim.ControlInput
import com.happypuppy.orbitduel.sim.GamePhase
import com.happypuppy.orbitduel.sim.OrbitEngine
import com.happypuppy.orbitduel.sim.SimEvent
import com.happypuppy.orbitduel.ui.AppBuildInfo
import com.happypuppy.orbitduel.ui.GameUiPalette
import com.happypuppy.orbitduel.ui.OrbitHudAndModals
import com.happypuppy.orbitduel.ui.OrbitUiLayout
import com.happypuppy.orbitduel.ui.PixelSafeInsets
import com.happypuppy.orbitduel.ui.SafeAreaInsets
import com.happypuppy.orbitduel.ui.StartupSplashController

/**
 * Thin libGDX ApplicationAdapter wiring OrbitEngine, dynamic-zoom world camera,
 * ExtendViewport(960, 540) side-wing controls & Option A UI, audio, and lifecycle.
 */
class OrbitDuelGdxGame(
    private val buildInfo: AppBuildInfo = AppBuildInfo(),
    private val pixelSafeInsets: PixelSafeInsets = PixelSafeInsets(),
    private val onOpenRateApp: () -> Unit = {},
    private val onOpenPrivacyPolicy: () -> Unit = {},
    private val onFirstFrameRendered: () -> Unit = {},
) : ApplicationAdapter() {

    private lateinit var batch: SpriteBatch
    private lateinit var shapes: ShapeRenderer
    private lateinit var font: BitmapFont
    private lateinit var uiViewport: ExtendViewport
    private lateinit var sprites: OrbitSprites
    private lateinit var audio: OrbitAudioController
    private lateinit var repository: OrbitRepository
    private lateinit var engine: OrbitEngine
    private lateinit var hudAndModals: OrbitHudAndModals

    private val cameraController = ArenaCameraController()
    private val backdropRenderer = BackdropRenderer()
    private val arenaRenderer = ArenaRenderer()
    private val inputController = OrbitInputController()
    private val splashController = StartupSplashController()

    private val scratchLayout = GlyphLayout()
    private val scratchTouch = Vector2()
    private val emptyInput = ControlInput()
    private val safeInsets = SafeAreaInsets()
    private val frameEvents = mutableListOf<SimEvent>()
    private var firstFrameNotified = false
    private var lastPhase: GamePhase = GamePhase.INTRO
    private var lastCatchBack: Boolean = false
    private var lastInsetLeftPx: Int = -1
    private var lastInsetRightPx: Int = -1
    private var lastInsetTopPx: Int = -1
    private var lastInsetBottomPx: Int = -1
    private var lastScreenW: Int = -1
    private var lastScreenH: Int = -1

    override fun create() {
        batch = SpriteBatch()
        shapes = ShapeRenderer()
        font = BitmapFont(Gdx.files.internal("fonts/arcade_ui.fnt"))
        font.region.texture.setFilter(TextureFilter.Linear, TextureFilter.Linear)
        font.setUseIntegerPositions(false)
        uiViewport = ExtendViewport(UI_BASE_W, UI_BASE_H)

        sprites = OrbitSprites()
        audio = OrbitAudioController()
        repository = OrbitRepository()
        engine = OrbitEngine(initialSave = repository.load())
        engine.setSaveListener { saveData -> repository.save(saveData) }

        hudAndModals = OrbitHudAndModals(
            buildInfo = buildInfo,
            onUiClick = { audio.playUiClick(engine.settings) },
            onOpenRateApp = onOpenRateApp,
            onOpenPrivacyPolicy = onOpenPrivacyPolicy,
        )

        syncBackKeyCatch(force = true)
        Gdx.input.inputProcessor = object : InputAdapter() {
            override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
                unprojectUi(screenX, screenY)
                if (splashController.isActive) {
                    if (splashController.skip()) {
                        engine.finishIntro()
                        audio.playUiClick(engine.settings)
                        syncBackKeyCatch()
                    }
                    return true
                }
                if (hudAndModals.handleTouchDown(scratchTouch.x, scratchTouch.y, engine)) {
                    inputController.clearAllPointers()
                    syncBackKeyCatch()
                    return true
                }
                if (engine.phase == GamePhase.PLAYING || engine.phase == GamePhase.WARP_IN) {
                    return inputController.touchDown(scratchTouch.x, scratchTouch.y, pointer, engine.settings.controlScheme)
                }
                return false
            }

            override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
                if (splashController.isActive || hudAndModals.hasBlockingOverlay(engine.phase)) return true
                unprojectUi(screenX, screenY)
                inputController.touchDragged(scratchTouch.x, scratchTouch.y, pointer, engine.settings.controlScheme)
                return true
            }

            override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
                inputController.touchUp(pointer)
                return true
            }

            override fun keyDown(keycode: Int): Boolean {
                if (keycode == Input.Keys.P || keycode == Input.Keys.BUTTON_START) {
                    if (splashController.isActive || hudAndModals.activeModal != OrbitHudAndModals.OverlayModal.NONE) {
                        return false
                    }
                    return when (engine.phase) {
                        GamePhase.PLAYING, GamePhase.WARP_IN -> {
                            engine.pauseGame()
                            audio.playUiClick(engine.settings)
                            syncBackKeyCatch()
                            true
                        }
                        GamePhase.PAUSED -> {
                            engine.resumeGame()
                            audio.playUiClick(engine.settings)
                            syncBackKeyCatch()
                            true
                        }
                        else -> false
                    }
                }
                if (keycode == Input.Keys.BACK || keycode == Input.Keys.ESCAPE) {
                    if (splashController.isActive) {
                        splashController.skip()
                        engine.finishIntro()
                        syncBackKeyCatch()
                        return true
                    }
                    val handled = hudAndModals.handleBackPressed(engine)
                    syncBackKeyCatch()
                    return handled
                }
                return false
            }
        }

        resize(Gdx.graphics.width, Gdx.graphics.height)
        cameraController.snapToSimulation(engine.sim)
    }

    override fun resize(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        uiViewport.update(width, height, true)
        cameraController.resize(width, height)
        syncSafeInsets(force = true)
    }

    override fun render() {
        val rawDt = Gdx.graphics.deltaTime.coerceIn(0f, 0.05f)
        val systemReducedMotion = buildInfo.systemReducedMotionProvider()
        val reducedMotion = engine.settings.reducedMotion || systemReducedMotion

        syncSafeInsets(force = false)

        // 1. Step splash intro (transition INTRO -> TITLE once backdrop begins revealing underlying UI)
        if (splashController.isActive) {
            splashController.step(rawDt, reducedMotion)
            if (!splashController.isActive || splashController.isRevealingUnderlying) {
                engine.finishIntro()
            }
        }
        syncBackKeyCatch()

        // 2. Poll input & step pure-Kotlin simulation
        val controlsActive = !splashController.isActive &&
            !hudAndModals.hasBlockingOverlay(engine.phase) &&
            engine.phase == GamePhase.PLAYING
        val playerInput = if (controlsActive) {
            inputController.pollControlInput(engine.settings.controlScheme)
        } else {
            emptyInput
        }
        engine.update(rawDt, playerInput, reducedMotion)

        // Snap camera immediately on entering a fresh WARP_IN round
        if (engine.phase == GamePhase.WARP_IN && lastPhase != GamePhase.WARP_IN) {
            cameraController.snapToSimulation(engine.sim)
            inputController.clearAllPointers()
        }
        lastPhase = engine.phase

        // 3. Consume simulation events for audio, haptics, trauma shake, and flash
        frameEvents.clear()
        engine.consumeEvents(frameEvents)
        if (frameEvents.isNotEmpty()) {
            audio.handleSimEvents(frameEvents, engine.settings)
            for (i in 0 until frameEvents.size) {
                when (val ev = frameEvents[i]) {
                    is SimEvent.ShipDestroyed -> {
                        cameraController.addTrauma(0.85f, reducedMotion)
                        arenaRenderer.triggerExplosionFlash(reducedMotion)
                    }
                    is SimEvent.PlanetBounce -> cameraController.addTrauma(0.45f, reducedMotion)
                    is SimEvent.ShipHit -> if (ev.damage >= 4) cameraController.addTrauma(0.40f, reducedMotion)
                    else -> Unit
                }
            }
        }

        // 4. Manage thruster loop and BGM
        val thrusterShouldPlay = engine.phase == GamePhase.PLAYING &&
            !hudAndModals.hasBlockingOverlay(engine.phase) &&
            engine.sim.ships[0].alive &&
            engine.sim.ships[0].thrusting
        audio.updateThruster(thrusterShouldPlay, engine.settings)

        val desiredMusic = when {
            splashController.isActive -> OrbitAudioController.MusicMode.NONE
            engine.phase == GamePhase.PLAYING || engine.phase == GamePhase.WARP_IN -> OrbitAudioController.MusicMode.DUEL
            engine.phase == GamePhase.MATCH_OVER && engine.matchFlow.matchWinnerSlot == 0 -> OrbitAudioController.MusicMode.VICTORY
            engine.phase == GamePhase.PAUSED -> OrbitAudioController.MusicMode.NONE
            else -> OrbitAudioController.MusicMode.MENU
        }
        audio.setMusicMode(desiredMusic, engine.settings)

        // 5. Update camera & render animations
        cameraController.update(engine.sim, rawDt, reducedMotion)
        backdropRenderer.update(rawDt, reducedMotion)
        arenaRenderer.update(rawDt, reducedMotion)

        // 6. Clear & draw
        Gdx.gl.glClearColor(GameUiPalette.BG_CANVAS.r, GameUiPalette.BG_CANVAS.g, GameUiPalette.BG_CANVAS.b, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)

        uiViewport.apply()
        val uiLeftX = uiViewport.camera.position.x - uiViewport.worldWidth * 0.5f
        val uiBottomY = uiViewport.camera.position.y - uiViewport.worldHeight * 0.5f
        val uiWorldW = uiViewport.worldWidth
        val uiWorldH = uiViewport.worldHeight

        // 6a. Cover-aspect backdrop + parallax starfield (UI projection)
        batch.projectionMatrix = uiViewport.camera.combined
        shapes.projectionMatrix = uiViewport.camera.combined
        backdropRenderer.renderBackdrop(
            batch, shapes, sprites, engine.sim.backdropIndex,
            cameraController.camX, cameraController.camY,
            uiLeftX, uiBottomY, uiWorldW, uiWorldH, reducedMotion,
        )

        // 6b. Dynamic-zoom toroidal world pass
        arenaRenderer.renderWorld(
            batch, shapes, sprites, engine.sim, cameraController,
            highContrastRings = engine.settings.highContrastRings,
            reducedMotion = reducedMotion,
        )

        // 6c. Edge chevrons, explosion flash, touch controls, HUD, and modals (UI projection)
        batch.projectionMatrix = uiViewport.camera.combined
        shapes.projectionMatrix = uiViewport.camera.combined
        arenaRenderer.renderEdgeChevronsAndFlash(
            shapes, engine.sim, cameraController,
            uiLeftX, uiBottomY, uiWorldW, uiWorldH,
            safeLeft = safeInsets.left,
            safeRight = safeInsets.right,
            safeTop = safeInsets.top,
            safeBottom = safeInsets.bottom,
        )

        if (controlsActive) {
            inputController.render(
                shapes, batch, font, scratchLayout,
                engine.settings.controlScheme, engine.sim.ships[0],
            )
        }

        val hud = engine.hudSnapshot()
        if (!splashController.isActive || splashController.isRevealingUnderlying) {
            hudAndModals.renderHudAndOverlays(
                shapes, batch, font, scratchLayout, sprites,
                engine, hud, uiLeftX, uiBottomY, uiWorldW, uiWorldH,
                safeInsets = safeInsets,
                systemReducedMotion = systemReducedMotion,
            )
        }

        if (splashController.isActive) {
            hudAndModals.renderIntro(
                shapes, batch, font, scratchLayout, sprites,
                splashController, uiLeftX, uiBottomY, uiWorldW, uiWorldH,
            )
        }

        if (!firstFrameNotified) {
            firstFrameNotified = true
            onFirstFrameRendered()
        }
    }

    override fun pause() {
        engine.pauseGame()
        inputController.clearAllPointers()
        audio.onPause()
    }

    override fun dispose() {
        audio.dispose()
        sprites.dispose()
        font.dispose()
        shapes.dispose()
        batch.dispose()
    }

    private fun syncBackKeyCatch(force: Boolean = false) {
        val shouldCatch = OrbitUiLayout.shouldCatchBackKey(
            splashActive = splashController.isActive,
            hasActiveModal = hudAndModals.activeModal != OrbitHudAndModals.OverlayModal.NONE,
            phase = engine.phase,
        )
        if (force || shouldCatch != lastCatchBack) {
            Gdx.input.setCatchKey(Input.Keys.BACK, shouldCatch)
            lastCatchBack = shouldCatch
        }
    }

    private fun syncSafeInsets(force: Boolean) {
        val sw = Gdx.graphics.width
        val sh = Gdx.graphics.height
        val l = pixelSafeInsets.leftPx
        val r = pixelSafeInsets.rightPx
        val t = pixelSafeInsets.topPx
        val b = pixelSafeInsets.bottomPx
        if (!force &&
            l == lastInsetLeftPx && r == lastInsetRightPx &&
            t == lastInsetTopPx && b == lastInsetBottomPx &&
            sw == lastScreenW && sh == lastScreenH
        ) {
            return
        }
        lastInsetLeftPx = l
        lastInsetRightPx = r
        lastInsetTopPx = t
        lastInsetBottomPx = b
        lastScreenW = sw
        lastScreenH = sh
        SafeAreaInsets.fromPixelInsets(
            leftPx = l,
            rightPx = r,
            topPx = t,
            bottomPx = b,
            screenW = sw,
            screenH = sh,
            worldW = uiViewport.worldWidth,
            worldH = uiViewport.worldHeight,
            out = safeInsets,
        )
        val leftX = uiViewport.camera.position.x - uiViewport.worldWidth * 0.5f
        val bottomY = uiViewport.camera.position.y - uiViewport.worldHeight * 0.5f
        inputController.updateBounds(
            left = leftX,
            bottom = bottomY,
            width = uiViewport.worldWidth,
            safeLeft = safeInsets.left,
            safeRight = safeInsets.right,
            safeBottom = safeInsets.bottom,
        )
    }

    private fun unprojectUi(screenX: Int, screenY: Int) {
        scratchTouch.set(screenX.toFloat(), screenY.toFloat())
        uiViewport.unproject(scratchTouch)
    }

    companion object {
        const val UI_BASE_W = 960f
        const val UI_BASE_H = 540f
    }
}
