package com.happypuppy.orbitduel.ui

import kotlin.math.min

/**
 * Reusable axis-aligned rectangle in Y-up ExtendViewport(960, 540) world units.
 * Pure Kotlin (zero Android or libGDX imports) so JVM layout tests verify production geometry directly.
 */
data class HitRect(
    var x: Float = 0f,
    var y: Float = 0f,
    var w: Float = 0f,
    var h: Float = 0f,
) {
    val right: Float get() = x + w
    val top: Float get() = y + h
    val centerX: Float get() = x + w * 0.5f
    val centerY: Float get() = y + h * 0.5f

    fun set(nx: Float, ny: Float, nw: Float, nh: Float): HitRect {
        x = nx
        y = ny
        w = nw
        h = nh
        return this
    }

    fun contains(px: Float, py: Float): Boolean =
        px >= x && px <= x + w && py >= y && py <= y + h
}

/**
 * Pure-Kotlin typography tokens for Orbit Duel (`arcade_ui.fnt`, `size=36`, `960x540` landscape UI).
 *
 * Every token is strictly clamped to `<= 1.00f` so the 36px atlas is never upscaled and remains
 * crisp with `TextureFilter.Linear` + `setUseIntegerPositions(false)`.
 */
object OrbitTypography {
    const val ARCADE_FONT_EM_SIZE = 36f
    const val ARCADE_FONT_CAP_HEIGHT = 27f
    const val ARCADE_FONT_DESCENT = 8f
    const val MAX_CRISP_SCALE = 1.00f
    const val MIN_TOUCH_TARGET = 48f

    // Equivalent sp conversion on 960x540 landscape viewport (eqSp = 27.43 * scale)
    const val EQ_SP_PER_SCALE = 27.43f

    // Headlines & titles (all clamped <= 1.00f)
    const val SPLASH_TITLE = 1.00f
    const val TITLE_HEADLINE = 1.00f
    const val MATCH_OVER_HEADLINE = 1.00f
    const val PAUSE_TITLE = 0.96f
    const val ABOUT_TITLE = 0.94f
    const val SETTINGS_TITLE = 0.88f
    const val MODAL_TITLE = 0.86f
    const val RESET_TITLE = 0.78f
    const val WARP_VS = 0.76f
    const val GAUNTLET_TITLE = 0.64f

    // Primary & secondary button labels
    const val TITLE_PRIMARY_CTA = 0.74f
    const val TITLE_SECONDARY_CTA = 0.70f
    const val MODAL_PRIMARY_CTA = 0.68f
    const val HOW_TO_PLAY_CTA = 0.66f
    const val ACTION_CTA = 0.62f
    const val ABOUT_CLOSE_CTA = 0.60f
    const val COMPACT_CTA = 0.58f
    const val SETTINGS_ACTION_CTA = 0.54f
    const val QUICK_PICK_BTN = 0.52f
    const val SECONDARY_BTN = 0.50f

    // Squad Draft controls (enlarged for >= 13.2 sp primary labels on widened 860u card)
    const val DRAFT_SLOT_LABEL = 0.50f
    const val DRAFT_PRESET_NAME = 0.48f
    const val DRAFT_PRESET_POINTS = 0.42f
    const val DRAFT_RANDOM_LABEL = 0.50f
    const val DRAFT_BUDGET_LABEL = 0.48f

    // Splash, HUD, ship cards, and modal body copy
    const val SPLASH_PRESENTS = 0.58f
    const val SPLASH_SKIP = 0.52f
    const val HUD_CLOCK = 0.66f
    const val HUD_SHIP_NAME = 0.52f
    const val HUD_CREW_AND_BOUT = 0.50f
    const val HUD_STATUS = 0.44f
    const val WARP_SUBTITLE = 0.50f
    const val SHIP_CARD_NAME = 0.56f
    const val SHIP_CARD_COST = 0.48f
    const val SHIP_CARD_WEAPON = 0.42f
    const val BODY_PRIMARY = 0.52f
    const val BODY_SECONDARY = 0.50f
    const val BODY_COMPACT = 0.48f
    const val CAPTION = 0.46f

