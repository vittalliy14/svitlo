package ua.svitlo.app

import org.junit.Assert.*
import org.junit.Test

class ExtrasTest {
    @Test fun quietAtNightOnly() {
        assertTrue(isQuietHour(23))
        assertTrue(isQuietHour(6))
        assertFalse(isQuietHour(7))
        assertFalse(isQuietHour(22))
        assertTrue(isQuietHour(13, 12, 14))
        assertFalse(isQuietHour(14, 12, 14))
        assertFalse(isQuietHour(5, 5, 5))
    }

    @Test fun onlyKnownDaysCountAsChanged() {
        val old = mapOf("2027-01-02" to "00", "2027-01-03" to "11")
        assertEquals(listOf("2027-01-02"), changedDays(old, mapOf("2027-01-02" to "01", "2027-01-03" to "11")))
        assertEquals(emptyList<String>(), changedDays(emptyMap(), old))
    }

    @Test fun outagesAsOneLine() {
        val slots = List(48) { if (it in 32 until 36) Power.OFF else Power.ON }
        assertEquals("16:00–18:00", outageLine(slots))
        assertEquals(120, offMinutes(slots))
        assertEquals("немає даних", outageLine(List(48) { Power.UNKNOWN }))
    }
}
