package com.pampatv.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val PampaColors = darkColorScheme(
    primary = Color(0xFF35B8FF), secondary = Color(0xFF9B7BFF), background = Color(0xFF080D18),
    surface = Color(0xFF111B2B), onPrimary = Color(0xFF00121F), onBackground = Color(0xFFF4F7FF), onSurface = Color(0xFFF4F7FF)
)

@Composable fun PampaTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = PampaColors, content = content)
}