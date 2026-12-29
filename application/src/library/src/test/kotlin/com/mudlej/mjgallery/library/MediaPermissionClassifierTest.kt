package com.mudlej.mjgallery.library

import android.Manifest
import com.mudlej.mjgallery.domain.media.MediaAccessScope
import com.mudlej.mjgallery.domain.media.MediaGrant
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class MediaPermissionClassifierTest {
    @Test
    fun `api 30 through 32 use the shared grant for images only`() {
        for (sdk in 30..32) {
            assertEquals(MediaAccessScope(MediaGrant.FULL, MediaGrant.DENIED), classifyMediaAccess(sdk, true, false))
            assertEquals(MediaAccessScope(MediaGrant.DENIED, MediaGrant.DENIED), classifyMediaAccess(sdk, false, true))
        }
    }

    @Test
    fun `api 33 ignores selected and api 34 uses it as the fallback`() {
        assertEquals(MediaAccessScope(MediaGrant.DENIED, MediaGrant.DENIED), classifyMediaAccess(33, false, true))
        assertEquals(MediaAccessScope(MediaGrant.FULL, MediaGrant.DENIED), classifyMediaAccess(34, true, true))
        assertEquals(MediaAccessScope(MediaGrant.SELECTED, MediaGrant.DENIED), classifyMediaAccess(36, false, true))
    }

    @Test
    fun `launcher asks for images only and adds selected permission on api 34`() {
        assertArrayEquals(
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE),
            permissionsForMediaAccessRequest(32, setOf(MediaAccessKind.IMAGE)),
        )
        assertArrayEquals(
            arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
            ),
            permissionsForMediaAccessRequest(34, setOf(MediaAccessKind.IMAGE)),
        )
    }
}