    /** Complete registry of all scale tokens for automated crispness verification. */
    val ALL_TOKENS: Map<String, Float> = mapOf(
        "SPLASH_TITLE" to SPLASH_TITLE,
        "TITLE_HEADLINE" to TITLE_HEADLINE,
        "MATCH_OVER_HEADLINE" to MATCH_OVER_HEADLINE,
        "PAUSE_TITLE" to PAUSE_TITLE,
        "ABOUT_TITLE" to ABOUT_TITLE,
        "SETTINGS_TITLE" to SETTINGS_TITLE,
        "MODAL_TITLE" to MODAL_TITLE,
        "RESET_TITLE" to RESET_TITLE,
        "WARP_VS" to WARP_VS,
        "GAUNTLET_TITLE" to GAUNTLET_TITLE,
        "TITLE_PRIMARY_CTA" to TITLE_PRIMARY_CTA,
        "TITLE_SECONDARY_CTA" to TITLE_SECONDARY_CTA,
        "MODAL_PRIMARY_CTA" to MODAL_PRIMARY_CTA,
        "HOW_TO_PLAY_CTA" to HOW_TO_PLAY_CTA,
        "ACTION_CTA" to ACTION_CTA,
        "ABOUT_CLOSE_CTA" to ABOUT_CLOSE_CTA,
        "COMPACT_CTA" to COMPACT_CTA,
        "SETTINGS_ACTION_CTA" to SETTINGS_ACTION_CTA,
        "QUICK_PICK_BTN" to QUICK_PICK_BTN,
        "SECONDARY_BTN" to SECONDARY_BTN,
        "DRAFT_SLOT_LABEL" to DRAFT_SLOT_LABEL,
        "DRAFT_PRESET_NAME" to DRAFT_PRESET_NAME,
        "DRAFT_PRESET_POINTS" to DRAFT_PRESET_POINTS,
        "DRAFT_RANDOM_LABEL" to DRAFT_RANDOM_LABEL,
        "DRAFT_BUDGET_LABEL" to DRAFT_BUDGET_LABEL,
        "SPLASH_PRESENTS" to SPLASH_PRESENTS,
        "SPLASH_SKIP" to SPLASH_SKIP,
        "HUD_CLOCK" to HUD_CLOCK,
        "HUD_SHIP_NAME" to HUD_SHIP_NAME,
        "HUD_CREW_AND_BOUT" to HUD_CREW_AND_BOUT,
        "HUD_STATUS" to HUD_STATUS,
        "WARP_SUBTITLE" to WARP_SUBTITLE,
        "SHIP_CARD_NAME" to SHIP_CARD_NAME,
        "SHIP_CARD_COST" to SHIP_CARD_COST,
        "SHIP_CARD_WEAPON" to SHIP_CARD_WEAPON,
        "BODY_PRIMARY" to BODY_PRIMARY,
        "BODY_SECONDARY" to BODY_SECONDARY,
        "BODY_COMPACT" to BODY_COMPACT,
        "CAPTION" to CAPTION,
    )

    fun eqSp(scale: Float): Float = EQ_SP_PER_SCALE * scale
}

/**
 * Zero-allocation pure-Kotlin layout calculators for Orbit Duel HUD and modal screens.
 * Both [OrbitHudAndModals] and JVM layout unit tests call these exact functions so
 * geometry invariants stay locked to production coordinates.
 */
object OrbitUiLayout {
    const val HUD_BAR_HEIGHT = 52f

    // Squad Draft widened geometry (860 x 496 inside 960 x 540 base viewport)
    const val DRAFT_CARD_W = 860f
    const val DRAFT_CARD_H = 496f
    const val DRAFT_CARD_PAD = 12f
    const val DRAFT_BACK_W = 56f
    const val DRAFT_LAUNCH_W = 114f
    const val DRAFT_SLOT_W = 206f
    const val DRAFT_SLOT_GAP = 10f
    const val DRAFT_PRESET_W = 164f
    const val DRAFT_RANDOM_W = 156f
    const val DRAFT_PRESET_GAP = 6f
    const val DRAFT_BTN_H = 48f
    const val DRAFT_PRESET_LINE_OFFSET = 9.5f
    const val DRAFT_BUDGET_BAR_RESERVE = 230f
    const val DRAFT_BUDGET_BAR_H = 10f

    // Shared modal header X close button & Settings icon row metrics
    const val HEADER_CLOSE_SIZE = 48f
    const val HEADER_CLOSE_INSET = 12f
    const val SETTINGS_ICON_CENTER_OFFSET = 24f
    const val SETTINGS_ICON_TEXT_LEFT = 42f

    // Warp Banner geometry (widened to fit longest "VANGUARD  VS  VANGUARD" headline)
    const val WARP_BANNER_W = 436f
    const val WARP_BANNER_H = 60f

