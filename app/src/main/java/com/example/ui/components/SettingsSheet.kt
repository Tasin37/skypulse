package com.example.ui.components

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.PressureUnit
import com.example.data.model.TemperatureUnit
import com.example.data.model.ThemePreference
import com.example.data.model.UserPreferences
import com.example.data.model.WindSpeedUnit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsBottomSheet(
    preferences: UserPreferences,
    onDismiss: () -> Unit,
    onTemperatureUnitChange: (TemperatureUnit) -> Unit,
    onWindSpeedUnitChange: (WindSpeedUnit) -> Unit,
    onPressureUnitChange: (PressureUnit) -> Unit,
    onThemePreferenceChange: (ThemePreference) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Text(
                text = "Units & Appearance",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold
            )

            SettingSection(title = "Temperature") {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    TemperatureUnit.entries.forEachIndexed { index, unit ->
                        SegmentedButton(
                            selected = preferences.temperatureUnit == unit,
                            onClick = { onTemperatureUnitChange(unit) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = TemperatureUnit.entries.size
                            ),
                            modifier = Modifier.testTag("unit_temp_${unit.name.lowercase()}")
                        ) {
                            Text(unit.label)
                        }
                    }
                }
            }

            SettingSection(title = "Wind Speed") {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    WindSpeedUnit.entries.forEachIndexed { index, unit ->
                        SegmentedButton(
                            selected = preferences.windSpeedUnit == unit,
                            onClick = { onWindSpeedUnitChange(unit) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = WindSpeedUnit.entries.size
                            ),
                            modifier = Modifier.testTag("unit_wind_${unit.name.lowercase()}")
                        ) {
                            Text(unit.symbol)
                        }
                    }
                }
            }

            SettingSection(title = "Atmospheric Pressure") {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    PressureUnit.entries.forEachIndexed { index, unit ->
                        SegmentedButton(
                            selected = preferences.pressureUnit == unit,
                            onClick = { onPressureUnitChange(unit) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = PressureUnit.entries.size
                            ),
                            modifier = Modifier.testTag("unit_pressure_${unit.name.lowercase()}")
                        ) {
                            Text(unit.symbol)
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            SettingSection(title = "Theme") {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    ThemePreference.entries.forEachIndexed { index, pref ->
                        SegmentedButton(
                            selected = preferences.themePreference == pref,
                            onClick = { onThemePreferenceChange(pref) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = ThemePreference.entries.size
                            ),
                            modifier = Modifier.testTag("theme_${pref.name.lowercase()}")
                        ) {
                            Text(
                                when (pref) {
                                    ThemePreference.SYSTEM -> "Auto"
                                    ThemePreference.LIGHT -> "Light"
                                    ThemePreference.DARK -> "Dark"
                                }
                            )
                        }
                    }
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                        Text(
                            text = "Material You Dynamic Color",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Adapt app colors to your device wallpaper",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = preferences.dynamicColor,
                        onCheckedChange = onDynamicColorChange,
                        modifier = Modifier.testTag("dynamic_color_switch")
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun SettingSection(
    title: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        content()
    }
}
