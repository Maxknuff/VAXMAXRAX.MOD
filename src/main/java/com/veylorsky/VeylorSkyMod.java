package com.veylorsky;

import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Gemeinsamer Mod-Einstiegspunkt für die Veylor Skyblock Mod.
 * Alle Client-Systeme (HUD, GUI, Parser, Economy) werden über {@code VeylorSkyClient} initialisiert.
 */
public final class VeylorSkyMod implements ModInitializer {
	public static final String MOD_ID = "veylorsky";
	public static final String MOD_NAME = "Veylor Skyblock Mod";
	public static final String MOD_VERSION = "1.0.0";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_NAME);

	@Override
	public void onInitialize() {
		LOGGER.info("{} v{} initialisiert.", MOD_NAME, MOD_VERSION);
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
