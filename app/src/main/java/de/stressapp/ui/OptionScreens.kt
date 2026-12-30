package de.stressapp.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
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
import de.stressapp.domain.Delivery
import de.stressapp.reminder.Notifications

/** Liest den Stand der Berechtigungen neu, sobald man aus den Systemeinstellungen zurückkommt. */
@Composable
private fun <T> onResume(read: (Context) -> T): T {
    val context = LocalContext.current
    var value by remember { mutableStateOf(read(context)) }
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
fun ReminderWarning(state: UiState, vm: AppViewModel) {
    val allowed = onResume(Notifications::allowed)
    if (!allowed) InfoCard(outlined = true) {
        SubHeading("Erinnerungen sind aus")
        Body("Die App darf dir keine Benachrichtigungen schicken.")
        LineButton("Erlauben", { vm.open(Screen.Punctual) })
    } else if (state.missedReminders > 0) InfoCard(outlined = true) {
        SubHeading(if (state.missedReminders == 1) "Eine Frage kam nicht pünktlich" else "${state.missedReminders} Fragen kamen nicht pünktlich")
        Body("War das Handy an, hat es die App wahrscheinlich schlafen gelegt.")
        LineButton("Das lässt sich ändern", { vm.open(Screen.Punctual) })
    }
}

@Composable
fun PunctualScreen(state: UiState, vm: AppViewModel) = DetailFrame("Einstellungen", vm::back) {
    Heading("Kommen die Fragen pünktlich?")
    Body(
        when (state.missedReminders) { 0 -> ""; 1 -> "Seit gestern kam eine Frage nicht pünktlich. "; else -> "Seit gestern kamen ${state.missedReminders} Fragen nicht pünktlich. " } +
            "Hier siehst du, was aus jeder Frage wurde, und kannst es gleich ausprobieren.",
        large = true,
    )
    InfoCard {
        SubHeading("Fragen von heute")
        if (state.remindersToday.isEmpty()) Body("Heute war noch keine Frage fällig.")
        state.remindersToday.forEach { (hour, text) -> Body("$hour Uhr: $text") }
        if (state.remindersToday.any { (_, text) -> text.endsWith(Delivery.DND.text) }) {
            Body("Dann bleibt das Handy still, auch im Schlafmodus. Soll die App trotzdem klingeln, erlaube sie in den Handy-Einstellungen bei „Nicht stören“ als Ausnahme.", muted = true)
        }
    }
    InfoCard {
        SubHeading("Probe")
        Body("Tipp auf den Knopf und sperr das Handy. Nach einer Minute muss es sich melden. Schau dann zuerst in die Benachrichtigungen, denn beim Öffnen der App verschwinden sie.")
        LineButton("Probe in einer Minute", vm::probeReminder)
    }
    Permissions()
}

private class Intro(val title: String, val points: List<Triple<ImageVector, String, String>>)

private val INTRO = listOf(
    Intro("So hilft dir die App", listOf(
        Triple(Icons.Bell, "Sie fragt", "Alle zwei Stunden tippst du deine Zahl von 0 bis 10 an. Sechs kurze Fragen dazu ergeben dein Level."),
        Triple(Icons.Skills, "Sie hilft", "Ist der Stress erhöht, führt dich eine ruhige Stimme durch eine Übung."),
        Triple(Icons.Check, "Sie merkt sich, was wirkt", "Danach fragt sie noch einmal. So kommt beim nächsten Mal zuerst, was dir geholfen hat."),
    )),
    Intro("Vier Knöpfe, immer unten", listOf(
        Triple(Icons.Home, "Heute", "Stress eintragen und sehen, was ansteht"),
        Triple(Icons.Diary, "Tagebuch", "Aufschreiben, was passiert ist"),
        Triple(Icons.Skills, "Skills", "Übungen mit Stimme und Musik und deine Skill-Box"),
        Triple(Icons.Week, "Woche", "Sehen, wie es lief und was geholfen hat"),
    )),
)

/** Drei kurze Seiten. Beim ersten Start und später über die Einstellungen. */
@Composable
fun IntroScreen(onDone: () -> Unit) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    val context = LocalContext.current
    val allowed = onResume(Notifications::allowed)
    val free = onResume(::batteryFree)
    var asked by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(RequestPermission()) { asked = true }
    BackHandler(page > 0) { page-- }
    key(page) {
        FlowFrame("Einführung", onDone, step = page + 1 to 3, onBack = if (page > 0) ({ page-- }) else null, actions = {
            when {
                page < 2 -> MainButton("Weiter", { page++ })
                !allowed -> MainButton("Benachrichtigungen erlauben", { if (asked) openNotificationSettings(context) else launcher.launch(Manifest.permission.POST_NOTIFICATIONS) })
                !free -> MainButton("Im Hintergrund erlauben", { askBattery(context) })
                else -> MainButton("Los geht’s", onDone)
            }
            if (page == 2 && !(allowed && free)) LinkButton("Später", onDone)
        }) {
            if (page < 2) {
                val intro = INTRO[page]
                Heading(intro.title, large = true)
                intro.points.forEach { (icon, title, text) -> Point(icon, title, text) }
                if (page == 0) Point(Icons.Lock, "Alles bleibt auf deinem Handy", "Die App hat keinen Zugang zum Internet. Sie ergänzt eine Behandlung und ersetzt sie nicht.")
                else InfoCard { Body("Du kannst auch zur Seite wischen, um zu wechseln.") }
            } else {
                Heading("Darf die App dich fragen?", large = true)
                Body("Sie meldet sich zwischen 8 und 18 Uhr und abends um 19:30 Uhr. Von 20 bis 7 Uhr ist Ruhe.", large = true)
                Body("Auf dem Sperrbildschirm steht nur neutraler Text wie „Kurze Frage an dich“, nie deine Werte.", large = true)
                Point(if (allowed) Icons.Check else Icons.Bell, "Benachrichtigungen", if (allowed) "Erlaubt" else "Noch nicht erlaubt")
                Point(if (free) Icons.Check else Icons.Moon, "Im Hintergrund laufen", if (free) "Erlaubt" else "Sonst legt Samsung die App schlafen")
            }
        }
    }
}

