package ua.svitlo.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class StationToolsTest {
    private val stations = parseStations(File("src/main/assets/stations.json").readText()).stations

    @Test
    fun powersAndWeightsAreNumbers() {
        assertTrue(stations.all { it.ratedWatts >= 300 && it.kilograms > 1.0 })
    }

    @Test
    fun kettleNeedsAStrongStation() {
        val found = suitable(stations, listOf(LOADS.last()), 8)
        assertTrue(found.isNotEmpty() && found.all { it.ratedWatts >= 2000 })
        assertEquals(found.map { it.price }.sorted(), found.map { it.price })
    }

    @Test
    fun tooMuchFitsNothing() {
        assertTrue(suitable(stations, LOADS, 24).isEmpty())
    }
}
