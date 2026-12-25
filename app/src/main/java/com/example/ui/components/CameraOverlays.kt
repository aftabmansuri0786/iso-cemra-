package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import android.graphics.Bitmap
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Camera
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Exposure
import androidx.compose.material.icons.rounded.FilterBAndW
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Grid4x4
import androidx.compose.material.icons.rounded.HdrOn
import androidx.compose.material.icons.rounded.Iso
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ShutterSpeed
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WbCloudy
import androidx.compose.material.icons.rounded.WbIncandescent
import androidx.compose.material.icons.rounded.WbShade
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ActiveProControl
import com.example.data.AspectRatioOption
import com.example.data.AutoEnhanceLevel
import com.example.data.CameraMode
import com.example.data.FlashMode
import com.example.data.HardwareCapabilities
import com.example.data.HistogramData
import com.example.data.IsoSteps
import com.example.data.PhotoStyle
import com.example.data.PortraitApertureSteps
import com.example.data.PortraitLightingMode
import com.example.data.ShutterSpeedStepsNs
import com.example.data.TimerOption
import com.example.data.WhiteBalancePreset
import com.example.ui.theme.FocusGreen
import com.example.ui.theme.GlassCircleButton
import com.example.ui.theme.GlassDivider
import com.example.ui.theme.GlassDrawerCard
import com.example.ui.theme.HistogramBlue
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
import com.example.viewmodel.CameraUiState
import com.example.viewmodel.FocusPointState
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Top telemetry HUD bar styled precisely after the reference Pro Camera screenshots:
 * aperture | shutter | WB | Grid/Matrix | AF | WB icon | EV
 */
@Composable
fun TopTelemetryHudBar(
    state: CameraUiState,
    shutterLabel: String,
    evLabel: String,
    onSelectPro: (ActiveProControl) -> Unit,
    onToggleGrid: () -> Unit,
    onToggleQuickControls: () -> Unit,
    onOpenSettings: () -> Unit,
    onCycleFlash: () -> Unit,
    onToggleAutoEnhance: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Row 1: Minimal Quick Utility Bar (Flash | Quick Controls + | Resolution Pill | MANUAL | Settings)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                GlassCircleButton(
                    onClick = onCycleFlash,
                    visualSize = 36.dp,
                    active = state.flashMode == FlashMode.ON,
                    contentDescription = "Flash mode ${state.flashMode.label}",
                    testTag = "flash_button"
                ) {
                    val icon = when (state.flashMode) {
                        FlashMode.OFF -> Icons.Rounded.FlashOff
                        FlashMode.AUTO -> Icons.Rounded.FlashAuto
                        FlashMode.ON -> Icons.Rounded.FlashOn
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (state.flashMode == FlashMode.ON) LiquidGold else TitaniumWhite,
                        modifier = Modifier.size(18.dp)
                    )
                }

                GlassCircleButton(
                    onClick = onToggleQuickControls,
                    visualSize = 36.dp,
                    active = state.showQuickControlsOverlay,
                    contentDescription = "Customize controls",
                    testTag = "quick_controls_button"
                ) {
                    Icon(
                        imageVector = if (state.showQuickControlsOverlay) Icons.Rounded.Close else Icons.Rounded.Add,
                        contentDescription = null,
                        tint = if (state.showQuickControlsOverlay) LiquidGold else TitaniumWhite,
                        modifier = Modifier.size(19.dp)
                    )
                }

                // One-tap Auto AI Enhance cycle (Off -> Clean HD -> Ultra AI -> Off)
                val enhanceActive = state.settings.autoEnhanceEnabled && state.settings.autoEnhanceLevel != AutoEnhanceLevel.OFF
                val isUltraEnhance = enhanceActive && state.settings.autoEnhanceLevel == AutoEnhanceLevel.ULTRA
                Row(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 40.dp)
                        .clip(RoundedCornerShape(50))
                        .background(
                            when {
                                isUltraEnhance -> LiquidGold
                                enhanceActive -> Color(0x33FFD60A)
                                else -> Color(0x55222224)
                            }
                        )
                        .border(
                            width = if (enhanceActive) 1.dp else 0.7.dp,
                            color = if (enhanceActive) LiquidGold else Color(0x33FFFFFF),
                            shape = RoundedCornerShape(50)
                        )
                        .testTag("auto_enhance_button")
                        .clickable(onClick = onToggleAutoEnhance)
                        .padding(horizontal = 9.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = "Auto AI Enhance ${state.settings.autoEnhanceLevel.displayName}",
                        tint = when {
                            isUltraEnhance -> OledBlack
                            enhanceActive -> LiquidGold
                            else -> TitaniumWhite.copy(alpha = 0.72f)
                        },
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = when {
                            isUltraEnhance -> "AI+"
                            enhanceActive -> "HD"
                            else -> "OFF"
                        },
                        style = TelemetryLabelStyle.copy(fontSize = 8.5.sp, fontWeight = FontWeight.Bold),
                        color = when {
                            isUltraEnhance -> OledBlack
                            enhanceActive -> LiquidGold
                            else -> TitaniumSecondary
                        }
                    )
                }
            }

            // Center Resolution / Format indicator pill
            val resBadge = if (state.mode.isVideo) {
                "${state.settings.videoResolution.label}·${state.settings.videoFrameRate.label}"
            } else {
                buildString {
                    append(state.capabilities.maxPhotoSizeLabel.replace(" ", ""))
                    if (state.isHdrEnabled) append("·HDR")
                }
            }
            Box(
                modifier = Modifier
                    .liquidGlassSurface(
                        shape = RoundedCornerShape(50),
                        fillColor = Color(0x66161618),
                        active = state.isProModeActive
                    )
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = resBadge,
                    style = TelemetryTextStyle.copy(fontSize = 10.sp),
                    color = if (state.isProModeActive) LiquidGold else TitaniumWhite,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                // Yellow MANUAL pill (matches reference image 2)
                Box(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("manual_toggle_button")
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {
                                val next = if (state.activeProControl == ActiveProControl.NONE) {
                                    ActiveProControl.WHITE_BALANCE
                                } else ActiveProControl.NONE
                                onSelectPro(next)
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (state.isProModeActive) LiquidGold else Color(0x66222224))
                            .border(
                                width = 0.8.dp,
                                color = if (state.isProModeActive) LiquidGold else Color(0x40FFFFFF),
                                shape = RoundedCornerShape(50)
                            )
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = if (state.isProModeActive) "MANUAL" else "AUTO",
                            style = TelemetryLabelStyle.copy(
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (state.isProModeActive) OledBlack else TitaniumWhite
                        )
                    }
                }

                GlassCircleButton(
                    onClick = onOpenSettings,
                    visualSize = 36.dp,
                    contentDescription = "Camera Settings",
                    testTag = "settings_button"
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = null,
                        tint = TitaniumWhite,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Row 2: Signature Pro Telemetry Readout Bar (Aperture, Shutter, WB, Grid, AF, Style, EV)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlassSurface(
                    shape = RoundedCornerShape(18.dp),
                    fillColor = Color(0x7A101012),
                    rimWidth = 0.7.dp
                )
                .padding(horizontal = 6.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val blurOn = state.mode == CameraMode.PORTRAIT || (state.lensBlurEnabled && state.portraitApertureFStop < 15.5f)
            val apertureVal = if (blurOn) {
                state.portraitApertureFStop
            } else {
                state.capabilities.apertureValues.getOrElse(state.selectedApertureIndex) { 1.8f }
            }
            TelemetryChip(
                value = String.format(Locale.US, "ƒ%.1f", apertureVal),
                subLabel = if (blurOn) "BLUR" else null,
                subIcon = if (blurOn) null else Icons.Rounded.Camera,
                selected = state.activeProControl == ActiveProControl.APERTURE || blurOn,
                onClick = { onSelectPro(ActiveProControl.APERTURE) },
                testTag = "hud_aperture"
            )
            TelemetryChip(
                value = if (state.manualShutterNs == null) shutterLabel else shutterLabel,
                subIcon = Icons.Rounded.ShutterSpeed,
                selected = state.activeProControl == ActiveProControl.SHUTTER || state.manualShutterNs != null,
                onClick = { onSelectPro(ActiveProControl.SHUTTER) },
                testTag = "hud_shutter"
            )
            TelemetryChip(
                value = String.format(Locale.US, "%.1f", state.wbPreset.kelvin / 1000f),
                subLabel = "WB",
                selected = state.activeProControl == ActiveProControl.WHITE_BALANCE || state.wbPreset != WhiteBalancePreset.AUTO,
                onClick = { onSelectPro(ActiveProControl.WHITE_BALANCE) },
                testTag = "hud_wb"
            )
            // Center Grid matrix icon
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag("hud_grid_toggle")
                    .clickable(onClick = onToggleGrid),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Grid4x4,
                    contentDescription = "Toggle grid",
                    tint = if (state.settings.showGrid) TitaniumWhite else TitaniumSecondary.copy(alpha = 0.5f),
                    modifier = Modifier.size(19.dp)
                )
            }
            TelemetryChip(
                value = if (state.manualFocusNormalized != null) "MF" else "AF",
                subIcon = Icons.Rounded.CenterFocusStrong,
                selected = state.activeProControl == ActiveProControl.FOCUS || state.manualFocusNormalized != null,
                onClick = { onSelectPro(ActiveProControl.FOCUS) },
                testTag = "hud_focus"
            )
            TelemetryChip(
                value = state.manualIso?.toString() ?: "ISO",
                subLabel = if (state.manualIso != null) "MAN" else "AUTO",
                selected = state.activeProControl == ActiveProControl.ISO || state.manualIso != null,
                onClick = { onSelectPro(ActiveProControl.ISO) },
                testTag = "hud_iso"
            )
            TelemetryChip(
                value = evLabel,
                subLabel = "EV",
                selected = state.activeProControl == ActiveProControl.EXPOSURE || state.exposureCompIndex != 0,
                onClick = { onSelectPro(ActiveProControl.EXPOSURE) },
                testTag = "hud_ev"
            )
        }
    }
}

