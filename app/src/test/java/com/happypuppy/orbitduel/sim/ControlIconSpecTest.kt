package com.happypuppy.orbitduel.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ControlIconSpecTest {
    @Test
    fun resolvePadVisualStatePrioritizesBlockedOverPressedAndReady() {
        assertEquals(
            PadVisualState.BLOCKED,
            ControlIconSpec.resolvePadVisualState(fillRatio = 1f, pressed = true, blocked = true),
        )
        assertEquals(
            PadVisualState.BLOCKED,
            ControlIconSpec.resolvePadVisualState(fillRatio = 0.2f, pressed = false, blocked = true),
        )
    }

    @Test
    fun resolvePadVisualStateHandlesPressedReadyAndCharging() {
        assertEquals(
            PadVisualState.PRESSED,
            ControlIconSpec.resolvePadVisualState(fillRatio = 0.4f, pressed = true, blocked = false),
        )
        assertEquals(
            PadVisualState.READY,
            ControlIconSpec.resolvePadVisualState(fillRatio = 1f, pressed = false, blocked = false),
        )
        assertEquals(
            PadVisualState.READY,
            ControlIconSpec.resolvePadVisualState(fillRatio = 0.9995f, pressed = false, blocked = false),
        )
        assertEquals(
            PadVisualState.CHARGING,
            ControlIconSpec.resolvePadVisualState(fillRatio = 0.5f, pressed = false, blocked = false),
        )
        assertEquals(
            PadVisualState.CHARGING,
            ControlIconSpec.resolvePadVisualState(fillRatio = 0f, pressed = false, blocked = false),
        )
    }

    @Test
    fun resolveSpecialGlyphSwitchesToLowCrewWarningWhenBlocked() {
        assertEquals(ControlGlyph.SPECIAL, ControlIconSpec.resolveSpecialGlyph(blocked = false))
        assertEquals(ControlGlyph.SPECIAL_LOW_CREW, ControlIconSpec.resolveSpecialGlyph(blocked = true))
    }

    @Test
    fun alphaLevelsDistinguishPressedReadyBlockedAndCharging() {
        val pressed = ControlIconSpec.resolvePadAlpha(PadVisualState.PRESSED)
        val ready = ControlIconSpec.resolvePadAlpha(PadVisualState.READY)
        val blocked = ControlIconSpec.resolvePadAlpha(PadVisualState.BLOCKED)
        val charging = ControlIconSpec.resolvePadAlpha(PadVisualState.CHARGING)

        assertTrue("Pressed pad must be more opaque than ready", pressed > ready)
        assertTrue("Ready pad must be more opaque than charging", ready > charging)
        assertTrue("Blocked pad must remain distinct from charging", blocked > charging)

        val iconPressed = ControlIconSpec.resolveIconAlpha(PadVisualState.PRESSED)
        val iconReady = ControlIconSpec.resolveIconAlpha(PadVisualState.READY)
        val iconCharging = ControlIconSpec.resolveIconAlpha(PadVisualState.CHARGING)
        assertTrue("Pressed icon must be brightest", iconPressed >= iconReady)
        assertTrue("Ready icon must be brighter than charging icon", iconReady > iconCharging)
    }

    @Test
    fun touchTargetsMeetMinimum48UnitRequirement() {
        // Twin-Thumb pads
        assertTrue(ControlIconSpec.meetsMinTouchTarget(ControlIconSpec.diameterFromRadius(64f)))
        assertTrue(ControlIconSpec.meetsMinTouchTarget(ControlIconSpec.diameterFromRadius(40f)))
        assertTrue(ControlIconSpec.meetsMinTouchTarget(ControlIconSpec.diameterFromRadius(36f)))
        // Classic pads
        assertTrue(ControlIconSpec.meetsMinTouchTarget(68f, 64f))
        assertTrue(ControlIconSpec.meetsMinTouchTarget(ControlIconSpec.diameterFromRadius(34f)))
        // Top HUD pause & header icon buttons
        assertTrue(ControlIconSpec.meetsMinTouchTarget(50f, 48f))
        assertTrue(ControlIconSpec.meetsMinTouchTarget(56f, 48f))
        assertTrue(ControlIconSpec.meetsMinTouchTarget(60f, 48f))

        assertFalse(ControlIconSpec.meetsMinTouchTarget(47.9f, 48f))
        assertFalse(ControlIconSpec.meetsMinTouchTarget(48f, 47.9f))
    }

    @Test
    fun audioAndHapticsGlyphResolversSwitchToMutedVariants() {
        assertEquals(ControlGlyph.SPEAKER, ControlIconSpec.resolveSpeakerGlyph(enabled = true))
        assertEquals(ControlGlyph.SPEAKER_MUTED, ControlIconSpec.resolveSpeakerGlyph(enabled = false))
        assertEquals(ControlGlyph.MUSIC_NOTE, ControlIconSpec.resolveMusicGlyph(enabled = true))
        assertEquals(ControlGlyph.MUSIC_MUTED, ControlIconSpec.resolveMusicGlyph(enabled = false))
        assertEquals(ControlGlyph.HAPTICS, ControlIconSpec.resolveHapticsGlyph(enabled = true))
        assertEquals(ControlGlyph.HAPTICS_MUTED, ControlIconSpec.resolveHapticsGlyph(enabled = false))
    }

    @Test
    fun uiControlRegistryHasUniqueIdsContentDescriptionsAnd48UnitMinimums() {
        val registry = ControlIconSpec.UI_CONTROL_REGISTRY
        val ids = registry.map { it.id }
        assertEquals("Registry IDs must be unique", ids.size, ids.toSet().size)
        assertTrue("Registry must include modal close X and settings audio icons", registry.size >= 19)

        for (entry in registry) {
            assertTrue("${entry.id} contentDescription must be non-blank", entry.contentDescription.isNotBlank())
            assertTrue(
                "${entry.id} min size ${entry.minWidth}x${entry.minHeight} must be >= 48",
                ControlIconSpec.meetsMinTouchTarget(entry.minWidth, entry.minHeight),
            )
        }
    }
}
