# Zentrale Veylor-Wissensdatei (`docs/VEYLOR_SERVER_KNOWLEDGE.md`)

Diese Datei ist die verbindliche Wissensbasis für **Veylor Skyblock (`veylor.net`)** auf **Minecraft 26.3 (Fabric)**.
Vor jeder Weiterentwicklung wird diese Datei vollständig gelesen und um neue Erkenntnisse ergänzt. Bereits bestätigte Fakten werden nicht ohne belegbaren Grund überschrieben.

Legende:
- **[Bestätigt]**: Direkt durch den Nutzer, Server-Verhalten oder verifizierte Quell-/Testdaten belegt.
- **[Beobachtet / Teilweise verifiziert]**: Bekanntes Muster, das je nach Server-Update in Details variieren kann.
- **[Vermutung / Offen]**: Noch nicht durch Live-Mitschnitt vom Server bestätigt.

---

## 1. Server-Grunddaten & Technik

- **[Bestätigt]** Server-Domain: `veylor.net` (Submodes u. a. `Veylor SkyBlock`, `Veylor Survival`, `Veylor Lobby`, Dungeons/Boss-Bereiche).
- **[Bestätigt]** Zielversion: Minecraft **26.3**, Fabric Loader, Java **25**, Mod Menu **21.0.3**.
- **[Bestätigt]** Eingabe-API in MC 26.3: **SDL3** (`InputConstants.MOUSE_BUTTON_LEFT = 1`, `MOUSE_BUTTON_RIGHT = 3`, `KEY_RSHIFT = 229`).
- **[Bestätigt]** Veylor nutzt ein eigenes **Server-Resource-Pack** mit benutzerdefinierten Schriftarten, Unicode-Small-Caps und Private-Use-Area-(PUA-)Glyphen (`U+E000..U+F8FF`).

---

## 2. Scoreboard, HUD & Statusanzeigen

- **[Bestätigt]** Das Sidebar-Scoreboard enthält zentrale Spielerdaten, u. a. **Kontostand / Coins**, ggf. Bank/Clanbank, **Insel-Level** und aktuelle Zone/Ort.
- **[Bestätigt]** Die bestehende **Scoreboard-Coin-Erkennung** und **Mines-Coin-Erkennung** funktionieren in Verbindung mit dem Mixin-/Parser-Setup (`Hud.displayScoreboardSidebar` + `ClientPacketListenerMixin` + PUA-/Small-Caps-Normalisierung).
- **[Bestätigt]** Der obere Anzeigebereich (BossBar-Overlay) enthält nicht nur Bossgegner, sondern u. a.:
  - Ausgerüstete Pets
  - Mining-Fortschritt (z. B. Prozentwert `Mine: 73 %`)
  - Server-Statusanzeigen und globale Events
- **[Bestätigt]** Server-Events wie **„Festmahl der Zitadelle“** sind **keine Dungeons** und dürfen niemals das Dungeon-Widget aktivieren.
- **[Bestätigt]** Die Spieler-Stats (insbesondere **HP**-Erkennung links) funktionieren zuverlässig. Eine separate/redundante `Hotbar:`-Rohzeile über oder unter der Hotbar ist unerwünscht, da dort teils zusammengeklebte ungetrennte Zahlen entstanden; Zahlen müssen mit Tausendertrennzeichen (`1.250`) sauber getrennt dargestellt werden. Die ActionBar bleibt jedoch wichtige Datenquelle für HP/Def/Mana/Skill-XP.

---

## 3. Befehle & Server-Menüs

- **[Bestätigt]** `/market` — Server-Market (getrennte Kauf-/Ankaufpreise und deutlich niedrigere Spieler-Verkaufspreise; nicht alle Items sind dort verkaufbar).
- **[Bestätigt]** `/bazaar` — Spieler-Basar (Kauf- & Verkaufsaufträge).
- **[Bestätigt]** `/ah` — Auktionshaus (Spieler-Auktionen).
- **[Bestätigt]** `/itemwert` — Durchschnittlicher Itemwert aus Handelsdaten (nur für allgemeine Bewertung / Inventory Value, **nicht** als Veylor-Market-Verkaufspreis).
- **[Bestätigt]** `/mines` — Öffnet/nutzt den Mines-Bereich inkl. Coin-Belohnungen beim Mining/Verkauf. Überflüssige Mine-Blöcke (`Cobblestone`, `Deepslate`, `Tuff`) sollen automatisch in den serverseitigen **Trash / Mülleimer** (statt in die Mines-Truhe) verschoben werden.
- **[Bestätigt]** `/pet equip <Name>` — Rüstet direkt ein benanntes Pet aus (z. B. `/pet equip Enderdrache`).
- **[Bestätigt]** `/home` — Teleportiert zum Home/Insel-Punkt (danach soll optional automatisch `/pet equip Enderdrache` erfolgen, sobald der Teleport abgeschlossen ist).
- **[Bestätigt]** `/skills` — Skill-Übersichtsmenü.
- **[Bestätigt]** Insel-Befehle:
  - `/is` — Insel-Hauptmenü
  - `/is level` — Aktuellen Inselstand anzeigen
  - `/is calc` — Sofortige Neuberechnung (**5 Minuten Cooldown** — darf niemals automatisch gespammt werden!)
  - `/islevel` — Alternative zur Neuberechnung
  - `/is top` bzw. `/istop` — Insel-Rangliste
