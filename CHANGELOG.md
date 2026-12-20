# Changelog

## [1.1.0] - 2026-12-20

### Komplett ersetzt — GrubenMiner 1.3.1 statt altem Miner-Makro
- **Altes Miner-Makro vollständig entfernt:** `MinerFieldOrientation`, `MinerSpiralRoute`, `MinerRoutePlan`, `MinerMacroState` und `MinerSpiralAndStateTest` wurden sauber ersetzt (keine weiteren Workarounds auf Basis der alten Bewegungslogik).
- **Quellcode-Vergleich (`MineHilfe 2.0.0` vs. `GrubenMiner 1.3.1`):**
  - `MineHilfe 2.0.0` enthält Inventar-/Chat-Automatik (`/trash`, `/sellall confirm`, `/mine geode`) ohne Mining-/Bewegungslogik.
  - **`GrubenMiner 1.3.1` (`de.grubenminer`)** wurde als funktionierende Mining-Grundlage ausgewählt, sicherheitsgeprüft und sauber auf Minecraft 26.3 / Fabric / `VeylorSky` portiert (`com.veylorsky.miner.Pit`, `Aim`, `MiningInput`, `ResetRoute`, `MinerStatus` + `com.veylorsky.client.miner.MinerMacroController`).
- **Neue Mixin-Integration ohne Konflikte:**
  - `MinecraftMixin` ergänzt (`pauseIfInactive` & `handleKeybinds` für sicheren Hintergrundbetrieb & freie Maus während des Abbaus — gespeicherte Spieloptionen bleiben unverändert).
  - Bestehende `MouseHandlerMixin` erweitert um `grabMouse`/`onButton`/`onScroll` bei freigegebener Miner-Maus (kompatibel mit `MouseLockManager`).
- **Lifecycle, Befehle, GUI, HUD & Keybinds:**
  - Exakte Trennung in `START_CLIENT_TICK` (Bewegung/Abbau vor `handleKeybinds`) und `END_CLIENT_TICK` (`yRotO`/`xRotO`-Interpolation) in `VeylorSkyClient`.
  - System-Chat-Anbindung für Veylors Mine-Reset-Meldung (`ᴍɪɴᴇ ❘ Du wurdest zum Eingang gebracht, damit die Mine sicher aufgefüllt werden kann.`).
  - Neue Befehle: `/vs miner start [Tiefe]`, `/vs miner stop`, `/vs miner status`, `/vs miner cursor`; neuer unbelegter Keybind `key.veylorsky.miner_cursor`.
  - Überarbeitetes `Miner Macro`-Tab und `MinerMacroHudWidget`.
- **Tests:** Alle 15 Simulations-Szenarien aus GrubenMiners `PitTest` nach JUnit 5 portiert (`GrubenMinerPitTest`).
- **Sicherheit:** `zips/` in `.gitignore` ergänzt, sodass keine Referenz-ZIPs oder Fremdprojektdateien ins Repository oder Release gelangen.

## [1.0.6] - 2026-12-20

### Behoben & Überarbeitet
- **Feste Startposition & getrennte Höhen (`MinerRoutePlan`, `ModConfig`, `MinerMacroState`):**
  - Spieler-Startpunkt (**`X=1537,5`**, **Fußhöhe `Y=85`**, **`Z=1,5`**, Richtung **Süden `+Z`**) und erste Abbauhöhe (**`Y=84`**) sind strikt getrennt gespeichert.
  - Entfernt jede automatische Übernahme der aktuellen Spielerposition als Feldursprung — die Spielerposition dient ausschließlich zur Anfahrtsberechnung und Sicherheitsprüfung.
- **Neue Phasen `MOVING_TO_START` & `ALIGNING_DIRECTION` (`MinerMacroController`):**
  - Fährt beim Start (und nach jedem Ebenenwechsel) zuerst immer den festen Startpunkt `(1537,5 / Fuß-Y / 1,5)` an, prüft Höhe und Boden und richtet die Blickrichtung exakt aus.
  - Läuft strikt entlang gerader Linien im exakten **3-Block-Abstand** über feste Mittelpunkt-Wegpunkte (`(1537,1) → (1537,4) → … → (1537,43) → 90° Links → (1540,43) → …`), ohne jemals einzelnen Blöcken innerhalb einer 3×3-Fläche hinterherzulaufen.
  - Steht beim 3×3-Abbau fest auf dem Mittelpunkt und wechselt nach 225 Bereichen kontrolliert exakt **3 Blöcke tiefer** (`84→81→78→75→72`, Fuß `85→82→79→76→73`), X/Z bleiben unverändert.
