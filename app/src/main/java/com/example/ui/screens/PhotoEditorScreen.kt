package com.example.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Tonality
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AutoEnhanceLevel
import com.example.data.CropRatio
import com.example.data.EditAdjustments
import com.example.data.LmcXmlPreset
import com.example.data.MediaRepository
import com.example.data.PhotoStyle
import com.example.ui.theme.GlassCircleButton
import com.example.ui.theme.GlassDrawerCard
import com.example.ui.theme.LiquidGold
import com.example.ui.theme.OledBlack
import com.example.ui.theme.TelemetryLabelStyle
import com.example.ui.theme.TelemetryTextStyle
import com.example.ui.theme.TitaniumSecondary
import com.example.ui.theme.TitaniumWhite
import com.example.ui.theme.liquidGlassSurface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private enum class EditorTab(val label: String) {
    ADJUST("ADJUST"),
    FILTERS("FILTERS"),
    CROP("CROP")
}

private enum class AdjustTool(val label: String) {
    BRIGHTNESS("Brightness"),
    CONTRAST("Contrast"),
    SATURATION("Saturation"),
    SHARPNESS("Sharpness"),
    HIGHLIGHTS("Highlights"),
    SHADOWS("Shadows"),
    TEMPERATURE("Temp"),
    TINT("Tint"),
    PORTRAIT_BLUR("Depth Blur")
}

