package de.stressapp.domain

import de.stressapp.domain.Module.ACHTSAMKEIT
import de.stressapp.domain.Module.GEFUEHLE
import de.stressapp.domain.Module.STRESSTOLERANZ

/** Alle Texte sind selbst formuliert. Aus den DBT-Handbüchern ist nichts übernommen. */
object SkillCatalog {
    private val coldWater = Skill(
        id = "kaltes-wasser", name = "Kaltes Wasser", module = STRESSTOLERANZ, kind = Kind.KAELTE,
        duration = "1 Minute", minutes = 1, forHigh = true,
        purpose = "Kälte im Gesicht kann starke Anspannung schnell senken.",
        brief = "Beug dich vor, halte die Luft an und tauch das Gesicht ein. 30 Sekunden reichen. Ein Kühlpack auf Augen und Wangen geht auch.",
        howTo = listOf(
            "Lass kaltes Leitungswasser ins Waschbecken oder in eine Schüssel. Eis brauchst du nicht.",
            "Beug dich vor, hol Luft und tauch das Gesicht ein, auch die Augen und die Wangen.",
            "Bleib bis zu 30 Sekunden. Brauchst du vorher Luft, komm hoch.",
            "Oder drück ein Kühlpack im Tuch auf Augen und Wangen.",
        ),
        fits = "Passt, wenn die Anspannung so hoch ist, dass Nachdenken nicht mehr geht.",
        steps = listOf(
            Step("Luft holen", "Beug dich über das Wasser und hol Luft. Oder nimm das Kühlpack in die Hand.", 10),
            Step("Gesicht kühlen", "Tauch das Gesicht ein. Brauchst du Luft, komm hoch und tauch noch einmal ein.", 30),
            Step("Weiteratmen", "Richte dich auf. Atme ruhig weiter und spür, wie sich dein Gesicht anfühlt.", 20),
        ),
        caution = "Kaltes Wasser im Gesicht verlangsamt den Puls. Lass diesen Skill aus, wenn du Herz- oder Kreislaufprobleme hast, Betablocker nimmst oder eine Essstörung hast, und frag zuerst ärztlich nach.",
    )

    private val move = Skill(
        id = "bewegen", name = "Kräftig bewegen", module = STRESSTOLERANZ, kind = Kind.BEWEGUNG,
        duration = "3 Minuten", minutes = 3, forHigh = true,
        purpose = "Bewegung verbraucht die Energie, die bei Anspannung im Körper steckt.",
        brief = "Beweg dich drei Minuten so, dass du außer Atem kommst. Die App sagt dir, was dran ist.",
        howTo = listOf(
            "Such dir einen Platz, an dem du dich bewegen kannst. Eine Treppe geht auch.",
            "Wechsle zwischen schnellem Gehen auf der Stelle und Kniebeugen.",
            "Du darfst außer Atem kommen. Bei Schmerzen oder Schwindel hörst du auf.",
        ),
        fits = "Passt bei Wut, innerer Unruhe und wenn du nicht still sitzen kannst.",
        steps = listOf(
            Step("Schnell gehen", "Geh schnell auf der Stelle und nimm die Arme mit.", 40),
            Step("Kniebeugen", "Mach Kniebeugen in deinem Tempo. Halt dich fest, wenn du magst.", 30),
            Step("Kurz ausschütteln", "Schüttel Arme und Beine aus.", 15),
            Step("Schnell gehen", "Noch einmal schnell gehen, Knie höher als vorhin.", 40),
            Step("Kniebeugen", "Letzte Runde Kniebeugen.", 30),
            Step("Auslaufen", "Geh langsamer. Lass den Atem von selbst ruhiger werden.", 25),
        ),
        caution = "Sprich vorher mit deiner Ärztin oder deinem Arzt, wenn du Herzprobleme, eine Verletzung oder eine Essstörung hast. Bei Schmerzen in der Brust oder Schwindel hör sofort auf.",
    )

