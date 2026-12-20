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
- `com.veylorsky.client.core.LiveGameDataTracker`: Zentrale Sammelstelle für Scoreboard (über `ClientPacketListenerMixin`, `HudMixin.displayScoreboardSidebar` und `DisplaySlot`-Scan inkl. Diagnose-Snapshot), Tablist (`PlayerTabOverlayAccessor`), BossBars (`BossHealthOverlayAccessor`), ActionBar, System-Chat (strikt getrennt von Spieler-Chat) und Inventarwert. Aktualisiert effizient mit Dirty-Flag und 5-Tick-Takt.

### 2. Parser (`com.veylorsky.parser.*`)
- `GermanNumberParser`: Normalisiert deutsche und englische Zahlenformate (`1.250,50`, `12,500`, `1,5 Mio`, `250k`) und entfernt `§`-Farbcodes.
- `ScoreboardParser`: Extrahiert Coins, Bank/Clanbank, Insel-Level, Ort/Zone, Rang und Spielerzahl.
- `BossBarClassifier`: Klassifiziert obere Statusbars eindeutig in Pets/Haustiere, Mining-/Skill-Fortschritt, Server-Status und echte Bossgegner.
- `ActionBarParser`: Extrahiert Leben, Verteidigung, Mana/Energie, Skill-XP, Coin-Belohnungen, Pet-XP und weitere Hotbar-Statusinfos.
- `ChatMessageParser`: Erkennt `/itemwert`-Antworten, Coin-Einnahmen/-Ausgaben, Skill-Level-Ups, Dungeon-Starts/-Enden, Boss-Events und Slayer-Updates.

### 3. Wirtschaft (`com.veylorsky.economy.*`)
- `PriceCache`: Persistenter JSON-Cache (`config/veylorsky/price_cache_v2.json`) für reale beobachtete Basar-, Market-, AH- und `/itemwert`-Preise mit Item-Varianten-Trennung sowie isolierter `marketSellPrice`-Ablage.
- `ItemVariantHelper`: Erzeugt deterministische Attribut-/Verzauberungs-/Trank-/Seltenheits-Signaturen für exakten Inventory Value.
- `LorePriceParser`: Extrahiert Preise aus Item-Lores mit strikter Wortgrenzen-Trennung zwischen Spieler-Verkaufspreisen (`Verkaufspreis`/`zum Verkaufen`/`Erlös`), Kauf-/Ankaufpreisen (`Ankaufpreis`/`Kaufpreis`/`zum Kaufen`) und unverkäuflichen Items.
- `FarmingSessionTracker`: Verfolgt aktive Farming-Phasen anhand wiederholter realer Item-Signale, schließt Lobby & Kontostand-Deltas aus, aktiviert die Rate ab der konfigurierbaren `100.000`-Coins-Schwelle und pausiert nach ~2,5 Min. Inaktivität.
- `ContainerScreenScraper`: Liest geöffnete Veylor-Menüs (`/bazaar`, `/ah`, `/market`, `/skills`, `/pets`) passiv alle 8 Ticks aus.
- `ProfitTracker`: Session-Bilanz (Netto-Profit, Coins/Stunde, Transaktionsverlauf).

### 4. SkyBlock, Skills, Insel & Dungeons (`com.veylorsky.skyblock.*`)
- `SessionManager` + `SkillTracker`: Sekundengenaue Session-Steuerung (`Start Session` / `Session beenden`) mit dynamischer Rate (`XP / vergangene Sekunden × 3600`) und 5-Minuten-Inaktivitäts-Auto-Ende.
- `IslandLevelCalculator` + `IslandBlockValues`: Berechnet `Level = floor(sqrt(Wert / 100))`, Zielwerte (`100 × L²`), fehlende Diamantblöcke (`ceil(Fehlend / 600)`) und stellt alle 16 Veylor-Blockwerte zentral bereit.
- `PetTracker` + `PetEntityScanner`: Verifizierte Erkennung des eigenen aktiven Pets aus Begleiter-/Hologramm-Entities, `/pets`-Menüs und Chat (ohne Kampf-Mob- oder Fremd-Pet-Verwechslung).
- `DungeonTracker` + `DungeonContextEvaluator`: Verwaltet aktive Dungeon-/Boss-Arena-Runs, schließt Server-Events wie *„Festmahl der Zitadelle“* strikt aus und speichert Runs in `config/veylorsky/dungeon_history.json`.
- `SlayerAndQuestTracker`: Verfolgt aktive Slayer-/Jagdaufträge erst ab mindestens zwei zusammengehörigen Signalen im 3-Minuten-Fenster und setzt sich bei 5-minütiger Inaktivität zurück.

