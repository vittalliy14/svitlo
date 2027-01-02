package ua.svitlo.app

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.ZonedDateTime

@Composable
fun NewsScreen() {
    val ctx = LocalContext.current
    val region = remember { Store(ctx).region }
    var news by remember { mutableStateOf<List<News>?>(null) }
    var loaded by remember { mutableStateOf("") }
    var failed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(true) }
    var attempt by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    // Asked again every minute, but only while the page is in front of the person.
    LaunchedEffect(region, attempt) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                busy = true
                val fresh = withContext(Dispatchers.IO) { loadNews(region) }
                busy = false
                failed = fresh == null
                if (fresh != null) {
                    news = fresh
                    loaded = hhmm(ZonedDateTime.now(KYIV))
                }
                delay(60_000)
            }
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Hero(16)
        Text(
            stringArrayResource(R.array.region_names)[REGIONS.indexOf(region)] +
                if (loaded.isEmpty()) "" else " · перевірено о $loaded",
            style = MaterialTheme.typography.bodyMedium
        )
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (failed) Text("Не вдалося оновити новини. Перевірте інтернет.", color = MaterialTheme.colorScheme.error)
        news?.let { list ->
            if (list.isEmpty()) Text("За останні дві доби новин про відключення в цій області не знайдено.")
            list.forEach { n ->
                AccentCard(modifier = Modifier.clickable {
                    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(n.link))) }
                }) {
                    Text(n.title, style = MaterialTheme.typography.titleMedium)
                    Text("${n.source} · ${stamp(n.time)}", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        OutlinedButton(onClick = { attempt++ }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Оновити") }
        Text("Заголовки з різних сайтів, зібрані Google News. Натисніть на новину, щоб прочитати. " +
            "Точний час відключень дивіться в графіку на Головній.", style = MaterialTheme.typography.bodySmall)
    }
}

/** The freshest headline on Home; nothing is shown while there is none. */
@Composable
fun LatestNewsCard(region: String, onAll: () -> Unit) {
    val ctx = LocalContext.current
    var latest by remember { mutableStateOf<News?>(null) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(region) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                withContext(Dispatchers.IO) { loadNews(region) }?.let { latest = it.firstOrNull() }
                delay(5 * 60_000L)
            }
        }
    }
    latest?.let { n ->
        // The blue of the news page, not the Home page's own colour.
        val blue = pageColor(16)
        AccentCard(accent = blue, modifier = Modifier.clickable {
            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(n.link))) }
        }) {
            Text(n.title, style = MaterialTheme.typography.titleSmall)
            Text("${n.source} · ${stamp(n.time)}", style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = onAll) { Text("Усі новини", color = blue) }
        }
    }
}
