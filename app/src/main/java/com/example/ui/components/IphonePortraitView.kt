package com.example.ui.components

import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Grid4x4
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.camera.ImageEnhancer
import com.example.data.AutoEnhanceLevel
import com.example.data.CameraMode
import com.example.data.FlashMode
import com.example.data.PortraitApertureSteps
import com.example.data.PortraitLightingMode
import com.example.ui.theme.LiquidGold
import com.example.ui.theme.OledBlack
import com.example.ui.theme.PureWhite
import com.example.ui.theme.ReadoutLargeStyle
import com.example.ui.theme.TelemetryLabelStyle
import com.example.ui.theme.TelemetryTextStyle
import com.example.ui.theme.TitaniumSecondary
import com.example.ui.theme.TitaniumWhite
import com.example.ui.theme.liquidGlassSurface
import com.example.viewmodel.CameraUiState
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Authentic iPhone Portrait Mode Screen matching the classic OLED black 4:3 framed layout:
 * - Top bar: Flash circle | Chevron-up ^ quick tray | Circular ƒ depth toggle
 * - Framed 3:4 Portrait Viewfinder: live camera + live optical bokeh + 4 yellow rounded focus brackets
 *   + bottom-left 1x/2x zoom circle + yellow lighting badge + 3D hexagonal cube lighting wheel
 * - Bottom bar: clean mode carousel (PORTRAIT in yellow) + square gallery thumb + classic white shutter + flip button
 */
