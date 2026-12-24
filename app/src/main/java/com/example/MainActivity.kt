package com.example

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AppScreen
import com.example.ui.screens.CameraScreen
import com.example.ui.screens.GalleryScreen
import com.example.ui.screens.MediaViewerScreen
import com.example.ui.screens.PhotoEditorScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.IPhoneCameraProTheme
import com.example.viewmodel.CameraViewModel
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val cameraViewModel: CameraViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        setContent {
            val state by cameraViewModel.uiState.collectAsStateWithLifecycle()

            // Apply runtime bilingual locale (English / Hindi)
            val baseContext = LocalContext.current
            val localizedContext = remember(state.settings.languageCode, baseContext) {
                wrapLocale(baseContext, state.settings.languageCode)
            }
            val localizedConfig = remember(localizedContext) {
                localizedContext.resources.configuration
            }

            var hasCameraPermission by remember {
                mutableStateOf(
                    ContextCompat.checkSelfPermission(
                        this,
                        Manifest.permission.CAMERA
                    ) == PackageManager.PERMISSION_GRANTED
                )
            }

            val permissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) { result ->
                hasCameraPermission = result[Manifest.permission.CAMERA] == true ||
                    ContextCompat.checkSelfPermission(
                        this,
                        Manifest.permission.CAMERA
                    ) == PackageManager.PERMISSION_GRANTED
            }

            val xmlPickerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    cameraViewModel.importLmcXml(uri)
                }
            }
            val openXmlPicker: () -> Unit = {
                xmlPickerLauncher.launch(arrayOf("text/xml", "application/xml", "*/*"))
            }

            LaunchedEffect(Unit) {
                if (!hasCameraPermission) {
                    permissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.CAMERA,
                            Manifest.permission.RECORD_AUDIO
                        )
                    )
                }
            }

            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalConfiguration provides localizedConfig
            ) {
                IPhoneCameraProTheme(
                    darkTheme = state.screen == AppScreen.CAMERA ||
                        state.screen == AppScreen.VIEWER ||
                        state.screen == AppScreen.EDITOR ||
                        state.settings.darkMode
                ) {
                    Crossfade(
                        targetState = state.screen,
                        animationSpec = tween(durationMillis = 220),
                        label = "app_screen_transition"
                    ) { screen ->
                        when (screen) {
                            AppScreen.CAMERA -> {
                                CameraScreen(
                                    viewModel = cameraViewModel,
                                    hasCameraPermission = hasCameraPermission,
                                    onImportXml = openXmlPicker,
                                    onRequestPermissions = {
                                        permissionLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.CAMERA,
                                                Manifest.permission.RECORD_AUDIO
                                            )
                                        )
                                    },
                                    onOpenAppSettings = {
                                        val intent = Intent(
                                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                            Uri.fromParts("package", packageName, null)
                                        )
                                        runCatching { startActivity(intent) }
                                    }
                                )
                            }

                            AppScreen.GALLERY -> {
                                GalleryScreen(
                                    mediaItems = state.mediaItems,
                                    onBack = cameraViewModel::navigateBack,
                                    onSelectItem = { item -> cameraViewModel.openMediaViewer(item.uri) }
                                )
                            }

                            AppScreen.VIEWER -> {
                                val item = state.mediaItems.firstOrNull { it.uri == state.selectedMediaUri }
                                    ?: state.mediaItems.firstOrNull()
                                if (item != null) {
                                    MediaViewerScreen(
                                        mediaItems = state.mediaItems,
                                        initialItem = item,
                                        exifSummary = state.selectedExif,
                                        onBack = cameraViewModel::navigateBack,
                                        onEdit = { cameraViewModel.openEditor(it.uri) },
                                        onDelete = { cameraViewModel.deleteMedia(it.uri) }
                                    )
                                } else {
                                    cameraViewModel.navigateBack()
                                }
                            }

                            AppScreen.EDITOR -> {
                                val uri = state.selectedMediaUri
                                if (uri != null) {
                                    PhotoEditorScreen(
                                        uri = uri,
                                        mediaRepository = cameraViewModel.mediaRepository,
                                        adjustments = state.editAdjustments,
                                        lmcPresets = state.lmcPresets,
                                        enhanceLevel = state.settings.autoEnhanceLevel,
                                        isSaving = state.isSavingEdit,
                                        onUpdateAdjustments = cameraViewModel::updateEditAdjustments,
                                        onSave = cameraViewModel::saveEditedPhoto,
                                        onCancel = cameraViewModel::navigateBack
                                    )
                                } else {
                                    cameraViewModel.navigateBack()
                                }
                            }

                            AppScreen.SETTINGS -> {
                                SettingsScreen(
                                    settings = state.settings,
                                    capabilities = state.capabilities,
                                    storageInfo = state.storageInfo,
                                    lmcPresets = state.lmcPresets,
                                    activeLmcPresetId = state.activeLmcPresetId,
                                    onImportXml = openXmlPicker,
                                    onSelectLmcPreset = cameraViewModel::selectLmcPreset,
                                    onDeleteLmcPreset = cameraViewModel::deleteLmcPreset,
                                    onUpdateSettings = cameraViewModel::updateSettings,
                                    onBack = cameraViewModel::navigateBack
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val state = cameraViewModel.uiState.value
        if (
            state.screen == AppScreen.CAMERA &&
            state.settings.volumeButtonShutter &&
            (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)
        ) {
            if (event?.repeatCount == 0) {
                cameraViewModel.onShutterPressed()
            }
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun wrapLocale(context: Context, languageCode: String): Context {
        val locale = Locale.forLanguageTag(languageCode)
        val config = Configuration(context.resources.configuration)
        config.setLocale(locale)
        return context.createConfigurationContext(config)
    }
}
