package ua.svitlo.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import java.time.Duration
import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

fun color(p: Power): Int = when (p) {
    Power.ON -> 0xFF2E9E4F.toInt()
    Power.OFF -> 0xFFD6453D.toInt()
    Power.MAYBE -> 0xFFE69A17.toInt()
    Power.UNKNOWN -> 0xFF8A8A8A.toInt()
}

fun bar(slots: List<Power>, marker: Int?): Bitmap {
    val bmp = Bitmap.createBitmap(480, 32, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val paint = Paint()
    c.clipPath(Path().apply { addRoundRect(0f, 6f, 480f, 26f, 10f, 10f, Path.Direction.CW) })
    slots.forEachIndexed { i, p ->
        paint.color = color(p)
        c.drawRect(i * 10f, 6f, i * 10f + 10f, 26f, paint)
    }
    if (marker != null) {
        paint.color = 0xFF2962FF.toInt()
        c.drawRect(marker * 10f + 2f, 6f, marker * 10f + 8f, 26f, paint)
    }
    return bmp
}

fun hhmm(t: ZonedDateTime): String = t.format(DateTimeFormatter.ofPattern("HH:mm"))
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
    return Status(power, title, what + " · " + ctx.getString(R.string.left, m / 60, m % 60), what, at)
}
