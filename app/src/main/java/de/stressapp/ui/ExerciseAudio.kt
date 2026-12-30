package de.stressapp.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.core.content.ContextCompat
import java.io.IOException

/** Ton einer Übung. In Tests steht hier ein stummer Ersatz. */
interface ExerciseSound {
    /** Wahr, solange der aktuelle Satz noch nicht zu Ende gesprochen ist. */
    val speaking: Boolean
    fun say(files: List<String>)
    fun play()
    fun pause()
    fun release()
}

/** Baut den Ton. Der übergebene Aufruf meldet Unterbrechungen wie Anrufe oder gezogene Kopfhörer. */
val LocalExerciseSound = staticCompositionLocalOf<(Context, () -> Unit) -> ExerciseSound> { ::ExerciseAudio }

/** Stimme und leise Musik aus den mitgelieferten Dateien. Fehlt der Ton, läuft die Übung trotzdem weiter. */
class ExerciseAudio(private val context: Context, private val onInterrupted: () -> Unit) : ExerciseSound {
    override var speaking by mutableStateOf(false)
        private set

    private val manager = context.getSystemService(AudioManager::class.java)
    private val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(attributes)
        .setWillPauseWhenDucked(true)
        .setOnAudioFocusChangeListener { change -> if (change < 0) onInterrupted() }
        .build()

    // Kopfhörer weg: sofort still, damit niemand mithört.
    private val unplugged = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = onInterrupted()
    }

    private val music = open("musik.ogg")?.apply {
        isLooping = true
        setVolume(MUSIC_VOLUME, MUSIC_VOLUME)
    }
    private var voice: MediaPlayer? = null
    private var queue = emptyList<String>()
    private var playing = false

    /** Android hat den Ton verweigert, etwa während eines Anrufs. Der nächste Satz versucht es wieder. */
    private var denied = false

    init {
        ContextCompat.registerReceiver(context, unplugged, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun say(files: List<String>) {
        queue = files
        next()
        if (denied) play()
    }

    private fun next() {
        voice?.release()
        voice = queue.firstOrNull()?.let { open("stimme/$it") }?.apply { setOnCompletionListener { next() } }
        queue = queue.drop(1)
        speaking = voice != null
        if (playing) voice?.start()
    }

    override fun play() {
        if (playing) return
        // Während eines Anrufs gibt Android den Ton nicht frei. Dann läuft die Übung still weiter.
        if (manager.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            denied = true
            queue = emptyList()
            next()
            return
        }
        denied = false
        playing = true
        music?.start()
        voice?.start()
    }

    override fun pause() {
        denied = false
        if (!playing) return
        playing = false
        music?.pause()
        voice?.pause()
        manager.abandonAudioFocusRequest(focus)
    }

    override fun release() {
        pause()
        music?.release()
        voice?.release()
        voice = null
        context.unregisterReceiver(unplugged)
    }

    private fun open(file: String): MediaPlayer? = try {
        context.assets.openFd(file).use { fd ->
            MediaPlayer().apply {
                setAudioAttributes(attributes)
                setDataSource(fd)
                prepare()
            }
        }
    } catch (_: IOException) {
        null
    }

    private companion object {
        /** 18 dB unter der Stimme, wie in der ausgesuchten Hörprobe. */
        const val MUSIC_VOLUME = 0.13f
    }
}