- **[Bestätigt]** `/pets` — Pet-Menü.
- **[Bestätigt]** `/guide`, `/ec` — Veylor Guide / Endertruhe.

---

## 4. Wirtschaft, Market-Verkaufspreise & Farming-Rate

- **[Bestätigt]** Im Veylor `/market` existiert eine klare Preisdifferenz:
  - **Ankaufpreis / Kaufpreis** (vom Spieler zu zahlen): deutlich höher.
  - **Verkaufspreis** (was der Spieler beim direkten Verkauf an den Market erhält): niedriger und die **einzig maßgebliche Preisbasis** für die Farming-`Coins/Stunde`-Berechnung.
- **[Bestätigt]** Für **Farming Coins/h** dürfen ausschließlich Items berücksichtigt werden, die tatsächlich im Veylor **Market** verkaufbar sind — unter Nutzung ihres realen Spieler-Verkaufspreises (`marketSellPrice`). Keine Ankaufpreise, keine Player-Trades, keine beliebigen AH-Preise.
- **[Bestätigt]** **Inventory Value** (über `ItemVariantHelper` + `PriceCache.find` + `getPreferredUnitPrice()`) funktioniert zuverlässig und darf nicht durch Farming-Änderungen beschädigt werden.
- **[Bestätigt]** Eine einzelne isolierte Coin- oder Inventaränderung darf keine dauerhafte Farming-Rate aktivieren; bleiben Coins/Items ~2–3 Minuten unverändert, pausiert die Farming-Rate.
- **[Bestätigt]** **Lobby- & Kontostand-Ausschluss:** Vorhandenes Spielergeld beim Joinen sowie Aufenthalte in der **Lobby** dürfen niemals als Farming-Einkommen oder Coins/h gezählt werden.
- **[Bestätigt]** **100.000-Coins-Schwelle:** Die Farming-Rate bleibt inaktiv/verborgen, bis mindestens **100.000 Coins** (konfigurierbar) an nachweisbarem Market-Verkaufswert durch real gefarmte, verkaufbare Items erreicht wurden. Danach fließen auch diese ersten `>= 100.000` Coins vollständig in die Berechnung über die aktive Farming-Zeit ein.
- **[Vermutung / Offen]** Exakte HTML-/Lore-Feldbezeichnungen einzelner `/market`-Items (z. B. `Verkaufspreis:` vs. `Rechtsklick zum Verkaufen:` vs. `Erlös:`) werden über `LorePriceParser` flexibel abgedeckt und sollten bei neuen Item-Typen mit `/vs` Cache-Browser verifiziert werden.

---

## 5. Mines- & Trash-Mechanik

- **[Bestätigt]** Bei `/mines` und passender Serveroberfläche sollen ausschließlich **`Cobblestone`**, **`Deepslate`** und **`Tuff`** automatisch in den **serverseitigen Trash / Mülleimer** verschoben werden (nicht mehr in die Mines-Truhe), sobald eindeutig das Trash-Menü geöffnet ist. Ist kein Trash-Menü aktiv, wird nichts fallengelassen oder gelöscht.
- **[Bestätigt]** Die bestehende Coins-Erkennung in den Mines bleibt erhalten und arbeitet mit dem Session-/Farming-System zusammen.

---

## 6. Island-Level-Mechanik & Blockwerte

