package com.veylorsky.config;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Zentrale, JSON-serialisierbare Konfigurationsstruktur der Veylor Skyblock Mod.
 */
public final class ModConfig {
	public int configVersion = 3;

	// Allgemein & Server-Erkennung
	public boolean modEnabled = true;
	public boolean onlyOnVeylorSkyblock = true;
	public boolean allowAllVeylorSubmodes = false;
	public List<String> veylorHosts = new ArrayList<>(List.of("veylor.net"));
	public boolean showServerStatusInGui = true;
	public boolean scoreboardDebugEnabled = false;

	// HUD & Design
	public boolean hudMasterEnabled = true;
	public boolean hideHudInF3 = true;
	public double hudBackgroundOpacity = 0.78;
	public String accentTheme = "CYAN_TURQUOISE";
	public boolean animationsEnabled = true;
	public boolean editorGridSnap = true;
	public int editorGridSize = 8;

	// Wirtschaft, Farming & Markt
	public boolean priceTrackingEnabled = true;
	public boolean autoScrapeMarketMenus = true;
	public boolean autoRecordItemwert = true;
	public boolean profitTrackerEnabled = true;
	public boolean farmingRateEnabled = true;
	public double farmingActivationThresholdCoins = 100_000.0;
	public int priceCacheMaxAgeHours = 72;

	// Dungeons, Bosse & obere Statusanzeigen
	public boolean dungeonTrackerEnabled = true;
	public boolean autoStartDungeonTimer = true;
	public boolean bossBarTrackingEnabled = true;
	public boolean recordDungeonHistory = true;
	public boolean hotbarTrackingEnabled = true;

	// Mines, Trash, Miner-Makro & Automatisierung
	public boolean minesAutoDepositEnabled = true;
	public boolean minesAutoTrashEnabled = true;
	public boolean mouseLockFeatureEnabled = true;
	public boolean autoEquipEnderdragonOnHome = true;
	public String homeAutoEquipPetName = "Enderdrache";

	// Automatisches Miner-Makro — Feste Startposition (Spieler-Fußhöhe & Abbauhöhe strikt getrennt)
	public boolean minerMacroEnabled = true;
	public double minerStartX = 1537.5;
	public double minerStartY = 85.0; // Spieler-Fußhöhe (Ebene 1)
	public double minerStartZ = 1.5;
	public int minerMiningY = 84;     // Erste abzubauende Blockhöhe (Ebene 1)
	public String minerOrientation = "SOUTH";

	// Fest definiertes Miner-Feld (Standard: Veylor X=1536..1580, Z=0..44, inklusive Grenzen)
	public int minerFieldWidth = 45;
	public int minerFieldLength = 45;
	public int minerCellSize = 3;
	public int minerLayerDropBlocks = 3;
	public int minerOriginX = 1536;
	public int minerOriginZ = 0;
	public int minerStepDelayTicks = 2;
	public int minerMineTimeoutTicks = 120;
	public boolean minerAutoDescend = true;
	public int minerMaxLayers = 10; // 0 = unbegrenzt
	public boolean minerAutoPauseOnProblem = true;
	public double minerSafeBoundsMargin = 2.0;

	// Skills, Insel, Pets & Slayer/Quests
	public boolean skillTrackerEnabled = true;
	public boolean slayerTrackerEnabled = true;
	public boolean petTrackerEnabled = true;
	public boolean showXpPerHour = true;
	public int islandTargetLevel = 0; // 0 = automatisch nächstes Level (aktuell + 1)

	// Inventar, Tooltips & Item-Schutz
	public boolean enhancedTooltipsEnabled = true;
	public boolean showBazaarPricesInTooltip = true;
	public boolean showAhPricesInTooltip = true;
	public boolean showItemwertInTooltip = true;
	public boolean showStackTotalInTooltip = true;
	public boolean inventorySearchBarEnabled = true;
	public boolean inventoryValueOverlayEnabled = true;
	public boolean quickActionButtonsEnabled = true;
	public boolean itemLockEnabled = true;
	public Set<String> lockedItemFingerprints = new LinkedHashSet<>();

	// Chat & Shortcuts
	public boolean chatCompactDuplicates = true;
	public boolean chatTimestamps = false;
	public boolean chatHideEmptyLines = true;
	public boolean chatHideSpamAds = false;
	public boolean quickMenuEnabled = true;

