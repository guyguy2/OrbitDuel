package com.happypuppy.orbitduel.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiAndMatchFlowTest {

    @Test
    fun aiSelectsAvoidPlanetWithHighestPriority() {
        val sim = OrbitSimulation(seed = 1001L)
        sim.setupRound(ShipId.VANGUARD, 20, ShipId.AEGIS, 20, seed = 1001L)
        val ai = AiController(AiDifficulty.VETERAN)
        // Heading straight toward planet core from close range
        sim.ships[1].apply {
            x = ToroidalMath.PLANET_X + 100f
            y = ToroidalMath.PLANET_Y
            vx = -150f
            vy = 0f
        }
        assertEquals(AiState.AVOID_PLANET, ai.selectState(sim.ships[1], sim.ships[0], sim))
    }

    @Test
    fun aiSelectsDefendForVanguardAegisAndMirage() {
        val sim = OrbitSimulation(seed = 1002L)
        sim.setupRound(ShipId.VIPER, 26, ShipId.VANGUARD, 20, seed = 1002L)
        sim.ships[1].apply { x = 200f; y = 200f; vx = 0f; vy = 0f; energy = 20f }
        sim.spawnProjectile(
            ownerSlot = 0, kind = ProjectileKind.VIPER_TAIL_TORPEDO,
            x = 290f, y = 200f, vx = -200f, vy = 0f, angleDeg = 180f,
            radius = 6f, speed = 270f, turnRateDeg = 165f, damage = 2, knockback = 0f, ttl = 2f, homing = true,
        )
        val ai = AiController(AiDifficulty.ACE)
        assertEquals(AiState.DEFEND, ai.selectState(sim.ships[1], sim.ships[0], sim))

        // Mirage with snare stack enters DEFEND to Blink-shed
        sim.setupRound(ShipId.LEECH, 22, ShipId.MIRAGE, 8, seed = 1002L)
        sim.ships[1].apply { x = 200f; y = 200f; energy = 20f; addSnare() }
        assertEquals(AiState.DEFEND, ai.selectState(sim.ships[1], sim.ships[0], sim))
    }

    @Test
    fun aiSelectsConserveOnVeteranAndAceWhenEnergyLow() {
        val sim = OrbitSimulation(seed = 1003L)
        sim.setupRound(ShipId.VANGUARD, 20, ShipId.TITAN, 38, seed = 1003L)
        sim.ships[0].apply { x = 150f; y = 150f; crew = 20 }
        sim.ships[1].apply { x = 550f; y = 150f; vx = 0f; vy = 0f; energy = 3f }

        val vetAi = AiController(AiDifficulty.VETERAN)
        assertEquals(AiState.CONSERVE, vetAi.selectState(sim.ships[1], sim.ships[0], sim))

        // Cadet has 0 energy reserve so it stays ENGAGE
        val cadetAi = AiController(AiDifficulty.CADET)
        assertEquals(AiState.ENGAGE, cadetAi.selectState(sim.ships[1], sim.ships[0], sim))
    }

    @Test
    fun aiSelectsKiteForViperAtCloseRange() {
        val sim = OrbitSimulation(seed = 1004L)
        sim.setupRound(ShipId.TITAN, 38, ShipId.VIPER, 26, seed = 1004L)
        sim.ships[0].apply { x = 200f; y = 200f }
        sim.ships[1].apply { x = 420f; y = 200f; vx = 0f; vy = 0f; energy = 14f }
        val ai = AiController(AiDifficulty.VETERAN)
        assertEquals(AiState.KITE, ai.selectState(sim.ships[1], sim.ships[0], sim))
    }

    @Test
    fun aiDifficultyTierParamsScaleMonotonically() {
        val c = AiController.paramsFor(AiDifficulty.CADET)
        val v = AiController.paramsFor(AiDifficulty.VETERAN)
        val a = AiController.paramsFor(AiDifficulty.ACE)
        assertTrue(c.evalIntervalSec > v.evalIntervalSec && v.evalIntervalSec > a.evalIntervalSec)
        assertTrue(c.aimLeadFactor < v.aimLeadFactor && v.aimLeadFactor < a.aimLeadFactor)
        assertTrue(c.aimJitterDeg > v.aimJitterDeg && v.aimJitterDeg > a.aimJitterDeg)
        assertTrue(c.specialRollChance < v.specialRollChance && v.specialRollChance < a.specialRollChance)
        assertFalse(c.usesGravityWhip)
        assertTrue(a.usesGravityWhip)
    }

    @Test
    fun squadBudgetEnforcesSixtyPointsAndValidatesAllPresets() {
        assertTrue(ShipCatalog.SQUAD_PRESETS.all { ShipCatalog.isValidSquad(it.ships) })
        assertTrue(ShipCatalog.isValidSquad(listOf(ShipId.TITAN, ShipId.VIPER, ShipId.LEECH))) // 26+18+16 = 60
        assertTrue(ShipCatalog.isValidSquad(listOf(ShipId.AEGIS, ShipId.AEGIS, ShipId.AEGIS))) // 20*3 = 60
        assertFalse("3x Titan (78 pts) exceeds 60-pt budget", ShipCatalog.isValidSquad(listOf(ShipId.TITAN, ShipId.TITAN, ShipId.TITAN)))
    }

    @Test
    fun squadClashCarryOverRepairsTwoCrewAndCpuCounterPicks() {
        val flow = MatchFlowSystem()
        // CPU has Vanguard (favorable vs Titan), Mirage (even), Aegis (unfavorable)
        flow.startSquadClash(
            p1Ships = listOf(ShipId.TITAN, ShipId.LEECH, ShipId.VANGUARD),
            p2Ships = listOf(ShipId.AEGIS, ShipId.VANGUARD, ShipId.MIRAGE),
            difficulty = AiDifficulty.VETERAN,
        )
        // P1 Titan beats CPU Aegis with 25 crew left -> repairs +2 to 27; CPU counter-picks Vanguard!
        val action1 = flow.onRoundFinished(winnerSlot = 0, survivingCrew = 25)
        assertEquals(MatchFlowSystem.PostRoundAction.AUTO_NEXT_ROUND, action1)
        assertEquals(27, flow.activeP1Slot().crewRemaining)
        assertEquals("CPU should counter-pick Vanguard against Titan", ShipId.VANGUARD, flow.activeP2Slot().shipId)

        // CPU Vanguard beats P1 Titan with 14 crew left -> repairs +2 to 16; Player gets SHIP_DEPLOY
        val action2 = flow.onRoundFinished(winnerSlot = 1, survivingCrew = 14)
        assertEquals(MatchFlowSystem.PostRoundAction.PLAYER_DEPLOY_NEXT, action2)
        assertEquals(16, flow.activeP2Slot().crewRemaining)
        assertFalse("Cannot deploy destroyed Titan", flow.selectPlayerDeployShip(0))
        assertTrue(flow.selectPlayerDeployShip(1))
        assertEquals(ShipId.LEECH, flow.activeP1Slot().shipId)
    }

    @Test
    fun arcadeGauntletEscalatesDifficultyRepairsCrewAndAwardsGoldStar() {
        val flow = MatchFlowSystem()
        flow.startArcadeGauntlet(ShipId.VANGUARD)
        assertEquals(6, flow.gauntletRivals.size)
        assertEquals("Final Bout 6 must be mirror-match Ace", ShipId.VANGUARD, flow.gauntletRivals.last())

        val expectedTiers = listOf(
            AiDifficulty.CADET, AiDifficulty.CADET,
            AiDifficulty.VETERAN, AiDifficulty.VETERAN,
            AiDifficulty.ACE, AiDifficulty.ACE,
        )

        for (bout in 0 until 6) {
            assertEquals(expectedTiers[bout], flow.currentRoundDifficulty())
            flow.addGauntletTime(25f)
            val action = flow.onRoundFinished(winnerSlot = 0, survivingCrew = 10)
            if (bout < 5) {
                assertEquals(MatchFlowSystem.PostRoundAction.AUTO_NEXT_ROUND, action)
                // Missing 10 of 20 -> +50% = +5 repair -> 15 crew
                assertEquals(15, flow.activeP1Slot().crewRemaining)
            } else {
                assertEquals(MatchFlowSystem.PostRoundAction.MATCH_OVER, action)
            }
        }

        val updated = flow.applyMatchResultToRecords(OrbitRecords())
        assertTrue("Clearing Gauntlet must unlock Vanguard Gold Star badge", updated.hasGauntletStar(ShipId.VANGUARD))
        assertEquals(1, updated.bestGauntletStreak)
        assertEquals(150_000L, updated.bestGauntletTimeMs)
    }

    @Test
    fun orbitEnginePauseResumeAndWarpInLifecycleAreDeterministic() {
        val engine = OrbitEngine(seed = 1009L)
        assertEquals(GamePhase.INTRO, engine.phase)
        engine.finishIntro()
        assertEquals(GamePhase.TITLE, engine.phase)

        engine.launchQuickDuel(ShipId.VANGUARD, ShipId.VIPER, AiDifficulty.CADET, seed = 1009L)
        assertEquals(GamePhase.WARP_IN, engine.phase)

        // Step 0.70s -> transitions cleanly to PLAYING
        repeat(42) { engine.update(OrbitEngine.STEP, ControlInput()) }
        assertEquals(GamePhase.PLAYING, engine.phase)

        engine.pauseGame()
        assertEquals(GamePhase.PAUSED, engine.phase)
        val clockBefore = engine.sim.roundClockSec
        repeat(20) { engine.update(OrbitEngine.STEP, ControlInput(thrust = true)) }
        assertEquals("Clock must not advance while PAUSED", clockBefore, engine.sim.roundClockSec, 0.0001f)

        engine.resumeGame()
        assertEquals(GamePhase.PLAYING, engine.phase)
    }

    @Test
    fun deterministicReplayWithIdenticalSeedProducesIdenticalState() {
        fun runSimulation(): Triple<Float, Float, Int> {
            val e = OrbitEngine(seed = 424242L)
            e.finishIntro()
            e.launchQuickDuel(ShipId.AEGIS, ShipId.LEECH, AiDifficulty.VETERAN, seed = 424242L)
            repeat(180) { tick ->
                val inp = ControlInput(
                    rotateDir = if (tick % 30 < 15) 1f else -1f,
                    thrust = tick % 4 != 0,
                    firePrimary = tick % 12 == 0,
                    fireSpecial = tick % 60 == 30,
                )
                e.update(OrbitEngine.STEP, inp)
            }
            return Triple(e.sim.ships[0].x, e.sim.ships[1].y, e.sim.ships[0].crew + e.sim.ships[1].crew)
        }
        assertEquals(runSimulation(), runSimulation())
    }
}
