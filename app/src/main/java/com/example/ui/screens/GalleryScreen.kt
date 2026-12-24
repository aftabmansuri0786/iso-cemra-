package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.MediaItem
import com.example.ui.components.formatDuration
import com.example.ui.theme.GlassCircleButton
import com.example.ui.theme.GlassDrawerCard
import com.example.ui.theme.LiquidGold
import com.example.ui.theme.OledBlack
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RecordCrimson
import com.example.ui.theme.TelemetryTextStyle
import com.example.ui.theme.TitaniumSecondary
import com.example.ui.theme.TitaniumWhite
import com.example.ui.theme.liquidGlassSurface

@Composable
fun GalleryScreen(
    mediaItems: List<MediaItem>,
    onBack: () -> Unit,
    onSelectItem: (MediaItem) -> Unit
) {
    BackHandler(onBack = onBack)

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Photos, 1 = Videos
    val filtered = remember(mediaItems, selectedTab) {
        if (selectedTab == 0) mediaItems.filter { !it.isVideo } else mediaItems.filter { it.isVideo }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF141417), OledBlack)
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            GlassCircleButton(
                onClick = onBack,
                visualSize = 40.dp,
                contentDescription = "Back to camera",
                testTag = "gallery_back_button"
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = null,
                    tint = TitaniumWhite,
                    modifier = Modifier.size(20.dp)
                )
            }

            // Photos / Videos Segmented Liquid Glass Capsule
            Row(
                modifier = Modifier
                    .liquidGlassSurface(shape = RoundedCornerShape(50), fillColor = Color(0x88242426))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                GalleryTabButton(
                    text = stringResource(R.string.tab_photos),
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    testTag = "tab_photos"
                )
                GalleryTabButton(
                    text = stringResource(R.string.tab_videos),
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    testTag = "tab_videos"
                )
            }

            Spacer(modifier = Modifier.width(48.dp))
        }

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .liquidGlassSurface(shape = RoundedCornerShape(28.dp), fillColor = Color(0x881C1C1E))
                        .padding(horizontal = 28.dp, vertical = 34.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = if (selectedTab == 0) Icons.Rounded.PhotoLibrary else Icons.Rounded.Videocam,
                        contentDescription = null,
                        tint = LiquidGold,
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = stringResource(R.string.gallery_empty_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = TitaniumWhite
                    )
                    Text(
                        text = stringResource(R.string.gallery_empty_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TitaniumSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(filtered, key = { it.id }) { item ->
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF1C1C1E))
                            .clickable { onSelectItem(item) }
                    ) {
                        AsyncImage(
                            model = item.uri,
                            contentDescription = item.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (item.isVideo) {
                            Row(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(6.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(Color(0xAA000000))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = PureWhite,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = formatDuration(item.durationMs / 1000L),
                                    style = TelemetryTextStyle.copy(fontSize = 9.sp),
                                    color = PureWhite
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GalleryTabButton(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = 76.dp, minHeight = 40.dp)
            .clip(RoundedCornerShape(50))
            .background(if (selected) LiquidGold else Color.Transparent)
            .testTag(testTag)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (selected) OledBlack else TitaniumWhite
        )
    }
}

@Composable
fun MediaViewerScreen(
    mediaItems: List<MediaItem>,
    initialItem: MediaItem,
    exifSummary: List<Pair<String, String>>,
    onBack: () -> Unit,
    onEdit: (MediaItem) -> Unit,
    onDelete: (MediaItem) -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val initialIndex = mediaItems.indexOfFirst { it.id == initialItem.id }.coerceAtLeast(0)
    val pagerState = rememberPagerState(initialPage = initialIndex, pageCount = { mediaItems.size.coerceAtLeast(1) })
    val activeItem = mediaItems.getOrElse(pagerState.currentPage) { initialItem }

    var showExif by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val item = mediaItems.getOrElse(page) { initialItem }
            var scale by remember { mutableFloatStateOf(1f) }
            var offset by remember { mutableStateOf(Offset.Zero) }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val nextScale = (scale * zoom).coerceIn(1f, 4f)
                            scale = nextScale
                            offset = if (nextScale > 1.01f) offset + pan else Offset.Zero
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = item.uri,
                    contentDescription = item.displayName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        }
                )
                if (item.isVideo) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(Color(0x991C1C1E))
                            .clickable {
                                val intent = Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(item.uri, item.mimeType)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                runCatching { context.startActivity(intent) }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Play video",
                            tint = PureWhite,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }
            }
        }

        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassCircleButton(onClick = onBack, visualSize = 40.dp, contentDescription = "Back") {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = TitaniumWhite, modifier = Modifier.size(20.dp))
            }
            Text(
                text = activeItem.displayName,
                style = MaterialTheme.typography.labelMedium,
                color = TitaniumWhite,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
            GlassCircleButton(
                onClick = { showExif = !showExif },
                visualSize = 40.dp,
                active = showExif,
                contentDescription = "Photo details"
            ) {
                Icon(Icons.Rounded.Info, null, tint = if (showExif) LiquidGold else TitaniumWhite, modifier = Modifier.size(20.dp))
            }
        }

        // EXIF Overlay Card
        AnimatedVisibility(
            visible = showExif,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 110.dp, start = 16.dp, end = 16.dp)
        ) {
            GlassDrawerCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 24.dp,
                fillColor = Color(0xDD1C1C1E)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("CAPTURE METADATA", style = MaterialTheme.typography.labelSmall, color = LiquidGold)
                    if (exifSummary.isEmpty()) {
                        Text(
                            text = "${activeItem.width} x ${activeItem.height} · ${activeItem.mimeType}",
                            style = TelemetryTextStyle.copy(fontSize = 12.sp),
                            color = TitaniumWhite
                        )
                    } else {
                        exifSummary.forEach { (k, v) ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(k, style = MaterialTheme.typography.bodyMedium, color = TitaniumSecondary)
                                Text(v, style = TelemetryTextStyle.copy(fontSize = 12.sp), color = TitaniumWhite)
                            }
                        }
                    }
                }
            }
        }

        // Bottom Glass Action Dock: Share | Edit | Delete
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 18.dp)
                .liquidGlassSurface(shape = RoundedCornerShape(50), fillColor = Color(0xCC1C1C1E))
                .padding(horizontal = 18.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassCircleButton(
                onClick = {
                    val share = Intent(Intent.ACTION_SEND).apply {
                        type = activeItem.mimeType
                        putExtra(Intent.EXTRA_STREAM, activeItem.uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    runCatching { context.startActivity(Intent.createChooser(share, "Share")) }
                },
                visualSize = 44.dp,
                contentDescription = stringResource(R.string.share),
                testTag = "viewer_share_button"
            ) {
                Icon(Icons.Rounded.Share, null, tint = TitaniumWhite, modifier = Modifier.size(20.dp))
            }

            if (!activeItem.isVideo) {
                GlassCircleButton(
                    onClick = { onEdit(activeItem) },
                    visualSize = 44.dp,
                    active = true,
                    contentDescription = stringResource(R.string.edit),
                    testTag = "viewer_edit_button"
                ) {
                    Icon(Icons.Rounded.Edit, null, tint = LiquidGold, modifier = Modifier.size(20.dp))
                }
            }

            GlassCircleButton(
                onClick = { confirmDelete = true },
                visualSize = 44.dp,
                contentDescription = stringResource(R.string.delete),
                testTag = "viewer_delete_button"
            ) {
                Icon(Icons.Rounded.DeleteOutline, null, tint = RecordCrimson, modifier = Modifier.size(20.dp))
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = Color(0xFF1C1C1E),
            titleContentColor = TitaniumWhite,
            textContentColor = TitaniumSecondary,
            title = { Text("Delete Capture?") },
            text = { Text("This item will be permanently removed from DCIM/CameraPro.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete(activeItem)
                }) {
                    Text(stringResource(R.string.delete), color = RecordCrimson)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text(stringResource(R.string.cancel), color = TitaniumWhite)
                }
            }
        )
    }
}
