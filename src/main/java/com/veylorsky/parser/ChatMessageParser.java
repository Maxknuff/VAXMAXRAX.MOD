package com.veylorsky.parser;

import com.veylorsky.util.GermanNumberParser;

import java.util.OptionalDouble;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parst Chat-Ereignisse von Veylor (Coins-Transaktionen, /itemwert, Skill-Level-Ups, Dungeon/Boss-Events).
 */
public final class ChatMessageParser {
	public enum EventType {
		NONE,
		COIN_INCOME,
		COIN_EXPENSE,
		ITEMWERT_RESULT,
		SKILL_LEVEL_UP,
		DUNGEON_START,
		DUNGEON_END,
		BOSS_SPAWN,
		BOSS_DEFEAT,
		SLAYER_UPDATE
	}

	public record ParsedChatEvent(
		EventType type,
		Double amount,
		String subject,
		String detail,
		Integer level
	) {
		public static final ParsedChatEvent NONE = new ParsedChatEvent(EventType.NONE, null, "", "", null);
	}

	// Beispiele: "Itemwert von Diamant: 125 Coins", "Durchschnittspreis für Netheritbarren (7d): 4.500 Coins"
	private static final Pattern ITEMWERT_PATTERN = Pattern.compile(
		"(?:itemwert|durchschnittspreis|marktwert)(?:\\s+(?:von|für))?\\s+(.+?)\\s*[:\\-]\\s*([\\d.,]+\\s*(?:k|tsd|m|mio|b|mrd)?)\\s*(?:coins|€|\\$)?",
		Pattern.CASE_INSENSITIVE
	);

	// Beispiele: "+1.250 Coins", "Du hast 5.000 Coins erhalten", "Verkauft für 12.500 Coins"
	private static final Pattern COIN_GAIN_PATTERN = Pattern.compile(
		"(?:\\+\\s*([\\d.,]+\\s*(?:k|tsd|m|mio|b|mrd)?)\\s*coins"
			+ "|([\\d.,]+\\s*(?:k|tsd|m|mio|b|mrd)?)\\s*coins\\s*(?:erhalten|bekommen|gutgeschrieben|verdient|gewonnen)"
			+ "|(?:erhalten|bekommen|verkauft für|gewinn(?: von)?|belohnung:?)[\\s:]*([\\d.,]+\\s*(?:k|tsd|m|mio|b|mrd)?)\\s*coins)",
		Pattern.CASE_INSENSITIVE
	);

	// Beispiele: "-500 Coins", "Du hast 1.500 Coins bezahlt", "Gekauft für 3.200 Coins"
	private static final Pattern COIN_SPEND_PATTERN = Pattern.compile(
		"(?:-\\s*([\\d.,]+\\s*(?:k|tsd|m|mio|b|mrd)?)\\s*coins"
			+ "|([\\d.,]+\\s*(?:k|tsd|m|mio|b|mrd)?)\\s*coins\\s*(?:bezahlt|ausgegeben|abgezogen|verloren)"
			+ "|(?:bezahlt|ausgegeben|gekauft für|kosten:?)[\\s:]*([\\d.,]+\\s*(?:k|tsd|m|mio|b|mrd)?)\\s*coins)",
		Pattern.CASE_INSENSITIVE
	);

	// Beispiele: "Skill Bergbau Level 42 erreicht!", "Bergbau auf Stufe 15 aufgestiegen"
	private static final Pattern SKILL_LVL_PATTERN = Pattern.compile(
		"(?:skill\\s+)?([A-Za-zÄÖÜäöüß\\-]{3,24})\\s+(?:auf\\s+)?(?:level|stufe|lvl)\\s+(\\d+)",
		Pattern.CASE_INSENSITIVE
	);

	private ChatMessageParser() {
	}

