package com.happypuppy.orbitduel.ui

import com.happypuppy.orbitduel.sim.AiDifficulty
import com.happypuppy.orbitduel.sim.ShipCatalog
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Glyph-fit and layout unit tests parsing real `arcade_ui.fnt` glyph advances across all
 * Orbit Duel screens: verifies `<= 1.00f` crispness, enlarged Squad Draft controls, optical
 * vertical ink bounds, zero overlap, strict card/button containment, and `>= 48` touch targets.
 */
class OrbitUiTypographyAndLayoutTest {

    private val viewports = listOf(
        // Base 16:9 ExtendViewport, 18:9 landscape, 20:9 Pixel 10 landscape
        floatArrayOf(0f, 0f, 960f, 540f),
        floatArrayOf(-60f, 0f, 1080f, 540f),
        floatArrayOf(-120f, 0f, 1200f, 540f),
    )

    private val advances: Map<Char, Int> by lazy { loadFontAdvances() }

    private fun resolveAppDir(): File {
        val cwd = File(System.getProperty("user.dir") ?: ".")
        return if (File(cwd, "src/main/assets/fonts/arcade_ui.fnt").exists()) cwd else File(cwd, "app")
    }

    private fun loadFontAdvances(): Map<Char, Int> {
        val fnt = File(resolveAppDir(), "src/main/assets/fonts/arcade_ui.fnt")
        assertTrue("arcade_ui.fnt must exist at ${fnt.path}", fnt.exists())
        val map = HashMap<Char, Int>()
        fnt.readLines().filter { it.startsWith("char ") }.forEach { line ->
            val fields = line.split(Regex("\\s+")).mapNotNull { token ->
                val parts = token.split("=")
                if (parts.size == 2) parts[0] to parts[1] else null
            }.toMap()
            val id = fields["id"]?.toIntOrNull() ?: return@forEach
            val adv = fields["xadvance"]?.toIntOrNull() ?: return@forEach
            map[id.toChar()] = adv
        }
        return map
    }

    /**
     * Exact GlyphLayout width in world units: sum of glyph advances plus first/last overhang
     * (visible `arcade_ui.fnt` glyphs have xoffset=-2 and width=xadvance+4).
     */
    private fun textWidth(text: String, scale: Float): Float {
        val px = text.sumOf { ch ->
            advances[ch] ?: error("Glyph '$ch' missing from arcade_ui.fnt")
        } + 4
        return px * scale
    }

    private fun capHeight(scale: Float): Float = OrbitTypography.ARCADE_FONT_CAP_HEIGHT * scale

    private fun hasDescender(text: String): Boolean = text.any { it in "gjpqy,;" }

    private fun inkBoxCentered(text: String, centerX: Float, centerY: Float, scale: Float): HitRect {
        val w = textWidth(text, scale)
        val halfCap = capHeight(scale) * 0.5f
        val desc = if (hasDescender(text)) OrbitTypography.ARCADE_FONT_DESCENT * scale else 0f
        return HitRect(centerX - w * 0.5f, centerY - halfCap - desc, w, halfCap * 2f + desc)
    }

    private fun inkBoxLeft(text: String, leftX: Float, centerY: Float, scale: Float): HitRect {
        val w = textWidth(text, scale)
        val halfCap = capHeight(scale) * 0.5f
        val desc = if (hasDescender(text)) OrbitTypography.ARCADE_FONT_DESCENT * scale else 0f
        return HitRect(leftX, centerY - halfCap - desc, w, halfCap * 2f + desc)
    }

    private fun inkBoxRight(text: String, rightX: Float, centerY: Float, scale: Float): HitRect {
        val w = textWidth(text, scale)
        val halfCap = capHeight(scale) * 0.5f
        val desc = if (hasDescender(text)) OrbitTypography.ARCADE_FONT_DESCENT * scale else 0f
        return HitRect(rightX - w, centerY - halfCap - desc, w, halfCap * 2f + desc)
    }

    private fun overlaps(a: HitRect, b: HitRect, tol: Float = 0.01f): Boolean =
        a.x < b.right - tol && a.right > b.x + tol && a.y < b.top - tol && a.top > b.y + tol

    private fun inside(inner: HitRect, outer: HitRect, padX: Float = 0f, padY: Float = 0f): Boolean =
        inner.x >= outer.x + padX - 0.01f &&
            inner.y >= outer.y + padY - 0.01f &&
            inner.right <= outer.right - padX + 0.01f &&
            inner.top <= outer.top - padY + 0.01f

    private fun assertNoOverlaps(tag: String, boxes: List<Pair<String, HitRect>>) {
        for (i in boxes.indices) {
            for (j in i + 1 until boxes.size) {
                assertFalse(
                    "$tag: '${boxes[i].first}' ${boxes[i].second} overlaps '${boxes[j].first}' ${boxes[j].second}",
                    overlaps(boxes[i].second, boxes[j].second),
                )
            }
        }
    }

    private fun assertTouchTarget(tag: String, rect: HitRect) {
        assertTrue(
            "$tag touch target ${rect.w}x${rect.h} must be >= ${OrbitTypography.MIN_TOUCH_TARGET}",
            rect.w >= OrbitTypography.MIN_TOUCH_TARGET - 0.01f && rect.h >= OrbitTypography.MIN_TOUCH_TARGET - 0.01f,
        )
        val expanded = rect.expandedHitRect()
        assertTrue(
            "$tag expanded hit target ${expanded.w}x${expanded.h} must be >= ${OrbitUiLayout.MIN_HIT_TARGET_UNITS} (>= 48dp on Pixel 10)",
            expanded.w >= OrbitUiLayout.MIN_HIT_TARGET_UNITS - 0.01f &&
                expanded.h >= OrbitUiLayout.MIN_HIT_TARGET_UNITS - 0.01f,
        )
    }

