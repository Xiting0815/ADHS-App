package de.stressapp.ui

import android.os.SystemClock
import android.os.VibrationEffect
import android.os.VibratorManager
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.stressapp.domain.Journey
import de.stressapp.domain.Kind
import de.stressapp.domain.Playback
import de.stressapp.domain.Skill
import de.stressapp.domain.SkillCatalog
import de.stressapp.domain.Voice
import kotlinx.coroutines.delay

@Composable
fun PlayerScreen(s: Screen.Player, soundOn: Boolean, vm: AppViewModel) {
    val playback by vm.playback.collectAsStateWithLifecycle()
    val answers by vm.answers.collectAsStateWithLifecycle()
    val p = playback ?: return
    if (p.finished) return
    val skill = SkillCatalog[s.skillId]
    val timed = p.step.seconds != null
    val journey = skill.short != null
    val goingHome = p.step.title == Journey.HOME
    var paused by rememberSaveable { mutableStateOf(false) }

    val sound = if (soundOn) rememberSound { paused = true } else null

    // Wer in der Pause aufhört, soll den Rückweg hören.
    LaunchedEffect(p.cutShort) { if (p.cutShort) paused = false }
    DarkWindow()
    // Bildschirm aus oder andere App offen: Die Übung wartet.
    // Direkt am Ton, weil Compose im Hintergrund nichts neu zeichnet.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        paused = true
        sound?.pause()
    }
    if (sound != null) {
        LaunchedEffect(sound, p.index) { sound.say(Voice.files(skill, p.step, p.index)) }
        LaunchedEffect(sound, paused) { if (paused) sound.pause() else sound.play() }
    } else if (timed && !journey) {
        StepVibration(p.index)
    }
    val waiting = sound?.speaking == true && Voice.timerWaits(skill, p.step)
    if (timed && !paused && !waiting) LaunchedEffect(Unit) {
        var last = SystemClock.elapsedRealtime()
        while (true) {
            delay(100)
            val now = SystemClock.elapsedRealtime()
            if (!paused) vm.tick(now - last)
            last = now
        }
    }
    Frame(actions = {
        if (timed) {
            val pause: @Composable (Modifier) -> Unit = { LineButton(if (paused) "Weiter" else "Pause", { paused = !paused }, it) }
            val done: @Composable (Modifier) -> Unit = {
                if (journey && !goingHome) LineButton("Aufhören", vm::close, it)
                else MainButton(if (journey) "Fertig" else "Geschafft", { vm.finishPlayer(!p.cutShort) }, it)
            }
            if (largeFont) {
                done(Modifier)
                pause(Modifier)
            } else Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pause(Modifier.weight(1f))
                done(Modifier.weight(1f))
            }
            // Beim Atmen wären 36 Einzelschritte zum Überspringen sinnlos.
            if (skill.kind != Kind.ATEM && !journey && p.index < p.steps.lastIndex) LinkButton("Nächster Schritt", vm::nextStep)
        } else {
            MainButton(if (p.index == p.steps.lastIndex) "Fertig" else "Weiter", vm::nextStep, big = true)
        }
    }) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(vm::close) { Icon(Icons.Close, "Übung beenden", tint = MaterialTheme.colorScheme.onBackground) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(skill.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                Body(if (skill.kind == Kind.ATEM || journey) "Noch ${minutesLeft(p)}" else "Schritt ${p.index + 1} von ${p.steps.size}", muted = true)
            }
            IconButton({ vm.setSound(!soundOn) }) {
                Icon(if (soundOn) Icons.Sound else Icons.Mute, if (soundOn) "Ton ausschalten" else "Ton einschalten", tint = MaterialTheme.colorScheme.onBackground)
            }
        }
        if (timed) {
            Circle(p, skill, paused, announce = !soundOn, number = !journey)
            Body(p.step.text, Modifier.fillMaxWidth(), large = true, center = true)
        } else {
            Text(p.step.title, Modifier.stepTitle(announce = !soundOn), style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
            Body(p.step.text, large = true)
            if (p.step.options.isNotEmpty()) Chips(p.step.options, answers[p.step.title].orEmpty(), p.step.single, vm::answer)
        }
    }
}