@Composable
fun IphonePortraitLayout(
    state: CameraUiState,
    previewView: PreviewView,
    previewContent: @Composable () -> Unit,
    zoomRatio: Float,
    animFlashAlpha: Float,
    styleOverlayTint: Color,
    onCycleFlash: () -> Unit,
    onToggleAutoEnhance: () -> Unit,
    onToggleGrid: () -> Unit,
    onImportXml: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectLighting: (PortraitLightingMode) -> Unit,
    onSelectAperture: (Float) -> Unit,
    onSelectRetouch: (Float) -> Unit,
    onSetZoom: (Float) -> Unit,
    onTapToFocus: (Float, Float, Boolean) -> Unit,
    onSelectMode: (CameraMode) -> Unit,
    onOpenGallery: () -> Unit,
    onShutter: () -> Unit,
    onSwitchCamera: () -> Unit,
    modeCarouselContent: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    var showDepthSlider by remember { mutableStateOf(false) }
    var showChevronTray by remember { mutableStateOf(false) }
    val chevronRot by animateFloatAsState(
        targetValue = if (showChevronTray) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 360f),
        label = "portrait_chevron_rot"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(OledBlack)
            .statusBarsPadding()
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // 1. TOP BLACK BAR: Flash (left) | ^ Chevron (center) | ƒ Depth (right)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: Thin white circle Flash icon
            val flashActive = state.flashMode != FlashMode.OFF
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag("portrait_flash_button")
                    .clickable(onClick = onCycleFlash),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(if (flashActive) Color(0x28FFD60A) else Color.Transparent)
                        .border(
                            width = 1.2.dp,
                            color = if (flashActive) LiquidGold else PureWhite.copy(alpha = 0.85f),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = when (state.flashMode) {
                            FlashMode.OFF -> Icons.Rounded.FlashOff
                            FlashMode.AUTO -> Icons.Rounded.FlashAuto
                            FlashMode.ON -> Icons.Rounded.FlashOn
                        },
                        contentDescription = "Flash ${state.flashMode.label}",
                        tint = if (flashActive) LiquidGold else PureWhite,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Center: Small circular chevron-up button ^
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag("portrait_chevron_button")
                    .clickable {
                        showChevronTray = !showChevronTray
                        if (showChevronTray) showDepthSlider = false
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(if (showChevronTray) Color(0xFF3A3A3D) else Color(0xFF232325)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = "Portrait controls",
                        tint = if (showChevronTray) LiquidGold else PureWhite,
                        modifier = Modifier
                            .size(20.dp)
                            .rotate(chevronRot)
                    )
                }
            }

            // Right: Authentic circular ƒ Depth Control button
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag("portrait_depth_button")
                    .clickable {
                        showDepthSlider = !showDepthSlider
                        if (showDepthSlider) showChevronTray = false
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(if (showDepthSlider) LiquidGold else Color.Transparent)
                        .border(
                            width = 1.2.dp,
                            color = if (showDepthSlider) LiquidGold else PureWhite.copy(alpha = 0.85f),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "ƒ",
                        style = ReadoutLargeStyle.copy(
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = if (showDepthSlider) OledBlack else PureWhite
                    )
                }
            }
        }

        // 2. CENTER FRAMED 3:4 PORTRAIT VIEWFINDER (exact iPhone layout on pure black)
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            val safeMaxW = maxWidth.coerceAtLeast(1.dp)
            val safeMaxH = maxHeight.coerceAtLeast(1.dp)
            val fitWidth = minOf(safeMaxW, safeMaxH * 3f / 4f)
            val fitHeight = fitWidth * 4f / 3f

            Box(
                modifier = Modifier
                    .size(width = fitWidth, height = fitHeight)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color(0xFF0A0A0B))
                    .pointerInput(zoomRatio) {
                        detectTransformGestures { _, _, zoomChange, _ ->
                            if (zoomChange != 1f) {
                                onSetZoom(zoomRatio * zoomChange)
                            }
                        }
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { off -> onTapToFocus(off.x, off.y, false) },
                            onLongPress = { off -> onTapToFocus(off.x, off.y, true) }
                        )
                    }
            ) {
                // Shared single Live Camera Preview (prevents "child already has a parent" crash)
                previewContent()

                // Live Real-Time Optical Bokeh Blur Preview
                if (state.portraitApertureFStop < 15.5f) {
                    LiveBokehPreviewOverlay(
                        previewView = previewView,
                        blurStrength = ImageEnhancer.apertureToBlurStrength(state.portraitApertureFStop),
                        focusXNorm = state.lastFocusNormX,
                        focusYNorm = state.lastFocusNormY
                    )
                }

                // Live Style / LMC XML atmospheric tint
                if (styleOverlayTint != Color.Transparent) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(styleOverlayTint)
                    )
                }

                // Live Portrait Lighting subtle backdrop atmosphere
                IphonePortraitLightingOverlay(lighting = state.portraitLighting)

                // Optional Grid overlay
                if (state.settings.showGrid) {
                    GridLinesOverlay()
                }

                // 4 Classic iPhone Rounded Yellow Corner Brackets
                IphoneYellowPortraitBrackets(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxSize(0.76f)
                        .padding(bottom = 36.dp)
                )

                // Tap-to-focus reticle
                state.focusPoint?.let { fp ->
                    FocusReticleOverlay(fp)
                }

                // Expandable ^ Chevron Quick Controls Strip (AI+, Retouch, Grid, XML, Settings)
                androidx.compose.animation.AnimatedVisibility(
                    visible = showChevronTray,
                    enter = fadeIn() + slideInVertically(initialOffsetY = { -it }),
                    exit = fadeOut() + slideOutVertically(targetOffsetY = { -it }),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 10.dp, start = 12.dp, end = 12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlassSurface(
                                shape = RoundedCornerShape(50),
                                fillColor = Color(0xCC161618),
                                rimWidth = 0.8.dp
                            )
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val enhLevel = state.settings.autoEnhanceLevel
                        val enhOn = state.settings.autoEnhanceEnabled && enhLevel != AutoEnhanceLevel.OFF
                        CompactTrayPill(
                            label = when {
                                !enhOn -> "AI OFF"
                                enhLevel == AutoEnhanceLevel.ULTRA -> "AI+ ULTRA"
                                else -> "CLEAN HD"
                            },
                            active = enhOn,
                            onClick = onToggleAutoEnhance,
                            icon = {
                                Icon(
                                    Icons.Rounded.AutoAwesome,
                                    null,
                                    tint = if (enhOn) OledBlack else TitaniumWhite,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        )
                        val retouchLevels = listOf("RAW" to 0f, "SOFT" to 0.35f, "PRO" to 0.7f)
                        retouchLevels.forEach { (lbl, value) ->
                            val active = abs(state.settings.portraitRetouchStrength - value) < 0.16f
                            CompactTrayPill(
                                label = lbl,
                                active = active,
                                onClick = { onSelectRetouch(value) }
                            )
                        }
                        CompactTrayPill(
                            label = "GRID",
                            active = state.settings.showGrid,
                            onClick = onToggleGrid,
                            icon = {
                                Icon(
                                    Icons.Rounded.Grid4x4,
                                    null,
                                    tint = if (state.settings.showGrid) OledBlack else TitaniumWhite,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        )
                        CompactTrayPill(
                            label = state.activeLmcPreset?.name?.take(8) ?: "XML",
                            active = state.activeLmcPreset != null,
                            onClick = onImportXml,
                            icon = {
                                Icon(
                                    Icons.Rounded.FileUpload,
                                    null,
                                    tint = if (state.activeLmcPreset != null) OledBlack else LiquidGold,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        )
                        CompactTrayPill(
                            label = "SETTINGS",
                            active = false,
                            onClick = onOpenSettings,
                            icon = {
                                Icon(
                                    Icons.Rounded.Settings,
                                    null,
                                    tint = TitaniumWhite,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        )
                    }
                }

                // Processing indicator pill / Status banner / Countdown inside viewfinder
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = if (showChevronTray) 64.dp else 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AnimatedVisibility(visible = state.isEnhancingPhoto, enter = fadeIn(), exit = fadeOut()) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Color(0xCC161618))
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(12.dp),
                                color = LiquidGold,
                                strokeWidth = 2.dp
                            )
                            Text(
                                text = "Enhancing Portrait HD...",
                                style = MaterialTheme.typography.labelSmall,
                                color = LiquidGold
                            )
                        }
                    }

                    AnimatedVisibility(visible = state.statusBanner != null, enter = fadeIn(), exit = fadeOut()) {
                        state.statusBanner?.let { msg ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(Color(0xCC161618))
                                    .padding(horizontal = 12.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LiquidGold
                                )
                            }
                        }
                    }
                }

                // Active XML tiny badge at top-left of viewfinder if applied
                state.activeLmcPreset?.let { xml ->
                    if (!showChevronTray) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(10.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0xAA000000))
                                .border(0.8.dp, LiquidGold.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "XML · ${xml.name.uppercase(Locale.US)}",
                                style = TelemetryLabelStyle.copy(fontSize = 8.5.sp),
                                color = LiquidGold,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Countdown timer
                androidx.compose.animation.AnimatedVisibility(
                    visible = state.countdownRemaining > 0,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Text(
                        text = state.countdownRemaining.toString(),
                        style = ReadoutLargeStyle.copy(fontSize = 86.sp, fontWeight = FontWeight.Bold),
                        color = LiquidGold
                    )
                }

                // Bottom-left inside viewfinder: Dark circle zoom toggle (1× / 2×)
                val targetZoom = if (zoomRatio >= 1.6f) 1f else minOf(2f, state.capabilities.maxZoom.coerceAtLeast(1f))
                val zoomLabel = if (zoomRatio >= 1.6f) "2×" else if (zoomRatio >= 1.25f) {
                    String.format(Locale.US, "%.1f×", zoomRatio)
                } else "1×"
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 12.dp, bottom = 14.dp)
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("portrait_zoom_circle")
                        .clickable { onSetZoom(targetZoom) },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color(0x99000000))
                            .border(0.8.dp, Color(0x33FFFFFF), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = zoomLabel,
                            style = TelemetryTextStyle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold),
                            color = PureWhite
                        )
                    }
                }

                // Bottom-center inside viewfinder: EITHER Depth ƒ/1.4..ƒ/16 slider OR iconic iPhone Yellow Badge + 3D Cube Lighting Wheel
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    if (showDepthSlider) {
                        IphonePortraitDepthRuler(
                            apertureFStop = state.portraitApertureFStop,
                            onSelectAperture = onSelectAperture
                        )
                    } else {
                        IphonePortraitLightingWheel(
                            selected = state.portraitLighting,
                            onSelect = onSelectLighting
                        )
                    }
                }

                // Shutter white flash feedback
                if (animFlashAlpha > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .alpha(animFlashAlpha)
                            .background(PureWhite)
                    )
                }
            }
        }

        // 3. PURE BLACK BOTTOM BAR: Clean Mode Carousel + Authentic iPhone Shutter Row
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(OledBlack)
                .padding(top = 10.dp, bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            modeCarouselContent()

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left: Classic rounded-square Gallery thumbnail
                val latest = state.mediaItems.firstOrNull()
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF1C1C1E))
                        .border(0.7.dp, Color(0x44FFFFFF), RoundedCornerShape(8.dp))
                        .testTag("portrait_gallery_button")
                        .clickable(onClick = onOpenGallery),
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

                // Center: Authentic iPhone Shutter Button (74dp outer ring + black gap + crisp white disk)
                IphoneShutterCircle(
                    isVideo = false,
                    isRecording = false,
                    onClick = onShutter
                )

                // Right: Classic dark gray circular Camera Switch button
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF262628))
                        .testTag("portrait_switch_camera_button")
                        .clickable(onClick = onSwitchCamera),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Cameraswitch,
                        contentDescription = "Switch camera",
                        tint = PureWhite,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

