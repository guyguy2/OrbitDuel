package com.happypuppy.orbitduel.render

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.happypuppy.orbitduel.sim.BeamKind
import com.happypuppy.orbitduel.sim.OrbitSimulation
import com.happypuppy.orbitduel.sim.PhysicsAndGravitySystem
import com.happypuppy.orbitduel.sim.ProjectileKind
import com.happypuppy.orbitduel.sim.ShipState
import com.happypuppy.orbitduel.sim.ToroidalMath
import com.happypuppy.orbitduel.sim.WeaponAndSpecialSystem
import com.happypuppy.orbitduel.ui.GameUiPalette
import com.happypuppy.orbitduel.ui.GameUiPrimitives
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Allocation-free 3x3 ghost-wrap toroidal arena renderer in strict painter's order.
 * Respects GL_BLEND hygiene, colorblind-safe cyan/amber faction rings, and reducedMotion.
 */
class ArenaRenderer {
    private val offsetsX = floatArrayOf(-ToroidalMath.WORLD_W, 0f, ToroidalMath.WORLD_W)
    private val offsetsY = floatArrayOf(-ToroidalMath.WORLD_H, 0f, ToroidalMath.WORLD_H)
    private val scratchColor = Color()
    private var animTime: Float = 0f
    private var explosionFlashAlpha: Float = 0f

    fun update(dt: Float, reducedMotion: Boolean) {
        val cdt = dt.coerceIn(0f, 0.05f)
        animTime += cdt * if (reducedMotion) 0.4f else 1.0f
        if (explosionFlashAlpha > 0f) {
            explosionFlashAlpha = (explosionFlashAlpha - cdt * 1.8f).coerceAtLeast(0f)
        }
    }

    fun triggerExplosionFlash(reducedMotion: Boolean) {
        explosionFlashAlpha = if (reducedMotion) 0.16f else 0.34f
    }