    fun layoutShipGrid(x: Float, y: Float, w: Float, h: Float, outCells: Array<HitRect>) {
        val cols = 3
        val rows = 2
        val gap = 10f
        val cw = (w - gap * (cols - 1)) / cols
        val ch = (h - gap * (rows - 1)) / rows
        for (i in 0 until 6) {
            val col = i % cols
            val row = i / cols
            val ry = y + (rows - 1 - row) * (ch + gap)
            outCells[i].set(x + col * (cw + gap), ry, cw, ch)
        }
    }

    fun layoutTopHudBar(
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        outPauseBtn: HitRect,
        outClockPill: HitRect,
        outP1Bar: HitRect,
        outP2Bar: HitRect,
    ) {
        val barY = bottomY + worldH - HUD_BAR_HEIGHT
        val cx = leftX + worldW * 0.5f
        outPauseBtn.set(leftX + worldW - 58f, barY + 2f, 50f, 48f)
        outClockPill.set(cx - 72f, barY + 7f, 144f, 38f)
        val barW = min(220f, worldW * 0.23f)
        val p1BarX = leftX + 16f
        val p2BarX = outPauseBtn.x - 14f - barW
        outP1Bar.set(p1BarX, barY + 6f, barW, 21f)
        outP2Bar.set(p2BarX, barY + 6f, barW, 21f)
    }

    fun layoutWarpBanner(
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        outBanner: HitRect,
    ) {
        val cx = leftX + worldW * 0.5f
        val cy = bottomY + worldH * 0.5f + 20f
        outBanner.set(cx - WARP_BANNER_W * 0.5f, cy - WARP_BANNER_H * 0.5f, WARP_BANNER_W, WARP_BANNER_H)
    }

    fun layoutTitleScreen(
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        outCard: HitRect,
        outBtn1: HitRect,
        outBtn2: HitRect,
        outBtn3: HitRect,
        outBtn4: HitRect,
        outBtn5: HitRect,
    ) {
        val cx = leftX + worldW * 0.5f
        val cy = bottomY + worldH * 0.5f
        outCard.set(cx - 220f, cy - 228f, 440f, 456f)
        val bx = outCard.x + 28f
        val bw = outCard.w - 56f
        outBtn1.set(bx, outCard.y + 266f, bw, 52f)
        outBtn2.set(bx, outCard.y + 204f, bw, 52f)
        outBtn3.set(bx, outCard.y + 142f, bw, 52f)
        val halfW = (bw - 12f) * 0.5f
        outBtn4.set(bx, outCard.y + 78f, halfW, 50f)
        outBtn5.set(bx + halfW + 12f, outCard.y + 78f, halfW, 50f)
    }

    fun layoutQuickSelect(
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        outCard: HitRect,
        outBack: HitRect,
        outPickToggle: HitRect,
        outRandomDice: HitRect,
        outAiTier: HitRect,
        outFight: HitRect,
        outShipCells: Array<HitRect>,
    ) {
        val cx = leftX + worldW * 0.5f
        val cy = bottomY + worldH * 0.5f
        outCard.set(cx - 350f, cy - 246f, 700f, 492f)
        val topBtnY = outCard.y + outCard.h - 60f
        outBack.set(outCard.x + 16f, topBtnY, 56f, 48f)
        outPickToggle.set(outCard.x + 84f, topBtnY, 212f, 48f)
        outRandomDice.set(outCard.x + 308f, topBtnY, 60f, 48f)
        outAiTier.set(outCard.x + 380f, topBtnY, 168f, 48f)
        outFight.set(outCard.x + 560f, topBtnY, 124f, 48f)
        layoutShipGrid(outCard.x + 18f, outCard.y + 18f, outCard.w - 36f, outCard.h - 134f, outShipCells)
    }

