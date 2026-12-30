package de.stressapp.llm

import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.common.audio.AudioSource
import com.google.mlkit.genai.speechrecognition.SpeechRecognition
import com.google.mlkit.genai.speechrecognition.SpeechRecognizer
import com.google.mlkit.genai.speechrecognition.SpeechRecognizerOptions
import com.google.mlkit.genai.speechrecognition.SpeechRecognizerResponse
import com.google.mlkit.genai.speechrecognition.speechRecognizerOptions
import com.google.mlkit.genai.speechrecognition.speechRecognizerRequest
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.withContext

/** Macht Gesprochenes zu Text, austauschbar für Tests. Die Aufnahme bleibt auf dem Handy und wird nirgends gespeichert. */
interface Dictation {
    /** @param done false, solange sich dieses Stück noch ändern kann. Danach beginnt ein neues. */
    data class Heard(val text: String, val done: Boolean)

    suspend fun status(): LanguageModel.Status
    /** Lädt das Sprachpaket. Das macht ein Dienst des Handys, nicht diese App. */
    suspend fun download(onBytes: (Long) -> Unit)
    /** Hört zu, bis [stop] kommt oder niemand mehr sammelt. Danach ist das Mikrofon immer aus. */
    fun listen(): Flow<Heard>
    /** Beendet das Zuhören. Der letzte Text kommt noch über [listen]. */
    suspend fun stop()
}

/** Zuerst Gemini Nano, sonst die ältere Erkennung von Android. Beide arbeiten laut Google nur auf dem Gerät, eine Online-Erkennung ist hier nicht eingebaut. */
class OnDeviceDictation : Dictation {
    private val clients = listOf(SpeechRecognizerOptions.Mode.MODE_ADVANCED, SpeechRecognizerOptions.Mode.MODE_BASIC).map { mode ->
        lazy {
            SpeechRecognition.getClient(speechRecognizerOptions {
                locale = Locale.GERMANY
                preferredMode = mode
            })
        }
    }
    private var client: SpeechRecognizer? = null

    override suspend fun status(): LanguageModel.Status {
        for (candidate in clients) {
            val status = try {
                candidate.value.checkStatus()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                FeatureStatus.UNAVAILABLE
            }
            if (status == FeatureStatus.UNAVAILABLE) continue
            client = candidate.value
            return if (status == FeatureStatus.AVAILABLE) LanguageModel.Status.READY else LanguageModel.Status.NEEDS_DOWNLOAD
        }
        return LanguageModel.Status.UNAVAILABLE
    }

    override suspend fun download(onBytes: (Long) -> Unit) = client!!.download().collect { s ->
        when (s) {
            is DownloadStatus.DownloadProgress -> onBytes(s.totalBytesDownloaded)
            is DownloadStatus.DownloadFailed -> throw s.e
            else -> Unit
        }
    }

    override fun listen(): Flow<Dictation.Heard> = flow {
        val microphone = AudioSource.fromMic()
        try {
            client!!.startRecognition(speechRecognizerRequest { audioSource = microphone })
                .takeWhile { it !is SpeechRecognizerResponse.CompletedResponse }
                .collect {
                    when (it) {
                        is SpeechRecognizerResponse.PartialTextResponse -> emit(Dictation.Heard(it.text, done = false))
                        is SpeechRecognizerResponse.FinalTextResponse -> emit(Dictation.Heard(it.text, done = true))
                        is SpeechRecognizerResponse.ErrorResponse -> throw it.e
                        else -> Unit
                    }
                }
        } finally {
            withContext(NonCancellable) { runCatching { client!!.stopRecognition() } }
            microphone.close()
        }
    }

    override suspend fun stop() = client!!.stopRecognition()
}
