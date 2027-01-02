package ua.svitlo.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.compose.ui.geometry.CornerRadius
import android.graphics.Paint
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZonedDateTime

/** The page a shortcut of the app's icon opens, or null for an ordinary start. */
private fun shortcutPage(action: String?): Int? = when (action) {
    "ua.svitlo.app.SOS" -> 9
    "ua.svitlo.app.CALLS" -> 8
    "ua.svitlo.app.NEWS" -> 16
    else -> null
}

class MainActivity : ComponentActivity() {
    private var version by mutableIntStateOf(0)
    private var failed by mutableStateOf(false)
    /** The spinner of the swipe down on Home. */
    private var refreshing by mutableStateOf(false)
    /** A newer version to offer, and the one the person has already put off. */
    private var offer by mutableStateOf<Pair<Int, String>?>(null)
    private var putOff = 0

    /** The first start's step by step setup is on the screen. */
    private var wizard by mutableStateOf(false)

    /** Larger letters are applied to the whole app before it draws anything. */
    override fun attachBaseContext(base: Context) {
        val large = base.getSharedPreferences("svitlo", Context.MODE_PRIVATE).getBoolean("large_text", false)
        super.attachBaseContext(if (!large) base else base.createConfigurationContext(
            Configuration(base.resources.configuration).apply { fontScale *= 1.2f }
        ))
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("wizard", wizard)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        RefreshWorker.schedule(this)
        // A shortcut of the icon goes straight to its page: help must not wait for any setup.
        val shortcut = shortcutPage(intent?.action)
        wizard = savedInstanceState?.getBoolean("wizard") ?: (shortcut == null && wizardNeeded(Store(this)))
        // The setup asks for permissions in its own step.
        if (Build.VERSION.SDK_INT >= 33 && !wizard) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                Surface(Modifier.fillMaxSize()) {
                    if (wizard) Wizard(onDone = { wizard = false; refresh() }) else Screen(shortcut ?: 0)
                }
                offer?.let { (number, url) ->
                    val later = { putOff = number; offer = null }
                    AlertDialog(
                        onDismissRequest = later,
                        title = { Text("Доступне оновлення") },
                        text = { Text("Вийшла нова версія XSvitlo $number.") },
                        confirmButton = {
                            TextButton(onClick = {
                                later()
                                runCatching { startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))) }
                            }) { Text("Завантажити") }
                        },
                        dismissButton = { TextButton(onClick = later) { Text("Пізніше") } }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
        // Every opening of the app asks GitHub for a newer version; without internet the last answer stands.
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { checkRelease(applicationContext) }
            offer = newRelease(applicationContext)?.takeIf { it.first != putOff }
            version++
        }
    }

    private fun refresh() {
        lifecycleScope.launch {
            failed = !withContext(Dispatchers.IO) { Store(applicationContext).refresh() }
            version++
            refreshing = false
            tick(applicationContext)
            withContext(Dispatchers.IO) { backgroundChecks(applicationContext) }
            version++
        }
    }

    @Composable
    private fun Screen(first: Int) {
        var tab by rememberSaveable { mutableIntStateOf(first) }
        // The pages opened before this one, the newest last; Back walks through them.
        var history by rememberSaveable { mutableStateOf(intArrayOf()) }
        fun go(page: Int) {
            if (page == tab) return
            history = (history + tab).takeLast(30).toIntArray()
            tab = page
        }
        val drawer = rememberDrawerState(DrawerValue.Closed)
        val scope = rememberCoroutineScope()
        BackHandler(enabled = drawer.isOpen) { scope.launch { drawer.close() } }
        // Stands above the pages' own handlers, so a page goes back inside itself first.
        BackHandler(enabled = !drawer.isOpen && history.isNotEmpty()) {
            tab = history.last()
            history = history.copyOf(history.size - 1)
        }
        ModalNavigationDrawer(drawerState = drawer, gesturesEnabled = tab != 3 || drawer.isOpen, drawerContent = {
            ModalDrawerSheet {
              // The list is longer than a screen.
              Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(Modifier.padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
                    // The same picture as the app icon on the phone's screen.
                    Icon(painterResource(R.drawable.ic_bolt), null, Modifier.size(32.dp), tint = Color.Unspecified)
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge)
                }
                // Screen number, title, icon.
                listOf(
                    Triple(0, R.string.home, R.drawable.ic_home),
                    Triple(16, R.string.news, R.drawable.ic_news),
                    Triple(13, R.string.outage_safety_menu, R.drawable.ic_shield),
                    Triple(2, R.string.weather, R.drawable.ic_weather),
                    Triple(3, R.string.alarm_map, R.drawable.ic_map),
                    Triple(4, R.string.threats, R.drawable.ic_threats),
                    Triple(7, R.string.bag, R.drawable.ic_bag),
                    Triple(9, R.string.safe, R.drawable.ic_safe),
                    Triple(8, R.string.calls, R.drawable.ic_phone),
                    Triple(12, R.string.first_aid, R.drawable.ic_aid),
                    Triple(15, R.string.psych, R.drawable.ic_mind),
                    Triple(5, R.string.settings, R.drawable.ic_settings),
                    Triple(6, R.string.stats, R.drawable.ic_stats),
                    Triple(11, R.string.powerbank_menu, R.drawable.ic_battery),
                    Triple(14, R.string.updates, R.drawable.ic_update),
                    Triple(1, R.string.info, R.drawable.ic_info)
                ).forEach { (i, label, icon) ->
                    NavigationDrawerItem(
                        label = { Text(stringResource(label)) },
                        icon = { Icon(painterResource(icon), null, tint = pageColor(i)) },
                        selected = tab == i,
                        onClick = { go(i); scope.launch { drawer.close() } },
                        // Lines stand closer than usual.
                        modifier = Modifier.padding(horizontal = 12.dp).height(44.dp)
                    )
                }
              }
            }
        }) {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { scope.launch { drawer.open() } }) {
                        Icon(painterResource(R.drawable.ic_menu), stringResource(R.string.menu))
                    }
                    Text(stringResource(when (tab) { 0 -> R.string.home; 2 -> R.string.weather; 3 -> R.string.alarm_map; 4 -> R.string.threats; 5 -> R.string.settings; 6 -> R.string.stats; 7 -> R.string.bag; 8 -> R.string.calls; 9 -> R.string.safe; 11 -> R.string.powerbank; 12 -> R.string.first_aid; 13 -> R.string.outage_safety; 14 -> R.string.updates; 15 -> R.string.psych; 16 -> R.string.news; else -> R.string.info }),
                        // A long name goes on two lines in smaller letters.
                        style = if (tab == 11) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    // Quick links: from Home to the alert map, from the other pages back Home.
                    TextButton(onClick = { go(if (tab == 0) 3 else 0) }) {
                        Text(stringResource(if (tab == 0) R.string.alarm_map else R.string.home),
                            style = MaterialTheme.typography.titleMedium)
                    }
                }
                PageTheme(tab) { when (tab) {
                    0 -> Home(onInfo = { go(1) }, onNews = { go(16) })
                    2 -> WeatherScreen(Store(this@MainActivity).region)
                    3 -> AlarmsScreen(onThreats = { go(4) })
                    4 -> ThreatsScreen()
                    5 -> Settings()
                    6 -> StatsScreen()
                    7 -> BagScreen()
                    8 -> CallsScreen()
                    9 -> SafeScreen()
                    11 -> PowerbankScreen()
                    12 -> FirstAidScreen()
                    13 -> OutageSafetyScreen()
                    14 -> UpdateScreen()
                    15 -> PsychScreen()
                    16 -> NewsScreen()
                    else -> Info()
                } }
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun Home(onInfo: () -> Unit, onNews: () -> Unit) {
        var minute by remember { mutableIntStateOf(0) }
        // While the app is open, it also redraws the widget every minute.
        LaunchedEffect(Unit) { while (true) { delay(60_000); minute++; tick(applicationContext) } }
        val store = remember { Store(this) }
        var region by remember { mutableStateOf(store.region) }
        var regionOpen by remember { mutableStateOf(false) }
        var cek by remember { mutableStateOf(store.cek) }
        val s = remember(version, region, cek) { store.load() }
        var groups by remember { mutableStateOf(store.groups) }
        var open by remember { mutableStateOf(false) }
        val now = remember(version, minute, groups, region, cek) { ZonedDateTime.now(KYIV) }

        fun save(list: List<String>) {
            groups = list
            store.groups = list
            lifecycleScope.launch { tick(applicationContext) }
        }

        // The page opens at the queues; a swipe down shows what is above them, and a swipe up what is below.
        val scroll = rememberScrollState()
        var screenTop by remember { mutableStateOf<Float?>(null) }
        var queuesTop by remember { mutableStateOf<Float?>(null) }
        LaunchedEffect(Unit) {
            if (store.groups.isEmpty()) return@LaunchedEffect
            // Waits until the page is measured and long enough.
            val target = snapshotFlow {
                val top = screenTop
                val queues = queuesTop
                if (top == null || queues == null || scroll.maxValue == Int.MAX_VALUE) null
                else (queues - top).toInt().takeIf { it <= scroll.maxValue }
            }.filterNotNull().first()
            scroll.scrollTo(target)
        }

        // Swiping down from the top loads the schedule again.
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = { refreshing = true; refresh() },
            modifier = Modifier.fillMaxSize()
        ) {
            BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned { screenTop = it.positionInRoot().y }) {
            val screen = maxHeight
            Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // A tap on the banner switches the torch on and off.
                val torch = rememberTorch()
                Hero(0, if (torch == null) Modifier else Modifier.clip(RoundedCornerShape(22.dp))
                    .clickable(onClickLabel = "Ліхтарик", onClick = torch.toggle))
                val names = resources.getStringArray(R.array.region_names)
                val collator = remember { java.text.Collator.getInstance(java.util.Locale("uk", "UA")) }
                Box {
                    OutlinedButton(onClick = { regionOpen = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.region, names[REGIONS.indexOf(region)]) + "  ▾")
                    }
                    DropdownMenu(regionOpen, onDismissRequest = { regionOpen = false }) {
                        REGIONS.indices.sortedWith { a, b -> collator.compare(names[a], names[b]) }.forEach { i ->
                            DropdownMenuItem(
                                text = { Text((if (REGIONS[i] == region) "✓ " else "") + names[i]) },
                                onClick = {
                                    regionOpen = false
                                    store.region = REGIONS[i]
                                    region = REGIONS[i]
                                    groups = store.groups
                                    refresh()
                                }
                            )
                        }
                    }
                }
                if (region == "dnipro") Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(false to R.string.dtek, true to R.string.cek).forEach { (value, label) ->
                        FilterChip(
                            selected = cek == value,
                            onClick = {
                                if (cek != value) {
                                    store.cek = value
                                    cek = value
                                    groups = store.groups
                                    refresh()
                                }
                            },
                            label = { Text(stringResource(label), Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                remember(version) { newRelease(this@MainActivity) }?.let { DownloadCard(it) }
            remember(version, groups, region, cek) { frostAhead(this@MainActivity, store) }?.let {
                Text("❄ Очікується ${degrees(it)} і відключення: зарядіть павербанк, підготуйте теплі речі.",
                    color = MaterialTheme.colorScheme.primary)
            }
            // The queues and all below them are together at least a screen high, so that the page can
            // always be scrolled to the first queue; spare room stays at the very bottom.
            Column(
                (if (groups.isEmpty()) Modifier else Modifier.heightIn(min = screen))
                    .onGloballyPositioned { queuesTop = it.positionInRoot().y },
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
            if (failed || s == null || store.stale) Text(stringResource(R.string.stale), color = MaterialTheme.colorScheme.error)
                // Looks the same as on the widget: a sign, bright red, bold, in the middle.
                val emergencyText = stringResource(R.string.emergency)
                val warnings = remember(version, s, region, cek) {
                    store.warnings(store.source, emergencyText)
                        .ifEmpty { if (store.source == "cek") store.borrowedWarnings(emergencyText) else emptyList() }
                }
                warnings.forEach {
                    Text("⚠ $it", Modifier.fillMaxWidth(), color = Color(0xFFE53935), fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall)
                }
                if (groups.isEmpty()) Text(stringResource(R.string.no_groups), style = MaterialTheme.typography.titleMedium)

                MyStationCard(store, s, groups, now, always = store.source == "cek")
                groups.forEach { group ->
                    key(region, cek, group) { GroupCard(s, group, now, onRemove = { save(groups - group) }) }
                }
                key(region) { LatestNewsCard(region, onNews) }

                Box {
                    Button(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.add_group))
                    }
                    DropdownMenu(open, onDismissRequest = { open = false }) {
                        (s?.groups() ?: when {
                            region != "dnipro" -> emptyList()
                            cek -> (1..6).flatMap { listOf("$it.1", "$it.2") }
                            else -> (1..18).map { "$it.1" }
                        }).forEach { g ->
                            DropdownMenuItem(
                                text = { Text((if (g in groups) "✓ " else "") + getString(R.string.group, g)) },
                                onClick = { save(if (g in groups) groups - g else groups + g); open = false }
                            )
                        }
                    }
                }
                if (s != null && groups.isNotEmpty()) OutlinedButton(onClick = {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, shareText(this@MainActivity, store, s, groups, now.toLocalDate()))
                    startActivity(Intent.createChooser(send, "Поділитися графіком"))
                }, modifier = Modifier.fillMaxWidth()) { Text("Поділитися графіком на сьогодні") }
                if (s != null) {
                    val updated = s.sourceUpdated.atZone(KYIV)
                    Text(stringResource(R.string.source_time, fullDay(updated.toLocalDate()) + " " + hhmm(updated)),
                        Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                }
                // A small link to the Info page.
                Text(stringResource(R.string.developer_link),
                    Modifier.align(Alignment.CenterHorizontally).clickable(onClick = onInfo).padding(horizontal = 16.dp, vertical = 6.dp),
                    color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
            }
            }
            }
        }
    }

    @Composable
    private fun Settings() {
        val store = remember { Store(this) }
        var notify by remember { mutableStateOf(store.notify) }
        var voice by remember { mutableStateOf(store.voice) }
        var voiceOn by remember { mutableStateOf(store.voiceOn) }
        var voiceFailed by remember { mutableStateOf(false) }
        var remindMinutes by remember { mutableIntStateOf(store.remindMinutes) }
        var changes by remember { mutableStateOf(store.notifyChanges) }
        var quiet by remember { mutableStateOf(store.quiet) }
        var emergency by remember { mutableStateOf(store.notifyEmergency) }
        val largeText = remember { store.prefs.getBoolean("large_text", false) }
        var frost by remember { mutableStateOf(store.frost) }

        // Turning a voice message on plays the phrase, so the voice and volume are checked at once.
        fun test(phrase: String) {
            lifecycleScope.launch { voiceFailed = !speak(applicationContext, phrase) }
        }

        @Composable
        fun Option(label: Int, checked: Boolean, extra: @Composable () -> Unit = {}, onChange: (Boolean) -> Unit) {
            AccentCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked, onCheckedChange = onChange)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(label), Modifier.weight(1f))
                }
                extra()
            }
        }

        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Hero(5)
            BackgroundSetup()
            Option(R.string.remind, notify, extra = {
                if (notify) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15, 30, 60).forEach { m ->
                        FilterChip(selected = remindMinutes == m, onClick = {
                            remindMinutes = m
                            store.remindMinutes = m
                            lifecycleScope.launch { tick(applicationContext) }
                        }, label = { Text("за $m хв") })
                    }
                }
            }) {
                notify = it
                store.notify = it
                lifecycleScope.launch { tick(applicationContext) }
            }
            Option(R.string.notify_changes, changes) { changes = it; store.notifyChanges = it }
            Option(R.string.notify_emergency, emergency) { emergency = it; store.notifyEmergency = it }
            Option(R.string.quiet_hours, quiet, extra = { if (quiet) QuietHoursPickers() }) { quiet = it; store.quiet = it }
            Option(R.string.frost, frost) { frost = it; store.frost = it }
            Option(R.string.voice, voice) {
                voice = it
                store.voice = it
                voiceFailed = false
                if (it) test(PHRASE_OFF)
            }
            Option(R.string.voice_on, voiceOn) {
                voiceOn = it
                store.voiceOn = it
                voiceFailed = false
                if (it) test(PHRASE_ON)
            }
            if (voiceFailed) Text(stringResource(R.string.voice_failed), color = MaterialTheme.colorScheme.error)
            WidgetQueuesCard()
            Option(R.string.large_text, largeText) {
                // Saved at once: the screen is built again straight after.
                store.prefs.edit().putBoolean("large_text", it).commit()
                recreate()
            }
            OutlinedButton(onClick = { wizard = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Помічник налаштування")
            }
        }
    }

    @Composable
    private fun GroupCard(s: Schedule?, group: String, now: ZonedDateTime, onRemove: () -> Unit) {
        var expanded by rememberSaveable { mutableStateOf(false) }
        var todayOpen by rememberSaveable { mutableStateOf(false) }
        val st = status(this, s, group, now)
        // The strip shows at a glance whether there is light now.
        AccentCard(accent = Color(color(st.power)), spacing = 2.dp, padding = 8.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val own = remember { Store(this@MainActivity) }
                    var title by remember { mutableStateOf(own.title(this@MainActivity, group)) }
                    var editing by remember { mutableStateOf(false) }
                    Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = { editing = true }, modifier = Modifier.size(24.dp)) {
                        Icon(painterResource(R.drawable.ic_edit), "Назвати", tint = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.width(8.dp))
                    if (editing) {
                        var typed by remember { mutableStateOf(own.name(group)) }
                        AlertDialog(
                            onDismissRequest = { editing = false },
                            title = { Text(stringResource(R.string.group, group)) },
                            text = {
                                OutlinedTextField(typed, { typed = it.take(14) }, singleLine = true,
                                    label = { Text("Назва: Дім, Робота…") })
                            },
                            confirmButton = {
                                TextButton(onClick = {
                                    own.setName(group, typed)
                                    title = own.title(this@MainActivity, group)
                                    editing = false
                                    lifecycleScope.launch { tick(applicationContext) }
                                }) { Text("Зберегти") }
                            },
                            dismissButton = { TextButton(onClick = { editing = false }) { Text("Скасувати") } }
                        )
                    }
                    IconButton(onClick = onRemove, modifier = Modifier.size(24.dp)) {
                        Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.remove), tint = MaterialTheme.colorScheme.primary)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val icon = when (st.power) {
                        Power.ON -> R.drawable.ic_light_on
                        Power.OFF -> R.drawable.ic_light_off
                        else -> null
                    }
                    if (icon != null) {
                        Icon(painterResource(icon), null, Modifier.size(28.dp), tint = Color.Unspecified)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(st.title, color = Color(color(st.power)),
                        style = MaterialTheme.typography.headlineSmall.copy(lineHeight = 26.sp))
                }
                if (st.next.isNotEmpty()) Text(st.next, style = MaterialTheme.typography.bodyMedium)
                if (s != null) {
                    val today = now.toLocalDate()
                    val slots = s.slots(group, today)
                    if (slots.any { it != Power.UNKNOWN }) Timeline(slots, now, s.emergency)
                    Text(stringResource(R.string.today), style = MaterialTheme.typography.titleSmall)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(onClick = { todayOpen = !todayOpen }, modifier = Modifier.height(36.dp), contentPadding = PaddingValues(horizontal = 4.dp)) {
                            Text(stringResource(if (todayOpen) R.string.hide else R.string.details))
                        }
                        TextButton(onClick = { expanded = !expanded }, modifier = Modifier.height(36.dp), contentPadding = PaddingValues(horizontal = 4.dp)) {
                            Text(stringResource(if (expanded) R.string.hide_tomorrow else R.string.show_tomorrow))
                        }
                    }
                    if (todayOpen) Day(s, group, today)
                    if (expanded) {
                        Text(stringResource(R.string.tomorrow) + " " + fullDay(today.plusDays(1)), style = MaterialTheme.typography.labelMedium)
                        val tomorrow = s.slots(group, today.plusDays(1))
                        if (tomorrow.any { it != Power.UNKNOWN }) Timeline(tomorrow, null, false)
                        Day(s, group, today.plusDays(1))
                    }
                }
        }
    }

    /** Day bar with the exact time written under every switch; [now] adds the current-time marker. */
    @Composable
    private fun Timeline(slots: List<Power>, now: ZonedDateTime?, emergency: Boolean) {
        val textColor = MaterialTheme.colorScheme.onSurface.toArgb()
        val nowText = now?.let { getString(R.string.now, hhmm(it)) }
        val emergencyText = if (emergency) "⚠ " + getString(R.string.emergency_short) else null
        Canvas(Modifier.fillMaxWidth().height(67.dp)) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = textColor; textSize = 13.sp.toPx() }
            val native = drawContext.canvas.nativeCanvas
            val step = size.width / slots.size
            val top = 22.dp.toPx()
            val barHeight = 25.dp.toPx()
            val bottom = top + barHeight
            fun left(x: Float, w: Float) = (x - w / 2).coerceIn(0f, (size.width - w).coerceAtLeast(0f))

            slots.forEachIndexed { i, p ->
                drawRect(Color(color(p)), Offset(i * step, top), Size(step + 1f, barHeight))
            }

            // All switch times stay on one line: neighbours are pushed apart, and the font shrinks if needed.
            val switches = listOf(0) + (1 until slots.size).filter { slots[it] != slots[it - 1] } + slots.size
            val labels = switches.map { slotTime(it) }
            val gap = 4.dp.toPx()
            val small = Paint(paint).apply { textSize = 12.sp.toPx() }
            val total = labels.sumOf { small.measureText(it).toDouble() }.toFloat() + gap * (labels.size - 1)
            if (total > size.width) small.textSize *= size.width / total
            val widths = labels.map { small.measureText(it) }
            val starts = FloatArray(labels.size) { left(switches[it] * step, widths[it]) }
            for (n in 1 until starts.size) starts[n] = maxOf(starts[n], starts[n - 1] + widths[n - 1] + gap)
            var limit = size.width
            for (n in starts.indices.reversed()) {
                starts[n] = minOf(starts[n], limit - widths[n])
                limit = starts[n] - gap
            }
            labels.forEachIndexed { n, label ->
                native.drawText(label, starts[n], bottom + 16.dp.toPx(), small)
            }

            if (now != null && nowText != null) {
                val x = (now.hour * 60 + now.minute) / 1440f * size.width
                drawLine(Color(0xFF2962FF), Offset(x, top - 4.dp.toPx()), Offset(x, bottom + 2.dp.toPx()), 3.dp.toPx())
                native.drawText(nowText, left(x, paint.measureText(nowText)), 14.dp.toPx(), paint)
            }
            if (emergencyText != null) {
                val white = Paint(paint).apply { color = android.graphics.Color.WHITE; isFakeBoldText = true }
                val w = white.measureText(emergencyText) + 16.dp.toPx()
                val x = (size.width - w) / 2
                drawRoundRect(Color(0xE6000000), Offset(x, top + 4.dp.toPx()), Size(w, barHeight - 8.dp.toPx()),
                    CornerRadius(8.dp.toPx()))
                native.drawText(emergencyText, x + 8.dp.toPx(), top + barHeight / 2 + white.textSize / 3, white)
            }
        }
    }

    @Composable
    private fun Day(s: Schedule, group: String, date: LocalDate) {
        val slots = s.slots(group, date)
        if (slots.all { it == Power.UNKNOWN }) {
            Text(stringResource(R.string.unknown))
            return
        }
        val list = periods(slots)
        if (list.isEmpty()) Text(stringResource(R.string.no_outages), color = Color(color(Power.ON)))
        if (list.isEmpty()) return
        val total = list.filter { it.power == Power.OFF }.sumOf { (it.to - it.from) * 30 }
        if (total > 0) Text(stringResource(R.string.total_off, duration(total)), style = MaterialTheme.typography.bodyMedium)
        list.forEach {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("●  ", color = Color(color(it.power)))
                Text("${slotTime(it.from)} – ${slotTime(it.to)}", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.weight(1f))
                val length = duration((it.to - it.from) * 30)
                Text(if (it.power == Power.MAYBE) stringResource(R.string.maybe_short, length) else length,
                    style = MaterialTheme.typography.bodyMedium)
            }
        }
    }

    private fun duration(minutes: Int): String = listOfNotNull(
        if (minutes >= 60) getString(R.string.hours, minutes / 60) else null,
        if (minutes % 60 > 0) getString(R.string.minutes, minutes % 60) else null
    ).joinToString(" ")

    @Composable
    private fun Info() {
        val versionName = remember { packageManager.getPackageInfo(packageName, 0).versionName ?: "" }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Hero(1)
            AccentCard {
                Text("Дата розробки: 01.01.2027")
                Text(stringResource(R.string.version, versionName))
                Text(stringResource(R.string.developer, "Віталій ОНИЩЕНКО"))
            }
            Button(onClick = {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, "⚡XSvitlo: графіки відключень світла. Встановити застосунок: $APP_LINK")
                startActivity(Intent.createChooser(send, "Поділитися застосунком"))
            }, modifier = Modifier.fillMaxWidth()) { Text("Поділитися застосунком") }
            // One feature per line of the text; the number stands apart so that long lines stay aligned.
            AccentCard(spacing = 10.dp) {
                stringResource(R.string.about).split("\n").forEachIndexed { i, line ->
                    Row {
                        Text("${i + 1}.", Modifier.width(28.dp), color = MaterialTheme.colorScheme.primary)
                        Text(line, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