	// HUD-Widgets
	public Map<String, HudWidgetConfig> widgets = defaultWidgets();

	public static Map<String, HudWidgetConfig> defaultWidgets() {
		Map<String, HudWidgetConfig> map = new LinkedHashMap<>();
		map.put("skyblock_status", new HudWidgetConfig(true, 0.015, 0.025, 1.0));
		map.put("player_stats", new HudWidgetConfig(true, 0.015, 0.165, 1.0));
		map.put("skills_xp", new HudWidgetConfig(true, 0.015, 0.285, 1.0));
		map.put("mining_progress", new HudWidgetConfig(true, 0.015, 0.395, 1.0));
		map.put("top_status", new HudWidgetConfig(true, 0.36, 0.025, 1.0));
		map.put("dungeon_boss", new HudWidgetConfig(true, 0.36, 0.145, 1.0));
		map.put("economy_profit", new HudWidgetConfig(true, 0.76, 0.025, 1.0));
		map.put("slayer_quests", new HudWidgetConfig(true, 0.76, 0.165, 1.0));
		map.put("miner_macro", new HudWidgetConfig(true, 0.76, 0.285, 1.0));
		return map;
	}

	public HudWidgetConfig getWidget(String id) {
		HudWidgetConfig cfg = widgets.get(id);
		if (cfg == null) {
			cfg = defaultWidgets().getOrDefault(id, new HudWidgetConfig());
			widgets.put(id, cfg);
		}
		cfg.clampValues();
		return cfg;
	}

	public void ensureDefaults() {
		if (veylorHosts == null || veylorHosts.isEmpty()) {
			veylorHosts = new ArrayList<>(List.of("veylor.net"));
		}
		if (lockedItemFingerprints == null) {
			lockedItemFingerprints = new LinkedHashSet<>();
		}
		if (widgets == null) {
			widgets = defaultWidgets();
		} else {
			for (Map.Entry<String, HudWidgetConfig> def : defaultWidgets().entrySet()) {
				widgets.putIfAbsent(def.getKey(), def.getValue().copy());
			}
			widgets.values().forEach(HudWidgetConfig::clampValues);
		}
		hudBackgroundOpacity = Math.max(0.15, Math.min(1.0, hudBackgroundOpacity));
		editorGridSize = Math.max(4, Math.min(32, editorGridSize));
		priceCacheMaxAgeHours = Math.max(1, Math.min(720, priceCacheMaxAgeHours));
		farmingActivationThresholdCoins = Math.max(0.0, Math.min(10_000_000.0, farmingActivationThresholdCoins));
		if (homeAutoEquipPetName == null || homeAutoEquipPetName.isBlank()) {
			homeAutoEquipPetName = "Enderdrache";
		}
		minerCellSize = Math.max(1, Math.min(9, minerCellSize));
		if (minerCellSize % 2 == 0) {
			minerCellSize = Math.max(1, minerCellSize - 1);
		}
		minerFieldWidth = Math.max(minerCellSize, Math.min(99, minerFieldWidth));
		minerFieldLength = Math.max(minerCellSize, Math.min(99, minerFieldLength));
		if (minerFieldWidth % minerCellSize != 0) {
			minerFieldWidth = Math.max(minerCellSize, (minerFieldWidth / minerCellSize) * minerCellSize);
		}
		if (minerFieldLength % minerCellSize != 0) {
			minerFieldLength = Math.max(minerCellSize, (minerFieldLength / minerCellSize) * minerCellSize);
		}
		if (minerOrientation == null || minerOrientation.isBlank()) {
			minerOrientation = "SOUTH";
		}
		if (!Double.isFinite(minerStartX)) {
			minerStartX = 1537.5;
		}
		if (!Double.isFinite(minerStartY)) {
			minerStartY = 85.0;
		}
		if (!Double.isFinite(minerStartZ)) {
			minerStartZ = 1.5;
		}
		minerLayerDropBlocks = Math.max(1, Math.min(9, minerLayerDropBlocks));
		minerStepDelayTicks = Math.max(0, Math.min(20, minerStepDelayTicks));
		minerMineTimeoutTicks = Math.max(40, Math.min(600, minerMineTimeoutTicks));
		minerMaxLayers = Math.max(0, Math.min(128, minerMaxLayers));
		minerSafeBoundsMargin = Math.max(0.5, Math.min(8.0, minerSafeBoundsMargin));
	}
}
