package com.example

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.compose.BackHandler
import android.app.Activity
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.AppLanguage
import com.example.ui.camera.CameraScreen
import com.example.ui.editor.PhotoEditorScreen
import com.example.ui.gallery.GalleryScreen
import com.example.ui.theme.NimzzCameraTheme
import com.example.ui.theme.ObsidianBlack
import com.example.viewmodel.CameraViewModel
import com.example.viewmodel.PhotoEditorViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import java.util.Locale

private enum class AppDestination {
    CAMERA,
    GALLERY,
    PHOTO_EDITOR
}

class MainActivity : ComponentActivity() {
    private val volumeShutterFlow = MutableSharedFlow<Unit>(extraBufferCapacity = 2)
    private var interceptVolumeKeys: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            NimzzCameraTheme {
                NimzzCameraApp(
                    volumeShutterEvents = volumeShutterFlow,
                    onCameraScreenActive = { active -> interceptVolumeKeys = active }
                )
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (interceptVolumeKeys &&
            (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)
        ) {
            if (event?.repeatCount == 0) {
                volumeShutterFlow.tryEmit(Unit)
            }
            return true
        }
        return super.onKeyDown(keyCode, event)
    }
}

@Composable
private fun NimzzCameraApp(
    volumeShutterEvents: Flow<Unit>,
    onCameraScreenActive: (Boolean) -> Unit,
    cameraViewModel: CameraViewModel = viewModel(),
    editorViewModel: PhotoEditorViewModel = viewModel()
) {
    var destination by rememberSaveable { mutableStateOf(AppDestination.GALLERY) }
    var editorInitialUri by remember { mutableStateOf<Uri?>(null) }
    var editorReturnsToGallery by remember { mutableStateOf(false) }

    val cameraState by cameraViewModel.uiState.collectAsStateWithLifecycle()
    val allPresets by cameraViewModel.allPresets.collectAsStateWithLifecycle()

    androidx.compose.runtime.LaunchedEffect(destination, cameraState.volumeButtonShutter) {
        onCameraScreenActive(destination == AppDestination.CAMERA && cameraState.volumeButtonShutter)
    }

    val baseContext = LocalContext.current
    val baseConfig = LocalConfiguration.current

    val localizedContext = remember(baseContext, baseConfig, cameraState.appLanguage) {
        when (cameraState.appLanguage) {
            AppLanguage.SYSTEM -> baseContext
            AppLanguage.INDONESIAN -> {
                val cfg = Configuration(baseConfig).apply { setLocale(Locale("in", "ID")) }
                baseContext.createConfigurationContext(cfg)
            }
            AppLanguage.ENGLISH -> {
                val cfg = Configuration(baseConfig).apply { setLocale(Locale.ENGLISH) }
                baseContext.createConfigurationContext(cfg)
            }
        }
    }

    CompositionLocalProvider(
        LocalContext provides localizedContext,
        LocalConfiguration provides localizedContext.resources.configuration
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBlack)
        ) {
            when (destination) {
                AppDestination.CAMERA -> {
                    BackHandler { destination = AppDestination.GALLERY }
                    CameraScreen(
                        viewModel = cameraViewModel,
                        onOpenGallery = { destination = AppDestination.GALLERY },
                        volumeShutterEvents = volumeShutterEvents
                    )
                }

                AppDestination.GALLERY -> {
                    GalleryScreen(
                        isHome = true,
                        onBack = { (baseContext as? Activity)?.finish() },
                        onOpenNimzzCamera = { destination = AppDestination.CAMERA },
                        onOpenEditor = { uri ->
                            editorInitialUri = uri
                            editorReturnsToGallery = true
                            destination = AppDestination.PHOTO_EDITOR
                        }
                    )
                }

                AppDestination.PHOTO_EDITOR -> {
                    PhotoEditorScreen(
                        initialUri = editorInitialUri,
                        presets = allPresets,
                        viewModel = editorViewModel,
                        onBack = {
                            destination = if (editorReturnsToGallery) {
                                AppDestination.GALLERY
                            } else {
                                AppDestination.CAMERA
                            }
                        },
                        onPhotoExported = { exportedUri ->
                            cameraViewModel.onPhotoSaved(exportedUri)
                        }
                    )
                }
            }
        }
    }
}
