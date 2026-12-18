package com.veylorsky.skyblock;

import java.util.List;

/**
 * Zentrale, wartbare Referenztabelle aller bestätigten Veylor-Insel-Blockwerte.
 * Quelle: docs/VEYLOR_SERVER_KNOWLEDGE.md
 */
public final class IslandBlockValues {
	public record BlockValueEntry(String displayName, String registryHint, int value) {
	}

	public static final int DIAMOND_BLOCK_VALUE = 600;

	public static final List<BlockValueEntry> VALUES = List.of(
		new BlockValueEntry("Bruchstein", "minecraft:cobblestone", 1),
		new BlockValueEntry("Stein", "minecraft:stone", 1),
		new BlockValueEntry("Erde", "minecraft:dirt", 1),
		new BlockValueEntry("Stämme", "minecraft:*_log", 2),
		new BlockValueEntry("Bretter", "minecraft:*_planks", 2),
		new BlockValueEntry("Steinziegel", "minecraft:stone_bricks", 5),
		new BlockValueEntry("Eisenerz", "minecraft:iron_ore", 25),
		new BlockValueEntry("Diamanterz", "minecraft:diamond_ore", 100),
		new BlockValueEntry("Eisenblock", "minecraft:iron_block", 150),
		new BlockValueEntry("Goldblock", "minecraft:gold_block", 300),
		new BlockValueEntry("Diamantblock", "minecraft:diamond_block", DIAMOND_BLOCK_VALUE),
		new BlockValueEntry("Smaragdblock", "minecraft:emerald_block", 900),
		new BlockValueEntry("Spawner", "minecraft:spawner", 1_000),
		new BlockValueEntry("Netheritblock", "minecraft:netherite_block", 2_000),
		new BlockValueEntry("Leuchtfeuer", "minecraft:beacon", 5_000),
		new BlockValueEntry("Drachenei", "minecraft:dragon_egg", 10_000)
	);

	private IslandBlockValues() {
	}
}