### 5. Quality of Life & Mixins (`com.veylorsky.client.qol.*` / `mixin.*`)
- `TooltipEnhancer`: Hängt reale Preisdaten, Stack-Gesamtwert und Schutzstatus an Item-Tooltips an (`ItemTooltipCallback`).
- `ItemLockManager` + `MultiPlayerGameModeMixin`: Verhindert das Wegwerfen (`dropItem`) und Verschieben/Verkaufen geschützter Items in fremde Menüs (`handleContainerInput`).
- `MinesAutoDepositManager` + `MinesDepositRules`: Erkennt eindeutig verifizierte serverseitige Trash-/Mülleimer-Menüs und verschiebt dort gedrosselt per `QUICK_MOVE` ausschließlich ungeschützte Stacks von `Cobblestone`, `Deepslate` und `Tuff` (unter Beachtung von UI-Steuerbuttons und Kapazität).
- `HomePetAutoEquipManager` + `ClientPacketListenerMixin`: Wartet nach `/home` auf abgeschlossenen Teleport + Ankunft und rüstet optional einmalig `/pet equip Enderdrache` aus.
- `MouseLockManager` + `MouseHandlerMixin`: Optionale Kamera-/Maus-Sperre im Spiel mit automatischer Menü-Freigabe und `ESC`-Entsperrung.
- `MinerRoutePlan`, `MinerFieldOrientation`, `MinerSpiralRoute`, `MinerMacroState` + `MinerMacroController` + `MinerMacroHudWidget`: Fest definiertes Links-Spiral-Makro (`1537,5 / Fuß Y=85 / 1,5`, Abbau `Y=84`, `X: 1536..1580, Z: 0..44`, `MOVING_TO_START`, feste 3×3-Mittelpunkte im 3-Block-Abstand, `ALIGNING_DIRECTION` für 90°-Linksdrehungen, `Y-3`-Ebenenwechsel, Fortschritt in `miner_progress.json`).
- `InventoryOverlayManager`: Live-Suchleiste mit Slot-Highlighting, Container-Wertanzeige und Schnellbefehl-Pills auf `AbstractContainerScreen`.
- `ChatEnhancer`: Zeitstempel, Duplikat-Komprimierung, Leerzeilen- und Werbefilter sowie getrennte Auswertung von Server-Systemnachrichten vs. Spieler-Chat.

### 6. UI, HUD & Mod Menu (`com.veylorsky.client.ui.*` / `hud.*` / `compat.*`)
- `ResourcePackTextHelper` + `FontAccessor`: Prüft Codepoints direkt im aktiven `Font` und verhindert Kästchen-Glyphen unter Beibehaltung originaler Server-Resource-Pack-Fonts.
- `UiRenderer` & `UiTheme`: Hardware-nahe, texturfreie abgerundete Glassmorphism-Komponenten über `GuiGraphicsExtractor`.
- `HudManager`: Registriert sich über `HudElementRegistry.attachElementAfter(VanillaHudElements.SCOREBOARD, ...)` (inkl. `TopStatusWidget`, `MiningProgressWidget` und `DungeonBossWidget`).
- `VeylorConfigScreen`, `HudEditorScreen`, `QuickMenuScreen`: Vollständig interaktive, responsive Benutzeroberflächen für Minecraft 26.3 (SDL3-Maustasten-Konstanten `MOUSE_BUTTON_LEFT = 1` / `MOUSE_BUTTON_RIGHT = 3`).
- `VeylorModMenuIntegration`: Implementiert `ModMenuApi` für direkten Konfigurationszugriff im Fabric Mod Menu.
