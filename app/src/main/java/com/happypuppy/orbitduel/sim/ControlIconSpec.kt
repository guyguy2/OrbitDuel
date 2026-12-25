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
)

object ControlIconSpec {
    const val MIN_TOUCH_TARGET_UNITS = 48f
    const val MIN_GAP_UNITS = 8f
    const val READY_THRESHOLD = 0.999f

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
