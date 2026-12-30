package de.stressapp.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.stressapp.data.AppDao
import de.stressapp.data.BoxItem
import de.stressapp.data.ChainAnalysis
import de.stressapp.data.CheckIn
import de.stressapp.data.DayNote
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
import de.stressapp.data.counts
import de.stressapp.data.diaryItems
import de.stressapp.data.historyOf
import de.stressapp.data.outcome
import de.stressapp.data.packed
import de.stressapp.data.surveyStats
import de.stressapp.data.thing
import de.stressapp.data.triggerList
import de.stressapp.data.value
import de.stressapp.data.with
import de.stressapp.domain.Area
import de.stressapp.domain.Band
import de.stressapp.domain.BoxCatalog
import de.stressapp.domain.DayBar
import de.stressapp.domain.Kind
import de.stressapp.domain.LevelGap
import de.stressapp.domain.Journey
import de.stressapp.domain.LevelPoint
import de.stressapp.domain.Outcome
import de.stressapp.domain.Packed
import de.stressapp.domain.Place
import de.stressapp.domain.Playback
import de.stressapp.domain.Reason
import de.stressapp.domain.ReminderPlan
import de.stressapp.domain.Sense
import de.stressapp.domain.SkillCatalog
import de.stressapp.domain.Step
import de.stressapp.domain.Strength
import de.stressapp.domain.Survey
import de.stressapp.domain.SurveyStats
import de.stressapp.domain.Thing
import de.stressapp.domain.Vulnerable
import de.stressapp.domain.WeekReview
import de.stressapp.domain.dayBars
import de.stressapp.domain.isThing
import de.stressapp.domain.levelGap
import de.stressapp.domain.Delivery
import de.stressapp.domain.ReminderLog
import de.stressapp.domain.missedReminders
import de.stressapp.domain.todaysReminders
import de.stressapp.domain.nextInChain
import de.stressapp.domain.pick
import de.stressapp.domain.suggest
import de.stressapp.domain.suggestFor
import de.stressapp.domain.weekReview
import de.stressapp.llm.Dictation
import de.stressapp.llm.EntryReader
import de.stressapp.llm.LanguageModel
import de.stressapp.llm.Reading
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters
import kotlinx.coroutines.CancellationException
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
import kotlinx.coroutines.withTimeoutOrNull

/** Was die App dem Wecker des Handys sagt. */
interface Alarms {
    suspend fun reschedule(plan: ReminderPlan)
    fun followUp(runId: Long, at: ZonedDateTime)
    fun cancelFollowUp(runId: Long)
    fun probe(at: ZonedDateTime)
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
    /** Stunde und was aus der Frage wurde */
    val remindersToday: List<Pair<Int, String>> = emptyList(),
    val diary: List<DiaryItem> = emptyList(),
    val eveningDone: Boolean = false,
    /** Eintrag, zu dem die App eine Verhaltensanalyse anbietet */
    val peak: CheckIn? = null,
    val usedToday: List<String> = emptyList(),
    val week: WeekReview? = null,
    val weeksBack: Int = 0,
    val hasEarlierWeek: Boolean = false,
    val hasEntries: Boolean = false,
    /** Alle Gegenstände, die je in der Box waren, auch für alte Durchgänge */
    val things: Map<String, Thing> = emptyMap(),
    val box: List<Packed> = emptyList(),
    /** Das Level weicht seit zwei Wochen regelmäßig von der eigenen Zahl ab */
    val gap: LevelGap? = null,
    val surveys: SurveyStats? = null,
) {
    fun name(id: String): String = if (id == BoxCatalog.CHAIN_ID) "Etwas aus der Skill-Box" else things[id]?.name ?: SkillCatalog[id].name

    /** Der Gegenstand, den die Skillskette jetzt nennen würde. */
    val chainThing: Packed? get() = pick(box, outcomes, Band.HIGH)

    val numberOnly get() = settings.numberOnlyOn == now.toLocalDate()

    val pausedToday get() = settings.pausedOn == now.toLocalDate()

    /** Die Abfrage, die gerade dran ist, zum Beispiel 14 um 15:20 Uhr. */
    val slot: Int? get() = settings.plan.hours.lastOrNull { it <= now.hour }?.takeIf { now.hour <= ReminderPlan.LAST_HOUR + 1 }
    val lastToday: CheckIn? get() = recentCheckIns.lastOrNull { Instant.ofEpochMilli(it.at).atZone(now.zone).toLocalDate() == now.toLocalDate() }
    val questionDue: Boolean get() = !pausedToday && slot != null && bars.none { it.hour == slot && it.stress != null } &&
        (lastToday?.let { now.toInstant().toEpochMilli() - it.at > AppViewModel.FRESH_MS } ?: true)
    val eveningDue: Boolean get() = now.hour >= EVENING_FROM && !eveningDone

    private companion object { const val EVENING_FROM = 19 }
}