@Composable
private fun TelemetryChip(
    value: String,
    subLabel: String? = null,
    subIcon: ImageVector? = null,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val tint = if (selected) LiquidGold else TitaniumWhite
    Column(
        modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .testTag(testTag)
            .clickable(onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = value,
            style = TelemetryTextStyle.copy(fontSize = 12.sp),
            color = tint,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(2.dp))
        if (subLabel != null) {
            Text(
                text = subLabel,
                style = TelemetryLabelStyle.copy(fontSize = 8.sp),
                color = if (selected) LiquidGold.copy(alpha = 0.9f) else TitaniumSecondary,
                maxLines = 1
            )
        } else if (subIcon != null) {
            Icon(
                imageVector = subIcon,
                contentDescription = null,
                tint = if (selected) LiquidGold else TitaniumSecondary,
                modifier = Modifier.size(11.dp)
            )
        }
    }
}

/**
 * Live RGB Histogram glass overlay matching reference image 5.
 */
@Composable
fun HistogramGlassOverlay(
    data: HistogramData,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .width(86.dp)
            .height(44.dp)
            .liquidGlassSurface(
                shape = RoundedCornerShape(12.dp),
                fillColor = Color(0x88101012),
                rimWidth = 0.7.dp
            )
            .padding(horizontal = 5.dp, vertical = 5.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            fun drawChannel(bins: FloatArray, color: Color) {
                if (bins.isEmpty()) return
                val stepX = w / (bins.size - 1).coerceAtLeast(1)
                val path = Path().apply {
                    moveTo(0f, h)
                    for (i in bins.indices) {
                        lineTo(i * stepX, h - (bins[i].coerceIn(0f, 1f) * h))
                    }
                    lineTo(w, h)
                    close()
                }
                drawPath(path = path, color = color)
            }
            drawChannel(data.red, RecordCrimson.copy(alpha = 0.50f))
            drawChannel(data.green, FocusGreen.copy(alpha = 0.45f))
            drawChannel(data.blue, HistogramBlue.copy(alpha = 0.48f))
            drawChannel(data.luma, PureWhite.copy(alpha = 0.28f))
        }
    }
}

