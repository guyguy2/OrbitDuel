package com.happypuppy.orbitduel.input

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.happypuppy.orbitduel.sim.ControlGlyph
import com.happypuppy.orbitduel.sim.ControlIconSpec
import com.happypuppy.orbitduel.sim.ControlInput
import com.happypuppy.orbitduel.sim.ControlScheme
import com.happypuppy.orbitduel.sim.PadVisualState
import com.happypuppy.orbitduel.sim.ShipId
import com.happypuppy.orbitduel.sim.ShipState
import com.happypuppy.orbitduel.sim.SideWingControlLayout
import com.happypuppy.orbitduel.sim.ToroidalMath
import com.happypuppy.orbitduel.ui.GameUiPalette
import com.happypuppy.orbitduel.ui.GameUiPrimitives
import com.happypuppy.orbitduel.ui.HitRect
import com.happypuppy.orbitduel.ui.OrbitControlIcons
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * Multi-touch pointer-isolated side-wing touch controls (Twin-Thumb Directional Stick
 * + Classic Buttons toggle) with live radial energy-readiness arcs, plus hardware
 * keyboard and Bluetooth gamepad bindings. Zero per-frame allocations.
 */
class OrbitInputController {
    // Anchored in ExtendViewport(960, 540) Y-up side-wing coordinates
    private var leftX: Float = 0f
    private var rightX: Float = 960f
    private var bottomY: Float = 0f
    private var worldW: Float = 960f
    private val wingLayout = SideWingControlLayout()

    // Twin-Thumb geometry
    private var stickRestX: Float = 104f
    private var stickRestY: Float = 108f
    private var stickOriginX: Float = 104f
    private var stickOriginY: Float = 108f
    private var stickKnobX: Float = 104f
    private var stickKnobY: Float = 108f
    private var stickPointerId: Int = -1
    private var stickAngleDeg: Float? = null
    private var stickMagnitude: Float = 0f

    private var fireCenterX: Float = 812f
    private var fireCenterY: Float = 92f
    private var specialCenterX: Float = 900f
    private var specialCenterY: Float = 162f

    // Classic Buttons geometry
    private val rotLeftRect = HitRect()
    private val rotRightRect = HitRect()
    private var classicThrustX: Float = 748f
    private var classicThrustY: Float = 78f
    private var classicFireX: Float = 844f
    private var classicFireY: Float = 90f
    private var classicSpecialX: Float = 906f
    private var classicSpecialY: Float = 168f

    // Pointer ownership (isolated by pointerId)
    private var rotLeftPtr: Int = -1
    private var rotRightPtr: Int = -1
    private var thrustPtr: Int = -1
    private var firePtr: Int = -1
    private var specialPtr: Int = -1

    private val scratchColor = Color()
    private val scratchInput = ControlInput()

    fun updateBounds(
        left: Float,
        bottom: Float,
        width: Float,
        safeLeft: Float = 0f,
        safeRight: Float = 0f,
        safeBottom: Float = 0f,
    ) {
        leftX = left
        bottomY = bottom
        worldW = width
        rightX = left + width

        ControlIconSpec.computeSideWingLayout(
            leftX = left,
            bottomY = bottom,
            worldW = width,
            safeLeft = safeLeft,
            safeRight = safeRight,
            safeBottom = safeBottom,
            out = wingLayout,
        )

        // Twin-Thumb anchored centers
        stickRestX = wingLayout.stickRestX
        stickRestY = wingLayout.stickRestY
        if (stickPointerId == -1) {
            stickOriginX = stickRestX
            stickOriginY = stickRestY
            stickKnobX = stickRestX
            stickKnobY = stickRestY
        }
        fireCenterX = wingLayout.twinFireX
        fireCenterY = wingLayout.twinFireY
        specialCenterX = wingLayout.twinSpecialX
        specialCenterY = wingLayout.twinSpecialY

        // Classic Buttons layout (>= 64 u targets, non-overlapping padded hit circles)
        rotLeftRect.set(
            wingLayout.rotLeftX,
            wingLayout.rotLeftY,
            ControlIconSpec.CLASSIC_ROT_W,
            ControlIconSpec.CLASSIC_ROT_H,
        )
        rotRightRect.set(
            wingLayout.rotRightX,
            wingLayout.rotRightY,
            ControlIconSpec.CLASSIC_ROT_W,
            ControlIconSpec.CLASSIC_ROT_H,
        )
        classicThrustX = wingLayout.classicThrustX
        classicThrustY = wingLayout.classicThrustY
        classicFireX = wingLayout.classicFireX
        classicFireY = wingLayout.classicFireY
        classicSpecialX = wingLayout.classicSpecialX
        classicSpecialY = wingLayout.classicSpecialY
    }

