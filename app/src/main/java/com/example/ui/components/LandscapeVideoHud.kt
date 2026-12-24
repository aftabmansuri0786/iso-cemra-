package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.ActiveProControl
import com.example.data.ColorSpaceOption
import com.example.data.VideoCodecOption
import com.example.data.VideoFrameRateOption
import com.example.data.VideoResolutionOption
import com.example.ui.theme.FocusGreen
import com.example.ui.theme.GlassCircleButton
import com.example.ui.theme.GlassDivider
import com.example.ui.theme.GlassDrawerCard
import com.example.ui.theme.LiquidGold
import com.example.ui.theme.OledBlack
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RecordCrimson
import com.example.ui.theme.TelemetryLabelStyle
import com.example.ui.theme.TelemetryTextStyle
import com.example.ui.theme.TitaniumSecondary
import com.example.ui.theme.TitaniumWhite
import com.example.ui.theme.liquidGlassSurface
import com.example.viewmodel.CameraUiState
import java.util.Locale

/**
 * Landscape Pro Video HUD matching the user's 3rd & 4th reference images:
 * - Left vertical telemetry strip + live audio VU meter
 * - Expandable frosted-glass Video Format Specification Panel (4K/1080p, 24/30/60, HEVC, SDR/HDR/Log, StatFs storage bar)
 * - Right focal length lens wheel (13, 24mm, 48, 100, 200) + vertical tool pill + red record button + gallery/switch
 */
