package com.happypuppy.orbitduel.sim

/**
 * Master stat table for all 6 original-IP ships, 60-point Squad Clash presets,
 * and the symmetric 6x6 counter matchup matrix (each ship has 2+, 1=, 2-).
 * Pure Kotlin; zero Android or libGDX imports.
 */
object ShipCatalog {
    const val SQUAD_BUDGET = 60
    const val SQUAD_SIZE = 3

    val ALL_SHIPS: List<ShipSpec> = listOf(
        ShipSpec(
            id = ShipId.VANGUARD,
            displayName = "Vanguard Cruiser",
            shortName = "VANGUARD",
            archetype = "Balanced Cruiser",
            pointCost = 14,
            maxCrew = 20,
            maxEnergy = 20f,
            energyRegenPerSec = 2.6f,
            mass = 6.0f,
            maxSpeed = 235f,
            thrustAccel = 300f,
            turnRateDegPerSec = 185f,
            hullRadius = 21f,
            gravityScale = 1.0f,
            dragPerSec = PhysicsAndGravitySystem.STANDARD_DRAG_PER_SEC,
            warpDistance = 460f,
            primaryName = "Homing Torpedo",
            primaryCost = 8f,
            primaryCooldown = 0.75f,
            primarySummary = "4 DMG homing torpedo (max 2)",
            specialName = "Point-Defense Laser",
            specialCost = 4f,
            specialCooldown = 0.28f,
            specialSummary = "Auto-zaps missiles, drones & foes",
        ),
        ShipSpec(
            id = ShipId.AEGIS,
            displayName = "Aegis Interceptor",
            shortName = "AEGIS",
            archetype = "Agile Shield Brawler",
            pointCost = 20,
            maxCrew = 20,
            maxEnergy = 14f,
            energyRegenPerSec = 3.4f,
            mass = 4.5f,
            maxSpeed = 305f,
            thrustAccel = 430f,
            turnRateDegPerSec = 245f,
            hullRadius = 18f,
            gravityScale = 1.0f,
            dragPerSec = PhysicsAndGravitySystem.STANDARD_DRAG_PER_SEC,
            warpDistance = 460f,
            primaryName = "Twin Ion Cannons",
            primaryCost = 2f,
            primaryCooldown = 0.20f,
            primarySummary = "Rapid twin 1-DMG ion bolts",
            specialName = "Timed Energy Shield",
            specialCost = 4f,
            specialCooldown = 0.45f,
            specialSummary = "0.38s total block & hull repel",
        ),
        ShipSpec(
            id = ShipId.TITAN,
            displayName = "Titan Carrier",
            shortName = "TITAN",
            archetype = "Heavy Drone Juggernaut",
            pointCost = 26,
            maxCrew = 38,
            maxEnergy = 36f,
            energyRegenPerSec = 4.2f,
            mass = 10.0f,
            maxSpeed = 200f,
            thrustAccel = 250f,
            turnRateDegPerSec = 125f,
            hullRadius = 26f,
            gravityScale = 1.0f,
            dragPerSec = PhysicsAndGravitySystem.STANDARD_DRAG_PER_SEC,
            warpDistance = 460f,
            primaryName = "Heavy Plasma Lance",
            primaryCost = 6f,
            primaryCooldown = 0.48f,
            primarySummary = "6 DMG long-range plasma bolt",
            specialName = "Micro-Drones",
            specialCost = 8f,
            specialCooldown = 0.60f,
            specialSummary = "Launches crewed orbit drones",
        ),
        ShipSpec(
            id = ShipId.MIRAGE,
            displayName = "Mirage Skiff",
            shortName = "MIRAGE",
            archetype = "Low-Inertia Trickster",
            pointCost = 16,
            maxCrew = 8,
            maxEnergy = 20f,
            energyRegenPerSec = 3.6f,
            mass = 1.8f,
            maxSpeed = 285f,
            thrustAccel = 580f,
            turnRateDegPerSec = 340f,
            hullRadius = 14f,
            gravityScale = 0.0f,
            dragPerSec = PhysicsAndGravitySystem.MIRAGE_DRAG_PER_SEC,
            warpDistance = 460f,
            primaryName = "Arc Beam",
            primaryCost = 2f,
            primaryCooldown = 0.26f,
            primarySummary = "Auto-aiming 1-DMG short arc",
            specialName = "Blink Teleport",
            specialCost = 5f,
            specialCooldown = 0.70f,
            specialSummary = "Phase warp, breaks locks & snare",
        ),
        ShipSpec(
            id = ShipId.VIPER,
            displayName = "Viper Striker",
            shortName = "VIPER",
            archetype = "High-Speed Kiter",
            pointCost = 18,
            maxCrew = 26,
            maxEnergy = 14f,
            energyRegenPerSec = 3.2f,
            mass = 4.0f,
            maxSpeed = 355f,
            thrustAccel = 460f,
            turnRateDegPerSec = 255f,
            hullRadius = 17f,
            gravityScale = 1.0f,
            dragPerSec = PhysicsAndGravitySystem.STANDARD_DRAG_PER_SEC,
            warpDistance = 460f,
            primaryName = "Dart Blaster",
            primaryCost = 2f,
            primaryCooldown = 0.22f,
            primarySummary = "Fast 1-DMG forward dart gun",
            specialName = "Tail Torpedo",
            specialCost = 3f,
            specialCooldown = 0.42f,
            specialSummary = "2 DMG aft-fired homing rocket",
        ),
        ShipSpec(
            id = ShipId.LEECH,
            displayName = "Leech Frigate",
            shortName = "LEECH",
            archetype = "Anti-Speed Controller",
            pointCost = 16,
            maxCrew = 22,
            maxEnergy = 32f,
            energyRegenPerSec = 3.0f,
            mass = 7.5f,
            maxSpeed = 185f,
            thrustAccel = 260f,
            turnRateDegPerSec = 175f,
            hullRadius = 20f,
            gravityScale = 1.0f,
            dragPerSec = PhysicsAndGravitySystem.STANDARD_DRAG_PER_SEC,
            warpDistance = 340f,
            primaryName = "Focused Beam",
            primaryCost = 2f,
            primaryCooldown = 0.22f,
            primarySummary = "2 DMG sustained laser beam",
            specialName = "Snare Drones",
            specialCost = 3f,
            specialCooldown = 0.45f,
            specialSummary = "Latching pods slow up to 5 stacks",
        ),
    )

