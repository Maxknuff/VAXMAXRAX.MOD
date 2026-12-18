package com.veylorsky.qol;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MinesDepositRulesTest {
	@Test
	void allowsOnlyCobblestoneDeepslateAndTuff() {
		assertTrue(MinesDepositRules.isAllowedDepositBlockId("minecraft:cobblestone"));
		assertTrue(MinesDepositRules.isAllowedDepositBlockId("minecraft:deepslate"));
		assertTrue(MinesDepositRules.isAllowedDepositBlockId("minecraft:tuff"));

		assertFalse(MinesDepositRules.isAllowedDepositBlockId("minecraft:stone"));
		assertFalse(MinesDepositRules.isAllowedDepositBlockId("minecraft:cobbled_deepslate"));
		assertFalse(MinesDepositRules.isAllowedDepositBlockId("minecraft:diamond_ore"));
		assertFalse(MinesDepositRules.isAllowedDepositBlockId("minecraft:emerald_block"));
		assertFalse(MinesDepositRules.isAllowedDepositBlockId(null));
	}

	@Test
	void detectsOnlyMinesDepositChestsAndRejectsForeignContainers() {
		assertTrue(MinesDepositRules.isMinesDepositTitle("mines einlagerung", false));
		assertTrue(MinesDepositRules.isMinesDepositTitle("mine lager", false));
		assertTrue(MinesDepositRules.isMinesDepositTitle("steinbruch truhe", false));
		assertTrue(MinesDepositRules.isMinesDepositTitle("lager", true));
		assertTrue(MinesDepositRules.isMinesDepositTitle("mines", true));

		// Ohne /mines kein blindes Auslösen in generischem "lager"
		assertFalse(MinesDepositRules.isMinesDepositTitle("lager", false));
		// Niemals Basar/AH/Enderchest/Rucksack/Shop anfassen
		assertFalse(MinesDepositRules.isMinesDepositTitle("basar", true));
		assertFalse(MinesDepositRules.isMinesDepositTitle("endertruhe", true));
		assertFalse(MinesDepositRules.isMinesDepositTitle("rucksack", true));
		assertFalse(MinesDepositRules.isMinesDepositTitle("auktionshaus", true));
		assertFalse(MinesDepositRules.isMinesDepositTitle("mines shop", true));
		assertFalse(MinesDepositRules.isMinesDepositTitle("truhe", false));
	}
}
