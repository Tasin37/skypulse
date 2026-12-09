package com.example.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Dehaze
import androidx.compose.material.icons.rounded.FilterDrama
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Thunderstorm
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.ui.theme.WeatherRainCyan
import com.example.ui.theme.WeatherSnowIce
import com.example.ui.theme.WeatherSunGold
import com.example.ui.theme.WeatherThunderViolet

data class WeatherVisualSpec(
    val icon: ImageVector,
    val tint: Color
)

@Composable
fun rememberWeatherVisual(code: Int, isDay: Boolean): WeatherVisualSpec {
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val primary = MaterialTheme.colorScheme.primary
    return when (code) {
        0 -> if (isDay) {
            WeatherVisualSpec(Icons.Rounded.WbSunny, WeatherSunGold)
        } else {
            WeatherVisualSpec(Icons.Rounded.NightsStay, primary)
        }
        1, 2 -> if (isDay) {
            WeatherVisualSpec(Icons.Rounded.FilterDrama, WeatherSunGold)
        } else {
            WeatherVisualSpec(Icons.Rounded.NightsStay, primary)
        }
        3 -> WeatherVisualSpec(Icons.Rounded.Cloud, onSurfaceVariant)
        45, 48 -> WeatherVisualSpec(Icons.Rounded.Dehaze, onSurfaceVariant)
        51, 53, 55, 56, 57 -> WeatherVisualSpec(Icons.Rounded.Grain, WeatherRainCyan)
        61, 63, 65, 66, 67, 80, 81, 82 -> WeatherVisualSpec(Icons.Rounded.WaterDrop, WeatherRainCyan)
        71, 73, 75, 77, 85, 86 -> WeatherVisualSpec(Icons.Rounded.AcUnit, WeatherSnowIce)
        95, 96, 99 -> WeatherVisualSpec(Icons.Rounded.Thunderstorm, WeatherThunderViolet)
        else -> WeatherVisualSpec(Icons.Rounded.Cloud, onSurfaceVariant)
    }
}

@Composable
fun WeatherConditionIcon(
    code: Int,
    isDay: Boolean,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    overrideTint: Color? = null
) {
    val spec = rememberWeatherVisual(code = code, isDay = isDay)
    Icon(
        imageVector = spec.icon,
        contentDescription = contentDescription,
        tint = overrideTint ?: spec.tint,
        modifier = modifier
    )
}
