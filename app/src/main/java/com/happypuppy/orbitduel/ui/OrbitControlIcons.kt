package com.happypuppy.orbitduel.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.happypuppy.orbitduel.sim.ControlGlyph

/**
 * Zero-allocation ShapeRenderer vector iconography for in-game touch controls,
 * the top HUD pause button, and compact icon-obvious menu header buttons.
 *
 * Caller must have an active ShapeRenderer.begin(ShapeRenderer.ShapeType.Filled) pass.
 */
object OrbitControlIcons {
    private val scratchColor = Color()
    private val scratchAccent = Color()
    private val scratchCutout = Color(0.07f, 0.10f, 0.18f, 1f)

    fun drawControlGlyph(
        shapes: ShapeRenderer,
        glyph: ControlGlyph,
        cx: Float,
        cy: Float,
        primaryColor: Color,
        secondaryColor: Color,
        alpha: Float = 1f,
        scale: Float = 1f,
    ) {
        scratchColor.set(primaryColor.r, primaryColor.g, primaryColor.b, primaryColor.a * alpha)
        scratchAccent.set(secondaryColor.r, secondaryColor.g, secondaryColor.b, secondaryColor.a * alpha)
        when (glyph) {
            ControlGlyph.ROTATE_LEFT -> drawArrowIcon(shapes, cx, cy, scratchColor, pointingRight = false, scale = scale)
            ControlGlyph.ROTATE_RIGHT -> drawArrowIcon(shapes, cx, cy, scratchColor, pointingRight = true, scale = scale)
            ControlGlyph.THRUST -> drawThrustFlameIcon(shapes, cx, cy, scratchColor, scratchAccent, scale = scale)
            ControlGlyph.FIRE -> drawCrosshairIcon(shapes, cx, cy, scratchColor, scratchAccent, scale = scale)
            ControlGlyph.SPECIAL -> drawStarburstIcon(shapes, cx, cy, scratchColor, scratchAccent, scale = scale)
            ControlGlyph.SPECIAL_LOW_CREW -> drawLowCrewWarningIcon(shapes, cx, cy, scratchColor, scratchAccent, scale = scale)
            ControlGlyph.PAUSE -> drawPauseIcon(shapes, cx, cy, scratchColor, scale = scale)
            ControlGlyph.BACK -> drawBackArrowIcon(shapes, cx, cy, scratchColor, scale = scale)
            ControlGlyph.RANDOM_DICE -> drawDiceIcon(shapes, cx, cy, scratchColor, scratchAccent, scale = scale)
        }
    }

    /** Crisp two-bar pause icon (matches studio HUD convention). */
    fun drawPauseIcon(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        color: Color,
        scale: Float = 1f,
    ) {
        val barW = 5.5f * scale
        val barH = 20f * scale
        val gap = 7f * scale
        val corner = 2f * scale
        val leftX = cx - gap * 0.5f - barW
        val rightX = cx + gap * 0.5f
        val bottomY = cy - barH * 0.5f
        GameUiPrimitives.drawRoundedRectFilled(shapes, leftX, bottomY, barW, barH, corner, color)
        GameUiPrimitives.drawRoundedRectFilled(shapes, rightX, bottomY, barW, barH, corner, color)
    }

    /** Bold directional arrow for Classic rotate left / right pads. */
    fun drawArrowIcon(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        color: Color,
        pointingRight: Boolean,
        scale: Float = 1f,
    ) {
        val dir = if (pointingRight) 1f else -1f
        shapes.color = color
        // Horizontal shaft
        val shaftW = 13f * scale
        val shaftH = 7.6f * scale
        val shaftX = if (pointingRight) cx - 12f * scale else cx - 1f * scale
        GameUiPrimitives.drawRoundedRectFilled(shapes, shaftX, cy - shaftH * 0.5f, shaftW, shaftH, 2f * scale, color)
        // Triangular arrowhead
        shapes.triangle(
            cx + dir * 13.5f * scale, cy,
            cx - dir * 1.5f * scale, cy + 12f * scale,
            cx - dir * 1.5f * scale, cy - 12f * scale,
        )
    }

