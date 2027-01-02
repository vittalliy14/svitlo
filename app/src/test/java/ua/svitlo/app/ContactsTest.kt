package ua.svitlo.app

import org.junit.Assert.*
import org.junit.Test

class ContactsTest {
    @Test fun phoneKeepsDigitsAndLeadingPlus() {
        assertEquals("+380501234567", cleanPhone("+38 (050) 123-45-67"))
        assertEquals("0501", cleanPhone("05+01"))
    }

    @Test fun notesSkipCommentsAndOldVersions() {
        assertEquals("Версія 2\n• б\n\nВерсія 1\n• а", newestNotes("# note\nВерсія 2\n• б\n\nВерсія 1\n• а\n\nВерсія 0\n• в", 2))
    }
}
