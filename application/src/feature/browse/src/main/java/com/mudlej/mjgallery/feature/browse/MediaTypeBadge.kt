package com.mudlej.mjgallery.feature.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mudlej.mjgallery.design.MjMediaOverlay
import com.mudlej.mjgallery.domain.media.MediaKind
import com.mudlej.mjgallery.domain.media.MediaTile
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

val LocalMediaTypeBadges = staticCompositionLocalOf { true }

internal enum class MediaBadge { GIF }

internal fun MediaTile.badge(enabled: Boolean): MediaBadge? = when {
    !enabled -> null
    gif -> MediaBadge.GIF
    else -> null
}

@Composable
internal fun MediaTypeBadge(tile: MediaTile, modifier: Modifier = Modifier) {
    if (tile.badge(LocalMediaTypeBadges.current) == null) return
    Row(
        modifier = modifier
            .padding(6.dp)
            .background(MjMediaOverlay.container, RoundedCornerShape(50))
            .padding(horizontal = 7.dp, vertical = 2.dp)
            .clearAndSetSemantics {}
            .testTag("timeline-gif"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "GIF",
            color = MjMediaOverlay.content,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
        )
    }
}

private val MediaTile.gif get() = mimeType == "image/gif"

@Composable
internal fun mediaTypeDescription(tile: MediaTile, isolatedName: String): String = when {
    tile.gif -> stringResource(R.string.browse_timeline_gif_description, isolatedName)
    else -> isolatedName
}

@Composable
internal fun withMediaDetails(tile: MediaTile, description: String): String {
    val kind = if (tile.key.kind == MediaKind.IMAGE && !tile.gif) stringResource(R.string.browse_media_photo) else null
    val date = if (tile.timelineInstant > 0L) localCaptureDateTime(tile.timelineInstant) else null
    var text = description
    if (kind != null) text = stringResource(R.string.browse_media_detail, text, kind)
    if (date != null) text = stringResource(R.string.browse_media_detail, text, date)
    return text
}

@Composable
private fun localCaptureDateTime(instant: Long): String {
    val locale = LocalConfiguration.current.locales[0]
    return remember(instant, locale) { captureDateFormat(locale).format(Date(instant)) }
}

private val captureDateFormats = ThreadLocal<Pair<Locale, DateFormat>>()

private fun captureDateFormat(locale: Locale): DateFormat {
    captureDateFormats.get()?.takeIf { it.first == locale }?.let { return it.second }
    val format = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
    captureDateFormats.set(locale to format)
    return format
}
