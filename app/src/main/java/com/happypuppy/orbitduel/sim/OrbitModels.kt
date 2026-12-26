package com.happypuppy.orbitduel.sim

/**
 * Pure-Kotlin data models, enums, deterministic PRNG, and immutable UI snapshots
 * for Orbit Duel. Zero android.* or com.badlogic.gdx.* imports.
 */

enum class GameMode {
    QUICK_DUEL,
    SQUAD_CLASH,
    ARCADE_GAUNTLET,
}

enum class GamePhase {
    INTRO,
    TITLE,
    QUICK_SELECT,
    SQUAD_DRAFT,
    GAUNTLET_SELECT,
    WARP_IN,
    PLAYING,
    PAUSED,
    ROUND_END,
    SHIP_DEPLOY,
    MATCH_OVER,
}

enum class ShipId(val bitMask: Int) {
    VANGUARD(1 shl 0),
    AEGIS(1 shl 1),
    TITAN(1 shl 2),
    MIRAGE(1 shl 3),
    VIPER(1 shl 4),
    LEECH(1 shl 5),
}

enum class AiDifficulty {
    CADET,
    VETERAN,
    ACE,
}

enum class ControlScheme {
    TWIN_THUMB,
    CLASSIC_BUTTONS,
}

enum class AiState {
    AVOID_PLANET,
    DEFEND,
    CONSERVE,
    KITE,
    ORBIT,
    ENGAGE,
}

enum class ProjectileKind {
    VANGUARD_TORPEDO,
    AEGIS_ION_BOLT,
    TITAN_PLASMA_LANCE,
    VIPER_DART,
    VIPER_TAIL_TORPEDO,
    LEECH_SNARE,
}

enum class BeamKind {
    VANGUARD_PD,
    MIRAGE_ARC,
    LEECH_FOCUSED,
    DRONE_ZAP,
}

enum class MatchupRating {
    FAVORABLE,
    EVEN,
    UNFAVORABLE,
}

/**
 * Deterministic 64-bit SplitMix64 PRNG for reproducible tests and replays.
 */
class SplitMix64(initialSeed: Long = DEFAULT_SEED) {
    private var state: Long = initialSeed

    fun reset(seed: Long) {
        state = seed
    }

    fun nextLong(): Long {
        state += -0x61c8864680b583ebL
        var z = state
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
        return z xor (z ushr 31)
    }

    fun nextFloat(): Float {
        return ((nextLong() ushr 40) and 0xFFFFFFL).toFloat() / 16777216f
    }

    fun nextRange(minInclusive: Float, maxExclusive: Float): Float {
        return minInclusive + nextFloat() * (maxExclusive - minInclusive)
    }

    fun nextInt(bound: Int): Int {
        if (bound <= 1) return 0
        val u = nextLong() ushr 1
        return (u % bound.toLong()).toInt()
    }

    companion object {
        const val DEFAULT_SEED = 0x50B17D0E1L
    }
}

/**
 * Per-frame input command consumed by a ship (human or AI).
 * Mutable fields allow zero-allocation reuse across frames while preserving value equality.
 */
data class ControlInput(
    var rotateDir: Float = 0f,          // -1..+1 (CCW positive, CW negative)
    var thrust: Boolean = false,
    var firePrimary: Boolean = false,
    var fireSpecial: Boolean = false,
    var aimAngleDeg: Float? = null,     // Optional directional stick heading (0..360)
    var aimMagnitude: Float = 0f,       // 0..1 directional stick magnitude
) {
    fun set(
        rotateDir: Float = 0f,
        thrust: Boolean = false,
        firePrimary: Boolean = false,
        fireSpecial: Boolean = false,
        aimAngleDeg: Float? = null,
        aimMagnitude: Float = 0f,
    ): ControlInput {
        this.rotateDir = rotateDir
        this.thrust = thrust
        this.firePrimary = firePrimary
        this.fireSpecial = fireSpecial
        this.aimAngleDeg = aimAngleDeg
        this.aimMagnitude = aimMagnitude
        return this
    }

    fun clear(): ControlInput = set()
}

data class ShipSpec(
    val id: ShipId,
    val displayName: String,
    val shortName: String,
    val archetype: String,
    val pointCost: Int,
    val maxCrew: Int,
    val maxEnergy: Float,
    val energyRegenPerSec: Float,
    val mass: Float,
    val maxSpeed: Float,
    val thrustAccel: Float,
    val turnRateDegPerSec: Float,
    val hullRadius: Float,
    val gravityScale: Float,
    val dragPerSec: Float,
    val warpDistance: Float,
    val primaryName: String,
    val primaryCost: Float,
    val primaryCooldown: Float,
    val primarySummary: String,
    val specialName: String,
    val specialCost: Float,
    val specialCooldown: Float,
    val specialSummary: String,
)

