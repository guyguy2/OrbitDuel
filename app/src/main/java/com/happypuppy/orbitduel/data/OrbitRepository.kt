package com.happypuppy.orbitduel.data

import com.badlogic.gdx.Gdx
import com.happypuppy.orbitduel.sim.OrbitSaveCodec
import com.happypuppy.orbitduel.sim.OrbitSaveData

/**
 * Local offline Preferences repository backed by pure-Kotlin OrbitSaveCodec.
 */
class OrbitRepository {
    private val prefs by lazy { Gdx.app.getPreferences(PREFS_NAME) }

    fun load(): OrbitSaveData {
        return try {
            val raw = mutableMapOf<String, String?>()
            for ((k, v) in prefs.get()) {
                raw[k] = v?.toString()
            }
            OrbitSaveCodec.decode(raw)
        } catch (_: Exception) {
            OrbitSaveData()
        }
    }

    fun save(data: OrbitSaveData) {
        try {
            val encoded = OrbitSaveCodec.encode(data)
            for ((k, v) in encoded) {
                prefs.putString(k, v)
            }
            prefs.flush()
        } catch (_: Exception) {
            // Never crash on storage write hiccup
        }
    }

    companion object {
        const val PREFS_NAME = "orbit_duel_prefs"
    }
}
