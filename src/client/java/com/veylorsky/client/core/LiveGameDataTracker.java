package com.veylorsky.client.core;

import com.veylorsky.VeylorSkyMod;
import com.veylorsky.client.economy.ItemVariantHelper;
import com.veylorsky.client.mixin.BossHealthOverlayAccessor;
import com.veylorsky.client.mixin.PlayerTabOverlayAccessor;
import com.veylorsky.client.miner.MinerMacroController;
import com.veylorsky.client.qol.HomePetAutoEquipManager;
import com.veylorsky.client.qol.MouseLockManager;
import com.veylorsky.config.ConfigManager;
import com.veylorsky.config.ModConfig;
import com.veylorsky.core.ServerMode;
import com.veylorsky.economy.FarmingSessionTracker;
import com.veylorsky.economy.PriceCache;
import com.veylorsky.economy.PriceEntry;
import com.veylorsky.economy.ProfitTracker;
import com.veylorsky.parser.ActionBarParser;
import com.veylorsky.parser.BossBarClassifier;
import com.veylorsky.parser.ChatMessageParser;
import com.veylorsky.parser.ScoreboardParser;
import com.veylorsky.skyblock.DungeonContextEvaluator;
import com.veylorsky.skyblock.DungeonTracker;
import com.veylorsky.skyblock.IslandLevelCalculator;
import com.veylorsky.skyblock.PetTracker;
import com.veylorsky.skyblock.SessionManager;
import com.veylorsky.skyblock.SkillTracker;
import com.veylorsky.skyblock.SlayerAndQuestTracker;
import com.veylorsky.util.GermanNumberParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.numbers.BlankFormat;
import net.minecraft.network.chat.numbers.FixedFormat;
import net.minecraft.network.chat.numbers.NumberFormat;
import net.minecraft.network.chat.numbers.StyledFormat;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Zentrale Sammelstelle für alle Echtzeitdaten aus Scoreboard, Tablist, BossBar, Hotbar/ActionBar, Chat und Inventar.
 * Liest Scoreboard-Daten sowohl über {@code Hud.displayScoreboardSidebar} als auch über Scoreboard-Pakete
 * und periodische Ticks aus, um jede serverseitige Änderung sofort und zuverlässig zu erfassen.
 */
public final class LiveGameDataTracker {
	public record ScoreboardLineDebug(
		int index,
		String owner,
		int scoreValue,
		String teamName,
		String leftText,
		String formatType,
		String rightText,
		String combinedLine
	) {
	}

	public record ScoreboardDiagnosticSnapshot(
		long timestampMs,
		String sourceSlot,
		String objectiveName,
		String rawTitle,
		List<ScoreboardLineDebug> lines,
		Double parsedCoins,
		Double parsedBank,
		String parsedLocation,
		String coinReason,
		String lastPacketEvent
	) {
		public static final ScoreboardDiagnosticSnapshot EMPTY = new ScoreboardDiagnosticSnapshot(
			0L, "-", "-", "", List.of(), null, null, "", "Noch kein Scoreboard empfangen", "-"
		);
	}

	private static final LiveGameDataTracker INSTANCE = new LiveGameDataTracker();

	private int tickCounter = 0;
	private boolean scoreboardDirty = false;
	private String lastPacketEvent = "-";
	private String lastLoggedDiagnosticSignature = "";

	// Scoreboard & Tablist
	private ScoreboardParser.ParsedScoreboard scoreboardData = ScoreboardParser.ParsedScoreboard.EMPTY;
	private List<String> rawScoreboardLines = List.of();
	private Objective lastRenderedSidebarObjective = null;
	private ScoreboardDiagnosticSnapshot diagnosticSnapshot = ScoreboardDiagnosticSnapshot.EMPTY;
	private String tabHeader = "";
	private String tabFooter = "";
	private int playerPingMs = -1;

	// Hotbar / ActionBar Daten (inkl. originaler Textkomponenten für Resource-Pack-Fonts)
	private Double liveHealth = null;
	private Double liveMaxHealth = null;
	private Double liveDefense = null;
	private Double liveMana = null;
	private Double liveMaxMana = null;
	private String hotbarExtraStatus = "";
	private Component hotbarExtraComponent = Component.empty();
	private Double lastPetXpGain = null;
	private Double hotbarMiningPercent = null;
	private long lastActionBarStatsMs = 0L;
	private long lastHotbarExtraMs = 0L;
	private long lastHotbarMiningMs = 0L;

	// Klassifizierte BossBar-Statusanzeigen (inkl. originaler Components für Resource-Pack-Support)
	private BossBarClassifier.ClassifiedBar activePetBar = null;
	private Component activePetComponent = Component.empty();
	private BossBarClassifier.ClassifiedBar activeMiningBar = null;
	private Component activeMiningComponent = Component.empty();
	private BossBarClassifier.ClassifiedBar activeServerStatusBar = null;
	private Component activeServerStatusComponent = Component.empty();
	private final List<BossBarClassifier.ClassifiedBar> otherStatusBars = new ArrayList<>();
	private final List<Component> otherStatusComponents = new ArrayList<>();