class ShipState(
    val slot: Int, // 0 = Player 1 (Cyan), 1 = Player 2 / CPU (Amber)
    var shipId: ShipId = ShipId.VANGUARD,
) {
    var x: Float = 0f
    var y: Float = 0f
    var vx: Float = 0f
    var vy: Float = 0f
    var angleDeg: Float = 0f

    var crew: Int = 20
    var maxCrew: Int = 20
    var energy: Float = 20f
    var maxEnergy: Float = 20f

    var primaryCooldown: Float = 0f
    var specialCooldown: Float = 0f

    var shieldTimer: Float = 0f
    var phaseInvulnTimer: Float = 0f
    var planetGraceTimer: Float = 0f
    var asteroidGraceTimer: Float = 0f
    var whipCooldownTimer: Float = 0f
    var whipTrailTimer: Float = 0f
    var hitFlashTimer: Float = 0f

    var thrusting: Boolean = false
    var alive: Boolean = true
    var warpInProgress: Float = 1f

    // Snare stacks (up to 5, each 12s remaining)
    val snareTimers: FloatArray = FloatArray(MAX_SNARE_STACKS)
    var snareCount: Int = 0

    // For AI / telemetry
    var lastAiState: AiState = AiState.ENGAGE
    var lastSpecialHint: Float? = null // optional stick direction for Mirage Blink

    fun spec(): ShipSpec = ShipCatalog.specOf(shipId)

    fun speedMultiplierFromSnares(): Float {
        if (snareCount <= 0) return 1f
        return (1f - snareCount * 0.13f).coerceAtLeast(0.38f)
    }

    fun accelMultiplierFromSnares(): Float {
        if (snareCount <= 0) return 1f
        return (1f - snareCount * 0.12f).coerceAtLeast(0.42f)
    }

    fun turnMultiplierFromSnares(): Float {
        if (snareCount <= 0) return 1f
        return (1f - snareCount * 0.12f).coerceAtLeast(0.40f)
    }

    fun effectiveMaxSpeed(): Float = spec().maxSpeed * speedMultiplierFromSnares()
    fun effectiveAccel(): Float = spec().thrustAccel * accelMultiplierFromSnares()
    fun effectiveTurnRate(): Float = spec().turnRateDegPerSec * turnMultiplierFromSnares()
    fun isShieldActive(): Boolean = shieldTimer > 0f
    fun isPhaseInvulnerable(): Boolean = phaseInvulnTimer > 0f

    fun clearSnares() {
        snareCount = 0
        for (i in 0 until MAX_SNARE_STACKS) {
            snareTimers[i] = 0f
        }
    }

    fun addSnare(duration: Float = SNARE_STACK_DURATION_SEC): Boolean {
        if (snareCount < MAX_SNARE_STACKS) {
            snareTimers[snareCount] = duration
            snareCount++
            return true
        }
        // Refresh shortest timer when already at cap
        var minIdx = 0
        for (i in 1 until snareCount) {
            if (snareTimers[i] < snareTimers[minIdx]) minIdx = i
        }
        snareTimers[minIdx] = duration
        return true
    }

    fun shedOneSnare(): Boolean {
        if (snareCount <= 0) return false
        snareCount--
        snareTimers[snareCount] = 0f
        return true
    }

    fun tickSnares(dt: Float) {
        var writeIdx = 0
        for (i in 0 until snareCount) {
            val remaining = snareTimers[i] - dt
            if (remaining > 0f) {
                snareTimers[writeIdx] = remaining
                writeIdx++
            }
        }
        for (i in writeIdx until snareCount) {
            snareTimers[i] = 0f
        }
        snareCount = writeIdx
    }

    companion object {
        const val MAX_SNARE_STACKS = 5
        const val SNARE_STACK_DURATION_SEC = 12.0f
    }
}

class ProjectileState(
    var id: Int = 0,
    var ownerSlot: Int = 0,
    var kind: ProjectileKind = ProjectileKind.VANGUARD_TORPEDO,
    var x: Float = 0f,
    var y: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var angleDeg: Float = 0f,
    var radius: Float = 6f,
    var speed: Float = 300f,
    var turnRateDeg: Float = 0f,
    var damage: Int = 1,
    var knockback: Float = 0f,
    var hp: Int = 1,
    var ttl: Float = 1f,
    var maxTtl: Float = 1f,
    var homing: Boolean = false,
    var lockBroken: Boolean = false,
    var active: Boolean = false,
)

class DroneState(
    var id: Int = 0,
    var ownerSlot: Int = 0,
    var x: Float = 0f,
    var y: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var angleDeg: Float = 0f,
    var hp: Int = 1,
    var age: Float = 0f,
    var zapCooldown: Float = 0.45f,
    var returning: Boolean = false,
    var active: Boolean = false,
)

class AsteroidState(
    var id: Int = 0,
    var isMedium: Boolean = true,
    var variant: Int = 0,
    var x: Float = 0f,
    var y: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var angleDeg: Float = 0f,
    var spinDegPerSec: Float = 35f,
    var radius: Float = 24f,
    var mass: Float = 3.0f,
    var hp: Int = 3,
    var maxHp: Int = 3,
    var active: Boolean = true,
    var respawnTimer: Float = 0f,
)

