# Stress-App

Android-App, die tagsüber nach dem Stress fragt (0 bis 10) und passende Skills vorschlägt.

- Alle Daten bleiben verschlüsselt auf dem Handy. Die App hat keine Internet-Berechtigung.
- Stimme und Musik liegen in der App (künstlich erzeugt, Stimme: Supertonic 3).
- Kotlin, Jetpack Compose, Room mit SQLCipher. Ab Android 13.

## Bauen

    ./gradlew :app:testDebugUnitTest :app:assembleDebug

Jeder Push läuft in GitHub Actions durch Tests und Emulator. Danach entsteht die signierte APK als Artefakt `stress-app`.

## Signatur

Das Repository-Secret `SIGNATUR` hat zwei Zeilen: Passwort, dann die PKCS12-Datei in Base64 (Alias `stressapp`).
Der Schlüssel muss immer derselbe bleiben. Mit einem anderen lässt sich die App nicht aktualisieren, nur neu installieren, und dabei gehen alle Einträge verloren.
Aus demselben Grund darf sich die `applicationId` nie ändern.

## Bilder aller Bildschirme

    ./gradlew :app:testDebugUnitTest --tests '*ScreensTest*' -Proborazzi.test.record=true

Die Bilder liegen danach in `app/build/bilder`: hell, dunkel und mit 200 % Schrift.

Schrift: Figtree, SIL Open Font License 1.1 (`FIGTREE-LIZENZ.txt`).
