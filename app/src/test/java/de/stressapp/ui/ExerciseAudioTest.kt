package de.stressapp.ui

import android.app.Application
import android.media.AudioManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowMediaPlayer

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class ExerciseAudioTest {
    @Test fun `waehrend eines Anrufs wartet kein Schritt auf die Stimme, danach spricht sie wieder`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        ShadowMediaPlayer.setMediaInfoProvider { ShadowMediaPlayer.MediaInfo(1000, 0) }
        val manager = shadowOf(context.getSystemService(AudioManager::class.java))
        val audio = ExerciseAudio(context) {}

        manager.setNextFocusRequestResponse(AudioManager.AUDIOFOCUS_REQUEST_FAILED)
        audio.say(listOf("muskeln_01_titel.ogg"))
        assertTrue("Die Aufnahme fehlt", audio.speaking)
        audio.play()
        assertFalse(audio.speaking)
        audio.say(listOf("muskeln_02_titel.ogg"))
        assertFalse(audio.speaking)

        manager.setNextFocusRequestResponse(AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
        audio.say(listOf("muskeln_03_titel.ogg"))
        assertTrue(audio.speaking)
        audio.release()
    }
}