@Composable
fun GridLinesOverlay(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val stroke = 1.dp.toPx()
        val color = Color.White.copy(alpha = 0.26f)
        val thirdW = size.width / 3f
        val thirdH = size.height / 3f
        drawLine(color, Offset(thirdW, 0f), Offset(thirdW, size.height), stroke)
        drawLine(color, Offset(thirdW * 2f, 0f), Offset(thirdW * 2f, size.height), stroke)
        drawLine(color, Offset(0f, thirdH), Offset(size.width, thirdH), stroke)
        drawLine(color, Offset(0f, thirdH * 2f), Offset(size.width, thirdH * 2f), stroke)
    }
}

@Composable
fun HorizonLevelOverlay(
    degrees: Float,
    modifier: Modifier = Modifier
) {
    val isLevel = abs(degrees) < 1.8f
    val color = if (isLevel) LiquidGold else PureWhite.copy(alpha = 0.65f)
    val animAngle by animateFloatAsState(
        targetValue = degrees.coerceIn(-45f, 45f),
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 280f),
        label = "horizon_angle"
    )
    Canvas(
        modifier = modifier
            .fillMaxWidth(0.56f)
            .height(24.dp)
    ) {
        val cy = size.height / 2f
        val cx = size.width / 2f
        val halfLen = size.width * 0.42f
        val rad = Math.toRadians(animAngle.toDouble())
        val dx = (kotlin.math.cos(rad) * halfLen).toFloat()
        val dy = (kotlin.math.sin(rad) * halfLen).toFloat()

        // Fixed outer reference ticks
        drawLine(
            color = PureWhite.copy(alpha = 0.35f),
            start = Offset(0f, cy),
            end = Offset(16.dp.toPx(), cy),
            strokeWidth = 1.4.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawLine(
            color = PureWhite.copy(alpha = 0.35f),
            start = Offset(size.width - 16.dp.toPx(), cy),
            end = Offset(size.width, cy),
            strokeWidth = 1.4.dp.toPx(),
            cap = StrokeCap.Round
        )
        // Rotating horizon indicator
        drawLine(
            color = color,
            start = Offset(cx - dx, cy - dy),
            end = Offset(cx + dx, cy + dy),
            strokeWidth = if (isLevel) 2.2.dp.toPx() else 1.5.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun FocusReticleOverlay(focusPoint: FocusPointState) {
    val sizePx = 76.dp
    Box(
        modifier = Modifier
            .offset {
                IntOffset(
                    x = (focusPoint.x - 38.dp.toPx()).roundToInt(),
                    y = (focusPoint.y - 38.dp.toPx()).roundToInt()
                )
            }
            .size(sizePx)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .border(
                    width = if (focusPoint.isLocked) 2.dp else 1.3.dp,
                    color = LiquidGold,
                    shape = RoundedCornerShape(4.dp)
                )
        )
        if (focusPoint.isLocked) {
            Text(
                text = "AE/AF LOCK",
                style = TelemetryLabelStyle.copy(fontSize = 8.sp, fontWeight = FontWeight.Bold),
                color = OledBlack,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = (-18).dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(LiquidGold)
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            )
        }
    }
}

/**
 * Expandable Liquid Glass bottom Pro Drawer matching reference images 1 & 5.
 * Contains: X close button | Control Title | A (Auto) button | Large Mono Readout | Interactive Dial/Dots
 */
@Composable
fun LiquidGlassProDrawer(
    state: CameraUiState,
    shutterLabel: String,
    evLabel: String,
    onDismiss: () -> Unit,
    onResetAuto: () -> Unit,
    onSelectWb: (WhiteBalancePreset) -> Unit,
    onSelectIso: (Int) -> Unit,
    onSelectShutter: (Long) -> Unit,
    onSelectFocus: (Float) -> Unit,
    onSelectExposure: (Int) -> Unit,
    onSelectAperture: (Int) -> Unit,
    onSelectBlurAperture: (Float) -> Unit,
    onToggleLensBlur: () -> Unit,
    onSelectStyle: (PhotoStyle) -> Unit,
    onImportXml: () -> Unit,
    onSelectLmcPreset: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val active = state.activeProControl
    AnimatedVisibility(
        visible = active != ActiveProControl.NONE,
        enter = fadeIn() + slideInVertically(initialOffsetY = { it / 2 }),
        exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 2 }),
        modifier = modifier
    ) {
        GlassDrawerCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp),
            cornerRadius = 30.dp,
            fillColor = Color(0xD91A1A1D)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Header: X | CONTROL TITLE | A
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    GlassCircleButton(
                        onClick = onDismiss,
                        visualSize = 38.dp,
                        fillColor = Color(0x552C2C2E),
                        contentDescription = "Close manual panel",
                        testTag = "pro_drawer_close"
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = null,
                            tint = TitaniumWhite,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Text(
                        text = active.title,
                        style = MaterialTheme.typography.labelMedium.copy(
                            letterSpacing = 1.4.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = TitaniumSecondary
                    )

                    val isManual = when (active) {
                        ActiveProControl.WHITE_BALANCE -> state.wbPreset != WhiteBalancePreset.AUTO
                        ActiveProControl.ISO -> state.manualIso != null
                        ActiveProControl.SHUTTER -> state.manualShutterNs != null
                        ActiveProControl.FOCUS -> state.manualFocusNormalized != null
                        ActiveProControl.EXPOSURE -> state.exposureCompIndex != 0
                        ActiveProControl.STYLE -> state.selectedStyle != PhotoStyle.STANDARD
                        ActiveProControl.APERTURE -> state.lensBlurEnabled && state.portraitApertureFStop < 15.5f
                        ActiveProControl.NONE -> false
                    }
                    GlassCircleButton(
                        onClick = onResetAuto,
                        visualSize = 38.dp,
                        active = !isManual,
                        fillColor = Color(0x552C2C2E),
                        contentDescription = "Reset to Auto",
                        testTag = "pro_drawer_auto"
                    ) {
                        Text(
                            text = "A",
                            style = TelemetryTextStyle.copy(fontSize = 14.sp),
                            color = if (!isManual) LiquidGold else TitaniumWhite
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Body per active Pro control
                when (active) {
                    ActiveProControl.WHITE_BALANCE -> {
                        Text(
                            text = if (state.wbPreset == WhiteBalancePreset.AUTO) "5100K" else state.wbPreset.label,
                            style = ReadoutLargeStyle,
                            color = TitaniumWhite
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        val wbPresets = WhiteBalancePreset.entries
                        var wbRowWidth by remember { mutableIntStateOf(1) }
                        val wbHaptics = LocalHapticFeedback.current
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onSizeChanged { wbRowWidth = it.width.coerceAtLeast(1) }
                                .pointerInput(wbPresets) {
                                    detectHorizontalDragGestures { change, _ ->
                                        change.consume()
                                        val frac = (change.position.x / wbRowWidth.toFloat()).coerceIn(0f, 0.999f)
                                        val idx = (frac * wbPresets.size).toInt().coerceIn(0, wbPresets.lastIndex)
                                        val target = wbPresets[idx]
                                        if (target != state.wbPreset) {
                                            wbHaptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSelectWb(target)
                                        }
                                    }
                                },
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            wbPresets.forEach { preset ->
                                val selected = state.wbPreset == preset
                                val icon = when (preset) {
                                    WhiteBalancePreset.AUTO -> null
                                    WhiteBalancePreset.INCANDESCENT -> Icons.Rounded.WbIncandescent
                                    WhiteBalancePreset.FLUORESCENT -> Icons.Rounded.WbTwilight
                                    WhiteBalancePreset.DAYLIGHT -> Icons.Rounded.WbSunny
                                    WhiteBalancePreset.CLOUDY -> Icons.Rounded.WbCloudy
                                    WhiteBalancePreset.SHADE -> Icons.Rounded.WbShade
                                }
                                Column(
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onSelectWb(preset) }
                                        .padding(vertical = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (icon != null) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = preset.label,
                                            tint = if (selected) TitaniumWhite else TitaniumSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    } else {
                                        Text(
                                            text = "AWB",
                                            style = TelemetryLabelStyle.copy(fontSize = 9.sp),
                                            color = if (selected) TitaniumWhite else TitaniumSecondary
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(if (selected) 16.dp else 11.dp)
                                            .clip(CircleShape)
                                            .background(if (selected) LiquidGold else Color.Transparent)
                                            .border(
                                                width = 1.6.dp,
                                                color = if (selected) LiquidGold else TitaniumWhite.copy(alpha = 0.7f),
                                                shape = CircleShape
                                            )
                                    )
                                }
                            }
                        }
                    }

                    ActiveProControl.SHUTTER -> {
                        val readout = if (state.manualShutterNs == null) "AUTO ($shutterLabel)" else shutterLabel
                        Text(text = readout, style = ReadoutLargeStyle, color = TitaniumWhite)
                        if (!state.capabilities.supportsManualSensor) {
                            Text(
                                text = "Manual shutter locked by device sensor HAL",
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp),
                                color = TitaniumSecondary
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        TickDialSelector(
                            items = ShutterSpeedStepsNs.map { it.first },
                            selectedIndex = state.manualShutterNs?.let { ns ->
                                ShutterSpeedStepsNs.indexOfFirst { it.second == ns }.takeIf { it >= 0 }
                            } ?: 6,
                            onSelectIndex = { idx -> onSelectShutter(ShutterSpeedStepsNs[idx].second) }
                        )
                    }

                    ActiveProControl.ISO -> {
                        val readout = state.manualIso?.toString() ?: "AUTO"
                        Text(text = readout, style = ReadoutLargeStyle, color = TitaniumWhite)
                        val validIso = remember(state.capabilities.minIso, state.capabilities.maxIso) {
                            IsoSteps.filter { it in state.capabilities.minIso..state.capabilities.maxIso }
                                .ifEmpty { listOf(100, 200, 400, 800, 1600) }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        TickDialSelector(
                            items = validIso.map { it.toString() },
                            selectedIndex = state.manualIso?.let { iso ->
                                validIso.indexOf(iso).takeIf { it >= 0 }
                            } ?: 1.coerceAtMost(validIso.lastIndex),
                            onSelectIndex = { idx -> onSelectIso(validIso[idx]) }
                        )
                    }

                    ActiveProControl.FOCUS -> {
                        val norm = state.manualFocusNormalized
                        val label = when {
                            norm == null -> "AUTO AF"
                            norm < 0.15f -> "MACRO"
                            norm > 0.88f -> "∞ INFINITY"
                            else -> String.format(Locale.US, "%.2f m", 0.1f + norm * 4.9f)
                        }
                        Text(text = label, style = ReadoutLargeStyle, color = TitaniumWhite)
                        val steps = remember { (0..10).map { it / 10f } }
                        Spacer(modifier = Modifier.height(10.dp))
                        TickDialSelector(
                            items = steps.map {
                                when (it) {
                                    0f -> "Macro"
                                    0.5f -> "Mid"
                                    1f -> "∞"
                                    else -> "·"
                                }
                            },
                            selectedIndex = norm?.let { (it * 10f).roundToInt().coerceIn(0, 10) } ?: 5,
                            onSelectIndex = { idx -> onSelectFocus(steps[idx]) }
                        )
                    }

                    ActiveProControl.EXPOSURE -> {
                        Text(text = "$evLabel EV", style = ReadoutLargeStyle, color = TitaniumWhite)
                        val caps = state.capabilities
                        val evIndices = remember(caps.exposureCompMin, caps.exposureCompMax) {
                            (caps.exposureCompMin..caps.exposureCompMax).toList().ifEmpty { (-3..3).toList() }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        TickDialSelector(
                            items = evIndices.map { idx ->
                                String.format(Locale.US, "%+.1f", idx * caps.exposureCompStep)
                            },
                            selectedIndex = evIndices.indexOf(state.exposureCompIndex).coerceAtLeast(0),
                            onSelectIndex = { idx -> onSelectExposure(evIndices[idx]) }
                        )
                    }

                    ActiveProControl.APERTURE -> {
                        val isBlurOn = state.mode == CameraMode.PORTRAIT || (state.lensBlurEnabled && state.portraitApertureFStop < 15.5f)
                        val activeF = state.portraitApertureFStop
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = if (isBlurOn) String.format(Locale.US, "ƒ/%.1f", activeF) else "OPTICAL OFF",
                                style = ReadoutLargeStyle,
                                color = if (isBlurOn) LiquidGold else TitaniumWhite
                            )
                            Box(
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 36.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(if (isBlurOn) LiquidGold else Color(0x553A3A3C))
                                    .border(0.8.dp, if (isBlurOn) LiquidGold else Color(0x40FFFFFF), RoundedCornerShape(50))
                                    .testTag("toggle_lens_blur_pill")
                                    .clickable(onClick = onToggleLensBlur)
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (isBlurOn) "BLUR ON" else "BLUR OFF",
                                    style = TelemetryLabelStyle.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                                    color = if (isBlurOn) OledBlack else TitaniumWhite
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Slide for live creamy background blur (ƒ/1.4 strong → ƒ/16 sharp)",
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 10.5.sp),
                            color = TitaniumSecondary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        val blurIdx = PortraitApertureSteps
                            .indexOfFirst { abs(it - activeF) < 0.05f }
                            .coerceAtLeast(0)
                        TickDialSelector(
                            items = PortraitApertureSteps.map { String.format(Locale.US, "ƒ/%.1f", it) },
                            selectedIndex = blurIdx,
                            onSelectIndex = { idx ->
                                PortraitApertureSteps.getOrNull(idx)?.let(onSelectBlurAperture)
                            }
                        )
                        val hwValues = state.capabilities.apertureValues
                        if (hwValues.size > 1) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("HW", style = TelemetryLabelStyle, color = TitaniumSecondary)
                                hwValues.forEachIndexed { idx, ap ->
                                    val selected = state.selectedApertureIndex == idx
                                    Box(
                                        modifier = Modifier
                                            .defaultMinSize(minWidth = 48.dp, minHeight = 36.dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(if (selected) Color(0x33FFD60A) else Color.Transparent)
                                            .clickable { onSelectAperture(idx) }
                                            .padding(horizontal = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = String.format(Locale.US, "ƒ/%.1f", ap),
                                            style = TelemetryLabelStyle,
                                            color = if (selected) LiquidGold else TitaniumSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    ActiveProControl.STYLE -> {
                        val activeXml = state.activeLmcPreset
                        Text(
                            text = activeXml?.name?.uppercase(Locale.US)
                                ?: state.selectedStyle.displayName.uppercase(Locale.US),
                            style = ReadoutLargeStyle.copy(fontSize = 20.sp),
                            color = TitaniumWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // + Import LMC XML pill
                            Row(
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0x33FFD60A))
                                    .border(1.dp, LiquidGold.copy(alpha = 0.75f), RoundedCornerShape(14.dp))
                                    .testTag("drawer_import_xml_button")
                                    .clickable(onClick = onImportXml)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FileUpload,
                                    contentDescription = "Import LMC XML",
                                    tint = LiquidGold,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Import XML",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = LiquidGold
                                )
                            }

                            // Imported LMC XML preset chips
                            state.lmcPresets.forEach { preset ->
                                val selected = state.activeLmcPresetId == preset.id
                                Box(
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 44.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (selected) LiquidGold else Color(0x552C2C32))
                                        .border(
                                            0.8.dp,
                                            if (selected) LiquidGold else Color(0x44FFD60A),
                                            RoundedCornerShape(14.dp)
                                        )
                                        .clickable {
                                            onSelectLmcPreset(if (selected) null else preset.id)
                                        }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "XML · ${preset.name}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) OledBlack else TitaniumWhite,
                                        maxLines = 1
                                    )
                                }
                            }

                            PhotoStyle.entries.forEach { style ->
                                val selected = state.selectedStyle == style && state.activeLmcPresetId == null
                                Box(
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 44.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (selected) LiquidGold else Color(0x443A3A3C))
                                        .border(
                                            0.8.dp,
                                            if (selected) LiquidGold else Color(0x33FFFFFF),
                                            RoundedCornerShape(14.dp)
                                        )
                                        .clickable {
                                            onSelectLmcPreset(null)
                                            onSelectStyle(style)
                                        }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = style.displayName,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) OledBlack else TitaniumWhite
                                    )
                                }
                            }
                        }
                    }

                    ActiveProControl.NONE -> Unit
                }
            }
        }
    }
}

