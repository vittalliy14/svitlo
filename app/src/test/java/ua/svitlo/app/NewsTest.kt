package ua.svitlo.app

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class NewsTest {
    private fun item(title: String, date: String) =
        "<item><title>$title - Сайт</title><link>https://example.org/a</link><pubDate>$date</pubDate>" +
            "<source url=\"https://example.org\">Сайт</source></item>"

    @Test fun newestFivePowerHeadlinesOfTwoDays() {
        val items = (1..7).joinToString("") { item("Без світла $it", "Sat, 02 Jan 2027 0$it:00:00 GMT") } +
            item("Відключення води", "Sat, 02 Jan 2027 09:00:00 GMT") +
            item("Стара новина про світло", "Mon, 28 Dec 2026 09:00:00 GMT")
        val news = latestNews(parseNews("<rss><channel>$items</channel></rss>"), Instant.parse("2027-01-02T10:00:00Z"))
        assertEquals(listOf(7, 6, 5, 4, 3).map { "Без світла $it" }, news.map { it.title })
        assertEquals("Сайт", news.first().source)
    }

    @Test fun everyRegionHasItsPlaces() = REGIONS.forEach { assertTrue(newsUrl(it).startsWith("https://news.google.com/")) }
}
