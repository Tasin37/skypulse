package com.example.data.repository

import android.annotation.SuppressLint
import android.content.Context
import android.location.Geocoder
import android.os.Build
import com.example.data.local.CachedWeatherEntity
import com.example.data.local.SavedLocationEntity
import com.example.data.local.WeatherDao
import com.example.data.local.toDomain
import com.example.data.model.AirQualityInfo
import com.example.data.model.CurrentWeather
import com.example.data.model.DailyForecastPoint
import com.example.data.model.HourlyForecastPoint
import com.example.data.model.LocationSearchResult
import com.example.data.model.RadarFrame
import com.example.data.model.RadarTimeline
import com.example.data.model.SavedLocation
import com.example.data.model.WeatherForecast
import com.example.data.remote.AirQualityResponse
import com.example.data.remote.OpenMeteoAirQualityApi
import com.example.data.remote.OpenMeteoForecastApi
import com.example.data.remote.OpenMeteoGeocodingApi
import com.example.data.remote.OpenMeteoResponse
import com.example.data.remote.RainViewerApi
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.coroutines.resume

class WeatherRepository(
    private val context: Context,
    private val dao: WeatherDao,
    private val forecastApi: OpenMeteoForecastApi,
    private val airQualityApi: OpenMeteoAirQualityApi,
    private val geocodingApi: OpenMeteoGeocodingApi,
    private val rainViewerApi: RainViewerApi,
    private val moshi: Moshi
) {
    private val forecastAdapter = moshi.adapter(WeatherForecast::class.java)

    val savedLocationsFlow: Flow<List<SavedLocation>> =
        dao.observeSavedLocations().map { list -> list.map { it.toDomain() } }

    val selectedLocationFlow: Flow<SavedLocation?> =
        dao.observeSelectedLocation().map { it?.toDomain() }

    suspend fun ensureInitialLocation() {
        val existing = dao.getSavedLocationsOnce()
        if (existing.isEmpty()) {
            val defaultId = dao.insertLocation(
                SavedLocationEntity(
                    name = "San Francisco",
                    region = "California",
                    country = "United States",
                    latitude = 37.7749,
                    longitude = -122.4194,
                    timezone = "America/Los_Angeles",
                    isSelected = true,
                    isCurrentLocation = false,
                    sortOrder = 0
                )
            )
            dao.selectLocation(defaultId)
        } else if (existing.none { it.isSelected }) {
            dao.selectLocation(existing.first().id)
        }
    }

    suspend fun selectLocation(locationId: Long) {
        dao.selectLocation(locationId)
    }

    suspend fun deleteLocation(locationId: Long) {
        val all = dao.getSavedLocationsOnce()
        if (all.size <= 1) return
        val wasSelected = all.firstOrNull { it.id == locationId }?.isSelected == true
        dao.deleteLocationById(locationId)
        if (wasSelected) {
            val remaining = dao.getSavedLocationsOnce()
            remaining.firstOrNull()?.let { dao.selectLocation(it.id) }
        }
    }

    suspend fun addAndSelectLocation(result: LocationSearchResult): SavedLocation {
        val existing = dao.getSavedLocationsOnce()
        val match = existing.firstOrNull {
            !it.isCurrentLocation &&
                kotlin.math.abs(it.latitude - result.latitude) < 0.05 &&
                kotlin.math.abs(it.longitude - result.longitude) < 0.05
        }
        val id = if (match != null) {
            match.id
        } else {
            dao.insertLocation(
                SavedLocationEntity(
                    name = result.name,
                    region = result.region,
                    country = result.country,
                    latitude = result.latitude,
                    longitude = result.longitude,
                    timezone = result.timezone,
                    isSelected = false,
                    isCurrentLocation = false,
                    sortOrder = existing.size
                )
            )
        }
        dao.selectLocation(id)
        return dao.getSavedLocationsOnce().first { it.id == id }.toDomain()
    }

    suspend fun getCachedForecast(location: SavedLocation): WeatherForecast? = withContext(Dispatchers.IO) {
        val cached = dao.getCachedWeather(location.locationKey) ?: return@withContext null
        runCatching { forecastAdapter.fromJson(cached.forecastJson) }.getOrNull()
    }

    suspend fun fetchLiveForecast(location: SavedLocation): Result<WeatherForecast> = withContext(Dispatchers.IO) {
        runCatching {
            coroutineScope {
                val forecastDeferred = async {
                    forecastApi.getForecast(
                        latitude = location.latitude,
                        longitude = location.longitude
                    )
                }
                val airQualityDeferred = async {
                    runCatching {
                        airQualityApi.getAirQuality(
                            latitude = location.latitude,
                            longitude = location.longitude
                        )
                    }.getOrNull()
                }

                val response = forecastDeferred.await()
                val aqResponse = airQualityDeferred.await()
                val forecast = mapForecast(location.locationKey, response, aqResponse)

                val json = forecastAdapter.toJson(forecast)
                dao.upsertCachedWeather(
                    CachedWeatherEntity(
                        locationKey = location.locationKey,
                        forecastJson = json,
                        updatedAtMillis = forecast.fetchedAtMillis
                    )
                )
                dao.updateLocationSnapshot(
                    id = location.id,
                    tempC = forecast.current.temperatureC,
                    code = forecast.current.weatherCode,
                    isDay = forecast.current.isDay
                )
                forecast
            }
        }
    }

    suspend fun refreshSavedLocationSnapshots() = withContext(Dispatchers.IO) {
        val locations = dao.getSavedLocationsOnce()
        locations.forEach { entity ->
            runCatching {
                val response = forecastApi.getForecast(
                    latitude = entity.latitude,
                    longitude = entity.longitude
                )
                val current = response.current
                if (current != null) {
                    dao.updateLocationSnapshot(
                        id = entity.id,
                        tempC = current.temperature2m,
                        code = current.weatherCode,
                        isDay = current.isDay == 1
                    )
                }
            }
        }
    }

    suspend fun searchCities(query: String): Result<List<LocationSearchResult>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext Result.success(emptyList())
        runCatching {
            val response = geocodingApi.searchLocations(query = trimmed)
            response.results.orEmpty().map { dto ->
                LocationSearchResult(
                    id = dto.id,
                    name = dto.name,
                    region = dto.admin1.orEmpty(),
                    country = dto.country.orEmpty(),
                    latitude = dto.latitude,
                    longitude = dto.longitude,
                    timezone = dto.timezone ?: "auto"
                )
            }
        }
    }

    suspend fun fetchRadarTimeline(): Result<RadarTimeline> = withContext(Dispatchers.IO) {
        runCatching {
            val dto = rainViewerApi.getWeatherMaps()
            val pastFrames = dto.radar?.past.orEmpty().map {
                RadarFrame(timeEpochSec = it.time, path = it.path, isNowcast = false)
            }
            val nowcastFrames = dto.radar?.nowcast.orEmpty().map {
                RadarFrame(timeEpochSec = it.time, path = it.path, isNowcast = true)
            }
            val satFrames = dto.satellite?.infrared.orEmpty().map {
                RadarFrame(timeEpochSec = it.time, path = it.path, isNowcast = false)
            }
            RadarTimeline(
                host = dto.host.ifBlank { "https://tilecache.rainviewer.com" },
                generatedEpochSec = dto.generated,
                precipitationFrames = pastFrames + nowcastFrames,
                satelliteFrames = satFrames
            )
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun updateCurrentDeviceLocation(): Result<SavedLocation> = withContext(Dispatchers.IO) {
        runCatching {
            val fusedClient = LocationServices.getFusedLocationProviderClient(context)
            val coords = suspendCancellableCoroutine<Pair<Double, Double>?> { continuation ->
                val cts = CancellationTokenSource()
                continuation.invokeOnCancellation { cts.cancel() }
                fusedClient.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cts.token)
                    .addOnSuccessListener { loc ->
                        if (loc != null) {
                            continuation.resume(Pair(loc.latitude, loc.longitude))
                        } else {
                            fusedClient.lastLocation
                                .addOnSuccessListener { lastLoc ->
                                    if (lastLoc != null) {
                                        continuation.resume(Pair(lastLoc.latitude, lastLoc.longitude))
                                    } else {
                                        continuation.resume(null)
                                    }
                                }
                                .addOnFailureListener { continuation.resume(null) }
                        }
                    }
                    .addOnFailureListener {
                        continuation.resume(null)
                    }
            } ?: error("Unable to determine device location. Please check location services.")

            val (lat, lon) = coords
            val (city, region, country) = reverseGeocode(lat, lon)
            val existingCurrent = dao.getCurrentLocationEntry()
            val id = if (existingCurrent != null) {
                dao.insertLocation(
                    existingCurrent.copy(
                        name = city,
                        region = region,
                        country = country,
                        latitude = lat,
                        longitude = lon,
                        isSelected = true
                    )
                )
                existingCurrent.id
            } else {
                dao.insertLocation(
                    SavedLocationEntity(
                        name = city,
                        region = region,
                        country = country,
                        latitude = lat,
                        longitude = lon,
                        timezone = "auto",
                        isSelected = true,
                        isCurrentLocation = true,
                        sortOrder = -1
                    )
                )
            }
            dao.selectLocation(id)
            dao.getSavedLocationsOnce().first { it.id == id }.toDomain()
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun reverseGeocode(lat: Double, lon: Double): Triple<String, String, String> {
        return runCatching {
            val geocoder = Geocoder(context, Locale.getDefault())
            val addresses = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocation(lat, lon, 1) { list ->
                        cont.resume(list)
                    }
                }
            } else {
                geocoder.getFromLocation(lat, lon, 1).orEmpty()
            }
            val addr = addresses.firstOrNull()
            val city = addr?.locality ?: addr?.subAdminArea ?: addr?.adminArea ?: "Current Location"
            val region = addr?.adminArea.orEmpty()
            val country = addr?.countryName.orEmpty()
            Triple(city, region, country)
        }.getOrDefault(Triple("Current Location", "", ""))
    }

    private fun mapForecast(
        locationKey: String,
        response: OpenMeteoResponse,
        aqResponse: AirQualityResponse?
    ): WeatherForecast {
        val currentDto = response.current ?: error("Weather data unavailable")
        val current = CurrentWeather(
            timeIso = currentDto.time,
            temperatureC = currentDto.temperature2m,
            apparentTemperatureC = currentDto.apparentTemperature,
            humidityPercent = currentDto.relativeHumidity2m,
            isDay = currentDto.isDay == 1,
            precipitationMm = currentDto.precipitation,
            weatherCode = currentDto.weatherCode,
            cloudCoverPercent = currentDto.cloudCover,
            pressureHpa = currentDto.surfacePressure,
            windSpeedKmh = currentDto.windSpeed10m,
            windDirectionDeg = currentDto.windDirection10m,
            windGustsKmh = currentDto.windGusts10m
        )

        val hourlyDto = response.hourly
        val hourlyPoints = mutableListOf<HourlyForecastPoint>()
        if (hourlyDto != null && hourlyDto.time.isNotEmpty()) {
            val currentHourPrefix = currentDto.time.take(13)
            val startIndex = hourlyDto.time.indexOfFirst { it.take(13) >= currentHourPrefix }
                .takeIf { it >= 0 } ?: 0
            val endIndex = (startIndex + 24).coerceAtMost(hourlyDto.time.size)
            for (i in startIndex until endIndex) {
                val timeIso = hourlyDto.time[i]
                val hourLabel = if (i == startIndex) "Now" else formatHourLabel(timeIso)
                hourlyPoints.add(
                    HourlyForecastPoint(
                        timeIso = timeIso,
                        hourLabel = hourLabel,
                        temperatureC = hourlyDto.temperature2m.getOrNull(i) ?: current.temperatureC,
                        precipitationProbability = hourlyDto.precipitationProbability.getOrNull(i) ?: 0,
                        precipitationMm = hourlyDto.precipitation.getOrNull(i) ?: 0.0,
                        weatherCode = hourlyDto.weatherCode.getOrNull(i) ?: current.weatherCode,
                        isDay = (hourlyDto.isDay.getOrNull(i) ?: 1) == 1,
                        uvIndex = hourlyDto.uvIndex.getOrNull(i) ?: 0.0,
                        visibilityMeters = hourlyDto.visibility.getOrNull(i) ?: 10000.0,
                        windSpeedKmh = hourlyDto.windSpeed10m.getOrNull(i) ?: current.windSpeedKmh
                    )
                )
            }
        }

        val dailyDto = response.daily
        val dailyPoints = mutableListOf<DailyForecastPoint>()
        if (dailyDto != null && dailyDto.time.isNotEmpty()) {
            val isoParser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val dayFmt = SimpleDateFormat("EEE", Locale.getDefault())
            val dateFmt = SimpleDateFormat("MMM d", Locale.getDefault())
            for (i in dailyDto.time.indices) {
                val dateIso = dailyDto.time[i]
                val parsed = runCatching { isoParser.parse(dateIso) }.getOrNull()
                val dayLabel = if (i == 0) "Today" else parsed?.let { dayFmt.format(it) } ?: dateIso
                val shortLabel = parsed?.let { dateFmt.format(it) } ?: ""
                dailyPoints.add(
                    DailyForecastPoint(
                        dateIso = dateIso,
                        dayLabel = dayLabel,
                        dateShortLabel = shortLabel,
                        weatherCode = dailyDto.weatherCode.getOrNull(i) ?: current.weatherCode,
                        tempMaxC = dailyDto.temperature2mMax.getOrNull(i) ?: current.temperatureC,
                        tempMinC = dailyDto.temperature2mMin.getOrNull(i) ?: current.temperatureC,
                        sunriseIso = dailyDto.sunrise.getOrNull(i).orEmpty(),
                        sunsetIso = dailyDto.sunset.getOrNull(i).orEmpty(),
                        uvIndexMax = dailyDto.uvIndexMax.getOrNull(i) ?: 0.0,
                        precipitationSumMm = dailyDto.precipitationSum.getOrNull(i) ?: 0.0,
                        precipitationProbabilityMax = dailyDto.precipitationProbabilityMax.getOrNull(i) ?: 0,
                        windSpeedMaxKmh = dailyDto.windSpeed10mMax.getOrNull(i) ?: 0.0
                    )
                )
            }
        }

        val aqCurrent = aqResponse?.current
        val airQuality = if (aqCurrent?.usAqi != null) {
            AirQualityInfo(
                usAqi = aqCurrent.usAqi,
                pm25 = aqCurrent.pm25 ?: 0.0,
                pm10 = aqCurrent.pm10 ?: 0.0,
                ozone = aqCurrent.ozone ?: 0.0,
                nitrogenDioxide = aqCurrent.nitrogenDioxide ?: 0.0
            )
        } else {
            null
        }

        return WeatherForecast(
            locationKey = locationKey,
            timezone = response.timezone,
            utcOffsetSeconds = response.utcOffsetSeconds,
            current = current,
            hourly = hourlyPoints,
            daily = dailyPoints,
            airQuality = airQuality,
            fetchedAtMillis = System.currentTimeMillis()
        )
    }

    private fun formatHourLabel(timeIso: String): String {
        val hourStr = timeIso.drop(11).take(2)
        val hour = hourStr.toIntOrNull() ?: return timeIso.drop(11).take(5)
        return when {
            hour == 0 -> "12 AM"
            hour < 12 -> "$hour AM"
            hour == 12 -> "12 PM"
            else -> "${hour - 12} PM"
        }
    }
}