@Composable
private fun TickDialSelector(
    items: List<String>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit
) {
    if (items.isEmpty()) return
    val clampedInitial = selectedIndex.coerceIn(0, items.lastIndex)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = clampedInitial)
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val itemWidth = 56.dp

    // Sync external resets (e.g., tapping 'A' Auto button) back to dial scroll position
    LaunchedEffect(clampedInitial, items.size) {
        if (!listState.isScrollInProgress && listState.firstVisibleItemIndex != clampedInitial) {
            listState.animateScrollToItem(clampedInitial)
        }
    }

    // Track whichever tick is closest to the center needle during live drag/fling
    LaunchedEffect(listState, items.size) {
        snapshotFlow {
            val layout = listState.layoutInfo
            val center = (layout.viewportStartOffset + layout.viewportEndOffset) / 2
            layout.visibleItemsInfo.minByOrNull { info ->
                abs((info.offset + info.size / 2) - center)
            }?.index
        }
            .distinctUntilChanged()
            .collect { centerIdx ->
                if (centerIdx != null && centerIdx in items.indices && centerIdx != selectedIndex) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectIndex(centerIdx)
                }
            }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(62.dp)
            .testTag("pro_tick_dial"),
        contentAlignment = Alignment.Center
    ) {
        val sidePadding = ((maxWidth - itemWidth) / 2).coerceAtLeast(0.dp)

        LazyRow(
            state = listState,
            flingBehavior = flingBehavior,
            contentPadding = PaddingValues(horizontal = sidePadding),
            verticalAlignment = Alignment.Bottom,
            modifier = Modifier.fillMaxSize()
        ) {
            itemsIndexed(items) { idx, label ->
                val selected = idx == clampedInitial
                Column(
                    modifier = Modifier
                        .width(itemWidth)
                        .height(58.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            scope.launch { listState.animateScrollToItem(idx) }
                            onSelectIndex(idx)
                        }
                        .padding(bottom = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Text(
                        text = label,
                        style = TelemetryTextStyle.copy(
                            fontSize = if (selected) 12.sp else 10.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                        ),
                        color = if (selected) LiquidGold else TitaniumSecondary.copy(alpha = 0.72f),
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .width(if (selected) 2.5.dp else 1.5.dp)
                            .height(if (selected) 22.dp else 12.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (selected) LiquidGold else TitaniumWhite.copy(alpha = 0.48f))
                    )
                }
            }
        }

        // Fixed glowing Liquid Gold center indicator needle
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 4.dp)
                .width(3.dp)
                .height(26.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(LiquidGold)
        )
    }
}

