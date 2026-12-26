package com.happypuppy.orbitduel.sim

import kotlin.math.min

/**
 * Top-level pure-Kotlin game engine: fixed 60 Hz accumulator, canonical lifecycle
 * state machine, title-screen attract duel, event draining, and dirty HUD snapshots.
 * Zero android.* or com.badlogic.gdx.* imports.
 */
class OrbitEngine(
    initialSave: OrbitSaveData = OrbitSaveData(),
    seed: Long = SplitMix64.DEFAULT_SEED,
) {
    val sim: OrbitSimulation = OrbitSimulation(seed)
    val matchFlow: MatchFlowSystem = MatchFlowSystem()
    val cpuAi: AiController = AiController(initialSave.settings.selectedDifficulty)
    private val attractP1Ai: AiController = AiController(AiDifficulty.VETERAN)
    private val attractP2Ai: AiController = AiController(AiDifficulty.VETERAN)

    var settings: OrbitSettings = initialSave.settings
        private set
    var records: OrbitRecords = initialSave.records
        private set

    var phase: GamePhase = GamePhase.INTRO
        private set

    // Menu selection state
    var quickP1Ship: ShipId = ShipId.VANGUARD
    var quickP2Ship: ShipId = ShipId.VIPER
    var quickP1Random: Boolean = false
    var quickP2Random: Boolean = false
    var draftSquad: MutableList<ShipId> = initialSave.settings.savedSquadSlots.toMutableList()
    var gauntletShip: ShipId = ShipId.AEGIS

    private var accumulator: Float = 0f
    private var roundEndTimer: Float = 0f
    private var hitstopTimer: Float = 0f
    private var pendingEvents: MutableList<SimEvent> = mutableListOf()
    private var lastSnapshot: HudSnapshot = HudSnapshot()
    private var snapshotDirty: Boolean = true
    private var onSaveChanged: ((OrbitSaveData) -> Unit)? = null

    init {
        startAttractDemo()
    }

    fun setSaveListener(listener: (OrbitSaveData) -> Unit) {
        onSaveChanged = listener
    }

    fun updateSettings(newSettings: OrbitSettings) {
        settings = newSettings
        cpuAi.difficulty = newSettings.selectedDifficulty
        if (ShipCatalog.isValidSquad(newSettings.savedSquadSlots)) {
            draftSquad = newSettings.savedSquadSlots.toMutableList()
        }
        snapshotDirty = true
        notifySave()
    }

    fun resetRecords() {
        records = OrbitRecords()
        snapshotDirty = true
        notifySave()
    }

    fun finishIntro() {
        if (phase == GamePhase.INTRO) {
            phase = GamePhase.TITLE
            snapshotDirty = true
        }
    }

    fun openTitle() {
        phase = GamePhase.TITLE
        startAttractDemo()
        snapshotDirty = true
    }

    fun openQuickSelect() {
        phase = GamePhase.QUICK_SELECT
        snapshotDirty = true
    }

    fun openSquadDraft() {
        phase = GamePhase.SQUAD_DRAFT
        snapshotDirty = true
    }

    fun openGauntletSelect() {
        phase = GamePhase.GAUNTLET_SELECT
        snapshotDirty = true
    }

    fun launchQuickDuel(
        p1: ShipId? = null,
        p2: ShipId? = null,
        difficulty: AiDifficulty = settings.selectedDifficulty,
        seed: Long? = null,
    ) {
        val chosenP1 = p1 ?: if (quickP1Random) randomShip() else quickP1Ship
        val chosenP2 = p2 ?: if (quickP2Random) randomShip() else quickP2Ship
        quickP1Ship = chosenP1
        quickP2Ship = chosenP2
        matchFlow.startQuickDuel(chosenP1, chosenP2, difficulty)
        beginNextRound(seed)
    }

    fun launchSquadClash(
        playerSquad: List<ShipId> = draftSquad.toList(),
        cpuSquad: List<ShipId>? = null,
        difficulty: AiDifficulty = settings.selectedDifficulty,
        seed: Long? = null,
    ): Boolean {
        if (!ShipCatalog.isValidSquad(playerSquad)) return false
        val opponentSquad = cpuSquad ?: pickRandomValidSquad()
        settings = settings.copy(savedSquadSlots = playerSquad)
        notifySave()
        matchFlow.startSquadClash(playerSquad, opponentSquad, difficulty)
        beginNextRound(seed)
        return true
    }

    fun launchArcadeGauntlet(
        ship: ShipId = gauntletShip,
        seed: Long? = null,
    ) {
        gauntletShip = ship
        matchFlow.startArcadeGauntlet(ship)
        beginNextRound(seed)
    }

    fun rematch() {
        when (matchFlow.mode) {
            GameMode.QUICK_DUEL -> launchQuickDuel(quickP1Ship, quickP2Ship, matchFlow.baseDifficulty)
            GameMode.SQUAD_CLASH -> launchSquadClash(draftSquad.toList(), difficulty = matchFlow.baseDifficulty)
            GameMode.ARCADE_GAUNTLET -> launchArcadeGauntlet(gauntletShip)
        }
    }

    fun swapQuickDuelShipsAndRematch() {
        val prevP1 = quickP1Ship
        quickP1Ship = quickP2Ship
        quickP2Ship = prevP1
        launchQuickDuel(quickP1Ship, quickP2Ship, matchFlow.baseDifficulty)
    }

    fun deployPlayerShip(fleetIndex: Int): Boolean {
        if (phase != GamePhase.SHIP_DEPLOY) return false
        if (!matchFlow.selectPlayerDeployShip(fleetIndex)) return false
        beginNextRound(null)
        return true
    }

    fun pauseGame() {
        if (phase == GamePhase.PLAYING || phase == GamePhase.WARP_IN) {
            phase = GamePhase.PAUSED
            sim.ships[0].thrusting = false
            sim.ships[1].thrusting = false
            snapshotDirty = true
        }
    }

    fun resumeGame() {
        if (phase == GamePhase.PAUSED) {
            phase = if (sim.warpInTimer > 0f) GamePhase.WARP_IN else GamePhase.PLAYING
            snapshotDirty = true
        }
    }

    fun update(rawDt: Float, playerInput: ControlInput, reducedMotion: Boolean = settings.reducedMotion) {
        val clampedDt = min(rawDt.coerceAtLeast(0f), MAX_FRAME_DT)
        accumulator += clampedDt

        var substeps = 0
        while (accumulator >= STEP && substeps < MAX_SUBSTEPS) {
            stepFixed(STEP, playerInput, reducedMotion)
            accumulator -= STEP
            substeps++
        }
        if (substeps == MAX_SUBSTEPS && accumulator > STEP) {
            accumulator = 0f
        }
    }

    private fun stepFixed(dt: Float, playerInput: ControlInput, reducedMotion: Boolean) {
        when (phase) {
            GamePhase.INTRO,
            GamePhase.TITLE,
            GamePhase.QUICK_SELECT,
            GamePhase.SQUAD_DRAFT,
            GamePhase.GAUNTLET_SELECT,
            -> {
                // Live animated attract duel in the background
                val in1 = attractP1Ai.computeInput(sim.ships[0], sim.ships[1], sim, dt)
                val in2 = attractP2Ai.computeInput(sim.ships[1], sim.ships[0], sim, dt)
                sim.stepCombat(in1, in2, dt)
                sim.events.clear()
                if (sim.roundResolved) {
                    startAttractDemo()
                }
            }

            GamePhase.WARP_IN -> {
                if (sim.stepWarpIn(dt)) {
                    phase = GamePhase.PLAYING
                    snapshotDirty = true
                }
                drainSimEvents(reducedMotion)
            }

            GamePhase.PLAYING -> {
                if (hitstopTimer > 0f && !reducedMotion) {
                    hitstopTimer = (hitstopTimer - dt).coerceAtLeast(0f)
                    sim.stepVisualFx(dt)
                    return
                }
                matchFlow.addGauntletTime(dt)
                val cpuInput = cpuAi.computeInput(sim.ships[1], sim.ships[0], sim, dt)
                sim.stepCombat(playerInput, cpuInput, dt)
                drainSimEvents(reducedMotion)
                snapshotDirty = true

                if (sim.roundResolved) {
                    phase = GamePhase.ROUND_END
                    roundEndTimer = ROUND_END_PAUSE_SEC
                    snapshotDirty = true
                }
            }

            GamePhase.ROUND_END -> {
                sim.stepVisualFx(dt)
                roundEndTimer -= dt
                if (roundEndTimer <= 0f) {
                    advanceAfterRoundEnd()
                }
            }

            GamePhase.PAUSED,
            GamePhase.SHIP_DEPLOY,
            GamePhase.MATCH_OVER,
            -> {
                // Simulation frozen cleanly while modals are open
            }
        }
    }

    private fun advanceAfterRoundEnd() {
        val winner = sim.roundWinnerSlot.coerceIn(0, 1)
        val survivingCrew = sim.ships[winner].crew
        when (matchFlow.onRoundFinished(winner, survivingCrew)) {
            MatchFlowSystem.PostRoundAction.MATCH_OVER -> {
                phase = GamePhase.MATCH_OVER
                records = matchFlow.applyMatchResultToRecords(records)
                pendingEvents.add(SimEvent.MatchWon(matchFlow.matchWinnerSlot, matchFlow.mode))
                notifySave()
                snapshotDirty = true
            }
            MatchFlowSystem.PostRoundAction.PLAYER_DEPLOY_NEXT -> {
                phase = GamePhase.SHIP_DEPLOY
                snapshotDirty = true
            }
            MatchFlowSystem.PostRoundAction.AUTO_NEXT_ROUND -> {
                beginNextRound(null)
            }
        }
    }

    private fun beginNextRound(seed: Long?) {
        val p1Slot = matchFlow.activeP1Slot()
        val p2Slot = matchFlow.activeP2Slot()
        cpuAi.difficulty = matchFlow.currentRoundDifficulty()
        sim.setupRound(
            p1Id = p1Slot.shipId,
            p1Crew = p1Slot.crewRemaining,
            p2Id = p2Slot.shipId,
            p2Crew = p2Slot.crewRemaining,
            seed = seed,
        )
        cpuAi.reset(sim.rng)
        hitstopTimer = 0f
        phase = GamePhase.WARP_IN
        snapshotDirty = true
    }

    private fun startAttractDemo() {
        val all = ShipId.entries
        val s1 = all[sim.rng.nextInt(all.size)]
        var s2 = all[sim.rng.nextInt(all.size)]
        if (s2 == s1) s2 = all[(all.indexOf(s1) + 1) % all.size]
        sim.setupRound(
            p1Id = s1,
            p1Crew = ShipCatalog.specOf(s1).maxCrew,
            p2Id = s2,
            p2Crew = ShipCatalog.specOf(s2).maxCrew,
        )
        sim.warpInTimer = 0f
        sim.ships[0].warpInProgress = 1f
        sim.ships[1].warpInProgress = 1f
        attractP1Ai.reset(sim.rng)
        attractP2Ai.reset(sim.rng)
    }

    private fun drainSimEvents(reducedMotion: Boolean) {
        if (sim.events.isEmpty()) return
        for (i in 0 until sim.events.size) {
            val ev = sim.events[i]
            pendingEvents.add(ev)
            if (!reducedMotion) {
                when (ev) {
                    is SimEvent.ShipDestroyed -> hitstopTimer = HITSTOP_KILL_SEC
                    is SimEvent.ShipHit -> if (ev.damage >= 4) hitstopTimer = HITSTOP_HEAVY_SEC
                    else -> Unit
                }
            }
        }
        sim.events.clear()
    }

    fun consumeEvents(out: MutableList<SimEvent>) {
        if (pendingEvents.isEmpty()) return
        out.addAll(pendingEvents)
        pendingEvents.clear()
    }

    fun hudSnapshot(): HudSnapshot {
        if (!snapshotDirty) return lastSnapshot
        val p1 = sim.ships[0]
        val p2 = sim.ships[1]
        lastSnapshot.phase = phase
        lastSnapshot.mode = matchFlow.mode
        lastSnapshot.difficulty = matchFlow.currentRoundDifficulty()
        lastSnapshot.p1Ship = p1.shipId
        lastSnapshot.p1Crew = p1.crew
        lastSnapshot.p1MaxCrew = p1.maxCrew
        lastSnapshot.p1Energy = p1.energy
        lastSnapshot.p1MaxEnergy = p1.maxEnergy
        lastSnapshot.p1Snares = p1.snareCount
        lastSnapshot.p1FleetAlive = matchFlow.aliveCount(0)
        lastSnapshot.p1FleetTotal = matchFlow.totalFleetCount(0)
        lastSnapshot.p2Ship = p2.shipId
        lastSnapshot.p2Crew = p2.crew
        lastSnapshot.p2MaxCrew = p2.maxCrew
        lastSnapshot.p2Energy = p2.energy
        lastSnapshot.p2MaxEnergy = p2.maxEnergy
        lastSnapshot.p2Snares = p2.snareCount
        lastSnapshot.p2FleetAlive = matchFlow.aliveCount(1)
        lastSnapshot.p2FleetTotal = matchFlow.totalFleetCount(1)
        lastSnapshot.roundClockSec = sim.roundClockSec
        lastSnapshot.surgeWarningActive = sim.surgeWarningEmitted && !sim.surgeActive
        lastSnapshot.surgeActive = sim.surgeActive
        lastSnapshot.overloadActive = sim.overloadActive
        lastSnapshot.gauntletBout = matchFlow.gauntletBoutIndex + 1
        lastSnapshot.gauntletTotalBouts = MatchFlowSystem.GAUNTLET_BOUT_COUNT
        lastSnapshot.winnerSlot = matchFlow.matchWinnerSlot
        lastSnapshot.roundWinnerSlot = matchFlow.roundWinnerSlot
        snapshotDirty = false
        return lastSnapshot
    }

    fun randomShip(): ShipId = ShipId.entries[sim.rng.nextInt(ShipId.entries.size)]

    fun pickRandomValidSquad(): List<ShipId> {
        val all = ShipId.entries
        for (attempt in 0 until 40) {
            val pick = listOf(
                all[sim.rng.nextInt(all.size)],
                all[sim.rng.nextInt(all.size)],
                all[sim.rng.nextInt(all.size)],
            )
            if (ShipCatalog.isValidSquad(pick)) return pick
        }
        return ShipCatalog.SQUAD_PRESETS[sim.rng.nextInt(ShipCatalog.SQUAD_PRESETS.size)].ships
    }

    private fun notifySave() {
        onSaveChanged?.invoke(OrbitSaveData(settings, records))
    }

    companion object {
        const val STEP = 1f / 60f
        const val MAX_FRAME_DT = 0.05f
        const val MAX_SUBSTEPS = 4
        const val ROUND_END_PAUSE_SEC = 1.25f
        const val HITSTOP_HEAVY_SEC = 0.035f
        const val HITSTOP_KILL_SEC = 0.055f
    }
}
