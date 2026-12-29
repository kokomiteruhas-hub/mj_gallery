package com.mudlej.mjgallery.media.edit

import kotlin.math.floor

const val VIDEO_FULL_VOLUME = 100
const val VIDEO_MAX_VOLUME = 200

const val VIDEO_MAX_PARTS = 20

data class VideoRange(val startMs: Long, val endMs: Long) {
    init {
        require(startMs >= 0 && endMs > startMs)
    }

    val lengthMs: Long get() = endMs - startMs
}

@JvmInline
value class VideoSpeed(val hundredths: Int) {
    init {
        require(hundredths in STEPS)
    }

    val factor: Double get() = hundredths / 100.0

    fun outputUs(sourceUs: Long): Long = if (hundredths == 100) sourceUs else floor(sourceUs * 100.0 / hundredths).toLong()

    companion object {
        val STEPS = listOf(25, 50, 75, 100, 125, 150, 200, 300, 400)
        val NORMAL = VideoSpeed(100)
    }
}

data class VideoEdit(
    val parts: List<VideoRange>,
    val muted: Boolean = false,
    val volume: Int = VIDEO_FULL_VOLUME,
    val speed: VideoSpeed = VideoSpeed.NORMAL,
) {
    constructor(trimStartMs: Long, trimEndMs: Long, muted: Boolean = false, volume: Int = VIDEO_FULL_VOLUME) :
        this(listOf(VideoRange(trimStartMs, trimEndMs)), muted, volume)

    init {
        require(parts.size in 1..VIDEO_MAX_PARTS && parts.zipWithNext().all { (a, b) -> a.endMs <= b.startMs } &&
            volume in 0..VIDEO_MAX_VOLUME)
    }

    val trimStartMs: Long get() = parts.first().startMs
    val trimEndMs: Long get() = parts.last().endMs
}