    private fun assertExpandedHitNoOverlaps(tag: String, interactiveButtons: List<Pair<String, HitRect>>) {
        val expanded = interactiveButtons.map { (name, rect) -> name to rect.expandedHitRect() }
        assertNoOverlaps("$tag[expanded-hit]", expanded)
    }

    @Test
    fun typographyAndLayoutFileIsPureKotlinWithNoAndroidOrGdxImports() {
        val src = File(
            resolveAppDir(),
            "src/main/java/com/happypuppy/orbitduel/ui/OrbitUiTypographyAndLayout.kt",
        ).readText()
        assertFalse("Must have zero android.* imports", src.contains("import android."))
        assertFalse("Must have zero com.badlogic.gdx.* imports", src.contains("import com.badlogic.gdx."))
    }

    @Test
    fun allTypographyTokensStayCrispAtOrBelowOnePointZeroAndMeetDraftTargets() {
        assertTrue("ALL_TOKENS must be non-empty", OrbitTypography.ALL_TOKENS.isNotEmpty())
        for ((name, scale) in OrbitTypography.ALL_TOKENS) {
            assertTrue("$name scale $scale must be > 0f", scale > 0f)
            assertTrue(
                "$name scale $scale must be <= ${OrbitTypography.MAX_CRISP_SCALE} to prevent bitmap upscaling",
                scale <= OrbitTypography.MAX_CRISP_SCALE + 0.0001f,
            )
        }

        // Ticket #272 Squad Draft targets: card 820-860, slot/preset/RANDOM 0.48-0.50 (13.2-13.7 sp), pts 0.40-0.42
        assertTrue(OrbitUiLayout.DRAFT_CARD_W in 820f..860f)
        assertTrue(OrbitTypography.DRAFT_SLOT_LABEL in 0.48f..0.50f)
        assertTrue(OrbitTypography.DRAFT_PRESET_NAME in 0.48f..0.50f)
        assertTrue(OrbitTypography.DRAFT_PRESET_POINTS in 0.40f..0.42f)
        assertTrue(OrbitTypography.DRAFT_RANDOM_LABEL in 0.48f..0.50f)
        assertTrue(OrbitTypography.eqSp(OrbitTypography.DRAFT_SLOT_LABEL) >= 13.0f)
        assertTrue(OrbitTypography.eqSp(OrbitTypography.DRAFT_PRESET_NAME) >= 13.0f)
        assertTrue(OrbitTypography.eqSp(OrbitTypography.DRAFT_RANDOM_LABEL) >= 13.0f)

        // Ensure OrbitHudAndModals uses OrbitTypography tokens rather than upscaled raw literals.
        val modalsSrc = File(
            resolveAppDir(),
            "src/main/java/com/happypuppy/orbitduel/ui/OrbitHudAndModals.kt",
        ).readText()
        assertFalse("Splash title must not use 1.35f", modalsSrc.contains("1.35f"))
        assertFalse("Title headline must not use 1.32f", modalsSrc.contains("1.32f"))
        assertFalse("Match over headline must not use 1.15f", modalsSrc.contains("1.15f"))
    }

