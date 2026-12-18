package com.veylorsky.skyblock;

import com.veylorsky.util.GermanNumberParser;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Verwaltet das aktuell aktive, verifizierte Pet des Spielers inklusive Typ, Name, Level,
 * Seltenheit und Ausrüststatus. Lehnt Kampf-Mobs (HP-Balken), NPCs und fremde Pets konsequent ab.
 */
public final class PetTracker {
	public record PetInfo(
		String type,
		String name,
		Integer level,
		String rarity,
		boolean equipped,
		String source,
		long lastVerifiedMs
	) {
		public PetInfo(String name, Integer level, String source, long lastVerifiedMs) {
			this(name, name, level, "", true, source, lastVerifiedMs);
		}

		public String effectiveDisplayName() {
			if (name != null && !name.isBlank()) {
				return name;
			}
			return type == null ? "" : type;
		}

		public String formatDisplay() {
			String disp = effectiveDisplayName();
			if (disp.isBlank()) {
				return "";
			}
			if (level != null && level > 0) {
				return disp + " – Level " + level;
			}
			return disp;
		}

		public String formatDetailedDisplay() {
			String base = formatDisplay();
			if (base.isBlank()) {
				return "";
			}
			if (rarity != null && !rarity.isBlank()) {
				return base + " (" + rarity + ")";
			}
			return base;
		}

		public boolean isEnderdragon() {
			String check = ((type == null ? "" : type) + " " + (name == null ? "" : name)).toLowerCase(Locale.ROOT);
			return check.contains("enderdrache") || check.contains("ender dragon") || check.contains("enderdragon");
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

	private static final List<String> KNOWN_PET_TYPES = List.of(
		"Iron Golem", "Eisengolem", "Enderdrache", "Ender Dragon", "Skelett", "Wither-Skelett",
		"Tiger", "Wolf", "Biene", "Schaf", "Kuh", "Schwein", "Ozelot", "Katze", "Fuchs",
		"Phönix", "Phoenix", "Delfin", "Oktopus", "Magma-Würfel", "Schleim", "Blaze",
		"Enderman", "Creeper", "Spinne", "Silberfisch", "Fledermaus", "Eule", "Papagei",
		"Pferd", "Schildkröte", "Axolotl", "Allay", "Rabe", "Bär", "Eisbär", "Wächter"
	);

	private static final PetTracker INSTANCE = new PetTracker();

	private PetInfo activePet = null;

	public static PetTracker getInstance() {
		return INSTANCE;
	}

	public synchronized void updatePet(String name, Integer level, String source) {
		updatePet(null, name, level, "", true, source);
	}

	public synchronized void updatePet(
		String type,
		String name,
		Integer level,
		String rarity,
		boolean equipped,
		String source
	) {
		String cleanName = sanitizePetName(name);
		String cleanType = sanitizePetName(type);
		if (cleanType.isBlank()) {
			cleanType = detectKnownType(cleanName);
		}
		if (cleanName.isBlank()) {
			cleanName = cleanType;
		}
		if (cleanName.isBlank()) {
			return;
		}

		Integer resolvedLevel = level != null && level > 0 ? level : null;
		String resolvedRarity = rarity == null ? "" : rarity.trim();
		if (activePet != null && activePet.effectiveDisplayName().equalsIgnoreCase(cleanName)) {
			if (resolvedLevel == null) {
				resolvedLevel = activePet.level();
			}
			if (resolvedRarity.isBlank()) {
				resolvedRarity = activePet.rarity();
			}
		}

		this.activePet = new PetInfo(
			cleanType.isBlank() ? cleanName : cleanType,
			cleanName,
			resolvedLevel,
			resolvedRarity,
			equipped,
			source == null ? "Unbekannt" : source,
			System.currentTimeMillis()
		);
	}

	public synchronized void updateLevelForCurrentPet(String petNameHint, int newLevel, String source) {
		if (newLevel <= 0) {
			return;
		}
		if (petNameHint != null && !petNameHint.isBlank()) {
			updatePet(null, petNameHint, newLevel, "", true, source);
		} else if (activePet != null) {
			this.activePet = new PetInfo(
				activePet.type(),
				activePet.name(),
				newLevel,
				activePet.rarity(),
				activePet.equipped(),
				source == null ? activePet.source() : source,
				System.currentTimeMillis()
			);
		}
	}

	public synchronized void clear() {
		this.activePet = null;
	}

	public synchronized PetInfo getActivePet() {
		return activePet;
	}

	public synchronized boolean hasVerifiedPet() {
		return activePet != null && activePet.equipped() && !activePet.effectiveDisplayName().isBlank();
	}

	public synchronized boolean isEnderdragonEquipped() {
		return hasVerifiedPet() && activePet.isEnderdragon();
	}

	public static PetInfo parsePetText(String rawText, String playerName, String source) {
		return parsePetText(rawText, playerName, source, null);
	}

	/**
	 * Parst einen Pet-Anzeigenamen inklusive Level, Typ und optionaler Seltenheit.
	 * Lehnt Kampf-Mobs mit HP-Werten und allgemeine Server-/NPC-Texte konsequent ab.
	 */
	public static PetInfo parsePetText(String rawText, String playerName, String source, String rarityHint) {
		if (rawText == null || rawText.isBlank()) {
			return null;
		}
		String clean = GermanNumberParser.stripFormatting(rawText);
		if (HP_BAR_PATTERN.matcher(clean).find()) {
			return null;
		}
		String norm = GermanNumberParser.normalizeStyledUnicode(clean);
		String lowerCheck = norm.toLowerCase(Locale.ROOT);
		if (lowerCheck.contains("npc") || lowerCheck.contains("händler") || lowerCheck.contains("basar")
			|| lowerCheck.contains("auktions") || lowerCheck.contains("teleporter") || lowerCheck.contains("quest")) {
			return null;
		}

		String detectedRarity = extractRarityFromText(norm);
		if (detectedRarity.isBlank() && rarityHint != null && !rarityHint.isBlank()) {
			detectedRarity = rarityHint.trim();
		}
		norm = stripRarityTokens(norm);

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
		if (name.isBlank() || name.length() > 36) {
			return null;
		}
		String type = detectKnownType(name);
		if (type.isBlank()) {
			type = name;
		}
		return new PetInfo(type, name, level, detectedRarity, true, source, System.currentTimeMillis());
	}

	public static String extractRarityFromText(String text) {
		if (text == null || text.isBlank()) {
			return "";
		}
		String lower = text.toLowerCase(Locale.ROOT);
		if (lower.contains("mythisch") || lower.contains("mythic")) return "Mythisch";
		if (lower.contains("legendär") || lower.contains("legendaer") || lower.contains("legendary")) return "Legendär";
		if (lower.contains("episch") || lower.contains("epic")) return "Episch";
		if (lower.contains("selten") || lower.contains("rare")) return "Selten";
		if (lower.contains("ungewöhnlich") || lower.contains("ungewoehnlich") || lower.contains("uncommon")) return "Ungewöhnlich";
		if (lower.contains("gewöhnlich") || lower.contains("gewoehnlich") || lower.contains("common")) return "Gewöhnlich";
		return "";
	}

	public static String rarityFromMinecraftColorRgb(Integer rgb) {
		if (rgb == null) {
			return "";
		}
		int masked = rgb & 0xFFFFFF;
		return switch (masked) {
			case 0xFFAA00 -> "Legendär";
			case 0xAA00AA -> "Episch";
			case 0x5555FF -> "Selten";
			case 0x55FF55 -> "Ungewöhnlich";
			case 0xFF55FF -> "Mythisch";
			default -> "";
		};
	}

	public static String detectKnownType(String cleanName) {
		if (cleanName == null || cleanName.isBlank()) {
			return "";
		}
		String lower = cleanName.toLowerCase(Locale.ROOT);
		for (String known : KNOWN_PET_TYPES) {
			if (lower.contains(known.toLowerCase(Locale.ROOT))) {
				return known;
			}
		}
		return "";
	}

	private static String stripRarityTokens(String text) {
		return text.replaceAll("(?i)\\[(?:mythisch|mythic|legendär|legendary|episch|epic|selten|rare|ungewöhnlich|uncommon|gewöhnlich|common)\\]", " ")
			.replaceAll("\\s{2,}", " ").trim();
	}

	private static String sanitizePetName(String name) {
		if (name == null) {
			return "";
		}
		String clean = GermanNumberParser.stripFormatting(name);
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
