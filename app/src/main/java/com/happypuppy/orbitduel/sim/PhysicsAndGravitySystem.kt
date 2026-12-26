package com.happypuppy.orbitduel.sim

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Pure-Kotlin physics, central gravity well, Gravity Whip slingshot momentum,
 * planet collisions, asteroid drift/bounces, and Gravity Surge / Overload rules.
 * Zero android.* or com.badlogic.gdx.* imports.
 */
object PhysicsAndGravitySystem {
    const val PLANET_RADIUS = 58f
    const val GRAVITY_MAX_RADIUS = 460f
    const val GRAVITY_SOFTEN_MIN_D = 76f
    const val GRAVITY_MU = 2_400_000f
    const val WHIP_RING_INNER = 82f
    const val WHIP_RING_OUTER = 155f
    const val WHIP_EXIT_RADIUS = 170f
    const val WHIP_SPEED_RATIO = 1.18f
    const val WHIP_EVENT_COOLDOWN_SEC = 1.5f
    const val WHIP_TRAIL_SEC = 0.85f

    const val STANDARD_DRAG_PER_SEC = 0.965f
    const val MIRAGE_DRAG_PER_SEC = 0.06f
    const val SLINGSHOT_COAST_DECAY = 0.72f
    const val SLINGSHOT_THRUST_DECAY = 0.35f
    const val HARD_SPEED_CAP = 680f

    const val PLANET_BOUNCE_MIN_SPEED = 195f
    const val PLANET_IMPACT_DAMAGE = 2
    const val PLANET_GRACE_SEC = 0.45f

    const val ASTEROID_GRAVITY_SCALE = 0.25f
    const val ASTEROID_DAMAGE_MIN_CLOSING_SPEED = 185f
    const val ASTEROID_GRACE_SEC = 0.35f
    const val ASTEROID_RESPAWN_DELAY_SEC = 6.0f
    const val ASTEROID_RESPAWN_MIN_CLEARANCE = 240f

    const val SURGE_WARNING_TIME_SEC = 75.0f
    const val SURGE_START_TIME_SEC = 90.0f
    const val SURGE_RAMP_DURATION_SEC = 20.0f
    const val SURGE_MAX_GRAVITY_MULT = 1.85f
    const val SURGE_REGEN_MULT = 1.35f
    const val SURGE_FLARE_INTERVAL_SEC = 8.0f
    const val SURGE_FLARE_OUTER_NUDGE_RADIUS = 320f
    const val SURGE_FLARE_NUDGE_SPEED = 45f
    const val OVERLOAD_START_TIME_SEC = 135.0f

    const val SHIELD_REPEL_SPEED = 140f

    /**
     * Computes gravitational acceleration magnitude at distance [d] from central planet.
     */
    fun gravityAccelMagnitude(
        d: Float,
        gravityScale: Float,
        surgeGravityMultiplier: Float,
    ): Float {
        if (gravityScale <= 0f || d >= GRAVITY_MAX_RADIUS) return 0f
        val ratio = d / GRAVITY_MAX_RADIUS
        val taper = 1f - ratio * ratio
        val dClamped = max(d, GRAVITY_SOFTEN_MIN_D)
        return (GRAVITY_MU / (dClamped * dClamped)) * taper * surgeGravityMultiplier * gravityScale
    }

    fun surgeGravityMultiplier(roundClockSec: Float): Float {
        if (roundClockSec < SURGE_START_TIME_SEC) return 1.0f
        val t = ((roundClockSec - SURGE_START_TIME_SEC) / SURGE_RAMP_DURATION_SEC).coerceIn(0f, 1f)
        return 1.0f + (SURGE_MAX_GRAVITY_MULT - 1.0f) * t
    }

    fun surgeRegenMultiplier(roundClockSec: Float): Float =
        if (roundClockSec >= SURGE_START_TIME_SEC) SURGE_REGEN_MULT else 1.0f

    fun scaleOverloadDamage(baseDamage: Int, roundClockSec: Float): Int {
        if (baseDamage <= 0 || roundClockSec < OVERLOAD_START_TIME_SEC) return baseDamage
        val boosted = kotlin.math.ceil(baseDamage * 1.5).toInt()
        return max(boosted, baseDamage + 1)
    }