- **[Bestätigt]** Jede Insel startet bei **Level 0**.
- **[Bestätigt]** Die Startblöcke der Ursprungsinsel zählen **nicht** zum Inselwert.
- **[Bestätigt]** Der Server aktualisiert den Inselwert gedrosselt im Hintergrund beim Platzieren wertvoller Blöcke und aktualisiert dadurch Scoreboard und Quest-Ziele automatisch.
- **[Bestätigt]** Formeln:
  - `Level = floor(sqrt(Inselwert / 100))`
  - `Benötigter Wert für Level L = 100 × L²`
  - Beispiele: Level 5 = `2.500` | Level 25 = `62.500` | Level 50 = `250.000` | Level 100 = `1.000.000`
  - `Fehlender Wert = max(0, (100 × Ziellevel²) - aktueller Inselwert)`
  - `Benötigte Diamantblöcke = ceil(Fehlender Wert / 600)`
- **[Bestätigt]** Bestätigte Blockwerte:

| Block | Inselwert |
|---|---:|
| Bruchstein (`Cobblestone`) | 1 |
| Stein (`Stone`) | 1 |
| Erde (`Dirt`) | 1 |
| Stämme (`Logs`) | 2 |
| Bretter (`Planks`) | 2 |
| Steinziegel (`Stone Bricks`) | 5 |
| Eisenerz (`Iron Ore`) | 25 |
| Diamanterz (`Diamond Ore`) | 100 |
| Eisenblock (`Iron Block`) | 150 |
| Goldblock (`Gold Block`) | 300 |
| Diamantblock (`Diamond Block`) | 600 |
| Smaragdblock (`Emerald Block`) | 900 |
| Spawner | 1.000 |
| Netheritblock (`Netherite Block`) | 2.000 |
| Leuchtfeuer (`Beacon`) | 5.000 |
| Drachenei (`Dragon Egg`) | 10.000 |

- **[Vermutung / Offen]** Exakte Chat-Ausgabe von `/is level` und `/is calc` (z. B. `Inselwert: X` vs. `Insel-Level: Y (Wert: X)`) wird flexibel geparst; exakte Server-Strings können bei Beobachtung ergänzt werden.

---

## 7. Pets auf Veylor

- **[Bestätigt]** Aktive Pets fliegen auf Veylor normalerweise hinter dem Spieler her (bestätigte Beispiele: **`Iron Golem` auf `Level 9`**, **`Skelett` auf `Level 9`**, **`Enderdrache`**).
- **[Bestätigt]** Bekannter Pet-Ausrüstbefehl: **`/pet equip Enderdrache`** (und allgemein `/pet equip <PetName>`).
- **[Beobachtet / Teilweise verifiziert]** Pet-Informationen (Typ, Level, Name, Seltenheit, Besitzerzuordnung) können über sichtbare Begleiter-Entities/Hologramme (`ArmorStand`, `Display.TextDisplay`, `OwnableEntity`), `/pets`-Menüs, BossBars (`BossBarClassifier.BarKind.PET`) und Chat-Meldungen (`beschworen` / `ausgerüstet`) erfasst werden.
- **[Bestätigt]** Normale Mobs (mit HP-Balken) und Pets fremder Spieler dürfen nicht fälschlich als eigenes Pet angezeigt werden; bei Unsicherheit wird kein Pet gemeldet.

---

## 8. Session-, XP- & Steuerungssystem

- **[Bestätigt]** `XP/h` muss auf exakt gemessenen vergangenen Sekunden basieren:
  `XP pro Stunde = erhaltene XP / tatsächlich vergangene Sekunden × 3600` (keine künstlichen Fix-Zeitkonstanten).
- **[Bestätigt]** Inaktivitäts-Timeout für Sessions: **5 Minuten (`300 s`)** ohne neue XP beendet die Session automatisch; manuelles Starten und Beenden über das Mod-Menü setzen Zähler und Startzeit sauber zurück.
- **[Bestätigt]** Alle Mod-Keybinds starten standardmäßig **unbelegt (`Unbound`)**, lassen sich im Mod-Menü unter **Controls / Tastaturbelegung** frei auf Tastatur- oder Maustasten (inkl. Konfliktprüfung & **Mouse Lock** mit Escape-Freigabe) konfigurieren.

---

## 9. Living Minions 3.0

