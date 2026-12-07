package com.happypuppy.orbitduel.ui

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

object GameUiPalette {
    val BG_CANVAS: Color = Color.valueOf("0B1020")
    val SURFACE_HUD: Color = Color(0.067f, 0.094f, 0.173f, 0.95f)
    val SURFACE_CARD: Color = Color(0.067f, 0.094f, 0.173f, 0.98f)
    val SURFACE_ELEVATED: Color = Color.valueOf("18223D")
    val BORDER_SUBTLE: Color = Color.valueOf("2B3A5C")
    val SCRIM_MODAL: Color = Color(0.027f, 0.043f, 0.086f, 0.72f)

    val TEXT_PRIMARY: Color = Color.valueOf("F8FAFC")
    val TEXT_SECONDARY: Color = Color.valueOf("94A3B8")

    val ACCENT_P1: Color = Color.valueOf("22D3EE")      // Electric Cyan
    val ACCENT_P2: Color = Color.valueOf("F59E0B")      // Solar Amber
    val ACCENT_PLANET: Color = Color.valueOf("A78BFA")  // Violet-Gold gravity accent
    val ACCENT_DANGER: Color = Color.valueOf("FB7185")
    val ACCENT_SUCCESS: Color = Color.valueOf("34D399")
    val DARK_ON_ACCENT: Color = Color.valueOf("07101F")
}

data class HitRect(
    var x: Float = 0f,
    var y: Float = 0f,
    var w: Float = 0f,
    var h: Float = 0f,
) {
    fun set(nx: Float, ny: Float, nw: Float, nh: Float): HitRect {
        x = nx
        y = ny
        w = nw
        h = nh
        return this
    }

    fun contains(px: Float, py: Float): Boolean =
        px >= x && px <= x + w && py >= y && py <= y + h
}

data class AppBuildInfo(
    val versionName: String = "1.0.0",
    val versionCode: Long = 1L,
    val systemReducedMotion: Boolean = false,
    val systemReducedMotionProvider: () -> Boolean = { systemReducedMotion },
)

object GameUiPrimitives {
    /**
     * Always call before ShapeRenderer passes that use translucent colors,
     * because SpriteBatch.end() disables GL_BLEND.
     */
    fun enableAlphaBlend() {
        Gdx.gl.glEnable(GL20.GL_BLEND)
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)
    }

    fun drawRoundedRectFilled(
        shapes: ShapeRenderer,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        radius: Float,
        color: Color,
    ) {
        val r = radius.coerceAtMost(minOf(w, h) * 0.5f).coerceAtLeast(0f)
        shapes.color = color
        if (r <= 0.5f) {
            shapes.rect(x, y, w, h)
            return
        }
        shapes.rect(x + r, y, w - 2f * r, h)
        shapes.rect(x, y + r, r, h - 2f * r)
        shapes.rect(x + w - r, y + r, r, h - 2f * r)
        shapes.arc(x + r, y + r, r, 180f, 90f, 12)
        shapes.arc(x + w - r, y + r, r, 270f, 90f, 12)
        shapes.arc(x + r, y + h - r, r, 90f, 90f, 12)
        shapes.arc(x + w - r, y + h - r, r, 0f, 90f, 12)
    }

    fun drawModalBackdropAndCard(
        shapes: ShapeRenderer,
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        card: HitRect,
        accentBorder: Color = GameUiPalette.ACCENT_P1,
    ) {
        enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = GameUiPalette.SCRIM_MODAL
        shapes.rect(leftX, bottomY, worldW, worldH)
        drawRoundedRectFilled(shapes, card.x - 2f, card.y - 2f, card.w + 4f, card.h + 4f, 18f, accentBorder)
        drawRoundedRectFilled(shapes, card.x, card.y, card.w, card.h, 16f, GameUiPalette.SURFACE_CARD)
        shapes.end()
    }

    fun drawButtonFilled(
        shapes: ShapeRenderer,
        rect: HitRect,
        bg: Color,
        border: Color? = null,
        radius: Float = 12f,
    ) {
        if (border != null) {
            drawRoundedRectFilled(shapes, rect.x - 1.5f, rect.y - 1.5f, rect.w + 3f, rect.h + 3f, radius + 1.5f, border)
        }
        drawRoundedRectFilled(shapes, rect.x, rect.y, rect.w, rect.h, radius, bg)
    }

    /**
     * Draws a ring arc using Filled rectLine segments (works reliably across all GL ES 2 drivers).
     */
    fun drawRingArc(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        radius: Float,
        startDeg: Float,
        sweepDeg: Float,
        thickness: Float,
        segments: Int = 28,
    ) {
        if (sweepDeg <= 0.1f || segments <= 0) return
        val step = sweepDeg / segments
        val degToRad = (PI / 180.0).toFloat()
        var prevX = cx + cos((startDeg * degToRad).toDouble()).toFloat() * radius
        var prevY = cy + sin((startDeg * degToRad).toDouble()).toFloat() * radius
        for (i in 1..segments) {
            val ang = (startDeg + step * i) * degToRad
            val nx = cx + cos(ang.toDouble()).toFloat() * radius
            val ny = cy + sin(ang.toDouble()).toFloat() * radius
            shapes.rectLine(prevX, prevY, nx, ny, thickness)
            prevX = nx
            prevY = ny
        }
    }

    fun drawDashedCircle(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        radius: Float,
        dashes: Int,
        thickness: Float,
        phaseDeg: Float = 0f,
    ) {
        val step = 360f / dashes
        val dashArc = step * 0.52f
        val degToRad = (PI / 180.0).toFloat()
        for (i in 0 until dashes) {
            val a0 = (phaseDeg + i * step) * degToRad
            val a1 = (phaseDeg + i * step + dashArc) * degToRad
            shapes.rectLine(
                cx + cos(a0.toDouble()).toFloat() * radius,
                cy + sin(a0.toDouble()).toFloat() * radius,
                cx + cos(a1.toDouble()).toFloat() * radius,
                cy + sin(a1.toDouble()).toFloat() * radius,
                thickness,
            )
        }
    }

    fun drawCenteredText(
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        text: String,
        centerX: Float,
        centerY: Float,
        scale: Float = 1f,
        color: Color = GameUiPalette.TEXT_PRIMARY,
    ) {
        font.data.setScale(scale)
        font.color = color
        layout.setText(font, text)
        font.draw(batch, layout, centerX - layout.width * 0.5f, centerY + layout.height * 0.60f)
    }

    fun drawLeftText(
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        text: String,
        leftX: Float,
        centerY: Float,
        scale: Float = 1f,
        color: Color = GameUiPalette.TEXT_PRIMARY,
    ) {
        font.data.setScale(scale)
        font.color = color
        layout.setText(font, text)
        font.draw(batch, layout, leftX, centerY + layout.height * 0.60f)
    }

    fun drawRightText(
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        text: String,
        rightX: Float,
        centerY: Float,
        scale: Float = 1f,
        color: Color = GameUiPalette.TEXT_PRIMARY,
    ) {
        font.data.setScale(scale)
        font.color = color
        layout.setText(font, text)
        font.draw(batch, layout, rightX - layout.width, centerY + layout.height * 0.60f)
    }
}