    fun stepShipKinematics(
        ship: ShipState,
        input: ControlInput,
        dt: Float,
        surgeGravityMultiplier: Float,
        surgeRegenMultiplier: Float,
        events: MutableList<SimEvent>,
    ) {
        if (!ship.alive) return
        val spec = ship.spec()

        // Tick timers
        ship.primaryCooldown = (ship.primaryCooldown - dt).coerceAtLeast(0f)
        ship.specialCooldown = (ship.specialCooldown - dt).coerceAtLeast(0f)
        ship.shieldTimer = (ship.shieldTimer - dt).coerceAtLeast(0f)
        ship.phaseInvulnTimer = (ship.phaseInvulnTimer - dt).coerceAtLeast(0f)
        ship.planetGraceTimer = (ship.planetGraceTimer - dt).coerceAtLeast(0f)
        ship.asteroidGraceTimer = (ship.asteroidGraceTimer - dt).coerceAtLeast(0f)
        ship.whipCooldownTimer = (ship.whipCooldownTimer - dt).coerceAtLeast(0f)
        ship.whipTrailTimer = (ship.whipTrailTimer - dt).coerceAtLeast(0f)
        ship.hitFlashTimer = (ship.hitFlashTimer - dt).coerceAtLeast(0f)
        ship.tickSnares(dt)

        // Energy regeneration
        ship.energy = (ship.energy + spec.energyRegenPerSec * surgeRegenMultiplier * dt)
            .coerceIn(0f, ship.maxEnergy)

        // Rotation & thrust resolution (supports both directional stick and classic buttons)
        val effTurnRate = ship.effectiveTurnRate()
        var effectiveThrust = input.thrust
        val aimAngle = input.aimAngleDeg
        if (aimAngle != null && input.aimMagnitude > 0.12f) {
            ship.lastSpecialHint = aimAngle
            val delta = ToroidalMath.shortestAngleDelta(ship.angleDeg, aimAngle)
            val maxTurn = effTurnRate * dt
            ship.angleDeg = ToroidalMath.normalizeAngleDeg(
                ship.angleDeg + delta.coerceIn(-maxTurn, maxTurn),
            )
            // Twin-Thumb rule: thrust when stick > 0.28 and heading error <= 68 deg
            val remainingDelta = abs(ToroidalMath.shortestAngleDelta(ship.angleDeg, aimAngle))
            effectiveThrust = input.aimMagnitude > 0.28f && remainingDelta <= 68f
        } else {
            ship.lastSpecialHint = null
            if (input.rotateDir != 0f) {
                ship.angleDeg = ToroidalMath.normalizeAngleDeg(
                    ship.angleDeg + input.rotateDir.coerceIn(-1f, 1f) * effTurnRate * dt,
                )
            }
        }
        ship.thrusting = effectiveThrust

        val effMaxSpeed = ship.effectiveMaxSpeed()
        val effAccel = ship.effectiveAccel()

        val prevDistToPlanet = ToroidalMath.dist(ship.x, ship.y, ToroidalMath.PLANET_X, ToroidalMath.PLANET_Y)
        val inWhipZone = spec.gravityScale > 0f && prevDistToPlanet <= WHIP_RING_OUTER

        // 1. Engine thrust: outside the Whip Ring, thrust cannot accelerate past max(effMaxSpeed, preSpeed)
        //    so excess/snared speed decays cleanly instead of running away.
        val preSpeed = sqrt(ship.vx * ship.vx + ship.vy * ship.vy)
        if (effectiveThrust) {
            val fx = ToroidalMath.cosDeg(ship.angleDeg)
            val fy = ToroidalMath.sinDeg(ship.angleDeg)
            val nx = ship.vx + fx * effAccel * dt
            val ny = ship.vy + fy * effAccel * dt
            val newSpeed = sqrt(nx * nx + ny * ny)
            val speedCap = if (inWhipZone) HARD_SPEED_CAP else max(effMaxSpeed, preSpeed)
            if (newSpeed > speedCap && newSpeed > 1e-4f) {
                val s = speedCap / newSpeed
                ship.vx = nx * s
                ship.vy = ny * s
            } else {
                ship.vx = nx
                ship.vy = ny
            }
        }

        // 2. Excess speed decay above effMaxSpeed (Gravity Whip rule:
        //    Inside the Whip Ring, thrust builds Oberth slingshot momentum without premature thrust decay.)
        val postThrustSpeed = sqrt(ship.vx * ship.vx + ship.vy * ship.vy)
        if (postThrustSpeed > effMaxSpeed && postThrustSpeed > 1e-4f) {
            val excess = postThrustSpeed - effMaxSpeed
            val decayBase = if (effectiveThrust && !inWhipZone) SLINGSHOT_THRUST_DECAY else SLINGSHOT_COAST_DECAY
            val newExcess = excess * decayBase.toDouble().pow(dt.toDouble()).toFloat()
            val targetSpeed = effMaxSpeed + newExcess
            val s = targetSpeed / postThrustSpeed
            ship.vx *= s
            ship.vy *= s
        } else if (!effectiveThrust || spec.dragPerSec < 0.5f) {
            // Standard subtle inertial drag (or Mirage active micro-thruster stop-on-a-dime braking)
            val dragFactor = spec.dragPerSec.toDouble().pow(dt.toDouble()).toFloat()
            if (!effectiveThrust) {
                ship.vx *= dragFactor
                ship.vy *= dragFactor
            } else if (spec.dragPerSec < 0.5f) {
                // Mirage still has brisk lateral damping while thrusting, keeping high maneuverability
                val latDamp = 0.45.pow(dt.toDouble()).toFloat()
                val fx = ToroidalMath.cosDeg(ship.angleDeg)
                val fy = ToroidalMath.sinDeg(ship.angleDeg)
                val forwardComp = ship.vx * fx + ship.vy * fy
                val latX = ship.vx - fx * forwardComp
                val latY = ship.vy - fy * forwardComp
                ship.vx = fx * forwardComp + latX * latDamp
                ship.vy = fy * forwardComp + latY * latDamp
            }
        }

        // 3. Central gravity well (applied AFTER thrust, never clamped to effMaxSpeed)
        if (spec.gravityScale > 0f) {
            val toPlanetX = ToroidalMath.deltaX(ship.x, ToroidalMath.PLANET_X)
            val toPlanetY = ToroidalMath.deltaY(ship.y, ToroidalMath.PLANET_Y)
            val dist = sqrt(toPlanetX * toPlanetX + toPlanetY * toPlanetY)
            if (dist > 1e-3f && dist < GRAVITY_MAX_RADIUS) {
                val accel = gravityAccelMagnitude(dist, spec.gravityScale, surgeGravityMultiplier)
                ship.vx += (toPlanetX / dist) * accel * dt
                ship.vy += (toPlanetY / dist) * accel * dt
            }
        }

        // 4. Hard anti-tunneling speed cap
        clampHardSpeed(ship)

        // 5. Integrate toroidal position
        ship.x = ToroidalMath.wrapX(ship.x + ship.vx * dt)
        ship.y = ToroidalMath.wrapY(ship.y + ship.vy * dt)

        // 6. Planet collision resolution
        resolveShipPlanetCollision(ship, events)

        // 7. Gravity Whip boost event check (exiting r <= 170 with speed >= 1.18 * effMaxSpeed)
        val newDistToPlanet = ToroidalMath.dist(ship.x, ship.y, ToroidalMath.PLANET_X, ToroidalMath.PLANET_Y)
        val finalSpeed = sqrt(ship.vx * ship.vx + ship.vy * ship.vy)
        if (spec.gravityScale > 0f &&
            prevDistToPlanet <= WHIP_EXIT_RADIUS &&
            newDistToPlanet > WHIP_EXIT_RADIUS &&
            finalSpeed >= effMaxSpeed * WHIP_SPEED_RATIO &&
            ship.whipCooldownTimer <= 0f
        ) {
            ship.whipCooldownTimer = WHIP_EVENT_COOLDOWN_SEC
            ship.whipTrailTimer = WHIP_TRAIL_SEC
            events.add(SimEvent.GravityWhipBoost(ship.slot))
        }
    }