/**
 * Translucent customizable Quick Controls Widget Sheet inspired directly by reference image 2:
 * BASIC (Flash, HDR, Timer, Aspect, Exposure, Styles, Night) & MANUAL (MF, Shutter, WB, ISO, Grid, Level, Histogram)
 */
@Composable
fun QuickControlsWidgetSheet(
    state: CameraUiState,
    onDismiss: () -> Unit,
    onCycleFlash: () -> Unit,
    onToggleHdr: () -> Unit,
    onCycleTimer: () -> Unit,
    onCycleAspect: () -> Unit,
    onToggleGrid: () -> Unit,
    onToggleLevel: () -> Unit,
    onToggleHistogram: () -> Unit,
    onOpenProControl: (ActiveProControl) -> Unit,
    onImportXml: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassDrawerCard(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        cornerRadius = 30.dp,
        fillColor = Color(0xC91C1C1F)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "CONTROL WIDGETS",
                    style = TelemetryLabelStyle.copy(fontSize = 11.sp, letterSpacing = 1.4.sp),
                    color = TitaniumSecondary
                )
                GlassCircleButton(
                    onClick = onDismiss,
                    visualSize = 36.dp,
                    contentDescription = "Close widgets"
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        tint = TitaniumWhite,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // BASIC section
            Text("BASIC", style = TelemetryLabelStyle, color = TitaniumSecondary)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                WidgetCircleItem(
                    label = "FLASH",
                    subValue = state.flashMode.label,
                    icon = when (state.flashMode) {
                        FlashMode.OFF -> Icons.Rounded.FlashOff
                        FlashMode.AUTO -> Icons.Rounded.FlashAuto
                        FlashMode.ON -> Icons.Rounded.FlashOn
                    },
                    active = state.flashMode != FlashMode.OFF,
                    onClick = onCycleFlash
                )
                WidgetCircleItem(
                    label = "HDR",
                    subValue = if (state.isHdrEnabled) "On" else "Off",
                    icon = Icons.Rounded.HdrOn,
                    active = state.isHdrEnabled,
                    onClick = onToggleHdr
                )
                WidgetCircleItem(
                    label = "TIMER",
                    subValue = state.timerOption.label,
                    icon = Icons.Rounded.Timer,
                    active = state.timerOption != TimerOption.OFF,
                    onClick = onCycleTimer
                )
                WidgetCircleItem(
                    label = "ASPECT",
                    subValue = state.aspectRatio.label,
                    icon = Icons.Rounded.AspectRatio,
                    active = state.aspectRatio != AspectRatioOption.RATIO_4_3,
                    onClick = onCycleAspect
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                WidgetCircleItem(
                    label = "STYLES",
                    subValue = state.selectedStyle.displayName.take(6),
                    icon = Icons.Rounded.Palette,
                    active = state.selectedStyle != PhotoStyle.STANDARD,
                    onClick = { onOpenProControl(ActiveProControl.STYLE) }
                )
                WidgetCircleItem(
                    label = "GRID",
                    subValue = if (state.settings.showGrid) "On" else "Off",
                    icon = Icons.Rounded.Grid4x4,
                    active = state.settings.showGrid,
                    onClick = onToggleGrid
                )
                WidgetCircleItem(
                    label = "LEVEL",
                    subValue = if (state.settings.showLevel) "On" else "Off",
                    icon = Icons.Rounded.Straighten,
                    active = state.settings.showLevel,
                    onClick = onToggleLevel
                )
                WidgetCircleItem(
                    label = "HISTO",
                    subValue = if (state.settings.showHistogram) "On" else "Off",
                    icon = Icons.Rounded.BarChart,
                    active = state.settings.showHistogram,
                    onClick = onToggleHistogram
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(GlassDivider)
            )

            // MANUAL section
            Text("MANUAL", style = TelemetryLabelStyle, color = TitaniumSecondary)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                WidgetCircleItem(
                    label = "MF",
                    subValue = if (state.manualFocusNormalized != null) "Man" else "AF",
                    icon = Icons.Rounded.CenterFocusStrong,
                    active = state.manualFocusNormalized != null,
                    onClick = { onOpenProControl(ActiveProControl.FOCUS) }
                )
                WidgetCircleItem(
                    label = "SHUTTER",
                    subValue = if (state.manualShutterNs != null) "Man" else "Auto",
                    icon = Icons.Rounded.ShutterSpeed,
                    active = state.manualShutterNs != null,
                    onClick = { onOpenProControl(ActiveProControl.SHUTTER) }
                )
                WidgetCircleItem(
                    label = "WB",
                    subValue = state.wbPreset.label,
                    icon = Icons.Rounded.WbCloudy,
                    active = state.wbPreset != WhiteBalancePreset.AUTO,
                    onClick = { onOpenProControl(ActiveProControl.WHITE_BALANCE) }
                )
                WidgetCircleItem(
                    label = "EXPOSURE",
                    subValue = "${state.exposureCompIndex}",
                    icon = Icons.Rounded.Exposure,
                    active = state.exposureCompIndex != 0,
                    onClick = { onOpenProControl(ActiveProControl.EXPOSURE) }
                )
            }

            // Quick Import LMC XML Config button
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .liquidGlassSurface(
                        shape = RoundedCornerShape(16.dp),
                        fillColor = Color(0x443A3A3C),
                        active = state.activeLmcPreset != null
                    )
                    .testTag("widget_import_xml_button")
                    .clickable(onClick = onImportXml)
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FileUpload,
                        contentDescription = null,
                        tint = LiquidGold,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = state.activeLmcPreset?.let { "XML Active · ${it.name}" } ?: "Import LMC / GCam XML",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (state.activeLmcPreset != null) LiquidGold else TitaniumWhite
                    )
                }
            }

            // More Settings button
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .liquidGlassSurface(shape = RoundedCornerShape(16.dp), fillColor = Color(0x553A3A3C))
                    .clickable(onClick = onOpenSettings)
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = LiquidGold,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "All Camera Settings & Hardware",
                        style = MaterialTheme.typography.labelLarge,
                        color = TitaniumWhite
                    )
                }
            }
        }
    }
}

