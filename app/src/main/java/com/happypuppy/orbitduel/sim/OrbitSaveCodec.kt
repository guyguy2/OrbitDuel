package com.happypuppy.orbitduel.sim

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Corruption-safe key/value persistence codec and pure-Kotlin WCAG contrast
 * checker for Orbit Duel's Option A dark-first palette.
 * Zero android.* or com.badlogic.gdx.* imports.
 */
object OrbitSaveCodec {
    const val KEY_DUEL_WINS = "duelWins"
    const val KEY_DUEL_LOSSES = "duelLosses"
    const val KEY_SQUAD_WINS = "squadWins"
    const val KEY_SQUAD_LOSSES = "squadLosses"
    const val KEY_BEST_GAUNTLET_TIME_MS = "bestGauntletTimeMs"
    const val KEY_BEST_GAUNTLET_STREAK = "bestGauntletStreak"
    const val KEY_CURRENT_GAUNTLET_STREAK = "currentGauntletStreak"
    const val KEY_GAUNTLET_CLEARED_MASK = "gauntletClearedMask"

    const val KEY_SELECTED_DIFFICULTY = "selectedDifficulty"
    const val KEY_CONTROL_SCHEME = "controlScheme"
    const val KEY_SAVED_SQUAD_SLOTS = "savedSquadSlots"
    const val KEY_SOUND_ENABLED = "soundEnabled"
    const val KEY_MUSIC_ENABLED = "musicEnabled"
    const val KEY_HAPTICS_ENABLED = "hapticsEnabled"
    const val KEY_REDUCED_MOTION = "reducedMotion"
    const val KEY_HIGH_CONTRAST_RINGS = "highContrastRings"

    private val DEFAULT_SQUAD = listOf(ShipId.AEGIS, ShipId.VIPER, ShipId.VANGUARD)

    fun encode(data: OrbitSaveData): Map<String, String> = mapOf(
        KEY_DUEL_WINS to data.records.duelWins.coerceAtLeast(0).toString(),
        KEY_DUEL_LOSSES to data.records.duelLosses.coerceAtLeast(0).toString(),
        KEY_SQUAD_WINS to data.records.squadWins.coerceAtLeast(0).toString(),
        KEY_SQUAD_LOSSES to data.records.squadLosses.coerceAtLeast(0).toString(),
        KEY_BEST_GAUNTLET_TIME_MS to data.records.bestGauntletTimeMs.coerceAtLeast(0L).toString(),
        KEY_BEST_GAUNTLET_STREAK to data.records.bestGauntletStreak.coerceAtLeast(0).toString(),
        KEY_CURRENT_GAUNTLET_STREAK to data.records.currentGauntletStreak.coerceAtLeast(0).toString(),
        KEY_GAUNTLET_CLEARED_MASK to (data.records.gauntletClearedMask and 0x3F).toString(),
        KEY_SELECTED_DIFFICULTY to data.settings.selectedDifficulty.name,
        KEY_CONTROL_SCHEME to data.settings.controlScheme.name,
        KEY_SAVED_SQUAD_SLOTS to sanitizeSquad(data.settings.savedSquadSlots).joinToString(",") { it.name },
        KEY_SOUND_ENABLED to data.settings.soundEnabled.toString(),
        KEY_MUSIC_ENABLED to data.settings.musicEnabled.toString(),
        KEY_HAPTICS_ENABLED to data.settings.hapticsEnabled.toString(),
        KEY_REDUCED_MOTION to data.settings.reducedMotion.toString(),
        KEY_HIGH_CONTRAST_RINGS to data.settings.highContrastRings.toString(),
    )

