package com.veylorsky.qol;

import java.util.Set;
import java.util.regex.Pattern;

/**
 * Reine Regel-Helfer für die serverseitige Trash-Automatisierung in den Mines
 * (erlaubte Item-IDs und strenge Trash-/Mülleimer-Menüerkennung).
 */
public final class MinesDepositRules {
	public static final Set<String> ALLOWED_MINES_BLOCK_IDS = Set.of(
		"minecraft:cobblestone",
		"minecraft:deepslate",
		"minecraft:tuff"
	);

	private static final Pattern BIN_WORD_PATTERN = Pattern.compile("\\b(?:bin|trash)\\b", Pattern.CASE_INSENSITIVE);

	private MinesDepositRules() {
	}

	/**
	 * Prüft, ob eine Item-Registry-ID exakt {@code cobblestone}, {@code deepslate} oder {@code tuff} ist.
	 */
	public static boolean isAllowedDepositBlockId(String registryId) {
		return registryId != null && ALLOWED_MINES_BLOCK_IDS.contains(registryId);
	}

	/**
	 * Strenge Erkennung der serverseitigen Trash-/Mülleimer-Oberfläche anhand des normalisierten Fenstertitels.
	 * Erkennt ausdrücklich KEINE Mines-Truhen, Lager, Shops, Basare, Auktionshäuser, Enderchests oder Rucksäcke.
	 */
	public static boolean isTrashMenuTitle(String normalizedLowerTitle) {
		if (normalizedLowerTitle == null || normalizedLowerTitle.isBlank()) {
			return false;
		}
		if (containsAny(normalizedLowerTitle,
			"basar", "bazaar", "auktion", "auction", "markt", "market", "shop", "händler",
			"ender", "rucksack", "backpack", "shulker", "amboss", "werkbank",
			"upgrade", "rang", "ranking", "top", "belohnung", "reward", "skills",
			"einstellungen", "warp", "teleport", "auswahl", "lootbox", "crate",
			"insel", "island", "pets", "lager", "truhe", "chest", "depot", "speicher", "einlagerung", "einlagern")) {
			return false;
		}

		return containsAny(normalizedLowerTitle,
			"mülleimer", "muelleimer", "abfall", "papierkorb", "entsorgen", "vernichten")
			|| BIN_WORD_PATTERN.matcher(normalizedLowerTitle).find();
	}

	/**
	 * Erkennt typische Steuer-Buttons innerhalb einer Trash-GUI, damit dort niemals ein Slot als Ziel belegt wird.
	 */
	public static boolean isTrashUiControlLabel(String normalizedLowerName) {
		if (normalizedLowerName == null || normalizedLowerName.isBlank()) {
			return false;
		}
		return containsAny(normalizedLowerName,
			"bestätigen", "confirm", "leeren", "clear", "schließen", "close",
			"abbrechen", "cancel", "zurück", "back", "löschen", "delete", "vernichten");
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