    /** Layered rocket/thruster flame silhouette for Classic THR pad. */
    fun drawThrustFlameIcon(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        outerColor: Color,
        innerColor: Color,
        scale: Float = 1f,
    ) {
        // Thruster nozzle base bar
        shapes.color = innerColor
        GameUiPrimitives.drawRoundedRectFilled(shapes, cx - 8.5f * scale, cy - 12.5f * scale, 17f * scale, 4.0f * scale, 1.8f * scale, innerColor)
        // Outer flame body
        shapes.color = outerColor
        shapes.circle(cx, cy - 2.2f * scale, 8.6f * scale, 18)
        shapes.triangle(
            cx - 8.5f * scale, cy - 1.5f * scale,
            cx + 8.5f * scale, cy - 1.5f * scale,
            cx, cy + 14.5f * scale,
        )
        // Side lick flare triangles
        shapes.triangle(
            cx - 8.5f * scale, cy - 2.0f * scale,
            cx - 3.5f * scale, cy + 3.2f * scale,
            cx - 9.8f * scale, cy + 5.8f * scale,
        )
        shapes.triangle(
            cx + 8.5f * scale, cy - 2.0f * scale,
            cx + 3.5f * scale, cy + 3.2f * scale,
            cx + 9.8f * scale, cy + 5.8f * scale,
        )
        // Bright inner flame core
        shapes.color = innerColor
        shapes.circle(cx, cy - 3.4f * scale, 4.6f * scale, 14)
        shapes.triangle(
            cx - 4.5f * scale, cy - 2.8f * scale,
            cx + 4.5f * scale, cy - 2.8f * scale,
            cx, cy + 7.2f * scale,
        )
    }

    /** Crisp blaster targeting reticle for FIRE pads. */
    fun drawCrosshairIcon(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        ringColor: Color,
        coreColor: Color,
        scale: Float = 1f,
    ) {
        val r = 11.5f * scale
        val ringThick = 3.0f * scale
        shapes.color = ringColor
        GameUiPrimitives.drawRingArc(shapes, cx, cy, r, 0f, 360f, ringThick, 24)

        // Four cardinal reticle ticks (gap around center dot)
        val tickInner = 6.2f * scale
        val tickOuter = 16.2f * scale
        val tickThick = 3.0f * scale
        shapes.rectLine(cx - tickOuter, cy, cx - tickInner, cy, tickThick)
        shapes.rectLine(cx + tickInner, cy, cx + tickOuter, cy, tickThick)
        shapes.rectLine(cx, cy - tickOuter, cx, cy - tickInner, tickThick)
        shapes.rectLine(cx, cy + tickInner, cx, cy + tickOuter, tickThick)

        // Center plasma dot
        shapes.color = coreColor
        shapes.circle(cx, cy, 3.6f * scale, 14)
    }

    /** High-contrast 4-point energy starburst + diagonal spark rays for SPEC pads. */
    fun drawStarburstIcon(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        outerColor: Color,
        coreColor: Color,
        scale: Float = 1f,
    ) {
        // Diagonal secondary sparks
        val dIn = 3.0f * scale
        val dOut = 10.2f * scale
        val dW = 2.6f * scale
        shapes.color = outerColor
        shapes.rectLine(cx - dOut, cy - dOut, cx - dIn, cy - dIn, dW)
        shapes.rectLine(cx + dIn, cy + dIn, cx + dOut, cy + dOut, dW)
        shapes.rectLine(cx - dOut, cy + dOut, cx - dIn, cy + dIn, dW)
        shapes.rectLine(cx + dIn, cy - dIn, cx + dOut, cy - dOut, dW)

        // Primary 4-point star spikes
        val tip = 16.2f * scale
        val waist = 4.6f * scale
        shapes.triangle(cx, cy + tip, cx - waist, cy, cx + waist, cy)
        shapes.triangle(cx, cy - tip, cx - waist, cy, cx + waist, cy)
        shapes.triangle(cx - tip, cy, cx, cy + waist, cx, cy - waist)
        shapes.triangle(cx + tip, cy, cx, cy + waist, cx, cy - waist)

        // Bright diamond core
        shapes.color = coreColor
        val cTip = 6.8f * scale
        shapes.triangle(cx, cy + cTip, cx - cTip, cy, cx + cTip, cy)
        shapes.triangle(cx, cy - cTip, cx - cTip, cy, cx + cTip, cy)
    }

