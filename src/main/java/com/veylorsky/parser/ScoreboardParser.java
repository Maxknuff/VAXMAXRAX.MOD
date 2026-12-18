package com.veylorsky.parser;

import com.veylorsky.util.GermanNumberParser;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.OptionalDouble;
import java.util.regex.Pattern;

/**
 * Extrahiert verifizierbare Live-Werte (Coins/Geld, Bank, Insel-Level, Zone, Rang, Spielerzahl)
 * aus dem Minecraft-Sidebar-Scoreboard — inkl. Small-Caps-Unicode, mehrzeiliger Werte,
 * PUA-Icon-Präfixe aus Resource-Packs und moderner 1.20.3+/26.3 Score-Formate ({@code FixedFormat}).
 */
public final class ScoreboardParser {
	private static final Pattern DATE_OR_TIME_PATTERN = Pattern.compile("(?:\\b\\d{1,2}\\.\\d{1,2}\\.\\d{2,4}\\b|\\b\\d{1,2}:\\d{2}(?::\\d{2})?\\b)");

	public record ParsedScoreboard(
		String title,
		Double coins,
		Double bankCoins,
		Double islandLevel,
		Double islandValue,
		String location,
		String rank,
		Integer onlinePlayers,
		String rawTimeOrDate,
		List<String> cleanLines,
		String coinMatchReason,
		String bankMatchReason
	) {
		public ParsedScoreboard(
			String title,
			Double coins,
			Double bankCoins,
			Double islandLevel,
			String location,
			String rank,
			Integer onlinePlayers,
			String rawTimeOrDate,
			List<String> cleanLines
		) {
			this(title, coins, bankCoins, islandLevel, null, location, rank, onlinePlayers, rawTimeOrDate, cleanLines, "", "");
		}

		public ParsedScoreboard(
			String title,
			Double coins,
			Double bankCoins,
			Double islandLevel,
			String location,
			String rank,
			Integer onlinePlayers,
			String rawTimeOrDate,
			List<String> cleanLines,
			String coinMatchReason,
			String bankMatchReason
		) {
			this(title, coins, bankCoins, islandLevel, null, location, rank, onlinePlayers, rawTimeOrDate, cleanLines, coinMatchReason, bankMatchReason);
		}

		public static final ParsedScoreboard EMPTY = new ParsedScoreboard("", null, null, null, null, "", "", null, "", List.of(), "", "");
	}

	private ScoreboardParser() {
	}