@Composable
private fun Point(icon: ImageVector, title: String, text: String) = Row(Modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(14.dp)) {
    Badge(icon)
    Column(Modifier.weight(1f)) {
        SubHeading(title)
        Body(text)
    }
}

@Composable
fun OptionsScreen(state: UiState, vm: AppViewModel) = DetailFrame("Einstellungen", vm::back) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SubHeading("Wie oft soll die App fragen?")
        val options = mapOf("alle 2 Stunden" to 2, "alle 3 Stunden" to 3, "alle 5 Stunden" to 5)
        Chips(options.keys.toList(), options.filterValues { it == state.settings.intervalHours }.keys, single = true) { vm.setInterval(options.getValue(it)) }
        Body(if (state.pausedToday) "Heute pausiert." else "Um ${state.settings.plan.hours.joinToString(", ")} Uhr, dazu die Abendkarte um 19:30 Uhr und sonntags um 18 Uhr der Rückblick. Von 20 bis 7 Uhr ist Ruhe.", muted = true)
    }
    LineButton(if (state.pausedToday) "Heute wieder fragen" else "Heute nicht mehr fragen", { vm.setPausedToday(!state.pausedToday) })
    Column {
        LinkRow("Skillskette und Person", "Was ab Stress 7 kommt", Icons.Link) { vm.open(Screen.ChainEdit) }
        Lines()
        LinkRow("So entsteht dein Level", "Wie die App rechnet und wie gut die Fragen passen", Icons.Week) { vm.open(Screen.LevelInfo) }
        Lines()
        LinkRow("Kommen die Fragen pünktlich?", "Benachrichtigungen und Akku prüfen", Icons.Bell) { vm.open(Screen.Punctual) }
        Lines()
        LinkRow("Einführung noch einmal ansehen", "Drei kurze Seiten", Icons.Home) { vm.open(Screen.Intro) }
        Lines()
        LinkRow("Test des Sprachmodells", "Prüft, ob dein Handy deutsche Tagebucheinträge versteht", Icons.Search) { vm.open(Screen.LanguageTest) }
        Lines()
    }
    if (state.settings.muted.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SubHeading("Ausgeblendet")
        Body("Im Rückblick nennt die App nicht mehr: ${state.settings.muted.joinToString(", ")}.")
        LineButton("Wieder anzeigen", vm::unmuteAll)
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
    DetailFrame("Einstellungen", onBack) {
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
                    Body("Schick ein Bildschirmfoto davon in den Projekt-Chat. Ohne Sprachmodell arbeitet die App mit einer Wortliste.")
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
