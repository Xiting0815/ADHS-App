package de.stressapp.domain

/** Nächster Skill der Kette. Hat der letzte nicht geholfen, kommt zuerst einer von anderer Art. */
fun nextInChain(chain: List<String>, done: List<String>, lastHelped: Boolean, kindOf: (String) -> Kind): String? {
    val open = chain - done.toSet()
    if (lastHelped || done.isEmpty()) return open.firstOrNull()
    val lastKind = kindOf(done.last())
    return open.firstOrNull { kindOf(it) != lastKind } ?: open.firstOrNull()
}
