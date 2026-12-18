package com.veylorsky.parser;

import com.veylorsky.util.GermanNumberParser;

import java.util.OptionalDouble;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parst RPG-ActionBar- / Hotbar-Overlay-Nachrichten:
 * Leben, Verteidigung, Mana/Energie, Skill-XP, Job-/Coin-Belohnungen, Pet-XP,
 * Mining-Fortschritt und weitere Statusinfos.
 */
public final class ActionBarParser {
	private static final Pattern HEALTH_PATTERN = Pattern.compile("(\\d+(?:[.,]\\d+)?)\\s*/\\s*(\\d+(?:[.,]\\d+)?)\\s*(?:❤|♥|HP|Leben)", Pattern.CASE_INSENSITIVE);
	private static final Pattern DEFENSE_PATTERN = Pattern.compile("(\\d+(?:[.,]\\d+)?)\\s*(?:❈|🛡|DEF|Verteidigung|Rüstung)", Pattern.CASE_INSENSITIVE);
	private static final Pattern MANA_PATTERN = Pattern.compile("(\\d+(?:[.,]\\d+)?)\\s*/\\s*(\\d+(?:[.,]\\d+)?)\\s*(?:✎|✦|Mana|Energie)", Pattern.CASE_INSENSITIVE);
	private static final Pattern SKILL_XP_PATTERN = Pattern.compile(
		"\\+([\\d.,]+)\\s+([A-Za-zÄÖÜäöüß\\- ]{2,24})\\s+(?:XP|EP)(?:\\s*\\(([^)]+)\\))?",
		Pattern.CASE_INSENSITIVE
	);
	private static final Pattern COIN_REWARD_PATTERN = Pattern.compile(
		"\\+\\s*([\\d.,]+\\s*(?:k|tsd|m|mio)?)\\s*(?:Coins|€|\\$|Taler)(?:\\s*\\(([^)]+)\\))?",
		Pattern.CASE_INSENSITIVE
	);
	private static final Pattern PET_XP_PATTERN = Pattern.compile(
		"\\+([\\d.,]+)\\s*Pet[- ]?(?:XP|EP)(?:\\s*\\(([^)]+)\\))?",
		Pattern.CASE_INSENSITIVE
	);
	private static final Pattern MINING_PERCENT_PATTERN = Pattern.compile(
		"(?:mine|mining|bergbau|abbau(?:fortschritt)?)\\s*[:\\-]?\\s*(\\d{1,3}(?:[.,]\\d+)?)\\s*%",
		Pattern.CASE_INSENSITIVE
	);
	private static final Pattern PROGRESS_PERCENT_PATTERN = Pattern.compile(
		"([A-Za-zÄÖÜäöüß0-9\\- ]{3,28}?)\\s*[:\\-]?\\s*(\\d{1,3}(?:[.,]\\d+)?)\\s*%"
	);

	public record ParsedActionBar(
		Double health,
		Double maxHealth,
		Double defense,
		Double mana,
		Double maxMana,
		String skillName,
		Double skillXpGain,
		String skillProgressText,
		Double coinGain,
		String coinSource,
		Double petXpGain,
		Double miningPercent,
		String extraStatusText
	) {
		public ParsedActionBar(
			Double health,
			Double maxHealth,
			Double defense,
			Double mana,
			Double maxMana,
			String skillName,
			Double skillXpGain,
			String skillProgressText
		) {
			this(health, maxHealth, defense, mana, maxMana, skillName, skillXpGain, skillProgressText, null, null, null, null, null);
		}

		public ParsedActionBar(
			Double health,
			Double maxHealth,
			Double defense,
			Double mana,
			Double maxMana,
			String skillName,
			Double skillXpGain,
			String skillProgressText,
			Double coinGain,
			String coinSource,
			Double petXpGain,
			String extraStatusText
		) {
			this(health, maxHealth, defense, mana, maxMana, skillName, skillXpGain, skillProgressText, coinGain, coinSource, petXpGain, null, extraStatusText);
		}
	}

	private ActionBarParser() {
	}