- **[Bestätigt]** Befehl: `/minions` öffnet die Minion-Übersicht.
- **[Bestätigt]** 10 Minion-Typen: **Abbau**, **Farm**, **Holzfäller**, **Kampf**, **Angeln**, **Sammler**, **Slayer**, **Nether**, **End** und **Kristall**.
- **[Bestätigt]** Aktive Minion-Slots: **5** am Start, durch Insel-Upgrades auf bis zu **15** erweiterbar.
- **[Bestätigt]** Optimale Arbeitsfläche: **5×5 Blöcke**.
- **[Bestätigt]** Upgrade-Stufen: **12 Stufen** pro Minion (`I` bis `XII`).
- **[Bestätigt]** Arbeitszeit: ca. **30 Sekunden** auf Stufe `I`, ca. **12 Sekunden** auf Stufe `XII`.
- **[Bestätigt]** Offline-Produktion: bis maximal **7 Tage**.
- **[Bestätigt]** Lager: **9 bis 42 Stack-Slots**, erweiterbar durch Module.
- **[Bestätigt]** Modulplätze: **2** pro Minion (u. a. **Kompakt-Modul**, **Super-Verdichter**, **Auto-Schmelzer**, **Lagererweiterung** und weitere).
- **[Bestätigt]** Brennstoffe: verschiedene Brennstoffe mit unterschiedlichen Geschwindigkeitsboni.
- **[Bestätigt]** Abholen der Produktion gewährt **Skill-XP** und **Sammlungsfortschritt**. Volle Lager müssen sicher behandelt werden, ohne Items zu verlieren.
- **[Vermutung / Offen]** Vollständige Herstellungs-, Upgrade-, Modul- und Brennstoffpreise liegen noch nicht als vollständige Tabelle vor und werden bei Bekanntgabe hier ergänzt.
- **Mögliche spätere Mod-Ideen (noch nicht implementiert):** Minion-Dashboard, 5×5-Effizienzprüfung, Upgrade-Rechner.

---

## 10. Netzwerk-Ränge, SkyBlock-Ränge und Prestige

> **Wichtige Unterscheidung:** **Netzwerk-Rang**, **SkyBlock-Rang** und **Prestige** sind **drei völlig verschiedene Systeme** und dürfen von der Mod niemals miteinander verwechselt werden.

- **[Bestätigt]** **Netzwerk-Ränge** (aufsteigend):
  `Celestial` → `Stellaris` → `Aetheron` → `Luminar` → `Nebulox`
- **[Bestätigt]** **SkyBlock-Rangleiter:**

| SkyBlock-Rang | Insellevel | Prestige | Dublonen |
|---|---:|---:|---:|
| Himmelsgeboren | Start | – | – |
| Wolkenläufer | 25 | – | 250.000 |
| Windschmied | 50 | 1 | 2.500.000 |
| Ätherweiser | 100 | 3 | 12.000.000 |
| Sternenwächter | 200 | 5 | 50.000.000 |
| Leerenherrscher | 300 | 8 | 200.000.000 |

- **[Bestätigt]** **Prestige:**
  - Maximal **10 Prestige-Stufen**.
  - Die **Insel wird beim Prestige zurückgesetzt**.
  - **Museum, Loadouts, Skills und Quests bleiben erhalten**.
  - Dauerhafte Vorteile u. a. beim Verkaufen, Abbauen und Ernten.
  - **Enderdrachen-Pet** wird ab **Prestige 1** freigeschaltet.
  - **Loadout-Slots 7, 8 und 9** werden ab **Prestige 1, 3 und 5** freigeschaltet.
- **Mögliche spätere Mod-Ideen (noch nicht implementiert):** Rang-Fortschrittsanzeige, Prestige-Übersicht.

---

## 11. Spezieller Miner-Bereich & Integriertes Miner-System (GrubenMiner 1.3.1)

- **[Bestätigt]** **Auswahl & Vergleich der beiden Referenz-Quellcodes (`zips/` lokal, nicht im Git/Release):**
  - **`MineHilfe 2.0.0` (`de.minehilfe`, MC 26.3, Fabric API `0.161.0+`, Java 25):** Enthält **keine** Abbau-/Bewegungslogik, sondern Inventar-/Chat-Helfer für Veylor-Minen:
    - `/trash` — 6-reihiges Menü **„Mülleimer“** (`minecraft:cobbled_deepslate` und `minecraft:tuff` ab konfigurierbarer Slot-Schwelle).
    - `/sellall` — Wartet auf die exakte Systemmeldung `ᴍᴀʀᴋᴛ ❘ Bestätige innerhalb von 30s: [Jetzt verkaufen (/sellall confirm)]` und sendet einmal `/sellall confirm`.
    - `/mine geode` — 6-reihiges Menü **„Geoden-Schatzkammer“**, eindeutiger Button **„Inventar-Geoden einlagern“**.
  - **`GrubenMiner 1.3.1` / Crewminer (`de.grubenminer`, MC 26.3, Fabric API `0.161.0+`, Java 25):** Vollständige, funktionierende **3×3-Gruben-Mining-Engine** speziell für Veylors rechteckige Bedrock-Minen. **Diese Implementierung ersetzt seit `v1.1.0` das alte eigene Miner-Makro vollständig.**
  - **Lizenzhinweis:** Keines der beiden ZIP-Archive enthielt eine separate `LICENSE`-Datei oder Copyright-Header; der Ordner `zips/` ist über `.gitignore` ausgeschlossen und wird nicht veröffentlicht.
