package ua.svitlo.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.ZonedDateTime

private const val MAP_WIDTH = 4000f
private const val MAP_HEIGHT = 2671f
private val ALARM = Color(0xFFD4453D)
private val QUIET = Color(0xFF2F9E4F)
private val NO_DATA = Color(0xFF75757D)

@Composable
fun AlarmMapScreen() {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val oblasts = remember { parseOblasts(ctx.assets.open("oblasts.txt").bufferedReader().readText()) }
    val paths = remember {
        oblasts.map { o ->
            Path().apply {
                o.rings.forEach { ring ->
                    ring.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x, y) else lineTo(x, y) }
                    close()
                }
            }
        }
    }
    var alarms by remember { mutableStateOf<Map<String, Boolean>?>(null) }
    var updated by remember { mutableStateOf<ZonedDateTime?>(null) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var picked by remember { mutableStateOf<String?>(null) }

    // Asks every 10 seconds, only while the screen is visible.
    LaunchedEffect(attempt, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                // Colours older than a minute must not pass for the present state.
                if (updated?.isBefore(ZonedDateTime.now(KYIV).minusMinutes(1)) == true) alarms = null
                val fresh = withContext(Dispatchers.IO) { loadAlarms() }
                failed = fresh == null
                if (fresh != null) {
                    alarms = fresh
                    updated = ZonedDateTime.now(KYIV)
                } else if (updated?.isBefore(ZonedDateTime.now(KYIV).minusMinutes(1)) == true) {
                    alarms = null
                }
                delay(10_000)
            }
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (failed) Text(stringResource(R.string.map_failed), color = MaterialTheme.colorScheme.error)
        val border = MaterialTheme.colorScheme.surface
        val mark = MaterialTheme.colorScheme.onSurface
        Canvas(
            Modifier.fillMaxWidth().aspectRatio(MAP_WIDTH / MAP_HEIGHT).pointerInput(Unit) {
                detectTapGestures { tap ->
                    val k = MAP_WIDTH / size.width
                    // The cities are last in the list and lie on top of the regions.
                    picked = oblasts.lastOrNull { it.contains(tap.x * k, tap.y * k) }?.name
                }
            }
        ) {
            val k = size.width / MAP_WIDTH
            scale(k, k, pivot = androidx.compose.ui.geometry.Offset.Zero) {
                oblasts.forEachIndexed { i, o ->
                    val color = when (alarms?.get(o.name)) {
                        true -> ALARM
                        false -> QUIET
                        null -> NO_DATA
                    }
                    drawPath(paths[i], color)
                    drawPath(paths[i], border, style = Stroke(width = 1.2.dp.toPx() / k))
                }
                oblasts.indexOfFirst { it.name == picked }.takeIf { it >= 0 }?.let {
                    drawPath(paths[it], mark, style = Stroke(width = 2.5.dp.toPx() / k))
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            listOf(ALARM to R.string.map_alarm, QUIET to R.string.map_quiet, NO_DATA to R.string.unknown).forEach { (color, label) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("● ", color = color)
                    Text(stringResource(label), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        picked?.let { name ->
            val state = when (alarms?.get(name)) {
                true -> R.string.map_alarm
                false -> R.string.map_quiet
                null -> R.string.unknown
            }
            Text("$name: " + stringResource(state), style = MaterialTheme.typography.titleMedium)
        }
        updated?.let { Text(stringResource(R.string.map_updated, "%s:%02d".format(hhmm(it), it.second))) }
        alarms?.let { map ->
            val active = map.filterValues { it }.keys.sorted()
            if (active.isEmpty()) Text(stringResource(R.string.map_none))
            else {
                Text(stringResource(R.string.map_active, active.size), style = MaterialTheme.typography.titleSmall)
                active.forEach { Text("● $it", color = ALARM) }
            }
        }
        Text(stringResource(R.string.map_warning), style = MaterialTheme.typography.bodySmall)
        Text("ubilling.net.ua · Natural Earth", style = MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick = { attempt++ }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.refresh))
        }
    }
}
