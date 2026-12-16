package com.pyroquill.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

data class PyroPalette(
    val primary: Color,
    val primaryDark: Color,
    val primaryContainer: Color,
    val midnight: Color,
    val midnightSurface: Color,
    val background: Color,
    val surface: Color,
    val textMain: Color,
    val textMuted: Color,
    val border: Color,
    val success: Color,
    val successBg: Color,
    val warning: Color,
    val warningBg: Color,
    val danger: Color,
    val dangerBg: Color
)

private val LightPyroPalette = PyroPalette(
    primary = Color(0xFFC25E3C),
    primaryDark = Color(0xFF9A4528),
    primaryContainer = Color(0xFFFBEDE7),
    midnight = Color(0xFF121726),
    midnightSurface = Color(0xFF1C2338),
    background = Color(0xFFF6F2EE),
    surface = Color(0xFFFFFFFF),
    textMain = Color(0xFF141824),
    textMuted = Color(0xFF756B65),
    border = Color(0xFFE8DFD8),
    success = Color(0xFF15803D),
    successBg = Color(0xFFECFDF5),
    warning = Color(0xFFD97706),
    warningBg = Color(0xFFFFFBEB),
    danger = Color(0xFFDC2626),
    dangerBg = Color(0xFFFEF2F2)
)

private val DarkPyroPalette = PyroPalette(
    primary = Color(0xFFD97757),
    primaryDark = Color(0xFFF2A287),
    primaryContainer = Color(0xFF2C1D1B),
    midnight = Color(0xFF1A2138),
    midnightSurface = Color(0xFF94A3B8),
    background = Color(0xFF0D111C),
    surface = Color(0xFF161B2E),
    textMain = Color(0xFFF8FAFC),
    textMuted = Color(0xFF94A3B8),
    border = Color(0xFF262E47),
    success = Color(0xFF4ADE80),
    successBg = Color(0xFF0F291E),
    warning = Color(0xFFFBBF24),
    warningBg = Color(0xFF2A2010),
    danger = Color(0xFFF87171),
    dangerBg = Color(0xFF2D161A)
)

val LocalPyroPalette = staticCompositionLocalOf { LightPyroPalette }

object PyroColors {
    val Primary: Color
        @Composable @ReadOnlyComposable get() = LocalPyroPalette.current.primary
    val PrimaryDark: Color
        @Composable @ReadOnlyComposable get() = LocalPyroPalette.current.primaryDark
    val PrimaryContainer: Color
        @Composable @ReadOnlyComposable get() = LocalPyroPalette.current.primaryContainer
    val Midnight: Color
        @Composable @ReadOnlyComposable get() = LocalPyroPalette.current.midnight
    val MidnightSurface: Color
        @Composable @ReadOnlyComposable get() = LocalPyroPalette.current.midnightSurface
    val Background: Color
        @Composable @ReadOnlyComposable get() = LocalPyroPalette.current.background
    val Surface: Color
        @Composable @ReadOnlyComposable get() = LocalPyroPalette.current.surface
    val TextMain: Color
        @Composable @ReadOnlyComposable get() = LocalPyroPalette.current.textMain
    val TextMuted: Color
        @Composable @ReadOnlyComposable get() = LocalPyroPalette.current.textMuted
    val Border: Color
        @Composable @ReadOnlyComposable get() = LocalPyroPalette.current.border
    val Success: Color
        @Composable @ReadOnlyComposable get() = LocalPyroPalette.current.success
    val SuccessBg: Color
        @Composable @ReadOnlyComposable get() = LocalPyroPalette.current.successBg
    val Warning: Color
        @Composable @ReadOnlyComposable get() = LocalPyroPalette.current.warning
    val WarningBg: Color
        @Composable @ReadOnlyComposable get() = LocalPyroPalette.current.warningBg
    val Danger: Color
        @Composable @ReadOnlyComposable get() = LocalPyroPalette.current.danger
    val DangerBg: Color
        @Composable @ReadOnlyComposable get() = LocalPyroPalette.current.dangerBg
}

private val LightColorScheme = lightColorScheme(
    primary = LightPyroPalette.primary,
    onPrimary = Color.White,
    primaryContainer = LightPyroPalette.primaryContainer,
    onPrimaryContainer = LightPyroPalette.primaryDark,
    secondary = LightPyroPalette.midnight,
    onSecondary = Color.White,
    background = LightPyroPalette.background,
    onBackground = LightPyroPalette.textMain,
    surface = LightPyroPalette.surface,
    onSurface = LightPyroPalette.textMain,
    surfaceVariant = Color(0xFFFBF8F5),
    onSurfaceVariant = LightPyroPalette.textMuted,
    outline = LightPyroPalette.border,
    error = LightPyroPalette.danger,
    onError = Color.White
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkPyroPalette.primary,
    onPrimary = Color.White,
    primaryContainer = DarkPyroPalette.primaryContainer,
    onPrimaryContainer = DarkPyroPalette.primaryDark,
    secondary = DarkPyroPalette.midnight,
    onSecondary = Color.White,
    background = DarkPyroPalette.background,
    onBackground = DarkPyroPalette.textMain,
    surface = DarkPyroPalette.surface,
    onSurface = DarkPyroPalette.textMain,
    surfaceVariant = Color(0xFF1F2640),
    onSurfaceVariant = DarkPyroPalette.textMuted,
    outline = DarkPyroPalette.border,
    error = DarkPyroPalette.danger,
    onError = Color(0xFF111827)
)

private val PyroTypography = Typography(
    headlineSmall = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 22.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 18.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 16.sp),
    bodyLarge = TextStyle(fontSize = 15.sp),
    bodyMedium = TextStyle(fontSize = 13.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
)

val ReceiptMonoFamily = FontFamily.Monospace

@Composable
fun PyroQuillTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) DarkPyroPalette else LightPyroPalette
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    CompositionLocalProvider(LocalPyroPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = PyroTypography,
            content = content
        )
    }
}