	public static ParsedScoreboard parse(String rawTitle, List<String> rawLines) {
		String title = GermanNumberParser.stripFormatting(rawTitle);
		if (rawLines == null || rawLines.isEmpty()) {
			return new ParsedScoreboard(title, null, null, null, null, "", "", null, "", List.of(), "Keine Scoreboard-Zeilen vorhanden", "");
		}

		List<String> cleanLines = new ArrayList<>(rawLines.size());
		for (String raw : rawLines) {
			String c = GermanNumberParser.stripFormatting(raw);
			if (!c.isEmpty()) {
				cleanLines.add(c);
			}
		}

		Double coins = null;
		Double bankCoins = null;
		Double islandLevel = null;
		Double islandValue = null;
		String location = "";
		String rank = "";
		Integer onlinePlayers = null;
		String rawTimeOrDate = "";
		String coinMatchReason = "";
		String bankMatchReason = "";

		for (int i = 0; i < cleanLines.size(); i++) {
			String clean = cleanLines.get(i);
			String normalized = GermanNumberParser.normalizeStyledUnicode(clean);
			String lower = normalized.toLowerCase(Locale.ROOT);

			// Reine Trennlinien ignorieren
			if (lower.matches("^[\\-=─━_·•*\\s]+$")) {
				continue;
			}

			// 1. Bank / Clanbank / Tresor (vor Coins prüfen, damit "Bank Coins" nicht als Bargeld gilt)
			if (bankCoins == null && isBankLabel(lower)) {
				OptionalDouble val = extractValueSameOrNextLine(normalized, cleanLines, i);
				if (val.isPresent()) {
					bankCoins = val.getAsDouble();
					bankMatchReason = "Bank-Label in Zeile " + (i + 1) + " ('" + normalized + "') -> " + bankCoins;
					continue;
				}
			}

			// 2. Coins / Geld / Bargeld / Kontostand / Münzen / Taler
			if (coins == null && isCoinLabel(lower)) {
				OptionalDouble val = extractValueSameOrNextLine(normalized, cleanLines, i);
				if (val.isPresent()) {
					coins = val.getAsDouble();
					coinMatchReason = "Coin-Label in Zeile " + (i + 1) + " ('" + normalized + "') -> " + coins;
					continue;
				}
			}

			// 3. Insel-Wert & Insel-Level / Island Level
			if (islandValue == null && isIslandValueLabel(lower)) {
				OptionalDouble val = extractValueSameOrNextLine(normalized, cleanLines, i);
				if (val.isPresent()) {
					islandValue = val.getAsDouble();
					continue;
				}
			}
			if (islandLevel == null && isIslandLevelLabel(lower)) {
				OptionalDouble val = extractValueSameOrNextLine(normalized, cleanLines, i);
				if (val.isPresent()) {
					islandLevel = val.getAsDouble();
					continue;
				}
			}

			// 4. Ort / Zone / Gebiet / Biom / Welt
			if (location.isEmpty() && isLocationLabel(lower)) {
				String loc = extractStringSameOrNextLine(clean, normalized, cleanLines, i);
				if (!loc.isEmpty()) {
					location = loc;
					continue;
				}
			}

			// 5. Rang / Rank
			if (rank.isEmpty() && (lower.contains("rang:") || lower.contains("rank:") || lower.contains("gruppe:"))) {
				String r = extractStringSameOrNextLine(clean, normalized, cleanLines, i);
				if (!r.isEmpty()) {
					rank = r;
					continue;
				}
			}

			// 6. Online Spieler
			if (onlinePlayers == null && (lower.contains("spieler") || lower.contains("online"))) {
				OptionalDouble val = extractValueSameOrNextLine(normalized, cleanLines, i);
				if (val.isPresent()) {
					onlinePlayers = (int) Math.round(val.getAsDouble());
					continue;
				}
			}

			// 7. Datum / Uhrzeit (falls vorhanden)
			if (rawTimeOrDate.isEmpty() && (DATE_OR_TIME_PATTERN.matcher(lower).find() || lower.contains("tag "))) {
				rawTimeOrDate = clean;
			}
		}

		// Fallback A: Zeile mit explizitem Währungssymbol / Währungsnamen ohne Doppelpunkt-Label
		if (coins == null) {
			for (int i = 0; i < cleanLines.size(); i++) {
				String norm = GermanNumberParser.normalizeStyledUnicode(cleanLines.get(i));
				String lower = norm.toLowerCase(Locale.ROOT);
				if (!isBankLabel(lower) && !isExcludedNonCoinLine(lower)
					&& (lower.contains("coins") || lower.contains("€") || lower.contains("$")
					|| lower.contains("taler") || lower.contains("münzen") || lower.contains("⛁"))) {
					OptionalDouble val = GermanNumberParser.parseFirstNumber(norm);
					if (val.isPresent()) {
						coins = val.getAsDouble();
						coinMatchReason = "Währungs-Fallback in Zeile " + (i + 1) + " ('" + norm + "') -> " + coins;
						break;
					}
				}
			}
		}

		// Fallback B: Resource-Pack Icon-Glyphe (PUA U+E000..U+F8FF) + reiner Zahlenwert (z. B. "\uE104 125.450,50")
		if (coins == null) {
			for (int i = 0; i < cleanLines.size(); i++) {
				String clean = cleanLines.get(i);
				String norm = GermanNumberParser.normalizeStyledUnicode(clean);
				String lower = norm.toLowerCase(Locale.ROOT);
				if (containsPuaGlyph(clean) && !isBankLabel(lower) && !isExcludedNonCoinLine(lower)
					&& !DATE_OR_TIME_PATTERN.matcher(lower).find() && !lower.contains("%") && !lower.contains("/")) {
					String withoutPua = stripPuaGlyphs(norm).trim();
					// Nur wenn die Zeile neben dem Icon praktisch nur aus der Zahl besteht (nicht z. B. "Icon Spieler: 12")
					if (withoutPua.matches("^[+\\-]?\\d+(?:[.,]\\d+)*\\s*(?:k|tsd|m|mio|b|mrd|t)?(?:\\s*(?:coins|€|\\$))?$")) {
						OptionalDouble val = GermanNumberParser.parseFirstNumber(withoutPua);
						if (val.isPresent()) {
							coins = val.getAsDouble();
							coinMatchReason = "PUA-Icon-Zeile " + (i + 1) + " ('" + withoutPua + "') -> " + coins;
							break;
						}
					}
				}
			}
		}

		if (coins == null) {
			coinMatchReason = "Keine passende Coin-/Geld-Zeile erkannt (" + cleanLines.size() + " Zeilen geprüft)";
		}

		return new ParsedScoreboard(
			title, coins, bankCoins, islandLevel, islandValue, location, rank, onlinePlayers,
			rawTimeOrDate, List.copyOf(cleanLines), coinMatchReason, bankMatchReason
		);
	}

	private static boolean containsPuaGlyph(String text) {
		for (int i = 0; i < text.length(); ) {
			int cp = text.codePointAt(i);
			i += Character.charCount(cp);
			if ((cp >= 0xE000 && cp <= 0xF8FF) || cp >= 0xF0000) {
				return true;
			}
		}
		return false;
	}

