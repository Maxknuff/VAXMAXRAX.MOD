package com.veylorsky.util;

import java.util.Map;
import java.util.OptionalDouble;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Hilfsklasse zum Parsen deutscher und englischer Zahlenformate aus Chat, Scoreboards und Item-Lores
 * (z. B. {@code 1.250,50}, {@code 12,500.75}, {@code 1.5M}, {@code 250k}, {@code 1,2 Mio}).
 * Unterstützt außerdem die Normalisierung von Minecraft-Farbcodes und Unicode-Small-Caps.
 */
public final class GermanNumberParser {
	private static final Pattern FORMATTING_CODE = Pattern.compile("§[0-9a-fA-Fk-oK-OrRxX]");
	private static final Pattern INVISIBLE_CHARS = Pattern.compile("[\\u200B-\\u200D\\uFEFF]");
	private static final Pattern NUMBER_TOKEN = Pattern.compile(
		"([+-]?\\d+(?:[.,]\\d+)*)\\s*(k|tsd|m|mio|b|mrd|t)?\\b",
		Pattern.CASE_INSENSITIVE
	);

	private static final Map<Character, Character> SMALL_CAPS_MAP = Map.ofEntries(
		Map.entry('ᴀ', 'a'), Map.entry('ʙ', 'b'), Map.entry('ᴄ', 'c'), Map.entry('ᴅ', 'd'),
		Map.entry('ᴇ', 'e'), Map.entry('ꜰ', 'f'), Map.entry('ɢ', 'g'), Map.entry('ʜ', 'h'),
		Map.entry('ɪ', 'i'), Map.entry('ᴊ', 'j'), Map.entry('ᴋ', 'k'), Map.entry('ʟ', 'l'),
		Map.entry('ᴍ', 'm'), Map.entry('ɴ', 'n'), Map.entry('ᴏ', 'o'), Map.entry('ᴘ', 'p'),
		Map.entry('ǫ', 'q'), Map.entry('ʀ', 'r'), Map.entry('ꜱ', 's'), Map.entry('ᴛ', 't'),
		Map.entry('ᴜ', 'u'), Map.entry('ᴠ', 'v'), Map.entry('ᴡ', 'w'), Map.entry('ʏ', 'y'),
		Map.entry('ᴢ', 'z')
	);

	private GermanNumberParser() {
	}

	/**
	 * Entfernt Minecraft-Farbcodes (§-Sequenzen) und unsichtbare Steuerzeichen.
	 */
	public static String stripFormatting(String input) {
		if (input == null || input.isEmpty()) {
			return "";
		}
		String noCodes = FORMATTING_CODE.matcher(input).replaceAll("");
		return INVISIBLE_CHARS.matcher(noCodes).replaceAll("").trim();
	}

	/**
	 * Normalisiert Unicode-Small-Caps, Vollbreite-Ziffern/Buchstaben und mathematische Fettschrift
	 * für zuverlässiges Keyword- und Zahlen-Matching.
	 */
	public static String normalizeStyledUnicode(String input) {
		String clean = stripFormatting(input);
		if (clean.isEmpty()) {
			return "";
		}
		StringBuilder sb = new StringBuilder(clean.length());
		for (int i = 0; i < clean.length(); ) {
			int cp = clean.codePointAt(i);
			i += Character.charCount(cp);

			if (cp >= 0xFF01 && cp <= 0xFF5E) {
				// Fullwidth ASCII variants
				sb.append((char) (cp - 0xFEE0));
			} else if (cp >= 0x1D400 && cp <= 0x1D7FF) {
				char mapped = mapMathAlphanumeric(cp);
				if (mapped != 0) {
					sb.append(mapped);
				}
			} else if (cp <= 0xFFFF) {
				char ch = (char) cp;
				Character small = SMALL_CAPS_MAP.get(ch);
				sb.append(small != null ? small.charValue() : ch);
			} else {
				sb.appendCodePoint(cp);
			}
		}
		return sb.toString();
	}

