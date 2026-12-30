package de.stressapp.domain

/** Welche Aufnahme zu welchem Schritt gehört. */
object Voice {
    private const val SHORT_STEP_SECONDS = 10

    fun files(skill: Skill, step: Step, index: Int): List<String> {
        step.voice?.let { return if (it.isEmpty()) emptyList() else listOf(it) }
        val breathing = skill.kind == Kind.ATEM
        // Ein- und Ausatmen wiederholen sich, aufgenommen ist jedes nur einmal.
        val number = if (breathing) index % 2 + 1 else index + 1
        val name = "%s_%02d".format(skill.id.replace('-', '_'), number)
        return if (breathing && index >= 2) listOf("${name}_titel.ogg") else listOf("${name}_titel.ogg", "${name}_text.ogg")
    }

    /** Sieben Sekunden Anspannen wären sonst fast vorbei, bis der Satz gesprochen ist. */
    fun timerWaits(skill: Skill, step: Step): Boolean = step.voice == null && skill.kind != Kind.ATEM && (step.seconds ?: return false) < SHORT_STEP_SECONDS
}
