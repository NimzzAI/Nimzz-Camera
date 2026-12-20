package com.example.ui.gallery

import android.app.Activity
import android.app.RecoverableSecurityException
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import coil.compose.AsyncImage
import com.example.R
import com.example.camera.MotionPhotoCodec
import com.example.data.BatchExporter
import com.example.data.CullStore
import com.example.data.MediaItem
import com.example.data.RecipeStore
import com.example.data.SavedLook
import com.example.data.MediaRepository
import com.example.data.MediaScope
import com.example.filter.MediaStorageHelper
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

private enum class LookAction { BATCH, HALF }

private fun keyOf(item: MediaItem): String = "${item.isVideo}-${item.id}"

@Composable
fun GalleryScreen(
    isHome: Boolean,
    onBack: () -> Unit,
    onOpenEditor: (Uri?) -> Unit,
    onOpenNimzzCamera: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var mediaScope by rememberSaveable { mutableStateOf(MediaScope.PHONE) }
    var phoneAccess by remember { mutableStateOf(MediaRepository.hasPhoneAccess(context)) }
    var items by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var viewerIndex by remember { mutableStateOf<Int?>(null) }
    var pendingDelete by remember { mutableStateOf<MediaItem?>(null) }
    var retryDeleteUri by remember { mutableStateOf<Uri?>(null) }
    var awaitingSince by rememberSaveable { mutableStateOf(0L) }
    var banner by remember { mutableStateOf<MediaItem?>(null) }
    var noCameraNotice by remember { mutableStateOf(false) }
    var selecting by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    val cull = remember { CullStore(context) }
    var rejected by remember { mutableStateOf(cull.rejected()) }
    var cullFilter by rememberSaveable { mutableIntStateOf(0) }
    var looks by remember { mutableStateOf<List<SavedLook>>(emptyList()) }
    var lookPicker by remember { mutableStateOf<LookAction?>(null) }
    var working by remember { mutableStateOf<String?>(null) }

    val visible = remember(items, rejected, cullFilter) {
        when (cullFilter) {
            1 -> items.filter { it.uri.toString() !in rejected }
            2 -> items.filter { it.uri.toString() in rejected }
            else -> items
        }
    }
    val selectedItems = visible.filter { keyOf(it) in selected }

    fun exitSelect() {
        selecting = false
        selected = emptySet()
    }

    fun toggleItem(item: MediaItem) {
        val k = keyOf(item)
        selected = if (k in selected) selected - k else selected + k
        if (selected.isEmpty()) selecting = false
    }

    fun toast(text: String) {
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    }

    fun reload() {
        scope.launch {
            val active = mediaScope
            val loaded = if (active == MediaScope.PHONE && !phoneAccess) {
                emptyList()
            } else {
                MediaRepository.loadAll(context, active)
            }
            items = loaded
            loading = false
            viewerIndex = viewerIndex?.let { idx ->
                if (loaded.isEmpty()) null else idx.coerceIn(0, loaded.size - 1)
            }
            val since = awaitingSince
            if (since > 0L && phoneAccess) {
                val phoneItems = if (active == MediaScope.PHONE) {
                    loaded
                } else {
                    MediaRepository.loadAll(context, MediaScope.PHONE)
                }
                val fresh = phoneItems.firstOrNull { it.takenAtMs >= since - 3000L }
                if (fresh != null) banner = fresh
                awaitingSince = 0L
            }
        }
    }

    LaunchedEffect(mediaScope, phoneAccess) { reload() }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        phoneAccess = MediaRepository.hasPhoneAccess(context)
        reload()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        phoneAccess = MediaRepository.hasPhoneAccess(context)
    }

    val pickLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val type = context.contentResolver.getType(uri) ?: ""
            if (type.startsWith("video")) {
                openVideoExternally(context, uri)
            } else {
                onOpenEditor(uri)
            }
        }
    }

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

    fun launchSystemCamera(video: Boolean) {
        val action = if (video) {
            MediaStore.INTENT_ACTION_VIDEO_CAMERA
        } else {
            MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA
        }
        val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        awaitingSince = System.currentTimeMillis()
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            awaitingSince = 0L
            noCameraNotice = true
            onOpenNimzzCamera()
        }
    }

    fun openLookPicker(action: LookAction) {
        scope.launch {
            looks = RecipeStore(context).list()
            lookPicker = action
        }
    }

    fun runBatch(look: SavedLook) {
        val uris = selectedItems.filter { !it.isVideo }.map { it.uri }
        lookPicker = null
        exitSelect()
        if (uris.isEmpty()) return
        scope.launch {
            working = context.getString(R.string.batch_progress, 0, uris.size)
            val ok = BatchExporter.exportAll(context, uris, look) { d, t ->
                working = context.getString(R.string.batch_progress, d, t)
            }
            working = null
            toast(context.getString(R.string.batch_done, ok))
            reload()
        }
    }

    fun runHalf(look: SavedLook?) {
        val photos = selectedItems.filter { !it.isVideo }
        lookPicker = null
        if (photos.size != 2) return
        exitSelect()
        scope.launch {
            working = context.getString(R.string.half_working)
            val out = BatchExporter.halfFrame(context, photos[0].uri, photos[1].uri, look)
            working = null
            toast(context.getString(if (out != null) R.string.half_done else R.string.half_failed))
            reload()
        }
    }

    fun markSelected(reject: Boolean) {
        cull.set(selectedItems.map { it.uri.toString() }, reject)
        rejected = cull.rejected()
        exitSelect()
    }

    BackHandler {
        when {
            working != null -> Unit
            viewerIndex != null -> viewerIndex = null
            selecting -> exitSelect()
            else -> onBack()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        GalleryGrid(
            items = visible,
            selecting = selecting,
            selectedKeys = selected,
            rejectedUris = rejected,
            cullFilter = cullFilter,
            onCullFilter = { cullFilter = it },
            onToggleSelecting = { if (selecting) exitSelect() else selecting = true },
            onToggleItem = { toggleItem(visible[it]) },
            onLongPressItem = {
                selecting = true
                selected = selected + keyOf(visible[it])
            },
            loading = loading,
            isHome = isHome,
            mediaScope = mediaScope,
            phoneAccess = phoneAccess,
            banner = banner,
            onSelectScope = {
                mediaScope = it
                loading = true
            },
            onGrantAccess = { permissionLauncher.launch(MediaRepository.readPermissions()) },
            onBack = onBack,
            onOpenEditor = { onOpenEditor(null) },
            onOpenItem = { viewerIndex = it },
            onBannerAction = { item ->
                banner = null
                if (item.isVideo) {
                    openVideoExternally(context, item.uri)
                } else {
                    onOpenEditor(item.uri)
                }
            },
            onDismissBanner = { banner = null }
        )

        if (selecting) {
            SelectionBar(
                count = selectedItems.size,
                allRejected = selectedItems.isNotEmpty() && selectedItems.all { it.uri.toString() in rejected },
                onApplyLook = {
                    if (selectedItems.any { !it.isVideo }) openLookPicker(LookAction.BATCH)
                },
                onHalfFrame = {
                    if (selectedItems.count { !it.isVideo } == 2) {
                        openLookPicker(LookAction.HALF)
                    } else {
                        toast(context.getString(R.string.half_need_two))
                    }
                },
                onToggleReject = { markSelected(!(selectedItems.isNotEmpty() && selectedItems.all { it.uri.toString() in rejected })) },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        } else {
            HomeActionBar(
                onPhoto = { launchSystemCamera(false) },
                onVideo = { launchSystemCamera(true) },
                onNimzzCamera = onOpenNimzzCamera,
                onImport = {
                    pickLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                    )
                },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }

        val index = viewerIndex
        if (index != null && visible.isNotEmpty()) {
            MediaViewer(
                items = visible,
                startIndex = index,
                onIndexChange = { viewerIndex = it },
                onClose = { viewerIndex = null },
                onShare = { shareItem(context, it) },
                onEdit = { onOpenEditor(it.uri) },
                onDelete = { pendingDelete = it },
                onSavedNewMedia = { msg ->
                    toast(msg)
                    reload()
                }
            )
        }
    }

    working?.let { text ->
        AlertDialog(
            onDismissRequest = {},
            containerColor = MatteChassis,
            confirmButton = {},
            text = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    CircularProgressIndicator(
                        color = OpticalWhite,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(text = text, style = MaterialTheme.typography.titleMedium, color = OpticalWhite)
                }
            }
        )
    }

    lookPicker?.let { action ->
        AlertDialog(
            onDismissRequest = { lookPicker = null },
            containerColor = MatteChassis,
            title = { Text(stringResource(R.string.batch_pick_look), color = OpticalWhite) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (action == LookAction.HALF) {
                        TextButton(onClick = { runHalf(null) }) {
                            Text(stringResource(R.string.batch_no_look), color = SilverEngraving)
                        }
                    }
                    if (looks.isEmpty()) {
                        Text(
                            text = stringResource(R.string.batch_no_looks),
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedTitanium
                        )
                    }
                    looks.forEach { look ->
                        TextButton(onClick = { if (action == LookAction.BATCH) runBatch(look) else runHalf(look) }) {
                            Text(look.name, color = TelemetryAmber)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { lookPicker = null }) {
                    Text(stringResource(R.string.action_cancel), color = SilverEngraving)
                }
            }
        )
    }

    if (noCameraNotice) {
        AlertDialog(
            onDismissRequest = { noCameraNotice = false },
            containerColor = MatteChassis,
            text = {
                Text(
                    text = stringResource(R.string.home_no_camera),
                    color = SilverEngraving
                )
            },
            confirmButton = {
                TextButton(onClick = { noCameraNotice = false }) {
                    Text(stringResource(R.string.action_done), color = OpticalWhite)
                }
            }
        )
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

private fun openVideoExternally(context: Context, uri: Uri) {
    val view = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "video/*")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(view)
    } catch (_: ActivityNotFoundException) {
    }
}

@Composable
private fun GalleryGrid(
    items: List<MediaItem>,
    selecting: Boolean,
    selectedKeys: Set<String>,
    rejectedUris: Set<String>,
    cullFilter: Int,
    onCullFilter: (Int) -> Unit,
    onToggleSelecting: () -> Unit,
    onToggleItem: (Int) -> Unit,
    onLongPressItem: (Int) -> Unit,
    loading: Boolean,
    isHome: Boolean,
    mediaScope: MediaScope,
    phoneAccess: Boolean,
    banner: MediaItem?,
    onSelectScope: (MediaScope) -> Unit,
    onGrantAccess: () -> Unit,
    onBack: () -> Unit,
    onOpenEditor: () -> Unit,
    onOpenItem: (Int) -> Unit,
    onBannerAction: (MediaItem) -> Unit,
    onDismissBanner: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(start = if (isHome) 20.dp else 8.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!isHome) {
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
                }
                Column {
                    Text(
                        text = if (selecting) {
                            stringResource(R.string.home_selected_count, selectedKeys.size)
                        } else {
                            stringResource(if (isHome) R.string.home_title else R.string.gallery_title)
                        },
                        style = MaterialTheme.typography.headlineSmall,
                        color = OpticalWhite
                    )
                    if (items.isNotEmpty() && !selecting) {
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
            Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onToggleSelecting,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("gallery_select_button")
            ) {
                Icon(
                    painter = painterResource(if (selecting) FaIcon.Check else FaIcon.SquareCheck),
                    contentDescription = stringResource(if (selecting) R.string.action_done else R.string.action_select),
                    tint = if (selecting) TelemetryAmber else SilverEngraving,
                    modifier = Modifier.size(22.dp)
                )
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
        }

        ScopeSwitch(
            selected = mediaScope,
            onSelect = onSelectScope,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )

        if (rejectedUris.isNotEmpty() || cullFilter != 0) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(R.string.cull_all, R.string.cull_kept, R.string.cull_rejected).forEachIndexed { i, res ->
                    val active = cullFilter == i
                    Text(
                        text = stringResource(res),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (active) ObsidianBlack else SilverEngraving,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (active) OpticalWhite else AnodizedSurface)
                            .clickable { onCullFilter(i) }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        if (banner != null) {
            NewMediaBanner(
                item = banner,
                onAction = { onBannerAction(banner) },
                onDismiss = onDismissBanner,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }

        Box(modifier = Modifier.weight(1f)) {
            when {
                mediaScope == MediaScope.PHONE && !phoneAccess -> Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        painter = painterResource(FaIcon.MobileScreen),
                        contentDescription = null,
                        tint = MutedTitanium,
                        modifier = Modifier.size(40.dp)
                    )
                    Text(
                        text = stringResource(R.string.home_permission_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = OpticalWhite
                    )
                    Text(
                        text = stringResource(R.string.home_permission_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedTitanium
                    )
                    Text(
                        text = stringResource(R.string.home_permission_grant),
                        style = MaterialTheme.typography.labelLarge,
                        color = ObsidianBlack,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(OpticalWhite)
                            .clickable(onClick = onGrantAccess)
                            .padding(horizontal = 22.dp, vertical = 10.dp)
                            .testTag("home_grant_access")
                    )
                }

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
                        text = stringResource(
                            if (mediaScope == MediaScope.PHONE) {
                                R.string.home_camera_hint
                            } else {
                                R.string.gallery_empty_hint
                            }
                        ),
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
                        bottom = 112.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("gallery_grid")
                ) {
                    itemsIndexed(items, key = { _, it -> "${it.isVideo}-${it.id}" }) { index, item ->
                        val isSelected = keyOf(item) in selectedKeys
                        val isRejected = item.uri.toString() in rejectedUris
                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .pointerInput(selecting, index) {
                                    detectTapGestures(
                                        onTap = { if (selecting) onToggleItem(index) else onOpenItem(index) },
                                        onLongPress = { onLongPressItem(index) }
                                    )
                                }
                        ) {
                            MediaThumb(
                                uri = item.uri,
                                isVideo = item.isVideo,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (isRejected) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(ObsidianBlack.copy(alpha = 0.6f))
                                )
                                Icon(
                                    painter = painterResource(FaIcon.Ban),
                                    contentDescription = null,
                                    tint = LeicaCrimson,
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .size(22.dp)
                                )
                            }
                            if (isSelected) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .border(3.dp, TelemetryAmber)
                                )
                            }
                            if (selecting) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected) TelemetryAmber else ScrimDark)
                                        .border(1.dp, OpticalWhite.copy(alpha = 0.8f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            painter = painterResource(FaIcon.Check),
                                            contentDescription = null,
                                            tint = ObsidianBlack,
                                            modifier = Modifier.size(11.dp)
                                        )
                                    }
                                }
                            }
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
                            } else if (item.isLivePhoto) {
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(5.dp)
                                        .clip(CircleShape)
                                        .background(ScrimDark)
                                        .border(0.75.dp, TelemetryAmber.copy(alpha = 0.65f), CircleShape)
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(FaIcon.LivePhoto),
                                        contentDescription = null,
                                        tint = TelemetryAmber,
                                        modifier = Modifier.size(10.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.live_photo_label),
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
private fun ScopeSwitch(
    selected: MediaScope,
    onSelect: (MediaScope) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(AnodizedSurface)
            .padding(3.dp)
    ) {
        listOf(
            MediaScope.PHONE to R.string.home_scope_phone,
            MediaScope.NIMZZ to R.string.home_scope_nimzz
        ).forEach { (value, label) ->
            val active = selected == value
            Text(
                text = stringResource(label),
                style = MaterialTheme.typography.labelLarge,
                color = if (active) ObsidianBlack else SilverEngraving,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (active) OpticalWhite else Color.Transparent)
                    .clickable { onSelect(value) }
                    .padding(horizontal = 18.dp, vertical = 8.dp)
                    .testTag("home_scope_${value.name.lowercase()}")
            )
        }
    }
}

