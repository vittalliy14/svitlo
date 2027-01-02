package ua.svitlo.app

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.Duration
import java.time.ZonedDateTime

/** "2400 Вт (пік 3000)" is 2400. */
internal val Station.ratedWatts: Int get() = watts.substringBefore(' ').toInt()

/** "22,3 кг" is 22.3. */
internal val Station.kilograms: Double get() = weight.substringBefore(' ').replace(',', '.').toDouble()

/** A ticked device when choosing a station. A kettle is not on all the time: [shortHours] is its whole use. */
internal class Load(val name: String, val watts: Int, val shortHours: Double? = null)

/** Stations strong and large enough for [loads] during [hours], the cheapest first. */
internal fun suitable(stations: List<Station>, loads: List<Load>, hours: Int): List<Station> {
    val together = loads.sumOf { it.watts }
    val energy = loads.sumOf { it.watts * (it.shortHours ?: hours.toDouble()) }
    return stations.filter { it.ratedWatts >= together && it.wattHours * 0.85 >= energy }.sortedBy { it.price }
}

/** Hours a full station feeds [watts]. */
internal fun hoursOn(s: Station, watts: Int): Double = s.wattHours * 0.85 / watts

/** What is ticked in the calculator, with the person's own watts; the router when nothing is. */
internal fun calculatorWatts(store: Store): Int {
    fun pairs(key: String) = store.prefs.getString(key, "").orEmpty().split("\n").mapNotNull { line ->
        line.split("\t").takeIf { it.size == 2 }?.let { (name, watts) -> watts.toIntOrNull()?.let { name to it } }
    }
    val changed = pairs("pb_watts").toMap()
    val ticked = store.prefs.getStringSet("pb_ticked", setOf("Wi‑Fi роутер")).orEmpty()
    val used = store.prefs.getStringSet("pb_used", emptySet()).orEmpty()
    val sum = CALCULATOR_DEVICES.filter { it.first in ticked }.sumOf { changed[it.first] ?: it.second } +
        pairs("pb_own").filter { it.first in used }.sumOf { it.second }
    return if (sum > 0) sum else 6
}

private fun oneDecimal(value: Double) = "%.1f".format(value)

