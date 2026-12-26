package com.happypuppy.orbitduel.sim

/**
 * Pure Kotlin icon glyphs and visual-state resolution for touch controls and HUD chrome.
 * Kept free of android.* and com.badlogic.gdx.* imports for deterministic JVM unit tests.
 */
enum class ControlGlyph {
    ROTATE_LEFT,
    ROTATE_RIGHT,
    THRUST,
    FIRE,
    SPECIAL,
    SPECIAL_LOW_CREW,
    PAUSE,
    BACK,
    RANDOM_DICE,
    SPEAKER,
    SPEAKER_MUTED,
    MUSIC_NOTE,
    MUSIC_MUTED,
    HAPTICS,
    HAPTICS_MUTED,
    SETTINGS_GEAR,
    HELP,
    INFO,
    RESTART,
    HOME,
    CLOSE,
}

enum class PadVisualState {
    READY,
    CHARGING,
    PRESSED,
    BLOCKED,
}

enum class UiControlTier {
    ICON_ONLY,
    ICON_AND_LABEL,
}

data class OrbitIconControlEntry(
    val id: String,
    val contentDescription: String,
    val glyph: ControlGlyph,
    val tier: UiControlTier,
    val minWidth: Float = ControlIconSpec.MIN_TOUCH_TARGET_UNITS,
    val minHeight: Float = ControlIconSpec.MIN_TOUCH_TARGET_UNITS,
    val minHitWidth: Float = ControlIconSpec.MIN_HIT_TARGET_UNITS,
    val minHitHeight: Float = ControlIconSpec.MIN_HIT_TARGET_UNITS,
)

/**
 * Reusable pure-Kotlin layout holder for side-wing Twin-Thumb and Classic touch controls.
 * Shared directly by OrbitInputController and JVM geometry tests so hit zones never drift.
 */
class SideWingControlLayout {
    var usableLeft: Float = 0f
    var usableRight: Float = 960f
    var usableBottom: Float = 0f

    var stickRestX: Float = 104f
    var stickRestY: Float = 108f
    var twinFireX: Float = 812f
    var twinFireY: Float = 92f
    var twinSpecialX: Float = 900f
    var twinSpecialY: Float = 162f

    var rotLeftX: Float = 20f
    var rotLeftY: Float = 46f
    var rotRightX: Float = 100f
    var rotRightY: Float = 46f
    var classicThrustX: Float = 748f
    var classicThrustY: Float = 78f
    var classicFireX: Float = 844f
    var classicFireY: Float = 90f
    var classicSpecialX: Float = 906f
    var classicSpecialY: Float = 168f
}

object ControlIconSpec {
    const val MIN_TOUCH_TARGET_UNITS = 48f
    const val MIN_HIT_TARGET_UNITS = 64f
    const val MIN_PHYSICAL_TOUCH_DP = 48f
    const val REFERENCE_PHONE_HEIGHT_DP = 411f
    const val VIEWPORT_BASE_HEIGHT = 540f
    const val MIN_GAP_UNITS = 8f
    const val READY_THRESHOLD = 0.999f

    // Shared side-wing geometry constants (ExtendViewport Y-up units)
    const val STICK_OUTER_RADIUS = 64f
    const val STICK_KNOB_RADIUS = 24f
    const val STICK_DEADZONE = 0.12f
    const val STICK_REST_LEFT_OFFSET = 104f
    const val STICK_REST_BOTTOM_OFFSET = 108f

    const val TWIN_FIRE_RADIUS = 40f
    const val TWIN_SPECIAL_RADIUS = 36f
    const val TWIN_HIT_PAD = 10f
    const val TWIN_FIRE_RIGHT_OFFSET = 148f
    const val TWIN_FIRE_BOTTOM_OFFSET = 92f
    const val TWIN_SPECIAL_RIGHT_OFFSET = 60f
    const val TWIN_SPECIAL_BOTTOM_OFFSET = 162f

    const val CLASSIC_ROT_W = 68f
    const val CLASSIC_ROT_H = 64f
    const val CLASSIC_ROT_LEFT_OFFSET = 20f
    const val CLASSIC_ROT_GAP = 12f
    const val CLASSIC_ROT_BOTTOM_OFFSET = 46f

    const val CLASSIC_THRUST_RADIUS = 34f
    const val CLASSIC_FIRE_RADIUS = 36f
    const val CLASSIC_SPECIAL_RADIUS = 34f
    const val CLASSIC_HIT_PAD = 8f
    const val CLASSIC_THRUST_RIGHT_OFFSET = 212f
    const val CLASSIC_THRUST_BOTTOM_OFFSET = 78f
    const val CLASSIC_FIRE_RIGHT_OFFSET = 116f
    const val CLASSIC_FIRE_BOTTOM_OFFSET = 90f
    const val CLASSIC_SPECIAL_RIGHT_OFFSET = 54f
    const val CLASSIC_SPECIAL_BOTTOM_OFFSET = 168f