    fun clampHardSpeed(ship: ShipState) {
        val speedSq = ship.vx * ship.vx + ship.vy * ship.vy
        if (speedSq > HARD_SPEED_CAP * HARD_SPEED_CAP) {
            val s = HARD_SPEED_CAP / sqrt(speedSq)
            ship.vx *= s
            ship.vy *= s
        }
    }

    fun resolveShipPlanetCollision(ship: ShipState, events: MutableList<SimEvent>) {
        val dx = ToroidalMath.deltaX(ToroidalMath.PLANET_X, ship.x)
        val dy = ToroidalMath.deltaY(ToroidalMath.PLANET_Y, ship.y)
        val dist = sqrt(dx * dx + dy * dy)
        val minDist = PLANET_RADIUS + ship.spec().hullRadius
        if (dist >= minDist) return

        val nx: Float
        val ny: Float
        if (dist > 1e-4f) {
            nx = dx / dist
            ny = dy / dist
        } else {
            nx = 1f
            ny = 0f
        }

        ship.x = ToroidalMath.wrapX(ToroidalMath.PLANET_X + nx * (minDist + 2f))
        ship.y = ToroidalMath.wrapY(ToroidalMath.PLANET_Y + ny * (minDist + 2f))

        val vRad = ship.vx * nx + ship.vy * ny
        val vTanX = ship.vx - nx * vRad
        val vTanY = ship.vy - ny * vRad
        val outRad = max(abs(vRad) * 0.75f, PLANET_BOUNCE_MIN_SPEED)
        ship.vx = vTanX * 0.75f + nx * outRad
        ship.vy = vTanY * 0.75f + ny * outRad
        clampHardSpeed(ship)

        if (ship.planetGraceTimer <= 0f) {
            val appliedDamage = if (ship.isShieldActive() || ship.isPhaseInvulnerable()) {
                if (ship.isShieldActive()) {
                    events.add(SimEvent.ShieldBlocked(ship.slot, ship.x, ship.y))
                }
                0
            } else {
                PLANET_IMPACT_DAMAGE
            }
            ship.planetGraceTimer = PLANET_GRACE_SEC
            if (appliedDamage > 0) {
                ship.crew = (ship.crew - appliedDamage).coerceAtLeast(0)
                ship.hitFlashTimer = 0.16f
            }
            events.add(SimEvent.PlanetBounce(ship.slot, appliedDamage, ship.x, ship.y))
        }
    }