@Composable
fun LandscapeVideoHud(
    state: CameraUiState,
    zoomRatio: Float,
    isRecording: Boolean,
    recordingDurationSec: Long,
    audioLevel: Float,
    shutterLabel: String,
    evLabel: String,
    onToggleVideoSpecs: () -> Unit,
    onSelectVideoRes: (VideoResolutionOption) -> Unit,
    onSelectFps: (VideoFrameRateOption) -> Unit,
    onSelectCodec: (VideoCodecOption) -> Unit,
    onSelectColorSpace: (ColorSpaceOption) -> Unit,
    onSetZoom: (Float) -> Unit,
    onShutter: () -> Unit,
    onSwitchCamera: () -> Unit,
    onOpenGallery: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenStyle: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // LEFT RAIL: Vertical telemetry + live Audio VU meter
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .width(68.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .liquidGlassSurface(shape = RoundedCornerShape(16.dp), fillColor = Color(0x88101012))
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val ap = state.capabilities.apertureValues.getOrElse(state.selectedApertureIndex) { 1.8f }
                SideMetric("ƒ", String.format(Locale.US, "%.1f", ap), false)
                SideMetric("S", shutterLabel, state.manualShutterNs != null)
                SideMetric("ISO", state.manualIso?.toString() ?: "A", state.manualIso != null)
                SideMetric("WB", "${state.wbPreset.kelvin}", state.wbPreset.label != "AWB")
                SideMetric("EV", evLabel, state.exposureCompIndex != 0)
            }

            // Live Audio Meter VU Bar
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(12.dp)
                        .height(74.dp)
                        .liquidGlassSurface(shape = RoundedCornerShape(6.dp), fillColor = Color(0x88101012))
                        .padding(2.dp),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    val barFraction = if (isRecording) audioLevel.coerceIn(0.08f, 1f) else 0.08f
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(barFraction)
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(RecordCrimson, LiquidGold, FocusGreen)
                                )
                            )
                    )
                }
                Text(
                    text = if (isRecording) formatDuration(recordingDurationSec) else "dB",
                    style = TelemetryLabelStyle.copy(fontSize = 8.sp),
                    color = if (isRecording) RecordCrimson else TitaniumSecondary
                )
            }
        }

        // CENTER: Expandable Video Format Spec Card (matches reference image 3 & 4)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            androidx.compose.animation.AnimatedVisibility(
                visible = state.showVideoSpecSheet,
                enter = fadeIn() + slideInHorizontally(initialOffsetX = { -it / 3 }),
                exit = fadeOut() + slideOutHorizontally(targetOffsetX = { -it / 3 })
            ) {
                GlassDrawerCard(
                    modifier = Modifier
                        .width(360.dp),
                    cornerRadius = 26.dp,
                    fillColor = Color(0xD61C1C20)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Storage remaining header
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlassSurface(shape = RoundedCornerShape(16.dp), fillColor = Color(0x662C2C2E))
                                .padding(12.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = state.storageInfo.formattedDuration(),
                                        style = TelemetryTextStyle.copy(fontSize = 20.sp),
                                        color = TitaniumWhite
                                    )
                                    GlassCircleButton(
                                        onClick = onToggleVideoSpecs,
                                        visualSize = 30.dp,
                                        contentDescription = "Close video specs"
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = null,
                                            tint = TitaniumWhite,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(Color(0x44FFFFFF))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(state.storageInfo.usedFraction)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(LiquidGold)
                                    )
                                }
                                Text(
                                    text = state.storageInfo.formattedUsage(),
                                    style = TelemetryLabelStyle.copy(fontSize = 10.sp),
                                    color = TitaniumSecondary
                                )
                            }
                        }

                        SpecRow(
                            label = "RESOLUTION",
                            options = state.capabilities.supportedVideoResolutions.map { it.label },
                            selected = state.settings.videoResolution.label,
                            onSelect = { lbl ->
                                VideoResolutionOption.entries.firstOrNull { it.label == lbl }?.let(onSelectVideoRes)
                            }
                        )
                        SpecDivider()
                        SpecRow(
                            label = "FRAME RATE",
                            options = state.capabilities.supportedFrameRates.map { it.label },
                            selected = state.settings.videoFrameRate.label,
                            onSelect = { lbl ->
                                VideoFrameRateOption.entries.firstOrNull { it.label == lbl }?.let(onSelectFps)
                            }
                        )
                        SpecDivider()
                        SpecRow(
                            label = "CODEC",
                            options = VideoCodecOption.entries.map { it.label },
                            selected = state.settings.videoCodec.label,
                            onSelect = { lbl ->
                                VideoCodecOption.entries.firstOrNull { it.label == lbl }?.let(onSelectCodec)
                            }
                        )
                        SpecDivider()
                        SpecRow(
                            label = "COLOR SPACE",
                            options = ColorSpaceOption.entries.map { it.label },
                            selected = state.settings.colorSpace.label,
                            onSelect = { lbl ->
                                ColorSpaceOption.entries.firstOrNull { it.label == lbl }?.let(onSelectColorSpace)
                            }
                        )
                    }
                }
            }
        }

        // RIGHT SIDE: Focal wheel + vertical glass tool strip + record shutter column
        Row(
            modifier = Modifier.fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Focal length presets mapped to zoom ratio
            val focalStops = listOf(
                "13" to state.capabilities.minZoom,
                "24\nMM" to 1f,
                "48" to 2f,
                "100" to 4f
            ).filter { it.second <= state.capabilities.maxZoom + 0.05f }

            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                focalStops.reversed().forEach { (label, ratio) ->
                    val active = kotlin.math.abs(zoomRatio - ratio) < 0.28f
                    Box(
                        modifier = Modifier
                            .size(if (active) 44.dp else 36.dp)
                            .clip(CircleShape)
                            .background(if (active) Color(0xAA242426) else Color.Transparent)
                            .border(
                                width = if (active) 1.dp else 0.dp,
                                color = if (active) LiquidGold.copy(alpha = 0.7f) else Color.Transparent,
                                shape = CircleShape
                            )
                            .clickable { onSetZoom(ratio) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = TelemetryTextStyle.copy(fontSize = if (active) 10.sp else 11.sp),
                            color = if (active) LiquidGold else TitaniumWhite.copy(alpha = 0.85f),
                            lineHeight = 11.sp
                        )
                    }
                }
            }

            // Vertical glass tool pill
            Column(
                modifier = Modifier
                    .liquidGlassSurface(shape = RoundedCornerShape(28.dp), fillColor = Color(0x88141416))
                    .padding(vertical = 6.dp, horizontal = 2.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                GlassCircleButton(onClick = onToggleVideoSpecs, visualSize = 36.dp, active = state.showVideoSpecSheet, contentDescription = "Video format") {
                    Icon(Icons.Rounded.Tune, null, tint = if (state.showVideoSpecSheet) LiquidGold else TitaniumWhite, modifier = Modifier.size(18.dp))
                }
                GlassCircleButton(onClick = onOpenStyle, visualSize = 36.dp, contentDescription = "Styles") {
                    Icon(Icons.Rounded.Layers, null, tint = TitaniumWhite, modifier = Modifier.size(18.dp))
                }
                GlassCircleButton(onClick = onOpenSettings, visualSize = 36.dp, contentDescription = "Settings") {
                    Icon(Icons.Rounded.Settings, null, tint = TitaniumWhite, modifier = Modifier.size(18.dp))
                }
            }

            // Rightmost shutter column
            Column(
                modifier = Modifier.fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                GlassCircleButton(onClick = onSwitchCamera, visualSize = 42.dp, contentDescription = "Switch camera") {
                    Icon(Icons.Rounded.Cameraswitch, null, tint = TitaniumWhite, modifier = Modifier.size(20.dp))
                }

                // Red Pro Record Button
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .border(3.dp, PureWhite.copy(alpha = 0.9f), CircleShape)
                        .clickable(onClick = onShutter)
                        .padding(6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (isRecording) 26.dp else 54.dp)
                            .clip(if (isRecording) RoundedCornerShape(6.dp) else CircleShape)
                            .background(RecordCrimson)
                    )
                }

                // Gallery thumbnail
                val latest = state.mediaItems.firstOrNull()
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color(0x66222224))
                        .border(1.5.dp, Color(0x66FFFFFF), CircleShape)
                        .clickable(onClick = onOpenGallery),
                    contentAlignment = Alignment.Center
                ) {
                    if (latest != null) {
                        AsyncImage(
                            model = latest.uri,
                            contentDescription = "Latest capture",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(Icons.Rounded.Videocam, null, tint = TitaniumSecondary, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun SideMetric(label: String, value: String, active: Boolean) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = TelemetryLabelStyle.copy(fontSize = 8.sp), color = if (active) LiquidGold else TitaniumSecondary)
        Text(value, style = TelemetryTextStyle.copy(fontSize = 10.sp), color = if (active) LiquidGold else TitaniumWhite)
    }
}

@Composable
private fun SpecRow(
    label: String,
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = TelemetryLabelStyle.copy(fontSize = 9.sp),
            color = TitaniumSecondary,
            modifier = Modifier.width(86.dp)
        )
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            options.forEach { opt ->
                val isSelected = opt == selected
                Text(
                    text = opt,
                    style = TelemetryTextStyle.copy(
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                    ),
                    color = if (isSelected) LiquidGold else TitaniumWhite.copy(alpha = 0.8f),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 32.dp)
                        .clickable { onSelect(opt) }
                        .padding(vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun SpecDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(0.8.dp)
            .background(GlassDivider)
    )
}

fun formatDuration(totalSeconds: Long): String {
    val mins = totalSeconds / 60
    val secs = totalSeconds % 60
    return String.format(Locale.US, "%02d:%02d", mins, secs)
}
