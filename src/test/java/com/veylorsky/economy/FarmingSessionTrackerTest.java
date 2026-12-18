package com.veylorsky.economy;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FarmingSessionTrackerTest {
	@Test
	void requiresMultipleSignalsComputesMarketSellRateAndPausesOnInactivity() {
		FarmingSessionTracker tracker = FarmingSessionTracker.getInstance();
		tracker.resetSession();

		long t0 = 1_000_000L;
		// Einzelne Änderung darf keine aktive Farming-Rate starten
		tracker.recordItemGained("Weizen", 50, 50.0, t0);
		assertEquals(FarmingSessionTracker.FarmingState.AWAITING_ACTIVITY, tracker.getState(t0));
		assertEquals(0.0, tracker.getMarketSellCoinsPerHour(t0 + 10_000L), 0.01);

		// Zweite passende Änderung innerhalb des Fensters aktiviert Farming (insgesamt 100 Items * 50 = 5.000 Coins)
		tracker.recordItemGained("Weizen", 50, 50.0, t0 + 30_000L);
		assertEquals(FarmingSessionTracker.FarmingState.ACTIVE, tracker.getState(t0 + 30_000L));
		assertEquals(5_000.0, tracker.getMarketSellValueGained(), 0.01);
		// 5.000 Coins in 30 Sekunden = 600.000 Coins/Stunde
		assertEquals(600_000.0, tracker.getMarketSellCoinsPerHour(t0 + 30_000L), 1.0);

		// Nicht im Market verkaufbares Item (null Preis) erhöht niemals erfundenen Market-Wert
		tracker.recordItemGained("Spezial-Trophäe", 10, null, t0 + 40_000L);
		assertEquals(5_000.0, tracker.getMarketSellValueGained(), 0.01);

		// Nach >= 2,5 Minuten ohne neue Aktivität pausiert die Farming-Rate
		long afterPause = t0 + 40_000L + FarmingSessionTracker.INACTIVITY_PAUSE_MS + 1_000L;
		assertEquals(FarmingSessionTracker.FarmingState.PAUSED, tracker.getState(afterPause));
		assertEquals(0.0, tracker.getMarketSellCoinsPerHour(afterPause), 0.01);
	}
}
