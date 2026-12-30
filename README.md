# Stress-App

Android-App, die tagsüber nach dem Stress fragt (eigene Zahl von 0 bis 10 und sechs kurze Fragen) und passende Skills vorschlägt.

- Alle Daten bleiben verschlüsselt auf dem Handy. Die App hat keine Internet-Berechtigung.
- Im Tagebuch lässt sich sprechen statt tippen. Die Erkennung (ML Kit, Gemini Nano) läuft auf dem Gerät, die Aufnahme wird nicht gespeichert.
- Stimme und Musik liegen in der App (künstlich erzeugt, Stimme: Supertonic 3).
- Kotlin, Jetpack Compose, Room mit SQLCipher. Ab Android 13.

## Aufbau

- Unten vier Bereiche: Heute, Tagebuch, Skills, Woche. Seitlich wischen wechselt, Abläufe schließen nach unten. Jede Geste gibt es auch als Knopf (`NavigationTest`).
- `Screen.kt` listet alle Bildschirme, `AppViewModel` entscheidet, welcher kommt. Die Bildschirme stehen in `DayScreens`, `DiaryScreens`, `SkillScreens`, `WeekScreens` und `OptionScreens`.
- `domain/Survey.kt` berechnet aus den Antworten das Level, `domain/Reason.kt` ordnet Gründen Skills zu, `domain/Box.kt` wählt Gegenstände aus der Skill-Box.
- Muster und Wochenrückblick sind feste Regeln in `domain/` ohne Android, das Sprachmodell liest nur Tagebucheinträge.
- Erinnerungen: Fragen tagsüber, Abendkarte um 19:30 Uhr, Rückblick sonntags um 18 Uhr, Ruhe von 20 bis 7 Uhr. Auf dem Sperrbildschirm steht nur neutraler Text.

## Bauen

    ./gradlew :app:testDebugUnitTest :app:assembleDebug

Jeder Push läuft in GitHub Actions durch Tests und Emulator. Danach entsteht die signierte APK als Artefakt `stress-app`.

Auf dem Standard-Branch erscheint jede neue `versionName` danach von selbst als Release mit Tag `v…`. Für ein Update also `versionCode` und `versionName` erhöhen. Obtainium meldet das Release auf dem Handy. Ohne das Secret `SIGNATUR` entsteht kein Release.

## Signatur

Das Repository-Secret `SIGNATUR` hat zwei Zeilen: Passwort, dann die PKCS12-Datei in Base64 (Alias `stressapp`).
Der Schlüssel muss immer derselbe bleiben. Mit einem anderen lässt sich die App nicht aktualisieren, nur neu installieren, und dabei gehen alle Einträge verloren.
Aus demselben Grund darf sich die `applicationId` nie ändern.

## Bilder aller Bildschirme

    ./gradlew :app:testDebugUnitTest --tests '*ScreensTest*' -Proborazzi.test.record=true

Die Bilder liegen danach in `app/build/bilder`: hell, dunkel und mit 200 % Schrift.

Schrift: Figtree, SIL Open Font License 1.1 (`FIGTREE-LIZENZ.txt`).

## Abfrage und Level

- Ab einer eigenen Zahl von 7 startet die Skillskette ohne weitere Fragen. Sonst folgt je eine Frage zu sechs Bereichen. Level = Summe der drei stärksten Antworten (je 0 bis 4) / 12 × 10, gerundet. Steht 7 fest, entfällt der Rest.
- Eigene Zahl und Level stehen getrennt in `CheckIn`. Ob eine Übung geholfen hat, misst die App nur an der eigenen Zahl, alles andere nutzt `CheckIn.value`.
- Fragen und Rechenweg sind selbst erdacht, nicht wissenschaftlich geprüft und keine Diagnose. Wortlaut aus ASRS, BSL-23 oder DSS-4 gehört nicht in dieses Repository.

## Erinnerungen

`AndroidAlarms` stellt von jeder Art nur die nächste Erinnerung. Was aus jeder Frage wurde, steht unter Einstellungen, „Kommen die Fragen pünktlich?“, dort gibt es auch eine Probe. `.github/wecker.sh` prüft auf dem Emulator den ganzen Weg: gesperrtes Handy im Tiefschlaf, App nicht im Speicher, auch nach einem Update.

## Einträge und Updates

Jede Änderung an den Tabellen in `data/Db.kt` braucht eine neue Version samt Migration. `MigrationTest` und auf dem Emulator `UpdateTest` bauen die Datenbanken früherer Versionen nach und prüfen, dass nach dem Update jeder Eintrag noch da ist. Die Dateien unter `app/schemas` gehören deshalb ins Repository.

## Themenerkennung

`EntryReader` fragt das Sprachmodell des Handys und ergänzt eindeutige Wendungen. Ohne Modell liest eine einfache Wortliste. Vorschläge zählen erst, wenn sie bestätigt sind.

Gemessen am 29.12.2026 mit Gemma 4 E2B am Rechner, das fast dieselben Fehler macht wie Gemini Nano auf dem Handy. Die 76 Sätze sind erfunden und wurden beim Abstimmen nicht verwendet:

| | genau richtig | übersehen | zu viel |
|---|---|---|---|
| Version 1.0 | 55 von 76 | 3 | 22 |
| ab Version 1.1 | 64 von 76 | 6 | 12 |

Anzeichen von Suizidgedanken: 14 von 16 Sätzen erkannt, 0 Fehlalarme bei 18 harmlosen. Die Erkennung kann also Anzeichen übersehen. Die App darf deshalb nie Entwarnung geben.

`werkzeuge/erkennung_messen.py` wiederholt die Messung. Auf dem Handy misst „Einstellungen, Test des Sprachmodells“ mit denselben Sätzen.
