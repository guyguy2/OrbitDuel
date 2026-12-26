package com.happypuppy.orbitduel.audio

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.audio.Music
import com.badlogic.gdx.audio.Sound
import com.happypuppy.orbitduel.sim.OrbitSettings
import com.happypuppy.orbitduel.sim.ShipId
import com.happypuppy.orbitduel.sim.SimEvent

/**
 * Cooldown-throttled SFX pool, cleanly-managed thruster loop, 3 BGM tracks,
 * and gated haptics controller for Orbit Duel.
 */
class OrbitAudioController {
    private val sfx: MutableMap<String, Sound> = mutableMapOf()
    private val lastPlayMs: MutableMap<String, Long> = mutableMapOf()

    private val menuMusic: Music = loadMusic("music/menu_theme.wav", looping = true)
    private val duelMusic: Music = loadMusic("music/duel_theme.wav", looping = true)
    private val victoryMusic: Music = loadMusic("music/victory_fanfare.wav", looping = false)
    private var activeMusic: Music? = null

    private var thrusterStreamId: Long = -1L
    private var thrusterActive: Boolean = false

    enum class MusicMode {
        NONE,
        MENU,
        DUEL,
        VICTORY,
    }

    private var currentMusicMode: MusicMode = MusicMode.NONE

    init {
        val sfxFiles = listOf(
            "vanguard_torpedo", "vanguard_pd_laser",
            "aegis_ion_cannon", "aegis_shield_on", "aegis_shield_block",
            "titan_plasma_lance", "titan_drone_launch", "titan_drone_zap",
            "mirage_arc_beam", "mirage_blink",
            "viper_dart", "viper_tail_torpedo",
            "leech_beam", "leech_snare_launch", "leech_snare_attach",
            "thruster_loop", "gravity_whip", "planet_bounce",
            "asteroid_hit", "ship_explode", "surge_warning", "ui_click",
        )
        for (name in sfxFiles) {
            sfx[name] = Gdx.audio.newSound(Gdx.files.internal("sfx/$name.wav"))
        }
    }

    private fun loadMusic(path: String, looping: Boolean): Music {
        return Gdx.audio.newMusic(Gdx.files.internal(path)).apply {
            isLooping = looping
            volume = 0.55f
        }
    }

    fun playUiClick(settings: OrbitSettings) {
        if (!settings.soundEnabled) return
        playSfx("ui_click", volume = 0.72f, minIntervalMs = 40L)
        if (settings.hapticsEnabled) vibrate(12)
    }

    fun setMusicMode(mode: MusicMode, settings: OrbitSettings) {
        if (!settings.musicEnabled || mode == MusicMode.NONE) {
            stopMusic()
            currentMusicMode = mode
            return
        }
        if (currentMusicMode == mode && activeMusic?.isPlaying == true) return
        stopMusic()
        currentMusicMode = mode
        activeMusic = when (mode) {
            MusicMode.MENU -> menuMusic
            MusicMode.DUEL -> duelMusic
            MusicMode.VICTORY -> victoryMusic
            MusicMode.NONE -> null
        }
        activeMusic?.apply {
            volume = if (mode == MusicMode.VICTORY) 0.70f else 0.52f
            play()
        }
    }

    fun stopMusic() {
        if (menuMusic.isPlaying) menuMusic.pause()
        if (duelMusic.isPlaying) duelMusic.pause()
        if (victoryMusic.isPlaying) victoryMusic.stop()
    }

    fun updateThruster(isThrusting: Boolean, settings: OrbitSettings) {
        val shouldPlay = isThrusting && settings.soundEnabled
        if (shouldPlay && !thrusterActive) {
            val snd = sfx["thruster_loop"] ?: return
            thrusterStreamId = snd.loop(0.32f)
            thrusterActive = true
        } else if (!shouldPlay && thrusterActive) {
            stopThruster()
        }
    }

    fun stopThruster() {
        if (thrusterActive) {
            val snd = sfx["thruster_loop"]
            if (snd != null) {
                if (thrusterStreamId != -1L) snd.stop(thrusterStreamId) else snd.stop()
            }
            thrusterStreamId = -1L
            thrusterActive = false
        }
    }

    fun onPause() {
        stopThruster()
        stopMusic()
    }

