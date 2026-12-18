package com.veylorsky.economy;

import com.veylorsky.util.GermanNumberParser;

import java.util.List;
import java.util.Locale;
import java.util.OptionalDouble;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parst reale Preisinformationen aus Item-Lores in Veylor-Marktmenüs (Basar, Auktionshaus, Server-Markt, /itemwert).
 * Unterscheidet strikt zwischen Einzel-/Stückpreisen und Stack-/Gesamtpreisen und ignoriert Nicht-Preis-Zeilen.
 */
public final class LorePriceParser {
	public record ParsedLorePrices(
		Double bazaarBuy,
		Double bazaarSell,
		Double auctionPrice,
		Double itemwert
	) {
		public boolean hasAny() {
			return bazaarBuy != null || bazaarSell != null || auctionPrice != null || itemwert != null;
		}
	}

	private static final Pattern STACK_HINT_PATTERN = Pattern.compile("(?:anzahl|menge|stück|items?)\\s*[:\\-]\\s*(\\d+)", Pattern.CASE_INSENSITIVE);
	private static final Pattern MULTIPLIER_PREFIX_PATTERN = Pattern.compile("\\b(\\d+)\\s*[x×]\\s*(?:für|=|:)", Pattern.CASE_INSENSITIVE);

	private LorePriceParser() {
	}

	public static ParsedLorePrices parseLore(List<String> rawLines, int stackCount) {
		if (rawLines == null || rawLines.isEmpty()) {
			return new ParsedLorePrices(null, null, null, null);
		}
		int count = Math.max(1, stackCount);
		// Falls die Lore eine explizite Angebotsmenge nennt und der StackCount 1 ist (typisch bei virtuellen Menü-Icons)
		for (String rawLine : rawLines) {
			String norm = GermanNumberParser.normalizeStyledUnicode(rawLine);
			Matcher m = STACK_HINT_PATTERN.matcher(norm);
			if (m.find() && count == 1) {
				try {
					int loreCount = Integer.parseInt(m.group(1));
					if (loreCount > 1 && loreCount <= 2304) {
						count = loreCount;
					}
				} catch (NumberFormatException ignored) {
				}
			}
		}

		Double bazaarBuy = null;
		Double bazaarSell = null;
		Double auctionUnitPrice = null;
		Double itemwert = null;

		for (String rawLine : rawLines) {
			String clean = GermanNumberParser.normalizeStyledUnicode(rawLine);
			if (clean.isEmpty()) {
				continue;
			}
			String lower = clean.toLowerCase(Locale.ROOT);

			// Zeilen ausschließen, die garantiert keine Preise sind
			if (isNonPriceLine(lower)) {
				continue;
			}

			OptionalDouble parsed = extractCoinValueAfterLabel(clean, lower);
			if (parsed.isEmpty() || parsed.getAsDouble() <= 0) {
				continue;
			}
			double value = parsed.getAsDouble();
			boolean explicitlyPerUnit = lower.contains("einzelpreis") || lower.contains("stückpreis")
				|| lower.contains("pro stück") || lower.contains("je stück")
				|| lower.contains("pro item") || lower.contains("unit price") || lower.contains("/stück");
			boolean explicitlyTotal = lower.contains("gesamtpreis") || lower.contains("gesamt:")
				|| lower.contains("stackpreis") || lower.contains("total");

			int lineDivisor = count;
			Matcher multMatcher = MULTIPLIER_PREFIX_PATTERN.matcher(clean);
			if (multMatcher.find()) {
				try {
					int n = Integer.parseInt(multMatcher.group(1));
					if (n > 1) {
						lineDivisor = n;
					}
				} catch (NumberFormatException ignored) {
				}
			}

			if (lower.contains("itemwert") || lower.contains("durchschnittspreis") || lower.contains("marktwert")) {
				itemwert = explicitlyTotal && lineDivisor > 1 ? value / lineDivisor : value;
			} else if (lower.contains("verkaufspreis") || lower.contains("sofortverkauf")
				|| lower.contains("sell price") || lower.contains("verkaufsauftrag") || lower.contains("instasell")) {
				bazaarSell = (!explicitlyPerUnit && explicitlyTotal && lineDivisor > 1) ? value / lineDivisor : value;
			} else if (lower.contains("kaufpreis") || lower.contains("kaufauftrag")
				|| lower.contains("buy price") || lower.contains("instabuy")) {
				bazaarBuy = (!explicitlyPerUnit && explicitlyTotal && lineDivisor > 1) ? value / lineDivisor : value;
			} else if (lower.contains("einzelpreis") || lower.contains("stückpreis")) {
				if (auctionUnitPrice == null || value < auctionUnitPrice) {
					auctionUnitPrice = value;
				}
			} else if (lower.contains("sofortkauf") || lower.contains("preis:") || lower.contains("price:")
				|| lower.contains("gebot:") || lower.contains("startgebot") || lower.contains("gesamtpreis")) {
				double unitPrice = explicitlyPerUnit ? value : (value / Math.max(1, lineDivisor));
				if (auctionUnitPrice == null || unitPrice < auctionUnitPrice) {
					auctionUnitPrice = unitPrice;
				}
			}
		}

		return new ParsedLorePrices(bazaarBuy, bazaarSell, auctionUnitPrice, itemwert);
	}

	private static boolean isNonPriceLine(String lower) {
		return lower.startsWith("anzahl:") || lower.startsWith("menge:") || lower.startsWith("läuft ab")
			|| lower.startsWith("verkäufer:") || lower.startsWith("käufer:")
			|| lower.startsWith("klicke") || lower.startsWith("rechtsklick") || lower.startsWith("linksklick")
			|| lower.contains("abklingzeit") || lower.contains("cooldown") || lower.contains("mana")
			|| lower.contains("schaden") || lower.contains("verteidigung") || lower.contains("haltbarkeit")
			|| lower.contains("gebühr") || lower.contains("steuer") || lower.contains("tax")
			|| lower.contains("xp") || lower.contains("stufe") || lower.contains("level");
	}

	private static OptionalDouble extractCoinValueAfterLabel(String clean, String lower) {
		// Wenn kein Währungs-Marker vorhanden ist, nur explizite Preis-Keys erlauben
		boolean hasCurrency = lower.contains("coin") || lower.contains("€") || lower.contains("$")
			|| lower.contains("taler") || lower.contains("münz") || lower.contains("⛁");
		boolean hasExplicitPriceKey = lower.contains("preis") || lower.contains("price")
			|| lower.contains("itemwert") || lower.contains("marktwert")
			|| lower.contains("sofortkauf") || lower.contains("gebot");
		if (!hasCurrency && !hasExplicitPriceKey) {
			return OptionalDouble.empty();
		}

		int colon = clean.indexOf(':');
		if (colon >= 0 && colon + 1 < clean.length()) {
			OptionalDouble afterColon = GermanNumberParser.parseFirstNumber(clean.substring(colon + 1));
			if (afterColon.isPresent()) {
				return afterColon;
			}
		}
		return GermanNumberParser.parseFirstNumber(clean);
	}
}
