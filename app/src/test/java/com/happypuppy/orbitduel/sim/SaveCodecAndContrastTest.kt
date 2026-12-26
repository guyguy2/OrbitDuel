package com.happypuppy.orbitduel.sim

import com.happypuppy.orbitduel.ui.OrbitUiLayout
import com.happypuppy.orbitduel.ui.StartupSplashController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SaveCodecAndContrastTest {

    @Test
    fun saveCodecRoundTripsValidDataCleanly() {
        val original = OrbitSaveData(
            settings = OrbitSettings(
                soundEnabled = false,
                musicEnabled = true,
                hapticsEnabled = false,
                reducedMotion = true,
                highContrastRings = false,
                controlScheme = ControlScheme.CLASSIC_BUTTONS,
                selectedDifficulty = AiDifficulty.ACE,
                savedSquadSlots = listOf(ShipId.TITAN, ShipId.VIPER, ShipId.LEECH),
            ),
            records = OrbitRecords(
                duelWins = 12,
                duelLosses = 4,
                squadWins = 5,
                squadLosses = 2,
                bestGauntletTimeMs = 132_450L,
                bestGauntletStreak = 3,
                currentGauntletStreak = 2,
                gauntletClearedMask = ShipId.VANGUARD.bitMask or ShipId.MIRAGE.bitMask,
            ),
        )
        val encoded = OrbitSaveCodec.encode(original)
        val decoded = OrbitSaveCodec.decode(encoded)
        assertEquals(original, decoded)
    }

    @Test
    fun saveCodecHandlesCorruptAndOutOfBoundsValuesSafely() {
        val corrupt = mapOf(
            OrbitSaveCodec.KEY_DUEL_WINS to "-99",
            OrbitSaveCodec.KEY_DUEL_LOSSES to "not_a_number",
            OrbitSaveCodec.KEY_BEST_GAUNTLET_TIME_MS to "-500",
            OrbitSaveCodec.KEY_GAUNTLET_CLEARED_MASK to "9999",
            OrbitSaveCodec.KEY_SELECTED_DIFFICULTY to "IMPOSSIBLE",
            OrbitSaveCodec.KEY_CONTROL_SCHEME to "BRAINWAVE",
            // 3x Titan = 78 pts > 60 pt budget -> must fall back to Balanced Trio
            OrbitSaveCodec.KEY_SAVED_SQUAD_SLOTS to "TITAN,TITAN,TITAN",
            OrbitSaveCodec.KEY_SOUND_ENABLED to "maybe",
        )
        val decoded = OrbitSaveCodec.decode(corrupt)
        assertEquals(0, decoded.records.duelWins)
        assertEquals(0, decoded.records.duelLosses)
        assertEquals(0L, decoded.records.bestGauntletTimeMs)
        assertEquals(63, decoded.records.gauntletClearedMask)
        assertEquals(AiDifficulty.VETERAN, decoded.settings.selectedDifficulty)
        assertEquals(ControlScheme.TWIN_THUMB, decoded.settings.controlScheme)
        assertTrue(ShipCatalog.isValidSquad(decoded.settings.savedSquadSlots))
        assertTrue(decoded.settings.soundEnabled)
    }

    @Test
    fun saveCodecDecodesEmptyMapToSafeDefaults() {
        val decoded = OrbitSaveCodec.decode(emptyMap())
        assertEquals(OrbitSaveData(), decoded)
    }

    @Test
    fun primaryAndSecondaryTextMeetWcagAaFourPointFiveContrast() {
        val surfaces = listOf(
            OrbitThemeTokens.BG_CANVAS,
            OrbitThemeTokens.SURFACE_HUD,
            OrbitThemeTokens.SURFACE_CARD_ELEVATED,
        )
        for (bg in surfaces) {
            val primaryRatio = OrbitThemeTokens.contrastRatio(OrbitThemeTokens.TEXT_PRIMARY, bg)
            val secondaryRatio = OrbitThemeTokens.contrastRatio(OrbitThemeTokens.TEXT_SECONDARY, bg)
            assertTrue("Primary text contrast on 0x${bg.toString(16)} was $primaryRatio (< 4.5)", primaryRatio >= 4.5)
            assertTrue("Secondary text contrast on 0x${bg.toString(16)} was $secondaryRatio (< 4.5)", secondaryRatio >= 4.5)
        }
    }

    @Test
    fun factionAndSemanticAccentsMeetWcagUiThreeToOneContrast() {
        val surfaces = listOf(OrbitThemeTokens.BG_CANVAS, OrbitThemeTokens.SURFACE_HUD)
        val accents = listOf(
            OrbitThemeTokens.ACCENT_P1,
            OrbitThemeTokens.ACCENT_P2,
            OrbitThemeTokens.ACCENT_DANGER,
            OrbitThemeTokens.ACCENT_SUCCESS,
        )
        for (bg in surfaces) {
            for (accent in accents) {
                val ratio = OrbitThemeTokens.contrastRatio(accent, bg)
                assertTrue("Accent 0x${accent.toString(16)} on 0x${bg.toString(16)} was $ratio (< 3.0)", ratio >= 3.0)
            }
        }
    }

    @Test
    fun startupSplashControllerClampsColdStartSpikeAndSupportsSkip() {
        val splash = StartupSplashController()
        assertTrue(splash.isActive)
        // Cold-start 2.0s spike must be clamped to 0.05s so intro isn't skipped
        splash.step(2.0f, reducedMotion = false)
        assertTrue(splash.isActive)
        assertTrue(splash.progress < 0.1f)

        assertTrue(splash.skip())
        assertFalse(splash.isActive)
        assertFalse(splash.skip())
    }

    @Test
    fun startupSplashControllerHonorsReducedMotion() {
        val splash = StartupSplashController()
        splash.step(0.05f, reducedMotion = true)
        assertEquals(1f, splash.contentAlpha, 0.001f)
        assertEquals(1f, splash.contentScale, 0.001f)
        assertEquals(1f, splash.backdropAlpha, 0.001f)
    }

    @Test
    fun startupSplashRevealWindowTransitionsIntroToTitleIdempotently() {
        val splash = StartupSplashController()
        val engine = OrbitEngine()
        assertEquals(GamePhase.INTRO, engine.phase)

        // Step into the backdrop fade-out reveal window (1.26s..1.40s)
        var sawRevealWhileActive = false
        repeat(40) {
            splash.step(0.04f, reducedMotion = false)
            if (!splash.isActive || splash.isRevealingUnderlying) {
                engine.finishIntro()
            }
            if (splash.isActive && splash.isRevealingUnderlying) {
                sawRevealWhileActive = true
                assertEquals(
                    "Engine must transition to TITLE while splash backdrop is revealing underlying UI",
                    GamePhase.TITLE,
                    engine.phase,
                )
                assertEquals(0f, splash.contentAlpha, 0.001f)
                assertTrue(splash.backdropAlpha in 0f..1f)
            }
        }
        assertTrue("Expected at least one frame in splash reveal window", sawRevealWhileActive)
        assertFalse(splash.isActive)
        assertEquals(GamePhase.TITLE, engine.phase)

        // Calling finishIntro again is idempotent and does not alter other phases
        engine.openQuickSelect()
        engine.finishIntro()
        assertEquals(GamePhase.QUICK_SELECT, engine.phase)
    }

    @Test
    fun shouldCatchBackKeyOnlyReleasesOnTitleWithoutModalOrSplash() {
        for (phase in GamePhase.entries) {
            for (splashActive in listOf(false, true)) {
                for (hasModal in listOf(false, true)) {
                    val catchBack = OrbitUiLayout.shouldCatchBackKey(splashActive, hasModal, phase)
                    val shouldRelease = !splashActive && !hasModal && phase == GamePhase.TITLE
                    assertEquals(
                        "phase=$phase splash=$splashActive modal=$hasModal",
                        !shouldRelease,
                        catchBack,
                    )
                }
            }
        }
    }

    @Test
    fun hudSnapshotAndControlInputReuseInstancesAcrossTicks() {
        val engine = OrbitEngine()
        engine.finishIntro()
        engine.launchQuickDuel(ShipId.VANGUARD, ShipId.VIPER, seed = 42L)
        val snapBefore = engine.hudSnapshot()
        val input = ControlInput()
        repeat(50) {
            input.set(thrust = true, firePrimary = it % 10 == 0)
            engine.update(OrbitEngine.STEP, input)
        }
        val snapAfter = engine.hudSnapshot()
        assertSame("hudSnapshot() must reuse the same HudSnapshot instance without per-frame allocation", snapBefore, snapAfter)
        assertEquals(GamePhase.PLAYING, snapAfter.phase)
        assertTrue(snapAfter.roundClockSec > 0f)
    }

    @Test
    fun allSixShipsHaveDistinctSpecsAndPositiveStats() {
        assertEquals(6, ShipCatalog.ALL_SHIPS.size)
        for (spec in ShipCatalog.ALL_SHIPS) {
            assertTrue(spec.pointCost in 10..30)
            assertTrue(spec.maxCrew > 0)
            assertTrue(spec.maxEnergy > 0f)
            assertTrue(spec.energyRegenPerSec > 0f)
            assertTrue(spec.maxSpeed > 0f)
            assertTrue(spec.primaryCost <= spec.maxEnergy)
            assertTrue(spec.specialCost <= spec.maxEnergy)
        }
    }
}
