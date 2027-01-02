package ua.svitlo.app

import java.io.ByteArrayOutputStream
import java.io.InputStream

/** Far more than any answer the app expects; a broken or hostile server must not fill the memory. */
private const val MAX_ANSWER = 5 * 1024 * 1024

/** The whole answer as text; throws when it is longer than [max] bytes. */
fun InputStream.readLimited(max: Int = MAX_ANSWER): String {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val n = read(buffer)
        if (n < 0) return out.toString("UTF-8")
        require(out.size() + n <= max) { "answer too long" }
        out.write(buffer, 0, n)
    }
}
