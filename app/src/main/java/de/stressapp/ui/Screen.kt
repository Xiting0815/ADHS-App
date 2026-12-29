package de.stressapp.ui

import de.stressapp.domain.Pattern

/** Alle Bildschirme. „Flow“ sind Schritte eines Ablaufs, sie ersetzen sich gegenseitig. */
sealed interface Screen {
    /** Einer der vier Bereiche, die unten immer erreichbar sind. */
    sealed interface Tab : Screen
    sealed interface Flow : Screen
    sealed interface Detail : Screen

    data object Loading : Screen
    data object Welcome : Screen

    data object Home : Tab
    data object Diary : Tab
    data object Skills : Tab
    data object Week : Tab

    data object EnterStress : Flow
    data class Mood(val checkInId: Long, val stress: Int) : Flow
    data class Saved(val checkInId: Long, val stress: Int) : Flow
    data class ChangeStress(val checkInId: Long) : Flow
    data class Suggest(val checkInId: Long, val stress: Int, val skillIds: List<String>) : Flow

    /** @param manual von Hand gestartet, dann gibt es keine eben eingetragene Zahl zum Ändern */
    data class Chain(val skillId: String, val position: Int, val total: Int, val stress: Int, val manual: Boolean = false) : Flow
    data class Caution(val skillId: String, val chain: Boolean) : Flow
    data class Player(val runId: Long, val skillId: String, val chain: Boolean) : Flow
    data class AfterChain(val runId: Long, val skillId: String, val before: Int, val after: Int?, val nextSkillId: String?) : Flow
    data class Waiting(val runId: Long, val skillId: String) : Flow
    data class After(val runId: Long, val skillId: String, val before: Int) : Flow
    data class Result(val checkInId: Long?, val before: Int, val after: Int) : Flow
    data class Practiced(val skillId: String) : Flow
    data class Closing(val checkInId: Long?, val stress: Int, val chain: Boolean, val chainDone: Boolean) : Flow

    data class Write(val page: Int) : Flow
    data class Understood(val entryId: Long) : Flow
    data class Evening(val page: Int) : Flow
    data class Analysis(val page: Int) : Flow
    data class AnalysisSaved(val prevention: String) : Flow

    data class SkillDetail(val skillId: String) : Detail
    data object ChainEdit : Detail
    data class EntryView(val entryId: Long) : Detail
    data class AnalysisView(val checkInId: Long) : Detail
    data class PatternView(val pattern: Pattern) : Detail
    data object Options : Detail
    data object Punctual : Detail
    data object Intro : Detail
    data object LanguageTest : Detail
}
