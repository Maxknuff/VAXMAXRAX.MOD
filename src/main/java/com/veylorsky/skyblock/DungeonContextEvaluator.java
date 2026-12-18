package com.veylorsky.skyblock;

import com.veylorsky.util.GermanNumberParser;

import java.util.List;
import java.util.Locale;

/**
 * Prüft streng, ob auf Veylor tatsächlich ein Dungeon-Run aktiv ist,
 * und schließt allgemeine Server-Events wie „Festmahl der Zitadelle“ konsequent aus.
 */
public final class DungeonContextEvaluator {
	private static final List<String> SERVER_EVENT_EXCLUSIONS = List.of(
		"festmahl der zitadelle",
		"festmahl",
		"zitadelle",
		"festival",
		"feast",
		"turnier",
		"wettbewerb",
		"drop-party",
		"dropparty",
		"pinata",
		"piñata",
		"event:",
		"server-event",
		"global event",
		"booster",
		"vote-party",
		"voteparty"
	);

	private DungeonContextEvaluator() {
	}

	/**
	 * Erkennt allgemeine Server-Events oder globale Ankündigungen, die kein Dungeon-Run sind.
	 */
	public static boolean isNonDungeonServerEvent(String text) {
		if (text == null || text.isBlank()) {
			return false;
		}
		String lower = GermanNumberParser.normalizeStyledUnicode(text).toLowerCase(Locale.ROOT);
		for (String excluded : SERVER_EVENT_EXCLUSIONS) {
			if (lower.contains(excluded)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Prüft anhand von Scoreboard-Zone, -Titel und -Zeilen, ob sich der Spieler eindeutig in einem Dungeon befindet.
	 */
	public static boolean isScoreboardInDungeon(String title, String location, List<String> lines) {
		if (isNonDungeonServerEvent(title) || isNonDungeonServerEvent(location)) {
			return false;
		}
		if (lines != null) {
			for (String line : lines) {
				if (isNonDungeonServerEvent(line)) {
					return false;
				}
			}
		}
		String locLower = GermanNumberParser.normalizeStyledUnicode(location).toLowerCase(Locale.ROOT);
		if (locLower.contains("dungeon") || locLower.contains("katakomben") || locLower.contains("boss-arena") || locLower.contains("boss arena")) {
			return true;
		}
		String titleLower = GermanNumberParser.normalizeStyledUnicode(title).toLowerCase(Locale.ROOT);
		if ((titleLower.contains("dungeon") || titleLower.contains("katakomben")) && lines != null) {
			for (String line : lines) {
				String l = GermanNumberParser.normalizeStyledUnicode(line).toLowerCase(Locale.ROOT);
				if (l.contains("etage") || l.contains("ebene") || l.contains("zeit") || l.contains("timer")
					|| l.contains("boss") || l.contains("schlüssel") || l.contains("raum")) {
					return true;
				}
			}
		}
		return false;
	}

	/**
	 * Prüft streng, ob ein Chat-/Title-Text tatsächlich den Start oder Eintritt eines Dungeon-Runs meldet
	 * (nicht lediglich das Wort „Dungeon“ erwähnt oder ein Event bewirbt).
	 */
	public static boolean isExplicitDungeonStartMessage(String text) {
		if (text == null || text.isBlank() || isNonDungeonServerEvent(text)) {
			return false;
		}
		String lower = GermanNumberParser.normalizeStyledUnicode(text).toLowerCase(Locale.ROOT);
		return lower.contains("dungeon-run gestartet")
			|| lower.contains("dungeon gestartet")
			|| lower.contains("betrittst den dungeon")
			|| lower.contains("willkommen im dungeon")
			|| lower.contains("boss-arena gestartet")
			|| (lower.contains("etage 1") && lower.contains("dungeon"))
			|| (lower.contains("katakomben") && lower.contains("gestartet"));
	}
}
