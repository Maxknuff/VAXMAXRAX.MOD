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
		SkillTracker skills = SkillTracker.getInstance();
		skills.resetSession();
		skills.recordXpGain("Bergbau", 120.0, "60%");
		skills.recordFromSkillMenu("Bergbau", 18, 600.0, 1000.0, "+18% Abbau-Tempo");

		SkillTracker.SkillData data = skills.getLastActiveSkill();
		assertNotNull(data);
		assertEquals("Bergbau", data.name);
		assertEquals(18, data.level);
		assertEquals(0.6, data.getProgressFraction(), 0.01);
		assertTrue(data.getXpPerHour() > 0);
	}
}
