package com.happypuppy.orbitduel.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VanguardAndAegisWeaponsTest {

    @Test
    fun vanguardTorpedoCapsAtTwoActiveAndDealsFourDamage() {
        val sim = OrbitSimulation(seed = 701L)
        sim.setupRound(ShipId.VANGUARD, 20, ShipId.TITAN, 38, seed = 701L)
        sim.asteroids.forEach { it.active = false }
        sim.ships[0].apply { x = 200f; y = 200f; angleDeg = 0f; energy = 20f }
        sim.ships[1].apply { x = 350f; y = 200f; crew = 38 }

        assertTrue(WeaponAndSpecialSystem.tryFirePrimary(sim.ships[0], sim.ships[1], sim))
        sim.ships[0].primaryCooldown = 0f
        assertTrue(WeaponAndSpecialSystem.tryFirePrimary(sim.ships[0], sim.ships[1], sim))
        sim.ships[0].primaryCooldown = 0f
        sim.ships[0].energy = 20f
        assertFalse("Third simultaneous Vanguard torpedo must be blocked", WeaponAndSpecialSystem.tryFirePrimary(sim.ships[0], sim.ships[1], sim))

        // Step until first torpedo hits Titan
        repeat(45) {
            WeaponAndSpecialSystem.stepProjectiles(sim, OrbitEngine.STEP)
        }
        assertTrue("Titan should take at least 4 damage from torpedo", sim.ships[1].crew <= 34)
        assertTrue("Torpedo should apply forward knockback", sim.ships[1].vx > 50f)
    }

    @Test
    fun vanguardTorpedoHomesTowardTarget() {
        val sim = OrbitSimulation(seed = 702L)
        sim.setupRound(ShipId.VANGUARD, 20, ShipId.VIPER, 26, seed = 702L)
        sim.asteroids.forEach { it.active = false }
        sim.ships[0].apply { x = 200f; y = 200f; angleDeg = 0f; energy = 20f }
        sim.ships[1].apply { x = 380f; y = 340f } // above-right of heading 0

        WeaponAndSpecialSystem.tryFirePrimary(sim.ships[0], sim.ships[1], sim)
        val torp = sim.projectiles.first { it.active }
        repeat(20) {
            WeaponAndSpecialSystem.stepProjectiles(sim, OrbitEngine.STEP)
        }
        assertTrue("Torpedo angle (${torp.angleDeg}) should steer upward toward enemy", torp.angleDeg > 10f && torp.angleDeg < 90f)
    }

    @Test
    fun vanguardPointDefensePrioritizesHostileOrdnanceOverShip() {
        val sim = OrbitSimulation(seed = 703L)
        sim.setupRound(ShipId.VANGUARD, 20, ShipId.VIPER, 26, seed = 703L)
        sim.asteroids.forEach { it.active = false }
        sim.ships[0].apply { x = 300f; y = 300f; energy = 20f }
        sim.ships[1].apply { x = 420f; y = 300f; crew = 26 }

        val enemyMissile = sim.spawnProjectile(
            ownerSlot = 1,
            kind = ProjectileKind.VIPER_TAIL_TORPEDO,
            x = 390f,
            y = 330f,
            vx = -100f,
            vy = 0f,
            angleDeg = 180f,
            radius = 6.5f,
            speed = 270f,
            turnRateDeg = 165f,
            damage = 2,
            knockback = 0f,
            ttl = 2f,
            homing = true,
        )!!

        val fired = WeaponAndSpecialSystem.tryFireSpecial(sim.ships[0], sim.ships[1], ControlInput(), sim)
        assertTrue(fired)
        assertFalse("Point-defense should instantly destroy incoming torpedo", enemyMissile.active)
        assertEquals("Enemy ship should remain untouched when ordnance took priority", 26, sim.ships[1].crew)
    }

    @Test
    fun vanguardPointDefenseClearsTitanMicroDrones() {
        val sim = OrbitSimulation(seed = 704L)
        sim.setupRound(ShipId.VANGUARD, 20, ShipId.TITAN, 38, seed = 704L)
        sim.asteroids.forEach { it.active = false }
        sim.ships[0].apply { x = 300f; y = 300f; energy = 20f }
        sim.ships[1].apply { x = 600f; y = 600f }
        val drone = sim.spawnDrone(ownerSlot = 1, x = 400f, y = 300f, vx = 0f, vy = 0f, angleDeg = 180f)!!

        assertTrue(WeaponAndSpecialSystem.tryFireSpecial(sim.ships[0], sim.ships[1], ControlInput(), sim))
        assertFalse("Point-defense must clear Titan micro-drone", drone.active)
    }

    @Test
    fun vanguardPointDefenseHitsEnemyShipWhenNoOrdnanceInRange() {
        val sim = OrbitSimulation(seed = 705L)
        sim.setupRound(ShipId.VANGUARD, 20, ShipId.VIPER, 26, seed = 705L)
        sim.asteroids.forEach { it.active = false }
        sim.ships[0].apply { x = 300f; y = 300f; energy = 20f }
        sim.ships[1].apply { x = 440f; y = 300f; crew = 26 }

        assertTrue(WeaponAndSpecialSystem.tryFireSpecial(sim.ships[0], sim.ships[1], ControlInput(), sim))
        assertEquals(25, sim.ships[1].crew)
    }

    @Test
    fun aegisTwinIonFiresTwoParallelBoltsDealingOneDamageEach() {
        val sim = OrbitSimulation(seed = 706L)
        sim.setupRound(ShipId.AEGIS, 20, ShipId.TITAN, 38, seed = 706L)
        sim.asteroids.forEach { it.active = false }
        sim.ships[0].apply { x = 300f; y = 300f; angleDeg = 0f; energy = 14f }
        sim.ships[1].apply { x = 410f; y = 300f; crew = 38 }

        assertTrue(WeaponAndSpecialSystem.tryFirePrimary(sim.ships[0], sim.ships[1], sim))
        val activeIon = sim.projectiles.filter { it.active && it.kind == ProjectileKind.AEGIS_ION_BOLT }
        assertEquals(2, activeIon.size)
        assertEquals(12f, sim.ships[0].energy, 0.01f)

        repeat(20) {
            WeaponAndSpecialSystem.stepProjectiles(sim, OrbitEngine.STEP)
        }
        assertEquals("Both parallel ion bolts should hit broad Titan hull for 2 total dmg", 36, sim.ships[1].crew)
    }

    @Test
    fun aegisShieldBlocksTorpedoCompletelyAndEnforcesCycleGap() {
        val sim = OrbitSimulation(seed = 707L)
        sim.setupRound(ShipId.AEGIS, 20, ShipId.VANGUARD, 20, seed = 707L)
        sim.asteroids.forEach { it.active = false }
        sim.ships[0].apply { x = 300f; y = 300f; energy = 14f; crew = 20 }
        sim.ships[1].apply { x = 380f; y = 300f; angleDeg = 180f; energy = 20f }

        assertTrue(WeaponAndSpecialSystem.tryFireSpecial(sim.ships[0], sim.ships[1], ControlInput(), sim))
        assertEquals(0.38f, sim.ships[0].shieldTimer, 0.001f)
        assertEquals(0.45f, sim.ships[0].specialCooldown, 0.001f)
        assertTrue("Minimum gap between shield end and next cast must be >= 0.06s", sim.ships[0].specialCooldown - sim.ships[0].shieldTimer >= 0.065f)

        WeaponAndSpecialSystem.tryFirePrimary(sim.ships[1], sim.ships[0], sim)
        repeat(15) {
            WeaponAndSpecialSystem.stepProjectiles(sim, OrbitEngine.STEP)
        }
        assertEquals("Shield must block 100% of Vanguard torpedo damage", 20, sim.ships[0].crew)
        assertTrue(sim.events.any { it is SimEvent.ShieldBlocked })
    }

    @Test
    fun aegisShieldBlocksLeechSnareAttachment() {
        val sim = OrbitSimulation(seed = 708L)
        sim.setupRound(ShipId.AEGIS, 20, ShipId.LEECH, 22, seed = 708L)
        sim.asteroids.forEach { it.active = false }
        sim.ships[0].apply { x = 300f; y = 300f; shieldTimer = 0.35f }
        sim.spawnProjectile(
            ownerSlot = 1,
            kind = ProjectileKind.LEECH_SNARE,
            x = 320f,
            y = 300f,
            vx = -175f,
            vy = 0f,
            angleDeg = 180f,
            radius = 8f,
            speed = 175f,
            turnRateDeg = 130f,
            damage = 0,
            knockback = 0f,
            ttl = 4f,
            homing = true,
        )
        repeat(10) { WeaponAndSpecialSystem.stepProjectiles(sim, OrbitEngine.STEP) }
        assertEquals("Active Aegis shield must block Snare attachment", 0, sim.ships[0].snareCount)
    }

    @Test
    fun aegisShieldRepelsTouchingEnemyShip() {
        val aegis = ShipState(slot = 0, shipId = ShipId.AEGIS).apply {
            x = 300f; y = 300f; vx = 0f; vy = 0f; shieldTimer = 0.30f
        }
        val foe = ShipState(slot = 1, shipId = ShipId.VIPER).apply {
            x = 335f; y = 300f; vx = 0f; vy = 0f
        }
        val events = mutableListOf<SimEvent>()
        PhysicsAndGravitySystem.resolveShipVsShipCollision(aegis, foe, events)
        assertTrue("Enemy ship touching Aegis shield should be repelled >= 130 u/s, got ${foe.vx}", foe.vx >= 130f)
    }
}
