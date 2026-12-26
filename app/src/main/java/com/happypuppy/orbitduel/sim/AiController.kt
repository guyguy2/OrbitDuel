package com.happypuppy.orbitduel.sim

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Deterministic, allocation-free 6-state per-archetype utility AI
 * tuned for Cadet, Veteran, and Ace difficulty tiers.
 * Zero android.* or com.badlogic.gdx.* imports.
 */
class AiController(
    var difficulty: AiDifficulty = AiDifficulty.VETERAN,
) {
    private var evalTimer: Float = 0f
    private var defenseTimer: Float = 0f
    private var specialExtraCd: Float = 0f
    private var whipCoastTimer: Float = 0f
    private var cachedState: AiState = AiState.ENGAGE
    private var cachedJitterDeg: Float = 0f
    private var orbitDirection: Float = 1f
    private val scratchInput: ControlInput = ControlInput()

    data class TierParams(
        val evalIntervalSec: Float,
        val aimLeadFactor: Float,
        val aimJitterDeg: Float,
        val defenseDelaySec: Float,
        val specialRollChance: Float,
        val specialExtraCdMult: Float,
        val avoidHorizonSec: Float,
        val energyReserveRatio: Float,
        val usesGravityWhip: Boolean,
    )

    fun reset(rng: SplitMix64) {
        evalTimer = 0f
        defenseTimer = 0f
        specialExtraCd = 0f
        whipCoastTimer = 0f
        cachedState = AiState.ENGAGE
        cachedJitterDeg = 0f
        orbitDirection = if (rng.nextInt(2) == 0) 1f else -1f
    }

    fun computeInput(
        self: ShipState,
        enemy: ShipState,
        sim: OrbitSimulation,
        dt: Float,
    ): ControlInput {
        if (!self.alive || !enemy.alive) return scratchInput.clear()

        val params = paramsFor(difficulty)
        evalTimer -= dt
        defenseTimer = (defenseTimer - dt).coerceAtLeast(0f)
        specialExtraCd = (specialExtraCd - dt).coerceAtLeast(0f)
        whipCoastTimer = (whipCoastTimer - dt).coerceAtLeast(0f)

        val shouldReEval = evalTimer <= 0f
        if (shouldReEval) {
            evalTimer = params.evalIntervalSec
            cachedJitterDeg = sim.rng.nextRange(-params.aimJitterDeg, params.aimJitterDeg)
            cachedState = selectState(self, enemy, sim, params)
            self.lastAiState = cachedState
        }

        return executeState(cachedState, self, enemy, sim, params, shouldReEval)
    }

    /**
     * Exposed for deterministic state-transition unit testing.
     */
    fun selectState(
        self: ShipState,
        enemy: ShipState,
        sim: OrbitSimulation,
        params: TierParams = paramsFor(difficulty),
    ): AiState {
        val spec = self.spec()

        // 1. AVOID_PLANET (Highest priority safety override)
        if (spec.gravityScale > 0f && isPlanetDanger(self, params.avoidHorizonSec)) {
            return AiState.AVOID_PLANET
        }

        // 2. DEFEND (Archetype reflex defense)
        if (needsReflexDefense(self, enemy, sim)) {
            return AiState.DEFEND
        }

        // 3. CONSERVE (Battery discipline)
        val reserveThreshold = self.maxEnergy * params.energyReserveRatio
        val exitThreshold = self.maxEnergy * (params.energyReserveRatio + 0.20f)
        if (params.energyReserveRatio > 0f && enemy.crew > 4) {
            if (self.energy < reserveThreshold) return AiState.CONSERVE
            if (cachedState == AiState.CONSERVE && self.energy < exitThreshold) return AiState.CONSERVE
        }

        val dist = ToroidalMath.dist(self.x, self.y, enemy.x, enemy.y)

        // 4. KITE (Viper primary doctrine, Vanguard close-range spacing)
        if (self.shipId == ShipId.VIPER && dist < 390f) {
            return AiState.KITE
        }
        if (self.shipId == ShipId.VANGUARD && dist < 260f) {
            return AiState.KITE
        }

        // 5. ORBIT (Flanking & optimal band positioning / Ace gravity whip)
        val (bandMin, bandMax) = preferredBand(self.shipId)
        if (dist < bandMin || (params.usesGravityWhip && shouldStartWhipOrbit(self, enemy, dist))) {
            return AiState.ORBIT
        }
        if (dist > bandMax * 1.15f && self.shipId == ShipId.MIRAGE) {
            return AiState.ORBIT
        }

        // 6. ENGAGE
        return AiState.ENGAGE
    }

    private fun executeState(
        state: AiState,
        self: ShipState,
        enemy: ShipState,
        sim: OrbitSimulation,
        params: TierParams,
        freshEval: Boolean,
    ): ControlInput {
        val spec = self.spec()
        var desiredAngle = ToroidalMath.angleBetween(self.x, self.y, enemy.x, enemy.y)
        var thrust = false
        var firePrimary = false
        var fireSpecial = false
        var aimHint: Float? = null

        val dist = ToroidalMath.dist(self.x, self.y, enemy.x, enemy.y)

        when (state) {
            AiState.AVOID_PLANET -> {
                val fromPlanet = ToroidalMath.angleBetween(ToroidalMath.PLANET_X, ToroidalMath.PLANET_Y, self.x, self.y)
                val tangentA = ToroidalMath.normalizeAngleDeg(fromPlanet + 72f)
                val tangentB = ToroidalMath.normalizeAngleDeg(fromPlanet - 72f)
                val deltaA = abs(ToroidalMath.shortestAngleDelta(self.angleDeg, tangentA))
                val deltaB = abs(ToroidalMath.shortestAngleDelta(self.angleDeg, tangentB))
                desiredAngle = if (deltaA <= deltaB) tangentA else tangentB

                val pDist = ToroidalMath.dist(self.x, self.y, ToroidalMath.PLANET_X, ToroidalMath.PLANET_Y)
                if (params.usesGravityWhip && pDist in PhysicsAndGravitySystem.WHIP_RING_INNER..PhysicsAndGravitySystem.WHIP_RING_OUTER) {
                    val headingClear = abs(ToroidalMath.shortestAngleDelta(self.angleDeg, desiredAngle)) < 25f
                    if (headingClear && whipCoastTimer <= 0f) {
                        whipCoastTimer = 0.55f
                    }
                }
                thrust = whipCoastTimer <= 0f
                if (self.shipId == ShipId.AEGIS && pDist < 90f && self.energy >= spec.specialCost && self.specialCooldown <= 0f) {
                    fireSpecial = true
                }
            }

            AiState.DEFEND -> {
                val angleToEnemy = ToroidalMath.angleBetween(self.x, self.y, enemy.x, enemy.y)
                desiredAngle = ToroidalMath.normalizeAngleDeg(angleToEnemy + orbitDirection * 85f)
                thrust = true
                if (defenseTimer <= 0f && self.energy >= spec.specialCost && self.specialCooldown <= 0f && specialExtraCd <= 0f) {
                    val roll = if (freshEval) sim.rng.nextFloat() else 0f
                    if (roll <= params.specialRollChance) {
                        fireSpecial = true
                        if (self.shipId == ShipId.MIRAGE) {
                            aimHint = ToroidalMath.normalizeAngleDeg(angleToEnemy + orbitDirection * 115f)
                        }
                        defenseTimer = params.defenseDelaySec
                        specialExtraCd = spec.specialCooldown * (params.specialExtraCdMult - 1f)
                    }
                }
            }

            AiState.CONSERVE -> {
                val angleToEnemy = ToroidalMath.angleBetween(self.x, self.y, enemy.x, enemy.y)
                desiredAngle = ToroidalMath.normalizeAngleDeg(angleToEnemy + orbitDirection * 105f)
                thrust = dist < 420f
                // Hold expensive primary fire while recovering battery
            }

            AiState.KITE -> {
                val awayFromEnemy = ToroidalMath.angleBetween(enemy.x, enemy.y, self.x, self.y)
                desiredAngle = ToroidalMath.normalizeAngleDeg(awayFromEnemy + orbitDirection * 24f)
                thrust = true
                if (self.shipId == ShipId.VIPER) {
                    val aftAngle = ToroidalMath.normalizeAngleDeg(self.angleDeg + 180f)
                    val angleToEnemy = ToroidalMath.angleBetween(self.x, self.y, enemy.x, enemy.y)
                    val aftErr = abs(ToroidalMath.shortestAngleDelta(aftAngle, angleToEnemy))
                    if (aftErr <= 45f && dist < 560f && self.energy >= spec.specialCost && self.specialCooldown <= 0f && specialExtraCd <= 0f) {
                        if (sim.rng.nextFloat() <= params.specialRollChance) {
                            fireSpecial = true
                            specialExtraCd = spec.specialCooldown * (params.specialExtraCdMult - 1f)
                        }
                    }
                }
            }

            AiState.ORBIT -> {
                val angleToEnemy = ToroidalMath.angleBetween(self.x, self.y, enemy.x, enemy.y)
                val (bandMin, _) = preferredBand(self.shipId)
                desiredAngle = if (dist < bandMin) {
                    ToroidalMath.normalizeAngleDeg(angleToEnemy + orbitDirection * 110f)
                } else {
                    ToroidalMath.normalizeAngleDeg(angleToEnemy + orbitDirection * 65f)
                }
                if (params.usesGravityWhip && whipCoastTimer > 0f) {
                    thrust = false
                } else {
                    thrust = true
                }
                // Opportunistic shots while orbiting
                val err = abs(ToroidalMath.shortestAngleDelta(self.angleDeg, angleToEnemy))
                if (dist <= optimalFireRange(self.shipId) && err <= fireConeDeg(self.shipId)) {
                    firePrimary = true
                }
            }

            AiState.ENGAGE -> {
                val projSpeed = primaryProjectileSpeed(self.shipId)
                val leadTime = (dist / projSpeed).coerceAtMost(1.2f) * params.aimLeadFactor
                val leadX = ToroidalMath.wrapX(enemy.x + enemy.vx * leadTime)
                val leadY = ToroidalMath.wrapY(enemy.y + enemy.vy * leadTime)
                desiredAngle = ToroidalMath.normalizeAngleDeg(
                    ToroidalMath.angleBetween(self.x, self.y, leadX, leadY) + cachedJitterDeg,
                )

                val (bandMin, bandMax) = preferredBand(self.shipId)
                val aimErr = abs(ToroidalMath.shortestAngleDelta(self.angleDeg, desiredAngle))
                thrust = dist > bandMax || (dist > bandMin && aimErr < 45f)

                if (dist <= optimalFireRange(self.shipId) && aimErr <= fireConeDeg(self.shipId)) {
                    firePrimary = true
                }

                // Offensive specials
                if (self.specialCooldown <= 0f && specialExtraCd <= 0f && self.energy >= spec.specialCost) {
                    when (self.shipId) {
                        ShipId.TITAN -> {
                            val activeDrones = sim.drones.count { it.active && it.ownerSlot == self.slot }
                            if (self.crew > 10 && activeDrones < 4 && self.energy >= 14f) {
                                if (sim.rng.nextFloat() <= params.specialRollChance) {
                                    fireSpecial = true
                                    specialExtraCd = spec.specialCooldown * (params.specialExtraCdMult - 1f)
                                }
                            }
                        }
                        ShipId.LEECH -> {
                            if (enemy.snareCount < 3 && dist < 440f && self.energy >= 6f) {
                                if (sim.rng.nextFloat() <= params.specialRollChance) {
                                    fireSpecial = true
                                    specialExtraCd = spec.specialCooldown * (params.specialExtraCdMult - 1f)
                                }
                            }
                        }
                        ShipId.VIPER -> {
                            val aftAngle = ToroidalMath.normalizeAngleDeg(self.angleDeg + 180f)
                            val angleToEnemy = ToroidalMath.angleBetween(self.x, self.y, enemy.x, enemy.y)
                            if (abs(ToroidalMath.shortestAngleDelta(aftAngle, angleToEnemy)) <= 45f && dist < 540f) {
                                if (sim.rng.nextFloat() <= params.specialRollChance) {
                                    fireSpecial = true
                                    specialExtraCd = spec.specialCooldown * (params.specialExtraCdMult - 1f)
                                }
                            }
                        }
                        else -> Unit
                    }
                }
            }
        }

        val angleDelta = ToroidalMath.shortestAngleDelta(self.angleDeg, desiredAngle)
        val rotateDir = when {
            angleDelta > 4f -> 1f
            angleDelta < -4f -> -1f
            else -> 0f
        }

        return scratchInput.set(
            rotateDir = rotateDir,
            thrust = thrust,
            firePrimary = firePrimary,
            fireSpecial = fireSpecial,
            aimAngleDeg = aimHint,
            aimMagnitude = if (aimHint != null) 1f else 0f,
        )
    }

    private fun isPlanetDanger(self: ShipState, horizonSec: Float): Boolean {
        val spec = self.spec()
        val dx = ToroidalMath.deltaX(ToroidalMath.PLANET_X, self.x)
        val dy = ToroidalMath.deltaY(ToroidalMath.PLANET_Y, self.y)
        val currDist = sqrt(dx * dx + dy * dy)
        if (currDist > 1e-3f && currDist < 112f) {
            val radialVel = (self.vx * dx + self.vy * dy) / currDist
            if (radialVel < -40f) return true
        }
        val projX = ToroidalMath.wrapX(self.x + self.vx * horizonSec)
        val projY = ToroidalMath.wrapY(self.y + self.vy * horizonSec)
        val projDist = ToroidalMath.dist(projX, projY, ToroidalMath.PLANET_X, ToroidalMath.PLANET_Y)
        return projDist < PhysicsAndGravitySystem.PLANET_RADIUS + spec.hullRadius + 38f
    }

    private fun needsReflexDefense(self: ShipState, enemy: ShipState, sim: OrbitSimulation): Boolean {
        val spec = self.spec()
        if (self.energy < spec.specialCost) return false
        return when (self.shipId) {
            ShipId.AEGIS -> {
                val pDist = ToroidalMath.dist(self.x, self.y, ToroidalMath.PLANET_X, ToroidalMath.PLANET_Y)
                if (pDist < 90f) return true
                for (p in sim.projectiles) {
                    if (!p.active || p.ownerSlot == self.slot) continue
                    val d = ToroidalMath.dist(self.x, self.y, p.x, p.y)
                    if (d <= 95f) return true
                }
                false
            }
            ShipId.VANGUARD -> {
                for (p in sim.projectiles) {
                    if (!p.active || p.ownerSlot == self.slot) continue
                    if (ToroidalMath.dist(self.x, self.y, p.x, p.y) <= 185f) return true
                }
                for (d in sim.drones) {
                    if (!d.active || d.ownerSlot == self.slot) continue
                    if (ToroidalMath.dist(self.x, self.y, d.x, d.y) <= 185f) return true
                }
                false
            }
            ShipId.MIRAGE -> {
                if (self.snareCount >= 1) return true
                if (ToroidalMath.dist(self.x, self.y, enemy.x, enemy.y) < 95f) return true
                for (p in sim.projectiles) {
                    if (!p.active || p.ownerSlot == self.slot) continue
                    if (p.damage >= 4 && ToroidalMath.dist(self.x, self.y, p.x, p.y) <= 125f) return true
                }
                false
            }
            else -> false
        }
    }

    private fun shouldStartWhipOrbit(self: ShipState, enemy: ShipState, dist: Float): Boolean {
        if (self.spec().gravityScale <= 0f) return false
        val pDist = ToroidalMath.dist(self.x, self.y, ToroidalMath.PLANET_X, ToroidalMath.PLANET_Y)
        return pDist in PhysicsAndGravitySystem.WHIP_RING_INNER..PhysicsAndGravitySystem.WHIP_RING_OUTER &&
            dist > 340f &&
            self.spec().maxSpeed < enemy.spec().maxSpeed
    }

    private fun preferredBand(shipId: ShipId): Pair<Float, Float> = when (shipId) {
        ShipId.VANGUARD -> 380f to 540f
        ShipId.AEGIS -> 190f to 280f
        ShipId.TITAN -> 300f to 460f
        ShipId.MIRAGE -> 135f to 175f
        ShipId.VIPER -> 360f to 520f
        ShipId.LEECH -> 150f to 225f
    }

    private fun optimalFireRange(shipId: ShipId): Float = when (shipId) {
        ShipId.VANGUARD -> 720f
        ShipId.AEGIS -> 310f
        ShipId.TITAN -> 580f
        ShipId.MIRAGE -> 180f
        ShipId.VIPER -> 340f
        ShipId.LEECH -> 240f
    }

    private fun fireConeDeg(shipId: ShipId): Float = when (shipId) {
        ShipId.MIRAGE -> 50f
        ShipId.LEECH -> 10f
        ShipId.VANGUARD -> 24f
        else -> 16f
    }

    private fun primaryProjectileSpeed(shipId: ShipId): Float = when (shipId) {
        ShipId.VANGUARD -> WeaponAndSpecialSystem.VANGUARD_TORPEDO_SPEED
        ShipId.AEGIS -> WeaponAndSpecialSystem.AEGIS_ION_SPEED
        ShipId.TITAN -> WeaponAndSpecialSystem.TITAN_LANCE_SPEED
        ShipId.VIPER -> WeaponAndSpecialSystem.VIPER_DART_SPEED
        ShipId.MIRAGE, ShipId.LEECH -> 10_000f // Hitscan beams
    }

    companion object {
        fun paramsFor(difficulty: AiDifficulty): TierParams = when (difficulty) {
            AiDifficulty.CADET -> TierParams(
                evalIntervalSec = 0.32f,
                aimLeadFactor = 0.25f,
                aimJitterDeg = 14.0f,
                defenseDelaySec = 0.26f,
                specialRollChance = 0.25f,
                specialExtraCdMult = 1.8f,
                avoidHorizonSec = 0.40f,
                energyReserveRatio = 0.0f,
                usesGravityWhip = false,
            )
            AiDifficulty.VETERAN -> TierParams(
                evalIntervalSec = 0.16f,
                aimLeadFactor = 0.68f,
                aimJitterDeg = 6.0f,
                defenseDelaySec = 0.14f,
                specialRollChance = 0.75f,
                specialExtraCdMult = 1.15f,
                avoidHorizonSec = 0.65f,
                energyReserveRatio = 0.20f,
                usesGravityWhip = false,
            )
            AiDifficulty.ACE -> TierParams(
                evalIntervalSec = 0.06f,
                aimLeadFactor = 0.94f,
                aimJitterDeg = 2.0f,
                defenseDelaySec = 0.08f,
                specialRollChance = 0.95f,
                specialExtraCdMult = 1.0f,
                avoidHorizonSec = 0.90f,
                energyReserveRatio = 0.30f,
                usesGravityWhip = true,
            )
        }
    }
}
