package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import com.example.keyboard.KeyboardThemeSpec
import com.example.keyboard.KeyboardThemes

private val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ShieldKeyboardTheme(
    keyboardTheme: KeyboardThemeSpec = KeyboardThemes.OBSIDIAN_EMERALD,
    content: @Composable () -> Unit
) {
    val accent = keyboardTheme.accentColor
    val onAccent = keyboardTheme.onAccentColor

    val colorScheme = if (keyboardTheme.isDark) {
        darkColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = accent.copy(alpha = 0.16f),
            onPrimaryContainer = keyboardTheme.popupTextColor,
            secondary = CyanSecondary,
            onSecondary = CyanOnSecondary,
            secondaryContainer = CyanContainer,
            onSecondaryContainer = CyanOnContainer,
            tertiary = AmberTertiary,
            onTertiary = AmberOnTertiary,
            background = keyboardTheme.boardBg,
            onBackground = TextPrimaryDark,
            surface = keyboardTheme.toolbarBg,
            onSurface = TextPrimaryDark,
            surfaceVariant = keyboardTheme.keyBg,
            onSurfaceVariant = keyboardTheme.secondaryTextColor,
            outline = keyboardTheme.keyBorderColor,
            outlineVariant = keyboardTheme.keyBorderColor.copy(alpha = 0.5f),
            error = ErrorRed,
            onError = Color.White,
            errorContainer = ErrorContainerDark,
            onErrorContainer = OnErrorContainerDark
        )
    } else {
        lightColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = accent.copy(alpha = 0.14f),
            onPrimaryContainer = accent,
            secondary = Color(0xFF0369A1),
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFE0F2FE),
            onSecondaryContainer = Color(0xFF0C4A6E),
            tertiary = AmberTertiary,
            onTertiary = Color.White,
            background = keyboardTheme.boardBg,
            onBackground = TextPrimaryLight,
            surface = keyboardTheme.keyBg,
            onSurface = TextPrimaryLight,
            surfaceVariant = keyboardTheme.toolbarBg,
            onSurfaceVariant = keyboardTheme.secondaryTextColor,
            outline = keyboardTheme.keyBorderColor,
            outlineVariant = keyboardTheme.keyBorderColor.copy(alpha = 0.6f),
            error = Color(0xFFDC2626),
            onError = Color.White,
            errorContainer = Color(0xFFFEE2E2),
            onErrorContainer = Color(0xFF991B1B)
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = AppShapes,
        content = content
    )
}
