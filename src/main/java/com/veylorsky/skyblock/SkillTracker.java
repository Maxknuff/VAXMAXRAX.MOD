package com.veylorsky.skyblock;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Verfolgt real beobachtete Skill-Fortschritte (aus ActionBar, Chat und /skills-Menü) inklusive XP/Stunde.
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
		public long lastUpdatedMs;

		public SkillData(String name) {
			this.name = name;
			long now = System.currentTimeMillis();
			this.firstObservedMs = now;
			this.lastUpdatedMs = now;
		}

		public double getXpPerHour() {
			if (sessionXpGained <= 0) {
				return 0.0;
			}
			long elapsedMs = Math.max(15_000L, lastUpdatedMs - firstObservedMs);
			return sessionXpGained / (elapsedMs / 3_600_000.0);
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

	public static SkillTracker getInstance() {
		return INSTANCE;
	}

	public synchronized void recordXpGain(String skillName, double xpGain, String progressText) {
		if (skillName == null || skillName.isBlank() || xpGain <= 0) {
			return;
		}
		String key = normalizeKey(skillName);
		SkillData data = skills.computeIfAbsent(key, k -> new SkillData(skillName.trim()));
		data.sessionXpGained += xpGain;
		data.lastXpGain = xpGain;
		if (progressText != null && !progressText.isBlank()) {
			data.progressText = progressText;
		}
		data.lastUpdatedMs = System.currentTimeMillis();
		lastActiveSkillKey = key;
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

	public synchronized void resetSession() {
		skills.clear();
		lastActiveSkillKey = null;
	}

	private static String normalizeKey(String name) {
		return name.trim().toLowerCase(Locale.ROOT);
	}
}
