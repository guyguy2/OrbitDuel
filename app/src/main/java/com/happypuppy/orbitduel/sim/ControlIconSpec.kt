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
}

enum class PadVisualState {
    READY,
    CHARGING,
    PRESSED,
    BLOCKED,
}

object ControlIconSpec {
    const val MIN_TOUCH_TARGET_UNITS = 48f
    const val READY_THRESHOLD = 0.999f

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
