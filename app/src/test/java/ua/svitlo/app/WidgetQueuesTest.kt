package ua.svitlo.app

import org.junit.Assert.*
import org.junit.Test

class WidgetQueuesTest {
    private val a = Queue("dnipro", "13.1")
    private val b = Queue("dnipro", "15.1")
    private val c = Queue("cek", "1.1")
    private val added = listOf(a, b, c)

    @Test fun tickedQueuesOfBothSuppliers() = assertEquals(listOf(a, c), widgetChoice(listOf("cek:1.1", "dnipro:13.1"), "", added, "dnipro"))

    @Test fun nothingTickedShowsHomeQueues() = assertEquals(listOf(a, b), widgetChoice(listOf(""), "", added, "dnipro"))

    @Test fun oldSingleChoiceIsKept() = assertEquals(listOf(b), widgetChoice(listOf(""), "15.1", added, "dnipro"))

    @Test fun removedQueueIsForgotten() = assertEquals(listOf(c), widgetChoice(listOf("dnipro:9.9"), "", added, "cek"))
}
