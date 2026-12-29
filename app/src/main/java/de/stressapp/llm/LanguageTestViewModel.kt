package de.stressapp.llm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlin.time.measureTimedValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface TestState {
    data object Idle : TestState
    data class Downloading(val megabytes: Long) : TestState
    data class Running(val done: Int, val total: Int) : TestState
    data class Finished(val model: String, val results: List<CaseResult>) : TestState
    data class Failed(val message: String) : TestState
}

class LanguageTestViewModel(private val model: LanguageModel = GeminiNano()) : ViewModel() {
    private val _state = MutableStateFlow<TestState>(TestState.Idle)
    val state = _state.asStateFlow()

    /** Ergebnis für den eigenen Satz. Weder Satz noch Ergebnis werden gespeichert. */
    private val _own = MutableStateFlow<String?>(null)
    val own = _own.asStateFlow()

    fun start() {
        if (_state.value is TestState.Running || _state.value is TestState.Downloading) return
        viewModelScope.launch {
            _state.value = TestState.Running(0, SAMPLES.size)
            _state.value = try { run() } catch (e: CancellationException) { throw e } catch (e: Exception) { TestState.Failed(describe(e)) }
        }
    }

    private suspend fun run(): TestState {
        if (!prepare()) return TestState.Failed("Dieses Handy bietet das Sprachmodell gerade nicht an.")
        val results = SAMPLES.mapIndexed { i, sample ->
            _state.value = TestState.Running(i, SAMPLES.size)
            check(sample)
        }
        // Scheitert jede einzelne Anfrage, ist das ein Fehler und kein Messergebnis.
        results.first().error?.let { first -> if (results.all { it.error != null }) return TestState.Failed(first) }
        return TestState.Finished(model.name(), results)
    }

    private suspend fun prepare(): Boolean = when (model.status()) {
        LanguageModel.Status.READY -> true
        LanguageModel.Status.UNAVAILABLE -> false
        LanguageModel.Status.NEEDS_DOWNLOAD -> {
            _state.value = TestState.Downloading(0)
            try { model.download { _state.value = TestState.Downloading(it / 1_000_000) } } finally { _state.value = TestState.Idle }
            model.status() == LanguageModel.Status.READY
        }
    }

    private suspend fun check(sample: Sample): CaseResult = try {
        val (answer, time) = measureTimedValue { model.answer(themePrompt(sample.text)) }
        CaseResult(sample, parseThemes(answer), time.inWholeMilliseconds)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        CaseResult(sample, null, 0, describe(e))
    }

    fun tryOwn(text: String) {
        if (text.isBlank()) return
        viewModelScope.launch {
            _own.value = "Einen Moment …"
            _own.value = try {
                if (prepare()) label(parseThemes(model.answer(themePrompt(text.trim())))) else "Das Sprachmodell ist nicht verfügbar."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                "Fehler: ${describe(e)}"
            }
        }
    }

    override fun onCleared() {
        try { model.close() } catch (_: Exception) { /* War nie geöffnet. */ }
    }

    private fun describe(e: Exception) = "${e.javaClass.simpleName}: ${e.message ?: "ohne Beschreibung"}"
}

fun label(themes: Set<Theme>?): String = when {
    themes == null -> "Antwort nicht lesbar"
    themes.isEmpty() -> "kein Thema"
    else -> themes.sorted().joinToString(", ") { it.label }
}

/** Text zum Weitergeben. Er enthält nur die erfundenen Testsätze. */
fun report(finished: TestState.Finished, device: String): String = buildString {
    val model = Score.of(finished.results)
    val words = Score.of(SAMPLES.map { CaseResult(it, WordList.themes(it.text), 0) })
    val times = finished.results.filter { it.error == null }.map { it.millis }
    appendLine("Test des Sprachmodells, $device, Modell ${finished.model}")
    appendLine("Sprachmodell: ${model.exact} von ${model.total} genau richtig, ${model.missed} übersehen, ${model.extra} zu viel, ${model.unreadable} nicht lesbar")
    appendLine("Wortliste: ${words.exact} von ${words.total} genau richtig, ${words.missed} übersehen, ${words.extra} zu viel")
    if (times.isNotEmpty()) appendLine("Dauer je Eintrag: im Mittel ${times.average().toLong()} ms, höchstens ${times.max()} ms")
    finished.results.filter { it.found != it.sample.expected }.forEach {
        appendLine("- „${it.sample.text}“ Erwartet: ${label(it.sample.expected)}. Gefunden: ${it.error ?: label(it.found)}.")
    }
}
