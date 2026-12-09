package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocationCity
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.ThemePreference
import com.example.ui.AppTab
import com.example.ui.WeatherViewModel
import com.example.ui.components.SettingsBottomSheet
import com.example.ui.screens.ForecastScreen
import com.example.ui.screens.LocationsScreen
import com.example.ui.screens.RadarScreen
import com.example.ui.theme.SkyPulseTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: WeatherViewModel = viewModel(
                factory = WeatherViewModel.provideFactory(applicationContext)
            )
            SkyPulseApp(viewModel = viewModel)
        }
    }
}

private data class NavDestinationItem(
    val tab: AppTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val navItems = listOf(
    NavDestinationItem(
        tab = AppTab.FORECAST,
        labelRes = R.string.nav_forecast,
        selectedIcon = Icons.Rounded.WbSunny,
        unselectedIcon = Icons.Outlined.WbSunny,
        testTag = "nav_tab_forecast"
    ),
    NavDestinationItem(
        tab = AppTab.RADAR,
        labelRes = R.string.nav_radar,
        selectedIcon = Icons.Rounded.Radar,
        unselectedIcon = Icons.Outlined.Radar,
        testTag = "nav_tab_radar"
    ),
    NavDestinationItem(
        tab = AppTab.CITIES,
        labelRes = R.string.nav_locations,
        selectedIcon = Icons.Rounded.LocationCity,
        unselectedIcon = Icons.Outlined.LocationCity,
        testTag = "nav_tab_cities"
    )
)

@Composable
fun SkyPulseApp(viewModel: WeatherViewModel) {
    val context = LocalContext.current
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val selectedLocation by viewModel.selectedLocation.collectAsStateWithLifecycle()
    val savedLocations by viewModel.savedLocations.collectAsStateWithLifecycle()
    val weatherUiState by viewModel.weatherUiState.collectAsStateWithLifecycle()
    val radarUiState by viewModel.radarUiState.collectAsStateWithLifecycle()
    val searchUiState by viewModel.searchUiState.collectAsStateWithLifecycle()
    val isLocatingUser by viewModel.isLocatingUser.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val showSettings by viewModel.showSettingsSheet.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearSnackbar()
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            viewModel.requestCurrentDeviceLocation()
        } else {
            viewModel.notifyLocationPermissionDenied()
        }
    }

    val triggerGpsLookup: () -> Unit = {
        val fineGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (fineGranted || coarseGranted) {
            viewModel.requestCurrentDeviceLocation()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION
                )
            )
        }
    }

    BackHandler(enabled = selectedTab != AppTab.FORECAST) {
        viewModel.selectTab(AppTab.FORECAST)
    }

    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (preferences.themePreference) {
        ThemePreference.SYSTEM -> systemDark
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
    }

    SkyPulseTheme(
        darkTheme = darkTheme,
        dynamicColor = preferences.dynamicColor
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (!useNavRail) {
                        NavigationBar {
                            navItems.forEach { item ->
                                val selected = selectedTab == item.tab
                                val label = stringResource(item.labelRes)
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(item.tab) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = label
                                        )
                                    },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag(item.testTag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useNavRail) {
                        NavigationRail(modifier = Modifier.fillMaxHeight()) {
                            navItems.forEach { item ->
                                val selected = selectedTab == item.tab
                                val label = stringResource(item.labelRes)
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(item.tab) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = label
                                        )
                                    },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag(item.testTag)
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        Crossfade(targetState = selectedTab, label = "tab_crossfade") { tab ->
                            when (tab) {
                                AppTab.FORECAST -> ForecastScreen(
                                    selectedLocation = selectedLocation,
                                    weatherUiState = weatherUiState,
                                    preferences = preferences,
                                    isLocatingUser = isLocatingUser,
                                    onRefresh = viewModel::refreshWeather,
                                    onOpenCities = { viewModel.selectTab(AppTab.CITIES) },
                                    onOpenRadar = { viewModel.selectTab(AppTab.RADAR) },
                                    onOpenSettings = { viewModel.setShowSettingsSheet(true) },
                                    onRequestCurrentLocation = triggerGpsLookup
                                )

                                AppTab.RADAR -> RadarScreen(
                                    selectedLocation = selectedLocation,
                                    radarUiState = radarUiState,
                                    tileLoader = viewModel.tileLoader,
                                    temperatureUnit = preferences.temperatureUnit,
                                    themePreference = preferences.themePreference,
                                    onLayerChange = viewModel::setRadarLayer,
                                    onFrameSelect = viewModel::setRadarFrameIndex,
                                    onTogglePlay = viewModel::toggleRadarPlayback,
                                    onOpacityChange = viewModel::setRadarOpacity,
                                    onRefreshRadar = viewModel::refreshRadarTimeline
                                )

                                AppTab.CITIES -> LocationsScreen(
                                    searchUiState = searchUiState,
                                    savedLocations = savedLocations,
                                    temperatureUnit = preferences.temperatureUnit,
                                    isLocatingUser = isLocatingUser,
                                    onSearchQueryChange = viewModel::onSearchQueryChanged,
                                    onSelectSearchResult = viewModel::selectSearchResult,
                                    onSelectSavedLocation = viewModel::selectSavedLocation,
                                    onDeleteSavedLocation = viewModel::deleteSavedLocation,
                                    onRequestCurrentLocation = triggerGpsLookup
                                )
                            }
                        }
                    }
                }
            }

            if (showSettings) {
                SettingsBottomSheet(
                    preferences = preferences,
                    onDismiss = { viewModel.setShowSettingsSheet(false) },
                    onTemperatureUnitChange = viewModel::setTemperatureUnit,
                    onWindSpeedUnitChange = viewModel::setWindSpeedUnit,
                    onPressureUnitChange = viewModel::setPressureUnit,
                    onThemePreferenceChange = viewModel::setThemePreference,
                    onDynamicColorChange = viewModel::setDynamicColor
                )
            }
        }
    }
}
