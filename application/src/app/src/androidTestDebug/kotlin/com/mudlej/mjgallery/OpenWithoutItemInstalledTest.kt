package com.mudlej.mjgallery

import android.Manifest
import android.app.Activity
import android.content.ContentUris
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.MediaStore
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.mudlej.mjgallery.domain.media.MediaKey
import com.mudlej.mjgallery.domain.media.MediaKind
import com.mudlej.mjgallery.feature.viewer.viewerRequest
import com.mudlej.mjgallery.library.HiddenMedia
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OpenWithoutItemInstalledTest {
    @get:Rule val mediaManagement = MediaManagementGrantRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val device = UiDevice.getInstance(instrumentation)
    private val resolver = context.contentResolver
    private val token = "OpenWithoutItem${System.nanoTime()}"
    private val created = mutableListOf<Uri>()

    @Before fun grant() {
        val permissions = if (Build.VERSION.SDK_INT >= 33) {
            listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
        } else {
            listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        permissions.forEach { instrumentation.uiAutomation.grantRuntimePermission(context.packageName, it) }
    }

    @After fun clean() {
        finishAll()
        created.forEach { runCatching { resolver.delete(it, null, null) } }
    }

    @Test fun cameraReviewsOpenTheNewestItem() {
        val photo = key(photo(1), MediaKind.IMAGE)
        listOf(MediaStore.ACTION_REVIEW, "com.android.camera.action.REVIEW").forEach { action ->
            open(action)
            assertTrue("$action must open the newest photo", await { shownItem() == photo })
            finishAll()
        }
        open("com.android.camera.action.REVIEW")
    }

    @Test fun androidOffersTheGalleryWhenNoItemIsNamed() {
        val browser = Intent(Intent.ACTION_VIEW).addCategory(Intent.CATEGORY_BROWSABLE)
        val requests = listOf(MediaStore.ACTION_REVIEW, MediaStore.ACTION_REVIEW_SECURE, "com.android.camera.action.REVIEW", Intent.ACTION_VIEW)
            .map(::Intent) + browser
        for (request in requests) for (type in listOf("image/jpeg", "image/*")) {
            val offered = context.packageManager
                .queryIntentActivities(request.setType(type).setPackage(context.packageName), PackageManager.MATCH_DEFAULT_ONLY)
                .map { it.activityInfo.name }
            assertEquals("$request", listOf(OpenIntentActivity::class.java.name), offered)
        }
    }

    @Test fun recreatingKeepsThePhotoOnScreenWhenANewerOneArrives() {
        assumeTrue(Build.VERSION.SDK_INT >= 31)
        photo(1)
        withoutMediaManagement()
        ActivityScenario.launch<OpenIntentActivity>(intent(MediaStore.ACTION_REVIEW)).use { scenario ->
            assertTrue(device.wait(Until.hasObject(By.textContains("$token-1")), 10_000))
            photo(2)
            scenario.recreate()
            assertTrue("The same photo must stay", device.wait(Until.hasObject(By.textContains("$token-1")), 10_000))
        }
    }

    @Test fun aPhotoHiddenWhileOnScreenDoesNotComeBackWhenRecreated() {
        assumeTrue(Build.VERSION.SDK_INT >= 31)
        val item = photo(1)
        val hiddenKey = key(item, MediaKind.IMAGE)
        val hidden = hiddenMedia(item)
        open(Intent.ACTION_VIEW)
        assertTrue(await { resumed().singleOrNull() is MainActivity })
        try {
            assertTrue(await { runBlocking { hidden.hide(listOf(hiddenKey)) } == 1 })
            runBlocking { hidden.unhide(listOf(hiddenKey)) }
            finishAll()
            withoutMediaManagement()
            ActivityScenario.launch<OpenIntentActivity>(intent(MediaStore.ACTION_REVIEW)).use { scenario ->
                assertTrue(device.wait(Until.hasObject(By.textContains("$token-1")), 10_000))
                assertEquals(1, runBlocking { hidden.hide(listOf(hiddenKey)) })
                scenario.onActivity { it.recreate() }
                SystemClock.sleep(2_000)
                assertTrue("A hidden photo must close", resumed().isEmpty())
            }
        } finally {
            runBlocking { hidden.unhide(listOf(hiddenKey)) }
        }
    }

    @Test fun aCameraReviewPrefersTheCameraFolder() {
        val shot = key(photo(1), MediaKind.IMAGE)
        photo(2, "Pictures/$token/")
        open(MediaStore.ACTION_REVIEW)
        assertTrue("A newer photo of another folder must not be opened", await { shownItem() == shot })
    }

    @Test fun aCameraReviewSkipsHiddenItems() {
        val visible = photo(1)
        val shown = key(visible, MediaKind.IMAGE)
        val hiddenKey = key(photo(2), MediaKind.IMAGE)
        val hidden = hiddenMedia(visible)
        open(Intent.ACTION_VIEW)
        assertTrue(await { resumed().singleOrNull() is MainActivity })
        try {
            assertTrue("The new photo must be listed first", await { runBlocking { hidden.hide(listOf(hiddenKey)) } == 1 })
            finishAll()
            open(MediaStore.ACTION_REVIEW)
            await { shownItem() != null }
            assertEquals("A hidden photo must not be opened, on screen: ${resumed()}", shown, shownItem())
        } finally {
            runBlocking { hidden.unhide(listOf(hiddenKey)) }
        }
    }

    @Test fun viewingWithoutAnItemOpensTheGallery() {
        photo(1)
        open(Intent.ACTION_VIEW)
        assertTrue("The gallery must open", await { resumed().singleOrNull() is MainActivity })
    }

    @Test fun aSecureReviewWithoutAnItemShowsNothing() {
        photo(1)
        ActivityScenario.launch<OpenIntentActivity>(intent(MediaStore.ACTION_REVIEW_SECURE)).use { scenario ->
            assertEquals(Lifecycle.State.DESTROYED, scenario.state)
        }
        SystemClock.sleep(1_000)
        assertTrue("Nothing of the app may show", resumed().isEmpty())
    }

    private fun withoutMediaManagement() {
        device.executeShellCommand("appops set --uid ${context.packageName} MANAGE_MEDIA default")
        check(!MediaStore.canManageMedia(context)) { "Media management is still granted" }
    }

    private fun intent(action: String) = Intent(action).setClass(context, OpenIntentActivity::class.java).setType("image/jpeg")

    private fun open(action: String) = context.startActivity(intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    private fun hiddenMedia(item: Uri): HiddenMedia {
        lateinit var hidden: HiddenMedia
        ActivityScenario.launch<OpenIntentActivity>(intent(MediaStore.ACTION_REVIEW_SECURE).setDataAndType(item, "image/jpeg"))
            .use { scenario -> scenario.onActivity { hidden = it.sources.hidden } }
        return hidden
    }

    private fun shownItem(): MediaKey? =
        (resumed().singleOrNull() as? ViewerActivity)?.intent?.getBundleExtra(ViewerActivity.EXTRA_REQUEST)?.viewerRequest()?.item?.key

    private fun key(uri: Uri, kind: MediaKind) = MediaKey.create("external_primary", kind, ContentUris.parseId(uri)).getOrNull()!!

    private fun photo(number: Int, folder: String = "DCIM/Camera/"): Uri = publish(MediaStore.Images.Media.getContentUri("external_primary"),
        "$token-$number.jpg", "image/jpeg", folder) { uri ->
        resolver.openOutputStream(uri)!!.use { output ->
            val image = Bitmap.createBitmap(60, 40, Bitmap.Config.ARGB_8888)
            try { image.eraseColor(0xFF3366CC.toInt()); check(image.compress(Bitmap.CompressFormat.JPEG, 90, output)) } finally { image.recycle() }
        }
    }

    private fun publish(collection: Uri, name: String, mime: String, folder: String, write: (Uri) -> Unit): Uri {
        val uri = requireNotNull(resolver.insert(collection, ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.RELATIVE_PATH, folder)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }))
        created += uri
        write(uri)
        check(resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null) == 1)
        return uri
    }

    private fun finishAll() {
        instrumentation.runOnMainSync { open().forEach { it.finish() } }
        await { onMain { open().isEmpty() } }
    }

    private fun open(): List<Activity> = Stage.entries.filter { it != Stage.DESTROYED }
        .flatMap { ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(it) }

    private fun resumed(): List<Activity> =
        onMain { ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).toList() }

    private fun <T> onMain(read: () -> T): T {
        var result: T? = null
        instrumentation.runOnMainSync { result = read() }
        @Suppress("UNCHECKED_CAST")
        return result as T
    }

    private fun await(condition: () -> Boolean): Boolean {
        val deadline = SystemClock.uptimeMillis() + 10_000
        while (SystemClock.uptimeMillis() < deadline) {
            if (condition()) return true
            SystemClock.sleep(50)
        }
        return condition()
    }
}
