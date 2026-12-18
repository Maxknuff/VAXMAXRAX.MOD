package com.veylorsky.skyblock;

/**
 * Berechnet den Fortschritt beim Veylor-Insellevel anhand bestätigter Serverdaten.
 *
 * Formel:
 * - Level = floor(sqrt(Wert / 100))
 * - Benötigter Wert für Level L = 100 * L^2
 * - Fehlender Wert = max(0, (100 * Ziel^2) - aktuellerWert)
 * - Benötigte Diamantblöcke = ceil(Fehlender Wert / 600)
 *
 * Erfindet niemals einen genauen Inselwert, wenn lediglich ein Level ohne Wert bekannt ist.
 */
public final class IslandLevelCalculator {
	public record ProgressReport(
		Integer currentLevel,
		Double currentValue,
		int targetLevel,
		double targetRequiredValue,
		Double missingValue,
		Long requiredDiamondBlocks,
		String sourceNote
	) {
		public boolean hasExactValue() {
			return currentValue != null;
		}
	}

	private static final IslandLevelCalculator INSTANCE = new IslandLevelCalculator();

	private Integer observedLevel = null;
	private Double observedValue = null;
	private String sourceNote = "";
	private long lastUpdateMs = 0L;

	public static IslandLevelCalculator getInstance() {
		return INSTANCE;
	}

	public static int calculateLevelFromValue(double value) {
		if (value <= 0.0 || Double.isNaN(value)) {
			return 0;
		}
		return (int) Math.floor(Math.sqrt(value / 100.0));
	}

	public static double requiredValueForLevel(int level) {
		if (level <= 0) {
			return 0.0;
		}
		return 100.0 * level * level;
	}

	public static long calculateRequiredDiamondBlocks(double missingValue) {
		if (missingValue <= 0.0) {
			return 0L;
		}
		return (long) Math.ceil(missingValue / IslandBlockValues.DIAMOND_BLOCK_VALUE);
	}

	public synchronized void updateFromScoreboard(Double scoreboardLevel, Double scoreboardValue) {
		if (scoreboardValue != null && scoreboardValue >= 0.0) {
			this.observedValue = scoreboardValue;
			this.observedLevel = scoreboardLevel != null
				? (int) Math.floor(scoreboardLevel)
				: calculateLevelFromValue(scoreboardValue);
			this.sourceNote = "Scoreboard";
			this.lastUpdateMs = System.currentTimeMillis();
		} else if (scoreboardLevel != null && scoreboardLevel >= 0.0) {
			int lvl = (int) Math.floor(scoreboardLevel);
			// Wenn Level sich gegenüber dem alten Wert geändert hat, alten Detailwert nicht falsch weiterverwenden
			if (this.observedValue != null && calculateLevelFromValue(this.observedValue) != lvl) {
				this.observedValue = null;
			}
			this.observedLevel = lvl;
			if (this.observedValue == null) {
				this.sourceNote = "Scoreboard (nur Level)";
			}
			this.lastUpdateMs = System.currentTimeMillis();
		}
	}

	public synchronized void updateFromChat(Integer level, Double value, String source) {
		if (value != null && value >= 0.0) {
			this.observedValue = value;
			this.observedLevel = level != null && level >= 0 ? level : calculateLevelFromValue(value);
			this.sourceNote = source == null || source.isBlank() ? "/is level" : source;
			this.lastUpdateMs = System.currentTimeMillis();
		} else if (level != null && level >= 0) {
			if (this.observedValue != null && calculateLevelFromValue(this.observedValue) != level) {
				this.observedValue = null;
			}
			this.observedLevel = level;
			if (this.observedValue == null) {
				this.sourceNote = source == null || source.isBlank() ? "Chat (nur Level)" : source;
			}
			this.lastUpdateMs = System.currentTimeMillis();
		}
	}

	public synchronized void reset() {
		this.observedLevel = null;
		this.observedValue = null;
		this.sourceNote = "";
		this.lastUpdateMs = 0L;
	}

	/**
	 * Erstellt den Berechnungsbericht.
	 * @param configuredTargetLevel {@code <= 0} bedeutet automatisch {@code aktuellesLevel + 1}.
	 */
	public synchronized ProgressReport computeReport(int configuredTargetLevel) {
		Integer curLvl = this.observedLevel;
		if (curLvl == null && this.observedValue != null) {
			curLvl = calculateLevelFromValue(this.observedValue);
		}

		int effectiveTarget;
		if (configuredTargetLevel > 0) {
			effectiveTarget = configuredTargetLevel;
		} else if (curLvl != null) {
			effectiveTarget = curLvl + 1;
		} else {
			effectiveTarget = 1;
		}

		double targetReqVal = requiredValueForLevel(effectiveTarget);
		Double missing = null;
		Long diamonds = null;
		if (this.observedValue != null) {
			missing = Math.max(0.0, targetReqVal - this.observedValue);
			diamonds = calculateRequiredDiamondBlocks(missing);
		}

		return new ProgressReport(
			curLvl,
			this.observedValue,
			effectiveTarget,
			targetReqVal,
			missing,
			diamonds,
			this.sourceNote
		);
	}

	public synchronized long getLastUpdateMs() {
		return lastUpdateMs;
	}
}