@Composable
private fun WidgetCircleItem(
    label: String,
    subValue: String,
    icon: ImageVector,
    active: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(68.dp)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .liquidGlassSurface(
                    shape = CircleShape,
                    fillColor = if (active) Color(0x44FFD60A) else Color(0x552C2C2E),
                    active = active
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) LiquidGold else TitaniumWhite,
                modifier = Modifier.size(21.dp)
            )
        }
        Text(
            text = label,
            style = TelemetryLabelStyle.copy(fontSize = 9.sp),
            color = if (active) LiquidGold else TitaniumWhite,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = subValue,
            style = TelemetryLabelStyle.copy(fontSize = 8.sp, fontWeight = FontWeight.Normal),
            color = TitaniumSecondary,
            maxLines = 1
        )
    }
}

/**
 * Full Portrait Mode Control Deck:
 * - All 6 Portrait Lighting modes (Natural, Studio, Contour, Stage, Stage Mono, High-Key Mono)
 * - Smooth snapping Depth / Aperture bokeh slider (f/1.4 .. f/16)
 * - Skin Retouch / Noise Cleanup pill selector (Off / Soft / Clean)
 */
@Composable
fun PortraitModeDeck(
    lighting: PortraitLightingMode,
    apertureFStop: Float,
    retouchStrength: Float,
    onSelectLighting: (PortraitLightingMode) -> Unit,
    onSelectAperture: (Float) -> Unit,
    onSelectRetouch: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedApertureIdx = PortraitApertureSteps
        .indexOfFirst { abs(it - apertureFStop) < 0.05f }
        .coerceAtLeast(0)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .liquidGlassSurface(
                shape = RoundedCornerShape(24.dp),
                fillColor = Color(0xBD18181B),
                rimWidth = 0.85.dp
            )
            .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Header row: Active Lighting badge + Retouch toggle pills + f-stop readout
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = lighting.displayName.uppercase(Locale.US),
                style = TelemetryLabelStyle.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp),
                color = LiquidGold
            )

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                val levels = listOf("RAW" to 0f, "SOFT" to 0.35f, "PRO" to 0.7f)
                levels.forEach { (lbl, value) ->
                    val active = abs(retouchStrength - value) < 0.16f
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (active) LiquidGold else Color(0x443A3A3C))
                            .clickable { onSelectRetouch(value) }
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = lbl,
                            style = TelemetryLabelStyle.copy(fontSize = 8.sp, fontWeight = FontWeight.Bold),
                            color = if (active) OledBlack else TitaniumWhite
                        )
                    }
                }
            }

            Text(
                text = String.format(Locale.US, "ƒ/%.1f", apertureFStop),
                style = TelemetryTextStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                color = LiquidGold
            )
        }

        // 6 Portrait Lighting Modes horizontal carousel
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PortraitLightingMode.entries.forEach { mode ->
                val selected = mode == lighting
                Box(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 36.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (selected) Color(0x33FFD60A) else Color(0x442C2C30))
                        .border(
                            width = if (selected) 1.dp else 0.6.dp,
                            color = if (selected) LiquidGold else Color(0x2EFFFFFF),
                            shape = RoundedCornerShape(50)
                        )
                        .testTag("portrait_light_${mode.name.lowercase()}")
                        .clickable { onSelectLighting(mode) }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = mode.shortLabel,
                        style = TelemetryLabelStyle.copy(
                            fontSize = 9.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (selected) LiquidGold else TitaniumWhite
                    )
                }
            }
        }

        // Draggable Snapping Depth / Aperture f-stop Dial (f/1.4 .. f/16)
        TickDialSelector(
            items = PortraitApertureSteps.map { String.format(Locale.US, "ƒ/%.1f", it) },
            selectedIndex = selectedApertureIdx,
            onSelectIndex = { idx ->
                PortraitApertureSteps.getOrNull(idx)?.let(onSelectAperture)
            }
        )
    }
}