	// Inventar-Wert (aus realen, varianten-genauen PriceCache-Daten — unverändert stabil!)
	private double inventoryRealValue = 0.0;
	private int inventoryPricedItemsCount = 0;

	// Farming-Inventar-Delta (strikt ohne Kontostand-/Lobby-Fehler)
	private final Map<String, Integer> lastInventoryCounts = new HashMap<>();
	private final Map<String, String[]> lastInventoryMeta = new HashMap<>();
	private boolean inventoryBaselineReady = false;
	private boolean wasContainerScreenOpen = false;
	private ServerMode previousServerMode = ServerMode.OFFLINE;
	private String previousDimensionId = "";
	private long farmingGraceUntilMs = 0L;

	// Duplikat-Schutz für ActionBar-Pakete & Pet-Scanner
	private String lastActionBarRaw = "";
	private long lastActionBarRawMs = 0L;
	private final PetEntityScanner petScanner = new PetEntityScanner();

	public static LiveGameDataTracker getInstance() {
		return INSTANCE;
	}

	public void onScoreboardPacketUpdated(String packetTag) {
		this.scoreboardDirty = true;
		this.lastPacketEvent = packetTag != null ? packetTag : "-";
	}

	public void onSidebarObjectiveRendered(Objective objective) {
		if (objective == null) {
			return;
		}
		boolean changedObjective = this.lastRenderedSidebarObjective != objective;
		this.lastRenderedSidebarObjective = objective;
		if (changedObjective || scoreboardDirty) {
			Minecraft mc = Minecraft.getInstance();
			if (mc.level != null && mc.player != null) {
				readScoreboardFromObjective(objective.getScoreboard(), objective, "Hud.displayScoreboardSidebar");
				scoreboardDirty = false;
			}
		}
	}

	public void onClientTick(Minecraft mc) {
		MouseLockManager.getInstance().onClientTick(mc);
		if (mc.level == null || mc.player == null) {
			return;
		}
		HomePetAutoEquipManager.getInstance().onClientTick(mc, petScanner);
		tickCounter++;
		if (scoreboardDirty || tickCounter % 5 == 0) {
			readScoreboard(mc);
			scoreboardDirty = false;
		}
		if (tickCounter % 5 != 0) {
			return;
		}

		readTabList(mc);
		VeylorServerDetector.getInstance().refresh(
			scoreboardData.title(),
			rawScoreboardLines,
			tabHeader,
			tabFooter
		);
		long now = System.currentTimeMillis();
		readBossBars(mc);
		computeInventoryValue(mc);
		trackFarmingAndCoinDeltas(mc, now);
		if (tickCounter % 20 == 0 && ConfigManager.getInstance().getConfig().petTrackerEnabled
			&& VeylorServerDetector.getInstance().areServerFeaturesActive()) {
			petScanner.scan(mc, false);
		}
		SessionManager.getInstance().checkInactivityTimeout(now);
		FarmingSessionTracker.getInstance().tick(now);
		SlayerAndQuestTracker.getInstance().expireIfInactive(now);

		if (tickCounter % 200 == 0) {
			PriceCache.getInstance().saveIfDirty();
		}
	}

	/**
	 * Startet eine komplette Mess-Session (XP, Coins, Farming-Rate) mit sekundengenauer Startzeit.
	 */
	public void startFullSession() {
		long now = System.currentTimeMillis();
		SessionManager.getInstance().startSession(now);
		SkillTracker.getInstance().resetSessionCountersKeepLevels(now);
		ProfitTracker.getInstance().resetSession();
		FarmingSessionTracker.getInstance().resetSession();
		Minecraft mc = Minecraft.getInstance();
		if (mc != null && mc.player != null) {
			snapshotInventoryForFarming(mc, true);
		}
	}

	public void endFullSession() {
		SessionManager.getInstance().endSession(false, System.currentTimeMillis());
	}

	public boolean refreshPetNow(Minecraft mc) {
		return petScanner.scan(mc, true);
	}

	public void onDisconnect() {
		tickCounter = 0;
		scoreboardDirty = false;
		lastPacketEvent = "-";
		lastLoggedDiagnosticSignature = "";
		lastRenderedSidebarObjective = null;
		scoreboardData = ScoreboardParser.ParsedScoreboard.EMPTY;
		rawScoreboardLines = List.of();
		diagnosticSnapshot = ScoreboardDiagnosticSnapshot.EMPTY;
		tabHeader = "";
		tabFooter = "";
		playerPingMs = -1;
		liveHealth = null;
		liveMaxHealth = null;
		liveDefense = null;
		liveMana = null;
		liveMaxMana = null;
		hotbarExtraStatus = "";
		hotbarExtraComponent = Component.empty();
		lastPetXpGain = null;
		hotbarMiningPercent = null;
		activePetBar = null;
		activePetComponent = Component.empty();
		activeMiningBar = null;
		activeMiningComponent = Component.empty();
		activeServerStatusBar = null;
		activeServerStatusComponent = Component.empty();
		otherStatusBars.clear();
		otherStatusComponents.clear();
		inventoryRealValue = 0.0;
		inventoryPricedItemsCount = 0;
		lastInventoryCounts.clear();
		lastInventoryMeta.clear();
		inventoryBaselineReady = false;
		wasContainerScreenOpen = false;
		previousServerMode = ServerMode.OFFLINE;
		previousDimensionId = "";
		farmingGraceUntilMs = 0L;
		lastActionBarRaw = "";
		lastActionBarRawMs = 0L;
		petScanner.reset();
		MinerMacroController.getInstance().onDisconnect();
		HomePetAutoEquipManager.getInstance().reset();
		MouseLockManager.getInstance().unlock(Minecraft.getInstance(), true);
		PetTracker.getInstance().clear();
		IslandLevelCalculator.getInstance().reset();
		SessionManager.getInstance().resetAll();
		FarmingSessionTracker.getInstance().resetSession();
		VeylorServerDetector.getInstance().reset();
		SlayerAndQuestTracker.getInstance().reset();
		PriceCache.getInstance().saveIfDirty();
	}

