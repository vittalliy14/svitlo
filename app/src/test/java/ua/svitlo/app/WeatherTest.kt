package ua.svitlo.app

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

class WeatherTest {
    // Shape of an Open-Meteo answer; the values are made up for the test.
    private val json = """{
      "current":{"temperature_2m":-2.6,"apparent_temperature":-7.2,"relative_humidity_2m":81,"wind_speed_10m":4.4,"weather_code":71,"is_day":0},
      "hourly":{"time":["2027-01-01T21:00","2027-01-01T22:00","2027-01-01T23:00"],"temperature_2m":[-1.0,-2.4,-3.0],
        "weather_code":[3,71,71],"is_day":[0,0,0],"precipitation_probability":[10,null,60]},
      "daily":{"time":["2027-01-01","2027-01-02"],"temperature_2m_min":[-4.0,-6.0],"temperature_2m_max":[0.4,-1.0],
        "weather_code":[71,3],"precipitation_probability_max":[60,20]}}"""

    @Test fun parsesFromTheCurrentHour() {
        val w = Weather.parse(json, LocalDateTime.of(2027, 1, 1, 22, 45))
        assertEquals(-3, w.temp)
        assertEquals(listOf(22, 23), w.hours.map { it.time.hour })
        assertEquals(0, w.hours[0].rain)
        assertEquals(2, w.days.size)
        assertEquals("−3°", degrees(w.temp))
    }
}
