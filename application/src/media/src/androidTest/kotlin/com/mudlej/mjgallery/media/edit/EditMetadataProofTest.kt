package com.mudlej.mjgallery.media.edit

import android.graphics.Bitmap
import android.graphics.ColorSpace
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mudlej.mjgallery.domain.media.EditMetadataPolicy
import com.mudlej.mjgallery.media.privacy.ImageContainer
import com.mudlej.mjgallery.media.privacy.PrivacyRejected
import com.mudlej.mjgallery.media.privacy.verifyCleanImage
import java.io.FileOutputStream
import java.io.RandomAccessFile
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EditMetadataProofTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val stills = StillFixtures(context)

    @After fun cleanUp() {
        stills.cleanUp()
    }

    @Test fun bitmapCompressWithoutAnExifPassWritesOnlyAllowlistedStructures() {
        val spaces = listOf(ColorSpace.Named.SRGB, ColorSpace.Named.DISPLAY_P3)
        for (space in spaces) for (output in StillOutput.entries.filter { it.format != null }) for (alpha in listOf(false, true)) {
            val bitmap = Bitmap.createBitmap(96, 64, Bitmap.Config.ARGB_8888, alpha, ColorSpace.get(space))
            bitmap.setPixels(stills.noise(96, 64, 3, alpha), 0, 96, 0, 0, 96, 64)
            val file = stills.file("proof-${output.name}-${space.name}-$alpha.${output.extension}")
            FileOutputStream(file).use { assertTrue(bitmap.compress(checkNotNull(output.format), output.quality, it)) }
            bitmap.recycle()
            val container = ImageContainer.entries.first { it.mimeType == output.mimeType }
            try {
                verifyCleanImage(file, container)
            } catch (rejected: PrivacyRejected) {
                fail("$output $space alpha=$alpha: ${rejected.message}")
            }
        }
    }
}
