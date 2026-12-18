package com.veylorsky.client.core;

import com.veylorsky.client.economy.ItemVariantHelper;
import com.veylorsky.client.mixin.BossHealthOverlayAccessor;
import com.veylorsky.client.mixin.PlayerTabOverlayAccessor;
import com.veylorsky.config.ConfigManager;
import com.veylorsky.config.ModConfig;
import com.veylorsky.economy.PriceCache;
import com.veylorsky.economy.PriceEntry;
import com.veylorsky.economy.ProfitTracker;
import com.veylorsky.parser.ActionBarParser;
import com.veylorsky.parser.BossBarClassifier;
import com.veylorsky.parser.ChatMessageParser;
import com.veylorsky.parser.ScoreboardParser;
import com.veylorsky.skyblock.DungeonTracker;
import com.veylorsky.skyblock.SkillTracker;
import com.veylorsky.skyblock.SlayerAndQuestTracker;
import com.veylorsky.util.GermanNumberParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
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
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Zentrale Sammelstelle für alle Echtzeitdaten aus Scoreboard, Tablist, BossBar, Hotbar/ActionBar, Chat und Inventar.
 * Aktualisiert periodisch (alle 5 Ticks) statt in jedem Render-Frame.
 */
public final class LiveGameDataTracker {
	private static final LiveGameDataTracker INSTANCE = new LiveGameDataTracker();

	private int tickCounter = 0;

	// Scoreboard & Tablist
	private ScoreboardParser.ParsedScoreboard scoreboardData = ScoreboardParser.ParsedScoreboard.EMPTY;
	private List<String> rawScoreboardLines = List.of();
	private String tabHeader = "";
	private String tabFooter = "";
	private int playerPingMs = -1;

	// Hotbar / ActionBar Daten
	private Double liveHealth = null;
	private Double liveMaxHealth = null;
	private Double liveDefense = null;
	private Double liveMana = null;
	private Double liveMaxMana = null;
	private String hotbarExtraStatus = "";
	private Double lastPetXpGain = null;
	private long lastActionBarStatsMs = 0L;
	private long lastHotbarExtraMs = 0L;

	// Klassifizierte BossBar-Statusanzeigen (Pets, Mining-Fortschritt, Server-Status)
	private BossBarClassifier.ClassifiedBar activePetBar = null;
	private BossBarClassifier.ClassifiedBar activeMiningBar = null;
	private BossBarClassifier.ClassifiedBar activeServerStatusBar = null;
	private final List<BossBarClassifier.ClassifiedBar> otherStatusBars = new ArrayList<>();

	// Inventar-Wert (aus realen, varianten-genauen PriceCache-Daten)
	private double inventoryRealValue = 0.0;
	private int inventoryPricedItemsCount = 0;

	public static LiveGameDataTracker getInstance() {
		return INSTANCE;
	}

	public void onClientTick(Minecraft mc) {
		if (mc.level == null || mc.player == null) {
			return;
		}
		tickCounter++;
		if (tickCounter % 5 != 0) {
			return;
		}

		readScoreboard(mc);
		readTabList(mc);
		VeylorServerDetector.getInstance().refresh(
			scoreboardData.title(),
			rawScoreboardLines,
			tabHeader,
			tabFooter
		);
		readBossBars(mc);
		computeInventoryValue(mc);

		if (tickCounter % 200 == 0) {
			PriceCache.getInstance().saveIfDirty();
		}
	}

	public void onDisconnect() {
		tickCounter = 0;
		scoreboardData = ScoreboardParser.ParsedScoreboard.EMPTY;
		rawScoreboardLines = List.of();
		tabHeader = "";
		tabFooter = "";
		playerPingMs = -1;
		liveHealth = null;
		liveMaxHealth = null;
		liveDefense = null;
		liveMana = null;
		liveMaxMana = null;
		hotbarExtraStatus = "";
		lastPetXpGain = null;
		activePetBar = null;
		activeMiningBar = null;
		activeServerStatusBar = null;
		otherStatusBars.clear();
		inventoryRealValue = 0.0;
		inventoryPricedItemsCount = 0;
		VeylorServerDetector.getInstance().reset();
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
		ActionBarParser.ParsedActionBar parsed = ActionBarParser.parse(raw);
		long now = System.currentTimeMillis();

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
			this.lastHotbarExtraMs = now;
		}
		if (parsed.petXpGain() != null) {
			this.lastPetXpGain = parsed.petXpGain();
			this.lastHotbarExtraMs = now;
		}

