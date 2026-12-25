package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AutoEnhanceLevel
import com.example.data.CameraSettings
import com.example.data.HardwareCapabilities
import com.example.data.PhotoResolutionMode
import com.example.data.LmcXmlPreset
import com.example.data.StorageInfo
import com.example.data.VideoFrameRateOption
import com.example.data.VideoResolutionOption
import com.example.ui.theme.FocusGreen
import com.example.ui.theme.GlassCircleButton
import com.example.ui.theme.GlassDivider
import com.example.ui.theme.LiquidGold
import com.example.ui.theme.OledBlack
import com.example.ui.theme.TelemetryLabelStyle
import com.example.ui.theme.TelemetryTextStyle
import com.example.ui.theme.TitaniumSecondary
import com.example.ui.theme.TitaniumWhite
import com.example.ui.theme.liquidGlassSurface

@Composable
fun SettingsScreen(
    settings: CameraSettings,
    capabilities: HardwareCapabilities,
    storageInfo: StorageInfo,
    lmcPresets: List<LmcXmlPreset>,
    activeLmcPresetId: String?,
    onImportXml: () -> Unit,
    onSelectLmcPreset: (String?) -> Unit,
    onDeleteLmcPreset: (String) -> Unit,
    onUpdateSettings: ((CameraSettings) -> CameraSettings) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val isDark = settings.darkMode
    val bgTop = if (isDark) Color(0xFF141417) else Color(0xFFF2F2F7)
    val bgBottom = if (isDark) OledBlack else Color(0xFFE5E5EA)
    val cardFill = if (isDark) Color(0xB81C1C1F) else Color(0xE6FFFFFF)
    val ink = if (isDark) TitaniumWhite else Color(0xFF111113)
    val inkSub = if (isDark) TitaniumSecondary else Color(0xFF636366)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(bgTop, bgBottom)))
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            GlassCircleButton(onClick = onBack, visualSize = 40.dp, contentDescription = "Back") {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = ink, modifier = Modifier.size(20.dp))
            }
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.titleLarge,
                color = ink
            )
            Spacer(modifier = Modifier.width(48.dp))
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // LMC / GCAM XML CONFIGS
            SettingsGroup(title = "LMC / GCAM XML CONFIGS", fillColor = cardFill) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 52.dp)
                        .testTag("settings_import_xml_button")
                        .clickable(onClick = onImportXml)
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Import .xml Config File",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = LiquidGold
                        )
                        Text(
                            text = "Maps color, saturation, contrast, sharpness, WB, EV, shadows, highlights & HDR",
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp),
                            color = inkSub
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.Rounded.FileUpload,
                        contentDescription = "Import XML",
                        tint = LiquidGold,
                        modifier = Modifier.size(22.dp)
                    )
                }

                if (lmcPresets.isNotEmpty()) {
                    lmcPresets.forEach { preset ->
                        RowDivider()
                        val isActive = preset.id == activeLmcPresetId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 52.dp)
                                .clickable { onSelectLmcPreset(if (isActive) null else preset.id) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = preset.name,
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (isActive) LiquidGold else ink
                                    )
                                    Text(
                                        text = "${preset.mappedKeysCount}/${preset.totalKeysCount}",
                                        style = TelemetryLabelStyle.copy(fontSize = 9.sp),
                                        color = if (isActive) LiquidGold else inkSub
                                    )
                                }
                                val detailText = preset.mappedSummary.take(3).joinToString(" · ")
                                    .ifBlank { preset.sourceFilename }
                                Text(
                                    text = detailText,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp),
                                    color = inkSub
                                )
                            }
                            GlassCircleButton(
                                onClick = { onDeleteLmcPreset(preset.id) },
                                visualSize = 34.dp,
                                contentDescription = "Delete preset ${preset.name}"
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = null,
                                    tint = Color(0xFFFF453A),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                } else {
                    RowDivider()
                    Text(
                        text = "No XML presets imported yet. Tap above to pick an LMC 8.4 / GCam .xml file from your phone. Private GCam LibPatcher binary keys are automatically skipped.",
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.5.sp),
                        color = inkSub,
                        modifier = Modifier.padding(vertical = 10.dp)
                    )
                }
            }

            // FORMATS & RESOLUTION
            SettingsGroup(title = "FORMATS & VIDEO", fillColor = cardFill) {
                SelectorRow(
                    title = "Photo Resolution",
                    options = PhotoResolutionMode.entries.map { it.shortLabel },
                    selected = settings.photoResolutionMode.shortLabel,
                    onSelect = { lbl ->
                        PhotoResolutionMode.entries.firstOrNull { it.shortLabel == lbl }?.let { mode ->
                            onUpdateSettings {
                                it.copy(
                                    photoResolutionMode = mode,
                                    photoResolution = "Max (${mode.shortLabel})"
                                )
                            }
                        }
                    },
                    ink = ink
                )
                RowDivider()
                InfoRow(
                    title = "Hardware Sensor Max",
                    value = capabilities.maxPhotoSizeLabel,
                    ink = ink,
                    inkSub = inkSub
                )
                if (settings.photoResolutionMode.maxMegapixels > capabilities.maxPhotoMegapixels + 4) {
                    Text(
                        text = "Your lens reports max ${capabilities.maxPhotoMegapixels} MP hardware output — auto-capped safely to real sensor pixels (no fake upscaling).",
                        style = MaterialTheme.typography.bodySmall,
                        color = inkSub,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }
                RowDivider()
                SelectorRow(
                    title = "Video Resolution",
                    options = capabilities.supportedVideoResolutions.map { it.label },
                    selected = settings.videoResolution.label,
                    onSelect = { lbl ->
                        VideoResolutionOption.entries.firstOrNull { it.label == lbl }?.let { res ->
                            onUpdateSettings { it.copy(videoResolution = res) }
                        }
                    },
                    ink = ink
                )
                RowDivider()
                SelectorRow(
                    title = "Frame Rate",
                    options = capabilities.supportedFrameRates.map { "${it.label} FPS" },
                    selected = "${settings.videoFrameRate.label} FPS",
                    onSelect = { lbl ->
                        val fps = lbl.substringBefore(" ").toIntOrNull()
                        VideoFrameRateOption.entries.firstOrNull { it.fps == fps }?.let { opt ->
                            onUpdateSettings { it.copy(videoFrameRate = opt) }
                        }
                    },
                    ink = ink
                )
                RowDivider()
                InfoRow("Save Location", "${settings.saveLocationLabel} (${storageInfo.formattedDuration()} left)", ink, inkSub)
            }

            // COMPOSITION & CAPTURE
            SettingsGroup(title = "COMPOSITION & CONTROLS", fillColor = cardFill) {
                SelectorRow(
                    title = "Auto AI Enhance",
                    options = AutoEnhanceLevel.entries.map { it.shortLabel },
                    selected = if (!settings.autoEnhanceEnabled) AutoEnhanceLevel.OFF.shortLabel else settings.autoEnhanceLevel.shortLabel,
                    onSelect = { lbl ->
                        val level = AutoEnhanceLevel.entries.firstOrNull { it.shortLabel == lbl } ?: AutoEnhanceLevel.CLEAN_HD
                        onUpdateSettings {
                            it.copy(
                                autoEnhanceEnabled = level != AutoEnhanceLevel.OFF,
                                autoEnhanceLevel = level
                            )
                        }
                    },
                    ink = ink
                )
                RowDivider()
                SelectorRow(
                    title = "Portrait Skin Cleanup",
                    options = listOf("Off", "Soft", "Clean"),
                    selected = when {
                        settings.portraitRetouchStrength < 0.1f -> "Off"
                        settings.portraitRetouchStrength < 0.52f -> "Soft"
                        else -> "Clean"
                    },
                    onSelect = { lbl ->
                        val valFloat = when (lbl) {
                            "Off" -> 0f
                            "Soft" -> 0.35f
                            else -> 0.7f
                        }
                        onUpdateSettings { it.copy(portraitRetouchStrength = valFloat) }
                    },
                    ink = ink
                )
                RowDivider()
                ToggleRow("Rule-of-Thirds Grid", settings.showGrid, ink) { v ->
                    onUpdateSettings { it.copy(showGrid = v) }
                }
                RowDivider()
                ToggleRow("Horizon Level", settings.showLevel, ink) { v ->
                    onUpdateSettings { it.copy(showLevel = v) }
                }
                RowDivider()
                ToggleRow("Live RGB Histogram", settings.showHistogram, ink) { v ->
                    onUpdateSettings { it.copy(showHistogram = v) }
                }
                RowDivider()
                ToggleRow("Volume-Button Shutter", settings.volumeButtonShutter, ink) { v ->
                    onUpdateSettings { it.copy(volumeButtonShutter = v) }
                }
                RowDivider()
                ToggleRow("Pro Watermark", settings.watermarkEnabled, ink) { v ->
                    onUpdateSettings { it.copy(watermarkEnabled = v) }
                }
                RowDivider()
                ToggleRow("Haptic Feedback", settings.hapticFeedback, ink) { v ->
                    onUpdateSettings { it.copy(hapticFeedback = v) }
                }
                RowDivider()
                ToggleRow("Mirror Front Camera", settings.mirrorFrontCamera, ink) { v ->
                    onUpdateSettings { it.copy(mirrorFrontCamera = v) }
                }
                if (capabilities.supportsRawDng) {
                    RowDivider()
                    ToggleRow("Save RAW / DNG Info", settings.saveRawWhenSupported, ink) { v ->
                        onUpdateSettings { it.copy(saveRawWhenSupported = v) }
                    }
                }
            }

            // APPEARANCE & LANGUAGE
            SettingsGroup(title = "APPEARANCE & LANGUAGE", fillColor = cardFill) {
                ToggleRow("Dark Mode (OLED)", settings.darkMode, ink) { v ->
                    onUpdateSettings { it.copy(darkMode = v) }
                }
                RowDivider()
                SelectorRow(
                    title = "Language",
                    options = listOf("English", "हिन्दी"),
                    selected = if (settings.languageCode == "hi") "हिन्दी" else "English",
                    onSelect = { lbl ->
                        val code = if (lbl == "हिन्दी") "hi" else "en"
                        onUpdateSettings { it.copy(languageCode = code) }
                    },
                    ink = ink
                )
            }

            // REAL DETECTED HARDWARE CAPABILITIES
            SettingsGroup(title = "DETECTED HARDWARE CAPABILITIES", fillColor = cardFill) {
                CapabilityRow("Camera Sensor", capabilities.sensorName, true, ink, inkSub)
                RowDivider()
                CapabilityRow("Zoom Range", String.format(java.util.Locale.US, "%.1fx – %.1fx", capabilities.minZoom, capabilities.maxZoom), true, ink, inkSub)
                RowDivider()
                CapabilityRow("Manual Sensor (ISO / Shutter)", if (capabilities.supportsManualSensor) "Supported" else "Auto Only", capabilities.supportsManualSensor, ink, inkSub)
                RowDivider()
                CapabilityRow("ISO Range", "${capabilities.minIso} – ${capabilities.maxIso}", true, ink, inkSub)
                RowDivider()
                CapabilityRow("RAW / DNG Capture", if (capabilities.supportsRawDng) "Supported" else "Unavailable", capabilities.supportsRawDng, ink, inkSub)
                RowDivider()
                CapabilityRow("4K Video Recording", if (capabilities.supports4K) "Supported" else "1080p Max", capabilities.supports4K, ink, inkSub)
                RowDivider()
                CapabilityRow("60 FPS Video", if (capabilities.supports60Fps) "Supported" else "30 FPS Max", capabilities.supports60Fps, ink, inkSub)
                RowDivider()
                CapabilityRow("Video Stabilization", if (capabilities.supportsStabilization) "Active" else "Standard", capabilities.supportsStabilization, ink, inkSub)
                RowDivider()
                CapabilityRow("HDR Extension", if (capabilities.supportsHdrExtension) "Hardware Ext" else "Software", capabilities.supportsHdrExtension, ink, inkSub)
                RowDivider()
                CapabilityRow("Night Extension", if (capabilities.supportsNightExtension) "Hardware Ext" else "Max Quality", capabilities.supportsNightExtension, ink, inkSub)
                RowDivider()
                CapabilityRow(
                    title = "Optical Blur Lens / Bokeh",
                    value = if (capabilities.supportsBokehExtension) "Hardware + Optical" else "Optical Engine",
                    supported = true,
                    ink = ink,
                    inkSub = inkSub
                )
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun SettingsGroup(
    title: String,
    fillColor: Color,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = TelemetryLabelStyle.copy(fontSize = 10.sp, letterSpacing = 1.2.sp),
            color = TitaniumSecondary,
            modifier = Modifier.padding(start = 8.dp)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlassSurface(shape = RoundedCornerShape(22.dp), fillColor = fillColor)
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    checked: Boolean,
    ink: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = ink)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = OledBlack,
                checkedTrackColor = LiquidGold,
                uncheckedThumbColor = TitaniumWhite,
                uncheckedTrackColor = Color(0x5548484A)
            )
        )
    }
}

@Composable
private fun InfoRow(
    title: String,
    value: String,
    ink: Color,
    inkSub: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = ink)
        Text(value, style = TelemetryTextStyle.copy(fontSize = 12.sp), color = inkSub)
    }
}

@Composable
private fun SelectorRow(
    title: String,
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    ink: Color
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = ink)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            options.forEach { opt ->
                val isSelected = opt == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) LiquidGold else Color(0x443A3A3C))
                        .clickable { onSelect(opt) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = opt,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (isSelected) OledBlack else TitaniumWhite
                    )
                }
            }
        }
    }
}

@Composable
private fun CapabilityRow(
    title: String,
    value: String,
    supported: Boolean,
    ink: Color,
    inkSub: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 46.dp)
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.bodyMedium, color = ink, modifier = Modifier.weight(1f))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = if (supported) Icons.Rounded.CheckCircle else Icons.Rounded.Info,
                contentDescription = null,
                tint = if (supported) FocusGreen else inkSub,
                modifier = Modifier.size(16.dp)
            )
            Text(value, style = TelemetryTextStyle.copy(fontSize = 11.5.sp), color = if (supported) ink else inkSub)
        }
    }
}

@Composable
private fun RowDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(0.8.dp)
            .background(GlassDivider)
    )
}