    @Test
    fun squadDraftButtonsAndLabelsFitWidenedCardWithZeroOverlapAndAccessibleTargets() {
        val card = HitRect()
        val back = HitRect()
        val launch = HitRect()
        val slots = Array(3) { HitRect() }
        val presets = Array(5) { HitRect() }
        val budgetBar = HitRect()
        val shipCells = Array(6) { HitRect() }

        for (vp in viewports) {
            val (lx, by, ww, wh) = vp
            val screen = HitRect(lx, by, ww, wh)
            val tag = "SquadDraft(${ww.toInt()}x${wh.toInt()})"
            OrbitUiLayout.layoutSquadDraft(lx, by, ww, wh, card, back, launch, slots, presets, budgetBar, shipCells)

            assertTrue("$tag card $card must sit inside viewport $screen", inside(card, screen, 12f, 12f))
            assertTouchTarget("$tag back", back)
            assertTouchTarget("$tag launch", launch)
            slots.forEachIndexed { i, r -> assertTouchTarget("$tag slot[$i]", r) }
            presets.forEachIndexed { i, r -> assertTouchTarget("$tag preset[$i]", r) }
            shipCells.forEachIndexed { i, r -> assertTouchTarget("$tag shipCell[$i]", r) }

            val topAndMidElements = mutableListOf<Pair<String, HitRect>>(
                "back" to back,
                "launch" to launch,
                "budgetBar" to budgetBar,
            )
            slots.forEachIndexed { i, r -> topAndMidElements += "slot[$i]" to r }
            presets.forEachIndexed { i, r -> topAndMidElements += "preset[$i]" to r }
            shipCells.forEachIndexed { i, r -> topAndMidElements += "shipCell[$i]" to r }

            for ((name, rect) in topAndMidElements) {
                assertTrue("$tag $name $rect must be inside card $card", inside(rect, card, 10f, 10f))
            }

            // Worst-case LAUNCH label
            val launchInk = inkBoxCentered("LAUNCH", launch.centerX, launch.centerY, OrbitTypography.COMPACT_CTA)
            assertTrue("$tag LAUNCH fits button", inside(launchInk, launch, 6f, 6f))

            // Every ship spec inside every slot button
            for (i in 0 until 3) {
                for (spec in ShipCatalog.ALL_SHIPS) {
                    val lbl = "${i + 1}: ${spec.shortName} (${spec.pointCost})"
                    val ink = inkBoxCentered(lbl, slots[i].centerX, slots[i].centerY, OrbitTypography.DRAFT_SLOT_LABEL)
                    assertTrue("$tag '$lbl' $ink fits slot ${slots[i]}", inside(ink, slots[i], 6f, 6f))
                }
            }

            // Every preset two-line button (name + pts)
            for (i in 0 until 4) {
                val pr = ShipCatalog.SQUAD_PRESETS[i]
                val r = presets[i]
                val nameInk = inkBoxCentered(
                    pr.name.uppercase(),
                    r.centerX,
                    r.centerY + OrbitUiLayout.DRAFT_PRESET_LINE_OFFSET,
                    OrbitTypography.DRAFT_PRESET_NAME,
                )
                val ptsInk = inkBoxCentered(
                    "${pr.totalPoints} PTS",
                    r.centerX,
                    r.centerY - OrbitUiLayout.DRAFT_PRESET_LINE_OFFSET,
                    OrbitTypography.DRAFT_PRESET_POINTS,
                )
                assertTrue("$tag preset '${pr.name}' $nameInk fits button $r", inside(nameInk, r, 4f, 4f))
                assertTrue("$tag preset pts $ptsInk fits button $r", inside(ptsInk, r, 4f, 4f))
                assertTrue(
                    "$tag preset '${pr.name}' name bottom (${nameInk.y}) clears pts top (${ptsInk.top})",
                    nameInk.y >= ptsInk.top + 4f,
                )
            }

            // RANDOM 3V3 button (dice icon 18u + 6u gap + label)
            val rndInk = inkBoxCentered("RANDOM 3V3", presets[4].centerX, presets[4].centerY, OrbitTypography.DRAFT_RANDOM_LABEL)
            assertTrue("$tag RANDOM 3V3 $rndInk + icon fits button ${presets[4]}", rndInk.w + 24f <= presets[4].w - 8f)

            // Worst-case over-budget label clears budget bar and stays inside card
            val budgetInk = inkBoxRight(
                "BUDGET: 78 / ${ShipCatalog.SQUAD_BUDGET} PTS",
                card.right - OrbitUiLayout.DRAFT_CARD_PAD,
                budgetBar.centerY,
                OrbitTypography.DRAFT_BUDGET_LABEL,
            )
            assertTrue("$tag budget label $budgetInk fits inside card", inside(budgetInk, card, 10f, 10f))
            topAndMidElements += "budgetLabel" to budgetInk

            assertNoOverlaps(tag, topAndMidElements)
            assertExpandedHitNoOverlaps(
                tag,
                buildList {
                    add("back" to back)
                    add("launch" to launch)
                    slots.forEachIndexed { i, r -> add("slot[$i]" to r) }
                    presets.forEachIndexed { i, r -> add("preset[$i]" to r) }
                    shipCells.forEachIndexed { i, r -> add("shipCell[$i]" to r) }
                },
            )
            verifyShipGridCardText(tag, shipCells)
        }
    }

