package com.focusforge

import com.focusforge.data.prefs.AppThemeMode
import com.focusforge.data.prefs.FlipClockDisplayStyle
import com.focusforge.data.prefs.FlipClockTheme
import com.focusforge.data.prefs.FocusForgeSettings
import com.focusforge.domain.timer.AmbientSound
import com.focusforge.ui.focus.FlipClockPalette
import com.focusforge.ui.focus.WorldClockCatalog
import org.junit.Assert.*
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class FlipClockAndAudioTest {

    @Test
    fun `ambient sounds have distinct user-facing acoustic labels`() {
        val labels = AmbientSound.entries.map { it.label }
        assertEquals(labels.size, labels.distinct().size)
        assertTrue(labels.all { it.isNotBlank() })
        assertEquals("Off", AmbientSound.NONE.label)
        assertEquals("Rainfall", AmbientSound.RAIN.label)
        assertEquals("Ocean waves", AmbientSound.BROWN_NOISE.label)
        assertEquals("Fireplace", AmbientSound.FIREPLACE.label)
        assertEquals("Birdsong", AmbientSound.FOREST_WIND.label)
        assertEquals("Summer night", AmbientSound.FOCUS_DRONE.label)
        assertEquals("Coffee shop", AmbientSound.WHITE_NOISE.label)
    }

    @Test
    fun `flip clock themes all resolve distinct palettes matching light and dark surfaces`() {
        FlipClockTheme.entries.forEach { theme ->
            val palette = FlipClockPalette.from(theme)
            assertNotEquals(palette.background, palette.digitColor)
            assertNotEquals(palette.cardTop, palette.digitColor)
            if (theme == FlipClockTheme.PAPER_LIGHT || theme == FlipClockTheme.WARM_CREAM) {
                assertTrue("Expected light surface for $theme", palette.isLightSurface)
            } else {
                assertFalse("Expected dark/scenic surface for $theme", palette.isLightSurface)
            }
        }
    }

    @Test
    fun `world clock catalog formats timezone differences and day-night accurately`() {
        val baseUtcNoon = ZonedDateTime.of(2026, 12, 10, 12, 0, 0, 0, ZoneId.of("UTC"))
        val ny = WorldClockCatalog.formatCityRow("America/New_York", baseUtcNoon, use24h = true)
        assertEquals("New York", ny.cityName)
        assertEquals("07:00", ny.timeText)
        assertFalse(ny.isNight)
        assertEquals("Day", ny.dayNightLabel)

        val tokyo = WorldClockCatalog.formatCityRow("Asia/Tokyo", baseUtcNoon, use24h = true)
        assertEquals("Tokyo", tokyo.cityName)
        assertEquals("21:00", tokyo.timeText)
        assertTrue(tokyo.isNight)
        assertEquals("Night", tokyo.dayNightLabel)
    }

    @Test
    fun `settings defaults prefer dark theme amoled black and digital flip clock`() {
        val defaults = FocusForgeSettings()
        assertEquals(AppThemeMode.DARK, defaults.appThemeMode)
        assertTrue(defaults.amoledDarkMode)
        assertEquals(FlipClockDisplayStyle.DIGITAL, defaults.flipDisplayStyle)
        assertFalse(defaults.flipTickSoundEnabled)
        assertEquals(0.88f, defaults.flipLandscapeScale, 0.001f)
        assertTrue(defaults.flipBurnInProtection)
        assertEquals(6, AmbientSound.entries.mapNotNull { it.recording }.distinct().size)
        assertEquals(-1f, defaults.flipBrightness, 0.001f)
        assertEquals("", defaults.todayIntention)
        assertEquals("", defaults.todayIntentionDate)
        assertEquals(3, defaults.flipWorldZones.size)
    }

    @Test
    fun `workshop stage advances monotonically without decaying`() {
        val samples = listOf(0, 1, 25, 90, 240, 600, 1500)
        val stages = samples.map { com.focusforge.ui.components.FocusWorkshopStage.stageFor(it) }
        assertEquals(listOf(0, 1, 2, 3, 4, 5, 5), stages)
    }
}
