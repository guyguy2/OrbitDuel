package com.happypuppy.orbitduel.render

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.happypuppy.orbitduel.ui.GameUiPrimitives
import kotlin.math.max
import kotlin.math.sin

/**
 * Renders the cover-aspect widescreen nebula backdrop and a 3-layer twinkling
 * parallax starfield with zero per-frame allocations.
 */
class BackdropRenderer {
    private val starX = FloatArray(STAR_COUNT)
    private val starY = FloatArray(STAR_COUNT)
    private val starLayer = IntArray(STAR_COUNT)
    private val starPhase = FloatArray(STAR_COUNT)
    private val scratchColor = Color()
    private var twinkleTime: Float = 0f

    init {
        var seed = 0x12345678L
        for (i in 0 until STAR_COUNT) {
            seed = seed * 6364136223846793005L + 1442695040888963407L
            starX[i] = (((seed ushr 32) and 0xFFFFL) / 65536f)
            seed = seed * 6364136223846793005L + 1442695040888963407L
            starY[i] = (((seed ushr 32) and 0xFFFFL) / 65536f)
            starLayer[i] = i % 3
            starPhase[i] = (i * 0.73f) % 6.28318f
        }
    }

    fun update(dt: Float, reducedMotion: Boolean) {
        val speed = if (reducedMotion) 0.35f else 1.5f
        twinkleTime += dt.coerceIn(0f, 0.05f) * speed
    }

    fun renderBackdrop(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        sprites: OrbitSprites,
        backdropIndex: Int,
        camX: Float,
        camY: Float,
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        reducedMotion: Boolean,
    ) {
        val tex = sprites.backdrops[backdropIndex.coerceIn(0, sprites.backdrops.lastIndex)]
        val scale = max(worldW / tex.width.toFloat(), worldH / tex.height.toFloat())
        val drawW = tex.width * scale
        val drawH = tex.height * scale

        batch.begin()
        batch.setColor(0.92f, 0.94f, 0.98f, 1f)
        batch.draw(tex, leftX + (worldW - drawW) * 0.5f, bottomY + (worldH - drawH) * 0.5f, drawW, drawH)
        batch.setColor(1f, 1f, 1f, 1f)
        batch.end()

        // 3-layer parallax twinkling stars
        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        val parallaxScale = if (reducedMotion) 0.25f else 1.0f
        for (i in 0 until STAR_COUNT) {
            val layer = starLayer[i]
            val factor = when (layer) {
                0 -> 0.03f
                1 -> 0.07f
                else -> 0.13f
            } * parallaxScale
            var sx = (starX[i] * worldW - camX * factor) % worldW
            if (sx < 0f) sx += worldW
            var sy = (starY[i] * worldH - camY * factor) % worldH
            if (sy < 0f) sy += worldH

            val twinkle = 0.55f + 0.45f * sin((twinkleTime * (1.2f + layer * 0.4f) + starPhase[i]).toDouble()).toFloat()
            val alpha = (0.28f + layer * 0.20f) * twinkle
            val size = 1.1f + layer * 0.65f
            if (layer == 2) {
                scratchColor.set(0.75f, 0.92f, 1f, alpha)
            } else {
                scratchColor.set(0.90f, 0.94f, 1f, alpha)
            }
            shapes.color = scratchColor
            shapes.rect(leftX + sx, bottomY + sy, size, size)
        }
        shapes.end()
    }

    companion object {
        private const val STAR_COUNT = 84
    }
}
