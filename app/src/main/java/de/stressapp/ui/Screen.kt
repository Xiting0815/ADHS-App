package de.stressapp.ui

import de.stressapp.domain.Module

/** Alle Bildschirme. „Flow“ sind Schritte eines Ablaufs, sie ersetzen sich gegenseitig. */
sealed interface Screen {
    sealed interface Tab : Screen
    sealed interface Flow : Screen
    sealed interface Detail : Screen

    data object Loading : Screen
    data object Welcome : Screen

    data object Home : Tab
    data object Skills : Tab
    data object Options : Tab

    data class Saved(val checkInId: Long, val stress: Int) : Flow
    data class ChangeStress(val checkInId: Long) : Flow
    data class Suggest(val checkInId: Long, val stress: Int, val skillIds: List<String>) : Flow
    data class Chain(val skillId: String, val position: Int, val total: Int, val stress: Int) : Flow
    data class Caution(val skillId: String, val chain: Boolean) : Flow
    data class Player(val runId: Long, val skillId: String, val chain: Boolean) : Flow
    data class AfterChain(val runId: Long, val skillId: String, val before: Int, val after: Int?, val nextSkillId: String?) : Flow
    data class Waiting(val runId: Long, val skillId: String) : Flow
    data class After(val runId: Long, val skillId: String, val before: Int) : Flow
    data class Practiced(val skillId: String) : Flow
    data class Closing(val checkInId: Long?, val stress: Int, val skillId: String?, val before: Int?, val chainDone: Boolean) : Flow

    data class ModuleList(val module: Module) : Detail
    data class SkillDetail(val skillId: String) : Detail
    data object ChainView : Detail
    data object ChainEdit : Detail
    data object LanguageTest : Detail
}
