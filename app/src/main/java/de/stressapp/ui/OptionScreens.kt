package de.stressapp.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.stressapp.BuildConfig
import de.stressapp.domain.SkillCatalog
import de.stressapp.llm.LanguageTestViewModel
import de.stressapp.llm.HINT_SAMPLES
import de.stressapp.llm.NEW_SAMPLES
import de.stressapp.llm.SAMPLES
import de.stressapp.llm.hintLine
import de.stressapp.llm.CaseResult
import de.stressapp.llm.Score
import de.stressapp.llm.TestState
import de.stressapp.llm.WordList
import de.stressapp.llm.label
import de.stressapp.llm.report
import de.stressapp.reminder.Notifications

/** Liest den Stand der Berechtigungen neu, sobald man aus den Systemeinstellungen zurückkommt. */
@Composable
private fun <T> onResume(read: (Context) -> T): T {
    val context = LocalContext.current
    var value by androidx.compose.runtime.remember { mutableStateOf(read(context)) }
    LifecycleResumeEffect(Unit) {
        value = read(context)
        onPauseOrDispose {}
    }
    return value
}

private fun batteryFree(context: Context) =
    context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)

@SuppressLint("BatteryLife")
private fun askBattery(context: Context) =
    context.startActivity(Intent(AndroidSettings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, "package:${context.packageName}".toUri()))

private fun openNotificationSettings(context: Context) =
    context.startActivity(Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(AndroidSettings.EXTRA_APP_PACKAGE, context.packageName))

/** Die beiden Freigaben, ohne die Samsung Erinnerungen verschluckt. */
@Composable
private fun Permissions() {
    val context = LocalContext.current
    val allowed = onResume(Notifications::allowed)
    val free = onResume(::batteryFree)
    var asked by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(RequestPermission()) { asked = true }
    InfoCard {
        SubHeading("Benachrichtigungen")
        if (allowed) Body("Erlaubt.")
        else {
            Body("Ohne sie kann die App dich nicht fragen.")
            LineButton("Erlauben", { if (asked) openNotificationSettings(context) else launcher.launch(Manifest.permission.POST_NOTIFICATIONS) })
        }
    }
    InfoCard {
        SubHeading("Akku")
        if (free) Body("Die App darf im Hintergrund laufen.")
        else {
            Body("Sonst kann das Handy die App schlafen legen, und Fragen bleiben aus.")
            LineButton("Freigeben", { askBattery(context) })
        }
        Body("Bei Samsung zusätzlich: Einstellungen, Akku, Grenzen der Hintergrundnutzung. Dort die App bei „Apps, die nie im Standby sind“ hinzufügen. Die Namen können je nach Version etwas anders lauten.", muted = true)
    }
}

/** Zeigt sich nur, wenn Erinnerungen fehlen oder nicht kommen können. */
@Composable
fun ReminderWarning(state: UiState) {
    val allowed = onResume(Notifications::allowed)
    val context = LocalContext.current
    if (!allowed) InfoCard(outlined = true) {
        SubHeading("Erinnerungen sind aus")
        Body("Die App darf dir keine Benachrichtigungen schicken.")
        LineButton("In den Einstellungen erlauben", { openNotificationSettings(context) })
    } else MissedReminders(state)
}

@Composable
private fun MissedReminders(state: UiState) {
    if (state.missedReminders > 0) InfoCard(outlined = true) {
        SubHeading(if (state.missedReminders == 1) "Eine Frage kam nicht pünktlich" else "${state.missedReminders} Fragen kamen nicht pünktlich")
        Body("War das Handy an, hat es die App wahrscheinlich schlafen gelegt. Unter Einstellungen steht, wie du das änderst.")
    }
}

@Composable
fun WelcomeScreen(state: UiState, onDone: (String) -> Unit) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    var person by rememberSaveable { mutableStateOf("") }
    Frame(actions = {
        MainButton(if (page < 2) "Weiter" else "Los geht's", { if (page < 2) page++ else onDone(person) })
        if (page > 0) LinkButton("Zurück", { page-- })
    }) {
        when (page) {
            0 -> {
                Heading("Willkommen", "Schritt 1 von 3", large = true)
                Body("Die App fragt dich tagsüber alle zwei Stunden, wie hoch dein Stress ist.", large = true)
                Body("Bei 4 bis 6 schlägt sie dir zwei ruhige Übungen vor. Ab 7 führt sie dich direkt durch deine Skillskette.", large = true)
                Body("Danach fragt sie noch einmal. So lernt sie, was dir hilft.", large = true)
                InfoCard {
                    Body("Alle Einträge bleiben verschlüsselt auf diesem Handy. Die App hat keinen Zugang zum Internet.")
                    Body("Sie ergänzt eine Behandlung und ersetzt sie nicht.")
                }
            }
            1 -> {
                Heading("Erinnerungen", "Schritt 2 von 3", large = true)
                Body("Gefragt wird zwischen 8 und 18 Uhr. Von 20 bis 7 Uhr meldet sich die App nie. Auf dem Sperrbildschirm steht nur „Kurze Frage an dich“.", large = true)
                Permissions()
            }
            else -> {
                Heading("Deine Skillskette", "Schritt 3 von 3", large = true)
                Body("Ab Stress 7 kommen diese Skills nacheinander. Du kannst sie später unter Skills ändern.", large = true)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.settings.chain.forEachIndexed { i, id -> NumberedStep(i + 1, SkillCatalog[id].name) }
                }
                SubHeading("Wer tut dir gut?")
                Body("Freiwillig. Der Name erscheint am Ende der Kette, wenn dein Stress noch hoch ist.")
                OutlinedTextField(person, { person = it }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true)
            }
        }
    }
}

