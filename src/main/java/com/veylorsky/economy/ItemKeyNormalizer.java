package com.veylorsky.economy;

import com.veylorsky.util.GermanNumberParser;

import java.util.Locale;

/**
 * Erzeugt konsistente Schlüssel für Items anhand von Item-ID, Anzeigenamen und Attribut-/Varianten-Signatur
 * (z. B. Verzauberungen, Custom-Namen, Trankeffekte, Seltenheit), damit unterschiedliche Item-Varianten
 * niemals falsche Marktpreise erhalten.
 */
public final class ItemKeyNormalizer {
	private ItemKeyNormalizer() {
	}

	public static String normalizeDisplayName(String rawName) {
		if (rawName == null || rawName.isBlank()) {
			return "";
		}
		String clean = GermanNumberParser.normalizeStyledUnicode(rawName)
			.replaceAll("\\s*[x×]\\s*\\d+$", "")
			.replaceAll("^\\d+\\s*[x×]\\s*", "")
			.trim()
			.toLowerCase(Locale.ROOT);
		return clean.replaceAll("\\s+", " ");
	}

	public static String buildCompositeKey(String itemId, String displayName) {
		return buildCompositeKey(itemId, displayName, "");
	}

	public static String buildCompositeKey(String itemId, String displayName, String variantSignature) {
		String normName = normalizeDisplayName(displayName);
		String normId = itemId == null ? "" : itemId.trim().toLowerCase(Locale.ROOT);
		String normVar = variantSignature == null ? "" : variantSignature.trim().toLowerCase(Locale.ROOT);

		StringBuilder key = new StringBuilder();
		if (!normId.isEmpty()) {
			key.append(normId);
		}
		if (!normName.isEmpty()) {
			if (!key.isEmpty()) {
				key.append('|');
			}
			key.append(normName);
		}
		if (!normVar.isEmpty()) {
			if (!key.isEmpty()) {
				key.append('#');
			}
			key.append(normVar);
		}
		return key.toString();
	}
}
