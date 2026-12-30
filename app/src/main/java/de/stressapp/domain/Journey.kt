package de.stressapp.domain

/** Die Traumreise „Ein Nachmittag am See“. Jeder Schritt ist ein aufgenommener Satz samt Pause danach. */
object Journey {
    const val ID = "traumreise"
    const val HOME = "Wieder hier"

    private data class Part(val title: String, val inShort: Boolean, val steps: List<Step>)

    private fun part(title: String, inShort: Boolean, vararg lines: Triple<String, String, Int>) =
        Part(title, inShort, lines.map { (file, text, seconds) -> Step(title, text, seconds, voice = "traumreise_see_$file.ogg") })

    private val parts = listOf(
        part("Ankommen", true,
            Triple("01_01", "Schön, dass du dir Zeit nimmst. Setz oder leg dich so hin, dass es bequem ist.", 12),
            Triple("01_02", "Deine Augen können offen bleiben. Such dir dann einen ruhigen Punkt im Raum. Wenn du sie lieber schließt, ist das auch gut.", 17),
            Triple("01_03", "Du kannst jederzeit aufhören. Beweg dann die Hände, schau dich um, und du bist wieder ganz hier.", 14),
            Triple("01_04", "Spür, wo dein Körper aufliegt. Der Boden oder das Polster trägt dich.", 17),
            Triple("01_05", "Atme ein paar Mal so, wie es von selbst geht.", 21),
        ),
        part("Der Weg", true,
            Triple("02_01", "Stell dir vor, es ist ein warmer Nachmittag. Du stehst am Anfang eines breiten Weges. Links und rechts liegt eine Wiese.", 21),
            Triple("02_02", "Du siehst weit in alle Richtungen. Du gehst in deinem Tempo, niemand wartet auf dich.", 20),
            Triple("02_03", "Unter deinen Füßen knirscht feiner Kies. Vielleicht riechst du das Gras.", 21),
            Triple("02_04", "Kommt kein Bild, macht das nichts. Hör dann einfach der Stimme und der Musik zu.", 18),
        ),
        part("Der Zaun", false,
            Triple("03_01", "Nach einer Weile kommst du an einen niedrigen Holzzaun mit einem Tor. Dahinter liegt ein Platz, der heute nur dir gehört.", 19),
            Triple("03_02", "Du öffnest das Tor, gehst hindurch und schließt es hinter dir. Du allein entscheidest, wann es wieder aufgeht.", 24),
        ),
        part("Der See", true,
            Triple("04_01", "Vor dir liegt ein kleiner See. Das Wasser ist still und flach, am Ufer siehst du bis auf den hellen Sand.", 22),
            Triple("04_02", "Ein paar Schritte vom Ufer steht eine Bank in der Sonne. Du setzt dich. Das Holz ist warm.", 23),
            Triple("04_03", "Such dir eine Farbe aus, die dir hier gefällt. Schau sie dir in Ruhe an.", 25),
        ),
        part("Hören und spüren", true,
            Triple("05_01", "Jetzt hör hin. Das Schilf raschelt leise. Weiter weg singt ein Vogel, dann ist es wieder still.", 27),
            Triple("05_02", "Ein leichter Wind streicht über deine Hände. Die Sonne wärmt deine Schultern.", 25),
            Triple("05_03", "Vielleicht lassen die Schultern ein wenig los. Vielleicht auch nicht. Beides ist in Ordnung.", 25),
        ),
        part("Etwas ablegen", false,
            Triple("06_01", "Neben der Bank steht ein Korb. Wenn du heute etwas mit dir herumträgst, kannst du es für eine Weile hineinlegen.", 18),
            Triple("06_02", "Du musst es nicht lösen und nicht genau anschauen. Es liegt gut dort, und du kannst es später wieder mitnehmen.", 30),
            Triple("06_03", "Spür, wie sich deine Hände anfühlen, wenn sie gerade nichts halten müssen.", 27),
        ),
        part("Einfach da sein", true,
            Triple("07_01", "Auf dem Wasser siehst du kleine Kreise. Sie werden größer und verschwinden.", 21),
            Triple("07_02", "Wenn ein Gedanke kommt, darf er kommen wie so ein Kreis. Du schaust kurz hin, und dann schaust du wieder aufs Wasser.", 39),
            Triple("07_03", "Gerade gibt es nichts zu erledigen.", 42),
        ),
        part("Etwas mitnehmen", false,
            Triple("08_01", "Bevor du gehst, schau dich noch einmal um. Was hat dir hier am besten gefallen? Das Licht, die Wärme, die Stille oder etwas ganz anderes?", 28),
            Triple("08_02", "Merk dir diese eine Sache. Du kannst sie dir auch morgen wieder vorstellen.", 19),
        ),
        part("Der Rückweg", true,
            Triple("09_01", "Langsam stehst du auf. Du gehst zurück, den Kiesweg entlang. Mit jedem Schritt wird der Raum um dich herum wieder deutlicher.", 21),
            Triple("09_02", "Hör auf ein Geräusch, das jetzt wirklich da ist.", 13),
        ),
        part("Wieder hier", true,
            Triple("10_01", "Beweg deine Finger und deine Zehen. Drück die Füße gegen den Boden oder die Unterlage.", 14),
            Triple("10_02", "Atme einmal kräftig ein und aus. Streck dich, wenn du magst.", 12),
            Triple("10_03", "Öffne die Augen, falls sie zu waren. Schau dich um und such drei Dinge, die blau, rot oder grün sind.", 22),
            Triple("10_04", "Du bist wieder hier, in deinem Raum, an diesem Tag. Lass dir noch einen Moment, bevor du aufstehst.", 21),
        ),
    )

    private val settle = Step("Mach es dir bequem", "Gleich geht es los.", 6, voice = "")

    val long: List<Step> = listOf(settle) + parts.flatMap { it.steps }
    val short: List<Step> = listOf(settle) + parts.filter { it.inShort }.flatMap { it.steps }
}