    fun layoutSquadDraft(
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        outCard: HitRect,
        outBack: HitRect,
        outLaunch: HitRect,
        outSlotBtns: Array<HitRect>,
        outPresetBtns: Array<HitRect>,
        outBudgetBar: HitRect,
        outShipCells: Array<HitRect>,
    ) {
        val cx = leftX + worldW * 0.5f
        val cy = bottomY + worldH * 0.5f
        outCard.set(cx - DRAFT_CARD_W * 0.5f, cy - DRAFT_CARD_H * 0.5f, DRAFT_CARD_W, DRAFT_CARD_H)

        val topRowY = outCard.y + outCard.h - 58f
        outBack.set(outCard.x + DRAFT_CARD_PAD, topRowY, DRAFT_BACK_W, DRAFT_BTN_H)
        outLaunch.set(outCard.right - DRAFT_CARD_PAD - DRAFT_LAUNCH_W, topRowY, DRAFT_LAUNCH_W, DRAFT_BTN_H)

        val slotStartX = outBack.right + 12f
        for (i in 0 until 3) {
            outSlotBtns[i].set(slotStartX + i * (DRAFT_SLOT_W + DRAFT_SLOT_GAP), topRowY, DRAFT_SLOT_W, DRAFT_BTN_H)
        }

        val presetY = outCard.y + outCard.h - 114f
        var px = outCard.x + DRAFT_CARD_PAD
        for (i in 0 until 4) {
            outPresetBtns[i].set(px, presetY, DRAFT_PRESET_W, DRAFT_BTN_H)
            px += DRAFT_PRESET_W + DRAFT_PRESET_GAP
        }
        outPresetBtns[4].set(px, presetY, DRAFT_RANDOM_W, DRAFT_BTN_H)

        outBudgetBar.set(
            outCard.x + DRAFT_CARD_PAD,
            presetY - 19f,
            outCard.w - DRAFT_BUDGET_BAR_RESERVE,
            DRAFT_BUDGET_BAR_H,
        )

        layoutShipGrid(
            outCard.x + DRAFT_CARD_PAD,
            outCard.y + DRAFT_CARD_PAD,
            outCard.w - DRAFT_CARD_PAD * 2f,
            outCard.h - 156f,
            outShipCells,
        )
    }

    fun layoutGauntletSelect(
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        outCard: HitRect,
        outBack: HitRect,
        outStart: HitRect,
        outShipCells: Array<HitRect>,
    ) {
        val cx = leftX + worldW * 0.5f
        val cy = bottomY + worldH * 0.5f
        outCard.set(cx - 350f, cy - 246f, 700f, 492f)
        outBack.set(outCard.x + 16f, outCard.y + outCard.h - 60f, 56f, 48f)
        outStart.set(outCard.x + outCard.w - 166f, outCard.y + outCard.h - 60f, 150f, 48f)
        layoutShipGrid(outCard.x + 18f, outCard.y + 18f, outCard.w - 36f, outCard.h - 134f, outShipCells)
    }

    fun layoutShipDeploy(
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        outCard: HitRect,
        outSlotBtns: Array<HitRect>,
    ) {
        val cx = leftX + worldW * 0.5f
        val cy = bottomY + worldH * 0.5f
        outCard.set(cx - 280f, cy - 150f, 560f, 300f)
        val slotW = 160f
        val startX = cx - (slotW * 3 + 24f) * 0.5f
        for (i in 0 until 3) {
            outSlotBtns[i].set(startX + i * (slotW + 12f), outCard.y + 38f, slotW, 160f)
        }
    }

    fun layoutPauseModal(
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        outCard: HitRect,
        outBtn1: HitRect,
        outBtn2: HitRect,
        outBtn3: HitRect,
        outBtn4: HitRect,
    ) {
        val cx = leftX + worldW * 0.5f
        val cy = bottomY + worldH * 0.5f
        outCard.set(cx - 200f, cy - 172f, 400f, 344f)
        val bx = outCard.x + 28f
        val bw = outCard.w - 56f
        outBtn1.set(bx, outCard.y + 216f, bw, 50f)
        outBtn2.set(bx, outCard.y + 154f, bw, 50f)
        outBtn3.set(bx, outCard.y + 92f, bw, 50f)
        outBtn4.set(bx, outCard.y + 30f, bw, 50f)
    }

    fun layoutMatchOverModal(
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        isQuickDuel: Boolean,
        outCard: HitRect,
        outBtn1: HitRect,
        outBtn2: HitRect,
        outBtn3: HitRect,
    ) {
        val cx = leftX + worldW * 0.5f
        val cy = bottomY + worldH * 0.5f
        outCard.set(cx - 220f, cy - 176f, 440f, 352f)
        val bx = outCard.x + 28f
        val bw = outCard.w - 56f
        outBtn1.set(bx, outCard.y + 156f, bw, 52f)
        if (isQuickDuel) {
            outBtn2.set(bx, outCard.y + 92f, bw, 50f)
            outBtn3.set(bx, outCard.y + 30f, bw, 50f)
        } else {
            outBtn2.set(0f, 0f, 0f, 0f)
            outBtn3.set(bx, outCard.y + 92f, bw, 50f)
        }
    }

