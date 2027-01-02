package ua.svitlo.app

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Plays one loop at a time as media, and gives way to calls and other players. */
class Player(ctx: Context) {
    private val audio = ctx.getSystemService(AudioManager::class.java)
    private val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(attributes)
        .setOnAudioFocusChangeListener { if (it < 0) stop() }
        .build()
    private var track: AudioTrack? = null

    var playing by mutableStateOf<Sound?>(null)
        private set

    /** Minutes after which the sound switches itself off; 0 means never. */
    private val prefs = Store(ctx).prefs
    var minutes by mutableIntStateOf(prefs.getInt("relax_minutes", 15))
        private set

    fun timer(value: Int) {
        minutes = value
        prefs.edit().putInt("relax_minutes", value).apply()
    }

    fun play(sound: Sound, loop: ShortArray) {
        stop()
        audio.requestAudioFocus(focus)
        runCatching {
            val t = AudioTrack.Builder()
                .setAudioAttributes(attributes)
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(loop.size * 2)
                .build()
            t.write(loop, 0, loop.size)
            t.setLoopPoints(0, loop.size, -1)
            t.play()
            track = t
            playing = sound
        }
    }

    fun stop() {
        track?.release()
        track = null
        playing = null
        audio.abandonAudioFocusRequest(focus)
    }
}

@Composable
fun rememberPlayer(): Player {
    val ctx = LocalContext.current
    val player = remember { Player(ctx.applicationContext) }
    // A new sound or a new choice counts from the start.
    LaunchedEffect(player.playing, player.minutes) {
        if (player.playing != null && player.minutes > 0) {
            delay(player.minutes * 60_000L)
            player.stop()
        }
    }
    // Leaving the page ends the music.
    DisposableEffect(Unit) { onDispose { player.stop() } }
    return player
}

@Composable
fun RelaxSounds(player: Player) {
    val scope = rememberCoroutineScope()
    var preparing by remember { mutableStateOf<Job?>(null) }
    var chosen by remember { mutableStateOf<Sound?>(null) }

    Breathing()
    Text("Вимкнути звук через:", style = MaterialTheme.typography.titleSmall)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(10, 15, 30, 0).forEach { m ->
            FilterChip(player.minutes == m, { player.timer(m) }, { Text(if (m == 0) "Ні" else "$m хв") }, Modifier.weight(1f))
        }
    }
    Sound.entries.forEach { sound ->
        val on = player.playing == sound
        val waiting = chosen == sound && preparing?.isActive == true
        AccentCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(sound.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    Text(sound.about, style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.width(8.dp))
                Button(onClick = {
                    preparing?.cancel()
                    if (on || waiting) {
                        chosen = null
                        player.stop()
                    } else {
                        chosen = sound
                        player.stop()
                        preparing = scope.launch {
                            val loop = withContext(Dispatchers.Default) { render(sound) }
                            player.play(sound, loop)
                        }
                    }
                }) { Text(if (on) "■ Стоп" else if (waiting) "Готую…" else "▶ Слухати") }
            }
        }
    }
    AccentCard {
        Text("Як слухати", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Text("Сядьте або ляжте зручно, зробіть звук тихим і слухайте 10–15 хвилин. Дихайте повільно, " +
            "видих довший за вдих. Не слухайте із заплющеними очима за кермом чи там, де треба чути тривогу.")
        Text("Звук іде як музика: гучність змінюється кнопками телефону. Він зупиняється, коли ви виходите з цієї сторінки.",
            style = MaterialTheme.typography.bodySmall)
    }
}

/** A circle that grows while breathing in (4 s) and shrinks while breathing out (6 s). */
@Composable
private fun Breathing() {
    var running by remember { mutableStateOf(false) }
    var word by remember { mutableStateOf("") }
    val size = remember { Animatable(0.4f) }
    LaunchedEffect(running) {
        if (!running) {
            size.snapTo(0.4f)
            return@LaunchedEffect
        }
        while (true) {
            word = "Вдих"
            size.animateTo(1f, tween(4000, easing = LinearEasing))
            word = "Видих"
            size.animateTo(0.4f, tween(6000, easing = LinearEasing))
        }
    }
    val accent = MaterialTheme.colorScheme.primary
    AccentCard(spacing = 8.dp) {
        Text("Дихальна вправа", style = MaterialTheme.typography.titleMedium, color = accent)
        Text("Вдих на 4, видих на 6. Дихайте без напруження; якщо запаморочиться, зупиніться.",
            style = MaterialTheme.typography.bodySmall)
        Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val full = this.size.minDimension / 2
                drawCircle(accent.copy(alpha = .35f), full, style = Stroke(2.dp.toPx()))
                drawCircle(accent.copy(alpha = .45f), full * size.value)
            }
            if (running) Text(word, style = MaterialTheme.typography.headlineSmall)
        }
        Button(onClick = { running = !running }, modifier = Modifier.fillMaxWidth()) {
            Text(if (running) "■ Стоп" else "▶ Почати")
        }
    }
}
