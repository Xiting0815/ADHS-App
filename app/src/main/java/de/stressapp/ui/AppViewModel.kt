package de.stressapp.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.stressapp.data.AppDao
import de.stressapp.data.ChainAnalysis
import de.stressapp.data.CheckIn
import de.stressapp.data.DiaryEntry
import de.stressapp.data.DiaryItem
import de.stressapp.data.EntryTheme
import de.stressapp.data.EveningCard
import de.stressapp.data.Reminder
import de.stressapp.data.Setting
import de.stressapp.data.Settings
import de.stressapp.data.SkillRun
import de.stressapp.data.analysisDue
import de.stressapp.data.answers
import de.stressapp.data.diaryItems
import de.stressapp.data.historyOf
import de.stressapp.data.outcome
import de.stressapp.data.triggerList
import de.stressapp.data.with
import de.stressapp.domain.Band
import de.stressapp.domain.DayBar
import de.stressapp.domain.Outcome
import de.stressapp.domain.Playback
import de.stressapp.domain.ReminderPlan
import de.stressapp.domain.SkillCatalog
import de.stressapp.domain.WeekReview
import de.stressapp.domain.dayBars
import de.stressapp.domain.missedReminders
import de.stressapp.domain.nextInChain
import de.stressapp.domain.suggest
import de.stressapp.domain.weekReview
import de.stressapp.llm.EntryReader
import de.stressapp.llm.Reading
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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
    /** Einträge seit gestern */
    val recentCheckIns: List<CheckIn> = emptyList(),
    val checkIns: List<CheckIn> = emptyList(),
    val outcomes: List<Outcome> = emptyList(),
    val practiced: Set<String> = emptySet(),
    val openQuestion: SkillRun? = null,
    val missedReminders: Int = 0,
    val diary: List<DiaryItem> = emptyList(),
    val eveningDone: Boolean = false,
    /** Eintrag, zu dem die App eine Verhaltensanalyse anbietet */
    val peak: CheckIn? = null,
    val usedToday: List<String> = emptyList(),
    val week: WeekReview? = null,
    val weeksBack: Int = 0,
    val hasEarlierWeek: Boolean = false,
    val hasEntries: Boolean = false,
) {
    val pausedToday get() = settings.pausedOn == now.toLocalDate()

    /** Die Abfrage, die gerade dran ist, zum Beispiel 14 um 15:20 Uhr. */
    val slot: Int? get() = settings.plan.hours.lastOrNull { it <= now.hour }?.takeIf { now.hour <= ReminderPlan.LAST_HOUR + 1 }
    val lastToday: CheckIn? get() = recentCheckIns.lastOrNull { Instant.ofEpochMilli(it.at).atZone(now.zone).toLocalDate() == now.toLocalDate() }
    val questionDue: Boolean get() = !pausedToday && slot != null && bars.none { it.hour == slot && it.stress != null } &&
        (lastToday?.let { now.toInstant().toEpochMilli() - it.at > AppViewModel.FRESH_MS } ?: true)
    val eveningDue: Boolean get() = now.hour >= EVENING_FROM && !eveningDone

    private companion object { const val EVENING_FROM = 19 }
}

/** Kurze Meldung am unteren Rand. */
data class Message(val text: String, val undo: Boolean = false)