	public void onActionBarReceived(Component message) {
		if (message == null) {
			return;
		}
		ModConfig cfg = ConfigManager.getInstance().getConfig();
		if (!cfg.modEnabled || !cfg.hotbarTrackingEnabled) {
			return;
		}

		String raw = message.getString();
		long now = System.currentTimeMillis();
		if (raw.equals(lastActionBarRaw) && (now - lastActionBarRawMs) < 60L) {
			return;
		}
		lastActionBarRaw = raw;
		lastActionBarRawMs = now;
		ActionBarParser.ParsedActionBar parsed = ActionBarParser.parse(raw);

		if (parsed.health() != null && parsed.maxHealth() != null) {
			this.liveHealth = parsed.health();
			this.liveMaxHealth = parsed.maxHealth();
			this.lastActionBarStatsMs = now;
		}
		if (parsed.defense() != null) {
			this.liveDefense = parsed.defense();
			this.lastActionBarStatsMs = now;
		}
		if (parsed.mana() != null && parsed.maxMana() != null) {
			this.liveMana = parsed.mana();
			this.liveMaxMana = parsed.maxMana();
			this.lastActionBarStatsMs = now;
		}

		if (parsed.extraStatusText() != null && !parsed.extraStatusText().isBlank()) {
			this.hotbarExtraStatus = parsed.extraStatusText();
			this.hotbarExtraComponent = message.copy();
			this.lastHotbarExtraMs = now;
		}
		if (parsed.petXpGain() != null) {
			this.lastPetXpGain = parsed.petXpGain();
			this.lastHotbarExtraMs = now;
		}
		if (parsed.miningPercent() != null) {
			this.hotbarMiningPercent = parsed.miningPercent();
			this.lastHotbarMiningMs = now;
		}

		boolean serverActive = VeylorServerDetector.getInstance().areServerFeaturesActive();
		if (serverActive && cfg.skillTrackerEnabled && parsed.skillName() != null && parsed.skillXpGain() != null) {
			SkillTracker.getInstance().recordXpGain(parsed.skillName(), parsed.skillXpGain(), parsed.skillProgressText(), now);
		}
		if (serverActive && cfg.profitTrackerEnabled && parsed.coinGain() != null && parsed.coinGain() > 0) {
			ProfitTracker.getInstance().recordIncome(parsed.coinGain(), parsed.coinSource(), GermanNumberParser.stripFormatting(raw));
		}
	}

	public void onTitleReceived(Component title) {
		if (title == null) {
			return;
		}
		String clean = GermanNumberParser.stripFormatting(title.getString());
		if (clean.isEmpty()) {
			return;
		}
		VeylorServerDetector.getInstance().updateHint(clean);

		ModConfig cfg = ConfigManager.getInstance().getConfig();
		if (!cfg.dungeonTrackerEnabled || !VeylorServerDetector.getInstance().isOnVeylor()) {
			return;
		}
		if (DungeonContextEvaluator.isNonDungeonServerEvent(clean)) {
			return;
		}
		String lower = clean.toLowerCase(Locale.ROOT);
		if (DungeonContextEvaluator.isExplicitDungeonStartMessage(clean)) {
			if (cfg.autoStartDungeonTimer && !DungeonTracker.getInstance().isRunActive()) {
				DungeonTracker.getInstance().startRun(clean, true);
			}
		} else if ((lower.contains("dungeon") || lower.contains("boss-arena") || lower.contains("boss arena"))
			&& (lower.contains("abgeschlossen") || lower.contains("sieg"))) {
			DungeonTracker.getInstance().endRun(true);
		} else if ((lower.contains("dungeon") || lower.contains("boss-arena") || lower.contains("boss arena"))
			&& (lower.contains("fehlgeschlagen") || lower.contains("niederlage"))) {
			DungeonTracker.getInstance().endRun(false);
		}
	}

	public void onSystemGameMessage(Component message) {
		processChatMessage(message, false);
	}

	public void onPlayerChatMessage(Component message) {
		processChatMessage(message, true);
	}