    @Test
    fun splashTitleQuickSelectAndGauntletScreensFitWithoutOverlap() {
        val card = HitRect()
        val btn1 = HitRect()
        val btn2 = HitRect()
        val btn3 = HitRect()
        val btn4 = HitRect()
        val btn5 = HitRect()
        val back = HitRect()
        val pick = HitRect()
        val dice = HitRect()
        val ai = HitRect()
        val primary = HitRect()
        val shipCells = Array(6) { HitRect() }

        for (vp in viewports) {
            val (lx, by, ww, wh) = vp
            val screen = HitRect(lx, by, ww, wh)
            val cx = lx + ww * 0.5f
            val cy = by + wh * 0.5f
            val vpTag = "${ww.toInt()}x${wh.toInt()}"

            // 1. Splash screen
            val splashBoxes = listOf(
                "logo" to HitRect(cx - 58f, cy + 16f, 116f, 116f),
                "presents" to inkBoxCentered("HAPPY PUPPY APPS PRESENTS", cx, cy - 10f, OrbitTypography.SPLASH_PRESENTS),
                "title" to inkBoxCentered("ORBIT DUEL", cx, cy - 52f, OrbitTypography.SPLASH_TITLE),
                "progressBar" to HitRect(cx - 110f, cy - 118f, 220f, 8f),
                "skip" to inkBoxCentered("TAP TO SKIP", cx, cy - 144f, OrbitTypography.SPLASH_SKIP),
            )
            splashBoxes.forEach { (n, b) -> assertTrue("Splash($vpTag) $n inside viewport", inside(b, screen, 16f, 16f)) }
            assertNoOverlaps("Splash($vpTag)", splashBoxes)

            // 2. Title screen
            OrbitUiLayout.layoutTitleScreen(lx, by, ww, wh, card, btn1, btn2, btn3, btn4, btn5)
            assertTrue("Title($vpTag) card inside viewport", inside(card, screen, 12f, 12f))
            listOf(btn1, btn2, btn3, btn4, btn5).forEachIndexed { i, b ->
                assertTouchTarget("Title($vpTag) btn${i + 1}", b)
                assertTrue("Title($vpTag) btn${i + 1} inside card", inside(b, card, 12f, 12f))
            }
            val titleBoxes = listOf(
                "headline" to inkBoxCentered("ORBIT DUEL", cx, card.y + OrbitUiLayout.TITLE_HEADLINE_Y, OrbitTypography.TITLE_HEADLINE),
                "subtitle" to inkBoxCentered("16-BIT GRAVITY-WELL ARENA COMBAT", cx, card.y + OrbitUiLayout.TITLE_SUBTITLE_Y, OrbitTypography.BODY_PRIMARY),
                "btn1" to btn1,
                "btn2" to btn2,
                "btn3" to btn3,
                "btn4" to btn4,
                "btn5" to btn5,
                "stats" to inkBoxCentered("DUELS 99W-99L  |  SQUADS 99W  |  STARS 6/6", cx, card.y + OrbitUiLayout.TITLE_STATS_Y, OrbitTypography.BODY_COMPACT),
            )
            titleBoxes.forEach { (n, b) -> assertTrue("Title($vpTag) $n inside card", inside(b, card, 8f, 8f)) }
            assertNoOverlaps("Title($vpTag)", titleBoxes)
            assertExpandedHitNoOverlaps(
                "Title($vpTag)",
                listOf("btn1" to btn1, "btn2" to btn2, "btn3" to btn3, "btn4" to btn4, "btn5" to btn5),
            )
            assertTrue(inside(inkBoxCentered("QUICK DUEL (1V1)", btn1.centerX, btn1.centerY, OrbitTypography.TITLE_PRIMARY_CTA), btn1, 8f, 6f))
            assertTrue(inside(inkBoxCentered("SQUAD CLASH (3V3)", btn2.centerX, btn2.centerY, OrbitTypography.TITLE_SECONDARY_CTA), btn2, 8f, 6f))
            assertTrue(inside(inkBoxCentered("ARCADE GAUNTLET", btn3.centerX, btn3.centerY, OrbitTypography.TITLE_SECONDARY_CTA), btn3, 8f, 6f))
            assertTrue(inside(inkBoxCentered("HOW TO PLAY", btn4.centerX, btn4.centerY, OrbitTypography.COMPACT_CTA), btn4, 6f, 6f))
            assertTrue(inside(inkBoxCentered("SETTINGS", btn5.centerX, btn5.centerY, OrbitTypography.COMPACT_CTA), btn5, 6f, 6f))

            // 3. Quick Select
            OrbitUiLayout.layoutQuickSelect(lx, by, ww, wh, card, back, pick, dice, ai, primary, shipCells)
            assertTrue("QuickSelect($vpTag) card inside viewport", inside(card, screen, 12f, 12f))
            val quickHeader = inkBoxCentered("QUICK DUEL:  P1 VANGUARD   VS   CPU VANGUARD", cx, card.y + card.h - 86f, OrbitTypography.COMPACT_CTA)
            val quickElements = mutableListOf(
                "back" to back,
                "pick" to pick,
                "dice" to dice,
                "ai" to ai,
                "fight" to primary,
                "header" to quickHeader,
            )
            shipCells.forEachIndexed { i, r -> quickElements += "ship[$i]" to r }
            quickElements.filter { it.first != "header" }.forEach { (n, r) -> assertTouchTarget("QuickSelect($vpTag) $n", r) }
            quickElements.forEach { (n, r) -> assertTrue("QuickSelect($vpTag) $n inside card", inside(r, card, 10f, 10f)) }
            assertNoOverlaps("QuickSelect($vpTag)", quickElements)
            assertExpandedHitNoOverlaps("QuickSelect($vpTag)", quickElements.filter { it.first != "header" })
            assertTrue(inside(inkBoxCentered("PICK: CPU (P2)", pick.centerX, pick.centerY, OrbitTypography.QUICK_PICK_BTN), pick, 6f, 6f))
            for (d in AiDifficulty.entries) {
                assertTrue(inside(inkBoxCentered("AI: ${d.name}", ai.centerX, ai.centerY, OrbitTypography.SECONDARY_BTN), ai, 6f, 6f))
            }
            assertTrue(inside(inkBoxCentered("FIGHT!", primary.centerX, primary.centerY, OrbitTypography.ACTION_CTA), primary, 6f, 6f))
            verifyShipGridCardText("QuickSelect($vpTag)", shipCells)

            // 4. Gauntlet Select
            OrbitUiLayout.layoutGauntletSelect(lx, by, ww, wh, card, back, primary, shipCells)
            assertTrue("Gauntlet($vpTag) card inside viewport", inside(card, screen, 12f, 12f))
            val gTitle = inkBoxCentered("ARCADE GAUNTLET (6 BOUTS)", card.x + 303f, card.y + card.h - 36f, OrbitTypography.GAUNTLET_TITLE)
            val gSub = inkBoxCentered("CADET -> VETERAN -> ACE   |   BEST CLEAR: 99:59   |   STREAK: 99", cx, card.y + card.h - 86f, OrbitTypography.BODY_COMPACT)
            val gElements = mutableListOf("back" to back, "start" to primary, "title" to gTitle, "sub" to gSub)
            shipCells.forEachIndexed { i, r -> gElements += "ship[$i]" to r }
            listOf(back, primary).forEach { assertTouchTarget("Gauntlet($vpTag)", it) }
            gElements.forEach { (n, r) -> assertTrue("Gauntlet($vpTag) $n inside card", inside(r, card, 10f, 10f)) }
            assertNoOverlaps("Gauntlet($vpTag)", gElements)
            assertExpandedHitNoOverlaps("Gauntlet($vpTag)", gElements.filter { it.first != "title" && it.first != "sub" })
            assertTrue(inside(inkBoxCentered("START", primary.centerX, primary.centerY, OrbitTypography.ACTION_CTA), primary, 6f, 6f))
        }
    }

