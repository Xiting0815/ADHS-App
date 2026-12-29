package de.stressapp.domain

import java.util.Locale

/** Stress vor und nach einem vollständig durchgeführten Skill. */
data class Outcome(val skillId: String, val before: Int, val after: Int)

enum class Band(val range: IntRange) {
    LOW(0..3), MID(4..6), HIGH(7..10);

    companion object {
        fun of(stress: Int): Band = entries.first { stress in it.range }
    }
}

data class Effect(val count: Int, val helped: Int, val meanDrop: Double?) {
    val text: String
        get() = when {
            count == 0 -> "Neu für dich."
            meanDrop == null -> "Noch zu wenig Daten, bisher $count Mal genutzt."
            meanDrop >= 0.05 -> "Hat $helped von $count Mal geholfen, im Schnitt ${points(meanDrop)} weniger."
            else -> "Hat $helped von $count Mal geholfen."
        }

    private fun points(drop: Double): String =
        String.format(Locale.GERMANY, "%.1f", drop).let { if (it == "1,0") "1 Punkt" else "${it.removeSuffix(",0")} Punkte" }

    /** Kurzform für Listen. */
    val short: String get() = when (count) {
        0 -> "neu für dich"
        1, 2 -> "$count Mal gemessen"
        else -> "half $helped von $count Mal"
    }

    companion object {
        const val MIN_RUNS = 3

        fun of(outcomes: List<Outcome>, skillId: String, band: Band? = null): Effect {
            val drops = outcomes.filter { it.skillId == skillId && (band == null || it.before in band.range) }.map { it.before - it.after }
            return Effect(drops.size, drops.count { it > 0 }, if (drops.size >= MIN_RUNS) drops.average() else null)
        }
    }
}

/**
 * Zwei Vorschläge für Stress 4 bis 6: zuerst, was nachweislich hilft, daneben der am seltensten
 * genutzte Skill, damit auch neue eine Chance haben.
 */
fun suggest(calm: List<String>, outcomes: List<Outcome>): List<String> {
    val effects = calm.associateWith { Effect.of(outcomes, it, Band.MID) }
    val best = calm.filter { (effects.getValue(it).meanDrop ?: 0.0) > 0 }.maxByOrNull { effects.getValue(it).meanDrop!! }
    val rare = calm.sortedBy { effects.getValue(it).count }
    return (listOfNotNull(best) + rare).distinct().take(2)
}

/** Vorschläge zu einem Grund. Was gemessen nie geholfen hat, macht Platz für das, was hilft. */
fun suggestFor(fitting: List<String>, calm: List<String>, outcomes: List<Outcome>): List<String> {
    val (useless, good) = fitting.partition { id -> Effect.of(outcomes, id, Band.MID).meanDrop?.let { it <= 0 } == true }
    return (good + (suggest(calm, outcomes) + calm - useless.toSet())).distinct().take(2)
}
