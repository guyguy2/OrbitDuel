package com.happypuppy.orbitduel.sim

import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Pure-Kotlin weapon, special ability, projectile, drone, and hitscan beam system
 * for all 6 asymmetric Orbit Duel ships.
 * Zero android.* or com.badlogic.gdx.* imports.
 */
object WeaponAndSpecialSystem {
    // Vanguard Cruiser
    const val VANGUARD_TORPEDO_MAX_ACTIVE = 2
    const val VANGUARD_TORPEDO_SPEED = 315f
    const val VANGUARD_TORPEDO_TURN_DEG = 135f
    const val VANGUARD_TORPEDO_TTL = 3.4f
    const val VANGUARD_TORPEDO_RADIUS = 7f
    const val VANGUARD_TORPEDO_DAMAGE = 4
    const val VANGUARD_TORPEDO_KNOCKBACK = 95f
    const val VANGUARD_PD_RANGE = 195f
    const val VANGUARD_PD_FX_TTL = 0.12f

    // Aegis Interceptor
    const val AEGIS_ION_OFFSET = 11f
    const val AEGIS_ION_SPEED = 560f
    const val AEGIS_ION_TTL = 0.58f
    const val AEGIS_ION_RADIUS = 5f
    const val AEGIS_ION_DAMAGE = 1
    const val AEGIS_SHIELD_ACTIVE_SEC = 0.38f
    const val AEGIS_SHIELD_RADIUS = 26f

    // Titan Carrier
    const val TITAN_LANCE_SPEED = 460f
    const val TITAN_LANCE_TTL = 1.35f
    const val TITAN_LANCE_RADIUS = 10f
    const val TITAN_LANCE_DAMAGE = 6
    const val TITAN_LANCE_KNOCKBACK = 150f
    const val TITAN_DRONE_MAX_ACTIVE = 6
    const val TITAN_DRONE_SPEED = 290f
    const val TITAN_DRONE_TURN_DEG = 220f
    const val TITAN_DRONE_ORBIT_MIN = 110f
    const val TITAN_DRONE_ORBIT_MAX = 150f
    const val TITAN_DRONE_ZAP_CD = 0.95f
    const val TITAN_DRONE_ZAP_RANGE = 165f
    const val TITAN_DRONE_RETURN_AGE = 6.5f
    const val TITAN_DRONE_MAX_TTL = 9.0f
    const val TITAN_DRONE_RADIUS = 9f

    // Mirage Skiff
    const val MIRAGE_ARC_RANGE = 180f
    const val MIRAGE_ARC_HALF_CONE_DEG = 55f
    const val MIRAGE_ARC_FX_TTL = 0.11f
    const val MIRAGE_ARC_DAMAGE = 1
    const val MIRAGE_BLINK_DIST = 320f
    const val MIRAGE_BLINK_PHASE_SEC = 0.10f
    const val MIRAGE_BLINK_MIN_PLANET_DIST = 113f
    const val MIRAGE_BLINK_MIN_ASTEROID_DIST = 45f

    // Viper Striker
    const val VIPER_DART_SPEED = 580f
    const val VIPER_DART_TTL = 0.62f
    const val VIPER_DART_RADIUS = 4.5f
    const val VIPER_DART_DAMAGE = 1
    const val VIPER_TAIL_MAX_ACTIVE = 3
    const val VIPER_TAIL_SPEED = 270f
    const val VIPER_TAIL_TURN_DEG = 165f
    const val VIPER_TAIL_TTL = 2.35f
    const val VIPER_TAIL_RADIUS = 6.5f
    const val VIPER_TAIL_DAMAGE = 2

    // Leech Frigate
    const val LEECH_BEAM_RANGE = 240f
    const val LEECH_BEAM_ASSIST_DEG = 6f
    const val LEECH_BEAM_FX_TTL = 0.13f
    const val LEECH_BEAM_DAMAGE = 2
    const val LEECH_SNARE_MAX_ACTIVE = 4
    const val LEECH_SNARE_SPEED = 175f
    const val LEECH_SNARE_TURN_DEG = 130f
    const val LEECH_SNARE_TTL = 4.8f
    const val LEECH_SNARE_RADIUS = 8f

    fun tryFirePrimary(
        ship: ShipState,
        enemy: ShipState,
        sim: OrbitSimulation,
    ): Boolean {
        if (!ship.alive || ship.primaryCooldown > 0f) return false
        val spec = ship.spec()
        if (ship.energy < spec.primaryCost) return false

        return when (ship.shipId) {
            ShipId.VANGUARD -> fireVanguardTorpedo(ship, spec, sim)
            ShipId.AEGIS -> fireAegisTwinIon(ship, spec, sim)
            ShipId.TITAN -> fireTitanPlasmaLance(ship, spec, sim)
            ShipId.MIRAGE -> fireMirageArcBeam(ship, enemy, spec, sim)
            ShipId.VIPER -> fireViperDart(ship, spec, sim)
            ShipId.LEECH -> fireLeechFocusedBeam(ship, enemy, spec, sim)
        }
    }

    fun tryFireSpecial(
        ship: ShipState,
        enemy: ShipState,
        input: ControlInput,
        sim: OrbitSimulation,
    ): Boolean {
        if (!ship.alive || ship.specialCooldown > 0f) return false
        val spec = ship.spec()
        if (ship.energy < spec.specialCost) return false

        return when (ship.shipId) {
            ShipId.VANGUARD -> fireVanguardPointDefense(ship, enemy, spec, sim)
            ShipId.AEGIS -> fireAegisShield(ship, spec, sim)
            ShipId.TITAN -> fireTitanMicroDrones(ship, spec, sim)
            ShipId.MIRAGE -> fireMirageBlink(ship, enemy, input, spec, sim)
            ShipId.VIPER -> fireViperTailTorpedo(ship, spec, sim)
            ShipId.LEECH -> fireLeechSnareDrone(ship, spec, sim)
        }
    }

