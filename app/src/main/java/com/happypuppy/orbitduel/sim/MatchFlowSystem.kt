package com.happypuppy.orbitduel.sim

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Pure-Kotlin match progression controller for Quick Duel, Squad Clash (3v3),
 * and Arcade Gauntlet (6-bout escalating ladder).
 * Zero android.* or com.badlogic.gdx.* imports.
 */
class MatchFlowSystem {
    var mode: GameMode = GameMode.QUICK_DUEL
        private set
    var baseDifficulty: AiDifficulty = AiDifficulty.VETERAN
        private set

    val p1Fleet: MutableList<FleetSlotState> = mutableListOf()
    val p2Fleet: MutableList<FleetSlotState> = mutableListOf()
    var p1ActiveIndex: Int = 0
        private set
    var p2ActiveIndex: Int = 0
        private set

    var gauntletBoutIndex: Int = 0 // 0..5 (display as 1..6)
        private set
    var gauntletRivals: List<ShipId> = emptyList()
        private set
    var gauntletElapsedSec: Float = 0f
        private set
    var p1PlayerShipForGauntlet: ShipId = ShipId.VANGUARD
        private set

    var roundWinnerSlot: Int = -1
        private set
    var matchWinnerSlot: Int = -1
        private set

    fun startQuickDuel(p1Ship: ShipId, p2Ship: ShipId, difficulty: AiDifficulty) {
        mode = GameMode.QUICK_DUEL
        baseDifficulty = difficulty
        p1Fleet.clear()
        p2Fleet.clear()
        p1Fleet.add(FleetSlotState(p1Ship, ShipCatalog.specOf(p1Ship).maxCrew))
        p2Fleet.add(FleetSlotState(p2Ship, ShipCatalog.specOf(p2Ship).maxCrew))
        p1ActiveIndex = 0
        p2ActiveIndex = 0
        gauntletBoutIndex = 0
        gauntletRivals = emptyList()
        gauntletElapsedSec = 0f
        roundWinnerSlot = -1
        matchWinnerSlot = -1
    }

    fun startSquadClash(
        p1Ships: List<ShipId>,
        p2Ships: List<ShipId>,
        difficulty: AiDifficulty,
    ) {
        require(ShipCatalog.isValidSquad(p1Ships)) { "Invalid P1 squad: $p1Ships" }
        require(ShipCatalog.isValidSquad(p2Ships)) { "Invalid P2 squad: $p2Ships" }
        mode = GameMode.SQUAD_CLASH
        baseDifficulty = difficulty
        p1Fleet.clear()
        p2Fleet.clear()
        p1Ships.forEach { id -> p1Fleet.add(FleetSlotState(id, ShipCatalog.specOf(id).maxCrew)) }
        p2Ships.forEach { id -> p2Fleet.add(FleetSlotState(id, ShipCatalog.specOf(id).maxCrew)) }
        p1ActiveIndex = 0
        p2ActiveIndex = 0
        gauntletBoutIndex = 0
        gauntletRivals = emptyList()
        gauntletElapsedSec = 0f
        roundWinnerSlot = -1
        matchWinnerSlot = -1
    }

    fun startArcadeGauntlet(p1Ship: ShipId) {
        mode = GameMode.ARCADE_GAUNTLET
        p1PlayerShipForGauntlet = p1Ship
        baseDifficulty = AiDifficulty.CADET
        p1Fleet.clear()
        p2Fleet.clear()
        p1Fleet.add(FleetSlotState(p1Ship, ShipCatalog.specOf(p1Ship).maxCrew))
        gauntletRivals = buildGauntletLadder(p1Ship)
        gauntletRivals.forEach { id -> p2Fleet.add(FleetSlotState(id, ShipCatalog.specOf(id).maxCrew)) }
        p1ActiveIndex = 0
        p2ActiveIndex = 0
        gauntletBoutIndex = 0
        gauntletElapsedSec = 0f
        roundWinnerSlot = -1
        matchWinnerSlot = -1
    }

