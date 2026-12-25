package com.example.ui.screens

import android.content.res.Configuration
import android.view.ViewGroup
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.ActiveProControl
import com.example.data.AppScreen
import com.example.data.CameraMode
import com.example.data.PhotoStyle
import com.example.data.toColorMatrixArray
import com.example.ui.components.FocusReticleOverlay
import com.example.ui.components.GridLinesOverlay
import com.example.ui.components.HistogramGlassOverlay
import com.example.ui.components.HorizonLevelOverlay
import com.example.camera.ImageEnhancer
import com.example.ui.components.IphonePortraitLayout
import com.example.ui.components.IphoneShutterCircle
import com.example.ui.components.LandscapeVideoHud
import com.example.ui.components.LiquidGlassProDrawer
import com.example.ui.components.LiveBokehPreviewOverlay
import com.example.ui.components.PortraitFramingGuideOverlay
import com.example.ui.components.PortraitModeDeck
import com.example.ui.components.QuickControlsWidgetSheet
import com.example.ui.components.TopTelemetryHudBar
import com.example.ui.components.formatDuration
import androidx.compose.material3.CircularProgressIndicator
import com.example.ui.theme.GlassCircleButton
import com.example.ui.theme.LiquidGold
import com.example.ui.theme.OledBlack
import com.example.ui.theme.PureWhite
import com.example.ui.theme.ReadoutLargeStyle
import com.example.ui.theme.RecordCrimson
import com.example.ui.theme.TelemetryLabelStyle
import com.example.ui.theme.TelemetryTextStyle
import com.example.ui.theme.TitaniumSecondary
import com.example.ui.theme.TitaniumWhite
import com.example.ui.theme.liquidGlassSurface
import com.example.viewmodel.CameraViewModel
import kotlinx.coroutines.delay
import kotlin.math.abs