    val UI_CONTROL_REGISTRY: List<OrbitIconControlEntry> = listOf(
        OrbitIconControlEntry("hud_pause", "Pause match", ControlGlyph.PAUSE, UiControlTier.ICON_ONLY, 50f, 48f),
        OrbitIconControlEntry("title_how_to_play", "How to play", ControlGlyph.HELP, UiControlTier.ICON_AND_LABEL),
        OrbitIconControlEntry("title_settings", "Open settings", ControlGlyph.SETTINGS_GEAR, UiControlTier.ICON_AND_LABEL),
        OrbitIconControlEntry("quick_back", "Back to title", ControlGlyph.BACK, UiControlTier.ICON_ONLY, 56f, 48f),
        OrbitIconControlEntry("quick_random_dice", "Toggle random ship", ControlGlyph.RANDOM_DICE, UiControlTier.ICON_ONLY, 60f, 48f),
        OrbitIconControlEntry("draft_back", "Back to title", ControlGlyph.BACK, UiControlTier.ICON_ONLY, 56f, 48f),
        OrbitIconControlEntry("draft_random_3v3", "Random 3v3 squad", ControlGlyph.RANDOM_DICE, UiControlTier.ICON_AND_LABEL),
        OrbitIconControlEntry("gauntlet_back", "Back to title", ControlGlyph.BACK, UiControlTier.ICON_ONLY, 56f, 48f),
        OrbitIconControlEntry("pause_restart", "Restart match", ControlGlyph.RESTART, UiControlTier.ICON_AND_LABEL),
        OrbitIconControlEntry("pause_settings", "Open settings", ControlGlyph.SETTINGS_GEAR, UiControlTier.ICON_AND_LABEL),
        OrbitIconControlEntry("pause_main_menu", "Main menu", ControlGlyph.HOME, UiControlTier.ICON_AND_LABEL),
        OrbitIconControlEntry("match_over_main_menu", "Main menu", ControlGlyph.HOME, UiControlTier.ICON_AND_LABEL),
        OrbitIconControlEntry("settings_close_x", "Close settings", ControlGlyph.CLOSE, UiControlTier.ICON_ONLY, 48f, 48f),
        OrbitIconControlEntry("settings_sfx", "Toggle sound effects", ControlGlyph.SPEAKER, UiControlTier.ICON_AND_LABEL),
        OrbitIconControlEntry("settings_music", "Toggle music", ControlGlyph.MUSIC_NOTE, UiControlTier.ICON_AND_LABEL),
        OrbitIconControlEntry("settings_haptics", "Toggle haptics", ControlGlyph.HAPTICS, UiControlTier.ICON_AND_LABEL),
        OrbitIconControlEntry("settings_about", "About Orbit Duel", ControlGlyph.INFO, UiControlTier.ICON_AND_LABEL),
        OrbitIconControlEntry("how_to_play_close_x", "Close how to play", ControlGlyph.CLOSE, UiControlTier.ICON_ONLY, 48f, 48f),
        OrbitIconControlEntry("about_close_x", "Close about", ControlGlyph.CLOSE, UiControlTier.ICON_ONLY, 48f, 48f),
    )

