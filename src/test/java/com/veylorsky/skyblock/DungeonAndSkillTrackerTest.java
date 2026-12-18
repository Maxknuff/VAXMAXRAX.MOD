package com.veylorsky.skyblock;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class DungeonAndSkillTrackerTest {
	@Test
	void recordsDungeonRunAndHistory(@TempDir Path tempDir) {
		DungeonTracker tracker = new DungeonTracker(tempDir);
		tracker.startRun("Schatten-Dungeon");
		tracker.updateBoss("Wächter der Tiefe", 0.55f);
		tracker.endRun(true);

		assertFalse(tracker.isRunActive());
		assertEquals(1, tracker.getRunHistory().size());
		DungeonTracker.DungeonRunRecord rec = tracker.getRunHistory().get(0);
		assertEquals("Schatten-Dungeon", rec.name());
		assertTrue(rec.victory());
		assertEquals("Wächter der Tiefe", rec.lastBossName());

		DungeonTracker reloaded = new DungeonTracker(tempDir);
		reloaded.loadHistory();
		assertEquals(1, reloaded.getRunHistory().size());
	}

	@Test
	void tracksSkillXpAndMenuUpdates() {
		SessionManager.getInstance().resetAll();
		SkillTracker skills = SkillTracker.getInstance();
		skills.resetSession();
		long t0 = 2_000_000L;
		skills.recordXpGain("Bergbau", 120.0, "60%", t0);
		skills.recordXpGain("Bergbau", 120.0, "62%", t0 + 10_000L);
		skills.recordFromSkillMenu("Bergbau", 18, 600.0, 1000.0, "+18% Abbau-Tempo");

		SkillTracker.SkillData data = skills.getLastActiveSkill();
		assertNotNull(data);
		assertEquals("Bergbau", data.name);
		assertEquals(18, data.level);
		assertEquals(0.6, data.getProgressFraction(), 0.01);
		assertEquals(86_400.0, data.getXpPerHour(t0 + 10_000L), 1.0);
	}

	@Test
	void slayerRequiresTwoRelatedSignalsAndExpiresOnInactivity() {
		SlayerAndQuestTracker slayer = SlayerAndQuestTracker.getInstance();
		slayer.reset();

		long t0 = 1_000_000L;
		// Einzelne Nachricht darf Tracker noch nicht aktivieren
		slayer.recordSignal("Zombie-Slayer Tier II", "Auftrag weiterhin aktiv: 4/20 Zombies", t0);
		assertFalse(slayer.hasObservedQuest(t0));
		assertTrue(slayer.isAwaitingConfirmation());

		// Völlig anderes Thema aktiviert keinen kombinierten Tracker
		slayer.recordSignal("Skelett-Slayer Tier I", "Skelett-Auftrag: 1/10 Skelette", t0 + 5_000L);
		assertFalse(slayer.hasObservedQuest(t0 + 5_000L));

		// Zweite passende Nachricht innerhalb des Zeitfensters aktiviert den Tracker
		slayer.recordSignal("Skelett-Slayer Tier I", "Skelett-Auftrag: 2/10 Skelette", t0 + 10_000L);
		assertTrue(slayer.hasObservedQuest(t0 + 10_000L));
		assertEquals("Skelett-Slayer Tier I", slayer.getActiveQuestName());

		// Abschluss aktualisiert Zähler
		slayer.recordQuestCompleted("Skelett-Slayer Tier I", t0 + 20_000L);
		assertEquals(1, slayer.getCompletedCount());

		// Nach langer Inaktivität automatischer Reset
		assertFalse(slayer.hasObservedQuest(t0 + 20_000L + SlayerAndQuestTracker.INACTIVITY_TIMEOUT_MS + 1_000L));
	}
}