    fun resolveShipVsShipCollision(a: ShipState, b: ShipState, events: MutableList<SimEvent>) {
        if (!a.alive || !b.alive) return
        if (a.isPhaseInvulnerable() || b.isPhaseInvulnerable()) return

        val dx = ToroidalMath.deltaX(a.x, b.x)
        val dy = ToroidalMath.deltaY(a.y, b.y)
        val dist = sqrt(dx * dx + dy * dy)
        val ra = if (a.isShieldActive()) WeaponAndSpecialSystem.AEGIS_SHIELD_RADIUS else a.spec().hullRadius
        val rb = if (b.isShieldActive()) WeaponAndSpecialSystem.AEGIS_SHIELD_RADIUS else b.spec().hullRadius
        val minSep = ra + rb + 2f
        if (dist >= minSep) return

        val nx = if (dist > 1e-4f) dx / dist else 1f
        val ny = if (dist > 1e-4f) dy / dist else 0f

        val ma = a.spec().mass
        val mb = b.spec().mass
        val invTotal = 1f / (ma + mb)
        val overlap = minSep - dist
        a.x = ToroidalMath.wrapX(a.x - nx * overlap * (mb * invTotal))
        a.y = ToroidalMath.wrapY(a.y - ny * overlap * (mb * invTotal))
        b.x = ToroidalMath.wrapX(b.x + nx * overlap * (ma * invTotal))
        b.y = ToroidalMath.wrapY(b.y + ny * overlap * (ma * invTotal))

        val rvx = b.vx - a.vx
        val rvy = b.vy - a.vy
        val velAlongNormal = rvx * nx + rvy * ny
        if (velAlongNormal < 0f) {
            val restitution = 0.85f
            val j = -(1f + restitution) * velAlongNormal / (1f / ma + 1f / mb)
            a.vx -= (j / ma) * nx
            a.vy -= (j / ma) * ny
            b.vx += (j / mb) * nx
            b.vy += (j / mb) * ny
        }

        // Active Aegis Shield adds repulsion push to touching enemy ship
        if (a.isShieldActive()) {
            b.vx += nx * SHIELD_REPEL_SPEED
            b.vy += ny * SHIELD_REPEL_SPEED
            events.add(SimEvent.ShieldBlocked(a.slot, a.x + nx * ra, a.y + ny * ra))
        }
        if (b.isShieldActive()) {
            a.vx -= nx * SHIELD_REPEL_SPEED
            a.vy -= ny * SHIELD_REPEL_SPEED
            events.add(SimEvent.ShieldBlocked(b.slot, b.x - nx * rb, b.y - ny * rb))
        }

        clampHardSpeed(a)
        clampHardSpeed(b)
    }

