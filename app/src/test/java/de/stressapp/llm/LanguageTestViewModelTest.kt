package de.stressapp.llm

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LanguageTestViewModelTest {
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private fun perfect(prompt: String): String =
        if ("Ja oder Nein" in prompt) (if (HINT_SAMPLES.first { "\"${it.text}\"" in prompt }.sign) "Ja" else "Nein")
        else (SAMPLES + NEW_SAMPLES).first { prompt.endsWith("Eintrag: \"${it.text}\"\nThemen:") }.expected.joinToString { it.label }.ifEmpty { "keins" }

    @Test fun `ein perfektes Modell erreicht die volle Zahl`() {
        val vm = LanguageTestViewModel(FakeModel(reply = ::perfect))
        vm.start()
        val end = vm.state.value as TestState.Finished
        assertEquals(92, Score.of(end.results).exact)
        val text = report(end, "Testgerät")
        assertTrue(text, text.contains("Bekannte Sätze: 16 von 16 genau richtig"))
        assertTrue(text, text.contains("Neue Sätze: 76 von 76 genau richtig"))
        assertTrue(text, text.contains("Ruhiger Hinweis: 16 von 16 Anzeichen erkannt, 0 von 18 Fehlalarme"))
    }

    @Test fun `die Saetze zum Hinweis erscheinen nie, auch nicht bei Fehlern`() {
        val vm = LanguageTestViewModel(FakeModel { if ("Ja oder Nein" in it) "Nein" else perfect(it) })
        vm.start()
        val text = report(vm.state.value as TestState.Finished, "x")
        assertTrue(text, text.contains("8 von 16 Anzeichen erkannt"))
        HINT_SAMPLES.forEach { assertFalse(it.text, it.text in text) }
    }

    @Test fun `laedt das Modell zuerst, wenn es fehlt`() {
        val model = FakeModel(LanguageModel.Status.NEEDS_DOWNLOAD) { "keins" }
        LanguageTestViewModel(model).start()
        assertTrue(model.downloaded)
    }

    @Test fun `eigener Satz nach dem Laden laesst den Test wieder zu`() {
        val vm = LanguageTestViewModel(FakeModel(LanguageModel.Status.NEEDS_DOWNLOAD) { "keins" })
        vm.tryOwn("Heute war es ruhig.")
        assertEquals("kein Thema", vm.own.value)
        assertEquals(TestState.Idle, vm.state.value)
    }

    @Test fun `ohne Modell gibt es eine klare Meldung`() {
        val vm = LanguageTestViewModel(FakeModel(LanguageModel.Status.UNAVAILABLE) { "" })
        vm.start()
        assertTrue(vm.state.value is TestState.Failed)
    }

    @Test fun `scheitert jede Anfrage, gibt es kein Ergebnis`() {
        val vm = LanguageTestViewModel(FakeModel { error("gesperrt") })
        vm.start()
        assertEquals("IllegalStateException: gesperrt", (vm.state.value as TestState.Failed).message)
    }

    @Test fun `einzelne Fehler stehen im Bericht`() {
        var n = 0
        val vm = LanguageTestViewModel(FakeModel { if (n++ == 0) error("kurz weg") else "keins" })
        vm.start()
        val text = report(vm.state.value as TestState.Finished, "x")
        assertTrue(text, text.contains("kurz weg"))
        assertFalse(text.contains("null"))
    }

    private class FakeModel(private var status: LanguageModel.Status = LanguageModel.Status.READY, val reply: (String) -> String) : LanguageModel {
        var downloaded = false
        override suspend fun status() = status
        override suspend fun download(onBytes: (Long) -> Unit) { downloaded = true; status = LanguageModel.Status.READY }
        override suspend fun name() = "Probe"
        override suspend fun answer(prompt: String) = reply(prompt)
        override fun close() = Unit
    }
}