@Composable
private fun NewMediaBanner(
    item: MediaItem,
    onAction: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(AnodizedSurface)
            .border(0.75.dp, TelemetryAmber.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        MediaThumb(
            uri = item.uri,
            isVideo = item.isVideo,
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(10.dp))
        )
        Text(
            text = stringResource(
                if (item.isVideo) R.string.home_new_video else R.string.home_new_photo
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = OpticalWhite,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = stringResource(
                if (item.isVideo) R.string.home_banner_open else R.string.home_banner_edit
            ),
            style = MaterialTheme.typography.labelLarge,
            color = ObsidianBlack,
            modifier = Modifier
                .clip(CircleShape)
                .background(TelemetryAmber)
                .clickable(onClick = onAction)
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .testTag("home_banner_action")
        )
        IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
            Icon(
                painter = painterResource(FaIcon.Xmark),
                contentDescription = null,
                tint = MutedTitanium,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

@Composable
private fun HomeActionBar(
    onPhoto: () -> Unit,
    onVideo: () -> Unit,
    onNimzzCamera: () -> Unit,
    onImport: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    listOf(Color.Transparent, ObsidianBlack.copy(alpha = 0.92f), ObsidianBlack)
                )
            )
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(30.dp))
                .background(MatteChassis)
                .border(0.75.dp, HairlineTitanium, RoundedCornerShape(30.dp))
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            BarPill(
                icon = FaIcon.Camera,
                label = stringResource(R.string.home_action_photo),
                filled = true,
                onClick = onPhoto,
                tag = "home_photo_button",
                modifier = Modifier.weight(1.25f)
            )
            BarPill(
                icon = FaIcon.Video,
                label = stringResource(R.string.home_action_video),
                filled = false,
                onClick = onVideo,
                tag = "home_video_button",
                modifier = Modifier.weight(1.25f)
            )
            BarIcon(
                icon = FaIcon.CameraRetro,
                label = stringResource(R.string.home_action_nimzz_camera),
                onClick = onNimzzCamera,
                tag = "home_nimzz_camera_button",
                modifier = Modifier.weight(1f)
            )
            BarIcon(
                icon = FaIcon.FileImport,
                label = stringResource(R.string.home_action_import),
                onClick = onImport,
                tag = "home_import_button",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun SelectionBar(
    count: Int,
    allRejected: Boolean,
    onApplyLook: () -> Unit,
    onHalfFrame: () -> Unit,
    onToggleReject: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    listOf(Color.Transparent, ObsidianBlack.copy(alpha = 0.92f), ObsidianBlack)
                )
            )
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(30.dp))
                .background(MatteChassis)
                .border(0.75.dp, HairlineTitanium, RoundedCornerShape(30.dp))
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            BarPill(
                icon = FaIcon.WandMagicSparkles,
                label = stringResource(R.string.batch_apply_look),
                filled = count > 0,
                onClick = onApplyLook,
                tag = "selection_apply_look",
                modifier = Modifier.weight(1.6f)
            )
            BarIcon(
                icon = FaIcon.Clone,
                label = stringResource(R.string.batch_half_frame),
                onClick = onHalfFrame,
                tag = "selection_half_frame",
                modifier = Modifier.weight(1f)
            )
            BarIcon(
                icon = if (allRejected) FaIcon.Eye else FaIcon.Ban,
                label = stringResource(if (allRejected) R.string.cull_restore else R.string.cull_reject),
                onClick = onToggleReject,
                tag = "selection_cull",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun BarPill(
    icon: Int,
    label: String,
    filled: Boolean,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier
) {
    val fg = if (filled) ObsidianBlack else OpticalWhite
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(if (filled) OpticalWhite else AnodizedSurface)
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = fg,
            modifier = Modifier.padding(start = 8.dp),
            maxLines = 1
        )
    }
}

