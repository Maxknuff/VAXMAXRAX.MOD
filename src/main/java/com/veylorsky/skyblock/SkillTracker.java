package com.veylorsky.skyblock;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Verfolgt real beobachtete Skill-Fortschritte (aus ActionBar, Chat und /skills-Menü)
 * mit sekundengenauer XP/Stunde-Berechnung ohne künstliche Zeitkonstante:
 * {@code XP/h = erhaltene XP / tatsächlich vergangene Sekunden * 3600}.
 */
public final class SkillTracker {
	public static final class SkillData {
		public final String name;
		public int level = -1;
		public double currentXp = -1;
		public double nextLevelXp = -1;
		public double sessionXpGained = 0;
		public double lastXpGain = 0;
		public String progressText = "";
		public String bonusSummary = "";
		public long firstObservedMs;
		public long lastXpUpdatedMs;
		public long lastUpdatedMs;

		public SkillData(String name) {
			this(name, System.currentTimeMillis());
		}

		public SkillData(String name, long nowMs) {
			this.name = name;
			this.firstObservedMs = nowMs;
			this.lastXpUpdatedMs = nowMs;
			this.lastUpdatedMs = nowMs;
		}

		public double getXpPerHour() {
			return getXpPerHour(System.currentTimeMillis());
		}

		/**
		 * Berechnet {@code XP/h = erhaltene XP / tatsächlich vergangene Sekunden * 3600}.
		 * Nutzt die sekundengenaue Session-Zeit, sofern eine Session aktiv/beendet wurde,
		 * sonst die tatsächliche Spanne seit der ersten Beobachtung (ohne künstliche Fix-Konstante).
		 */
		public double getXpPerHour(long nowMs) {
			if (sessionXpGained <= 0) {
				return 0.0;
			}
			SessionManager sm = SessionManager.getInstance();
			double elapsedSeconds;
			if (sm.hasStartedBefore()) {
				elapsedSeconds = sm.getElapsedSeconds(nowMs);
			} else {
				elapsedSeconds = Math.max(0.0, (lastXpUpdatedMs - firstObservedMs) / 1000.0);
			}
			if (elapsedSeconds < 0.1) {
				return 0.0;
			}
			return (sessionXpGained / elapsedSeconds) * 3600.0;
		}

		public double getProgressFraction() {
			if (currentXp >= 0 && nextLevelXp > 0) {
				return Math.max(0.0, Math.min(1.0, currentXp / nextLevelXp));
			}
			return -1.0;
		}
	}

	private static final SkillTracker INSTANCE = new SkillTracker();
	private final Map<String, SkillData> skills = new LinkedHashMap<>();
	private String lastActiveSkillKey = null;
	private double totalSessionXpGained = 0.0;
	private String lastXpEventSummary = "";
	private long lastXpEventTimeMs = 0L;

	public static SkillTracker getInstance() {
		return INSTANCE;
	}

	public synchronized void recordXpGain(String skillName, double xpGain, String progressText) {
		recordXpGain(skillName, xpGain, progressText, System.currentTimeMillis());
	}

	public synchronized void recordXpGain(String skillName, double xpGain, String progressText, long nowMs) {
		if (skillName == null || skillName.isBlank() || xpGain <= 0) {
			return;
		}
		SessionManager sm = SessionManager.getInstance();
		sm.checkInactivityTimeout(nowMs);
		if (sm.hasStartedBefore() && !sm.isActive()) {
			// Wenn eine Session explizit beendet wurde (manuell oder Inaktivität), laufende Endwerte nicht still verfälschen,
			// bis eine neue Session gestartet wird — außer bei passivem Tracking ohne gestartete Session.
			return;
		}
		sm.recordXpActivity(nowMs);

		String key = normalizeKey(skillName);
		SkillData data = skills.computeIfAbsent(key, k -> new SkillData(skillName.trim(), nowMs));
		data.sessionXpGained += xpGain;
		data.lastXpGain = xpGain;
		totalSessionXpGained += xpGain;
		if (progressText != null && !progressText.isBlank()) {
			data.progressText = progressText;
		}
		data.lastXpUpdatedMs = nowMs;
		data.lastUpdatedMs = nowMs;
		lastActiveSkillKey = key;
		lastXpEventSummary = "+" + com.veylorsky.util.NumberFormatter.formatExactCoins(xpGain) + " " + data.name + " XP";
		lastXpEventTimeMs = nowMs;
	}

