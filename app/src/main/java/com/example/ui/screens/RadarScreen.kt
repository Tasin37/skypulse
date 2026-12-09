package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SatelliteAlt
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.RadarLayerType
import com.example.data.model.SavedLocation
import com.example.data.model.TemperatureUnit
import com.example.data.model.ThemePreference
import com.example.data.model.WeatherFormatters
import com.example.data.radar.RadarTileLoader
import com.example.ui.RadarUiState
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun RadarScreen(
    selectedLocation: SavedLocation?,
    radarUiState: RadarUiState,
    tileLoader: RadarTileLoader,
    temperatureUnit: TemperatureUnit,
    themePreference: ThemePreference,
    onLayerChange: (RadarLayerType) -> Unit,
    onFrameSelect: (Int) -> Unit,
    onTogglePlay: () -> Unit,
    onOpacityChange: (Float) -> Unit,
    onRefreshRadar: () -> Unit,
    modifier: Modifier = Modifier
) {
    val systemDark = isSystemInDarkTheme()
    val useDarkMap = when (themePreference) {
        ThemePreference.DARK -> true
        ThemePreference.LIGHT -> false
        ThemePreference.SYSTEM -> systemDark
    }

    val initialLat = selectedLocation?.latitude ?: 37.7749
    val initialLon = selectedLocation?.longitude ?: -122.4194

    var centerWorldX by remember { mutableDoubleStateOf(lonToWorldX(initialLon)) }
    var centerWorldY by remember { mutableDoubleStateOf(latToWorldY(initialLat)) }
    var zoom by remember { mutableFloatStateOf(5.8f) }
    var lastCenteredKey by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(selectedLocation?.locationKey) {
        val loc = selectedLocation ?: return@LaunchedEffect
        if (loc.locationKey != lastCenteredKey) {
            lastCenteredKey = loc.locationKey
            centerWorldX = lonToWorldX(loc.longitude)
            centerWorldY = latToWorldY(loc.latitude)
        }
    }

    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var tileRenderTick by remember { mutableIntStateOf(0) }
    var showOpacityControl by remember { mutableStateOf(false) }

    val density = LocalDensity.current
    val baseTilePx = with(density) { 256.dp.toPx() }

    val activeFrame = radarUiState.currentFrame
    val timelineHost = radarUiState.timeline?.host

    // Determine visible tiles and fetch missing base & radar tiles asynchronously
    val tileZ = floor(zoom).toInt().coerceIn(2, 10)
    val tileCountAtZ = 1 shl tileZ
    val tileScale = 2.0.pow((zoom - tileZ).toDouble()).toFloat()
    val tileScreenPx = baseTilePx * tileScale
    val worldSpanPx = tileScreenPx * tileCountAtZ

    val visibleTiles = remember(centerWorldX, centerWorldY, zoom, viewportSize, tileZ) {
        if (viewportSize.width == 0 || viewportSize.height == 0) {
            emptyList()
        } else {
            val centerPxX = centerWorldX * worldSpanPx
            val centerPxY = centerWorldY * worldSpanPx
            val leftPx = centerPxX - viewportSize.width / 2.0
            val topPx = centerPxY - viewportSize.height / 2.0
            val rightPx = centerPxX + viewportSize.width / 2.0
            val bottomPx = centerPxY + viewportSize.height / 2.0

            val minTx = floor(leftPx / tileScreenPx).toInt()
            val maxTx = floor(rightPx / tileScreenPx).toInt()
            val minTy = floor(topPx / tileScreenPx).toInt().coerceIn(0, tileCountAtZ - 1)
            val maxTy = floor(bottomPx / tileScreenPx).toInt().coerceIn(0, tileCountAtZ - 1)

            val coords = mutableListOf<TileCoord>()
            for (ty in minTy..maxTy) {
                for (tx in minTx..maxTx) {
                    val wrappedX = ((tx % tileCountAtZ) + tileCountAtZ) % tileCountAtZ
                    coords.add(TileCoord(z = tileZ, x = tx, wrappedX = wrappedX, y = ty))
                }
            }
            coords
        }
    }

    // Load visible base + current radar frame tiles + pre-warm next frame
    LaunchedEffect(visibleTiles, useDarkMap, activeFrame?.path, timelineHost) {
        visibleTiles.forEach { coord ->
            val baseUrl = RadarTileLoader.baseMapTileUrl(coord.z, coord.wrappedX, coord.y, useDarkMap)
            if (tileLoader.getCached(baseUrl) == null) {
                launch {
                    if (tileLoader.loadTile(baseUrl) != null) {
                        tileRenderTick++
                    }
                }
            }

            if (timelineHost != null && activeFrame != null) {
                val overlayReq = buildOverlayTileRequest(
                    host = timelineHost,
                    framePath = activeFrame.path,
                    layer = radarUiState.layer,
                    z = coord.z,
                    wrappedX = coord.wrappedX,
                    y = coord.y
                )
                if (tileLoader.getCached(overlayReq.url) == null) {
                    launch {
                        if (tileLoader.loadTile(overlayReq.url) != null) {
                            tileRenderTick++
                        }
                    }
                }
            }
        }

        // Pre-warm the next 2 frames so playback transitions stay smooth
        if (timelineHost != null && radarUiState.activeFrames.size > 1) {
            val frames = radarUiState.activeFrames
            val next1 = frames[(radarUiState.frameIndex + 1) % frames.size]
            val next2 = frames[(radarUiState.frameIndex + 2) % frames.size]
            listOf(next1, next2).forEach { frame ->
                visibleTiles.take(12).forEach { coord ->
                    val req = buildOverlayTileRequest(
                        host = timelineHost,
                        framePath = frame.path,
                        layer = radarUiState.layer,
                        z = coord.z,
                        wrappedX = coord.wrappedX,
                        y = coord.y
                    )
                    if (tileLoader.getCached(req.url) == null) {
                        launch { tileLoader.loadTile(req.url) }
                    }
                }
            }
        }
    }

    val mapBackground = if (useDarkMap) Color(0xFF0E141B) else Color(0xFFE8EEF5)
    val pinPrimary = MaterialTheme.colorScheme.primary
    val pinContainer = MaterialTheme.colorScheme.primaryContainer

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(mapBackground)
            .onSizeChanged { viewportSize = it }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, gestureZoom, _ ->
                    val currentSpan = baseTilePx * 2.0.pow(zoom.toDouble())
                    centerWorldX = (centerWorldX - pan.x / currentSpan).let { x ->
                        var wx = x % 1.0
                        if (wx < 0.0) wx += 1.0
                        wx
                    }
                    centerWorldY = (centerWorldY - pan.y / currentSpan).coerceIn(0.05, 0.95)
                    zoom = (zoom + ln(gestureZoom.toDouble()).toFloat() / ln(2.0).toFloat())
                        .coerceIn(2.5f, 10.5f)
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = {
                        zoom = (zoom + 1.2f).coerceAtMost(10.5f)
                    }
                )
            }
            .testTag("radar_map_canvas")
    ) {
        // Trigger recomposition when tiles finish downloading
        @Suppress("UNUSED_EXPRESSION")
        tileRenderTick

        Canvas(modifier = Modifier.fillMaxSize()) {
            val centerPxX = centerWorldX * worldSpanPx
            val centerPxY = centerWorldY * worldSpanPx
            val originX = size.width / 2.0 - centerPxX
            val originY = size.height / 2.0 - centerPxY

            visibleTiles.forEach { coord ->
                val dstX = (originX + coord.x * tileScreenPx).roundToInt()
                val dstY = (originY + coord.y * tileScreenPx).roundToInt()
                val nextDstX = (originX + (coord.x + 1) * tileScreenPx).roundToInt()
                val nextDstY = (originY + (coord.y + 1) * tileScreenPx).roundToInt()
                val dstSize = IntSize(
                    width = (nextDstX - dstX).coerceAtLeast(1),
                    height = (nextDstY - dstY).coerceAtLeast(1)
                )
                val dstOffset = IntOffset(dstX, dstY)

                val baseUrl = RadarTileLoader.baseMapTileUrl(coord.z, coord.wrappedX, coord.y, useDarkMap)
                val baseBitmap: ImageBitmap? = tileLoader.getCached(baseUrl)
                if (baseBitmap != null) {
                    drawImage(
                        image = baseBitmap,
                        dstOffset = dstOffset,
                        dstSize = dstSize
                    )
                }

                if (timelineHost != null && activeFrame != null) {
                    val overlayReq = buildOverlayTileRequest(
                        host = timelineHost,
                        framePath = activeFrame.path,
                        layer = radarUiState.layer,
                        z = coord.z,
                        wrappedX = coord.wrappedX,
                        y = coord.y
                    )
                    val overlayBitmap = tileLoader.getCached(overlayReq.url)
                    if (overlayBitmap != null) {
                        val subDiv = overlayReq.subDiv
                        if (subDiv == 1) {
                            drawImage(
                                image = overlayBitmap,
                                dstOffset = dstOffset,
                                dstSize = dstSize,
                                alpha = radarUiState.opacity
                            )
                        } else {
                            val srcW = overlayBitmap.width / subDiv
                            val srcH = overlayBitmap.height / subDiv
                            drawImage(
                                image = overlayBitmap,
                                srcOffset = IntOffset(overlayReq.subX * srcW, overlayReq.subY * srcH),
                                srcSize = IntSize(srcW, srcH),
                                dstOffset = dstOffset,
                                dstSize = dstSize,
                                alpha = radarUiState.opacity
                            )
                        }
                    }
                }
            }

            // Selected City Pin + Radar Sweep Rings
            if (selectedLocation != null) {
                val cityWorldX = lonToWorldX(selectedLocation.longitude)
                val cityWorldY = latToWorldY(selectedLocation.latitude)
                var dx = (cityWorldX - centerWorldX) * worldSpanPx
                // Handle dateline wrap
                if (dx > worldSpanPx / 2.0) dx -= worldSpanPx
                if (dx < -worldSpanPx / 2.0) dx += worldSpanPx
                val dy = (cityWorldY - centerWorldY) * worldSpanPx
                val pinCenter = Offset(
                    x = (size.width / 2.0 + dx).toFloat(),
                    y = (size.height / 2.0 + dy).toFloat()
                )

                drawCircle(
                    color = pinPrimary.copy(alpha = 0.16f),
                    radius = 52.dp.toPx(),
                    center = pinCenter
                )
                drawCircle(
                    color = pinPrimary.copy(alpha = 0.45f),
                    radius = 52.dp.toPx(),
                    center = pinCenter,
                    style = Stroke(width = 1.5.dp.toPx())
                )
                drawCircle(
                    color = pinPrimary.copy(alpha = 0.3f),
                    radius = 28.dp.toPx(),
                    center = pinCenter,
                    style = Stroke(width = 1.dp.toPx())
                )
                drawCircle(
                    color = Color.White,
                    radius = 9.dp.toPx(),
                    center = pinCenter
                )
                drawCircle(
                    color = pinPrimary,
                    radius = 6.dp.toPx(),
                    center = pinCenter
                )
            }
        }

        // Top Floating Layer & City Status Pill
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = 640.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
                tonalElevation = 6.dp,
                shadowElevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = radarUiState.layer == RadarLayerType.PRECIPITATION,
                            onClick = { onLayerChange(RadarLayerType.PRECIPITATION) },
                            label = { Text("Rain Radar") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.WaterDrop,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            modifier = Modifier.testTag("radar_layer_precip")
                        )
                        FilterChip(
                            selected = radarUiState.layer == RadarLayerType.SATELLITE,
                            onClick = { onLayerChange(RadarLayerType.SATELLITE) },
                            label = { Text("Satellite") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.SatelliteAlt,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            modifier = Modifier.testTag("radar_layer_satellite")
                        )
                    }

                    IconButton(
                        onClick = onRefreshRadar,
                        modifier = Modifier.testTag("radar_refresh_button")
                    ) {
                        if (radarUiState.isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh radar timeline"
                            )
                        }
                    }
                }
            }

            // Active City Floating Badge
            if (selectedLocation != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = pinContainer.copy(alpha = 0.92f),
                    shadowElevation = 2.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Layers,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = buildString {
                                append(selectedLocation.name)
                                val t = selectedLocation.lastTempC
                                if (t != null) {
                                    append(" • ")
                                    append(WeatherFormatters.formatTemp(t, temperatureUnit))
                                }
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            if (radarUiState.error != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Text(
                        text = radarUiState.error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }

        // Right Floating Map Controls
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SmallFloatingActionButton(
                onClick = { zoom = (zoom + 1.0f).coerceAtMost(10.5f) },
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag("radar_zoom_in")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.cd_radar_zoom_in)
                )
            }
            SmallFloatingActionButton(
                onClick = { zoom = (zoom - 1.0f).coerceAtLeast(2.5f) },
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag("radar_zoom_out")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Remove,
                    contentDescription = stringResource(R.string.cd_radar_zoom_out)
                )
            }
            SmallFloatingActionButton(
                onClick = {
                    val loc = selectedLocation ?: return@SmallFloatingActionButton
                    centerWorldX = lonToWorldX(loc.longitude)
                    centerWorldY = latToWorldY(loc.latitude)
                    zoom = 6.0f
                },
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.testTag("radar_recenter")
            ) {
                Icon(
                    imageVector = Icons.Rounded.CenterFocusStrong,
                    contentDescription = stringResource(R.string.cd_radar_recenter)
                )
            }
            SmallFloatingActionButton(
                onClick = { showOpacityControl = !showOpacityControl },
                containerColor = if (showOpacityControl) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag("radar_opacity_toggle")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Opacity,
                    contentDescription = "Adjust radar overlay opacity"
                )
            }
        }

        // Bottom Timeline Playback & Legend Card
        Card(
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.95f)
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AnimatedVisibility(visible = showOpacityControl) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Opacity",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = radarUiState.opacity,
                            onValueChange = onOpacityChange,
                            valueRange = 0.25f..1.0f,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("radar_opacity_slider")
                        )
                        Text(
                            text = "${(radarUiState.opacity * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                // Radar Color Legend
                RadarLegendBar(layer = radarUiState.layer)

                val frames = radarUiState.activeFrames
                if (frames.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        FilledIconButton(
                            onClick = onTogglePlay,
                            shape = CircleShape,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("radar_play_pause_button")
                        ) {
                            Icon(
                                imageVector = if (radarUiState.isPlaying) {
                                    Icons.Rounded.Pause
                                } else {
                                    Icons.Rounded.PlayArrow
                                },
                                contentDescription = stringResource(R.string.cd_radar_play_pause)
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val frame = radarUiState.currentFrame
                                val badgeText = when {
                                    frame == null -> "Loading..."
                                    frame.isNowcast -> "FORECAST"
                                    else -> "LIVE RADAR"
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (frame?.isNowcast == true) {
                                        MaterialTheme.colorScheme.tertiaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.primaryContainer
                                    }
                                ) {
                                    Text(
                                        text = badgeText,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (frame?.isNowcast == true) {
                                            MaterialTheme.colorScheme.onTertiaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        },
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }

                                if (frame != null) {
                                    Text(
                                        text = formatRadarTimestamp(frame.timeEpochSec),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            if (frames.size > 1) {
                                Slider(
                                    value = radarUiState.frameIndex.toFloat(),
                                    onValueChange = { onFrameSelect(it.roundToInt()) },
                                    valueRange = 0f..(frames.lastIndex.toFloat()),
                                    steps = (frames.size - 2).coerceAtLeast(0),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(32.dp)
                                        .testTag("radar_timeline_slider")
                                )
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (radarUiState.isLoading) "Loading radar timeline..." else "Radar frames unavailable",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RadarLegendBar(layer: RadarLayerType) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = if (layer == RadarLayerType.PRECIPITATION) "Light" else "Warm",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(
                    if (layer == RadarLayerType.PRECIPITATION) {
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xFF4FC3F7),
                                Color(0xFF29B6F6),
                                Color(0xFF66BB6A),
                                Color(0xFFFFEE58),
                                Color(0xFFFF7043),
                                Color(0xFFAB47BC)
                            )
                        )
                    } else {
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xFF607D8B),
                                Color(0xFFB0BEC5),
                                Color(0xFFECEFF1),
                                Color(0xFFFFFFFF)
                            )
                        )
                    }
                )
        )
        Text(
            text = if (layer == RadarLayerType.PRECIPITATION) "Severe" else "High Cloud",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private data class TileCoord(
    val z: Int,
    val x: Int,
    val wrappedX: Int,
    val y: Int
)

private data class OverlayTileRequest(
    val url: String,
    val subDiv: Int,
    val subX: Int,
    val subY: Int
)

private fun buildOverlayTileRequest(
    host: String,
    framePath: String,
    layer: RadarLayerType,
    z: Int,
    wrappedX: Int,
    y: Int
): OverlayTileRequest {
    val maxZoom = when (layer) {
        RadarLayerType.PRECIPITATION -> RadarTileLoader.MAX_RADAR_TILE_ZOOM
        RadarLayerType.SATELLITE -> RadarTileLoader.MAX_SATELLITE_TILE_ZOOM
    }
    val reqZ = z.coerceAtMost(maxZoom)
    val dz = z - reqZ
    val reqX = wrappedX shr dz
    val reqY = y shr dz
    val subDiv = 1 shl dz
    val subX = wrappedX and (subDiv - 1)
    val subY = y and (subDiv - 1)
    val url = when (layer) {
        RadarLayerType.PRECIPITATION -> RadarTileLoader.radarTileUrl(host, framePath, reqZ, reqX, reqY)
        RadarLayerType.SATELLITE -> RadarTileLoader.satelliteTileUrl(host, framePath, reqZ, reqX, reqY)
    }
    return OverlayTileRequest(url = url, subDiv = subDiv, subX = subX, subY = subY)
}

private fun lonToWorldX(lon: Double): Double = ((lon + 180.0) / 360.0).coerceIn(0.0, 1.0)

private fun latToWorldY(lat: Double): Double {
    val clamped = lat.coerceIn(-85.0511, 85.0511)
    val sinLat = sin(Math.toRadians(clamped))
    val y = 0.5 - ln((1.0 + sinLat) / (1.0 - sinLat)) / (4.0 * PI)
    return y.coerceIn(0.0, 1.0)
}

private fun formatRadarTimestamp(epochSec: Long): String {
    val fmt = SimpleDateFormat("h:mm a", Locale.getDefault())
    return fmt.format(Date(epochSec * 1000L))
}
