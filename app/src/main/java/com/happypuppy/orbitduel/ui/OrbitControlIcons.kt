package com.happypuppy.orbitduel.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.happypuppy.orbitduel.sim.ControlGlyph
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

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

    // Precomputed 8-tooth gear unit vectors
    private val GEAR_COS = FloatArray(8) { i -> cos(i * 45.0 * PI / 180.0).toFloat() }
    private val GEAR_SIN = FloatArray(8) { i -> sin(i * 45.0 * PI / 180.0).toFloat() }

    // Precomputed restart arc unit vectors (-20 deg clockwise to -310 deg)
    private const val RESTART_SEGMENTS = 20
    private val RESTART_COS = FloatArray(RESTART_SEGMENTS + 1) { i ->
        cos((-20.0 + (-290.0 * i / RESTART_SEGMENTS)) * PI / 180.0).toFloat()
    }
    private val RESTART_SIN = FloatArray(RESTART_SEGMENTS + 1) { i ->
        sin((-20.0 + (-290.0 * i / RESTART_SEGMENTS)) * PI / 180.0).toFloat()
    }
    private val RESTART_HEAD_COS = cos(50.0 * PI / 180.0).toFloat()
    private val RESTART_HEAD_SIN = sin(50.0 * PI / 180.0).toFloat()

    // Precomputed speaker sound-wave unit vectors
    private const val WAVE_IN_SEGMENTS = 8
    private val WAVE_IN_COS = FloatArray(WAVE_IN_SEGMENTS + 1) { i ->
        cos((48.0 - 96.0 * i / WAVE_IN_SEGMENTS) * PI / 180.0).toFloat()
    }
    private val WAVE_IN_SIN = FloatArray(WAVE_IN_SEGMENTS + 1) { i ->
        sin((48.0 - 96.0 * i / WAVE_IN_SEGMENTS) * PI / 180.0).toFloat()
    }
    private const val WAVE_OUT_SEGMENTS = 10
    private val WAVE_OUT_COS = FloatArray(WAVE_OUT_SEGMENTS + 1) { i ->
        cos((52.0 - 104.0 * i / WAVE_OUT_SEGMENTS) * PI / 180.0).toFloat()
    }
    private val WAVE_OUT_SIN = FloatArray(WAVE_OUT_SEGMENTS + 1) { i ->
        sin((52.0 - 104.0 * i / WAVE_OUT_SEGMENTS) * PI / 180.0).toFloat()
    }

    // Precomputed question-mark hook arc unit vectors (175 deg to -45 deg)
    private const val HELP_SEGMENTS = 14
    private val HELP_COS = FloatArray(HELP_SEGMENTS + 1) { i ->
        cos((175.0 - 220.0 * i / HELP_SEGMENTS) * PI / 180.0).toFloat()
    }
    private val HELP_SIN = FloatArray(HELP_SEGMENTS + 1) { i ->
        sin((175.0 - 220.0 * i / HELP_SEGMENTS) * PI / 180.0).toFloat()
    }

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
            ControlGlyph.SPEAKER -> drawSpeakerIcon(shapes, cx, cy, scratchColor, muted = false, scale = scale)
            ControlGlyph.SPEAKER_MUTED -> drawSpeakerIcon(shapes, cx, cy, scratchColor, muted = true, scale = scale)
            ControlGlyph.MUSIC_NOTE -> drawMusicNoteIcon(shapes, cx, cy, scratchColor, muted = false, scale = scale)
            ControlGlyph.MUSIC_MUTED -> drawMusicNoteIcon(shapes, cx, cy, scratchColor, muted = true, scale = scale)
            ControlGlyph.HAPTICS -> drawHapticsIcon(shapes, cx, cy, scratchColor, scratchCutout, muted = false, scale = scale)
            ControlGlyph.HAPTICS_MUTED -> drawHapticsIcon(shapes, cx, cy, scratchColor, scratchCutout, muted = true, scale = scale)
            ControlGlyph.SETTINGS_GEAR -> drawSettingsGearIcon(shapes, cx, cy, scratchColor, scratchCutout, scale = scale)
            ControlGlyph.HELP -> drawHelpIcon(shapes, cx, cy, scratchColor, scratchCutout, scale = scale)
            ControlGlyph.INFO -> drawInfoIcon(shapes, cx, cy, scratchColor, scratchCutout, scale = scale)
            ControlGlyph.RESTART -> drawRestartIcon(shapes, cx, cy, scratchColor, scale = scale)
            ControlGlyph.HOME -> drawHomeIcon(shapes, cx, cy, scratchColor, scratchCutout, scale = scale)
            ControlGlyph.CLOSE -> drawCloseIcon(shapes, cx, cy, scratchColor, scale = scale)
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

    fun drawSpeakerIcon(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        color: Color,
        muted: Boolean,
        scale: Float = 1f,
    ) {
        shapes.color = color
        shapes.rect(cx - 8.5f * scale, cy - 3.6f * scale, 4.2f * scale, 7.2f * scale)
        drawQuad(
            shapes,
            cx - 4.6f * scale, cy - 3.6f * scale,
            cx + 1.0f * scale, cy - 8.2f * scale,
            cx + 1.0f * scale, cy + 8.2f * scale,
            cx - 4.6f * scale, cy + 3.6f * scale,
        )
        if (!muted) {
            drawPrecomputedArc(shapes, cx + 1.6f * scale, cy, 3.2f * scale, 5.0f * scale, WAVE_IN_COS, WAVE_IN_SIN)
            drawPrecomputedArc(shapes, cx + 1.6f * scale, cy, 6.8f * scale, 8.6f * scale, WAVE_OUT_COS, WAVE_OUT_SIN)
        } else {
            drawThickLine(shapes, cx + 3.4f * scale, cy - 4.2f * scale, cx + 9.4f * scale, cy + 4.2f * scale, 2.2f * scale)
            drawThickLine(shapes, cx + 3.4f * scale, cy + 4.2f * scale, cx + 9.4f * scale, cy - 4.2f * scale, 2.2f * scale)
        }
    }

    fun drawMusicNoteIcon(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        color: Color,
        muted: Boolean,
        scale: Float = 1f,
    ) {
        shapes.color = color
        shapes.circle(cx - 5.2f * scale, cy - 5.2f * scale, 3.0f * scale, 12)
        shapes.circle(cx + 4.4f * scale, cy - 3.8f * scale, 3.0f * scale, 12)
        shapes.rect(cx - 3.2f * scale, cy - 5.2f * scale, 2.2f * scale, 12.2f * scale)
        shapes.rect(cx + 6.4f * scale, cy - 3.8f * scale, 2.2f * scale, 12.6f * scale)
        drawQuad(
            shapes,
            cx - 3.2f * scale, cy + 7.0f * scale,
            cx + 8.6f * scale, cy + 9.2f * scale,
            cx + 8.6f * scale, cy + 6.4f * scale,
            cx - 3.2f * scale, cy + 4.2f * scale,
        )
        if (muted) {
            drawThickLine(shapes, cx - 9.0f * scale, cy - 8.2f * scale, cx + 9.0f * scale, cy + 8.6f * scale, 2.4f * scale)
        }
    }

    fun drawHapticsIcon(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        color: Color,
        bgCutout: Color,
        muted: Boolean,
        scale: Float = 1f,
    ) {
        GameUiPrimitives.drawRoundedRectFilled(
            shapes,
            cx - 4.6f * scale, cy - 8.2f * scale,
            9.2f * scale, 16.4f * scale,
            2.0f * scale, color,
        )
        GameUiPrimitives.drawRoundedRectFilled(
            shapes,
            cx - 3.0f * scale, cy - 5.4f * scale,
            6.0f * scale, 10.8f * scale,
            1.0f * scale, bgCutout,
        )
        shapes.color = color
        if (!muted) {
            shapes.rect(cx - 7.8f * scale, cy - 5.2f * scale, 1.8f * scale, 10.4f * scale)
            shapes.rect(cx + 6.0f * scale, cy - 5.2f * scale, 1.8f * scale, 10.4f * scale)
            shapes.rect(cx - 10.6f * scale, cy - 2.8f * scale, 1.6f * scale, 5.6f * scale)
            shapes.rect(cx + 9.0f * scale, cy - 2.8f * scale, 1.6f * scale, 5.6f * scale)
        } else {
            drawThickLine(shapes, cx - 8.8f * scale, cy - 7.8f * scale, cx + 8.8f * scale, cy + 7.8f * scale, 2.3f * scale)
        }
    }

    fun drawSettingsGearIcon(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        color: Color,
        bgCutout: Color,
        scale: Float = 1f,
    ) {
        shapes.color = color
        val innerR = 7.4f * scale
        val outerR = 12.6f * scale
        val halfW = 2.4f * scale
        for (i in 0 until 8) {
            val ux = GEAR_COS[i]
            val uy = GEAR_SIN[i]
            val px = -uy * halfW
            val py = ux * halfW
            val x1 = cx + ux * innerR
            val y1 = cy + uy * innerR
            val x2 = cx + ux * outerR
            val y2 = cy + uy * outerR
            drawQuad(
                shapes,
                x1 - px, y1 - py,
                x1 + px, y1 + py,
                x2 + px * 0.82f, y2 + py * 0.82f,
                x2 - px * 0.82f, y2 - py * 0.82f,
            )
        }
        shapes.circle(cx, cy, 9.2f * scale, 22)
        shapes.color = bgCutout
        shapes.circle(cx, cy, 4.3f * scale, 16)
    }

    fun drawHelpIcon(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        color: Color,
        bgCutout: Color,
        scale: Float = 1f,
    ) {
        shapes.color = color
        shapes.circle(cx, cy, 12.2f * scale, 24)
        shapes.color = bgCutout
        shapes.circle(cx, cy, 9.8f * scale, 22)

        shapes.color = color
        drawPrecomputedArc(shapes, cx, cy + 2.8f * scale, 2.3f * scale, 4.9f * scale, HELP_COS, HELP_SIN)
        drawThickLine(shapes, cx + 2.5f * scale, cy + 0.3f * scale, cx, cy - 1.7f * scale, 2.5f * scale)
        shapes.rect(cx - 1.35f * scale, cy - 4.4f * scale, 2.7f * scale, 3.0f * scale)
        shapes.circle(cx, cy - 6.8f * scale, 1.55f * scale, 12)
    }

    fun drawInfoIcon(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        color: Color,
        bgCutout: Color,
        scale: Float = 1f,
    ) {
        shapes.color = color
        shapes.circle(cx, cy, 12.2f * scale, 24)
        shapes.color = bgCutout
        shapes.circle(cx, cy, 9.8f * scale, 22)

        shapes.color = color
        shapes.circle(cx, cy + 5.2f * scale, 1.85f * scale, 12)
        GameUiPrimitives.drawRoundedRectFilled(
            shapes,
            cx - 1.65f * scale, cy - 6.6f * scale,
            3.3f * scale, 8.8f * scale,
            1.4f * scale, color,
        )
    }

    fun drawRestartIcon(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        color: Color,
        scale: Float = 1f,
    ) {
        val rMid = 10.4f * scale
        val halfThick = 2.1f * scale
        shapes.color = color
        drawPrecomputedArc(shapes, cx, cy, rMid - halfThick, rMid + halfThick, RESTART_COS, RESTART_SIN)

        val ux = RESTART_HEAD_COS
        val uy = RESTART_HEAD_SIN
        val tx = uy
        val ty = -ux
        val ax = cx + ux * rMid
        val ay = cy + uy * rMid
        val tipLen = 7.0f * scale
        val backLen = 1.6f * scale
        val barbHalfW = 5.8f * scale
        shapes.triangle(
            ax + tx * tipLen, ay + ty * tipLen,
            ax - tx * backLen + ux * barbHalfW, ay - ty * backLen + uy * barbHalfW,
            ax - tx * backLen - ux * barbHalfW, ay - ty * backLen - uy * barbHalfW,
        )
    }

    fun drawHomeIcon(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        color: Color,
        bgCutout: Color,
        scale: Float = 1f,
    ) {
        shapes.color = color
        shapes.triangle(
            cx - 13.5f * scale, cy + 0.5f * scale,
            cx + 13.5f * scale, cy + 0.5f * scale,
            cx, cy + 12.2f * scale,
        )
        GameUiPrimitives.drawRoundedRectFilled(
            shapes,
            cx - 9.6f * scale, cy - 11.2f * scale,
            19.2f * scale, 12.8f * scale,
            2.0f * scale, color,
        )
        GameUiPrimitives.drawRoundedRectFilled(
            shapes,
            cx - 3.2f * scale, cy - 11.4f * scale,
            6.4f * scale, 7.8f * scale,
            1.4f * scale, bgCutout,
        )
    }

    fun drawCloseIcon(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        color: Color,
        scale: Float = 1f,
    ) {
        shapes.color = color
        val d = 8.0f * scale
        val thick = 3.2f * scale
        drawThickLine(shapes, cx - d, cy - d, cx + d, cy + d, thick)
        drawThickLine(shapes, cx - d, cy + d, cx + d, cy - d, thick)
        shapes.circle(cx - d, cy - d, thick * 0.5f, 8)
        shapes.circle(cx + d, cy + d, thick * 0.5f, 8)
        shapes.circle(cx - d, cy + d, thick * 0.5f, 8)
        shapes.circle(cx + d, cy - d, thick * 0.5f, 8)
    }

    private fun drawPrecomputedArc(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        rIn: Float,
        rOut: Float,
        cosTable: FloatArray,
        sinTable: FloatArray,
    ) {
        for (i in 0 until cosTable.size - 1) {
            val c0 = cosTable[i]
            val s0 = sinTable[i]
            val c1 = cosTable[i + 1]
            val s1 = sinTable[i + 1]
            drawQuad(
                shapes,
                cx + c0 * rIn, cy + s0 * rIn,
                cx + c0 * rOut, cy + s0 * rOut,
                cx + c1 * rOut, cy + s1 * rOut,
                cx + c1 * rIn, cy + s1 * rIn,
            )
        }
    }

    private fun drawThickLine(
        shapes: ShapeRenderer,
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        thickness: Float,
    ) {
        val dx = x2 - x1
        val dy = y2 - y1
        val len = sqrt(dx * dx + dy * dy)
        if (len < 1e-4f) return
        val nx = -dy / len * (thickness * 0.5f)
        val ny = dx / len * (thickness * 0.5f)
        drawQuad(
            shapes,
            x1 - nx, y1 - ny,
            x1 + nx, y1 + ny,
            x2 + nx, y2 + ny,
            x2 - nx, y2 - ny,
        )
    }

    private fun drawQuad(
        shapes: ShapeRenderer,
        x1: Float, y1: Float,
        x2: Float, y2: Float,
        x3: Float, y3: Float,
        x4: Float, y4: Float,
    ) {
        shapes.triangle(x1, y1, x2, y2, x3, y3)
        shapes.triangle(x1, y1, x3, y3, x4, y4)
    }
}
