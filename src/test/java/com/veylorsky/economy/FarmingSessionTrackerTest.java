package com.veylorsky.economy;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FarmingSessionTrackerTest {
	@Test
	void activatesOnlyAfter100kThresholdAndIncludesCollectedValue() {
		FarmingSessionTracker tracker = FarmingSessionTracker.getInstance();
		tracker.resetSession();

		long t0 = 1_000_000L;
		// Einzelne Änderung darf keine aktive Farming-Rate starten
		tracker.recordItemGained("Weizen", 500, 50.0, t0);
		assertEquals(FarmingSessionTracker.FarmingState.AWAITING_ACTIVITY, tracker.getState(t0));
		assertEquals(0.0, tracker.getMarketSellCoinsPerHour(t0 + 10_000L), 0.01);

		// Zweite Änderung (insgesamt 25.000 Coins < 100.000): Farming aktiv, aber Anzeige/Rate bleibt unter 100k inaktiv
		tracker.recordItemGained("Weizen", 400, 50.0, t0 + 30_000L); // +20.000 -> 45.000
		assertEquals(FarmingSessionTracker.FarmingState.ACTIVE, tracker.getState(t0 + 30_000L));
		assertFalse(tracker.isThresholdReached(FarmingSessionTracker.DEFAULT_ACTIVATION_THRESHOLD_COINS));
		assertEquals(0.0, tracker.getMarketSellCoinsPerHour(t0 + 30_000L), 0.01);

		// Nicht im Market verkaufbares Item (null Preis) erhöht niemals erfundenen Market-Wert
		tracker.recordItemGained("Spezial-Trophäe", 10, null, t0 + 60_000L);
		assertEquals(25_000.0 + 20_000.0, tracker.getMarketSellValueGained(), 0.01);

		// Kontinuierlich weiter gefarmt bis 20 Minuten (1200s): Rest auf genau 100.000 Coins gesammelt
		for (int m = 2; m < 20; m += 2) {
			tracker.recordItemGained("Weizen", 50, 50.0, t0 + m * 60_000L); // je +2.500 -> +22.500 (67.500)
		}
		assertEquals(67_500.0, tracker.getMarketSellValueGained(), 0.01);
		assertEquals(0.0, tracker.getMarketSellCoinsPerHour(t0 + 19 * 60_000L), 0.01);

		// Bei Minute 20 (t0 + 1.200s): weitere 650 Items * 50 = 32.500 -> exakt 100.000 Coins!
		long t20Min = t0 + 1_200_000L;
		tracker.recordItemGained("Weizen", 650, 50.0, t20Min);
		assertEquals(100_000.0, tracker.getMarketSellValueGained(), 0.01);
		assertTrue(tracker.isThresholdReached(FarmingSessionTracker.DEFAULT_ACTIVATION_THRESHOLD_COINS));
		// 100.000 Coins / 1200s * 3600s = 300.000 Coins/Stunde (die ersten 100k zählen voll mit!)
		assertEquals(300_000.0, tracker.getMarketSellCoinsPerHour(t20Min), 1.0);

		// Nach >= 2,5 Minuten ohne neue Aktivität pausiert die Farming-Rate
		long afterPause = t20Min + FarmingSessionTracker.INACTIVITY_PAUSE_MS + 1_000L;
		assertEquals(FarmingSessionTracker.FarmingState.PAUSED, tracker.getState(afterPause));
		assertEquals(0.0, tracker.getMarketSellCoinsPerHour(afterPause), 0.01);
	}

	@Test
	void supportsConfigurableLowerThreshold() {
		FarmingSessionTracker tracker = FarmingSessionTracker.getInstance();
		tracker.resetSession();
		long t0 = 2_000_000L;
		tracker.recordItemGained("Weizen", 50, 50.0, t0);
		tracker.recordItemGained("Weizen", 50, 50.0, t0 + 30_000L);
		// Mit 0-Schwelle sofort 5.000 / 30s * 3600 = 600.000/h, mit 100k-Schwelle noch 0
		assertEquals(600_000.0, tracker.getMarketSellCoinsPerHour(t0 + 30_000L, 0.0), 1.0);
		assertEquals(0.0, tracker.getMarketSellCoinsPerHour(t0 + 30_000L, 100_000.0), 0.01);
	}
}
