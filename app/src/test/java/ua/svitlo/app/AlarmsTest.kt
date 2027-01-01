package ua.svitlo.app

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class AlarmsTest {
    private val oblasts = parseOblasts(File("src/main/assets/oblasts.txt").readText())

    @Test fun readsStates() {
        val map = parseAlarms("""{"states":{"Вінницька область":{"alertnow":false},"м. Київ":{"alertnow":true},"X":{}}}""")
        assertEquals(mapOf("Вінницька область" to false, "м. Київ" to true), map)
    }

    @Test(expected = Exception::class) fun emptyAnswerRejected() { parseAlarms("""{"states":{}}""") }

    @Test fun allRegionsPresentCitiesOnTop() {
        assertEquals(27, oblasts.size)
        assertEquals(setOf("м. Київ", "Севастополь"), oblasts.takeLast(2).map { it.name }.toSet())
        val kyiv = oblasts.first { it.name == "м. Київ" }
        val (x, y) = kyiv.rings[0].let { r -> r.map { it.first }.average().toFloat() to r.map { it.second }.average().toFloat() }
        assertEquals("м. Київ", oblasts.last { it.contains(x, y) }.name)
    }
}
