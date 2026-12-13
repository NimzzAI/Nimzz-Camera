package com.example.ui.gallery

import android.app.Activity
import android.app.RecoverableSecurityException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.R
import com.example.data.MediaItem
import com.example.data.MediaRepository
import com.example.ui.components.MediaThumb
import com.example.ui.theme.AnodizedSurface
import com.example.ui.theme.FaIcon
import com.example.ui.theme.HairlineTitanium
import com.example.ui.theme.LeicaCrimson
import com.example.ui.theme.MatteChassis
import com.example.ui.theme.MutedTitanium
import com.example.ui.theme.NimzzReadoutSmall
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OpticalWhite
import com.example.ui.theme.ScrimDark
import com.example.ui.theme.SilverEngraving
import com.example.ui.theme.TelemetryAmber
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun GalleryScreen(
    onBack: () -> Unit,
    onOpenEditor: (Uri?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var viewerIndex by remember { mutableStateOf<Int?>(null) }
    var pendingDelete by remember { mutableStateOf<MediaItem?>(null) }
    var retryDeleteUri by remember { mutableStateOf<Uri?>(null) }

    fun reload() {
        scope.launch {
            val loaded = MediaRepository.loadAll(context)
            items = loaded
            loading = false
            viewerIndex = viewerIndex?.let { idx ->
                if (loaded.isEmpty()) null else idx.coerceIn(0, loaded.size - 1)
            }
        }
    }

    LaunchedEffect(Unit) { reload() }

    val deleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val retry = retryDeleteUri
            if (retry != null) {
                try {
                    context.contentResolver.delete(retry, null, null)
                } catch (_: Exception) {
                }
            }
        }
        retryDeleteUri = null
        reload()
    }

    fun performDelete(item: MediaItem) {
        val resolver = context.contentResolver
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val request = MediaStore.createDeleteRequest(resolver, listOf(item.uri))
            deleteLauncher.launch(IntentSenderRequest.Builder(request.intentSender).build())
            return
        }
        try {
            resolver.delete(item.uri, null, null)
            reload()
        } catch (e: SecurityException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && e is RecoverableSecurityException) {
                retryDeleteUri = item.uri
                deleteLauncher.launch(
                    IntentSenderRequest.Builder(e.userAction.actionIntent.intentSender).build()
                )
            }
        }
    }

    BackHandler {
        if (viewerIndex != null) viewerIndex = null else onBack()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        GalleryGrid(
            items = items,
            loading = loading,
            onBack = onBack,
            onOpenEditor = { onOpenEditor(null) },
            onOpenItem = { viewerIndex = it }
        )

        val index = viewerIndex
        if (index != null && items.isNotEmpty()) {
            MediaViewer(
                items = items,
                startIndex = index,
                onIndexChange = { viewerIndex = it },
                onClose = { viewerIndex = null },
                onShare = { shareItem(context, it) },
                onEdit = { onOpenEditor(it.uri) },
                onDelete = { pendingDelete = it }
            )
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = MatteChassis,
            title = {
                Text(
                    text = stringResource(R.string.gallery_delete_title),
                    color = OpticalWhite
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.gallery_delete_message, target.displayName),
                    color = SilverEngraving
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDelete = null
                        performDelete(target)
                    },
                    modifier = Modifier.testTag("gallery_confirm_delete")
                ) {
                    Text(stringResource(R.string.action_delete), color = LeicaCrimson)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.action_cancel), color = SilverEngraving)
                }
            }
        )
    }
}

