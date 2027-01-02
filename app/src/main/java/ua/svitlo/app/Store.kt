package ua.svitlo.app

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

private const val SOURCE = "https://raw.githubusercontent.com/uapowerguardkit/outage-data-ua/main/data/"

/** File names in the source; the order matches R.array.region_names. */
val REGIONS = listOf("cherkasy", "chernihiv", "chernivtsi", "dnipro", "ivano-frankivsk", "kharkiv", "khmelnytskyi", "kirovohrad", "kyiv", "kyiv-region", "lviv", "mykolaiv", "odesa", "poltava", "rivne", "sumy", "ternopil", "vinnytsia", "volyn", "zakarpattia", "zaporizhzhia", "zhytomyr")

private const val DEFAULT_REGION = "dnipro"

/** ЦЕК is a second supplier in Dnipropetrovsk region; same file format, another project. */
private const val CEK_SOURCE = "https://raw.githubusercontent.com/szheliab/DNIPRO_CEK_PARSER/main/out/cek.json"

class Store(context: Context) {
    private val dir = context.filesDir
    val prefs = context.getSharedPreferences("svitlo", Context.MODE_PRIVATE)
    /** Map cookies: a separate file, which is never backed up. */
    val cookies = context.getSharedPreferences("cookies", Context.MODE_PRIVATE)

    init {
        // Versions up to 2.00 kept the cookies among the settings.
        listOf("neptun_cookies", "map_cookies").filter { prefs.contains(it) }.forEach {
            cookies.edit().putString(it, prefs.getString(it, "")).apply()
            prefs.edit().remove(it).apply()
        }
    }

    var region: String
        get() = prefs.getString("region", null)?.takeIf { it in REGIONS } ?: DEFAULT_REGION
        set(v) = prefs.edit().putString("region", v).apply()

    /** Chosen supplier in Dnipropetrovsk region: false is ДТЕК, true is ЦЕК. */
    var cek: Boolean
        get() = prefs.getBoolean("cek", false)
        set(v) = prefs.edit().putBoolean("cek", v).apply()

    /** What schedule is shown: a region, or "cek". Names the file and the saved choices. */
    val source: String get() = if (region == DEFAULT_REGION && cek) "cek" else region

    /** Dnipro ДТЕК keeps the keys used before regions appeared. */
    private fun key(name: String, source: String) = if (source == DEFAULT_REGION) name else "$name $source"

    /** The suppliers of the chosen region. */
    val sources: List<String> get() = if (region == DEFAULT_REGION) listOf(DEFAULT_REGION, "cek") else listOf(region)

    fun groupsOf(source: String): List<String> {
        val old = if (source == DEFAULT_REGION) prefs.getString("group", "") else ""
        return (prefs.getString(key("groups", source), null) ?: old ?: "").split(",").filter { it.isNotEmpty() }
    }

