package ua.svitlo.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun open(ctx: Context, intent: Intent): Boolean = runCatching { ctx.startActivity(intent) }.isSuccess

@Composable
private fun Page(tab: Int, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Hero(tab)
        content()
    }
}

@Composable
private fun Steps(title: String, steps: List<String>) {
    AccentCard {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        steps.forEachIndexed { i, step ->
            Row {
                Text("${i + 1}.", Modifier.width(24.dp), color = MaterialTheme.colorScheme.primary)
                Text(step, Modifier.weight(1f))
            }
        }
    }
}

/** Household appliances offered for a 12–48 V battery: name and typical watts. */
private val HOME_DEVICES = listOf(
    "LED-лампа" to 10, "Монітор" to 30, "Вентилятор" to 40, "Холодильник, у середньому" to 50,
    "Циркуляційний насос опалення" to 60, "Телевізор" to 60, "Газовий котел" to 120,
    "Настільний комп'ютер" to 200, "Пральна машина, у середньому" to 500, "Мікрохвильовка" to 1200,
    "Електрочайник" to 2000
)

private const val REGION_MAP = "https://www.google.com/maps/d/embed?mid=1VT7MBpAXCVfa3_ToOzlovSpW5RRO3lWZ"
private const val CITY_MAP = "https://mapa.dniprorada.gov.ua/"

@Composable
fun ShelterScreen() {
    val ctx = LocalContext.current
    val region = remember { Store(ctx).region }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var city by remember { mutableStateOf(false) }
    // No scrolling of the page itself: a finger on the map must move the map.
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Hero(10, short = true)
        Button(onClick = {
            failed = !open(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode("укриття")))) &&
                !open(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/" + Uri.encode("укриття поруч"))))
        }, modifier = Modifier.fillMaxWidth()) { Text("Показати укриття на карті") }
        if (failed) Text("Не вдалося відкрити карту", color = MaterialTheme.colorScheme.error)
        val map = Modifier.fillMaxWidth().weight(1f)
        // Dnipropetrovsk region has maps of the authorities; the others only the volunteers' marks.
        val official = region == "dnipro"
        if (official) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!city, { city = false }, { Text("Область") }, Modifier.weight(1f))
                FilterChip(city, { city = true }, { Text("місто Дніпро") }, Modifier.weight(1f))
            }
            key(city) { ShelterSite(if (city) CITY_MAP else REGION_MAP, attempt, map) }
        } else ShelterMap(region, attempt, map)
        OutlinedButton(onClick = { attempt++ }, modifier = Modifier.fillMaxWidth()) { Text("Оновити карту") }
        Text(
            when {
                !official -> "Позначки з OpenStreetMap, їх додають волонтери: там не всі укриття, а позначене може бути зачинене."
                city -> "Відкрита мапа Дніпровської міської ради. Увімкніть на ній шар захисних споруд."
                else -> "Карта укриттів Дніпропетровської області, опублікована у 2023 році: дані могли застаріти."
            } + " Офіційна карта також є в застосунку «Дія» (розділ «Незламність»).",
            style = MaterialTheme.typography.bodySmall
        )
        Text("Під час тривоги не шукайте довго: ідіть до відомого вам укриття або сховайтеся за двома стінами " +
            "подалі від вікон.", style = MaterialTheme.typography.bodySmall)
    }
}

/** A chip's name in the middle of the chip. */
@Composable
private fun Centred(text: String) = Text(text, Modifier.fillMaxWidth(), textAlign = TextAlign.Center)

