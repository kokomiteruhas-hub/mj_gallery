package com.mudlej.mjgallery.media.details

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.AssetFileDescriptor
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import com.mudlej.mjgallery.domain.media.CameraDetails
import com.mudlej.mjgallery.domain.media.LocationDetails
import com.mudlej.mjgallery.domain.media.MediaKey
import com.mudlej.mjgallery.domain.media.MediaKind
import com.mudlej.mjgallery.domain.media.ProbedMetadata
import com.mudlej.mjgallery.domain.media.parseExifDateTime
import com.mudlej.mjgallery.media.contentUri
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.FileNotFoundException
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

interface MediaMetadataProbe {
    suspend fun probe(key: MediaKey): ProbedMetadata?
}

internal class AndroidMediaMetadataProbe @Inject constructor(
    @ApplicationContext private val context: Context,
) : MediaMetadataProbe {
    override suspend fun probe(key: MediaKey): ProbedMetadata? = withContext(Dispatchers.IO) {
        val uri = key.contentUri()
        val located = context.checkSelfPermission(Manifest.permission.ACCESS_MEDIA_LOCATION) == PackageManager.PERMISSION_GRANTED
        val original = if (located) open(MediaStore.setRequireOriginal(uri)) else null
        val asset = original ?: open(uri) ?: return@withContext null
        currentCoroutineContext().ensureActive()
        val trusted = original != null
        asset.use {
            val probed = when (key.kind) {
                MediaKind.IMAGE -> image(it, trusted)
                MediaKind.VIDEO -> null
            } ?: return@withContext null
            if (located) probed else probed.copy(location = LocationDetails.PermissionNeeded)
        }
    }

    private fun open(uri: Uri): AssetFileDescriptor? = try {
        val options = Bundle().apply {
            if (Build.VERSION.SDK_INT >= 31) putBoolean(MediaStore.EXTRA_ACCEPT_ORIGINAL_MEDIA_FORMAT, true)
        }
        context.contentResolver.openTypedAssetFileDescriptor(uri, "*/*", options)
    } catch (_: FileNotFoundException) {
        null
    } catch (_: SecurityException) {
        null
    } catch (_: UnsupportedOperationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun image(asset: AssetFileDescriptor, trusted: Boolean): ProbedMetadata? {
        val exif = try {
            if (asset.startOffset != 0L) return null
            ExifInterface(asset.fileDescriptor)
        } catch (_: IOException) {
            return null
        } catch (_: RuntimeException) {
            return null
        }
        fun text(tag: String) = exif.getAttribute(tag)?.trim()?.takeIf { it.isNotEmpty() }
        fun positive(tag: String) = exif.getAttributeDouble(tag, -1.0).takeIf { it > 0.0 && it.isFinite() }
        val camera = CameraDetails(
            make = text(ExifInterface.TAG_MAKE),
            model = text(ExifInterface.TAG_MODEL),
            lens = text("LensModel"),
            fNumber = positive(ExifInterface.TAG_F_NUMBER),
            exposureSeconds = positive(ExifInterface.TAG_EXPOSURE_TIME),
            iso = exif.getAttributeInt(ExifInterface.TAG_ISO_SPEED_RATINGS, 0).takeIf { it > 0 },
            focalLengthMm = positive(ExifInterface.TAG_FOCAL_LENGTH),
            focalLength35Mm = exif.getAttributeInt(ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM, 0).takeIf { it > 0 },
        )
        val location = if (trusted) exifCoordinates(text(ExifInterface.TAG_GPS_LATITUDE), text(ExifInterface.TAG_GPS_LATITUDE_REF),
            text(ExifInterface.TAG_GPS_LONGITUDE), text(ExifInterface.TAG_GPS_LONGITUDE_REF)) else null
        return ProbedMetadata(
            recorded = parseExifDateTime(text(ExifInterface.TAG_DATETIME_ORIGINAL), text(ExifInterface.TAG_OFFSET_TIME_ORIGINAL)),
            orientation = exifOrientation(exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_UNDEFINED)),
            camera = camera,
            location = location,
        )
    }

}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class MediaMetadataProbeModule {
    @Binds abstract fun bindMediaMetadataProbe(probe: AndroidMediaMetadataProbe): MediaMetadataProbe
}
