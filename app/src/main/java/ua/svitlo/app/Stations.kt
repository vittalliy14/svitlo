package ua.svitlo.app

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext

/** One portable power station. Figures are from makers' pages and reviews, as of January 2027. */
internal class Station(
    val name: String, val wattHours: Int, val watts: String, val weight: String,
    val ups: String?, val cycles: String?, val goodFor: String, val page: String
) {
    /** Hours for a router and a fibre terminal (11 W), with 85 % of the capacity reaching them. */
    val routerHours: Int get() = (wattHours * 0.85 / 11).toInt()
}

/** From the smallest capacity to the largest. */
internal val STATIONS = listOf(
    Station("EcoFlow RIVER 3 Plus", 286, "600 Вт (пік 1200)", "4,7 кг", "до 10 мс", "3000 до 80 %",
        "роутер, телефони, ноутбук",
        "https://ecoflow.com/products/river-3-plus-portable-power-station"),
    Station("Anker SOLIX C300", 288, "300 Вт (пік 600)", "4,1 кг", "10 мс", null,
        "роутер, телефони, ноутбук",
        "https://www.ankersolix.com/products/c300"),
    Station("Bluetti AC70", 768, "1000 Вт (пік 1500)", "10,2 кг", "20 мс", "понад 3000 до 80 %",
        "телевізор, холодильник, газовий котел",
        "https://bluettipower.eu/products/ac70-portable-power-station"),
    Station("EcoFlow DELTA 2", 1024, "1800 Вт (пік 2700)", "12 кг", null, "3000 до 80 %",
        "холодильник, котел, мікрохвильовка",
        "https://storagereview.com/review/ecoflow-delta-2-review"),
    Station("EcoFlow DELTA 3 Plus", 1024, "1800 Вт (пік 3600)", "12,5 кг", "до 10 мс", "4000 до 80 %",
        "холодильник, котел, мікрохвильовка",
        "https://www.ecoflow.com/eu/delta-3-series-portable-power-station"),
    Station("Anker SOLIX C1000 Gen 2", 1024, "2000 Вт (пік 3000)", "11,3 кг", "10 мс", "4000 до 80 %",
        "холодильник, чайник, котел",
        "https://www.ankersolix.com/products/c1000"),
    Station("Jackery Explorer 1000 v2", 1070, "1500 Вт (пік 3000)", "10,8 кг", "20 мс", "4000 до 70 %",
        "холодильник, котел, інструмент",
        "https://www.jackery.com/products/jackery-explorer-1000-v2"),
    Station("Bluetti AC180", 1152, "1800 Вт (пік 2700)", "17 кг", "20 мс", "понад 3500 до 80 %",
        "холодильник, чайник, котел",
        "https://checkout.bluettipower.eu/pages/ac180"),
    Station("Bluetti AC200L", 2048, "2400 Вт", "28 кг", "20 мс", null,
        "кілька потужних приладів",
        "https://bluettipower.eu/products/ac200l-power-station"),
    Station("EcoFlow DELTA Pro 3", 4096, "4000 Вт (пік 8000)", "51,5 кг", "до 10 мс", "4000 до 80 %",
        "живлення значної частини оселі",
        "https://www.bhphotovideo.com/c/product/1838656-REG/ecoflow_efdeltapro3_us_delta_pro_3_portable.html")
)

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
    Text("10 популярних моделей (від меншої ємності до більшої):", style = MaterialTheme.typography.titleMedium)
    STATIONS.forEachIndexed { i, s ->
        AccentCard {
            Text("${i + 1}. ${s.name}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Text("Ємність: ${s.wattHours} Вт·год")
            Text("Потужність: ${s.watts}")
            Text("Вага: ${s.weight}")
            s.ups?.let { Text("Перемикання UPS: $it") }
            s.cycles?.let { Text("Ресурс, циклів: $it") }
            Text("Підійде для: ${s.goodFor}")
            Text("Роутер і термінал: приблизно ${s.routerHours} год")
            OutlinedButton(onClick = {
                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(s.page))) }
            }, modifier = Modifier.fillMaxWidth()) { Text("Фото та подробиці") }
        }
    }
    Text("Характеристики взяті з сайтів виробників, магазину та оглядів (січень 2027). Версії для різних країн можуть відрізнятися, " +
        "тому перевіряйте перед купівлею. Це не реклама. Час роботи розрахунковий.",
        style = MaterialTheme.typography.bodySmall)
}