    fun clearAllPointers() {
        stickPointerId = -1
        stickAngleDeg = null
        stickMagnitude = 0f
        stickOriginX = stickRestX
        stickOriginY = stickRestY
        stickKnobX = stickRestX
        stickKnobY = stickRestY
        rotLeftPtr = -1
        rotRightPtr = -1
        thrustPtr = -1
        firePtr = -1
        specialPtr = -1
    }

    fun touchDown(wx: Float, wy: Float, pointerId: Int, scheme: ControlScheme): Boolean {
        if (scheme == ControlScheme.TWIN_THUMB) {
            // Check right action pads first
            if (firePtr == -1 && dist(wx, wy, fireCenterX, fireCenterY) <= FIRE_RADIUS + TWIN_HIT_PAD) {
                firePtr = pointerId
                return true
            }
            if (specialPtr == -1 && dist(wx, wy, specialCenterX, specialCenterY) <= SPECIAL_RADIUS + TWIN_HIT_PAD) {
                specialPtr = pointerId
                return true
            }
            // Left thumb zone floating/anchored stick
            if (stickPointerId == -1 && wx < leftX + worldW * 0.44f && wy < bottomY + 460f) {
                stickPointerId = pointerId
                // Anchor near thumb if close to rest zone, clamped clear of edges and safe areas
                val minOriginX = wingLayout.usableLeft + 76f
                val maxOriginX = (leftX + worldW * 0.34f).coerceAtLeast(minOriginX)
                val minOriginY = wingLayout.usableBottom + 76f
                val maxOriginY = (bottomY + 240f).coerceAtLeast(minOriginY)
                stickOriginX = wx.coerceIn(minOriginX, maxOriginX)
                stickOriginY = wy.coerceIn(minOriginY, maxOriginY)
                updateStickFromPoint(wx, wy)
                return true
            }
        } else {
            if (rotLeftPtr == -1 && rotLeftRect.contains(wx, wy)) {
                rotLeftPtr = pointerId
                return true
            }
            if (rotRightPtr == -1 && rotRightRect.contains(wx, wy)) {
                rotRightPtr = pointerId
                return true
            }
            if (thrustPtr == -1 && dist(wx, wy, classicThrustX, classicThrustY) <= CLASSIC_THRUST_RADIUS + CLASSIC_HIT_PAD) {
                thrustPtr = pointerId
                return true
            }
            if (firePtr == -1 && dist(wx, wy, classicFireX, classicFireY) <= CLASSIC_FIRE_RADIUS + CLASSIC_HIT_PAD) {
                firePtr = pointerId
                return true
            }
            if (specialPtr == -1 && dist(wx, wy, classicSpecialX, classicSpecialY) <= CLASSIC_SPECIAL_RADIUS + CLASSIC_HIT_PAD) {
                specialPtr = pointerId
                return true
            }
        }
        return false
    }

    fun touchDragged(wx: Float, wy: Float, pointerId: Int, scheme: ControlScheme) {
        if (scheme == ControlScheme.TWIN_THUMB && pointerId == stickPointerId) {
            updateStickFromPoint(wx, wy)
        }
    }

    fun touchUp(pointerId: Int) {
        if (pointerId == stickPointerId) {
            stickPointerId = -1
            stickAngleDeg = null
            stickMagnitude = 0f
            stickOriginX = stickRestX
            stickOriginY = stickRestY
            stickKnobX = stickRestX
            stickKnobY = stickRestY
        }
        if (pointerId == rotLeftPtr) rotLeftPtr = -1
        if (pointerId == rotRightPtr) rotRightPtr = -1
        if (pointerId == thrustPtr) thrustPtr = -1
        if (pointerId == firePtr) firePtr = -1
        if (pointerId == specialPtr) specialPtr = -1
    }

    private fun updateStickFromPoint(wx: Float, wy: Float) {
        val dx = wx - stickOriginX
        val dy = wy - stickOriginY
        val d = sqrt(dx * dx + dy * dy)
        val clamped = d.coerceAtMost(STICK_OUTER_RADIUS)
        if (d > 1e-3f) {
            stickKnobX = stickOriginX + (dx / d) * clamped
            stickKnobY = stickOriginY + (dy / d) * clamped
        } else {
            stickKnobX = stickOriginX
            stickKnobY = stickOriginY
        }
        val norm = (clamped / STICK_OUTER_RADIUS).coerceIn(0f, 1f)
        if (norm < STICK_DEADZONE) {
            stickMagnitude = 0f
            stickAngleDeg = null
        } else {
            stickMagnitude = norm
            stickAngleDeg = ToroidalMath.normalizeAngleDeg(
                atan2(dy.toDouble(), dx.toDouble()).toFloat() * ToroidalMath.RAD_TO_DEG,
            )
        }
    }