    private val breathe = Skill(
        id = "ausatmen", name = "Langsam ausatmen", module = STRESSTOLERANZ, kind = Kind.ATEM,
        duration = "3 Minuten", minutes = 3, forHigh = true, calm = true,
        purpose = "Wer länger aus- als einatmet, gibt dem Körper ein Zeichen, dass er sich beruhigen darf.",
        brief = "Atme vier Sekunden ein und sechs Sekunden aus. Die App gibt den Takt vor.",
        howTo = listOf(
            "Setz dich hin oder stell beide Füße fest auf den Boden.",
            "Atme durch die Nase ein, vier Sekunden lang.",
            "Atme durch den Mund aus, sechs Sekunden lang, wie durch einen Strohhalm.",
            "Wird dir schwindelig, atme normal weiter.",
        ),
        fits = "Passt fast immer, auch unterwegs, weil es niemand merkt.",
        steps = List(18) {
            listOf(
                Step("Einatmen", "Durch die Nase ein.", 4),
                Step("Ausatmen", "Langsam durch den Mund aus.", 6),
            )
        }.flatten(),
    )

    private val muscles = Skill(
        id = "muskeln", name = "Muskeln anspannen und lösen", module = STRESSTOLERANZ, kind = Kind.BEWEGUNG,
        duration = "3 Minuten", minutes = 3, forHigh = true, calm = true,
        purpose = "Nach dem Anspannen kann ein Muskel leichter loslassen.",
        brief = "Spann einen Muskel kurz an und lass ihn dann ganz los. Erst die Fäuste, dann Arme, Schultern, Gesicht, Bauch und Beine.",
        howTo = listOf(
            "Setz oder leg dich hin.",
            "Spann eine Muskelgruppe sieben Sekunden an, kräftig, aber ohne Schmerz.",
            "Lass auf einmal los und achte 20 Sekunden auf den Unterschied.",
            "Atme dabei weiter.",
        ),
        fits = "Passt, wenn Kiefer, Nacken oder Hände fest sind.",
        steps = listOf(Step("Hinsetzen", "Setz oder leg dich bequem hin. Atme einmal tief aus.", 10)) +
            listOf(
                Triple("Fäuste anspannen", "Ball beide Hände zu Fäusten.", "Öffne die Hände. Spür, wie sie schwer werden."),
                Triple("Arme anspannen", "Beug die Arme und spann die Oberarme an.", "Lass die Arme sinken."),
                Triple("Schultern hochziehen", "Zieh die Schultern bis zu den Ohren.", "Lass sie fallen."),
                Triple("Gesicht anspannen", "Kneif die Augen zu und press die Lippen zusammen.", "Lass das Gesicht weich werden, auch den Kiefer."),
                Triple("Bauch anspannen", "Mach den Bauch hart. Atme flach weiter.", "Lass den Bauch los und atme aus."),
                Triple("Beine anspannen", "Streck die Beine und zieh die Zehen zu dir.", "Lass die Beine locker."),
            ).flatMap { (title, tense, release) -> listOf(Step(title, tense, 7), Step("Loslassen", release, 20)) } +
            Step("Nachspüren", "Bleib noch einen Moment so.", 8),
    )

    private val senses = Skill(
        id = "fuenf-sinne", name = "Fünf Sinne", module = STRESSTOLERANZ, kind = Kind.SINNE,
        duration = "5 Minuten", minutes = 5, forHigh = true, calm = true,
        purpose = "Was du siehst, hörst und fühlst, holt dich in den Moment zurück.",
        brief = "Such nacheinander etwas zum Sehen, Hören, Riechen, Schmecken und Fühlen. Für jeden Sinn hast du eine Minute.",
        howTo = listOf(
            "Schau dich um und bleib bei einer Sache, die dir gefällt.",
            "Mach dasselbe mit einem Geräusch, einem Geruch, einem Geschmack und etwas zum Anfassen.",
            "Starke Reize wirken bei hoher Anspannung besser: scharfes Kaugummi, kräftige Seife, ein rauer Stein.",
        ),
        fits = "Passt, wenn du dich weit weg fühlst oder deine Gedanken rasen.",
        steps = listOf(
            Step("Sehen", "Such dir etwas aus und schau genau hin. Farbe, Form, Licht.", 60),
            Step("Hören", "Welches Geräusch ist am weitesten weg? Welches ist ganz nah?", 60),
            Step("Riechen", "Riech an etwas in deiner Nähe. Seife, Kaffee, dein Ärmel.", 60),
            Step("Schmecken", "Trink einen Schluck oder iss etwas Kleines. Achte nur auf den Geschmack.", 60),
            Step("Fühlen", "Nimm etwas in die Hand. Ist es glatt, rau, warm oder kalt?", 60),
        ),
    )