@Composable
private fun GalleryGrid(
    items: List<MediaItem>,
    loading: Boolean,
    onBack: () -> Unit,
    onOpenEditor: () -> Unit,
    onOpenItem: (Int) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("gallery_back_button")
                ) {
                    Icon(
                        painter = painterResource(FaIcon.ArrowLeft),
                        contentDescription = stringResource(R.string.action_back),
                        tint = OpticalWhite
                    )
                }
                Column {
                    Text(
                        text = stringResource(R.string.gallery_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = OpticalWhite
                    )
                    if (items.isNotEmpty()) {
                        val photos = items.count { !it.isVideo }
                        val videos = items.size - photos
                        Text(
                            text = stringResource(R.string.gallery_counts, photos, videos),
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedTitanium
                        )
                    }
                }
            }
            IconButton(
                onClick = onOpenEditor,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("gallery_open_editor_button")
            ) {
                Icon(
                    painter = painterResource(FaIcon.WandMagicSparkles),
                    contentDescription = stringResource(R.string.action_open_editor),
                    tint = SilverEngraving,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        Box(modifier = Modifier.weight(1f)) {
            when {
                loading -> CircularProgressIndicator(
                    color = OpticalWhite,
                    strokeWidth = 2.dp,
                    modifier = Modifier.align(Alignment.Center)
                )

                items.isEmpty() -> Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        painter = painterResource(FaIcon.Images),
                        contentDescription = null,
                        tint = MutedTitanium,
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = stringResource(R.string.gallery_empty),
                        style = MaterialTheme.typography.titleMedium,
                        color = OpticalWhite
                    )
                    Text(
                        text = stringResource(R.string.gallery_empty_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedTitanium
                    )
                }

                else -> LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(
                        start = 2.dp,
                        end = 2.dp,
                        top = 2.dp,
                        bottom = 24.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("gallery_grid")
                ) {
                    itemsIndexed(items, key = { _, it -> "${it.isVideo}-${it.id}" }) { index, item ->
                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .clickable { onOpenItem(index) }
                        ) {
                            MediaThumb(
                                uri = item.uri,
                                isVideo = item.isVideo,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (item.isVideo) {
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(5.dp)
                                        .clip(CircleShape)
                                        .background(ScrimDark)
                                        .padding(horizontal = 7.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(FaIcon.Play),
                                        contentDescription = null,
                                        tint = OpticalWhite,
                                        modifier = Modifier.size(9.dp)
                                    )
                                    Text(
                                        text = formatDuration(item.durationMs),
                                        style = NimzzReadoutSmall,
                                        color = OpticalWhite
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaViewer(
    items: List<MediaItem>,
    startIndex: Int,
    onIndexChange: (Int) -> Unit,
    onClose: () -> Unit,
    onShare: (MediaItem) -> Unit,
    onEdit: (MediaItem) -> Unit,
    onDelete: (MediaItem) -> Unit
) {
    val pagerState = rememberPagerState(
        initialPage = startIndex.coerceIn(0, items.size - 1),
        pageCount = { items.size }
    )
    var playingId by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(pagerState.currentPage) {
        playingId = null
        onIndexChange(pagerState.currentPage)
    }

    val current = items[pagerState.currentPage.coerceIn(0, items.size - 1)]

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .testTag("gallery_viewer")
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            key = { items[it].let { m -> "${m.isVideo}-${m.id}" } }
        ) { page ->
            val item = items[page]
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                if (!item.isVideo) {
                    AsyncImage(
                        model = item.uri,
                        contentDescription = item.displayName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } else if (playingId == item.id && pagerState.currentPage == page) {
                    AndroidView(
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                val controller = MediaController(ctx)
                                controller.setAnchorView(this)
                                setMediaController(controller)
                                setVideoURI(item.uri)
                                setOnPreparedListener { start() }
                                setOnCompletionListener { playingId = null }
                            }
                        },
                        onRelease = { it.stopPlayback() },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    MediaThumb(
                        uri = item.uri,
                        isVideo = true,
                        maxSide = 720,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(ScrimDark)
                            .border(1.dp, OpticalWhite.copy(alpha = 0.8f), CircleShape)
                            .clickable { playingId = item.id }
                            .testTag("gallery_play_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(FaIcon.Play),
                            contentDescription = stringResource(R.string.action_play),
                            tint = OpticalWhite,
                            modifier = Modifier
                                .padding(start = 4.dp)
                                .size(28.dp)
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .background(ScrimDark)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("gallery_viewer_close")
                ) {
                    Icon(
                        painter = painterResource(FaIcon.ArrowLeft),
                        contentDescription = stringResource(R.string.action_back),
                        tint = OpticalWhite
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = formatTaken(current.takenAtMs),
                        style = MaterialTheme.typography.titleSmall,
                        color = OpticalWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${pagerState.currentPage + 1} / ${items.size}",
                        style = NimzzReadoutSmall,
                        color = MutedTitanium
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(ScrimDark)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = describeMedia(current),
                style = NimzzReadoutSmall,
                color = SilverEngraving
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ViewerAction(
                    icon = FaIcon.ShareNodes,
                    label = stringResource(R.string.action_share),
                    onClick = { onShare(current) },
                    tag = "gallery_share_button"
                )
                if (!current.isVideo) {
                    ViewerAction(
                        icon = FaIcon.WandMagicSparkles,
                        label = stringResource(R.string.action_edit),
                        onClick = { onEdit(current) },
                        tag = "gallery_edit_button"
                    )
                }
                ViewerAction(
                    icon = FaIcon.TrashCan,
                    label = stringResource(R.string.action_delete),
                    onClick = { onDelete(current) },
                    tag = "gallery_delete_button",
                    tint = LeicaCrimson
                )
            }
        }
    }
}

@Composable
private fun ViewerAction(
    icon: Int,
    label: String,
    onClick: () -> Unit,
    tag: String,
    tint: androidx.compose.ui.graphics.Color = OpticalWhite
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 6.dp)
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(AnodizedSurface)
                .border(0.75.dp, HairlineTitanium, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(19.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = SilverEngraving
        )
    }
}

private fun shareItem(context: Context, item: MediaItem) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = if (item.isVideo) "video/*" else "image/*"
        putExtra(Intent.EXTRA_STREAM, item.uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(send, null).apply {
        if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(chooser)
}

private fun formatDuration(ms: Long): String {
    val total = (ms / 1000L).coerceAtLeast(0L)
    val m = total / 60L
    val s = total % 60L
    return String.format(Locale.US, "%d:%02d", m, s)
}

private fun formatTaken(ms: Long): String {
    return SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault()).format(Date(ms))
}

private fun describeMedia(item: MediaItem): String {
    val mb = item.sizeBytes / (1024f * 1024f)
    val dims = if (item.width > 0 && item.height > 0) "${item.width}×${item.height}" else "-"
    return if (item.isVideo) {
        String.format(Locale.US, "%s  |  %s  |  %.1f MB", dims, formatDuration(item.durationMs), mb)
    } else {
        val mp = item.width.toLong() * item.height.toLong() / 1_000_000f
        String.format(Locale.US, "%s  |  %.1f MP  |  %.1f MB", dims, mp, mb)
    }
}