	private void processChatMessage(Component message, boolean isPlayerChat) {
		if (message == null) {
			return;
		}
		String clean = GermanNumberParser.stripFormatting(message.getString());
		if (clean.isEmpty()) {
			return;
		}

		String lower = GermanNumberParser.normalizeStyledUnicode(clean).toLowerCase(Locale.ROOT);
		if (!isPlayerChat && (lower.contains("skyblock") || lower.contains("insel") || lower.contains("dungeon") || lower.contains("veylor"))) {
			VeylorServerDetector.getInstance().updateHint(clean);
		}

		ModConfig cfg = ConfigManager.getInstance().getConfig();
		if (!cfg.modEnabled || !VeylorServerDetector.getInstance().areServerFeaturesActive()) {
			return;
		}

		// Spieler-Chat-Nachrichten dürfen keine Server-Events (Slayer, Profit, Dungeon, Mine-Reset) fälschlich auslösen
		if (isPlayerChat) {
			return;
		}

		MinerMacroController.getInstance().onSystemMessage(message.getString());

		ChatMessageParser.ParsedChatEvent event = ChatMessageParser.parse(clean);
		switch (event.type()) {
			case ITEMWERT_RESULT -> {
				if (cfg.priceTrackingEnabled && cfg.autoRecordItemwert && event.amount() != null) {
					PriceCache.getInstance().recordItemwert("", event.subject(), "", event.amount());
				}
			}
			case COIN_INCOME -> {
				if (cfg.profitTrackerEnabled && event.amount() != null) {
					ProfitTracker.getInstance().recordIncome(event.amount(), event.subject(), event.detail());
				}
			}
			case COIN_EXPENSE -> {
				if (cfg.profitTrackerEnabled && event.amount() != null) {
					ProfitTracker.getInstance().recordExpense(event.amount(), event.subject(), event.detail());
				}
			}
			case ISLAND_LEVEL_INFO -> IslandLevelCalculator.getInstance().updateFromChat(event.level(), event.amount(), clean);
			case PET_SUMMON -> {
				if (cfg.petTrackerEnabled) {
					PetTracker.PetInfo parsed = PetTracker.parsePetText(event.subject(), null, "Chat");
					if (parsed != null) {
						Integer lvl = event.level() != null ? event.level() : parsed.level();
						PetTracker.getInstance().updatePet(parsed.name(), lvl, "Chat");
					} else {
						PetTracker.getInstance().updatePet(event.subject(), event.level(), "Chat");
					}
				}
			}
			case PET_DESPAWN -> {
				if (cfg.petTrackerEnabled) {
					PetTracker.getInstance().clear();
				}
			}
			case PET_LEVEL_UP -> {
				if (cfg.petTrackerEnabled && event.level() != null) {
					PetTracker.getInstance().updateLevelForCurrentPet(event.subject(), event.level(), "Chat-LevelUp");
				}
			}
			case SKILL_LEVEL_UP -> {
				if (cfg.skillTrackerEnabled && event.level() != null) {
					SkillTracker.getInstance().recordLevelUp(event.subject(), event.level());
				}
			}
			case DUNGEON_START -> {
				if (cfg.dungeonTrackerEnabled && cfg.autoStartDungeonTimer) {
					DungeonTracker.getInstance().startRun(event.subject(), true);
				}
			}
			case DUNGEON_END -> {
				if (cfg.dungeonTrackerEnabled) {
					boolean victory = !lower.contains("fehlgeschlagen");
					DungeonTracker.getInstance().endRun(victory);
				}
			}
			case BOSS_SPAWN -> {
				if (cfg.dungeonTrackerEnabled) {
					DungeonTracker.getInstance().addEvent("Boss erschienen: " + event.subject());
				}
			}
			case BOSS_DEFEAT -> {
				if (cfg.dungeonTrackerEnabled) {
					DungeonTracker.getInstance().addEvent("Boss besiegt: " + event.subject());
				}
			}
			case SLAYER_UPDATE -> {
				if (cfg.slayerTrackerEnabled) {
					if (lower.contains("abgeschlossen") || lower.contains("erledigt") || lower.contains("besiegt")) {
						SlayerAndQuestTracker.getInstance().recordQuestCompleted(event.subject());
					} else {
						SlayerAndQuestTracker.getInstance().updateQuest(event.subject(), clean);
					}
				}
			}
			case NONE -> {
			}
		}
	}

	private void readScoreboard(Minecraft mc) {
		if (mc.level == null || mc.player == null) {
			return;
		}
		Scoreboard scoreboard = mc.getConnection() != null
			? mc.getConnection().scoreboard()
			: mc.level.getScoreboard();

		String slotSource = "DisplaySlot.SIDEBAR";
		Objective sidebar = resolveActiveSidebarObjective(scoreboard, mc.player.getScoreboardName());
		if (sidebar == null && lastRenderedSidebarObjective != null) {
			if (scoreboard.getObjective(lastRenderedSidebarObjective.getName()) != null) {
				sidebar = lastRenderedSidebarObjective;
				slotSource = "Hud.lastRendered";
			}
		}
		if (sidebar == null) {
			// Fallback über alle DisplaySlots (außer TAB LIST / BELOW_NAME), falls Server TeamColor-Slot nutzt
			for (DisplaySlot slot : DisplaySlot.values()) {
				if (slot == DisplaySlot.LIST || slot == DisplaySlot.BELOW_NAME) {
					continue;
				}
				Objective candidate = scoreboard.getDisplayObjective(slot);
				if (candidate != null) {
					sidebar = candidate;
					slotSource = "Fallback:" + slot.getSerializedName();
					break;
				}
			}
		}

		if (sidebar == null) {
			scoreboardData = ScoreboardParser.ParsedScoreboard.EMPTY;
			rawScoreboardLines = List.of();
			diagnosticSnapshot = new ScoreboardDiagnosticSnapshot(
				System.currentTimeMillis(), "NONE", "-", "", List.of(),
				null, null, "", "Kein aktives Sidebar-Objective gefunden", lastPacketEvent
			);
			return;
		}

		readScoreboardFromObjective(scoreboard, sidebar, slotSource);
	}

