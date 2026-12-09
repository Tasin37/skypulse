package com.example

import com.example.data.model.PressureUnit
import com.example.data.model.TemperatureUnit
import com.example.data.model.WeatherFormatters
import com.example.data.model.WindSpeedUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherFormattersTest {
    @Test
    fun formatTemp_convertsCelsiusAndFahrenheitCorrectly() {
        assertEquals("20°", WeatherFormatters.formatTemp(20.0, TemperatureUnit.CELSIUS))
        assertEquals("68°", WeatherFormatters.formatTemp(20.0, TemperatureUnit.FAHRENHEIT))
        assertEquals("32°F", WeatherFormatters.formatTemp(0.0, TemperatureUnit.FAHRENHEIT, includeUnit = true))
    }

    @Test
    fun formatWind_and_Pressure_formatAllUnits() {
        assertEquals("36 km/h", WeatherFormatters.formatWind(36.0, WindSpeedUnit.KMH))
        assertEquals("10 m/s", WeatherFormatters.formatWind(36.0, WindSpeedUnit.MS))
        assertEquals("1013 hPa", WeatherFormatters.formatPressure(1013.2, PressureUnit.HPA))
    }

    @Test
    fun windCardinal_mapsDirectionsCorrectly() {
        assertEquals("N", WeatherFormatters.windCardinal(0))
        assertEquals("E", WeatherFormatters.windCardinal(90))
        assertEquals("S", WeatherFormatters.windCardinal(180))
        assertEquals("NW", WeatherFormatters.windCardinal(315))
    }

    @Test
    fun wmoCodes_classifyStormsAndDescriptions() {
        assertEquals("Clear Sky", WeatherFormatters.wmoDescription(0))
        assertEquals("Thunderstorm", WeatherFormatters.wmoDescription(95))
        assertTrue(WeatherFormatters.isStormOrRain(95))
        assertTrue(WeatherFormatters.isSnow(73))
    }
}
