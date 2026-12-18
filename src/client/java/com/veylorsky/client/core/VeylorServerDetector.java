package com.veylorsky.client.core;

import com.veylorsky.config.ConfigManager;
import com.veylorsky.config.ModConfig;
import com.veylorsky.core.ServerMode;
import com.veylorsky.core.VeylorServerEvaluator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;

import java.util.List;

/**
 * Erkennt zuverlässig, ob der Spieler aktuell auf Veylor.NET (speziell SkyBlock / Dungeon) spielt.
 * Aktualisiert den Zustand gedrosselt über {@link LiveGameDataTracker}, nicht pro Render-Frame.
 */
public final class VeylorServerDetector {
	private static final VeylorServerDetector INSTANCE = new VeylorServerDetector();

	private ServerMode currentMode = ServerMode.OFFLINE;
	private String currentServerAddress = "";
	private String recentChatOrTitleHint = "";
	private long hintTimestampMs = 0L;

	public static VeylorServerDetector getInstance() {
		return INSTANCE;
	}

	public void updateHint(String hint) {
		if (hint != null && !hint.isBlank()) {
			this.recentChatOrTitleHint = hint;
			this.hintTimestampMs = System.currentTimeMillis();
		}
	}

	public void reset() {
		this.currentMode = ServerMode.OFFLINE;
		this.currentServerAddress = "";
		this.recentChatOrTitleHint = "";
		this.hintTimestampMs = 0L;
	}

	public void refresh(
		String scoreboardTitle,
		List<String> scoreboardLines,
		String tabHeader,
		String tabFooter
	) {
		Minecraft mc = Minecraft.getInstance();
		boolean connected = mc.getConnection() != null && mc.level != null;
		boolean localSingleplayer = mc.hasSingleplayerServer();
		ServerData serverData = mc.getCurrentServer();
		this.currentServerAddress = serverData != null ? serverData.ip : "";

		if (System.currentTimeMillis() - hintTimestampMs > 30_000L) {
			recentChatOrTitleHint = "";
		}

		ModConfig cfg = ConfigManager.getInstance().getConfig();
		this.currentMode = VeylorServerEvaluator.detectMode(
			connected,
			localSingleplayer,
			currentServerAddress,
			cfg.veylorHosts,
			scoreboardTitle,
			scoreboardLines,
			tabHeader,
			tabFooter,
			recentChatOrTitleHint
		);
	}

	public ServerMode getCurrentMode() {
		return currentMode;
	}

	public String getCurrentServerAddress() {
		return currentServerAddress;
	}

	public boolean isOnVeylor() {
		return currentMode.isOnVeylor();
	}

	public boolean isInSkyBlock() {
		return currentMode.isSkyblockContext();
	}

	/**
	 * Prüft gemäß Konfiguration, ob serverabhängige SkyBlock-Features aktuell aktiv sein dürfen.
	 */
	public boolean areServerFeaturesActive() {
		ModConfig cfg = ConfigManager.getInstance().getConfig();
		if (!cfg.modEnabled) {
			return false;
		}
		if (!cfg.onlyOnVeylorSkyblock) {
			return Minecraft.getInstance().level != null;
		}
		if (cfg.allowAllVeylorSubmodes) {
			return currentMode.isOnVeylor();
		}
		return currentMode.isSkyblockContext();
	}
}