@Composable
fun OptionsScreen(state: UiState, vm: AppViewModel, insets: WindowInsets) = Frame(insets = insets) {
    Heading("Einstellungen")
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SubHeading("Wie oft soll die App fragen?")
        Body("Immer zwischen 8 und 18 Uhr, nie von 20 bis 7 Uhr.", muted = true)
        val options = mapOf("alle 2 Stunden" to 2, "alle 3 Stunden" to 3, "alle 5 Stunden" to 5)
        Chips(options.keys.toList(), options.filterValues { it == state.settings.intervalHours }.keys, single = true) { vm.setInterval(options.getValue(it)) }
        Body("Heute um ${state.settings.plan.hours.joinToString(", ")} Uhr.".takeUnless { state.pausedToday } ?: "Heute pausiert.")
    }
    LineButton(if (state.pausedToday) "Heute wieder fragen" else "Heute nicht mehr fragen", { vm.setPausedToday(!state.pausedToday) })
    MissedReminders(state)
    Permissions()
    Column {
        LinkRow("Test des Sprachmodells", "Prüft, ob dein Handy deutsche Tagebucheinträge versteht") { vm.open(Screen.LanguageTest) }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SubHeading("Über die App")
        Body("Version ${BuildConfig.VERSION_NAME}. Die Einträge liegen verschlüsselt auf diesem Handy und werden nicht gesichert. Löschst du die App, sind sie weg.")
        Body("Die Stimme ist künstlich erzeugt (Supertonic 3), die Musik ebenfalls am Computer. Schrift: Figtree, SIL Open Font License 1.1.", muted = true)
    }
}

@Composable
fun LanguageTestScreen(onBack: () -> Unit, vm: LanguageTestViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val own by vm.own.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var text by rememberSaveable { mutableStateOf("") }
    val busy = state is TestState.Running || state is TestState.Downloading
    Frame(top = 12.dp) {
        BackBar("Einstellungen", onBack)
        Heading("Test des Sprachmodells")
        Body("Die App legt dem Sprachmodell auf deinem Handy ${SAMPLES.size + NEW_SAMPLES.size + HINT_SAMPLES.size} erfundene Tagebucheinträge vor und vergleicht die Antworten. Deine eigenen Einträge kommen darin nicht vor.", large = true)
        MainButton(if (state is TestState.Finished) "Noch einmal testen" else "Test starten", vm::start, enabled = !busy)
        InfoCard(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
            when (val s = state) {
                TestState.Idle -> Body("Dauert vermutlich ein bis zwei Minuten. Lass die App dabei offen.")
                is TestState.Downloading -> {
                    Body("Android lädt das Sprachmodell. Bisher ${s.megabytes} MB. Das kann im WLAN einige Minuten dauern.")
                    LinearProgressIndicator(Modifier.fillMaxWidth().height(6.dp))
                }
                is TestState.Running -> {
                    Body("Eintrag ${s.done + 1} von ${s.total}")
                    LinearProgressIndicator({ s.done / s.total.toFloat() }, Modifier.fillMaxWidth().height(6.dp))
                }
                is TestState.Failed -> {
                    SubHeading("Test nicht möglich")
                    Body(s.message)
                    Body("Schick ein Bildschirmfoto davon in den Projekt-Chat. Ohne Sprachmodell arbeitet die App später mit einer Wortliste.")
                }
                is TestState.Finished -> Result(s) {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, report(s, "${Build.MODEL}, Android ${Build.VERSION.RELEASE}"))
                    context.startActivity(Intent.createChooser(send, "Ergebnis teilen"))
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SubHeading("Eigenen Satz ausprobieren")
            Body("Der Satz bleibt auf dem Handy und wird nicht gespeichert.", muted = true)
            OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text("Dein Satz") }, minLines = 2)
            LineButton("Themen suchen", { vm.tryOwn(text) })
            own?.let { Body(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, large = true) }
        }
    }
}

@Composable
private fun Result(s: TestState.Finished, onShare: () -> Unit) {
    val model = Score.of(s.results)
    SubHeading("${model.exact} von ${model.total} genau richtig")
    Body("${model.missed} Themen übersehen, ${model.extra} zu viel genannt, ${model.unreadable} Antworten nicht lesbar.")
    Body("Ruhiger Hinweis auf Hilfe: ${hintLine(s.hints)}.")
    MainButton("Ergebnis teilen", onShare)
    s.results.filter { it.found != it.sample.expected }.forEach {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Body("„${it.sample.text}“")
        Body("Erwartet: ${label(it.sample.expected)}. Gefunden: ${it.error ?: label(it.found)}.", muted = true)
    }
}
