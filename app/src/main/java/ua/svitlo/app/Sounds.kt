package ua.svitlo.app

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

/** Calm sounds made on the phone itself: no recordings, no internet. */
enum class Sound(val title: String, val about: String) {
    MELODY("Спокійна мелодія", "Повільні м'які акорди"),
    WAVES("Морські хвилі", "Прибій, що накочує й відходить"),
    RAIN("Тихий дощ", "Рівний шум із краплями")
}

const val RATE = 22050
private const val SECONDS = 32

/** One loop, 32 seconds long, whose end runs smoothly into its beginning. */
fun render(sound: Sound): ShortArray {
    val size = RATE * SECONDS
    val out = FloatArray(size)
    val random = Random(7)
    when (sound) {
        Sound.MELODY -> melody(out)
        Sound.WAVES -> {
            val noise = lowPass(FloatArray(size) { random.nextFloat() * 2 - 1 }, 0.08f)
            // Four waves in the loop, each of eight seconds.
            for (i in 0 until size) {
                val swell = (0.5 - 0.5 * cos(2 * PI * 4 * i / size)).toFloat()
                out[i] = noise[i] * (0.12f + 0.88f * swell * swell)
            }
        }
        Sound.RAIN -> {
            val noise = lowPass(FloatArray(size) { random.nextFloat() * 2 - 1 }, 0.35f)
            for (i in 0 until size) out[i] = noise[i] * 0.6f
            repeat(SECONDS * 14) {
                val start = random.nextInt(size)
                val pitch = 900 + random.nextInt(1600)
                val loud = 0.03f + random.nextFloat() * 0.09f
                for (n in 0 until RATE / 40) {
                    out[(start + n) % size] += loud * exp(-n / (RATE * 0.005f)) * sin(2 * PI * pitch * n / RATE).toFloat()
                }
            }
        }
    }
    val peak = out.fold(0f) { top, v -> max(top, abs(v)) }
    return ShortArray(size) { (out[it] / peak * 0.6f * Short.MAX_VALUE).toInt().toShort() }
}

/** Runs twice round the loop, so that the filter meets itself at the seam. */
private fun lowPass(input: FloatArray, k: Float): FloatArray {
    val out = FloatArray(input.size)
    var y = 0f
    repeat(2) { for (i in input.indices) { y += k * (input[i] - y); out[i] = y } }
    return out
}

private fun melody(out: FloatArray) {
    // C, A minor, F and G, eight seconds each; the higher notes come one after another.
    val chords = listOf(
        listOf(130.81, 196.00, 329.63, 392.00, 523.25),
        listOf(110.00, 164.81, 261.63, 329.63, 440.00),
        listOf(87.31, 174.61, 261.63, 349.23, 440.00),
        listOf(98.00, 196.00, 293.66, 392.00, 493.88)
    )
    chords.forEachIndexed { c, chord ->
        chord.forEachIndexed { n, pitch ->
            val start = RATE * (c * 8) + RATE * n * 3 / 4
            val length = RATE * 7
            for (i in 0 until length) {
                // Rises slowly and dies away; what passes the end goes on at the beginning.
                val t = i.toFloat() / length
                val loud = (sin(PI * t).toFloat()) * exp(-2f * t) * if (n < 2) 0.5f else 0.35f
                val angle = 2 * PI * pitch * i / RATE
                out[(start + i) % out.size] += loud * (sin(angle) + 0.25 * sin(2 * angle)).toFloat()
            }
        }
    }
}
