package com.example.data

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import androidx.compose.runtime.Immutable
import com.example.camera.MotionPhotoCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class MediaScope { NIMZZ, PHONE }

@Immutable
data class MediaItem(
    val id: Long,
    val uri: Uri,
    val isVideo: Boolean,
    val displayName: String,
    val takenAtMs: Long,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val isLivePhoto: Boolean = false
)

object MediaRepository {

    private const val ALBUM_NAME = "Nimzz Camera"

    fun readPermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(
                android.Manifest.permission.READ_MEDIA_IMAGES,
                android.Manifest.permission.READ_MEDIA_VIDEO
            )
        } else {
            arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    fun hasPhoneAccess(context: Context): Boolean {
        return readPermissions().all {
            androidx.core.content.ContextCompat.checkSelfPermission(context, it) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
        }
    }

    suspend fun loadAll(
        context: Context,
        scope: MediaScope = MediaScope.NIMZZ
    ): List<MediaItem> = withContext(Dispatchers.IO) {
        val resolver = context.applicationContext.contentResolver
        val images = queryImages(resolver, scope)
        val videos = queryVideos(resolver, scope)
        (images + videos).sortedByDescending { it.takenAtMs }
    }

    suspend fun latest(context: Context): MediaItem? = loadAll(context).firstOrNull()

    private fun albumSelection(scope: MediaScope): Pair<String, Array<String>> {
        return if (scope == MediaScope.PHONE) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?" to arrayOf("DCIM/%")
            } else {
                "${MediaStore.MediaColumns.DATA} LIKE ?" to arrayOf("%/DCIM/%")
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?" to arrayOf("%$ALBUM_NAME%")
        } else {
            "${MediaStore.MediaColumns.DATA} LIKE ?" to arrayOf("%/$ALBUM_NAME/%")
        }
    }

    private fun queryImages(resolver: ContentResolver, scope: MediaScope): List<MediaItem> {
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
            MediaStore.Images.Media.SIZE
        )
        val (selection, args) = albumSelection(scope)
        val out = ArrayList<MediaItem>()
        try {
            resolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                args,
                "${MediaStore.Images.Media.DATE_ADDED} DESC"
            )?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val addedCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                val takenCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_TAKEN)
                val wCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
                val hCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)
                val sizeCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
                while (c.moveToNext()) {
                    val id = c.getLong(idCol)
                    val name = c.getString(nameCol) ?: ""
                    val taken = c.getLong(takenCol).takeIf { it > 0L } ?: (c.getLong(addedCol) * 1000L)
                    out += MediaItem(
                        id = id,
                        uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id),
                        isVideo = false,
                        displayName = name,
                        takenAtMs = taken,
                        durationMs = 0L,
                        width = c.getInt(wCol),
                        height = c.getInt(hCol),
                        sizeBytes = c.getLong(sizeCol),
                        isLivePhoto = MotionPhotoCodec.isLikelyLivePhotoName(name)
                    )
                }
            }
        } catch (_: SecurityException) {
        } catch (_: IllegalArgumentException) {
        }
        return out
    }

    private fun queryVideos(resolver: ContentResolver, scope: MediaScope): List<MediaItem> {
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.DATE_TAKEN,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DURATION
        )
        val (selection, args) = albumSelection(scope)
        val out = ArrayList<MediaItem>()
        try {
            resolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                args,
                "${MediaStore.Video.Media.DATE_ADDED} DESC"
            )?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val addedCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                val takenCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_TAKEN)
                val wCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                val hCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
                val sizeCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val durCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                while (c.moveToNext()) {
                    val id = c.getLong(idCol)
                    val taken = c.getLong(takenCol).takeIf { it > 0L } ?: (c.getLong(addedCol) * 1000L)
                    out += MediaItem(
                        id = id,
                        uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id),
                        isVideo = true,
                        displayName = c.getString(nameCol) ?: "",
                        takenAtMs = taken,
                        durationMs = c.getLong(durCol),
                        width = c.getInt(wCol),
                        height = c.getInt(hCol),
                        sizeBytes = c.getLong(sizeCol)
                    )
                }
            }
        } catch (_: SecurityException) {
        } catch (_: IllegalArgumentException) {
        }
        return out
    }

    suspend fun loadThumbnail(
        context: Context,
        uri: Uri,
        isVideo: Boolean,
        maxSide: Int
    ): Bitmap? = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                app.contentResolver.loadThumbnail(uri, Size(maxSide, maxSide), null)
            } else if (isVideo) {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(app, uri)
                    retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                } finally {
                    retriever.release()
                }
            } else {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                app.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                var sample = 1
                val longest = maxOf(bounds.outWidth, bounds.outHeight)
                while (longest / (sample * 2) >= maxSide) sample *= 2
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                app.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            }
        } catch (_: Exception) {
            null
        }
    }
}