    private val stop = Skill(
        id = "stop", name = "STOP", module = STRESSTOLERANZ, kind = Kind.KOPF,
        duration = "1 Minute", minutes = 1, forHigh = true,
        purpose = "Schafft eine kurze Pause zwischen dem Drang und dem, was du tust.",
        brief = "Halt an, bevor du handelst. Nichts sagen, nichts schreiben, nichts tun. Die App führt dich durch vier Schritte.",
        howTo = listOf(
            "S wie Stehen bleiben: Beweg dich nicht und sag nichts.",
            "T wie Tief durchatmen: Geh einen Schritt zurück und atme einmal aus.",
            "O wie Orientieren: Schau, was gerade passiert, in dir und um dich herum.",
            "P wie Passend weitermachen: Tu das, was du morgen noch richtig findest.",
        ),
        fits = "Passt, bevor du eine Nachricht abschickst, laut wirst oder einem Drang nachgibst.",
        steps = listOf(
            Step("Stehen bleiben", "Beweg dich nicht. Du musst gerade nichts tun.", 10),
            Step("Tief durchatmen", "Geh einen Schritt zurück. Atme ein und langsam aus.", 15),
            Step("Orientieren", "Was passiert gerade? Was fühlst du, was wollen die anderen, was sind Tatsachen?", 20),
            Step("Passend weitermachen", "Welcher nächste Schritt macht es nicht schlimmer?", 15),
        ),
    )

    private val nameFeeling = Skill(
        id = "gefuehl-benennen", name = "Gefühl benennen", module = GEFUEHLE, kind = Kind.KOPF,
        duration = "etwa 3 Minuten", minutes = 3, calm = true,
        purpose = "Ein Gefühl, das einen Namen hat, ist leichter auszuhalten.",
        brief = "Vier kurze Fragen: welches Gefühl, wie stark, wodurch und wo im Körper.",
        howTo = listOf(
            "Such das Gefühl, das am besten passt. Mehrere sind erlaubt.",
            "Schätz ein, wie stark es ist.",
            "Überleg, was kurz davor passiert ist.",
            "Spür nach, wo im Körper du es merkst.",
        ),
        fits = "Passt, wenn du nicht weißt, was los ist.",
        steps = listOf(
            Step("Welches Gefühl ist da?", "Tipp alles an, was passt.", null, listOf("Wut", "Angst", "Trauer", "Scham", "Schuld", "Ekel", "Neid", "Freude", "Leere", "Ich weiß es nicht")),
            Step("Wie stark ist es?", "Dein erster Eindruck reicht.", null, listOf("schwach", "mittel", "stark", "sehr stark"), single = true),
            Step("Was war kurz davor?", "Such den Moment, in dem es angefangen hat.", null, listOf("Ein Gespräch", "Eine Nachricht", "Ein Gedanke", "Eine Erinnerung", "Zu viel auf einmal", "Nichts Bestimmtes")),
            Step("Wo spürst du es?", "Geh mit der Aufmerksamkeit einmal durch den Körper.", null, listOf("Kopf", "Kiefer", "Hals", "Brust", "Bauch", "Schultern", "Hände", "Überall")),
        ),
    )

    private val checkFacts = Skill(
        id = "fakten-pruefen", name = "Fakten prüfen", module = GEFUEHLE, kind = Kind.KOPF,
        duration = "etwa 5 Minuten", minutes = 5, calm = true,
        purpose = "Prüft, ob dein Gefühl zu dem passt, was wirklich passiert ist.",
        brief = "Fünf Fragen trennen, was passiert ist, von dem, was du daraus geschlossen hast.",
        howTo = listOf(
            "Benenne das Gefühl und seine Stärke.",
            "Beschreibe nur, was man sehen oder hören konnte.",
            "Welche Deutung hast du dazugetan?",
            "Welche andere Erklärung wäre möglich?",
            "Passt die Stärke des Gefühls zu den Fakten?",
        ),
        fits = "Passt gut bei Ablehnung und Streit. Nimm ab Stress 7 zuerst deine Skillskette.",
        steps = listOf(
            Step("Welches Gefühl?", "Gib ihm einen Namen und eine Stärke von 0 bis 10. Sag es dir leise vor.", null),
            Step("Was ist passiert?", "Beschreib es so, wie eine Kamera es aufnehmen würde. Ohne „immer“, „nie“ und ohne Vermutungen.", null),
            Step("Was hast du gedeutet?", "Zum Beispiel: „Sie hat nicht geantwortet“ ist passiert. „Ich bin ihr egal“ ist eine Deutung.", null),
            Step("Was könnte es noch sein?", "Such mindestens zwei andere Erklärungen. Sie müssen nur möglich sein.", null),
            Step("Passt es zusammen?", "Passen Gefühl und Stärke zu dem, was die Kamera gesehen hat?", null, listOf("Ja, passt", "Das Gefühl passt, die Stärke nicht", "Nein, passt nicht"), single = true),
        ),
    )