    private fun countActiveProjectiles(sim: OrbitSimulation, ownerSlot: Int, kind: ProjectileKind): Int {
        var count = 0
        for (p in sim.projectiles) {
            if (p.active && p.ownerSlot == ownerSlot && p.kind == kind) count++
        }
        return count
    }

    private fun countActiveDrones(sim: OrbitSimulation, ownerSlot: Int): Int {
        var count = 0
        for (d in sim.drones) {
            if (d.active && d.ownerSlot == ownerSlot) count++
        }
        return count
    }

    private fun fireVanguardTorpedo(ship: ShipState, spec: ShipSpec, sim: OrbitSimulation): Boolean {
        if (countActiveProjectiles(sim, ship.slot, ProjectileKind.VANGUARD_TORPEDO) >= VANGUARD_TORPEDO_MAX_ACTIVE) {
            return false
        }
        val fx = ToroidalMath.cosDeg(ship.angleDeg)
        val fy = ToroidalMath.sinDeg(ship.angleDeg)
        val spawnX = ToroidalMath.wrapX(ship.x + fx * (spec.hullRadius + 8f))
        val spawnY = ToroidalMath.wrapY(ship.y + fy * (spec.hullRadius + 8f))
        sim.spawnProjectile(
            ownerSlot = ship.slot,
            kind = ProjectileKind.VANGUARD_TORPEDO,
            x = spawnX,
            y = spawnY,
            vx = fx * VANGUARD_TORPEDO_SPEED,
            vy = fy * VANGUARD_TORPEDO_SPEED,
            angleDeg = ship.angleDeg,
            radius = VANGUARD_TORPEDO_RADIUS,
            speed = VANGUARD_TORPEDO_SPEED,
            turnRateDeg = VANGUARD_TORPEDO_TURN_DEG,
            damage = VANGUARD_TORPEDO_DAMAGE,
            knockback = VANGUARD_TORPEDO_KNOCKBACK,
            ttl = VANGUARD_TORPEDO_TTL,
            homing = true,
        )
        ship.energy -= spec.primaryCost
        ship.primaryCooldown = spec.primaryCooldown
        sim.events.add(SimEvent.WeaponFired(ship.slot, ShipId.VANGUARD, isSpecial = false))
        return true
    }

    private fun fireVanguardPointDefense(
        ship: ShipState,
        enemy: ShipState,
        spec: ShipSpec,
        sim: OrbitSimulation,
    ): Boolean {
        // Priority 1: nearest hostile ordnance or drone within 195 u (2 dmg instant clear)
        var bestProj: ProjectileState? = null
        var bestProjDist = VANGUARD_PD_RANGE
        for (p in sim.projectiles) {
            if (!p.active || p.ownerSlot == ship.slot) continue
            val d = ToroidalMath.dist(ship.x, ship.y, p.x, p.y)
            if (d <= bestProjDist) {
                bestProjDist = d
                bestProj = p
            }
        }

        var bestDrone: DroneState? = null
        var bestDroneDist = VANGUARD_PD_RANGE
        for (d in sim.drones) {
            if (!d.active || d.ownerSlot == ship.slot) continue
            val dist = ToroidalMath.dist(ship.x, ship.y, d.x, d.y)
            if (dist <= bestDroneDist) {
                bestDroneDist = dist
                bestDrone = d
            }
        }

        val hitOrdnance: Boolean = (bestProj != null || bestDrone != null)
        if (hitOrdnance) {
            val pickDrone = bestDrone != null && (bestProj == null || bestDroneDist < bestProjDist)
            if (pickDrone) {
                val targetDrone = bestDrone
                val dx = ToroidalMath.deltaX(ship.x, targetDrone.x)
                val dy = ToroidalMath.deltaY(ship.y, targetDrone.y)
                val blockedAst = findFirstAsteroidHit(ship.x, ship.y, dx, dy, sim.asteroids)
                if (blockedAst != null) {
                    applyAsteroidBeamHit(ship.slot, BeamKind.VANGUARD_PD, VANGUARD_PD_FX_TTL, ship.x, ship.y, dx, dy, blockedAst, sim)
                } else {
                    targetDrone.hp -= 2
                    if (targetDrone.hp <= 0) {
                        targetDrone.active = false
                        sim.addExplosion(targetDrone.x, targetDrone.y, 18f, 0.24f, isMajor = false)
                    }
                    sim.beams.add(BeamFx(ship.slot, BeamKind.VANGUARD_PD, ship.x, ship.y, ship.x + dx, ship.y + dy, VANGUARD_PD_FX_TTL, VANGUARD_PD_FX_TTL))
                }
            } else if (bestProj != null) {
                val dx = ToroidalMath.deltaX(ship.x, bestProj.x)
                val dy = ToroidalMath.deltaY(ship.y, bestProj.y)
                val blockedAst = findFirstAsteroidHit(ship.x, ship.y, dx, dy, sim.asteroids)
                if (blockedAst != null) {
                    applyAsteroidBeamHit(ship.slot, BeamKind.VANGUARD_PD, VANGUARD_PD_FX_TTL, ship.x, ship.y, dx, dy, blockedAst, sim)
                } else {
                    bestProj.hp -= 2
                    if (bestProj.hp <= 0) {
                        bestProj.active = false
                        sim.addExplosion(bestProj.x, bestProj.y, 16f, 0.22f, isMajor = false)
                    }
                    sim.beams.add(BeamFx(ship.slot, BeamKind.VANGUARD_PD, ship.x, ship.y, ship.x + dx, ship.y + dy, VANGUARD_PD_FX_TTL, VANGUARD_PD_FX_TTL))
                }
            }
            ship.energy -= spec.specialCost
            ship.specialCooldown = spec.specialCooldown
            sim.events.add(SimEvent.WeaponFired(ship.slot, ShipId.VANGUARD, isSpecial = true))
            return true
        }

        // Priority 2: enemy ship within 195 u (1 dmg)
        val enemyDist = ToroidalMath.dist(ship.x, ship.y, enemy.x, enemy.y)
        if (enemy.alive && enemyDist <= VANGUARD_PD_RANGE + enemy.spec().hullRadius) {
            val dx = ToroidalMath.deltaX(ship.x, enemy.x)
            val dy = ToroidalMath.deltaY(ship.y, enemy.y)
            val blockedAst = findFirstAsteroidHit(ship.x, ship.y, dx, dy, sim.asteroids)
            if (blockedAst != null) {
                applyAsteroidBeamHit(ship.slot, BeamKind.VANGUARD_PD, VANGUARD_PD_FX_TTL, ship.x, ship.y, dx, dy, blockedAst, sim)
            } else {
                val dmg = PhysicsAndGravitySystem.scaleOverloadDamage(1, sim.roundClockSec)
                sim.applyDamageToShip(enemy, dmg, enemy.x, enemy.y)
                sim.beams.add(BeamFx(ship.slot, BeamKind.VANGUARD_PD, ship.x, ship.y, ship.x + dx, ship.y + dy, VANGUARD_PD_FX_TTL, VANGUARD_PD_FX_TTL))
            }
            ship.energy -= spec.specialCost
            ship.specialCooldown = spec.specialCooldown
            sim.events.add(SimEvent.WeaponFired(ship.slot, ShipId.VANGUARD, isSpecial = true))
            return true
        }

        // Still allow manual discharge pulse forward if player taps special with no target
        val fx = ToroidalMath.cosDeg(ship.angleDeg)
        val fy = ToroidalMath.sinDeg(ship.angleDeg)
        val dx = fx * (VANGUARD_PD_RANGE * 0.7f)
        val dy = fy * (VANGUARD_PD_RANGE * 0.7f)
        val blockedAst = findFirstAsteroidHit(ship.x, ship.y, dx, dy, sim.asteroids)
        if (blockedAst != null) {
            applyAsteroidBeamHit(ship.slot, BeamKind.VANGUARD_PD, VANGUARD_PD_FX_TTL, ship.x, ship.y, dx, dy, blockedAst, sim)
        } else {
            sim.beams.add(BeamFx(ship.slot, BeamKind.VANGUARD_PD, ship.x, ship.y, ship.x + dx, ship.y + dy, VANGUARD_PD_FX_TTL, VANGUARD_PD_FX_TTL))
        }
        ship.energy -= spec.specialCost
        ship.specialCooldown = spec.specialCooldown
        sim.events.add(SimEvent.WeaponFired(ship.slot, ShipId.VANGUARD, isSpecial = true))
        return true
    }

