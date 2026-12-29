package com.mudlej.mjgallery.integration

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import arrow.core.Either
import com.mudlej.mjgallery.domain.media.AlbumId
import com.mudlej.mjgallery.domain.media.EditSubject
import com.mudlej.mjgallery.domain.media.MediaKey
import com.mudlej.mjgallery.domain.media.MediaKind
import com.mudlej.mjgallery.domain.media.MediaTile
import com.mudlej.mjgallery.domain.media.ShareLock
import com.mudlej.mjgallery.feature.editor.EditorEligibility
import com.mudlej.mjgallery.library.HiddenMedia
import com.mudlej.mjgallery.library.MediaManagementGateway
import com.mudlej.mjgallery.library.MediaPermissionGateway
import com.mudlej.mjgallery.library.MediaStoreFailure
import com.mudlej.mjgallery.library.MediaStoreGateway
import com.mudlej.mjgallery.library.MountedVolumeGateway
import com.mudlej.mjgallery.library.ShareLockStore
import com.mudlej.mjgallery.library.TimelineReaderFailure
import com.mudlej.mjgallery.media.edit.EditInbox
import com.mudlej.mjgallery.media.edit.ImportOutcome
import com.mudlej.mjgallery.media.edit.ImportProgress
import com.mudlej.mjgallery.media.edit.ImportRefusal
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ExternalEditSources @Inject constructor(
    @ApplicationContext private val context: Context,
    private val media: MediaStoreGateway,
    private val permissions: MediaPermissionGateway,
    private val management: MediaManagementGateway,
    private val mounts: MountedVolumeGateway,
    private val eligibility: EditorEligibility,
    internal val hidden: HiddenMedia,
    private val locks: ShareLockStore,
    val inbox: EditInbox,
) {
    suspend fun resolve(uri: Uri?): ExternalEditOutcome = resolver(uri).resolve(uri?.editUri())

    suspend fun view(uri: Uri?, secure: Boolean = false, picked: Boolean = false): ViewTarget {
        if (picked && (uri == null || pickedHidden(uri))) return ViewTarget.Refused
        val outcome = ExternalEditResolver(ownEditAuthorities(context.packageName), Source(uri), { true })
            .resolve(uri?.editUri())
        val tile = ((outcome as? ExternalEditOutcome.Open)?.item as? EditSubject.Library)?.tile
        if (tile == null) {
            val unsupported = outcome is ExternalEditOutcome.Refused && outcome.reason == ExternalEditRefusal.UNSUPPORTED
            return if (unsupported) ViewTarget.Refused else ViewTarget.Outside
        }
        val relative = (media.queryExact(tile.key) as? Either.Right)?.value?.relativePath
        val hiddenNow = hidden.isHidden(tile.key, relative?.let { AlbumId(tile.key.volumeName, it) })
        val lock = if (secure) locks.current() else null
        return libraryViewTarget(tile, relative, hiddenNow, lock, secure, picked)
    }

    suspend fun newest(): Uri? = withContext(Dispatchers.IO) {
        try {
            newestIn(CAMERA_FOLDER) ?: newestIn(null)
        } catch (error: RuntimeException) {
            if (error is CancellationException) throw error
            null
        }
    }

    private suspend fun pickedHidden(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.VOLUME_NAME, MediaStore.MediaColumns.RELATIVE_PATH,
                MediaStore.MediaColumns.DATE_ADDED), null, null, null).let(::checkNotNull).use { cursor ->
                check(cursor.moveToFirst())
                val volume = cursor.getString(0)
                val key = checkNotNull(MediaKey.create(volume, MediaKind.IMAGE, ContentUris.parseId(uri)).getOrNull())
                val album = cursor.getString(1)?.let { AlbumId(volume, it) }
                checkNotNull(hidden.isMarkedHidden(key, cursor.getLong(2), album).getOrNull())
            }
        } catch (error: RuntimeException) {
            if (error is CancellationException) throw error
            true
        }
    }

    private suspend fun newestIn(folder: String?): Uri? = context.contentResolver.query(
        MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL),
        arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.VOLUME_NAME,
            MediaStore.MediaColumns.RELATIVE_PATH, MediaStore.MediaColumns.DATE_ADDED),
        "${MediaStore.Files.FileColumns.MEDIA_TYPE} = ${MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE}" +
            if (folder == null) "" else " AND ${MediaStore.MediaColumns.RELATIVE_PATH} = ?",
        folder?.let { arrayOf(it) },
        "${MediaStore.MediaColumns.DATE_ADDED} DESC, ${MediaStore.MediaColumns._ID} DESC",
    ).let(::checkNotNull).use { cursor ->
        while (cursor.moveToNext()) {
            val id = cursor.getLong(0)
            val volume = cursor.getString(1) ?: continue
            val key = MediaKey.create(volume, MediaKind.IMAGE, id).getOrNull() ?: continue
            val album = cursor.getString(2)?.let { AlbumId(volume, it) }
            if (checkNotNull(hidden.isMarkedHidden(key, cursor.getLong(3), album).getOrNull())) continue
            return@use MediaStore.Images.Media.getContentUri(volume, id)
        }
        null
    }

    suspend fun import(uri: Uri, slot: String, progress: ImportProgress): ExternalEditOutcome =
        when (val imported = inbox.import(uri, slot, progress = progress)) {
            is ImportOutcome.Refused -> ExternalEditOutcome.Refused(imported.reason.refusal(), imported.capBytes)
            is ImportOutcome.Imported -> resolver(null).check(imported.subject)
        }

    private fun resolver(uri: Uri?) = ExternalEditResolver(ownEditAuthorities(context.packageName), Source(uri), eligibility::canEdit)

    private inner class Source(private val uri: Uri?) : ExternalEditSource {
        override suspend fun access() = permissions.currentScope().let { EditAccess(management.requiresGrant(), it.images) }

        override suspend fun documentMediaUri(): EditUri? = withContext(Dispatchers.IO) {
            try {
                uri?.let { MediaStore.getMediaUri(context, it) }?.editUri()
            } catch (_: RuntimeException) {
                null
            }
        }

        @Suppress("DEPRECATION")
        override suspend fun fileMediaUri(path: String): FileLookup = withContext(Dispatchers.IO) {
            val canonical = runCatching { java.io.File(path).canonicalPath }.getOrNull()
            if (canonical == null || !canonical.startsWith("/storage/")) return@withContext FileLookup.Outside
            try {
                context.contentResolver.query(
                    MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL),
                    arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.VOLUME_NAME),
                    "${MediaStore.MediaColumns.DATA} = ?",
                    arrayOf(canonical),
                    null,
                )?.use { cursor ->
                    if (!cursor.moveToFirst()) return@use null
                    val volume = cursor.getString(1) ?: return@use null
                    FileLookup.Indexed(EditUri("content", "media", listOf(volume, "file", cursor.getLong(0).toString())))
                } ?: FileLookup.Unindexed
            } catch (_: RuntimeException) {
                FileLookup.Unindexed
            }
        }

        override suspend fun volumes() = mounts.currentSpecificVolumes()

        override suspend fun locate(volume: String, path: MediaPath, id: Long): LocatedMedia? = withContext(Dispatchers.IO) {
            val collection = when (path) {
                MediaPath.IMAGES -> MediaStore.Images.Media.getContentUri(volume, id)
                MediaPath.FILES -> MediaStore.Files.getContentUri(volume, id)
            }
            val projection = path.kind?.let { arrayOf(MediaStore.MediaColumns.VOLUME_NAME) }
                ?: arrayOf(MediaStore.MediaColumns.VOLUME_NAME, MediaStore.Files.FileColumns.MEDIA_TYPE)
            try {
                context.contentResolver.query(collection, projection, null, null, null)?.use { cursor ->
                    if (!cursor.moveToFirst()) return@use null
                    val name = cursor.getString(0) ?: return@use null
                    val kind = path.kind ?: when (cursor.getInt(1)) {
                        MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE -> MediaKind.IMAGE
                        else -> null
                    }
                    LocatedMedia(name, kind)
                }
            } catch (_: RuntimeException) {
                null
            }
        }

        override suspend fun row(key: MediaKey): EditRow = when (val exact = media.queryExact(key)) {
            is Either.Left -> if (exact.value is MediaStoreFailure.PermissionDenied) EditRow.Denied else EditRow.Missing
            is Either.Right -> exact.value?.let { row ->
                val rowKey = MediaKey.create(row.volumeName, row.kind, row.mediaStoreId).getOrNull() ?: return EditRow.Missing
                EditRow.Found(MediaTile(rowKey, row.displayName, row.mimeType, row.width, row.height, row.durationMillis,
                    row.timelineInstant, row.dateAdded, row.generationModified, row.size), active = !row.isPending && !row.isTrashed)
            } ?: EditRow.Missing
        }
    }
}