    /** Selected groups of the current region; takes over the single group saved by version 1.0. */
    var groups: List<String>
        get() = groupsOf(source)
        set(v) = prefs.edit().putString(key("groups", source), v.joinToString(",")).apply()
    var notify: Boolean
        get() = prefs.getBoolean("notify", true)
        set(v) = prefs.edit().putBoolean("notify", v).apply()
    /** How long before a switch the reminder comes. */
    var remindMinutes: Int
        get() = prefs.getInt("remind_minutes", 30)
        set(v) = prefs.edit().putInt("remind_minutes", v).apply()
    /** Tell about a changed schedule. */
    var notifyChanges: Boolean
        get() = prefs.getBoolean("notify_changes", true)
        set(v) = prefs.edit().putBoolean("notify_changes", v).apply()
    /** No voice and no sound from 23:00 to 07:00. */
    var quiet: Boolean
        get() = prefs.getBoolean("quiet", false)
        set(v) = prefs.edit().putBoolean("quiet", v).apply()
    var quietFrom: Int
        get() = prefs.getInt("quiet_from", 23)
        set(v) = prefs.edit().putInt("quiet_from", v).apply()
    var quietTo: Int
        get() = prefs.getInt("quiet_to", 7)
        set(v) = prefs.edit().putInt("quiet_to", v).apply()
    /** True when messages must come without sound at this hour. */
    fun quietAt(hour: Int): Boolean = quiet && isQuietHour(hour, quietFrom, quietTo)
    /** Tell when emergency outages begin or end. */
    var notifyEmergency: Boolean
        get() = prefs.getBoolean("notify_emergency", true)
        set(v) = prefs.edit().putBoolean("notify_emergency", v).apply()
    /** Warn about a hard frost while an outage is ahead. */
    var frost: Boolean
        get() = prefs.getBoolean("frost", true)
        set(v) = prefs.edit().putBoolean("frost", v).apply()
    /** The person's own name for a group, such as "Дім". */
    fun name(group: String, source: String = this.source): String = prefs.getString("name $source $group", "").orEmpty()
    fun setName(group: String, name: String) = prefs.edit().putString("name $source $group", name.trim()).apply()
    fun title(ctx: Context, group: String, source: String = this.source): String {
        val number = ctx.getString(R.string.group, group)
        return name(group, source).let { if (it.isEmpty()) number else "$it · $number" }
    }
    /** " · ДТЕК" or " · ЦЕК" in notifications when queues of both are added, else nothing. */
    fun supplier(source: String): String =
        if (sources.size < 2 || sources.any { groupsOf(it).isEmpty() }) "" else if (source == "cek") " · ЦЕК" else " · ДТЕК"
    /** Spoken message when the power goes off. */
    var voice: Boolean
        get() = prefs.getBoolean("voice", false)
        set(v) = prefs.edit().putBoolean("voice", v).apply()
    /** Spoken message when the power comes back. */
    var voiceOn: Boolean
        get() = prefs.getBoolean("voice_on", false)
        set(v) = prefs.edit().putBoolean("voice_on", v).apply()
    val checkedAt: Long get() = checkedAt(source)
    fun checkedAt(source: String): Long = prefs.getLong(key("checked", source), 0)
    /** No successful download for 3 hours. */
    val stale: Boolean get() = System.currentTimeMillis() - checkedAt > 3 * 3600_000L

    fun load(source: String = this.source): Schedule? = runCatching { Schedule.parse(File(dir, "$source.json").readText()) }.getOrNull()

    /** The source's own words about emergency outages and the schedule. */
    fun warnings(source: String, emergency: String): List<String> =
        load(source).let { s -> listOfNotNull(emergency.takeIf { s?.emergency == true }, s?.notice) }

    /** What ДТЕК says for the region, for ЦЕК to show when it says nothing itself; old data is not repeated. */
    fun borrowedWarnings(emergency: String): List<String> =
        if (System.currentTimeMillis() - checkedAt(DEFAULT_REGION) > 3 * 3600_000L) emptyList()
        else warnings(DEFAULT_REGION, emergency).map { "За даними ДТЕК: $it" }

    /** Blocking. The shown schedule and the other supplier's, if the widget has its queues. */
    fun refresh(): Boolean {
        // The choice may change while downloading.
        val main = source
        val others = (widgetQueues().map { it.source } + sources.filter { groupsOf(it).isNotEmpty() }).distinct() - main
        val ok = download(main)
        // ЦЕК says little about emergency outages, so ДТЕК's data is fetched beside it.
        val also = if ("cek" == main || "cek" in others) others + DEFAULT_REGION - main else others
        also.distinct().forEach { download(it) }
        return ok
    }

    /** Keeps the previous file if the new one is broken. */
    private fun download(source: String): Boolean = runCatching {
        val c = URL(if (source == "cek") CEK_SOURCE else "$SOURCE$source.json").openConnection() as HttpURLConnection
        c.connectTimeout = 15000
        c.readTimeout = 15000
        c.useCaches = false
        val text = try {
            check(c.responseCode == 200)
            c.inputStream.readLimited()
        } finally { c.disconnect() }
        Schedule.parse(text)
        File(dir, "$source.json").writeText(text)
        prefs.edit().putLong(key("checked", source), System.currentTimeMillis()).apply()
    }.isSuccess
}