/**
 * Subtle Portrait subject framing ellipse guide matching pro portrait cameras.
 */
@Composable
fun PortraitFramingGuideOverlay(
    lighting: PortraitLightingMode,
    modifier: Modifier = Modifier
) {
    val accent = when (lighting) {
        PortraitLightingMode.STUDIO -> Color(0x28FFF4DC)
        PortraitLightingMode.CONTOUR -> Color.Black.copy(alpha = 0.45f)
        PortraitLightingMode.STAGE, PortraitLightingMode.STAGE_MONO -> Color.Black.copy(alpha = 0.72f)
        PortraitLightingMode.HIGH_KEY_MONO -> Color.White.copy(alpha = 0.45f)
        PortraitLightingMode.NATURAL -> Color.Transparent
    }
    Box(modifier = modifier.fillMaxSize()) {
        if (accent != Color.Transparent) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val colors = if (lighting == PortraitLightingMode.STUDIO) {
                    listOf(accent, Color.Transparent)
                } else {
                    listOf(Color.Transparent, accent)
                }
                drawRect(
                    brush = Brush.radialGradient(
                        colors = colors,
                        center = Offset(size.width * 0.5f, size.height * 0.42f),
                        radius = size.minDimension * 0.74f
                    )
                )
            }
        }
        // Subtle corner framing brackets centered around portrait area
        Canvas(
            modifier = Modifier
                .align(Alignment.Center)
                .size(width = 210.dp, height = 270.dp)
                .offset(y = (-24).dp)
        ) {
            val stroke = 1.4.dp.toPx()
            val len = 20.dp.toPx()
            val c = LiquidGold.copy(alpha = 0.55f)
            drawLine(c, Offset(0f, 0f), Offset(len, 0f), stroke)
            drawLine(c, Offset(0f, 0f), Offset(0f, len), stroke)
            drawLine(c, Offset(size.width, 0f), Offset(size.width - len, 0f), stroke)
            drawLine(c, Offset(size.width, 0f), Offset(size.width, len), stroke)
            drawLine(c, Offset(0f, size.height), Offset(len, size.height), stroke)
            drawLine(c, Offset(0f, size.height), Offset(0f, size.height - len), stroke)
            drawLine(c, Offset(size.width, size.height), Offset(size.width - len, size.height), stroke)
            drawLine(c, Offset(size.width, size.height), Offset(size.width, size.height - len), stroke)
        }
    }
}

