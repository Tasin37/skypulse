package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AirQualityInfo
import com.example.data.model.DailyForecastPoint
import com.example.data.model.HourlyForecastPoint
import com.example.data.model.SavedLocation
import com.example.data.model.TemperatureUnit
import com.example.data.model.UserPreferences
import com.example.data.model.WeatherForecast
import com.example.data.model.WeatherFormatters
import com.example.data.model.WeatherUiState
import com.example.ui.components.WeatherConditionIcon
import com.example.ui.theme.AqiGoodGreen
import com.example.ui.theme.AqiModerateYellow
import com.example.ui.theme.AqiSensitiveOrange
import com.example.ui.theme.AqiUnhealthyRed
import com.example.ui.theme.AqiVeryUnhealthyPurple
import com.example.ui.theme.WeatherRainCyan
import com.example.ui.theme.WeatherSunGold
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForecastScreen(
    selectedLocation: SavedLocation?,
    weatherUiState: WeatherUiState,
    preferences: UserPreferences,
    isLocatingUser: Boolean,
    onRefresh: () -> Unit,
    onOpenCities: () -> Unit,
    onOpenRadar: () -> Unit,
    onOpenSettings: () -> Unit,
    onRequestCurrentLocation: () -> Unit,
    modifier: Modifier = Modifier
) {
    val forecast = when (weatherUiState) {
        is WeatherUiState.Success -> weatherUiState.forecast
        is WeatherUiState.Error -> weatherUiState.cachedForecast
        WeatherUiState.Loading -> null
    }
    val isRefreshing = (weatherUiState as? WeatherUiState.Success)?.isRefreshing == true

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            when {
                forecast == null && weatherUiState is WeatherUiState.Loading -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator()
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Fetching live atmospheric data...",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                forecast == null && weatherUiState is WeatherUiState.Error -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "Unable to load forecast",
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = weatherUiState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = onRefresh,
                            modifier = Modifier.testTag("retry_forecast_button")
                        ) {
                            Text("Retry")
                        }
                    }
                }

                forecast != null -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 640.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        item {
                            ForecastTopBar(
                                location = selectedLocation,
                                isLocatingUser = isLocatingUser,
                                onOpenCities = onOpenCities,
                                onRequestCurrentLocation = onRequestCurrentLocation,
                                onRefresh = onRefresh,
                                onOpenSettings = onOpenSettings
                            )
                        }

                        item {
                            HeroWeatherCard(
                                forecast = forecast,
                                preferences = preferences,
                                onOpenRadar = onOpenRadar
                            )
                        }

                        if (forecast.hourly.isNotEmpty()) {
                            item {
                                HourlyForecastCard(
                                    hourly = forecast.hourly,
                                    unit = preferences.temperatureUnit
                                )
                            }
                        }

                        item {
                            RadarCalloutCard(
                                locationName = selectedLocation?.name ?: "Selected Area",
                                onOpenRadar = onOpenRadar
                            )
                        }

                        if (forecast.daily.isNotEmpty()) {
                            item {
                                DailyForecastCard(
                                    daily = forecast.daily,
                                    unit = preferences.temperatureUnit
                                )
                            }
                        }

                        item {
                            MetricsBentoGrid(
                                forecast = forecast,
                                preferences = preferences
                            )
                        }

                        item {
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ForecastTopBar(
    location: SavedLocation?,
    isLocatingUser: Boolean,
    onOpenCities: () -> Unit,
    onRequestCurrentLocation: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Surface(
            onClick = onOpenCities,
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .weight(1f, fill = false)
                .minimumInteractiveComponentSize()
                .testTag("city_selector_button")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.LocationOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = location?.name ?: "Select City",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onRequestCurrentLocation,
                enabled = !isLocatingUser,
                modifier = Modifier.testTag("topbar_gps_button")
            ) {
                if (isLocatingUser) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(
                        imageVector = Icons.Rounded.MyLocation,
                        contentDescription = stringResource(R.string.cd_use_current_location)
                    )
                }
            }

            IconButton(
                onClick = onRefresh,
                modifier = Modifier.testTag("topbar_refresh_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = stringResource(R.string.cd_refresh_weather)
                )
            }

            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier.testTag("topbar_settings_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = stringResource(R.string.cd_settings)
                )
            }
        }
    }
}