	private void readScoreboardFromObjective(Scoreboard scoreboard, Objective sidebar, String slotSource) {
		Collection<PlayerScoreEntry> entries = scoreboard.listPlayerScores(sidebar);
		List<PlayerScoreEntry> sorted = entries.stream()
			.filter(e -> !e.isHidden())
			.sorted(Comparator.comparingInt(PlayerScoreEntry::value).reversed()
				.thenComparing(PlayerScoreEntry::owner, String.CASE_INSENSITIVE_ORDER))
			.limit(15)
			.toList();

		NumberFormat objectiveDefaultFormat = sidebar.numberFormatOrDefault(StyledFormat.SIDEBAR_DEFAULT);
		List<String> lines = new ArrayList<>(sorted.size());
		List<ScoreboardLineDebug> debugLines = new ArrayList<>(sorted.size());

		for (int idx = 0; idx < sorted.size(); idx++) {
			PlayerScoreEntry entry = sorted.get(idx);
			PlayerTeam team = scoreboard.getPlayersTeam(entry.owner());
			MutableComponent formattedLeft = PlayerTeam.formatNameForTeam(team, entry.ownerName());
			String leftText = formattedLeft.getString();
			NumberFormat effective = entry.numberFormatOverride() != null ? entry.numberFormatOverride() : objectiveDefaultFormat;
			String rightText = extractCustomScoreText(entry, effective);
			String combined = !rightText.isEmpty() ? (leftText + " " + rightText).trim() : leftText.trim();
			lines.add(combined);

			String fmtName = effective == null ? "null" : effective.getClass().getSimpleName();
			debugLines.add(new ScoreboardLineDebug(
				idx + 1,
				entry.owner(),
				entry.value(),
				team != null ? team.getName() : "-",
				leftText,
				fmtName,
				rightText,
				combined
			));
		}

		String rawTitle = sidebar.getDisplayName().getString();
		this.rawScoreboardLines = List.copyOf(lines);
		this.scoreboardData = ScoreboardParser.parse(rawTitle, lines);
		IslandLevelCalculator.getInstance().updateFromScoreboard(scoreboardData.islandLevel(), scoreboardData.islandValue());

		ModConfig cfg = ConfigManager.getInstance().getConfig();
		if (cfg.dungeonTrackerEnabled && cfg.autoStartDungeonTimer
			&& DungeonContextEvaluator.isScoreboardInDungeon(rawTitle, scoreboardData.location(), lines)
			&& !DungeonTracker.getInstance().isRunActive()) {
			String runName = !scoreboardData.location().isBlank() ? scoreboardData.location() : rawTitle;
			DungeonTracker.getInstance().startRun(GermanNumberParser.stripFormatting(runName), true);
		}

		this.diagnosticSnapshot = new ScoreboardDiagnosticSnapshot(
			System.currentTimeMillis(),
			slotSource,
			sidebar.getName(),
			rawTitle,
			List.copyOf(debugLines),
			scoreboardData.coins(),
			scoreboardData.bankCoins(),
			scoreboardData.location(),
			scoreboardData.coinMatchReason(),
			lastPacketEvent
		);

		logDiagnosticIfChanged(ConfigManager.getInstance().getConfig());

		if (ConfigManager.getInstance().getConfig().slayerTrackerEnabled && VeylorServerDetector.getInstance().areServerFeaturesActive()) {
			for (String line : lines) {
				String clean = GermanNumberParser.stripFormatting(line);
				String lower = GermanNumberParser.normalizeStyledUnicode(clean).toLowerCase(Locale.ROOT);
				if ((lower.contains("slayer") || lower.contains("kopfgeld") || lower.contains("jagdauftrag"))
					&& (lower.contains("/") || lower.contains("aktiv") || lower.contains("töte") || lower.contains("tier") || lower.contains("stufe"))) {
					SlayerAndQuestTracker.getInstance().updateQuest("Slayer-Auftrag", clean);
				}
			}
		}
	}

	private void logDiagnosticIfChanged(ModConfig cfg) {
		if (!cfg.scoreboardDebugEnabled) {
			return;
		}
		String sig = diagnosticSnapshot.objectiveName() + "|" + diagnosticSnapshot.rawTitle()
			+ "|" + diagnosticSnapshot.parsedCoins() + "|" + rawScoreboardLines;
		if (sig.equals(lastLoggedDiagnosticSignature)) {
			return;
		}
		lastLoggedDiagnosticSignature = sig;

		VeylorSkyMod.LOGGER.info(buildDiagnosticReport("Live-Update"));
	}

