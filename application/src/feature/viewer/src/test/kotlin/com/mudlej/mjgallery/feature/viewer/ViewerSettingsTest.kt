package com.mudlej.mjgallery.feature.viewer

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Forward5
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Replay5
import com.mudlej.mjgallery.preferences.AppChoice
import com.mudlej.mjgallery.preferences.AppPreferences
import com.mudlej.mjgallery.preferences.AppToggle
import com.mudlej.mjgallery.preferences.DoubleTapZoom
import com.mudlej.mjgallery.preferences.SeekStep
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ViewerSettingsTest {
    @Test fun `untouched preferences give the default viewer`() {
        val settings = AppPreferences().viewerSettings()
        assertEquals(ViewerSettings(), settings)
        assertEquals(5, settings.seekStepSeconds)
        assertEquals(DoubleTapZoom.FILL.scale, settings.doubleTapZoom)
        assertFalse(settings.doubleTapSteps)
        assertTrue(settings.animatedAutoplay)
        assertFalse(settings.keepSystemBars)
    }

    @Test fun `every stored choice and switch reaches the viewer`() {
        val settings = AppPreferences(
            toggles = mapOf(AppToggle.VIEWER_SYSTEM_BARS to true, AppToggle.ANIMATED_AUTOPLAY to false, AppToggle.DOUBLE_TAP_STEPS to true),
            choices = mapOf(AppChoice.DOUBLE_TAP_ZOOM to DoubleTapZoom.X4.name,
                AppChoice.SEEK_STEP to SeekStep.S15.name),
        ).viewerSettings()
        assertEquals(ViewerSettings(15,
            doubleTapZoom = 4f, doubleTapSteps = true, animatedAutoplay = false, keepSystemBars = true), settings)
        assertEquals(3f,
            AppPreferences(choices = mapOf(AppChoice.DOUBLE_TAP_ZOOM to DoubleTapZoom.X3.name)).viewerSettings().doubleTapZoom)
    }

    @Test fun `the status bar hides with the controls unless system bars are kept`() {
        assertTrue(ViewerSettings().statusBarVisible(chrome = true))
        assertFalse(ViewerSettings().statusBarVisible(chrome = false))
        assertTrue(ViewerSettings(keepSystemBars = true).statusBarVisible(chrome = false))
        assertTrue(ViewerSettings(keepSystemBars = true).statusBarVisible(chrome = true))
    }

    @Test fun `the skip buttons move by the chosen step`() {
        assertEquals(25_000, seekTarget(30_000, 5, forward = false))
        assertEquals(35_000, seekTarget(30_000, 5, forward = true))
        assertEquals(40_000, seekTarget(30_000, 10, forward = true))
        assertEquals(15_000, seekTarget(30_000, 15, forward = false))
        assertEquals(-10_000, seekTarget(5_000, 15, forward = false))
    }

    @Test fun `a skip icon never states a number other than its step`() {
        assertSame(Icons.Rounded.Replay5, seekIcon(5, forward = false))
        assertSame(Icons.Rounded.Forward5, seekIcon(5, forward = true))
        assertSame(Icons.Rounded.Replay10, seekIcon(10, forward = false))
        assertSame(Icons.Rounded.Forward10, seekIcon(10, forward = true))
        assertSame(Icons.Rounded.FastRewind, seekIcon(15, forward = false))
        assertSame(Icons.Rounded.FastForward, seekIcon(15, forward = true))
    }
}
