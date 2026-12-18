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
