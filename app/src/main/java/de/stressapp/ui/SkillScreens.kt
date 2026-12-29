package de.stressapp.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.stressapp.domain.Band
import de.stressapp.domain.BoxCatalog
import de.stressapp.domain.Effect
import de.stressapp.domain.Module
import de.stressapp.domain.Skill
import de.stressapp.domain.SkillCatalog

@Composable
fun SkillsScreen(state: UiState, vm: AppViewModel, scroll: ScrollState) = TabFrame("Skills", scroll, "Übungen gegen Stress, mit Stimme und Musik") {
    InfoCard(accent = true) {
        SubHeading("Meine Skillskette")
        Body("Bei Stress ab 7 führt dich die App nacheinander durch:")
        state.settings.chain.forEachIndexed { i, id -> ChainStep(i + 1, if (id == BoxCatalog.CHAIN_ID) state.chainThing?.let { "${it.thing.name} aus der Skill-Box" } ?: state.name(id) else state.name(id)) }
        MainButton("Jetzt starten", vm::startChainNow, icon = Icons.Play)
        LineButton("Kette ändern", { vm.open(Screen.ChainEdit) })
    }
    InfoCard {
        val names = state.box.map { it.thing.name }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Badge(Icons.Box)
            SubHeading("Meine Skill-Box")
        }
        Body(if (names.isEmpty()) "Gegenstände für deine Tasche, zum Beispiel ein Igelball oder ein scharfes Bonbon. Die App nennt sie dir, wenn du sie brauchst." else "Dabei: ${names.joinToString(", ")}.")
        LineButton(if (names.isEmpty()) "Skill-Box packen" else "Skill-Box öffnen", { vm.open(Screen.Box) })
    }
    Module.entries.forEach { module ->
        Column {
            SubHeading(module.label)
            Body("In der DBT: ${module.dbt}", muted = true)
            SkillCatalog.all.filter { it.module == module }.forEach { skill ->
                val effect = Effect.of(state.outcomes, skill.id)
                val history = if (effect.count == 0 && skill.id in state.practiced) "schon geübt" else effect.short
                LinkRow(skill.name, "${skill.duration}, $history", Icons.skill(skill.id)) { vm.openSkill(skill.id) }
                Lines()
            }
        }
    }
}

@Composable
private fun ChainStep(number: Int, name: String) = Row(Modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    Box(Modifier.sizeIn(minWidth = 32.dp, minHeight = 32.dp).background(MaterialTheme.colorScheme.primary, CircleShape), Alignment.Center) {
        Text("$number", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onPrimary)
    }
    Text(name, style = MaterialTheme.typography.titleMedium, color = LocalContentColor.current)
}

@Composable
fun SkillScreen(s: Screen.SkillDetail, state: UiState, vm: AppViewModel) {
    val skill = SkillCatalog[s.skillId]
    DetailFrame("Skill", vm::back, actions = { MainButton("Üben, ${skill.duration}", { vm.startPractice(skill.id) }, icon = Icons.Play) }) {
        Badge(Icons.skill(skill.id), 72.dp)
        Heading(skill.name, large = true)
        Body(skill.purpose, large = true)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SubHeading("So geht es")
            skill.howTo.forEachIndexed { i, text -> NumberedStep(i + 1, text) }
        }
        InfoCard {
            Body(skill.fits)
            EffectLines(state, skill)
        }
        if (skill.caution != null) InfoCard(outlined = true) {
            SubHeading("Vorsicht")
            Body(skill.caution)
        }
    }
}

@Composable
private fun EffectLines(state: UiState, skill: Skill) {
    val mid = Effect.of(state.outcomes, skill.id, Band.MID)
    val high = Effect.of(state.outcomes, skill.id, Band.HIGH)
    if (mid.count > 0) Body("Bei Stress 4 bis 6: ${mid.text}")
    if (high.count > 0) Body("Ab Stress 7: ${high.text}")
}

/** Eine Person, die guttut. Der Name bleibt in der verschlüsselten Datenbank. */
@Composable
private fun PersonField(state: UiState, vm: AppViewModel) {
    var name by rememberSaveable { mutableStateOf(state.settings.person) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SubHeading("Wer tut dir gut?")
        Body("Freiwillig. Der Name erscheint am Ende der Kette, wenn dein Stress noch hoch ist.")
        OutlinedTextField(name, { name = it; vm.setPerson(it) }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true)
    }
}

@Composable
fun ChainEditScreen(state: UiState, vm: AppViewModel) = DetailFrame("Meine Skillskette", vm::back, actions = { MainButton("Fertig", vm::back) }) {
    val chain = state.settings.chain
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Heading("In welcher Reihenfolge?")
        Body("Drei oder vier Skills sind gut. Fang mit einem starken Reiz an und werde danach ruhiger.", large = true)
    }
    Column {
        chain.forEachIndexed { i, id ->
            val name = state.name(id)
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Body("${i + 1}. $name", Modifier.weight(1f), large = true)
                IconButton({ vm.moveInChain(id, -1) }, enabled = i > 0) { Icon(Icons.Up, "$name nach oben") }
                IconButton({ vm.moveInChain(id, 1) }, enabled = i < chain.lastIndex) { Icon(Icons.Down, "$name nach unten") }
            }
            Lines()
        }
    }
    Column {
        SubHeading("Welche Skills?")
        if (chain.size == AppViewModel.MAX_CHAIN) Body("Vier Skills sind das Höchste. Nimm zuerst einen heraus.", muted = true)
        SkillCatalog.forHigh.forEach { skill ->
            ChainChoice(skill.id, "${skill.name}, ${skill.duration}", chain, vm)
        }
        // Erst wenn ein passender Gegenstand ausprobiert ist, ergibt der Schritt Sinn.
        if (state.chainThing != null || BoxCatalog.CHAIN_ID in chain) ChainChoice(BoxCatalog.CHAIN_ID, "Etwas aus der Skill-Box", chain, vm)
    }
    PersonField(state, vm)
}

@Composable
private fun ChainChoice(id: String, text: String, chain: List<String>, vm: AppViewModel) {
    val on = id in chain
    val enabled = if (on) chain.size > 1 else chain.size < AppViewModel.MAX_CHAIN
    Row(
        Modifier.fillMaxWidth().toggleable(on, enabled, Role.Checkbox) { vm.toggleInChain(id) }.heightIn(min = 56.dp).padding(vertical = 6.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Checkbox(on, null, enabled = enabled)
        Body(text, Modifier.weight(1f), large = true, muted = !enabled)
    }
}
