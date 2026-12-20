package com.example.ui.gallery

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.exifinterface.media.ExifInterface
import com.example.R
import com.example.camera.PhotoHistogramData
import com.example.camera.ViewfinderAnalyzer
import com.example.data.MediaItem
import com.example.filter.MediaStorageHelper
import com.example.ui.camera.RgbHistogramGraph
import com.example.ui.theme.AnodizedSurface
import com.example.ui.theme.HairlineTitanium
import com.example.ui.theme.MatteChassis
import com.example.ui.theme.MutedTitanium
import com.example.ui.theme.NimzzReadoutSmall
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OpticalWhite
import com.example.ui.theme.SilverEngraving
import com.example.ui.theme.TelemetryAmber
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private data class PhotoExifDetails(
    val cameraName: String?,
    val exposureSummary: String?,
    val lensSummary: String?,
    val whiteBalance: String?,
    val flashInfo: String?,
    val histogram: PhotoHistogramData?
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotoExifSheet(
    item: MediaItem,
    isLivePhoto: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var details by remember(item.uri) { mutableStateOf<PhotoExifDetails?>(null) }

    LaunchedEffect(item.uri) {
        details = loadPhotoExifDetails(context, item.uri)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MatteChassis,
        contentColor = OpticalWhite,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 12.dp)
                    .size(width = 40.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(HairlineTitanium)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = stringResource(R.string.exif_title),
                style = MaterialTheme.typography.headlineSmall,
                color = OpticalWhite
            )

            val loaded = details
            if (loaded == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(100.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = OpticalWhite,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(26.dp)
                    )
                }
            } else {
                loaded.histogram?.let { hist ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(AnodizedSurface)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.exif_histogram),
                                style = MaterialTheme.typography.labelMedium,
                                color = SilverEngraving
                            )
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "SH %.1f%%  •  HI %.1f%%",
                                    hist.shadowClipPercent,
                                    hist.highlightClipPercent
                                ),
                                style = NimzzReadoutSmall,
                                color = if (hist.highlightClipPercent > 3f) TelemetryAmber else MutedTitanium
                            )
                        }
                        RgbHistogramGraph(
                            data = hist,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(72.dp)
                        )
                    }
                }

                val unknown = stringResource(R.string.exif_unknown)
                val mb = item.sizeBytes / (1024f * 1024f)
                val mp = (item.width.toLong() * item.height.toLong()) / 1_000_000f
                val dims = if (item.width > 0 && item.height > 0) {
                    String.format(Locale.US, "%d×%d (%.1f MP)", item.width, item.height, mp)
                } else {
                    unknown
                }
                val dateText = SimpleDateFormat("d MMM yyyy, HH:mm:ss", Locale.getDefault())
                    .format(Date(item.takenAtMs))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(AnodizedSurface)
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    ExifInfoRow(
                        label = stringResource(R.string.exif_type),
                        value = stringResource(if (isLivePhoto) R.string.exif_type_live else R.string.exif_type_photo),
                        highlight = isLivePhoto,
                        showDivider = true
                    )
                    ExifInfoRow(
                        label = stringResource(R.string.exif_camera),
                        value = loaded.cameraName ?: unknown,
                        showDivider = true
                    )
                    ExifInfoRow(
                        label = stringResource(R.string.exif_exposure),
                        value = loaded.exposureSummary ?: unknown,
                        showDivider = true
                    )
                    ExifInfoRow(
                        label = stringResource(R.string.exif_lens),
                        value = loaded.lensSummary ?: unknown,
                        showDivider = true
                    )
                    ExifInfoRow(
                        label = stringResource(R.string.exif_wb),
                        value = loaded.whiteBalance ?: unknown,
                        showDivider = true
                    )
                    ExifInfoRow(
                        label = stringResource(R.string.exif_flash),
                        value = loaded.flashInfo ?: unknown,
                        showDivider = true
                    )
                    ExifInfoRow(
                        label = stringResource(R.string.exif_resolution),
                        value = dims,
                        showDivider = true
                    )
                    ExifInfoRow(
                        label = stringResource(R.string.exif_file_size),
                        value = String.format(Locale.US, "%.2f MB", mb),
                        showDivider = true
                    )
                    ExifInfoRow(
                        label = stringResource(R.string.exif_date),
                        value = dateText,
                        showDivider = false
                    )
                }
            }
        }
    }
}

