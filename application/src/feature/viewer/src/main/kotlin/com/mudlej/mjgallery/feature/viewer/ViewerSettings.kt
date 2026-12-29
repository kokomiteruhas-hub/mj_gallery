package com.mudlej.mjgallery.feature.viewer

import com.mudlej.mjgallery.preferences.AppPreferences
import com.mudlej.mjgallery.preferences.AppToggle
import com.mudlej.mjgallery.preferences.DoubleTapZoom

data class ViewerSettings(
    val seekStepSeconds: Int = 5,
    val doubleTapZoom: Float = DoubleTapZoom.FILL.scale,
    val doubleTapSteps: Boolean = false,
    val animatedAutoplay: Boolean = true,
    val keepSystemBars: Boolean = false,
) {
    fun statusBarVisible(chrome: Boolean): Boolean = chrome || keepSystemBars
}

fun AppPreferences.viewerSettings() = ViewerSettings(
    seekStepSeconds = seekStep.seconds,
    doubleTapZoom = doubleTapZoom.scale,
    doubleTapSteps = isOn(AppToggle.DOUBLE_TAP_STEPS),
    animatedAutoplay = isOn(AppToggle.ANIMATED_AUTOPLAY),
    keepSystemBars = isOn(AppToggle.VIEWER_SYSTEM_BARS),
)
