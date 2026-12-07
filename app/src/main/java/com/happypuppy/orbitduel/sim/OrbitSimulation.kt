package com.happypuppy.orbitduel.sim

import kotlin.math.min

/**
 * Pure-Kotlin 60 Hz orbital duel simulation: ships, warp-in, projectiles, drones,
 * asteroids, Gravity Surge + Overload anti-stall timers, and visual FX state.
 * Zero android.* or com.badlogic.gdx.* imports.
 */
class OrbitSimulation(
    seed: Long = SplitMix64.DEFAULT_SEED,
) {
    val rng: SplitMix64 = SplitMix64(seed)

    val ships: Array<ShipState> = arrayOf(
        ShipState(slot = 0, shipId = ShipId.VANGUARD),
        ShipState(slot = 1, shipId = ShipId.VIPER),
    )

    val projectiles: MutableList<ProjectileState> = MutableList(MAX_PROJECTILES) { ProjectileState(id = it) }
    val drones: MutableList<DroneState> = MutableList(MAX_DRONES) { DroneState(id = it) }
    val asteroids: MutableList<AsteroidState> = MutableList(ASTEROID_COUNT) { idx ->
        val isMed = idx < 2
        AsteroidState(
            id = idx,
            isMedium = isMed,
            variant = idx % 2,
            radius = if (isMed) 24f else 15f,
            mass = if (isMed) 3.0f else 1.5f,
            hp = if (isMed) 3 else 1,
            maxHp = if (isMed) 3 else 1,
        )
    }

    val beams: MutableList<BeamFx> = mutableListOf()
    val explosions: MutableList<ExplosionFx> = mutableListOf()
    val blinkEffects: MutableList<BlinkFx> = mutableListOf()
    val events: MutableList<SimEvent> = mutableListOf()

    var roundClockSec: Float = 0f
    var warpInTimer: Float = 0f
    var surgeWarningEmitted: Boolean = false
    var surgeActive: Boolean = false
    var overloadActive: Boolean = false
    var flarePulseTimer: Float = 0f
    var flareVisualRadius: Float = -1f
    var backdropIndex: Int = 0
    var roundResolved: Boolean = false
    var roundWinnerSlot: Int = -1

    private var nextEntityId: Int = 1

    fun setupRound(
        p1Id: ShipId,
        p1Crew: Int,
        p2Id: ShipId,
        p2Crew: Int,
        seed: Long? = null,
        backdropIdx: Int? = null,
    ) {
        if (seed != null) rng.reset(seed)
        backdropIndex = backdropIdx ?: rng.nextInt(3)
        roundClockSec = 0f
        warpInTimer = WARP_IN_DURATION_SEC
        surgeWarningEmitted = false
        surgeActive = false
        overloadActive = false
        flarePulseTimer = 0f
        flareVisualRadius = -1f
        roundResolved = false
        roundWinnerSlot = -1

        projectiles.forEach { it.active = false }
        drones.forEach { it.active = false }
        beams.clear()
        explosions.clear()
        blinkEffects.clear()
        events.clear()

        // Determine warp separation: 340 u if either ship is Leech, else 460 u
        val warpSep = min(ShipCatalog.specOf(p1Id).warpDistance, ShipCatalog.specOf(p2Id).warpDistance)
        val halfSep = warpSep * 0.5f
        // Ensure each ship is >= 200 u from planet center while keeping separation == warpSep
        val orbitAngle = rng.nextRange(0f, 360f)
        val perpAngle = ToroidalMath.normalizeAngleDeg(orbitAngle + 90f)

        val orbitR = if (halfSep >= 200f) halfSep else 205f
        val chordHalf = halfSep
        val radialOffset = kotlin.math.sqrt((orbitR * orbitR - chordHalf * chordHalf).coerceAtLeast(0f))
        val anchorX = ToroidalMath.PLANET_X + ToroidalMath.cosDeg(orbitAngle) * radialOffset
        val anchorY = ToroidalMath.PLANET_Y + ToroidalMath.sinDeg(orbitAngle) * radialOffset

        val p1X = ToroidalMath.wrapX(anchorX + ToroidalMath.cosDeg(perpAngle) * chordHalf)
        val p1Y = ToroidalMath.wrapY(anchorY + ToroidalMath.sinDeg(perpAngle) * chordHalf)
        val p2X = ToroidalMath.wrapX(anchorX - ToroidalMath.cosDeg(perpAngle) * chordHalf)
        val p2Y = ToroidalMath.wrapY(anchorY - ToroidalMath.sinDeg(perpAngle) * chordHalf)

        val p1Heading = ToroidalMath.angleBetween(p1X, p1Y, p2X, p2Y)
        val p2Heading = ToroidalMath.angleBetween(p2X, p2Y, p1X, p1Y)

        configureShip(ships[0], p1Id, p1Crew, p1X, p1Y, p1Heading)
        configureShip(ships[1], p2Id, p2Crew, p2X, p2Y, p2Heading)

        // Spawn 4 drifting asteroids well clear of ships and planet
        for (ast in asteroids) {
            ast.active = false
            PhysicsAndGravitySystem.respawnAsteroid(ast, ships, rng)
        }
    }

    private fun configureShip(
        ship: ShipState,
        shipId: ShipId,
        crew: Int,
        x: Float,
        y: Float,
        angleDeg: Float,
    ) {
        val spec = ShipCatalog.specOf(shipId)
        ship.shipId = shipId
        ship.x = x
        ship.y = y
        ship.vx = 0f
        ship.vy = 0f
        ship.angleDeg = angleDeg
        ship.maxCrew = spec.maxCrew
        ship.crew = crew.coerceIn(1, spec.maxCrew)
        ship.maxEnergy = spec.maxEnergy
        ship.energy = spec.maxEnergy
        ship.primaryCooldown = 0f
        ship.specialCooldown = 0f
        ship.shieldTimer = 0f
        ship.phaseInvulnTimer = 0f
        ship.planetGraceTimer = 0f
        ship.asteroidGraceTimer = 0f
        ship.whipCooldownTimer = 0f
        ship.whipTrailTimer = 0f
        ship.hitFlashTimer = 0f
        ship.thrusting = false
        ship.alive = true
        ship.warpInProgress = 0f
        ship.clearSnares()
    }

    fun stepWarpIn(dt: Float): Boolean {
        warpInTimer = (warpInTimer - dt).coerceAtLeast(0f)
        val progress = (1f - warpInTimer / WARP_IN_DURATION_SEC).coerceIn(0f, 1f)
        ships[0].warpInProgress = progress
        ships[1].warpInProgress = progress
        // Drift asteroids gently during warp-in
        for (ast in asteroids) {
            PhysicsAndGravitySystem.stepAsteroid(ast, dt, 1.0f, false, ships, rng)
        }
        return warpInTimer <= 0f
    }

    fun stepCombat(p1Input: ControlInput, p2Input: ControlInput, dt: Float) {
        if (roundResolved) {
            stepVisualFx(dt)
            return
        }

        val prevP1Crew = ships[0].crew
        val prevP2Crew = ships[1].crew

        roundClockSec += dt
        stepSurgeTimers(dt)

        val gravMult = PhysicsAndGravitySystem.surgeGravityMultiplier(roundClockSec)
        val regenMult = PhysicsAndGravitySystem.surgeRegenMultiplier(roundClockSec)

        // 1. Ship kinematics & gravity
        PhysicsAndGravitySystem.stepShipKinematics(ships[0], p1Input, dt, gravMult, regenMult, events)
        PhysicsAndGravitySystem.stepShipKinematics(ships[1], p2Input, dt, gravMult, regenMult, events)

        // 2. Ship-vs-ship collision
        PhysicsAndGravitySystem.resolveShipVsShipCollision(ships[0], ships[1], events)

        // 3. Weapons & specials
        if (p1Input.firePrimary) WeaponAndSpecialSystem.tryFirePrimary(ships[0], ships[1], this)
        if (p1Input.fireSpecial) WeaponAndSpecialSystem.tryFireSpecial(ships[0], ships[1], p1Input, this)
        if (p2Input.firePrimary) WeaponAndSpecialSystem.tryFirePrimary(ships[1], ships[0], this)
        if (p2Input.fireSpecial) WeaponAndSpecialSystem.tryFireSpecial(ships[1], ships[0], p2Input, this)

        // 4. Asteroids + ship-vs-asteroid collisions
        for (ast in asteroids) {
            PhysicsAndGravitySystem.stepAsteroid(ast, dt, gravMult, surgeActive, ships, rng)
            PhysicsAndGravitySystem.resolveShipVsAsteroidCollision(ships[0], ast, events)
            PhysicsAndGravitySystem.resolveShipVsAsteroidCollision(ships[1], ast, events)
        }

        // 5. Projectiles & drones
        WeaponAndSpecialSystem.stepProjectiles(this, dt)
        WeaponAndSpecialSystem.stepDrones(this, dt)

        // 6. Visual FX timers
        stepVisualFx(dt)

        // 7. Check round termination
        val p1Dead = ships[0].crew <= 0
        val p2Dead = ships[1].crew <= 0
        if (p1Dead || p2Dead) {
            if (p1Dead && ships[0].alive) {
                ships[0].alive = false
                ships[0].thrusting = false
                addExplosion(ships[0].x, ships[0].y, 60f, 0.55f, isMajor = true)
                events.add(SimEvent.ShipDestroyed(0, ships[0].x, ships[0].y))
            }
            if (p2Dead && ships[1].alive) {
                ships[1].alive = false
                ships[1].thrusting = false
                addExplosion(ships[1].x, ships[1].y, 60f, 0.55f, isMajor = true)
                events.add(SimEvent.ShipDestroyed(1, ships[1].x, ships[1].y))
            }
            roundResolved = true
            roundWinnerSlot = when {
                p1Dead && !p2Dead -> 1
                p2Dead && !p1Dead -> 0
                else -> if (prevP1Crew >= prevP2Crew) 0 else 1
            }
            events.add(SimEvent.RoundWon(roundWinnerSlot))
        }
    }

    private fun stepSurgeTimers(dt: Float) {
        if (!surgeWarningEmitted && roundClockSec >= PhysicsAndGravitySystem.SURGE_WARNING_TIME_SEC) {
            surgeWarningEmitted = true
            events.add(SimEvent.SurgeWarning)
        }
        if (!surgeActive && roundClockSec >= PhysicsAndGravitySystem.SURGE_START_TIME_SEC) {
            surgeActive = true
            flarePulseTimer = 0f
            events.add(SimEvent.SurgeStarted)
        }
        if (!overloadActive && roundClockSec >= PhysicsAndGravitySystem.OVERLOAD_START_TIME_SEC) {
            overloadActive = true
            events.add(SimEvent.OverloadStarted)
        }
        if (surgeActive) {
            flarePulseTimer -= dt
            if (flarePulseTimer <= 0f) {
                flarePulseTimer = PhysicsAndGravitySystem.SURGE_FLARE_INTERVAL_SEC
                flareVisualRadius = PhysicsAndGravitySystem.PLANET_RADIUS
                PhysicsAndGravitySystem.applySolarFlareNudge(ships)
            }
        }
        if (flareVisualRadius >= 0f) {
            flareVisualRadius += 340f * dt
            if (flareVisualRadius > PhysicsAndGravitySystem.GRAVITY_MAX_RADIUS) {
                flareVisualRadius = -1f
            }
        }
    }

    fun stepVisualFx(dt: Float) {
        var i = beams.size - 1
        while (i >= 0) {
            beams[i].ttl -= dt
            if (beams[i].ttl <= 0f) beams.removeAt(i)
            i--
        }
        var e = explosions.size - 1
        while (e >= 0) {
            explosions[e].elapsed += dt
            if (explosions[e].elapsed >= explosions[e].duration) explosions.removeAt(e)
            e--
        }
        var b = blinkEffects.size - 1
        while (b >= 0) {
            blinkEffects[b].ttl -= dt
            if (blinkEffects[b].ttl <= 0f) blinkEffects.removeAt(b)
            b--
        }
    }

    fun applyDamageToShip(target: ShipState, damage: Int, hitX: Float, hitY: Float) {
        if (!target.alive || damage <= 0 || target.isPhaseInvulnerable()) return
        if (target.isShieldActive()) {
            events.add(SimEvent.ShieldBlocked(target.slot, hitX, hitY))
            return
        }
        target.crew = (target.crew - damage).coerceAtLeast(0)
        target.hitFlashTimer = 0.14f
        events.add(SimEvent.ShipHit(target.slot, damage, hitX, hitY))
    }

    fun damageAsteroid(asteroid: AsteroidState, damage: Int, hitX: Float, hitY: Float) {
        if (!asteroid.active) return
        asteroid.hp -= damage
        val destroyed = asteroid.hp <= 0
        if (destroyed) {
            asteroid.active = false
            asteroid.respawnTimer = PhysicsAndGravitySystem.ASTEROID_RESPAWN_DELAY_SEC
            addExplosion(asteroid.x, asteroid.y, asteroid.radius * 1.6f, 0.36f, isMajor = false)
        } else {
            addExplosion(hitX, hitY, 12f, 0.18f, isMajor = false)
        }
        events.add(SimEvent.AsteroidHit(hitX, hitY, destroyed))
    }

    fun spawnProjectile(
        ownerSlot: Int,
        kind: ProjectileKind,
        x: Float,
        y: Float,
        vx: Float,
        vy: Float,
        angleDeg: Float,
        radius: Float,
        speed: Float,
        turnRateDeg: Float,
        damage: Int,
        knockback: Float,
        ttl: Float,
        homing: Boolean,
    ): ProjectileState? {
        val slot = projectiles.firstOrNull { !it.active } ?: return null
        slot.id = nextEntityId++
        slot.ownerSlot = ownerSlot
        slot.kind = kind
        slot.x = x
        slot.y = y
        slot.vx = vx
        slot.vy = vy
        slot.angleDeg = angleDeg
        slot.radius = radius
        slot.speed = speed
        slot.turnRateDeg = turnRateDeg
        slot.damage = damage
        slot.knockback = knockback
        slot.hp = 1
        slot.ttl = ttl
        slot.maxTtl = ttl
        slot.homing = homing
        slot.lockBroken = false
        slot.active = true
        return slot
    }

    fun spawnDrone(
        ownerSlot: Int,
        x: Float,
        y: Float,
        vx: Float,
        vy: Float,
        angleDeg: Float,
    ): DroneState? {
        val slot = drones.firstOrNull { !it.active } ?: return null
        slot.id = nextEntityId++
        slot.ownerSlot = ownerSlot
        slot.x = x
        slot.y = y
        slot.vx = vx
        slot.vy = vy
        slot.angleDeg = angleDeg
        slot.hp = 1
        slot.age = 0f
        slot.zapCooldown = 0.45f
        slot.returning = false
        slot.active = true
        return slot
    }

    fun addExplosion(x: Float, y: Float, radius: Float, duration: Float, isMajor: Boolean) {
        if (explosions.size < MAX_EXPLOSIONS) {
            explosions.add(ExplosionFx(x, y, radius, 0f, duration, isMajor))
        }
    }

    companion object {
        const val WARP_IN_DURATION_SEC = 0.65f
        const val ASTEROID_COUNT = 4
        const val MAX_PROJECTILES = 48
        const val MAX_DRONES = 16
        const val MAX_EXPLOSIONS = 24
    }
}