    fun renderWorld(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        sprites: OrbitSprites,
        sim: OrbitSimulation,
        camera: ArenaCameraController,
        highContrastRings: Boolean,
        reducedMotion: Boolean,
    ) {
        val camPosX = camera.worldCamera.position.x
        val camPosY = camera.worldCamera.position.y
        val halfW = camera.viewHalfW() + CULL_MARGIN
        val halfH = camera.viewHalfH() + CULL_MARGIN

        // --- PASS 1: Gravity Well Rings & Solar Flare Pulse (ShapeRenderer) ---
        shapes.projectionMatrix = camera.worldCamera.combined
        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        for (ox in offsetsX) {
            val px = ToroidalMath.PLANET_X + ox
            if (abs(px - camPosX) > halfW + PhysicsAndGravitySystem.GRAVITY_MAX_RADIUS) continue
            for (oy in offsetsY) {
                val py = ToroidalMath.PLANET_Y + oy
                if (abs(py - camPosY) > halfH + PhysicsAndGravitySystem.GRAVITY_MAX_RADIUS) continue
                drawGravityWellOverlay(shapes, px, py, sim)
            }
        }
        shapes.end()

        // --- PASS 2: World Sprites (Planet, Asteroids, Ships, Drones, Ordnance, Explosions) ---
        batch.projectionMatrix = camera.worldCamera.combined
        batch.begin()

        // 2a. Central Planet
        val planetDiam = PhysicsAndGravitySystem.PLANET_RADIUS * 2.12f
        for (ox in offsetsX) {
            val px = ToroidalMath.PLANET_X + ox
            if (abs(px - camPosX) > halfW + planetDiam) continue
            for (oy in offsetsY) {
                val py = ToroidalMath.PLANET_Y + oy
                if (abs(py - camPosY) > halfH + planetDiam) continue
                drawRotatedCentered(batch, sprites.planetCore, px, py, planetDiam, planetDiam, animTime * 4f)
            }
        }

        // 2b. Drifting Asteroids
        for (i in 0 until sim.asteroids.size) {
            val ast = sim.asteroids[i]
            if (!ast.active) continue
            val tex = when {
                !ast.isMedium -> sprites.asteroidSmall1
                ast.variant == 0 -> sprites.asteroidMed1
                else -> sprites.asteroidMed2
            }
            val diam = ast.radius * 2.15f
            for (ox in offsetsX) {
                val ax = ast.x + ox
                if (abs(ax - camPosX) > halfW + diam) continue
                for (oy in offsetsY) {
                    val ay = ast.y + oy
                    if (abs(ay - camPosY) > halfH + diam) continue
                    drawRotatedCentered(batch, tex, ax, ay, diam, diam, ast.angleDeg)
                }
            }
        }

        // 2c. Ships (enforcing readable minimum scale across dynamic zoom)
        for (ship in sim.ships) {
            if (!ship.alive) continue
            val tex = sprites.shipTexture(ship.shipId)
            val baseDiam = (ship.spec().hullRadius * 2.55f).coerceAtLeast(44f)
            val scaleFactor = 0.65f + 0.35f * ship.warpInProgress
            val aspect = tex.width.toFloat() / tex.height.toFloat().coerceAtLeast(1f)
            val drawH = baseDiam * scaleFactor
            val drawW = drawH * aspect
            val alpha = 0.35f + 0.65f * ship.warpInProgress

            if (ship.hitFlashTimer > 0f) {
                batch.setColor(1f, 0.72f, 0.72f, alpha)
            } else if (ship.isPhaseInvulnerable()) {
                batch.setColor(0.55f, 1f, 0.92f, 0.65f)
            } else {
                batch.setColor(1f, 1f, 1f, alpha)
            }

            for (ox in offsetsX) {
                val sx = ship.x + ox
                if (abs(sx - camPosX) > halfW + drawW) continue
                for (oy in offsetsY) {
                    val sy = ship.y + oy
                    if (abs(sy - camPosY) > halfH + drawH) continue
                    drawRotatedCentered(batch, tex, sx, sy, drawW, drawH, ship.angleDeg)
                }
            }
            batch.setColor(1f, 1f, 1f, 1f)
        }

        // 2d. Drones (Titan Micro-Drones)
        for (i in 0 until sim.drones.size) {
            val d = sim.drones[i]
            if (!d.active) continue
            for (ox in offsetsX) {
                val dx = d.x + ox
                if (abs(dx - camPosX) > halfW) continue
                for (oy in offsetsY) {
                    val dy = d.y + oy
                    if (abs(dy - camPosY) > halfH) continue
                    drawRotatedCentered(batch, sprites.droneMicro, dx, dy, 22f, 19f, d.angleDeg)
                }
            }
        }

        // 2e. Textured Projectiles (Torpedo, Plasma Lance, Tail Torpedo, Snare)
        for (i in 0 until sim.projectiles.size) {
            val p = sim.projectiles[i]
            if (!p.active) continue
            val tex: Texture?
            val w: Float
            val h: Float
            when (p.kind) {
                ProjectileKind.VANGUARD_TORPEDO -> { tex = sprites.projTorpedo; w = 32f; h = 14f }
                ProjectileKind.TITAN_PLASMA_LANCE -> { tex = sprites.projPlasmaLance; w = 28f; h = 25f }
                ProjectileKind.VIPER_TAIL_TORPEDO -> { tex = sprites.projTailTorpedo; w = 26f; h = 12f }
                ProjectileKind.LEECH_SNARE -> { tex = sprites.droneSnare; w = 20f; h = 20f }
                else -> { tex = null; w = 0f; h = 0f }
            }
            if (tex == null) continue
            for (ox in offsetsX) {
                val px = p.x + ox
                if (abs(px - camPosX) > halfW) continue
                for (oy in offsetsY) {
                    val py = p.y + oy
                    if (abs(py - camPosY) > halfH) continue
                    drawRotatedCentered(batch, tex, px, py, w, h, p.angleDeg)
                }
            }
        }

        // 2f. 3-Frame Pixel Explosions
        for (i in 0 until sim.explosions.size) {
            val ex = sim.explosions[i]
            val u = (ex.elapsed / ex.duration).coerceIn(0f, 0.999f)
            val frameIdx = (u * 3f).toInt().coerceIn(0, 2)
            val tex = sprites.explosions[frameIdx]
            val diam = ex.radius * (1.25f + u * 0.75f)
            val alpha = (1f - u * 0.65f).coerceIn(0.2f, 1f)
            batch.setColor(1f, 1f, 1f, alpha)
            for (ox in offsetsX) {
                val exX = ex.x + ox
                if (abs(exX - camPosX) > halfW + diam) continue
                for (oy in offsetsY) {
                    val exY = ex.y + oy
                    if (abs(exY - camPosY) > halfH + diam) continue
                    drawRotatedCentered(batch, tex, exX, exY, diam, diam, 0f)
                }
            }
            batch.setColor(1f, 1f, 1f, 1f)
        }

        batch.end()

        // --- PASS 3: Vector FX, Faction Rings, Beams, Thrusters, Shields (ShapeRenderer) ---
        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)