    fun decode(raw: Map<String, String?>): OrbitSaveData {
        val records = OrbitRecords(
            duelWins = parseIntClamped(raw[KEY_DUEL_WINS], 0, 0, Int.MAX_VALUE),
            duelLosses = parseIntClamped(raw[KEY_DUEL_LOSSES], 0, 0, Int.MAX_VALUE),
            squadWins = parseIntClamped(raw[KEY_SQUAD_WINS], 0, 0, Int.MAX_VALUE),
            squadLosses = parseIntClamped(raw[KEY_SQUAD_LOSSES], 0, 0, Int.MAX_VALUE),
            bestGauntletTimeMs = parseLongClamped(raw[KEY_BEST_GAUNTLET_TIME_MS], 0L, 0L, Long.MAX_VALUE),
            bestGauntletStreak = parseIntClamped(raw[KEY_BEST_GAUNTLET_STREAK], 0, 0, Int.MAX_VALUE),
            currentGauntletStreak = parseIntClamped(raw[KEY_CURRENT_GAUNTLET_STREAK], 0, 0, Int.MAX_VALUE),
            gauntletClearedMask = parseIntClamped(raw[KEY_GAUNTLET_CLEARED_MASK], 0, 0, 63),
        )
        val difficulty = parseEnum(raw[KEY_SELECTED_DIFFICULTY], AiDifficulty.VETERAN)
        val scheme = parseEnum(raw[KEY_CONTROL_SCHEME], ControlScheme.TWIN_THUMB)
        val squad = parseSquad(raw[KEY_SAVED_SQUAD_SLOTS])

        val settings = OrbitSettings(
            soundEnabled = parseBool(raw[KEY_SOUND_ENABLED], true),
            musicEnabled = parseBool(raw[KEY_MUSIC_ENABLED], true),
            hapticsEnabled = parseBool(raw[KEY_HAPTICS_ENABLED], true),
            reducedMotion = parseBool(raw[KEY_REDUCED_MOTION], false),
            highContrastRings = parseBool(raw[KEY_HIGH_CONTRAST_RINGS], true),
            controlScheme = scheme,
            selectedDifficulty = difficulty,
            savedSquadSlots = squad,
        )
        return OrbitSaveData(settings, records)
    }

    private fun parseIntClamped(raw: String?, default: Int, minVal: Int, maxVal: Int): Int {
        val parsed = raw?.trim()?.toIntOrNull() ?: return default
        return parsed.coerceIn(minVal, maxVal)
    }

    private fun parseLongClamped(raw: String?, default: Long, minVal: Long, maxVal: Long): Long {
        val parsed = raw?.trim()?.toLongOrNull() ?: return default
        return parsed.coerceIn(minVal, maxVal)
    }

    private fun parseBool(raw: String?, default: Boolean): Boolean {
        return when (raw?.trim()?.lowercase()) {
            "true", "1" -> true
            "false", "0" -> false
            else -> default
        }
    }

    private inline fun <reified T : Enum<T>> parseEnum(raw: String?, default: T): T {
        val name = raw?.trim()?.uppercase() ?: return default
        return enumValues<T>().firstOrNull { it.name == name } ?: default
    }

    private fun parseSquad(raw: String?): List<ShipId> {
        if (raw.isNullOrBlank()) return DEFAULT_SQUAD
        val parts = raw.split(",").map { it.trim().uppercase() }.filter { it.isNotEmpty() }
        if (parts.size != ShipCatalog.SQUAD_SIZE) return DEFAULT_SQUAD
        val ships = parts.mapNotNull { token -> ShipId.entries.firstOrNull { it.name == token } }
        return sanitizeSquad(ships)
    }

    private fun sanitizeSquad(ships: List<ShipId>): List<ShipId> {
        return if (ShipCatalog.isValidSquad(ships)) ships else DEFAULT_SQUAD
    }
}

/**
 * Pure-Kotlin WCAG 2.1 contrast helper & canonical hex tokens for Orbit Duel.
 */
object OrbitThemeTokens {
    const val BG_CANVAS = 0x0B1020
    const val SURFACE_HUD = 0x11182C
    const val SURFACE_CARD_ELEVATED = 0x18223D
    const val BORDER_SUBTLE = 0x2B3A5C
    const val TEXT_PRIMARY = 0xF8FAFC
    const val TEXT_SECONDARY = 0x94A3B8
    const val ACCENT_P1 = 0x22D3EE
    const val ACCENT_P2 = 0xF59E0B
    const val ACCENT_DANGER = 0xFB7185
    const val ACCENT_SUCCESS = 0x34D399

    fun relativeLuminance(rgbHex: Int): Double {
        val r = linearize(((rgbHex shr 16) and 0xFF) / 255.0)
        val g = linearize(((rgbHex shr 8) and 0xFF) / 255.0)
        val b = linearize((rgbHex and 0xFF) / 255.0)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    fun contrastRatio(fgHex: Int, bgHex: Int): Double {
        val l1 = relativeLuminance(fgHex)
        val l2 = relativeLuminance(bgHex)
        val hi = max(l1, l2)
        val lo = min(l1, l2)
        return (hi + 0.05) / (lo + 0.05)
    }

    private fun linearize(channel: Double): Double =
        if (channel <= 0.03928) channel / 12.92 else ((channel + 0.055) / 1.055).pow(2.4)
}
