package ua.svitlo.app

import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

enum class Power { ON, OFF, MAYBE, UNKNOWN }

val KYIV: ZoneId = runCatching { ZoneId.of("Europe/Kyiv") }.getOrElse { ZoneId.of("Europe/Kiev") }

/** days: date -> group -> 48 half-hour slots */
/** A run of half-hour slots without power or with a possible outage; [from] and [to] are slot indexes 0..48. */
data class Period(val from: Int, val to: Int, val power: Power)

fun periods(slots: List<Power>): List<Period> {
    val result = mutableListOf<Period>()
    var start = 0
    for (i in 1..slots.size) {
        if (i == slots.size || slots[i] != slots[start]) {
            if (slots[start] == Power.OFF || slots[start] == Power.MAYBE) result += Period(start, i, slots[start])
            start = i
        }
    }
    return result
}

fun slotTime(n: Int): String = "%02d:%02d".format(n / 2, n % 2 * 30)

data class Schedule(
    val days: Map<LocalDate, Map<String, List<Power>>>,
    val sourceUpdated: Instant,
    val emergency: Boolean,
    val notice: String?,
    /** All groups of the region, for days when the source has no schedule yet. */
    val presetGroups: List<String> = emptyList()
) {
    fun groups(): List<String> = days.values.flatMap { it.keys }.distinct().ifEmpty { presetGroups }
        .sortedWith(compareBy({ it.substringBefore('.').toInt() }, { it.substringAfter('.').toInt() }))

    fun slots(group: String, date: LocalDate): List<Power> =
        days[date]?.get(group) ?: List(48) { Power.UNKNOWN }

    fun at(group: String, t: LocalDateTime): Power =
        slots(group, t.toLocalDate())[t.hour * 2 + t.minute / 30]

    /** The power goes off exactly at [start], the beginning of a half-hour slot. */
    fun startsOff(group: String, start: ZonedDateTime): Boolean {
        val before = at(group, start.minusMinutes(30).toLocalDateTime())
        return at(group, start.toLocalDateTime()) == Power.OFF && (before == Power.ON || before == Power.MAYBE)
    }

    /** The power comes back exactly at [start], the beginning of a half-hour slot. */
    fun startsOn(group: String, start: ZonedDateTime): Boolean =
        at(group, start.minusMinutes(30).toLocalDateTime()) == Power.OFF && at(group, start.toLocalDateTime()) == Power.ON

    /** First moment after [now] when the state differs; null if not within 48 hours. */
    fun nextChange(group: String, now: ZonedDateTime): Pair<ZonedDateTime, Power>? {
        val local = now.withZoneSameInstant(KYIV).toLocalDateTime()
        val current = at(group, local)
        var t = local.withMinute(if (local.minute < 30) 0 else 30).withSecond(0).withNano(0)
        repeat(96) {
            t = t.plusMinutes(30)
            val p = at(group, t)
            if (p != current) return t.atZone(KYIV) to p
        }
        return null
    }

    companion object {
        private fun halves(code: String): Pair<Power, Power> = when (code) {
            "yes" -> Power.ON to Power.ON
            "no" -> Power.OFF to Power.OFF
            "first" -> Power.OFF to Power.ON
            "second" -> Power.ON to Power.OFF
            "maybe" -> Power.MAYBE to Power.MAYBE
            "mfirst" -> Power.MAYBE to Power.ON
            "msecond" -> Power.ON to Power.MAYBE
            else -> Power.UNKNOWN to Power.UNKNOWN
        }

        fun parse(json: String): Schedule {
            val root = JSONObject(json)
            val data = root.getJSONObject("fact").optJSONObject("data") ?: JSONObject()
            val preset = root.optJSONObject("preset")?.optJSONObject("sch_names")
                ?.keys()?.asSequence()?.map { it.removePrefix("GPV") }?.toList().orEmpty()
            val days = data.keys().asSequence().associate { stamp ->
                val date = Instant.ofEpochSecond(stamp.toLong()).atZone(KYIV).toLocalDate()
                val groups = data.getJSONObject(stamp)
                date to groups.keys().asSequence().associate { key ->
                    val hours = groups.getJSONObject(key)
                    key.removePrefix("GPV") to (1..24).flatMap { h -> halves(hours.optString("$h")).toList() }
                }
            }
            require(days.values.any { it.isNotEmpty() } || preset.isNotEmpty()) { "empty schedule" }
            return Schedule(
                days,
                Instant.parse(root.getString("lastUpdated")),
                root.optJSONObject("meta")?.optBoolean("emergency") == true,
                // The note about the backup source is hidden; any other warning from the source stays.
                root.optJSONObject("attention")?.optString("text")
                    ?.replace("Плановий графік із резервного джерела.", "")?.trim()
                    ?.takeIf { it.isNotEmpty() && it != "null" },
                preset
            )
        }
    }
}