        // 3a. Ships' thruster plumes, Gravity Whip trails, faction rings, Aegis shields, snare pips
        for (ship in sim.ships) {
            if (!ship.alive) continue
            for (ox in offsetsX) {
                val sx = ship.x + ox
                if (abs(sx - camPosX) > halfW + 80f) continue
                for (oy in offsetsY) {
                    val sy = ship.y + oy
                    if (abs(sy - camPosY) > halfH + 80f) continue
                    drawShipOverlays(shapes, ship, sx, sy, highContrastRings, reducedMotion)
                }
            }
        }

        // 3b. Drone faction ring dots
        for (i in 0 until sim.drones.size) {
            val d = sim.drones[i]
            if (!d.active) continue
            val accent = if (d.ownerSlot == 0) GameUiPalette.ACCENT_P1 else GameUiPalette.ACCENT_P2
            scratchColor.set(accent.r, accent.g, accent.b, 0.75f)
            shapes.color = scratchColor
            for (ox in offsetsX) {
                val dx = d.x + ox
                if (abs(dx - camPosX) > halfW) continue
                for (oy in offsetsY) {
                    val dy = d.y + oy
                    if (abs(dy - camPosY) > halfH) continue
                    GameUiPrimitives.drawRingArc(shapes, dx, dy, 13f, 0f, 360f, 1.6f, 12)
                }
            }
        }

        // 3c. Vector bolts (Aegis Ion Bolts & Viper Darts)
        for (i in 0 until sim.projectiles.size) {
            val p = sim.projectiles[i]
            if (!p.active) continue
            if (p.kind != ProjectileKind.AEGIS_ION_BOLT && p.kind != ProjectileKind.VIPER_DART) continue
            val fx = ToroidalMath.cosDeg(p.angleDeg)
            val fy = ToroidalMath.sinDeg(p.angleDeg)
            val len = if (p.kind == ProjectileKind.AEGIS_ION_BOLT) 14f else 12f
            val thick = if (p.kind == ProjectileKind.AEGIS_ION_BOLT) 3.4f else 2.8f
            if (p.kind == ProjectileKind.AEGIS_ION_BOLT) {
                scratchColor.set(0.32f, 0.92f, 1.0f, 0.95f)
            } else {
                scratchColor.set(1.0f, 0.68f, 0.22f, 0.95f)
            }
            for (ox in offsetsX) {
                val px = p.x + ox
                if (abs(px - camPosX) > halfW) continue
                for (oy in offsetsY) {
                    val py = p.y + oy
                    if (abs(py - camPosY) > halfH) continue
                    shapes.color = scratchColor
                    shapes.rectLine(px - fx * len * 0.5f, py - fy * len * 0.5f, px + fx * len * 0.5f, py + fy * len * 0.5f, thick)
                    shapes.color = Color.WHITE
                    shapes.circle(px + fx * len * 0.35f, py + fy * len * 0.35f, thick * 0.55f, 8)
                }
            }
        }