	private static String stripPuaGlyphs(String text) {
		StringBuilder sb = new StringBuilder(text.length());
		for (int i = 0; i < text.length(); ) {
			int cp = text.codePointAt(i);
			i += Character.charCount(cp);
			if (!((cp >= 0xE000 && cp <= 0xF8FF) || cp >= 0xF0000)) {
				sb.appendCodePoint(cp);
			}
		}
		return sb.toString();
	}

	private static boolean isExcludedNonCoinLine(String lower) {
		return lower.contains("online") || lower.contains("spieler") || lower.contains("ping")
			|| lower.contains("fps") || lower.contains("level") || lower.contains("lvl")
			|| lower.contains("rang") || lower.contains("rank") || lower.contains("datum")
			|| lower.contains("uhr") || lower.contains("zeit") || lower.contains("insel")
			|| lower.contains("veylor.net");
	}

	private static boolean isCoinLabel(String lower) {
		return lower.contains("coins") || lower.contains("guthaben") || lower.contains("geld")
			|| lower.contains("bargeld") || lower.contains("kontostand") || lower.contains("konto")
			|| lower.contains("vermögen") || lower.contains("vermoegen")
			|| lower.contains("münzen") || lower.contains("muenzen") || lower.contains("taler")
			|| lower.contains("purse") || lower.contains("balance") || lower.contains("money")
			|| lower.contains("⛁") || lower.contains("€");
	}

	private static boolean isBankLabel(String lower) {
		return lower.contains("bank") || lower.contains("tresor") || lower.contains("clanbank") || lower.contains("clan-bank");
	}

	private static boolean isIslandValueLabel(String lower) {
		return lower.contains("inselwert") || lower.contains("insel-wert")
			|| lower.contains("insel wert") || lower.contains("island value")
			|| lower.contains("island worth") || lower.contains("is-wert");
	}

	private static boolean isIslandLevelLabel(String lower) {
		return lower.contains("insel-level") || lower.contains("insel level")
			|| lower.contains("is-level") || lower.contains("is level")
			|| lower.contains("island level") || lower.contains("insel lv")
			|| lower.contains("insel-lvl") || lower.contains("insellvl");
	}

	private static boolean isLocationLabel(String lower) {
		return lower.contains("ort:") || lower.contains("zone:") || lower.contains("gebiet:")
			|| lower.contains("welt:") || lower.contains("biom:") || lower.contains("standort:")
			|| lower.contains("insel:") || lower.startsWith("⏣") || lower.startsWith("📍");
	}

	private static boolean looksLikeAnotherLabel(String lower) {
		return isCoinLabel(lower) || isBankLabel(lower) || isIslandLevelLabel(lower) || isLocationLabel(lower)
			|| lower.contains("rang:") || lower.contains("rank:") || lower.contains("online");
	}

	private static OptionalDouble extractValueSameOrNextLine(String normalizedLine, List<String> cleanLines, int index) {
		int colonIdx = normalizedLine.indexOf(':');
		if (colonIdx >= 0 && colonIdx + 1 < normalizedLine.length()) {
			OptionalDouble afterColon = GermanNumberParser.parseFirstNumber(normalizedLine.substring(colonIdx + 1));
			if (afterColon.isPresent()) {
				return afterColon;
			}
		}
		OptionalDouble inline = GermanNumberParser.parseFirstNumber(normalizedLine);
		if (inline.isPresent()) {
			return inline;
		}
		// Zweizeilige Scoreboard-Darstellung (Label in Zeile i, Wert in Zeile i+1)
		if (index + 1 < cleanLines.size()) {
			String nextNorm = GermanNumberParser.normalizeStyledUnicode(cleanLines.get(index + 1));
			String nextLower = nextNorm.toLowerCase(Locale.ROOT);
			if (!looksLikeAnotherLabel(nextLower) || nextLower.contains("coins") || nextLower.contains("€") || nextLower.contains("⛁")) {
				return GermanNumberParser.parseFirstNumber(nextNorm);
			}
		}
		return OptionalDouble.empty();
	}

	private static String extractStringSameOrNextLine(String clean, String normalized, List<String> cleanLines, int index) {
		int colonIdx = clean.indexOf(':');
		if (colonIdx >= 0 && colonIdx + 1 < clean.length()) {
			String after = clean.substring(colonIdx + 1).trim();
			if (!after.isEmpty()) {
				return after;
			}
		}
		String stripped = clean.replace("⏣", "").replace("📍", "").trim();
		if (!stripped.isEmpty() && !normalized.trim().endsWith(":")) {
			return stripped;
		}
		if (index + 1 < cleanLines.size()) {
			String nextClean = cleanLines.get(index + 1);
			String nextLower = GermanNumberParser.normalizeStyledUnicode(nextClean).toLowerCase(Locale.ROOT);
			if (!looksLikeAnotherLabel(nextLower)) {
				return nextClean.replace("⏣", "").replace("📍", "").trim();
			}
		}
		return "";
	}
}
