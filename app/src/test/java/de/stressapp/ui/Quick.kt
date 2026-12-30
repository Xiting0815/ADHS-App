package de.stressapp.ui

/** Trägt eine Zahl ein und lässt alle Fragen danach aus. */
fun AppViewModel.quick(stress: Int) {
    if (screen.value is Screen.Flow && screen.value !is Screen.ChangeStress) askStress()
    enterStress(stress)
    while (true) when (val s = screen.value) {
        is Screen.Question -> answerQuestion(s.index, null)
        is Screen.Note -> answerNote(null)
        is Screen.Reasons -> return finishReasons(known = false)
        else -> return
    }
}

/** Beantwortet die Fragen der Reihe nach, bis die App genug weiß. */
fun AppViewModel.answers(vararg answers: Int?) = answers.forEach { answerQuestion((screen.value as Screen.Question).index, it) }