	public static ParsedActionBar parse(String rawActionBar) {
		if (rawActionBar == null || rawActionBar.isBlank()) {
			return new ParsedActionBar(null, null, null, null, null, null, null, null, null, null, null, null, null);
		}
		String clean = GermanNumberParser.stripFormatting(rawActionBar);
		String norm = GermanNumberParser.normalizeStyledUnicode(clean);

		Double hp = null;
		Double maxHp = null;
		Matcher hpMatcher = HEALTH_PATTERN.matcher(norm);
		if (hpMatcher.find()) {
			hp = parseOpt(hpMatcher.group(1));
			maxHp = parseOpt(hpMatcher.group(2));
		}

		Double def = null;
		Matcher defMatcher = DEFENSE_PATTERN.matcher(norm);
		if (defMatcher.find()) {
			def = parseOpt(defMatcher.group(1));
		}

		Double mana = null;
		Double maxMana = null;
		Matcher manaMatcher = MANA_PATTERN.matcher(norm);
		if (manaMatcher.find()) {
			mana = parseOpt(manaMatcher.group(1));
			maxMana = parseOpt(manaMatcher.group(2));
		}

		String skillName = null;
		Double skillXpGain = null;
		String skillProgress = null;
		Matcher xpMatcher = SKILL_XP_PATTERN.matcher(norm);
		if (xpMatcher.find()) {
			String candidateSkill = xpMatcher.group(2).trim();
			if (!candidateSkill.equalsIgnoreCase("Pet")) {
				skillXpGain = parseOpt(xpMatcher.group(1));
				skillName = candidateSkill;
				skillProgress = xpMatcher.group(3) != null ? xpMatcher.group(3).trim() : null;
			}
		}

		Double coinGain = null;
		String coinSource = null;
		Matcher coinMatcher = COIN_REWARD_PATTERN.matcher(norm);
		if (coinMatcher.find()) {
			OptionalDouble amt = GermanNumberParser.parseFirstNumber(coinMatcher.group(1));
			if (amt.isPresent() && amt.getAsDouble() > 0) {
				coinGain = amt.getAsDouble();
				coinSource = coinMatcher.group(2) != null ? coinMatcher.group(2).trim() : "Hotbar";
			}
		}

		Double petXpGain = null;
		Matcher petMatcher = PET_XP_PATTERN.matcher(norm);
		if (petMatcher.find()) {
			petXpGain = parseOpt(petMatcher.group(1));
		}

		Double miningPct = null;
		Matcher miningMatcher = MINING_PERCENT_PATTERN.matcher(norm);
		if (miningMatcher.find()) {
			Double parsed = parseOpt(miningMatcher.group(1));
			if (parsed != null && parsed >= 0.0 && parsed <= 100.0) {
				miningPct = parsed;
			}
		}

		String extraStatus = extractExtraStatus(clean, norm);

		return new ParsedActionBar(
			hp, maxHp, def, mana, maxMana,
			skillName, skillXpGain, skillProgress,
			coinGain, coinSource, petXpGain, miningPct, extraStatus
		);
	}

	private static String extractExtraStatus(String clean, String norm) {
		String[] segments = clean.split("(?:\\s*[|•]\\s*|\\s{2,})");
		StringBuilder extras = new StringBuilder();
		for (String seg : segments) {
			String trimmed = seg.trim();
			if (trimmed.isEmpty()) {
				continue;
			}
			String segNorm = GermanNumberParser.normalizeStyledUnicode(trimmed);
			if (HEALTH_PATTERN.matcher(segNorm).find()
				|| DEFENSE_PATTERN.matcher(segNorm).find()
				|| MANA_PATTERN.matcher(segNorm).find()
				|| SKILL_XP_PATTERN.matcher(segNorm).find()
				|| COIN_REWARD_PATTERN.matcher(segNorm).find()
				|| PET_XP_PATTERN.matcher(segNorm).find()) {
				continue;
			}
			if (trimmed.length() >= 3) {
				if (!extras.isEmpty()) {
					extras.append(" • ");
				}
				extras.append(trimmed);
			}
		}
		if (extras.isEmpty()) {
			Matcher pct = PROGRESS_PERCENT_PATTERN.matcher(norm);
			if (pct.find() && !norm.contains("❤") && !norm.contains("✎")) {
				return clean;
			}
		}
		return extras.isEmpty() ? null : extras.toString();
	}

	private static Double parseOpt(String raw) {
		OptionalDouble d = GermanNumberParser.parseNormalizedNumber(raw, null);
		return d.isPresent() ? d.getAsDouble() : null;
	}
}
