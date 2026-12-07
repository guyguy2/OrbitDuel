package com.happypuppy.orbitduel.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AsteroidAndSurgeTest {

    @Test
    fun roundStartsWithFourAsteroidsOfExpectedSizesAndHp() {
        val sim = OrbitSimulation(seed = 101L)
        sim.setupRound(ShipId.VANGUARD, 20, ShipId.VIPER, 26, seed = 101L)
        assertEquals(4, sim.asteroids.size)
        assertEquals(2, sim.asteroids.count { it.isMedium && it.hp == 3 && it.radius == 24f })
        assertEquals(2, sim.asteroids.count { !it.isMedium && it.hp == 1 && it.radius == 15f })
        assertTrue(sim.asteroids.all { it.active })
    }

    @Test
    fun asteroidBlocksBeamAndTakesOneDamage() {
        val sim = OrbitSimulation(seed = 202L)
        sim.setupRound(ShipId.LEECH, 22, ShipId.VANGUARD, 20, seed = 202L)
        sim.ships[0].apply { x = 300f; y = 300f; angleDeg = 0f; energy = 32f }
        sim.ships[1].apply { x = 480f; y = 300f; crew = 20 }
        // Place medium asteroid directly between Leech and Vanguard
        sim.asteroids[0].apply { active = true; x = 390f; y = 300f; hp = 3; radius = 24f }
        for (i in 1 until sim.asteroids.size) sim.asteroids[i].active = false

        val fired = WeaponAndSpecialSystem.tryFirePrimary(sim.ships[0], sim.ships[1], sim)
        assertTrue(fired)
        assertEquals("Enemy ship behind asteroid should take 0 dmg", 20, sim.ships[1].crew)
        assertEquals("Blocking asteroid should lose 1 HP", 2, sim.asteroids[0].hp)
    }

    @Test
    fun destroyedAsteroidRespawnsAfterSixSecondsBeforeSurge() {
        val sim = OrbitSimulation(seed = 303L)
        sim.setupRound(ShipId.VANGUARD, 20, ShipId.AEGIS, 20, seed = 303L)
        val ast = sim.asteroids[0]
        sim.damageAsteroid(ast, 5, ast.x, ast.y)
        assertFalse(ast.active)
        assertEquals(6.0f, ast.respawnTimer, 0.01f)

        repeat(370) { // ~6.16 s
            PhysicsAndGravitySystem.stepAsteroid(ast, OrbitEngine.STEP, 1f, false, sim.ships, sim.rng)
        }
        assertTrue("Asteroid should respawn after 6 seconds before Surge", ast.active)
        assertEquals(ast.maxHp, ast.hp)
    }

    @Test
    fun asteroidRespawnHaltsDuringGravitySurge() {
        val sim = OrbitSimulation(seed = 404L)
        sim.setupRound(ShipId.VANGUARD, 20, ShipId.AEGIS, 20, seed = 404L)
        val ast = sim.asteroids[0]
        sim.damageAsteroid(ast, 5, ast.x, ast.y)
        assertFalse(ast.active)

        repeat(420) { // 7.0 s during active surge
            PhysicsAndGravitySystem.stepAsteroid(ast, OrbitEngine.STEP, 1.5f, true, sim.ships, sim.rng)
        }
        assertFalse("Asteroid must NOT respawn while Gravity Surge is active", ast.active)
    }

    @Test
    fun highSpeedAsteroidCollisionDealsOneCrewDamage() {
        val sim = OrbitSimulation(seed = 505L)
        sim.setupRound(ShipId.VANGUARD, 20, ShipId.AEGIS, 20, seed = 505L)
        val ship = sim.ships[0].apply { x = 300f; y = 300f; vx = 210f; vy = 0f; crew = 20 }
        val ast = sim.asteroids[0].apply { active = true; x = 335f; y = 300f; vx = -40f; vy = 0f; radius = 24f }
        PhysicsAndGravitySystem.resolveShipVsAsteroidCollision(ship, ast, sim.events)
        assertEquals(19, ship.crew)
    }

    @Test
    fun lowSpeedAsteroidBumpDealsZeroDamage() {
        val sim = OrbitSimulation(seed = 506L)
        sim.setupRound(ShipId.VANGUARD, 20, ShipId.AEGIS, 20, seed = 506L)
        val ship = sim.ships[0].apply { x = 300f; y = 300f; vx = 80f; vy = 0f; crew = 20 }
        val ast = sim.asteroids[0].apply { active = true; x = 335f; y = 300f; vx = 0f; vy = 0f; radius = 24f }
        PhysicsAndGravitySystem.resolveShipVsAsteroidCollision(ship, ast, sim.events)
        assertEquals(20, ship.crew)
    }

    @Test
    fun gravitySurgeTimelineEmitsWarningSurgeRampAndOverload() {
        val sim = OrbitSimulation(seed = 606L)
        // Use Mirage Skiffs (gravityScale = 0) so ships stay parked through 136s without planet collision
        sim.setupRound(ShipId.MIRAGE, 8, ShipId.MIRAGE, 8, seed = 606L)
        sim.ships[0].apply { x = 100f; y = 100f; vx = 0f; vy = 0f }
        sim.ships[1].apply { x = 1500f; y = 1000f; vx = 0f; vy = 0f }
        sim.asteroids.forEach { it.active = false; it.respawnTimer = 999f }

        var sawWarning = false
        var sawSurge = false
        var sawOverload = false
        val totalTicks = (136f / OrbitEngine.STEP).toInt()
        repeat(totalTicks) {
            sim.stepCombat(ControlInput(), ControlInput(), OrbitEngine.STEP)
            if (sim.events.any { it is SimEvent.SurgeWarning }) sawWarning = true
            if (sim.events.any { it is SimEvent.SurgeStarted }) sawSurge = true
            if (sim.events.any { it is SimEvent.OverloadStarted }) sawOverload = true
            sim.events.clear()
        }

        assertTrue("Expected SurgeWarning at 75s", sawWarning)
        assertTrue("Expected SurgeStarted at 90s", sawSurge)
        assertTrue("Expected OverloadStarted at 135s", sawOverload)
        assertEquals(1.85f, PhysicsAndGravitySystem.surgeGravityMultiplier(115f), 0.01f)
        assertEquals(1.35f, PhysicsAndGravitySystem.surgeRegenMultiplier(95f), 0.01f)
    }

    @Test
    fun overloadBoostsDamageBy50PercentRoundedUpMinPlusOne() {
        assertEquals(1, PhysicsAndGravitySystem.scaleOverloadDamage(1, 100f))
        assertEquals(2, PhysicsAndGravitySystem.scaleOverloadDamage(1, 136f))
        assertEquals(3, PhysicsAndGravitySystem.scaleOverloadDamage(2, 136f))
        assertEquals(6, PhysicsAndGravitySystem.scaleOverloadDamage(4, 136f))
        assertEquals(9, PhysicsAndGravitySystem.scaleOverloadDamage(6, 136f))
    }
}