        // 3d. Hitscan Beams
        for (i in 0 until sim.beams.size) {
            val beam = sim.beams[i]
            val alpha = (beam.ttl / beam.maxTtl).coerceIn(0f, 1f)
            val width = when (beam.kind) {
                BeamKind.LEECH_FOCUSED -> 5.5f
                BeamKind.MIRAGE_ARC -> 4.2f
                BeamKind.VANGUARD_PD -> 3.2f
                BeamKind.DRONE_ZAP -> 2.4f
            }
            when (beam.kind) {
                BeamKind.LEECH_FOCUSED -> scratchColor.set(0.38f, 0.98f, 0.62f, alpha)
                BeamKind.MIRAGE_ARC -> scratchColor.set(0.30f, 0.96f, 0.90f, alpha)
                BeamKind.VANGUARD_PD -> scratchColor.set(0.25f, 0.85f, 1.0f, alpha)
                BeamKind.DRONE_ZAP -> scratchColor.set(1.0f, 0.85f, 0.32f, alpha)
            }
            for (ox in offsetsX) {
                val bx1 = beam.x1 + ox
                val bx2 = beam.x2 + ox
                if (abs(bx1 - camPosX) > halfW + 260f && abs(bx2 - camPosX) > halfW + 260f) continue
                for (oy in offsetsY) {
                    val by1 = beam.y1 + oy
                    val by2 = beam.y2 + oy
                    if (abs(by1 - camPosY) > halfH + 260f && abs(by2 - camPosY) > halfH + 260f) continue
                    shapes.color = scratchColor
                    shapes.rectLine(bx1, by1, bx2, by2, width)
                    scratchColor.set(1f, 1f, 1f, alpha * 0.9f)
                    shapes.color = scratchColor
                    shapes.rectLine(bx1, by1, bx2, by2, width * 0.38f)
                }
            }
        }

        // 3e. Blink Teleport Phase Streaks
        for (i in 0 until sim.blinkEffects.size) {
            val bl = sim.blinkEffects[i]
            val alpha = (bl.ttl / bl.maxTtl).coerceIn(0f, 1f)
            val dx = ToroidalMath.deltaX(bl.fromX, bl.toX)
            val dy = ToroidalMath.deltaY(bl.fromY, bl.toY)
            for (ox in offsetsX) {
                val fx = bl.fromX + ox
                if (abs(fx - camPosX) > halfW + 340f) continue
                for (oy in offsetsY) {
                    val fy = bl.fromY + oy
                    if (abs(fy - camPosY) > halfH + 340f) continue
                    scratchColor.set(0.35f, 0.98f, 0.86f, alpha * 0.7f)
                    shapes.color = scratchColor
                    shapes.rectLine(fx, fy, fx + dx, fy + dy, 3.0f * alpha)
                    GameUiPrimitives.drawRingArc(shapes, fx + dx, fy + dy, 22f + (1f - alpha) * 26f, 0f, 360f, 2.2f, 18)
                }
            }
        }