- **[Bestätigt]** **Bekannte Veylor-Mine-Daten aus den Referenz-Mods:**
  - Aufgezeichnete **Diamantmine**: 30 abbaubare Schichten von **`Y = 64` bis `Y = 93`**, geschlossener **Bedrock-Boden auf `Y = 63`**.
  - Eingangslippe auf der Bedrock-Wand: bis zu 4 **`minecraft:deepslate_bricks`** (`DEEPSLATE_BRICKS`) über intaktem Bedrock.
  - Exakte Reset-Systemmeldung: **`ᴍɪɴᴇ ❘ Du wurdest zum Eingang gebracht, damit die Mine sicher aufgefüllt werden kann.`**
  - Früher gemeldete Feldmaße des 45×45-Miner-Felds: `X: 1536–1580`, `Z: 0–44` (wird von GrubenMiner **automatisch** über die geschlossenen Bedrock-Wände erkannt, `3×3` bis `96×96`).
- **[Bestätigt]** **Funktionsweise der integrierten GrubenMiner-Engine (`com.veylorsky.miner.*` & `com.veylorsky.client.miner.MinerMacroController`):**
  - `Pit.java`: Automatische Bedrock-Wand-/-Bodenerkennung (oder manuelle Tiefe `1..128`, geklemmt an durchgehenden Bedrock-Boden), 3×3-Querschnitts-Bewertung senkrecht zur Trefferfläche (`footprint()`), Sichtlinien-Prüfung (`clearRay()`), 3-Block breite Schlangenlinien-Bahnen mit sauberen Wenden an der Wand, kombiniertes Laufen+Abbauen auf geraden Bahnen (`canAdvance()`), BFS-Bodenwegesuche (`route()`) und sicherer vertikaler Schacht-Abstieg in bis zu 3 Schritten.
  - `Aim.java`: Weiche Smoothstep-Blickkurve mit kurzem Bogen über mehrere Ticks (`yRotO`/`xRotO`-Interpolation in `END_CLIENT_TICK`).
  - `MiningInput.java` + `MinecraftMixin` + `MouseHandlerMixin`: Reiner Client-Zustand ohne OS-Inputs; ermöglicht Hintergrundbetrieb (`Alt+Tab` ohne dauerhafte Änderung an `pauseOnLostFocus`) und optional freigegebenen Mauszeiger (`miner_cursor` / `/vs miner cursor`).
  - `ResetRoute.java`: Erkennt die exakte Reset-Systemmeldung (nur System-Chat, niemals Spieler-Chat!), bestätigt die neu gefüllte Erzfläche zweimal, läuft per BFS sicher vom Eingang zurück (inkl. Stufen/Slabs, ohne Abbau unterwegs) und startet die Bahnen neu.
  - **Sicherheit:** Spitzhacken-Pflicht in der Haupthand, Stopp bei Haltbarkeit `<= 10`, trockenem Boden/`onGround`/nicht-fliegend/nicht-Wasser/Lava, Chunk-Loaded-Prüfung, Pause bei Menüs, Stopp bei Tod/Disconnect/Blockade/Kamerawechsel.
  - **Anpassungen für Fabric 26.3 / VeylorSky:** Integration in bestehende `MouseHandlerMixin` (keine doppelte Mixin-Klasse!), neues `MinecraftMixin` registriert in `veylorsky.client.mixins.json`, `START_CLIENT_TICK` + `END_CLIENT_TICK` getrennt in `VeylorSkyClient`, alle 3 Keybinds (`miner_toggle`, `miner_emergency_stop`, `miner_cursor`) starten standardmäßig **unbelegt**, Steuerung über `/vs miner start [tiefe] | stop | status | cursor` und Kategorie **Miner Macro** im GUI.
- **[Beobachtet / Teilweise verifiziert]** Alle 15 Simulations-Szenarien aus `PitTest` wurden nach JUnit 5 portiert (`GrubenMinerPitTest`) und automatisiert bestanden; ein Live-Test auf `veylor.net` steht in dieser Entwicklungsumgebung noch aus.