    private fun fireAegisTwinIon(ship: ShipState, spec: ShipSpec, sim: OrbitSimulation): Boolean {
        val fx = ToroidalMath.cosDeg(ship.angleDeg)
        val fy = ToroidalMath.sinDeg(ship.angleDeg)
        val rx = -fy
        val ry = fx
        val forwardOffset = spec.hullRadius + 6f
        for (side in -1..1 step 2) {
            val sx = ToroidalMath.wrapX(ship.x + fx * forwardOffset + rx * (side * AEGIS_ION_OFFSET))
            val sy = ToroidalMath.wrapY(ship.y + fy * forwardOffset + ry * (side * AEGIS_ION_OFFSET))
            sim.spawnProjectile(
                ownerSlot = ship.slot,
                kind = ProjectileKind.AEGIS_ION_BOLT,
                x = sx,
                y = sy,
                vx = fx * AEGIS_ION_SPEED,
                vy = fy * AEGIS_ION_SPEED,
                angleDeg = ship.angleDeg,
                radius = AEGIS_ION_RADIUS,
                speed = AEGIS_ION_SPEED,
                turnRateDeg = 0f,
                damage = AEGIS_ION_DAMAGE,
                knockback = 0f,
                ttl = AEGIS_ION_TTL,
                homing = false,
            )
        }
        ship.energy -= spec.primaryCost
        ship.primaryCooldown = spec.primaryCooldown
        sim.events.add(SimEvent.WeaponFired(ship.slot, ShipId.AEGIS, isSpecial = false))
        return true
    }

    private fun fireAegisShield(ship: ShipState, spec: ShipSpec, sim: OrbitSimulation): Boolean {
        ship.energy -= spec.specialCost
        ship.shieldTimer = AEGIS_SHIELD_ACTIVE_SEC
        // Total cycle: 0.38s active + 0.07s minimum gap => 0.45s cooldown
        ship.specialCooldown = spec.specialCooldown
        sim.events.add(SimEvent.ShieldActivated(ship.slot))
        sim.events.add(SimEvent.WeaponFired(ship.slot, ShipId.AEGIS, isSpecial = true))
        return true
    }

    private fun fireTitanPlasmaLance(ship: ShipState, spec: ShipSpec, sim: OrbitSimulation): Boolean {
        val fx = ToroidalMath.cosDeg(ship.angleDeg)
        val fy = ToroidalMath.sinDeg(ship.angleDeg)
        val sx = ToroidalMath.wrapX(ship.x + fx * (spec.hullRadius + 10f))
        val sy = ToroidalMath.wrapY(ship.y + fy * (spec.hullRadius + 10f))
        sim.spawnProjectile(
            ownerSlot = ship.slot,
            kind = ProjectileKind.TITAN_PLASMA_LANCE,
            x = sx,
            y = sy,
            vx = fx * TITAN_LANCE_SPEED,
            vy = fy * TITAN_LANCE_SPEED,
            angleDeg = ship.angleDeg,
            radius = TITAN_LANCE_RADIUS,
            speed = TITAN_LANCE_SPEED,
            turnRateDeg = 0f,
            damage = TITAN_LANCE_DAMAGE,
            knockback = TITAN_LANCE_KNOCKBACK,
            ttl = TITAN_LANCE_TTL,
            homing = false,
        )
        ship.energy -= spec.primaryCost
        ship.primaryCooldown = spec.primaryCooldown
        sim.events.add(SimEvent.WeaponFired(ship.slot, ShipId.TITAN, isSpecial = false))
        return true
    }

