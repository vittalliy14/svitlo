package ua.svitlo.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class StationToolsTest {
    private val stations = parseStations(File("src/main/assets/stations.json").readText()).stations

    private val kettle = Load("Електрочайник", 2000, 0.25)

    @Test
    fun powersAndWeightsAreNumbers() {
        assertTrue(stations.all { it.ratedWatts >= 300 && it.kilograms > 1.0 })
    }

    @Test
    fun betterValueIsMarked() {
        assertEquals(0, better(12.0, 18.0, lower = true))
        assertEquals(1, better(286.0, 288.0))
        assertEquals(-1, better(22.0, 22.0))
        assertEquals(-1, better(null, 10.0))
        assertEquals(3000.0, firstNumber("понад 3000 до 80 %")!!, 0.0)
    }

    @Test
    fun kettleNeedsAStrongStation() {
        val found = suitable(stations, listOf(kettle), 8)
        assertTrue(found.isNotEmpty() && found.all { it.ratedWatts >= 2000 })
        assertEquals(found.map { it.price }.sorted(), found.map { it.price })
    }

    @Test
    fun tooMuchFitsNothing() {
        assertTrue(suitable(stations, listOf(kettle, Load("Обігрівач", 2500)), 24).isEmpty())
    }
}
