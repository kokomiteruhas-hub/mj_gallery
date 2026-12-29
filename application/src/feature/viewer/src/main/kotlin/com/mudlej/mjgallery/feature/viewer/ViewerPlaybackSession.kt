package com.mudlej.mjgallery.feature.viewer

import com.mudlej.mjgallery.domain.media.MediaTile
import com.mudlej.mjgallery.media.AnimatedMediaEngine
import com.mudlej.mjgallery.media.AnimatedMediaEngineFactory
import com.mudlej.mjgallery.media.mayAnimate

internal class ViewerPlaybackSession(
    private val animatedFactory: AnimatedMediaEngineFactory,
    private val settingsReady: () -> Boolean = { true },
    private val settings: () -> ViewerSettings = { ViewerSettings() },
) {
    var animated: AnimatedMediaEngine? = null
        private set
    private var foreground = false
    private var closed = false

    fun select(source: MediaTile?) {
        if (closed) return
        val animatedSource = source?.takeIf { it.mayAnimate() }
        if (animatedSource != null && animated == null) {
            animated = animatedFactory.create().also {
                it.setAutoplay(settings().animatedAutoplay)
                it.setDoubleTapZoom(settings().doubleTapZoom, settings().doubleTapSteps)
                it.setForeground(foreground)
            }
        }
        animated?.select(animatedSource)
    }

    fun settingsChanged() {
        if (closed || !settingsReady()) return
        val current = settings()
        animated?.setAutoplay(current.animatedAutoplay)
        animated?.setDoubleTapZoom(current.doubleTapZoom, current.doubleTapSteps)
    }

    fun setForeground(active: Boolean) {
        if (closed) return
        foreground = active
        animated?.setForeground(active)
    }

    fun pause() {
        if (closed) return
        animated?.pause()
    }

    fun close() {
        if (closed) return
        closed = true
        animated?.close()
    }

    fun trimMemory() {
        if (closed) return
        animated?.trimMemory()
    }
}
