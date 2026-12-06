package com.fastorderpro.core.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val FastOrderDarkColorScheme = darkColorScheme(
    primary = FastOrderColors.PrimaryTeal,
    onPrimary = FastOrderColors.OnPrimary,
    secondary = FastOrderColors.PrimaryTealDark,
    onSecondary = FastOrderColors.TextMain,
    background = FastOrderColors.Background,
    onBackground = FastOrderColors.TextMain,
    surface = FastOrderColors.Surface,
    onSurface = FastOrderColors.TextMain,
    surfaceVariant = FastOrderColors.SurfaceElevated,
    onSurfaceVariant = FastOrderColors.TextSecondary,
    outline = FastOrderColors.SurfaceBorder,
    error = FastOrderColors.Error,
    onError = FastOrderColors.TextMain
)

@Composable
fun FastOrderTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = FastOrderDarkColorScheme,
        typography = FastOrderTypography,
        content = content
    )
}
