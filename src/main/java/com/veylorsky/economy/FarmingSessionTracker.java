package com.veylorsky.economy;

/**
 * Verfolgt reale Farming-Aktivität sowie den theoretischen Verkaufswert gesammelter,
 * im Veylor-Market verkaufbarer Items (`marketSellPrice`) pro aktiver Stunde.
 *
 * Regeln gegen Falschberechnungen:
 * - Eine einzelne Veränderung aktiviert noch keine Farming-Phase (mind. 2 Signale im Aktivitätsfenster).
 * - Bleiben Items und Coins ~2,5 Minuten (150 Sekunden) unverändert, pausiert die aktive Farming-Zeit,
 *   sodass Leerlaufzeiten niemals als aktive Farming-Rate gerechnet werden.
 * - Verwendet ausschließlich reale Veylor-Market-Spieler-Verkaufspreise (`marketSellPrice`) —
 *   niemals Ankauf-, AH- oder Player-Trade-Preise.
 */
public final class FarmingSessionTracker {
	public enum FarmingState {
		IDLE("Inaktiv"),
		AWAITING_ACTIVITY("Warte auf 2. Signal"),
		ACTIVE("Aktiv"),
		PAUSED("Pausiert");

		public final String displayName;

		FarmingState(String displayName) {
			this.displayName = displayName;
		}
	}

	public static final long CONFIRMATION_WINDOW_MS = 120_000L; // 2 Minuten für 2. Bestätigung
	public static final long INACTIVITY_PAUSE_MS = 150_000L;    // 2,5 Minuten Inaktivität -> Pause (2–3 Min Vorgabe)

	private static final FarmingSessionTracker INSTANCE = new FarmingSessionTracker();

	private FarmingState state = FarmingState.IDLE;
	private long accumulatedActiveMs = 0L;
	private long activeSegmentStartMs = 0L;
	private long firstCandidateSignalMs = 0L;
	private long lastActivityMs = 0L;
	private int signalCount = 0;

	private double marketSellValueGained = 0.0;
	private double directFarmingCoinGains = 0.0;
	private int farmedMarketItemsCount = 0;
	private int farmedTotalItemsCount = 0;
	private String lastFarmedItemName = "";

	public static FarmingSessionTracker getInstance() {
		return INSTANCE;
	}

	public synchronized void resetSession() {
		this.state = FarmingState.IDLE;
		this.accumulatedActiveMs = 0L;
		this.activeSegmentStartMs = 0L;
		this.firstCandidateSignalMs = 0L;
		this.lastActivityMs = 0L;
		this.signalCount = 0;
		this.marketSellValueGained = 0.0;
		this.directFarmingCoinGains = 0.0;
		this.farmedMarketItemsCount = 0;
		this.farmedTotalItemsCount = 0;
		this.lastFarmedItemName = "";
	}

	/**
	 * Registriert ein neu gefarmtes Item (Menge > 0) und bewertet es ausschließlich,
	 * wenn ein realer Veylor-Market-Verkaufspreis vorliegt.
	 */
	public synchronized void recordItemGained(String itemName, int gainedCount, Double verifiedMarketSellPrice, long nowMs) {
		if (gainedCount <= 0) {
			return;
		}
		tick(nowMs);
		double addedValue = (verifiedMarketSellPrice != null && verifiedMarketSellPrice > 0)
			? gainedCount * verifiedMarketSellPrice
			: 0.0;

		advanceActivityState(nowMs);
		this.farmedTotalItemsCount += gainedCount;
		if (addedValue > 0) {
			this.farmedMarketItemsCount += gainedCount;
			this.marketSellValueGained += addedValue;
		}
		if (itemName != null && !itemName.isBlank()) {
			this.lastFarmedItemName = itemName.trim();
		}
	}

	/**
	 * Registriert reale Farming-/Mines-Coin-Einnahmen (keine Player-Trades/AH-Verkäufe).
	 */
	public synchronized void recordDirectFarmingCoinGain(double coins, long nowMs) {
		if (coins <= 0) {
			return;
		}
		tick(nowMs);
		advanceActivityState(nowMs);
		this.directFarmingCoinGains += coins;
	}