    private fun fireTitanMicroDrones(ship: ShipState, spec: ShipSpec, sim: OrbitSimulation): Boolean {
        // Blocked if crew <= 1
        if (ship.crew <= 1) return false
        val activeCount = countActiveDrones(sim, ship.slot)
        val slotsAvailable = TITAN_DRONE_MAX_ACTIVE - activeCount
        if (slotsAvailable <= 0) return false

        val desiredCount = if (ship.crew == 2) 1 else 2
        val launchCount = min(desiredCount, slotsAvailable)
        if (launchCount <= 0 || ship.crew - launchCount < 1) return false

        val fx = ToroidalMath.cosDeg(ship.angleDeg)
        val fy = ToroidalMath.sinDeg(ship.angleDeg)
        val rx = -fy
        val ry = fx

        for (i in 0 until launchCount) {
            val side = if (i == 0) -1f else 1f
            val launchAngle = ToroidalMath.normalizeAngleDeg(ship.angleDeg + side * 65f)
            val lx = ToroidalMath.cosDeg(launchAngle)
            val ly = ToroidalMath.sinDeg(launchAngle)
            val sx = ToroidalMath.wrapX(ship.x + rx * side * (spec.hullRadius + 6f) - fx * 6f)
            val sy = ToroidalMath.wrapY(ship.y + ry * side * (spec.hullRadius + 6f) - fy * 6f)
            sim.spawnDrone(
                ownerSlot = ship.slot,
                x = sx,
                y = sy,
                vx = lx * TITAN_DRONE_SPEED,
                vy = ly * TITAN_DRONE_SPEED,
                angleDeg = launchAngle,
            )
        }

        ship.crew -= launchCount
        ship.energy -= spec.specialCost
        ship.specialCooldown = spec.specialCooldown
        sim.events.add(SimEvent.DroneLaunched(ship.slot, launchCount))
        sim.events.add(SimEvent.WeaponFired(ship.slot, ShipId.TITAN, isSpecial = true))
        return true
    }

    private fun fireMirageArcBeam(
        ship: ShipState,
        enemy: ShipState,
        spec: ShipSpec,
        sim: OrbitSimulation,
    ): Boolean {
        val fx = ToroidalMath.cosDeg(ship.angleDeg)
        val fy = ToroidalMath.sinDeg(ship.angleDeg)
        var targetDx = fx * MIRAGE_ARC_RANGE
        var targetDy = fy * MIRAGE_ARC_RANGE
        var hitEnemy = false

        if (enemy.alive) {
            val dx = ToroidalMath.deltaX(ship.x, enemy.x)
            val dy = ToroidalMath.deltaY(ship.y, enemy.y)
            val dist = sqrt(dx * dx + dy * dy)
            val angleToEnemy = ToroidalMath.angleBetween(ship.x, ship.y, enemy.x, enemy.y)
            val angleErr = abs(ToroidalMath.shortestAngleDelta(ship.angleDeg, angleToEnemy))
            if (dist <= MIRAGE_ARC_RANGE + enemy.spec().hullRadius && angleErr <= MIRAGE_ARC_HALF_CONE_DEG) {
                targetDx = dx
                targetDy = dy
                hitEnemy = true
            }
        }

        val blockedAst = findFirstAsteroidHit(ship.x, ship.y, targetDx, targetDy, sim.asteroids)
        if (blockedAst != null) {
            applyAsteroidBeamHit(ship.slot, BeamKind.MIRAGE_ARC, MIRAGE_ARC_FX_TTL, ship.x, ship.y, targetDx, targetDy, blockedAst, sim)
        } else {
            if (hitEnemy) {
                val dmg = PhysicsAndGravitySystem.scaleOverloadDamage(MIRAGE_ARC_DAMAGE, sim.roundClockSec)
                sim.applyDamageToShip(enemy, dmg, enemy.x, enemy.y)
            }
            sim.beams.add(BeamFx(ship.slot, BeamKind.MIRAGE_ARC, ship.x, ship.y, ship.x + targetDx, ship.y + targetDy, MIRAGE_ARC_FX_TTL, MIRAGE_ARC_FX_TTL))
        }

        ship.energy -= spec.primaryCost
        ship.primaryCooldown = spec.primaryCooldown
        sim.events.add(SimEvent.WeaponFired(ship.slot, ShipId.MIRAGE, isSpecial = false))
        return true
    }

    private fun fireMirageBlink(
        ship: ShipState,
        enemy: ShipState,
        input: ControlInput,
        spec: ShipSpec,
        sim: OrbitSimulation,
    ): Boolean {
        val fromX = ship.x
        val fromY = ship.y
        val hasDirection = (input.aimAngleDeg != null && input.aimMagnitude > 0.20f) || input.thrust || input.rotateDir != 0f
        val desiredAngle = input.aimAngleDeg ?: ship.angleDeg

        var destX: Float
        var destY: Float
        if (hasDirection) {
            val candX = ToroidalMath.wrapX(ship.x + ToroidalMath.cosDeg(desiredAngle) * MIRAGE_BLINK_DIST)
            val candY = ToroidalMath.wrapY(ship.y + ToroidalMath.sinDeg(desiredAngle) * MIRAGE_BLINK_DIST)
            val clamped = clampSafeBlinkDestination(candX, candY, sim.asteroids, sim.rng)
            destX = clamped.first
            destY = clamped.second
        } else {
            val safe = pickSafeRandomBlinkDestination(enemy, sim.asteroids, sim.rng)
            destX = safe.first
            destY = safe.second
        }

        ship.x = destX
        ship.y = destY
        ship.vx = 0f
        ship.vy = 0f
        ship.phaseInvulnTimer = MIRAGE_BLINK_PHASE_SEC
        val shed = ship.shedOneSnare()

        // Break homing missile locks targeting this ship
        for (p in sim.projectiles) {
            if (p.active && p.ownerSlot != ship.slot && p.homing) {
                p.lockBroken = true
            }
        }

        ship.energy -= spec.specialCost
        ship.specialCooldown = spec.specialCooldown
        sim.blinkEffects.add(BlinkFx(ship.slot, fromX, fromY, destX, destY, 0.24f, 0.24f))
        sim.events.add(SimEvent.MirageBlinked(ship.slot, shed))
        sim.events.add(SimEvent.WeaponFired(ship.slot, ShipId.MIRAGE, isSpecial = true))
        return true
    }