- **GUI, HUD & Befehle (`VeylorConfigScreen`, `MinerMacroHudWidget`, `VeylorCommands`):**
  - Eigener Bereich **Startposition** mit direkter `-- / - / + / ++`-Eingabe für `Start-X`, `Start-Y (Fußhöhe)`, `Start-Z`, `Abbauhöhe (Block-Y)` und `Veylor-Standard`-Button.
  - 5 Steuer-Buttons (`Start | Pause | Fortsetzen | Not-Aus | Reset`), Anzeige von Ebene, Abbau-Y/Fuß-Y, aktuellem & nächstem Mittelpunkt, Richtung, fertigen Bereichen und Fortschritt sowie `/vs miner defaults` und `/vs miner startpos <x> <footY> <z> <miningY>`.
- **Simulationstests A–F (`MinerSpiralAndStateTest`):** Testet feste Startposition (A), exakten 3-Block-Abstand ohne Diagonalen (B), 28 exakte 90°-Linksdrehungen (C), 225 Bereiche / 2.025 Blöcke (D), `Y-3`-Ebenenwechsel (E) sowie Unveränderlichkeit der Route bei 3 unterschiedlichen Spieler-Startorten (F).

## [1.0.5] - 2026-12-20

### Behoben & Überarbeitet
- **Miner-Makro — Exakte 45×45-Links-Spirale (`MinerSpiralRoute`, `MinerFieldOrientation`):**
  - Exakte inklusive Veylor-Feldgrenzen hinterlegt: **`X: 1536..1580`** (`45` Blöcke) × **`Z: 0..44`** (`45` Blöcke) = `2.025` Blöcke pro Ebene.
  - Exakte `3×3`-Aufteilung: `15×15 = 225` überschneidungsfreie Bereiche (`1536–1538`, …, `1578–1580` × `0–2`, …, `42–44`) mit symmetrischen Mittelpunkten (`1537, 1540, …, 1579` und `1, 4, …, 43`).
  - Ersetzt die bisherige Rechts-Spirale durch eine mathematisch deterministische **Links-Spirale** gegen den Uhrzeigersinn (Start `(1536, 0)` Richtung Süden `+Z`, an jedem Bahnende exakt **90° nach links**: `Süd (+Z) → Ost (+X) → Nord (-Z) → West (-X)`), jede Runde exakt eine 3-Block-Spur weiter nach innen (Ringe `0..7`, Ende `(1558, 22)`).
- **Ebenenwechsel um 3 Blöcke (`Y - 3`) & Restblock-Prüfung (`MinerMacroController`, `MinerMacroState`):**
  - Prüft vor dem Ebenenwechsel alle geladenen Blöcke der aktuellen Ebene real nach (arbeitet ggf. Restblöcke erst nach).
  - Senkt kontrolliert um **`Y - 3`** (konfigurierbar `1..9`, Standard `3`) bei unveränderten X-/Z-Grenzen ab, verifiziert sicheren festen Boden/Kopf-/Fußfreiheit und richtet sich auf die Startrichtung der nächsten Links-Spirale aus.
- **Erweiterte Fortschrittsanzeige (`MinerMacroHudWidget`, `VeylorConfigScreen`, `/vs miner`):**
  - Zeigt live **X/Y/Z-Position**, **Ebene**, **Spiralenrunde**, **Bewegungsrichtung (`Geradeaus` / `90° Links`)**, **Bereiche (`X / 225`)**, **Fortschritt in %**, **Nächste Aktion** und **Status**.
  - Neues Preset **`Veylor-Feld laden (1536–1580, 0–44)`** im Menü sowie `/vs miner veylor` und Einstellung **`Ebenenschritt nach unten (Blöcke)`**.
