package com.happypuppy.orbitduel.render

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.Texture.TextureFilter
import com.happypuppy.orbitduel.sim.ShipId

/**
 * Centralized texture loader and disposer for Orbit Duel.
 */
class OrbitSprites {
    val backdrops: Array<Texture> = arrayOf(
        load("sprites/bg_deep_orbit.png", linear = true),
        load("sprites/bg_amber_rift.png", linear = true),
        load("sprites/bg_cobalt_void.png", linear = true),
    )

    val planetCore: Texture = load("sprites/planet_core.png", linear = true)
    val asteroidMed1: Texture = load("sprites/asteroid_med_1.png", linear = true)
    val asteroidMed2: Texture = load("sprites/asteroid_med_2.png", linear = true)
    val asteroidSmall1: Texture = load("sprites/asteroid_small_1.png", linear = true)

    val shipVanguard: Texture = load("sprites/ship_vanguard.png", linear = true)
    val shipAegis: Texture = load("sprites/ship_aegis.png", linear = true)
    val shipTitan: Texture = load("sprites/ship_titan.png", linear = true)
    val shipMirage: Texture = load("sprites/ship_mirage.png", linear = true)
    val shipViper: Texture = load("sprites/ship_viper.png", linear = true)
    val shipLeech: Texture = load("sprites/ship_leech.png", linear = true)

    val droneMicro: Texture = load("sprites/drone_micro.png", linear = true)
    val droneSnare: Texture = load("sprites/drone_snare.png", linear = true)

    val projTorpedo: Texture = load("sprites/proj_torpedo.png", linear = true)
    val projPlasmaLance: Texture = load("sprites/proj_plasma_lance.png", linear = true)
    val projTailTorpedo: Texture = load("sprites/proj_tail_torpedo.png", linear = true)

    val explosions: Array<Texture> = arrayOf(
        load("sprites/fx_explosion_1.png", linear = true),
        load("sprites/fx_explosion_2.png", linear = true),
        load("sprites/fx_explosion_3.png", linear = true),
    )

    val happyPuppyLogo: Texture = load("images/happy_puppy_logo.png", linear = true)

    private val allTextures: List<Texture> = listOf(
        backdrops[0], backdrops[1], backdrops[2],
        planetCore, asteroidMed1, asteroidMed2, asteroidSmall1,
        shipVanguard, shipAegis, shipTitan, shipMirage, shipViper, shipLeech,
        droneMicro, droneSnare,
        projTorpedo, projPlasmaLance, projTailTorpedo,
        explosions[0], explosions[1], explosions[2],
        happyPuppyLogo,
    )

    fun shipTexture(id: ShipId): Texture = when (id) {
        ShipId.VANGUARD -> shipVanguard
        ShipId.AEGIS -> shipAegis
        ShipId.TITAN -> shipTitan
        ShipId.MIRAGE -> shipMirage
        ShipId.VIPER -> shipViper
        ShipId.LEECH -> shipLeech
    }

    private fun load(path: String, linear: Boolean): Texture {
        val tex = Texture(Gdx.files.internal(path))
        val filter = if (linear) TextureFilter.Linear else TextureFilter.Nearest
        tex.setFilter(filter, filter)
        return tex
    }

    fun dispose() {
        for (t in allTextures) {
            t.dispose()
        }
    }
}