    @Test
    fun hudWarpPauseDeployMatchOverHowToPlaySettingsResetAndAboutFitWithoutOverlap() {
        val card = HitRect()
        val btn1 = HitRect()
        val btn2 = HitRect()
        val btn3 = HitRect()
        val btn4 = HitRect()
        val back = HitRect()
        val trustPill = HitRect()
        val pauseBtn = HitRect()
        val clockPill = HitRect()
        val p1Bar = HitRect()
        val p2Bar = HitRect()
        val banner = HitRect()
        val deploySlots = Array(3) { HitRect() }
        val settingBtns = Array(9) { HitRect() }

        for (vp in viewports) {
            val (lx, by, ww, wh) = vp
            val screen = HitRect(lx, by, ww, wh)
            val cx = lx + ww * 0.5f
            val vpTag = "${ww.toInt()}x${wh.toInt()}"

            // 1. Top HUD Bar
            OrbitUiLayout.layoutTopHudBar(lx, by, ww, wh, pauseBtn, clockPill, p1Bar, p2Bar)
            val barY = by + wh - OrbitUiLayout.HUD_BAR_HEIGHT
            assertTouchTarget("HUD($vpTag) pause", pauseBtn)
            assertTrue("HUD($vpTag) pause inside screen", inside(pauseBtn, screen))
            val p1NameInk = inkBoxLeft("VANGUARD [S5]", p1Bar.x, barY + 40f, OrbitTypography.HUD_SHIP_NAME)
            val p1CrewInk = inkBoxRight("38/38", p1Bar.right, barY + 40f, OrbitTypography.HUD_CREW_AND_BOUT)
            val p2NameInk = inkBoxRight("[S5] VANGUARD", p2Bar.right, barY + 40f, OrbitTypography.HUD_SHIP_NAME)
            val p2CrewInk = inkBoxLeft("38/38", p2Bar.x, barY + 40f, OrbitTypography.HUD_CREW_AND_BOUT)
            val boutInk = inkBoxLeft("BOUT 6/6", p1Bar.right + 10f, barY + 26f, OrbitTypography.HUD_CREW_AND_BOUT)
            val clockInk = inkBoxCentered("99:59", cx, barY + 33f, OrbitTypography.HUD_CLOCK)
            val statusInk = inkBoxCentered("GRAVITY SURGE", cx, barY + 15f, OrbitTypography.HUD_STATUS)
            assertTrue("HUD($vpTag) clock inside pill", inside(clockInk, clockPill, 4f, 1.5f))
            assertTrue("HUD($vpTag) status inside pill", inside(statusInk, clockPill, 4f, 1.5f))
            assertNoOverlaps(
                "HUD($vpTag)",
                listOf(
                    "p1Bar" to p1Bar,
                    "p2Bar" to p2Bar,
                    "p1Name" to p1NameInk,
                    "p1Crew" to p1CrewInk,
                    "p2Name" to p2NameInk,
                    "p2Crew" to p2CrewInk,
                    "bout" to boutInk,
                    "clockPill" to clockPill,
                    "pause" to pauseBtn,
                ),
            )
            assertNoOverlaps("HUD-pill($vpTag)", listOf("clock" to clockInk, "status" to statusInk))

            // 2. Warp Banner
            OrbitUiLayout.layoutWarpBanner(lx, by, ww, wh, banner)
            val vsInk = inkBoxCentered("VANGUARD  VS  VANGUARD", banner.centerX, banner.centerY + 10f, OrbitTypography.WARP_VS)
            val warpSubInk = inkBoxCentered("WARP-IN ENGAGED", banner.centerX, banner.centerY - 14f, OrbitTypography.WARP_SUBTITLE)
            assertTrue("WarpBanner($vpTag) vs fits", inside(vsInk, banner, 12f, 6f))
            assertTrue("WarpBanner($vpTag) subtitle fits", inside(warpSubInk, banner, 12f, 6f))
            assertNoOverlaps("WarpBanner($vpTag)", listOf("vs" to vsInk, "sub" to warpSubInk))

            // 3. Ship Deploy Modal
            OrbitUiLayout.layoutShipDeploy(lx, by, ww, wh, card, deploySlots)
            assertTrue("ShipDeploy($vpTag) card inside screen", inside(card, screen, 12f, 12f))
            val deployBoxes = mutableListOf(
                "title" to inkBoxCentered("DEPLOY NEXT SHIP", cx, card.y + card.h - 32f, OrbitTypography.MODAL_TITLE),
                "enemy" to inkBoxCentered("CPU REMAINING: VANGUARD CRUISER (38 CREW)", cx, card.y + card.h - 62f, OrbitTypography.BODY_SECONDARY),
            )
            deploySlots.forEachIndexed { i, r ->
                assertTouchTarget("ShipDeploy($vpTag) slot[$i]", r)
                assertTrue(inside(r, card, 10f, 10f))
                val nameInk = inkBoxCentered("VANGUARD", r.centerX, r.y + 46f, OrbitTypography.SETTINGS_ACTION_CTA)
                val actInk = inkBoxCentered("DEPLOY", r.centerX, r.y + 22f, OrbitTypography.BODY_COMPACT)
                assertTrue(inside(nameInk, r, 6f, 6f))
                assertTrue(inside(actInk, r, 6f, 6f))
                assertNoOverlaps("ShipDeploy-slot($vpTag)", listOf("name" to nameInk, "act" to actInk))
                deployBoxes += "slot[$i]" to r
            }
            assertNoOverlaps("ShipDeploy($vpTag)", deployBoxes)

            // 4. Pause Modal
            OrbitUiLayout.layoutPauseModal(lx, by, ww, wh, card, btn1, btn2, btn3, btn4)
            assertTrue("Pause($vpTag) card inside screen", inside(card, screen, 12f, 12f))
            listOf(btn1, btn2, btn3, btn4).forEach { assertTouchTarget("Pause($vpTag)", it) }
            assertNoOverlaps(
                "Pause($vpTag)",
                listOf(
                    "title" to inkBoxCentered("PAUSED", cx, card.y + OrbitUiLayout.PAUSE_TITLE_Y, OrbitTypography.PAUSE_TITLE),
                    "btn1" to btn1, "btn2" to btn2, "btn3" to btn3, "btn4" to btn4,
                ),
            )
            assertExpandedHitNoOverlaps("Pause($vpTag)", listOf("btn1" to btn1, "btn2" to btn2, "btn3" to btn3, "btn4" to btn4))
            assertTrue(inside(inkBoxCentered("RESUME", btn1.centerX, btn1.centerY, OrbitTypography.MODAL_PRIMARY_CTA), btn1, 8f, 6f))
            assertTrue(inside(inkBoxCentered("RESTART MATCH", btn2.centerX, btn2.centerY, OrbitTypography.ACTION_CTA), btn2, 8f, 6f))

            // 5. Match Over Modal (Quick Duel + Gauntlet)
            for (isQuick in listOf(true, false)) {
                OrbitUiLayout.layoutMatchOverModal(lx, by, ww, wh, isQuick, card, btn1, btn2, btn3)
                assertTrue("MatchOver($vpTag) card inside screen", inside(card, screen, 12f, 12f))
                assertTouchTarget("MatchOver($vpTag) btn1", btn1)
                assertTouchTarget("MatchOver($vpTag) btn3", btn3)
                if (isQuick) assertTouchTarget("MatchOver($vpTag) btn2", btn2)
                val summary = if (isQuick) "ROUND TIME 99:59  |  WINS: 999" else "GAUNTLET CLEARED! GOLD STAR UNLOCKED"
                val boxes = mutableListOf(
                    "headline" to inkBoxCentered("VICTORY!", cx, card.y + OrbitUiLayout.MATCH_OVER_HEADLINE_Y, OrbitTypography.MATCH_OVER_HEADLINE),
                    "summary" to inkBoxCentered(summary, cx, card.y + OrbitUiLayout.MATCH_OVER_SUMMARY_Y, OrbitTypography.BODY_SECONDARY),
                    "difficulty" to inkBoxCentered("DIFFICULTY: VETERAN", cx, card.y + OrbitUiLayout.MATCH_OVER_DIFF_Y, OrbitTypography.CAPTION),
                    "btn1" to btn1,
                    "btn3" to btn3,
                )
                if (isQuick) boxes += "btn2" to btn2
                boxes.forEach { (n, b) -> assertTrue("MatchOver($vpTag) $n inside card", inside(b, card, 8f, 8f)) }
                assertNoOverlaps("MatchOver($vpTag, quick=$isQuick)", boxes)
                assertExpandedHitNoOverlaps(
                    "MatchOver($vpTag, quick=$isQuick)",
                    if (isQuick) listOf("btn1" to btn1, "btn2" to btn2, "btn3" to btn3) else listOf("btn1" to btn1, "btn3" to btn3),
                )
            }

            // 6. How-To-Play Modal
            val htpClose = HitRect()
            OrbitUiLayout.layoutHowToPlayModal(lx, by, ww, wh, card, back, htpClose)
            assertTrue("HowToPlay($vpTag) card inside screen", inside(card, screen, 12f, 12f))
            assertTouchTarget("HowToPlay($vpTag) back", back)
            assertTouchTarget("HowToPlay($vpTag) headerClose", htpClose)
            val htpTitleInk = inkBoxCentered("HOW TO PLAY ORBIT DUEL", cx, card.y + 394f, OrbitTypography.MODAL_TITLE)
            assertTrue("HowToPlay($vpTag) title clears headerClose", htpTitleInk.right <= htpClose.x - 12f)
            val htpLines = listOf(
                "1. CONTROLS: Tilt left stick to steer & thrust. Release to drift.",
                "   Tap Crosshair (Cyan) for Primary, Starburst (Amber) for Special.",
                "   Switch to Classic Buttons anytime in Settings.",
                "2. GRAVITY WHIP: Skim the central planet's dashed orbital ring",
                "   and release thrust to slingshot past your engine speed cap!",
                "   Avoid slamming the planet core (-2 Crew; blocked by Aegis Shield).",
                "3. SHARED ENERGY & CREW: Every shot drains energy that recharges",
                "   continuously. Reduce enemy Crew to 0 to win the round.",
                "4. ANTI-STALL SURGE: At 90s Gravity Surge pulls ships inward and",
                "   boosts regen (+35%). At 135s Overload adds +50% weapon damage.",
            )
            val htpBoxes = mutableListOf<Pair<String, HitRect>>(
                "title" to htpTitleInk,
                "headerClose" to htpClose,
                "back" to back,
            )
            var ly = card.y + 344f
            htpLines.forEachIndexed { idx, line ->
                val ink = inkBoxLeft(line, card.x + 26f, ly, OrbitTypography.BODY_COMPACT)
                assertTrue("HowToPlay($vpTag) line[$idx] fits card", inside(ink, card, 12f, 12f))
                htpBoxes += "line[$idx]" to ink
                ly -= 26f
            }
            assertNoOverlaps("HowToPlay($vpTag)", htpBoxes)

            // 7. Settings Modal
            OrbitUiLayout.layoutSettingsModal(lx, by, ww, wh, card, back, settingBtns)
            assertTrue("Settings($vpTag) card inside screen", inside(card, screen, 12f, 12f))
            assertTouchTarget("Settings($vpTag) done", back)
            val leftColX = settingBtns[0].x
            val rightColX = settingBtns[3].x
            val settingsBoxes = mutableListOf<Pair<String, HitRect>>(
                "title" to inkBoxLeft("SETTINGS", card.x + 22f, card.y + card.h - 34f, OrbitTypography.SETTINGS_TITLE),
                "done" to back,
                "hdr1" to inkBoxLeft("AUDIO & FEEDBACK", leftColX, card.y + OrbitUiLayout.SETTINGS_HDR_TOP_Y, OrbitTypography.CAPTION),
                "hdr2" to inkBoxLeft("CONTROLS & GAMEPLAY", rightColX, card.y + OrbitUiLayout.SETTINGS_HDR_TOP_Y, OrbitTypography.CAPTION),
                "hdr3" to inkBoxLeft("ACCESSIBILITY", rightColX, card.y + OrbitUiLayout.SETTINGS_HDR_A11Y_Y, OrbitTypography.CAPTION),
                "hdr4" to inkBoxLeft("DATA & ABOUT", leftColX, card.y + OrbitUiLayout.SETTINGS_HDR_DATA_Y, OrbitTypography.CAPTION),
            )
            settingBtns.forEachIndexed { i, r ->
                assertTouchTarget("Settings($vpTag) btn[$i]", r)
                assertTrue("Settings($vpTag) btn[$i] inside card", inside(r, card, 10f, 10f))
                settingsBoxes += "btn[$i]" to r
            }
            assertNoOverlaps("Settings($vpTag)", settingsBoxes)
            assertExpandedHitNoOverlaps(
                "Settings($vpTag)",
                buildList {
                    add("done" to back)
                    settingBtns.forEachIndexed { i, r -> add("btn[$i]" to r) }
                },
            )

            val rowPairs = listOf(
                Triple(settingBtns[0], "Sound Effects", "OFF"),
                Triple(settingBtns[1], "Music", "OFF"),
                Triple(settingBtns[2], "Haptics", "OFF"),
                Triple(settingBtns[3], "Controls", "TWIN-THUMB"),
                Triple(settingBtns[4], "Default AI", "VETERAN"),
                Triple(settingBtns[5], "Reduced Motion", "OFF"),
                Triple(settingBtns[6], "Faction Rings", "OFF"),
            )
            for ((idx, triple) in rowPairs.withIndex()) {
                val (rect, lbl, value) = triple
                val leftInset = if (idx in 0..2) OrbitUiLayout.SETTINGS_ICON_TEXT_LEFT else 14f
                val lInk = inkBoxLeft(lbl, rect.x + leftInset, rect.centerY, OrbitTypography.BODY_PRIMARY)
                val vInk = inkBoxRight(value, rect.right - 14f, rect.centerY, OrbitTypography.BODY_SECONDARY)
                assertTrue("Settings($vpTag) '$lbl' fits row", inside(lInk, rect, 10f, 6f))
                assertTrue("Settings($vpTag) '$value' fits row", inside(vInk, rect, 10f, 6f))
                assertTrue("Settings($vpTag) '$lbl' clears '$value'", lInk.right <= vInk.x - 10f)
            }

            // 8. Reset Confirm Modal
            OrbitUiLayout.layoutResetConfirmModal(lx, by, ww, wh, card, btn1, btn2)
            assertTrue("ResetConfirm($vpTag) card inside screen", inside(card, screen, 12f, 12f))
            assertTouchTarget("ResetConfirm($vpTag) cancel", btn1)
            assertTouchTarget("ResetConfirm($vpTag) confirm", btn2)
            assertNoOverlaps(
                "ResetConfirm($vpTag)",
                listOf(
                    "title" to inkBoxCentered("RESET ALL RECORDS?", cx, card.y + 184f, OrbitTypography.RESET_TITLE),
                    "body" to inkBoxCentered("Clears wins, Gauntlet times & Gold Stars.", cx, card.y + 132f, OrbitTypography.BODY_SECONDARY),
                    "cancel" to btn1,
                    "confirm" to btn2,
                ),
            )

            // 9. About Modal
            val aboutCloseX = HitRect()
            OrbitUiLayout.layoutAboutModal(lx, by, ww, wh, card, trustPill, btn1, btn2, btn3, aboutCloseX)
            assertTrue("About($vpTag) card inside screen", inside(card, screen, 12f, 12f))
            assertTouchTarget("About($vpTag) headerClose", aboutCloseX)
            listOf(btn1, btn2, btn3).forEachIndexed { i, b -> assertTouchTarget("About($vpTag) btn${i + 1}", b) }
            val trustInk = inkBoxCentered("Offline - Ad-free - No data collected", trustPill.centerX, trustPill.centerY, OrbitTypography.CAPTION)
            assertTrue("About($vpTag) trust text fits pill without shrinking", inside(trustInk, trustPill, 12f, 4f))
            assertTrue(inside(inkBoxCentered("PRIVACY POLICY", btn1.centerX, btn1.centerY, OrbitTypography.SECONDARY_BTN), btn1, 6f, 6f))
            assertTrue(inside(inkBoxCentered("RATE ON PLAY", btn2.centerX, btn2.centerY, OrbitTypography.SECONDARY_BTN), btn2, 6f, 6f))
            assertTrue(inside(inkBoxCentered("CLOSE", btn3.centerX, btn3.centerY, OrbitTypography.ABOUT_CLOSE_CTA), btn3, 8f, 6f))
            val aboutBoxes = listOf(
                "logo" to HitRect(cx - 34f, card.y + 362f, 68f, 68f),
                "headerClose" to aboutCloseX,
                "title" to inkBoxCentered("ORBIT DUEL", cx, card.y + 330f, OrbitTypography.ABOUT_TITLE),
                "version" to inkBoxCentered("VERSION 10.10.10 (1000)", cx, card.y + 296f, OrbitTypography.BODY_PRIMARY),
                "tagline" to inkBoxCentered("16-Bit Asymmetric Gravity-Well Arena Combat", cx, card.y + 264f, OrbitTypography.BODY_COMPACT),
                "trustPill" to trustPill,
                "license" to inkBoxCentered("Happy Puppy Apps  |  MIT License", cx, card.y + 172f, OrbitTypography.CAPTION),
                "privacy" to btn1,
                "rate" to btn2,
                "close" to btn3,
            )
            aboutBoxes.forEach { (n, b) -> assertTrue("About($vpTag) $n inside card", inside(b, card, 12f, 12f)) }
            assertNoOverlaps("About($vpTag)", aboutBoxes)
            assertExpandedHitNoOverlaps(
                "About($vpTag)",
                listOf("headerClose" to aboutCloseX, "privacy" to btn1, "rate" to btn2, "close" to btn3),
            )
        }
    }

