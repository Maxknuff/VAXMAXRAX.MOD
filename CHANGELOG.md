# Changelog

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