@Composable
private fun ExifInfoRow(
    label: String,
    value: String,
    highlight: Boolean = false,
    showDivider: Boolean
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 11.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = SilverEngraving
            )
            Text(
                text = value,
                style = NimzzReadoutSmall,
                color = if (highlight) TelemetryAmber else OpticalWhite
            )
        }
        if (showDivider) {
            HorizontalDivider(color = HairlineTitanium.copy(alpha = 0.65f))
        }
    }
}

private suspend fun loadPhotoExifDetails(context: Context, uri: Uri): PhotoExifDetails =
    withContext(Dispatchers.IO) {
        val exif = runCatching {
            context.contentResolver.openInputStream(uri)?.use { ExifInterface(it) }
        }.getOrNull()

        val make = exif?.getAttribute(ExifInterface.TAG_MAKE)?.trim().orEmpty()
        val model = exif?.getAttribute(ExifInterface.TAG_MODEL)?.trim().orEmpty()
        val cameraName = when {
            model.isNotEmpty() && make.isNotEmpty() && !model.startsWith(make, ignoreCase = true) -> "$make $model"
            model.isNotEmpty() -> model
            make.isNotEmpty() -> make
            else -> null
        }

        val fNum = exif?.getAttributeDouble(ExifInterface.TAG_F_NUMBER, -1.0)?.takeIf { it > 0.0 }
        val expSec = exif?.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, -1.0)?.takeIf { it > 0.0 }
        val iso = exif?.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)
            ?: exif?.getAttribute(ExifInterface.TAG_ISO_SPEED)

        val expParts = buildList {
            if (fNum != null) add(String.format(Locale.US, "f/%.1f", fNum))
            if (expSec != null) {
                val shutter = if (expSec >= 0.5) {
                    String.format(Locale.US, "%.1fs", expSec)
                } else {
                    "1/${(1.0 / expSec).roundToInt().coerceAtLeast(1)}s"
                }
                add(shutter)
            }
            if (!iso.isNullOrBlank()) add("ISO $iso")
        }

        val focal = exif?.getAttributeDouble(ExifInterface.TAG_FOCAL_LENGTH, -1.0)?.takeIf { it > 0.0 }
        val focal35 = exif?.getAttributeInt(ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM, -1)?.takeIf { it > 0 }
        val lensSummary = when {
            focal != null && focal35 != null -> String.format(Locale.US, "%.1f mm (%d mm eq)", focal, focal35)
            focal != null -> String.format(Locale.US, "%.1f mm", focal)
            else -> null
        }

        val wbVal = exif?.getAttributeInt(ExifInterface.TAG_WHITE_BALANCE, -1)
        val wbText = when (wbVal) {
            ExifInterface.WHITE_BALANCE_AUTO.toInt() -> "Auto"
            ExifInterface.WHITE_BALANCE_MANUAL.toInt() -> "Manual"
            else -> null
        }

        val flashVal = exif?.getAttributeInt(ExifInterface.TAG_FLASH, -1) ?: -1
        val flashText = if (flashVal >= 0) {
            if ((flashVal and 0x1) != 0) "Fired" else "Off"
        } else {
            null
        }

        val thumb = MediaStorageHelper.decodeUriOriented(context, uri, maxDimension = 384)
        val hist = if (thumb != null) {
            try {
                ViewfinderAnalyzer.computeBitmapHistogram(thumb)
            } finally {
                thumb.recycle()
            }
        } else {
            null
        }

        PhotoExifDetails(
            cameraName = cameraName,
            exposureSummary = expParts.takeIf { it.isNotEmpty() }?.joinToString("  •  "),
            lensSummary = lensSummary,
            whiteBalance = wbText,
            flashInfo = flashText,
            histogram = hist
        )
    }

private data class LiveFrameSample(
    val timestampUs: Long,
    val bitmap: Bitmap
)

