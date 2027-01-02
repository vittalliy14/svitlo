package ua.svitlo.app

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class SoundTest {
    @Test fun everyLoopIsAudibleAndHasNoClick() {
        Sound.entries.forEach { sound ->
            val loop = render(sound)
            assertEquals(RATE * 32, loop.size)
            val peak = loop.maxOf { abs(it.toInt()) }
            assertTrue("$sound is silent", peak > 10000)
            // The jump over the seam is no bigger than the jumps inside the loop.
            val widest = (1 until loop.size).maxOf { abs(loop[it] - loop[it - 1]) }
            assertTrue("$sound clicks", abs(loop[0] - loop[loop.size - 1]) <= widest)
        }
    }
}