/** How long the person's station lasts; shown while one is chosen. */
@Composable
fun MyStationCard(store: Store, schedule: Schedule?, groups: List<String>, now: ZonedDateTime) {
    val ctx = LocalContext.current
    val name = store.prefs.getString("my_station", null) ?: return
    val s = remember(name) { savedList(ctx).stations.firstOrNull { it.name == name } } ?: return
    val off = groups.filter { schedule != null && schedule.at(it, now.toLocalDateTime()) == Power.OFF }
    val watts = calculatorWatts(store)
    val hours = hoursOn(s, watts)
    // The longest wait among the queues that are off.
    val back = off.mapNotNull { schedule?.nextChange(it, now)?.takeIf { next -> next.second == Power.ON }?.first }.maxOrNull()
    AccentCard {
        Text("Моя станція: ${s.name}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        Text("Повністю заряджена живить $watts Вт приблизно ${oneDecimal(hours)} год.")
        if (back != null) {
            val left = Duration.between(now, back).toMinutes() / 60.0
            Text("Світло увімкнуть о ${hhmm(back)}: " + if (hours >= left) "заряду вистачить." else "заряду може не вистачити.")
        }
    }
}

/** What the chosen station gives with the devices ticked in the calculator. */
@Composable
internal fun MyStationSummary(store: Store, s: Station) {
    val watts = calculatorWatts(store)
    AccentCard {
        Text("Моя станція: ${s.name}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        Text("Живить $watts Вт приблизно ${oneDecimal(hoursOn(s, watts))} год.")
        Text("Прилади беруться з прапорців на вкладках «Павербанк», «Акумулятор» і «Підбір». Ця картка також є на Головній.",
            style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
internal fun PickStation(
    stations: List<Station>, loads: List<Load>, devices: @Composable () -> Unit, mine: String?, onMine: (String) -> Unit
) {
    val store = Store(LocalContext.current)
    var hours by remember { mutableIntStateOf(store.prefs.getInt("pick_hours", 8)) }
    Text("Що потрібно живити:", style = MaterialTheme.typography.titleMedium)
    devices()
    Text("Скільки годин:", style = MaterialTheme.typography.titleMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(4, 8, 12, 24).forEach { h ->
            FilterChip(hours == h, { hours = h; store.prefs.edit().putInt("pick_hours", h).apply() },
                { Small("$h") }, Modifier.weight(1f))
        }
    }
    if (loads.isEmpty()) {
        Text("Відмітьте хоча б один прилад.")
        return
    }
    val found = suitable(stations, loads, hours)
    Text(if (found.isEmpty()) "Жодна станція зі списку не підходить. Зменште кількість годин або приладів."
        else "Підходять (від дешевших): ${found.size}", Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    found.forEach { s ->
        AccentCard {
            Text(s.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Text("Близько ${money(s.price)} грн")
            Text("${s.wattHours} Вт·год, ${s.ratedWatts} Вт, ${s.weight}")
            MineButton(s, mine, onMine)
        }
    }
    Text("Оцінка. Чайник і мікрохвильовку враховано по 15 хвилин. Холодильник і насос під час пуску беруть значно більше, перевіряйте пікову потужність станції.",
        style = MaterialTheme.typography.bodySmall)
}

@Composable
internal fun MineButton(s: Station, mine: String?, onMine: (String) -> Unit) {
    OutlinedButton(onClick = { onMine(s.name) }, modifier = Modifier.fillMaxWidth()) {
        Text(if (mine == s.name) "✓ Моя станція (прибрати)" else "Це моя станція")
    }
}

@Composable
internal fun CompareStations(stations: List<Station>) {
    var first by remember { mutableStateOf(stations.first().name) }
    var second by remember { mutableStateOf(stations[1].name) }

    @Composable
    fun Choice(value: String, onChoose: (String) -> Unit) {
        var open by remember { mutableStateOf(false) }
        Box {
            OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) { Text("$value  ▾") }
            DropdownMenu(open, onDismissRequest = { open = false }) {
                stations.forEach { DropdownMenuItem({ Text(it.name) }, onClick = { onChoose(it.name); open = false }) }
            }
        }
    }
    Choice(first) { first = it }
    Choice(second) { second = it }
    val a = stations.firstOrNull { it.name == first } ?: return
    val b = stations.firstOrNull { it.name == second } ?: return

    // One row of the table; the better of the two values stands out.
    @Composable
    fun Line(label: String, better: Int, left: String, right: String) {
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(0.9f), style = MaterialTheme.typography.labelMedium)
            listOf(left, right).forEachIndexed { i, value ->
                val best = better == i
                Text(value, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (best) FontWeight.Bold else null,
                    color = if (best) MaterialTheme.colorScheme.primary else Color.Unspecified)
            }
        }
    }
    // The second line holds the peak power or the share of capacity left.
    fun twoLines(value: String?) = value?.replace(" (", "\n(")?.replace(Regex("(?<=\\d) до "), "\nдо ") ?: "немає даних"
    AccentCard(spacing = 0.dp) {
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Spacer(Modifier.weight(0.9f))
            listOf(a.name, b.name).forEach {
                Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary)
            }
        }
        Line("Ціна", better(a.price.toDouble(), b.price.toDouble(), lower = true),
            "${money(a.price)} грн", "${money(b.price)} грн")
        Line("Ємність", better(a.wattHours.toDouble(), b.wattHours.toDouble()),
            "${a.wattHours} Вт·год", "${b.wattHours} Вт·год")
        Line("Потужність", better(a.ratedWatts.toDouble(), b.ratedWatts.toDouble()), twoLines(a.watts), twoLines(b.watts))
        Line("Вага", better(a.kilograms, b.kilograms, lower = true), a.weight, b.weight)
        Line("Перемикання UPS", better(firstNumber(a.ups), firstNumber(b.ups), lower = true),
            a.ups ?: "немає даних", b.ups ?: "немає даних")
        // Cycle counts compare only when they are stated down to the same share of capacity.
        val same = a.cycles?.substringAfter(" до ", "") == b.cycles?.substringAfter(" до ", "")
        Line("Ресурс, циклів", if (same) better(firstNumber(a.cycles), firstNumber(b.cycles)) else -1,
            twoLines(a.cycles), twoLines(b.cycles))
        Line("Роутер і термінал", better(a.routerHours.toDouble(), b.routerHours.toDouble()),
            "≈ ${a.routerHours} год", "≈ ${b.routerHours} год")
    }
    Text("Кращий показник виділено жирним і кольором.", Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
}

/** 0 when the first value is better, 1 when the second, -1 when they are equal or one is unknown. */
internal fun better(first: Double?, second: Double?, lower: Boolean = false): Int = when {
    first == null || second == null || first == second -> -1
    (first < second) == lower -> 0
    else -> 1
}

/** "понад 3000 до 80 %" is 3000. */
internal fun firstNumber(text: String?): Double? = text?.let { Regex("\\d+").find(it)?.value?.toDouble() }