    fun pollControlInput(scheme: ControlScheme): ControlInput {
        val keyLeft = Gdx.input.isKeyPressed(Input.Keys.A) ||
            Gdx.input.isKeyPressed(Input.Keys.LEFT) ||
            Gdx.input.isKeyPressed(Input.Keys.DPAD_LEFT)
        val keyRight = Gdx.input.isKeyPressed(Input.Keys.D) ||
            Gdx.input.isKeyPressed(Input.Keys.RIGHT) ||
            Gdx.input.isKeyPressed(Input.Keys.DPAD_RIGHT)
        val keyThrust = Gdx.input.isKeyPressed(Input.Keys.W) ||
            Gdx.input.isKeyPressed(Input.Keys.UP) ||
            Gdx.input.isKeyPressed(Input.Keys.DPAD_UP)
        val keyFire = Gdx.input.isKeyPressed(Input.Keys.SPACE) ||
            Gdx.input.isKeyPressed(Input.Keys.Z) ||
            Gdx.input.isKeyPressed(Input.Keys.J) ||
            Gdx.input.isKeyPressed(Input.Keys.BUTTON_A) ||
            Gdx.input.isKeyPressed(Input.Keys.BUTTON_R1)
        val keySpecial = Gdx.input.isKeyPressed(Input.Keys.SHIFT_LEFT) ||
            Gdx.input.isKeyPressed(Input.Keys.SHIFT_RIGHT) ||
            Gdx.input.isKeyPressed(Input.Keys.X) ||
            Gdx.input.isKeyPressed(Input.Keys.K) ||
            Gdx.input.isKeyPressed(Input.Keys.BUTTON_B) ||
            Gdx.input.isKeyPressed(Input.Keys.BUTTON_X) ||
            Gdx.input.isKeyPressed(Input.Keys.BUTTON_L1)

        var rot = 0f
        if (keyLeft || rotLeftPtr != -1) rot += 1f
        if (keyRight || rotRightPtr != -1) rot -= 1f

        val thrust = keyThrust || thrustPtr != -1
        val fire = keyFire || firePtr != -1
        val special = keySpecial || specialPtr != -1

        return if (scheme == ControlScheme.TWIN_THUMB && stickPointerId != -1) {
            scratchInput.set(
                rotateDir = rot,
                thrust = thrust,
                firePrimary = fire,
                fireSpecial = special,
                aimAngleDeg = stickAngleDeg,
                aimMagnitude = stickMagnitude,
            )
        } else {
            scratchInput.set(
                rotateDir = rot,
                thrust = thrust,
                firePrimary = fire,
                fireSpecial = special,
            )
        }
    }

    fun render(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        scheme: ControlScheme,
        p1Ship: ShipState,
    ) {
        val spec = p1Ship.spec()
        val primaryFill = (p1Ship.energy / spec.primaryCost).coerceIn(0f, 1f)
        val specialFill = (p1Ship.energy / spec.specialCost).coerceIn(0f, 1f)
        val titanLowCrew = p1Ship.shipId == ShipId.TITAN && p1Ship.crew <= 1

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)

