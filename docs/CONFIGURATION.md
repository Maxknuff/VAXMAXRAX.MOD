# Konfigurations-Referenz

Alle Einstellungen werden automatisch im Verzeichnis `.minecraft/config/veylorsky/` gespeichert:

| Datei | Zweck |
| :--- | :--- |
| `config.json` | Hauptkonfiguration (Features, Filter, HUD-Positionen, gesperrte Items) |
| `price_cache.json` | Lokal erfasste Basar-, AH- und `/itemwert`-Preise |
| `dungeon_history.json` | Aufgezeichnete Dungeon- & Boss-Arena-Runs |
| `miner_progress.json` | Gespeicherter Miner-Makro-Fortschritt (Ebene, Bereiche, Kompatibilitätsdaten) |
| `backups/*.json` | Manuell erstellte Konfigurations-Backups |

## Wichtige Optionen

### Server-Erkennung (`Allgemein & Server`)
- **Nur auf Veylor SkyBlock aktiv (`onlyOnVeylorSkyblock`)**: Standardmäßig `true`. Serverabhängige Overlays, Scraper und Tooltips laufen nur auf Veylor SkyBlock.
- **Auch in Veylor Survival / Lobby aktiv (`allowAllVeylorSubmodes`)**: Optional aktivierbar, wenn Basar/AH/Chat-Tools auf dem gesamten Veylor.NET-Netzwerk genutzt werden sollen.
- **Scoreboard-Diagnose-Modus (`scoreboardDebugEnabled`)**: Protokolliert Scoreboard-Updates gedrosselt ins Log und blendet in *Allgemein & Server* eine Live-Diagnose-Karte ein (`/vs debug scoreboard`).

### Wirtschaft, Farming, Insel & Pets
- **Aktive Farming-Rate (`farmingRateEnabled`)**: Standardmäßig `true`. Berechnet `Coins/h` nur nach bestätigter Aktivität in SkyBlock aus realen Market-Verkaufspreisen (`marketSellPrice`) und pausiert bei Inaktivität (~2,5 Min.).
- **Farming-Rate Aktivierungsschwelle (`farmingActivationThresholdCoins`)**: Standardmäßig `100.000` Coins (in `10k`-Schritten anpassbar). Vor Erreichen dieses nachweisbaren Farm-Wertes bleibt die Rate inaktiv.
- **Aktuelles Pet erkennen (`petTrackerEnabled`)**: Standardmäßig `true`. Erkennt dein eigenes aktives Pet (Typ, Name, Level, Seltenheit) aus Entities, `/pets` und Chat (`Aktuelles Pet: <Name> – Level <Lv>`).
- **Enderdrache nach `/home` ausrüsten (`autoEquipEnderdragonOnHome`)**: Standardmäßig `true`. Führt nach abgeschlossenem `/home`-Teleport einmalig `/pet equip Enderdrache` aus.
- **Insel Ziel-Level (`islandTargetLevel`)**: `0` bedeutet automatisch nächstes Level (`aktuell + 1`); Werte `1..500` legen ein festes Wunsch-Ziellevel für den Island-Level-Rechner fest.

### Steuerung, Maus-Sperre & Mines-Trash
- **Maus-Sperre (`mouseLockFeatureEnabled`)**: Standardmäßig `true`. Aktiviert die belegbare Maus-Sperre (Release durch `ESC`, Menü-Öffnung oder erneuten Hotkey).
- **Mines-Trash Automatik (`minesAutoTrashEnabled`)**: Standardmäßig `true`. Verschiebt in erkannten serverseitigen Trash-/Mülleimer-Menüs automatisch ausschließlich `Cobblestone`, `Deepslate` und `Tuff`.

### Automatisches Miner-Makro (`Miner Macro`)
- **Feste Startposition (`minerStartX`, `minerStartY`, `minerStartZ`, `minerMiningY`, `minerOrientation`)**: Standard **`1537,5 / Fuß-Y=85 / 1,5`**, Abbauhöhe **`Y=84`**, Richtung **`SOUTH (+Z)`**. Wird niemals automatisch durch die Spielerposition überschrieben.
- **Feldgröße (`minerFieldWidth` / `minerFieldLength` / `minerCellSize`)**: Fest `45 × 45` (`X: 1536..1580`, `Z: 0..44`, inklusive) in `3×3`-Bereichen (`225` feste Mittelpunkt-Wegpunkte pro Ebene im 3-Block-Abstand).
- **Ebenenwechsel & Sicherheit (`minerLayerDropBlocks`, `minerAutoDescend`, `minerMaxLayers`, `minerAutoPauseOnProblem`)**: Standard **`3`** (`84→81→78→75→72`, Fuß `85→82→79→76→73`, X/Z unverändert), sichere Boden-/Höhenprüfung, Max. 10 Ebenen (`0 = ∞`), Stillstand-Timeout (`120` Ticks) und Not-Aus-Hotkey.

## Economy & Profit — Verifikationsablauf auf Veylor

Die Mod verwendet niemals geschätzte oder kopierte Marktpreise. Um Economy, Profit und Inventory Value mit echten Veylor-Daten zu prüfen:
1. **Basar / Market / AH öffnen** (`/bazaar`, `/market`, `/ah`): Der passive `ContainerScreenScraper` liest erkannte Stück- und Orderpreise direkt aus den Item-Lores in `price_cache_v2.json` ein.
2. **`/itemwert` ausführen**: Durchschnittspreis-Antworten vom Server werden im Tab *Wirtschaft & Basar* sowie in Tooltips übernommen.
3. **Einnahmen & Ausgaben**: Kauf-, Verkaufs- und Job-Nachrichten des Systems aktualisieren `ProfitTracker` (Netto-Profit und `Coins/h`); normaler Spieler-Chat wird dabei strikt ignoriert.

### HUD-Layout (`HUD & Design`)
Jedes Widget speichert:
- `enabled`: Sichtbarkeit (`true` / `false`)
- `xPercent`, `yPercent`: Relative Bildschirmposition (`0.0` bis `0.95`)
- `scale`: Skalierungsfaktor (`0.5` bis `2.0`)

### Backup & Wiederherstellung
Im Tab **Backup & Reset** können jederzeit:
1. Zeitgestempelte Sicherungen unter `config/veylorsky/backups/` erstellt werden.
2. Die neueste Sicherung per Klick wiederhergestellt werden.
3. Konfigurationen als JSON in die Zwischenablage kopiert oder daraus importiert werden.