/**
 * Iconic iPhone shutter button: thin white ring + pure black inner gap + solid crisp white disk
 * (matches attached reference screenshot accurately).
 */
@Composable
fun IphoneShutterCircle(
    isVideo: Boolean,
    isRecording: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val innerSize by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (isRecording) 26.dp else 56.dp,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
        label = "iphone_shutter_inner"
    )
    val innerCorner by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (isRecording) 6.dp else 28.dp,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 420f),
        label = "iphone_shutter_corner"
    )
    Box(
        modifier = modifier
            .size(72.dp)
            .clip(CircleShape)
            .border(3.4.dp, PureWhite, CircleShape)
            .testTag("shutter_button")
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(innerSize)
                .clip(RoundedCornerShape(innerCorner))
                .background(if (isVideo) Color(0xFFFF3B30) else PureWhite)
        )
    }
}

/**
 * Iconic iPhone Portrait Lighting Wheel:
 * - Solid yellow rectangular pill badge (e.g. "NATURAL LIGHT") above the center cube
 * - Horizontal snapping LazyRow with central glowing yellow Hexagon enclosing a 3D dotted cube
 * - Flanking translucent metallic circular lighting dots
 */
@Composable
private fun IphonePortraitLightingWheel(
    selected: PortraitLightingMode,
    onSelect: (PortraitLightingMode) -> Unit
) {
    val modes = PortraitLightingMode.entries
    val selectedIdx = modes.indexOf(selected).coerceAtLeast(0)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = selectedIdx)
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val itemWidth = 54.dp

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
                if (centerIdx != null && centerIdx in modes.indices && modes[centerIdx] != selected) {
                    if (listState.isScrollInProgress) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(modes[centerIdx])
                    }
                }
            }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Signature iPhone yellow lighting label pill
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(LiquidGold)
                .padding(horizontal = 9.dp, vertical = 3.dp)
        ) {
            Text(
                text = selected.displayName.uppercase(Locale.US),
                style = TelemetryLabelStyle.copy(
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp
                ),
                color = OledBlack
            )
        }

        // Horizontal snapping wheel with yellow 3D Hexagon Cube at center
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("portrait_lighting_wheel"),
            contentAlignment = Alignment.Center
        ) {
            val sidePad = ((maxWidth - itemWidth) / 2).coerceAtLeast(0.dp)
            LazyRow(
                state = listState,
                flingBehavior = flingBehavior,
                contentPadding = PaddingValues(horizontal = sidePad),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(modes) { idx, mode ->
                    val isCenter = mode == selected
                    Box(
                        modifier = Modifier
                            .width(itemWidth)
                            .height(50.dp)
                            .testTag("portrait_light_${mode.name.lowercase()}")
                            .clickable {
                                scope.launch { listState.animateScrollToItem(idx) }
                                onSelect(mode)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (isCenter) {
                            IphoneHexCubeIcon(mode = mode, modifier = Modifier.size(44.dp))
                        } else {
                            // Flanking metallic translucent circle dots (exact screenshot match)
                            Canvas(modifier = Modifier.size(26.dp)) {
                                val r = size.minDimension / 2f
                                drawCircle(
                                    color = PureWhite.copy(alpha = 0.58f),
                                    radius = r,
                                    style = Stroke(width = 1.2.dp.toPx())
                                )
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = when (mode) {
                                            PortraitLightingMode.STAGE, PortraitLightingMode.STAGE_MONO ->
                                                listOf(Color.White.copy(alpha = 0.45f), Color.Black.copy(alpha = 0.8f))
                                            PortraitLightingMode.HIGH_KEY_MONO ->
                                                listOf(Color.White.copy(alpha = 0.9f), Color.White.copy(alpha = 0.35f))
                                            PortraitLightingMode.CONTOUR ->
                                                listOf(Color.White.copy(alpha = 0.65f), Color.Black.copy(alpha = 0.55f))
                                            else ->
                                                listOf(Color.White.copy(alpha = 0.72f), Color(0x66B07B56))
                                        },
                                        center = Offset(size.width * 0.42f, size.height * 0.4f),
                                        radius = r * 1.1f
                                    ),
                                    radius = r * 0.66f
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Custom Canvas drawing of the iconic iPhone Portrait Lighting yellow Hexagonal 3D Cube!
 */
@Composable
private fun IphoneHexCubeIcon(
    mode: PortraitLightingMode,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val outerR = size.minDimension * 0.47f
        val innerR = outerR * 0.76f

        fun hexPoint(radius: Float, index: Int): Offset {
            // Pointy-top hexagon (-90 deg start) matching iPhone screenshot
            val angle = Math.toRadians((-90.0 + index * 60.0))
            return Offset(
                x = cx + (radius * cos(angle)).toFloat(),
                y = cy + (radius * sin(angle)).toFloat()
            )
        }

        // Translucent dark backdrop inside hexagon for contrast over bright skies
        val hexPath = Path().apply {
            for (i in 0 until 6) {
                val p = hexPoint(outerR, i)
                if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
            }
            close()
        }
        drawPath(path = hexPath, color = Color(0xAA000000))
        drawPath(
            path = hexPath,
            color = LiquidGold,
            style = Stroke(width = 1.9.dp.toPx(), join = StrokeJoin.Round)
        )

        // Subtle inner wireframe cube facets
        val cubePath = Path().apply {
            for (i in 0 until 6) {
                val p = hexPoint(innerR, i)
                if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
            }
            close()
        }
        drawPath(path = cubePath, color = Color(0x55FFFFFF), style = Stroke(width = 0.8.dp.toPx()))

        // 3 radial cube edges meeting at center
        for (i in listOf(1, 3, 5)) {
            drawLine(
                color = Color(0x66FFFFFF),
                start = Offset(cx, cy),
                end = hexPoint(innerR, i),
                strokeWidth = 0.8.dp.toPx()
            )
        }

        // Tiny glowing constellation dots inside hexagon (signature iPhone Natural Light cube!)
        val dotColor = if (mode == PortraitLightingMode.HIGH_KEY_MONO) PureWhite else LiquidGold
        for (i in 0 until 6) {
            val mid = hexPoint(innerR * 0.56f, i)
            drawCircle(color = dotColor.copy(alpha = 0.85f), radius = 1.1.dp.toPx(), center = mid)
        }

        // Center luminous sphere shaded by active Portrait Lighting mode
        drawCircle(
            brush = Brush.radialGradient(
                colors = when (mode) {
                    PortraitLightingMode.STAGE, PortraitLightingMode.STAGE_MONO ->
                        listOf(PureWhite, Color(0xFF1A1A1C))
                    PortraitLightingMode.HIGH_KEY_MONO ->
                        listOf(PureWhite, Color(0xFFD1D1D6))
                    PortraitLightingMode.CONTOUR ->
                        listOf(PureWhite, Color(0xFF5A5A5E))
                    PortraitLightingMode.STUDIO ->
                        listOf(Color(0xFFFFF8E6), Color(0xFFD1C6B0))
                    PortraitLightingMode.NATURAL ->
                        listOf(PureWhite, Color(0xAA8E8E93))
                },
                center = Offset(cx - 2.dp.toPx(), cy - 2.dp.toPx()),
                radius = innerR * 0.45f
            ),
            radius = innerR * 0.34f,
            center = Offset(cx, cy)
        )
    }
}

/**
 * 4 rounded yellow L-shaped corner brackets framing the Portrait subject (matches iPhone screenshot).
 */
@Composable
private fun IphoneYellowPortraitBrackets(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = 2.6.dp.toPx()
        val arm = 22.dp.toPx()
        val corner = 6.dp.toPx()
        val c = LiquidGold

        // Top-left
        val tl = Path().apply {
            moveTo(0f, arm)
            lineTo(0f, corner)
            quadraticTo(0f, 0f, corner, 0f)
            lineTo(arm, 0f)
        }
        drawPath(tl, c, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))

        // Top-right
        val tr = Path().apply {
            moveTo(size.width - arm, 0f)
            lineTo(size.width - corner, 0f)
            quadraticTo(size.width, 0f, size.width, corner)
            lineTo(size.width, arm)
        }
        drawPath(tr, c, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))

        // Bottom-left
        val bl = Path().apply {
            moveTo(0f, size.height - arm)
            lineTo(0f, size.height - corner)
            quadraticTo(0f, size.height, corner, size.height)
            lineTo(arm, size.height)
        }
        drawPath(bl, c, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))

        // Bottom-right
        val br = Path().apply {
            moveTo(size.width - arm, size.height)
            lineTo(size.width - corner, size.height)
            quadraticTo(size.width, size.height, size.width, size.height - corner)
            lineTo(size.width, size.height - arm)
        }
        drawPath(br, c, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/**
 * Clean translucent Depth ruler slider that opens when tapping the top-right ƒ circle.
 */
@Composable
private fun IphonePortraitDepthRuler(
    apertureFStop: Float,
    onSelectAperture: (Float) -> Unit
) {
    val selectedIdx = PortraitApertureSteps
        .indexOfFirst { abs(it - apertureFStop) < 0.05f }
        .coerceAtLeast(0)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = selectedIdx)
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val itemWidth = 48.dp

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
                if (centerIdx != null && centerIdx in PortraitApertureSteps.indices) {
                    val target = PortraitApertureSteps[centerIdx]
                    if (abs(target - apertureFStop) > 0.05f && listState.isScrollInProgress) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectAperture(target)
                    }
                }
            }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xB8000000))
            .border(0.8.dp, Color(0x2EFFFFFF), RoundedCornerShape(18.dp))
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "DEPTH",
                style = TelemetryLabelStyle.copy(fontSize = 9.5.sp, letterSpacing = 1.2.sp),
                color = TitaniumSecondary
            )
            Text(
                text = String.format(Locale.US, "ƒ/%.1f", apertureFStop),
                style = TelemetryTextStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                color = LiquidGold
            )
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp),
            contentAlignment = Alignment.Center
        ) {
            val sidePad = ((maxWidth - itemWidth) / 2).coerceAtLeast(0.dp)
            LazyRow(
                state = listState,
                flingBehavior = flingBehavior,
                contentPadding = PaddingValues(horizontal = sidePad),
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(PortraitApertureSteps) { idx, f ->
                    val isSel = abs(f - apertureFStop) < 0.05f
                    Column(
                        modifier = Modifier
                            .width(itemWidth)
                            .defaultMinSize(minHeight = 48.dp)
                            .clickable {
                                scope.launch { listState.animateScrollToItem(idx) }
                                onSelectAperture(f)
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        Text(
                            text = String.format(Locale.US, "%.1f", f),
                            style = TelemetryTextStyle.copy(fontSize = if (isSel) 11.sp else 9.sp),
                            color = if (isSel) LiquidGold else PureWhite.copy(alpha = 0.65f),
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .width(if (isSel) 2.2.dp else 1.2.dp)
                                .height(if (isSel) 16.dp else 10.dp)
                                .background(if (isSel) LiquidGold else PureWhite.copy(alpha = 0.48f))
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .width(2.5.dp)
                    .height(20.dp)
                    .background(LiquidGold)
            )
        }
    }
}

@Composable
private fun IphonePortraitLightingOverlay(lighting: PortraitLightingMode) {
    val brush = when (lighting) {
        PortraitLightingMode.NATURAL -> return
        PortraitLightingMode.STUDIO -> Brush.radialGradient(
            colors = listOf(Color(0x28FFF4DC), Color.Transparent),
            radius = 650f
        )
        PortraitLightingMode.CONTOUR -> Brush.radialGradient(
            colors = listOf(Color.Transparent, Color(0x78000000)),
            radius = 700f
        )
        PortraitLightingMode.STAGE, PortraitLightingMode.STAGE_MONO -> Brush.radialGradient(
            colors = listOf(Color.Transparent, Color(0xCC000000), Color(0xF5000000)),
            radius = 620f
        )
        PortraitLightingMode.HIGH_KEY_MONO -> Brush.radialGradient(
            colors = listOf(Color.Transparent, Color(0xAAFFFFFF), Color(0xE8F8F8FA)),
            radius = 640f
        )
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(brush)
    )
}

@Composable
private fun CompactTrayPill(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    icon: (@Composable () -> Unit)? = null
) {
    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(if (active) LiquidGold else Color(0x552C2C2E))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            icon?.invoke()
            Text(
                text = label,
                style = TelemetryLabelStyle.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                color = if (active) OledBlack else TitaniumWhite,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