    /** Distinct blocked/low-crew warning triangle + exclamation mark for Titan LOW state. */
    fun drawLowCrewWarningIcon(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        dangerColor: Color,
        markColor: Color,
        scale: Float = 1f,
    ) {
        val topY = cy + 13.5f * scale
        val baseY = cy - 10.5f * scale
        val halfW = 14.5f * scale

        // Outer danger triangle with rounded corner accents
        shapes.color = dangerColor
        shapes.triangle(cx, topY, cx - halfW, baseY, cx + halfW, baseY)
        shapes.circle(cx, topY - 1.2f * scale, 2.0f * scale, 10)
        shapes.circle(cx - halfW + 1.4f * scale, baseY + 1.2f * scale, 2.0f * scale, 10)
        shapes.circle(cx + halfW - 1.4f * scale, baseY + 1.2f * scale, 2.0f * scale, 10)

        // Dark recessed inner triangle so exclamation mark reads clearly even for colorblind players
        val inTopY = cy + 8.6f * scale
        val inBaseY = cy - 7.8f * scale
        val inHalfW = 9.8f * scale
        shapes.color = scratchCutout
        shapes.triangle(cx, inTopY, cx - inHalfW, inBaseY, cx + inHalfW, inBaseY)

        // High-contrast exclamation mark
        shapes.color = markColor
        GameUiPrimitives.drawRoundedRectFilled(
            shapes,
            cx - 1.9f * scale,
            cy - 1.8f * scale,
            3.8f * scale,
            8.4f * scale,
            1.6f * scale,
            markColor,
        )
        shapes.circle(cx, cy - 5.2f * scale, 2.1f * scale, 10)
    }

    /** Left-pointing chevron + shaft for header back navigation buttons. */
    fun drawBackArrowIcon(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        color: Color,
        scale: Float = 1f,
    ) {
        shapes.color = color
        val thick = 3.2f * scale
        shapes.rectLine(cx - 8f * scale, cy, cx + 8.5f * scale, cy, thick)
        shapes.rectLine(cx - 8.5f * scale, cy, cx - 1.0f * scale, cy + 7.5f * scale, thick)
        shapes.rectLine(cx - 8.5f * scale, cy, cx - 1.0f * scale, cy - 7.5f * scale, thick)
    }

    /** 5-pip die icon for compact Random selection buttons. */
    fun drawDiceIcon(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        bodyColor: Color,
        pipColor: Color,
        scale: Float = 1f,
    ) {
        val size = 24f * scale
        GameUiPrimitives.drawRoundedRectFilled(
            shapes,
            cx - size * 0.5f,
            cy - size * 0.5f,
            size,
            size,
            5f * scale,
            bodyColor,
        )
        val off = 6.0f * scale
        val pipR = 2.3f * scale
        shapes.color = pipColor
        shapes.circle(cx, cy, pipR, 10)
        shapes.circle(cx - off, cy - off, pipR, 10)
        shapes.circle(cx + off, cy - off, pipR, 10)
        shapes.circle(cx - off, cy + off, pipR, 10)
        shapes.circle(cx + off, cy + off, pipR, 10)
    }
}
