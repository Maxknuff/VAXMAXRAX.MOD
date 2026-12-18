# Mitwirken (Contributing)

Vielen Dank für dein Interesse an der **Veylor Skyblock Mod (`VeylorSky`)**!

## Entwicklungs-Setup

1. Klone das Repository und öffne das Projekt in IntelliJ IDEA oder VS Code.
2. Stelle sicher, dass **JDK 25** installiert ist.
3. Führe den ersten Build inkl. Tests aus:
   ```powershell
   .\gradlew.bat build
   ```
4. Starte den Entwicklungs-Client:
   ```powershell
   .\gradlew.bat runClient
   ```

## Architektur-Regeln

- **Keine erfundenen Daten:** Alle angezeigten Preise, Skills, Dungeon-Runs und Stats müssen aus realen Ingame-Daten (Scoreboard, ActionBar, Chat, BossBar, geöffnete Menüs) stammen.
- **Saubere Trennung:** Serverunabhängige Logik, Parser und Datenmodelle gehören nach `src/main/java/com/veylorsky/`, Fabric-Client-Rendering/Events/Mixins nach `src/client/java/com/veylorsky/client/`.
- **Performance:** Keine teuren String-Parsings oder Datei-I/O in Render-Loops (`HudElement.extractRenderState` / `ScreenEvents.afterExtract`); Daten werden gedrosselt in `LiveGameDataTracker` bzw. `ContainerScreenScraper` verarbeitet.
- **Tests:** Neue Parser oder Berechnungslogik immer mit JUnit 5 Tests in `src/test/java/com/veylorsky/` absichern.
