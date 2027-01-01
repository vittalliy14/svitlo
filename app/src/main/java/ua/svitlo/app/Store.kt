package ua.svitlo.app

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

private const val SOURCE =
    "https://raw.githubusercontent.com/uapowerguardkit/outage-data-ua/main/data/dnipro.json"

class Store(context: Context) {
    private val file = File(context.filesDir, "dnipro.json")
    val prefs = context.getSharedPreferences("svitlo", Context.MODE_PRIVATE)

    /** Selected groups; takes over the single group saved by version 1.0. */
    var groups: List<String>
        get() = (prefs.getString("groups", null) ?: prefs.getString("group", "") ?: "")
            .split(",").filter { it.isNotEmpty() }
        set(v) = prefs.edit().putString("groups", v.joinToString(",")).apply()
    var notify: Boolean
        get() = prefs.getBoolean("notify", true)
        set(v) = prefs.edit().putBoolean("notify", v).apply()
    val checkedAt: Long get() = prefs.getLong("checked", 0)
    /** No successful download for 3 hours. */
    val stale: Boolean get() = System.currentTimeMillis() - checkedAt > 3 * 3600_000L

    fun load(): Schedule? = runCatching { Schedule.parse(file.readText()) }.getOrNull()

    /** Blocking. Keeps the previous file if the new one is broken. */
    fun refresh(): Boolean = runCatching {
        val c = URL(SOURCE).openConnection() as HttpURLConnection
        c.connectTimeout = 15000
        c.readTimeout = 15000
        c.useCaches = false
        val text = try {
            check(c.responseCode == 200)
            c.inputStream.bufferedReader().readText()
        } finally { c.disconnect() }
        Schedule.parse(text)
        file.writeText(text)
        prefs.edit().putLong("checked", System.currentTimeMillis()).apply()
    }.isSuccess
}
