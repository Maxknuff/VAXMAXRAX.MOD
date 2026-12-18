package com.veylorsky.skyblock;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class IslandLevelCalculatorTest {
	@Test
	void computesExactIslandLevelRequiredValueAndDiamondBlocks() {
		assertEquals(0, IslandLevelCalculator.calculateLevelFromValue(0));
		assertEquals(0, IslandLevelCalculator.calculateLevelFromValue(99));
		assertEquals(5, IslandLevelCalculator.calculateLevelFromValue(2_500));
		assertEquals(25, IslandLevelCalculator.calculateLevelFromValue(62_500));
		assertEquals(50, IslandLevelCalculator.calculateLevelFromValue(250_000));
		assertEquals(100, IslandLevelCalculator.calculateLevelFromValue(1_000_000));

		assertEquals(2_500.0, IslandLevelCalculator.requiredValueForLevel(5), 0.01);
		assertEquals(62_500.0, IslandLevelCalculator.requiredValueForLevel(25), 0.01);
		assertEquals(250_000.0, IslandLevelCalculator.requiredValueForLevel(50), 0.01);
		assertEquals(1_000_000.0, IslandLevelCalculator.requiredValueForLevel(100), 0.01);

		IslandLevelCalculator calc = IslandLevelCalculator.getInstance();
		calc.reset();

		// 220.000 Inselwert -> Level 46, Ziel 50 (250.000) -> 30.000 fehlend -> exakt 50 Diamantblöcke
		calc.updateFromChat(null, 220_000.0, "/is level");
		IslandLevelCalculator.ProgressReport report = calc.computeReport(50);
		assertEquals(46, report.currentLevel());
		assertEquals(220_000.0, report.currentValue(), 0.01);
		assertEquals(50, report.targetLevel());
		assertEquals(250_000.0, report.targetRequiredValue(), 0.01);
		assertEquals(30_000.0, report.missingValue(), 0.01);
		assertEquals(50L, report.requiredDiamondBlocks());

		// Wenn nur das Level ohne echten Wert vorliegt, wird kein falscher Inselwert erfunden
		calc.reset();
		calc.updateFromScoreboard(49.0, null);
		IslandLevelCalculator.ProgressReport lvlOnly = calc.computeReport(0);
		assertEquals(49, lvlOnly.currentLevel());
		assertEquals(50, lvlOnly.targetLevel());
		assertNull(lvlOnly.currentValue());
		assertNull(lvlOnly.missingValue());
		assertNull(lvlOnly.requiredDiamondBlocks());
	}

	@Test
	void exposesAllConfirmedBlockValues() {
		assertEquals(16, IslandBlockValues.VALUES.size());
		assertTrue(IslandBlockValues.VALUES.stream().anyMatch(e -> e.displayName().equals("Bruchstein") && e.value() == 1));
		assertTrue(IslandBlockValues.VALUES.stream().anyMatch(e -> e.displayName().equals("Diamantblock") && e.value() == 600));
		assertTrue(IslandBlockValues.VALUES.stream().anyMatch(e -> e.displayName().equals("Spawner") && e.value() == 1000));
		assertTrue(IslandBlockValues.VALUES.stream().anyMatch(e -> e.displayName().equals("Drachenei") && e.value() == 10000));
	}
}
