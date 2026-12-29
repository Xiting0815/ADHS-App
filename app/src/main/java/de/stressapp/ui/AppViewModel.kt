package de.stressapp.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.stressapp.data.AppDao
import de.stressapp.data.CheckIn
import de.stressapp.data.Settings
import de.stressapp.data.SkillRun
import de.stressapp.domain.Band
import de.stressapp.domain.DayBar
import de.stressapp.domain.Module
import de.stressapp.domain.Outcome
import de.stressapp.domain.Playback
import de.stressapp.domain.ReminderPlan
import de.stressapp.domain.SkillCatalog
import de.stressapp.domain.dayBars
import de.stressapp.domain.missedReminders
import de.stressapp.domain.nextInChain
import de.stressapp.domain.suggest
import java.time.Clock
import java.time.Instant
import java.time.ZonedDateTime
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Was die App dem Wecker des Handys sagt. */
interface Alarms {
    suspend fun reschedule(plan: ReminderPlan)
    fun followUp(runId: Long, at: ZonedDateTime)
    fun cancelFollowUp(runId: Long)
}

data class UiState(
    val now: ZonedDateTime,
    val settings: Settings = Settings(),
    val bars: List<DayBar> = emptyList(),
    val recentCheckIns: List<CheckIn> = emptyList(),
    val outcomes: List<Outcome> = emptyList(),
    val practiced: Set<String> = emptySet(),
    val openQuestion: SkillRun? = null,
    val missedReminders: Int = 0,
) {
    val pausedToday get() = settings.pausedOn == now.toLocalDate()
}

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModel(private val dao: AppDao, private val alarms: Alarms, private val clock: Clock) : ViewModel() {
    private val now = MutableStateFlow(ZonedDateTime.now(clock))
    private val stack = MutableStateFlow<List<Screen>>(listOf(Screen.Loading))

    val screen: StateFlow<Screen> = stack.map { it.last() }.stateIn(viewModelScope, SharingStarted.Eagerly, Screen.Loading)
    val canGoBack: StateFlow<Boolean> = stack.map { it.size > 1 }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _playback = MutableStateFlow<Playback?>(null)
    val playback = _playback.asStateFlow()

    /** Angetippte Antworten der laufenden Übung, je Schritt. Sie werden nicht gespeichert. */
    private val _answers = MutableStateFlow<Map<String, List<String>>>(emptyMap())
    val answers = _answers.asStateFlow()

    val state: StateFlow<UiState> = now.flatMapLatest { t ->
        val since = t.minusDays(1).toLocalDate().atStartOfDay(t.zone).toInstant().toEpochMilli()
        combine(dao.checkInsSince(since), dao.runs(), dao.settings(), dao.remindersSince(t.minusDays(1).toInstant().toEpochMilli())) { checkIns, runs, rows, reminders ->
            val settings = Settings.from(rows)
            val nowMs = t.toInstant().toEpochMilli()
            val done = runs.filter { it.completed }
            UiState(
                now = t,
                settings = settings,
                bars = dayBars(settings.plan.hours, checkIns.map { local(it.at) to it.stress }.filter { it.first.toLocalDate() == t.toLocalDate() }.map { it.first.toLocalTime() to it.second }),
                recentCheckIns = checkIns,
                outcomes = done.mapNotNull { r -> if (r.before != null && r.after != null) Outcome(r.skillId, r.before, r.after) else null },
                practiced = done.map { it.skillId }.toSet(),
                openQuestion = runs.lastOrNull { it.askAt != null && nowMs - (it.finishedAt ?: 0) <= QUESTION_OPEN_MS },
                missedReminders = missedReminders(reminders.map { it.plannedAt to it.firedAt }, nowMs),
            )
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, UiState(now.value))

    private data class ChainSession(val checkInId: Long?, val chain: List<String>, val done: List<String>, val stress: Int, val helped: Boolean = true)
    private data class Start(val skillId: String, val checkInId: Long?, val before: Int?, val chain: Boolean)

    private var session: ChainSession? = null
    private var pendingStart: Start? = null
    private var action: Job? = null
    private val edits = Mutex()

    init {
        viewModelScope.launch {
            val settings = settings()
            stack.update { if (it.last() == Screen.Loading) listOf(if (settings.welcomed) Screen.Home else Screen.Welcome) else it }
            // Wird die App zwangsweise beendet, löscht Android den Wecker. Beim Öffnen kommt er zurück.
            if (settings.welcomed) alarms.reschedule(settings.plan)
        }
    }

    fun refresh() { now.value = ZonedDateTime.now(clock) }

    // --- Navigation -----------------------------------------------------------------------------

    fun goHome() {
        refresh()
        stack.value = listOf(Screen.Home)
    }

    fun selectTab(tab: Screen.Tab) {
        refresh()
        stack.value = if (tab == Screen.Home) listOf(tab) else listOf(Screen.Home, tab)
    }

    fun open(detail: Screen.Detail) = stack.update { it + detail }
    fun openSkill(id: String) = open(Screen.SkillDetail(id))
    fun openModule(module: Module) = open(Screen.ModuleList(module))

    fun back() {
        if (screen.value is Screen.Player) return finishPlayer(completed = false)
        leaveFlow()
    }

    private fun leaveFlow() = stack.update { s ->
        val rest = if (s.last() is Screen.Flow) s.dropLastWhile { it is Screen.Flow } else s.dropLast(1)
        rest.ifEmpty { listOf(Screen.Home) }
    }

    private fun show(flow: Screen.Flow) = stack.update { s ->
        // Beim Kaltstart aus einer Benachrichtigung liegt unten noch der Ladebildschirm.
        s.dropLastWhile { it is Screen.Flow }.map { if (it == Screen.Loading) Screen.Home else it } + flow
    }

    // --- Abfrage --------------------------------------------------------------------------------

    /** Neuer Eintrag, oder die Korrektur des letzten, wenn „Zahl ändern“ offen ist. */
    fun enterStress(stress: Int) = act {
        val change = screen.value as? Screen.ChangeStress
        val old = change?.let { dao.checkIn(it.checkInId) }
        val today = startOfToday()
        val already = dao.suggestionsSince(today) - (if (old?.suggested == true) 1 else 0)
        val band = Band.of(stress)
        val suggested = band == Band.MID && already < MAX_SUGGESTIONS
        val id = if (old != null) {
            dao.update(old.copy(stress = stress, suggested = suggested))
            old.id
        } else {
            dao.insert(CheckIn(at = clock.millis(), stress = stress, suggested = suggested))
        }
        refresh()
        when {
            band == Band.HIGH -> startChain(id, stress)
            suggested -> show(Screen.Suggest(id, stress, suggest(SkillCatalog.calm, outcomes())))
            else -> show(Screen.Saved(id, stress))
        }
    }

    fun changeStress() {
        val id = when (val s = screen.value) {
            is Screen.Saved -> s.checkInId
            is Screen.Suggest -> s.checkInId
            is Screen.Chain -> session?.checkInId
            else -> null
        } ?: return
        show(Screen.ChangeStress(id))
    }

    fun setMood(mood: Int) = editCheckIn { it.copy(mood = mood) }

    fun toggleTrigger(trigger: String) = editCheckIn {
        val old = it.triggers.split(",").filter(String::isNotEmpty)
        it.copy(triggers = (if (trigger in old) old - trigger else old + trigger).joinToString(","))
    }

    private fun editCheckIn(change: (CheckIn) -> CheckIn) {
        val id = when (val s = screen.value) {
            is Screen.Saved -> s.checkInId
            is Screen.Closing -> s.checkInId
            else -> null
        } ?: return
        viewModelScope.launch { edits.withLock { dao.checkIn(id)?.let { dao.update(change(it)) } } }
    }

    // --- Skillskette ----------------------------------------------------------------------------

    fun startChainNow() = act { startChain(null, null) }

    private suspend fun startChain(checkInId: Long?, stress: Int?) {
        val last = dao.lastCheckIn()?.takeIf { clock.millis() - it.at <= FRESH_MS }
        val chain = settings().chain
        session = ChainSession(checkInId ?: last?.id, chain, emptyList(), stress ?: last?.stress ?: Band.HIGH.range.first)
        showNextInChain()
    }

    fun otherChainSkill() = act {
        val skipped = (screen.value as? Screen.Chain)?.skillId ?: (screen.value as? Screen.Caution)?.skillId ?: return@act
        session = session?.let { it.copy(done = it.done + skipped, helped = true) }
        showNextInChain()
    }

    fun nextChainSkill() = act { showNextInChain() }

    private fun showNextInChain() {
        val s = session ?: return goHome()
        val next = nextInChain(s.chain, s.done, s.helped) { SkillCatalog[it].kind }
        if (next == null) show(Screen.Closing(s.checkInId, s.stress, null, null, chainDone = true))
        else show(Screen.Chain(next, s.done.size + 1, s.chain.size, s.stress))
    }

    fun startChainSkill() = act {
        val c = screen.value as? Screen.Chain ?: return@act
        begin(Start(c.skillId, session?.checkInId, c.stress, chain = true))
    }

    fun enterChainAfter(stress: Int) = act {
        val s = screen.value as? Screen.AfterChain ?: return@act
        val run = dao.run(s.runId) ?: return@act
        dao.update(run.copy(after = stress))
        session = session?.copy(stress = stress, helped = stress < s.before)
        val next = session?.let { nextInChain(it.chain, it.done, it.helped) { id -> SkillCatalog[id].kind } }
        show(s.copy(after = stress, nextSkillId = next))
    }

    /** Beendet die Kette und fragt jetzt erst nach Stimmung und Auslöser. */
    fun endChain() {
        val s = session ?: return goHome()
        show(Screen.Closing(s.checkInId, s.stress, null, null, chainDone = false))
    }

    // --- Übungen --------------------------------------------------------------------------------

    fun startSuggested(skillId: String) = act {
        val s = screen.value as? Screen.Suggest ?: return@act
        begin(Start(skillId, s.checkInId, s.stress, chain = false))
    }

    fun startPractice(skillId: String) = act { begin(Start(skillId, null, null, chain = false)) }

    fun acceptCaution() = act {
        val start = pendingStart ?: return@act
        saveSettings { it.copy(cautionsSeen = it.cautionsSeen + start.skillId) }
        play(start)
    }

    private suspend fun begin(start: Start) {
        if (SkillCatalog[start.skillId].caution != null && start.skillId !in settings().cautionsSeen) {
            pendingStart = start
            show(Screen.Caution(start.skillId, start.chain))
        } else {
            play(start)
        }
    }

    private suspend fun play(start: Start) {
        pendingStart = null
        val id = dao.insert(SkillRun(skillId = start.skillId, checkInId = start.checkInId, startedAt = clock.millis(), before = start.before, chain = start.chain))
        _answers.value = emptyMap()
        _playback.value = Playback(SkillCatalog[start.skillId].steps)
        show(Screen.Player(id, start.skillId, start.chain))
    }

    fun tick(ms: Long) = advance { it.tick(ms) }
    fun nextStep() = advance { it.next() }

    private fun advance(move: (Playback) -> Playback) {
        val next = move(_playback.value ?: return)
        _playback.value = next
        if (next.finished) finishPlayer(completed = true)
    }

    fun answer(option: String) {
        val step = _playback.value?.step ?: return
        _answers.update { all ->
            val old = all[step.title].orEmpty()
            all + (step.title to if (step.single) listOf(option) else if (option in old) old - option else old + option)
        }
    }

    fun finishPlayer(completed: Boolean) = act {
        val s = screen.value as? Screen.Player ?: return@act
        val run = (dao.run(s.runId) ?: return@act).copy(finishedAt = clock.millis(), completed = completed)
        _playback.value = null
        when {
            !completed -> {
                dao.update(run)
                // In der Kette zurück zum Skill: Dort lässt sich ein anderer wählen.
                if (run.chain) showNextInChain() else leaveFlow()
            }
            run.chain -> {
                dao.update(run)
                session = session?.let { it.copy(done = it.done + run.skillId) }
                show(Screen.AfterChain(run.id, run.skillId, run.before ?: 0, null, null))
            }
            run.before == null -> {
                dao.update(run)
                show(Screen.Practiced(run.skillId))
            }
            else -> {
                val at = ReminderPlan.followUp(ZonedDateTime.now(clock))
                dao.update(run.copy(askAt = at?.toInstant()?.toEpochMilli() ?: clock.millis()))
                if (at == null) {
                    show(Screen.After(run.id, run.skillId, run.before))
                } else {
                    alarms.followUp(run.id, at)
                    show(Screen.Waiting(run.id, run.skillId))
                }
            }
        }
        refresh()
    }

    // --- Nachfrage ------------------------------------------------------------------------------

    fun openAfter(runId: Long) = act {
        val run = dao.run(runId)
        if (run?.askAt == null || run.before == null) goHome() else show(Screen.After(run.id, run.skillId, run.before))
    }

    fun enterAfter(stress: Int) = closeQuestion { run ->
        show(Screen.Closing(run.checkInId, stress, run.skillId, run.before, chainDone = false))
        run.copy(after = stress, askAt = null)
    }

    fun skipAfter() = closeQuestion { run ->
        goHome()
        run.copy(askAt = null)
    }

    private fun closeQuestion(change: (SkillRun) -> SkillRun) = act {
        val s = screen.value as? Screen.After ?: return@act
        val run = dao.run(s.runId) ?: return@act
        dao.update(change(run))
        alarms.cancelFollowUp(run.id)
    }

    // --- Einstellungen --------------------------------------------------------------------------

    fun finishWelcome(person: String) = act {
        saveSettings { it.copy(welcomed = true, person = person.trim()) }
        alarms.reschedule(settings().plan)
        goHome()
    }

    fun setPerson(person: String) = edit { it.copy(person = person.trim()) }
    fun setSound(on: Boolean) = edit { it.copy(sound = on) }
    fun setInterval(hours: Int) = editPlan { it.copy(intervalHours = hours) }
    fun setPausedToday(paused: Boolean) = editPlan { it.copy(pausedOn = if (paused) ZonedDateTime.now(clock).toLocalDate() else null) }

    fun toggleInChain(skillId: String) = edit { s ->
        val chain = s.chain
        when {
            skillId in chain && chain.size > 1 -> s.copy(chain = chain - skillId)
            skillId !in chain && chain.size < MAX_CHAIN -> s.copy(chain = chain + skillId)
            else -> s
        }
    }

    fun moveInChain(skillId: String, by: Int) = edit { s ->
        val from = s.chain.indexOf(skillId)
        if (from < 0 || from + by !in s.chain.indices) s
        else s.copy(chain = s.chain.toMutableList().apply { add(from + by, removeAt(from)) })
    }

    private fun edit(change: (Settings) -> Settings) { viewModelScope.launch { saveSettings(change) } }

    private fun editPlan(change: (Settings) -> Settings) {
        viewModelScope.launch {
            saveSettings(change)
            alarms.reschedule(settings().plan)
        }
    }

    private suspend fun saveSettings(change: (Settings) -> Settings) = edits.withLock {
        change(settings()).toRows().forEach { dao.upsert(it) }
    }

    // --- Hilfen ---------------------------------------------------------------------------------

    private suspend fun settings() = Settings.from(dao.settings().first())

    private suspend fun outcomes() = dao.runs().first()
        .mapNotNull { r -> if (r.completed && r.before != null && r.after != null) Outcome(r.skillId, r.before, r.after) else null }

    private fun local(ms: Long) = Instant.ofEpochMilli(ms).atZone(clock.zone)
    private fun startOfToday() = ZonedDateTime.now(clock).toLocalDate().atStartOfDay(clock.zone).toInstant().toEpochMilli()

    /** Führt eine Handlung aus. Ein zweiter Tipp, während die erste noch läuft, wird ignoriert. */
    private fun act(block: suspend () -> Unit) {
        if (action?.isActive == true) return
        action = viewModelScope.launch { block() }
    }

    companion object {
        const val MAX_SUGGESTIONS = 3
        const val MAX_CHAIN = 4
        private const val QUESTION_OPEN_MS = 3 * 60 * 60_000L
        private const val FRESH_MS = 30 * 60_000L
    }
}
