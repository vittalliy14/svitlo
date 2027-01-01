package ua.svitlo.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZonedDateTime

class MainActivity : ComponentActivity() {
    private var version by mutableIntStateOf(0)
    private var failed by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        RefreshWorker.schedule(this)
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                Surface(Modifier.fillMaxSize()) { Screen() }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        lifecycleScope.launch {
            failed = !withContext(Dispatchers.IO) { Store(applicationContext).refresh() }
            version++
            tick(applicationContext)
        }
    }

    @Composable
    private fun Screen() {
        var tab by rememberSaveable { mutableIntStateOf(0) }
        val drawer = rememberDrawerState(DrawerValue.Closed)
        val scope = rememberCoroutineScope()
        BackHandler(enabled = drawer.isOpen) { scope.launch { drawer.close() } }
        ModalNavigationDrawer(drawerState = drawer, drawerContent = {
            ModalDrawerSheet {
                Text(stringResource(R.string.app_name), Modifier.padding(24.dp), style = MaterialTheme.typography.titleLarge)
                listOf(R.string.home to R.drawable.ic_home, R.string.info to R.drawable.ic_info).forEachIndexed { i, (label, icon) ->
                    NavigationDrawerItem(
                        label = { Text(stringResource(label)) },
                        icon = { Icon(painterResource(icon), null) },
                        selected = tab == i,
                        onClick = { tab = i; scope.launch { drawer.close() } },
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }
            }
        }) {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { scope.launch { drawer.open() } }) {
                        Icon(painterResource(R.drawable.ic_menu), stringResource(R.string.menu))
                    }
                    Text(stringResource(if (tab == 0) R.string.home else R.string.info),
                        style = MaterialTheme.typography.titleLarge)
                }
                if (tab == 0) Home() else Info()
            }
        }
    }

    @Composable
    private fun Home() {
        var minute by remember { mutableIntStateOf(0) }
        LaunchedEffect(Unit) { while (true) { delay(60_000); minute++ } }
        val store = remember { Store(this) }
        val s = remember(version) { store.load() }
        var groups by remember { mutableStateOf(store.groups) }
        var notify by remember { mutableStateOf(store.notify) }
        var open by remember { mutableStateOf(false) }
        val now = remember(version, minute, groups) { ZonedDateTime.now(KYIV) }

        fun save(list: List<String>) {
            groups = list
            store.groups = list
            lifecycleScope.launch { tick(applicationContext) }
        }

        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (failed || s == null || store.stale) Text(stringResource(R.string.stale), color = MaterialTheme.colorScheme.error)
            if (s?.emergency == true) Text(stringResource(R.string.emergency), color = MaterialTheme.colorScheme.error)
            s?.notice?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            if (groups.isEmpty()) Text(stringResource(R.string.no_groups), style = MaterialTheme.typography.titleMedium)

            groups.forEach { group ->
                key(group) { GroupCard(s, group, now, onRemove = { save(groups - group) }) }
            }

            Box {
                Button(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.add_group))
                }
                DropdownMenu(open, onDismissRequest = { open = false }) {
                    (s?.groups() ?: (1..18).map { "$it.1" }).forEach { g ->
                        DropdownMenuItem(
                            text = { Text((if (g in groups) "✓ " else "") + getString(R.string.group, g)) },
                            onClick = { save(if (g in groups) groups - g else groups + g); open = false }
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(notify, onCheckedChange = { notify = it; store.notify = it })
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.remind))
            }
            OutlinedButton(onClick = { refresh() }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.refresh))
            }
            if (s != null) Text(stringResource(R.string.source_time, stamp(s.sourceUpdated)), style = MaterialTheme.typography.bodySmall)
        }
    }

    @Composable
    private fun GroupCard(s: Schedule?, group: String, now: ZonedDateTime, onRemove: () -> Unit) {
        var expanded by rememberSaveable { mutableStateOf(false) }
        val st = status(this, s, group, now)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.group, group), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = onRemove) { Text(stringResource(R.string.remove)) }
                }
                Text(st.title, color = Color(color(st.power)), style = MaterialTheme.typography.headlineSmall)
                if (st.next.isNotEmpty()) Text(st.next)
                if (s != null) {
                    val today = now.toLocalDate()
                    Image(bar(s.slots(group, today), now.hour * 2 + now.minute / 30).asImageBitmap(), null,
                        Modifier.fillMaxWidth().height(28.dp), contentScale = ContentScale.FillBounds)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        listOf("00", "06", "12", "18", "24").forEach { Text(it, style = MaterialTheme.typography.labelSmall) }
                    }
                    TextButton(onClick = { expanded = !expanded }) {
                        Text(stringResource(if (expanded) R.string.hide else R.string.details))
                    }
                    if (expanded) {
                        Day(R.string.today, s, group, today)
                        Day(R.string.tomorrow, s, group, today.plusDays(1))
                    }
                }
            }
        }
    }

    @Composable
    private fun Day(title: Int, s: Schedule, group: String, date: LocalDate) {
        val slots = s.slots(group, date)
        Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
        if (slots.all { it == Power.UNKNOWN }) {
            Text(stringResource(R.string.unknown))
            return
        }
        var start = 0
        for (i in 1..48) {
            if (i == 48 || slots[i] != slots[start]) {
                val label = stringResource(when (slots[start]) {
                    Power.ON -> R.string.on; Power.OFF -> R.string.off
                    Power.MAYBE -> R.string.maybe; Power.UNKNOWN -> R.string.unknown
                })
                fun t(n: Int) = "%02d:%02d".format(n / 2, n % 2 * 30)
                Text("${t(start)}–${t(i)}  $label", color = Color(color(slots[start])))
                start = i
            }
        }
    }

    @Composable
    private fun Info() {
        val versionName = remember { packageManager.getPackageInfo(packageName, 0).versionName ?: "" }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.version, versionName))
                    Text(stringResource(R.string.developer, "Vitaliy Onyshchenko"))
                }
            }
            Text(stringResource(R.string.about))
        }
    }
}