	private void advanceActivityState(long nowMs) {
		switch (state) {
			case IDLE -> {
				state = FarmingState.AWAITING_ACTIVITY;
				firstCandidateSignalMs = nowMs;
				lastActivityMs = nowMs;
				signalCount = 1;
			}
			case AWAITING_ACTIVITY -> {
				if ((nowMs - firstCandidateSignalMs) > CONFIRMATION_WINDOW_MS) {
					// Vorheriges Einzelsignal ist abgelaufen -> neu zählen
					firstCandidateSignalMs = nowMs;
					lastActivityMs = nowMs;
					signalCount = 1;
				} else {
					signalCount++;
					state = FarmingState.ACTIVE;
					activeSegmentStartMs = firstCandidateSignalMs;
					lastActivityMs = nowMs;
				}
			}
			case ACTIVE -> {
				signalCount++;
				lastActivityMs = nowMs;
			}
			case PAUSED -> {
				signalCount++;
				state = FarmingState.ACTIVE;
				activeSegmentStartMs = nowMs;
				lastActivityMs = nowMs;
			}
		}
	}

	/**
	 * Prüft Inaktivität und pausiert die aktive Messzeit nach {@link #INACTIVITY_PAUSE_MS}.
	 */
	public synchronized void tick(long nowMs) {
		if (state == FarmingState.AWAITING_ACTIVITY && (nowMs - lastActivityMs) > CONFIRMATION_WINDOW_MS) {
			// Isoliertes Einzelsignal verwerfen
			state = FarmingState.IDLE;
			firstCandidateSignalMs = 0L;
			signalCount = 0;
		} else if (state == FarmingState.ACTIVE && (nowMs - lastActivityMs) >= INACTIVITY_PAUSE_MS) {
			accumulatedActiveMs += Math.max(0L, lastActivityMs - activeSegmentStartMs);
			activeSegmentStartMs = 0L;
			state = FarmingState.PAUSED;
		}
	}

	public synchronized FarmingState getState(long nowMs) {
		tick(nowMs);
		return state;
	}

	public synchronized boolean isActivelyCalculating(long nowMs) {
		return getState(nowMs) == FarmingState.ACTIVE;
	}

	public synchronized double getActiveSeconds(long nowMs) {
		tick(nowMs);
		long totalMs = accumulatedActiveMs;
		if (state == FarmingState.ACTIVE && activeSegmentStartMs > 0) {
			totalMs += Math.max(0L, nowMs - activeSegmentStartMs);
		}
		return Math.max(0.0, totalMs / 1000.0);
	}

	/**
	 * Berechnet die aktive Market-Verkaufswert-Rate (Coins/Stunde).
	 * Gibt 0 zurück, solange keine aktive Farming-Phase bestätigt wurde oder aktuell pausiert ist.
	 */
	public synchronized double getMarketSellCoinsPerHour(long nowMs) {
		tick(nowMs);
		if (state != FarmingState.ACTIVE || marketSellValueGained <= 0) {
			return 0.0;
		}
		double secs = getActiveSeconds(nowMs);
		if (secs < 1.0) {
			return 0.0;
		}
		return (marketSellValueGained / secs) * 3600.0;
	}

	/**
	 * Gesamtrate aus Market-Verkaufswert + direkten Farming-/Mines-Coin-Gewinnen pro aktiver Stunde.
	 */
	public synchronized double getCombinedFarmingCoinsPerHour(long nowMs) {
		tick(nowMs);
		if (state != FarmingState.ACTIVE) {
			return 0.0;
		}
		double totalEarned = marketSellValueGained + directFarmingCoinGains;
		if (totalEarned <= 0) {
			return 0.0;
		}
		double secs = getActiveSeconds(nowMs);
		if (secs < 1.0) {
			return 0.0;
		}
		return (totalEarned / secs) * 3600.0;
	}

	public synchronized double getMarketSellValueGained() {
		return marketSellValueGained;
	}

	public synchronized double getDirectFarmingCoinGains() {
		return directFarmingCoinGains;
	}

	public synchronized int getFarmedMarketItemsCount() {
		return farmedMarketItemsCount;
	}

	public synchronized int getFarmedTotalItemsCount() {
		return farmedTotalItemsCount;
	}

	public synchronized String getLastFarmedItemName() {
		return lastFarmedItemName;
	}

	public synchronized int getSignalCount() {
		return signalCount;
	}
}
