package com.veylorsky.economy;

import com.veylorsky.util.GermanNumberParser;

import java.util.List;
import java.util.Locale;
import java.util.OptionalDouble;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parst reale Preisinformationen aus Item-Lores in Veylor-Marktmenüs (Veylor-Market, Basar, Auktionshaus, /itemwert).
 * Unterscheidet strikt zwischen:
 * - Spieler-Verkaufspreis (was man beim Verkauf an den Market/Basar erhält)
 * - Kauf-/Ankaufpreis (was ein Item beim Kaufen kostet)
 * - Einzel-/Stückpreisen vs. Stack-/Gesamtpreisen
 * Ignoriert Nicht-Preis-Zeilen und Markierungen wie „Nicht verkaufbar“.
 */
public final class LorePriceParser {
	public record ParsedLorePrices(
		Double bazaarBuy,
		Double bazaarSell,
		Double auctionPrice,
		Double itemwert,
		Double marketSell,
		boolean markedUnsellable
	) {
		public ParsedLorePrices(Double bazaarBuy, Double bazaarSell, Double auctionPrice, Double itemwert) {
			this(bazaarBuy, bazaarSell, auctionPrice, itemwert, bazaarSell, false);
		}

		public boolean hasAny() {
			return bazaarBuy != null || bazaarSell != null || auctionPrice != null || itemwert != null || marketSell != null;
		}
	}

	private static final Pattern STACK_HINT_PATTERN = Pattern.compile("(?:anzahl|menge|stück|items?)\\s*[:\\-]\\s*(\\d+)", Pattern.CASE_INSENSITIVE);
	private static final Pattern MULTIPLIER_PREFIX_PATTERN = Pattern.compile("\\b(\\d+)\\s*[x×]\\s*(?:für|=|:)", Pattern.CASE_INSENSITIVE);
	private static final Pattern STACK_SALE_PATTERN = Pattern.compile("(\\d+)\\s*[x×]\\s*verkaufen[^\\d]*([\\d.,]+)", Pattern.CASE_INSENSITIVE);
	private static final Pattern BUY_LABEL_PATTERN = Pattern.compile(
		"\\b(?:ankauf(?:spreis|preis|en)?|kaufpreis|kaufauftrag|zum kaufen|kaufen|kauf:|buy price|instabuy|buy:|buy for)\\b",
		Pattern.CASE_INSENSITIVE
	);
	private static final Pattern SELL_LABEL_PATTERN = Pattern.compile(
		"\\b(?:verkauf(?:spreis|preis|sauftrag|en)?|sofortverkauf|zum verkaufen|erlös|du erhältst|sell price|sell for|sell:|instasell)\\b",
		Pattern.CASE_INSENSITIVE
	);

	private LorePriceParser() {
	}

	public static ParsedLorePrices parseLore(List<String> rawLines, int stackCount) {
		if (rawLines == null || rawLines.isEmpty()) {
			return new ParsedLorePrices(null, null, null, null, null, false);
		}
		int count = Math.max(1, stackCount);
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
		Double marketSell = null;
		Double auctionUnitPrice = null;
		Double itemwert = null;
		boolean unsellable = false;

		for (String rawLine : rawLines) {
			String clean = GermanNumberParser.normalizeStyledUnicode(rawLine);
			if (clean.isEmpty()) {
				continue;
			}
			String lower = clean.toLowerCase(Locale.ROOT);

			if (lower.contains("nicht verkaufbar") || lower.contains("unverkäuflich")
				|| lower.contains("kein verkauf") || lower.contains("cannot sell")) {
				unsellable = true;
				continue;
			}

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
				|| lower.contains("pro item") || lower.contains("unit price") || lower.contains("/stück")
				|| lower.contains("je 1") || lower.contains("für 1x") || lower.contains("1x ");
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
			} else {
				Matcher stackSale = STACK_SALE_PATTERN.matcher(clean);
				if (stackSale.find()) {
					try {
						int n = Integer.parseInt(stackSale.group(1));
						if (n > 1) {
							lineDivisor = n;
							explicitlyTotal = true;
						}
					} catch (NumberFormatException ignored) {
					}
				}
			}

			if (lower.contains("itemwert") || lower.contains("durchschnittspreis") || lower.contains("marktwert")) {
				itemwert = explicitlyTotal && lineDivisor > 1 ? value / lineDivisor : value;
			} else if (isBuyLabel(lower)) {
				// Strikt VOR Sell prüfen, da „Ankaufpreis“ ebenfalls auf „kaufpreis“ endet, aber Kaufen bedeutet!
				bazaarBuy = (!explicitlyPerUnit && explicitlyTotal && lineDivisor > 1) ? value / lineDivisor : value;
			} else if (isPlayerSellLabel(lower)) {
				double unitSell = (!explicitlyPerUnit && explicitlyTotal && lineDivisor > 1) ? value / lineDivisor : value;
				bazaarSell = unitSell;
				marketSell = unitSell;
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

		if (unsellable) {
			marketSell = null;
		}
		return new ParsedLorePrices(bazaarBuy, bazaarSell, auctionUnitPrice, itemwert, marketSell, unsellable);
	}

	private static boolean isBuyLabel(String lower) {
		return BUY_LABEL_PATTERN.matcher(lower).find();
	}

	private static boolean isPlayerSellLabel(String lower) {
		return SELL_LABEL_PATTERN.matcher(lower).find();
	}

	private static boolean isNonPriceLine(String lower) {
		boolean hasCurrency = lower.contains("coin") || lower.contains("€") || lower.contains("$")
			|| lower.contains("taler") || lower.contains("münz") || lower.contains("⛁");
		if ((lower.startsWith("klicke") || lower.startsWith("rechtsklick") || lower.startsWith("linksklick")) && !hasCurrency) {
			return true;
		}
		return lower.startsWith("anzahl:") || lower.startsWith("menge:") || lower.startsWith("läuft ab")
			|| lower.startsWith("verkäufer:") || lower.startsWith("käufer:")
			|| lower.contains("abklingzeit") || lower.contains("cooldown") || lower.contains("mana")
			|| lower.contains("schaden") || lower.contains("verteidigung") || lower.contains("haltbarkeit")
			|| lower.contains("gebühr") || lower.contains("steuer") || lower.contains("tax")
			|| lower.contains("xp") || lower.contains("stufe") || lower.contains("level");
	}

	private static OptionalDouble extractCoinValueAfterLabel(String clean, String lower) {
		boolean hasCurrency = lower.contains("coin") || lower.contains("€") || lower.contains("$")
			|| lower.contains("taler") || lower.contains("münz") || lower.contains("⛁");
		boolean hasExplicitPriceKey = lower.contains("preis") || lower.contains("price")
			|| lower.contains("itemwert") || lower.contains("marktwert")
			|| lower.contains("sofortkauf") || lower.contains("gebot")
			|| lower.contains("ankauf") || lower.contains("verkauf") || lower.contains("kaufen") || lower.contains("erlös");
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
		// Wenn eine Stack-Zahl davor steht (z. B. "64x verkaufen für 3.200 Coins"), Zahl nach "für" bevorzugen
		int fuerIdx = clean.toLowerCase(Locale.ROOT).indexOf("für ");
		if (fuerIdx >= 0 && fuerIdx + 4 < clean.length()) {
			OptionalDouble afterFuer = GermanNumberParser.parseFirstNumber(clean.substring(fuerIdx + 4));
			if (afterFuer.isPresent()) {
				return afterFuer;
			}
		}
		return GermanNumberParser.parseFirstNumber(clean);
	}
}
