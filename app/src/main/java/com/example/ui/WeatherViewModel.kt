package com.example.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.PreferencesRepository
import com.example.data.local.WeatherDatabase
import com.example.data.model.LocationSearchResult
import com.example.data.model.PressureUnit
import com.example.data.model.RadarFrame
import com.example.data.model.RadarLayerType
import com.example.data.model.RadarTimeline
import com.example.data.model.SavedLocation
import com.example.data.model.TemperatureUnit
import com.example.data.model.ThemePreference
import com.example.data.model.UserPreferences
import com.example.data.model.WeatherUiState
import com.example.data.model.WindSpeedUnit
import com.example.data.radar.RadarTileLoader
import com.example.data.remote.NetworkModule
import com.example.data.repository.WeatherRepository
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppTab {
    FORECAST,
    RADAR,
    CITIES
}

data class RadarUiState(
    val timeline: RadarTimeline? = null,
    val layer: RadarLayerType = RadarLayerType.PRECIPITATION,
    val frameIndex: Int = 0,
    val isPlaying: Boolean = false,
    val opacity: Float = 0.78f,
    val isLoading: Boolean = false,
    val error: String? = null
) {
    val activeFrames: List<RadarFrame>
        get() = when (layer) {
            RadarLayerType.PRECIPITATION -> timeline?.precipitationFrames.orEmpty()
            RadarLayerType.SATELLITE -> timeline?.satelliteFrames.orEmpty()
        }

    val currentFrame: RadarFrame?
        get() = activeFrames.getOrNull(frameIndex)
}

data class SearchUiState(
    val query: String = "",
    val results: List<LocationSearchResult> = emptyList(),
    val isSearching: Boolean = false,
    val error: String? = null
)