/**
 * Lets the photographer scrub through every moment of a Live Photo and save any sharp frame
 * as a full standalone still photo (like iPhone "Make Key Photo" & Vivo "Save Frame").
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LivePhotoFramePickerSheet(
    videoFile: File,
    onDismiss: () -> Unit,
    onFrameSaved: (Uri) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var samples by remember(videoFile) { mutableStateOf<List<LiveFrameSample>>(emptyList()) }
    var loading by remember(videoFile) { mutableStateOf(true) }
    var selectedIdx by remember(videoFile) { mutableIntStateOf(0) }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(videoFile) {
        loading = true
        val extracted = extractTimelineFrames(videoFile, frameCount = 12)
        samples = extracted
        selectedIdx = (extracted.size / 2).coerceIn(0, (extracted.size - 1).coerceAtLeast(0))
        loading = false
    }

    DisposableEffect(samples) {
        onDispose {
            samples.forEach { if (!it.bitmap.isRecycled) it.bitmap.recycle() }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MatteChassis,
        contentColor = OpticalWhite,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 12.dp)
                    .size(width = 40.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(HairlineTitanium)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = stringResource(R.string.live_frame_picker_title),
                style = MaterialTheme.typography.headlineSmall,
                color = OpticalWhite
            )

            if (loading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = TelemetryAmber,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(30.dp)
                    )
                }
            } else if (samples.isNotEmpty()) {
                val activeSample = samples[selectedIdx.coerceIn(0, samples.lastIndex)]
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(ObsidianBlack),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = activeSample.bitmap.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                    Text(
                        text = String.format(Locale.US, "%.2fs", activeSample.timestampUs / 1_000_000f),
                        style = NimzzReadoutSmall,
                        color = TelemetryAmber,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp)
                            .clip(CircleShape)
                            .background(ObsidianBlack.copy(alpha = 0.72f))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(samples) { idx, sample ->
                        val isSelected = idx == selectedIdx
                        Box(
                            modifier = Modifier
                                .size(width = 56.dp, height = 70.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .border(
                                    width = if (isSelected) 2.5.dp else 0.75.dp,
                                    color = if (isSelected) TelemetryAmber else HairlineTitanium,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable { selectedIdx = idx }
                        ) {
                            Image(
                                bitmap = sample.bitmap.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(if (saving) HairlineTitanium else TelemetryAmber)
                        .clickable(enabled = !saving) {
                            saving = true
                            scope.launch {
                                val savedUri = extractAndSaveFullFrame(context, videoFile, activeSample.timestampUs)
                                saving = false
                                if (savedUri != null) {
                                    onFrameSaved(savedUri)
                                    onDismiss()
                                }
                            }
                        }
                        .padding(vertical = 13.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.live_frame_save),
                        style = MaterialTheme.typography.labelLarge,
                        color = ObsidianBlack
                    )
                }
            }
        }
    }
}

private suspend fun extractTimelineFrames(videoFile: File, frameCount: Int): List<LiveFrameSample> =
    withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        val out = ArrayList<LiveFrameSample>()
        try {
            retriever.setDataSource(videoFile.absolutePath)
            val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 2000L
            val durUs = (durMs * 1000L).coerceAtLeast(100_000L)
            val count = frameCount.coerceIn(4, 16)
            for (i in 0 until count) {
                val ts = (durUs * i) / (count - 1).coerceAtLeast(1)
                val frame = retriever.getFrameAtTime(ts, MediaMetadataRetriever.OPTION_CLOSEST)
                    ?: retriever.getFrameAtTime(ts, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (frame != null) {
                    out += LiveFrameSample(ts, frame)
                }
            }
        } catch (_: Exception) {
        } finally {
            runCatching { retriever.release() }
        }
        out
    }

private suspend fun extractAndSaveFullFrame(context: Context, videoFile: File, timestampUs: Long): Uri? =
    withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(videoFile.absolutePath)
            val frame = retriever.getFrameAtTime(timestampUs, MediaMetadataRetriever.OPTION_CLOSEST)
                ?: retriever.getFrameAtTime(timestampUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: return@withContext null
            try {
                MediaStorageHelper.saveBitmapToGallery(context, frame, prefix = "NIMZZ_FRAME")
            } finally {
                frame.recycle()
            }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }
