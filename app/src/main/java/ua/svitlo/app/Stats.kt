package ua.svitlo.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import kotlin.math.roundToInt

/** Planned time without power over the days for which there is data. */
data class Summary(val days: Int, val total: Int, val longest: Pair<LocalDate, Int>?) {
    val average: Int get() = if (days == 0) 0 else total / days
    /** Share of the time with light, in percent. */
    val light: Int get() = if (days == 0) 0 else 100 - (average * 100f / 1440).roundToInt()
}

/** The [count] days that end with [last]; days without data are left out. */
fun summary(history: Map<LocalDate, Int>, last: LocalDate, count: Long): Summary {
    val part = history.filterKeys { it > last.minusDays(count) && it <= last }
    return Summary(part.size, part.values.sum(), part.entries.maxByOrNull { it.value }?.toPair())
}

private fun length(minutes: Int): String =
    if (minutes % 60 == 0) "${minutes / 60} год" else "${minutes / 60} год ${minutes % 60} хв"

/** Hours for the narrow space above a column: "4" or "4,5". */
private fun short(minutes: Int): String = if (minutes % 60 == 0) "${minutes / 60}" else "${minutes / 60},5"

@Composable
fun StatsScreen() {
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    val today = LocalDate.now(KYIV)
    val queues = remember { store.addedQueues() }
    val schedules = remember { queues.map { it.source }.distinct().associateWith { store.load(it) } }
    fun title(q: Queue) = store.title(ctx, q.group, q.source) + store.supplier(q.source)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Hero(6)
        Text("Години без світла за графіком. Застосунок накопичує їх із моменту встановлення, " +
            "фактичних відключень він не бачить.", style = MaterialTheme.typography.bodySmall)
        if (queues.isEmpty()) Text("Додайте чергу на Головній сторінці")
        if (queues.size > 1) {
            val week = queues.map { it to summary(store.history(it.group, it.source), today, 7) }
            val most = week.maxOf { it.second.average }.coerceAtLeast(1)
            AccentCard {
                Text("Порівняння черг: у середньому за добу", style = MaterialTheme.typography.titleMedium)
                week.sortedByDescending { it.second.average }.forEach { (queue, s) ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(title(queue), style = MaterialTheme.typography.bodyMedium)
                        Text(if (s.days == 0) "—" else length(s.average), style = MaterialTheme.typography.bodyMedium)
                    }
                    Bar(s.average / most.toFloat())
                }
            }
        }
        queues.forEach { queue ->
            val history = store.history(queue.group, queue.source)
            val week = summary(history, today, 7)
            val month = summary(history, today, 30)
            val before = summary(history, today.minusDays(7), 7)
            AccentCard(spacing = 8.dp) {
                Text(title(queue), style = MaterialTheme.typography.titleMedium)
                schedules[queue.source]?.let { s ->
                    listOf("Сьогодні" to today, "Завтра" to today.plusDays(1)).forEach { (word, date) ->
                        val slots = s.slots(queue.group, date)
                        if (slots.any { it != Power.UNKNOWN })
                            Text("$word: ${length(offMinutes(slots))} без світла. ${outageLine(slots)}",
                                style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Figure("за тиждень", length(week.total), Modifier.weight(1f))
                    Figure("за місяць", length(month.total), Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Figure("у середньому за добу", length(week.average), Modifier.weight(1f))
                    Figure("часу зі світлом", if (week.days == 0) "—" else "${week.light}%", Modifier.weight(1f))
                }
                week.longest?.let { (date, minutes) ->
                    Text("Найбільше за тиждень: ${day(date)}, ${length(minutes)}.", style = MaterialTheme.typography.bodyMedium)
                }
                // Only full weeks of both make a fair comparison.
                if (week.days == 7 && before.days == 7) {
                    val change = week.total - before.total
                    Text(when {
                        change > 0 -> "Порівняно з попереднім тижнем: на ${length(change)} більше без світла."
                        change < 0 -> "Порівняно з попереднім тижнем: на ${length(-change)} менше без світла."
                        else -> "Порівняно з попереднім тижнем без змін."
                    }, style = MaterialTheme.typography.bodyMedium)
                }
                Text("Годин без світла за 14 днів", style = MaterialTheme.typography.labelMedium)
                Chart(history, today)
                Text("Днів із даними: за тиждень ${week.days}, за місяць ${month.days}.",
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun Bar(share: Float) {
    Box(Modifier.fillMaxWidth().height(10.dp)) {
        if (share > 0) Box(Modifier.fillMaxWidth(share.coerceAtMost(1f)).fillMaxHeight()
            .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(5.dp)))
    }
}

@Composable
private fun Figure(label: String, value: String, modifier: Modifier) {
    Column(modifier.background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(12.dp)).padding(8.dp)) {
        Text(value, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

/** A column for each of the last 14 days; the tallest day fills the height, today is the brightest. */
@Composable
private fun Chart(history: Map<LocalDate, Int>, today: LocalDate) {
    val days = (13L downTo 0L).map { today.minusDays(it) }
    val most = days.maxOf { history[it] ?: 0 }.coerceAtLeast(1)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        days.forEach { date ->
            val minutes = history[date]
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(minutes?.let(::short) ?: "—", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                Box(Modifier.height(90.dp).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                    if (minutes != null && minutes > 0) Box(
                        Modifier.fillMaxWidth().height(90.dp * (minutes / most.toFloat())).background(
                            MaterialTheme.colorScheme.primary.copy(alpha = if (date == today) 1f else .6f),
                            RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)
                        )
                    )
                }
                Text("%02d".format(date.dayOfMonth), style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center, maxLines = 1)
            }
        }
    }
}