    @Test
    fun topHudBarRespectsDisplayCutoutAndGestureSafeAreaInsets() {
        val pauseBtn = HitRect()
        val clockPill = HitRect()
        val p1Bar = HitRect()
        val p2Bar = HitRect()
        val insetCases = listOf(
            // (leftX, bottomY, worldW, worldH, safeLeft, safeRight, safeTop)
            floatArrayOf(-120f, 0f, 1200f, 540f, 64f, 36f, 0f),
            floatArrayOf(-120f, 0f, 1200f, 540f, 36f, 64f, 0f),
            floatArrayOf(0f, 0f, 960f, 540f, 52f, 52f, 12f),
        )
        for (c in insetCases) {
            val lx = c[0]
            val by = c[1]
            val ww = c[2]
            val wh = c[3]
            val sl = c[4]
            val sr = c[5]
            val st = c[6]
            OrbitUiLayout.layoutTopHudBar(lx, by, ww, wh, pauseBtn, clockPill, p1Bar, p2Bar, sl, sr, st)
            val safeMinX = lx + sl
            val safeMaxX = lx + ww - sr
            val safeMaxY = by + wh - st

            assertTrue("p1Bar left (${p1Bar.x}) must clear safeLeft ($safeMinX)", p1Bar.x >= safeMinX + 8f)
            assertTrue("pauseBtn right (${pauseBtn.right}) must clear safeRight ($safeMaxX)", pauseBtn.right <= safeMaxX)
            assertTrue("pauseBtn top (${pauseBtn.top}) must clear safeTop ($safeMaxY)", pauseBtn.top <= safeMaxY)
            assertNoOverlaps(
                "HUD-safe(${ww.toInt()}, sl=${sl.toInt()}, sr=${sr.toInt()})",
                listOf("p1Bar" to p1Bar, "clockPill" to clockPill, "p2Bar" to p2Bar, "pause" to pauseBtn),
            )
        }

        // Verify pixel-to-world inset conversion scales proportionally and clamps extreme values
        val converted = SafeAreaInsets.fromPixelInsets(
            leftPx = 128,
            rightPx = 72,
            topPx = 0,
            bottomPx = 64,
            screenW = 2400,
            screenH = 1080,
            worldW = 1200f,
            worldH = 540f,
        )
        assertTrue("Expected ~64u left inset, got ${converted.left}", converted.left in 63.9f..64.1f)
        assertTrue("Expected ~36u right inset, got ${converted.right}", converted.right in 35.9f..36.1f)
        assertTrue("Expected ~32u bottom inset, got ${converted.bottom}", converted.bottom in 31.9f..32.1f)
    }

