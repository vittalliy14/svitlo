package ua.svitlo.app

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class ScheduleTest {
    private val s = Schedule.parse(javaClass.getResource("/sample.json")!!.readText())
    private fun at(h: Int, m: Int = 0) = LocalDateTime.of(2027, 1, 1, h, m)

    @Test fun readsRealDay() {
        assertEquals(listOf("1.1", "3.1"), s.groups())
        assertEquals(Power.OFF, s.at("3.1", at(6)))
        assertEquals(Power.ON, s.at("3.1", at(10)))
        assertEquals(Power.OFF, s.at("3.1", at(23, 59)))
    }

    @Test fun outagePeriods() {
        assertEquals(
            listOf(Period(12, 20, Power.OFF), Period(40, 48, Power.OFF)),
            periods(s.slots("3.1", LocalDate.of(2027, 1, 1)))
        )
        assertEquals("16:30", slotTime(33))
        assertEquals("24:00", slotTime(48))
    }

    @Test fun emergencyFlag() {
        val text = javaClass.getResource("/sample.json")!!.readText()
        assertFalse(s.emergency)
        assertTrue(Schedule.parse(text.replace("\"emergency\": false", "\"emergency\": true")).emergency)
    }

    @Test fun backupSourceNoteHidden() = assertNull(s.notice)

    @Test fun halfHour() {
        assertEquals(Power.ON, s.at("1.1", at(16, 29)))
        assertEquals(Power.OFF, s.at("1.1", at(16, 30)))
    }

    @Test fun nextChange() {
        val (time, to) = s.nextChange("3.1", at(15, 29).atZone(KYIV))!!
        assertEquals(at(20), time.toLocalDateTime())
        assertEquals(Power.OFF, to)
    }

    @Test fun tomorrowUnknownIsNeverOn() {
        assertTrue(s.slots("3.1", LocalDate.of(2027, 1, 2)).all { it == Power.UNKNOWN })
        val (time, to) = s.nextChange("3.1", at(23).atZone(KYIV))!!
        assertEquals(LocalDateTime.of(2027, 1, 2, 0, 0), time.toLocalDateTime())
        assertEquals(Power.UNKNOWN, to)
    }

    @Test fun outageStartIsAnnouncedOnlyAtTheSwitch() {
        assertTrue(s.startsOff("1.1", at(16, 30).atZone(KYIV)))
        assertFalse(s.startsOff("1.1", at(17).atZone(KYIV)))
        assertFalse(s.startsOff("3.1", at(10).atZone(KYIV)))
    }

    @Test fun powerReturnIsAnnouncedOnlyAtTheSwitch() {
        val slots = List(48) { if (it in 20 until 24) Power.OFF else Power.ON }
        val day = at(0).toLocalDate()
        val one = Schedule(mapOf(day to mapOf("1.1" to slots)), java.time.Instant.EPOCH, false, null)
        assertTrue(one.startsOn("1.1", at(12).atZone(KYIV)))
        assertFalse(one.startsOn("1.1", at(12, 30).atZone(KYIV)))
        assertFalse(one.startsOn("1.1", at(10).atZone(KYIV)))
    }

    @Test fun missingGroup() = assertEquals(Power.UNKNOWN, s.at("3.2", at(12)))

    @Test fun regionWithoutScheduleStillListsGroups() {
        val empty = Schedule.parse(
            """{"lastUpdated":"2027-01-01T00:00:00Z","fact":{"data":{}},"preset":{"sch_names":{"GPV1.1":"a","GPV1.2":"b"}}}"""
        )
        assertEquals(listOf("1.1", "1.2"), empty.groups())
        assertEquals(Power.UNKNOWN, empty.at("1.1", at(12)))
        assertNull(empty.nextChange("1.1", at(12).atZone(KYIV)))
    }

    @Test(expected = Exception::class) fun brokenFileRejected() { Schedule.parse("{}") }
}
