package com.mudlej.mjgallery.preferences

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AppTogglePreferenceTest {
    @Test
    fun `stored names are unique and never collide between toggles and choices`() {
        val keys = AppToggle.entries.map(AppToggle::key) + AppChoice.entries.map(AppChoice::key)
        assertEquals(keys.size, keys.distinct().size)
    }

    @Test
    fun `an unset toggle or choice reads its default and a stored one wins`() {
        val defaults = AppPreferences()
        AppToggle.entries.forEach { assertEquals(it.default, defaults.isOn(it)) }
        AppChoice.entries.forEach { assertEquals(it.default, defaults.choice(it)) }

        val changed = AppPreferences(
            toggles = mapOf(AppToggle.ROOT_SWIPE to false, AppToggle.VIEWER_SYSTEM_BARS to true),
            choices = mapOf(AppChoice.SEEK_STEP to SeekStep.S15.name),
        )
        assertFalse(changed.isOn(AppToggle.ROOT_SWIPE))
        assertTrue(changed.isOn(AppToggle.VIEWER_SYSTEM_BARS))
        assertEquals(SeekStep.S15, changed.seekStep)
    }

    @Test
    fun `a stored choice this build does not know falls back to the default`() {
        val stale = AppPreferences(choices = mapOf(AppChoice.SEEK_STEP to "S90"))
        assertEquals(SeekStep.S5, stale.seekStep)
        AppChoice.entries.forEach { choice ->
            assertTrue(choice.default in choice.options)
            assertEquals(choice.default, choice.option(null))
        }
    }

    @Test
    fun `a zoom level chosen before the default changed stays`() {
        assertEquals(DoubleTapZoom.FILL, AppPreferences().doubleTapZoom)
        val chosen = AppPreferences(choices = mapOf(AppChoice.DOUBLE_TAP_ZOOM to DoubleTapZoom.X3.name))
        assertEquals(DoubleTapZoom.X3, chosen.doubleTapZoom)
        assertFalse(chosen.isOn(AppToggle.DOUBLE_TAP_STEPS))
    }

    @Test
    fun `start page names a fixed root or none for last used`() {
        assertEquals(null, StartPage.LAST_USED.root)
        assertEquals(4, StartPage.entries.mapNotNull(StartPage::root).distinct().size)
    }
}