/** Spricht die eigene Stimme, liest TalkBack neue Schritte nicht zusätzlich vor. */
private fun Modifier.stepTitle(announce: Boolean) = semantics {
    heading()
    if (announce) liveRegion = LiveRegionMode.Polite
}

@Composable
private fun rememberSound(onInterrupted: () -> Unit): ExerciseSound {
    val context = LocalContext.current
    val create = LocalExerciseSound.current
    val current by rememberUpdatedState(onInterrupted)
    val sound = remember { create(context) { current() } }
    DisposableEffect(sound) { onDispose(sound::release) }
    return sound
}

private fun minutesLeft(p: Playback): String {
    val seconds = (p.secondsLeft ?: 0) + p.steps.drop(p.index + 1).sumOf { it.seconds ?: 0 }
    return "%d:%02d min".format(seconds / 60, seconds % 60)
}

@Composable
private fun Circle(p: Playback, skill: Skill, paused: Boolean, announce: Boolean, number: Boolean) {
    // Beim Atmen wächst und schrumpft der Kreis im Takt. Animationen aus? Dann springt er nur.
    val target = if (skill.kind != Kind.ATEM || p.step.title == "Einatmen") 1f else 0.78f
    val scale by animateFloatAsState(target, tween((p.step.seconds ?: 1) * 1000, easing = LinearEasing), label = "Atem")
    Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), Alignment.Center) {
        Box(Modifier.size(280.dp).scale(scale).background(MaterialTheme.colorScheme.tertiaryContainer, CircleShape))
        Column(Modifier.size(280.dp).padding(horizontal = 40.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            val ink = MaterialTheme.colorScheme.onTertiaryContainer
            Text(
                p.step.title, Modifier.stepTitle(announce), color = ink, textAlign = TextAlign.Center, maxLines = 3,
                style = MaterialTheme.typography.headlineMedium, autoSize = TextAutoSize.StepBased(minFontSize = 16.sp, maxFontSize = 26.sp),
            )
            // Die laufende Zahl wird nicht vorgelesen, sonst redet TalkBack jede Sekunde.
            if (number || paused) Text(
                if (paused) "Pause" else "${p.secondsLeft}", Modifier.clearAndSetSemantics {}, color = ink, maxLines = 1,
                style = MaterialTheme.typography.displayLarge, autoSize = TextAutoSize.StepBased(minFontSize = 24.sp, maxFontSize = if (paused) 40.sp else 72.sp),
            )
        }
    }
}

/** Ohne Ton zeigt ein kurzes Vibrieren jeden neuen Schritt an. */
@Composable
private fun StepVibration(index: Int) {
    val context = LocalContext.current
    LaunchedEffect(index) {
        if (index > 0) context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            ?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
    }
}

/** Bildschirm bleibt an, Symbole der Statusleiste werden hell. */
@Composable
private fun DarkWindow() {
    val view = LocalView.current
    val window = LocalActivity.current?.window
    DisposableEffect(window) {
        view.keepScreenOn = true
        val bars = window?.let { WindowCompat.getInsetsController(it, view) }
        val before = bars?.isAppearanceLightStatusBars
        bars?.isAppearanceLightStatusBars = false
        bars?.isAppearanceLightNavigationBars = false
        onDispose {
            view.keepScreenOn = false
            if (before != null) {
                bars.isAppearanceLightStatusBars = before
                bars.isAppearanceLightNavigationBars = before
            }
        }
    }
}

/** Zeigt nach einer Übung noch einmal, was angetippt wurde. */
@Composable
fun AnswerSummary(vm: AppViewModel) {
    val answers by vm.answers.collectAsStateWithLifecycle()
    val given = remember(answers) { answers.filterValues { it.isNotEmpty() } }
    if (given.isEmpty()) return
    InfoCard {
        SubHeading("Das hast du bemerkt")
        given.forEach { (question, options) -> Body("$question ${options.joinToString(", ")}") }
        Body("Die App speichert diese Antworten nicht.", muted = true)
    }
}