		boolean serverActive = VeylorServerDetector.getInstance().areServerFeaturesActive();
		if (serverActive && cfg.skillTrackerEnabled && parsed.skillName() != null && parsed.skillXpGain() != null) {
			SkillTracker.getInstance().recordXpGain(parsed.skillName(), parsed.skillXpGain(), parsed.skillProgressText());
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
		String lower = clean.toLowerCase(Locale.ROOT);
		if (lower.contains("dungeon") || lower.contains("boss-arena") || lower.contains("boss arena")) {
			if (lower.contains("abgeschlossen") || lower.contains("sieg") || lower.contains("besiegt")) {
				DungeonTracker.getInstance().endRun(true);
			} else if (lower.contains("fehlgeschlagen") || lower.contains("niederlage")) {
				DungeonTracker.getInstance().endRun(false);
			} else if (cfg.autoStartDungeonTimer && !DungeonTracker.getInstance().isRunActive()) {
				DungeonTracker.getInstance().startRun(clean);
			}
		}
	}

	public void onChatOrSystemMessage(Component message) {
		if (message == null) {
			return;
		}
		String clean = GermanNumberParser.stripFormatting(message.getString());
		if (clean.isEmpty()) {
			return;
		}

		String lower = GermanNumberParser.normalizeStyledUnicode(clean).toLowerCase(Locale.ROOT);
		if (lower.contains("skyblock") || lower.contains("insel") || lower.contains("dungeon") || lower.contains("veylor")) {
			VeylorServerDetector.getInstance().updateHint(clean);
		}

		ModConfig cfg = ConfigManager.getInstance().getConfig();
		if (!cfg.modEnabled || !VeylorServerDetector.getInstance().areServerFeaturesActive()) {
			return;
		}

		ChatMessageParser.ParsedChatEvent event = ChatMessageParser.parse(clean);
		switch (event.type()) {
			case ITEMWERT_RESULT -> {
				if (cfg.priceTrackingEnabled && cfg.autoRecordItemwert && event.amount() != null) {
					PriceCache.getInstance().recordItemwert("", event.subject(), "", event.amount());
				}
			}
			case COIN_INCOME -> {
				if (cfg.profitTrackerEnabled && event.amount() != null) {
					ProfitTracker.getInstance().recordIncome(event.amount(), "Chat", event.detail());
				}
			}
			case COIN_EXPENSE -> {
				if (cfg.profitTrackerEnabled && event.amount() != null) {
					ProfitTracker.getInstance().recordExpense(event.amount(), "Chat", event.detail());
				}
			}
			case SKILL_LEVEL_UP -> {
				if (cfg.skillTrackerEnabled && event.level() != null) {
					SkillTracker.getInstance().recordLevelUp(event.subject(), event.level());
				}
			}
			case DUNGEON_START -> {
				if (cfg.dungeonTrackerEnabled && cfg.autoStartDungeonTimer) {
					DungeonTracker.getInstance().startRun(event.subject());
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
					if (lower.contains("abgeschlossen") || lower.contains("erledigt")) {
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
		Scoreboard scoreboard = mc.level.getScoreboard();
		Objective sidebar = resolveActiveSidebarObjective(scoreboard, mc.player.getScoreboardName());
		if (sidebar == null) {
			scoreboardData = ScoreboardParser.ParsedScoreboard.EMPTY;
			rawScoreboardLines = List.of();
			return;
		}

		Collection<PlayerScoreEntry> entries = scoreboard.listPlayerScores(sidebar);
		List<PlayerScoreEntry> sorted = entries.stream()
			.filter(e -> !e.isHidden())
			.sorted(Comparator.comparingInt(PlayerScoreEntry::value).reversed()
				.thenComparing(PlayerScoreEntry::owner, String.CASE_INSENSITIVE_ORDER))
			.limit(15)
			.toList();

		NumberFormat objectiveDefaultFormat = sidebar.numberFormat();
		List<String> lines = new ArrayList<>(sorted.size());
		for (PlayerScoreEntry entry : sorted) {
			PlayerTeam team = scoreboard.getPlayersTeam(entry.owner());
			String leftText = PlayerTeam.formatNameForTeam(team, entry.ownerName()).getString();
			String rightText = extractCustomScoreText(entry, objectiveDefaultFormat);
			if (!rightText.isEmpty()) {
				lines.add((leftText + " " + rightText).trim());
			} else {
				lines.add(leftText);
			}
		}

		this.rawScoreboardLines = List.copyOf(lines);
		this.scoreboardData = ScoreboardParser.parse(sidebar.getDisplayName().getString(), lines);

		if (ConfigManager.getInstance().getConfig().slayerTrackerEnabled && VeylorServerDetector.getInstance().areServerFeaturesActive()) {
			for (String line : lines) {
				String clean = GermanNumberParser.stripFormatting(line);
				String lower = GermanNumberParser.normalizeStyledUnicode(clean).toLowerCase(Locale.ROOT);
				if (lower.contains("slayer") || lower.contains("auftrag:") || lower.contains("kopfgeld")) {
					SlayerAndQuestTracker.getInstance().updateQuest("Aktiver Auftrag", clean);
				}
			}
		}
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

	/**
	 * Liest serverseitige {@code FixedFormat}-Werte auf der rechten Seite einer Scoreboard-Zeile aus,
	 * ohne künstliche Zeilenindizes ({@code StyledFormat}) als Coin-Beträge fehlzuinterpretieren.
	 */
	private static String extractCustomScoreText(PlayerScoreEntry entry, NumberFormat objectiveFormat) {
		NumberFormat effective = entry.numberFormatOverride() != null ? entry.numberFormatOverride() : objectiveFormat;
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
			activePetBar = null;
			activeMiningBar = null;
			activeServerStatusBar = null;
			otherStatusBars.clear();
			DungeonTracker.getInstance().clearBoss();
			return;
		}
		if (!VeylorServerDetector.getInstance().areServerFeaturesActive()) {
			activePetBar = null;
			activeMiningBar = null;
			activeServerStatusBar = null;
			otherStatusBars.clear();
			return;
		}

		BossHealthOverlayAccessor bossAccessor = (BossHealthOverlayAccessor) mc.gui.hud.getBossOverlay();
		Map<UUID, LerpingBossEvent> events = bossAccessor.veylorsky$getEvents();

		activePetBar = null;
		activeMiningBar = null;
		activeServerStatusBar = null;
		otherStatusBars.clear();
		BossBarClassifier.ClassifiedBar activeTrueBoss = null;

		if (events != null && !events.isEmpty()) {
			boolean dungeonActive = DungeonTracker.getInstance().isRunActive();
			for (LerpingBossEvent event : events.values()) {
				String rawTitle = event.getName() != null ? event.getName().getString() : "";
				BossBarClassifier.ClassifiedBar classified = BossBarClassifier.classify(rawTitle, event.getProgress(), dungeonActive);
				switch (classified.kind()) {
					case PET -> activePetBar = classified;
					case MINING_PROGRESS -> activeMiningBar = classified;
					case SERVER_STATUS -> activeServerStatusBar = classified;
					case BOSS -> {
						if (activeTrueBoss == null) {
							activeTrueBoss = classified;
						}
					}
					case UNKNOWN -> otherStatusBars.add(classified);
				}
			}
		}

		if (cfg.dungeonTrackerEnabled && activeTrueBoss != null) {
			DungeonTracker.getInstance().updateBoss(activeTrueBoss.label(), activeTrueBoss.progress());
		} else {
			DungeonTracker.getInstance().clearBoss();
		}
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

	public ScoreboardParser.ParsedScoreboard getScoreboardData() {
		return scoreboardData;
	}

	public List<String> getRawScoreboardLines() {
		return rawScoreboardLines;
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

	public Double getLastPetXpGain() {
		return (System.currentTimeMillis() - lastHotbarExtraMs) < 10_000L ? lastPetXpGain : null;
	}

	public BossBarClassifier.ClassifiedBar getActivePetBar() {
		return activePetBar;
	}

	public BossBarClassifier.ClassifiedBar getActiveMiningBar() {
		return activeMiningBar;
	}

	public BossBarClassifier.ClassifiedBar getActiveServerStatusBar() {
		return activeServerStatusBar;
	}

	public List<BossBarClassifier.ClassifiedBar> getOtherStatusBars() {
		return List.copyOf(otherStatusBars);
	}

	public double getInventoryRealValue() {
		return inventoryRealValue;
	}

	public int getInventoryPricedItemsCount() {
		return inventoryPricedItemsCount;
	}
}