    fun layoutHowToPlayModal(
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        outCard: HitRect,
        outDoneBtn: HitRect,
        outHeaderCloseBtn: HitRect? = null,
    ) {
        val cx = leftX + worldW * 0.5f
        val cy = bottomY + worldH * 0.5f
        outCard.set(cx - 320f, cy - 216f, 640f, 432f)
        outDoneBtn.set(cx - 100f, outCard.y + 22f, 200f, 50f)
        outHeaderCloseBtn?.set(
            outCard.right - HEADER_CLOSE_INSET - HEADER_CLOSE_SIZE,
            outCard.top - HEADER_CLOSE_INSET - HEADER_CLOSE_SIZE,
            HEADER_CLOSE_SIZE,
            HEADER_CLOSE_SIZE,
        )
    }

    fun layoutSettingsModal(
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        outCard: HitRect,
        outDoneBtn: HitRect,
        outSettingBtns: Array<HitRect>,
    ) {
        val cx = leftX + worldW * 0.5f
        val cy = bottomY + worldH * 0.5f
        outCard.set(cx - 330f, cy - 238f, 660f, 476f)
        outDoneBtn.set(
            outCard.right - HEADER_CLOSE_INSET - HEADER_CLOSE_SIZE,
            outCard.top - HEADER_CLOSE_INSET - HEADER_CLOSE_SIZE,
            HEADER_CLOSE_SIZE,
            HEADER_CLOSE_SIZE,
        )

        val colW = 304f
        val leftColX = outCard.x + 18f
        val rightColX = outCard.x + 338f

        outSettingBtns[0].set(leftColX, outCard.y + 320f, colW, 50f)
        outSettingBtns[1].set(leftColX, outCard.y + 260f, colW, 50f)
        outSettingBtns[2].set(leftColX, outCard.y + 200f, colW, 50f)
        outSettingBtns[7].set(leftColX, outCard.y + 92f, colW, 50f)
        outSettingBtns[8].set(leftColX, outCard.y + 32f, colW, 50f)

        outSettingBtns[3].set(rightColX, outCard.y + 320f, colW, 50f)
        outSettingBtns[4].set(rightColX, outCard.y + 260f, colW, 50f)
        outSettingBtns[5].set(rightColX, outCard.y + 152f, colW, 50f)
        outSettingBtns[6].set(rightColX, outCard.y + 92f, colW, 50f)
    }

    fun layoutResetConfirmModal(
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        outCard: HitRect,
        outCancelBtn: HitRect,
        outConfirmBtn: HitRect,
    ) {
        val cx = leftX + worldW * 0.5f
        val cy = bottomY + worldH * 0.5f
        outCard.set(cx - 210f, cy - 115f, 420f, 230f)
        outCancelBtn.set(outCard.x + 24f, outCard.y + 28f, 178f, 52f)
        outConfirmBtn.set(outCard.x + outCard.w - 202f, outCard.y + 28f, 178f, 52f)
    }

    fun layoutAboutModal(
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        outCard: HitRect,
        outTrustPill: HitRect,
        outPrivacyBtn: HitRect,
        outRateBtn: HitRect,
        outCloseBtn: HitRect,
        outHeaderCloseBtn: HitRect? = null,
    ) {
        val cx = leftX + worldW * 0.5f
        val cy = bottomY + worldH * 0.5f
        outCard.set(cx - 246f, cy - 224f, 492f, 448f)
        val bx = outCard.x + 28f
        val bw = outCard.w - 56f
        val halfW = (bw - 12f) * 0.5f
        outTrustPill.set(cx - 202f, outCard.y + 206f, 404f, 34f)
        outPrivacyBtn.set(bx, outCard.y + 92f, halfW, 48f)
        outRateBtn.set(bx + halfW + 12f, outCard.y + 92f, halfW, 48f)
        outCloseBtn.set(bx, outCard.y + 28f, bw, 50f)
        outHeaderCloseBtn?.set(
            outCard.right - HEADER_CLOSE_INSET - HEADER_CLOSE_SIZE,
            outCard.top - HEADER_CLOSE_INSET - HEADER_CLOSE_SIZE,
            HEADER_CLOSE_SIZE,
            HEADER_CLOSE_SIZE,
        )
    }
}