@Composable
fun PowerbankScreen() {
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    var capacity by remember { mutableStateOf(store.prefs.getString("pb_capacity", "10000").orEmpty()) }
    // The person's own devices, saved as "name<tab>watts" lines.
    var own by remember {
        mutableStateOf(store.prefs.getString("pb_own", "").orEmpty().split("\n").mapNotNull { line ->
            line.split("\t").takeIf { it.size == 2 }?.let { (name, watts) -> watts.toIntOrNull()?.let { name to it } }
        })
    }
    // The ticks stay after the app is closed; at first only the router is ticked.
    var ticked by remember { mutableStateOf(store.prefs.getStringSet("pb_ticked", setOf("Wi‑Fi роутер")).orEmpty().toSet()) }
    var used by remember { mutableStateOf(store.prefs.getStringSet("pb_used", emptySet()).orEmpty().toSet()) }
    fun tick(names: Set<String>) {
        ticked = names
        store.prefs.edit().putStringSet("pb_ticked", names).apply()
    }
    fun use(names: Set<String>) {
        used = names
        store.prefs.edit().putStringSet("pb_used", names).apply()
    }
    var newName by remember { mutableStateOf("") }
    var newWatts by remember { mutableStateOf("") }
    fun keep(list: List<Pair<String, Int>>) {
        own = list
        store.prefs.edit().putString("pb_own", list.joinToString("\n") { "${it.first}\t${it.second}" }).apply()
    }
    // The chosen tab and voltage stay after the app is closed.
    var battery by remember { mutableStateOf(store.prefs.getBoolean("pb_battery", false)) }
    var volts by remember { mutableIntStateOf(store.prefs.getInt("pb_volts", 12)) }
    fun choose(isBattery: Boolean, v: Int) {
        battery = isBattery
        volts = v
        store.prefs.edit().putBoolean("pb_battery", isBattery).putInt("pb_volts", v).apply()
    }
    // A battery is stated in ampere hours, a power bank in milliampere hours.
    var ampHours by remember { mutableStateOf(store.prefs.getString("pb_amp_hours", "100").orEmpty()) }
    // Watts the person has set for the listed devices, saved as "name<tab>watts" lines.
    var changed by remember {
        mutableStateOf(store.prefs.getString("pb_watts", "").orEmpty().split("\n").mapNotNull { line ->
            line.split("\t").takeIf { it.size == 2 }?.let { (name, watts) -> watts.toIntOrNull()?.let { name to it } }
        }.toMap())
    }
    fun change(map: Map<String, Int>) {
        changed = map
        store.prefs.edit().putString("pb_watts", map.entries.joinToString("\n") { "${it.key}\t${it.value}" }).apply()
    }
    fun watts(name: String, usual: Int) = changed[name] ?: usual
    // The device whose watts are being typed: name, the watts now, and whether it is the person's own.
    var editing by remember { mutableStateOf<Triple<String, Int, Boolean>?>(null) }
    // A power bank states its capacity at 3.7 V and about two thirds reaches the devices.
    // A battery states it at its own voltage; half of it is counted.
    val energy = if (battery) (ampHours.replace(',', '.').toDoubleOrNull() ?: 0.0) * volts * 0.5
        else (capacity.toIntOrNull() ?: 0) / 1000.0 * 3.7 * 0.65
    val usual = listOf("Wi‑Fi роутер" to 6, "Оптоволоконний термінал" to 5, "USB-лампа" to 3, "Ноутбук" to 45)
    // The household ones count only on the battery tab, where they are shown.
    val listed = if (battery) usual + HOME_DEVICES else usual
    val power = listed.filter { it.first in ticked }.sumOf { watts(it.first, it.second) } +
        own.filter { it.first in used }.sumOf { it.second }

    /** A tap on the name ticks the device, the pencil changes its watts. */
    @Composable
    fun Device(label: String, checked: Boolean, onChange: (Boolean) -> Unit, onEdit: () -> Unit, onRemove: (() -> Unit)? = null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).toggleable(checked, role = Role.Checkbox, onValueChange = onChange).padding(vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked, onCheckedChange = null)
                Spacer(Modifier.width(10.dp))
                Text(label)
            }
            IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) {
                Icon(painterResource(R.drawable.ic_edit), "Змінити Вт", Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
            }
            if (onRemove != null) TextButton(onClick = onRemove) { Text("✕") }
        }
    }

    @Composable
    fun Listed(name: String, usual: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
        val now = watts(name, usual)
        Device("$name (" + (if (now == usual) "близько " else "") + "$now Вт)", checked, onChange,
            onEdit = { editing = Triple(name, now, false) })
    }

    editing?.let { (name, now, mine) ->
        var typed by remember(name, mine) { mutableStateOf(now.toString()) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(name) },
            text = {
                Column {
                    OutlinedTextField(typed, { typed = it.filter(Char::isDigit).take(4) }, singleLine = true,
                        label = { Text("Вт") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    if (!mine && name in changed) TextButton(onClick = { change(changed - name); editing = null }) {
                        Text("Повернути стандартне значення")
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = (typed.toIntOrNull() ?: 0) > 0, onClick = {
                    val value = typed.toInt()
                    if (mine) keep(own.map { if (it.first == name) name to value else it })
                    else if (value != now) change(changed + (name to value))
                    editing = null
                }) { Text("Зберегти") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Скасувати") } }
        )
    }

    Page(11) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!battery, { choose(false, volts) }, { Centred("Павербанк") }, Modifier.weight(1f))
            FilterChip(battery, { choose(true, volts) }, { Centred("Акумулятор") }, Modifier.weight(1f))
        }
        if (battery) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(12, 24, 48).forEach { v ->
                FilterChip(volts == v, { choose(battery, v) }, { Centred("$v В") }, Modifier.weight(1f))
            }
        }
        OutlinedTextField(if (battery) ampHours else capacity, { typed ->
            if (battery) ampHours = typed.filter { it.isDigit() || it == '.' || it == ',' }.take(6)
            else capacity = typed.filter(Char::isDigit).take(6)
            store.prefs.edit().putString("pb_capacity", capacity).putString("pb_amp_hours", ampHours).apply()
        }, Modifier.fillMaxWidth(),
            label = { Text("Ємність павербанка або акумулятора, " + if (battery) "А·год" else "мА·год") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = if (battery) KeyboardType.Decimal else KeyboardType.Number))
        if (battery) Text("Береться половина ємності (як для свинцевого), LiFePO4 прослужить довше. " +
            "Для приладів на 220 В потрібен інвертор достатньої потужності. Автомобільний акумулятор у кімнаті не використовуйте.",
            style = MaterialTheme.typography.bodySmall)
        AccentCard(spacing = 0.dp) {
            Text("Телефон можна зарядити від 0 до 100 % приблизно ${"%.1f".format(energy / 17)} раза",
                style = MaterialTheme.typography.titleMedium)
            Text("Для телефону з батареєю близько " + if (battery) "4,5 А·год" else "4500 мА·год", style = MaterialTheme.typography.bodySmall)
        }
        Text("Або живити пристрої:", style = MaterialTheme.typography.titleMedium)
        OutlinedButton(onClick = { tick(emptySet()); use(emptySet()) }, enabled = ticked.isNotEmpty() || used.isNotEmpty(),
            modifier = Modifier.fillMaxWidth()) { Text("Зняти всі прапорці") }
        AccentCard(spacing = 0.dp) {
            listed.forEach { (name, normal) ->
                Listed(name, normal, name in ticked) { tick(if (it) ticked + name else ticked - name) }
            }
            own.forEach { (name, watts) ->
                Device("$name ($watts Вт)", name in used, { use(if (it) used + name else used - name) },
                    onEdit = { editing = Triple(name, watts, true) },
                    onRemove = { keep(own.filter { it.first != name }); use(used - name) })
            }
            Text("Усього: $power Вт", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary)
        }
        AccentCard {
            Text("Свій пристрій:", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(newName, { newName = it.replace("\n", " ").replace("\t", " ").take(30) },
                    Modifier.weight(2f), label = { Text("Назва") }, singleLine = true)
                OutlinedTextField(newWatts, { newWatts = it.filter(Char::isDigit).take(4) }, Modifier.weight(1f),
                    label = { Text("Вт") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            }
            val name = newName.trim()
            Button(onClick = {
                keep(own + (name to newWatts.toInt()))
                use(used + name)
                newName = ""
                newWatts = ""
            }, modifier = Modifier.fillMaxWidth(),
                enabled = name.isNotEmpty() && (newWatts.toIntOrNull() ?: 0) > 0 && own.none { it.first == name }
            ) { Text("Додати пристрій") }
        }
        if (power > 0) AccentCard {
            Text("Разом вистачить приблизно на ${"%.1f".format(energy / power)} год",
                style = MaterialTheme.typography.titleMedium)
        }
        Text("Потужність свого пристрою дивіться на наклейці чи блоці живлення. Це оцінка: справжній час залежить від пристроїв і стану павербанка або акумулятора. Для роутера й терміналу потрібен кабель " +
            "із правильною напругою (інакше їх можна зіпсувати), для ноутбука павербанк із Power Delivery.",
            style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun FirstAidScreen() {
    val ctx = LocalContext.current
    Page(12) {
        Button(onClick = { open(ctx, Intent(Intent.ACTION_DIAL, Uri.parse("tel:103"))) }, modifier = Modifier.fillMaxWidth()) {
            Text("Викликати швидку: 103")
        }
        Text("Спершу переконайтеся, що вам самим нічого не загрожує.")
        Steps("Сильна кровотеча", listOf(
            "Викличте 103.",
            "Сильно тисніть на рану і не припиняйте до приїзду медиків.",
            "Якщо кров із руки чи ноги не зупиняється, накладіть турнікет якомога вище на кінцівку й затягніть, доки кровотеча не припиниться.",
            "Запишіть час накладання. Самі турнікет не знімайте."
        ))
        Steps("Опік", listOf(
            "Охолоджуйте прохолодною водою до 20 хвилин. Якщо людина сильно замерзла, не охолоджуйте.",
            "Не прикладайте лід, не мастіть олією, маззю чи гелем, не застосовуйте спирт.",
            "Не проколюйте пухирі. Якщо пухир лопнув, накладіть чисту пов'язку.",
            "При великому чи глибокому опіку викличте 103."
        ))
        Steps("Переохолодження", listOf(
            "Викличте 103.",
            "Перенесіть людину в тепло, зніміть мокрий одяг і вкрийте ковдрою.",
            "Якщо вона при тямі, дайте тепле безалкогольне пиття. Алкоголь не можна.",
            "Не залишайте її саму. Якщо тремтіння припинилося, а стан гіршає, це небезпечно."
        ))
        Steps("Отруєння чадним газом (головний біль, нудота, слабкість, запаморочення)", listOf(
            "Негайно вийдіть або винесіть людину на свіже повітря.",
            "Викличте 103, а газову службу за номером 104.",
            "Відчиніть вікна, розстебніть потерпілому комір і пояс."
        ))
        Steps("Людина непритомна", listOf(
            "Якщо дихає, покладіть набік і стежте до приїзду медиків.",
            "Якщо не дихає, натискайте посередині грудної клітки: глибина 5–6 см, 100–120 разів за хвилину."
        ))
        Text("За матеріалами МОЗ України (moz.gov.ua). Пам'ятка не замінює курс домедичної допомоги.",
            style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun OutageSafetyScreen() {
    Page(13) {
        Steps("Генератор", listOf(
            "Лише надворі, не ближче 6 м від вікон і дверей. У квартирі, на балконі, в підвалі не можна.",
            "Не під'єднуйте його до домашньої розетки.",
            "Не заправляйте гарячий або ввімкнений.",
            "Пальне зберігайте подалі від житла."
        ))
        Steps("Свічки та пальники", listOf(
            "Ставте на тверду рівну поверхню подалі від штор і паперу.",
            "Не залишайте без нагляду й гасіть перед сном.",
            "Газовим пальником користуйтеся надворі або в добре провітрюваній кімнаті.",
            "Бажано мати вогнегасник і датчик чадного газу."
        ))
        Steps("Їжа без світла", listOf(
            "Не відчиняйте холодильник без потреби: продукти безпечні близько 4 годин.",
            "Повна морозильна камера тримає холод до 48 годин, напівпорожня до 24.",
            "Їжу з незвичним запахом, кольором чи виглядом викиньте і не куштуйте."
        ))
        Steps("Техніка та зарядні станції", listOf(
            "Вимкніть чутливі прилади з розеток, щоб уберегти їх від стрибка напруги.",
            "Заряджайте пристроями виробника й тримайте станції подалі від тепла та вологи.",
            "Не використовуйте автомобільні акумулятори в кімнаті."
        ))
        Text("За порадами ДСНС та МОЗ України. У разі пожежі телефонуйте 101.", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun UpdateScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Boolean?>(null) }
    var release by remember { mutableStateOf(newRelease(ctx)) }
    fun look() {
        busy = true
        scope.launch {
            result = withContext(Dispatchers.IO) { checkRelease(ctx.applicationContext) }
            release = newRelease(ctx)
            busy = false
        }
    }
    LaunchedEffect(Unit) { look() }
    Page(14) {
        AccentCard {
            Text("Ваша збірка: XSvitlo ${ownBuild(ctx)}")
            when {
                busy -> CircularProgressIndicator()
                release != null -> {}
                result == false -> Text("Не вдалося перевірити. Спробуйте пізніше.", color = MaterialTheme.colorScheme.error)
                else -> Text("У вас остання версія.")
            }
        }
        if (!busy) release?.let { DownloadCard(it) }
        OutlinedButton(onClick = { look() }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Перевірити") }
        WhatsNewCard()
    }
}

@Composable
fun DownloadCard(release: Pair<Int, String>) {
    val ctx = LocalContext.current
    // A red frame so that a new version is not overlooked.
    AccentCard(Modifier.border(1.5.dp, Color(0xFFD6360F), RoundedCornerShape(18.dp)), spacing = 8.dp) {
        Text("Вийшла нова версія: XSvitlo ${release.first}", style = MaterialTheme.typography.titleMedium)
        Button(onClick = { open(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(release.second))) },
            modifier = Modifier.fillMaxWidth()) { Text("Завантажити") }
    }
}