/** Ob sich im Tagebuch gerade sprechen lässt. */
enum class Speech { UNAVAILABLE, NEEDS_DOWNLOAD, LOADING, READY, LISTENING, FINISHING }

/** Kurze Meldung am unteren Rand. */
data class Message(val text: String, val undo: Boolean = false)

private data class Stored(val checkIns: List<CheckIn>, val runs: List<SkillRun>, val settings: Settings, val reminders: List<Reminder>)
private data class Written(val entries: List<DiaryEntry>, val themes: List<EntryTheme>, val evenings: List<EveningCard>, val analyses: List<ChainAnalysis>)
private data class Around(val notes: List<DayNote>, val box: List<BoxItem>, val weeksBack: Int)

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModel(private val dao: AppDao, private val alarms: Alarms, private val clock: Clock, private val reader: EntryReader, private val dictation: Dictation) : ViewModel() {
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

    /** Die Antworten der laufenden Abfrage. Gespeichert wird nach jedem Tipp. */
    var survey by mutableStateOf(Survey(0))
        private set
    private var surveyStart = 0L
    private var skippedNote: Pair<Long, Vulnerable>? = null

    var speech by mutableStateOf(Speech.UNAVAILABLE)
        private set
    /** So viel vom Sprachpaket ist schon geladen. */
    var speechBytes by mutableLongStateOf(0)
        private set
    private var speaking: Job? = null

    private val weeksBack = MutableStateFlow(0)
    private var undo: (suspend () -> Unit)? = null
    private var draftSave: Job? = null

    val state: StateFlow<UiState> = now.flatMapLatest { t ->
        combine(
            combine(dao.checkInsSince(0), dao.runs(), dao.settings(), dao.remindersSince(t.minusDays(1).toInstant().toEpochMilli())) { c, r, s, m -> Stored(c, r, Settings.from(s), m) },
            combine(dao.diarySince(0), dao.themes(), dao.evenings(), dao.analyses(), ::Written),
            combine(dao.dayNotes(), dao.boxItems(), weeksBack, ::Around),
        ) { stored, written, around -> uiState(t, stored, written, around) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, UiState(now.value))

    private fun uiState(t: ZonedDateTime, stored: Stored, written: Written, around: Around): UiState {
        val (checkIns, runs, settings, reminders) = stored
        val back = around.weeksBack
        val things = around.box.mapNotNull { it.thing() }.associateBy { it.id }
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
            bars = dayBars(settings.plan.hours, checkIns.map { local(it.at) to it.value }.filter { it.first.toLocalDate() == today }.map { it.first.toLocalTime() to it.second }),
            recentCheckIns = checkIns.filter { it.at >= yesterday },
            checkIns = checkIns,
            outcomes = done.mapNotNull { r -> r.outcome() },
            practiced = done.map { it.skillId }.toSet(),
            openQuestion = runs.lastOrNull { it.askAt != null && nowMs - (it.finishedAt ?: 0) <= QUESTION_OPEN_MS },
            missedReminders = missedReminders(reminders.map { it.plannedAt to it.firedAt }, nowMs),
            remindersToday = todaysReminders(settings.plan.hours, reminders.map { r -> ReminderLog(local(r.plannedAt), r.firedAt?.let(::local), r.outcome?.let(Delivery::valueOf)) }, t),
            diary = diaryItems(written.entries, written.themes, written.analyses, written.evenings, checkIns, t.zone),
            eveningDone = written.evenings.any { it.day == today.toEpochDay() },
            peak = analysisDue(checkIns + calmAfter, written.analyses, nowMs),
            usedToday = done.filter { local(it.startedAt).toLocalDate() == today }.map { things[it.skillId]?.name ?: SkillCatalog[it.skillId].name }.distinct(),
            week = weekReview(historyOf(checkIns, runs, written.entries, written.themes, written.evenings, around.notes, t.zone), if (back == 0) today else monday.plusDays(6), settings.muted),
            weeksBack = back,
            hasEarlierWeek = checkIns.firstOrNull()?.let { local(it.at).toLocalDate() < monday } == true,
            hasEntries = checkIns.isNotEmpty(),
            things = things,
            box = around.box.mapNotNull { it.packed() },
            gap = levelGap(
                checkIns.filter { it.counts }.mapNotNull { c -> c.level?.let { LevelPoint(local(c.at).toLocalDate(), c.stress, it) } }
                    .filter { p -> settings.levelSince?.let { p.day >= it } ?: true },
                today,
            ),
            surveys = surveyStats(checkIns),
        )
    }

    /** @param stress was gerade gilt, @param before eigene Zahl, nur sie wird vorher und nachher verglichen */
    private data class ChainSession(val checkInId: Long?, val chain: List<String>, val done: List<String>, val stress: Int, val before: Int, val helped: Boolean = true, val manual: Boolean = false)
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
        // Wer den Bildschirm wechselt, spricht nicht mehr ins Tagebuch.
        viewModelScope.launch { screen.collect { hush() } }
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
        is Screen.Question -> show(if (s.index > 0) s.copy(index = s.index - 1) else Screen.ChangeStress(s.checkInId))
        is Screen.Compare if survey.answers.isNotEmpty() -> show(Screen.Question(s.checkInId, survey.answers.lastIndex))
        is Screen.Note if survey.answers.isNotEmpty() -> show(Screen.Question(s.checkInId, survey.answers.lastIndex))
        is Screen.Reasons if survey.answers.isNotEmpty() -> show(Screen.Question(s.checkInId, survey.answers.lastIndex))
        else -> close()
    }

    /** Schließt den ganzen Ablauf. Was schon gespeichert ist, bleibt. */
    fun close() {
        when (screen.value) {
            is Screen.Player -> {
                // Die Traumreise endet nicht mittendrin, der Rückweg in den Raum gehört dazu.
                _playback.value?.returnTo(Journey.HOME)?.let { _playback.value = it; return }
                say("Übung beendet")
                return finishPlayer(completed = false)
            }
            is Screen.Write -> if (draft.any(String::isNotBlank)) say("Gemerkt. Du kannst später weiterschreiben.")
            is Screen.Question, is Screen.Compare, is Screen.Note, is Screen.Reasons, is Screen.Mood, is Screen.Suggest -> say("Gespeichert")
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

    /** Der Hinweis auf Hilfe und der Ablauf, den er unterbrochen hat. */
    private var interrupted: Pair<Screen.Flow, Screen.Flow>? = null

    /**
     * Zeigt den Hinweis auf Hilfe. Läuft gerade eine Übung, kommt er direkt danach, damit er nie verloren geht.
     * Nach dem Schließen geht es dort weiter, wo er unterbrochen hat.
     */
    private suspend fun showHint(on: Screen.Flow, reading: Reading) {
        val current = screen.first { it !is Screen.Player }
        _reading.value = reading
        if (current == on) return
        interrupted = (current as? Screen.Flow)?.takeIf { it !is Screen.Understood && it !is Screen.AnalysisSaved }?.let { on to it }
        show(on)
    }

    private fun leaveFlow() {
        val back = interrupted?.takeIf { it.first == screen.value }?.second
        interrupted = null
        if (back != null) show(back) else dropFlow()
    }

    private fun dropFlow() = stack.update { s ->
        val rest = if (s.last() is Screen.Flow) s.dropLastWhile { it is Screen.Flow } else s.dropLast(1)
        rest.ifEmpty { listOf(Screen.Home) }
    }

    private fun show(flow: Screen.Flow) = stack.update { s ->
        // Beim Kaltstart aus einer Benachrichtigung liegt unten noch der Ladebildschirm.
        s.dropLastWhile { it is Screen.Flow }.map { if (it == Screen.Loading) Screen.Home else it } + flow
    }

    // --- Abfrage --------------------------------------------------------------------------------

    fun askStress() = show(Screen.EnterStress)

    /** Die Benachrichtigung wurde angetippt. Von überall geht es zur Frage, Angefangenes bleibt gemerkt. */
    fun openQuestion() {
        if (screen.value is Screen.Write && draft.any(String::isNotBlank)) say("Gemerkt. Du kannst später weiterschreiben.")
        askStress()
    }

    /**
     * Die App wurde ohne Tipp auf die Benachrichtigung geöffnet, während sie noch wartete.
     * @param askedAt seit wann die Frage in der Leiste stand
     */
    fun offerQuestion(askedAt: Long) {
        viewModelScope.launch {
            screen.first { it != Screen.Loading }
            if ((dao.lastCheckIn()?.at ?: 0) >= askedAt) return@launch
            when (screen.value) {
                Screen.Loading, Screen.Welcome, Screen.EnterStress, is Screen.Player -> Unit
                // Hier ginge ein halb getippter Name verloren.
                is Screen.Flow, Screen.OwnThing, Screen.ChainEdit -> say("Auf „Heute“ wartet noch eine Frage.")
                is Screen.Tab, is Screen.Detail -> askStress()
            }
        }
    }

    /** Neuer Eintrag, oder die Korrektur des letzten, wenn „Zahl ändern“ offen ist. */
    fun enterStress(stress: Int) = act {
        // Ein zweiter Tipp auf den ausblendenden Bildschirm legt keinen zweiten Eintrag an.
        screen.value.let { if (it !is Screen.Tab && it != Screen.EnterStress && it !is Screen.ChangeStress) return@act }
        val old = (screen.value as? Screen.ChangeStress)?.let { dao.checkIn(it.checkInId) }
        val settings = settings()
        val high = Band.of(stress) == Band.HIGH
        val now = ZonedDateTime.now(clock)
        // Ab 7 geht es ohne Umweg zu den Skills. Antworten zu einer falschen Zahl gelten dann nicht mehr.
        survey = Survey(old?.version ?: Survey.versionFor(now.toLocalDate(), now.hour), if (old == null || high) emptyList() else Survey.parse(old.answers), settings.levelShift)
        val id = if (old != null) {
            dao.update(old.copy(stress = stress, suggested = false, ownCounts = false, level = survey.level, answers = survey.text))
            old.id
        } else {
            dao.insert(CheckIn(at = clock.millis(), stress = stress))
        }
        surveyStart = clock.millis()
        refresh()
        when {
            high -> startChain(id, stress, stress)
            survey.done -> weigh(id)
            settings.numberOnlyOn == now.toLocalDate() -> conclude(id)
            else -> show(Screen.Question(id, survey.answers.size))
        }
    }

    fun changeStress() {
        val id = when (val s = screen.value) {
            is Screen.Question -> s.checkInId
            is Screen.Compare -> s.checkInId
            is Screen.Reasons -> s.checkInId
            is Screen.Mood -> s.checkInId
            is Screen.Suggest -> s.checkInId
            is Screen.Chain -> session?.checkInId
            else -> null
        } ?: return
        show(Screen.ChangeStress(id))
    }

    /**
     * @param index Frage, zu der der Tipp gehört. Ein zweiter Tipp auf den ausblendenden Bildschirm zählt nicht für die nächste.
     * @param answer 0 bis 4, null für „Weiß ich nicht“
     */
    fun answerQuestion(index: Int, answer: Int?) = act {
        val s = (screen.value as? Screen.Question)?.takeIf { it.index == index } ?: return@act
        survey = survey.copy(answers = survey.answers.take(index) + answer + survey.answers.drop(index + 1))
        val checkIn = dao.checkIn(s.checkInId) ?: return@act goHome()
        dao.update(checkIn.copy(level = survey.level, answers = survey.text, version = survey.version, ownCounts = false, tookMs = if (survey.done) checkIn.tookMs ?: (clock.millis() - surveyStart) else null))
        if (survey.done) weigh(s.checkInId) else show(s.copy(index = index + 1))
    }

    /** Heute keine Fragen mehr, nur noch die Zahl. */
    fun numberOnlyToday() = act {
        val s = screen.value as? Screen.Question ?: return@act
        saveSettings { it.copy(numberOnlyOn = ZonedDateTime.now(clock).toLocalDate()) }
        survey = survey.copy(answers = emptyList())
        dao.checkIn(s.checkInId)?.let { dao.update(it.copy(level = null, answers = "")) }
        conclude(s.checkInId)
        say("Heute fragt die App nur noch nach der Zahl.") { saveSettings { it.copy(numberOnlyOn = null) } }
    }

    fun askAllAgain() = edit { it.copy(numberOnlyOn = null) }

    /** Liegen Zahl und Level weit auseinander, entscheidet der Mensch. */
    private suspend fun weigh(id: Long) {
        val own = dao.checkIn(id)?.stress ?: return goHome()
        if (survey.differsFrom(own)) show(Screen.Compare(id, own, survey.level!!)) else respond(id)
    }

    fun choose(own: Boolean) = act {
        val s = screen.value as? Screen.Compare ?: return@act
        dao.checkIn(s.checkInId)?.let { dao.update(it.copy(ownCounts = own)) }
        respond(s.checkInId)
    }

    /** Hohes Level zur Skillskette, starker Drang oder Abstand zum passenden Skill, sonst weiter fragen. */
    private suspend fun respond(id: Long) {
        val checkIn = dao.checkIn(id) ?: return goHome()
        val urgent = survey.urgent
        when {
            Band.of(checkIn.value) == Band.HIGH -> startChain(id, checkIn.value, checkIn.stress, urgent?.skillId)
            urgent != null -> offer(
                checkIn, listOf(urgent.skillId),
                if (urgent == Area.URGE) "Der Drang ist gerade stark. Verschaff dir zuerst eine kurze Pause." else "Das bringt dich zuerst wieder näher an den Moment.",
            )
            else -> askNote(id)
        }
    }

    private suspend fun askNote(id: Long) {
        val now = ZonedDateTime.now(clock)
        val day = now.toLocalDate().toEpochDay()
        val note = dao.dayNote(day)
        val kind = Vulnerable.at(now.hour)?.takeIf { it != skippedNote?.takeIf { s -> s.first == day }?.second }
        val known = when (kind) { Vulnerable.SLEEP -> note?.sleep ?: dao.evening(day)?.sleep; Vulnerable.FOOD -> note?.hungry; Vulnerable.PAIN -> note?.pain; null -> true }
        if (kind != null && known == null) show(Screen.Note(id, kind)) else askReason(id)
    }

    fun answerNote(change: ((DayNote) -> DayNote)?) = act {
        val s = screen.value as? Screen.Note ?: return@act
        val day = ZonedDateTime.now(clock).toLocalDate().toEpochDay()
        if (change == null) skippedNote = day to s.kind else dao.upsert(change(dao.dayNote(day) ?: DayNote(day)))
        askReason(s.checkInId)
    }

    private suspend fun askReason(id: Long) {
        val checkIn = dao.checkIn(id) ?: return goHome()
        if (Band.of(checkIn.value) == Band.MID) show(Screen.Reasons(id, checkIn.value, checkIn.computed)) else conclude(id)
    }

    /** @param known false für „Weiß ich nicht“ */
    fun finishReasons(known: Boolean) = act {
        val s = screen.value as? Screen.Reasons ?: return@act
        if (!known) edits.withLock { dao.checkIn(s.checkInId)?.let { dao.update(it.copy(triggers = "")) } }
        conclude(s.checkInId)
    }

    /** Schlägt eine Übung vor oder fragt nach der Stimmung. */
    private suspend fun conclude(id: Long) {
        val checkIn = edits.withLock { dao.checkIn(id) } ?: return goHome()
        val reasons = Reason.of(checkIn.triggerList())
        val band = Band.of(checkIn.value)
        when {
            checkIn.counts && band == Band.MID && dao.suggestionsSince(startOfToday()) < MAX_SUGGESTIONS -> {
                val tip = reasons.firstNotNullOfOrNull { it.tip }
                val cause = reasons.firstOrNull { it.skillIds.isNotEmpty() }
                val area = survey.strongest.takeIf { cause == null }
                offer(checkIn, cause?.let { reasons.flatMap(Reason::skillIds) } ?: listOfNotNull(area?.skillId), when {
                    cause != null -> listOfNotNull("Passt zu „${cause.label}“.", tip).joinToString(" ")
                    area != null -> "Am stärksten war „${area.label}“. Dazu passt das hier."
                    else -> null
                })
            }
            band == Band.LOW && survey.extreme != null -> offer(checkIn, listOf(survey.extreme!!.skillId), "Insgesamt ist es ruhig, aber „${survey.extreme!!.label}“ war sehr stark.")
            else -> show(Screen.Mood(id, checkIn.value, checkIn.computed))
        }
    }

    private suspend fun offer(checkIn: CheckIn, fitting: List<String>, why: String?) {
        val outcomes = outcomes()
        // Wer sich weit weg fühlt, soll nicht noch weiter weg reisen.
        val calm = if ((survey.answer(Area.DISTANCE) ?: 0) >= NOTICEABLE) SkillCatalog.calm - Journey.ID else SkillCatalog.calm
        val skills = if (fitting.isEmpty()) suggest(calm, outcomes) else suggestFor(fitting.distinct(), calm, outcomes)
        val thing = pick(dao.boxItems().first().mapNotNull { it.packed() }, outcomes, Band.MID)
        edits.withLock { dao.checkIn(checkIn.id)?.let { dao.update(it.copy(suggested = true)) } }
        show(Screen.Suggest(checkIn.id, checkIn.value, skills + listOfNotNull(thing?.id), checkIn.computed, why))
    }

    private val CheckIn.computed get() = level != null && !ownCounts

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
            is Screen.Reasons -> s.checkInId
            is Screen.Closing -> s.checkInId
            else -> null
        } ?: return
        viewModelScope.launch { edits.withLock { dao.checkIn(id)?.let { dao.update(change(it)) } } }
    }

    // --- Skillskette ----------------------------------------------------------------------------

    fun startChainNow() = act { startChain(null, null) }

    /** @param first kommt vor der eigenen Kette dran */
    private suspend fun startChain(checkInId: Long?, stress: Int?, own: Int? = null, first: String? = null) {
        val since = clock.millis() - FRESH_MS
        val last = dao.lastCheckIn()?.takeIf { it.at >= since }
        // Die Zahl nach einem Skill ist neuer als die der Abfrage davor.
        val measured = dao.runs().first().filter { it.after != null && (it.finishedAt ?: 0) >= maxOf(since, last?.at ?: 0) }.maxByOrNull { it.finishedAt!! }?.after
        val thing = pick(dao.boxItems().first().mapNotNull { it.packed() }, outcomes(), Band.HIGH)?.id
        // Ohne passenden Gegenstand entfällt der Schritt.
        val chain = (listOfNotNull(first) + settings().chain.mapNotNull { if (it == BoxCatalog.CHAIN_ID) thing else it }).distinct()
            .ifEmpty { SkillCatalog.defaultChain }
        session = ChainSession(
            checkInId ?: last?.id, chain, emptyList(), stress ?: measured ?: last?.value ?: Band.HIGH.range.first,
            before = own ?: measured ?: last?.stress ?: Band.HIGH.range.first, manual = stress == null,
        )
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
        val next = nextInChain(s.chain, s.done, s.helped) { kind(it) }
        if (next == null) show(Screen.Closing(s.checkInId, s.stress, chain = true, chainDone = true))
        else show(Screen.Chain(next, s.done.size + 1, s.chain.size, s.before, s.manual))
    }

    fun startChainSkill() = act {
        val c = screen.value as? Screen.Chain ?: return@act
        val start = Start(c.skillId, session?.checkInId, c.stress, chain = true)
        if (isThing(c.skillId)) useThing(start) else begin(start)
    }

    private fun kind(id: String): Kind = when {
        !isThing(id) -> SkillCatalog[id].kind
        id == "box:kuehlpack" -> Kind.KAELTE
        else -> Kind.SINNE
    }

    fun enterChainAfter(stress: Int) = act {
        val s = screen.value as? Screen.AfterChain ?: return@act
        val run = dao.run(s.runId) ?: return@act
        dao.update(run.copy(after = stress))
        session = session?.copy(stress = stress, before = stress, helped = stress < s.before)
        val next = session?.let { nextInChain(it.chain, it.done, it.helped) { id -> kind(id) } }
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
        val start = Start(skillId, s.checkInId, dao.checkIn(s.checkInId)?.stress ?: s.stress, chain = false)
        if (isThing(skillId)) useThing(start) else begin(start)
    }

    fun startPractice(skillId: String) = act { begin(Start(skillId, null, null, chain = false)) }

    fun acceptCaution() = act {
        val start = pendingStart ?: return@act
        saveSettings { it.copy(cautionsSeen = it.cautionsSeen + start.skillId) }
        play(start)
    }

    private suspend fun begin(start: Start) {
        if (SkillCatalog[start.skillId].short != null) {
            pendingStart = start
            show(Screen.Ready(start.skillId))
        } else if (SkillCatalog[start.skillId].caution != null && start.skillId !in settings().cautionsSeen) {
            pendingStart = start
            show(Screen.Caution(start.skillId, start.chain))
        } else {
            play(start)
        }
    }

    fun startReady(short: Boolean) = act {
        val start = pendingStart ?: return@act
        val skill = SkillCatalog[start.skillId]
        play(start, skill.short?.steps.takeIf { short } ?: skill.steps)
    }

    fun notReady() = act { begin((pendingStart ?: return@act).copy(skillId = Area.DISTANCE.skillId)) }

    private suspend fun play(start: Start, steps: List<Step> = SkillCatalog[start.skillId].steps) {
        pendingStart = null
        val id = dao.insert(SkillRun(skillId = start.skillId, checkInId = start.checkInId, startedAt = clock.millis(), before = start.before, chain = start.chain))
        _answers.value = emptyMap()
        _playback.value = Playback(steps)
        show(Screen.Player(id, start.skillId, start.chain))
    }

    fun tick(ms: Long) = advance { it.tick(ms) }
    fun nextStep() = advance { it.next() }

    private fun advance(move: (Playback) -> Playback) {
        val next = move(_playback.value ?: return)
        _playback.value = next
        if (next.finished) finishPlayer(completed = !next.cutShort)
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
        if (completed) complete(run) else {
            dao.update(run)
            // In der Kette zurück zum Skill: Dort lässt sich ein anderer wählen.
            if (run.chain) showNextInChain() else leaveFlow()
        }
        refresh()
    }

    /** Ein Gegenstand braucht keine geführte Übung, die Anleitung steht schon da. */
    private suspend fun useThing(start: Start) {
        val run = SkillRun(skillId = start.skillId, checkInId = start.checkInId, startedAt = clock.millis(), finishedAt = clock.millis(), before = start.before, completed = true, chain = start.chain)
        complete(run.copy(id = dao.insert(run)))
        refresh()
    }

    private suspend fun complete(run: SkillRun) = when {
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

    // --- Skill-Box ------------------------------------------------------------------------------

    /** @param place null nimmt den Gegenstand aus der Box */
    fun pack(id: String, place: Place?) = act { dao.upsert((dao.boxItem(id) ?: BoxItem(id)).copy(place = place?.name)) }

    fun addOwn(name: String, sense: Sense, strength: Strength, place: Place) = act {
        if (name.isBlank()) return@act say("Gib dem Gegenstand zuerst einen Namen.")
        val id = "${Thing.PREFIX}eigen-${clock.millis()}"
        dao.upsert(BoxItem(id, place.name, name = name.trim(), sense = sense.name, strength = strength.name))
        stack.update { it.dropLast(1) + Screen.BoxThing(id) }
    }

    /** In Ruhe ausprobiert: Ab jetzt schlägt die App den Gegenstand vor. */
    fun triedThing(id: String) = act {
        val item = dao.boxItem(id) ?: return@act
        val thing = item.thing() ?: return@act
        val strong = Band.HIGH.range.first in thing.range
        val firstStrong = strong && pick(dao.boxItems().first().mapNotNull { it.packed() }, emptyList(), Band.HIGH) == null
        dao.upsert(item.copy(tried = true))
        dao.insert(SkillRun(skillId = id, checkInId = null, startedAt = clock.millis(), finishedAt = clock.millis(), before = null, completed = true))
        val chain = settings().chain
        when {
            firstStrong && BoxCatalog.CHAIN_ID !in chain && chain.size < MAX_CHAIN -> {
                saveSettings { it.copy(chain = it.chain.take(1) + BoxCatalog.CHAIN_ID + it.chain.drop(1)) }
                say("Deine Skillskette hat jetzt einen Schritt mit der Skill-Box.") { saveSettings { it.copy(chain = it.chain - BoxCatalog.CHAIN_ID) } }
            }
            else -> say(if (strong && BoxCatalog.CHAIN_ID in chain) "Kann jetzt in deiner Skillskette vorkommen." else "Gemerkt. Die App schlägt das jetzt vor, wenn es passt.")
        }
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

    /** Beim Wechsel in eine andere App sofort sichern und das Mikrofon ausschalten. */
    fun keepDraft() {
        hush()
        if (draftSave?.isActive == true) {
            draftSave?.cancel()
            viewModelScope.launch { saveDraft() }
        }
    }

    // --- Sprechen im Tagebuch -------------------------------------------------------------------

    fun checkSpeech() {
        if (speech != Speech.UNAVAILABLE) return
        viewModelScope.launch {
            speech = when (withTimeoutOrNull(SPEECH_CHECK_MS) { dictation.status() }) {
                LanguageModel.Status.READY -> Speech.READY
                LanguageModel.Status.NEEDS_DOWNLOAD -> Speech.NEEDS_DOWNLOAD
                else -> Speech.UNAVAILABLE
            }
        }
    }

    fun loadSpeech() {
        if (speech != Speech.NEEDS_DOWNLOAD) return
        speech = Speech.LOADING
        speechBytes = 0
        viewModelScope.launch {
            speech = try {
                dictation.download { speechBytes = it }
                Speech.READY
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                say("Das Sprachpaket ließ sich nicht laden. Prüf das WLAN und versuch es noch einmal.")
                Speech.NEEDS_DOWNLOAD
            }
        }
    }

    /** Hängt das Gesprochene an den Text der offenen Seite an. Jedes Wort steht sofort im Entwurf, so geht nichts verloren. */
    fun speak() {
        val page = (screen.value as? Screen.Write)?.page ?: return
        if (speech != Speech.READY) return
        speech = Speech.LISTENING
        val before = draft[page]
        speaking = viewModelScope.launch {
            var spoken = ""
            try {
                dictation.listen().collect {
                    editDraft(page, joinSpoken(before, joinSpoken(spoken, it.text)))
                    if (it.done) spoken = joinSpoken(spoken, it.text)
                }
                if (draft[page] == before) say("Ich habe nichts verstanden. Versuch es noch einmal.")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                say("Das Zuhören hat nicht geklappt. Was schon dasteht, bleibt.")
            } finally {
                speech = Speech.READY
            }
        }
    }

    /** Fertig gesprochen. Die letzten Wörter kommen noch, dann lässt sich der Text ändern. */
    fun stopSpeaking() {
        if (speech != Speech.LISTENING) return
        speech = Speech.FINISHING
        val job = speaking
        viewModelScope.launch {
            withTimeoutOrNull(LAST_WORDS_MS) {
                try { dictation.stop() } catch (e: CancellationException) { throw e } catch (_: Exception) { job?.cancel() }
                job?.join()
            }
            job?.cancel()
        }
    }

    private fun hush() { speaking?.cancel() }

    private fun joinSpoken(before: String, spoken: String): String = when {
        spoken.isBlank() -> before
        before.isEmpty() || before.last().isWhitespace() -> before + spoken.trim()
        else -> before + " " + spoken.trim()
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
            if (r.crisis) {
                // Auch wenn der Eintrag schon geschlossen oder gelöscht ist.
                showHint(Screen.Understood(id), r)
                dao.update(entry.copy(id = id, hintShown = true))
            } else if (screen.value == Screen.Understood(id)) _reading.value = r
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
        if (evening.day != day) evening = dao.evening(day) ?: EveningCard(day, sleep = dao.dayNote(day)?.sleep)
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
            if (crisis) showHint(Screen.AnalysisSaved(prevention), Reading(emptySet(), crisis = true, byModel = true))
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

    /** @param shift null lässt das Level, wie es ist. In beiden Fällen beginnt der Vergleich von vorn. */
    fun adjustLevel(shift: Int?) = act {
        val old = settings()
        saveSettings { it.copy(levelShift = it.levelShift + (shift ?: 0), levelSince = ZonedDateTime.now(clock).toLocalDate()) }
        say(if (shift == null) "Das Level bleibt, wie es ist." else "Das Level ist angepasst.") { saveSettings { it.copy(levelShift = old.levelShift, levelSince = old.levelSince) } }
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
    fun probeReminder() {
        alarms.probe(ZonedDateTime.now(clock).plusMinutes(1))
        say("Sperr jetzt das Handy. In einer Minute kommt eine Probe.")
    }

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
        private const val SPEECH_CHECK_MS = 10_000L
        private const val LAST_WORDS_MS = 5_000L
        /** Antwort „deutlich“ */
        private const val NOTICEABLE = 2
        private const val DRAFT = "draft"
        private const val SEPARATOR = "\u001F"
        private const val DRAFT_DELAY_MS = 500L
        private const val QUESTION_OPEN_MS = 3 * 60 * 60_000L
        internal const val FRESH_MS = 30 * 60_000L
    }
}
