package ua.svitlo.app

import org.junit.Assert.*
import org.junit.Test

class ChecksTest {
    @Test fun releaseTags() {
        assertEquals(63, releaseNumber("v63"))
        assertEquals(0, releaseNumber("latest"))
    }

    @Test fun frostNeedsColdAndAnOutage() {
        assertEquals(-12, frostWarning(-12, true))
        assertNull(frostWarning(-12, false))
        assertNull(frostWarning(-9, true))
        assertNull(frostWarning(null, true))
    }

    @Test fun bagCheckComesAfterThreeMonths() {
        assertFalse(bagDue(0, 20000))
        assertFalse(bagDue(20000, 20089))
        assertTrue(bagDue(20000, 20090))
    }
}
