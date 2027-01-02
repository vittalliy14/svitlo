package ua.svitlo.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import androidx.work.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

val REDRAW = longPreferencesKey("redraw")

/** How often the schedules are asked for in the background. */
private const val CHECK_EVERY = 5 * 60_000L

private data class Watched(val source: String, val schedule: Schedule, val groups: List<String>)

/** Update widget, send a due reminder, set the next wake-up. */
suspend fun tick(ctx: Context) {
    GlanceAppWidgetManager(ctx).getGlanceIds(SvitloWidget::class.java).forEach { id ->
        updateAppWidgetState(ctx, id) { it[REDRAW] = System.currentTimeMillis() }
    }
    SvitloWidget().updateAll(ctx)
    scheduleMinute(ctx)
    val store = Store(ctx)
    val now = ZonedDateTime.now(KYIV)
    // Every supplier with added queues, not only the one shown on Home.
    val watched = store.sources.mapNotNull { source ->
        val groups = store.groupsOf(source)
        val s = if (groups.isEmpty()) null else store.load(source)
        s?.let { Watched(source, it, groups) }
    }
    if (watched.isEmpty()) return
    var wake = now.withMinute(if (now.minute < 30) 0 else 30).withSecond(5).plusMinutes(30)
    for ((source, s, groups) in watched) {
        followEmergency(ctx, store, source, s.emergency, now)
        followSchedule(ctx, store, source, s, groups, now)
        for (group in groups) {
            val (at, to) = s.nextChange(group, now) ?: continue
            val remindAt = at.minusMinutes(store.remindMinutes.toLong())
            if (remindAt.isAfter(now)) {
                if (remindAt.isBefore(wake)) wake = remindAt
            } else if (store.notify && to != Power.UNKNOWN) {
                val id = "${at.toEpochSecond()} $to"
                val key = "notified $source $group"
                if (store.prefs.getString(key, "") != id) {
                    remind(ctx, store, source, group, at, to)
                    store.prefs.edit().putString(key, id).apply()
                }
            }
        }
    }
    // Wake again soon to ask the sources for changes.
    now.plusSeconds(CHECK_EVERY / 1000).let { if (it.isBefore(wake)) wake = it }
    val pi = PendingIntent.getBroadcast(ctx, 0, Intent(ctx, TickReceiver::class.java), PendingIntent.FLAG_IMMUTABLE)
    val alarms = ctx.getSystemService(AlarmManager::class.java)
    val time = wake.toInstant().toEpochMilli()
    if (canBeExact(alarms)) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pi)
    else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pi)
    // Last, so that speaking does not delay the next alarm.
    val spoken = ZonedDateTime.now(KYIV)
    // One utterance for both, to fit within the time a broadcast is allowed.
    // Each supplier is looked at, so that none is announced again later.
    fun begun(on: Boolean) = watched.map { switched(store, it.source, it.schedule, it.groups, spoken, on) }.any { it }
    val phrases = listOfNotNull(
        PHRASE_OFF.takeIf { store.voice && begun(on = false) },
        PHRASE_ON.takeIf { store.voiceOn && begun(on = true) }
    )
    if (phrases.isEmpty()) return
    // At night the words are only written down, without sound.
    if (store.quietAt(spoken.hour)) notice(ctx, 7001, ctx.getString(R.string.app_name), phrases.joinToString(". "), silent = true)
    else speak(ctx, phrases.joinToString(". "))
}

/** Since Android 14 the person allows exact alarms in the settings; without that they may come late. */
fun canBeExact(alarms: AlarmManager) = Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()

/**
 * Redraws the widget at the start of every minute. The alarm does not wake the phone:
 * while it sleeps nothing runs, and the pending redraw happens as soon as it wakes.
 */
private suspend fun scheduleMinute(ctx: Context) {
    if (GlanceAppWidgetManager(ctx).getGlanceIds(SvitloWidget::class.java).isEmpty()) return
    val alarms = ctx.getSystemService(AlarmManager::class.java)
    val pi = PendingIntent.getBroadcast(ctx, 1, Intent(ctx, TickReceiver::class.java), PendingIntent.FLAG_IMMUTABLE)
    val next = (System.currentTimeMillis() / 60_000 + 1) * 60_000
    if (canBeExact(alarms)) alarms.setExact(AlarmManager.RTC, next, pi)
    else alarms.set(AlarmManager.RTC, next, pi)
}

private fun remind(ctx: Context, store: Store, source: String, group: String, at: ZonedDateTime, to: Power) {
    var text = ctx.getString(
        when (to) { Power.ON -> R.string.next_on; Power.OFF -> R.string.next_off; else -> R.string.next_maybe }, hhmm(at)
    )
    if (to == Power.OFF) text += "\nЗарядіть: телефон, павербанк, ліхтарик, ноутбук."
    val silent = store.quietAt(ZonedDateTime.now(KYIV).hour)
    notice(ctx, "$source $group".hashCode(), store.title(ctx, group, source) + store.supplier(source), text, silent)
}

class TickReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val result = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                tick(context.applicationContext)
                RefreshWorker.refreshIfDue(context.applicationContext)
            } finally { result.finish() }
        }
    }
}

class RefreshWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        withContext(Dispatchers.IO) { Store(applicationContext).refresh() }
        tick(applicationContext)
        withContext(Dispatchers.IO) { backgroundChecks(applicationContext) }
        return Result.success()
    }
    companion object {
        /** Android repeats a job at most every 15 minutes, so the alarms ask for one in between. */
        fun refreshIfDue(ctx: Context) {
            val prefs = Store(ctx).prefs
            val now = System.currentTimeMillis()
            // A little early is fine: an alarm may come some seconds before its time.
            if (now - prefs.getLong("asked_at", 0) < CHECK_EVERY - 30_000) return
            prefs.edit().putLong("asked_at", now).apply()
            WorkManager.getInstance(ctx).enqueueUniqueWork(
                "refresh now", ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<RefreshWorker>().build()
            )
        }

        fun schedule(ctx: Context) {
            val request = PeriodicWorkRequestBuilder<RefreshWorker>(15, TimeUnit.MINUTES).build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("refresh", ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
