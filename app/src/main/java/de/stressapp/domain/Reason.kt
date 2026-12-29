package de.stressapp.domain

/**
 * Was in den letzten zwei Stunden los war. Die Bezeichnung wird gespeichert, durch Komma getrennt,
 * und darf deshalb selbst kein Komma enthalten.
 *
 * @param skillIds passende Skills bei Stress unter 7, der beste zuerst
 * @param tip Zusatz zum Vorschlag
 */
enum class Reason(val label: String, val skillIds: List<String>, val tip: String? = null) {
    REJECTION("Ablehnung oder Kritik", listOf("fakten-pruefen")),
    QUARREL("Streit", listOf("stop", "fakten-pruefen")),
    ALONE("Alleinsein", listOf("gefuehl-benennen")),
    FAILED("Etwas ist misslungen", listOf("nicht-bewerten")),
    PRESSURE("Zeitdruck oder Überforderung", listOf("ausatmen")),
    STIMULI("Zu viele Reize", listOf("ausatmen"), "Such dir dafür möglichst einen ruhigen Ort."),
    BROODING("Grübeln", listOf("wahrnehmen")),
    EXCITED("Sport oder Vorfreude", emptyList()),
    ;

    companion object {
        fun of(labels: List<String>): List<Reason> = entries.filter { it.label in labels }
    }
}

/** Herzklopfen vom Sport ist kein Stress. Kommt noch etwas dazu, zählt der Eintrag. */
fun noStress(labels: List<String>): Boolean = labels == listOf(Reason.EXCITED.label)

/** Was den Tag über anfälliger macht. Jede Frage kommt höchstens einmal am Tag. */
enum class Vulnerable(val hours: IntRange, val question: String) {
    SLEEP(7..11, "Wie viel hast du letzte Nacht geschlafen?"),
    FOOD(13..16, "Hast du heute schon richtig gegessen?"),
    PAIN(17..19, "Hast du heute Schmerzen oder bist du krank?"),
    ;

    companion object {
        fun at(hour: Int): Vulnerable? = entries.firstOrNull { hour in it.hours }
    }
}
