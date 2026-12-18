package com.veylorsky.economy;

/**
 * Gespeicherte reale Marktdaten für ein Item (ohne erfundene Schätzwerte).
 */
public final class PriceEntry {
	public String key;
	public String itemId;
	public String displayName;
	public Double bazaarBuyPrice;
	public Double bazaarSellPrice;
	public Double marketSellPrice;
	public Double ahLowestBin;
	public Double itemwertAvg;
	public long lastUpdatedMs;
	public String lastSource;

	public PriceEntry() {
	}

	public PriceEntry(String key, String itemId, String displayName) {
		this.key = key;
		this.itemId = itemId;
		this.displayName = displayName;
		this.lastUpdatedMs = System.currentTimeMillis();
		this.lastSource = "Unbekannt";
	}

	/**
	 * Liefert ausschließlich den realen Spieler-Verkaufspreis im Veylor-Market,
	 * sofern dieses Item im Market verkaufbar ist. Verwendet niemals Ankauf-, AH- oder /itemwert-Preise.
	 */
	public Double getMarketSellOnlyPrice() {
		if (marketSellPrice != null && marketSellPrice > 0) {
			return marketSellPrice;
		}
		return null;
	}

	/**
	 * Liefert den besten verfügbaren Einzelpreis (priorisiert Itemwert -> Basar/Market Verkauf -> AH Lowest BIN -> Basar Kauf).
	 * Wird für Inventory Value und allgemeine Tooltips genutzt (unverändert stabil).
	 */
	public Double getPreferredUnitPrice() {
		if (itemwertAvg != null && itemwertAvg > 0) {
			return itemwertAvg;
		}
		if (bazaarSellPrice != null && bazaarSellPrice > 0) {
			return bazaarSellPrice;
		}
		if (marketSellPrice != null && marketSellPrice > 0) {
			return marketSellPrice;
		}
		if (ahLowestBin != null && ahLowestBin > 0) {
			return ahLowestBin;
		}
		if (bazaarBuyPrice != null && bazaarBuyPrice > 0) {
			return bazaarBuyPrice;
		}
		return null;
	}

	public boolean isExpired(long nowMs, int maxAgeHours) {
		if (lastUpdatedMs <= 0) {
			return true;
		}
		long maxAgeMs = maxAgeHours * 3_600_000L;
		return (nowMs - lastUpdatedMs) > maxAgeMs;
	}
}
