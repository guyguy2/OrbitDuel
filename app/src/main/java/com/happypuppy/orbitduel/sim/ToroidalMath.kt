package com.happypuppy.orbitduel.sim

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure-Kotlin toroidal geometry helpers for the 1600 x 1100 arena.
 * Zero android.* or com.badlogic.gdx.* imports.
 */
object ToroidalMath {
    const val WORLD_W = 1600f
    const val WORLD_H = 1100f
    const val HALF_W = WORLD_W * 0.5f
    const val HALF_H = WORLD_H * 0.5f
    const val PLANET_X = 800f
    const val PLANET_Y = 550f

    const val DEG_TO_RAD = (PI / 180.0).toFloat()
    const val RAD_TO_DEG = (180.0 / PI).toFloat()

    fun wrapX(x: Float): Float {
        val m = x % WORLD_W
        return if (m < 0f) m + WORLD_W else m
    }

    fun wrapY(y: Float): Float {
        val m = y % WORLD_H
        return if (m < 0f) m + WORLD_H else m
    }

    /**
     * Shortest signed X displacement from [fromX] to [toX] in [-HALF_W, +HALF_W].
     */
    fun deltaX(fromX: Float, toX: Float): Float {
        var d = wrapX(toX) - wrapX(fromX)
        if (d > HALF_W) d -= WORLD_W
        if (d < -HALF_W) d += WORLD_W
        return d
    }

    /**
     * Shortest signed Y displacement from [fromY] to [toY] in [-HALF_H, +HALF_H].
     */
    fun deltaY(fromY: Float, toY: Float): Float {
        var d = wrapY(toY) - wrapY(fromY)
        if (d > HALF_H) d -= WORLD_H
        if (d < -HALF_H) d += WORLD_H
        return d
    }

    fun distSq(x1: Float, y1: Float, x2: Float, y2: Float): Float {
        val dx = deltaX(x1, x2)
        val dy = deltaY(y1, y2)
        return dx * dx + dy * dy
    }

    fun dist(x1: Float, y1: Float, x2: Float, y2: Float): Float {
        return sqrt(distSq(x1, y1, x2, y2))
    }

    fun normalizeAngleDeg(deg: Float): Float {
        var a = deg % 360f
        if (a < 0f) a += 360f
        return a
    }

    /**
     * Shortest signed angular difference from [fromDeg] to [toDeg] in [-180, +180].
     */
    fun shortestAngleDelta(fromDeg: Float, toDeg: Float): Float {
        var d = (toDeg - fromDeg) % 360f
        if (d > 180f) d -= 360f
        if (d < -180f) d += 360f
        return d
    }

    fun angleBetween(fromX: Float, fromY: Float, toX: Float, toY: Float): Float {
        val dx = deltaX(fromX, toX)
        val dy = deltaY(fromY, toY)
        return normalizeAngleDeg(atan2(dy.toDouble(), dx.toDouble()).toFloat() * RAD_TO_DEG)
    }

    fun cosDeg(deg: Float): Float = cos((deg * DEG_TO_RAD).toDouble()).toFloat()
    fun sinDeg(deg: Float): Float = sin((deg * DEG_TO_RAD).toDouble()).toFloat()

    /**
     * Tests whether a ray segment starting at ([startX], [startY]) with displacement ([segDx], [segDy])
     * intersects a circle at ([circleX], [circleY]) with [radius] in toroidal space.
     * Returns the smallest hit parameter t in [0f, 1f], or -1f if no intersection.
     */
    fun segmentCircleIntersectToroidal(
        startX: Float,
        startY: Float,
        segDx: Float,
        segDy: Float,
        circleX: Float,
        circleY: Float,
        radius: Float,
    ): Float {
        val segLenSq = segDx * segDx + segDy * segDy
        if (segLenSq < 1e-6f) return -1f
        val cx = deltaX(startX, circleX)
        val cy = deltaY(startY, circleY)

        // Check nearest toroidal copy (and adjacent wrap if segment is long)
        val a = segLenSq
        val b = -2f * (segDx * cx + segDy * cy)
        val c = cx * cx + cy * cy - radius * radius
        val disc = b * b - 4f * a * c
        if (disc < 0f) return -1f
        val sqrtDisc = sqrt(disc)
        val t1 = (-b - sqrtDisc) / (2f * a)
        val t2 = (-b + sqrtDisc) / (2f * a)
        if (t1 in 0f..1f) return t1
        if (t2 in 0f..1f) return 0f // Segment starts inside circle
        return -1f
    }
}
