package de.stressapp.llm

import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.common.GenAiException
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import kotlinx.coroutines.delay

/** Zugang zu einem Sprachmodell, austauschbar für Tests. */
interface LanguageModel {
    enum class Status { READY, NEEDS_DOWNLOAD, UNAVAILABLE }

    suspend fun status(): Status
    /** Lädt das Modell. Das macht der Systemdienst AICore, nicht diese App. */
    suspend fun download(onBytes: (Long) -> Unit)
    suspend fun name(): String
    suspend fun answer(prompt: String): String
    fun close()
}

class GeminiNano : LanguageModel {
    private val client by lazy { Generation.getClient() }

    override suspend fun status() = when (client.checkStatus()) {
        FeatureStatus.AVAILABLE -> LanguageModel.Status.READY
        FeatureStatus.DOWNLOADABLE, FeatureStatus.DOWNLOADING -> LanguageModel.Status.NEEDS_DOWNLOAD
        else -> LanguageModel.Status.UNAVAILABLE
    }

    override suspend fun download(onBytes: (Long) -> Unit) = client.download().collect { s ->
        when (s) {
            is DownloadStatus.DownloadProgress -> onBytes(s.totalBytesDownloaded)
            is DownloadStatus.DownloadFailed -> throw s.e
            else -> Unit
        }
    }

    override suspend fun name(): String = client.getBaseModelName()

    override suspend fun answer(prompt: String): String {
        val request = generateContentRequest(TextPart(prompt)) {
            temperature = 0f
            topK = 1
            seed = 1
            maxOutputTokens = 60
        }
        repeat(RETRIES) {
            try {
                return text(request)
            } catch (e: GenAiException) {
                // Der Systemdienst begrenzt Anfragen pro App. Dann kurz warten und noch einmal.
                delay((e.retryDelay.toMillis()).coerceIn(1_000L, 10_000L))
            }
        }
        return text(request)
    }

    private suspend fun text(request: com.google.mlkit.genai.prompt.GenerateContentRequest) =
        client.generateContent(request).candidates.firstOrNull()?.text.orEmpty()

    override fun close() = client.close()

    private companion object { const val RETRIES = 2 }
}