- **Wissensdatenbank & Mathematische Tests (`docs/VEYLOR_SERVER_KNOWLEDGE.md`, `MinerSpiralAndStateTest`):**
  - Exakte Koordinaten, Links-Spirale, `Y - 3`-Wechsel und offener Live-Prüfpunkt zur 3×3-Symmetrie dokumentiert.
  - Kreuzprodukt-Verifikation aller 28 exakten 90°-Linksdrehungen, Grenzen-/Mittelpunkt-Prüfung, alle 4 Startrichtungen, `Y - 3`-Persistenz und vollständige ASCII-Visualisierung des `15×15`-Rasters.

## [1.0.4] - 2026-12-20

### Hinzugefügt
- **Automatisches Miner-Makro (`MinerSpiralRoute`, `MinerFieldOrientation`, `MinerMacroState`, `MinerMacroController`, `MinerMacroHudWidget`):**
  - Exakte **quadratische Spiral-Route** von außen nach innen (Standard: `45×45`-Feld in `3×3`-Bereichen = `15×15 = 225` Teilbereiche, jede Zelle & jeder Block exakt einmal ohne Lücken/Duplikate).
  - Unterstützt alle 4 Ausrichtungen (`NORTH`, `EAST`, `SOUTH`, `WEST`, auch direkt aus Blickrichtung übernehmbar) sowie beliebige gültige Feld-/Abbaugrößen (z. B. `9×9` Testfeld).
  - **Kontrollierter Ebenenwechsel:** Prüft nach Abschluss aller 225 Bereiche auf festen, nicht-flüssigen Boden und freie Kopf-/Fußpositionen, senkt per Sneak ab und pausiert sofort, falls kein sicherer Untergrund vorhanden ist.
  - **3×3-Abbau mit normalen Minecraft-Eingaben:** Zielt zuerst auf den Mittelpunkt jedes 3×3-Bereichs (optimal für 3×3-Spitzhacken), arbeitet ggf. verbliebene Restblöcke nach Lag sauber nach — keine manipulierten Pakete, keine Anti-Cheat-Umgehung.
  - **Eigene Kategorie `Miner Macro` im Mod-Menü + HUD-Widget + `/vs miner ...` + 2 unbelegte Keybinds (Start/Pause & Not-Aus):** Live-Status, Ebene, Bereiche (`done / total`), Prozentwert, nächste Position, Starten / Pausieren / Fortsetzen / Beenden sowie sämtliche Feld- und Sicherheitseinstellungen.
  - **Sicherheitsüberwachung & Fehlererkennung:** Automatische Pause bei Tod, Disconnect, Menü-Öffnung, Fokusverlust, Server-Lag, unerwartetem Teleport, Feldverlassen, Abbau-Stillstand, fehlendem Untergrund oder manuellem Spieler-Eingriff.
  - **Fortschrittsspeicherung (`config/veylorsky/miner_progress.json`):** Speichert Ebene, abgeschlossene Bereiche, letzte sichere Position, Dimension und Server; prüft vor jedem Fortsetzen streng die Kompatibilität.
- **Veylor-Wissensdatenbank (`docs/VEYLOR_SERVER_KNOWLEDGE.md`):** Ergänzt um **Living Minions 3.0**, **Netzwerk-Ränge vs. SkyBlock-Ränge vs. Prestige** (strikte Trennung!) sowie **Miner-Bereich (45×45, 3×3-Abbau)**.
- **Unit-Tests (`MinerSpiralAndStateTest`):** Verifiziert `9×9`-Testfeld (9 Bereiche, exakte Spirale), vollständiges `45×45`-Feld in allen 4 Ausrichtungen (225 Bereiche, 2.025 Blöcke, Manhattan-Distanz 1), Dimensionsvalidierung und Fortschritts-Persistenz inkl. Kompatibilitätsprüfung.

## [1.0.3] - 2026-12-18

