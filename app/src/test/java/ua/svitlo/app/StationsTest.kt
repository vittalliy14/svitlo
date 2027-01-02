package ua.svitlo.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class StationsTest {
    @Test
    fun bundledListIsReadable() {
        val list = parseStations(File("src/main/assets/stations.json").readText())
        assertEquals(12, list.stations.size)
        assertTrue(list.stations.all { it.price in it.priceLow..it.priceHigh })
        assertEquals(list.stations.map { it.wattHours }.sorted(), list.stations.map { it.wattHours })
    }

    @Test(expected = Exception::class)
    fun emptyListIsRefused() {
        parseStations("""{"updated":"2027-01-01","stations":[]}""")
    }
}
