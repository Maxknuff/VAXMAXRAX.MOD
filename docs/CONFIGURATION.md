# Konfigurations-Referenz

Alle Einstellungen werden automatisch im Verzeichnis `.minecraft/config/veylorsky/` gespeichert:

| Datei | Zweck |
| :--- | :--- |
| `config.json` | Hauptkonfiguration (Features, Filter, HUD-Positionen, gesperrte Items) |
| `price_cache.json` | Lokal erfasste Basar-, AH- und `/itemwert`-Preise |
| `dungeon_history.json` | Aufgezeichnete Dungeon- & Boss-Arena-Runs |
| `backups/*.json` | Manuell erstellte Konfigurations-Backups |

## Wichtige Optionen

### Server-Erkennung (`Allgemein & Server`)
- **Nur auf Veylor SkyBlock aktiv (`onlyOnVeylorSkyblock`)**: Standardmäßig `true`. Serverabhängige Overlays, Scraper und Tooltips laufen nur auf Veylor SkyBlock.
- **Auch in Veylor Survival / Lobby aktiv (`allowAllVeylorSubmodes`)**: Optional aktivierbar, wenn Basar/AH/Chat-Tools auf dem gesamten Veylor.NET-Netzwerk genutzt werden sollen.
- **Scoreboard-Diagnose-Modus (`scoreboardDebugEnabled`)**: Protokolliert Scoreboard-Updates gedrosselt ins Log und blendet in *Allgemein & Server* eine Live-Diagnose-Karte ein (`/vs debug scoreboard`).

### Wirtschaft, Farming, Insel & Pets
- **Aktive Farming-Rate (`farmingRateEnabled`)**: Standardmäßig `true`. Berechnet `Coins/h` nur nach bestätigter Aktivität aus realen Market-Verkaufspreisen (`marketSellPrice`) und pausiert bei Inaktivität (~2,5 Min.).
- **Aktuelles Pet erkennen (`petTrackerEnabled`)**: Standardmäßig `true`. Erkennt dein eigenes aktives Pet aus Entities, `/pets` und Chat (`Aktuelles Pet: <Name> – Level <Lv>`).
- **Insel Ziel-Level (`islandTargetLevel`)**: `0` bedeutet automatisch nächstes Level (`aktuell + 1`); Werte `1..500` legen ein festes Wunsch-Ziellevel für den Island-Level-Rechner fest.

### Inventar & Mines (`Inventar & Tooltips`)
- **Mines Auto-Einlagerung (`minesAutoDepositEnabled`)**: Standardmäßig `true`. Lagert in erkannten Veylor-Mines-Einlagerungstruhen automatisch ausschließlich `Cobblestone`, `Deepslate` und `Tuff` ein.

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
