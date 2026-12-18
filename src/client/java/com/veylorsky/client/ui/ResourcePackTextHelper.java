package com.veylorsky.client.ui;

import com.veylorsky.client.mixin.FontAccessor;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.client.gui.font.glyphs.SpecialGlyphs;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.Map;
import java.util.Optional;

/**
 * Verarbeitet Minecraft-{@link Component}s unter Berücksichtigung geladener Server-Resource-Packs:
 * - Behält originale {@link Style}- und {@code FontDescription}-Informationen bei, solange die Glyphe
 *   im aktuellen {@link Font} vorhanden ist.
 * - Ersetzt bekannte, nicht darstellbare Symbole durch lesbare Textbezeichnungen.
 * - Entfernt rein dekorative oder nicht darstellbare PUA-/Box-Glyphen, damit keine leeren Kästchen (▯)
 *   im HUD erscheinen, ohne den übrigen Text oder Zahlen zu beschädigen.
 */
public final class ResourcePackTextHelper {
	private static final Map<Integer, String> FALLBACK_SYMBOL_NAMES = Map.ofEntries(
		Map.entry((int) '❤', "HP"),
		Map.entry((int) '♥', "HP"),
		Map.entry((int) '❈', "Def"),
		Map.entry(0x1F6E1, "Def"),
		Map.entry((int) '✎', "Mana"),
		Map.entry((int) '✦', "*"),
		Map.entry((int) '⛁', "Coins"),
		Map.entry((int) '⛏', "Mine"),
		Map.entry((int) '⚔', "Kampf"),
		Map.entry((int) '⏣', ""),
		Map.entry(0x1F4CD, ""),
		Map.entry((int) '★', "*"),
		Map.entry((int) '☆', "*"),
		Map.entry((int) '✔', "OK"),
		Map.entry((int) '✘', "X"),
		Map.entry((int) '➜', ">"),
		Map.entry((int) '»', ">"),
		Map.entry((int) '«', "<")
	);

	private ResourcePackTextHelper() {
	}

	/**
	 * Erzeugt eine HUD-sichere {@link Component}, die vorhandene Resource-Pack-Schriftarten und -Glyphen
	 * beibehält und fehlende Glyphen sauber ersetzt oder entfernt.
	 */
	public static Component sanitizeForHud(Component original, Font font) {
		if (original == null) {
			return Component.empty();
		}
		if (font == null) {
			return Component.literal(sanitizePlainText(original.getString(), null));
		}

		MutableComponent rebuilt = Component.empty();
		original.visit((style, text) -> {
			if (text != null && !text.isEmpty()) {
				String sanitized = sanitizeSegment(text, style, font);
				if (!sanitized.isEmpty()) {
					rebuilt.append(Component.literal(sanitized).withStyle(style));
				}
			}
			return Optional.empty();
		}, Style.EMPTY);

		return trimCollapsedSpaces(rebuilt);
	}

	/**
	 * Bereinigt reinen Text für HUD-Zeilen ohne leere Platzhalter-Kästchen.
	 */
	public static String sanitizePlainText(String text, Font font) {
		if (text == null || text.isEmpty()) {
			return "";
		}
		String sanitized = sanitizeSegment(text, Style.EMPTY, font);
		return sanitized.replaceAll(" {2,}", " ").trim();
	}

	private static String sanitizeSegment(String text, Style style, Font font) {
		StringBuilder out = new StringBuilder(text.length());
		for (int i = 0; i < text.length(); ) {
			int cp = text.codePointAt(i);
			i += Character.charCount(cp);

			if (cp == 0xFFFD || cp == 0x25A1 || cp == 0x25AF) {
				// Bekannte Ersatz-/Kästchenzeichen sofort entfernen
				continue;
			}
			if (Character.isISOControl(cp) || (cp >= 0x200B && cp <= 0x200D) || cp == 0xFEFF) {
				continue;
			}

			if (!requiresGlyphCheck(cp)) {
				out.appendCodePoint(cp);
				continue;
			}

			if (font != null && hasRenderableGlyph(font, cp, style)) {
				out.appendCodePoint(cp);
			} else {
				String replacement = FALLBACK_SYMBOL_NAMES.get(cp);
				if (replacement != null) {
					if (!replacement.isEmpty()) {
						out.append(replacement);
					}
				} else if (!isPrivateUseOrUncommonDecor(cp)) {
					// Normale nicht-PUA Zeichen behalten falls kein Font übergeben wurde
					if (font == null) {
						out.appendCodePoint(cp);
					}
				}
			}
		}
		return out.toString();
	}

	private static boolean requiresGlyphCheck(int cp) {
		if (cp >= 0x0020 && cp <= 0x024F) {
			return false; // Basic Latin + Latin-1/Extended (inkl. ÄÖÜß€)
		}
		if (cp == '€' || cp == '•' || cp == '–' || cp == '—') {
			return false;
		}
		return true;
	}

	private static boolean isPrivateUseOrUncommonDecor(int cp) {
		return (cp >= 0xE000 && cp <= 0xF8FF)
			|| (cp >= 0xF0000 && cp <= 0x10FFFF)
			|| (cp >= 0x2500 && cp <= 0x27BF)
			|| (cp >= 0x1F000 && cp <= 0x1FAFF);
	}

	private static boolean hasRenderableGlyph(Font font, int codepoint, Style style) {
		try {
			BakedGlyph glyph = ((FontAccessor) font).veylorsky$getGlyph(codepoint, style);
			if (glyph == null || glyph.info() == SpecialGlyphs.MISSING) {
				return false;
			}
			// Manche Resource Packs nutzen unsichtbare Spacer-Glyphen ohne Breite/Pixel nicht als fehlend,
			// sondern valide Texture-Glyphen — diese behalten wir bei.
			return true;
		} catch (Throwable ignored) {
			return false;
		}
	}

	private static Component trimCollapsedSpaces(MutableComponent comp) {
		String flat = comp.getString();
		if (flat.isBlank()) {
			return Component.empty();
		}
		return comp;
	}
}
