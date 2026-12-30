package de.stressapp.domain

/** Unveränderlicher Stand einer laufenden Übung. Schritte ohne Zeit warten auf „Weiter“. */
data class Playback(val steps: List<Step>, val index: Int = 0, private val elapsedMs: Long = 0, val cutShort: Boolean = false) {
    val finished: Boolean get() = index >= steps.size
    val step: Step get() = steps[index.coerceAtMost(steps.lastIndex)]
    val secondsLeft: Int? get() = step.seconds?.let { (it - elapsedMs / 1000).toInt().coerceAtLeast(0) }

    /** Vorzeitig zurück: springt zum Abschnitt [title]. Null, wenn es ihn nicht gibt oder er schon läuft. */
    fun returnTo(title: String): Playback? =
        steps.indexOfFirst { it.title == title }.takeIf { it > index }?.let { copy(index = it, elapsedMs = 0, cutShort = true) }

    fun next(): Playback = if (finished) this else copy(index = index + 1, elapsedMs = 0)

    fun tick(ms: Long): Playback {
        val length = (if (finished) null else step.seconds)?.let { it * 1000L } ?: return this
        val total = elapsedMs + ms
        return if (total < length) copy(elapsedMs = total) else next().tick(total - length)
    }
}
