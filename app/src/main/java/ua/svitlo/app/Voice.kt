package ua.svitlo.app

import android.content.Context
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import java.time.ZonedDateTime
import java.util.Locale

const val PHRASE_OFF = "Світло вимкнено"
const val PHRASE_ON = "Світло увімкнено"

/**
 * Says [phrase] with the phone's speech engine, at notification volume, so silent mode mutes it.
 * False if there is no engine or no Ukrainian voice. Must finish within a broadcast's time limit.
 */
suspend fun speak(ctx: Context, phrase: String): Boolean {
    val ready = CompletableDeferred<Boolean>()
    val done = CompletableDeferred<Boolean>()
    val tts = TextToSpeech(ctx.applicationContext) { ready.complete(it == TextToSpeech.SUCCESS) }
    return try {
        withTimeoutOrNull(8000) {
            if (!ready.await() || tts.setLanguage(Locale("uk", "UA")) < TextToSpeech.LANG_AVAILABLE) false
            else {
                tts.setAudioAttributes(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
                )
                tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {}
                    override fun onDone(id: String?) { done.complete(true) }
                    @Deprecated("Deprecated in Java")
                    override fun onError(id: String?) { done.complete(false) }
                })
                if (tts.speak(phrase, TextToSpeech.QUEUE_FLUSH, null, "power") != TextToSpeech.SUCCESS) false
                else done.await()
            }
        } ?: false
    } finally {
        tts.shutdown()
    }
}

/**
 * True once for each outage that has just begun (or, with [on], just ended) by the schedule
 * in one of [groups]. Synchronized: two alarms may arrive together.
 */
@Synchronized
fun switched(store: Store, source: String, s: Schedule, groups: List<String>, now: ZonedDateTime, on: Boolean): Boolean {
    val start = now.withMinute(if (now.minute < 30) 0 else 30).withSecond(0).withNano(0)
    // A phone that woke much later should not announce an old switch.
    if (now.isAfter(start.plusMinutes(10))) return false
    var result = false
    for (group in groups) {
        if (!(if (on) s.startsOn(group, start) else s.startsOff(group, start))) continue
        val key = "spoken${if (on) " on" else ""} $source $group"
        if (store.prefs.getLong(key, 0) == start.toEpochSecond()) continue
        store.prefs.edit().putLong(key, start.toEpochSecond()).apply()
        result = true
    }
    return result
}
