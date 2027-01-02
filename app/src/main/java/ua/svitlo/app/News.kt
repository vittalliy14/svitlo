package ua.svitlo.app

import org.w3c.dom.Element
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Duration
import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import javax.xml.parsers.DocumentBuilderFactory

data class News(val title: String, val source: String, val link: String, val time: Instant)

/** How each region is written in headlines; the keys are [REGIONS]. */
private val PLACES = mapOf(
    "cherkasy" to listOf("Черкащині", "Черкаській області", "Черкасах"),
    "chernihiv" to listOf("Чернігівщині", "Чернігівській області", "Чернігові"),
    "chernivtsi" to listOf("Буковині", "Чернівецькій області", "Чернівцях"),
    "dnipro" to listOf("Дніпропетровщині", "Дніпропетровській області", "Дніпрі"),
    "ivano-frankivsk" to listOf("Прикарпатті", "Івано-Франківській області", "Івано-Франківську"),
    "kharkiv" to listOf("Харківщині", "Харківській області", "Харкові"),
    "khmelnytskyi" to listOf("Хмельниччині", "Хмельницькій області", "Хмельницькому"),
    "kirovohrad" to listOf("Кіровоградщині", "Кіровоградській області", "Кропивницькому"),
    "kyiv" to listOf("Києві", "Київ"),
    "kyiv-region" to listOf("Київщині", "Київській області"),
    "lviv" to listOf("Львівщині", "Львівській області", "Львові"),
    "mykolaiv" to listOf("Миколаївщині", "Миколаївській області", "Миколаєві"),
    "odesa" to listOf("Одещині", "Одеській області", "Одесі"),
    "poltava" to listOf("Полтавщині", "Полтавській області", "Полтаві"),
    "rivne" to listOf("Рівненщині", "Рівненській області", "Рівному"),
    "sumy" to listOf("Сумщині", "Сумській області", "Сумах"),
    "ternopil" to listOf("Тернопільщині", "Тернопільській області", "Тернополі"),
    "vinnytsia" to listOf("Вінниччині", "Вінницькій області", "Вінниці"),
    "volyn" to listOf("Волині", "Волинській області", "Луцьку"),
    "zakarpattia" to listOf("Закарпатті", "Закарпатській області", "Ужгороді"),
    "zaporizhzhia" to listOf("Запоріжжі", "Запорізькій області"),
    "zhytomyr" to listOf("Житомирщині", "Житомирській області", "Житомирі")
)

/** Headlines of many Ukrainian sites about the region, collected by Google News. */
fun newsUrl(region: String): String {
    val places = PLACES.getValue(region).joinToString(" OR ") { "\"$it\"" }
    val query = "(відключення OR знеструмлення OR \"без світла\") ($places) when:2d"
    return "https://news.google.com/rss/search?q=" + URLEncoder.encode(query, "UTF-8") + "&hl=uk&gl=UA&ceid=UA:uk"
}

fun parseNews(xml: String): List<News> {
    // A feed needs no document type; without one no entities can be declared.
    require(!xml.contains("<!DOCTYPE", ignoreCase = true)) { "unexpected document type" }
    val items = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        .parse(xml.byteInputStream()).getElementsByTagName("item")
    return (0 until items.length).mapNotNull { i ->
        val item = items.item(i) as Element
        fun value(tag: String) = item.getElementsByTagName(tag).item(0)?.textContent?.trim().orEmpty()
        val source = value("source")
        val time = runCatching {
            ZonedDateTime.parse(value("pubDate"), DateTimeFormatter.RFC_1123_DATE_TIME).toInstant()
        }.getOrNull() ?: return@mapNotNull null
        // Google adds the site's name to the headline.
        News(value("title").removeSuffix(" - $source"), source, value("link"), time)
    }
}

private val ABOUT_POWER = listOf("світл", "електр", "знеструм", "блекаут", "графік відключ", "графіки відключ", "дтек", "обленерго")

/** The newest headlines about electricity, not older than two days and without repeats. */
fun latestNews(all: List<News>, now: Instant, count: Int = 5): List<News> = all
    .filter { n -> ABOUT_POWER.any { it in n.title.lowercase() } }
    .filter { Duration.between(it.time, now) <= Duration.ofHours(48) && it.link.startsWith("https://") }
    .sortedByDescending { it.time }
    .distinctBy { it.title.lowercase() }
    .take(count)

/** Blocking; null when the news could not be loaded. */
fun loadNews(region: String): List<News>? = runCatching {
    val c = URL(newsUrl(region)).openConnection() as HttpURLConnection
    c.connectTimeout = 15000
    c.readTimeout = 15000
    c.useCaches = false
    try {
        check(c.responseCode == 200)
        latestNews(parseNews(c.inputStream.readLimited()), Instant.now())
    } finally { c.disconnect() }
}.getOrNull()
