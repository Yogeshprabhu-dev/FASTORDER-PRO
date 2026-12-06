package com.fastorderpro.core.designsystem.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class FastOrderSemanticColors(
    val isDark: Boolean,
    val backgroundPrimary: Color,
    val backgroundSecondary: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val accentPrimary: Color,
    val accentDark: Color,
    val onAccent: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val divider: Color,
    val success: Color,
    val warning: Color,
    val error: Color
)

val DarkFastOrderColors = FastOrderSemanticColors(
    isDark = true,
    backgroundPrimary = Color(0xFF07151D),
    backgroundSecondary = Color(0xFF0B1D26),
    surface = Color(0xFF112832),
    surfaceElevated = Color(0xFF17343F),
    accentPrimary = Color(0xFF36DCC6),
    accentDark = Color(0xFF1BA391),
    onAccent = Color(0xFF04221E),
    textPrimary = Color(0xFFF4FAFC),
    textSecondary = Color(0xFFA8BDC5),
    textMuted = Color(0xFF7B939D),
    divider = Color(0xFF29434C),
    success = Color(0xFF31C48D),
    warning = Color(0xFFF5B84B),
    error = Color(0xFFF16D75)
)

val LightFastOrderColors = FastOrderSemanticColors(
    isDark = false,
    backgroundPrimary = Color(0xFFF4F8FA),
    backgroundSecondary = Color(0xFFFFFFFF),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFEAF2F5),
    accentPrimary = Color(0xFF087F79),
    accentDark = Color(0xFF06635E),
    onAccent = Color(0xFFFFFFFF),
    textPrimary = Color(0xFF10232B),
    textSecondary = Color(0xFF617780),
    textMuted = Color(0xFF778D96),
    divider = Color(0xFFDCE7EB),
    success = Color(0xFF14845B),
    warning = Color(0xFFA66B08),
    error = Color(0xFFC43D49)
)

val LocalFastOrderColors = staticCompositionLocalOf { DarkFastOrderColors }

/**
 * Adaptive semantic color accessor. Resolves dynamically against the active Light/Dark theme.
 */
object FastOrderColors {
    val Background: Color
        @Composable @ReadOnlyComposable get() = LocalFastOrderColors.current.backgroundPrimary

    val BackgroundSecondary: Color
        @Composable @ReadOnlyComposable get() = LocalFastOrderColors.current.backgroundSecondary

    val Surface: Color
        @Composable @ReadOnlyComposable get() = LocalFastOrderColors.current.surface

    val SurfaceElevated: Color
        @Composable @ReadOnlyComposable get() = LocalFastOrderColors.current.surfaceElevated

    val SurfaceBorder: Color
        @Composable @ReadOnlyComposable get() = LocalFastOrderColors.current.divider

    val PrimaryTeal: Color
        @Composable @ReadOnlyComposable get() = LocalFastOrderColors.current.accentPrimary

    val PrimaryTealDark: Color
        @Composable @ReadOnlyComposable get() = LocalFastOrderColors.current.accentDark

    val OnPrimary: Color
        @Composable @ReadOnlyComposable get() = LocalFastOrderColors.current.onAccent

    val Success: Color
        @Composable @ReadOnlyComposable get() = LocalFastOrderColors.current.success

    val Warning: Color
        @Composable @ReadOnlyComposable get() = LocalFastOrderColors.current.warning

    val Error: Color
        @Composable @ReadOnlyComposable get() = LocalFastOrderColors.current.error

    val TextMain: Color
        @Composable @ReadOnlyComposable get() = LocalFastOrderColors.current.textPrimary

    val TextSecondary: Color
        @Composable @ReadOnlyComposable get() = LocalFastOrderColors.current.textSecondary

    val TextMuted: Color
        @Composable @ReadOnlyComposable get() = LocalFastOrderColors.current.textMuted
}
