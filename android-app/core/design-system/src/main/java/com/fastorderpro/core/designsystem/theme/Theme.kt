package com.fastorderpro.core.designsystem.theme

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemePreference(val label: String, val storageKey: String) {
    SYSTEM("System Default", "system"),
    LIGHT("Light", "light"),
    DARK("Dark", "dark");

    companion object {
        fun fromStorageKey(raw: String?): ThemePreference =
            entries.firstOrNull { it.storageKey.equals(raw, ignoreCase = true) } ?: SYSTEM
    }
}

class ThemePreferenceStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _preference = MutableStateFlow(
        ThemePreference.fromStorageKey(prefs.getString(KEY_THEME, ThemePreference.SYSTEM.storageKey))
    )
    val preference: StateFlow<ThemePreference> = _preference.asStateFlow()

    fun setPreference(next: ThemePreference) {
        prefs.edit().putString(KEY_THEME, next.storageKey).apply()
        _preference.value = next
    }

    companion object {
        private const val PREFS_NAME = "fastorder_theme_prefs"
        private const val KEY_THEME = "theme_preference"
    }
}

private val FastOrderMaterialShapes = Shapes(
    extraSmall = FastOrderShapes.small,
    small = FastOrderShapes.small,
    medium = FastOrderShapes.card,
    large = FastOrderShapes.container,
    extraLarge = FastOrderShapes.container
)

private fun FastOrderSemanticColors.toMaterialColorScheme() =
    if (isDark) {
        darkColorScheme(
            primary = accentPrimary,
            onPrimary = onAccent,
            primaryContainer = surfaceElevated,
            onPrimaryContainer = textPrimary,
            secondary = accentDark,
            onSecondary = onAccent,
            background = backgroundPrimary,
            onBackground = textPrimary,
            surface = surface,
            onSurface = textPrimary,
            surfaceVariant = surfaceElevated,
            onSurfaceVariant = textSecondary,
            outline = divider,
            outlineVariant = divider,
            error = error,
            onError = Color.White
        )
    } else {
        lightColorScheme(
            primary = accentPrimary,
            onPrimary = onAccent,
            primaryContainer = surfaceElevated,
            onPrimaryContainer = textPrimary,
            secondary = accentDark,
            onSecondary = onAccent,
            background = backgroundPrimary,
            onBackground = textPrimary,
            surface = surface,
            onSurface = textPrimary,
            surfaceVariant = surfaceElevated,
            onSurfaceVariant = textSecondary,
            outline = divider,
            outlineVariant = divider,
            error = error,
            onError = Color.White
        )
    }

object FastOrderThemeTokens {
    val colors: FastOrderSemanticColors
        @Composable @ReadOnlyComposable get() = LocalFastOrderColors.current
}

@Composable
fun FastOrderTheme(
    themePreference: ThemePreference = ThemePreference.SYSTEM,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themePreference) {
        ThemePreference.SYSTEM -> systemDark
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
    }

    val target = if (useDark) DarkFastOrderColors else LightFastOrderColors
    val animSpec = tween<Color>(durationMillis = 220)
    val animatedColors = target.copy(
        backgroundPrimary = animateColorAsState(target.backgroundPrimary, animSpec, label = "bgPrimary").value,
        backgroundSecondary = animateColorAsState(target.backgroundSecondary, animSpec, label = "bgSecondary").value,
        surface = animateColorAsState(target.surface, animSpec, label = "surface").value,
        surfaceElevated = animateColorAsState(target.surfaceElevated, animSpec, label = "surfaceElevated").value,
        accentPrimary = animateColorAsState(target.accentPrimary, animSpec, label = "accentPrimary").value,
        textPrimary = animateColorAsState(target.textPrimary, animSpec, label = "textPrimary").value,
        textSecondary = animateColorAsState(target.textSecondary, animSpec, label = "textSecondary").value,
        divider = animateColorAsState(target.divider, animSpec, label = "divider").value
    )

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !useDark
            controller.isAppearanceLightNavigationBars = !useDark
        }
    }

    CompositionLocalProvider(LocalFastOrderColors provides animatedColors) {
        MaterialTheme(
            colorScheme = animatedColors.toMaterialColorScheme(),
            typography = FastOrderTypography,
            shapes = FastOrderMaterialShapes,
            content = content
        )
    }
}