    fun handleSimEvents(events: List<SimEvent>, settings: OrbitSettings) {
        for (i in 0 until events.size) {
            val ev = events[i]
            when (ev) {
                is SimEvent.WeaponFired -> {
                    val key = weaponSfxKey(ev.shipId, ev.isSpecial)
                    if (key != null && settings.soundEnabled) {
                        playSfx(key, volume = if (ev.slot == 0) 0.85f else 0.58f)
                    }
                    if (ev.slot == 0 && settings.hapticsEnabled && !ev.isSpecial) {
                        vibrate(10)
                    }
                }
                is SimEvent.ShieldActivated -> {
                    if (settings.soundEnabled) playSfx("aegis_shield_on", 0.80f)
                    if (ev.slot == 0 && settings.hapticsEnabled) vibrate(18)
                }
                is SimEvent.ShieldBlocked -> {
                    if (settings.soundEnabled) playSfx("aegis_shield_block", 0.85f)
                    if (ev.slot == 0 && settings.hapticsEnabled) vibrate(20)
                }
                is SimEvent.DroneLaunched -> {
                    if (settings.soundEnabled) playSfx("titan_drone_launch", 0.78f)
                }
                is SimEvent.DroneZap -> {
                    if (settings.soundEnabled) playSfx("titan_drone_zap", 0.55f, minIntervalMs = 70L)
                }
                is SimEvent.MirageBlinked -> {
                    if (settings.soundEnabled) playSfx("mirage_blink", 0.85f)
                    if (ev.slot == 0 && settings.hapticsEnabled) vibrate(22)
                }
                is SimEvent.SnareAttached -> {
                    if (settings.soundEnabled) playSfx("leech_snare_attach", 0.82f)
                    if (ev.targetSlot == 0 && settings.hapticsEnabled) vibrate(24)
                }
                is SimEvent.GravityWhipBoost -> {
                    if (settings.soundEnabled) playSfx("gravity_whip", 0.90f)
                    if (ev.slot == 0 && settings.hapticsEnabled) vibrate(28)
                }
                is SimEvent.PlanetBounce -> {
                    if (settings.soundEnabled) playSfx("planet_bounce", 0.88f)
                    if (ev.slot == 0 && settings.hapticsEnabled) vibrate(36)
                }
                is SimEvent.AsteroidHit -> {
                    if (settings.soundEnabled) playSfx("asteroid_hit", if (ev.destroyed) 0.80f else 0.55f)
                }
                is SimEvent.ShipHit -> {
                    if (ev.targetSlot == 0 && settings.hapticsEnabled) vibrate(if (ev.damage >= 4) 38 else 18)
                }
                is SimEvent.ShipDestroyed -> {
                    stopThruster()
                    if (settings.soundEnabled) playSfx("ship_explode", 0.95f)
                    if (settings.hapticsEnabled) vibrate(65)
                }
                is SimEvent.SurgeWarning, is SimEvent.SurgeStarted -> {
                    if (settings.soundEnabled) playSfx("surge_warning", 0.88f)
                }
                is SimEvent.MatchWon -> {
                    stopThruster()
                    if (ev.winnerSlot == 0) {
                        setMusicMode(MusicMode.VICTORY, settings)
                    }
                }
                else -> Unit
            }
        }
    }

    private fun weaponSfxKey(shipId: ShipId, isSpecial: Boolean): String? = when (shipId) {
        ShipId.VANGUARD -> if (isSpecial) "vanguard_pd_laser" else "vanguard_torpedo"
        ShipId.AEGIS -> if (isSpecial) null else "aegis_ion_cannon" // Shield handled by ShieldActivated
        ShipId.TITAN -> if (isSpecial) null else "titan_plasma_lance" // Drones handled by DroneLaunched
        ShipId.MIRAGE -> if (isSpecial) null else "mirage_arc_beam" // Blink handled by MirageBlinked
        ShipId.VIPER -> if (isSpecial) "viper_tail_torpedo" else "viper_dart"
        ShipId.LEECH -> if (isSpecial) "leech_snare_launch" else "leech_beam"
    }

    private fun playSfx(name: String, volume: Float = 0.8f, minIntervalMs: Long = 45L) {
        val now = System.currentTimeMillis()
        val prev = lastPlayMs[name] ?: 0L
        if (now - prev < minIntervalMs) return
        lastPlayMs[name] = now
        sfx[name]?.play(volume)
    }

    private fun vibrate(ms: Int) {
        try {
            Gdx.input.vibrate(ms)
        } catch (_: Exception) {
            // Ignore on devices/emulators without vibrator service
        }
    }

    fun dispose() {
        stopThruster()
        stopMusic()
        menuMusic.dispose()
        duelMusic.dispose()
        victoryMusic.dispose()
        for (s in sfx.values) {
            s.dispose()
        }
        sfx.clear()
    }
}