@Composable
fun CameraScreen(
    viewModel: CameraViewModel,
    hasCameraPermission: Boolean,
    onImportXml: () -> Unit,
    onRequestPermissions: () -> Unit,
    onOpenAppSettings: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val zoomRatio by viewModel.zoomRatio.collectAsStateWithLifecycle()
    val histogram by viewModel.histogram.collectAsStateWithLifecycle()
    val levelDegrees by viewModel.levelDegrees.collectAsStateWithLifecycle()
    val isRecording by viewModel.isRecording.collectAsStateWithLifecycle()
    val recordingDurationSec by viewModel.recordingDurationSec.collectAsStateWithLifecycle()
    val audioLevel by viewModel.audioLevel.collectAsStateWithLifecycle()

    if (!hasCameraPermission) {
        PermissionGateScreen(
            onRequestPermissions = onRequestPermissions,
            onOpenAppSettings = onOpenAppSettings
        )
        return
    }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    // Bind camera provider on startup and whenever key pipeline configs change
    LaunchedEffect(Unit) {
        viewModel.initCamera {
            viewModel.bindCamera(lifecycleOwner, previewView)
        }
    }

    LaunchedEffect(
        state.isCameraReady,
        state.lensFacing,
        state.mode,
        state.aspectRatio,
        state.settings.videoResolution,
        state.settings.videoFrameRate,
        state.settings.showHistogram,
        state.settings.photoResolutionMode,
        state.isHdrEnabled
    ) {
        if (state.isCameraReady) {
            viewModel.bindCamera(lifecycleOwner, previewView)
        }
    }

    DisposableEffect(state.settings.showLevel) {
        if (state.settings.showLevel) {
            viewModel.startHorizonSensor()
        } else {
            viewModel.stopHorizonSensor()
        }
        onDispose { viewModel.stopHorizonSensor() }
    }

    // Shutter flash effect
    var flashAlpha by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(state.shutterFlashTrigger) {
        if (state.shutterFlashTrigger > 0L) {
            flashAlpha = 0.85f
            delay(75L)
            flashAlpha = 0f
        }
    }
    val animFlashAlpha by animateFloatAsState(
        targetValue = flashAlpha,
        animationSpec = tween(durationMillis = 120),
        label = "shutter_flash"
    )

    // Style / LMC XML live preview tint
    val activeXmlPreset = state.activeLmcPreset
    val styleOverlayTint = remember(state.selectedStyle, activeXmlPreset) {
        if (activeXmlPreset != null) {
            Color(activeXmlPreset.previewOverlayColorArgb())
        } else when (state.selectedStyle) {
            PhotoStyle.STANDARD -> Color.Transparent
            PhotoStyle.WARM -> Color(0x1AFF9F0A)
            PhotoStyle.COOL -> Color(0x1A64D2FF)
            PhotoStyle.MONO -> Color(0x45121214)
            PhotoStyle.VINTAGE -> Color(0x22C79A6B)
            PhotoStyle.DRAMATIC -> Color(0x28000000)
            PhotoStyle.RICH -> Color(0x14000000)
            PhotoStyle.VIBRANT -> Color(0x10FFD60A)
        }
    }

    // Single movable PreviewView host prevents IllegalStateException ("child already has a parent")
    // when switching smoothly between Portrait Mode and Photo/Video/Pro modes.
    val previewContent = remember(previewView) {
        movableContentOf {
            AndroidView(
                factory = {
                    (previewView.parent as? ViewGroup)?.removeView(previewView)
                    previewView
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }

    // Authentic iPhone Portrait Mode Screen (matches reference screenshot pixel-for-pixel)
    if (!isLandscape && state.mode == CameraMode.PORTRAIT) {
        IphonePortraitLayout(
            state = state,
            previewView = previewView,
            previewContent = previewContent,
            zoomRatio = zoomRatio,
            animFlashAlpha = animFlashAlpha,
            styleOverlayTint = styleOverlayTint,
            onCycleFlash = viewModel::cycleFlash,
            onToggleAutoEnhance = viewModel::toggleAutoEnhance,
            onToggleGrid = { viewModel.updateSettings { it.copy(showGrid = !it.showGrid) } },
            onImportXml = onImportXml,
            onOpenSettings = { viewModel.navigateTo(AppScreen.SETTINGS) },
            onSelectLighting = viewModel::selectPortraitLighting,
            onSelectAperture = viewModel::setPortraitAperture,
            onSelectRetouch = viewModel::setPortraitRetouchStrength,
            onSetZoom = viewModel::setZoomPreset,
            onTapToFocus = { x, y, lock -> viewModel.onTapToFocus(previewView, x, y, lock) },
            onSelectMode = viewModel::selectMode,
            onOpenGallery = { viewModel.navigateTo(AppScreen.GALLERY) },
            onShutter = viewModel::onShutterPressed,
            onSwitchCamera = viewModel::toggleLensFacing,
            modeCarouselContent = {
                ModeCarouselCapsule(
                    selectedMode = state.mode,
                    onSelectMode = viewModel::selectMode,
                    plainIphoneStyle = true
                )
            }
        )
    } else {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(OledBlack)
        ) {
        // FULL-BLEED CAMERA VIEWFINDER with Pinch-to-Zoom + Tap-to-Focus + Long-Press Lock
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { _, _, zoomChange, _ ->
                        if (zoomChange != 1f) {
                            viewModel.setZoomPreset(zoomRatio * zoomChange)
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { offset ->
                            viewModel.onTapToFocus(previewView, offset.x, offset.y, lock = false)
                        },
                        onLongPress = { offset ->
                            viewModel.onTapToFocus(previewView, offset.x, offset.y, lock = true)
                        }
                    )
                }
        ) {
            previewContent()

            // Real-time optical background bokeh preview (Portrait mode OR Blur Lens active in Photo/Pro)
            val isBlurPreviewActive = (state.mode == CameraMode.PORTRAIT || state.lensBlurEnabled) &&
                state.portraitApertureFStop < 15.5f &&
                !state.mode.isVideo
            if (isBlurPreviewActive) {
                LiveBokehPreviewOverlay(
                    previewView = previewView,
                    blurStrength = ImageEnhancer.apertureToBlurStrength(state.portraitApertureFStop),
                    focusXNorm = state.lastFocusNormX,
                    focusYNorm = state.lastFocusNormY
                )
            }

            // Live style atmospheric tint
            if (styleOverlayTint != Color.Transparent) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(styleOverlayTint)
                )
            }

            // Grid overlay
            if (state.settings.showGrid) {
                GridLinesOverlay()
            }

            // Portrait framing guide & lighting preview atmosphere
            if (state.mode == CameraMode.PORTRAIT) {
                PortraitFramingGuideOverlay(lighting = state.portraitLighting)
            }

            // Horizon Level overlay
            if (state.settings.showLevel) {
                HorizonLevelOverlay(
                    degrees = levelDegrees,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            // Top & Bottom subtle cinematic scrims so Liquid Glass HUD stays crisp over bright scenes
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0x99000000), Color.Transparent)
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(290.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color(0xBB000000))
                        )
                    )
            )

            // Focus reticle
            state.focusPoint?.let { fp ->
                FocusReticleOverlay(fp)
            }

            // Shutter flash feedback
            if (animFlashAlpha > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(animFlashAlpha)
                        .background(PureWhite)
                )
            }

            // Countdown Timer Display
            AnimatedVisibility(
                visible = state.countdownRemaining > 0,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Text(
                    text = state.countdownRemaining.toString(),
                    style = ReadoutLargeStyle.copy(fontSize = 92.sp, fontWeight = FontWeight.Bold),
                    color = LiquidGold
                )
            }
        }

        // RESPONSIVE HUD: Landscape Pro Video vs Portrait Liquid Glass Camera Pro
        if (isLandscape) {
            LandscapeVideoHud(
                state = state,
                zoomRatio = zoomRatio,
                isRecording = isRecording,
                recordingDurationSec = recordingDurationSec,
                audioLevel = audioLevel,
                shutterLabel = viewModel.currentShutterLabel(),
                evLabel = viewModel.currentEvLabel(),
                onToggleVideoSpecs = viewModel::toggleVideoSpecSheet,
                onSelectVideoRes = viewModel::setVideoResolution,
                onSelectFps = viewModel::setVideoFps,
                onSelectCodec = viewModel::setVideoCodec,
                onSelectColorSpace = viewModel::setColorSpace,
                onSetZoom = viewModel::setZoomPreset,
                onShutter = viewModel::onShutterPressed,
                onSwitchCamera = viewModel::toggleLensFacing,
                onOpenGallery = { viewModel.navigateTo(AppScreen.GALLERY) },
                onOpenSettings = { viewModel.navigateTo(AppScreen.SETTINGS) },
                onOpenStyle = { viewModel.selectProControl(ActiveProControl.STYLE) },
                modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
            )
        } else {
            // PORTRAIT HUD
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // TOP: Pro Telemetry Bar + Recording Pill + Live RGB Histogram
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TopTelemetryHudBar(
                        state = state,
                        shutterLabel = viewModel.currentShutterLabel(),
                        evLabel = viewModel.currentEvLabel(),
                        onSelectPro = viewModel::selectProControl,
                        onToggleGrid = {
                            viewModel.updateSettings { it.copy(showGrid = !it.showGrid) }
                        },
                        onToggleQuickControls = viewModel::toggleQuickControlsOverlay,
                        onOpenSettings = { viewModel.navigateTo(AppScreen.SETTINGS) },
                        onCycleFlash = viewModel::cycleFlash,
                        onToggleAutoEnhance = viewModel::toggleAutoEnhance,
                        modifier = Modifier.padding(top = 4.dp)
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        if (state.settings.showHistogram && !state.mode.isVideo) {
                            HistogramGlassOverlay(data = histogram)
                        } else {
                            Spacer(modifier = Modifier.width(1.dp))
                        }

                        // Recording timer pill or status banner
                        if (isRecording) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(RecordCrimson)
                                    .padding(horizontal = 12.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(PureWhite)
                                )
                                Text(
                                    text = formatDuration(recordingDurationSec),
                                    style = TelemetryTextStyle.copy(fontSize = 12.sp),
                                    color = PureWhite
                                )
                            }
                        } else if (activeXmlPreset != null) {
                            MiniModeBadge("XML · ${activeXmlPreset.name.uppercase()}")
                        } else if (state.mode == CameraMode.NIGHT) {
                            MiniModeBadge("NIGHT · ${if (state.capabilities.supportsNightExtension) "EXT" else "LOW-LIGHT"}")
                        } else if (state.mode == CameraMode.PORTRAIT) {
                            MiniModeBadge("PORTRAIT · ${String.format(java.util.Locale.US, "ƒ/%.1f", state.portraitApertureFStop)}")
                        } else if (state.lensBlurEnabled && state.portraitApertureFStop < 15.5f && !state.mode.isVideo) {
                            MiniModeBadge("BLUR LENS · ${String.format(java.util.Locale.US, "ƒ/%.1f", state.portraitApertureFStop)}")
                        } else if (state.mode == CameraMode.MACRO) {
                            MiniModeBadge("MACRO FOCUS")
                        }
                    }

                    // Live Auto-Enhance / Clean HD processing indicator pill
                    AnimatedVisibility(
                        visible = state.isEnhancingPhoto,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Row(
                            modifier = Modifier
                                .liquidGlassSurface(
                                    shape = RoundedCornerShape(50),
                                    fillColor = Color(0xCC161618),
                                    active = true
                                )
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(13.dp),
                                color = LiquidGold,
                                strokeWidth = 2.dp
                            )
                            Text(
                                text = when {
                                    state.mode == CameraMode.PORTRAIT -> "Processing Clean Portrait..."
                                    state.lensBlurEnabled -> "Rendering Bokeh Blur HQ..."
                                    state.settings.autoEnhanceLevel == com.example.data.AutoEnhanceLevel.ULTRA -> "Auto AI Ultra Cleaning..."
                                    else -> "Enhancing Clean HD..."
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = LiquidGold
                            )
                        }
                    }

                    // Transient status toast pill
                    AnimatedVisibility(
                        visible = state.statusBanner != null,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        state.statusBanner?.let { msg ->
                            Box(
                                modifier = Modifier
                                    .liquidGlassSurface(
                                        shape = RoundedCornerShape(50),
                                        fillColor = Color(0xBB161618),
                                        active = true
                                    )
                                    .padding(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = LiquidGold
                                )
                            }
                        }
                    }
                }

                // CENTER FLOATING: Quick Controls Widget Overlay (matching reference Image 2)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = state.showQuickControlsOverlay,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        QuickControlsWidgetSheet(
                            state = state,
                            onDismiss = viewModel::toggleQuickControlsOverlay,
                            onCycleFlash = viewModel::cycleFlash,
                            onToggleHdr = viewModel::toggleHdr,
                            onCycleTimer = viewModel::cycleTimer,
                            onCycleAspect = viewModel::cycleAspectRatio,
                            onToggleGrid = { viewModel.updateSettings { it.copy(showGrid = !it.showGrid) } },
                            onToggleLevel = { viewModel.updateSettings { it.copy(showLevel = !it.showLevel) } },
                            onToggleHistogram = { viewModel.updateSettings { it.copy(showHistogram = !it.showHistogram) } },
                            onOpenProControl = viewModel::selectProControl,
                            onImportXml = onImportXml,
                            onOpenSettings = { viewModel.navigateTo(AppScreen.SETTINGS) }
                        )
                    }
                }

                // BOTTOM DECK: Zoom Pills + Shutter Row + Mode Carousel OR Expandable Liquid Glass Pro Drawer
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Full Portrait Mode Suite Deck (Lighting + f-stop Bokeh Dial + Skin Cleanup)
                    if (state.mode == CameraMode.PORTRAIT && state.activeProControl == ActiveProControl.NONE) {
                        PortraitModeDeck(
                            lighting = state.portraitLighting,
                            apertureFStop = state.portraitApertureFStop,
                            retouchStrength = state.settings.portraitRetouchStrength,
                            onSelectLighting = viewModel::selectPortraitLighting,
                            onSelectAperture = viewModel::setPortraitAperture,
                            onSelectRetouch = viewModel::setPortraitRetouchStrength
                        )
                    }

                    // Zoom Pill Row (.5, 1x, 1.5x, 2, 4, 8) + quick floating ƒ Blur Lens pill on right
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ZoomControlPillRow(
                            minZoom = state.capabilities.minZoom,
                            maxZoom = state.capabilities.maxZoom,
                            currentZoom = zoomRatio,
                            onSelectZoom = viewModel::setZoomPreset
                        )
                        if (!state.mode.isVideo && state.mode != CameraMode.PORTRAIT) {
                            val blurActive = state.lensBlurEnabled && state.portraitApertureFStop < 15.5f
                            GlassCircleButton(
                                onClick = { viewModel.selectProControl(ActiveProControl.APERTURE) },
                                visualSize = 38.dp,
                                active = blurActive,
                                fillColor = if (blurActive) Color(0x44FFD60A) else Color(0x66161618),
                                contentDescription = "Open blur lens f-stop dial",
                                testTag = "quick_blur_lens_button"
                            ) {
                                Text(
                                    text = "ƒ",
                                    style = ReadoutLargeStyle.copy(fontSize = 18.sp),
                                    color = if (blurActive) LiquidGold else TitaniumWhite
                                )
                            }
                        }
                    }

                    // SHUTTER ROW (matches reference images 1 & 5)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Left: Aperture 'ƒ' Blur Lens glass circle (always accessible in Pro drawer OR Photo modes) + Gallery thumbnail
                        if (state.activeProControl != ActiveProControl.NONE) {
                            val blurHighlighted = state.activeProControl == ActiveProControl.APERTURE || state.lensBlurEnabled
                            GlassCircleButton(
                                onClick = { viewModel.selectProControl(ActiveProControl.APERTURE) },
                                visualSize = 48.dp,
                                active = blurHighlighted,
                                fillColor = Color(0x883A3A3C),
                                contentDescription = "Optical blur lens aperture",
                                testTag = "aperture_circle_button"
                            ) {
                                Text(
                                    text = "ƒ",
                                    style = ReadoutLargeStyle.copy(fontSize = 22.sp),
                                    color = if (blurHighlighted) LiquidGold else TitaniumWhite
                                )
                            }
                        } else {
                            val latest = state.mediaItems.firstOrNull()
                            Box(
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF1C1C1E))
                                    .border(0.7.dp, Color(0x55FFFFFF), RoundedCornerShape(8.dp))
                                    .testTag("gallery_thumbnail_button")
                                    .clickable { viewModel.navigateTo(AppScreen.GALLERY) },
                                contentAlignment = Alignment.Center
                            ) {
                                if (latest != null) {
                                    AsyncImage(
                                        model = latest.uri,
                                        contentDescription = "Open Gallery",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.PhotoLibrary,
                                        contentDescription = "Open Gallery",
                                        tint = TitaniumSecondary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }

                        // Center: Iconic iPhone Shutter Button (white outer ring + black gap + white disk)
                        IphoneShutterCircle(
                            isVideo = state.mode.isVideo,
                            isRecording = isRecording,
                            onClick = viewModel::onShutterPressed
                        )

                        // Right: Quick Pro Styles ring OR Camera Switch
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            if (state.activeProControl != ActiveProControl.NONE) {
                                GlassCircleButton(
                                    onClick = { viewModel.selectProControl(ActiveProControl.STYLE) },
                                    visualSize = 48.dp,
                                    active = state.selectedStyle != PhotoStyle.STANDARD,
                                    fillColor = Color(0x882C2C2E),
                                    contentDescription = "Photographic styles",
                                    testTag = "styles_circle_button"
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.GridOn,
                                        contentDescription = null,
                                        tint = LiquidGold,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            } else {
                                GlassCircleButton(
                                    onClick = viewModel::toggleLensFacing,
                                    visualSize = 52.dp,
                                    fillColor = Color(0x88242426),
                                    contentDescription = "Switch camera",
                                    testTag = "switch_camera_button"
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Cameraswitch,
                                        contentDescription = null,
                                        tint = TitaniumWhite,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Bottom Slot: Either Expandable Liquid Glass Pro Drawer OR Mode Carousel Pill
                    if (state.activeProControl != ActiveProControl.NONE) {
                        LiquidGlassProDrawer(
                            state = state,
                            shutterLabel = viewModel.currentShutterLabel(),
                            evLabel = viewModel.currentEvLabel(),
                            onDismiss = { viewModel.selectProControl(ActiveProControl.NONE) },
                            onResetAuto = viewModel::resetActiveProControl,
                            onSelectWb = viewModel::setWhiteBalance,
                            onSelectIso = viewModel::setManualIso,
                            onSelectShutter = viewModel::setManualShutter,
                            onSelectFocus = viewModel::setManualFocus,
                            onSelectExposure = viewModel::setExposureComp,
                            onSelectAperture = viewModel::selectApertureIndex,
                            onSelectBlurAperture = viewModel::setPortraitAperture,
                            onToggleLensBlur = viewModel::toggleLensBlur,
                            onSelectStyle = viewModel::selectPhotoStyle,
                            onImportXml = onImportXml,
                            onSelectLmcPreset = viewModel::selectLmcPreset
                        )
                    } else {
                        ModeCarouselCapsule(
                            selectedMode = state.mode,
                            onSelectMode = viewModel::selectMode
                        )
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun ZoomControlPillRow(
    minZoom: Float,
    maxZoom: Float,
    currentZoom: Float,
    onSelectZoom: (Float) -> Unit
) {
    val presets = remember(minZoom, maxZoom) {
        buildList {
            if (minZoom < 0.85f) add(".5" to minZoom)
            add("1x" to 1f)
            if (maxZoom >= 1.5f) add("1.5x" to 1.5f)
            if (maxZoom >= 2f) add("2" to 2f)
            if (maxZoom >= 4f) add("4" to 4f)
            if (maxZoom >= 8f) add("8" to 8f)
        }
    }

    var dragZoom by remember { mutableFloatStateOf(currentZoom) }
    LaunchedEffect(currentZoom) {
        dragZoom = currentZoom
    }

    Row(
        modifier = Modifier
            .liquidGlassSurface(
                shape = RoundedCornerShape(50),
                fillColor = Color(0x66161618),
                rimWidth = 0.8.dp
            )
            .pointerInput(minZoom, maxZoom) {
                detectHorizontalDragGestures(
                    onDragStart = { dragZoom = currentZoom },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        val factor = 1f + (dragAmount / 180f)
                        val next = (dragZoom * factor).coerceIn(minZoom, maxZoom)
                        dragZoom = next
                        onSelectZoom(next)
                    }
                )
            }
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        presets.forEach { (label, target) ->
            val closest = presets.minByOrNull { abs(it.second - currentZoom) }?.second == target
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 42.dp, minHeight = 36.dp)
                    .clip(CircleShape)
                    .background(if (closest) Color(0xCC28282B) else Color.Transparent)
                    .border(
                        width = if (closest) 0.9.dp else 0.dp,
                        color = if (closest) LiquidGold.copy(alpha = 0.65f) else Color.Transparent,
                        shape = CircleShape
                    )
                    .clickable { onSelectZoom(target) }
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (closest) {
                        val fmt = if (currentZoom < 1f) ".${(currentZoom * 10).toInt()}" else {
                            if (abs(currentZoom - currentZoom.toInt()) < 0.12f) "${currentZoom.toInt()}x"
                            else String.format(java.util.Locale.US, "%.1fx", currentZoom)
                        }
                        fmt
                    } else label,
                    style = TelemetryTextStyle.copy(
                        fontSize = if (closest) 11.5.sp else 11.sp,
                        fontWeight = if (closest) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = if (closest) LiquidGold else PureWhite.copy(alpha = 0.9f)
                )
            }
        }
    }
}

@Composable
private fun ModeCarouselCapsule(
    selectedMode: CameraMode,
    onSelectMode: (CameraMode) -> Unit,
    plainIphoneStyle: Boolean = false
) {
    val modes = CameraMode.entries
    val selectedIdx = modes.indexOf(selectedMode).coerceAtLeast(0)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = selectedIdx)
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)
    val itemWidth = 92.dp

    LaunchedEffect(selectedIdx) {
        if (!listState.isScrollInProgress && listState.firstVisibleItemIndex != selectedIdx) {
            listState.animateScrollToItem(selectedIdx)
        }
    }

    LaunchedEffect(listState) {
        snapshotFlow {
            val layout = listState.layoutInfo
            val center = (layout.viewportStartOffset + layout.viewportEndOffset) / 2
            layout.visibleItemsInfo.minByOrNull { info ->
                abs((info.offset + info.size / 2) - center)
            }?.index
        }
            .distinctUntilChanged()
            .collect { centerIdx ->
                if (centerIdx != null && centerIdx in modes.indices && modes[centerIdx] != selectedMode) {
                    if (listState.isScrollInProgress) {
                        onSelectMode(modes[centerIdx])
                    }
                }
            }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (plainIphoneStyle) {
                    Modifier.padding(vertical = 2.dp)
                } else {
                    Modifier
                        .padding(horizontal = 12.dp)
                        .liquidGlassSurface(
                            shape = RoundedCornerShape(50),
                            fillColor = Color(0x7A161618),
                            rimWidth = 0.8.dp
                        )
                        .padding(vertical = 4.dp)
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        val sidePad = ((maxWidth - itemWidth) / 2).coerceAtLeast(0.dp)
        LazyRow(
            state = listState,
            flingBehavior = flingBehavior,
            contentPadding = PaddingValues(horizontal = sidePad),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            itemsIndexed(modes) { _, mode ->
                val selected = mode == selectedMode
                Box(
                    modifier = Modifier
                        .width(itemWidth)
                        .defaultMinSize(minHeight = 36.dp)
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (!plainIphoneStyle && selected) Color(0x663A3A3D) else Color.Transparent
                        )
                        .testTag("mode_${mode.name.lowercase()}")
                        .clickable { onSelectMode(mode) }
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(id = mode.labelRes),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            letterSpacing = 0.8.sp
                        ),
                        color = if (selected) LiquidGold else PureWhite.copy(alpha = 0.82f),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniModeBadge(text: String) {
    Box(
        modifier = Modifier
            .liquidGlassSurface(
                shape = RoundedCornerShape(50),
                fillColor = Color(0x77161618),
                active = true
            )
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            style = TelemetryLabelStyle.copy(fontSize = 9.sp, letterSpacing = 1.sp),
            color = LiquidGold
        )
    }
}

@Composable
private fun PermissionGateScreen(
    onRequestPermissions: () -> Unit,
    onOpenAppSettings: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF141417), OledBlack, Color(0xFF0E0E10))
                )
            )
            .padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlassSurface(shape = RoundedCornerShape(32.dp), fillColor = Color(0xAA1C1C1E))
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(74.dp)
                    .clip(CircleShape)
                    .background(Color(0x33FFD60A))
                    .border(1.2.dp, LiquidGold.copy(alpha = 0.6f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.CameraAlt,
                    contentDescription = null,
                    tint = LiquidGold,
                    modifier = Modifier.size(34.dp)
                )
            }

            Text(
                text = stringResource(R.string.camera_permission_title),
                style = MaterialTheme.typography.headlineSmall,
                color = TitaniumWhite,
                textAlign = TextAlign.Center
            )

            Text(
                text = stringResource(R.string.camera_permission_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = TitaniumSecondary,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(6.dp))

            Button(
                onClick = onRequestPermissions,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 52.dp)
                    .testTag("grant_permission_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = LiquidGold,
                    contentColor = OledBlack
                ),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text(
                    text = stringResource(R.string.allow_access),
                    style = MaterialTheme.typography.labelLarge
                )
            }

            OutlinedButton(
                onClick = onOpenAppSettings,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text(
                    text = stringResource(R.string.open_settings),
                    color = TitaniumWhite,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}