    private fun clampSafeBlinkDestination(
        candX: Float,
        candY: Float,
        asteroids: List<AsteroidState>,
        rng: SplitMix64,
    ): Pair<Float, Float> {
        var x = ToroidalMath.wrapX(candX)
        var y = ToroidalMath.wrapY(candY)

        // Push outside planet safe radius >= 113 u
        val pdx = ToroidalMath.deltaX(ToroidalMath.PLANET_X, x)
        val pdy = ToroidalMath.deltaY(ToroidalMath.PLANET_Y, y)
        val pDist = sqrt(pdx * pdx + pdy * pdy)
        if (pDist < MIRAGE_BLINK_MIN_PLANET_DIST) {
            val angle = if (pDist > 1e-3f) {
                ToroidalMath.angleBetween(ToroidalMath.PLANET_X, ToroidalMath.PLANET_Y, x, y)
            } else {
                rng.nextRange(0f, 360f)
            }
            x = ToroidalMath.wrapX(ToroidalMath.PLANET_X + ToroidalMath.cosDeg(angle) * (MIRAGE_BLINK_MIN_PLANET_DIST + 4f))
            y = ToroidalMath.wrapY(ToroidalMath.PLANET_Y + ToroidalMath.sinDeg(angle) * (MIRAGE_BLINK_MIN_PLANET_DIST + 4f))
        }

        // Push clear of active asteroids (>= 45 u)
        for (pass in 0 until 3) {
            for (ast in asteroids) {
                if (!ast.active) continue
                val adx = ToroidalMath.deltaX(ast.x, x)
                val ady = ToroidalMath.deltaY(ast.y, y)
                val aDist = sqrt(adx * adx + ady * ady)
                if (aDist < MIRAGE_BLINK_MIN_ASTEROID_DIST) {
                    val nx = if (aDist > 1e-3f) adx / aDist else 1f
                    val ny = if (aDist > 1e-3f) ady / aDist else 0f
                    x = ToroidalMath.wrapX(ast.x + nx * (MIRAGE_BLINK_MIN_ASTEROID_DIST + 4f))
                    y = ToroidalMath.wrapY(ast.y + ny * (MIRAGE_BLINK_MIN_ASTEROID_DIST + 4f))
                }
            }
            // Re-verify planet clearance after asteroid push
            val rdx = ToroidalMath.deltaX(ToroidalMath.PLANET_X, x)
            val rdy = ToroidalMath.deltaY(ToroidalMath.PLANET_Y, y)
            val rDist = sqrt(rdx * rdx + rdy * rdy)
            if (rDist < MIRAGE_BLINK_MIN_PLANET_DIST) {
                val nx = if (rDist > 1e-3f) rdx / rDist else 1f
                val ny = if (rDist > 1e-3f) rdy / rDist else 0f
                x = ToroidalMath.wrapX(ToroidalMath.PLANET_X + nx * (MIRAGE_BLINK_MIN_PLANET_DIST + 4f))
                y = ToroidalMath.wrapY(ToroidalMath.PLANET_Y + ny * (MIRAGE_BLINK_MIN_PLANET_DIST + 4f))
            }
        }
        return x to y
    }

    private fun pickSafeRandomBlinkDestination(
        enemy: ShipState,
        asteroids: List<AsteroidState>,
        rng: SplitMix64,
    ): Pair<Float, Float> {
        for (attempt in 0 until 24) {
            val angle = rng.nextRange(0f, 360f)
            val dist = rng.nextRange(260f, 480f)
            val cx = ToroidalMath.wrapX(enemy.x + ToroidalMath.cosDeg(angle) * dist)
            val cy = ToroidalMath.wrapY(enemy.y + ToroidalMath.sinDeg(angle) * dist)
            val pDist = ToroidalMath.dist(cx, cy, ToroidalMath.PLANET_X, ToroidalMath.PLANET_Y)
            if (pDist < MIRAGE_BLINK_MIN_PLANET_DIST) continue
            var clear = true
            for (ast in asteroids) {
                if (ast.active && ToroidalMath.dist(cx, cy, ast.x, ast.y) < MIRAGE_BLINK_MIN_ASTEROID_DIST) {
                    clear = false
                    break
                }
            }
            if (clear) return cx to cy
        }
        val fallbackX = ToroidalMath.wrapX(enemy.x + 340f)
        val fallbackY = ToroidalMath.wrapY(enemy.y + 180f)
        return clampSafeBlinkDestination(fallbackX, fallbackY, asteroids, rng)
    }

