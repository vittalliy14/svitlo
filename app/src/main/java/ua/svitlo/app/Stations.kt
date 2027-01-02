package ua.svitlo.app

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import org.json.JSONObject

/**
 * One power station. The list lives in assets/stations.json; a fresh copy with new prices is
 * fetched from the repository once a day. [photo] is shown from the Ukrainian site itself.
 */
internal class Station(
    val name: String, val wattHours: Int, val watts: String, val weight: String,
    val ups: String?, val cycles: String?, val goodFor: String, val page: String, val photo: String,
    val price: Int, val priceLow: Int, val priceHigh: Int, val priceDate: String
) {
    /** Hours for a router and a fibre terminal (11 W), with 85 % of the capacity reaching them. */
    val routerHours: Int get() = (wattHours * 0.85 / 11).toInt()
}

internal class StationList(val updated: String, val stations: List<Station>)

/** Throws when the text is not a complete list, so that a broken download is not kept. */
internal fun parseStations(text: String): StationList {
    val root = JSONObject(text)
    val array = root.getJSONArray("stations")
    require(array.length() > 0)
    return StationList(root.getString("updated"), List(array.length()) { i ->
        val o = array.getJSONObject(i)
        fun link(key: String) = o.getString(key).also { require(it.startsWith("https://")) }
        Station(
            o.getString("name"), o.getInt("wattHours"), o.getString("watts"), o.getString("weight"),
            o.optString("ups").takeIf { it.isNotEmpty() }, o.optString("cycles").takeIf { it.isNotEmpty() },
            o.getString("goodFor"), link("page"), link("photo"),
            o.getInt("price"), o.getInt("priceLow"), o.getInt("priceHigh"), o.getString("priceDate")
        )
    })
}

private const val LIST_URL =
    "https://raw.githubusercontent.com/vittalliy14/svitlo/main/app/src/main/assets/stations.json"
private const val DAY = 24 * 3600_000L

/** The newer of the list that came with the app and the one fetched later. */
internal fun savedList(ctx: Context): StationList {
    val own = parseStations(ctx.assets.open("stations.json").use { it.readLimited() })
    val fetched = runCatching { parseStations(File(ctx.filesDir, "stations.json").readText()) }.getOrNull()
    return if (fetched != null && fetched.updated >= own.updated) fetched else own
}

/** Blocking. Fetches the list when a day has passed; null when there is nothing new to show. */
private fun refreshedList(ctx: Context): StationList? = runCatching {
    val prefs = Store(ctx).prefs
    if (System.currentTimeMillis() - prefs.getLong("stations_checked", 0) < DAY) return null
    val c = URL(LIST_URL).openConnection() as HttpURLConnection
    c.connectTimeout = 15000
    c.readTimeout = 15000
    val text = try {
        c.inputStream.use { it.readLimited() }
    } finally {
        c.disconnect()
    }
    parseStations(text)
    File(ctx.filesDir, "stations.json").writeText(text)
    prefs.edit().putLong("stations_checked", System.currentTimeMillis()).apply()
    savedList(ctx)
}.getOrNull()

internal fun money(value: Int) = "%,d".format(Locale.US, value).replace(',', ' ')

/** "2027-01-02" as "02.01.2027". */
private fun day(date: String) = date.split("-").reversed().joinToString(".")

private fun site(url: String): String = Uri.parse(url).host.orEmpty().removePrefix("www.")

/** Blocking. The picture from the cache or the site, made small enough for the card. */
private fun picture(ctx: Context, url: String): ImageBitmap? = runCatching {
    val file = File(ctx.cacheDir, "station_" + url.hashCode())
    val bytes = if (file.exists()) file.readBytes() else {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000
        c.readTimeout = 15000
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Android) XSvitlo")
        try {
            c.inputStream.use { it.readBytesLimited() }
        } finally {
            c.disconnect()
        }
    }
    val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, size)
    val options = BitmapFactory.Options().apply {
        inSampleSize = 1
        while (maxOf(size.outWidth, size.outHeight) / inSampleSize > 1000) inSampleSize *= 2
    }
    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    // Only what turned out to be a picture is kept.
    if (bitmap != null && !file.exists()) file.writeBytes(bytes)
    bitmap?.asImageBitmap()
}.getOrNull()

