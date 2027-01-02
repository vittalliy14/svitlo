package ua.svitlo.app

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZonedDateTime

private const val RELEASES = "https://api.github.com/repos/vittalliy14/svitlo/releases/latest"
private const val DOWNLOADS = "https://github.com/vittalliy14/svitlo/releases/"

/** Number of the release: v63 is 63. */
fun releaseNumber(tag: String): Int = tag.removePrefix("v").toIntOrNull() ?: 0

/** The number of this build; 0 when not built on GitHub. */
fun ownBuild(ctx: Context): Int = ctx.getString(R.string.build_number).toIntOrNull() ?: 0

/** The newer release found by the last check, or null: its number and the address of the file. */
fun newRelease(ctx: Context): Pair<Int, String>? {
    val prefs = Store(ctx).prefs
    val number = prefs.getInt("latest_build", 0)
    val url = prefs.getString("latest_url", "").orEmpty()
    return if (ownBuild(ctx) in 1 until number && url.startsWith(DOWNLOADS)) number to url else null
}

/** Blocking. True if GitHub answered. */
fun checkRelease(ctx: Context): Boolean = runCatching {
    val c = URL(RELEASES).openConnection() as HttpURLConnection
    c.connectTimeout = 10000
    c.readTimeout = 10000
    val text = try {
        check(c.responseCode == 200)
        c.inputStream.bufferedReader().readText()
    } finally { c.disconnect() }
    val root = JSONObject(text)
    Store(ctx).prefs.edit()
        .putInt("latest_build", releaseNumber(root.getString("tag_name")))
        .putString("latest_url", root.getJSONArray("assets").getJSONObject(0).getString("browser_download_url"))
        .putLong("latest_checked", System.currentTimeMillis())
        .apply()
}.isSuccess

/** The coldest temperature worth a warning: a hard frost while an outage is ahead. */
fun frostWarning(coldest: Int?, outageAhead: Boolean): Int? = coldest?.takeIf { outageAhead && it <= -10 }

/** From the saved forecast and schedule, for the next 24 hours. */
fun frostAhead(ctx: Context, store: Store, now: ZonedDateTime = ZonedDateTime.now(KYIV)): Int? {
    if (!store.frost) return null
    val weather = runCatching {
        Weather.parse(weatherFile(ctx, store.region).readText(), now.toLocalDateTime())
    }.getOrNull() ?: return null
    val s = store.load() ?: return null
    val start = now.toLocalDateTime().withMinute(0)
    val outage = store.groups.any { group -> (0L until 48L).any { s.at(group, start.plusMinutes(it * 30)) == Power.OFF } }
    return frostWarning(weather.hours.minOfOrNull { it.temp }, outage)
}

/** True when the medicines and water have not been checked for three months. */
fun bagDue(checked: Long, today: Long): Boolean = checked > 0 && today - checked >= 90

/** Blocking; run now and then from the background and when the app opens. */
fun backgroundChecks(ctx: Context) {
    val store = Store(ctx)
    val now = ZonedDateTime.now(KYIV)
    val silent = store.quiet && isQuietHour(now.hour)

    if (System.currentTimeMillis() - store.prefs.getLong("latest_checked", 0) > 6 * 3600_000L) checkRelease(ctx)
    newRelease(ctx)?.let { (number, _) ->
        if (store.prefs.getInt("latest_told", 0) != number) {
            notice(ctx, 7002, "Вийшла нова версія XSvitlo $number", "Відкрийте застосунок, щоб завантажити.", silent)
            store.prefs.edit().putInt("latest_told", number).apply()
        }
    }

    if (store.frost) {
        val file = weatherFile(ctx, store.region)
        if (System.currentTimeMillis() - file.lastModified() > 3 * 3600_000L) loadWeather(ctx, store.region)
        val today = now.toLocalDate().toString()
        val cold = frostAhead(ctx, store, now)
        if (cold != null && store.prefs.getString("frost_told", "") != today) {
            notice(ctx, 7003, "Мороз і відключення", "Очікується ${degrees(cold)}. Зарядіть павербанк і підготуйте теплі речі.", silent)
            store.prefs.edit().putString("frost_told", today).apply()
        }
    }

    val checked = store.prefs.getLong("bag_checked", 0)
    if (bagDue(checked, LocalDate.now(KYIV).toEpochDay()) && store.prefs.getLong("bag_told", 0) != checked) {
        notice(ctx, 7004, "Тривожна валіза", "Перевірте терміни ліків і запас води.", silent)
        store.prefs.edit().putLong("bag_told", checked).apply()
    }
}
