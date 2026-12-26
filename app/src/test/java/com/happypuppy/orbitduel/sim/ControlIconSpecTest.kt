package com.happypuppy.orbitduel.sim

import kotlin.math.hypot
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
    fun touchTargetsMeetMinimum48UnitAndPhysical48DpRequirements() {
        // Twin-Thumb pads (from shared production constants)
        assertTrue(ControlIconSpec.meetsPhysicalMinTouchTarget(ControlIconSpec.diameterFromRadius(ControlIconSpec.STICK_OUTER_RADIUS)))
        assertTrue(ControlIconSpec.meetsPhysicalMinTouchTarget(ControlIconSpec.diameterFromRadius(ControlIconSpec.TWIN_FIRE_RADIUS + ControlIconSpec.TWIN_HIT_PAD)))
        assertTrue(ControlIconSpec.meetsPhysicalMinTouchTarget(ControlIconSpec.diameterFromRadius(ControlIconSpec.TWIN_SPECIAL_RADIUS + ControlIconSpec.TWIN_HIT_PAD)))
        // Classic pads (from shared production constants)
        assertTrue(ControlIconSpec.meetsPhysicalMinTouchTarget(ControlIconSpec.CLASSIC_ROT_W, ControlIconSpec.CLASSIC_ROT_H))
        assertTrue(ControlIconSpec.meetsPhysicalMinTouchTarget(ControlIconSpec.diameterFromRadius(ControlIconSpec.CLASSIC_THRUST_RADIUS + ControlIconSpec.CLASSIC_HIT_PAD)))
        assertTrue(ControlIconSpec.meetsPhysicalMinTouchTarget(ControlIconSpec.diameterFromRadius(ControlIconSpec.CLASSIC_FIRE_RADIUS + ControlIconSpec.CLASSIC_HIT_PAD)))
        assertTrue(ControlIconSpec.meetsPhysicalMinTouchTarget(ControlIconSpec.diameterFromRadius(ControlIconSpec.CLASSIC_SPECIAL_RADIUS + ControlIconSpec.CLASSIC_HIT_PAD)))
        // HUD/Modal expanded hit targets (>= 64 u = 48.7 dp on Pixel 10 411dp landscape height)
        assertTrue(
            "64u hit target must meet >= 48dp at 411dp landscape height",
            ControlIconSpec.meetsPhysicalMinTouchTarget(ControlIconSpec.MIN_HIT_TARGET_UNITS),
        )
        assertFalse(
            "48u virtual target alone is < 48dp on 411dp landscape phone",
            ControlIconSpec.meetsPhysicalMinTouchTarget(48f),
        )

        assertFalse(ControlIconSpec.meetsMinTouchTarget(47.9f, 48f))
        assertFalse(ControlIconSpec.meetsMinTouchTarget(48f, 47.9f))
    }

    @Test
    fun classicAndTwinThumbHitZonesDoNotOverlapAndRespectSafeAreaInsets() {
        val configs = listOf(
            floatArrayOf(0f, 0f, 960f, 0f, 0f, 0f),
            floatArrayOf(-120f, 0f, 1200f, 64f, 36f, 32f),
            floatArrayOf(-120f, 0f, 1200f, 36f, 64f, 44f),
            floatArrayOf(0f, 0f, 960f, 56f, 56f, 40f),
        )
        val layout = SideWingControlLayout()
        for (cfg in configs) {
            val lx = cfg[0]
            val by = cfg[1]
            val ww = cfg[2]
            val sl = cfg[3]
            val sr = cfg[4]
            val sb = cfg[5]
            ControlIconSpec.computeSideWingLayout(lx, by, ww, sl, sr, sb, layout)

            val safeMinX = lx + sl
            val safeMaxX = lx + ww - sr
            val safeMinY = by + sb

            // 1. Classic Buttons right-side circular hit zones must be pairwise non-overlapping
            val thrustHitR = ControlIconSpec.CLASSIC_THRUST_RADIUS + ControlIconSpec.CLASSIC_HIT_PAD
            val fireHitR = ControlIconSpec.CLASSIC_FIRE_RADIUS + ControlIconSpec.CLASSIC_HIT_PAD
            val specialHitR = ControlIconSpec.CLASSIC_SPECIAL_RADIUS + ControlIconSpec.CLASSIC_HIT_PAD

            val distThrustFire = hypot(
                (layout.classicThrustX - layout.classicFireX).toDouble(),
                (layout.classicThrustY - layout.classicFireY).toDouble(),
            ).toFloat()
            val distFireSpecial = hypot(
                (layout.classicFireX - layout.classicSpecialX).toDouble(),
                (layout.classicFireY - layout.classicSpecialY).toDouble(),
            ).toFloat()
            val distThrustSpecial = hypot(
                (layout.classicThrustX - layout.classicSpecialX).toDouble(),
                (layout.classicThrustY - layout.classicSpecialY).toDouble(),
            ).toFloat()

            assertTrue(
                "Classic Thrust/Fire hit circles overlap: dist=$distThrustFire <= sum=${thrustHitR + fireHitR}",
                distThrustFire > thrustHitR + fireHitR,
            )
            assertTrue(
                "Classic Fire/Special hit circles overlap: dist=$distFireSpecial <= sum=${fireHitR + specialHitR}",
                distFireSpecial > fireHitR + specialHitR,
            )
            assertTrue(
                "Classic Thrust/Special hit circles overlap: dist=$distThrustSpecial <= sum=${thrustHitR + specialHitR}",
                distThrustSpecial > thrustHitR + specialHitR,
            )

            // 2. Twin-Thumb right-side circular hit zones must not overlap
            val twinFireHitR = ControlIconSpec.TWIN_FIRE_RADIUS + ControlIconSpec.TWIN_HIT_PAD
            val twinSpecialHitR = ControlIconSpec.TWIN_SPECIAL_RADIUS + ControlIconSpec.TWIN_HIT_PAD
            val distTwin = hypot(
                (layout.twinFireX - layout.twinSpecialX).toDouble(),
                (layout.twinFireY - layout.twinSpecialY).toDouble(),
            ).toFloat()
            assertTrue(
                "Twin-Thumb Fire/Special hit circles overlap: dist=$distTwin <= sum=${twinFireHitR + twinSpecialHitR}",
                distTwin > twinFireHitR + twinSpecialHitR,
            )

            // 3. All side-wing controls stay clear of display cutout and gesture safe areas
            assertTrue("rotLeft left must clear safeLeft", layout.rotLeftX >= safeMinX)
            assertTrue("rotLeft bottom must clear safeBottom", layout.rotLeftY >= safeMinY)
            assertTrue("rotRight must clear rotLeft", layout.rotRightX >= layout.rotLeftX + ControlIconSpec.CLASSIC_ROT_W + ControlIconSpec.MIN_GAP_UNITS)
            assertTrue("stick visual left must clear safeLeft", layout.stickRestX - ControlIconSpec.STICK_OUTER_RADIUS >= safeMinX)
            assertTrue("classicSpecial hit right must clear safeRight", layout.classicSpecialX + specialHitR <= safeMaxX)
            assertTrue("twinSpecial hit right must clear safeRight", layout.twinSpecialX + twinSpecialHitR <= safeMaxX)
            assertTrue("classicThrust hit bottom must clear safeBottom", layout.classicThrustY - thrustHitR >= safeMinY)
            assertTrue("twinFire hit bottom must clear safeBottom", layout.twinFireY - twinFireHitR >= safeMinY)
            assertTrue(
                "Right wing must stay well clear of left wing",
                layout.classicThrustX - thrustHitR > layout.rotRightX + ControlIconSpec.CLASSIC_ROT_W + 40f,
            )
        }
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
            assertTrue(
                "${entry.id} hit size ${entry.minHitWidth}x${entry.minHitHeight} must meet >= 48dp on Pixel 10",
                ControlIconSpec.meetsPhysicalMinTouchTarget(entry.minHitWidth, entry.minHitHeight),
            )
        }
    }
}