### Hinzugefügt
- **Maus-Sperre (`MouseLockManager` + `MouseHandlerMixin`):** Sperrt im Spiel auf Hotkey-Druck ungewollte Kamerabewegungen, gibt den Mauszeiger beim Öffnen beliebiger Menüs sofort wieder frei und lässt sich jederzeit per `ESC` oder Hotkey beenden.
- **Kategorie `Controls / Tasten` (Alle Keybinds unbelegt):** Alle 8 Mod-Keybindings (Hauptmenü, HUD Toggle, HUD-Editor, Schnellmenü, Item-Schutz, Maus sperren, Session starten/beenden) starten standardmäßig unbelegt (`Unbound`) und sind direkt im Mod-Menü auf Tastatur- und Maustasten inklusive Konflikterkennung konfigurierbar.
- **Eigener Bereich `XP & Skills`:** Kompaktes Session-Dashboard mit verfolgtem Skill, aktuellem XP-Stand, Session-XP, dynamischer `XP/h`, vergangener Session-Zeit, letztem XP-Ereignis, Session-Status und direkter Steuerung + XP-HUD-Schalter.
- **Automatisches `/pet equip Enderdrache` nach `/home` (`HomePetAutoEquipManager`):** Wartet über Paket- & Positions-/Dimensionsprüfung auf den echten Abschluss des `/home`-Teleports auf Veylor, überspringt den Befehl falls der Enderdrache bereits ausgerüstet ist und reagiert sauber auf Fehlermeldungen ohne Schleifen.

### Behoben & Verbessert
- **Mines-Trash statt Mines-Truhe (`MinesAutoDepositManager`, `MinesDepositRules`):** Verschiebt `Cobblestone`, `Deepslate` und `Tuff` ausschließlich beim Erkennen des serverseitigen Trash-/Mülleimer-Menüs und fasst keine Mines-Truhen oder andere Container mehr an.
- **Farming-Rate erst nach 100.000 Coins & Lobby-Ausschluss (`FarmingSessionTracker`, `LiveGameDataTracker`, `EconomyProfitWidget`):** Entfernt die fehlerhafte Scoreboard-Kontostand-Delta-Übernahme beim Lobby-Beitritt und berechnet `Coins/h` strikt erst nach Erreichen der anpassbaren `100.000`-Coins-Schwelle aus real gefarmten, im Market verkaufbaren Items (inkl. Anrechnung dieser ersten 100k auf die aktive Farming-Zeit).
- **Verbesserte Pet-Erkennung (`PetTracker`, `PetEntityScanner`, `ContainerScreenScraper`):** Erkennt zusätzlich Pet-Typ, -Namen, -Seltenheit und Passagier-/Hologramm-Entities (z. B. `Iron Golem – Level 9`) und filtert feindliche Mobs/NPCs sowie fremde Pets noch strenger heraus.

## [1.0.2] - 2026-12-18

### Hinzugefügt
- **Zentrale Veylor-Wissensdatei (`docs/VEYLOR_SERVER_KNOWLEDGE.md`):** Verbindliche Referenz für Veylor-Befehle, Formeln, Blockwerte und verifizierte Mechaniken.
- **Island-Level-Rechner & Blockwerte (`IslandLevelCalculator`, `IslandBlockValues`):** Kompakte Island-Level-Karte im Mod-Menü mit anpassbarem Ziellevel, exakter Formel (`floor(sqrt(Wert / 100))`, Zielwert `100 × L²`), Berechnung fehlender Diamantblöcke (`ceil(Fehlender Wert / 600)`), `/is level`-Button (ohne `/is calc`-Spam) und vollständiger 16-Blöcke-Wertetabelle.
- **Session-System (`SessionManager`):** **Start Session**- und **Session beenden**-Buttons im Mod-Menü (und `/vs session start|stop`), sekundengenaue Zeitmessung, Reset aller Zähler auf 0 und automatisches Inaktivitäts-Ende nach 5 Minuten ohne neue XP.
- **Aktives Pet (`PetTracker`, `PetEntityScanner`):** Automatische Erkennung aus eigenen Begleiter-/Hologramm-Entities (`ArmorStand`, `TextDisplay`, `OwnableEntity`), `/pets`-Menü und Chat-Meldungen (`Aktuelles Pet: <Name> – Level <Lv>`), geschützt vor Kampf-Mobs und fremden Pets, plus manuellem Scan-Button und `/vs pet`.

