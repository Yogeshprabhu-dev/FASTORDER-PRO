package com.fastorderpro.core.designsystem

import com.fastorderpro.core.designsystem.theme.DarkFastOrderColors
import com.fastorderpro.core.designsystem.theme.LightFastOrderColors
import com.fastorderpro.core.designsystem.theme.ThemePreference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeTokensTest {

    @Test
    fun `theme preference resolves storage keys safely with system default fallback`() {
        assertEquals(ThemePreference.SYSTEM, ThemePreference.fromStorageKey(null))
        assertEquals(ThemePreference.SYSTEM, ThemePreference.fromStorageKey("unknown"))
        assertEquals(ThemePreference.LIGHT, ThemePreference.fromStorageKey("light"))
        assertEquals(ThemePreference.DARK, ThemePreference.fromStorageKey("DARK"))
    }

    @Test
    fun `dark and light semantic palettes have distinct primary and surface tokens`() {
        assertTrue(DarkFastOrderColors.isDark)
        assertFalse(LightFastOrderColors.isDark)
        assertNotEquals(DarkFastOrderColors.backgroundPrimary, LightFastOrderColors.backgroundPrimary)
        assertNotEquals(DarkFastOrderColors.surface, LightFastOrderColors.surface)
        assertNotEquals(DarkFastOrderColors.textPrimary, LightFastOrderColors.textPrimary)
        assertNotEquals(DarkFastOrderColors.accentPrimary, LightFastOrderColors.accentPrimary)
    }
}
