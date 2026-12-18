package com.veylorsky.skyblock;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.veylorsky.VeylorSkyMod;
import com.veylorsky.config.ConfigManager;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Verfolgt aktive Dungeon- & Boss-Arena-Runs (Laufzeit, echter Boss-HP-Balken, Events, Historie).
 */
public final class DungeonTracker {
	public record DungeonRunRecord(
		long timestampMs,
		String name,
		long durationMs,
		boolean victory,
		String lastBossName
	) {
	}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private static final Type HISTORY_TYPE = new TypeToken<List<DungeonRunRecord>>() {}.getType();
	private static final int MAX_EVENTS = 12;
	private static final int MAX_HISTORY = 50;

	private static DungeonTracker instance;

	private final Path historyFile;
	private final List<DungeonRunRecord> runHistory = new ArrayList<>();
	private final Deque<String> recentEvents = new ArrayDeque<>();

	private boolean runActive = false;
	private boolean verifiedByServerContext = false;
	private String currentDungeonName = "";
	private long runStartMs = 0L;
	private long lastCompletedDurationMs = 0L;
	private String activeBossName = "";
	private float activeBossProgress = -1.0f;

	public DungeonTracker(Path modConfigDir) {
		this.historyFile = modConfigDir.resolve("dungeon_history.json");
	}

	public static synchronized DungeonTracker getInstance() {
		if (instance == null) {
			instance = new DungeonTracker(ConfigManager.getInstance().getModConfigDir());
			instance.loadHistory();
		}
		return instance;
	}

	public synchronized void startRun(String dungeonName) {
		startRun(dungeonName, true);
	}

	public synchronized void startRun(String dungeonName, boolean verified) {
		if (DungeonContextEvaluator.isNonDungeonServerEvent(dungeonName)) {
			return;
		}
		this.runActive = true;
		this.verifiedByServerContext = verified;
		this.currentDungeonName = (dungeonName == null || dungeonName.isBlank()) ? "Dungeon / Boss-Arena" : dungeonName.trim();
		this.runStartMs = System.currentTimeMillis();
		this.activeBossName = "";
		this.activeBossProgress = -1.0f;
		this.recentEvents.clear();
		addEvent("Run gestartet: " + this.currentDungeonName);
	}

	public synchronized void endRun(boolean victory) {
		if (!runActive) {
			return;
		}
		long duration = Math.max(0L, System.currentTimeMillis() - runStartMs);
		this.lastCompletedDurationMs = duration;
		this.runActive = false;
		this.verifiedByServerContext = false;
		addEvent(victory ? "Abgeschlossen!" : "Beendet");

		DungeonRunRecord record = new DungeonRunRecord(
			System.currentTimeMillis(),
			currentDungeonName,
			duration,
			victory,
			activeBossName
		);
		runHistory.add(0, record);
		while (runHistory.size() > MAX_HISTORY) {
			runHistory.remove(runHistory.size() - 1);
		}
		saveHistory();
	}

	public synchronized void updateBoss(String bossName, float progress) {
		if (bossName == null || bossName.isBlank() || DungeonContextEvaluator.isNonDungeonServerEvent(bossName)) {
			return;
		}
		this.activeBossName = bossName.trim();
		this.activeBossProgress = Math.max(0.0f, Math.min(1.0f, progress));
	}

	public synchronized void clearBoss() {
		this.activeBossName = "";
		this.activeBossProgress = -1.0f;
	}

	public synchronized void addEvent(String event) {
		if (event == null || event.isBlank()) {
			return;
		}
		recentEvents.addFirst(event.trim());
		while (recentEvents.size() > MAX_EVENTS) {
			recentEvents.removeLast();
		}
	}

	public synchronized void resetCurrent() {
		this.runActive = false;
		this.verifiedByServerContext = false;
		this.currentDungeonName = "";
		this.runStartMs = 0L;
		this.activeBossName = "";
		this.activeBossProgress = -1.0f;
		this.recentEvents.clear();
	}

	public synchronized boolean isRunActive() {
		return runActive;
	}

	public synchronized boolean hasVerifiedActiveDungeon() {
		return runActive && verifiedByServerContext
			&& !DungeonContextEvaluator.isNonDungeonServerEvent(currentDungeonName);
	}

	public synchronized boolean hasDisplayableState() {
		return hasVerifiedActiveDungeon();
	}

	public synchronized long getElapsedMs() {
		if (!runActive) {
			return lastCompletedDurationMs;
		}
		return Math.max(0L, System.currentTimeMillis() - runStartMs);
	}

	public synchronized String getCurrentDungeonName() {
		return currentDungeonName;
	}

	public synchronized String getActiveBossName() {
		return activeBossName;
	}

	public synchronized float getActiveBossProgress() {
		return activeBossProgress;
	}

	public synchronized List<String> getRecentEvents(int limit) {
		List<String> list = new ArrayList<>();
		int count = 0;
		for (String ev : recentEvents) {
			if (count++ >= limit) {
				break;
			}
			list.add(ev);
		}
		return list;
	}

	public synchronized List<DungeonRunRecord> getRunHistory() {
		return List.copyOf(runHistory);
	}

	public synchronized void loadHistory() {
		runHistory.clear();
		if (!Files.exists(historyFile)) {
			return;
		}
		try {
			String json = Files.readString(historyFile, StandardCharsets.UTF_8);
			List<DungeonRunRecord> loaded = GSON.fromJson(json, HISTORY_TYPE);
			if (loaded != null) {
				runHistory.addAll(loaded);
			}
		} catch (Exception e) {
			VeylorSkyMod.LOGGER.warn("Dungeon-Historie konnte nicht geladen werden: {}", e.getMessage());
		}
	}

	private void saveHistory() {
		try {
			Files.createDirectories(historyFile.getParent());
			Files.writeString(historyFile, GSON.toJson(runHistory), StandardCharsets.UTF_8);
		} catch (IOException e) {
			VeylorSkyMod.LOGGER.warn("Dungeon-Historie konnte nicht gespeichert werden: {}", e.getMessage());
		}
	}
}