	public static ParsedChatEvent parse(String rawMessage) {
		if (rawMessage == null || rawMessage.isBlank()) {
			return ParsedChatEvent.NONE;
		}
		String clean = GermanNumberParser.stripFormatting(rawMessage);
		String lower = clean.toLowerCase();

		// 1. /itemwert Antwort erkennen
		Matcher itemwert = ITEMWERT_PATTERN.matcher(clean);
		if (itemwert.find()) {
			String itemName = itemwert.group(1).replaceAll("\\([^)]*\\)", "").trim();
			OptionalDouble price = GermanNumberParser.parseFirstNumber(itemwert.group(2));
			if (price.isPresent() && !itemName.isEmpty()) {
				return new ParsedChatEvent(EventType.ITEMWERT_RESULT, price.getAsDouble(), itemName, clean, null);
			}
		}

		// 2. Dungeon / Boss-Arena Start & Ende
		if (containsAll(lower, "dungeon", "gestartet") || containsAll(lower, "boss-arena", "gestartet")
			|| lower.contains("dungeon-run gestartet") || lower.contains("betrittst den dungeon")) {
			return new ParsedChatEvent(EventType.DUNGEON_START, null, "Dungeon", clean, null);
		}
		if (containsAll(lower, "dungeon", "abgeschlossen") || containsAll(lower, "dungeon", "beendet")
			|| lower.contains("dungeon fehlgeschlagen") || lower.contains("boss-arena beendet")) {
			return new ParsedChatEvent(EventType.DUNGEON_END, null, "Dungeon", clean, null);
		}

		// 3. Boss Spawn / Defeat
		if ((lower.contains("boss") && (lower.contains("gespawnt") || lower.contains("erschienen") || lower.contains("spawn")))) {
			return new ParsedChatEvent(EventType.BOSS_SPAWN, null, extractBossSubject(clean), clean, null);
		}
		if ((lower.contains("boss") && (lower.contains("besiegt") || lower.contains("getötet") || lower.contains("defeated")))) {
			return new ParsedChatEvent(EventType.BOSS_DEFEAT, null, extractBossSubject(clean), clean, null);
		}

		// 4. Skill Level-Up
		if (lower.contains("aufgestiegen") || lower.contains("level up") || lower.contains("neue stufe") || lower.contains("level erreicht")) {
			Matcher skillMatcher = SKILL_LVL_PATTERN.matcher(clean);
			if (skillMatcher.find()) {
				int lvl = Integer.parseInt(skillMatcher.group(2));
				return new ParsedChatEvent(EventType.SKILL_LEVEL_UP, null, skillMatcher.group(1).trim(), clean, lvl);
			}
		}

		// 5. Coin-Transaktionen (Einnahmen & Ausgaben)
		Matcher spendMatcher = COIN_SPEND_PATTERN.matcher(clean);
		if (spendMatcher.find()) {
			String token = firstNonNullGroup(spendMatcher);
			OptionalDouble amt = GermanNumberParser.parseFirstNumber(token);
			if (amt.isPresent() && amt.getAsDouble() > 0) {
				return new ParsedChatEvent(EventType.COIN_EXPENSE, amt.getAsDouble(), "Ausgabe", clean, null);
			}
		}

		Matcher gainMatcher = COIN_GAIN_PATTERN.matcher(clean);
		if (gainMatcher.find()) {
			String token = firstNonNullGroup(gainMatcher);
			OptionalDouble amt = GermanNumberParser.parseFirstNumber(token);
			if (amt.isPresent() && amt.getAsDouble() > 0) {
				return new ParsedChatEvent(EventType.COIN_INCOME, amt.getAsDouble(), "Einnahme", clean, null);
			}
		}

		// 6. Slayer / Jagdauftrag
		if (lower.contains("slayer") || lower.contains("kopfgeld") || lower.contains("jagdauftrag")) {
			return new ParsedChatEvent(EventType.SLAYER_UPDATE, null, "Auftrag", clean, null);
		}

		return ParsedChatEvent.NONE;
	}

	private static String firstNonNullGroup(Matcher matcher) {
		for (int i = 1; i <= matcher.groupCount(); i++) {
			if (matcher.group(i) != null) {
				return matcher.group(i);
			}
		}
		return null;
	}

	private static boolean containsAll(String text, String a, String b) {
		return text.contains(a) && text.contains(b);
	}

	private static String extractBossSubject(String clean) {
		int colon = clean.indexOf(':');
		if (colon > 0 && colon + 1 < clean.length()) {
			return clean.substring(colon + 1).trim();
		}
		return clean;
	}
}