    private fun verifyShipGridCardText(tag: String, shipCells: Array<HitRect>) {
        for (i in 0 until 6) {
            val spec = ShipCatalog.ALL_SHIPS[i]
            val r = shipCells[i]
            val nameInk = inkBoxLeft("${spec.shortName} *", r.x + 10f, r.y + r.h - 18f, OrbitTypography.SHIP_CARD_NAME)
            val costInk = inkBoxRight("${spec.pointCost}P", r.right - 28f, r.y + r.h - 18f, OrbitTypography.SHIP_CARD_COST)
            val priInk = inkBoxLeft("P: ${spec.primaryName}", r.x + 10f, r.y + 42f, OrbitTypography.SHIP_CARD_WEAPON)
            val spcInk = inkBoxLeft("S: ${spec.specialName}", r.x + 10f, r.y + 20f, OrbitTypography.SHIP_CARD_WEAPON)

            assertTrue("$tag ship[${spec.shortName}] name fits", inside(nameInk, r, 6f, 4f))
            assertTrue("$tag ship[${spec.shortName}] cost fits", inside(costInk, r, 6f, 4f))
            assertTrue("$tag ship[${spec.shortName}] primary fits", inside(priInk, r, 6f, 4f))
            assertTrue("$tag ship[${spec.shortName}] special fits", inside(spcInk, r, 6f, 4f))
            assertNoOverlaps(
                "$tag ship[${spec.shortName}]",
                listOf("name" to nameInk, "cost" to costInk, "primary" to priInk, "special" to spcInk),
            )
        }
    }
}
