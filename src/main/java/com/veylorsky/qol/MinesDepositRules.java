package com.veylorsky.qol;

import java.util.Set;

/**
 * Reine Regel-Helfer für die Mines-Einlagerung (Fenstertitel & erlaubte Block-IDs),
 * damit die Logik sowohl im Client als auch in Unit-Tests unabhängig verifiziert werden kann.
 */
public final class MinesDepositRules {
	public static final Set<String> ALLOWED_MINES_BLOCK_IDS = Set.of(
		"minecraft:cobblestone",
		"minecraft:deepslate",
		"minecraft:tuff"
	);

	private MinesDepositRules() {
	}

	/**
	 * Prüft, ob eine Item-Registry-ID exakt {@code cobblestone}, {@code deepslate} oder {@code tuff} ist.
	 */
	public static boolean isAllowedDepositBlockId(String registryId) {
		return registryId != null && ALLOWED_MINES_BLOCK_IDS.contains(registryId);
	}

	/**
	 * Strenge Erkennung der Mines-Einlagerungstruhe anhand des normalisierten Fenstertitels.
	 */
	public static boolean isMinesDepositTitle(String normalizedLowerTitle, boolean recentMinesCommand) {
		if (normalizedLowerTitle == null || normalizedLowerTitle.isBlank()) {
			return false;
		}
		if (containsAny(normalizedLowerTitle,
			"basar", "bazaar", "auktion", "auction", "markt", "market", "shop", "händler",
			"ender", "rucksack", "backpack", "shulker", "amboss", "werkbank",
			"upgrade", "rang", "ranking", "top", "belohnung", "reward", "skills",
			"einstellungen", "warp", "teleport", "auswahl", "kiste", "lootbox", "crate")) {
			return false;
		}

		boolean hasMineKeyword = normalizedLowerTitle.contains("mines") || normalizedLowerTitle.contains("mine ")
			|| normalizedLowerTitle.endsWith("mine") || normalizedLowerTitle.contains("minen")
			|| normalizedLowerTitle.contains("steinbruch");
		boolean hasStorageKeyword = containsAny(normalizedLowerTitle,
			"einlagern", "einlagerung", "lager", "truhe", "chest", "depot", "speicher", "ablage", "sammler");

		if (hasMineKeyword && hasStorageKeyword) {
			return true;
		}
		return recentMinesCommand && (hasMineKeyword || hasStorageKeyword);
	}

	private static boolean containsAny(String text, String... needles) {
		for (String n : needles) {
			if (text.contains(n)) {
				return true;
			}
		}
		return false;
	}
}
