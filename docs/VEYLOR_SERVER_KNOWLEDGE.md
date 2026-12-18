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
- **[Bestätigt]** `/mines` — Öffnet/nutzt den Mines-Bereich inkl. Einlagerungstruhe für `Cobblestone`, `Deepslate` und `Tuff` sowie Coin-Belohnungen beim Mining/Verkauf.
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
- **[Vermutung / Offen]** Exakte HTML-/Lore-Feldbezeichnungen einzelner `/market`-Items (z. B. `Verkaufspreis:` vs. `Rechtsklick zum Verkaufen:` vs. `Erlös:`) werden über `LorePriceParser` flexibel abgedeckt und sollten bei neuen Item-Typen mit `/vs` Cache-Browser verifiziert werden.

---

## 5. Mines-Mechanik

- **[Bestätigt]** `/mines` ermöglicht das automatische Einlagern von **Cobblestone**, **Deepslate** und **Tuff** in die Mines-Truhe; `MinesAutoDepositManager` + Coin-Erkennung funktionieren zuverlässig und müssen beim Session-/Farming-Tracking kompatibel bleiben (Einlagerungen in Truhen dürfen nicht als Item-Verlust/Farmfehler stören).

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

- **[Bestätigt]** Aktive Pets fliegen auf Veylor normalerweise hinter dem Spieler her (Beispiel: `Skelett` auf `Level 9`).
- **[Beobachtet / Teilweise verifiziert]** Pet-Informationen können über sichtbare Begleiter-Entities/Hologramme (`ArmorStand`, `Display.TextDisplay`, `OwnableEntity`), `/pets`-Menüs, BossBars (`BossBarClassifier.BarKind.PET`) und Chat-Meldungen (`beschworen` / `ausgerüstet`) erfasst werden.
- **[Bestätigt]** Normale Mobs (mit HP-Balken) und Pets fremder Spieler dürfen nicht fälschlich als eigenes Pet angezeigt werden; bei Unsicherheit wird kein Pet gemeldet.

---

## 8. Session- & XP-System

- **[Bestätigt]** `XP/h` muss auf exakt gemessenen vergangenen Sekunden basieren:
  `XP pro Stunde = erhaltene XP / tatsächlich vergangene Sekunden × 3600` (keine künstlichen Fix-Zeitkonstanten).
- **[Bestätigt]** Inaktivitäts-Timeout für Sessions: **5 Minuten (`300 s`)** ohne neue XP beendet die Session automatisch; manuelles Starten und Beenden über das Mod-Menü setzen Zähler und Startzeit sauber zurück.
