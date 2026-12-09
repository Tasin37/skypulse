package com.example.data.model

import com.example.R
import kotlin.math.roundToInt

enum class TemperatureUnit(val symbol: String, val label: String) {
    CELSIUS("°C", "Celsius (°C)"),
    FAHRENHEIT("°F", "Fahrenheit (°F)")
}

enum class WindSpeedUnit(val symbol: String, val label: String) {
    KMH("km/h", "Kilometers/hour (km/h)"),
    MPH("mph", "Miles/hour (mph)"),
    MS("m/s", "Meters/second (m/s)")
}

enum class PressureUnit(val symbol: String, val label: String) {
    HPA("hPa", "Hectopascals (hPa)"),
    INHG("inHg", "Inches of Mercury (inHg)")
}

enum class ThemePreference(val label: String) {
    SYSTEM("System Default"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class RadarLayerType(val label: String) {
    PRECIPITATION("Precipitation"),
    SATELLITE("Satellite IR")
}

data class UserPreferences(
    val temperatureUnit: TemperatureUnit = TemperatureUnit.CELSIUS,
    val windSpeedUnit: WindSpeedUnit = WindSpeedUnit.KMH,
    val pressureUnit: PressureUnit = PressureUnit.HPA,
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val dynamicColor: Boolean = true
)

data class SavedLocation(
    val id: Long = 0L,
    val name: String,
    val region: String,
    val country: String,
    val latitude: Double,
    val longitude: Double,
    val timezone: String,
    val isSelected: Boolean = false,
    val isCurrentLocation: Boolean = false,
    val lastTempC: Double? = null,
    val lastWeatherCode: Int? = null,
    val lastIsDay: Boolean = true,
    val sortOrder: Int = 0
) {
    val displaySubtitle: String
        get() = listOf(region, country).filter { it.isNotBlank() }.joinToString(", ")

    val locationKey: String
        get() = "${"%.4f".format(latitude)}_${"%.4f".format(longitude)}"
}

data class LocationSearchResult(
    val id: Long,
    val name: String,
    val region: String,
    val country: String,
    val latitude: Double,
    val longitude: Double,
    val timezone: String
) {
    val subtitle: String
        get() = listOf(region, country).filter { it.isNotBlank() }.joinToString(", ")
}

data class CurrentWeather(
    val timeIso: String,
    val temperatureC: Double,
    val apparentTemperatureC: Double,
    val humidityPercent: Int,
    val isDay: Boolean,
    val precipitationMm: Double,
    val weatherCode: Int,
    val cloudCoverPercent: Int,
    val pressureHpa: Double,
    val windSpeedKmh: Double,
    val windDirectionDeg: Int,
    val windGustsKmh: Double
)

data class HourlyForecastPoint(
    val timeIso: String,
    val hourLabel: String,
    val temperatureC: Double,
    val precipitationProbability: Int,
    val precipitationMm: Double,
    val weatherCode: Int,
    val isDay: Boolean,
    val uvIndex: Double,
    val visibilityMeters: Double,
    val windSpeedKmh: Double
)

data class DailyForecastPoint(
    val dateIso: String,
    val dayLabel: String,
    val dateShortLabel: String,
    val weatherCode: Int,
    val tempMaxC: Double,
    val tempMinC: Double,
    val sunriseIso: String,
    val sunsetIso: String,
    val uvIndexMax: Double,
    val precipitationSumMm: Double,
    val precipitationProbabilityMax: Int,
    val windSpeedMaxKmh: Double
)

data class AirQualityInfo(
    val usAqi: Int,
    val pm25: Double,
    val pm10: Double,
    val ozone: Double,
    val nitrogenDioxide: Double
)

data class WeatherForecast(
    val locationKey: String,
    val timezone: String,
    val utcOffsetSeconds: Int,
    val current: CurrentWeather,
    val hourly: List<HourlyForecastPoint>,
    val daily: List<DailyForecastPoint>,
    val airQuality: AirQualityInfo?,
    val fetchedAtMillis: Long
)

data class RadarFrame(
    val timeEpochSec: Long,
    val path: String,
    val isNowcast: Boolean
)

data class RadarTimeline(
    val host: String,
    val generatedEpochSec: Long,
    val precipitationFrames: List<RadarFrame>,
    val satelliteFrames: List<RadarFrame>
)

sealed interface WeatherUiState {
    data object Loading : WeatherUiState
    data class Success(val forecast: WeatherForecast, val isRefreshing: Boolean = false) : WeatherUiState
    data class Error(val message: String, val cachedForecast: WeatherForecast? = null) : WeatherUiState
}

object WeatherFormatters {
    fun formatTemp(tempC: Double, unit: TemperatureUnit, includeUnit: Boolean = false): String {
        val value = when (unit) {
            TemperatureUnit.CELSIUS -> tempC
            TemperatureUnit.FAHRENHEIT -> tempC * 9.0 / 5.0 + 32.0
        }.roundToInt()
        return if (includeUnit) "$value${unit.symbol}" else "$value°"
    }

    fun convertTempValue(tempC: Double, unit: TemperatureUnit): Float {
        return when (unit) {
            TemperatureUnit.CELSIUS -> tempC.toFloat()
            TemperatureUnit.FAHRENHEIT -> (tempC * 9.0 / 5.0 + 32.0).toFloat()
        }
    }

    fun formatWind(speedKmh: Double, unit: WindSpeedUnit): String {
        val value = when (unit) {
            WindSpeedUnit.KMH -> speedKmh
            WindSpeedUnit.MPH -> speedKmh * 0.621371
            WindSpeedUnit.MS -> speedKmh / 3.6
        }
        return "${value.roundToInt()} ${unit.symbol}"
    }

    fun formatPressure(hpa: Double, unit: PressureUnit): String {
        return when (unit) {
            PressureUnit.HPA -> "${hpa.roundToInt()} hPa"
            PressureUnit.INHG -> "${"%.2f".format(hpa * 0.02953)} inHg"
        }
    }

    fun formatVisibility(meters: Double, windUnit: WindSpeedUnit): String {
        return if (windUnit == WindSpeedUnit.MPH) {
            val miles = meters / 1609.34
            "${"%.1f".format(miles)} mi"
        } else {
            val km = meters / 1000.0
            "${"%.1f".format(km)} km"
        }
    }

    fun windCardinal(degrees: Int): String {
        val dirs = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        val index = (((degrees % 360) + 360) % 360 / 45.0).roundToInt() % 8
        return dirs[index]
    }

    fun uvCategory(uv: Double): String = when {
        uv < 3.0 -> "Low"
        uv < 6.0 -> "Moderate"
        uv < 8.0 -> "High"
        uv < 11.0 -> "Very High"
        else -> "Extreme"
    }

    fun aqiCategory(aqi: Int): String = when {
        aqi <= 50 -> "Good"
        aqi <= 100 -> "Moderate"
        aqi <= 150 -> "Sensitive"
        aqi <= 200 -> "Unhealthy"
        else -> "Very Unhealthy"
    }

    fun wmoDescription(code: Int): String = when (code) {
        0 -> "Clear Sky"
        1 -> "Mainly Clear"
        2 -> "Partly Cloudy"
        3 -> "Overcast"
        45, 48 -> "Foggy"
        51 -> "Light Drizzle"
        53 -> "Drizzle"
        55 -> "Dense Drizzle"
        56, 57 -> "Freezing Drizzle"
        61 -> "Light Rain"
        63 -> "Moderate Rain"
        65 -> "Heavy Rain"
        66, 67 -> "Freezing Rain"
        71 -> "Light Snow"
        73 -> "Snowfall"
        75 -> "Heavy Snow"
        77 -> "Snow Grains"
        80 -> "Light Showers"
        81 -> "Rain Showers"
        82 -> "Heavy Showers"
        85, 86 -> "Snow Showers"
        95 -> "Thunderstorm"
        96, 99 -> "Severe Storm"
        else -> "Cloudy"
    }

    fun isStormOrRain(code: Int): Boolean = code in listOf(
        51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82, 95, 96, 99
    )

    fun isSnow(code: Int): Boolean = code in listOf(71, 73, 75, 77, 85, 86)

    fun skyBannerDrawable(code: Int, isDay: Boolean): Int {
        return when {
            isStormOrRain(code) -> R.drawable.img_sky_storm_1796761655404
            !isDay -> R.drawable.img_sky_night_1796761657242
            else -> R.drawable.img_sky_day_1796761655239
        }
    }

    fun formatSunTime(isoTime: String): String {
        val tIndex = isoTime.indexOf('T')
        if (tIndex == -1 || isoTime.length < tIndex + 6) return "--:--"
        return isoTime.substring(tIndex + 1, tIndex + 6)
    }
}