        shapes.end()
    }

    /**
     * Renders edge-wrap directional chevrons and explosion flash in UI viewport coordinates.
     */
    fun renderEdgeChevronsAndFlash(
        shapes: ShapeRenderer,
        sim: OrbitSimulation,
        camera: ArenaCameraController,
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        safeLeft: Float = 0f,
        safeRight: Float = 0f,
        safeTop: Float = 0f,
        safeBottom: Float = 0f,
    ) {
        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)

        // Check opponent ship (P2) and planet against camera frustum
        drawOffscreenChevronIfNeeded(
            shapes, sim.ships[1].x, sim.ships[1].y, sim.ships[1].alive,
            GameUiPalette.ACCENT_P2, camera, leftX, bottomY, worldW, worldH, safeLeft, safeRight, safeTop, safeBottom,
        )
        drawOffscreenChevronIfNeeded(
            shapes, sim.ships[0].x, sim.ships[0].y, sim.ships[0].alive,
            GameUiPalette.ACCENT_P1, camera, leftX, bottomY, worldW, worldH, safeLeft, safeRight, safeTop, safeBottom,
        )
        drawOffscreenChevronIfNeeded(
            shapes, ToroidalMath.PLANET_X, ToroidalMath.PLANET_Y, true,
            GameUiPalette.ACCENT_PLANET, camera, leftX, bottomY, worldW, worldH, safeLeft, safeRight, safeTop, safeBottom,
        )

        if (explosionFlashAlpha > 0.005f) {
            scratchColor.set(1f, 0.94f, 0.82f, explosionFlashAlpha)
            shapes.color = scratchColor
            shapes.rect(leftX, bottomY, worldW, worldH)
        }

        shapes.end()
    }

    private fun drawOffscreenChevronIfNeeded(
        shapes: ShapeRenderer,
        targetX: Float,
        targetY: Float,
        visible: Boolean,
        color: Color,
        camera: ArenaCameraController,
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        safeLeft: Float = 0f,
        safeRight: Float = 0f,
        safeTop: Float = 0f,
        safeBottom: Float = 0f,
    ) {
        if (!visible) return
        val dx = ToroidalMath.deltaX(camera.camX, targetX)
        val dy = ToroidalMath.deltaY(camera.camY, targetY)
        val halfW = camera.viewHalfW() - 18f
        val halfH = camera.viewHalfH() - 18f
        if (abs(dx) <= halfW && abs(dy) <= halfH) return

        val safeMinX = leftX + safeLeft.coerceAtLeast(0f) + 28f
        val safeMaxX = leftX + worldW - safeRight.coerceAtLeast(0f) - 28f
        val safeMinY = bottomY + safeBottom.coerceAtLeast(0f) + 28f
        val safeMaxY = bottomY + worldH - safeTop.coerceAtLeast(0f) - 72f // Clear top HUD bar

        val uiHalfW = (safeMaxX - safeMinX) * 0.5f
        val uiHalfH = (safeMaxY - safeMinY) * 0.5f
        val uiCenterX = (safeMinX + safeMaxX) * 0.5f
        val uiCenterY = (safeMinY + safeMaxY) * 0.5f

        val scale = min(
            if (abs(dx) > 1e-3f) uiHalfW / abs(dx) else 999f,
            if (abs(dy) > 1e-3f) uiHalfH / abs(dy) else 999f,
        )
        val ix = (uiCenterX + dx * scale).coerceIn(safeMinX, safeMaxX)
        val iy = (uiCenterY + dy * scale).coerceIn(safeMinY, safeMaxY)
        val ang = atan2(dy.toDouble(), dx.toDouble()).toFloat()
        val ca = cos(ang.toDouble()).toFloat()
        val sa = sin(ang.toDouble()).toFloat()

        // Triangle chevron pointing toward off-screen target
        val tipX = ix + ca * 11f
        val tipY = iy + sa * 11f
        val base1X = ix - ca * 7f - sa * 7f
        val base1Y = iy - sa * 7f + ca * 7f
        val base2X = ix - ca * 7f + sa * 7f
        val base2Y = iy - sa * 7f - ca * 7f

        shapes.color = color
        shapes.triangle(tipX, tipY, base1X, base1Y, base2X, base2Y)

        // 1-3 distance bars behind chevron
        val dist = sqrt(dx * dx + dy * dy)
        val bars = when {
            dist > 700f -> 3
            dist > 480f -> 2
            else -> 1
        }
        for (b in 0 until bars) {
            val offset = 12f + b * 4.5f
            val bx = ix - ca * offset
            val by = iy - sa * offset
            shapes.rectLine(bx - sa * 4f, by + ca * 4f, bx + sa * 4f, by - ca * 4f, 2f)
        }
    }

    private fun drawGravityWellOverlay(shapes: ShapeRenderer, px: Float, py: Float, sim: OrbitSimulation) {
        // Subtle gravity outer influence ring
        val surgeBoost = if (sim.surgeActive) 0.22f else 0.0f
        scratchColor.set(0.45f + surgeBoost, 0.36f, 0.85f - surgeBoost * 0.5f, 0.14f + surgeBoost * 0.4f)
        shapes.color = scratchColor
        GameUiPrimitives.drawRingArc(shapes, px, py, PhysicsAndGravitySystem.GRAVITY_MAX_RADIUS, 0f, 360f, 2.0f, 48)

        // Gravity Whip inner & outer dashed orbital skim halo (82..155 u)
        val whipColorR = if (sim.surgeActive) 0.96f else 0.36f
        val whipColorG = if (sim.surgeActive) 0.58f else 0.78f
        val whipColorB = if (sim.surgeActive) 0.18f else 0.98f
        scratchColor.set(whipColorR, whipColorG, whipColorB, 0.26f)
        shapes.color = scratchColor
        GameUiPrimitives.drawDashedCircle(shapes, px, py, PhysicsAndGravitySystem.WHIP_RING_OUTER, 24, 2.0f, animTime * 12f)
        scratchColor.set(whipColorR, whipColorG, whipColorB, 0.34f)
        shapes.color = scratchColor
        GameUiPrimitives.drawDashedCircle(shapes, px, py, PhysicsAndGravitySystem.WHIP_RING_INNER, 16, 2.2f, -animTime * 18f)

        // Expanding Solar Flare wave during Gravity Surge
        if (sim.flareVisualRadius > 0f) {
            val u = (sim.flareVisualRadius / PhysicsAndGravitySystem.GRAVITY_MAX_RADIUS).coerceIn(0f, 1f)
            scratchColor.set(0.98f, 0.56f, 0.18f, (1f - u) * 0.55f)
            shapes.color = scratchColor
            GameUiPrimitives.drawRingArc(shapes, px, py, sim.flareVisualRadius, 0f, 360f, 4.5f, 36)
        }
    }

    private fun drawShipOverlays(
        shapes: ShapeRenderer,
        ship: ShipState,
        sx: Float,
        sy: Float,
        highContrastRings: Boolean,
        reducedMotion: Boolean,
    ) {
        val spec = ship.spec()
        val fx = ToroidalMath.cosDeg(ship.angleDeg)
        val fy = ToroidalMath.sinDeg(ship.angleDeg)

        // Thruster exhaust flame
        if (ship.thrusting) {
            val flicker = if (reducedMotion) 1f else (0.85f + 0.25f * sin((animTime * 38f + ship.slot).toDouble()).toFloat())
            val flameLen = (14f + spec.hullRadius * 0.45f) * flicker
            val rearX = sx - fx * (spec.hullRadius * 1.05f)
            val rearY = sy - fy * (spec.hullRadius * 1.05f)
            val perpX = -fy
            val perpY = fx
            scratchColor.set(if (ship.slot == 0) 0.18f else 0.98f, if (ship.slot == 0) 0.85f else 0.62f, if (ship.slot == 0) 0.98f else 0.15f, 0.85f)
            shapes.color = scratchColor
            shapes.triangle(
                rearX + perpX * 6f, rearY + perpY * 6f,
                rearX - perpX * 6f, rearY - perpY * 6f,
                rearX - fx * flameLen, rearY - fy * flameLen,
            )
            shapes.color = Color.WHITE
            shapes.triangle(
                rearX + perpX * 3f, rearY + perpY * 3f,
                rearX - perpX * 3f, rearY - perpY * 3f,
                rearX - fx * (flameLen * 0.55f), rearY - fy * (flameLen * 0.55f),
            )
        }

        // Gravity Whip slipstream boost halo
        if (ship.whipTrailTimer > 0f) {
            val wAlpha = (ship.whipTrailTimer / PhysicsAndGravitySystem.WHIP_TRAIL_SEC).coerceIn(0f, 1f)
            scratchColor.set(0.45f, 0.92f, 1.0f, wAlpha * 0.72f)
            shapes.color = scratchColor
            val vLen = sqrt(ship.vx * ship.vx + ship.vy * ship.vy).coerceAtLeast(1f)
            val vnx = ship.vx / vLen
            val vny = ship.vy / vLen
            shapes.rectLine(sx - vnx * 14f, sy - vny * 14f, sx - vnx * 54f, sy - vny * 54f, 5.5f * wAlpha)
        }

        // Colorblind-safe Faction Ring:
        // P1 = Electric Cyan solid circle; P2 = Solar Amber dashed ring + 4 diamond notches
        if (highContrastRings) {
            val ringR = (spec.hullRadius + 10f).coerceAtLeast(28f)
            if (ship.slot == 0) {
                scratchColor.set(GameUiPalette.ACCENT_P1.r, GameUiPalette.ACCENT_P1.g, GameUiPalette.ACCENT_P1.b, 0.78f)
                shapes.color = scratchColor
                GameUiPrimitives.drawRingArc(shapes, sx, sy, ringR, 0f, 360f, 2.3f, 28)
            } else {
                scratchColor.set(GameUiPalette.ACCENT_P2.r, GameUiPalette.ACCENT_P2.g, GameUiPalette.ACCENT_P2.b, 0.82f)
                shapes.color = scratchColor
                GameUiPrimitives.drawDashedCircle(shapes, sx, sy, ringR, 12, 2.5f, animTime * 15f)
                // 4 diamond notches at cardinal points for redundant shape identity
                for (k in 0 until 4) {
                    val a = (k * 90f) * ToroidalMath.DEG_TO_RAD
                    val nx = sx + cos(a.toDouble()).toFloat() * (ringR + 3f)
                    val ny = sy + sin(a.toDouble()).toFloat() * (ringR + 3f)
                    shapes.rect(nx - 2.6f, ny - 2.6f, 5.2f, 5.2f)
                }
            }
        }

        // Aegis Timed Energy Shield hexagonal barrier
        if (ship.isShieldActive()) {
            val sAlpha = (0.55f + 0.45f * (ship.shieldTimer / WeaponAndSpecialSystem.AEGIS_SHIELD_ACTIVE_SEC)).coerceIn(0.3f, 1f)
            scratchColor.set(0.22f, 0.90f, 1.0f, sAlpha * 0.24f)
            shapes.color = scratchColor
            shapes.circle(sx, sy, WeaponAndSpecialSystem.AEGIS_SHIELD_RADIUS, 6)
            scratchColor.set(0.45f, 0.96f, 1.0f, sAlpha)
            shapes.color = scratchColor
            drawHexagonOutline(shapes, sx, sy, WeaponAndSpecialSystem.AEGIS_SHIELD_RADIUS, 3.2f)
        }

        // Attached Leech Snare Pods orbiting the snared ship
        if (ship.snareCount > 0) {
            scratchColor.set(0.42f, 0.96f, 0.64f, 0.95f)
            shapes.color = scratchColor
            val orbitR = spec.hullRadius + 6f
            for (s in 0 until ship.snareCount) {
                val ang = (animTime * 90f + s * (360f / ship.snareCount)) * ToroidalMath.DEG_TO_RAD
                val px = sx + cos(ang.toDouble()).toFloat() * orbitR
                val py = sy + sin(ang.toDouble()).toFloat() * orbitR
                shapes.circle(px, py, 4.2f, 8)
            }
        }
    }

    private fun drawHexagonOutline(shapes: ShapeRenderer, cx: Float, cy: Float, radius: Float, thickness: Float) {
        val step = (PI / 3.0).toFloat()
        var px = cx + radius
        var py = cy
        for (i in 1..6) {
            val ang = step * i
            val nx = cx + cos(ang.toDouble()).toFloat() * radius
            val ny = cy + sin(ang.toDouble()).toFloat() * radius
            shapes.rectLine(px, py, nx, ny, thickness)
            px = nx
            py = ny
        }
    }

    private fun drawRotatedCentered(
        batch: SpriteBatch,
        tex: Texture,
        cx: Float,
        cy: Float,
        w: Float,
        h: Float,
        angleDeg: Float,
    ) {
        batch.draw(
            tex,
            cx - w * 0.5f,
            cy - h * 0.5f,
            w * 0.5f,
            h * 0.5f,
            w,
            h,
            1f,
            1f,
            angleDeg,
            0,
            0,
            tex.width,
            tex.height,
            false,
            false,
        )
    }

    companion object {
        private const val CULL_MARGIN = 120f
    }
}