    fun buildGauntletLadder(playerShip: ShipId): List<ShipId> {
        val others = ShipId.entries.filter { it != playerShip }
        // Order: favorable first (Cadet), even/mid (Veteran), unfavorable (Ace), final Bout 6 = mirror Ace
        val favorable = others.filter { ShipCatalog.matchup(playerShip, it) == MatchupRating.FAVORABLE }
        val even = others.filter { ShipCatalog.matchup(playerShip, it) == MatchupRating.EVEN }
        val unfavorable = others.filter { ShipCatalog.matchup(playerShip, it) == MatchupRating.UNFAVORABLE }
        return favorable + even + unfavorable + listOf(playerShip)
    }

    fun currentRoundDifficulty(): AiDifficulty = when (mode) {
        GameMode.ARCADE_GAUNTLET -> when (gauntletBoutIndex) {
            0, 1 -> AiDifficulty.CADET
            2, 3 -> AiDifficulty.VETERAN
            else -> AiDifficulty.ACE
        }
        else -> baseDifficulty
    }

    fun activeP1Slot(): FleetSlotState = p1Fleet[p1ActiveIndex]
    fun activeP2Slot(): FleetSlotState = p2Fleet[p2ActiveIndex]

    fun aliveCount(slot: Int): Int {
        val fleet = if (slot == 0) p1Fleet else p2Fleet
        return fleet.count { !it.destroyed }
    }

    fun totalFleetCount(slot: Int): Int = if (slot == 0) p1Fleet.size else p2Fleet.size

    fun addGauntletTime(dt: Float) {
        if (mode == GameMode.ARCADE_GAUNTLET) {
            gauntletElapsedSec += dt
        }
    }

    enum class PostRoundAction {
        MATCH_OVER,
        PLAYER_DEPLOY_NEXT,
        AUTO_NEXT_ROUND,
    }

    /**
     * Applies round outcome to fleets (carry-over crew + field repair) and returns
     * the next transition required by the game state machine.
     */
    fun onRoundFinished(winnerSlot: Int, survivingCrew: Int): PostRoundAction {
        roundWinnerSlot = winnerSlot
        val loserSlot = 1 - winnerSlot

        when (mode) {
            GameMode.QUICK_DUEL -> {
                if (loserSlot == 0) {
                    p1Fleet[0].crewRemaining = 0
                    p1Fleet[0].destroyed = true
                    p2Fleet[0].crewRemaining = survivingCrew
                } else {
                    p2Fleet[0].crewRemaining = 0
                    p2Fleet[0].destroyed = true
                    p1Fleet[0].crewRemaining = survivingCrew
                }
                matchWinnerSlot = winnerSlot
                return PostRoundAction.MATCH_OVER
            }

            GameMode.SQUAD_CLASH -> {
                if (winnerSlot == 0) {
                    // P1 won: carry over crew + 2 field repair (capped at maxCrew)
                    val p1Slot = p1Fleet[p1ActiveIndex]
                    val maxC = ShipCatalog.specOf(p1Slot.shipId).maxCrew
                    p1Slot.crewRemaining = min(maxC, max(1, survivingCrew) + SQUAD_FIELD_REPAIR)
                    p2Fleet[p2ActiveIndex].crewRemaining = 0
                    p2Fleet[p2ActiveIndex].destroyed = true

                    if (aliveCount(1) <= 0) {
                        matchWinnerSlot = 0
                        return PostRoundAction.MATCH_OVER
                    }
                    // CPU chooses highest-counter surviving ship against P1's surviving ship
                    p2ActiveIndex = pickCpuCounterShipIndex(p1Slot.shipId)
                    return PostRoundAction.AUTO_NEXT_ROUND
                } else {
                    // CPU won: carry over crew + 2 field repair
                    val p2Slot = p2Fleet[p2ActiveIndex]
                    val maxC = ShipCatalog.specOf(p2Slot.shipId).maxCrew
                    p2Slot.crewRemaining = min(maxC, max(1, survivingCrew) + SQUAD_FIELD_REPAIR)
                    p1Fleet[p1ActiveIndex].crewRemaining = 0
                    p1Fleet[p1ActiveIndex].destroyed = true

                    if (aliveCount(0) <= 0) {
                        matchWinnerSlot = 1
                        return PostRoundAction.MATCH_OVER
                    }
                    // Player chooses next surviving ship on SHIP_DEPLOY card
                    return PostRoundAction.PLAYER_DEPLOY_NEXT
                }
            }

            GameMode.ARCADE_GAUNTLET -> {
                if (winnerSlot == 1) {
                    p1Fleet[0].crewRemaining = 0
                    p1Fleet[0].destroyed = true
                    matchWinnerSlot = 1
                    return PostRoundAction.MATCH_OVER
                }
                // Player won this bout
                p2Fleet[p2ActiveIndex].crewRemaining = 0
                p2Fleet[p2ActiveIndex].destroyed = true

                if (gauntletBoutIndex >= GAUNTLET_BOUT_COUNT - 1) {
                    val p1Slot = p1Fleet[0]
                    p1Slot.crewRemaining = max(1, survivingCrew)
                    matchWinnerSlot = 0
                    return PostRoundAction.MATCH_OVER
                }

                // Repair +50% of missing crew (minimum +4, capped at maxCrew)
                val p1Slot = p1Fleet[0]
                val maxC = ShipCatalog.specOf(p1Slot.shipId).maxCrew
                val clampedCrew = survivingCrew.coerceIn(1, maxC)
                val missing = maxC - clampedCrew
                val repair = max(GAUNTLET_MIN_REPAIR, ceil(missing * 0.5).toInt())
                p1Slot.crewRemaining = min(maxC, clampedCrew + repair)

                gauntletBoutIndex++
                p2ActiveIndex = gauntletBoutIndex
                return PostRoundAction.AUTO_NEXT_ROUND
            }
        }
    }

