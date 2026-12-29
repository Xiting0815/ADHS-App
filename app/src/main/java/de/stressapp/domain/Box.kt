package de.stressapp.domain

/** Welchen Sinn ein Gegenstand anspricht. */
enum class Sense(val label: String) { TOUCH("Spüren"), SMELL("Riechen"), TASTE("Schmecken"), HEAR("Hören"), SEE("Sehen") }

/** Wo der Gegenstand liegt. */
enum class Place(val label: String) { BAG("In der Tasche"), HOME("Zuhause") }

/** Bei welchem Stress ein Gegenstand passt. */
enum class Strength(val label: String, val range: IntRange) {
    MILD("bis 6", 0..6), MID("4 bis 6", 4..6), FROM_4("ab 4", 4..10), FROM_7("ab 7", 7..10), ALWAYS("immer", 0..10)
}

/**
 * Ein Gegenstand der Skill-Box.
 *
 * @param accusative wie er nach „Nimm“ steht, zum Beispiel „den Igelball“
 */
data class Thing(val id: String, val name: String, val accusative: String?, val sense: Sense, val strength: Strength, val how: String, val caution: String? = null) {
    val range get() = strength.range
    val own get() = accusative == null

    companion object {
        /** Unterscheidet Gegenstände von geführten Skills, auch in gespeicherten Durchgängen. */
        const val PREFIX = "box:"

        fun own(id: String, name: String, sense: Sense, strength: Strength) = Thing(id, name, null, sense, strength, OWN.getValue(sense))

        private val OWN = mapOf(
            Sense.TOUCH to "Halt es fest und achte darauf, wie es sich anfühlt.",
            Sense.SMELL to "Riech ruhig daran und achte nur auf den Duft.",
            Sense.TASTE to "Iss oder trink langsam und achte nur auf den Geschmack.",
            Sense.HEAR to "Hör eine Weile nur darauf.",
            Sense.SEE to "Schau es dir in Ruhe an und such drei Einzelheiten.",
        )
    }
}

fun isThing(id: String) = id.startsWith(Thing.PREFIX)

data class Packed(val thing: Thing, val place: Place, val tried: Boolean) {
    val id get() = thing.id
    val take: String
        get() = when (place) {
            Place.BAG -> if (thing.own) "Nimm aus deiner Tasche: ${thing.name}." else "Nimm ${thing.accusative} aus deiner Tasche."
            Place.HOME -> if (thing.own) "Hol dir von zu Hause: ${thing.name}." else "Hol ${thing.accusative}. Bei dir liegt das zu Hause."
        }
}

/**
 * Welcher Gegenstand jetzt passt. Unter hohem Stress zählt zuerst, was griffbereit ist, dann, was
 * bisher geholfen hat, dann der stärkere Reiz. Reize nutzen sich ab: Hat einer dreimal nicht
 * geholfen, kommt möglichst ein anderer Sinn dran.
 */
fun pick(box: List<Packed>, outcomes: List<Outcome>, band: Band): Packed? {
    val fitting = box.filter { it.tried && band.range.any { n -> n in it.thing.range } }
    val worn = box.filter { p ->
        val last = outcomes.filter { it.skillId == p.id }.takeLast(WORN)
        last.size == WORN && last.none { it.after < it.before }
    }
    val fresh = fitting.filter { it !in worn }
    val otherSense = fresh.filter { p -> worn.none { it.thing.sense == p.thing.sense } }
    return otherSense.ifEmpty { fresh }.sortedWith(
        compareBy<Packed> { it.place }
            .thenByDescending { (Effect.of(outcomes, it.id, band).meanDrop ?: 0.0).coerceAtLeast(0.0) }
            .thenByDescending { it.thing.range.first }
            .thenBy { Effect.of(outcomes, it.id, band).count },
    ).firstOrNull()
}

private const val WORN = 3

/** Texte und Zuordnung aus dem Konzept. Nichts darin soll wehtun, deshalb ist das Gummiband nur zum Dehnen da. */
object BoxCatalog {
    /** Platzhalter in der Skillskette: Die App wählt erst im Moment selbst, was passt. */
    const val CHAIN_ID = "skill-box"

    val all: List<Thing> = listOf(
        Thing("box:igelball", "Igelball", "den Igelball", Sense.TOUCH, Strength.FROM_4, "Knete ihn kräftig oder roll ihn unter der Fußsohle.", "Drück nur so fest, dass nichts wehtut."),
        Thing("box:stressball", "Stressball oder Knete", "den Stressball oder die Knete", Sense.TOUCH, Strength.FROM_4, "Drück fest zu, halte fünf Sekunden und lass wieder los. Mach das ein paar Mal."),
        Thing(
            "box:kuehlpack", "Kühlpack", "das Kühlpack", Sense.TOUCH, Strength.FROM_7, "Leg es im Tuch auf Stirn, Wangen oder Nacken, etwa 30 Sekunden.",
            "Leg es nie direkt auf die Haut. Hast du Herzprobleme, eine Kälteallergie oder eine Essstörung oder nimmst du Betablocker, frag vorher ärztlich nach.",
        ),
        Thing("box:bonbon", "Scharfes oder saures Bonbon", "das scharfe oder saure Bonbon", Sense.TASTE, Strength.FROM_7, "Lutsch es langsam und beschreib dir den Geschmack.", "Nimm nur eine kleine Menge und lass es bei Magenproblemen weg."),
        Thing("box:duft", "Kräftiger Duft, etwa Eukalyptus", "den kräftigen Duft", Sense.SMELL, Strength.FROM_7, "Gib einen Tropfen auf ein Tuch und riech kurz daran.", "Bring nichts davon auf die Haut oder in die Augen. Bei Asthma lass den Duft weg."),
        Thing("box:kopfhoerer", "Kopfhörer mit einem kräftigen Lied", "die Kopfhörer", Sense.HEAR, Strength.FROM_7, "Hör ein Lied ganz an und klopf den Takt mit.", "Stell es nicht zu laut und hör nicht im Straßenverkehr."),
        Thing("box:gummiband", "Gummiband oder Dehnband", "das Gummiband", Sense.TOUCH, Strength.MID, "Dehn und dreh es zwischen den Fingern.", "Nicht auf die Haut schnalzen lassen."),
        Thing("box:stein", "Glatter Stein", "den glatten Stein", Sense.TOUCH, Strength.MILD, "Dreh ihn in der Hand und beschreib dir Form und Temperatur."),
        Thing("box:lavendel", "Lavendel, Kaffee oder Gewürz", "den Lavendel, den Kaffee oder das Gewürz", Sense.SMELL, Strength.MILD, "Riech ruhig daran und denk an etwas Schönes."),
        Thing("box:pfefferminz", "Pfefferminz, Kaugummi oder Tee", "das Pfefferminz, den Kaugummi oder den Tee", Sense.TASTE, Strength.MILD, "Genieß es langsam und achte nur auf den Geschmack."),
        Thing("box:foto", "Foto oder Postkarte", "das Foto oder die Postkarte", Sense.SEE, Strength.MILD, "Such drei Einzelheiten, die dir gefallen.", "Nimm kein Bild, das dich traurig macht."),
        Thing("box:karte", "Karte mit eigenen Worten", "die Karte", Sense.SEE, Strength.ALWAYS, "Lies den Satz, den du dir in ruhiger Zeit aufgeschrieben hast."),
    )

    /** Reicht für den Anfang. */
    val starter: List<Thing> = listOf("box:igelball", "box:stressball", "box:kuehlpack", "box:bonbon", "box:foto").map { get(it)!! }

    operator fun get(id: String): Thing? = all.firstOrNull { it.id == id }
}
