package com.happypuppy.orbitduel.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.happypuppy.orbitduel.render.OrbitSprites
import com.happypuppy.orbitduel.sim.AiDifficulty
import com.happypuppy.orbitduel.sim.ControlScheme
import com.happypuppy.orbitduel.sim.GameMode
import com.happypuppy.orbitduel.sim.GamePhase
import com.happypuppy.orbitduel.sim.HudSnapshot
import com.happypuppy.orbitduel.sim.OrbitEngine
import com.happypuppy.orbitduel.sim.ShipCatalog
import com.happypuppy.orbitduel.sim.ShipId
import java.util.Locale
import kotlin.math.min

/**
 * Option A dark-first HUD, Title, Ship Select, 3v3 Squad Draft, Gauntlet Select,
 * Ship Deploy, Pause, Match Results, How-To-Play, Settings, Reset Confirm, and About overlays.
 * Enforces >= 48 u touch targets, zero touch passthrough on modals, and GL_BLEND hygiene.
 */
class OrbitHudAndModals(
    private val buildInfo: AppBuildInfo,
    private val onUiClick: () -> Unit,
    private val onOpenRateApp: () -> Unit,
    private val onOpenPrivacyPolicy: () -> Unit = {},
) {
    enum class OverlayModal {
        NONE,
        HOW_TO_PLAY,
        SETTINGS,
        RESET_CONFIRM,
        ABOUT,
    }

    var activeModal: OverlayModal = OverlayModal.NONE
        private set

    // Interactive state for Select / Draft screens
    private var quickEditingCpu: Boolean = false
    private var draftEditingSlot: Int = 0

    // Reusable hit rects (zero per-frame allocations)
    private val pauseBtn = HitRect()
    private val clockPillRect = HitRect()
    private val p1BarRect = HitRect()
    private val p2BarRect = HitRect()
    private val bannerRect = HitRect()
    private val budgetBarRect = HitRect()
    private val trustPillRect = HitRect()
    private val cardRect = HitRect()
    private val btn1 = HitRect()
    private val btn2 = HitRect()
    private val btn3 = HitRect()
    private val btn4 = HitRect()
    private val btn5 = HitRect()
    private val btnBack = HitRect()
    private val btnPrimary = HitRect()
    private val btnSecondary = HitRect()
    private val btnExtra1 = HitRect()
    private val btnExtra2 = HitRect()
    private val headerCloseBtn = HitRect()
    private val shipCells = Array(6) { HitRect() }
    private val presetBtns = Array(5) { HitRect() }
    private val draftSlotBtns = Array(3) { HitRect() }
    private val settingBtns = Array(9) { HitRect() }
    private val scratchColor = Color()

    fun hasBlockingOverlay(phase: GamePhase): Boolean =
        activeModal != OverlayModal.NONE ||
            (phase != GamePhase.PLAYING && phase != GamePhase.WARP_IN)

    fun openModal(modal: OverlayModal) {
        activeModal = modal
    }

    fun closeModal() {
        activeModal = OverlayModal.NONE
    }

    fun handleBackPressed(engine: OrbitEngine): Boolean {
        if (activeModal == OverlayModal.RESET_CONFIRM || activeModal == OverlayModal.ABOUT) {
            activeModal = OverlayModal.SETTINGS
            onUiClick()
            return true
        }
        if (activeModal != OverlayModal.NONE) {
            activeModal = OverlayModal.NONE
            onUiClick()
            return true
        }
        return when (engine.phase) {
            GamePhase.PLAYING, GamePhase.WARP_IN -> {
                engine.pauseGame()
                onUiClick()
                true
            }
            GamePhase.PAUSED -> {
                engine.resumeGame()
                onUiClick()
                true
            }
            GamePhase.QUICK_SELECT, GamePhase.SQUAD_DRAFT, GamePhase.GAUNTLET_SELECT, GamePhase.MATCH_OVER -> {
                engine.openTitle()
                onUiClick()
                true
            }
            else -> false
        }
    }

    fun renderIntro(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        sprites: OrbitSprites,
        splash: StartupSplashController,
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
    ) {
        val cx = leftX + worldW * 0.5f
        val cy = bottomY + worldH * 0.5f
        val bgAlpha = splash.backdropAlpha
        val fgAlpha = splash.contentAlpha
        val scale = splash.contentScale

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        scratchColor.set(GameUiPalette.BG_CANVAS.r, GameUiPalette.BG_CANVAS.g, GameUiPalette.BG_CANVAS.b, bgAlpha)
        shapes.color = scratchColor
        shapes.rect(leftX, bottomY, worldW, worldH)

        if (fgAlpha > 0.01f) {
            val barW = 220f
            val barX = cx - barW * 0.5f
            val barY = cy - 118f
            scratchColor.set(GameUiPalette.SURFACE_ELEVATED.r, GameUiPalette.SURFACE_ELEVATED.g, GameUiPalette.SURFACE_ELEVATED.b, fgAlpha)
            GameUiPrimitives.drawRoundedRectFilled(shapes, barX, barY, barW, 8f, 4f, scratchColor)
            scratchColor.set(GameUiPalette.ACCENT_P1.r, GameUiPalette.ACCENT_P1.g, GameUiPalette.ACCENT_P1.b, fgAlpha)
            GameUiPrimitives.drawRoundedRectFilled(shapes, barX, barY, barW * splash.progress, 8f, 4f, scratchColor)
        }
        shapes.end()

        if (fgAlpha > 0.01f) {
            batch.begin()
            val logo = sprites.happyPuppyLogo
            val logoH = 116f * scale
            val logoW = logoH * (logo.width.toFloat() / logo.height.toFloat().coerceAtLeast(1f))
            batch.setColor(1f, 1f, 1f, fgAlpha)
            batch.draw(logo, cx - logoW * 0.5f, cy + 16f, logoW, logoH)
            batch.setColor(1f, 1f, 1f, 1f)

            scratchColor.set(GameUiPalette.TEXT_SECONDARY.r, GameUiPalette.TEXT_SECONDARY.g, GameUiPalette.TEXT_SECONDARY.b, fgAlpha)
            GameUiPrimitives.drawCenteredText(batch, font, layout, "HAPPY PUPPY APPS PRESENTS", cx, cy - 10f, OrbitTypography.SPLASH_PRESENTS, scratchColor)
            scratchColor.set(GameUiPalette.ACCENT_P1.r, GameUiPalette.ACCENT_P1.g, GameUiPalette.ACCENT_P1.b, fgAlpha)
            GameUiPrimitives.drawCenteredText(batch, font, layout, "ORBIT DUEL", cx, cy - 52f, OrbitTypography.SPLASH_TITLE * scale, scratchColor)
            scratchColor.set(GameUiPalette.TEXT_SECONDARY.r, GameUiPalette.TEXT_SECONDARY.g, GameUiPalette.TEXT_SECONDARY.b, fgAlpha * 0.85f)
            GameUiPrimitives.drawCenteredText(batch, font, layout, "TAP TO SKIP", cx, cy - 144f, OrbitTypography.SPLASH_SKIP, scratchColor)
            batch.end()
        }
    }

    fun renderHudAndOverlays(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        sprites: OrbitSprites,
        engine: OrbitEngine,
        hud: HudSnapshot,
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
    ) {
        val showGameplayHud = engine.phase == GamePhase.WARP_IN ||
            engine.phase == GamePhase.PLAYING ||
            engine.phase == GamePhase.PAUSED ||
            engine.phase == GamePhase.ROUND_END ||
            engine.phase == GamePhase.SHIP_DEPLOY

        if (showGameplayHud) {
            renderTopHudBar(shapes, batch, font, layout, hud, leftX, bottomY, worldW, worldH)
        }

        // Priority: Global modal overlays (How-To-Play / Settings / Reset Confirm / About)
        when (activeModal) {
            OverlayModal.HOW_TO_PLAY -> {
                renderHowToPlayModal(shapes, batch, font, layout, leftX, bottomY, worldW, worldH)
                return
            }
            OverlayModal.SETTINGS -> {
                renderSettingsModal(shapes, batch, font, layout, engine, leftX, bottomY, worldW, worldH)
                return
            }
            OverlayModal.RESET_CONFIRM -> {
                renderResetConfirmModal(shapes, batch, font, layout, leftX, bottomY, worldW, worldH)
                return
            }
            OverlayModal.ABOUT -> {
                renderAboutModal(shapes, batch, font, layout, sprites, leftX, bottomY, worldW, worldH)
                return
            }
            OverlayModal.NONE -> Unit
        }

        when (engine.phase) {
            GamePhase.TITLE -> renderTitleScreen(shapes, batch, font, layout, engine, leftX, bottomY, worldW, worldH)
            GamePhase.QUICK_SELECT -> renderQuickSelect(shapes, batch, font, layout, sprites, engine, leftX, bottomY, worldW, worldH)
            GamePhase.SQUAD_DRAFT -> renderSquadDraft(shapes, batch, font, layout, sprites, engine, leftX, bottomY, worldW, worldH)
            GamePhase.GAUNTLET_SELECT -> renderGauntletSelect(shapes, batch, font, layout, sprites, engine, leftX, bottomY, worldW, worldH)
            GamePhase.PAUSED -> renderPauseModal(shapes, batch, font, layout, leftX, bottomY, worldW, worldH)
            GamePhase.SHIP_DEPLOY -> renderShipDeployModal(shapes, batch, font, layout, sprites, engine, leftX, bottomY, worldW, worldH)
            GamePhase.MATCH_OVER -> renderMatchOverModal(shapes, batch, font, layout, engine, hud, leftX, bottomY, worldW, worldH)
            GamePhase.WARP_IN -> renderWarpBanner(shapes, batch, font, layout, hud, leftX, bottomY, worldW, worldH)
            else -> Unit
        }
    }

    private fun renderTopHudBar(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        hud: HudSnapshot,
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
    ) {
        val barH = OrbitUiLayout.HUD_BAR_HEIGHT
        val barY = bottomY + worldH - barH
        val cx = leftX + worldW * 0.5f

        OrbitUiLayout.layoutTopHudBar(
            leftX, bottomY, worldW, worldH,
            pauseBtn, clockPillRect, p1BarRect, p2BarRect,
        )

        val p1BarW = p1BarRect.w
        val p1BarX = p1BarRect.x
        val p2BarW = p2BarRect.w
        val p2BarX = p2BarRect.x

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = GameUiPalette.SURFACE_HUD
        shapes.rect(leftX, barY, worldW, barH)
        shapes.color = GameUiPalette.BORDER_SUBTLE
        shapes.rect(leftX, barY, worldW, 1.5f)

        // P1 Crew & Energy bars (Cyan)
        val p1CrewFrac = (hud.p1Crew.toFloat() / hud.p1MaxCrew.coerceAtLeast(1)).coerceIn(0f, 1f)
        val p1EngFrac = (hud.p1Energy / hud.p1MaxEnergy.coerceAtLeast(1f)).coerceIn(0f, 1f)
        GameUiPrimitives.drawRoundedRectFilled(shapes, p1BarX, barY + 18f, p1BarW, 9f, 4f, GameUiPalette.SURFACE_ELEVATED)
        GameUiPrimitives.drawRoundedRectFilled(
            shapes, p1BarX, barY + 18f, p1BarW * p1CrewFrac, 9f, 4f,
            if (p1CrewFrac <= 0.25f) GameUiPalette.ACCENT_DANGER else GameUiPalette.ACCENT_P1,
        )
        GameUiPrimitives.drawRoundedRectFilled(shapes, p1BarX, barY + 6f, p1BarW, 8f, 3f, GameUiPalette.SURFACE_ELEVATED)
        GameUiPrimitives.drawRoundedRectFilled(shapes, p1BarX, barY + 6f, p1BarW * p1EngFrac, 8f, 3f, GameUiPalette.ACCENT_SUCCESS)

        // P1 Fleet pips (in Squad Clash)
        if (hud.mode == GameMode.SQUAD_CLASH) {
            for (i in 0 until hud.p1FleetTotal) {
                shapes.color = if (i < hud.p1FleetAlive) GameUiPalette.ACCENT_P1 else GameUiPalette.BORDER_SUBTLE
                shapes.circle(p1BarX + p1BarW + 14f + i * 13f, barY + 24f, 4.5f, 10)
            }
        }

        // P2 Crew & Energy bars (Amber)
        val p2CrewFrac = (hud.p2Crew.toFloat() / hud.p2MaxCrew.coerceAtLeast(1)).coerceIn(0f, 1f)
        val p2EngFrac = (hud.p2Energy / hud.p2MaxEnergy.coerceAtLeast(1f)).coerceIn(0f, 1f)
        GameUiPrimitives.drawRoundedRectFilled(shapes, p2BarX, barY + 18f, p2BarW, 9f, 4f, GameUiPalette.SURFACE_ELEVATED)
        GameUiPrimitives.drawRoundedRectFilled(
            shapes, p2BarX + p2BarW * (1f - p2CrewFrac), barY + 18f, p2BarW * p2CrewFrac, 9f, 4f,
            if (p2CrewFrac <= 0.25f) GameUiPalette.ACCENT_DANGER else GameUiPalette.ACCENT_P2,
        )
        GameUiPrimitives.drawRoundedRectFilled(shapes, p2BarX, barY + 6f, p2BarW, 8f, 3f, GameUiPalette.SURFACE_ELEVATED)
        GameUiPrimitives.drawRoundedRectFilled(
            shapes, p2BarX + p2BarW * (1f - p2EngFrac), barY + 6f, p2BarW * p2EngFrac, 8f, 3f, GameUiPalette.ACCENT_P2,
        )

        if (hud.mode == GameMode.SQUAD_CLASH) {
            for (i in 0 until hud.p2FleetTotal) {
                shapes.color = if (i < hud.p2FleetAlive) GameUiPalette.ACCENT_P2 else GameUiPalette.BORDER_SUBTLE
                shapes.circle(p2BarX - 14f - i * 13f, barY + 24f, 4.5f, 10)
            }
        }

        // Center clock / Surge status pill
        val pillColor = when {
            hud.overloadActive -> GameUiPalette.ACCENT_DANGER
            hud.surgeActive || hud.surgeWarningActive -> GameUiPalette.ACCENT_P2
            else -> GameUiPalette.SURFACE_ELEVATED
        }
        GameUiPrimitives.drawRoundedRectFilled(shapes, clockPillRect.x, clockPillRect.y, clockPillRect.w, clockPillRect.h, 10f, pillColor)

        // Pause button with crisp two-bar icon
        GameUiPrimitives.drawButtonFilled(shapes, pauseBtn, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 10f)
        OrbitControlIcons.drawPauseIcon(
            shapes,
            pauseBtn.x + pauseBtn.w * 0.5f,
            pauseBtn.y + pauseBtn.h * 0.5f,
            GameUiPalette.TEXT_PRIMARY,
            scale = 1.0f,
        )
        shapes.end()

        batch.begin()
        val p1Spec = ShipCatalog.specOf(hud.p1Ship)
        val p2Spec = ShipCatalog.specOf(hud.p2Ship)
        val p1Label = if (hud.p1Snares > 0) "${p1Spec.shortName} [S${hud.p1Snares}]" else p1Spec.shortName
        val p2Label = if (hud.p2Snares > 0) "[S${hud.p2Snares}] ${p2Spec.shortName}" else p2Spec.shortName

        GameUiPrimitives.drawLeftText(batch, font, layout, p1Label, p1BarX, barY + 40f, OrbitTypography.HUD_SHIP_NAME, GameUiPalette.ACCENT_P1)
        GameUiPrimitives.drawRightText(batch, font, layout, "${hud.p1Crew}/${hud.p1MaxCrew}", p1BarX + p1BarW, barY + 40f, OrbitTypography.HUD_CREW_AND_BOUT, GameUiPalette.TEXT_PRIMARY)

        GameUiPrimitives.drawRightText(batch, font, layout, p2Label, p2BarX + p2BarW, barY + 40f, OrbitTypography.HUD_SHIP_NAME, GameUiPalette.ACCENT_P2)
        GameUiPrimitives.drawLeftText(batch, font, layout, "${hud.p2Crew}/${hud.p2MaxCrew}", p2BarX, barY + 40f, OrbitTypography.HUD_CREW_AND_BOUT, GameUiPalette.TEXT_PRIMARY)

        if (hud.mode == GameMode.ARCADE_GAUNTLET) {
            GameUiPrimitives.drawLeftText(batch, font, layout, "BOUT ${hud.gauntletBout}/${hud.gauntletTotalBouts}", p1BarX + p1BarW + 10f, barY + 26f, OrbitTypography.HUD_CREW_AND_BOUT, GameUiPalette.ACCENT_P2)
        }

        val clockStr = formatClock(hud.roundClockSec)
        val centerTextColor = if (hud.surgeActive || hud.surgeWarningActive || hud.overloadActive) GameUiPalette.DARK_ON_ACCENT else GameUiPalette.TEXT_PRIMARY
        val statusStr = when {
            hud.overloadActive -> "OVERLOAD"
            hud.surgeActive -> "GRAVITY SURGE"
            hud.surgeWarningActive -> "SURGE 15S"
            else -> hud.difficulty.name
        }
        GameUiPrimitives.drawCenteredText(batch, font, layout, clockStr, cx, barY + 33f, OrbitTypography.HUD_CLOCK, centerTextColor)
        GameUiPrimitives.drawCenteredText(batch, font, layout, statusStr, cx, barY + 15f, OrbitTypography.HUD_STATUS, centerTextColor)
        batch.end()
    }

    private fun renderWarpBanner(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        hud: HudSnapshot,
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
    ) {
        OrbitUiLayout.layoutWarpBanner(leftX, bottomY, worldW, worldH, bannerRect)
        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawRoundedRectFilled(shapes, bannerRect.x, bannerRect.y, bannerRect.w, bannerRect.h, 14f, GameUiPalette.SURFACE_HUD)
        shapes.end()
        batch.begin()
        val vs = "${ShipCatalog.specOf(hud.p1Ship).shortName}  VS  ${ShipCatalog.specOf(hud.p2Ship).shortName}"
        GameUiPrimitives.drawCenteredText(batch, font, layout, vs, bannerRect.centerX, bannerRect.centerY + 10f, OrbitTypography.WARP_VS, GameUiPalette.TEXT_PRIMARY)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "WARP-IN ENGAGED", bannerRect.centerX, bannerRect.centerY - 14f, OrbitTypography.WARP_SUBTITLE, GameUiPalette.ACCENT_P1)
        batch.end()
    }

    private fun renderTitleScreen(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        engine: OrbitEngine,
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
    ) {
        val cx = leftX + worldW * 0.5f
        OrbitUiLayout.layoutTitleScreen(leftX, bottomY, worldW, worldH, cardRect, btn1, btn2, btn3, btn4, btn5)

        GameUiPrimitives.drawModalBackdropAndCard(shapes, leftX, bottomY, worldW, worldH, cardRect, GameUiPalette.ACCENT_P1)

        val titleIconSize = 18f
        val titleIconGap = 8f
        val htpLeft = btn4.x + (btn4.w - (titleIconSize + titleIconGap + measureTextWidth(font, layout, "HOW TO PLAY", OrbitTypography.COMPACT_CTA))) * 0.5f
        val setLeft = btn5.x + (btn5.w - (titleIconSize + titleIconGap + measureTextWidth(font, layout, "SETTINGS", OrbitTypography.COMPACT_CTA))) * 0.5f

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawButtonFilled(shapes, btn1, GameUiPalette.ACCENT_P1, null, 12f)
        GameUiPrimitives.drawButtonFilled(shapes, btn2, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.ACCENT_P2, 12f)
        GameUiPrimitives.drawButtonFilled(shapes, btn3, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.ACCENT_SUCCESS, 12f)
        GameUiPrimitives.drawButtonFilled(shapes, btn4, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 12f)
        OrbitControlIcons.drawHelpIcon(shapes, htpLeft + titleIconSize * 0.5f, btn4.centerY, GameUiPalette.ACCENT_P1, GameUiPalette.SURFACE_ELEVATED, scale = 0.72f)
        GameUiPrimitives.drawButtonFilled(shapes, btn5, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 12f)
        OrbitControlIcons.drawSettingsGearIcon(shapes, setLeft + titleIconSize * 0.5f, btn5.centerY, GameUiPalette.ACCENT_P1, GameUiPalette.SURFACE_ELEVATED, scale = 0.72f)
        shapes.end()

        batch.begin()
        GameUiPrimitives.drawCenteredText(batch, font, layout, "ORBIT DUEL", cx, cardRect.y + 408f, OrbitTypography.TITLE_HEADLINE, GameUiPalette.ACCENT_P1)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "16-BIT GRAVITY-WELL ARENA COMBAT", cx, cardRect.y + 362f, OrbitTypography.BODY_PRIMARY, GameUiPalette.TEXT_SECONDARY)

        GameUiPrimitives.drawCenteredText(batch, font, layout, "QUICK DUEL (1V1)", cx, btn1.centerY, OrbitTypography.TITLE_PRIMARY_CTA, GameUiPalette.DARK_ON_ACCENT)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "SQUAD CLASH (3V3)", cx, btn2.centerY, OrbitTypography.TITLE_SECONDARY_CTA, GameUiPalette.TEXT_PRIMARY)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "ARCADE GAUNTLET", cx, btn3.centerY, OrbitTypography.TITLE_SECONDARY_CTA, GameUiPalette.TEXT_PRIMARY)
        GameUiPrimitives.drawLeftText(batch, font, layout, "HOW TO PLAY", htpLeft + titleIconSize + titleIconGap, btn4.centerY, OrbitTypography.COMPACT_CTA, GameUiPalette.TEXT_PRIMARY)
        GameUiPrimitives.drawLeftText(batch, font, layout, "SETTINGS", setLeft + titleIconSize + titleIconGap, btn5.centerY, OrbitTypography.COMPACT_CTA, GameUiPalette.TEXT_PRIMARY)

        val rec = engine.records
        val stars = ShipId.entries.count { rec.hasGauntletStar(it) }
        val statsLine = "DUELS ${rec.duelWins}W-${rec.duelLosses}L  |  SQUADS ${rec.squadWins}W  |  STARS $stars/6"
        GameUiPrimitives.drawCenteredText(batch, font, layout, statsLine, cx, cardRect.y + 38f, OrbitTypography.BODY_COMPACT, GameUiPalette.TEXT_SECONDARY)
        batch.end()
    }

    private fun renderQuickSelect(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        sprites: OrbitSprites,
        engine: OrbitEngine,
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
    ) {
        val cx = leftX + worldW * 0.5f
        OrbitUiLayout.layoutQuickSelect(
            leftX, bottomY, worldW, worldH,
            cardRect, btnBack, btnExtra1, btnExtra2, btnSecondary, btnPrimary, shipCells,
        )
        GameUiPrimitives.drawModalBackdropAndCard(shapes, leftX, bottomY, worldW, worldH, cardRect, GameUiPalette.ACCENT_P1)

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawButtonFilled(shapes, btnBack, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 10f)
        OrbitControlIcons.drawBackArrowIcon(shapes, btnBack.centerX, btnBack.centerY, GameUiPalette.TEXT_PRIMARY, scale = 1.05f)
        GameUiPrimitives.drawButtonFilled(shapes, btnExtra1, GameUiPalette.SURFACE_ELEVATED, if (quickEditingCpu) GameUiPalette.ACCENT_P2 else GameUiPalette.ACCENT_P1, 10f)
        val isRnd = if (quickEditingCpu) engine.quickP2Random else engine.quickP1Random
        GameUiPrimitives.drawButtonFilled(shapes, btnExtra2, if (isRnd) GameUiPalette.ACCENT_P2 else GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 10f)
        OrbitControlIcons.drawDiceIcon(
            shapes,
            btnExtra2.centerX,
            btnExtra2.centerY,
            bodyColor = if (isRnd) GameUiPalette.DARK_ON_ACCENT else GameUiPalette.TEXT_PRIMARY,
            pipColor = if (isRnd) GameUiPalette.ACCENT_P2 else GameUiPalette.BG_CANVAS,
            scale = 1.05f,
        )
        GameUiPrimitives.drawButtonFilled(shapes, btnSecondary, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.ACCENT_PLANET, 10f)
        GameUiPrimitives.drawButtonFilled(shapes, btnPrimary, GameUiPalette.ACCENT_P1, null, 10f)

        val selectedShip = if (quickEditingCpu) engine.quickP2Ship else engine.quickP1Ship
        renderShipGridCardsShapes(shapes, selectedShip, engine)
        shapes.end()

        batch.begin()
        val editLabel = if (quickEditingCpu) "PICK: CPU (P2)" else "PICK: YOU (P1)"
        GameUiPrimitives.drawCenteredText(batch, font, layout, editLabel, btnExtra1.centerX, btnExtra1.centerY, OrbitTypography.QUICK_PICK_BTN, if (quickEditingCpu) GameUiPalette.ACCENT_P2 else GameUiPalette.ACCENT_P1)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "AI: ${engine.settings.selectedDifficulty.name}", btnSecondary.centerX, btnSecondary.centerY, OrbitTypography.SECONDARY_BTN, GameUiPalette.TEXT_PRIMARY)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "FIGHT!", btnPrimary.centerX, btnPrimary.centerY, OrbitTypography.ACTION_CTA, GameUiPalette.DARK_ON_ACCENT)

        val p1Str = if (engine.quickP1Random) "RANDOM" else ShipCatalog.specOf(engine.quickP1Ship).shortName
        val p2Str = if (engine.quickP2Random) "RANDOM" else ShipCatalog.specOf(engine.quickP2Ship).shortName
        GameUiPrimitives.drawCenteredText(batch, font, layout, "QUICK DUEL:  P1 $p1Str   VS   CPU $p2Str", cx, cardRect.y + cardRect.h - 86f, OrbitTypography.COMPACT_CTA, GameUiPalette.TEXT_PRIMARY)

        renderShipGridCardsContent(batch, font, layout, sprites, engine)
        batch.end()
    }

    private fun renderSquadDraft(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        sprites: OrbitSprites,
        engine: OrbitEngine,
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
    ) {
        OrbitUiLayout.layoutSquadDraft(
            leftX, bottomY, worldW, worldH,
            cardRect, btnBack, btnPrimary, draftSlotBtns, presetBtns, budgetBarRect, shipCells,
        )
        GameUiPrimitives.drawModalBackdropAndCard(shapes, leftX, bottomY, worldW, worldH, cardRect, GameUiPalette.ACCENT_P2)

        val totalPts = ShipCatalog.squadPoints(engine.draftSquad)
        val valid = ShipCatalog.isValidSquad(engine.draftSquad)

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawButtonFilled(shapes, btnBack, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 10f)
        OrbitControlIcons.drawBackArrowIcon(shapes, btnBack.centerX, btnBack.centerY, GameUiPalette.TEXT_PRIMARY, scale = 1.05f)
        GameUiPrimitives.drawButtonFilled(shapes, btnPrimary, if (valid) GameUiPalette.ACCENT_P2 else GameUiPalette.BORDER_SUBTLE, null, 10f)

        for (i in 0 until 3) {
            val border = if (i == draftEditingSlot) GameUiPalette.ACCENT_P1 else GameUiPalette.BORDER_SUBTLE
            GameUiPrimitives.drawButtonFilled(shapes, draftSlotBtns[i], GameUiPalette.SURFACE_ELEVATED, border, 10f)
        }
        val rndR = presetBtns[4]
        val diceSize = 18f
        val diceGap = 6f
        val rndPairLeft = rndR.x + (rndR.w - (diceSize + diceGap + measureTextWidth(font, layout, "RANDOM 3V3", OrbitTypography.DRAFT_RANDOM_LABEL))) * 0.5f

        for (i in 0 until 5) {
            GameUiPrimitives.drawButtonFilled(shapes, presetBtns[i], GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 8f)
        }
        OrbitControlIcons.drawDiceIcon(
            shapes,
            rndPairLeft + diceSize * 0.5f,
            rndR.centerY,
            bodyColor = GameUiPalette.ACCENT_P2,
            pipColor = GameUiPalette.BG_CANVAS,
            scale = 0.72f,
        )

        // Budget progress bar (left) clear of right-aligned budget label
        GameUiPrimitives.drawRoundedRectFilled(
            shapes, budgetBarRect.x, budgetBarRect.y, budgetBarRect.w, budgetBarRect.h, 4f, GameUiPalette.SURFACE_ELEVATED,
        )
        val fill = (totalPts.toFloat() / ShipCatalog.SQUAD_BUDGET).coerceIn(0f, 1f)
        GameUiPrimitives.drawRoundedRectFilled(
            shapes, budgetBarRect.x, budgetBarRect.y, budgetBarRect.w * fill, budgetBarRect.h, 4f,
            if (valid) GameUiPalette.ACCENT_SUCCESS else GameUiPalette.ACCENT_DANGER,
        )

        renderShipGridCardsShapes(shapes, engine.draftSquad[draftEditingSlot], engine)
        shapes.end()

        batch.begin()
        GameUiPrimitives.drawCenteredText(
            batch, font, layout, "LAUNCH",
            btnPrimary.centerX, btnPrimary.centerY, OrbitTypography.COMPACT_CTA,
            if (valid) GameUiPalette.DARK_ON_ACCENT else GameUiPalette.TEXT_SECONDARY,
        )

        for (i in 0 until 3) {
            val sp = ShipCatalog.specOf(engine.draftSquad[i])
            val r = draftSlotBtns[i]
            GameUiPrimitives.drawCenteredText(
                batch, font, layout, "${i + 1}: ${sp.shortName} (${sp.pointCost})",
                r.centerX, r.centerY, OrbitTypography.DRAFT_SLOT_LABEL,
                if (i == draftEditingSlot) GameUiPalette.ACCENT_P1 else GameUiPalette.TEXT_PRIMARY,
            )
        }

        for (i in 0 until 4) {
            val pr = ShipCatalog.SQUAD_PRESETS[i]
            val r = presetBtns[i]
            GameUiPrimitives.drawCenteredText(
                batch, font, layout, pr.name.uppercase(),
                r.centerX, r.centerY + OrbitUiLayout.DRAFT_PRESET_LINE_OFFSET,
                OrbitTypography.DRAFT_PRESET_NAME, GameUiPalette.TEXT_PRIMARY,
            )
            GameUiPrimitives.drawCenteredText(
                batch, font, layout, "${pr.totalPoints} PTS",
                r.centerX, r.centerY - OrbitUiLayout.DRAFT_PRESET_LINE_OFFSET,
                OrbitTypography.DRAFT_PRESET_POINTS, GameUiPalette.TEXT_SECONDARY,
            )
        }
        GameUiPrimitives.drawLeftText(
            batch, font, layout, "RANDOM 3V3",
            rndPairLeft + diceSize + diceGap, rndR.centerY, OrbitTypography.DRAFT_RANDOM_LABEL, GameUiPalette.ACCENT_P2,
        )

        GameUiPrimitives.drawRightText(
            batch, font, layout, "BUDGET: $totalPts / ${ShipCatalog.SQUAD_BUDGET} PTS",
            cardRect.right - OrbitUiLayout.DRAFT_CARD_PAD, budgetBarRect.centerY, OrbitTypography.DRAFT_BUDGET_LABEL,
            if (valid) GameUiPalette.ACCENT_SUCCESS else GameUiPalette.ACCENT_DANGER,
        )

        renderShipGridCardsContent(batch, font, layout, sprites, engine)
        batch.end()
    }

    private fun renderGauntletSelect(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        sprites: OrbitSprites,
        engine: OrbitEngine,
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
    ) {
        val cx = leftX + worldW * 0.5f
        OrbitUiLayout.layoutGauntletSelect(leftX, bottomY, worldW, worldH, cardRect, btnBack, btnPrimary, shipCells)
        GameUiPrimitives.drawModalBackdropAndCard(shapes, leftX, bottomY, worldW, worldH, cardRect, GameUiPalette.ACCENT_SUCCESS)

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawButtonFilled(shapes, btnBack, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 10f)
        OrbitControlIcons.drawBackArrowIcon(shapes, btnBack.centerX, btnBack.centerY, GameUiPalette.TEXT_PRIMARY, scale = 1.05f)
        GameUiPrimitives.drawButtonFilled(shapes, btnPrimary, GameUiPalette.ACCENT_SUCCESS, null, 10f)
        renderShipGridCardsShapes(shapes, engine.gauntletShip, engine)
        shapes.end()

        batch.begin()
        GameUiPrimitives.drawCenteredText(batch, font, layout, "START", btnPrimary.centerX, btnPrimary.centerY, OrbitTypography.ACTION_CTA, GameUiPalette.DARK_ON_ACCENT)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "ARCADE GAUNTLET (6 BOUTS)", cardRect.x + 303f, cardRect.y + cardRect.h - 36f, OrbitTypography.GAUNTLET_TITLE, GameUiPalette.ACCENT_SUCCESS)

        val bestMs = engine.records.bestGauntletTimeMs
        val bestStr = if (bestMs > 0L) formatClock(bestMs / 1000f) else "--:--"
        GameUiPrimitives.drawCenteredText(batch, font, layout, "CADET -> VETERAN -> ACE   |   BEST CLEAR: $bestStr   |   STREAK: ${engine.records.bestGauntletStreak}", cx, cardRect.y + cardRect.h - 86f, OrbitTypography.BODY_COMPACT, GameUiPalette.TEXT_SECONDARY)

        renderShipGridCardsContent(batch, font, layout, sprites, engine)
        batch.end()
    }

    private fun renderShipGridCardsShapes(shapes: ShapeRenderer, selectedId: ShipId, engine: OrbitEngine) {
        for (i in 0 until 6) {
            val spec = ShipCatalog.ALL_SHIPS[i]
            val r = shipCells[i]
            val isSel = spec.id == selectedId
            GameUiPrimitives.drawButtonFilled(
                shapes, r,
                if (isSel) Color(0.11f, 0.19f, 0.34f, 1f) else GameUiPalette.SURFACE_ELEVATED,
                if (isSel) GameUiPalette.ACCENT_P1 else GameUiPalette.BORDER_SUBTLE,
                12f,
            )

            // 3 compact stat bars (CREW / ENG / SPD)
            val bx = r.x + 84f
            val bw = r.w - 94f
            val crewF = (spec.maxCrew / 38f).coerceIn(0.1f, 1f)
            val engF = (spec.maxEnergy / 36f).coerceIn(0.1f, 1f)
            val spdF = (spec.maxSpeed / 355f).coerceIn(0.1f, 1f)

            drawMiniBar(shapes, bx, r.y + r.h - 52f, bw, crewF, GameUiPalette.ACCENT_P1)
            drawMiniBar(shapes, bx, r.y + r.h - 68f, bw, engF, GameUiPalette.ACCENT_SUCCESS)
            drawMiniBar(shapes, bx, r.y + r.h - 84f, bw, spdF, GameUiPalette.ACCENT_P2)

            // Gauntlet Gold Star pill
            if (engine.records.hasGauntletStar(spec.id)) {
                shapes.color = GameUiPalette.ACCENT_P2
                shapes.circle(r.x + r.w - 16f, r.y + r.h - 16f, 6f, 10)
            }
        }
    }

    private fun drawMiniBar(shapes: ShapeRenderer, x: Float, y: Float, w: Float, frac: Float, fill: Color) {
        GameUiPrimitives.drawRoundedRectFilled(shapes, x, y, w, 7f, 3f, GameUiPalette.BG_CANVAS)
        GameUiPrimitives.drawRoundedRectFilled(shapes, x, y, w * frac, 7f, 3f, fill)
    }

    private fun renderShipGridCardsContent(
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        sprites: OrbitSprites,
        engine: OrbitEngine,
    ) {
        for (i in 0 until 6) {
            val spec = ShipCatalog.ALL_SHIPS[i]
            val r = shipCells[i]
            val tex = sprites.shipTexture(spec.id)
            val sprH = 44f
            val sprW = sprH * (tex.width.toFloat() / tex.height.toFloat().coerceAtLeast(1f))
            batch.draw(tex, r.x + 10f, r.y + r.h - 84f, min(64f, sprW), sprH)

            val titleSuffix = if (engine.records.hasGauntletStar(spec.id)) " *" else ""
            GameUiPrimitives.drawLeftText(batch, font, layout, "${spec.shortName}$titleSuffix", r.x + 10f, r.y + r.h - 18f, OrbitTypography.SHIP_CARD_NAME, GameUiPalette.TEXT_PRIMARY)
            GameUiPrimitives.drawRightText(batch, font, layout, "${spec.pointCost}P", r.x + r.w - 28f, r.y + r.h - 18f, OrbitTypography.SHIP_CARD_COST, GameUiPalette.ACCENT_P2)

            GameUiPrimitives.drawLeftText(batch, font, layout, "P: ${spec.primaryName}", r.x + 10f, r.y + 42f, OrbitTypography.SHIP_CARD_WEAPON, GameUiPalette.ACCENT_P1)
            GameUiPrimitives.drawLeftText(batch, font, layout, "S: ${spec.specialName}", r.x + 10f, r.y + 20f, OrbitTypography.SHIP_CARD_WEAPON, GameUiPalette.TEXT_SECONDARY)
        }
    }

    private fun renderShipDeployModal(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        sprites: OrbitSprites,
        engine: OrbitEngine,
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
    ) {
        val cx = leftX + worldW * 0.5f
        OrbitUiLayout.layoutShipDeploy(leftX, bottomY, worldW, worldH, cardRect, draftSlotBtns)
        GameUiPrimitives.drawModalBackdropAndCard(shapes, leftX, bottomY, worldW, worldH, cardRect, GameUiPalette.ACCENT_P1)

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        for (i in 0 until engine.matchFlow.p1Fleet.size) {
            val slot = engine.matchFlow.p1Fleet[i]
            val r = draftSlotBtns[i]
            GameUiPrimitives.drawButtonFilled(
                shapes, r,
                if (slot.destroyed) GameUiPalette.BG_CANVAS else GameUiPalette.SURFACE_ELEVATED,
                if (slot.destroyed) GameUiPalette.BORDER_SUBTLE else GameUiPalette.ACCENT_P1,
                12f,
            )
        }
        shapes.end()

        batch.begin()
        val enemySpec = ShipCatalog.specOf(engine.matchFlow.activeP2Slot().shipId)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "DEPLOY NEXT SHIP", cx, cardRect.y + cardRect.h - 32f, OrbitTypography.MODAL_TITLE, GameUiPalette.ACCENT_P1)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "CPU REMAINING: ${enemySpec.displayName.uppercase()} (${engine.matchFlow.activeP2Slot().crewRemaining} CREW)", cx, cardRect.y + cardRect.h - 62f, OrbitTypography.BODY_SECONDARY, GameUiPalette.ACCENT_P2)

        for (i in 0 until engine.matchFlow.p1Fleet.size) {
            val slot = engine.matchFlow.p1Fleet[i]
            val spec = ShipCatalog.specOf(slot.shipId)
            val r = draftSlotBtns[i]
            val tex = sprites.shipTexture(slot.shipId)
            val sh = 46f
            val sw = sh * (tex.width.toFloat() / tex.height.toFloat().coerceAtLeast(1f))
            batch.setColor(1f, 1f, 1f, if (slot.destroyed) 0.28f else 1f)
            batch.draw(tex, r.x + (r.w - sw) * 0.5f, r.y + 72f, sw, sh)
            batch.setColor(1f, 1f, 1f, 1f)
            GameUiPrimitives.drawCenteredText(batch, font, layout, spec.shortName, r.centerX, r.y + 46f, OrbitTypography.SETTINGS_ACTION_CTA, if (slot.destroyed) GameUiPalette.TEXT_SECONDARY else GameUiPalette.TEXT_PRIMARY)
            GameUiPrimitives.drawCenteredText(batch, font, layout, if (slot.destroyed) "LOST" else "DEPLOY", r.centerX, r.y + 22f, OrbitTypography.BODY_COMPACT, if (slot.destroyed) GameUiPalette.ACCENT_DANGER else GameUiPalette.ACCENT_SUCCESS)
        }
        batch.end()
    }

    private fun renderPauseModal(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
    ) {
        val cx = leftX + worldW * 0.5f
        OrbitUiLayout.layoutPauseModal(leftX, bottomY, worldW, worldH, cardRect, btn1, btn2, btn3, btn4)
        GameUiPrimitives.drawModalBackdropAndCard(shapes, leftX, bottomY, worldW, worldH, cardRect, GameUiPalette.ACCENT_P1)

        val iconSize = 18f
        val iconGap = 8f
        val rstLeft = btn2.x + (btn2.w - (iconSize + iconGap + measureTextWidth(font, layout, "RESTART MATCH", OrbitTypography.ACTION_CTA))) * 0.5f
        val setLeft = btn3.x + (btn3.w - (iconSize + iconGap + measureTextWidth(font, layout, "SETTINGS", OrbitTypography.ACTION_CTA))) * 0.5f
        val menuLeft = btn4.x + (btn4.w - (iconSize + iconGap + measureTextWidth(font, layout, "MAIN MENU", OrbitTypography.ACTION_CTA))) * 0.5f

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawButtonFilled(shapes, btn1, GameUiPalette.ACCENT_P1, null, 12f)
        GameUiPrimitives.drawButtonFilled(shapes, btn2, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 12f)
        OrbitControlIcons.drawRestartIcon(shapes, rstLeft + iconSize * 0.5f, btn2.centerY, GameUiPalette.TEXT_PRIMARY, scale = 0.72f)
        GameUiPrimitives.drawButtonFilled(shapes, btn3, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 12f)
        OrbitControlIcons.drawSettingsGearIcon(shapes, setLeft + iconSize * 0.5f, btn3.centerY, GameUiPalette.ACCENT_P1, GameUiPalette.SURFACE_ELEVATED, scale = 0.72f)
        GameUiPrimitives.drawButtonFilled(shapes, btn4, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.ACCENT_DANGER, 12f)
        OrbitControlIcons.drawHomeIcon(shapes, menuLeft + iconSize * 0.5f, btn4.centerY, GameUiPalette.ACCENT_DANGER, GameUiPalette.SURFACE_ELEVATED, scale = 0.70f)
        shapes.end()

        batch.begin()
        GameUiPrimitives.drawCenteredText(batch, font, layout, "PAUSED", cx, cardRect.y + 306f, OrbitTypography.PAUSE_TITLE, GameUiPalette.TEXT_PRIMARY)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "RESUME", cx, btn1.centerY, OrbitTypography.MODAL_PRIMARY_CTA, GameUiPalette.DARK_ON_ACCENT)
        GameUiPrimitives.drawLeftText(batch, font, layout, "RESTART MATCH", rstLeft + iconSize + iconGap, btn2.centerY, OrbitTypography.ACTION_CTA, GameUiPalette.TEXT_PRIMARY)
        GameUiPrimitives.drawLeftText(batch, font, layout, "SETTINGS", setLeft + iconSize + iconGap, btn3.centerY, OrbitTypography.ACTION_CTA, GameUiPalette.TEXT_PRIMARY)
        GameUiPrimitives.drawLeftText(batch, font, layout, "MAIN MENU", menuLeft + iconSize + iconGap, btn4.centerY, OrbitTypography.ACTION_CTA, GameUiPalette.ACCENT_DANGER)
        batch.end()
    }

    private fun renderMatchOverModal(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        engine: OrbitEngine,
        hud: HudSnapshot,
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
    ) {
        val cx = leftX + worldW * 0.5f
        val p1Won = hud.winnerSlot == 0
        val isQuick = hud.mode == GameMode.QUICK_DUEL
        OrbitUiLayout.layoutMatchOverModal(leftX, bottomY, worldW, worldH, isQuick, cardRect, btn1, btn2, btn3)
        GameUiPrimitives.drawModalBackdropAndCard(
            shapes, leftX, bottomY, worldW, worldH, cardRect,
            if (p1Won) GameUiPalette.ACCENT_SUCCESS else GameUiPalette.ACCENT_DANGER,
        )

        val menuIconSize = 18f
        val menuIconGap = 8f
        val menuLeft = btn3.x + (btn3.w - (menuIconSize + menuIconGap + measureTextWidth(font, layout, "MAIN MENU", OrbitTypography.ACTION_CTA))) * 0.5f

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawButtonFilled(shapes, btn1, GameUiPalette.ACCENT_P1, null, 12f)
        if (isQuick) GameUiPrimitives.drawButtonFilled(shapes, btn2, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.ACCENT_P2, 12f)
        GameUiPrimitives.drawButtonFilled(shapes, btn3, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 12f)
        OrbitControlIcons.drawHomeIcon(shapes, menuLeft + menuIconSize * 0.5f, btn3.centerY, GameUiPalette.TEXT_PRIMARY, GameUiPalette.SURFACE_ELEVATED, scale = 0.70f)
        shapes.end()

        batch.begin()
        val headline = if (p1Won) "VICTORY!" else "DEFEAT"
        GameUiPrimitives.drawCenteredText(batch, font, layout, headline, cx, cardRect.y + 306f, OrbitTypography.MATCH_OVER_HEADLINE, if (p1Won) GameUiPalette.ACCENT_SUCCESS else GameUiPalette.ACCENT_DANGER)

        val summary = when (hud.mode) {
            GameMode.QUICK_DUEL -> "ROUND TIME ${formatClock(hud.roundClockSec)}  |  WINS: ${engine.records.duelWins}"
            GameMode.SQUAD_CLASH -> "3V3 SQUAD CLASH  |  SQUAD WINS: ${engine.records.squadWins}"
            GameMode.ARCADE_GAUNTLET -> if (p1Won) "GAUNTLET CLEARED! GOLD STAR UNLOCKED" else "REACHED BOUT ${hud.gauntletBout}/6"
        }
        GameUiPrimitives.drawCenteredText(batch, font, layout, summary, cx, cardRect.y + 252f, OrbitTypography.BODY_SECONDARY, GameUiPalette.TEXT_PRIMARY)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "DIFFICULTY: ${hud.difficulty.name}", cx, cardRect.y + 226f, OrbitTypography.CAPTION, GameUiPalette.TEXT_SECONDARY)

        GameUiPrimitives.drawCenteredText(batch, font, layout, "REMATCH", cx, btn1.centerY, OrbitTypography.MODAL_PRIMARY_CTA, GameUiPalette.DARK_ON_ACCENT)
        if (isQuick) {
            GameUiPrimitives.drawCenteredText(batch, font, layout, "SWAP SHIPS & REMATCH", cx, btn2.centerY, OrbitTypography.COMPACT_CTA, GameUiPalette.ACCENT_P2)
        }
        GameUiPrimitives.drawLeftText(batch, font, layout, "MAIN MENU", menuLeft + menuIconSize + menuIconGap, btn3.centerY, OrbitTypography.ACTION_CTA, GameUiPalette.TEXT_PRIMARY)
        batch.end()
    }

    private fun renderHowToPlayModal(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
    ) {
        val cx = leftX + worldW * 0.5f
        OrbitUiLayout.layoutHowToPlayModal(leftX, bottomY, worldW, worldH, cardRect, btnBack, headerCloseBtn)
        GameUiPrimitives.drawModalBackdropAndCard(shapes, leftX, bottomY, worldW, worldH, cardRect, GameUiPalette.ACCENT_P1)

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawButtonFilled(shapes, headerCloseBtn, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 10f)
        OrbitControlIcons.drawCloseIcon(shapes, headerCloseBtn.centerX, headerCloseBtn.centerY, GameUiPalette.TEXT_PRIMARY, scale = 0.90f)
        GameUiPrimitives.drawButtonFilled(shapes, btnBack, GameUiPalette.ACCENT_P1, null, 12f)
        shapes.end()

        batch.begin()
        GameUiPrimitives.drawCenteredText(batch, font, layout, "HOW TO PLAY ORBIT DUEL", cx, cardRect.y + 394f, OrbitTypography.MODAL_TITLE, GameUiPalette.ACCENT_P1)
        val lines = listOf(
            "1. CONTROLS: Tilt left stick to steer & thrust. Release to drift.",
            "   Tap Crosshair (Cyan) for Primary, Starburst (Amber) for Special.",
            "   Switch to Classic Buttons anytime in Settings.",
            "2. GRAVITY WHIP: Skim the central planet's dashed orbital ring",
            "   and release thrust to slingshot past your engine speed cap!",
            "   Avoid slamming the planet core (-2 Crew; blocked by Aegis Shield).",
            "3. SHARED ENERGY & CREW: Every shot drains energy that recharges",
            "   continuously. Reduce enemy Crew to 0 to win the round.",
            "4. ANTI-STALL SURGE: At 90s Gravity Surge pulls ships inward and",
            "   boosts regen (+35%). At 135s Overload adds +50% weapon damage.",
        )
        var ly = cardRect.y + 344f
        for (line in lines) {
            GameUiPrimitives.drawLeftText(batch, font, layout, line, cardRect.x + 26f, ly, OrbitTypography.BODY_COMPACT, GameUiPalette.TEXT_PRIMARY)
            ly -= 26f
        }
        GameUiPrimitives.drawCenteredText(batch, font, layout, "GOT IT", cx, btnBack.centerY, OrbitTypography.HOW_TO_PLAY_CTA, GameUiPalette.DARK_ON_ACCENT)
        batch.end()
    }

    private fun renderSettingsModal(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        engine: OrbitEngine,
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
    ) {
        OrbitUiLayout.layoutSettingsModal(leftX, bottomY, worldW, worldH, cardRect, btnBack, settingBtns)
        GameUiPrimitives.drawModalBackdropAndCard(shapes, leftX, bottomY, worldW, worldH, cardRect, GameUiPalette.ACCENT_P1)

        val leftColX = settingBtns[0].x
        val rightColX = settingBtns[3].x

        val s = engine.settings
        val iconOff = OrbitUiLayout.SETTINGS_ICON_CENTER_OFFSET
        val aboutIconSize = 18f
        val aboutIconGap = 8f
        val aboutBtn = settingBtns[8]
        val aboutPairLeft = aboutBtn.x + (aboutBtn.w - (aboutIconSize + aboutIconGap + measureTextWidth(font, layout, "ABOUT ORBIT DUEL", OrbitTypography.SETTINGS_ACTION_CTA))) * 0.5f

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        // Top-right X close icon button (replaces DONE text)
        GameUiPrimitives.drawButtonFilled(shapes, btnBack, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 10f)
        OrbitControlIcons.drawCloseIcon(shapes, btnBack.centerX, btnBack.centerY, GameUiPalette.TEXT_PRIMARY, scale = 0.90f)
        for (i in 0 until 9) {
            val border = when (i) {
                7 -> GameUiPalette.ACCENT_DANGER
                8 -> GameUiPalette.ACCENT_P1
                else -> GameUiPalette.BORDER_SUBTLE
            }
            GameUiPrimitives.drawButtonFilled(shapes, settingBtns[i], GameUiPalette.SURFACE_ELEVATED, border, 10f)
        }
        // Leading category icons (with muted slash when OFF)
        OrbitControlIcons.drawSpeakerIcon(
            shapes, settingBtns[0].x + iconOff, settingBtns[0].centerY,
            if (s.soundEnabled) GameUiPalette.ACCENT_P1 else GameUiPalette.ACCENT_DANGER,
            muted = !s.soundEnabled, scale = 0.85f,
        )
        OrbitControlIcons.drawMusicNoteIcon(
            shapes, settingBtns[1].x + iconOff, settingBtns[1].centerY,
            if (s.musicEnabled) GameUiPalette.ACCENT_P1 else GameUiPalette.ACCENT_DANGER,
            muted = !s.musicEnabled, scale = 0.85f,
        )
        OrbitControlIcons.drawHapticsIcon(
            shapes, settingBtns[2].x + iconOff, settingBtns[2].centerY,
            if (s.hapticsEnabled) GameUiPalette.ACCENT_P1 else GameUiPalette.ACCENT_DANGER,
            GameUiPalette.SURFACE_ELEVATED,
            muted = !s.hapticsEnabled, scale = 0.85f,
        )
        OrbitControlIcons.drawInfoIcon(
            shapes, aboutPairLeft + aboutIconSize * 0.5f, aboutBtn.centerY,
            GameUiPalette.ACCENT_P1, GameUiPalette.SURFACE_ELEVATED, scale = 0.72f,
        )
        shapes.end()

        batch.begin()
        GameUiPrimitives.drawLeftText(batch, font, layout, "SETTINGS", cardRect.x + 22f, cardRect.y + cardRect.h - 34f, OrbitTypography.SETTINGS_TITLE, GameUiPalette.TEXT_PRIMARY)

        GameUiPrimitives.drawLeftText(batch, font, layout, "AUDIO & FEEDBACK", leftColX, cardRect.y + 388f, OrbitTypography.CAPTION, GameUiPalette.ACCENT_P1)
        GameUiPrimitives.drawLeftText(batch, font, layout, "CONTROLS & GAMEPLAY", rightColX, cardRect.y + 388f, OrbitTypography.CAPTION, GameUiPalette.ACCENT_P1)
        GameUiPrimitives.drawLeftText(batch, font, layout, "ACCESSIBILITY", rightColX, cardRect.y + 220f, OrbitTypography.CAPTION, GameUiPalette.ACCENT_P1)
        GameUiPrimitives.drawLeftText(batch, font, layout, "DATA & ABOUT", leftColX, cardRect.y + 160f, OrbitTypography.CAPTION, GameUiPalette.ACCENT_P1)

        val iconTextLeft = OrbitUiLayout.SETTINGS_ICON_TEXT_LEFT
        drawSettingRowText(batch, font, layout, settingBtns[0], "Sound Effects", if (s.soundEnabled) "ON" else "OFF", s.soundEnabled, leftInset = iconTextLeft)
        drawSettingRowText(batch, font, layout, settingBtns[1], "Music", if (s.musicEnabled) "ON" else "OFF", s.musicEnabled, leftInset = iconTextLeft)
        drawSettingRowText(batch, font, layout, settingBtns[2], "Haptics", if (s.hapticsEnabled) "ON" else "OFF", s.hapticsEnabled, leftInset = iconTextLeft)
        drawSettingRowText(batch, font, layout, settingBtns[3], "Controls", if (s.controlScheme == ControlScheme.TWIN_THUMB) "TWIN-THUMB" else "CLASSIC", true)
        drawSettingRowText(batch, font, layout, settingBtns[4], "Default AI", s.selectedDifficulty.name, true)
        val effReduced = s.reducedMotion || buildInfo.systemReducedMotionProvider()
        drawSettingRowText(batch, font, layout, settingBtns[5], "Reduced Motion", if (effReduced) "ON" else "OFF", effReduced)
        drawSettingRowText(batch, font, layout, settingBtns[6], "Faction Rings", if (s.highContrastRings) "ON" else "OFF", s.highContrastRings)

        GameUiPrimitives.drawCenteredText(batch, font, layout, "RESET RECORDS", settingBtns[7].centerX, settingBtns[7].centerY, OrbitTypography.SETTINGS_ACTION_CTA, GameUiPalette.ACCENT_DANGER)
        GameUiPrimitives.drawLeftText(batch, font, layout, "ABOUT ORBIT DUEL", aboutPairLeft + aboutIconSize + aboutIconGap, aboutBtn.centerY, OrbitTypography.SETTINGS_ACTION_CTA, GameUiPalette.ACCENT_P1)
        batch.end()
    }

    private fun measureTextWidth(font: BitmapFont, layout: GlyphLayout, text: String, scale: Float): Float {
        font.data.setScale(scale)
        layout.setText(font, text)
        return layout.width
    }

    private fun drawSettingRowText(
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        rect: HitRect,
        label: String,
        value: String,
        active: Boolean,
        leftInset: Float = 14f,
    ) {
        GameUiPrimitives.drawLeftText(batch, font, layout, label, rect.x + leftInset, rect.centerY, OrbitTypography.BODY_PRIMARY, GameUiPalette.TEXT_PRIMARY)
        GameUiPrimitives.drawRightText(
            batch, font, layout, value, rect.x + rect.w - 14f, rect.centerY, OrbitTypography.BODY_SECONDARY,
            if (active) GameUiPalette.ACCENT_SUCCESS else GameUiPalette.TEXT_SECONDARY,
        )
    }

    private fun renderResetConfirmModal(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
    ) {
        val cx = leftX + worldW * 0.5f
        OrbitUiLayout.layoutResetConfirmModal(leftX, bottomY, worldW, worldH, cardRect, btn1, btn2)
        GameUiPrimitives.drawModalBackdropAndCard(shapes, leftX, bottomY, worldW, worldH, cardRect, GameUiPalette.ACCENT_DANGER)

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawButtonFilled(shapes, btn1, GameUiPalette.ACCENT_P1, null, 12f)
        GameUiPrimitives.drawButtonFilled(shapes, btn2, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.ACCENT_DANGER, 12f)
        shapes.end()

        batch.begin()
        GameUiPrimitives.drawCenteredText(batch, font, layout, "RESET ALL RECORDS?", cx, cardRect.y + 184f, OrbitTypography.RESET_TITLE, GameUiPalette.ACCENT_DANGER)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "Clears wins, Gauntlet times & Gold Stars.", cx, cardRect.y + 132f, OrbitTypography.BODY_SECONDARY, GameUiPalette.TEXT_SECONDARY)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "CANCEL", btn1.centerX, btn1.centerY, OrbitTypography.ACTION_CTA, GameUiPalette.DARK_ON_ACCENT)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "RESET", btn2.centerX, btn2.centerY, OrbitTypography.ACTION_CTA, GameUiPalette.ACCENT_DANGER)
        batch.end()
    }

    private fun renderAboutModal(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        sprites: OrbitSprites,
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
    ) {
        val cx = leftX + worldW * 0.5f
        OrbitUiLayout.layoutAboutModal(leftX, bottomY, worldW, worldH, cardRect, trustPillRect, btn1, btn2, btn3, headerCloseBtn)
        GameUiPrimitives.drawModalBackdropAndCard(shapes, leftX, bottomY, worldW, worldH, cardRect, GameUiPalette.ACCENT_P1)

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawButtonFilled(shapes, headerCloseBtn, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 10f)
        OrbitControlIcons.drawCloseIcon(shapes, headerCloseBtn.centerX, headerCloseBtn.centerY, GameUiPalette.TEXT_PRIMARY, scale = 0.90f)
        GameUiPrimitives.drawRoundedRectFilled(shapes, trustPillRect.x, trustPillRect.y, trustPillRect.w, trustPillRect.h, 17f, GameUiPalette.SURFACE_ELEVATED)
        GameUiPrimitives.drawButtonFilled(shapes, btn1, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.ACCENT_P1, 12f)
        GameUiPrimitives.drawButtonFilled(shapes, btn2, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.ACCENT_P2, 12f)
        GameUiPrimitives.drawButtonFilled(shapes, btn3, GameUiPalette.ACCENT_P1, null, 12f)
        shapes.end()

        batch.begin()
        val logo = sprites.happyPuppyLogo
        val lh = 68f
        val lw = lh * (logo.width.toFloat() / logo.height.toFloat().coerceAtLeast(1f))
        batch.draw(logo, cx - lw * 0.5f, cardRect.y + 362f, lw, lh)

        GameUiPrimitives.drawCenteredText(batch, font, layout, "ORBIT DUEL", cx, cardRect.y + 330f, OrbitTypography.ABOUT_TITLE, GameUiPalette.ACCENT_P1)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "VERSION ${buildInfo.versionName} (${buildInfo.versionCode})", cx, cardRect.y + 296f, OrbitTypography.BODY_PRIMARY, GameUiPalette.TEXT_PRIMARY)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "16-Bit Asymmetric Gravity-Well Arena Combat", cx, cardRect.y + 264f, OrbitTypography.BODY_COMPACT, GameUiPalette.TEXT_SECONDARY)
        val trustText = "Offline - Ad-free - No data collected"
        val trustMaxW = trustPillRect.w - 24f
        font.data.setScale(OrbitTypography.CAPTION)
        layout.setText(font, trustText)
        val trustScale = if (layout.width > trustMaxW && layout.width > 0f) OrbitTypography.CAPTION * (trustMaxW / layout.width) else OrbitTypography.CAPTION
        GameUiPrimitives.drawCenteredText(batch, font, layout, trustText, cx, trustPillRect.centerY, trustScale, GameUiPalette.ACCENT_SUCCESS)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "Happy Puppy Apps  |  MIT License", cx, cardRect.y + 172f, OrbitTypography.CAPTION, GameUiPalette.TEXT_SECONDARY)

        GameUiPrimitives.drawCenteredText(batch, font, layout, "PRIVACY POLICY", btn1.centerX, btn1.centerY, OrbitTypography.SECONDARY_BTN, GameUiPalette.ACCENT_P1)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "RATE ON PLAY", btn2.centerX, btn2.centerY, OrbitTypography.SECONDARY_BTN, GameUiPalette.ACCENT_P2)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "CLOSE", btn3.centerX, btn3.centerY, OrbitTypography.ABOUT_CLOSE_CTA, GameUiPalette.DARK_ON_ACCENT)
        batch.end()
    }

    /**
     * Handles UI taps in ExtendViewport coordinates. Returns true when consumed
     * (all modals strictly consume 100% of touches with zero passthrough).
     */
    fun handleTouchDown(wx: Float, wy: Float, engine: OrbitEngine): Boolean {
        // 1. Global modals
        when (activeModal) {
            OverlayModal.HOW_TO_PLAY -> {
                if (headerCloseBtn.contains(wx, wy) || btnBack.contains(wx, wy)) {
                    activeModal = OverlayModal.NONE
                    onUiClick()
                }
                return true
            }
            OverlayModal.RESET_CONFIRM -> {
                if (btn1.contains(wx, wy)) {
                    activeModal = OverlayModal.SETTINGS
                    onUiClick()
                } else if (btn2.contains(wx, wy)) {
                    engine.resetRecords()
                    activeModal = OverlayModal.SETTINGS
                    onUiClick()
                }
                return true
            }
            OverlayModal.ABOUT -> {
                if (btn1.contains(wx, wy)) {
                    onUiClick()
                    onOpenPrivacyPolicy()
                } else if (btn2.contains(wx, wy)) {
                    onUiClick()
                    onOpenRateApp()
                } else if (headerCloseBtn.contains(wx, wy) || btn3.contains(wx, wy)) {
                    activeModal = OverlayModal.SETTINGS
                    onUiClick()
                }
                return true
            }
            OverlayModal.SETTINGS -> {
                if (btnBack.contains(wx, wy)) {
                    activeModal = OverlayModal.NONE
                    onUiClick()
                    return true
                }
                val s = engine.settings
                when {
                    settingBtns[0].contains(wx, wy) -> { engine.updateSettings(s.copy(soundEnabled = !s.soundEnabled)); onUiClick() }
                    settingBtns[1].contains(wx, wy) -> { engine.updateSettings(s.copy(musicEnabled = !s.musicEnabled)); onUiClick() }
                    settingBtns[2].contains(wx, wy) -> { engine.updateSettings(s.copy(hapticsEnabled = !s.hapticsEnabled)); onUiClick() }
                    settingBtns[3].contains(wx, wy) -> {
                        val next = if (s.controlScheme == ControlScheme.TWIN_THUMB) ControlScheme.CLASSIC_BUTTONS else ControlScheme.TWIN_THUMB
                        engine.updateSettings(s.copy(controlScheme = next))
                        onUiClick()
                    }
                    settingBtns[4].contains(wx, wy) -> {
                        val tiers = AiDifficulty.entries
                        val next = tiers[(tiers.indexOf(s.selectedDifficulty) + 1) % tiers.size]
                        engine.updateSettings(s.copy(selectedDifficulty = next))
                        onUiClick()
                    }
                    settingBtns[5].contains(wx, wy) -> { engine.updateSettings(s.copy(reducedMotion = !s.reducedMotion)); onUiClick() }
                    settingBtns[6].contains(wx, wy) -> { engine.updateSettings(s.copy(highContrastRings = !s.highContrastRings)); onUiClick() }
                    settingBtns[7].contains(wx, wy) -> { activeModal = OverlayModal.RESET_CONFIRM; onUiClick() }
                    settingBtns[8].contains(wx, wy) -> { activeModal = OverlayModal.ABOUT; onUiClick() }
                }
                return true
            }
            OverlayModal.NONE -> Unit
        }

        // 2. Gameplay top-bar PAUSE button
        if (engine.phase == GamePhase.PLAYING || engine.phase == GamePhase.WARP_IN) {
            if (pauseBtn.contains(wx, wy)) {
                engine.pauseGame()
                onUiClick()
                return true
            }
            return false
        }

        // 3. Phase-specific screens/modals (100% input isolated)
        when (engine.phase) {
            GamePhase.TITLE -> {
                when {
                    btn1.contains(wx, wy) -> { quickEditingCpu = false; engine.openQuickSelect(); onUiClick() }
                    btn2.contains(wx, wy) -> { draftEditingSlot = 0; engine.openSquadDraft(); onUiClick() }
                    btn3.contains(wx, wy) -> { engine.openGauntletSelect(); onUiClick() }
                    btn4.contains(wx, wy) -> { activeModal = OverlayModal.HOW_TO_PLAY; onUiClick() }
                    btn5.contains(wx, wy) -> { activeModal = OverlayModal.SETTINGS; onUiClick() }
                }
                return true
            }

            GamePhase.QUICK_SELECT -> {
                when {
                    btnBack.contains(wx, wy) -> { engine.openTitle(); onUiClick() }
                    btnExtra1.contains(wx, wy) -> { quickEditingCpu = !quickEditingCpu; onUiClick() }
                    btnExtra2.contains(wx, wy) -> {
                        if (quickEditingCpu) engine.quickP2Random = !engine.quickP2Random
                        else engine.quickP1Random = !engine.quickP1Random
                        onUiClick()
                    }
                    btnSecondary.contains(wx, wy) -> {
                        val tiers = AiDifficulty.entries
                        val next = tiers[(tiers.indexOf(engine.settings.selectedDifficulty) + 1) % tiers.size]
                        engine.updateSettings(engine.settings.copy(selectedDifficulty = next))
                        onUiClick()
                    }
                    btnPrimary.contains(wx, wy) -> { engine.launchQuickDuel(); onUiClick() }
                    else -> {
                        for (i in 0 until 6) {
                            if (shipCells[i].contains(wx, wy)) {
                                val id = ShipCatalog.ALL_SHIPS[i].id
                                if (quickEditingCpu) {
                                    engine.quickP2Ship = id
                                    engine.quickP2Random = false
                                } else {
                                    engine.quickP1Ship = id
                                    engine.quickP1Random = false
                                }
                                onUiClick()
                                break
                            }
                        }
                    }
                }
                return true
            }

            GamePhase.SQUAD_DRAFT -> {
                when {
                    btnBack.contains(wx, wy) -> { engine.openTitle(); onUiClick() }
                    btnPrimary.contains(wx, wy) -> {
                        if (ShipCatalog.isValidSquad(engine.draftSquad)) {
                            engine.launchSquadClash()
                            onUiClick()
                        }
                    }
                    else -> {
                        for (i in 0 until 3) {
                            if (draftSlotBtns[i].contains(wx, wy)) {
                                draftEditingSlot = i
                                onUiClick()
                                return true
                            }
                        }
                        for (i in 0 until 4) {
                            if (presetBtns[i].contains(wx, wy)) {
                                engine.draftSquad = ShipCatalog.SQUAD_PRESETS[i].ships.toMutableList()
                                onUiClick()
                                return true
                            }
                        }
                        if (presetBtns[4].contains(wx, wy)) {
                            engine.draftSquad = engine.pickRandomValidSquad().toMutableList()
                            onUiClick()
                            return true
                        }
                        for (i in 0 until 6) {
                            if (shipCells[i].contains(wx, wy)) {
                                engine.draftSquad[draftEditingSlot] = ShipCatalog.ALL_SHIPS[i].id
                                draftEditingSlot = (draftEditingSlot + 1) % 3
                                onUiClick()
                                return true
                            }
                        }
                    }
                }
                return true
            }

            GamePhase.GAUNTLET_SELECT -> {
                when {
                    btnBack.contains(wx, wy) -> { engine.openTitle(); onUiClick() }
                    btnPrimary.contains(wx, wy) -> { engine.launchArcadeGauntlet(); onUiClick() }
                    else -> {
                        for (i in 0 until 6) {
                            if (shipCells[i].contains(wx, wy)) {
                                engine.gauntletShip = ShipCatalog.ALL_SHIPS[i].id
                                onUiClick()
                                break
                            }
                        }
                    }
                }
                return true
            }

            GamePhase.SHIP_DEPLOY -> {
                for (i in 0 until engine.matchFlow.p1Fleet.size) {
                    if (draftSlotBtns[i].contains(wx, wy)) {
                        if (engine.deployPlayerShip(i)) {
                            onUiClick()
                        }
                        break
                    }
                }
                return true
            }

            GamePhase.PAUSED -> {
                when {
                    btn1.contains(wx, wy) -> { engine.resumeGame(); onUiClick() }
                    btn2.contains(wx, wy) -> { engine.rematch(); onUiClick() }
                    btn3.contains(wx, wy) -> { activeModal = OverlayModal.SETTINGS; onUiClick() }
                    btn4.contains(wx, wy) -> { engine.openTitle(); onUiClick() }
                }
                return true
            }

            GamePhase.MATCH_OVER -> {
                when {
                    btn1.contains(wx, wy) -> { engine.rematch(); onUiClick() }
                    engine.matchFlow.mode == GameMode.QUICK_DUEL && btn2.contains(wx, wy) -> {
                        engine.swapQuickDuelShipsAndRematch()
                        onUiClick()
                    }
                    btn3.contains(wx, wy) -> { engine.openTitle(); onUiClick() }
                }
                return true
            }

            else -> return true
        }
    }

    private fun formatClock(sec: Float): String {
        val total = sec.toInt().coerceAtLeast(0)
        val m = total / 60
        val s = total % 60
        return String.format(Locale.US, "%02d:%02d", m, s)
    }
}
