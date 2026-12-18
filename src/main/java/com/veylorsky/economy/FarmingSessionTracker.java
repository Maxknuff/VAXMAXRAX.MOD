package com.veylorsky.economy;

/**
 * Verfolgt reale Farming-Aktivität sowie den theoretischen Verkaufswert gesammelter,
 * im Veylor-Market verkaufbarer Items (`marketSellPrice`) pro aktiver Stunde.
 *
 * Regeln gegen Falschberechnungen:
 * - Vorhandenes Kontoguthaben, Scoreboard-Deltas beim Joinen und Lobby-Aufenthalte werden niemals gezählt.
 * - Eine einzelne Veränderung aktiviert noch keine Farming-Phase (mind. 2 Signale im Aktivitätsfenster).
 * - Die Farming-Rate startet und erscheint erst ab einer kumulierten Farming-Schwelle (Standard: 100.000 Coins),
 *   rechnet dann aber die gesamten ab Beginn der aktiven Phase gesammelten >= 100.000 Coins auf die
 *   tatsächlich verstrichene aktive Farming-Zeit ein.
 * - Bleiben Items ~2,5 Minuten (150 Sekunden) unverändert, pausiert die aktive Farming-Zeit.
 * - Verwendet ausschließlich reale Veylor-Market-Spieler-Verkaufspreise (`marketSellPrice`).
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

	public static final double DEFAULT_ACTIVATION_THRESHOLD_COINS = 100_000.0;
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
		this.farmedMarketItemsCount = 0;
		this.farmedTotalItemsCount = 0;
		this.lastFarmedItemName = "";
	}

	/**
	 * Registriert ein neu gefarmtes Item (Menge > 0) und bewertet es ausschließlich,
	 * wenn ein realer Veylor-Market-Verkaufspreis (`marketSellPrice`) vorliegt.
	 */
	public synchronized void recordItemGained(String itemName, int gainedCount, Double verifiedMarketSellPrice, long nowMs) {
		if (gainedCount <= 0) {
			return;
		}
		tick(nowMs);
		double addedValue = (verifiedMarketSellPrice != null && verifiedMarketSellPrice > 0)
			? gainedCount * verifiedMarketSellPrice
			: 0.0;

		// Nur reale Market-verkaufbare Items oder bestätigte Mining-Item-Zugänge zählen als Farming-Aktivität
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

	public synchronized boolean isThresholdReached(double thresholdCoins) {
		double minVal = Math.max(0.0, thresholdCoins);
		return marketSellValueGained >= minVal && marketSellValueGained > 0.0;
	}

	public synchronized boolean isRateDisplayActive(long nowMs, double thresholdCoins) {
		return getState(nowMs) == FarmingState.ACTIVE && isThresholdReached(thresholdCoins);
	}

	public synchronized boolean isActivelyCalculating(long nowMs) {
		return isRateDisplayActive(nowMs, DEFAULT_ACTIVATION_THRESHOLD_COINS);
	}

	public synchronized double getActiveSeconds(long nowMs) {
		tick(nowMs);
		long totalMs = accumulatedActiveMs;
		if (state == FarmingState.ACTIVE && activeSegmentStartMs > 0) {
			totalMs += Math.max(0L, nowMs - activeSegmentStartMs);
		}
		return Math.max(0.0, totalMs / 1000.0);
	}

	public synchronized double getMarketSellCoinsPerHour(long nowMs) {
		return getMarketSellCoinsPerHour(nowMs, DEFAULT_ACTIVATION_THRESHOLD_COINS);
	}

	/**
	 * Berechnet die aktive Market-Verkaufswert-Rate (Coins/Stunde).
	 * Bleibt 0, bis mindestens {@code thresholdCoins} (Standard: 100.000 Coins) an realem
	 * Market-Verkaufswert gesammelt wurden und Farming aktiv ist. Bei Erreichen der Schwelle
	 * fließen alle zuvor in dieser Phase gesammelten Coins vollständig in die Rate ein.
	 */
	public synchronized double getMarketSellCoinsPerHour(long nowMs, double thresholdCoins) {
		tick(nowMs);
		if (state != FarmingState.ACTIVE || !isThresholdReached(thresholdCoins)) {
			return 0.0;
		}
		double secs = getActiveSeconds(nowMs);
		if (secs < 1.0) {
			return 0.0;
		}
		return (marketSellValueGained / secs) * 3600.0;
	}

	public synchronized double getMarketSellValueGained() {
		return marketSellValueGained;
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
