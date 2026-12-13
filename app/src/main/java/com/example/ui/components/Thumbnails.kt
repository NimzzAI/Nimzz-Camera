package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.example.R
import com.example.data.MediaRepository
import com.example.filter.GpuPhotoRenderer
import com.example.model.FilterPreset
import com.example.ui.theme.AnodizedSurface
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

private const val THUMB_SOURCE_SIDE = 256
private const val THUMB_RENDER_SIDE = 256

private object PresetThumbCache {
    val lru = LruCache<String, Bitmap>(64)
}

private fun thumbKey(sourceKey: String, preset: FilterPreset): String {
    return "$sourceKey|${preset.id}|${preset.params.hashCode()}"
}

private fun prepareThumbSource(src: Bitmap): Bitmap {
    val soft = if (src.config == Bitmap.Config.HARDWARE) {
        src.copy(Bitmap.Config.ARGB_8888, false) ?: src
    } else {
        src
    }
    val longest = max(soft.width, soft.height)
    if (longest <= THUMB_SOURCE_SIDE) return soft
    val scale = THUMB_SOURCE_SIDE.toFloat() / longest
    return Bitmap.createScaledBitmap(
        soft,
        max(1, (soft.width * scale).roundToInt()),
        max(1, (soft.height * scale).roundToInt()),
        true
    )
}

@Composable
fun rememberPresetThumbnails(
    source: Bitmap?,
    sourceKey: String,
    presets: List<FilterPreset>
): Map<String, ImageBitmap> {
    val result = remember(sourceKey, presets) {
        mutableStateMapOf<String, ImageBitmap>().also { map ->
            presets.forEach { preset ->
                PresetThumbCache.lru.get(thumbKey(sourceKey, preset))?.let {
                    map[preset.id] = it.asImageBitmap()
                }
            }
        }
    }
    LaunchedEffect(sourceKey, presets, source) {
        val src = source ?: return@LaunchedEffect
        val small = withContext(Dispatchers.Default) { prepareThumbSource(src) }
        for (preset in presets) {
            if (result.containsKey(preset.id)) continue
            val key = thumbKey(sourceKey, preset)
            val rendered = try {
                GpuPhotoRenderer.renderBitmap(small, preset.params, THUMB_RENDER_SIDE)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
            if (rendered != null) {
                PresetThumbCache.lru.put(key, rendered)
                result[preset.id] = rendered.asImageBitmap()
            }
        }
    }
    return result
}

class ThumbSource(val bitmap: Bitmap, val key: String)

@Composable
fun rememberLatestThumbSource(latestUri: Uri?, latestIsVideo: Boolean): ThumbSource? {
    val context = LocalContext.current
    val state = produceState<ThumbSource?>(null, latestUri, latestIsVideo) {
        val real = if (latestUri != null) {
            var bmp = MediaRepository.loadThumbnail(context, latestUri, latestIsVideo, 320)
            if (bmp == null) {
                delay(700L)
                bmp = MediaRepository.loadThumbnail(context, latestUri, latestIsVideo, 320)
            }
            bmp
        } else {
            null
        }
        value = if (real != null) {
            ThumbSource(real, "media:$latestUri")
        } else {
            val sample = withContext(Dispatchers.IO) {
                BitmapFactory.decodeResource(context.resources, R.drawable.filter_sample)
            }
            if (sample != null) ThumbSource(sample, "sample") else null
        }
    }
    return state.value
}

@Composable
fun MediaThumb(
    uri: Uri?,
    isVideo: Boolean,
    modifier: Modifier = Modifier,
    maxSide: Int = 320,
    contentDescription: String? = null
) {
    val context = LocalContext.current
    var bitmap by remember(uri) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(uri) {
        bitmap = null
        if (uri != null) {
            var loaded = MediaRepository.loadThumbnail(context, uri, isVideo, maxSide)
            if (loaded == null) {
                delay(700L)
                loaded = MediaRepository.loadThumbnail(context, uri, isVideo, maxSide)
            }
            bitmap = loaded?.asImageBitmap()
        }
    }
    Box(modifier = modifier.background(AnodizedSurface)) {
        bitmap?.let {
            Image(
                bitmap = it,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
