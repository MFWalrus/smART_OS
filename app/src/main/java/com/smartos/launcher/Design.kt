package com.smartos.launcher

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Shared smART_OS industrial visual tokens. */
object Obsidian {
    val amber = Color(0xFFFFB32C)
    val champagne = Color(0xFFEBCDAA)
    val orange = Color(0xFFE66925)
    val background = Color(0xFF100C09)
    val panel = Color(0xFF1B130E)
    val border = Color(0xFF8D5E28)
    val borderWidth = 1.dp
    val cornerRadius = 5.dp
    val compactSpacing = 8.dp
}

/** Identifiers reserved for future themes; only OBSIDIAN is currently available. */
enum class ThemeId { OBSIDIAN, IVORY, TITANIUM, SPECTRE, PHOSPHOR, CUSTOM }
