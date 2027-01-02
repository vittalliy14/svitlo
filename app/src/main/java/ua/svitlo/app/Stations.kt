package ua.svitlo.app

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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

/**
 * One power station. Figures are from makers' pages, shops and reviews, as of January 2027.
 * [photo] is shown from the Ukrainian site itself, the app holds no copy of it.
 */
internal class Station(
    val name: String, val wattHours: Int, val watts: String, val weight: String,
    val ups: String?, val cycles: String?, val goodFor: String, val page: String, val photo: String
) {
    /** Hours for a router and a fibre terminal (11 W), with 85 % of the capacity reaching them. */
    val routerHours: Int get() = (wattHours * 0.85 / 11).toInt()
}

/** From the smallest capacity to the largest. */
/** Typical price and the spread in Ukrainian shops in hryvnias, from ek.ua listings around 1 January 2027. */
private val PRICES = mapOf(
    "EcoFlow RIVER 3 Plus" to "близько 18 500 грн (від 16 000 до 25 700)",
    "Anker SOLIX C300X" to "близько 12 700 грн (від 11 700 до 17 100)",
    "Bluetti AC70" to "близько 30 000 грн (від 25 000 до 39 600)",
    "EcoFlow DELTA 2" to "близько 30 000 грн (від 25 900 до 46 700)",
    "EcoFlow DELTA 3 Plus" to "близько 36 500 грн (від 29 000 до 63 600)",
    "Anker SOLIX C1000X Gen 2" to "близько 29 500 грн (від 25 300 до 44 000)",
    "Jackery Explorer 1000 v2" to "близько 24 500 грн (від 22 600 до 34 400)",
    "Bluetti AC180" to "близько 42 000 грн (від 35 000 до 77 600)",
    "Bluetti AC200L" to "близько 80 000 грн (від 54 000 до 98 400)",
    "EcoFlow DELTA Pro 3" to "близько 120 000 грн (від 113 000 до 203 000)",
    "Marstek Venus E 3.0" to "близько 50 000 грн (від 43 500 до 100 000)"
)

