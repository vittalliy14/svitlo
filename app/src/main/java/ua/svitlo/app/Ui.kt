package ua.svitlo.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

fun color(p: Power): Int = when (p) {
    Power.ON -> 0xFF2E9E4F.toInt()
    Power.OFF -> 0xFFD6453D.toInt()
    Power.MAYBE -> 0xFFE69A17.toInt()
    Power.UNKNOWN -> 0xFF8A8A8A.toInt()
}

/** Widget chart: the day bar and, on one line under it, the time of every switch. */
fun chart(slots: List<Power>, marker: Int, textColor: Int): Bitmap {
    val width = 900f
    val bmp = Bitmap.createBitmap(900, 80, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val step = width / slots.size
    val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    slots.forEachIndexed { i, p ->
        fill.color = color(p)
        c.drawRect(i * step, 0f, (i + 1) * step, 40f, fill)
    }
    fill.color = 0xFF2962FF.toInt()
    val x = (marker + 0.5f) * step
    c.drawRect(x - 4f, 0f, x + 4f, 40f, fill)

    val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = textColor; textSize = 30f }
    val switches = listOf(0) + (1 until slots.size).filter { slots[it] != slots[it - 1] } + slots.size
    val labels = switches.map { slotTime(it) }
    val gap = 10f
    val total = labels.sumOf { text.measureText(it).toDouble() }.toFloat() + gap * (labels.size - 1)
    if (total > width) text.textSize *= width / total
    val widths = labels.map { text.measureText(it) }
    val starts = FloatArray(labels.size) { (switches[it] * step - widths[it] / 2).coerceIn(0f, width - widths[it]) }
    for (n in 1 until starts.size) starts[n] = maxOf(starts[n], starts[n - 1] + widths[n - 1] + gap)
    var limit = width
    for (n in starts.indices.reversed()) {
        starts[n] = minOf(starts[n], limit - widths[n])
        limit = starts[n] - gap
    }
    labels.forEachIndexed { n, label -> c.drawText(label, starts[n], 74f, text) }
    return bmp
}

fun hhmm(t: ZonedDateTime): String = t.format(DateTimeFormatter.ofPattern("HH:mm"))
fun day(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern("dd.MM"))
fun fullDay(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))
fun stamp(t: Instant): String = t.atZone(KYIV).format(DateTimeFormatter.ofPattern("dd.MM HH:mm"))

/** [what] is the next switch without the countdown, [until] is when it happens. */
data class Status(val power: Power, val title: String, val next: String, val what: String = "", val until: ZonedDateTime? = null)

fun status(ctx: Context, s: Schedule?, group: String, now: ZonedDateTime = ZonedDateTime.now(KYIV)): Status {
    if (group.isEmpty()) return Status(Power.UNKNOWN, ctx.getString(R.string.choose_group), "")
    val power = s?.at(group, now.toLocalDateTime()) ?: Power.UNKNOWN
    val title = ctx.getString(
        when (power) {
            Power.ON -> R.string.on
            Power.OFF -> R.string.off
            Power.MAYBE -> R.string.maybe
            Power.UNKNOWN -> R.string.unknown
        }
    )
    if (s == null || power == Power.UNKNOWN) return Status(power, title, "")
    val change = s.nextChange(group, now) ?: return Status(power, title, "")
    val (at, to) = change
    val what = ctx.getString(
        when (to) {
            Power.ON -> R.string.next_on
            Power.OFF -> R.string.next_off
            Power.MAYBE -> R.string.next_maybe
            Power.UNKNOWN -> R.string.next_unknown
        }, hhmm(at)
    )
    val m = Duration.between(now, at).toMinutes() + 1
    return Status(power, title, what + " " + day(at.toLocalDate()) + " · " + ctx.getString(R.string.left, m / 60, m % 60), what, at)
}
