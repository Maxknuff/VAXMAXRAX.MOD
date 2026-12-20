# Veylor Skyblock Mod (`VeylorSky`)

[![Build](https://github.com/Maxknuff/VAXMAXRAX.MOD/actions/workflows/build.yml/badge.svg)](https://github.com/Maxknuff/VAXMAXRAX.MOD/actions/workflows/build.yml)
![Minecraft](https://img.shields.io/badge/Minecraft-26.3-22d3ee?style=flat-square)
![Loader](https://img.shields.io/badge/Fabric%20Loader-0.20.1%2B-14b8a6?style=flat-square)
![Java](https://img.shields.io/badge/Java-25-38bdf8?style=flat-square)
![License](https://img.shields.io/badge/License-MIT-10b981?style=flat-square)

**Veylor Skyblock Mod (`VeylorSky`)** ist eine modulare, performante All-in-One Fabric-Client-Modifikation für **Minecraft 26.3**, speziell entwickelt und optimiert für den Minecraft-Server **Veylor.NET** (`veylor.net`).

Die Mod vereint vertraute Quality-of-Life-, Wirtschaft-, HUD-, Tooltip-, Skill- und Dungeon-Funktionen großer SkyBlock-Clients — **strikt angepasst an die realen Datenquellen von Veylor.NET**. Es werden niemals erfundene Fake-Preise oder Platzhalterwerte angezeigt.

---

## Inhaltsverzeichnis

- [Hauptfunktionen](#hauptfunktionen)
- [Veylor.NET Integration & Datenprinzip](#veylornet-integration--datenprinzip)
- [Installation](#installation)
- [Steuerung & Befehle](#steuerung--befehle)
- [Konfiguration & HUD-Editor](#konfiguration--hud-editor)
- [Projektstruktur & Dokumentation](#projektstruktur--dokumentation)
- [Selber bauen (Build)](#selber-bauen-build)
- [Lizenz](#lizenz)

---

## Hauptfunktionen

### SkyBlock- & Server-Informationen
- **Automatische Veylor-Erkennung:** Erkennt Verbindungen zu `veylor.net` sowie den aktiven Spielmodus (`Veylor SkyBlock`, `Veylor Dungeon / Boss-Arena`, `Veylor Survival`, `Veylor Lobby`). Serverabhängige Features werden standardmäßig nur auf **Veylor SkyBlock** aktiviert.
- **Scoreboard- & Status-HUD (Minecraft 26.3 Mixin + Team/FixedFormat):** Liest reale Werte wie Kontostand (`Coins` / `Geld`, auch bei Custom-Resource-Pack-Glyphen, Small-Caps, Team-Prefix/Suffix und `FixedFormat`), Bank/Clanbank, Insel-Level und aktuelle Zone/Ort. Inklusive optionalem **Scoreboard-Diagnose-Modus** (`/vs debug scoreboard`).
- **Veylor Resource-Pack-Unterstützung:** Prüft Glyphen gegen das aktiv geladene Server-Resource-Pack, behält native Schriftart-`Component`s bei und verhindert leere Kästchen (`▯`) in HUD und Menüs.
- **Kompaktes Mining-HUD:** Zeigt optional den erkannten Mining-Fortschritt dezent und ohne Animationen an (z. B. `Mine: 73 %`), frei verschiebbar im HUD-Editor.
- **Obere Statusanzeigen & BossBar-Trennung:** Erkennt ausgerüstete Pets, Mining-/Skill-Fortschritt und Server-Status separat, sodass sie niemals mit echten Bossgegnern verwechselt werden.
- **ActionBar-Datenquelle für Spieler-Stats:** Liest Leben, Schutz, Mana und Skill-XP zuverlässig aus der ActionBar und stellt alle Werte im sauberen `Spieler-Stats`-Widget mit Tausendertrennzeichen dar.
- **Eigener Bereich „XP & Skills“ + Session-System:** Eigenes Session-Dashboard im Mod-Menü (*XP & Skills*) mit aktivem Skill, aktuellem XP-Stand, Session-XP, dynamischer Rate (`XP / vergangene Sekunden × 3600`), Session-Zeit, letztem XP-Ereignis, Session-Status (`Start Session` / `Session beenden`), 5-Minuten-Inaktivitäts-Auto-Ende und optionalem kompaktem XP-HUD.
- **Island Level Rechner:** Berechnung über `Level = floor(sqrt(Wert / 100))`, Zielwert `100 × L²`, fehlender Wert und benötigte Diamantblöcke (`ceil(Fehlender Wert / 600)`), konfigurierbares Ziellevel, `/is level`-Abruf und vollständige 16-Blöcke-Wertetabelle (nur bei real vorhandenem Inselwert).
- **Verbesserte Pet-Erkennung & `/home` Auto-Equip:** Erkennt dein eigenes aktives Pet inkl. Typ, Level, Name und Seltenheit (`Aktuelles Pet: Iron Golem – Level 9`) aus Entities/Passagieren/Hologrammen, `/pets`-Menü und Chat (sicher getrennt von Kampf-Mobs & fremden Pets). Rüstet nach abgeschlossenem `/home`-Teleport auf Wunsch automatisch `/pet equip Enderdrache` aus.
- **Maus-Sperre (Mouse Lock) & freie Tastenbelegung (`Controls / Tastaturbelegung`):** Alle 8 Mod-Keybinds starten unbelegt und lassen sich frei im Mod-Menü (Tastatur & Maus, mit Konflikterkennung) konfigurieren. Optionale Maus-Sperre gegen ungewollte Kameradrehung im Spiel (jederzeit per ESC, Menü-Öffnung oder Hotkey aufhebbar).
- **Strenge Dungeon-Erkennung:** Trennt echte Dungeon-Runs sauber von Server-Events wie *„Festmahl der Zitadelle“*.
- **Slayer- & Auftrags-Tracker:** Aktiviert sich erst nach mindestens zwei zusammengehörigen Slayer-Meldungen innerhalb des Zeitfensters (verhindert Fehlauslösungen durch einzelne Chat-Zeilen) und setzt sich bei Inaktivität zurück.

### Wirtschaft, Market, Farming, Basar, Auktionshaus & Itemwerte
- **Market-Verkaufspreise & 100k-Farming-Rate:** Nutzt für die Farming-`Coins/Stunde`-Berechnung ausschließlich reale Spieler-Verkaufspreise aus dem Veylor `/market` (niemals höhere Ankaufpreise, Player-Trades oder AH-Preise). Schließt Lobby-Aufenthalte und vorhandenes Kontoguthaben strikt aus und aktiviert die Anzeige erst ab **100.000 Coins** nachweisbarem Farm-Item-Wert (konfigurierbar; die gesammelten 100k fließen vollständig in die Zeitrate ein).
- **Passiver Markt-Scraper:** Liest beim Öffnen von `/bazaar`, `/ah`, `/market` oder `/shop` reale Kauf-/Verkaufspreise und niedrigste Sofortkaufpreise aus den Item-Lores aus.
- **`/itemwert`-Erfassung:** Erkennt Durchschnittspreis-Antworten von `/itemwert` im Chat und speichert sie automatisch lokal.
- **Erweiterte Tooltips:** Zeigt erfasste Basar-, AH- und `/itemwert`-Preise inklusive Alter der Daten (z. B. `vor 4m`) sowie automatischem Stack-Gesamtwert.
- **Session-Profit & Inventarwert:** Verfolgt reale Einnahmen/Ausgaben aus dem Chat, berechnet Netto-Gewinn und `Coins/h` und summiert den Wert aller erfassten Items im Inventar oder offenen Containern (unverändert stabil).

### Dungeons & Boss-Arena
- **Automatischer Run-Timer:** Erkennt Dungeon- und Boss-Arena-Starts über Chat, Titel und Scoreboard (auch manuell per `/vs dungeon start|stop` steuerbar).
- **Live Boss-HP-Anzeige:** Übernimmt aktive BossBars direkt in das kompakte Dungeon-Widget.
- **Run-Historie:** Speichert abgeschlossene Runs mit Dauer, Kills, Toden und Bossname lokal in `config/veylorsky/dungeon_history.json`.

### Quality of Life & Modernes UI
- **Automatisches Miner-Makro (`Miner Macro`):** Deterministische **Links-Spirale** für das exakte Veylor-Miner-Feld (**X: `1536–1580`, Z: `0–44`**, `45×45` Blöcke in `3×3`-Bereichen = **`15×15 = 225` Teilbereiche**, `2.025` Blöcke). Startet an `(1536, 0)` Richtung Süden (`+Z`), dreht an jedem Bahnende exakt **90° nach links** (`S → O → N → W`), arbeitet alle 225 Bereiche lückenlos ab, wechselt kontrolliert **3 Blöcke nach unten (`Y - 3`)**, nutzt ausschließlich reguläre Minecraft-Eingaben, pausiert automatisch bei Fehlern/Lag/Eingriffen (inkl. Not-Aus) und speichert den Fortschritt lokal (`miner_progress.json`).
- **Mines-Trash Automatik:** Erkennt gezielt geöffnete serverseitige Trash-/Mülleimer-Menüs und verschiebt ausschließlich `Cobblestone`, `Deepslate` und `Tuff` (statt in die Mines-Truhe), ohne Items fallenzulassen oder fremde Container anzufassen.
- **Item-Schutz (Slot Lock):** Schützt wichtige Ausrüstung per Taste `L` vor versehentlichem Wegwerfen (`Q` / `Ctrl+Q`) oder Verschieben/Verkaufen in fremde Menüs.
- **Inventar-Suchleiste & Highlighting:** Live-Suchfeld in Truhen, Basar, AH und Inventaren mit cyan-türkiser Hervorhebung passender Slots.
- **Schnellbefehl-Leiste & Quick-Menü:** Direkter Zugriff auf `/bazaar`, `/ah`, `/market`, `/skills`, `/is`, `/itemwert`, `/pets`, `/guide`, `/ec`.
- **Mod Menu Integration:** Öffne das Einstellungsmenü direkt aus dem Fabric Mod Menu.
- **Chat-Verbesserungen:** Bündelt wiederholte Systemmeldungen (`[x2]`), optionale Zeitstempel `[HH:mm]`, Ausblenden leerer Zeilen und optionaler Werbefilter.
- **Modernes Glassmorphism-GUI:** Dunkles Slate-Design mit abgerundeten Karten, Blau-/Türkis-Akzenten, flüssigen Animationen, Live-Suche, interaktivem **Drag-&-Drop HUD-Editor** und **Backup/Restore**.

---

## Veylor.NET Integration & Datenprinzip

Da Veylor.NET derzeit keine öffentliche externe REST-API für Basar- oder SkyBlock-Spielerdaten bereitstellt, arbeitet `VeylorSky` nach einem klaren **Zero-Fake-Data-Prinzip**:

1. Alle angezeigten Preise, Kontostände, Skill-Daten und Boss-Informationen stammen ausschließlich aus **realen Ingame-Quellen** (Scoreboard, ActionBar, BossBar, Tablist, Chat und geöffnete Menüs).
2. Solange ein Item noch nicht in `/bazaar`, `/ah`, `/market` oder über `/itemwert` gesehen wurde, wird kein geschätzter oder erfundener Preis angezeigt.
3. Im **HUD-Editor** werden Boxen ohne aktive Serververbindung klar als Layout-Vorschau dargestellt.

---

## Installation

1. Installiere **Minecraft 26.3** mit dem **Fabric Loader (`>= 0.20.1`)**.
2. Lade die passende **Fabric API (`0.169.4+26.3` oder neuer)** in deinen `mods/`-Ordner.
3. Lege die Datei `veylor-skyblock-mod-1.0.5.jar` in deinen `.minecraft/mods/`-Ordner.
4. Starte Minecraft über das Fabric-Profil (Java 25 erforderlich).

---

## Steuerung & Befehle

### Standard-Tastenkürzel & Controls

Alle Mod-Tastenbelegungen starten bewusst **unbelegt (`Unbound`)**, um Konflikte zu vermeiden, und können im Mod-Menü unter **Controls / Tasten** (oder in den Minecraft-Steuerungsoptionen) frei auf Tastatur- oder Maustasten gelegt werden:

- **Hauptmenü öffnen** (alternativ jederzeit über Fabric **Mod Menu** oder `/vs`)
- **HUD ein-/ausblenden**
- **HUD-Editor öffnen** (alternativ `/vs hud`)
- **Schnellmenü öffnen** (alternativ `/vs quick`)
- **Item-Schutz**
- **Maus sperren / freigeben** (`Mouse Lock`, jederzeit über `ESC` aufhebbar)
- **Session starten** / **Session beenden** (alternativ `/vs session start|stop`)
- **Miner-Makro starten / pausieren** / **Miner-Makro Not-Aus** (alternativ `/vs miner ...`)

### Client-Befehle

- `/veylor` oder `/vs` — Öffnet das Einstellungs- & Dashboard-Menü
- `/vs hud` — Öffnet den interaktiven HUD-Editor
- `/vs quick` — Öffnet das Schnellmenü
- `/vs status` — Zeigt den aktuellen Veylor-Modus, Preis-Cache-Größe und Session-Profit im Chat
- `/vs session start` / `/vs session stop` — Startet oder beendet eine sekundengenaue Tracking-Session
- `/vs island [ziellevel]` — Zeigt den aktuellen Island-Level-Fortschritt und benötigte Diamantblöcke
- `/vs pet` — Sucht manuell nach deinem aktiven Pet und zeigt es im Chat an
- `/vs miner start|pause|resume|stop|setorigin|status|reset` — Steuert das 45×45-Miner-Makro direkt per Befehl
- `/vs debug scoreboard` — Zeigt die live empfangenen Scoreboard-Zeilen, Quelle, Objective-Namen und Coin-Erkennungsgrund im Chat & Log
- `/vs backup` — Erstellt sofort ein Konfigurations-Backup
- `/vs dungeon start` / `/vs dungeon stop` — Startet oder beendet den lokalen Dungeon-Timer manuell

---

## Konfiguration & HUD-Editor

- **Kategorien & Live-Suche:** Über die Suchleiste oben rechts im Menü (`Rechts-Shift` / `/vs`) lassen sich alle Einstellungen sofort über sämtliche Kategorien hinweg filtern.
- **HUD-Editor (`H` / `/vs hud`):**
  - **Linksklick + Ziehen:** Widget frei verschieben (optional mit Raster-Snap).
  - **Mausrad über Widget:** Skalierung anpassen (`0.50x` – `2.00x`).
  - **Rechtsklick auf Widget:** Widget direkt aktivieren oder deaktivieren.
- **Sicherung & Wiederherstellung:**
  - Automatische Speicherung unter `config/veylorsky/config.json`.
  - Ein-Klick-Backups unter `config/veylorsky/backups/` sowie JSON-Export/Import über die Zwischenablage im Tab **Backup & Reset**.

---

## Projektstruktur & Dokumentation

- [Veylor Server-Wissensdatei](docs/VEYLOR_SERVER_KNOWLEDGE.md)
- [Architektur & Module](docs/ARCHITECTURE.md)
- [Konfigurations-Referenz](docs/CONFIGURATION.md)
- [Änderungsprotokoll (Changelog)](CHANGELOG.md)

---

## Selber bauen (Build)

Voraussetzung: **JDK 25**.

```powershell
.\gradlew.bat build
```

Die fertige Mod-JAR liegt anschließend unter:
`build/libs/veylor-skyblock-mod-1.0.4.jar`

Tests ausführen:

```powershell
.\gradlew.bat test
```

---

## Lizenz

Dieses Projekt steht unter der [MIT-Lizenz](LICENSE).