	public synchronized void recordLevelUp(String skillName, int newLevel) {
		if (skillName == null || skillName.isBlank() || newLevel < 0) {
			return;
		}
		String key = normalizeKey(skillName);
		SkillData data = skills.computeIfAbsent(key, k -> new SkillData(skillName.trim()));
		data.level = newLevel;
		data.lastUpdatedMs = System.currentTimeMillis();
		lastActiveSkillKey = key;
	}

	public synchronized void recordFromSkillMenu(String skillName, int level, double currentXp, double nextLevelXp, String bonusSummary) {
		if (skillName == null || skillName.isBlank()) {
			return;
		}
		String key = normalizeKey(skillName);
		SkillData data = skills.computeIfAbsent(key, k -> new SkillData(skillName.trim()));
		if (level >= 0) {
			data.level = level;
		}
		if (currentXp >= 0) {
			data.currentXp = currentXp;
		}
		if (nextLevelXp > 0) {
			data.nextLevelXp = nextLevelXp;
		}
		if (bonusSummary != null && !bonusSummary.isBlank()) {
			data.bonusSummary = bonusSummary;
		}
		data.lastUpdatedMs = System.currentTimeMillis();
	}

	public synchronized SkillData getLastActiveSkill() {
		if (lastActiveSkillKey != null) {
			SkillData active = skills.get(lastActiveSkillKey);
			if (active != null) {
				return active;
			}
		}
		return skills.values().stream()
			.max(Comparator.comparingLong(s -> s.lastUpdatedMs))
			.orElse(null);
	}

	public synchronized List<SkillData> getAllSkills() {
		List<SkillData> list = new ArrayList<>(skills.values());
		list.sort(Comparator.comparing((SkillData s) -> s.name));
		return list;
	}

	public synchronized boolean hasAnySkillData() {
		return !skills.isEmpty();
	}

	public synchronized double getTotalSessionXpGained() {
		return totalSessionXpGained;
	}

	public synchronized String getLastXpEventSummary() {
		return lastXpEventSummary;
	}

	public synchronized long getLastXpEventTimeMs() {
		return lastXpEventTimeMs;
	}

	public synchronized double getSessionTotalXpPerHour(long nowMs) {
		if (totalSessionXpGained <= 0) {
			return 0.0;
		}
		SessionManager sm = SessionManager.getInstance();
		double secs = sm.hasStartedBefore() ? sm.getElapsedSeconds(nowMs) : computeEarliestElapsedSeconds(nowMs);
		if (secs < 0.1) {
			return 0.0;
		}
		return (totalSessionXpGained / secs) * 3600.0;
	}

	private double computeEarliestElapsedSeconds(long nowMs) {
		long minStart = Long.MAX_VALUE;
		long maxUpdate = 0L;
		for (SkillData d : skills.values()) {
			minStart = Math.min(minStart, d.firstObservedMs);
			maxUpdate = Math.max(maxUpdate, d.lastUpdatedMs);
		}
		if (minStart == Long.MAX_VALUE || maxUpdate <= minStart) {
			return 0.0;
		}
		return (maxUpdate - minStart) / 1000.0;
	}

	public synchronized void resetSession() {
		skills.clear();
		lastActiveSkillKey = null;
		totalSessionXpGained = 0.0;
		lastXpEventSummary = "";
		lastXpEventTimeMs = 0L;
	}

	/**
	 * Behält bekannte Level aus /skills, setzt aber alle Session-XP-Zähler für einen sauberen Neustart auf 0 zurück.
	 */
	public synchronized void resetSessionCountersKeepLevels(long nowMs) {
		totalSessionXpGained = 0.0;
		lastXpEventSummary = "";
		lastXpEventTimeMs = 0L;
		for (SkillData d : skills.values()) {
			d.sessionXpGained = 0.0;
			d.lastXpGain = 0.0;
			d.firstObservedMs = nowMs;
			d.lastXpUpdatedMs = nowMs;
			d.lastUpdatedMs = nowMs;
		}
	}

	private static String normalizeKey(String name) {
		return name.trim().toLowerCase(Locale.ROOT);
	}
}