    private fun fireViperDart(ship: ShipState, spec: ShipSpec, sim: OrbitSimulation): Boolean {
        val fx = ToroidalMath.cosDeg(ship.angleDeg)
        val fy = ToroidalMath.sinDeg(ship.angleDeg)
        val sx = ToroidalMath.wrapX(ship.x + fx * (spec.hullRadius + 6f))
        val sy = ToroidalMath.wrapY(ship.y + fy * (spec.hullRadius + 6f))
        sim.spawnProjectile(
            ownerSlot = ship.slot,
            kind = ProjectileKind.VIPER_DART,
            x = sx,
            y = sy,
            vx = fx * VIPER_DART_SPEED,
            vy = fy * VIPER_DART_SPEED,
            angleDeg = ship.angleDeg,
            radius = VIPER_DART_RADIUS,
            speed = VIPER_DART_SPEED,
            turnRateDeg = 0f,
            damage = VIPER_DART_DAMAGE,
            knockback = 0f,
            ttl = VIPER_DART_TTL,
            homing = false,
        )
        ship.energy -= spec.primaryCost
        ship.primaryCooldown = spec.primaryCooldown
        sim.events.add(SimEvent.WeaponFired(ship.slot, ShipId.VIPER, isSpecial = false))
        return true
    }

    private fun fireViperTailTorpedo(ship: ShipState, spec: ShipSpec, sim: OrbitSimulation): Boolean {
        if (countActiveProjectiles(sim, ship.slot, ProjectileKind.VIPER_TAIL_TORPEDO) >= VIPER_TAIL_MAX_ACTIVE) {
            return false
        }
        val aftAngle = ToroidalMath.normalizeAngleDeg(ship.angleDeg + 180f)
        val fx = ToroidalMath.cosDeg(aftAngle)
        val fy = ToroidalMath.sinDeg(aftAngle)
        val sx = ToroidalMath.wrapX(ship.x + fx * (spec.hullRadius + 8f))
        val sy = ToroidalMath.wrapY(ship.y + fy * (spec.hullRadius + 8f))
        sim.spawnProjectile(
            ownerSlot = ship.slot,
            kind = ProjectileKind.VIPER_TAIL_TORPEDO,
            x = sx,
            y = sy,
            vx = fx * VIPER_TAIL_SPEED,
            vy = fy * VIPER_TAIL_SPEED,
            angleDeg = aftAngle,
            radius = VIPER_TAIL_RADIUS,
            speed = VIPER_TAIL_SPEED,
            turnRateDeg = VIPER_TAIL_TURN_DEG,
            damage = VIPER_TAIL_DAMAGE,
            knockback = 25f,
            ttl = VIPER_TAIL_TTL,
            homing = true,
        )
        ship.energy -= spec.specialCost
        ship.specialCooldown = spec.specialCooldown
        sim.events.add(SimEvent.WeaponFired(ship.slot, ShipId.VIPER, isSpecial = true))
        return true
    }

    private fun fireLeechFocusedBeam(
        ship: ShipState,
        enemy: ShipState,
        spec: ShipSpec,
        sim: OrbitSimulation,
    ): Boolean {
        var beamAngle = ship.angleDeg
        var hitEnemy = false
        var segDx = ToroidalMath.cosDeg(beamAngle) * LEECH_BEAM_RANGE
        var segDy = ToroidalMath.sinDeg(beamAngle) * LEECH_BEAM_RANGE

        if (enemy.alive) {
            val dx = ToroidalMath.deltaX(ship.x, enemy.x)
            val dy = ToroidalMath.deltaY(ship.y, enemy.y)
            val dist = sqrt(dx * dx + dy * dy)
            val angleToEnemy = ToroidalMath.angleBetween(ship.x, ship.y, enemy.x, enemy.y)
            val err = abs(ToroidalMath.shortestAngleDelta(ship.angleDeg, angleToEnemy))
            if (dist <= LEECH_BEAM_RANGE + enemy.spec().hullRadius && err <= LEECH_BEAM_ASSIST_DEG) {
                // Soft +-6 deg touch aim assist snaps cleanly to center
                beamAngle = angleToEnemy
                segDx = dx
                segDy = dy
                hitEnemy = true
            } else {
                val tEnemy = ToroidalMath.segmentCircleIntersectToroidal(
                    ship.x, ship.y, segDx, segDy, enemy.x, enemy.y, enemy.spec().hullRadius,
                )
                if (tEnemy >= 0f) {
                    segDx *= tEnemy
                    segDy *= tEnemy
                    hitEnemy = true
                }
            }
        }

        val blockedAst = findFirstAsteroidHit(ship.x, ship.y, segDx, segDy, sim.asteroids)
        if (blockedAst != null) {
            applyAsteroidBeamHit(ship.slot, BeamKind.LEECH_FOCUSED, LEECH_BEAM_FX_TTL, ship.x, ship.y, segDx, segDy, blockedAst, sim)
        } else {
            if (hitEnemy) {
                val dmg = PhysicsAndGravitySystem.scaleOverloadDamage(LEECH_BEAM_DAMAGE, sim.roundClockSec)
                sim.applyDamageToShip(enemy, dmg, enemy.x, enemy.y)
            }
            sim.beams.add(BeamFx(ship.slot, BeamKind.LEECH_FOCUSED, ship.x, ship.y, ship.x + segDx, ship.y + segDy, LEECH_BEAM_FX_TTL, LEECH_BEAM_FX_TTL))
        }

        ship.energy -= spec.primaryCost
        ship.primaryCooldown = spec.primaryCooldown
        sim.events.add(SimEvent.WeaponFired(ship.slot, ShipId.LEECH, isSpecial = false))
        return true
    }