@Composable
private fun BarIcon(
    icon: Int,
    label: String,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp)
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = label,
            tint = SilverEngraving,
            modifier = Modifier.size(19.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = SilverEngraving,
            maxLines = 1
        )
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
    onDelete: (MediaItem) -> Unit,
    onSavedNewMedia: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(
        initialPage = startIndex.coerceIn(0, items.size - 1),
        pageCount = { items.size }
    )
    var playingId by remember { mutableStateOf<Long?>(null) }
    var liveVideoByUri by remember { mutableStateOf<Map<String, java.io.File?>>(emptyMap()) }
    var playingLiveUri by remember { mutableStateOf<String?>(null) }
    var showExifSheet by remember { mutableStateOf(false) }
    var framePickerFile by remember { mutableStateOf<java.io.File?>(null) }

    LaunchedEffect(pagerState.currentPage) {
        playingId = null
        playingLiveUri = null
        onIndexChange(pagerState.currentPage)
    }

    val current = items[pagerState.currentPage.coerceIn(0, items.size - 1)]
    val currentUriKey = current.uri.toString()
    val currentLiveFile = liveVideoByUri[currentUriKey]

    // Detect & extract embedded Live/Motion Photo video asynchronously for any photo (Nimzz, Vivo, Pixel, Samsung)
    LaunchedEffect(currentUriKey, current.isVideo) {
        if (!current.isVideo && !liveVideoByUri.containsKey(currentUriKey)) {
            val extracted = MotionPhotoCodec.extractVideoToCache(context, current.uri)
            liveVideoByUri = liveVideoByUri + (currentUriKey to extracted?.videoFile)
        }
    }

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
            val itemKey = item.uri.toString()
            val itemLiveFile = liveVideoByUri[itemKey]
            val isLivePlaying = playingLiveUri == itemKey && itemLiveFile != null && pagerState.currentPage == page

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(itemKey, itemLiveFile) {
                        if (!item.isVideo && itemLiveFile != null) {
                            detectTapGestures(
                                onPress = {
                                    // Hold to play Live Photo (iPhone & Vivo style)
                                    val pressStart = System.currentTimeMillis()
                                    val holdJob = scope.launch {
                                        kotlinx.coroutines.delay(180L)
                                        playingLiveUri = itemKey
                                    }
                                    tryAwaitRelease()
                                    holdJob.cancel()
                                    if (System.currentTimeMillis() - pressStart >= 180L) {
                                        playingLiveUri = null
                                    }
                                }
                            )
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                if (!item.isVideo) {
                    AsyncImage(
                        model = item.uri,
                        contentDescription = item.displayName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (isLivePlaying && itemLiveFile != null) {
                        AndroidView(
                            factory = { ctx ->
                                VideoView(ctx).apply {
                                    setVideoPath(itemLiveFile.absolutePath)
                                    setOnPreparedListener { mp ->
                                        mp.isLooping = false
                                        start()
                                    }
                                    setOnCompletionListener {
                                        playingLiveUri = null
                                    }
                                    setOnErrorListener { _, _, _ ->
                                        playingLiveUri = null
                                        true
                                    }
                                }
                            },
                            onRelease = { it.stopPlayback() },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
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

                if (!current.isVideo && currentLiveFile != null) {
                    val isPlaying = playingLiveUri == currentUriKey
                    Row(
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .clip(CircleShape)
                            .background(if (isPlaying) TelemetryAmber else AnodizedSurface)
                            .border(0.75.dp, TelemetryAmber.copy(alpha = 0.8f), CircleShape)
                            .clickable {
                                playingLiveUri = if (isPlaying) null else currentUriKey
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .testTag("viewer_live_pill"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            painter = painterResource(FaIcon.LivePhoto),
                            contentDescription = null,
                            tint = if (isPlaying) ObsidianBlack else TelemetryAmber,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = stringResource(
                                if (isPlaying) R.string.live_playing else R.string.live_photo_label
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isPlaying) ObsidianBlack else OpticalWhite
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(ScrimDark)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = describeMedia(current),
                    style = NimzzReadoutSmall,
                    color = SilverEngraving
                )
                if (!current.isVideo && currentLiveFile != null) {
                    Text(
                        text = stringResource(R.string.live_hold_to_play),
                        style = MaterialTheme.typography.labelSmall,
                        color = TelemetryAmber
                    )
                }
            }

            if (!current.isVideo && currentLiveFile != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(AnodizedSurface)
                            .border(0.75.dp, HairlineTitanium, CircleShape)
                            .clickable {
                                playingLiveUri = null
                                framePickerFile = currentLiveFile
                            }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(FaIcon.Film),
                            contentDescription = null,
                            tint = TelemetryAmber,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.live_frames),
                            style = MaterialTheme.typography.labelMedium,
                            color = OpticalWhite
                        )
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(AnodizedSurface)
                            .border(0.75.dp, HairlineTitanium, CircleShape)
                            .clickable {
                                scope.launch {
                                    val saved = MediaStorageHelper.saveVideoFileToGallery(context, currentLiveFile)
                                    val msg = context.getString(
                                        if (saved != null) R.string.live_video_exported else R.string.live_export_failed
                                    )
                                    onSavedNewMedia(msg)
                                }
                            }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(FaIcon.Download),
                            contentDescription = null,
                            tint = OpticalWhite,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.live_export_video),
                            style = MaterialTheme.typography.labelMedium,
                            color = OpticalWhite
                        )
                    }
                }
            }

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
                    ViewerAction(
                        icon = FaIcon.CircleInfo,
                        label = stringResource(R.string.action_info),
                        onClick = { showExifSheet = true },
                        tag = "gallery_info_button"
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

    if (showExifSheet && !current.isVideo) {
        PhotoExifSheet(
            item = current,
            isLivePhoto = currentLiveFile != null || current.isLivePhoto,
            onDismiss = { showExifSheet = false }
        )
    }

    framePickerFile?.let { file ->
        LivePhotoFramePickerSheet(
            videoFile = file,
            onDismiss = { framePickerFile = null },
            onFrameSaved = {
                onSavedNewMedia(context.getString(R.string.live_frame_saved))
            }
        )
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