	/**
	 * Schreibt die aktuellen Scoreboard-Diagnosedaten sofort ins Log und gibt eine Kurzfassung zurück.
	 */
	public String logDiagnosticSnapshotNow(String trigger) {
		Minecraft mc = Minecraft.getInstance();
		if (mc != null && mc.level != null && mc.player != null) {
			readScoreboard(mc);
		}
		String report = buildDiagnosticReport(trigger == null ? "Manuell" : trigger);
		VeylorSkyMod.LOGGER.info(report);
		return report;
	}

	public String buildDiagnosticReport(String trigger) {
		ScoreboardDiagnosticSnapshot snap = this.diagnosticSnapshot;
		StringBuilder sb = new StringBuilder();
		sb.append("[Scoreboard-Diagnose: ").append(trigger).append("] Slot=").append(snap.sourceSlot())
			.append(" Obj='").append(snap.objectiveName())
			.append("' Title='").append(GermanNumberParser.stripFormatting(snap.rawTitle()))
			.append("' Packet=").append(snap.lastPacketEvent())
			.append(" -> Coins=").append(snap.parsedCoins())
			.append(" (").append(snap.coinReason()).append(")");
		for (ScoreboardLineDebug l : snap.lines()) {
			sb.append("\n  #").append(l.index())
				.append(" [owner='").append(GermanNumberParser.stripFormatting(l.owner()))
				.append("', team=").append(l.teamName())
				.append(", score=").append(l.scoreValue())
				.append(", fmt=").append(l.formatType())
				.append("] => '").append(GermanNumberParser.stripFormatting(l.combinedLine())).append("'");
		}
		return sb.toString();
	}

