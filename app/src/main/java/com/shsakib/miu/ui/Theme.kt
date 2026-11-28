package com.shsakib.miu.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object C {
    val bg = Color(0xFFFFF6EE)
    val card = Color(0xFFFFFFFF)
    val coral = Color(0xFFFF8A73)
    val coralDark = Color(0xFFE5674F)
    val navy = Color(0xFF1B1D2E)
    val navy2 = Color(0xFF2A2D45)
    val cyan = Color(0xFF6FF3FF)
    val pink = Color(0xFFFF8FB1)
    val mint = Color(0xFFDDF7EC)
    val ink = Color(0xFF2B2B3A)
    val soft = Color(0xFF8A8A9A)
}

@Composable
fun MiuTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = C.coral, onPrimary = Color.White,
            secondary = C.navy, background = C.bg, surface = C.card,
            onBackground = C.ink, onSurface = C.ink,
            primaryContainer = Color(0xFFFFE1D8), surfaceVariant = Color(0xFFF6ECE6),
        ),
        content = content,
    )
}