    fun selectPlayerDeployShip(index: Int): Boolean {
        if (index !in p1Fleet.indices) return false
        if (p1Fleet[index].destroyed) return false
        p1ActiveIndex = index
        return true
    }

    /**
     * Picks the CPU's surviving ship index with the highest counter score against [playerShip].
     */
    fun pickCpuCounterShipIndex(playerShip: ShipId): Int {
        var bestIdx = -1
        var bestScore = -1
        var bestCost = -1
        for (i in p2Fleet.indices) {
            val slot = p2Fleet[i]
            if (slot.destroyed) continue
            val score = ShipCatalog.matchupScore(slot.shipId, playerShip)
            val cost = ShipCatalog.specOf(slot.shipId).pointCost
            if (score > bestScore || (score == bestScore && cost > bestCost)) {
                bestScore = score
                bestCost = cost
                bestIdx = i
            }
        }
        return if (bestIdx >= 0) bestIdx else 0
    }

    fun applyMatchResultToRecords(records: OrbitRecords): OrbitRecords {
        val won = matchWinnerSlot == 0
        return when (mode) {
            GameMode.QUICK_DUEL -> records.copy(
                duelWins = records.duelWins + if (won) 1 else 0,
                duelLosses = records.duelLosses + if (won) 0 else 1,
            )
            GameMode.SQUAD_CLASH -> records.copy(
                squadWins = records.squadWins + if (won) 1 else 0,
                squadLosses = records.squadLosses + if (won) 0 else 1,
            )
            GameMode.ARCADE_GAUNTLET -> {
                if (won) {
                    val timeMs = (gauntletElapsedSec * 1000f).toLong().coerceAtLeast(1L)
                    val bestTime = if (records.bestGauntletTimeMs <= 0L) timeMs else min(records.bestGauntletTimeMs, timeMs)
                    val newStreak = records.currentGauntletStreak + 1
                    records.copy(
                        bestGauntletTimeMs = bestTime,
                        currentGauntletStreak = newStreak,
                        bestGauntletStreak = max(records.bestGauntletStreak, newStreak),
                        gauntletClearedMask = records.gauntletClearedMask or p1PlayerShipForGauntlet.bitMask,
                    )
                } else {
                    records.copy(currentGauntletStreak = 0)
                }
            }
        }
    }

    companion object {
        const val SQUAD_FIELD_REPAIR = 2
        const val GAUNTLET_MIN_REPAIR = 4
        const val GAUNTLET_BOUT_COUNT = 6
    }
}