        if (scheme == ControlScheme.TWIN_THUMB) {
            // Left Directional Virtual Stick
            scratchColor.set(0.07f, 0.11f, 0.20f, 0.46f)
            shapes.color = scratchColor
            shapes.circle(stickOriginX, stickOriginY, STICK_OUTER_RADIUS, 32)

            scratchColor.set(GameUiPalette.ACCENT_P1.r, GameUiPalette.ACCENT_P1.g, GameUiPalette.ACCENT_P1.b, if (stickPointerId != -1) 0.72f else 0.36f)
            shapes.color = scratchColor
            GameUiPrimitives.drawRingArc(shapes, stickOriginX, stickOriginY, STICK_OUTER_RADIUS, 0f, 360f, 2.4f, 32)

            // Thrust threshold inner ring (28%)
            scratchColor.set(0.58f, 0.64f, 0.72f, 0.25f)
            shapes.color = scratchColor
            GameUiPrimitives.drawRingArc(shapes, stickOriginX, stickOriginY, STICK_OUTER_RADIUS * 0.28f, 0f, 360f, 1.4f, 20)

            // Thumb knob
            scratchColor.set(GameUiPalette.ACCENT_P1.r, GameUiPalette.ACCENT_P1.g, GameUiPalette.ACCENT_P1.b, if (stickPointerId != -1) 0.85f else 0.48f)
            shapes.color = scratchColor
            shapes.circle(stickKnobX, stickKnobY, STICK_KNOB_RADIUS, 24)

            // Right FIRE & SPECIAL pads with radial energy arcs and crisp vector icons
            val fireState = drawEnergyPad(shapes, fireCenterX, fireCenterY, FIRE_RADIUS, primaryFill, GameUiPalette.ACCENT_P1, firePtr != -1, blocked = false)
            OrbitControlIcons.drawControlGlyph(
                shapes,
                ControlGlyph.FIRE,
                fireCenterX,
                fireCenterY,
                primaryColor = if (fireState == PadVisualState.READY || fireState == PadVisualState.PRESSED) GameUiPalette.TEXT_PRIMARY else GameUiPalette.TEXT_SECONDARY,
                secondaryColor = GameUiPalette.ACCENT_P1,
                alpha = ControlIconSpec.resolveIconAlpha(fireState),
                scale = 1.12f,
            )

            val specialState = drawEnergyPad(shapes, specialCenterX, specialCenterY, SPECIAL_RADIUS, specialFill, GameUiPalette.ACCENT_P2, specialPtr != -1, blocked = titanLowCrew)
            OrbitControlIcons.drawControlGlyph(
                shapes,
                ControlIconSpec.resolveSpecialGlyph(titanLowCrew),
                specialCenterX,
                specialCenterY,
                primaryColor = if (titanLowCrew) GameUiPalette.ACCENT_DANGER else if (specialState == PadVisualState.READY || specialState == PadVisualState.PRESSED) GameUiPalette.ACCENT_P2 else GameUiPalette.TEXT_SECONDARY,
                secondaryColor = GameUiPalette.TEXT_PRIMARY,
                alpha = ControlIconSpec.resolveIconAlpha(specialState),
                scale = 1.04f,
            )
        } else {
            // Classic Left/Right buttons with bold directional arrow icons
            drawClassicRectPad(shapes, rotLeftRect, rotLeftPtr != -1)
            OrbitControlIcons.drawControlGlyph(
                shapes,
                ControlGlyph.ROTATE_LEFT,
                rotLeftRect.x + rotLeftRect.w * 0.5f,
                rotLeftRect.y + rotLeftRect.h * 0.5f,
                primaryColor = GameUiPalette.TEXT_PRIMARY,
                secondaryColor = GameUiPalette.ACCENT_P1,
                alpha = if (rotLeftPtr != -1) 1f else 0.92f,
                scale = 1.05f,
            )
            drawClassicRectPad(shapes, rotRightRect, rotRightPtr != -1)
            OrbitControlIcons.drawControlGlyph(
                shapes,
                ControlGlyph.ROTATE_RIGHT,
                rotRightRect.x + rotRightRect.w * 0.5f,
                rotRightRect.y + rotRightRect.h * 0.5f,
                primaryColor = GameUiPalette.TEXT_PRIMARY,
                secondaryColor = GameUiPalette.ACCENT_P1,
                alpha = if (rotRightPtr != -1) 1f else 0.92f,
                scale = 1.05f,
            )

            val thrustState = drawEnergyPad(shapes, classicThrustX, classicThrustY, CLASSIC_THRUST_RADIUS, 1f, GameUiPalette.ACCENT_SUCCESS, thrustPtr != -1, blocked = false)
            OrbitControlIcons.drawControlGlyph(
                shapes,
                ControlGlyph.THRUST,
                classicThrustX,
                classicThrustY,
                primaryColor = GameUiPalette.ACCENT_SUCCESS,
                secondaryColor = GameUiPalette.TEXT_PRIMARY,
                alpha = ControlIconSpec.resolveIconAlpha(thrustState),
                scale = 0.96f,
            )

            val fireState = drawEnergyPad(shapes, classicFireX, classicFireY, CLASSIC_FIRE_RADIUS, primaryFill, GameUiPalette.ACCENT_P1, firePtr != -1, blocked = false)
            OrbitControlIcons.drawControlGlyph(
                shapes,
                ControlGlyph.FIRE,
                classicFireX,
                classicFireY,
                primaryColor = if (fireState == PadVisualState.READY || fireState == PadVisualState.PRESSED) GameUiPalette.TEXT_PRIMARY else GameUiPalette.TEXT_SECONDARY,
                secondaryColor = GameUiPalette.ACCENT_P1,
                alpha = ControlIconSpec.resolveIconAlpha(fireState),
                scale = 0.98f,
            )

            val specialState = drawEnergyPad(shapes, classicSpecialX, classicSpecialY, CLASSIC_SPECIAL_RADIUS, specialFill, GameUiPalette.ACCENT_P2, specialPtr != -1, blocked = titanLowCrew)
            OrbitControlIcons.drawControlGlyph(
                shapes,
                ControlIconSpec.resolveSpecialGlyph(titanLowCrew),
                classicSpecialX,
                classicSpecialY,
                primaryColor = if (titanLowCrew) GameUiPalette.ACCENT_DANGER else if (specialState == PadVisualState.READY || specialState == PadVisualState.PRESSED) GameUiPalette.ACCENT_P2 else GameUiPalette.TEXT_SECONDARY,
                secondaryColor = GameUiPalette.TEXT_PRIMARY,
                alpha = ControlIconSpec.resolveIconAlpha(specialState),
                scale = 0.96f,
            )
        }