	private static char mapMathAlphanumeric(int cp) {
		// Mathematical Bold / Italic / Sans-Serif A-Z / a-z / 0-9
		int[][] upperRanges = {
			{0x1D400, 0x1D419}, {0x1D434, 0x1D44D}, {0x1D468, 0x1D481},
			{0x1D5A0, 0x1D5B9}, {0x1D5D4, 0x1D5ED}, {0x1D608, 0x1D621}, {0x1D63C, 0x1D655}
		};
		for (int[] r : upperRanges) {
			if (cp >= r[0] && cp <= r[1]) {
				return (char) ('A' + (cp - r[0]));
			}
		}
		int[][] lowerRanges = {
			{0x1D41A, 0x1D433}, {0x1D44E, 0x1D467}, {0x1D482, 0x1D49B},
			{0x1D5BA, 0x1D5D3}, {0x1D5EE, 0x1D607}, {0x1D622, 0x1D63B}, {0x1D656, 0x1D66F}
		};
		for (int[] r : lowerRanges) {
			if (cp >= r[0] && cp <= r[1]) {
				return (char) ('a' + (cp - r[0]));
			}
		}
		int[][] digitRanges = {
			{0x1D7CE, 0x1D7D7}, {0x1D7E2, 0x1D7EB}, {0x1D7EC, 0x1D7F5}, {0x1D7F6, 0x1D7FF}
		};
		for (int[] r : digitRanges) {
			if (cp >= r[0] && cp <= r[1]) {
				return (char) ('0' + (cp - r[0]));
			}
		}
		return 0;
	}

	/**
	 * Extrahiert die erste gültige Zahl (inkl. optionaler K/M/B/T/Mio/Mrd-Suffixe) aus einem Text.
	 */
	public static OptionalDouble parseFirstNumber(String rawText) {
		if (rawText == null || rawText.isBlank()) {
			return OptionalDouble.empty();
		}
		String clean = normalizeStyledUnicode(rawText);
		Matcher matcher = NUMBER_TOKEN.matcher(clean);
		while (matcher.find()) {
			String numPart = matcher.group(1);
			String suffix = matcher.group(2);
			OptionalDouble parsed = parseNormalizedNumber(numPart, suffix);
			if (parsed.isPresent()) {
				return parsed;
			}
		}
		return OptionalDouble.empty();
	}

	/**
	 * Parst einen reinen Zahlenstring mit optionalem Größensuffix.
	 */
	public static OptionalDouble parseNormalizedNumber(String numberPart, String suffix) {
		if (numberPart == null || numberPart.isBlank()) {
			return OptionalDouble.empty();
		}
		String s = normalizeStyledUnicode(numberPart).trim();
		boolean negative = s.startsWith("-");
		if (s.startsWith("-") || s.startsWith("+")) {
			s = s.substring(1);
		}
		if (s.isEmpty()) {
			return OptionalDouble.empty();
		}

		String normalized = normalizeSeparators(s);
		try {
			double value = Double.parseDouble(normalized);
			if (negative) {
				value = -value;
			}
			double multiplier = resolveMultiplier(suffix);
			return OptionalDouble.of(value * multiplier);
		} catch (NumberFormatException ignored) {
			return OptionalDouble.empty();
		}
	}

	private static String normalizeSeparators(String s) {
		int lastDot = s.lastIndexOf('.');
		int lastComma = s.lastIndexOf(',');

		if (lastDot >= 0 && lastComma >= 0) {
			if (lastComma > lastDot) {
				return s.replace(".", "").replace(',', '.');
			} else {
				return s.replace(",", "");
			}
		}

		if (lastComma >= 0) {
			int commaCount = countChar(s, ',');
			int decimals = s.length() - lastComma - 1;
			if (commaCount > 1 || decimals == 3) {
				return s.replace(",", "");
			}
			return s.replace(',', '.');
		}

		if (lastDot >= 0) {
			int dotCount = countChar(s, '.');
			int decimals = s.length() - lastDot - 1;
			if (dotCount > 1 || decimals == 3) {
				return s.replace(".", "");
			}
			return s;
		}

		return s;
	}

	private static int countChar(String s, char target) {
		int count = 0;
		for (int i = 0; i < s.length(); i++) {
			if (s.charAt(i) == target) {
				count++;
			}
		}
		return count;
	}

	private static double resolveMultiplier(String suffix) {
		if (suffix == null || suffix.isBlank()) {
			return 1.0;
		}
		return switch (suffix.toLowerCase()) {
			case "k", "tsd" -> 1_000.0;
			case "m", "mio" -> 1_000_000.0;
			case "b", "mrd" -> 1_000_000_000.0;
			case "t" -> 1_000_000_000_000.0;
			default -> 1.0;
		};
	}
}
