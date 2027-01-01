package ua.svitlo.app

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDateTime
import java.time.LocalDate
import kotlin.math.roundToInt

/** Latitude and longitude of the regional centre, in the order of [REGIONS]. */
private val CENTRES = listOf(
    49.444 to 32.060, 51.498 to 31.289, 48.292 to 25.935, 48.465 to 35.046, 48.922 to 24.711, 49.994 to 36.230,
    49.423 to 26.987, 48.508 to 32.262, 50.450 to 30.524, 50.450 to 30.524, 49.840 to 24.030, 46.975 to 31.995,
    46.482 to 30.723, 49.589 to 34.551, 50.620 to 26.251, 50.907 to 34.798, 49.553 to 25.595, 49.233 to 28.468,
    50.747 to 25.325, 48.621 to 22.288, 47.839 to 35.140, 50.254 to 28.659
)

data class Hour(val time: LocalDateTime, val temp: Int, val code: Int, val day: Boolean, val rain: Int)
data class DayForecast(val date: LocalDate, val min: Int, val max: Int, val code: Int, val rain: Int)
data class Weather(
    val temp: Int, val feels: Int, val humidity: Int, val wind: Int, val code: Int, val day: Boolean,
    val hours: List<Hour>, val days: List<DayForecast>
) {
    companion object {
        /** [now] is Kyiv time: a saved forecast then starts from the present hour. */
        fun parse(json: String, now: LocalDateTime): Weather {
            val root = JSONObject(json)
            val c = root.getJSONObject("current")
            val h = root.getJSONObject("hourly")
            val d = root.getJSONObject("daily")
            fun JSONObject.int(name: String, i: Int) = getJSONArray(name).optDouble(i, 0.0).roundToInt()
            val from = now.withMinute(0).withSecond(0).withNano(0)
            val hours = (0 until h.getJSONArray("time").length()).map { i ->
                Hour(
                    LocalDateTime.parse(h.getJSONArray("time").getString(i)), h.int("temperature_2m", i),
                    h.int("weather_code", i), h.int("is_day", i) == 1, h.int("precipitation_probability", i)
                )
            }.filter { !it.time.isBefore(from) }.take(24)
            val days = (0 until d.getJSONArray("time").length()).map { i ->
                DayForecast(
                    LocalDate.parse(d.getJSONArray("time").getString(i)), d.int("temperature_2m_min", i),
                    d.int("temperature_2m_max", i), d.int("weather_code", i), d.int("precipitation_probability_max", i)
                )
            }.filter { !it.date.isBefore(now.toLocalDate()) }
            return Weather(
                c.getDouble("temperature_2m").roundToInt(), c.getDouble("apparent_temperature").roundToInt(),
                c.getInt("relative_humidity_2m"), c.getDouble("wind_speed_10m").roundToInt(),
                c.getInt("weather_code"), c.getInt("is_day") == 1, hours, days
            )
        }
    }
}

fun weatherFile(ctx: Context, region: String) = File(ctx.filesDir, "weather_$region.json")

/** Blocking. True if a fresh forecast was saved. */
fun loadWeather(ctx: Context, region: String): Boolean = runCatching {
    val (lat, lon) = CENTRES[REGIONS.indexOf(region)]
    val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
        "&current=temperature_2m,relative_humidity_2m,apparent_temperature,is_day,weather_code,wind_speed_10m" +
        "&hourly=temperature_2m,weather_code,is_day,precipitation_probability" +
        "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
        "&wind_speed_unit=ms&timezone=Europe%2FKyiv&forecast_days=7"
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 15000
    c.readTimeout = 15000
    val text = try {
        check(c.responseCode == 200)
        c.inputStream.bufferedReader().readText()
    } finally { c.disconnect() }
    Weather.parse(text, LocalDateTime.now(KYIV))
    weatherFile(ctx, region).writeText(text)
}.isSuccess

/** Emoji and text for a WMO weather code. */
fun weatherLook(code: Int, day: Boolean): Pair<String, Int> = when (code) {
    0 -> (if (day) "☀️" else "🌙") to R.string.w_clear
    1, 2 -> (if (day) "⛅" else "☁️") to R.string.w_partly
    3 -> "☁️" to R.string.w_overcast
    45, 48 -> "🌫️" to R.string.w_fog
    in 51..57 -> "🌦️" to R.string.w_drizzle
    in 61..67, in 80..82 -> "🌧️" to R.string.w_rain
    in 71..77, 85, 86 -> "🌨️" to R.string.w_snow
    in 95..99 -> "⛈️" to R.string.w_storm
    else -> "🌡️" to R.string.unknown
}

fun degrees(t: Int): String = when {
    t > 0 -> "+$t°"
    t < 0 -> "−${-t}°"
    else -> "0°"
}
