package ua.svitlo.app

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Free mirror of the alert signals; it needs no key and allows two requests a second. */
private const val ALARMS_URL = "https://ubilling.net.ua/aerialalerts/"

/** Region name -> true while there is an alert. A region the source does not report is absent. */
fun parseAlarms(json: String): Map<String, Boolean> {
    val states = JSONObject(json).getJSONObject("states")
    val result = states.keys().asSequence().mapNotNull { name ->
        val state = states.optJSONObject(name)
        if (state == null || !state.has("alertnow")) null else name to state.getBoolean("alertnow")
    }.toMap()
    require(result.isNotEmpty()) { "no regions" }
    return result
}

/** Blocking; null on any failure. */
fun loadAlarms(): Map<String, Boolean>? = runCatching {
    val c = URL(ALARMS_URL).openConnection() as HttpURLConnection
    c.connectTimeout = 10000
    c.readTimeout = 10000
    c.useCaches = false
    try {
        check(c.responseCode == 200)
        parseAlarms(c.inputStream.bufferedReader().readText())
    } finally { c.disconnect() }
}.getOrNull()

/** An outline of one region in a 4000 x 2671 picture; from assets/oblasts.txt (Natural Earth). */
data class Oblast(val name: String, val rings: List<List<Pair<Float, Float>>>) {
    /** Even-odd ray casting. */
    fun contains(x: Float, y: Float): Boolean = rings.any { ring ->
        var inside = false
        var j = ring.lastIndex
        for (i in ring.indices) {
            val (xi, yi) = ring[i]
            val (xj, yj) = ring[j]
            if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) inside = !inside
            j = i
        }
        inside
    }
}

fun parseOblasts(text: String): List<Oblast> = text.lineSequence().filter { '|' in it }.map { line ->
    val (name, rings) = line.split('|')
    Oblast(name, rings.split(';').map { ring ->
        ring.split(' ').map { point -> point.split(',').let { it[0].toFloat() to it[1].toFloat() } }
    })
}.toList()