internal val STATIONS = listOf(
    Station("EcoFlow RIVER 3 Plus", 286, "600 Вт (пік 1200)", "4,7 кг", "до 10 мс", "3000 до 80 %",
        "роутер, телефони, ноутбук",
        "https://epicentrk.ua/ua/shop/zariadna-stantsiia-ecoflow-river-3-plus-286-vt-hod.html",
        "https://cdn.27.ua/799/a4/e9/9544937_5.jpeg"),
    Station("Anker SOLIX C300X", 288, "300 Вт (пік 600)", "4,1 кг", "10 мс", null,
        "роутер, телефони, ноутбук",
        "https://itc.ua/ua/articles/oglyad-zaryadnoyi-stantsiyi-anker-solix-c300x-mobilna-energiya-ale-dlya-kogo/amp/",
        "https://cdn.itc.ua/uploads/2025/02/IMG_3320-Enhanced-NR-scaled.jpg"),
    Station("Bluetti AC70", 768, "1000 Вт (пік 1500)", "10,2 кг", "20 мс", "понад 3000 до 80 %",
        "телевізор, холодильник, газовий котел",
        "https://vencon.ua/products/bluetti-ac70",
        "https://vencon.ua/uploads/goods/345345/main/bluetti-ac70.jpg"),
    Station("EcoFlow DELTA 2", 1024, "1800 Вт (пік 2700)", "12 кг", null, "3000 до 80 %",
        "холодильник, котел, мікрохвильовка",
        "https://ti.ua/ua/zaryadnaya-stantsiya-ecoflow-delta-2-1024-vt-ch.html",
        "https://cdn.tehnoezh.ua/0/0/0/1/2/0/2/0/0/000120200_545_545.webp"),
    Station("EcoFlow DELTA 3 Plus", 1024, "1800 Вт (пік 3600)", "12,5 кг", "до 10 мс", "4000 до 80 %",
        "холодильник, котел, мікрохвильовка",
        "https://ti.ua/ua/zaryadnaya-stantsiya-ecoflow-delta-3-plus-ef-delta3plus.html",
        "https://cdn.tehnoezh.ua/0/0/0/2/3/6/5/1/5/000236515_545_545.webp"),
    Station("Anker SOLIX C1000X Gen 2", 1024, "2000 Вт (пік 3000)", "11,3 кг", "10 мс", "4000 до 80 %",
        "холодильник, чайник, котел",
        "https://ti.ua/zaryadnaya-stantsiya-anker-solix-c1000x-gen-2-2000w-1024-vt-ch-a17633a1.html",
        "https://cdn.tehnoezh.ua/0/0/0/3/4/6/5/7/0/000346570_545_545.webp"),
    Station("Jackery Explorer 1000 v2", 1070, "1500 Вт (пік 3000)", "10,8 кг", "20 мс", "4000 до 70 %",
        "холодильник, котел, інструмент",
        "https://vencon.ua/ua/products/jackery-explorer-1000-v2-1500vt--1070vt-god",
        "https://vencon.ua/uploads/goods/394989/main/jackery-explorer-1000-v2-1500vt--1070vt-god.jpg"),
    Station("Bluetti AC180", 1152, "1800 Вт (пік 2700)", "17 кг", "20 мс", "понад 3500 до 80 %",
        "холодильник, чайник, котел",
        "https://eva.ua/ua/pr2831808/",
        "https://cdn-prod.eva.ua/img/0/0/source/1/5/1520780_1_1761819135.jpg"),
    Station("Bluetti AC200L", 2048, "2400 Вт", "28 кг", "20 мс", null,
        "кілька потужних приладів",
        "https://ti.ua/ua/zaryadnaya-stantsiya-bluetti-ac200l-2400w-2048-vt-ch.html",
        "https://cdn.tehnoezh.ua/0/0/0/3/4/6/5/5/0/000346550_545_545.webp"),
    Station("EcoFlow DELTA Pro 3", 4096, "4000 Вт (пік 8000)", "51,5 кг", "до 10 мс", "4000 до 80 %",
        "живлення значної частини оселі",
        "https://220volt.com.ua/zaryadnaya_stanciya_ecoflow_delta_pro_3_efdeltapro3_eu_cbox/",
        "https://220volt.com.ua/storage/catalog_products/173456/image/5000000226-97303180046807.webp"),
    Station("Marstek Venus E 3.0", 5120, "2500 Вт (пік 3500)", "63 кг", "15 мс", "понад 6000 до 80 %",
        "домашня стаціонарна батарея (не переносна), захист IP65",
        "https://ktc.ua/goods/venus_e_2500w_5120wh.html",
        "https://img.ktc.ua/img/base/1_sq/7/910467.jpg")
)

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
fun Stations() {
    val ctx = LocalContext.current
    AccentCard {
        Text("Цікаво знати", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Text("• Вт·год показують, скільки енергії в запасі, а Вт: наскільки потужний прилад можна увімкнути.")
        Text("• Акумулятори LiFePO4 витримують тисячі циклів заряджання.")
        Text("• UPS: станція сама перемикає прилади на батарею, коли зникає світло.")
        Text("• Не заряджайте станцію на морозі.")
    }
    Text("11 популярних моделей (від меншої ємності до більшої):", Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    STATIONS.forEachIndexed { i, s ->
        AccentCard {
            Text("${i + 1}. ${s.name}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Photo(s)
            PRICES[s.name]?.let { Text("Середня ціна: $it", style = MaterialTheme.typography.titleSmall) }
            Text("Ємність: ${s.wattHours} Вт·год")
            Text("Потужність: ${s.watts}")
            Text("Вага: ${s.weight}")
            s.ups?.let { Text("Перемикання UPS: $it") }
            s.cycles?.let { Text("Ресурс, циклів: $it") }
            Text("Підійде для: ${s.goodFor}")
            Text("Роутер і термінал: приблизно ${s.routerHours} год")
            OutlinedButton(onClick = {
                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(s.page))) }
            }, modifier = Modifier.fillMaxWidth()) { Text("Докладніше: " + site(s.page)) }
        }
    }
    Text("Характеристики взяті з сайтів виробників, магазинів та оглядів (січень 2027). Фото показуються з українських сайтів. Версії для різних країн можуть відрізнятися, " +
        "тому перевіряйте перед купівлею. Це не реклама. Час роботи розрахунковий. Ціни орієнтовні, за пропозиціями магазинів на ek.ua (кінець грудня 2026 – початок січня 2027), вони змінюються.",
        style = MaterialTheme.typography.bodySmall)
}
