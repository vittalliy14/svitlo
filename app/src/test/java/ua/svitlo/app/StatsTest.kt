package ua.svitlo.app

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class StatsTest {
    private val today = LocalDate.of(2027, 1, 10)

    @Test fun weekCountsOnlyItsDays() {
        val history = mapOf(today to 240, today.minusDays(6) to 480, today.minusDays(7) to 600, today.plusDays(1) to 60)
        val week = summary(history, today, 7)
        assertEquals(2, week.days)
        assertEquals(720, week.total)
        assertEquals(360, week.average)
        assertEquals(75, week.light)
        assertEquals(today.minusDays(6) to 480, week.longest)
    }

    @Test fun noData() = assertEquals(Summary(0, 0, null), summary(emptyMap(), today, 7))
}
