# Changelog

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
