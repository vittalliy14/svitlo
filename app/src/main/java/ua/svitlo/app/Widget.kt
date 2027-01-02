package ua.svitlo.app

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.View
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
import androidx.glance.text.TextAlign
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
    val queues = store.widgetQueues()
    val sources = queues.map { it.source }.distinct().ifEmpty { listOf(store.source) }
    val schedules = sources.associateWith { store.load(it) }
    // The oldest download, so that the time is not newer than any of the shown data.
    val checkedAt = sources.minOf { store.checkedAt(it) }
    // Suppliers are named only when ЦЕК is among them.
    val suppliers = "cek" in sources
    val now = ZonedDateTime.now(KYIV)
    val wide = LocalSize.current.width >= WIDE.width
    val text = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp)
    val open = actionStartActivity<MainActivity>()

    Column(
        GlanceModifier.fillMaxSize().appWidgetBackground().background(ImageProvider(R.drawable.widget_bg))
            .cornerRadius(24.dp).padding(8.dp).clickable(open)
    ) {
        // The night banner of the app's pages.
        Row(
            GlanceModifier.fillMaxWidth().background(ImageProvider(R.drawable.widget_head))
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(GlanceModifier.size(22.dp).background(ImageProvider(R.drawable.widget_dot)), contentAlignment = Alignment.Center) {
                Image(ImageProvider(R.drawable.ic_bolt), contentDescription = null, modifier = GlanceModifier.size(14.dp))
            }
            Text("  " + ctx.getString(R.string.app_name), maxLines = 1, modifier = GlanceModifier.defaultWeight(),
                style = TextStyle(color = ColorProvider(Color.White), fontSize = 14.sp, fontWeight = FontWeight.Bold))
            val checked = if (checkedAt == 0L) "—" else stamp(Instant.ofEpochMilli(checkedAt)).takeLast(5)
            if (wide) Text(checked, style = TextStyle(color = ColorProvider(Color(0xFFD5DBF0)), fontSize = 12.sp))
            Text("⟳", style = TextStyle(color = ColorProvider(Color(0xFFFFC247)), fontSize = 20.sp),
                modifier = GlanceModifier.padding(start = 10.dp).clickable(actionRunCallback<RefreshAction>()))
        }
        // Emergency outages and the source's warnings about them, in red above the queues.
        val warning = TextStyle(color = ColorProvider(Color(0xFFE53935)), fontSize = 12.sp,
            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        val emergencyText = ctx.getString(R.string.emergency)
        schedules.keys.flatMap { source ->
            val supplier = if (!suppliers) "" else if (source == "cek") "ЦЕК: " else "ДТЕК: "
            store.warnings(source, emergencyText).map { supplier + it }
        }.ifEmpty {
            // Only ЦЕК queues on the widget and ЦЕК is silent: ДТЕК's word for the region.
            if ("cek" in schedules.keys && "dnipro" !in schedules.keys) store.borrowedWarnings(emergencyText).map { "За даними ДТЕК: $it" } else emptyList()
        }.take(3).forEach {
            Text("⚠ $it", style = warning, maxLines = 3, modifier = GlanceModifier.fillMaxWidth().padding(top = 2.dp, start = 4.dp, end = 4.dp))
        }
        if (schedules.values.any { it != null } && System.currentTimeMillis() - checkedAt > 3 * 3600_000L) Text(ctx.getString(R.string.stale), style = text, maxLines = 1)
        if (queues.isEmpty()) Text(ctx.getString(R.string.choose_group), style = text, modifier = GlanceModifier.padding(6.dp))
        // A plain column: the chart pictures show reliably in it.
        Column(GlanceModifier.fillMaxWidth().defaultWeight()) {
            // A column holds at most ten things, so the queues go in tens.
            queues.chunked(10).take(10).forEach { ten ->
                Column(GlanceModifier.fillMaxWidth()) {
                    ten.forEach { queue ->
                        val supplier = if (!suppliers) "" else if (queue.source == "cek") " · ЦЕК" else " · ДТЕК"
                        GroupCard(ctx, schedules[queue.source], queue, supplier, now, wide)
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupCard(ctx: Context, s: Schedule?, queue: Queue, supplier: String, now: ZonedDateTime, wide: Boolean) {
    val group = queue.group
    val st = status(ctx, s, group, now)
    val tint = ColorProvider(Color(color(st.power)))
    val main = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 12.sp)
    val bold = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 12.sp, fontWeight = FontWeight.Bold)

    Column(GlanceModifier.fillMaxWidth().padding(top = 4.dp)) {
        Column(
            GlanceModifier.fillMaxWidth().background(ImageProvider(
                when (st.power) {
                    Power.ON -> R.drawable.widget_card_on
                    Power.OFF -> R.drawable.widget_card_off
                    Power.MAYBE -> R.drawable.widget_card_maybe
                    Power.UNKNOWN -> R.drawable.widget_card_unknown
                }
            )).padding(start = 16.dp, end = 10.dp, top = 6.dp, bottom = 6.dp).clickable(actionStartActivity<MainActivity>())
        ) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val icon = when (st.power) {
                    Power.ON -> R.drawable.ic_light_on
                    Power.OFF -> R.drawable.ic_light_off
                    else -> null
                }
                if (icon != null) Image(ImageProvider(icon), contentDescription = null, modifier = GlanceModifier.size(20.dp))
                Text(" " + st.title, maxLines = 1, modifier = GlanceModifier.defaultWeight(),
                    style = TextStyle(color = tint, fontSize = if (wide) 17.sp else 13.sp, fontWeight = FontWeight.Bold))
                val own = Store(ctx).name(group, queue.source)
                Text(own.ifEmpty { if (wide) ctx.getString(R.string.group, group) else group } + supplier, style = bold, maxLines = 1)
            }
            // Countdown, chart and outage list are one native layout.
            AndroidRemoteViews(details(ctx, s, group, now, st), GlanceModifier.fillMaxWidth())
        }
    }
}

/** The system itself counts the time down every second, even while the app is not running. */
private fun details(ctx: Context, s: Schedule?, group: String, now: ZonedDateTime, st: Status): RemoteViews =
    RemoteViews(ctx.packageName, R.layout.widget_details).apply {
        val until = st.until
        if (until == null) {
            setViewVisibility(R.id.switch_row, View.GONE)
        } else {
            // The long "schedule known only until" text would not fit beside the countdown.
            val unknown = st.what == ctx.getString(R.string.next_unknown, hhmm(until))
            setTextViewText(R.id.what, if (unknown) ctx.getString(R.string.widget_until, hhmm(until)) else st.what)
            val base = SystemClock.elapsedRealtime() + until.toInstant().toEpochMilli() - System.currentTimeMillis()
            setChronometerCountDown(R.id.timer, true)
            setChronometer(R.id.timer, base, ctx.getString(R.string.timer_format), true)
        }
        if (s == null) return@apply
        val slots = s.slots(group, now.toLocalDate())
        setImageViewBitmap(R.id.chart, chart(slots, now.hour * 2 + now.minute / 30, ctx.getColor(R.color.widget_text)))
        setContentDescription(R.id.chart, st.title)
        setViewVisibility(R.id.chart_box, View.VISIBLE)
        if (s.emergency) {
            setTextViewText(R.id.emergency, "⚠ " + ctx.getString(R.string.emergency_short))
            setViewVisibility(R.id.emergency, View.VISIBLE)
        }
        val times = periods(slots).joinToString(", ") { slotTime(it.from) + "–" + slotTime(it.to) }
        if (times.isNotEmpty()) {
            setTextViewText(R.id.outages, ctx.getString(R.string.outages, times))
            setViewVisibility(R.id.outages, View.VISIBLE)
        }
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
