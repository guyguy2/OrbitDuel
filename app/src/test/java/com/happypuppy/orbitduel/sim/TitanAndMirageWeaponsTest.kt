package com.happypuppy.orbitduel.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TitanAndMirageWeaponsTest {

    @Test
    fun titanPlasmaLanceDealsSixDamageAndStrongKnockback() {
        val sim = OrbitSimulation(seed = 801L)
        sim.setupRound(ShipId.TITAN, 38, ShipId.VANGUARD, 20, seed = 801L)
        sim.asteroids.forEach { it.active = false }
        sim.ships[0].apply { x = 200f; y = 300f; angleDeg = 0f; energy = 36f }
        sim.ships[1].apply { x = 320f; y = 300f; crew = 20; vx = 0f; vy = 0f }

        assertTrue(WeaponAndSpecialSystem.tryFirePrimary(sim.ships[0], sim.ships[1], sim))
        repeat(20) { WeaponAndSpecialSystem.stepProjectiles(sim, OrbitEngine.STEP) }
        assertEquals(14, sim.ships[1].crew)
        assertTrue("Plasma Lance should impart ~150 u/s knockback, got ${sim.ships[1].vx}", sim.ships[1].vx >= 140f)
    }

    @Test
    fun titanMicroDronesSpendCrewCapAtSixAndBlockAtOneCrew() {
        val sim = OrbitSimulation(seed = 802L)
        sim.setupRound(ShipId.TITAN, 38, ShipId.AEGIS, 20, seed = 802L)
        val titan = sim.ships[0].apply { energy = 36f; crew = 38 }

        // Launch 3 pairs = 6 drones (max)
        repeat(3) {
            titan.specialCooldown = 0f
            titan.energy = 36f
            assertTrue(WeaponAndSpecialSystem.tryFireSpecial(titan, sim.ships[1], ControlInput(), sim))
        }
        assertEquals(6, sim.drones.count { it.active && it.ownerSlot == 0 })
        assertEquals(32, titan.crew)

        // 7th drone blocked
        titan.specialCooldown = 0f
        titan.energy = 36f
        assertFalse(WeaponAndSpecialSystem.tryFireSpecial(titan, sim.ships[1], ControlInput(), sim))

        // At crew == 2, launches 1 drone leaving 1 crew; at crew == 1, blocked
        sim.drones.forEach { it.active = false }
        titan.crew = 2
        titan.specialCooldown = 0f
        assertTrue(WeaponAndSpecialSystem.tryFireSpecial(titan, sim.ships[1], ControlInput(), sim))
        assertEquals(1, titan.crew)
        assertEquals(1, sim.drones.count { it.active })

        titan.specialCooldown = 0f
        assertFalse("Titan cannot launch drones at 1 crew", WeaponAndSpecialSystem.tryFireSpecial(titan, sim.ships[1], ControlInput(), sim))
    }

    @Test
    fun titanMicroDroneZapsEnemyAndReturnsToHealCrew() {
        val sim = OrbitSimulation(seed = 803L)
        sim.setupRound(ShipId.TITAN, 30, ShipId.VANGUARD, 20, seed = 803L)
        sim.asteroids.forEach { it.active = false }
        sim.ships[0].apply { x = 200f; y = 300f; crew = 30; maxCrew = 38 }
        sim.ships[1].apply { x = 340f; y = 300f; crew = 20 }

        val drone = sim.spawnDrone(ownerSlot = 0, x = 260f, y = 300f, vx = 200f, vy = 0f, angleDeg = 0f)!!
        drone.zapCooldown = 0.05f

        repeat(20) { WeaponAndSpecialSystem.stepDrones(sim, OrbitEngine.STEP) }
        assertTrue("Drone should zap enemy for damage", sim.ships[1].crew < 20)

        // Advance drone age past 6.5s return threshold near Titan so it docks and heals +1 crew
        drone.age = 6.6f
        drone.x = 225f
        drone.y = 300f
        repeat(15) { WeaponAndSpecialSystem.stepDrones(sim, OrbitEngine.STEP) }
        assertFalse("Docked drone should deactivate", drone.active)
        assertEquals("Docking drone must restore +1 crew", 31, sim.ships[0].crew)
        assertTrue(sim.events.any { it is SimEvent.DroneDocked })
    }

    @Test
    fun mirageArcBeamAutoAimsWithin55DegCone() {
        val sim = OrbitSimulation(seed = 804L)
        sim.setupRound(ShipId.MIRAGE, 8, ShipId.VANGUARD, 20, seed = 804L)
        sim.asteroids.forEach { it.active = false }
        sim.ships[0].apply { x = 300f; y = 300f; angleDeg = 0f; energy = 20f }
        // Enemy at 45 deg off-axis within 150 u (inside +-55 deg cone and 180 u range)
        sim.ships[1].apply { x = 400f; y = 400f; crew = 20 }

        assertTrue(WeaponAndSpecialSystem.tryFirePrimary(sim.ships[0], sim.ships[1], sim))
        assertEquals("Mirage Arc Beam should auto-aim inside +-55 deg cone", 19, sim.ships[1].crew)
    }

    @Test
    fun mirageArcBeamMissesOutsideCone() {
        val sim = OrbitSimulation(seed = 805L)
        sim.setupRound(ShipId.MIRAGE, 8, ShipId.VANGUARD, 20, seed = 805L)
        sim.asteroids.forEach { it.active = false }
        sim.ships[0].apply { x = 300f; y = 300f; angleDeg = 0f; energy = 20f }
        // Enemy directly behind (180 deg)
        sim.ships[1].apply { x = 180f; y = 300f; crew = 20 }

        assertTrue(WeaponAndSpecialSystem.tryFirePrimary(sim.ships[0], sim.ships[1], sim))
        assertEquals(20, sim.ships[1].crew)
    }

    @Test
    fun mirageBlinkTeleportsZeroesVelocityBreaksLocksAndShedsSnare() {
        val sim = OrbitSimulation(seed = 806L)
        sim.setupRound(ShipId.MIRAGE, 8, ShipId.VANGUARD, 20, seed = 806L)
        sim.asteroids.forEach { it.active = false }
        val mirage = sim.ships[0].apply {
            x = 250f; y = 250f; vx = 220f; vy = -90f; angleDeg = 0f; energy = 20f
            addSnare()
            addSnare()
        }
        val torpedo = sim.spawnProjectile(
            ownerSlot = 1,
            kind = ProjectileKind.VANGUARD_TORPEDO,
            x = 340f,
            y = 250f,
            vx = -315f,
            vy = 0f,
            angleDeg = 180f,
            radius = 7f,
            speed = 315f,
            turnRateDeg = 135f,
            damage = 4,
            knockback = 95f,
            ttl = 3f,
            homing = true,
        )!!

        val input = ControlInput(aimAngleDeg = 90f, aimMagnitude = 1f, fireSpecial = true)
        assertTrue(WeaponAndSpecialSystem.tryFireSpecial(mirage, sim.ships[1], input, sim))

        assertEquals(0f, mirage.vx, 0.001f)
        assertEquals(0f, mirage.vy, 0.001f)
        assertTrue("Phase invulnerability should be active", mirage.isPhaseInvulnerable())
        assertEquals("Blink should shed exactly 1 Snare stack", 1, mirage.snareCount)
        assertTrue("Blink must break hostile homing missile lock", torpedo.lockBroken)
        assertEquals(570f, mirage.y, 10f)
    }

    @Test
    fun mirageBlinkClampsClearOfCentralPlanetAndAsteroids() {
        val sim = OrbitSimulation(seed = 807L)
        sim.setupRound(ShipId.MIRAGE, 8, ShipId.VANGUARD, 20, seed = 807L)
        sim.asteroids.forEach { it.active = false }
        // Position Mirage 320 u west of planet and Blink straight east into planet core
        val mirage = sim.ships[0].apply {
            x = ToroidalMath.PLANET_X - 320f
            y = ToroidalMath.PLANET_Y
            angleDeg = 0f
            energy = 20f
        }
        val input = ControlInput(aimAngleDeg = 0f, aimMagnitude = 1f, fireSpecial = true)
        assertTrue(WeaponAndSpecialSystem.tryFireSpecial(mirage, sim.ships[1], input, sim))

        val distToPlanet = ToroidalMath.dist(mirage.x, mirage.y, ToroidalMath.PLANET_X, ToroidalMath.PLANET_Y)
        assertTrue("Blink destination must be >= 113 u from planet, got $distToPlanet", distToPlanet >= 113f)
    }
}