private data class Stored(val checkIns: List<CheckIn>, val runs: List<SkillRun>, val settings: Settings, val reminders: List<Reminder>)
private data class Written(val entries: List<DiaryEntry>, val themes: List<EntryTheme>, val evenings: List<EveningCard>, val analyses: List<ChainAnalysis>)

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModel(private val dao: AppDao, private val alarms: Alarms, private val clock: Clock, private val reader: EntryReader) : ViewModel() {
    private val now = MutableStateFlow(ZonedDateTime.now(clock))
    private val stack = MutableStateFlow<List<Screen>>(listOf(Screen.Loading))

    val screen: StateFlow<Screen> = stack.map { it.last() }.stateIn(viewModelScope, SharingStarted.Eagerly, Screen.Loading)
    val canGoBack: StateFlow<Boolean> = stack.map { it.size > 1 }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _playback = MutableStateFlow<Playback?>(null)
    val playback = _playback.asStateFlow()

    /** Angetippte Antworten der laufenden Übung, je Schritt. Sie werden nicht gespeichert. */
    private val _answers = MutableStateFlow<Map<String, List<String>>>(emptyMap())
    val answers = _answers.asStateFlow()

    private val _message = MutableStateFlow<Message?>(null)
    val message = _message.asStateFlow()

    /** Was die App im letzten Eintrag gelesen hat. Null, solange sie liest. */
    private val _reading = MutableStateFlow<Reading?>(null)
    val reading = _reading.asStateFlow()

    /** Angefangener Text. Er bleibt, bis er gespeichert ist, auch wenn die App beendet wird. */
    var draft by mutableStateOf(List(DRAFT_PAGES) { "" })
        private set
    var evening by mutableStateOf(EveningCard(0))
        private set
    var analysis by mutableStateOf(ChainAnalysis(0, 0))
        private set

    private val weeksBack = MutableStateFlow(0)
    private var undo: (suspend () -> Unit)? = null
    private var draftSave: Job? = null

    val state: StateFlow<UiState> = now.flatMapLatest { t ->
        combine(
            combine(dao.checkInsSince(0), dao.runs(), dao.settings(), dao.remindersSince(t.minusDays(1).toInstant().toEpochMilli())) { c, r, s, m -> Stored(c, r, Settings.from(s), m) },
            combine(dao.diarySince(0), dao.themes(), dao.evenings(), dao.analyses(), ::Written),
            weeksBack,
        ) { stored, written, back -> uiState(t, stored, written, back) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, UiState(now.value))

    private fun uiState(t: ZonedDateTime, stored: Stored, written: Written, back: Int): UiState {
        val (checkIns, runs, settings, reminders) = stored
        val nowMs = t.toInstant().toEpochMilli()
        val today = t.toLocalDate()
        val yesterday = today.minusDays(1).atStartOfDay(t.zone).toInstant().toEpochMilli()
        val done = runs.filter { it.completed }
        // Ein ruhiger Wert nach einem Skill beendet die Spitze genauso wie ein neuer Eintrag.
        val calmAfter = runs.mapNotNull { r -> r.after?.takeIf { it < Band.HIGH.range.first }?.let { CheckIn(at = r.finishedAt ?: r.startedAt, stress = it) } }
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(back.toLong())
        return UiState(
            now = t,
            settings = settings,
            bars = dayBars(settings.plan.hours, checkIns.map { local(it.at) to it.stress }.filter { it.first.toLocalDate() == today }.map { it.first.toLocalTime() to it.second }),
            recentCheckIns = checkIns.filter { it.at >= yesterday },
            checkIns = checkIns,
            outcomes = done.mapNotNull { r -> r.outcome() },
            practiced = done.map { it.skillId }.toSet(),
            openQuestion = runs.lastOrNull { it.askAt != null && nowMs - (it.finishedAt ?: 0) <= QUESTION_OPEN_MS },
            missedReminders = missedReminders(reminders.map { it.plannedAt to it.firedAt }, nowMs),
            diary = diaryItems(written.entries, written.themes, written.analyses, written.evenings, checkIns, t.zone),
            eveningDone = written.evenings.any { it.day == today.toEpochDay() },
            peak = analysisDue(checkIns + calmAfter, written.analyses, nowMs),
            usedToday = done.filter { local(it.startedAt).toLocalDate() == today }.map { SkillCatalog[it.skillId].name }.distinct(),
            week = weekReview(historyOf(checkIns, runs, written.entries, written.themes, written.evenings, t.zone), if (back == 0) today else monday.plusDays(6), settings.muted),
            weeksBack = back,
            hasEarlierWeek = checkIns.firstOrNull()?.let { local(it.at).toLocalDate() < monday } == true,
            hasEntries = checkIns.isNotEmpty(),
        )
    }

    private data class ChainSession(val checkInId: Long?, val chain: List<String>, val done: List<String>, val stress: Int, val helped: Boolean = true, val manual: Boolean = false)
    private data class Start(val skillId: String, val checkInId: Long?, val before: Int?, val chain: Boolean)

    private var session: ChainSession? = null
    private var pendingStart: Start? = null
    private var action: Job? = null
    private val edits = Mutex()

    init {
        viewModelScope.launch {
            val settings = settings()
            dao.setting(DRAFT)?.split(SEPARATOR)?.takeIf { it.size == DRAFT_PAGES }?.let { draft = it }
            stack.update { if (it.last() == Screen.Loading) listOf(if (settings.welcomed && settings.introduced) Screen.Home else Screen.Welcome) else it }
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

    fun openWeek() {
        weeksBack.value = 0
        selectTab(Screen.Week)
    }

    /** Ein Schritt zurück, so wie die Zurück-Geste von Android. */
    fun back() = when (val s = screen.value) {
        is Screen.Write if s.page > 0 -> show(Screen.Write(s.page - 1))
        is Screen.Evening if s.page > 0 -> show(Screen.Evening(eveningPage(s.page, -1)))
        is Screen.Analysis if s.page > 0 -> show(Screen.Analysis(s.page - 1))
        else -> close()
    }

    /** Schließt den ganzen Ablauf. Was schon gespeichert ist, bleibt. */
    fun close() {
        when (screen.value) {
            is Screen.Player -> {
                say("Übung beendet")
                return finishPlayer(completed = false)
            }
            is Screen.Write -> if (draft.any(String::isNotBlank)) say("Gemerkt. Du kannst später weiterschreiben.")
            is Screen.Mood, is Screen.Suggest -> say("Gespeichert")
            else -> Unit
        }
        leaveFlow()
    }

    private fun say(text: String, undo: (suspend () -> Unit)? = null) {
        this.undo = undo
        _message.value = Message(text, undo != null)
    }

    fun messageShown() { _message.value = null }

    fun undo() {
        val action = undo ?: return
        undo = null
        viewModelScope.launch { action() }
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

    fun askStress() = show(Screen.EnterStress)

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
            else -> show(Screen.Mood(id, stress))
        }
    }

    fun changeStress() {
        val id = when (val s = screen.value) {
            is Screen.Mood -> s.checkInId
            is Screen.Suggest -> s.checkInId
            is Screen.Chain -> session?.checkInId
            else -> null
        } ?: return
        show(Screen.ChangeStress(id))
    }

    fun setMood(mood: Int) {
        editCheckIn { it.copy(mood = mood) }
        (screen.value as? Screen.Mood)?.let { show(Screen.Saved(it.checkInId, it.stress)) }
    }

    fun toggleTrigger(trigger: String) = editCheckIn {
        val old = it.triggerList()
        it.copy(triggers = (if (trigger in old) old - trigger else old + trigger).joinToString(","))
    }

    private fun editCheckIn(change: (CheckIn) -> CheckIn) {
        val id = when (val s = screen.value) {
            is Screen.Mood -> s.checkInId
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
        session = ChainSession(checkInId ?: last?.id, chain, emptyList(), stress ?: last?.stress ?: Band.HIGH.range.first, manual = stress == null)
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
        if (next == null) show(Screen.Closing(s.checkInId, s.stress, chain = true, chainDone = true))
        else show(Screen.Chain(next, s.done.size + 1, s.chain.size, s.stress, s.manual))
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
        show(Screen.Closing(s.checkInId, s.stress, chain = true, chainDone = false))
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

    /** Auf der Startseite steht dieselbe Frage, dort kommt [runId] mit. */
    fun enterAfter(stress: Int, runId: Long? = null) = closeQuestion(runId) { run ->
        show(Screen.Result(run.checkInId, run.before ?: stress, stress))
        run.copy(after = stress, askAt = null)
    }

    fun skipAfter(runId: Long? = null) = closeQuestion(runId) { run ->
        goHome()
        run.copy(askAt = null)
    }

    private fun closeQuestion(runId: Long?, change: (SkillRun) -> SkillRun) = act {
        val run = dao.run(runId ?: (screen.value as? Screen.After)?.runId ?: return@act) ?: return@act
        dao.update(change(run))
        alarms.cancelFollowUp(run.id)
    }

    fun finishResult() {
        val s = screen.value as? Screen.Result ?: return
        show(Screen.Closing(s.checkInId, s.after, chain = false, chainDone = false))
    }

    // --- Tagebuch -------------------------------------------------------------------------------

    fun write() = show(Screen.Write(0))

    fun editDraft(page: Int, text: String) {
        draft = draft.toMutableList().also { it[page] = text }
        draftSave?.cancel()
        draftSave = viewModelScope.launch {
            delay(DRAFT_DELAY_MS)
            saveDraft()
        }
    }

    private suspend fun saveDraft() = dao.upsert(Setting(DRAFT, draft.joinToString(SEPARATOR)))

    /** Beim Wechsel in eine andere App sofort sichern. */
    fun keepDraft() {
        if (draftSave?.isActive == true) {
            draftSave?.cancel()
            viewModelScope.launch { saveDraft() }
        }
    }

    fun nextWritePage() {
        val page = (screen.value as? Screen.Write)?.page ?: return
        if (page == 0 && draft[0].isBlank()) say("Schreib zuerst ein paar Worte.") else show(Screen.Write(page + 1))
    }

    fun saveEntry() = act {
        val (happened, thought, helped) = draft.map(String::trim)
        val text = listOf(happened, thought, helped).filter(String::isNotEmpty)
        if (text.isEmpty()) return@act say("Schreib zuerst ein paar Worte.")
        val entry = DiaryEntry(at = clock.millis(), happened = happened, thought = thought, helped = helped)
        val id = dao.insert(entry)
        draftSave?.cancel()
        draft = List(DRAFT_PAGES) { "" }
        saveDraft()
        refresh()
        _reading.value = null
        stack.value = listOf(Screen.Home, Screen.Diary, Screen.Understood(id))
        viewModelScope.launch {
            val r = reader.read(text.joinToString(" "))
            // Bei Anzeichen einer Krise fragt die App nicht nach Themen, sie bleiben beim Eintrag offen.
            dao.suggest(id, r.themes.map { it.label })
            if (r.crisis) dao.update(entry.copy(id = id, hintShown = true))
            _reading.value = r
            // Der Eintrag wurde schon geschlossen: Dann kommt der Hinweis auf Hilfe trotzdem.
            if (r.crisis && screen.value !is Screen.Player && screen.value != Screen.Understood(id)) show(Screen.Understood(id))
        }
    }

    fun answerTheme(entryId: Long, label: String, fits: Boolean) { viewModelScope.launch { dao.answer(entryId, label, fits) } }

    fun deleteEntry(id: Long) = act {
        val entry = dao.diary(id) ?: return@act
        val themes = dao.themesOf(id)
        dao.deleteDiary(id)
        leaveFlow()
        say("Eintrag gelöscht") {
            dao.insert(entry)
            dao.addThemes(themes)
        }
    }

    // --- Abendkarte -----------------------------------------------------------------------------

    fun openEvening(day: Long = ZonedDateTime.now(clock).toLocalDate().toEpochDay()) = act {
        if (evening.day != day) evening = dao.evening(day) ?: EveningCard(day)
        show(Screen.Evening(0))
    }

    fun editEvening(change: (EveningCard) -> EveningCard) {
        evening = change(evening).let { if (it.urge == 0) it.copy(acted = null) else it }
    }

    fun nextEveningPage() = act {
        val page = (screen.value as? Screen.Evening)?.page ?: return@act
        if (page < EVENING_PAGES - 1) return@act show(Screen.Evening(eveningPage(page, 1)))
        dao.upsert(evening.copy(good = evening.good.trim()))
        evening = EveningCard(0)
        leaveFlow()
        say("Abendkarte gespeichert")
    }

    /** Ohne Drang entfällt die Frage, ob danach gehandelt wurde. */
    private fun eveningPage(page: Int, by: Int): Int = (page + by).let { if (it == 1 && evening.urge == 0) it + by else it }

    // --- Verhaltensanalyse ----------------------------------------------------------------------

    fun openAnalysis(checkInId: Long) = act {
        if (analysis.checkInId != checkInId) analysis = dao.analysis(checkInId) ?: ChainAnalysis(checkInId, clock.millis())
        show(Screen.Analysis(0))
    }

    fun editAnalysis(page: Int, answer: String) { analysis = analysis.with(page, answer) }

    fun nextAnalysisPage() = act {
        val page = (screen.value as? Screen.Analysis)?.page ?: return@act
        if (page < analysis.answers.lastIndex) return@act show(Screen.Analysis(page + 1))
        val text = analysis.answers.filter(String::isNotEmpty)
        if (text.isEmpty()) {
            say("Nichts ausgewählt, also nichts gespeichert.")
            return@act leaveFlow()
        }
        dao.upsert(analysis)
        val prevention = analysis.prevention
        analysis = ChainAnalysis(0, 0)
        _reading.value = null
        show(Screen.AnalysisSaved(prevention))
        viewModelScope.launch {
            val crisis = reader.crisis(text.joinToString(". "))
            _reading.value = Reading(emptySet(), crisis, byModel = true)
            if (crisis && screen.value !is Screen.Player && screen.value !is Screen.AnalysisSaved) show(Screen.AnalysisSaved(prevention))
        }
    }

    fun deleteAnalysis(checkInId: Long) = act {
        val old = dao.analysis(checkInId) ?: return@act
        dao.deleteAnalysis(checkInId)
        leaveFlow()
        say("Analyse gelöscht") { dao.upsert(old) }
    }

    // --- Woche ----------------------------------------------------------------------------------

    fun moveWeek(by: Int) = weeksBack.update { (it - by).coerceAtLeast(0) }

    fun mutePattern(title: String) = act {
        saveSettings { it.copy(muted = it.muted + title) }
        leaveFlow()
        say("Gemerkt. Die App nennt das nicht mehr.") { saveSettings { it.copy(muted = it.muted - title) } }
    }

    fun unmuteAll() = edit { it.copy(muted = emptySet()) }

    // --- Einstellungen --------------------------------------------------------------------------

    fun finishWelcome() = act {
        saveSettings { it.copy(welcomed = true, introduced = true) }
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

    private suspend fun outcomes() = dao.runs().first().mapNotNull { it.outcome() }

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
        const val DRAFT_PAGES = 3
        const val EVENING_PAGES = 5
        private const val DRAFT = "draft"
        private const val SEPARATOR = "\u001F"
        private const val DRAFT_DELAY_MS = 500L
        private const val QUESTION_OPEN_MS = 3 * 60 * 60_000L
        internal const val FRESH_MS = 30 * 60_000L
    }
}
