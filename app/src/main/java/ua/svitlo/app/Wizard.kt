package ua.svitlo.app

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** True on a phone where the app has not been set up yet. */
fun wizardNeeded(store: Store): Boolean =
    !store.prefs.getBoolean("wizard_done", false) && store.sources.all { store.groupsOf(it).isEmpty() }

private const val STEPS = 4

/** The first start, step by step: region, queue, permissions, work in the background. */
@Composable
fun Wizard(onDone: () -> Unit) {
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    var step by rememberSaveable { mutableIntStateOf(0) }
    fun finish() {
        store.prefs.edit().putBoolean("wizard_done", true).apply()
        onDone()
    }
    BackHandler { if (step > 0) step-- else finish() }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Крок ${step + 1} з $STEPS", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        LinearProgressIndicator(progress = { (step + 1f) / STEPS }, modifier = Modifier.fillMaxWidth())
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (step) {
                0 -> RegionStep(store)
                1 -> QueueStep(store)
                2 -> PermissionStep()
                else -> {
                    Text("Щоб усе працювало вчасно", style = MaterialTheme.typography.headlineSmall)
                    BackgroundSetup()
                    Text("Віджет додається так: затримайте палець на головному екрані телефону, оберіть «Віджети», " +
                        "знайдіть XSvitlo.")
                }
            }
        }
        Button(onClick = { if (step < STEPS - 1) step++ else finish() }, modifier = Modifier.fillMaxWidth()) {
            Text(if (step < STEPS - 1) "Далі" else "Готово")
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = { step-- }, enabled = step > 0) { Text("Назад") }
            TextButton(onClick = { finish() }) { Text("Пропустити") }
        }
    }
}

@Composable
private fun RegionStep(store: Store) {
    val names = stringArrayResource(R.array.region_names)
    var region by remember { mutableStateOf(store.region) }
    var open by remember { mutableStateOf(false) }
    Text("Ваша область", style = MaterialTheme.typography.headlineSmall)
    Box {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text(names[REGIONS.indexOf(region)] + " ▾")
        }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            REGIONS.forEachIndexed { i, id ->
                DropdownMenuItem(text = { Text(names[i]) }, onClick = { store.region = id; region = id; open = false })
            }
        }
    }
}

@Composable
private fun QueueStep(store: Store) {
    val ctx = LocalContext.current
    var cek by remember { mutableStateOf(store.cek) }
    var chosen by remember(cek) { mutableStateOf(store.groups) }
    var queues by remember(cek) { mutableStateOf<List<String>?>(null) }
    LaunchedEffect(cek) {
        queues = withContext(Dispatchers.IO) {
            store.refresh()
            // Without internet the numbers of Dnipropetrovsk region are known anyway.
            store.load()?.groups() ?: when {
                store.region != "dnipro" -> emptyList()
                cek -> (1..6).flatMap { listOf("$it.1", "$it.2") }
                else -> (1..18).map { "$it.1" }
            }
        }
    }
    Text("Ваші черги", style = MaterialTheme.typography.headlineSmall)
    Text("Відмітьте одну або кілька. Номер черги є в рахунку за світло або на сайті вашої енергокомпанії.")
    if (store.region == "dnipro") Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(false to "ДТЕК", true to "ЦЕК").forEach { (value, label) ->
            FilterChip(cek == value, { store.cek = value; cek = value }, { Text(label) }, Modifier.weight(1f))
        }
    }
    val list = queues
    if (list == null) LinearProgressIndicator(Modifier.fillMaxWidth())
    else if (list.isEmpty()) Text("Не вдалося завантажити черги. Перевірте інтернет або додайте чергу пізніше на Головній.")
    else list.forEach { group ->
        val on = group in chosen
        Row(
            Modifier.fillMaxWidth().toggleable(value = on, onValueChange = { tick ->
                chosen = if (tick) chosen + group else chosen - group
                store.groups = chosen
            }).heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(on, onCheckedChange = null)
            Spacer(Modifier.width(12.dp))
            Text(ctx.getString(R.string.group, group))
        }
    }
}

@Composable
private fun PermissionStep() {
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}
    Text("Дозволи", style = MaterialTheme.typography.headlineSmall)
    Text("Сповіщення потрібні для нагадувань про відключення.")
    if (Build.VERSION.SDK_INT >= 33) Button(
        onClick = { ask.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS)) }, modifier = Modifier.fillMaxWidth()
    ) { Text("Дозволити сповіщення") }
    Text("Місцезнаходження потрібне лише для повідомлень «Я потребую допомоги» та «Я в безпеці».")
    OutlinedButton(
        onClick = {
            ask.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        },
        modifier = Modifier.fillMaxWidth()
    ) { Text("Дозволити місцезнаходження") }
}
