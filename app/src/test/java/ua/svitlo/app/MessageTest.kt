package ua.svitlo.app

import org.junit.Assert.assertEquals
import org.junit.Test

class MessageTest {
    @Test fun linkUsesDots() = assertEquals(
        "Допоможіть (03:00)\nДе я (±12 м): https://maps.google.com/?q=48.465000,35.046000",
        messageText("Допоможіть ", "03:00", Place(48.465, 35.046, 12))
    )

    @Test fun withoutPlaceOnlyTheText() = assertEquals("Я в безпеці (03:00)", messageText("Я в безпеці", "03:00", null))
}
