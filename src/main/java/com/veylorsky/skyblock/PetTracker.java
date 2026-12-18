package com.veylorsky.skyblock;

import com.veylorsky.util.GermanNumberParser;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Verwaltet das aktuell aktive, verifizierte Pet des Spielers.
 * Kombiniert nur eindeutige Signale (Chat-Beschwörung, /pets-Menü, eigene Besitzer-Entities/Hologramme).
 * Verwechselt niemals reguläre Mobs (mit HP-Balken) oder fremde Spieler-Pets.
 */
public final class PetTracker {
	public record PetInfo(
		String name,
		Integer level,
		String source,
		long lastVerifiedMs
	) {
		public String formatDisplay() {
			if (name == null || name.isBlank()) {
				return "";
			}
			if (level != null && level > 0) {
				return name + " – Level " + level;
			}
			return name;
		}
	}

	private static final Pattern LEVEL_PREFIX_PATTERN = Pattern.compile(
		"^(?:\\[\\s*(?:lv\\.?|lvl\\.?|level|stufe)\\s*(\\d{1,3})\\s*\\]|(?:lv\\.?|lvl\\.?|level|stufe)\\s*(\\d{1,3})\\b)\\s*(.+)$",
		Pattern.CASE_INSENSITIVE
	);
	private static final Pattern LEVEL_SUFFIX_PATTERN = Pattern.compile(
		"^(.+?)\\s*(?:[-–•]\\s*)?(?:\\[\\s*)?(?:lv\\.?|lvl\\.?|level|stufe)\\s*(\\d{1,3})\\s*\\]?$",
		Pattern.CASE_INSENSITIVE
	);
	private static final Pattern LEVEL_PAREN_PATTERN = Pattern.compile(
		"^(.+?)\\s*\\(\\s*(?:lv\\.?|lvl\\.?|level|stufe)\\s*(\\d{1,3})\\s*\\)$",
		Pattern.CASE_INSENSITIVE
	);
	private static final Pattern HP_BAR_PATTERN = Pattern.compile(
		"(?:❤|♥|\\d+\\s*/\\s*\\d+|\\b\\d+\\s*hp\\b)",
		Pattern.CASE_INSENSITIVE
	);

	private static final PetTracker INSTANCE = new PetTracker();

	private PetInfo activePet = null;

	public static PetTracker getInstance() {
		return INSTANCE;
	}

	public synchronized void updatePet(String name, Integer level, String source) {
		String cleanName = sanitizePetName(name);
		if (cleanName.isBlank()) {
			return;
		}
		Integer resolvedLevel = level != null && level > 0 ? level : null;
		// Falls nur Update aus gleicher/niedriger Quelle ohne Level vorliegt, vorhandenes Level für dasselbe Pet behalten
		if (resolvedLevel == null && activePet != null && activePet.name().equalsIgnoreCase(cleanName)) {
			resolvedLevel = activePet.level();
		}
		this.activePet = new PetInfo(cleanName, resolvedLevel, source == null ? "Unbekannt" : source, System.currentTimeMillis());
	}

	public synchronized void updateLevelForCurrentPet(String petNameHint, int newLevel, String source) {
		if (newLevel <= 0) {
			return;
		}
		if (petNameHint != null && !petNameHint.isBlank()) {
			updatePet(petNameHint, newLevel, source);
		} else if (activePet != null) {
			this.activePet = new PetInfo(activePet.name(), newLevel, source == null ? activePet.source() : source, System.currentTimeMillis());
		}
	}

	public synchronized void clear() {
		this.activePet = null;
	}

	public synchronized PetInfo getActivePet() {
		return activePet;
	}

	public synchronized boolean hasVerifiedPet() {
		return activePet != null && activePet.name() != null && !activePet.name().isBlank();
	}

	/**
	 * Parst einen Pet-Anzeigenamen inklusive Level aus Entity-Namen, Hologrammen oder /pets-Menüzeilen.
	 * Lehnt Kampf-Mobs mit HP-Werten konsequent ab.
	 */
	public static PetInfo parsePetText(String rawText, String playerName, String source) {
		if (rawText == null || rawText.isBlank()) {
			return null;
		}
		String clean = GermanNumberParser.stripFormatting(rawText);
		if (HP_BAR_PATTERN.matcher(clean).find()) {
			return null;
		}
		String norm = GermanNumberParser.normalizeStyledUnicode(clean);
		// Besitzer-Präfix/-Suffix entfernen (z. B. "Maxknuff's Skelett" oder "[Maxknuff] Skelett")
		if (playerName != null && !playerName.isBlank()) {
			String escaped = Pattern.quote(playerName.trim());
			norm = norm.replaceAll("(?i)\\b" + escaped + "(?:'s|s|’s)?\\s*", " ");
			norm = norm.replaceAll("(?i)\\[\\s*" + escaped + "\\s*\\]", " ");
			norm = norm.replaceAll("(?i)\\(\\s*" + escaped + "\\s*\\)", " ");
		}
		norm = norm.replaceAll("(?i)\\b(?:pet|haustier|begleiter)\\b\\s*[:\\-]?", " ").replaceAll("\\s{2,}", " ").trim();
		if (norm.isEmpty()) {
			return null;
		}

		Integer level = null;
		String name = norm;

		Matcher prefix = LEVEL_PREFIX_PATTERN.matcher(norm);
		if (prefix.matches()) {
			String lvlStr = prefix.group(1) != null ? prefix.group(1) : prefix.group(2);
			level = parseIntSafe(lvlStr);
			name = prefix.group(3).trim();
		} else {
			Matcher paren = LEVEL_PAREN_PATTERN.matcher(norm);
			if (paren.matches()) {
				name = paren.group(1).trim();
				level = parseIntSafe(paren.group(2));
			} else {
				Matcher suffix = LEVEL_SUFFIX_PATTERN.matcher(norm);
				if (suffix.matches()) {
					name = suffix.group(1).trim();
					level = parseIntSafe(suffix.group(2));
				}
			}
		}

		name = sanitizePetName(name);
		if (name.isBlank() || name.length() > 32) {
			return null;
		}
		return new PetInfo(name, level, source, System.currentTimeMillis());
	}

	private static String sanitizePetName(String name) {
		if (name == null) {
			return "";
		}
		String clean = GermanNumberParser.stripFormatting(name);
		// Führende Symbole/Sonderzeichen außer Buchstaben/Zahlen trimmen
		clean = clean.replaceAll("^[^\\p{L}\\p{N}]+", "").replaceAll("[^\\p{L}\\p{N}\\- ]+$", "").trim();
		if (clean.toLowerCase(Locale.ROOT).endsWith("-pet") || clean.toLowerCase(Locale.ROOT).endsWith(" pet")) {
			clean = clean.substring(0, clean.length() - 4).trim();
		}
		return clean;
	}

	private static Integer parseIntSafe(String raw) {
		try {
			int v = Integer.parseInt(raw.trim());
			return v > 0 && v <= 500 ? v : null;
		} catch (Exception ignored) {
			return null;
		}
	}
}