	private static Objective resolveActiveSidebarObjective(Scoreboard scoreboard, String playerScoreboardName) {
		PlayerTeam playerTeam = scoreboard.getPlayersTeam(playerScoreboardName);
		if (playerTeam != null && playerTeam.getColor().isPresent()) {
			Objective teamObj = scoreboard.getDisplayObjective(playerTeam.getColor().get().displaySlot());
			if (teamObj != null) {
				return teamObj;
			}
		}
		return scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);
	}

	private static String extractCustomScoreText(PlayerScoreEntry entry, NumberFormat effective) {
		if (effective instanceof FixedFormat fixed) {
			return fixed.value().getString();
		}
		if (effective != null && !(effective instanceof BlankFormat) && !(effective instanceof StyledFormat)) {
			return entry.formatValue(effective).getString();
		}
		return "";
	}

	private void readTabList(Minecraft mc) {
		if (mc.gui == null || mc.gui.hud == null) {
			return;
		}
		PlayerTabOverlayAccessor tabAccessor = (PlayerTabOverlayAccessor) mc.gui.hud.getTabList();
		Component header = tabAccessor.veylorsky$getHeader();
		Component footer = tabAccessor.veylorsky$getFooter();
		this.tabHeader = header != null ? header.getString() : "";
		this.tabFooter = footer != null ? footer.getString() : "";

		ClientPacketListener conn = mc.getConnection();
		if (conn != null && mc.player != null) {
			PlayerInfo selfInfo = conn.getPlayerInfo(mc.player.getUUID());
			this.playerPingMs = selfInfo != null ? selfInfo.getLatency() : -1;
		}
	}

	private void readBossBars(Minecraft mc) {
		ModConfig cfg = ConfigManager.getInstance().getConfig();
		if (!cfg.bossBarTrackingEnabled || mc.gui == null || mc.gui.hud == null) {
			clearBossBars();
			DungeonTracker.getInstance().clearBoss();
			return;
		}
		if (!VeylorServerDetector.getInstance().areServerFeaturesActive()) {
			clearBossBars();
			return;
		}

		BossHealthOverlayAccessor bossAccessor = (BossHealthOverlayAccessor) mc.gui.hud.getBossOverlay();
		Map<UUID, LerpingBossEvent> events = bossAccessor.veylorsky$getEvents();

		clearBossBars();
		BossBarClassifier.ClassifiedBar activeTrueBoss = null;

		if (events != null && !events.isEmpty()) {
			boolean dungeonActive = DungeonTracker.getInstance().hasVerifiedActiveDungeon();
			for (LerpingBossEvent event : events.values()) {
				Component nameComp = event.getName() != null ? event.getName() : Component.empty();
				String rawTitle = nameComp.getString();
				BossBarClassifier.ClassifiedBar classified = BossBarClassifier.classify(rawTitle, event.getProgress(), dungeonActive);
				switch (classified.kind()) {
					case PET -> {
						activePetBar = classified;
						activePetComponent = nameComp;
						if (cfg.petTrackerEnabled && !PetTracker.getInstance().hasVerifiedPet()) {
							PetTracker.PetInfo barPet = PetTracker.parsePetText(classified.label(), mc.player != null ? mc.player.getName().getString() : null, "BossBar");
							if (barPet != null) {
								PetTracker.getInstance().updatePet(barPet.name(), barPet.level(), "StatusBar");
							}
						}
					}
					case MINING_PROGRESS -> {
						activeMiningBar = classified;
						activeMiningComponent = nameComp;
					}
					case SERVER_STATUS -> {
						activeServerStatusBar = classified;
						activeServerStatusComponent = nameComp;
					}
					case BOSS -> {
						if (dungeonActive && activeTrueBoss == null && !DungeonContextEvaluator.isNonDungeonServerEvent(classified.label())) {
							activeTrueBoss = classified;
						}
					}
					case UNKNOWN -> {
						otherStatusBars.add(classified);
						otherStatusComponents.add(nameComp);
					}
				}
			}
		}

		if (cfg.dungeonTrackerEnabled && DungeonTracker.getInstance().hasVerifiedActiveDungeon() && activeTrueBoss != null) {
			DungeonTracker.getInstance().updateBoss(activeTrueBoss.label(), activeTrueBoss.progress());
		} else {
			DungeonTracker.getInstance().clearBoss();
		}
	}

	private void clearBossBars() {
		activePetBar = null;
		activePetComponent = Component.empty();
		activeMiningBar = null;
		activeMiningComponent = Component.empty();
		activeServerStatusBar = null;
		activeServerStatusComponent = Component.empty();
		otherStatusBars.clear();
		otherStatusComponents.clear();
	}

	private void computeInventoryValue(Minecraft mc) {
		if (mc.player == null || !ConfigManager.getInstance().getConfig().priceTrackingEnabled) {
			this.inventoryRealValue = 0.0;
			this.inventoryPricedItemsCount = 0;
			return;
		}
		Inventory inv = mc.player.getInventory();
		PriceCache cache = PriceCache.getInstance();
		int maxAge = ConfigManager.getInstance().getConfig().priceCacheMaxAgeHours;
		double total = 0.0;
		int priced = 0;

		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack stack = inv.getItem(i);
			if (stack.isEmpty()) {
				continue;
			}
			String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
			String name = stack.getHoverName().getString();
			String variantSig = ItemVariantHelper.computeVariantSignature(stack);
			PriceEntry entry = cache.find(itemId, name, variantSig, maxAge);
			if (entry != null) {
				Double unitPrice = entry.getPreferredUnitPrice();
				if (unitPrice != null && unitPrice > 0) {
					total += unitPrice * stack.getCount();
					priced += stack.getCount();
				}
			}
		}
		this.inventoryRealValue = total;
		this.inventoryPricedItemsCount = priced;
	}

	private void trackFarmingAndCoinDeltas(Minecraft mc, long now) {
		ModConfig cfg = ConfigManager.getInstance().getConfig();
		if (!cfg.farmingRateEnabled || mc.player == null || mc.level == null) {
			return;
		}
		ServerMode mode = VeylorServerDetector.getInstance().getCurrentMode();
		String dimId = mc.level.dimension().toString();
		boolean inSkyBlockFarmEnv = mode == ServerMode.VEYLOR_SKYBLOCK || (mode == ServerMode.VEYLOR_DUNGEON && cfg.allowAllVeylorSubmodes);

		// Lobby oder andere Nicht-SkyBlock-Modi vollständig aus der Farming-Berechnung ausschließen
		if (mode != previousServerMode || !dimId.equals(previousDimensionId)) {
			previousServerMode = mode;
			previousDimensionId = dimId;
			inventoryBaselineReady = false;
			farmingGraceUntilMs = now + 2_500L;
			if (!inSkyBlockFarmEnv) {
				lastInventoryCounts.clear();
				lastInventoryMeta.clear();
				return;
			}
		}

		if (!inSkyBlockFarmEnv || now < farmingGraceUntilMs) {
			snapshotInventoryForFarming(mc, true);
			return;
		}

		boolean inContainer = mc.gui != null && mc.gui.screen() instanceof AbstractContainerScreen<?>;
		if (inContainer) {
			// Beim Öffnen von Truhen/Trash/Basar nur Baseline aktualisieren, niemals Aus-/Einlagerungen als Farming werten
			wasContainerScreenOpen = true;
			snapshotInventoryForFarming(mc, true);
			return;
		}
		if (!inventoryBaselineReady || wasContainerScreenOpen) {
			wasContainerScreenOpen = false;
			snapshotInventoryForFarming(mc, true);
		} else {
			snapshotInventoryForFarming(mc, false);
		}
	}

	private void snapshotInventoryForFarming(Minecraft mc, boolean baselineOnly) {
		Inventory inv = mc.player.getInventory();
		Map<String, Integer> currentCounts = new HashMap<>();
		Map<String, String[]> currentMeta = new HashMap<>();

		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack stack = inv.getItem(i);
			if (stack.isEmpty()) {
				continue;
			}
			String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
			String name = stack.getHoverName().getString();
			String variantSig = ItemVariantHelper.computeVariantSignature(stack);
			String compositeKey = itemId + "|" + name + "|" + variantSig;
			currentCounts.merge(compositeKey, stack.getCount(), Integer::sum);
			currentMeta.putIfAbsent(compositeKey, new String[]{itemId, name, variantSig});
		}

		if (!baselineOnly && inventoryBaselineReady) {
			PriceCache cache = PriceCache.getInstance();
			int maxAge = ConfigManager.getInstance().getConfig().priceCacheMaxAgeHours;
			long now = System.currentTimeMillis();
			for (Map.Entry<String, Integer> e : currentCounts.entrySet()) {
				int prev = lastInventoryCounts.getOrDefault(e.getKey(), 0);
				int delta = e.getValue() - prev;
				if (delta > 0 && delta <= 2304) {
					String[] meta = currentMeta.get(e.getKey());
					PriceEntry priceEntry = cache.find(meta[0], meta[1], meta[2], maxAge);
					Double marketSell = priceEntry != null ? priceEntry.getMarketSellOnlyPrice() : null;
					FarmingSessionTracker.getInstance().recordItemGained(meta[1], delta, marketSell, now);
				}
			}
		}

		lastInventoryCounts.clear();
		lastInventoryCounts.putAll(currentCounts);
		lastInventoryMeta.clear();
		lastInventoryMeta.putAll(currentMeta);
		inventoryBaselineReady = true;
	}

	public ScoreboardParser.ParsedScoreboard getScoreboardData() {
		return scoreboardData;
	}

	public List<String> getRawScoreboardLines() {
		return rawScoreboardLines;
	}

	public ScoreboardDiagnosticSnapshot getDiagnosticSnapshot() {
		return diagnosticSnapshot;
	}

	public int getPlayerPingMs() {
		return playerPingMs;
	}

	public Double getLiveHealth() {
		if (liveHealth != null && (System.currentTimeMillis() - lastActionBarStatsMs) < 10_000L) {
			return liveHealth;
		}
		Minecraft mc = Minecraft.getInstance();
		return mc.player != null ? (double) mc.player.getHealth() : null;
	}

	public Double getLiveMaxHealth() {
		if (liveMaxHealth != null && (System.currentTimeMillis() - lastActionBarStatsMs) < 10_000L) {
			return liveMaxHealth;
		}
		Minecraft mc = Minecraft.getInstance();
		return mc.player != null ? (double) mc.player.getMaxHealth() : null;
	}

	public Double getLiveDefense() {
		if (liveDefense != null && (System.currentTimeMillis() - lastActionBarStatsMs) < 10_000L) {
			return liveDefense;
		}
		Minecraft mc = Minecraft.getInstance();
		return mc.player != null ? (double) mc.player.getArmorValue() : null;
	}

	public Double getLiveMana() {
		return (System.currentTimeMillis() - lastActionBarStatsMs) < 10_000L ? liveMana : null;
	}

	public Double getLiveMaxMana() {
		return (System.currentTimeMillis() - lastActionBarStatsMs) < 10_000L ? liveMaxMana : null;
	}

	public String getHotbarExtraStatus() {
		return (System.currentTimeMillis() - lastHotbarExtraMs) < 6_000L ? hotbarExtraStatus : "";
	}

	public Component getHotbarExtraComponent() {
		return (System.currentTimeMillis() - lastHotbarExtraMs) < 6_000L ? hotbarExtraComponent : Component.empty();
	}

	public Double getLastPetXpGain() {
		return (System.currentTimeMillis() - lastHotbarExtraMs) < 10_000L ? lastPetXpGain : null;
	}

	/**
	 * Liefert den aktuellen Mining-Fortschritt (0.0 bis 100.0) aus BossBar oder Hotbar,
	 * oder {@code null}, wenn aktuell keine realen Mining-Daten vorliegen.
	 */
	public Double getRealMiningPercent() {
		if (activeMiningBar != null) {
			// Wenn im Titel der BossBar eine explizite Prozentzahl steht, nutze diese, sonst BossBar-Progress
			var ab = ActionBarParser.parse(activeMiningBar.label());
			if (ab.miningPercent() != null) {
				return ab.miningPercent();
			}
			return activeMiningBar.progress() * 100.0;
		}
		if (hotbarMiningPercent != null && (System.currentTimeMillis() - lastHotbarMiningMs) < 10_000L) {
			return hotbarMiningPercent;
		}
		return null;
	}

	public BossBarClassifier.ClassifiedBar getActivePetBar() {
		return activePetBar;
	}

	public Component getActivePetComponent() {
		return activePetComponent;
	}

	public BossBarClassifier.ClassifiedBar getActiveMiningBar() {
		return activeMiningBar;
	}

	public Component getActiveMiningComponent() {
		return activeMiningComponent;
	}

	public BossBarClassifier.ClassifiedBar getActiveServerStatusBar() {
		return activeServerStatusBar;
	}

	public Component getActiveServerStatusComponent() {
		return activeServerStatusComponent;
	}

	public List<BossBarClassifier.ClassifiedBar> getOtherStatusBars() {
		return List.copyOf(otherStatusBars);
	}

	public List<Component> getOtherStatusComponents() {
		return List.copyOf(otherStatusComponents);
	}

	public double getInventoryRealValue() {
		return inventoryRealValue;
	}

	public int getInventoryPricedItemsCount() {
		return inventoryPricedItemsCount;
	}
}