    private val notice = Skill(
        id = "wahrnehmen", name = "Wahrnehmen", module = ACHTSAMKEIT, kind = Kind.SINNE,
        duration = "3 Minuten", minutes = 3, calm = true,
        purpose = "Übt, zu merken, was gerade da ist, ohne etwas ändern zu müssen.",
        brief = "Du bemerkst eine Minute lang Geräusche, dann deinen Körper, dann deine Gedanken.",
        howTo = listOf(
            "Setz dich hin. Die Augen können offen bleiben.",
            "Achte nacheinander auf Geräusche, Körper und Gedanken.",
            "Schweifst du ab, ist das normal. Komm einfach zurück.",
        ),
        fits = "Passt in ruhigen Momenten und wenn du ständig woanders bist.",
        steps = listOf(
            Step("Geräusche", "Hör zu, was von selbst zu dir kommt. Du musst nichts suchen.", 60),
            Step("Körper", "Wo berührt dein Körper den Stuhl oder den Boden? Was ist warm, was ist fest?", 60),
            Step("Gedanken", "Schau zu, wie Gedanken auftauchen und wieder gehen. Du musst keinem folgen.", 60),
        ),
    )

    private val dontJudge = Skill(
        id = "nicht-bewerten", name = "Nicht bewerten", module = ACHTSAMKEIT, kind = Kind.KOPF,
        duration = "etwa 3 Minuten", minutes = 3, calm = true,
        purpose = "Bremst harte Urteile, auch die über dich selbst.",
        brief = "Du nimmst ein Urteil und ersetzt es durch das, was man sehen oder hören konnte.",
        howTo = listOf(
            "Such ein Urteil, das dir gerade durch den Kopf geht.",
            "Beschreib stattdessen, was tatsächlich zu sehen oder zu hören war.",
            "Sag dazu, was du fühlst oder dir wünschst.",
        ),
        fits = "Passt bei Selbstkritik und bei Ärger über andere.",
        steps = listOf(
            Step("Welches Urteil?", "Zum Beispiel: „Ich bin so blöd“ oder „Der ist unmöglich“.", null),
            Step("Was war zu sehen?", "Ersetz das Urteil durch eine Beobachtung. „Ich habe den Termin vergessen.“", null),
            Step("Was fühlst du dabei?", "Häng das Gefühl oder einen Wunsch an. „Das ärgert mich, ich will es mir aufschreiben.“", null),
            Step("Neuer Satz", "Sag dir den neuen Satz einmal vor. Kommt das Urteil zurück, bemerk es und fang wieder an.", null),
        ),
    )

    private val journey = Skill(
        id = Journey.ID, name = "Traumreise", module = ACHTSAMKEIT, kind = Kind.KOPF,
        duration = "11 Minuten", minutes = 11, calm = true,
        purpose = "Gibt deinem Kopf für ein paar Minuten einen ruhigen Ort.",
        brief = "Die Stimme nimmt dich mit zu einem Nachmittag am See. Danach holt sie dich zurück in den Raum.",
        howTo = listOf(
            "Setz oder leg dich bequem hin. Die Augen dürfen offen bleiben.",
            "Hör zu. Kommt kein Bild, macht das nichts.",
            "Willst du aufhören, tipp auf „Aufhören“. Die Stimme begleitet dich dann noch kurz zurück.",
            "Lass den Bildschirm an, sonst macht die Reise Pause.",
        ),
        fits = "Passt in ruhigen Momenten und bis Stress 6. Ab Stress 7 oder wenn du dich weit weg fühlst, helfen starke Reize besser.",
        steps = Journey.long,
        short = Short("9 Minuten", Journey.short),
    )

    /** Reihenfolge gilt auch für die ersten ruhigen Vorschläge. */
    val all: List<Skill> = listOf(breathe, nameFeeling, muscles, notice, senses, checkFacts, dontJudge, coldWater, move, stop, journey)
    val calm: List<String> = all.filter { it.calm }.map { it.id }
    val forHigh: List<Skill> = listOf(coldWater, move, muscles, breathe, senses, stop)
    val defaultChain: List<String> = listOf(coldWater.id, muscles.id, senses.id)

    operator fun get(id: String): Skill = all.first { it.id == id }
}
