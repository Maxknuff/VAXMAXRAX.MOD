# Technische Architektur — Veylor Skyblock Mod

## Überblick

Die Mod ist strikt modular und nach Fabric Split-Environment-Source-Sets aufgebaut:

- **`src/main/java/com/veylorsky/`** — Gemeinsame, UI-unabhängige Logik, Datenmodelle, Konfigurationssystem und Text-/Preis-Parser (vollständig per JUnit 5 testbar).
- **`src/client/java/com/veylorsky/client/`** — Client-spezifische Integration in Minecraft 26.3 (Fabric Events, Mixins, HUD-Rendering, Screens und Container-Scraper).
- **`src/test/java/com/veylorsky/`** — Automatisierte Unit-Tests für Parser, Server-Erkennung, Preis-Cache, Konfiguration und Tracker.

## Modulübersicht

### 1. Core & Server-Erkennung
- `com.veylorsky.core.VeylorServerEvaluator`: Reine Erkennungslogik anhand von Hostname (`veylor.net` / `*.veylor.net`), Scoreboard, Tablist und Chat-/Titel-Markern.
- `com.veylorsky.client.core.VeylorServerDetector`: Client-Fassade mit gedrosselter Aktualisierung.
- `com.veylorsky.client.core.LiveGameDataTracker`: Zentrale Sammelstelle für Scoreboard (`DisplaySlot.SIDEBAR`), Tablist (`PlayerTabOverlayAccessor`), BossBars (`BossHealthOverlayAccessor`), ActionBar, Chat und Inventarwert. Aktualisiert im 5-Tick-Intervall (`~4x/Sekunde`), um Frame-Drop-freie Performance zu garantieren.

### 2. Parser (`com.veylorsky.parser.*`)
- `GermanNumberParser`: Normalisiert deutsche und englische Zahlenformate (`1.250,50`, `12,500`, `1,5 Mio`, `250k`) und entfernt `§`-Farbcodes.
- `ScoreboardParser`: Extrahiert Coins, Bank/Clanbank, Insel-Level, Ort/Zone, Rang und Spielerzahl.
- `BossBarClassifier`: Klassifiziert obere Statusbars eindeutig in Pets/Haustiere, Mining-/Skill-Fortschritt, Server-Status und echte Bossgegner.
- `ActionBarParser`: Extrahiert Leben, Verteidigung, Mana/Energie, Skill-XP, Coin-Belohnungen, Pet-XP und weitere Hotbar-Statusinfos.
- `ChatMessageParser`: Erkennt `/itemwert`-Antworten, Coin-Einnahmen/-Ausgaben, Skill-Level-Ups, Dungeon-Starts/-Enden, Boss-Events und Slayer-Updates.

### 3. Wirtschaft (`com.veylorsky.economy.*`)
- `PriceCache`: Persistenter JSON-Cache (`config/veylorsky/price_cache_v2.json`) für reale beobachtete Basar-, AH- und `/itemwert`-Preise mit Item-Varianten-Trennung.
- `ItemVariantHelper`: Erzeugt deterministische Attribut-/Verzauberungs-/Trank-/Seltenheits-Signaturen für exakten Inventory Value.
- `LorePriceParser`: Extrahiert Preise aus Item-Lores (inkl. Trennung von Einzel- und Gesamtpreisen sowie Ignorieren von Nicht-Preis-Zeilen).
- `ContainerScreenScraper`: Liest geöffnete Veylor-Menüs (`/bazaar`, `/ah`, `/market`, `/skills`) passiv alle 8 Ticks aus.
- `ProfitTracker`: Session-Bilanz (Netto-Profit, Coins/Stunde, Transaktionsverlauf).

### 4. SkyBlock, Skills & Dungeons (`com.veylorsky.skyblock.*`)
- `SkillTracker`: Verwaltet alle erkannten Skills, Level, XP-Fortschritt und Session-XP/Stunde.
- `DungeonTracker`: Verwaltet aktive Dungeon-/Boss-Arena-Runs, Timer, Boss-HP, Kills/Tode und speichert abgeschlossene Runs in `config/veylorsky/dungeon_history.json`.
- `SlayerAndQuestTracker`: Verfolgt aktive Aufträge bei entsprechenden Server-Meldungen.

### 5. Quality of Life & Mixins (`com.veylorsky.client.qol.*` / `mixin.*`)
- `TooltipEnhancer`: Hängt reale Preisdaten, Stack-Gesamtwert und Schutzstatus an Item-Tooltips an (`ItemTooltipCallback`).
- `ItemLockManager` + `MultiPlayerGameModeMixin`: Verhindert das Wegwerfen (`dropItem`) und Verschieben/Verkaufen geschützter Items in fremde Menüs (`handleContainerInput`).
- `InventoryOverlayManager`: Live-Suchleiste mit Slot-Highlighting, Container-Wertanzeige und Schnellbefehl-Pills auf `AbstractContainerScreen`.
- `ChatEnhancer`: Zeitstempel, Duplikat-Komprimierung, Leerzeilen- und Werbefilter.

### 6. UI, HUD & Mod Menu (`com.veylorsky.client.ui.*` / `hud.*` / `compat.*`)
- `UiRenderer` & `UiTheme`: Hardware-nahe, texturfreie abgerundete Glassmorphism-Komponenten über `GuiGraphicsExtractor`.
- `HudManager`: Registriert sich über `HudElementRegistry.attachElementAfter(VanillaHudElements.SCOREBOARD, ...)` (inkl. `TopStatusWidget` und `DungeonBossWidget` ohne irrelevante Kill-/Todeszähler).
- `VeylorConfigScreen`, `HudEditorScreen`, `QuickMenuScreen`: Vollständig interaktive, responsive Benutzeroberflächen für Minecraft 26.3.
- `VeylorModMenuIntegration`: Implementiert `ModMenuApi` für direkten Konfigurationszugriff im Fabric Mod Menu.