    fun computeSideWingLayout(
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        safeLeft: Float = 0f,
        safeRight: Float = 0f,
        safeBottom: Float = 0f,
        out: SideWingControlLayout = SideWingControlLayout(),
    ): SideWingControlLayout {
        val sl = safeLeft.coerceAtLeast(0f)
        val sr = safeRight.coerceAtLeast(0f)
        val sb = safeBottom.coerceAtLeast(0f)
        val usableLeft = leftX + sl
        val usableRight = leftX + worldW - sr
        val usableBottom = bottomY + sb
        // Lift controls only beyond built-in bottom clearance so every hit circle stays above safeBottom
        val bottomLift = (sb - 24f).coerceAtLeast(0f)

        out.usableLeft = usableLeft
        out.usableRight = usableRight
        out.usableBottom = usableBottom

        out.stickRestX = usableLeft + STICK_REST_LEFT_OFFSET
        out.stickRestY = bottomY + STICK_REST_BOTTOM_OFFSET + bottomLift
        out.twinFireX = usableRight - TWIN_FIRE_RIGHT_OFFSET
        out.twinFireY = bottomY + TWIN_FIRE_BOTTOM_OFFSET + bottomLift
        out.twinSpecialX = usableRight - TWIN_SPECIAL_RIGHT_OFFSET
        out.twinSpecialY = bottomY + TWIN_SPECIAL_BOTTOM_OFFSET + bottomLift

        out.rotLeftX = usableLeft + CLASSIC_ROT_LEFT_OFFSET
        out.rotLeftY = bottomY + CLASSIC_ROT_BOTTOM_OFFSET + bottomLift
        out.rotRightX = out.rotLeftX + CLASSIC_ROT_W + CLASSIC_ROT_GAP
        out.rotRightY = out.rotLeftY
        out.classicThrustX = usableRight - CLASSIC_THRUST_RIGHT_OFFSET
        out.classicThrustY = bottomY + CLASSIC_THRUST_BOTTOM_OFFSET + bottomLift
        out.classicFireX = usableRight - CLASSIC_FIRE_RIGHT_OFFSET
        out.classicFireY = bottomY + CLASSIC_FIRE_BOTTOM_OFFSET + bottomLift
        out.classicSpecialX = usableRight - CLASSIC_SPECIAL_RIGHT_OFFSET
        out.classicSpecialY = bottomY + CLASSIC_SPECIAL_BOTTOM_OFFSET + bottomLift
        return out
    }

    fun physicalDpAtHeight(
        units: Float,
        screenHeightDp: Float = REFERENCE_PHONE_HEIGHT_DP,
    ): Float = units * (screenHeightDp / VIEWPORT_BASE_HEIGHT)

    fun requiredUnitsForPhysicalDp(
        dp: Float = MIN_PHYSICAL_TOUCH_DP,
        screenHeightDp: Float = REFERENCE_PHONE_HEIGHT_DP,
    ): Float = if (screenHeightDp > 0f) dp * (VIEWPORT_BASE_HEIGHT / screenHeightDp) else MIN_HIT_TARGET_UNITS

    fun meetsPhysicalMinTouchTarget(
        widthOrDiameterUnits: Float,
        heightOrDiameterUnits: Float = widthOrDiameterUnits,
        screenHeightDp: Float = REFERENCE_PHONE_HEIGHT_DP,
    ): Boolean =
        physicalDpAtHeight(widthOrDiameterUnits, screenHeightDp) >= MIN_PHYSICAL_TOUCH_DP &&
            physicalDpAtHeight(heightOrDiameterUnits, screenHeightDp) >= MIN_PHYSICAL_TOUCH_DP

    fun resolvePadVisualState(
        fillRatio: Float,
        pressed: Boolean,
        blocked: Boolean,
    ): PadVisualState = when {
        blocked -> PadVisualState.BLOCKED
        pressed -> PadVisualState.PRESSED
        fillRatio >= READY_THRESHOLD -> PadVisualState.READY
        else -> PadVisualState.CHARGING
    }

    fun resolveSpecialGlyph(blocked: Boolean): ControlGlyph =
        if (blocked) ControlGlyph.SPECIAL_LOW_CREW else ControlGlyph.SPECIAL

    fun resolveSpeakerGlyph(enabled: Boolean): ControlGlyph =
        if (enabled) ControlGlyph.SPEAKER else ControlGlyph.SPEAKER_MUTED

    fun resolveMusicGlyph(enabled: Boolean): ControlGlyph =
        if (enabled) ControlGlyph.MUSIC_NOTE else ControlGlyph.MUSIC_MUTED

    fun resolveHapticsGlyph(enabled: Boolean): ControlGlyph =
        if (enabled) ControlGlyph.HAPTICS else ControlGlyph.HAPTICS_MUTED

    fun resolvePadAlpha(state: PadVisualState): Float = when (state) {
        PadVisualState.PRESSED -> 0.72f
        PadVisualState.READY -> 0.52f
        PadVisualState.BLOCKED -> 0.44f
        PadVisualState.CHARGING -> 0.36f
    }

    fun resolveIconAlpha(state: PadVisualState): Float = when (state) {
        PadVisualState.PRESSED -> 1.00f
        PadVisualState.READY -> 0.96f
        PadVisualState.BLOCKED -> 0.95f
        PadVisualState.CHARGING -> 0.58f
    }

    fun diameterFromRadius(radius: Float): Float = radius * 2f

    fun meetsMinTouchTarget(widthOrDiameter: Float, heightOrDiameter: Float = widthOrDiameter): Boolean =
        widthOrDiameter >= MIN_TOUCH_TARGET_UNITS && heightOrDiameter >= MIN_TOUCH_TARGET_UNITS
}
