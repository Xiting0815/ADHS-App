package de.stressapp.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.stressapp.domain.BoxCatalog
import de.stressapp.domain.Effect
import de.stressapp.domain.Packed
import de.stressapp.domain.Place
import de.stressapp.domain.Sense
import de.stressapp.domain.Strength
import de.stressapp.domain.Thing

private val Strength.text get() = if (this == Strength.ALWAYS) "bei jedem Stress" else "bei Stress $label"

@Composable
fun BoxScreen(state: UiState, vm: AppViewModel) = DetailFrame("Skills", vm::back) {
    val packed = state.box.associateBy { it.id }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Heading("Meine Skill-Box", large = true)
        Body("Eine kleine Tasche mit Dingen, die deine Sinne ansprechen. Tipp an, was du hast. Bei Stress nennt dir die App das passende Teil.", large = true)
    }
    if (packed.isNotEmpty()) Column {
        SubHeading("In deiner Box")
        state.box.forEach { ThingRow(it.thing, "${it.place.label}, ${status(it, state)}", vm) }
    } else InfoCard(accent = true) {
        SubHeading("Fünf Dinge reichen für den Anfang")
        Body(BoxCatalog.starter.joinToString(", ") { it.name } + ".")
    }
    Column {
        SubHeading(if (packed.isEmpty()) "Was hast du davon?" else "Was du noch dazulegen kannst")
        // Die fünf für den Anfang stehen oben.
        (BoxCatalog.starter + BoxCatalog.all).distinct().filter { it.id !in packed }.forEach { ThingRow(it, "${it.sense.label}, ${it.strength.text}", vm) }
        LinkRow("Etwas Eigenes", "Zum Beispiel etwas aus deiner Therapie", Icons.Pen) { vm.open(Screen.OwnThing) }
    }
}

private fun status(p: Packed, state: UiState): String = Effect.of(state.outcomes, p.id).let { if (!p.tried) "noch ausprobieren" else if (it.count == 0) "ausprobiert" else it.short }

@Composable
private fun ThingRow(thing: Thing, detail: String, vm: AppViewModel) {
    LinkRow(thing.name, detail, Icons.sense(thing.sense)) { vm.open(Screen.BoxThing(thing.id)) }
    Lines()
}

private const val NOT_THERE = "Habe ich nicht"

@Composable
fun ThingScreen(s: Screen.BoxThing, state: UiState, vm: AppViewModel) {
    val packed = state.box.firstOrNull { it.id == s.id }
    val thing = packed?.thing ?: BoxCatalog[s.id] ?: state.things[s.id]
    DetailFrame("Skill-Box", vm::back) {
        if (thing == null) return@DetailFrame
        Badge(Icons.sense(thing.sense), 72.dp)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Heading(thing.name, large = true)
            Body("${thing.sense.label}, ${thing.strength.text}", muted = true)
        }
        Body(thing.how, large = true)
        if (thing.caution != null) InfoCard(outlined = true) {
            SubHeading("Achte darauf")
            Body(thing.caution)
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SubHeading("Wo ist es?")
            Chips(Place.entries.map { it.label } + NOT_THERE, listOf(packed?.place?.label ?: NOT_THERE), single = true) { label -> vm.pack(s.id, Place.entries.firstOrNull { it.label == label }) }
        }
        when {
            packed == null -> Unit
            !packed.tried -> InfoCard(accent = true) {
                SubHeading("Probier es einmal in Ruhe aus")
                Body("Erst danach schlägt die App es dir vor. Fühlt es sich nicht gut an, tipp auf „$NOT_THERE“.")
                LineButton("Ausprobiert, tut gut", { vm.triedThing(s.id) }, icon = Icons.Check)
            }
            else -> InfoCard { Body(Effect.of(state.outcomes, s.id).let { if (it.count == 0) "Ausprobiert. Ob es dir bei Stress hilft, misst die App, sobald du es nutzt." else it.text }) }
        }
    }
}

@Composable
fun OwnThingScreen(vm: AppViewModel) {
    var name by rememberSaveable { mutableStateOf("") }
    var sense by rememberSaveable { mutableStateOf(Sense.TOUCH) }
    var strength by rememberSaveable { mutableStateOf(Strength.FROM_4) }
    var place by rememberSaveable { mutableStateOf(Place.BAG) }
    DetailFrame("Skill-Box", vm::back, actions = { MainButton("In die Box legen", { vm.addOwn(name, sense, strength, place) }) }) {
        Heading("Etwas Eigenes")
        OutlinedTextField(name, { name = it.take(40) }, Modifier.fillMaxWidth(), label = { Text("Was ist es?") }, singleLine = true)
        Pick("Welcher Sinn?", Sense.entries, sense, { it.label }) { sense = it }
        Pick("Bei welchem Stress?", listOf(Strength.MILD, Strength.FROM_4, Strength.FROM_7, Strength.ALWAYS), strength, { it.label }) { strength = it }
        Pick("Wo ist es?", Place.entries, place, { it.label }) { place = it }
        InfoCard(outlined = true) {
            SubHeading("Achte darauf")
            Body("Nimm nichts, das wehtut oder die Haut verletzt. Ammoniak und Wärmepflaster besprich vorher in deiner Behandlung oder in der Apotheke.")
        }
    }
}

@Composable
private fun <T> Pick(title: String, options: List<T>, picked: T, label: (T) -> String, onPick: (T) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    SubHeading(title)
    Chips(options.map(label), listOf(label(picked)), single = true) { l -> onPick(options.first { label(it) == l }) }
}
