package ua.svitlo.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.ZonedDateTime
import java.util.Locale

/** A found place: [accuracy] is in metres. */
data class Place(val lat: Double, val lon: Double, val accuracy: Int)

/** The message with a link that opens a map with a mark. Dots in the numbers, whatever the language. */
fun messageText(text: String, time: String, place: Place?): String {
    val head = "${text.trim()} ($time)"
    if (place == null) return head
    val point = String.format(Locale.US, "%.6f,%.6f", place.lat, place.lon)
    return "$head\nДе я (±${place.accuracy} м): https://maps.google.com/?q=$point"
}

private val PERMISSIONS = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

private fun allowed(ctx: Context) =
    PERMISSIONS.any { ctx.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

private fun locationOn(ctx: Context): Boolean {
    val manager = ctx.getSystemService(LocationManager::class.java)
    return if (Build.VERSION.SDK_INT >= 28) manager.isLocationEnabled
    else manager.isProviderEnabled(LocationManager.GPS_PROVIDER) || manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
}

private fun open(ctx: Context, intent: Intent) {
    runCatching { ctx.startActivity(intent) }
}

/** Follows the phone's place only while this page is shown. */
@SuppressLint("MissingPermission")
@Composable
private fun currentPlace(granted: Boolean, attempt: Int): Place? {
    val ctx = LocalContext.current
    var best by remember { mutableStateOf<Location?>(null) }
    DisposableEffect(granted, attempt) {
        val manager = ctx.getSystemService(LocationManager::class.java)
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                val old = best
                // A newer place wins; a rougher one only when the old one is over half a minute behind.
                val stale = old == null || location.elapsedRealtimeNanos - old.elapsedRealtimeNanos > 30_000_000_000L
                if (stale || location.accuracy <= old!!.accuracy) best = location
            }
            // Older Android versions call these and crash when they are missing.
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        }
        if (granted) listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).forEach { provider ->
            // Without the precise permission the GPS refuses; the network one still answers.
            runCatching {
                manager.getLastKnownLocation(provider)?.let {
                    // An old place could send help the wrong way.
                    if (SystemClock.elapsedRealtimeNanos() - it.elapsedRealtimeNanos < 120_000_000_000L) listener.onLocationChanged(it)
                }
                manager.requestLocationUpdates(provider, 2000L, 0f, listener)
            }
        }
        onDispose { manager.removeUpdates(listener) }
    }
    return best?.let { Place(it.latitude, it.longitude, it.accuracy.toInt()) }
}

@Composable
fun SafeScreen() {
    val ctx = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var granted by remember { mutableStateOf(allowed(ctx)) }
    var attempt by remember { mutableIntStateOf(0) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = allowed(ctx)
        attempt++
    }
    LaunchedEffect(Unit) { if (!granted) ask.launch(PERMISSIONS) }
    val place = currentPlace(granted, attempt)
    // An app may not switch GPS on by itself, so the person is asked as soon as the page opens.
    var askOn by remember { mutableStateOf(false) }
    LaunchedEffect(granted) { if (granted && !locationOn(ctx)) askOn = true }
    if (askOn) AlertDialog(
        onDismissRequest = { askOn = false },
        title = { Text("Увімкнути геолокацію?") },
        text = { Text("Без неї повідомлення піде без ваших координат.") },
        confirmButton = {
            TextButton(onClick = {
                askOn = false
                open(ctx, Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            }) { Text("Увімкнути") }
        },
        dismissButton = { TextButton(onClick = { askOn = false }) { Text("Не зараз") } }
    )

    Column(Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = tab) {
            listOf("Я потребую допомоги", "Я в безпеці").forEachIndexed { i, label ->
                Tab(selected = tab == i, onClick = { tab = i }, text = { Text(label) })
            }
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Hero(9)
            key(tab) {
                val help = tab == 0
                val store = remember { Store(ctx) }
                val key = if (help) "help_text" else "safe_text"
                var text by remember {
                    mutableStateOf(store.prefs.getString(key, null)
                        ?: if (help) "Мені потрібна допомога!" else "Я в безпеці. Зі мною все гаразд.")
                }
                AccentCard(spacing = 8.dp) {
                    Text("Натисніть кнопку, оберіть, кому надіслати, і відправте.")
                    OutlinedTextField(text, {
                        text = it
                        store.prefs.edit().putString(key, it).apply()
                    }, Modifier.fillMaxWidth(), label = { Text("Текст повідомлення") })

                    when {
                        !granted -> {
                            Text("Без доступу до місцезнаходження повідомлення піде без координат.",
                                color = MaterialTheme.colorScheme.error)
                            OutlinedButton(onClick = {
                                // After two refusals Android stops asking: then only the settings help.
                                open(ctx, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
                            }, modifier = Modifier.fillMaxWidth()) { Text("Дозволити в налаштуваннях") }
                        }
                        place == null -> {
                            Text("Визначаю координати… Увімкніть геолокацію на телефоні.")
                            OutlinedButton(onClick = { open(ctx, Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) },
                                modifier = Modifier.fillMaxWidth()) { Text("Увімкнути геолокацію") }
                        }
                        else -> Text(String.format(Locale.US, "Координати: %.6f, %.6f (±%d м)", place.lat, place.lon, place.accuracy),
                            color = MaterialTheme.colorScheme.primary)
                    }

                }
                Button(
                    onClick = {
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_TEXT, messageText(text, hhmm(ZonedDateTime.now(KYIV)), place))
                        open(ctx, Intent.createChooser(send, "Кому надіслати"))
                    },
                    modifier = Modifier.fillMaxWidth().height(64.dp), enabled = text.isNotBlank(),
                    colors = if (help) ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828), contentColor = Color.White)
                    else ButtonDefaults.buttonColors()
                ) {
                    Text(if (help) "🆘 Потрібна допомога" else "✅ Я в безпеці", style = MaterialTheme.typography.titleLarge)
                }
                // The numbers added on the emergency calls page.
                val relatives = remember { store.relatives() }
                if (relatives.isNotEmpty()) FilledTonalButton(
                    onClick = { smsRelatives(ctx, relatives, messageText(text, hhmm(ZonedDateTime.now(KYIV)), place)) },
                    modifier = Modifier.fillMaxWidth(), enabled = text.isNotBlank()
                ) { Text("SMS рідним: " + relatives.joinToString { it.name }) }
                else Text("Щоб надсилати SMS одразу рідним, додайте їхні номери на сторінці «Екстрені виклики».",
                    style = MaterialTheme.typography.bodySmall)
                if (help) {
                    Text("Повідомлення не замінює виклик рятувальників. Якщо є загроза життю, телефонуйте.")
                    OutlinedButton(onClick = { open(ctx, Intent(Intent.ACTION_DIAL, Uri.parse("tel:112"))) },
                        modifier = Modifier.fillMaxWidth()) { Text("Зателефонувати 112") }
                }
            }
        }
    }
}