private const val CAMERA_FOLDER = "DCIM/Camera/"

private fun Uri.editUri() = EditUri(scheme, authority, pathSegments.orEmpty())

sealed interface ViewTarget {
    data class Library(val tile: MediaTile, val album: AlbumId?) : ViewTarget
    data object Outside : ViewTarget
    data object Refused : ViewTarget
}

internal fun libraryViewTarget(
    tile: MediaTile,
    relativePath: String?,
    hidden: Either<TimelineReaderFailure, Boolean>,
    lock: ShareLock?,
    secure: Boolean,
    picked: Boolean = false,
): ViewTarget {
    val album = relativePath?.let { AlbumId(tile.key.volumeName, it) }
    val isHidden = hidden.fold({ true }, { it })
    if (isHidden) return if (secure || picked) ViewTarget.Refused else ViewTarget.Outside
    if (!secure) return ViewTarget.Library(tile, album)
    val locked = when (lock) {
        is ShareLock.Items -> tile.key in lock.keys
        is ShareLock.Album -> album == lock.album
        is ShareLock.Folder -> tile.key.volumeName == lock.folder.volumeName &&
            relativePath?.startsWith(lock.folder.relativePath) == true
        null -> false
    }
    return if (locked) ViewTarget.Refused else ViewTarget.Outside
}

internal fun ImportRefusal.refusal() = when (this) {
    ImportRefusal.TOO_LARGE -> ExternalEditRefusal.TOO_LARGE
    ImportRefusal.NO_SPACE -> ExternalEditRefusal.NO_SPACE
    ImportRefusal.FORMAT -> ExternalEditRefusal.FORMAT
    ImportRefusal.FAILED -> ExternalEditRefusal.PROVIDER_FAILED
    ImportRefusal.STALLED -> ExternalEditRefusal.PROVIDER_STALLED
}