    private val byId: Map<ShipId, ShipSpec> = ALL_SHIPS.associateBy { it.id }

    fun specOf(id: ShipId): ShipSpec = byId.getValue(id)

    val SQUAD_PRESETS: List<SquadPreset> = listOf(
        SquadPreset("Iron Bastion", listOf(ShipId.TITAN, ShipId.LEECH, ShipId.VANGUARD)),
        SquadPreset("Velocity Wing", listOf(ShipId.AEGIS, ShipId.VIPER, ShipId.MIRAGE)),
        SquadPreset("Balanced Trio", listOf(ShipId.AEGIS, ShipId.VIPER, ShipId.VANGUARD)),
        SquadPreset("Counter Strike", listOf(ShipId.VIPER, ShipId.LEECH, ShipId.MIRAGE)),
    )

    fun squadPoints(ships: List<ShipId>): Int = ships.sumOf { specOf(it).pointCost }

    fun isValidSquad(ships: List<ShipId>): Boolean =
        ships.size == SQUAD_SIZE && squadPoints(ships) <= SQUAD_BUDGET

    /**
     * Exact symmetric 6x6 matchup table from DESIGN_PLAN.md Section 3.4:
     * Every ship holds 2 FAVORABLE, 1 EVEN (plus mirror EVEN), 2 UNFAVORABLE.
     */
    fun matchup(ship: ShipId, opponent: ShipId): MatchupRating {
        if (ship == opponent) return MatchupRating.EVEN
        return when (ship) {
            ShipId.VANGUARD -> when (opponent) {
                ShipId.TITAN, ShipId.VIPER -> MatchupRating.FAVORABLE
                ShipId.AEGIS, ShipId.MIRAGE -> MatchupRating.UNFAVORABLE
                else -> MatchupRating.EVEN // LEECH
            }
            ShipId.AEGIS -> when (opponent) {
                ShipId.VANGUARD, ShipId.MIRAGE -> MatchupRating.FAVORABLE
                ShipId.TITAN, ShipId.LEECH -> MatchupRating.UNFAVORABLE
                else -> MatchupRating.EVEN // VIPER
            }
            ShipId.TITAN -> when (opponent) {
                ShipId.AEGIS, ShipId.LEECH -> MatchupRating.FAVORABLE
                ShipId.VANGUARD, ShipId.VIPER -> MatchupRating.UNFAVORABLE
                else -> MatchupRating.EVEN // MIRAGE
            }
            ShipId.MIRAGE -> when (opponent) {
                ShipId.VANGUARD, ShipId.LEECH -> MatchupRating.FAVORABLE
                ShipId.AEGIS, ShipId.VIPER -> MatchupRating.UNFAVORABLE
                else -> MatchupRating.EVEN // TITAN
            }
            ShipId.VIPER -> when (opponent) {
                ShipId.TITAN, ShipId.MIRAGE -> MatchupRating.FAVORABLE
                ShipId.VANGUARD, ShipId.LEECH -> MatchupRating.UNFAVORABLE
                else -> MatchupRating.EVEN // AEGIS
            }
            ShipId.LEECH -> when (opponent) {
                ShipId.AEGIS, ShipId.VIPER -> MatchupRating.FAVORABLE
                ShipId.TITAN, ShipId.MIRAGE -> MatchupRating.UNFAVORABLE
                else -> MatchupRating.EVEN // VANGUARD
            }
        }
    }

    fun matchupScore(ship: ShipId, opponent: ShipId): Int = when (matchup(ship, opponent)) {
        MatchupRating.FAVORABLE -> 2
        MatchupRating.EVEN -> 1
        MatchupRating.UNFAVORABLE -> 0
    }
}