@Composable
private fun HeroWeatherCard(
    forecast: WeatherForecast,
    preferences: UserPreferences,
    onOpenRadar: () -> Unit
) {
    val current = forecast.current
    val today = forecast.daily.firstOrNull()
    val bannerRes = WeatherFormatters.skyBannerDrawable(current.weatherCode, current.isDay)

    Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(248.dp)
        ) {
            Image(
                painter = painterResource(id = bannerRes),
                contentDescription = "Atmospheric sky illustration",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            // Tinted contrast scrim for crisp readability across day/night/storm illustrations
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0x66081426),
                                Color(0xAA081426)
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(22.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column {
                        Text(
                            text = WeatherFormatters.formatTemp(
                                current.temperatureC,
                                preferences.temperatureUnit
                            ),
                            style = MaterialTheme.typography.displayLarge,
                            color = Color.White
                        )
                        Text(
                            text = WeatherFormatters.wmoDescription(current.weatherCode),
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White.copy(alpha = 0.95f)
                        )
                    }

                    WeatherConditionIcon(
                        code = current.weatherCode,
                        isDay = current.isDay,
                        contentDescription = WeatherFormatters.wmoDescription(current.weatherCode),
                        modifier = Modifier.size(64.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Feels like ${
                                WeatherFormatters.formatTemp(
                                    current.apparentTemperatureC,
                                    preferences.temperatureUnit
                                )
                            }",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.9f)
                        )
                        if (today != null) {
                            Text(
                                text = "H ${
                                    WeatherFormatters.formatTemp(
                                        today.tempMaxC,
                                        preferences.temperatureUnit
                                    )
                                }  •  L ${
                                    WeatherFormatters.formatTemp(
                                        today.tempMinC,
                                        preferences.temperatureUnit
                                    )
                                }",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White.copy(alpha = 0.92f)
                            )
                        }
                    }

                    Surface(
                        onClick = onOpenRadar,
                        shape = RoundedCornerShape(20.dp),
                        color = Color.White.copy(alpha = 0.22f),
                        contentColor = Color.White,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("hero_live_radar_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Radar,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Live Radar",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HourlyForecastCard(
    hourly: List<HourlyForecastPoint>,
    unit: TemperatureUnit
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(vertical = 16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "24-Hour Forecast",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Temp & Precip",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            HourlyTemperatureSparkline(
                hourly = hourly,
                unit = unit,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 18.dp)
            )

            Spacer(modifier = Modifier.height(12.dp))

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(hourly, key = { it.timeIso }) { point ->
                    val isNow = point.hourLabel == "Now"
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (isNow) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        modifier = Modifier.width(68.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = point.hourLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isNow) FontWeight.Bold else FontWeight.Medium,
                                color = if (isNow) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                            WeatherConditionIcon(
                                code = point.weatherCode,
                                isDay = point.isDay,
                                contentDescription = WeatherFormatters.wmoDescription(point.weatherCode),
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                text = WeatherFormatters.formatTemp(point.temperatureC, unit),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (point.precipitationProbability > 0) "${point.precipitationProbability}%" else "—",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (point.precipitationProbability > 15) {
                                    WeatherRainCyan
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HourlyTemperatureSparkline(
    hourly: List<HourlyForecastPoint>,
    unit: TemperatureUnit,
    modifier: Modifier = Modifier
) {
    val lineColor = MaterialTheme.colorScheme.primary
    val fillTop = lineColor.copy(alpha = 0.28f)
    val fillBottom = lineColor.copy(alpha = 0.02f)

    Canvas(modifier = modifier) {
        if (hourly.size < 2) return@Canvas
        val temps = hourly.map { WeatherFormatters.convertTempValue(it.temperatureC, unit) }
        val minTemp = temps.minOrNull() ?: 0f
        val maxTemp = temps.maxOrNull() ?: 1f
        val span = (maxTemp - minTemp).coerceAtLeast(2f)

        val stepX = size.width / (temps.size - 1).coerceAtLeast(1)
        val topPad = 6.dp.toPx()
        val bottomPad = 6.dp.toPx()
        val usableHeight = (size.height - topPad - bottomPad).coerceAtLeast(4f)

        val points = temps.mapIndexed { idx, temp ->
            val norm = (temp - minTemp) / span
            Offset(
                x = idx * stepX,
                y = topPad + usableHeight * (1f - norm)
            )
        }

        val linePath = Path().apply {
            moveTo(points.first().x, points.first().y)
            for (i in 0 until points.lastIndex) {
                val p0 = points[i]
                val p1 = points[i + 1]
                val midX = (p0.x + p1.x) / 2f
                cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
            }
        }

        val fillPath = Path().apply {
            addPath(linePath)
            lineTo(points.last().x, size.height)
            lineTo(points.first().x, size.height)
            close()
        }

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(listOf(fillTop, fillBottom))
        )
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
        )
        drawCircle(
            color = lineColor,
            radius = 4.5.dp.toPx(),
            center = points.first()
        )
    }
}

@Composable
private fun RadarCalloutCard(
    locationName: String,
    onOpenRadar: () -> Unit
) {
    Card(
        onClick = onOpenRadar,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("forecast_radar_callout")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Radar,
                            contentDescription = null,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column {
                    Text(
                        text = "Interactive Doppler Radar",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        text = "Track live rain & storm cells near $locationName",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            FilledTonalButton(onClick = onOpenRadar) {
                Text("Open Map")
            }
        }
    }
}

@Composable
private fun DailyForecastCard(
    daily: List<DailyForecastPoint>,
    unit: TemperatureUnit
) {
    val globalMin = daily.minOfOrNull { it.tempMinC } ?: 0.0
    val globalMax = daily.maxOfOrNull { it.tempMaxC } ?: 30.0
    val globalSpan = (globalMax - globalMin).coerceAtLeast(1.0)

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "${daily.size}-Day Outlook",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            daily.forEach { day ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.width(68.dp)) {
                        Text(
                            text = day.dayLabel,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (day.dayLabel == "Today") FontWeight.Bold else FontWeight.Medium
                        )
                        Text(
                            text = day.dateShortLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        modifier = Modifier.width(64.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        WeatherConditionIcon(
                            code = day.weatherCode,
                            isDay = true,
                            contentDescription = WeatherFormatters.wmoDescription(day.weatherCode),
                            modifier = Modifier.size(22.dp)
                        )
                        if (day.precipitationProbabilityMax >= 15) {
                            Text(
                                text = "${day.precipitationProbabilityMax}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = WeatherRainCyan
                            )
                        }
                    }

                    Text(
                        text = WeatherFormatters.formatTemp(day.tempMinC, unit),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(38.dp)
                    )

                    TemperatureRangeBar(
                        minRatio = ((day.tempMinC - globalMin) / globalSpan).toFloat(),
                        maxRatio = ((day.tempMaxC - globalMin) / globalSpan).toFloat(),
                        modifier = Modifier
                            .weight(1f)
                            .height(8.dp)
                            .padding(horizontal = 6.dp)
                    )

                    Text(
                        text = WeatherFormatters.formatTemp(day.tempMaxC, unit),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.width(38.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TemperatureRangeBar(
    minRatio: Float,
    maxRatio: Float,
    modifier: Modifier = Modifier
) {
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val barBrush = Brush.horizontalGradient(
        colors = listOf(WeatherRainCyan, WeatherSunGold)
    )

    Canvas(modifier = modifier) {
        val radius = CornerRadius(size.height / 2f, size.height / 2f)
        drawRoundRect(
            color = trackColor,
            cornerRadius = radius
        )
        val startX = (minRatio.coerceIn(0f, 1f)) * size.width
        val endX = (maxRatio.coerceIn(0f, 1f)) * size.width
        val barWidth = (endX - startX).coerceAtLeast(size.height)
        drawRoundRect(
            brush = barBrush,
            topLeft = Offset(startX.coerceAtMost(size.width - barWidth), 0f),
            size = Size(barWidth, size.height),
            cornerRadius = radius
        )
    }
}

@Composable
private fun MetricsBentoGrid(
    forecast: WeatherForecast,
    preferences: UserPreferences
) {
    val current = forecast.current
    val today = forecast.daily.firstOrNull()
    val currentHour = forecast.hourly.firstOrNull()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (forecast.airQuality != null) {
            AirQualityCard(airQuality = forecast.airQuality)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MetricTileCard(
                title = "Wind",
                value = WeatherFormatters.formatWind(current.windSpeedKmh, preferences.windSpeedUnit),
                subtitle = "${WeatherFormatters.windCardinal(current.windDirectionDeg)} • Gusts ${
                    WeatherFormatters.formatWind(current.windGustsKmh, preferences.windSpeedUnit)
                }",
                icon = Icons.Rounded.Air,
                modifier = Modifier.weight(1f)
            )
            MetricTileCard(
                title = "Humidity",
                value = "${current.humidityPercent}%",
                subtitle = "Cloud cover ${current.cloudCoverPercent}%",
                icon = Icons.Rounded.WaterDrop,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val uv = currentHour?.uvIndex ?: today?.uvIndexMax ?: 0.0
            MetricTileCard(
                title = "UV Index",
                value = "${uv.toInt()}",
                subtitle = WeatherFormatters.uvCategory(uv),
                icon = Icons.Rounded.WbSunny,
                modifier = Modifier.weight(1f)
            )
            MetricTileCard(
                title = "Pressure",
                value = WeatherFormatters.formatPressure(current.pressureHpa, preferences.pressureUnit),
                subtitle = "Visibility ${
                    WeatherFormatters.formatVisibility(
                        currentHour?.visibilityMeters ?: 10000.0,
                        preferences.windSpeedUnit
                    )
                }",
                icon = Icons.Rounded.Compress,
                modifier = Modifier.weight(1f)
            )
        }

        if (today != null && today.sunriseIso.isNotBlank() && today.sunsetIso.isNotBlank()) {
            SunriseSunsetCard(
                sunrise = WeatherFormatters.formatSunTime(today.sunriseIso),
                sunset = WeatherFormatters.formatSunTime(today.sunsetIso),
                isDay = current.isDay
            )
        }
    }
}

@Composable
private fun AirQualityCard(airQuality: AirQualityInfo) {
    val category = WeatherFormatters.aqiCategory(airQuality.usAqi)
    val badgeColor = when {
        airQuality.usAqi <= 50 -> AqiGoodGreen
        airQuality.usAqi <= 100 -> AqiModerateYellow
        airQuality.usAqi <= 150 -> AqiSensitiveOrange
        airQuality.usAqi <= 200 -> AqiUnhealthyRed
        else -> AqiVeryUnhealthyPurple
    }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Visibility,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Air Quality (US AQI)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = badgeColor.copy(alpha = 0.16f),
                    contentColor = badgeColor
                ) {
                    Text(
                        text = "${airQuality.usAqi} • $category",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            LinearProgressIndicator(
                progress = { (airQuality.usAqi / 250f).coerceIn(0.04f, 1f) },
                color = badgeColor,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "PM2.5: ${"%.1f".format(airQuality.pm25)} µg/m³",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "PM10: ${"%.1f".format(airQuality.pm10)} µg/m³",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "O₃: ${"%.0f".format(airQuality.ozone)} µg/m³",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun MetricTileCard(
    title: String,
    value: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SunriseSunsetCard(
    sunrise: String,
    sunset: String,
    isDay: Boolean
) {
    val arcColor = MaterialTheme.colorScheme.outlineVariant
    val activeArcColor = WeatherSunGold

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.WbTwilight,
                    contentDescription = null,
                    tint = WeatherSunGold,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Daylight Cycle",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
            ) {
                val padX = 24.dp.toPx()
                val arcWidth = size.width - padX * 2
                val arcHeight = size.height * 1.4f
                val topLeft = Offset(padX, 10.dp.toPx())

                drawArc(
                    color = arcColor,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = Size(arcWidth, arcHeight),
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )

                val progress = if (isDay) 0.55f else 0.96f
                drawArc(
                    color = activeArcColor,
                    startAngle = 180f,
                    sweepAngle = 180f * progress,
                    useCenter = false,
                    topLeft = topLeft,
                    size = Size(arcWidth, arcHeight),
                    style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
                )

                val angleRad = PI + PI * progress
                val cx = topLeft.x + arcWidth / 2f + (arcWidth / 2f) * cos(angleRad).toFloat()
                val cy = topLeft.y + arcHeight / 2f + (arcHeight / 2f) * sin(angleRad).toFloat()
                drawCircle(
                    color = if (isDay) WeatherSunGold else arcColor,
                    radius = 6.dp.toPx(),
                    center = Offset(cx, cy)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Sunrise",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = sunrise,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "Sunset",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = sunset,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
