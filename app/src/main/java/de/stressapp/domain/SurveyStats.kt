package de.stressapp.domain

/**
 * Damit sich nach ein paar Wochen zeigt, ob die Fragen etwas taugen.
 *
 * @param skipped Anteil der mit „Weiß ich nicht“ ausgelassenen Fragen, 0 bis 1
 * @param higher wie viel höher das Level im Schnitt über der eigenen Zahl liegt
 * @param versions mittlere Antwort je Fassung
 */
data class SurveyStats(val count: Int, val seconds: Int?, val skipped: Double, val higher: Double?, val versions: Map<Int, Double>)
