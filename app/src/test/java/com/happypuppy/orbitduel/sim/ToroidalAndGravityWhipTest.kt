package com.happypuppy.orbitduel.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class ToroidalAndGravityWhipTest {

    @Test
    fun toroidalWrapKeepsCoordinatesInBounds() {
        assertEquals(1590f, ToroidalMath.wrapX(-10f), 0.01f)
        assertEquals(25f, ToroidalMath.wrapX(1625f), 0.01f)
        assertEquals(1080f, ToroidalMath.wrapY(-20f), 0.01f)
        assertEquals(50f, ToroidalMath.wrapY(1150f), 0.01f)
    }

    @Test
    fun toroidalDeltaTakesShortestPathAcrossSeams() {
        assertEquals(40f, ToroidalMath.deltaX(1580f, 20f), 0.01f)
        assertEquals(-40f, ToroidalMath.deltaX(20f, 1580f), 0.01f)
        assertEquals(30f, ToroidalMath.deltaY(1085f, 15f), 0.01f)
        assertEquals(-30f, ToroidalMath.deltaY(15f, 1085f), 0.01f)
        assertEquals(50f, ToroidalMath.dist(1580f, 1085f, 20f, 15f), 0.01f)
    }

    @Test
    fun shortestAngleDeltaWrapsAround360() {
        assertEquals(20f, ToroidalMath.shortestAngleDelta(350f, 10f), 0.01f)
        assertEquals(-20f, ToroidalMath.shortestAngleDelta(10f, 350f), 0.01f)
        assertEquals(90f, ToroidalMath.shortestAngleDelta(270f, 0f), 0.01f)
    }

    @Test
    fun segmentCircleIntersectWorksAcrossWrapSeam() {
        val t = ToroidalMath.segmentCircleIntersectToroidal(
            startX = 1570f,
            startY = 550f,
            segDx = 100f,
            segDy = 0f,
            circleX = 20f,
            circleY = 550f,
            radius = 15f,
        )
        assertTrue("Expected seam intersection in (0, 1), got $t", t in 0.2f..0.5f)
    }

    @Test
    fun gravityCurveMatchesDesignSamplesAndTapersToZero() {
        val g90 = PhysicsAndGravitySystem.gravityAccelMagnitude(90f, 1f, 1f)
        val g150 = PhysicsAndGravitySystem.gravityAccelMagnitude(150f, 1f, 1f)
        val g260 = PhysicsAndGravitySystem.gravityAccelMagnitude(260f, 1f, 1f)
        val g460 = PhysicsAndGravitySystem.gravityAccelMagnitude(460f, 1f, 1f)

        assertTrue("g(90) should be ~285, got $g90", g90 in 270f..300f)
        assertTrue("g(150) should be ~95, got $g150", g150 in 88f..102f)
        assertTrue("g(260) should be ~24, got $g260", g260 in 20f..28f)
        assertEquals(0f, g460, 0.001f)
    }

    @Test
    fun mirageSkiffIsImmuneToGravityWellAndBrakesRapidly() {
        val ship = ShipState(slot = 0, shipId = ShipId.MIRAGE).apply {
            x = ToroidalMath.PLANET_X + 120f
            y = ToroidalMath.PLANET_Y
            vx = 200f
            vy = 0f
        }
        val events = mutableListOf<SimEvent>()
        repeat(30) {
            PhysicsAndGravitySystem.stepShipKinematics(ship, ControlInput(), OrbitEngine.STEP, 1f, 1f, events)
        }
        assertEquals(0f, ship.vy, 0.001f)
        assertTrue("Mirage should brake below 60 u/s in 0.5s, got ${ship.vx}", ship.vx < 60f)
    }

    @Test
    fun gravityWhipBoostExceedsEngineMaxSpeedAndEmitsEvent() {
        val ship = ShipState(slot = 0, shipId = ShipId.VANGUARD).apply {
            // Skim the Whip Ring with thrust at periapsis (Oberth slingshot), then coast out past r = 170
            x = ToroidalMath.PLANET_X + 100f
            y = ToroidalMath.PLANET_Y - 35f
            vx = 40f
            vy = 235f
            angleDeg = 75f
        }
        val events = mutableListOf<SimEvent>()
        var peakSpeed = 0f
        var whipEmitted = false
        repeat(90) { tick ->
            // Thrust through periapsis for 0.35s, then release thrust to coast out with slingshot momentum
            val thrusting = tick < 22
            PhysicsAndGravitySystem.stepShipKinematics(ship, ControlInput(thrust = thrusting), OrbitEngine.STEP, 1f, 1f, events)
            val spd = sqrt(ship.vx * ship.vx + ship.vy * ship.vy)
            if (spd > peakSpeed) peakSpeed = spd
            if (events.any { it is SimEvent.GravityWhipBoost }) whipEmitted = true
        }
        assertTrue("Peak speed ($peakSpeed) should exceed Vanguard maxSpeed (235) by >18%", peakSpeed >= 235f * 1.18f)
        assertTrue("Expected GravityWhipBoost event when exiting whip ring at high speed", whipEmitted)
    }

    @Test
    fun openSpaceThrustDecaysExcessSpeedInsteadOfAccelerating() {
        val spec = ShipCatalog.specOf(ShipId.VANGUARD)
        val initialSpeed = spec.maxSpeed + 5f
        val ship = ShipState(slot = 0, shipId = ShipId.VANGUARD).apply {
            // Well outside GRAVITY_MAX_RADIUS (460 u) from planet (800, 550)
            x = 120f
            y = 120f
            vx = initialSpeed
            vy = 0f
            angleDeg = 0f
        }
        val events = mutableListOf<SimEvent>()
        var peakSpeed = initialSpeed
        repeat(120) {
            PhysicsAndGravitySystem.stepShipKinematics(ship, ControlInput(thrust = true), OrbitEngine.STEP, 1f, 1f, events)
            val spd = sqrt(ship.vx * ship.vx + ship.vy * ship.vy)
            if (spd > peakSpeed) peakSpeed = spd
        }
        val finalSpeed = sqrt(ship.vx * ship.vx + ship.vy * ship.vy)
        assertTrue(
            "Open-space thrust must not accelerate above initial overspeed ($initialSpeed), peaked at $peakSpeed",
            peakSpeed <= initialSpeed + 0.01f,
        )
        assertTrue(
            "Open-space excess speed should decay back toward maxSpeed (${spec.maxSpeed}), ended at $finalSpeed",
            finalSpeed < spec.maxSpeed + 1.5f,
        )
    }

    @Test
    fun planetBounceDeals2CrewDamageAndGrantsGraceWindow() {
        val ship = ShipState(slot = 0, shipId = ShipId.VANGUARD).apply {
            x = ToroidalMath.PLANET_X + PhysicsAndGravitySystem.PLANET_RADIUS + 18f
            y = ToroidalMath.PLANET_Y
            vx = -120f
            vy = 0f
            crew = 20
        }
        val events = mutableListOf<SimEvent>()
        PhysicsAndGravitySystem.resolveShipPlanetCollision(ship, events)
        assertEquals(18, ship.crew)
        assertTrue("Bounce speed should be >= 195 u/s, got ${ship.vx}", ship.vx >= 195f)
        assertTrue(events.any { it is SimEvent.PlanetBounce && it.damage == 2 })

        // Immediate second collision inside 0.45s grace must not deal extra damage
        ship.x = ToroidalMath.PLANET_X + PhysicsAndGravitySystem.PLANET_RADIUS + 10f
        PhysicsAndGravitySystem.resolveShipPlanetCollision(ship, events)
        assertEquals(18, ship.crew)
    }

    @Test
    fun aegisShieldBlocksPlanetBounceDamage() {
        val ship = ShipState(slot = 0, shipId = ShipId.AEGIS).apply {
            x = ToroidalMath.PLANET_X + PhysicsAndGravitySystem.PLANET_RADIUS + 10f
            y = ToroidalMath.PLANET_Y
            vx = -150f
            vy = 0f
            crew = 20
            shieldTimer = 0.30f
        }
        val events = mutableListOf<SimEvent>()
        PhysicsAndGravitySystem.resolveShipPlanetCollision(ship, events)
        assertEquals(20, ship.crew)
        assertTrue(events.any { it is SimEvent.PlanetBounce && it.damage == 0 })
        assertTrue(events.any { it is SimEvent.ShieldBlocked })
    }
}
