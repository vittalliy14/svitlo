package ua.svitlo.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.time.LocalDate
import java.time.ZonedDateTime

/** Night hours without spoken or sounding messages. */
fun isQuietHour(hour: Int): Boolean = hour >= 23 || hour < 7

/** Planned minutes without power in one day. */
fun offMinutes(slots: List<Power>): Int = slots.count { it == Power.OFF } * 30

private fun signature(slots: List<Power>): String = slots.joinToString("") { it.ordinal.toString() }

/** Days that were already known and now read differently. */
fun changedDays(old: Map<String, String>, new: Map<String, String>): List<String> =
    new.keys.filter { old[it] != null && old[it] != new[it] }.sorted()

private fun decode(text: String): Map<String, String> =
    text.split(";").filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }

private fun encode(map: Map<String, String>): String = map.entries.joinToString(";") { "${it.key}=${it.value}" }

/** Planned minutes without power by day, as collected by the app on this phone. */
fun Store.history(group: String): Map<LocalDate, Int> =
    decode(prefs.getString("history $source $group", "").orEmpty())
        .mapNotNull { (day, minutes) -> runCatching { LocalDate.parse(day) to minutes.toInt() }.getOrNull() }
        .toMap()

/** What goes off and when, as one line: "16:00–18:00, 22:00–24:00 (можливо)". */
fun outageLine(slots: List<Power>): String {
    if (slots.all { it == Power.UNKNOWN }) return "немає даних"
    val list = periods(slots)
    if (list.isEmpty()) return "відключень не заплановано"
    return list.joinToString(", ") {
        "${slotTime(it.from)}–${slotTime(it.to)}" + if (it.power == Power.MAYBE) " (можливо)" else ""
    }
}

fun notice(ctx: Context, id: Int, title: String, text: String, silent: Boolean) {
    val nm = ctx.getSystemService(NotificationManager::class.java)
    val channel = if (silent) "quiet" else "power"
    nm.createNotificationChannel(
        if (silent) NotificationChannel(channel, "Тихі години", NotificationManager.IMPORTANCE_LOW)
        else NotificationChannel(channel, ctx.getString(R.string.app_name), NotificationManager.IMPORTANCE_DEFAULT)
    )
    val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
    val n = Notification.Builder(ctx, channel)
        .setSmallIcon(R.drawable.ic_bolt).setContentTitle(title).setContentText(text)
        .setStyle(Notification.BigTextStyle().bigText(text))
        .setContentIntent(open).setAutoCancel(true).build()
    runCatching { nm.notify(id, n) }
}

/** Remembers each day for the statistics and reports a changed schedule. Synchronized: ticks may overlap. */
@Synchronized
fun followSchedule(ctx: Context, store: Store, s: Schedule, groups: List<String>, now: ZonedDateTime) {
    val today = now.toLocalDate()
    for (group in groups) {
        val days = listOf(today, today.plusDays(1))
        val fresh = days.filter { day -> s.slots(group, day).any { it != Power.UNKNOWN } }
            .associate { it.toString() to signature(s.slots(group, it)) }

        val slots = s.slots(group, today)
        if (slots.any { it != Power.UNKNOWN }) {
            val history = store.history(group).filterKeys { it.isAfter(today.minusDays(40)) } +
                (today to offMinutes(slots))
            val text = encode(history.entries.associate { it.key.toString() to it.value.toString() })
            if (text != store.prefs.getString("history ${store.source} $group", ""))
                store.prefs.edit().putString("history ${store.source} $group", text).apply()
        }

        val key = "seen ${store.source} $group"
        val old = decode(store.prefs.getString(key, "").orEmpty())
        val changed = changedDays(old, fresh)
        val kept = (old + fresh).filterKeys { it >= today.toString() }
        if (kept != old) store.prefs.edit().putString(key, encode(kept)).apply()
        if (!store.notifyChanges) continue
        for (date in changed) {
            val day = LocalDate.parse(date)
            val label = if (day == today) "сьогодні" else "завтра"
            notice(
                ctx, "change ${store.source} $group $date".hashCode(),
                "Графік змінено: " + store.title(ctx, group),
                "Без світла $label: " + outageLine(s.slots(group, day)),
                silent = store.quiet && isQuietHour(now.hour)
            )
        }
    }
}

/** Always the file of the newest release. */
const val APP_LINK = "https://github.com/vittalliy14/svitlo/releases/latest/download/xsvitlo.apk"

/** Today's schedule of every chosen group, for a messenger. */
fun shareText(ctx: Context, store: Store, s: Schedule, groups: List<String>, today: LocalDate): String =
    buildString {
        appendLine("Графік відключень на ${fullDay(today)}")
        groups.forEach { appendLine(store.title(ctx, it) + ": " + outageLine(s.slots(it, today))) }
        if (s.emergency) appendLine("⚠ Аварійні відключення: графік може не діяти")
        appendLine("⚡XSvitlo")
        append("Встановити застосунок: $APP_LINK")
    }
