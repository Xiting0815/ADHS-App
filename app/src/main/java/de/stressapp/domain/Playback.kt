package de.stressapp.domain

/** Unveränderlicher Stand einer laufenden Übung. Schritte ohne Zeit warten auf „Weiter“. */
data class Playback(val steps: List<Step>, val index: Int = 0, private val elapsedMs: Long = 0) {
    val finished: Boolean get() = index >= steps.size
    val step: Step get() = steps[index.coerceAtMost(steps.lastIndex)]
    val secondsLeft: Int? get() = step.seconds?.let { (it - elapsedMs / 1000).toInt().coerceAtLeast(0) }

    fun next(): Playback = if (finished) this else copy(index = index + 1, elapsedMs = 0)

    fun tick(ms: Long): Playback {
        val length = (if (finished) null else step.seconds)?.let { it * 1000L } ?: return this
        val total = elapsedMs + ms
        return if (total < length) copy(elapsedMs = total) else next().tick(total - length)
    }
}
