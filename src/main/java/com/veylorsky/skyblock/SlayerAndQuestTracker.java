package com.veylorsky.skyblock;

/**
 * Verfolgt aktive Slayer-, Jagd- oder Boss-Aufträge, sofern diese vom Server im Scoreboard/Chat gemeldet werden.
 */
public final class SlayerAndQuestTracker {
	private static final SlayerAndQuestTracker INSTANCE = new SlayerAndQuestTracker();

	private String activeQuestName = "";
	private String progressText = "";
	private int completedCount = 0;
	private long lastUpdateMs = 0L;

	public static SlayerAndQuestTracker getInstance() {
		return INSTANCE;
	}

	public synchronized void updateQuest(String questName, String progressText) {
		if (questName != null && !questName.isBlank()) {
			this.activeQuestName = questName.trim();
		}
		if (progressText != null && !progressText.isBlank()) {
			this.progressText = progressText.trim();
		}
		this.lastUpdateMs = System.currentTimeMillis();
	}

	public synchronized void recordQuestCompleted(String questName) {
		this.completedCount++;
		if (questName != null && !questName.isBlank()) {
			this.activeQuestName = questName.trim();
		}
		this.progressText = "Abgeschlossen";
		this.lastUpdateMs = System.currentTimeMillis();
	}

	public synchronized boolean hasObservedQuest() {
		return !activeQuestName.isBlank() || completedCount > 0;
	}

	public synchronized String getActiveQuestName() {
		return activeQuestName;
	}

	public synchronized String getProgressText() {
		return progressText;
	}

	public synchronized int getCompletedCount() {
		return completedCount;
	}

	public synchronized long getLastUpdateMs() {
		return lastUpdateMs;
	}

	public synchronized void reset() {
		this.activeQuestName = "";
		this.progressText = "";
		this.completedCount = 0;
		this.lastUpdateMs = 0L;
	}
}