@Composable
private fun Photo(s: Station) {
    val ctx = LocalContext.current.applicationContext
    var loading by remember(s.photo) { mutableStateOf(true) }
    val image by produceState<ImageBitmap?>(null, s.photo) {
        value = withContext(Dispatchers.IO) { picture(ctx, s.photo) }
        loading = false
    }
    val shown = image
    if (shown != null) {
        Image(shown, s.name, Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(12.dp))
            .background(Color.White).padding(6.dp), contentScale = ContentScale.Fit)
        Text("Фото: " + site(s.page), style = MaterialTheme.typography.labelSmall)
    } else Text(if (loading) "Завантаження фото…" else "Фото не завантажилося. Перевірте інтернет.",
        style = MaterialTheme.typography.bodySmall)
}

@Composable
internal fun Stations(loads: List<Load>, devices: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val list by produceState(remember { savedList(ctx) }) {
        withContext(Dispatchers.IO) { refreshedList(ctx.applicationContext) }?.let { value = it }
    }
    val store = remember { Store(ctx) }
    var mine by remember { mutableStateOf(store.prefs.getString("my_station", null)) }
    fun choose(name: String) {
        mine = if (mine == name) null else name
        store.prefs.edit().putString("my_station", mine).apply()
    }
    var view by remember { mutableIntStateOf(0) }
    var order by remember { mutableIntStateOf(0) }
    var limit by remember { mutableIntStateOf(Int.MAX_VALUE) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Список", "Підбір", "Порівняння").forEachIndexed { i, label ->
            FilterChip(view == i, { view = i }, { Small(label) }, Modifier.weight(1f))
        }
    }
    if (view == 1) {
        PickStation(list.stations, loads, devices, mine, ::choose)
        return
    }
    if (view == 2) {
        CompareStations(list.stations)
        return
    }
    list.stations.firstOrNull { it.name == mine }?.let { MyStationSummary(store, it) }
    AccentCard {
        Text("Цікаво знати", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Text("• Вт·год показують, скільки енергії в запасі, а Вт: наскільки потужний прилад можна увімкнути.")
        Text("• Акумулятори LiFePO4 витримують тисячі циклів заряджання.")
        Text("• UPS: станція сама перемикає прилади на батарею, коли зникає світло.")
        Text("• Не заряджайте станцію на морозі.")
    }
    Text("Сортувати за:", style = MaterialTheme.typography.titleSmall)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Ємність", "Ціна", "Вага").forEachIndexed { i, label ->
            FilterChip(order == i, { order = i }, { Small(label) }, Modifier.weight(1f))
        }
    }
    Text("Ціна:", style = MaterialTheme.typography.titleSmall)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(Int.MAX_VALUE to "Усі", 30_000 to "до 30 тис.", 60_000 to "до 60 тис.").forEach { (value, label) ->
            FilterChip(limit == value, { limit = value }, { Small(label) }, Modifier.weight(1f))
        }
    }
    val shown = list.stations.filter { it.price <= limit }.let { all ->
        when (order) {
            1 -> all.sortedBy { it.price }
            2 -> all.sortedBy { it.kilograms }
            else -> all
        }
    }
    val how = listOf("від меншої ємності до більшої", "від дешевших до дорожчих", "від легших до важчих")[order]
    Text((if (limit == Int.MAX_VALUE) "${shown.size} популярних моделей" else "Моделей: ${shown.size}") + " ($how):",
        Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    shown.forEachIndexed { i, s ->
        AccentCard {
            Text("${i + 1}. ${s.name}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Photo(s)
            Text("Середня ціна: близько ${money(s.price)} грн (від ${money(s.priceLow)} до ${money(s.priceHigh)})",
                style = MaterialTheme.typography.titleSmall)
            Text("Ціна станом на ${day(s.priceDate)}", style = MaterialTheme.typography.labelSmall)
            Text("Ємність: ${s.wattHours} Вт·год")
            Text("Потужність: ${s.watts}")
            Text("Вага: ${s.weight}")
            s.ups?.let { Text("Перемикання UPS: $it") }
            s.cycles?.let { Text("Ресурс, циклів: $it") }
            Text("Підійде для: ${s.goodFor}")
            Text("Роутер і термінал: приблизно ${s.routerHours} год")
            MineButton(s, mine, ::choose)
            OutlinedButton(onClick = {
                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(s.page))) }
            }, modifier = Modifier.fillMaxWidth()) { Text("Докладніше: " + site(s.page)) }
        }
    }
    Text("Характеристики взяті з сайтів виробників, магазинів та оглядів (січень 2027). Фото показуються з українських сайтів. Версії для різних країн можуть відрізнятися, " +
        "тому перевіряйте перед купівлею. Це не реклама. Час роботи розрахунковий. Ціни орієнтовні, за даними ek.ua на вказану дату. Застосунок раз на добу перевіряє, чи є свіжіший список.",
        style = MaterialTheme.typography.bodySmall)
}