### Behoben & Verbessert
- **Veylor-Market Verkaufspreise & Aktive Farming-Rate (`LorePriceParser`, `PriceEntry`, `FarmingSessionTracker`):** Verwendet für die Farming-`Coins/Stunde`-Berechnung ausschließlich reale Spieler-Verkaufspreise aus `/market` (`marketSellPrice`) — niemals höhere Ankaufpreise, Player-Trades oder AH-Preise. Erkennt aktive Farming-Phasen anhand mehrerer Item-/Coin-Signale, pausiert nach ~2,5 Minuten Inaktivität und lässt die funktionierende `Inventory Value`- und `Mines`-Logik unberührt.
- **Dynamische XP/h-Berechnung (`SkillTracker`):** Entfernt die künstliche `15s`-Fixkonstante und rechnet exakt nach `XP / tatsächlich vergangene Sekunden × 3600` (inkl. Same-Tick-Duplikatschutz).
- **Spieler-Stats aufgeräumt (`PlayerStatsWidget`, `VeylorConfigScreen`):** Entfernt die redundante `Hotbar:`-Rohzeilenanzeige mit ungetrennten Zahlen; behält die ActionBar als Datenquelle für HP/Schutz/Mana/XP bei und formatiert Zahlen sauber mit Tausendertrennzeichen.
- **Strenge Dungeon-Erkennung (`DungeonContextEvaluator`, `BossBarClassifier`, `VeylorServerEvaluator`):** Verhindert Verwechslungen mit Server-Events wie *„Festmahl der Zitadelle“* und blendet das Dungeon-Widget ohne verifizierten Dungeon-Kontext aus.

## [1.0.1] - 2026-12-18

### Behoben & Repariert
- **Mod-Menü, Rechts-Shift & HUD-Editor (SDL3-Input-Fix):** Minecraft 26.3 nutzt SDL3-Maustasten-Konstanten (`InputConstants.MOUSE_BUTTON_LEFT = 1`, `MOUSE_BUTTON_RIGHT = 3` statt `0`/`1`). Alle Klick-, Drag-&-Drop-, Slider- und Scrollbar-Prüfungen in `VeylorConfigScreen`, `HudEditorScreen`, `QuickMenuScreen` und `InventoryOverlayManager` wurden korrigiert, sodass Buttons, Toggles, Suchfeld, Scrollbar und das Verschieben von HUD-Widgets vollständig funktionieren. Rechts-Shift öffnet und schließt das Menü zuverlässig ohne Konflikte.
- **Scoreboard-Erkennung & Diagnose-Modus:** Neue `ClientPacketListenerMixin`-Hooks auf sämtliche Scoreboard-Pakete (`handleAddObjective`, `handleSetDisplayObjective`, `handleSetScore`, `handleResetScore`, `handleSetPlayerTeamPacket`) sowie direkter Hook in `Hud.displayScoreboardSidebar` (`HudMixin`). Erweitert um Custom-Icon-Fallback im `ScoreboardParser`, Team-DisplaySlots, `FixedFormat`-Auslesung, konfigurierbaren **Scoreboard-Diagnose-Modus** und `/vs debug scoreboard`.
- **Veylor Resource-Pack-Unterstützung:** `ResourcePackTextHelper` + `FontAccessor` prüfen Glyphen direkt gegen das aktive `Font`-Objekt. Vorhandene Server-Resource-Pack-Glyphen bleiben mit ihren originalen `Component`-Styles erhalten; fehlende dekorative Glyphen werden bereinigt und bekannte Symbole sinnvoll ersetzt, sodass keine leeren Kästchen (`▯`) mehr erscheinen.
- **Slayer- & Auftrags-Tracker:** Erfordert jetzt mindestens zwei zusammengehörige, thematisch passende Slayer-Signale innerhalb von 3 Minuten (ignoriert globalen Spieler-Chat) und setzt sich nach längerer Inaktivität (5 Minuten) automatisch zurück.
- **Economy & Profit:** Trennt System-Transaktionen sauber von globalem Spieler-Chat (`ChatEnhancer`), erweitert Basar-/Auktions-/Markt-Chat- und Container-Erkennung und verhindert sichtbare Profit-Anzeigen ohne reale Datengrundlage.

### Hinzugefügt
- **Mines Auto-Einlagerung (`MinesAutoDepositManager`):** Erkennt nach `/mines` bzw. anhand eindeutiger Mines-Einlagerungs-Titel die richtige Truhe und verschiebt gedrosselt und kapazitätsgeprüft ausschließlich `Cobblestone`, `Deepslate` und `Tuff` (unter Beachtung von Item-Lock).
- **Kompaktes Mining-HUD (`MiningProgressWidget`):** Dezentes HUD-Widget (z. B. `Mine: 73 %`) ohne Animationen, frei platzierbar im HUD-Editor.
- **Erweiterte Unit-Test-Suite:** Zusätzliche Tests für Resource-Pack-/PUA-Scoreboards, Mining-Prozent, Basar-/AH-Transaktionen, Slayer-2-Nachrichten-Logik & Timeout sowie `MinesDepositRules`.