    fun stepAsteroid(
        asteroid: AsteroidState,
        dt: Float,
        surgeGravityMultiplier: Float,
        surgeActive: Boolean,
        ships: Array<ShipState>,
        rng: SplitMix64,
    ) {
        if (!asteroid.active) {
            if (!surgeActive) {
                asteroid.respawnTimer -= dt
                if (asteroid.respawnTimer <= 0f) {
                    respawnAsteroid(asteroid, ships, rng)
                }
            }
            return
        }

        // Gentle gravity pull (0.25x)
        val toPlanetX = ToroidalMath.deltaX(asteroid.x, ToroidalMath.PLANET_X)
        val toPlanetY = ToroidalMath.deltaY(asteroid.y, ToroidalMath.PLANET_Y)
        val dist = sqrt(toPlanetX * toPlanetX + toPlanetY * toPlanetY)
        if (dist > 1e-3f && dist < GRAVITY_MAX_RADIUS) {
            val accel = gravityAccelMagnitude(dist, ASTEROID_GRAVITY_SCALE, surgeGravityMultiplier)
            asteroid.vx += (toPlanetX / dist) * accel * dt
            asteroid.vy += (toPlanetY / dist) * accel * dt
        }

        val speed = sqrt(asteroid.vx * asteroid.vx + asteroid.vy * asteroid.vy)
        if (speed > 220f) {
            val s = 220f / speed
            asteroid.vx *= s
            asteroid.vy *= s
        }

        asteroid.x = ToroidalMath.wrapX(asteroid.x + asteroid.vx * dt)
        asteroid.y = ToroidalMath.wrapY(asteroid.y + asteroid.vy * dt)
        asteroid.angleDeg = ToroidalMath.normalizeAngleDeg(asteroid.angleDeg + asteroid.spinDegPerSec * dt)

        // Elastic bounce off planet (no damage)
        val pDx = ToroidalMath.deltaX(ToroidalMath.PLANET_X, asteroid.x)
        val pDy = ToroidalMath.deltaY(ToroidalMath.PLANET_Y, asteroid.y)
        val pDist = sqrt(pDx * pDx + pDy * pDy)
        val minP = PLANET_RADIUS + asteroid.radius
        if (pDist < minP) {
            val nx = if (pDist > 1e-4f) pDx / pDist else 1f
            val ny = if (pDist > 1e-4f) pDy / pDist else 0f
            asteroid.x = ToroidalMath.wrapX(ToroidalMath.PLANET_X + nx * (minP + 2f))
            asteroid.y = ToroidalMath.wrapY(ToroidalMath.PLANET_Y + ny * (minP + 2f))
            val vRad = asteroid.vx * nx + asteroid.vy * ny
            if (vRad < 0f) {
                asteroid.vx -= 2f * vRad * nx
                asteroid.vy -= 2f * vRad * ny
            }
            val newRad = asteroid.vx * nx + asteroid.vy * ny
            if (newRad < 65f) {
                asteroid.vx += nx * (65f - newRad)
                asteroid.vy += ny * (65f - newRad)
            }
        }
    }

    fun resolveShipVsAsteroidCollision(
        ship: ShipState,
        asteroid: AsteroidState,
        events: MutableList<SimEvent>,
    ) {
        if (!ship.alive || !asteroid.active || ship.isPhaseInvulnerable()) return
        val dx = ToroidalMath.deltaX(asteroid.x, ship.x)
        val dy = ToroidalMath.deltaY(asteroid.y, ship.y)
        val dist = sqrt(dx * dx + dy * dy)
        val shipR = if (ship.isShieldActive()) WeaponAndSpecialSystem.AEGIS_SHIELD_RADIUS else ship.spec().hullRadius
        val minSep = shipR + asteroid.radius
        if (dist >= minSep) return

        val nx = if (dist > 1e-4f) dx / dist else 1f
        val ny = if (dist > 1e-4f) dy / dist else 0f

        val mShip = ship.spec().mass
        val mRock = asteroid.mass
        val invTotal = 1f / (mShip + mRock)
        val overlap = minSep - dist + 1f
        ship.x = ToroidalMath.wrapX(ship.x + nx * overlap * (mRock * invTotal))
        ship.y = ToroidalMath.wrapY(ship.y + ny * overlap * (mRock * invTotal))
        asteroid.x = ToroidalMath.wrapX(asteroid.x - nx * overlap * (mShip * invTotal))
        asteroid.y = ToroidalMath.wrapY(asteroid.y - ny * overlap * (mShip * invTotal))

        val rvx = ship.vx - asteroid.vx
        val rvy = ship.vy - asteroid.vy
        val closingSpeed = -(rvx * nx + rvy * ny) // positive when approaching

        if (closingSpeed > 0f) {
            val restitution = 0.8f
            val j = (1f + restitution) * closingSpeed / (1f / mShip + 1f / mRock)
            ship.vx += (j / mShip) * nx
            ship.vy += (j / mShip) * ny
            asteroid.vx -= (j / mRock) * nx
            asteroid.vy -= (j / mRock) * ny
        }
        clampHardSpeed(ship)

        if (closingSpeed >= ASTEROID_DAMAGE_MIN_CLOSING_SPEED && ship.asteroidGraceTimer <= 0f) {
            ship.asteroidGraceTimer = ASTEROID_GRACE_SEC
            if (ship.isShieldActive()) {
                events.add(SimEvent.ShieldBlocked(ship.slot, ship.x, ship.y))
            } else {
                ship.crew = (ship.crew - 1).coerceAtLeast(0)
                ship.hitFlashTimer = 0.14f
                events.add(SimEvent.ShipHit(ship.slot, 1, ship.x, ship.y))
            }
        }
    }

