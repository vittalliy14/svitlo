package ua.svitlo.app

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.Duration
import java.time.ZonedDateTime

/** "2400 Вт (пік 3000)" is 2400. */
internal val Station.ratedWatts: Int get() = watts.substringBefore(' ').toInt()

/** "22,3 кг" is 22.3. */
internal val Station.kilograms: Double get() = weight.substringBefore(' ').replace(',', '.').toDouble()

/** A device for choosing a station. A kettle is not on all the time: [shortHours] is its whole use. */
internal class Load(val name: String, val watts: Int, val shortHours: Double? = null)

internal val LOADS = listOf(
    Load("Wi‑Fi роутер і термінал", 11), Load("LED-лампа", 10), Load("Ноутбук", 45), Load("Телевізор", 60),
    Load("Холодильник, у середньому", 50), Load("Газовий котел", 120), Load("Циркуляційний насос опалення", 60),
    Load("Мікрохвильовка (15 хв)", 1200, 0.25), Load("Електрочайник (15 хв)", 2000, 0.25)
)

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

/** How long the person's station lasts: while an added queue is off, or [always] (the ЦЕК tab). */
@Composable
fun MyStationCard(store: Store, schedule: Schedule?, groups: List<String>, now: ZonedDateTime, always: Boolean) {
    val ctx = LocalContext.current
    val name = store.prefs.getString("my_station", null) ?: return
    val s = remember(name) { savedList(ctx).stations.firstOrNull { it.name == name } } ?: return
    val off = groups.filter { schedule != null && schedule.at(it, now.toLocalDateTime()) == Power.OFF }
    if (off.isEmpty() && !always) return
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
        Text("Прилади беруться з прапорців на вкладках «Павербанк» та «Акумулятор». Під час відключення ця підказка з'явиться на Головній.",
            style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
internal fun PickStation(stations: List<Station>, mine: String?, onMine: (String) -> Unit) {
    val store = Store(LocalContext.current)
    var chosen by remember { mutableStateOf(store.prefs.getStringSet("pick_loads", setOf(LOADS[0].name)).orEmpty().toSet()) }
    var hours by remember { mutableIntStateOf(store.prefs.getInt("pick_hours", 8)) }
    Text("Що потрібно живити:", style = MaterialTheme.typography.titleMedium)
    AccentCard(spacing = 0.dp) {
        LOADS.forEach { load ->
            val checked = load.name in chosen
            Row(
                Modifier.fillMaxWidth().toggleable(checked, role = Role.Checkbox) {
                    chosen = if (it) chosen + load.name else chosen - load.name
                    store.prefs.edit().putStringSet("pick_loads", chosen).apply()
                }.padding(vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked, onCheckedChange = null)
                Spacer(Modifier.width(10.dp))
                Text("${load.name} (${load.watts} Вт)")
            }
        }
    }
    Text("Скільки годин:", style = MaterialTheme.typography.titleMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(4, 8, 12, 24).forEach { h ->
            FilterChip(hours == h, { hours = h; store.prefs.edit().putInt("pick_hours", h).apply() },
                { Small("$h") }, Modifier.weight(1f))
        }
    }
    val loads = LOADS.filter { it.name in chosen }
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
    Text("Оцінка. Холодильник і насос під час пуску беруть значно більше, перевіряйте пікову потужність станції.",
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

    @Composable
    fun Line(label: String, value: (Station) -> String) {
        Text(label, Modifier.fillMaxWidth().padding(top = 6.dp), style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(value(a), Modifier.weight(1f), textAlign = TextAlign.Center)
            Text(value(b), Modifier.weight(1f), textAlign = TextAlign.Center)
        }
    }
    AccentCard(spacing = 0.dp) {
        Line("Модель") { it.name }
        Line("Середня ціна") { "${money(it.price)} грн" }
        Line("Ємність") { "${it.wattHours} Вт·год" }
        Line("Потужність") { it.watts }
        Line("Вага") { it.weight }
        Line("Перемикання UPS") { it.ups ?: "немає даних" }
        Line("Ресурс, циклів") { it.cycles ?: "немає даних" }
        Line("Роутер і термінал") { "≈ ${it.routerHours} год" }
    }
}
