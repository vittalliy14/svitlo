package ua.svitlo.app

import android.content.Context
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
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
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
    val text = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 12.sp)

    Column(
        GlanceModifier.fillMaxSize().background(GlanceTheme.colors.widgetBackground)
            .padding(8.dp).clickable(actionStartActivity<MainActivity>())
    ) {
        if (groups.isEmpty()) Text(ctx.getString(R.string.choose_group), style = text)
        if (s != null && s.emergency) Text(ctx.getString(R.string.emergency), style = text, maxLines = 1)
        if (s != null && store.stale) Text(ctx.getString(R.string.stale), style = text, maxLines = 1)
        LazyColumn(GlanceModifier.fillMaxWidth().defaultWeight()) {
            items(groups) { group ->
                val st = status(ctx, s, group, now)
                Column(GlanceModifier.fillMaxWidth().padding(bottom = 4.dp).clickable(actionStartActivity<MainActivity>())) {
                    Text("$group · ${st.title}", maxLines = 1,
                        style = TextStyle(color = ColorProvider(Color(color(st.power))), fontSize = if (wide) 16.sp else 13.sp, fontWeight = FontWeight.Bold))
                    if (st.next.isNotEmpty()) Text(st.next, style = text, maxLines = if (wide) 1 else 2)
                    if (wide && s != null) {
                        Image(
                            ImageProvider(bar(s.slots(group, now.toLocalDate()), now.hour * 2 + now.minute / 30)),
                            contentDescription = st.title,
                            contentScale = ContentScale.FillBounds,
                            modifier = GlanceModifier.fillMaxWidth().height(14.dp)
                        )
                        val off = periods(s.slots(group, now.toLocalDate()))
                            .joinToString(", ") { slotTime(it.from) + "–" + slotTime(it.to) }
                        if (off.isNotEmpty()) Text(ctx.getString(R.string.outages, off), style = text, maxLines = 2)
                    }
                }
            }
        }
        Row(GlanceModifier.fillMaxWidth()) {
            val checked = if (store.checkedAt == 0L) "—" else stamp(Instant.ofEpochMilli(store.checkedAt)).takeLast(5)
            Text(checked, style = text, modifier = GlanceModifier.defaultWeight())
            Text("⟳", style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 20.sp),
                modifier = GlanceModifier.padding(horizontal = 8.dp).clickable(actionRunCallback<RefreshAction>()))
        }
    }
}

class RefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        withContext(Dispatchers.IO) { Store(context).refresh() }
        tick(context)
    }
}

class SvitloReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SvitloWidget()
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        RefreshWorker.schedule(context)
    }
}
