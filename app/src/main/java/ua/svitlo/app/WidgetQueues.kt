package ua.svitlo.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** A queue of one supplier, kept as "source:group". */
data class Queue(val source: String, val group: String) {
    val key get() = "$source:$group"
}

/**
 * What the widget shows: the ticked queues that are still added. With nothing ticked, the queues
 * of the Home page, or only the one chosen by versions up to 2.04 ([old]).
 */
fun widgetChoice(ticked: List<String>, old: String, added: List<Queue>, home: String): List<Queue> =
    added.filter { it.key in ticked }.ifEmpty {
        val current = added.filter { it.source == home }
        current.filter { it.group == old }.ifEmpty { current }
    }

fun Store.addedQueues(): List<Queue> = sources.flatMap { s -> groupsOf(s).map { Queue(s, it) } }

fun Store.widgetQueues(): List<Queue> = widgetChoice(
    prefs.getString("widget_items", "").orEmpty().split(","),
    prefs.getString("widget_group", "").orEmpty(), addedQueues(), source
)

/** The settings card with a tick for every added queue of both suppliers. */
@Composable
fun WidgetQueuesCard() {
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    val scope = rememberCoroutineScope()
    val added = remember { store.addedQueues() }
    var shown by remember { mutableStateOf(store.widgetQueues()) }
    val two = store.sources.size > 1
    if (added.isEmpty()) return
    AccentCard {
        Text("Черги на віджеті", style = MaterialTheme.typography.titleMedium)
        store.sources.forEach { source ->
            val queues = added.filter { it.source == source }
            if (two) Text(if (source == "cek") "ЦЕК" else "ДТЕК", style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary)
            if (queues.isEmpty()) Text(
                "Щоб вибрати чергу тут, спочатку додайте її на Головній, обравши " + if (source == "cek") "ЦЕК." else "ДТЕК.",
                style = MaterialTheme.typography.bodySmall
            )
            queues.forEach { queue ->
                val on = queue in shown
                // The last tick stays: an empty widget would be of no use.
                Row(
                    Modifier.fillMaxWidth().toggleable(value = on, enabled = !(on && shown.size == 1), onValueChange = { tick ->
                        shown = added.filter { if (it == queue) tick else it in shown }
                        store.prefs.edit().putString("widget_items", shown.joinToString(",") { it.key }).apply()
                        scope.launch { tick(ctx.applicationContext) }
                    }).heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(on, onCheckedChange = null)
                    Spacer(Modifier.width(12.dp))
                    val number = ctx.getString(R.string.group, queue.group)
                    val own = store.name(queue.group, queue.source)
                    Text(if (own.isEmpty()) number else "$own · $number")
                }
            }
        }
        Text("Скільки черг видно одночасно, залежить від висоти віджета: розтягніть його.",
            style = MaterialTheme.typography.bodySmall)
    }
}
