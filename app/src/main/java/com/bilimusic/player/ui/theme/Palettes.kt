package com.bilimusic.player.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.flow.MutableStateFlow

data class ThemePalette(
    val id: String,
    val label: String,
    val bgTop: Color,
    val bgMid: Color,
    val bgDeep: Color,
    val accent: Color,
    val ice: Color,
    val cardA: Color,
    val cardB: Color,
    val overlay: Color,
)

val PALETTES = listOf(
    ThemePalette(
        id = "purple", label = "夜紫",
        bgTop = Color(0xFF352058), bgMid = Color(0xFF1B1B3E), bgDeep = Color(0xFF0D1124),
        accent = Color(0xFFB388FF), ice = Color(0xFF81D4FA),
        cardA = Color(0xFF3A2760), cardB = Color(0xFF1A2444), overlay = Color(0x6B1A1A24)
    ),
    ThemePalette(
        id = "ocean", label = "深海",
        bgTop = Color(0xFF102A4A), bgMid = Color(0xFF0E1B33), bgDeep = Color(0xFF070E1A),
        accent = Color(0xFF64B5F6), ice = Color(0xFF80DEEA),
        cardA = Color(0xFF16304F), cardB = Color(0xFF0F1E33), overlay = Color(0x6B0B1420)
    ),
    ThemePalette(
        id = "sakura", label = "樱夜",
        bgTop = Color(0xFF4A1830), bgMid = Color(0xFF2A1226), bgDeep = Color(0xFF140A14),
        accent = Color(0xFFFF8FB1), ice = Color(0xFFFFD1E8),
        cardA = Color(0xFF4A2240), cardB = Color(0xFF2A1428), overlay = Color(0x6B1A1018)
    ),
    ThemePalette(
        id = "midnight", label = "暗夜",
        bgTop = Color(0xFF1A1A24), bgMid = Color(0xFF121218), bgDeep = Color(0xFF08080C),
        accent = Color(0xFFB0A8FF), ice = Color(0xFF9AD8E8),
        cardA = Color(0xFF26263A), cardB = Color(0xFF15151F), overlay = Color(0x6B12121A)
    )
)

object ThemeController {
    val state = MutableStateFlow(PALETTES.first())

    fun select(id: String) {
        state.value = PALETTES.firstOrNull { it.id == id } ?: PALETTES.first()
    }
}

val LocalPalette = staticCompositionLocalOf { PALETTES.first() }