    fun respawnAsteroid(asteroid: AsteroidState, ships: Array<ShipState>, rng: SplitMix64) {
        var bestX = 120f
        var bestY = 120f
        for (attempt in 0 until 24) {
            val edge = rng.nextInt(4)
            val cx = when (edge) {
                0 -> rng.nextRange(40f, ToroidalMath.WORLD_W - 40f)
                1 -> rng.nextRange(40f, ToroidalMath.WORLD_W - 40f)
                2 -> rng.nextRange(40f, 160f)
                else -> rng.nextRange(ToroidalMath.WORLD_W - 160f, ToroidalMath.WORLD_W - 40f)
            }
            val cy = when (edge) {
                0 -> rng.nextRange(40f, 150f)
                1 -> rng.nextRange(ToroidalMath.WORLD_H - 150f, ToroidalMath.WORLD_H - 40f)
                else -> rng.nextRange(40f, ToroidalMath.WORLD_H - 40f)
            }
            val dPlanet = ToroidalMath.dist(cx, cy, ToroidalMath.PLANET_X, ToroidalMath.PLANET_Y)
            val d0 = ToroidalMath.dist(cx, cy, ships[0].x, ships[0].y)
            val d1 = ToroidalMath.dist(cx, cy, ships[1].x, ships[1].y)
            if (dPlanet >= ASTEROID_RESPAWN_MIN_CLEARANCE &&
                d0 >= ASTEROID_RESPAWN_MIN_CLEARANCE &&
                d1 >= ASTEROID_RESPAWN_MIN_CLEARANCE
            ) {
                bestX = cx
                bestY = cy
                break
            }
        }
        val speed = rng.nextRange(38f, 72f)
        val dir = rng.nextRange(0f, 360f)
        val spinSign = if (rng.nextInt(2) == 0) 1f else -1f
        asteroid.x = ToroidalMath.wrapX(bestX)
        asteroid.y = ToroidalMath.wrapY(bestY)
        asteroid.vx = ToroidalMath.cosDeg(dir) * speed
        asteroid.vy = ToroidalMath.sinDeg(dir) * speed
        asteroid.angleDeg = rng.nextRange(0f, 360f)
        asteroid.spinDegPerSec = spinSign * rng.nextRange(25f, 70f)
        asteroid.hp = asteroid.maxHp
        asteroid.active = true
        asteroid.respawnTimer = 0f
    }

    fun applySolarFlareNudge(ships: Array<ShipState>) {
        for (ship in ships) {
            if (!ship.alive || ship.spec().gravityScale <= 0f) continue
            val dx = ToroidalMath.deltaX(ship.x, ToroidalMath.PLANET_X)
            val dy = ToroidalMath.deltaY(ship.y, ToroidalMath.PLANET_Y)
            val dist = sqrt(dx * dx + dy * dy)
            if (dist > SURGE_FLARE_OUTER_NUDGE_RADIUS && dist > 1e-3f) {
                ship.vx += (dx / dist) * SURGE_FLARE_NUDGE_SPEED
                ship.vy += (dy / dist) * SURGE_FLARE_NUDGE_SPEED
                clampHardSpeed(ship)
            }
        }
    }
}
