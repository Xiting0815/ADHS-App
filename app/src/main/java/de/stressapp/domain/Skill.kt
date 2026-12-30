package de.stressapp.domain

/** @param dbt Name des Moduls in der DBT */
enum class Module(val label: String, val dbt: String) {
    STRESSTOLERANZ("Anspannung senken", "Stresstoleranz"),
    GEFUEHLE("Gefühle klären", "Umgang mit Gefühlen"),
    ACHTSAMKEIT("Im Moment ankommen", "Achtsamkeit"),
}

/** Worüber ein Skill wirkt. Danach wählt die Kette eine andere Art, wenn einer nicht hilft. */
enum class Kind { KAELTE, BEWEGUNG, ATEM, SINNE, KOPF }

/**
 * @param title kurzer Text im Kreis
 * @param text ganzer Satz, später auch die Vorlage für die Stimme
 * @param seconds Dauer, oder null, wenn der Schritt auf „Weiter“ wartet
 * @param options Antworten zum Antippen
 * @param single nur eine Antwort ergibt Sinn
 * @param voice eigene Aufnahme statt Titel und Text, leer für einen stillen Schritt
 */
data class Step(val title: String, val text: String, val seconds: Int?, val options: List<String> = emptyList(), val single: Boolean = false, val voice: String? = null)

data class Skill(
    val id: String,
    val name: String,
    val module: Module,
    val kind: Kind,
    val duration: String,
    val minutes: Int,
    val purpose: String,
    /** Ein bis zwei Sätze, die bei hohem Stress allein genügen. */
    val brief: String,
    val howTo: List<String>,
    val fits: String,
    val steps: List<Step>,
    val forHigh: Boolean = false,
    val calm: Boolean = false,
    val caution: String? = null,
    /** Kürzere Fassung. Vor einer solchen Übung fragt die App, ob sie gerade passt. */
    val short: Short? = null,
)

data class Short(val duration: String, val steps: List<Step>)
