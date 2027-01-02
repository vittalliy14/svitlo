package ua.svitlo.app

import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

private const val NOTES = "https://raw.githubusercontent.com/vittalliy14/svitlo/main/WHATSNEW.txt"

/** The newest [count] versions from the file; lines starting with # are for the developer. */
fun newestNotes(text: String, count: Int = 3): String =
    text.lines().filterNot { it.startsWith("#") }.joinToString("\n").trim()
        .split("\n\n").take(count).joinToString("\n\n")

private fun loadNotes(): String? = runCatching {
    val c = URL(NOTES).openConnection() as HttpURLConnection
    c.connectTimeout = 10000
    c.readTimeout = 10000
    try {
        check(c.responseCode == 200)
        newestNotes(c.inputStream.bufferedReader().readText())
    } finally { c.disconnect() }
}.getOrNull()

@Composable
fun WhatsNewCard() {
    var notes by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { notes = withContext(Dispatchers.IO) { loadNotes() } }
    notes?.takeIf { it.isNotBlank() }?.let {
        AccentCard {
            Text("Що нового", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Text(it)
        }
    }
}
