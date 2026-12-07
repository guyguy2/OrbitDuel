package com.happypuppy.orbitduel.render

import com.badlogic.gdx.graphics.OrthographicCamera
import com.happypuppy.orbitduel.sim.OrbitSimulation
import com.happypuppy.orbitduel.sim.ToroidalMath
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin

/**
 * Smooth dynamic-zoom toroidal camera controller (zoom clamped to 0.72..1.48)
 * with shortest-path midpoint tracking, planet gravity-well bias, HUD/thumb
 * vertical framing offset, and Reduced Motion-aware trauma screen shake.
 */
class ArenaCameraController {
    val worldCamera: OrthographicCamera = OrthographicCamera()

    var camX: Float = ToroidalMath.PLANET_X
        private set
    var camY: Float = ToroidalMath.PLANET_Y
        private set
    var camZoom: Float = 1.05f
        private set
    var screenAspect: Float = 16f / 9f
        private set

    private var trauma: Float = 0f
    private var shakeTime: Float = 0f
    private var shakeOffsetX: Float = 0f
    private var shakeOffsetY: Float = 0f

    fun resize(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        screenAspect = width.toFloat() / height.toFloat()
        applyCameraMatrices()
    }

    fun snapToSimulation(sim: OrbitSimulation) {
        val p1 = sim.ships[0]
        val p2 = sim.ships[1]
        val dx = ToroidalMath.deltaX(p1.x, p2.x)
        val dy = ToroidalMath.deltaY(p1.y, p2.y)
        camX = ToroidalMath.wrapX(p1.x + dx * 0.5f)
        camY = ToroidalMath.wrapY(p1.y + dy * 0.5f)
        camZoom = computeTargetZoom(abs(dx), abs(dy))
        trauma = 0f
        shakeOffsetX = 0f
        shakeOffsetY = 0f
        applyCameraMatrices()
    }

    fun addTrauma(amount: Float, reducedMotion: Boolean) {
        if (reducedMotion) return
        trauma = (trauma + amount).coerceAtMost(1f)
    }

    fun update(sim: OrbitSimulation, dt: Float, reducedMotion: Boolean) {
        val clampedDt = dt.coerceIn(0f, 0.05f)
        val p1 = sim.ships[0]
        val p2 = sim.ships[1]

        val dx = ToroidalMath.deltaX(p1.x, p2.x)
        val dy = ToroidalMath.deltaY(p1.y, p2.y)
        var targetX = ToroidalMath.wrapX(p1.x + dx * 0.5f)
        var targetY = ToroidalMath.wrapY(p1.y + dy * 0.5f)

        // Blend 15% toward central planet when both ships are within 420 u of gravity well
        val d1 = ToroidalMath.dist(p1.x, p1.y, ToroidalMath.PLANET_X, ToroidalMath.PLANET_Y)
        val d2 = ToroidalMath.dist(p2.x, p2.y, ToroidalMath.PLANET_X, ToroidalMath.PLANET_Y)
        if (d1 <= 420f && d2 <= 420f) {
            val pdx = ToroidalMath.deltaX(targetX, ToroidalMath.PLANET_X)
            val pdy = ToroidalMath.deltaY(targetY, ToroidalMath.PLANET_Y)
            targetX = ToroidalMath.wrapX(targetX + pdx * 0.15f)
            targetY = ToroidalMath.wrapY(targetY + pdy * 0.15f)
        }

        val targetZoom = computeTargetZoom(abs(dx), abs(dy))
        val zoomRate = if (reducedMotion) 4.0f else 5.5f
        val zoomAlpha = 1f - exp((-zoomRate * clampedDt).toDouble()).toFloat()
        camZoom += (targetZoom - camZoom) * zoomAlpha

        // Apply vertical HUD / thumb bias (-16 * camZoom)
        val biasedTargetY = ToroidalMath.wrapY(targetY - 16f * camZoom)
        val posAlpha = 1f - exp((-7.0f * clampedDt).toDouble()).toFloat()
        val moveDx = ToroidalMath.deltaX(camX, targetX)
        val moveDy = ToroidalMath.deltaY(camY, biasedTargetY)
        camX = ToroidalMath.wrapX(camX + moveDx * posAlpha)
        camY = ToroidalMath.wrapY(camY + moveDy * posAlpha)

        // Trauma screen shake
        if (reducedMotion) {
            trauma = 0f
            shakeOffsetX = 0f
            shakeOffsetY = 0f
        } else if (trauma > 0.001f) {
            shakeTime += clampedDt * 42f
            val mag = trauma * trauma * 16f * camZoom
            shakeOffsetX = sin(shakeTime.toDouble()).toFloat() * mag
            shakeOffsetY = sin((shakeTime * 1.37f + 1.1f).toDouble()).toFloat() * mag
            trauma = (trauma - clampedDt * 2.2f).coerceAtLeast(0f)
        } else {
            shakeOffsetX = 0f
            shakeOffsetY = 0f
        }

        applyCameraMatrices()
    }

    private fun computeTargetZoom(absDx: Float, absDy: Float): Float {
        val baseW = BASE_VIEW_H * screenAspect
        val needW = absDx + 340f
        val needH = absDy + 280f
        return max(needW / baseW, needH / BASE_VIEW_H).coerceIn(MIN_ZOOM, MAX_ZOOM)
    }

    private fun applyCameraMatrices() {
        val viewW = BASE_VIEW_H * screenAspect * camZoom
        val viewH = BASE_VIEW_H * camZoom
        worldCamera.setToOrtho(false, viewW, viewH)
        worldCamera.position.set(camX + shakeOffsetX, camY + shakeOffsetY, 0f)
        worldCamera.update()
    }

    fun viewHalfW(): Float = worldCamera.viewportWidth * 0.5f
    fun viewHalfH(): Float = worldCamera.viewportHeight * 0.5f

    companion object {
        const val BASE_VIEW_H = 540f
        const val MIN_ZOOM = 0.72f
        const val MAX_ZOOM = 1.48f
    }
}
