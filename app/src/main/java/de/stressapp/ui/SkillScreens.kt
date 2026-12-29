package de.stressapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import de.stressapp.domain.Effect
import de.stressapp.domain.Module
import de.stressapp.domain.Skill
import de.stressapp.domain.SkillCatalog

@Composable
private fun Divider() = HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

@Composable
fun SkillsScreen(state: UiState, vm: AppViewModel, insets: WindowInsets) = Frame(insets = insets) {
    Heading("Skills")
    InfoCard {
        SubHeading("Meine Skillskette")
        Body(state.settings.chain.joinToString(", dann ") { SkillCatalog[it].name })
        LineButton("Kette ansehen", { vm.open(Screen.ChainView) })
    }
    Column {
        Module.entries.forEach { module ->
            val skills = SkillCatalog.all.filter { it.module == module }
            LinkRow(module.label, module.purpose, "${skills.count { it.id in state.practiced }} von ${skills.size}") { vm.openModule(module) }
            Divider()
        }
    }
    Body("Die Zahl zeigt, wie viele Skills du schon geübt hast.", muted = true)
}

@Composable
fun ModuleScreen(s: Screen.ModuleList, state: UiState, vm: AppViewModel) = Frame(top = 12.dp) {
    BackBar("Skills", vm::back)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Heading(s.module.label)
        Body(s.module.purpose, large = true)
    }
    Column {
        SkillCatalog.all.filter { it.module == s.module }.forEach { skill ->
            LinkRow(skill.name, "${skill.duration}. ${skill.purpose}", if (skill.id in state.practiced) "geübt" else null) { vm.openSkill(skill.id) }
            Divider()
        }
    }
}

@Composable
fun SkillScreen(s: Screen.SkillDetail, state: UiState, vm: AppViewModel) {
    val skill = SkillCatalog[s.skillId]
    Frame(top = 12.dp, actions = { MainButton("Üben, ${skill.duration}", { vm.startPractice(skill.id) }, icon = Icons.Play) }) {
        BackBar("Zurück", vm::back)
        Heading(skill.name, skill.module.label, large = true)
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

@Composable
fun ChainViewScreen(state: UiState, vm: AppViewModel) = Frame(top = 12.dp, actions = {
    MainButton("Kette jetzt starten", vm::startChainNow, icon = Icons.Play)
    LineButton("Kette ändern", { vm.open(Screen.ChainEdit) })
}) {
    BackBar("Skills", vm::back)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Heading("Meine Skillskette")
        Body("Startet, sobald du 7 oder mehr einträgst. Nach jedem Skill fragt die App nach deinem Stress.", large = true)
    }
    Column { state.settings.chain.forEachIndexed { i, id -> ChainRow(i + 1, SkillCatalog[id], state); Divider() } }
    state.settings.chain.firstOrNull { it !in state.practiced }?.let { id ->
        InfoCard {
            Body("Übe „${SkillCatalog[id].name}“ einmal in Ruhe, bevor du den Skill bei hohem Stress brauchst.")
            LineButton("Skill ansehen", { vm.openSkill(id) })
        }
    }
    PersonField(state, vm)
}

@Composable
private fun ChainRow(number: Int, skill: Skill, state: UiState) = Row(
    Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(vertical = 8.dp).semantics(mergeDescendants = true) {},
    Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) {
    Box(Modifier.sizeIn(minWidth = 36.dp, minHeight = 36.dp).background(MaterialTheme.colorScheme.primary, CircleShape), Alignment.Center) {
        Text("$number", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimary)
    }
    Column(Modifier.weight(1f)) {
        Text(skill.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
        val effect = Effect.of(state.outcomes, skill.id, Band.HIGH)
        val history = when {
            effect.count > 0 -> "hat ${effect.helped} von ${effect.count} Mal geholfen"
            skill.id in state.practiced -> "schon geübt"
            else -> "noch nicht ausprobiert"
        }
        Body("${skill.duration}, $history", muted = true)
    }
}

/** Eine Person, die guttut. Der Name bleibt in der verschlüsselten Datenbank. */
@Composable
fun PersonField(state: UiState, vm: AppViewModel) {
    var name by rememberSaveable { mutableStateOf(state.settings.person) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SubHeading("Wer tut dir gut?")
        Body("Freiwillig. Der Name erscheint am Ende der Kette, wenn dein Stress noch hoch ist.")
        OutlinedTextField(name, { name = it; vm.setPerson(it) }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true)
    }
}

@Composable
fun ChainEditScreen(state: UiState, vm: AppViewModel) = Frame(top = 12.dp, actions = { MainButton("Fertig", vm::back) }) {
    val chain = state.settings.chain
    BackBar("Meine Skillskette", vm::back)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Heading("Kette ändern")
        Body("Drei oder vier Skills sind gut. Fang mit einem kurzen, starken Reiz an und werde danach ruhiger.", large = true)
    }
    Column {
        SubHeading("Reihenfolge")
        chain.forEachIndexed { i, id ->
            val name = SkillCatalog[id].name
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Body("${i + 1}. $name", Modifier.weight(1f), large = true)
                IconButton({ vm.moveInChain(id, -1) }, enabled = i > 0) { Icon(Icons.Up, "$name nach oben") }
                IconButton({ vm.moveInChain(id, 1) }, enabled = i < chain.lastIndex) { Icon(Icons.Down, "$name nach unten") }
            }
            Divider()
        }
    }
    Column {
        SubHeading("Skills auswählen")
        if (chain.size == AppViewModel.MAX_CHAIN) Body("Vier Skills sind das Höchste. Nimm zuerst einen heraus.", muted = true)
        SkillCatalog.forHigh.forEach { skill ->
            val on = skill.id in chain
            val enabled = if (on) chain.size > 1 else chain.size < AppViewModel.MAX_CHAIN
            Row(
                Modifier.fillMaxWidth().toggleable(on, enabled, Role.Checkbox) { vm.toggleInChain(skill.id) }.heightIn(min = 56.dp).padding(vertical = 6.dp),
                Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
            ) {
                Checkbox(on, null, enabled = enabled)
                Body("${skill.name}, ${skill.duration}", Modifier.weight(1f), large = true, muted = !enabled)
            }
        }
    }
}
