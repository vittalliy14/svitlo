package ua.svitlo.app

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.TextStyle

/** Sky colours behind the current weather. */
private fun sky(code: Int, day: Boolean): List<Color> = when {
    !day -> listOf(Color(0xFF141E46), Color(0xFF41518E))
    code <= 2 -> listOf(Color(0xFF1976D2), Color(0xFF64B5F6))
    code in 71..77 || code == 85 || code == 86 -> listOf(Color(0xFF4A6C8C), Color(0xFF8FAEC9))
    else -> listOf(Color(0xFF455A64), Color(0xFF78909C))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeatherScreen(region: String) {
    val ctx = LocalContext.current
    var attempt by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    // The spinner is shown only for a swipe, not for the load on opening.
    var pulled by remember { mutableStateOf(false) }
    LaunchedEffect(region, attempt) {
        loading = true
        failed = !withContext(Dispatchers.IO) { loadWeather(ctx.applicationContext, region) }
        loading = false
        pulled = false
    }
    val file = weatherFile(ctx, region)
    val weather = remember(region, loading) {
        runCatching { Weather.parse(file.readText(), LocalDateTime.now(KYIV)) }.getOrNull()
    }
    val city = stringArrayResource(R.array.city_names)[REGIONS.indexOf(region)]

    // Swiping down from the top loads the forecast again.
    PullToRefreshBox(
        isRefreshing = pulled,
        onRefresh = { pulled = true; loading = true; attempt++ },
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (failed && weather != null) Text(
                stringResource(R.string.weather_old, stamp(java.time.Instant.ofEpochMilli(file.lastModified()))),
                color = MaterialTheme.colorScheme.error
            )
            if (weather == null) {
                if (loading) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                else Text(stringResource(R.string.weather_failed), color = MaterialTheme.colorScheme.error)
            } else {
                Now(weather, city)
                Hours(weather.hours)
                Days(weather.days)
            }
            OutlinedButton(onClick = { attempt++ }, enabled = !loading, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.refresh))
            }
            Text("Open-Meteo.com · CC BY 4.0", style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun Now(w: Weather, city: String) {
    val (emoji, name) = weatherLook(w.code, w.day)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
            .background(Brush.verticalGradient(sky(w.code, w.day))).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(city, color = Color.White, style = MaterialTheme.typography.titleLarge)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(emoji, fontSize = 64.sp)
            Spacer(Modifier.width(16.dp))
            Text(degrees(w.temp), color = Color.White, fontSize = 72.sp, fontWeight = FontWeight.Light)
        }
        Text(stringResource(name), color = Color.White, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Fact(stringResource(R.string.feels), degrees(w.feels), Modifier.weight(1f))
            Fact(stringResource(R.string.humidity), "${w.humidity}%", Modifier.weight(1f))
            Fact(stringResource(R.string.wind), stringResource(R.string.wind_value, w.wind), Modifier.weight(1f))
        }
    }
}

@Composable
private fun Fact(label: String, value: String, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(Color(0x33FFFFFF)).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, color = Color.White, style = MaterialTheme.typography.titleMedium)
        Text(label, color = Color.White, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun Hours(hours: List<Hour>) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            hours.forEach {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("%02d:00".format(it.time.hour), style = MaterialTheme.typography.labelMedium)
                    Text(weatherLook(it.code, it.day).first, fontSize = 24.sp)
                    Text(degrees(it.temp), style = MaterialTheme.typography.titleMedium)
                    Text("💧${it.rain}%", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

/** A week: each bar shows where the day's temperatures lie within the week's range. */
@Composable
private fun Days(days: List<DayForecast>) {
    if (days.isEmpty()) return
    val low = days.minOf { it.min }
    val span = (days.maxOf { it.max } - low).coerceAtLeast(1).toFloat()
    val locale = java.util.Locale("uk", "UA")
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            days.forEach { d ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.width(56.dp)) {
                        Text(
                            if (d.date == LocalDate.now(KYIV)) stringResource(R.string.today)
                            else d.date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale),
                            style = MaterialTheme.typography.labelLarge, maxLines = 1
                        )
                        Text(day(d.date), style = MaterialTheme.typography.labelSmall)
                    }
                    Column(Modifier.width(44.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(weatherLook(d.code, true).first, fontSize = 22.sp)
                        Text("${d.rain}%", style = MaterialTheme.typography.labelSmall)
                    }
                    Text(degrees(d.min), Modifier.width(40.dp), textAlign = TextAlign.End,
                        style = MaterialTheme.typography.bodyMedium)
                    BoxWithConstraints(
                        Modifier.weight(1f).padding(horizontal = 8.dp).height(8.dp)
                            .clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Box(
                            Modifier.padding(start = maxWidth * ((d.min - low) / span))
                                .width((maxWidth * ((d.max - d.min) / span)).coerceAtLeast(8.dp)).fillMaxHeight()
                                .clip(RoundedCornerShape(4.dp))
                                .background(Brush.horizontalGradient(listOf(Color(0xFF42A5F5), Color(0xFFFFB300))))
                        )
                    }
                    Text(degrees(d.max), Modifier.width(40.dp), style = MaterialTheme.typography.titleSmall)
                }
            }
        }
    }
}