    private fun fireLeechSnareDrone(ship: ShipState, spec: ShipSpec, sim: OrbitSimulation): Boolean {
        if (countActiveProjectiles(sim, ship.slot, ProjectileKind.LEECH_SNARE) >= LEECH_SNARE_MAX_ACTIVE) {
            return false
        }
        val fx = ToroidalMath.cosDeg(ship.angleDeg)
        val fy = ToroidalMath.sinDeg(ship.angleDeg)
        val sx = ToroidalMath.wrapX(ship.x + fx * (spec.hullRadius + 8f))
        val sy = ToroidalMath.wrapY(ship.y + fy * (spec.hullRadius + 8f))
        sim.spawnProjectile(
            ownerSlot = ship.slot,
            kind = ProjectileKind.LEECH_SNARE,
            x = sx,
            y = sy,
            vx = fx * LEECH_SNARE_SPEED,
            vy = fy * LEECH_SNARE_SPEED,
            angleDeg = ship.angleDeg,
            radius = LEECH_SNARE_RADIUS,
            speed = LEECH_SNARE_SPEED,
            turnRateDeg = LEECH_SNARE_TURN_DEG,
            damage = 0,
            knockback = 0f,
            ttl = LEECH_SNARE_TTL,
            homing = true,
        )
        ship.energy -= spec.specialCost
        ship.specialCooldown = spec.specialCooldown
        sim.events.add(SimEvent.WeaponFired(ship.slot, ShipId.LEECH, isSpecial = true))
        return true
    }

    fun stepProjectiles(sim: OrbitSimulation, dt: Float) {
        for (p in sim.projectiles) {
            if (!p.active) continue
            p.ttl -= dt
            if (p.ttl <= 0f) {
                p.active = false
                continue
            }

            val target = sim.ships[1 - p.ownerSlot]
            if (p.homing && !p.lockBroken && target.alive && !target.isPhaseInvulnerable()) {
                val desired = ToroidalMath.angleBetween(p.x, p.y, target.x, target.y)
                val delta = ToroidalMath.shortestAngleDelta(p.angleDeg, desired)
                val maxTurn = p.turnRateDeg * dt
                p.angleDeg = ToroidalMath.normalizeAngleDeg(p.angleDeg + delta.coerceIn(-maxTurn, maxTurn))
                p.vx = ToroidalMath.cosDeg(p.angleDeg) * p.speed
                p.vy = ToroidalMath.sinDeg(p.angleDeg) * p.speed
            }

            p.x = ToroidalMath.wrapX(p.x + p.vx * dt)
            p.y = ToroidalMath.wrapY(p.y + p.vy * dt)

            // Planet impact
            val pDist = ToroidalMath.dist(p.x, p.y, ToroidalMath.PLANET_X, ToroidalMath.PLANET_Y)
            if (pDist <= PhysicsAndGravitySystem.PLANET_RADIUS + p.radius) {
                p.active = false
                sim.addExplosion(p.x, p.y, 14f, 0.20f, isMajor = false)
                continue
            }

            // Asteroid impact
            var hitAsteroid = false
            for (ast in sim.asteroids) {
                if (!ast.active) continue
                val aDist = ToroidalMath.dist(p.x, p.y, ast.x, ast.y)
                if (aDist <= ast.radius + p.radius) {
                    val rockDmg = if (p.damage > 0) p.damage else 1
                    sim.damageAsteroid(ast, rockDmg, p.x, p.y)
                    p.active = false
                    hitAsteroid = true
                    break
                }
            }
            if (hitAsteroid) continue

            // Enemy ship impact
            if (target.alive && !target.isPhaseInvulnerable()) {
                val targetR = if (target.isShieldActive()) AEGIS_SHIELD_RADIUS else target.spec().hullRadius
                val tDist = ToroidalMath.dist(p.x, p.y, target.x, target.y)
                if (tDist <= targetR + p.radius) {
                    if (p.kind == ProjectileKind.LEECH_SNARE) {
                        if (target.isShieldActive()) {
                            sim.events.add(SimEvent.ShieldBlocked(target.slot, p.x, p.y))
                        } else {
                            target.addSnare()
                            sim.events.add(SimEvent.SnareAttached(target.slot, target.snareCount))
                        }
                    } else {
                        val dmg = PhysicsAndGravitySystem.scaleOverloadDamage(p.damage, sim.roundClockSec)
                        sim.applyDamageToShip(target, dmg, p.x, p.y)
                        if (!target.isShieldActive() && p.knockback > 0f) {
                            val dirLen = sqrt(p.vx * p.vx + p.vy * p.vy).coerceAtLeast(1f)
                            target.vx += (p.vx / dirLen) * p.knockback
                            target.vy += (p.vy / dirLen) * p.knockback
                            PhysicsAndGravitySystem.clampHardSpeed(target)
                        }
                    }
                    p.active = false
                    sim.addExplosion(p.x, p.y, if (p.damage >= 4) 24f else 14f, 0.22f, isMajor = false)
                }
            }
        }
    }