@OptIn(FlowPreview::class)
class WeatherViewModel(
    private val repository: WeatherRepository,
    private val preferencesRepository: PreferencesRepository,
    val tileLoader: RadarTileLoader
) : ViewModel() {

    val savedLocations: StateFlow<List<SavedLocation>> = repository.savedLocationsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val selectedLocation: StateFlow<SavedLocation?> = repository.selectedLocationFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val preferences: StateFlow<UserPreferences> = preferencesRepository.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferences())

    private val _selectedTab = MutableStateFlow(AppTab.FORECAST)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _weatherUiState = MutableStateFlow<WeatherUiState>(WeatherUiState.Loading)
    val weatherUiState: StateFlow<WeatherUiState> = _weatherUiState.asStateFlow()

    private val _radarUiState = MutableStateFlow(RadarUiState(isLoading = true))
    val radarUiState: StateFlow<RadarUiState> = _radarUiState.asStateFlow()

    private val _searchUiState = MutableStateFlow(SearchUiState())
    val searchUiState: StateFlow<SearchUiState> = _searchUiState.asStateFlow()

    private val _isLocatingUser = MutableStateFlow(false)
    val isLocatingUser: StateFlow<Boolean> = _isLocatingUser.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _showSettingsSheet = MutableStateFlow(false)
    val showSettingsSheet: StateFlow<Boolean> = _showSettingsSheet.asStateFlow()

    private val searchQueryFlow = MutableStateFlow("")
    private var radarPlaybackJob: Job? = null
    private var lastLoadedLocationKey: String? = null

    init {
        viewModelScope.launch {
            repository.ensureInitialLocation()
        }

        viewModelScope.launch {
            selectedLocation.collectLatest { loc ->
                if (loc != null && loc.locationKey != lastLoadedLocationKey) {
                    lastLoadedLocationKey = loc.locationKey
                    loadWeatherForLocation(loc)
                }
            }
        }

        viewModelScope.launch {
            refreshRadarTimeline()
        }

        viewModelScope.launch {
            searchQueryFlow
                .debounce(320L)
                .distinctUntilChanged()
                .collectLatest { query ->
                    if (query.trim().length < 2) {
                        _searchUiState.update { it.copy(results = emptyList(), isSearching = false, error = null) }
                    } else {
                        _searchUiState.update { it.copy(isSearching = true, error = null) }
                        repository.searchCities(query).fold(
                            onSuccess = { list ->
                                _searchUiState.update { it.copy(results = list, isSearching = false, error = null) }
                            },
                            onFailure = { err ->
                                _searchUiState.update {
                                    it.copy(
                                        isSearching = false,
                                        error = err.localizedMessage ?: "Unable to search cities"
                                    )
                                }
                            }
                        )
                    }
                }
        }
    }

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
        if (tab == AppTab.CITIES) {
            viewModelScope.launch {
                repository.refreshSavedLocationSnapshots()
            }
        } else if (tab == AppTab.RADAR && _radarUiState.value.timeline == null) {
            refreshRadarTimeline()
        }
    }

    fun refreshWeather() {
        val loc = selectedLocation.value ?: return
        viewModelScope.launch {
            loadWeatherForLocation(loc, forceRefresh = true)
        }
    }

    private suspend fun loadWeatherForLocation(location: SavedLocation, forceRefresh: Boolean = false) {
        val cached = repository.getCachedForecast(location)
        if (cached != null) {
            _weatherUiState.value = WeatherUiState.Success(cached, isRefreshing = true)
        } else if (!forceRefresh) {
            _weatherUiState.value = WeatherUiState.Loading
        }

        repository.fetchLiveForecast(location).fold(
            onSuccess = { live ->
                _weatherUiState.value = WeatherUiState.Success(live, isRefreshing = false)
            },
            onFailure = { err ->
                if (cached != null) {
                    _weatherUiState.value = WeatherUiState.Error(
                        message = err.localizedMessage ?: "Couldn't refresh forecast",
                        cachedForecast = cached
                    )
                    _snackbarMessage.value = "Showing cached forecast (offline)"
                } else {
                    _weatherUiState.value = WeatherUiState.Error(
                        message = err.localizedMessage ?: "Unable to reach weather service",
                        cachedForecast = null
                    )
                }
            }
        )
    }

    fun refreshRadarTimeline() {
        viewModelScope.launch {
            _radarUiState.update { it.copy(isLoading = true, error = null) }
            repository.fetchRadarTimeline().fold(
                onSuccess = { timeline ->
                    val frames = when (_radarUiState.value.layer) {
                        RadarLayerType.PRECIPITATION -> timeline.precipitationFrames
                        RadarLayerType.SATELLITE -> timeline.satelliteFrames
                    }
                    val latestLiveIdx = frames.indexOfLast { !it.isNowcast }.takeIf { it >= 0 }
                        ?: (frames.size - 1).coerceAtLeast(0)
                    _radarUiState.update {
                        it.copy(
                            timeline = timeline,
                            frameIndex = latestLiveIdx,
                            isLoading = false,
                            error = null
                        )
                    }
                },
                onFailure = { err ->
                    _radarUiState.update {
                        it.copy(
                            isLoading = false,
                            error = err.localizedMessage ?: "Unable to load live radar feed"
                        )
                    }
                }
            )
        }
    }

    fun setRadarLayer(layer: RadarLayerType) {
        stopRadarPlayback()
        _radarUiState.update { state ->
            val frames = when (layer) {
                RadarLayerType.PRECIPITATION -> state.timeline?.precipitationFrames.orEmpty()
                RadarLayerType.SATELLITE -> state.timeline?.satelliteFrames.orEmpty()
            }
            val latestLiveIdx = frames.indexOfLast { !it.isNowcast }.takeIf { it >= 0 }
                ?: (frames.size - 1).coerceAtLeast(0)
            state.copy(layer = layer, frameIndex = latestLiveIdx, isPlaying = false)
        }
    }

    fun setRadarFrameIndex(index: Int) {
        val frames = _radarUiState.value.activeFrames
        if (frames.isEmpty()) return
        val clamped = index.coerceIn(0, frames.lastIndex)
        _radarUiState.update { it.copy(frameIndex = clamped) }
    }

    fun toggleRadarPlayback() {
        if (_radarUiState.value.isPlaying) {
            stopRadarPlayback()
        } else {
            val frames = _radarUiState.value.activeFrames
            if (frames.size <= 1) return
            _radarUiState.update { it.copy(isPlaying = true) }
            radarPlaybackJob = viewModelScope.launch {
                while (true) {
                    delay(700L)
                    val current = _radarUiState.value
                    val list = current.activeFrames
                    if (list.isEmpty()) break
                    val next = (current.frameIndex + 1) % list.size
                    _radarUiState.update { it.copy(frameIndex = next) }
                }
            }
        }
    }

    private fun stopRadarPlayback() {
        radarPlaybackJob?.cancel()
        radarPlaybackJob = null
        _radarUiState.update { it.copy(isPlaying = false) }
    }

    fun setRadarOpacity(opacity: Float) {
        _radarUiState.update { it.copy(opacity = opacity.coerceIn(0.2f, 1.0f)) }
    }

    fun onSearchQueryChanged(query: String) {
        _searchUiState.update { it.copy(query = query) }
        searchQueryFlow.value = query
    }

    fun selectSearchResult(result: LocationSearchResult) {
        viewModelScope.launch {
            repository.addAndSelectLocation(result)
            _searchUiState.value = SearchUiState()
            searchQueryFlow.value = ""
            _selectedTab.value = AppTab.FORECAST
        }
    }

    fun selectSavedLocation(locationId: Long) {
        viewModelScope.launch {
            repository.selectLocation(locationId)
            _selectedTab.value = AppTab.FORECAST
        }
    }

    fun deleteSavedLocation(locationId: Long) {
        viewModelScope.launch {
            repository.deleteLocation(locationId)
        }
    }

    fun requestCurrentDeviceLocation() {
        if (_isLocatingUser.value) return
        viewModelScope.launch {
            _isLocatingUser.value = true
            repository.updateCurrentDeviceLocation().fold(
                onSuccess = { loc ->
                    _isLocatingUser.value = false
                    lastLoadedLocationKey = null
                    _selectedTab.value = AppTab.FORECAST
                    loadWeatherForLocation(loc, forceRefresh = true)
                    _snackbarMessage.value = "Updated to ${loc.name}"
                },
                onFailure = { err ->
                    _isLocatingUser.value = false
                    _snackbarMessage.value = err.localizedMessage ?: "Could not fetch GPS location"
                }
            )
        }
    }

    fun notifyLocationPermissionDenied() {
        _snackbarMessage.value = "Location permission denied. Search and pin any city manually."
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun setShowSettingsSheet(show: Boolean) {
        _showSettingsSheet.value = show
    }

    fun setTemperatureUnit(unit: TemperatureUnit) {
        viewModelScope.launch { preferencesRepository.setTemperatureUnit(unit) }
    }

    fun setWindSpeedUnit(unit: WindSpeedUnit) {
        viewModelScope.launch { preferencesRepository.setWindSpeedUnit(unit) }
    }

    fun setPressureUnit(unit: PressureUnit) {
        viewModelScope.launch { preferencesRepository.setPressureUnit(unit) }
    }

    fun setThemePreference(theme: ThemePreference) {
        viewModelScope.launch { preferencesRepository.setThemePreference(theme) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setDynamicColor(enabled) }
    }

    override fun onCleared() {
        super.onCleared()
        radarPlaybackJob?.cancel()
    }

    companion object {
        fun provideFactory(context: Context): ViewModelProvider.Factory {
            val appContext = context.applicationContext
            val moshi = NetworkModule.createMoshi()
            val okHttp = NetworkModule.createOkHttpClient(appContext)
            val dao = WeatherDatabase.getInstance(appContext).weatherDao()
            val repo = WeatherRepository(
                context = appContext,
                dao = dao,
                forecastApi = NetworkModule.createForecastApi(okHttp, moshi),
                airQualityApi = NetworkModule.createAirQualityApi(okHttp, moshi),
                geocodingApi = NetworkModule.createGeocodingApi(okHttp, moshi),
                rainViewerApi = NetworkModule.createRainViewerApi(okHttp, moshi),
                moshi = moshi
            )
            val prefsRepo = PreferencesRepository(appContext)
            val tileLoader = RadarTileLoader(okHttp)

            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return WeatherViewModel(repo, prefsRepo, tileLoader) as T
                }
            }
        }
    }
}