data class BeamFx(
    val ownerSlot: Int,
    val kind: BeamKind,
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float,
    var ttl: Float,
    val maxTtl: Float,
)

data class ExplosionFx(
    val x: Float,
    val y: Float,
    val radius: Float,
    var elapsed: Float,
    val duration: Float,
    val isMajor: Boolean,
)

data class BlinkFx(
    val ownerSlot: Int,
    val fromX: Float,
    val fromY: Float,
    val toX: Float,
    val toY: Float,
    var ttl: Float,
    val maxTtl: Float,
)

sealed class SimEvent {
    data class WeaponFired(val slot: Int, val shipId: ShipId, val isSpecial: Boolean) : SimEvent()
    data class ShieldActivated(val slot: Int) : SimEvent()
    data class ShieldBlocked(val slot: Int, val x: Float, val y: Float) : SimEvent()
    data class DroneLaunched(val slot: Int, val count: Int) : SimEvent()
    data class DroneZap(val slot: Int, val x: Float, val y: Float) : SimEvent()
    data class DroneDocked(val slot: Int) : SimEvent()
    data class MirageBlinked(val slot: Int, val shedSnare: Boolean) : SimEvent()
    data class SnareAttached(val targetSlot: Int, val stacks: Int) : SimEvent()
    data class ShipHit(val targetSlot: Int, val damage: Int, val x: Float, val y: Float) : SimEvent()
    data class ShipDestroyed(val slot: Int, val x: Float, val y: Float) : SimEvent()
    data class GravityWhipBoost(val slot: Int) : SimEvent()
    data class PlanetBounce(val slot: Int, val damage: Int, val x: Float, val y: Float) : SimEvent()
    data class AsteroidHit(val x: Float, val y: Float, val destroyed: Boolean) : SimEvent()
    data object SurgeWarning : SimEvent()
    data object SurgeStarted : SimEvent()
    data object OverloadStarted : SimEvent()
    data class RoundWon(val winnerSlot: Int) : SimEvent()
    data class MatchWon(val winnerSlot: Int, val mode: GameMode) : SimEvent()
}

data class FleetSlotState(
    val shipId: ShipId,
    var crewRemaining: Int,
    var destroyed: Boolean = false,
)

data class SquadPreset(
    val name: String,
    val ships: List<ShipId>,
) {
    val totalPoints: Int
        get() = ships.sumOf { ShipCatalog.specOf(it).pointCost }
}

data class OrbitSettings(
    val soundEnabled: Boolean = true,
    val musicEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val reducedMotion: Boolean = false,
    val highContrastRings: Boolean = true,
    val controlScheme: ControlScheme = ControlScheme.TWIN_THUMB,
    val selectedDifficulty: AiDifficulty = AiDifficulty.VETERAN,
    val savedSquadSlots: List<ShipId> = listOf(ShipId.AEGIS, ShipId.VIPER, ShipId.VANGUARD),
)

data class OrbitRecords(
    val duelWins: Int = 0,
    val duelLosses: Int = 0,
    val squadWins: Int = 0,
    val squadLosses: Int = 0,
    val bestGauntletTimeMs: Long = 0L,
    val bestGauntletStreak: Int = 0,
    val currentGauntletStreak: Int = 0,
    val gauntletClearedMask: Int = 0,
) {
    fun hasGauntletStar(shipId: ShipId): Boolean = (gauntletClearedMask and shipId.bitMask) != 0
}

data class OrbitSaveData(
    val settings: OrbitSettings = OrbitSettings(),
    val records: OrbitRecords = OrbitRecords(),
)

data class HudSnapshot(
    var phase: GamePhase = GamePhase.INTRO,
    var mode: GameMode = GameMode.QUICK_DUEL,
    var difficulty: AiDifficulty = AiDifficulty.VETERAN,
    var p1Ship: ShipId = ShipId.VANGUARD,
    var p1Crew: Int = 20,
    var p1MaxCrew: Int = 20,
    var p1Energy: Float = 20f,
    var p1MaxEnergy: Float = 20f,
    var p1Snares: Int = 0,
    var p1FleetAlive: Int = 1,
    var p1FleetTotal: Int = 1,
    var p2Ship: ShipId = ShipId.VIPER,
    var p2Crew: Int = 26,
    var p2MaxCrew: Int = 26,
    var p2Energy: Float = 14f,
    var p2MaxEnergy: Float = 14f,
    var p2Snares: Int = 0,
    var p2FleetAlive: Int = 1,
    var p2FleetTotal: Int = 1,
    var roundClockSec: Float = 0f,
    var surgeWarningActive: Boolean = false,
    var surgeActive: Boolean = false,
    var overloadActive: Boolean = false,
    var gauntletBout: Int = 1,
    var gauntletTotalBouts: Int = 6,
    var winnerSlot: Int = -1,
    var roundWinnerSlot: Int = -1,
)
