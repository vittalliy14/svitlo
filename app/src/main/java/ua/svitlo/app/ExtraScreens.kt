package ua.svitlo.app

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.LocalDate

private fun length(minutes: Int): String =
    if (minutes % 60 == 0) "${minutes / 60} год" else "${minutes / 60} год ${minutes % 60} хв"

@Composable
fun StatsScreen() {
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    val today = LocalDate.now(KYIV)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Години без світла за графіком. Застосунок накопичує їх із моменту встановлення цієї версії, " +
            "фактичних відключень він не бачить.", style = MaterialTheme.typography.bodySmall)
        if (store.groups.isEmpty()) Text("Додайте чергу на Головній сторінці")
        store.groups.forEach { group ->
            val history = store.history(group)
            fun within(days: Long) = history.filterKeys { it > today.minusDays(days) && it <= today }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(store.title(ctx, group), style = MaterialTheme.typography.titleMedium)
                    listOf(7L to "За тиждень", 30L to "За місяць").forEach { (days, label) ->
                        val part = within(days)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("$label (днів із даними: ${part.size})")
                            Text(length(part.values.sum()), style = MaterialTheme.typography.titleMedium)
                        }
                    }
                    (6L downTo 0L).map { today.minusDays(it) }.forEach { date ->
                        val minutes = history[date]
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(day(date), Modifier.width(48.dp), style = MaterialTheme.typography.labelMedium)
                            Box(Modifier.weight(1f).height(8.dp)) {
                                if (minutes != null && minutes > 0) Box(
                                    Modifier.fillMaxWidth(minutes / 1440f).fillMaxHeight()
                                        .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp))
                                )
                            }
                            Text(if (minutes == null) "—" else length(minutes), Modifier.width(96.dp).padding(start = 8.dp),
                                style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CallsScreen() {
    val ctx = LocalContext.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text("Екстрені виклики", style = MaterialTheme.typography.titleMedium)
        Text("Натисніть, щоб зателефонувати", style = MaterialTheme.typography.bodySmall)
        listOf(
            listOf("101" to "Рятувальники", "102" to "Поліція"),
            listOf("103" to "Швидка", "112" to "Єдиний номер")
        ).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { (number, name) ->
                    // Opens the dialler with the number; the call itself is made by the person.
                    Button(
                        onClick = { start(ctx, Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number"))) },
                        modifier = Modifier.weight(1f).height(32.dp), contentPadding = PaddingValues(horizontal = 6.dp)
                    ) { Text("$number · $name", style = MaterialTheme.typography.labelMedium, maxLines = 1) }
                }
            }
        }
    }
}

private val BAG = listOf(
    "Документи та їх копії", "Готівка та банківські картки", "Питна вода", "Їжа, що довго зберігається",
    "Ліки, які приймаєте щодня", "Аптечка", "Ліхтарик і батарейки", "Заряджений павербанк і кабелі",
    "Радіоприймач на батарейках", "Теплий одяг і зручне взуття", "Запасні ключі", "Засоби гігієни",
    "Свисток", "Папірець із телефонами рідних"
)

@Composable
fun BagScreen() {
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    var done by remember { mutableStateOf(store.prefs.getStringSet("bag", emptySet()).orEmpty().toSet()) }
    var own by remember { mutableStateOf(store.prefs.getString("bag_own", "").orEmpty().split("\n").filter { it.isNotEmpty() }) }
    var typed by remember { mutableStateOf("") }
    var checked by remember { mutableStateOf(store.prefs.getLong("bag_checked", 0)) }
    fun keep(items: List<String>) {
        own = items
        store.prefs.edit().putString("bag_own", items.joinToString("\n")).apply()
    }
    fun mark(day: Long) {
        checked = day
        store.prefs.edit().putLong("bag_checked", day).apply()
    }
    fun save(items: Set<String>) {
        done = items
        store.prefs.edit().putStringSet("bag", items).apply()
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        val packed = done.count { it in BAG + own }
        Text("Тривожна валіза: зібрано $packed з ${BAG.size + own.size}", style = MaterialTheme.typography.titleMedium)
        // An empty strip that fills with green as the boxes are ticked.
        Box(
            Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Box(Modifier.fillMaxWidth(packed / (BAG.size + own.size).toFloat()).fillMaxHeight().background(Color(0xFF2E9E4F)))
        }
        OutlinedButton(onClick = { save(emptySet()) }, enabled = packed > 0, modifier = Modifier.fillMaxWidth()) {
            Text("Зняти всі прапорці")
        }
        // Without its own gaps the list stays compact; a tap anywhere on a line ticks it.
        Column {
            (BAG + own).forEach { item ->
                Row(
                    Modifier.fillMaxWidth()
                        .toggleable(item in done, role = Role.Checkbox) { save(if (it) done + item else done - item) }
                        .padding(vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(item in done, onCheckedChange = null)
                    Spacer(Modifier.width(10.dp))
                    Text(item, Modifier.weight(1f))
                    if (item in own) TextButton(onClick = { keep(own - item); save(done - item) }) { Text("✕") }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(typed, { typed = it.replace("\n", " ").take(60) }, Modifier.weight(1f),
                label = { Text("Свій пункт") }, singleLine = true)
            Spacer(Modifier.width(8.dp))
            Button(onClick = { keep(own + typed.trim()); typed = "" },
                enabled = typed.isNotBlank() && typed.trim() !in BAG + own) { Text("Додати") }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(checked > 0, onCheckedChange = { mark(if (it) LocalDate.now(KYIV).toEpochDay() else 0) })
            Spacer(Modifier.width(8.dp))
            Text("Нагадувати раз на 3 місяці перевірити ліки й воду", Modifier.weight(1f))
        }
        if (checked > 0) {
            Text("Остання перевірка: ${fullDay(LocalDate.ofEpochDay(checked))}", style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = { mark(LocalDate.now(KYIV).toEpochDay()) }, modifier = Modifier.fillMaxWidth()) {
                Text("Перевірено сьогодні")
            }
        }
    }
}

private fun start(ctx: Context, intent: Intent): Boolean = runCatching { ctx.startActivity(intent) }.isSuccess

private fun appDetails(ctx: Context) =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))

/** How to keep the phone from stopping the app in the background. */
@Composable
fun BackgroundSetup() {
    val ctx = LocalContext.current
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Робота у фоні", style = MaterialTheme.typography.titleMedium)
            Text("Щоб нагадування й голос не запізнювалися:\n1. Увімкніть «Автозапуск» для XSvitlo.\n" +
                "2. У налаштуваннях застосунку в пункті про батарею (заряд) оберіть «Без обмежень».")
            OutlinedButton(onClick = {
                // The Xiaomi autostart list; other phones get the app's own settings page.
                val miui = Intent().setComponent(ComponentName("com.miui.securitycenter",
                    "com.miui.permcenter.autostart.AutoStartManagementActivity"))
                if (!start(ctx, miui)) start(ctx, appDetails(ctx))
            }, modifier = Modifier.fillMaxWidth()) { Text("Автозапуск") }
            OutlinedButton(onClick = { start(ctx, appDetails(ctx)) }, modifier = Modifier.fillMaxWidth()) {
                Text("Налаштування застосунку")
            }
        }
    }
}