## [1.0.0] - 2026-12-18

### Behoben & Verbessert
- **Scoreboard-Erkennung & Coins:** Erkennt jetzt auch Minecraft 26.3 Team-Scoreboards (`TeamColor.displaySlot()`), `FixedFormat`-Scorewerte auf der rechten Seite, Unicode-Small-Caps (`ᴄᴏɪɴs`), zweizeilige Label+Wert-Darstellungen und sämtliche deutschen/englischen Zahlenformate.
- **BossBar-Trennung & Obere Statusanzeigen:** Neuer `BossBarClassifier` unterscheidet sauber zwischen echten Bossgegnern, ausgerüsteten Pets/Haustieren, Mining-/Skill-Fortschrittsbalken und Server-Statusanzeigen (`TopStatusWidget`). Irrelevante Kill-/Todeszähler wurden entfernt.
- **Inventory Value & Varianten:** `ItemVariantHelper` und `PriceCache` (`price_cache_v2.json`) trennen Items strikt nach Verzauberungen, Tranktyp, CustomModelData und Seltenheit; `LorePriceParser` unterscheidet explizite Einzelpreise von Stack-/Gesamtpreisen und ignoriert Attributzeilen (Mana/Schaden/Steuern).
- **Marktsuche entfernt:** Alle Menüpunkte, Quick-Actions und Verweise auf `/marktsuche` wurden entfernt.
- **Hotbar- & ActionBar-Analyse:** `HudMixin` erfasst alle `Hud.setOverlayMessage`-Aufrufe (inkl. `ClientboundSetActionBarTextPacket`), sodass neben Leben/Def/Mana/Skill-XP auch Coin-Belohnungen, Pet-XP und Zusatzstatus wie Fly-Timer erkannt werden.
- **Fabric Mod Menu Integration:** `VeylorModMenuIntegration` (`ModMenuApi`) registriert `VeylorConfigScreen` direkt im Fabric Mod Menu.
- **Rechts-Shift & Vollständig Interaktives GUI:** Zuverlässiges Öffnen per `Rechts-Shift` (inkl. Flanken-Erkennung und Screen-Handler ohne Konflikt mit Textfeldern), verzögerte Command-Screen-Öffnung nach Chat-Close (`/vs`), responsives `VeylorConfigScreen`-Layout mit klickbaren Dashboard-Karten, `✕`-Button, Sound-Feedback, ziehbarem Scrollbalken und funktionierendem Suchfeld-Fokus.

### Hinzugefügt
- Vollständige Minecraft 26.3 Fabric-Modifikation (`veylorsky`) mit modularer Architektur.
- Veylor.NET- & SkyBlock-Servererkennung (`veylor.net`, Scoreboard, Tablist, Chat/Title).
- Live-Parser für Scoreboard, ActionBar, BossBar, Tablist, Chat (`/itemwert`, Transaktionen, Level-Ups) und geöffnete Menüs (`/bazaar`, `/ah`, `/market`, `/skills`).
- Persistenter `PriceCache` und `ProfitTracker` ohne erfundene Fake-Daten.
- `DungeonTracker` mit automatischem/manuellem Run-Timer, Boss-HP-Tracking und `dungeon_history.json`.
- `SkillTracker` mit XP/h-Berechnung sowie `SlayerAndQuestTracker`.
- Erweiterte Tooltips (`ItemTooltipCallback`), Inventar-Suchleiste mit Slot-Highlighting, Container-Wertanzeige und Item-Schutz (`MultiPlayerGameModeMixin`).
- Modernes Glassmorphism-GUI (`VeylorConfigScreen`), interaktiver Drag-&-Drop `HudEditorScreen` und `QuickMenuScreen`.
- Client-Commands (`/veylor`, `/vs`, `/veylorsky`) und anpassbare Keybindings.
- JUnit 5 Test-Suite (14 Tests) für Parser, BossBar-Klassifizierung, Server-Erkennung, Preis-Cache, Konfiguration und Tracker.
