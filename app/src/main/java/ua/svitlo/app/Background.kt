package ua.svitlo.app

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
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

/** Update widget, send a due reminder, set the next wake-up. */
suspend fun tick(ctx: Context) {
    GlanceAppWidgetManager(ctx).getGlanceIds(SvitloWidget::class.java).forEach { id ->
        updateAppWidgetState(ctx, id) { it[REDRAW] = System.currentTimeMillis() }
    }
    SvitloWidget().updateAll(ctx)
    scheduleMinute(ctx)
    val store = Store(ctx)
    val s = store.load() ?: return
    val groups = store.groups.ifEmpty { return }
    val now = ZonedDateTime.now(KYIV)
    var wake = now.withMinute(if (now.minute < 30) 0 else 30).withSecond(5).plusMinutes(30)
    for (group in groups) {
        val (at, to) = s.nextChange(group, now) ?: continue
        val remindAt = at.minusMinutes(30)
        if (remindAt.isAfter(now)) {
            if (remindAt.isBefore(wake)) wake = remindAt
        } else if (store.notify && to != Power.UNKNOWN) {
            val id = "${at.toEpochSecond()} $to"
            val key = "notified ${store.source} $group"
            if (store.prefs.getString(key, "") != id) {
                remind(ctx, group, at, to)
                store.prefs.edit().putString(key, id).apply()
            }
        }
    }
    val pi = PendingIntent.getBroadcast(ctx, 0, Intent(ctx, TickReceiver::class.java), PendingIntent.FLAG_IMMUTABLE)
    val alarms = ctx.getSystemService(AlarmManager::class.java)
    val time = wake.toInstant().toEpochMilli()
    if (canBeExact(alarms)) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pi)
    else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pi)
    // Last, so that speaking does not delay the next alarm.
    val spoken = ZonedDateTime.now(KYIV)
    // One utterance for both, to fit within the time a broadcast is allowed.
    val phrases = listOfNotNull(
        PHRASE_OFF.takeIf { store.voice && switched(store, s, groups, spoken, on = false) },
        PHRASE_ON.takeIf { store.voiceOn && switched(store, s, groups, spoken, on = true) }
    )
    if (phrases.isNotEmpty()) speak(ctx, phrases.joinToString(". "))
}

private fun canBeExact(alarms: AlarmManager) = Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()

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

private fun remind(ctx: Context, group: String, at: ZonedDateTime, to: Power) {
    val nm = ctx.getSystemService(NotificationManager::class.java)
    nm.createNotificationChannel(NotificationChannel("power", ctx.getString(R.string.app_name), NotificationManager.IMPORTANCE_DEFAULT))
    val text = ctx.getString(
        when (to) { Power.ON -> R.string.next_on; Power.OFF -> R.string.next_off; else -> R.string.next_maybe }, hhmm(at)
    )
    val n = android.app.Notification.Builder(ctx, "power")
        .setSmallIcon(R.drawable.ic_bolt).setContentTitle(ctx.getString(R.string.group, group))
        .setContentText(text).setAutoCancel(true).build()
    runCatching { nm.notify(group.hashCode(), n) }
}

class TickReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val result = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try { tick(context.applicationContext) } finally { result.finish() }
        }
    }
}

class RefreshWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        withContext(Dispatchers.IO) { Store(applicationContext).refresh() }
        tick(applicationContext)
        return Result.success()
    }
    companion object {
        fun schedule(ctx: Context) {
            val request = PeriodicWorkRequestBuilder<RefreshWorker>(15, TimeUnit.MINUTES).build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("refresh", ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