@Composable
fun PhotoEditorScreen(
    uri: Uri,
    mediaRepository: MediaRepository,
    adjustments: EditAdjustments,
    lmcPresets: List<LmcXmlPreset>,
    enhanceLevel: AutoEnhanceLevel = AutoEnhanceLevel.ULTRA,
    isSaving: Boolean,
    onUpdateAdjustments: ((EditAdjustments) -> EditAdjustments) -> Unit,
    onSave: (applyAutoEnhance: Boolean) -> Unit,
    onCancel: () -> Unit
) {
    BackHandler(onBack = onCancel)

    var originalBitmap by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var baseBitmap by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var enhancedBitmap by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var activeTab by remember { mutableStateOf(EditorTab.ADJUST) }
    var activeTool by remember { mutableStateOf(AdjustTool.BRIGHTNESS) }
    var autoEnhancedApplied by remember(uri) { mutableStateOf(false) }
    var isEnhancing by remember(uri) { mutableStateOf(false) }

    LaunchedEffect(uri) {
        val decoded = mediaRepository.decodeOrientedBitmap(uri, maxDimension = 1280)
        originalBitmap = decoded
        baseBitmap = decoded
        enhancedBitmap = null
        autoEnhancedApplied = false
        isEnhancing = false
    }

    LaunchedEffect(autoEnhancedApplied, originalBitmap) {
        val src = originalBitmap ?: return@LaunchedEffect
        if (!autoEnhancedApplied) {
            baseBitmap = src
            isEnhancing = false
            return@LaunchedEffect
        }
        val cached = enhancedBitmap
        if (cached != null && !cached.isRecycled) {
            baseBitmap = cached
            isEnhancing = false
            return@LaunchedEffect
        }
        isEnhancing = true
        try {
            val cleaned = withContext(Dispatchers.Default) {
                com.example.camera.ImageEnhancer.process(
                    source = src,
                    autoEnhance = true,
                    enhanceLevel = if (enhanceLevel == AutoEnhanceLevel.OFF) AutoEnhanceLevel.CLEAN_HD else enhanceLevel,
                    isPortrait = false,
                    applyBlurLens = false,
                    portraitLighting = com.example.data.PortraitLightingMode.NATURAL,
                    apertureFStop = 16f
                )
            }
            enhancedBitmap = cleaned
            baseBitmap = cleaned
        } finally {
            isEnhancing = false
        }
    }

    LaunchedEffect(baseBitmap, adjustments) {
        val src = baseBitmap ?: return@LaunchedEffect
        val rendered = withContext(Dispatchers.Default) {
            mediaRepository.renderAdjustedBitmap(src, adjustments, addWatermark = false)
        }
        previewBitmap = rendered
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top Header: Cancel | Title | Auto Enhance | Reset | Save Copy
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassCircleButton(
                onClick = onCancel,
                visualSize = 40.dp,
                contentDescription = stringResource(R.string.cancel)
            ) {
                Icon(Icons.Rounded.Close, null, tint = TitaniumWhite, modifier = Modifier.size(20.dp))
            }

            Text(
                text = stringResource(R.string.editor_title),
                style = MaterialTheme.typography.titleMedium,
                color = TitaniumWhite
            )

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                GlassCircleButton(
                    onClick = {
                        if (originalBitmap != null && !isEnhancing) {
                            autoEnhancedApplied = !autoEnhancedApplied
                        }
                    },
                    visualSize = 40.dp,
                    active = autoEnhancedApplied || isEnhancing,
                    contentDescription = "Auto Enhance clean photo",
                    testTag = "editor_auto_enhance_button"
                ) {
                    if (isEnhancing) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = LiquidGold, strokeWidth = 2.dp)
                    } else {
                        Icon(
                            Icons.Rounded.AutoAwesome,
                            null,
                            tint = if (autoEnhancedApplied) LiquidGold else TitaniumWhite,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
                GlassCircleButton(
                    onClick = {
                        autoEnhancedApplied = false
                        onUpdateAdjustments { EditAdjustments() }
                    },
                    visualSize = 40.dp,
                    contentDescription = stringResource(R.string.reset)
                ) {
                    Icon(Icons.Rounded.RestartAlt, null, tint = TitaniumWhite, modifier = Modifier.size(20.dp))
                }

                Box(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 40.dp)
                        .clip(RoundedCornerShape(50))
                        .background(LiquidGold)
                        .testTag("editor_save_button")
                        .clickable(enabled = !isSaving && !isEnhancing) { onSave(autoEnhancedApplied) }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = OledBlack, strokeWidth = 2.dp)
                    } else {
                        Text(
                            text = stringResource(R.string.done),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = OledBlack
                        )
                    }
                }
            }
        }

        // Live Edited Bitmap Canvas
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            val bmp = previewBitmap ?: baseBitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Edited photo preview",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(20.dp))
                )
            } else {
                CircularProgressIndicator(color = LiquidGold)
            }
        }

        // Liquid Glass Editing Control Panel
        GlassDrawerCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            cornerRadius = 28.dp,
            fillColor = Color(0xD91A1A1E)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Active Tab Body
                when (activeTab) {
                    EditorTab.ADJUST -> {
                        val (value, range) = when (activeTool) {
                            AdjustTool.BRIGHTNESS -> adjustments.brightness to (-1f..1f)
                            AdjustTool.CONTRAST -> adjustments.contrast to (-1f..1f)
                            AdjustTool.SATURATION -> adjustments.saturation to (-1f..1f)
                            AdjustTool.SHARPNESS -> adjustments.sharpness to (0f..1f)
                            AdjustTool.HIGHLIGHTS -> adjustments.highlights to (-1f..1f)
                            AdjustTool.SHADOWS -> adjustments.shadows to (-1f..1f)
                            AdjustTool.TEMPERATURE -> adjustments.temperature to (-1f..1f)
                            AdjustTool.TINT -> adjustments.tint to (-1f..1f)
                            AdjustTool.PORTRAIT_BLUR -> adjustments.portraitBlur to (0f..1f)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(activeTool.label.uppercase(), style = TelemetryLabelStyle.copy(fontSize = 10.sp), color = TitaniumSecondary)
                            Text(
                                text = "${(value * 100f).roundToInt()}",
                                style = TelemetryTextStyle.copy(fontSize = 13.sp),
                                color = LiquidGold
                            )
                        }

                        Slider(
                            value = value,
                            valueRange = range,
                            onValueChange = { v ->
                                onUpdateAdjustments { a ->
                                    when (activeTool) {
                                        AdjustTool.BRIGHTNESS -> a.copy(brightness = v)
                                        AdjustTool.CONTRAST -> a.copy(contrast = v)
                                        AdjustTool.SATURATION -> a.copy(saturation = v)
                                        AdjustTool.SHARPNESS -> a.copy(sharpness = v)
                                        AdjustTool.HIGHLIGHTS -> a.copy(highlights = v)
                                        AdjustTool.SHADOWS -> a.copy(shadows = v)
                                        AdjustTool.TEMPERATURE -> a.copy(temperature = v)
                                        AdjustTool.TINT -> a.copy(tint = v)
                                        AdjustTool.PORTRAIT_BLUR -> a.copy(portraitBlur = v)
                                    }
                                }
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = LiquidGold,
                                activeTrackColor = LiquidGold,
                                inactiveTrackColor = Color(0x44FFFFFF)
                            )
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AdjustTool.entries.forEach { tool ->
                                val selected = activeTool == tool
                                Box(
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 40.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (selected) Color(0x33FFD60A) else Color(0x443A3A3C))
                                        .border(
                                            0.8.dp,
                                            if (selected) LiquidGold else Color(0x28FFFFFF),
                                            RoundedCornerShape(14.dp)
                                        )
                                        .clickable { activeTool = tool }
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = tool.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) LiquidGold else TitaniumWhite
                                    )
                                }
                            }
                        }
                    }

                    EditorTab.FILTERS -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            lmcPresets.forEach { preset ->
                                Box(
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0x33FFD60A))
                                        .border(1.dp, LiquidGold.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                                        .clickable {
                                            val mapped = preset.toEditAdjustments()
                                            onUpdateAdjustments {
                                                it.copy(
                                                    brightness = mapped.brightness,
                                                    contrast = mapped.contrast,
                                                    saturation = mapped.saturation,
                                                    sharpness = mapped.sharpness,
                                                    highlights = mapped.highlights,
                                                    shadows = mapped.shadows,
                                                    temperature = mapped.temperature,
                                                    tint = mapped.tint
                                                )
                                            }
                                        }
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "XML · ${preset.name}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = LiquidGold
                                    )
                                }
                            }
                            PhotoStyle.entries.forEach { style ->
                                val selected = adjustments.style == style
                                Box(
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (selected) LiquidGold else Color(0x443A3A3C))
                                        .clickable { onUpdateAdjustments { it.copy(style = style) } }
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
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

                    EditorTab.CROP -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GlassCircleButton(
                                onClick = {
                                    onUpdateAdjustments { it.copy(rotationDegrees = (it.rotationDegrees + 90) % 360) }
                                },
                                visualSize = 44.dp,
                                contentDescription = "Rotate 90 degrees"
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.RotateRight, null, tint = TitaniumWhite)
                            }
                            GlassCircleButton(
                                onClick = {
                                    onUpdateAdjustments { it.copy(flipHorizontal = !it.flipHorizontal) }
                                },
                                visualSize = 44.dp,
                                active = adjustments.flipHorizontal,
                                contentDescription = "Flip horizontal"
                            ) {
                                Icon(Icons.Rounded.Flip, null, tint = if (adjustments.flipHorizontal) LiquidGold else TitaniumWhite)
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CropRatio.entries.forEach { ratio ->
                                val selected = adjustments.cropRatio == ratio
                                Box(
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 58.dp, minHeight = 40.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (selected) LiquidGold else Color(0x443A3A3C))
                                        .clickable { onUpdateAdjustments { it.copy(cropRatio = ratio) } }
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = ratio.label,
                                        style = TelemetryTextStyle.copy(fontSize = 11.sp),
                                        color = if (selected) OledBlack else TitaniumWhite
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom Tab Switcher: ADJUST | FILTERS | CROP
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlassSurface(shape = RoundedCornerShape(50), fillColor = Color(0x552C2C2E))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    EditorTab.entries.forEach { tab ->
                        val selected = activeTab == tab
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 40.dp)
                                .clip(RoundedCornerShape(50))
                                .background(if (selected) Color(0xFF3A3A3E) else Color.Transparent)
                                .clickable { activeTab = tab }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = tab.label,
                                style = TelemetryLabelStyle.copy(
                                    fontSize = 10.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (selected) LiquidGold else TitaniumSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}
