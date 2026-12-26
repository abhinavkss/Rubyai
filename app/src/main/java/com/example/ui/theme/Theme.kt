package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.example.data.AssistantTheme

@Immutable
data class RubyAccentPalette(
    val primaryGlow: Color,
    val secondaryGlow: Color,
    val tertiaryGlow: Color,
    val cardBorder: Color,
    val surfaceGlass: Color
)

val LocalRubyAccents = staticCompositionLocalOf {
    RubyAccentPalette(
        primaryGlow = NeonRuby,
        secondaryGlow = NeonViolet,
        tertiaryGlow = NeonCyan,
        cardBorder = RubyGlassStroke,
        surfaceGlass = RubyNavySurface
    )
}

@Composable
fun RubyAITheme(
    assistantTheme: AssistantTheme = AssistantTheme.RUBY_CRIMSON,
    content: @Composable () -> Unit
) {
    val accents = when (assistantTheme) {
        AssistantTheme.RUBY_CRIMSON -> RubyAccentPalette(
            primaryGlow = NeonRuby,
            secondaryGlow = NeonViolet,
            tertiaryGlow = NeonCyan,
            cardBorder = Color(0xFF3A2449),
            surfaceGlass = RubyNavySurface
        )
        AssistantTheme.CYBER_VIOLET -> RubyAccentPalette(
            primaryGlow = NeonViolet,
            secondaryGlow = NeonRubySoft,
            tertiaryGlow = NeonCyan,
            cardBorder = Color(0xFF3D2A6E),
            surfaceGlass = Color(0xFF12122B)
        )
        AssistantTheme.HOLO_CYAN -> RubyAccentPalette(
            primaryGlow = NeonCyan,
            secondaryGlow = NeonViolet,
            tertiaryGlow = NeonRubySoft,
            cardBorder = Color(0xFF1E3F66),
            surfaceGlass = Color(0xFF0A1629)
        )
    }

    val colorScheme = darkColorScheme(
        primary = accents.primaryGlow,
        onPrimary = Color.White,
        primaryContainer = accents.primaryGlow.copy(alpha = 0.22f),
        onPrimaryContainer = TextPrimary,
        secondary = accents.secondaryGlow,
        onSecondary = Color.White,
        secondaryContainer = accents.secondaryGlow.copy(alpha = 0.20f),
        onSecondaryContainer = TextPrimary,
        tertiary = accents.tertiaryGlow,
        onTertiary = RubyVoid,
        tertiaryContainer = accents.tertiaryGlow.copy(alpha = 0.20f),
        onTertiaryContainer = TextPrimary,
        background = RubyVoid,
        onBackground = TextPrimary,
        surface = RubyNavyDeep,
        onSurface = TextPrimary,
        surfaceVariant = accents.surfaceGlass,
        onSurfaceVariant = TextSecondary,
        outline = accents.cardBorder,
        outlineVariant = RubyGlassStroke.copy(alpha = 0.6f),
        error = Color(0xFFFF5C77),
        onError = RubyVoid
    )

    CompositionLocalProvider(LocalRubyAccents provides accents) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
