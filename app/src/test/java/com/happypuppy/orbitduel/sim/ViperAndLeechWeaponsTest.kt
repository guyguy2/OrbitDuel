package com.happypuppy.orbitduel.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class ViperAndLeechWeaponsTest {

    @Test
    fun viperDartFiresForwardAt580SpeedAndDealsOneDamage() {
        val sim = OrbitSimulation(seed = 901L)
        sim.setupRound(ShipId.VIPER, 26, ShipId.TITAN, 38, seed = 901L)
        sim.asteroids.forEach { it.active = false }
        sim.ships[0].apply { x = 200f; y = 300f; angleDeg = 0f; energy = 14f }
        sim.ships[1].apply { x = 320f; y = 300f; crew = 38 }

        assertTrue(WeaponAndSpecialSystem.tryFirePrimary(sim.ships[0], sim.ships[1], sim))
        val dart = sim.projectiles.first { it.active && it.kind == ProjectileKind.VIPER_DART }
        assertEquals(580f, dart.speed, 0.1f)

        repeat(20) { WeaponAndSpecialSystem.stepProjectiles(sim, OrbitEngine.STEP) }
        assertEquals(37, sim.ships[1].crew)
    }

    @Test
    fun viperTailTorpedoFiresAftCapsAtThreeAndExpiresAt235Seconds() {
        val sim = OrbitSimulation(seed = 902L)
        sim.setupRound(ShipId.VIPER, 26, ShipId.TITAN, 38, seed = 902L)
        sim.asteroids.forEach { it.active = false }
        sim.ships[0].apply { x = 400f; y = 300f; angleDeg = 0f; energy = 14f }
        sim.ships[1].apply { x = 1300f; y = 900f; crew = 38 }

        repeat(3) {
            sim.ships[0].specialCooldown = 0f
            sim.ships[0].energy = 14f
            assertTrue(WeaponAndSpecialSystem.tryFireSpecial(sim.ships[0], sim.ships[1], ControlInput(), sim))
        }
        sim.ships[0].specialCooldown = 0f
        sim.ships[0].energy = 14f
        assertFalse("4th simultaneous Tail Torpedo must be blocked", WeaponAndSpecialSystem.tryFireSpecial(sim.ships[0], sim.ships[1], ControlInput(), sim))

        val firstTail = sim.projectiles.first { it.active && it.kind == ProjectileKind.VIPER_TAIL_TORPEDO }
        assertEquals("Tail torpedo should launch aft (180 deg)", 180f, firstTail.angleDeg, 0.1f)
        assertEquals(2.35f, firstTail.ttl, 0.01f)

        // Step 2.4s: all tail torpedoes must expire cleanly to prevent infinite stalling
        repeat(145) { WeaponAndSpecialSystem.stepProjectiles(sim, OrbitEngine.STEP) }
        assertEquals(0, sim.projectiles.count { it.active && it.kind == ProjectileKind.VIPER_TAIL_TORPEDO })
    }

    @Test
    fun viperTailTorpedoDealsTwoDamageOnHit() {
        val sim = OrbitSimulation(seed = 903L)
        sim.setupRound(ShipId.VIPER, 26, ShipId.MIRAGE, 8, seed = 903L)
        sim.asteroids.forEach { it.active = false }
        sim.ships[0].apply { x = 400f; y = 300f; angleDeg = 0f; energy = 14f }
        sim.ships[1].apply { x = 310f; y = 300f; crew = 8 } // directly behind Viper

        assertTrue(WeaponAndSpecialSystem.tryFireSpecial(sim.ships[0], sim.ships[1], ControlInput(), sim))
        repeat(30) { WeaponAndSpecialSystem.stepProjectiles(sim, OrbitEngine.STEP) }
        assertEquals(6, sim.ships[1].crew)
    }

    @Test
    fun leechFocusedBeamDealsTwoDamageWithAimAssistCone() {
        val sim = OrbitSimulation(seed = 904L)
        sim.setupRound(ShipId.LEECH, 22, ShipId.VIPER, 26, seed = 904L)
        sim.asteroids.forEach { it.active = false }
        sim.ships[0].apply { x = 300f; y = 300f; angleDeg = 4f; energy = 32f }
        sim.ships[1].apply { x = 490f; y = 300f; crew = 26 } // 4 deg off-axis within +-6 deg assist

        assertTrue(WeaponAndSpecialSystem.tryFirePrimary(sim.ships[0], sim.ships[1], sim))
        assertEquals(24, sim.ships[1].crew)
    }

    @Test
    fun leechSnareStacksUpToFiveAndReducesSpeedAccelAndTurnRate() {
        val sim = OrbitSimulation(seed = 905L)
        sim.setupRound(ShipId.LEECH, 22, ShipId.VIPER, 26, seed = 905L)
        val viper = sim.ships[1]
        val baseMax = viper.spec().maxSpeed
        val baseAccel = viper.spec().thrustAccel
        val baseTurn = viper.spec().turnRateDegPerSec

        viper.addSnare()
        assertEquals(1, viper.snareCount)
        assertEquals(baseMax * 0.87f, viper.effectiveMaxSpeed(), 0.2f)

        repeat(6) { viper.addSnare() }
        assertEquals("Snare stacks must cap at 5", 5, viper.snareCount)
        assertEquals(baseMax * 0.38f, viper.effectiveMaxSpeed(), 0.2f)
        assertEquals(baseAccel * 0.42f, viper.effectiveAccel(), 0.2f)
        assertEquals(baseTurn * 0.40f, viper.effectiveTurnRate(), 0.2f)

        // Snares expire after 12 seconds
        viper.tickSnares(12.1f)
        assertEquals(0, viper.snareCount)
        assertEquals(baseMax, viper.effectiveMaxSpeed(), 0.1f)
    }

    @Test
    fun snaredShipHoldingThrustDecaysTowardSnaredMaxSpeedInsteadOfAccelerating() {
        val viper = ShipState(slot = 1, shipId = ShipId.VIPER).apply {
            x = 120f
            y = 120f
            vx = ShipCatalog.specOf(ShipId.VIPER).maxSpeed
            vy = 0f
            angleDeg = 0f
        }
        repeat(3) { viper.addSnare(duration = 12f) }
        val snaredMax = viper.effectiveMaxSpeed()
        val initialSpeed = viper.vx
        assertTrue("Initial speed ($initialSpeed) must exceed snared max ($snaredMax)", initialSpeed > snaredMax)

        val events = mutableListOf<SimEvent>()
        var peakSpeed = initialSpeed
        repeat(120) {
            PhysicsAndGravitySystem.stepShipKinematics(viper, ControlInput(thrust = true), OrbitEngine.STEP, 1f, 1f, events)
            val spd = sqrt(viper.vx * viper.vx + viper.vy * viper.vy)
            if (spd > peakSpeed) peakSpeed = spd
        }
        val finalSpeed = sqrt(viper.vx * viper.vx + viper.vy * viper.vy)
        assertTrue(
            "Snared ship holding thrust must not accelerate past $initialSpeed, peaked at $peakSpeed",
            peakSpeed <= initialSpeed + 0.01f,
        )
        assertTrue(
            "Snared ship speed should decay toward snaredMax ($snaredMax), ended at $finalSpeed",
            finalSpeed < snaredMax + 25f,
        )
    }

    @Test
    fun leechSnareProjectileAttachesOnHitAndCapsAtFourFreeFlying() {
        val sim = OrbitSimulation(seed = 906L)
        sim.setupRound(ShipId.LEECH, 22, ShipId.VIPER, 26, seed = 906L)
        sim.asteroids.forEach { it.active = false }
        sim.ships[0].apply { x = 200f; y = 300f; angleDeg = 0f; energy = 32f }
        sim.ships[1].apply { x = 290f; y = 300f; crew = 26 }

        repeat(4) {
            sim.ships[0].specialCooldown = 0f
            assertTrue(WeaponAndSpecialSystem.tryFireSpecial(sim.ships[0], sim.ships[1], ControlInput(), sim))
        }
        sim.ships[0].specialCooldown = 0f
        assertFalse("5th simultaneous free-flying Snare must be blocked", WeaponAndSpecialSystem.tryFireSpecial(sim.ships[0], sim.ships[1], ControlInput(), sim))

        repeat(45) { WeaponAndSpecialSystem.stepProjectiles(sim, OrbitEngine.STEP) }
        assertTrue("Snare pods should latch onto Viper", sim.ships[1].snareCount >= 1)
        assertTrue(sim.events.any { it is SimEvent.SnareAttached })
    }

    @Test
    fun leechCompressesWarpInDistanceTo340Units() {
        val simNormal = OrbitSimulation(seed = 907L)
        simNormal.setupRound(ShipId.VANGUARD, 20, ShipId.VIPER, 26, seed = 907L)
        val normalSep = ToroidalMath.dist(simNormal.ships[0].x, simNormal.ships[0].y, simNormal.ships[1].x, simNormal.ships[1].y)
        assertEquals(460f, normalSep, 2.0f)

        val simLeech = OrbitSimulation(seed = 907L)
        simLeech.setupRound(ShipId.LEECH, 22, ShipId.VIPER, 26, seed = 907L)
        val leechSep = ToroidalMath.dist(simLeech.ships[0].x, simLeech.ships[0].y, simLeech.ships[1].x, simLeech.ships[1].y)
        assertEquals(340f, leechSep, 2.0f)
    }

    @Test
    fun shipCatalogMatchupMatrixIsSymmetricAndBalanced() {
        for (a in ShipId.entries) {
            var fav = 0
            var even = 0
            var unfav = 0
            for (b in ShipId.entries) {
                val r = ShipCatalog.matchup(a, b)
                val rev = ShipCatalog.matchup(b, a)
                if (a == b) {
                    assertEquals(MatchupRating.EVEN, r)
                } else {
                    when (r) {
                        MatchupRating.FAVORABLE -> {
                            fav++
                            assertEquals(MatchupRating.UNFAVORABLE, rev)
                        }
                        MatchupRating.UNFAVORABLE -> {
                            unfav++
                            assertEquals(MatchupRating.FAVORABLE, rev)
                        }
                        MatchupRating.EVEN -> {
                            even++
                            assertEquals(MatchupRating.EVEN, rev)
                        }
                    }
                }
            }
            assertEquals("$a must have 2 favorable matchups", 2, fav)
            assertEquals("$a must have 1 even non-mirror matchup", 1, even)
            assertEquals("$a must have 2 unfavorable matchups", 2, unfav)
        }
    }
}
