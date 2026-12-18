package com.veylorsky.skyblock;

import com.veylorsky.util.GermanNumberParser;

import java.util.Locale;

/**
 * Verfolgt aktive Slayer- / Jagdaufträge.
 * Aktiviert das Modul erst, nachdem mindestens zwei zusammengehörige, eindeutig slayer-bezogene
 * Nachrichten innerhalb eines sinnvollen Zeitfensters empfangen wurden, und setzt sich bei
 * längerer Inaktivität automatisch zurück.
 */
public final class SlayerAndQuestTracker {
	public static final long CONFIRMATION_WINDOW_MS = 180_000L; // 3 Minuten für 2. Bestätigung
	public static final long INACTIVITY_TIMEOUT_MS = 300_000L;  // 5 Minuten Inaktivität -> Reset

	private static final SlayerAndQuestTracker INSTANCE = new SlayerAndQuestTracker();

	private boolean active = false;
	private String activeQuestName = "";
	private String progressText = "";
	private int completedCount = 0;

	private int confirmationCount = 0;
	private String pendingContextKey = "";
	private String pendingQuestName = "";
	private String pendingProgressText = "";
	private long firstSignalMs = 0L;
	private long lastUpdateMs = 0L;

	public static SlayerAndQuestTracker getInstance() {
		return INSTANCE;
	}

	/**
	 * Registriert ein Slayer-Signal (Chat oder Scoreboard).
	 * Erst ab dem zweiten zusammengehörigen Signal wird {@link #hasObservedQuest()} aktiv.
	 */
	public synchronized void recordSignal(String questName, String progressText, long nowMs) {
		if (progressText == null || progressText.isBlank()) {
			return;
		}
		expireIfInactive(nowMs);

		String cleanName = (questName == null || questName.isBlank()) ? "Slayer-Auftrag" : questName.trim();
		String cleanProg = progressText.trim();
		String contextKey = extractContextKey(cleanName, cleanProg);

		if (active) {
			// Wenn bereits aktiv: prüfe ob das neue Signal thematisch passt oder ein neuer Auftrag ist
			if (!activeQuestName.isBlank() && !isRelatedContext(pendingContextKey, contextKey)) {
				// Ein völlig anderer Text darf nicht blind kombiniert werden
				if (!cleanName.equalsIgnoreCase(activeQuestName) && !cleanName.equalsIgnoreCase("Slayer-Auftrag")) {
					this.activeQuestName = cleanName;
					this.pendingContextKey = contextKey;
				}
			}
			this.progressText = cleanProg;
			this.lastUpdateMs = nowMs;
			return;
		}

		// Noch nicht aktiv: prüfe zeitlichen und thematischen Zusammenhang
		if (confirmationCount == 0 || (nowMs - firstSignalMs) > CONFIRMATION_WINDOW_MS || !isRelatedContext(pendingContextKey, contextKey)) {
			this.confirmationCount = 1;
			this.pendingContextKey = contextKey;
			this.pendingQuestName = cleanName;
			this.pendingProgressText = cleanProg;
			this.firstSignalMs = nowMs;
			this.lastUpdateMs = nowMs;
			return;
		}

		// Zweites zusammengehöriges Slayer-Signal innerhalb des Zeitfensters -> Tracker aktivieren!
		this.confirmationCount = 2;
		this.active = true;
		this.activeQuestName = !cleanName.equals("Slayer-Auftrag") ? cleanName : pendingQuestName;
		this.progressText = cleanProg;
		this.lastUpdateMs = nowMs;
	}

	public synchronized void updateQuest(String questName, String progressText) {
		recordSignal(questName, progressText, System.currentTimeMillis());
	}

	public synchronized void recordQuestCompleted(String questName) {
		recordQuestCompleted(questName, System.currentTimeMillis());
	}

	public synchronized void recordQuestCompleted(String questName, long nowMs) {
		expireIfInactive(nowMs);
		String cleanName = (questName == null || questName.isBlank()) ? "Slayer-Auftrag" : questName.trim();
		if (!active && confirmationCount == 0) {
			// Einzelne Abschluss-Nachricht ohne vorheriges Slayer-Signal aktiviert noch keinen vollen Tracker
			recordSignal(cleanName, "Abgeschlossen", nowMs);
			return;
		}
		this.completedCount++;
		this.active = true;
		this.confirmationCount = Math.max(2, confirmationCount + 1);
		if (!cleanName.equals("Slayer-Auftrag")) {
			this.activeQuestName = cleanName;
		} else if (this.activeQuestName.isBlank()) {
			this.activeQuestName = pendingQuestName.isBlank() ? cleanName : pendingQuestName;
		}
		this.progressText = "Abgeschlossen";
		this.lastUpdateMs = nowMs;
	}

	public synchronized boolean hasObservedQuest() {
		return hasObservedQuest(System.currentTimeMillis());
	}

	public synchronized boolean hasObservedQuest(long nowMs) {
		expireIfInactive(nowMs);
		return active && !activeQuestName.isBlank();
	}

	public synchronized boolean isAwaitingConfirmation() {
		return !active && confirmationCount == 1;
	}

	public synchronized int getConfirmationCount() {
		return confirmationCount;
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

	public synchronized void expireIfInactive(long nowMs) {
		if (lastUpdateMs > 0 && (nowMs - lastUpdateMs) > INACTIVITY_TIMEOUT_MS) {
			reset();
		}
	}

	public synchronized void reset() {
		this.active = false;
		this.activeQuestName = "";
		this.progressText = "";
		this.completedCount = 0;
		this.confirmationCount = 0;
		this.pendingContextKey = "";
		this.pendingQuestName = "";
		this.pendingProgressText = "";
		this.firstSignalMs = 0L;
		this.lastUpdateMs = 0L;
	}

	private static String extractContextKey(String name, String text) {
		String norm = GermanNumberParser.normalizeStyledUnicode(name + " " + text).toLowerCase(Locale.ROOT);
		if (norm.contains("zombie") || norm.contains("untot") || norm.contains("revenant")) {
			return "slayer:zombie";
		}
		if (norm.contains("skelett") || norm.contains("skeleton") || norm.contains("wither")) {
			return "slayer:skeleton";
		}
		if (norm.contains("spinne") || norm.contains("spider") || norm.contains("tarantula")) {
			return "slayer:spider";
		}
		if (norm.contains("wolf") || norm.contains("sven")) {
			return "slayer:wolf";
		}
		if (norm.contains("enderman") || norm.contains("void")) {
			return "slayer:enderman";
		}
		if (norm.contains("blaze") || norm.contains("lohe")) {
			return "slayer:blaze";
		}
		if (norm.contains("creeper") || norm.contains("slime") || norm.contains("magma") || norm.contains("piglin")) {
			return "slayer:other_mob";
		}
		if (norm.contains("slayer")) {
			return "slayer:generic";
		}
		if (norm.contains("kopfgeld") || norm.contains("jagdauftrag") || norm.contains("auftrag")) {
			return "quest:generic";
		}
		return "other";
	}

	private static boolean isRelatedContext(String existingKey, String newKey) {
		if (existingKey == null || existingKey.isBlank()) {
			return true;
		}
		if (existingKey.equals(newKey)) {
			return true;
		}
		// Spezifischer Slayer + generischer Slayer gehören zusammen, nicht aber völlig andere Themen
		if (existingKey.startsWith("slayer:") && newKey.startsWith("slayer:")) {
			return existingKey.equals("slayer:generic") || newKey.equals("slayer:generic");
		}
		return false;
	}
}