/**
 * Real-time lightweight optical bokeh overlay for live viewfinder blur preview.
 * Captures a tiny downsampled frame from PreviewView (TextureView), applies creamy blur off the UI thread,
 * and masks out the focus center using DstOut so the subject remains razor sharp at full hardware FPS.
 */
@Composable
fun LiveBokehPreviewOverlay(
    previewView: PreviewView,
    blurStrength: Float,
    focusXNorm: Float,
    focusYNorm: Float,
    modifier: Modifier = Modifier
) {
    if (blurStrength <= 0.04f) return
    val clampedBlur = blurStrength.coerceIn(0f, 1f)
    var blurredFrame by remember { androidx.compose.runtime.mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(previewView, (clampedBlur * 10f).roundToInt()) {
        while (isActive) {
            val snap = runCatching {
                if (previewView.isAttachedToWindow && previewView.width > 0 && previewView.height > 0) {
                    grabTinyPreviewFrame(previewView, 96, 128)
                } else null
            }.getOrNull()

            if (snap != null && !snap.isRecycled) {
                val processed = withContext(Dispatchers.Default) {
                    runCatching {
                        val out = com.example.camera.ImageEnhancer.createLiveBlurPreview(snap, clampedBlur)
                        if (out !== snap && !snap.isRecycled) snap.recycle()
                        out
                    }.getOrElse {
                        if (!snap.isRecycled) snap.recycle()
                        null
                    }
                }
                if (processed != null && !processed.isRecycled && isActive) {
                    blurredFrame = processed
                }
            }
            delay(130L)
        }
    }

    val bmp = blurredFrame
    if (bmp != null && !bmp.isRecycled) {
        val alphaAmt = (0.38f + clampedBlur * 0.58f).coerceIn(0f, 0.96f)
        Box(
            modifier = modifier
                .fillMaxSize()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    val cx = size.width * focusXNorm.coerceIn(0.18f, 0.82f)
                    val cy = size.height * focusYNorm.coerceIn(0.18f, 0.74f)
                    val punchRadius = size.minDimension * (0.42f + (1f - clampedBlur) * 0.22f)
                    drawRect(
                        brush = Brush.radialGradient(
                            0.0f to Color.Black,
                            0.48f to Color.Black,
                            1.0f to Color.Transparent,
                            center = Offset(cx, cy),
                            radius = punchRadius
                        ),
                        blendMode = BlendMode.DstOut
                    )
                }
        ) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = alphaAmt,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

private fun grabTinyPreviewFrame(previewView: PreviewView, w: Int = 96, h: Int = 128): Bitmap? {
    for (i in 0 until previewView.childCount) {
        val child = previewView.getChildAt(i)
        if (child is android.view.TextureView && child.isAvailable && child.width > 0 && child.height > 0) {
            val bmp = runCatching { child.getBitmap(w, h) }.getOrNull() ?: continue
            if (!bmp.isRecycled && bmp.width > 0 && bmp.height > 0) return bmp
        }
    }
    val full = runCatching { previewView.bitmap }.getOrNull() ?: return null
    if (full.isRecycled || full.width <= 0 || full.height <= 0) return null
    return runCatching {
        val soft = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
            full.config == Bitmap.Config.HARDWARE
        ) {
            full.copy(Bitmap.Config.ARGB_8888, false) ?: return null
        } else {
            full
        }
        val tiny = Bitmap.createScaledBitmap(soft, w, h, true)
        if (soft !== full && soft !== tiny && !soft.isRecycled) soft.recycle()
        tiny
    }.getOrNull()
}