        shapes.end()
    }

    private fun drawEnergyPad(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        radius: Float,
        fillRatio: Float,
        accent: Color,
        pressed: Boolean,
        blocked: Boolean,
    ): PadVisualState {
        val state = ControlIconSpec.resolvePadVisualState(fillRatio, pressed, blocked)
        val bgAlpha = ControlIconSpec.resolvePadAlpha(state)
        scratchColor.set(0.07f, 0.10f, 0.18f, bgAlpha)
        shapes.color = scratchColor
        shapes.circle(cx, cy, radius, 28)

        // Background track ring
        scratchColor.set(0.20f, 0.27f, 0.42f, 0.55f)
        shapes.color = scratchColor
        GameUiPrimitives.drawRingArc(shapes, cx, cy, radius - 3f, 0f, 360f, 3.6f, 28)

        // Live radial energy-readiness arc (starts at 12 o'clock, sweeps clockwise/CCW)
        when (state) {
            PadVisualState.BLOCKED -> scratchColor.set(GameUiPalette.ACCENT_DANGER.r, GameUiPalette.ACCENT_DANGER.g, GameUiPalette.ACCENT_DANGER.b, 0.85f)
            PadVisualState.READY, PadVisualState.PRESSED -> scratchColor.set(accent.r, accent.g, accent.b, 0.95f)
            PadVisualState.CHARGING -> scratchColor.set(accent.r * 0.65f, accent.g * 0.65f, accent.b * 0.65f, 0.68f)
        }
        shapes.color = scratchColor
        GameUiPrimitives.drawRingArc(shapes, cx, cy, radius - 3f, 90f, 360f * fillRatio, 4.4f, 28)
        return state
    }

    private fun drawClassicRectPad(shapes: ShapeRenderer, rect: HitRect, pressed: Boolean) {
        scratchColor.set(0.09f, 0.14f, 0.25f, if (pressed) 0.82f else 0.54f)
        GameUiPrimitives.drawRoundedRectFilled(shapes, rect.x, rect.y, rect.w, rect.h, 12f, scratchColor)
        scratchColor.set(GameUiPalette.ACCENT_P1.r, GameUiPalette.ACCENT_P1.g, GameUiPalette.ACCENT_P1.b, if (pressed) 0.95f else 0.48f)
        shapes.color = scratchColor
        shapes.rectLine(rect.x + 8f, rect.y + 2f, rect.x + rect.w - 8f, rect.y + 2f, 2.2f)
    }

    private fun dist(x1: Float, y1: Float, x2: Float, y2: Float): Float {
        val dx = x1 - x2
        val dy = y1 - y2
        return sqrt(dx * dx + dy * dy)
    }

    companion object {
        const val STICK_OUTER_RADIUS = ControlIconSpec.STICK_OUTER_RADIUS
        const val STICK_KNOB_RADIUS = ControlIconSpec.STICK_KNOB_RADIUS
        const val STICK_DEADZONE = ControlIconSpec.STICK_DEADZONE

        const val FIRE_RADIUS = ControlIconSpec.TWIN_FIRE_RADIUS
        const val SPECIAL_RADIUS = ControlIconSpec.TWIN_SPECIAL_RADIUS
        const val TWIN_HIT_PAD = ControlIconSpec.TWIN_HIT_PAD

        const val CLASSIC_THRUST_RADIUS = ControlIconSpec.CLASSIC_THRUST_RADIUS
        const val CLASSIC_FIRE_RADIUS = ControlIconSpec.CLASSIC_FIRE_RADIUS
        const val CLASSIC_SPECIAL_RADIUS = ControlIconSpec.CLASSIC_SPECIAL_RADIUS
        const val CLASSIC_HIT_PAD = ControlIconSpec.CLASSIC_HIT_PAD
    }
}
