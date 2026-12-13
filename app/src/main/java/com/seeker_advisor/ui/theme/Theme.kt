package com.seeker_advisor.ui.theme

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

@Composable
fun SeekerAdvisorTheme(light: Boolean = false, content: @Composable () -> Unit) {
    val white = Color(0xFFF1F3FA)
    MaterialTheme(
        colorScheme = if (light) lightColorScheme(primary = Color(0xFF006850), background = white,
            surface = Color.White, onSurface = Ink, onBackground = Ink, error = Color(0xFFAD2835))
        else darkColorScheme(primary = Mint, onPrimary = Ink, background = Ink, surface = Panel,
            onBackground = white, onSurface = white, onSurfaceVariant = Muted, outlineVariant = Color(0xFF293344),
            error = Color(0xFFFF8585)),
        typography = Typography, content = content)
}