    fun stepDrones(sim: OrbitSimulation, dt: Float) {
        for (d in sim.drones) {
            if (!d.active) continue
            d.age += dt
            if (d.age >= TITAN_DRONE_MAX_TTL) {
                d.active = false
                continue
            }
            if (d.age >= TITAN_DRONE_RETURN_AGE) {
                d.returning = true
            }

            val owner = sim.ships[d.ownerSlot]
            val enemy = sim.ships[1 - d.ownerSlot]

            if (d.returning) {
                if (!owner.alive) {
                    d.active = false
                    continue
                }
                val toOwnerAngle = ToroidalMath.angleBetween(d.x, d.y, owner.x, owner.y)
                val delta = ToroidalMath.shortestAngleDelta(d.angleDeg, toOwnerAngle)
                val maxTurn = TITAN_DRONE_TURN_DEG * dt
                d.angleDeg = ToroidalMath.normalizeAngleDeg(d.angleDeg + delta.coerceIn(-maxTurn, maxTurn))
                d.vx = ToroidalMath.cosDeg(d.angleDeg) * TITAN_DRONE_SPEED
                d.vy = ToroidalMath.sinDeg(d.angleDeg) * TITAN_DRONE_SPEED
                d.x = ToroidalMath.wrapX(d.x + d.vx * dt)
                d.y = ToroidalMath.wrapY(d.y + d.vy * dt)

                val ownerDist = ToroidalMath.dist(d.x, d.y, owner.x, owner.y)
                if (ownerDist <= owner.spec().hullRadius + TITAN_DRONE_RADIUS + 6f) {
                    if (owner.crew < owner.maxCrew) {
                        owner.crew = (owner.crew + 1).coerceAtMost(owner.maxCrew)
                    }
                    d.active = false
                    sim.events.add(SimEvent.DroneDocked(owner.slot))
                }
                continue
            }

            // Attack / orbit target at 110..150 u
            if (enemy.alive) {
                val distToEnemy = ToroidalMath.dist(d.x, d.y, enemy.x, enemy.y)
                val angleToEnemy = ToroidalMath.angleBetween(d.x, d.y, enemy.x, enemy.y)
                val desiredAngle = when {
                    distToEnemy > TITAN_DRONE_ORBIT_MAX -> angleToEnemy
                    distToEnemy < TITAN_DRONE_ORBIT_MIN -> ToroidalMath.normalizeAngleDeg(angleToEnemy + 130f)
                    else -> ToroidalMath.normalizeAngleDeg(angleToEnemy + 78f)
                }
                val delta = ToroidalMath.shortestAngleDelta(d.angleDeg, desiredAngle)
                val maxTurn = TITAN_DRONE_TURN_DEG * dt
                d.angleDeg = ToroidalMath.normalizeAngleDeg(d.angleDeg + delta.coerceIn(-maxTurn, maxTurn))
                d.vx = ToroidalMath.cosDeg(d.angleDeg) * TITAN_DRONE_SPEED
                d.vy = ToroidalMath.sinDeg(d.angleDeg) * TITAN_DRONE_SPEED
                d.x = ToroidalMath.wrapX(d.x + d.vx * dt)
                d.y = ToroidalMath.wrapY(d.y + d.vy * dt)

                // Aegis active shield pushes touching drones away
                if (enemy.isShieldActive() && distToEnemy < AEGIS_SHIELD_RADIUS + TITAN_DRONE_RADIUS + 4f) {
                    val away = ToroidalMath.normalizeAngleDeg(angleToEnemy + 180f)
                    d.angleDeg = away
                    d.vx = ToroidalMath.cosDeg(away) * (TITAN_DRONE_SPEED + PhysicsAndGravitySystem.SHIELD_REPEL_SPEED)
                    d.vy = ToroidalMath.sinDeg(away) * (TITAN_DRONE_SPEED + PhysicsAndGravitySystem.SHIELD_REPEL_SPEED)
                    d.x = ToroidalMath.wrapX(enemy.x + ToroidalMath.cosDeg(away) * (AEGIS_SHIELD_RADIUS + TITAN_DRONE_RADIUS + 6f))
                    d.y = ToroidalMath.wrapY(enemy.y + ToroidalMath.sinDeg(away) * (AEGIS_SHIELD_RADIUS + TITAN_DRONE_RADIUS + 6f))
                    sim.events.add(SimEvent.ShieldBlocked(enemy.slot, d.x, d.y))
                }

                // Zap enemy every 0.95s within 165 u
                d.zapCooldown = (d.zapCooldown - dt).coerceAtLeast(0f)
                if (d.zapCooldown <= 0f && distToEnemy <= TITAN_DRONE_ZAP_RANGE && !enemy.isPhaseInvulnerable()) {
                    val dx = ToroidalMath.deltaX(d.x, enemy.x)
                    val dy = ToroidalMath.deltaY(d.y, enemy.y)
                    val blockedAst = findFirstAsteroidHit(d.x, d.y, dx, dy, sim.asteroids)
                    if (blockedAst != null) {
                        applyAsteroidBeamHit(d.ownerSlot, BeamKind.DRONE_ZAP, 0.09f, d.x, d.y, dx, dy, blockedAst, sim)
                    } else {
                        val dmg = PhysicsAndGravitySystem.scaleOverloadDamage(1, sim.roundClockSec)
                        sim.applyDamageToShip(enemy, dmg, enemy.x, enemy.y)
                        sim.beams.add(BeamFx(d.ownerSlot, BeamKind.DRONE_ZAP, d.x, d.y, d.x + dx, d.y + dy, 0.09f, 0.09f))
                    }
                    sim.events.add(SimEvent.DroneZap(d.ownerSlot, d.x, d.y))
                    d.zapCooldown = TITAN_DRONE_ZAP_CD
                }
            }
        }
    }

    private data class AsteroidBeamHit(val asteroid: AsteroidState, val t: Float)

    private fun findFirstAsteroidHit(
        startX: Float,
        startY: Float,
        segDx: Float,
        segDy: Float,
        asteroids: List<AsteroidState>,
    ): AsteroidBeamHit? {
        var bestAst: AsteroidState? = null
        var bestT = 2f
        for (ast in asteroids) {
            if (!ast.active) continue
            val t = ToroidalMath.segmentCircleIntersectToroidal(
                startX, startY, segDx, segDy, ast.x, ast.y, ast.radius,
            )
            if (t in 0f..1f && t < bestT) {
                bestT = t
                bestAst = ast
            }
        }
        return bestAst?.let { AsteroidBeamHit(it, bestT) }
    }

    private fun applyAsteroidBeamHit(
        ownerSlot: Int,
        kind: BeamKind,
        fxTtl: Float,
        startX: Float,
        startY: Float,
        segDx: Float,
        segDy: Float,
        hit: AsteroidBeamHit,
        sim: OrbitSimulation,
    ) {
        val hitX = startX + segDx * hit.t
        val hitY = startY + segDy * hit.t
        sim.damageAsteroid(hit.asteroid, 1, ToroidalMath.wrapX(hitX), ToroidalMath.wrapY(hitY))
        sim.beams.add(BeamFx(ownerSlot, kind, startX, startY, hitX, hitY, fxTtl, fxTtl))
    }
}
