package ua.svitlo.app

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.*
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.*
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.layout.*
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZonedDateTime

private val SMALL = DpSize(110.dp, 100.dp)
private val WIDE = DpSize(250.dp, 100.dp)

class SvitloWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(SMALL, WIDE))
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent { GlanceTheme { Content(context) } }
    }
}

@Composable
private fun Content(ctx: Context) {
    currentState(REDRAW) // redraw when tick() changes it
    val store = Store(ctx)
    val s = store.load()
    val groups = store.groups
    val now = ZonedDateTime.now(KYIV)
    val wide = LocalSize.current.width >= WIDE.width
    val text = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp)
    val open = actionStartActivity<MainActivity>()

    Column(
        GlanceModifier.fillMaxSize().appWidgetBackground().background(ImageProvider(R.drawable.widget_bg))
            .cornerRadius(24.dp).padding(8.dp).clickable(open)
    ) {
        Row(GlanceModifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("⚡ " + ctx.getString(R.string.app_name), maxLines = 1, modifier = GlanceModifier.defaultWeight(),
                style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 13.sp, fontWeight = FontWeight.Medium))
            val checked = if (store.checkedAt == 0L) "—" else stamp(Instant.ofEpochMilli(store.checkedAt)).takeLast(5)
            if (wide) Text(checked, style = text)
            Text("⟳", style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 20.sp),
                modifier = GlanceModifier.padding(start = 10.dp).clickable(actionRunCallback<RefreshAction>()))
        }
        if (s != null && s.emergency) Text(ctx.getString(R.string.emergency), style = text, maxLines = 1)
        if (s != null && store.stale) Text(ctx.getString(R.string.stale), style = text, maxLines = 1)
        if (groups.isEmpty()) Text(ctx.getString(R.string.choose_group), style = text, modifier = GlanceModifier.padding(6.dp))
        // A plain column: launchers refresh it more reliably than a scrolling list.
        Column(GlanceModifier.fillMaxWidth().defaultWeight()) {
            groups.take(4).forEach { group ->
                val st = status(ctx, s, group, now)
                val tint = ColorProvider(Color(color(st.power)))
                Column(GlanceModifier.fillMaxWidth().padding(top = 4.dp)) {
                    Column(
                        GlanceModifier.fillMaxWidth().background(ImageProvider(R.drawable.widget_card))
                            .padding(horizontal = 10.dp, vertical = 6.dp).clickable(open)
                    ) {
                        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("●", style = TextStyle(color = tint, fontSize = 14.sp))
                            Text(" " + st.title, maxLines = 1, modifier = GlanceModifier.defaultWeight(),
                                style = TextStyle(color = tint, fontSize = if (wide) 17.sp else 13.sp, fontWeight = FontWeight.Bold))
                            Text(group, style = text)
                        }
                        if (st.until != null) {
                            Text(st.what, maxLines = 1, style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 12.sp))
                            AndroidRemoteViews(countdown(ctx, st.until))
                        }
                        if (wide && s != null) {
                            Spacer(GlanceModifier.height(3.dp))
                            Box(GlanceModifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Image(
                                    ImageProvider(bar(s.slots(group, now.toLocalDate()), now.hour * 2 + now.minute / 30)),
                                    contentDescription = st.title,
                                    contentScale = ContentScale.FillBounds,
                                    modifier = GlanceModifier.fillMaxWidth().height(if (s.emergency) 16.dp else 10.dp)
                                )
                                if (s.emergency) Text(
                                    "⚠ " + ctx.getString(R.string.emergency_short), maxLines = 1,
                                    modifier = GlanceModifier.background(Color(0xE6000000)).cornerRadius(6.dp).padding(horizontal = 6.dp),
                                    style = TextStyle(color = ColorProvider(Color.White), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                )
                            }
                            val off = periods(s.slots(group, now.toLocalDate()))
                                .joinToString(", ") { slotTime(it.from) + "–" + slotTime(it.to) }
                            if (off.isNotEmpty()) Text(ctx.getString(R.string.outages, off), maxLines = 2,
                                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp))
                        }
                    }
                }
            }
        }
    }
}

/** The system itself counts this down every second, even while the app is not running. */
private fun countdown(ctx: Context, until: ZonedDateTime): RemoteViews =
    RemoteViews(ctx.packageName, R.layout.widget_timer).apply {
        val base = SystemClock.elapsedRealtime() + until.toInstant().toEpochMilli() - System.currentTimeMillis()
        setChronometerCountDown(R.id.timer, true)
        setChronometer(R.id.timer, base, ctx.getString(R.string.timer_format), true)
    }

class RefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        withContext(Dispatchers.IO) { Store(context).refresh() }
        tick(context)
    }
}

class XSvitloReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SvitloWidget()
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        RefreshWorker.schedule(context)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        // Restarts the minute timer after adding the widget, rebooting or updating the app.
        context.sendBroadcast(Intent(context, TickReceiver::class.java))
    }
}
