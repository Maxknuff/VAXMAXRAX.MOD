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
	void detectsOnlyTrashMenusAndRejectsMinesChestsAndForeignContainers() {
		assertTrue(MinesDepositRules.isTrashMenuTitle("mülleimer"));
		assertTrue(MinesDepositRules.isTrashMenuTitle("server trash"));
		assertTrue(MinesDepositRules.isTrashMenuTitle("mines mülleimer"));
		assertTrue(MinesDepositRules.isTrashMenuTitle("abfall"));
		assertTrue(MinesDepositRules.isTrashMenuTitle("bin"));

		// Mines-Truhen, Lager, Basar, AH, Enderchest und Rucksack dürfen NIEMALS als Trash erkannt werden
		assertFalse(MinesDepositRules.isTrashMenuTitle("mines einlagerung"));
		assertFalse(MinesDepositRules.isTrashMenuTitle("mine lager"));
		assertFalse(MinesDepositRules.isTrashMenuTitle("steinbruch truhe"));
		assertFalse(MinesDepositRules.isTrashMenuTitle("lager"));
		assertFalse(MinesDepositRules.isTrashMenuTitle("mines"));
		assertFalse(MinesDepositRules.isTrashMenuTitle("basar"));
		assertFalse(MinesDepositRules.isTrashMenuTitle("endertruhe"));
		assertFalse(MinesDepositRules.isTrashMenuTitle("rucksack"));
		assertFalse(MinesDepositRules.isTrashMenuTitle("auktionshaus"));
		assertFalse(MinesDepositRules.isTrashMenuTitle("combiner"));

		assertTrue(MinesDepositRules.isTrashUiControlLabel("bestätigen"));
		assertTrue(MinesDepositRules.isTrashUiControlLabel("mülleimer leeren"));
		assertFalse(MinesDepositRules.isTrashUiControlLabel("cobblestone"));
	}
}
