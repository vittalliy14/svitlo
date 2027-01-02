package ua.svitlo.app

import org.junit.Assert.*
import org.junit.Test

class NetTest {
    @Test fun readsTextWithinTheLimit() = assertEquals("світло", "світло".byteInputStream().readLimited())

    @Test fun refusesATooLongAnswer() {
        assertThrows(IllegalArgumentException::class.java) { ByteArray(20).inputStream().readLimited(max = 10) }
    }

    @Test fun refusesNewsWithADocumentType() {
        assertThrows(IllegalArgumentException::class.java) { parseNews("<!DOCTYPE rss [<!ENTITY a \"b\">]><rss/>") }
    }
}
