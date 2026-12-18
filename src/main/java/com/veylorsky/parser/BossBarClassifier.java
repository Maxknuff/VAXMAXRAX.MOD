package com.veylorsky.parser;

import com.veylorsky.skyblock.DungeonContextEvaluator;
import com.veylorsky.util.GermanNumberParser;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Klassifiziert Minecraft-BossBars eindeutig in echte Bossgegner, Haustiere/Pets,
 * Mining-/Skill-Fortschritt oder Server-Statusanzeigen, um Verwechslungen zu vermeiden.
 */
public final class BossBarClassifier {
	public enum BarKind {
		PET,
		MINING_PROGRESS,
		SERVER_STATUS,
		BOSS,
		UNKNOWN
	}

	public record ClassifiedBar(
		BarKind kind,
		String label,
		String rawText,
		float progress
	) {
	}

	private static final Pattern LEVEL_PATTERN = Pattern.compile("(?:lv\\.?|lvl|stufe|level)\\s*\\d+", Pattern.CASE_INSENSITIVE);

	private BossBarClassifier() {
	}

	public static ClassifiedBar classify(String rawTitle, float progress, boolean dungeonRunActive) {
		String clean = GermanNumberParser.stripFormatting(rawTitle);
		if (clean.isBlank()) {
			return new ClassifiedBar(BarKind.UNKNOWN, "", "", clamp01(progress));
		}
		String norm = GermanNumberParser.normalizeStyledUnicode(clean);
		String lower = norm.toLowerCase(Locale.ROOT);
		float clamped = clamp01(progress);

		// 1. Ausgerüstete Pets / Haustiere (NICHT als Boss interpretieren)
		if (isPetBar(lower)) {
			return new ClassifiedBar(BarKind.PET, clean, clean, clamped);
		}

		// 2. Server-Statusanzeigen, Booster, Events (z. B. „Festmahl der Zitadelle“), Ankündigungen
		if (isServerStatusBar(lower) || DungeonContextEvaluator.isNonDungeonServerEvent(clean)) {
			return new ClassifiedBar(BarKind.SERVER_STATUS, clean, clean, clamped);
		}

		// 3. Mining- / Abbau- / Skill-Fortschritt (NICHT als Boss interpretieren)
		if (isMiningOrProgressBar(lower)) {
			return new ClassifiedBar(BarKind.MINING_PROGRESS, clean, clean, clamped);
		}

		// 4. Echte Bosse / Boss-Arena / Dungeon-Gegner
		if (isTrueBossBar(lower, dungeonRunActive)) {
			return new ClassifiedBar(BarKind.BOSS, clean, clean, clamped);
		}

		// 5. Nicht eindeutig zuordenbar -> neutraler Status, niemals als Boss erfinden
		return new ClassifiedBar(BarKind.UNKNOWN, clean, clean, clamped);
	}

	private static boolean isPetBar(String lower) {
		if (lower.contains("pet:") || lower.contains("pet ") || lower.endsWith(" pet")
			|| lower.contains("[pet]") || lower.contains("haustier") || lower.contains("begleiter")
			|| lower.contains("pet-xp") || lower.contains("pet xp") || lower.contains("tier:")) {
			return true;
		}
		// Typische Pet-Anzeigen mit Level ohne Boss-Keywords: "[Lv. 42] Tiger" / "Bienen-Pet"
		if (LEVEL_PATTERN.matcher(lower).find()
			&& !lower.contains("boss") && !lower.contains("hp") && !lower.contains("wächter")
			&& !lower.contains("drache") && !lower.contains("titan") && !lower.contains("arena")
			&& containsAny(lower, "tiger", "wolf", "katze", "biene", "golem", "fuchs", "eule", "bär", "schleim", "phönix", "phoenix", "papagei", "pferd", "delfin", "allay", "axolotl")) {
			return true;
		}
		return false;
	}

	private static boolean isMiningOrProgressBar(String lower) {
		return containsAny(lower,
			"mining", "bergbau", "abbau", "abbauen", "erz", "cobble", "steinbruch",
			"fortschritt", "progress", "holzfällen", "foraging", "landwirtschaft", "farming",
			"angeln", "fishing", "graben", "schmieden", "alchemie", "verzauberung",
			" xp", "+xp", " ep", "skill", "block-ziel", "blöcke", "etappe");
	}

	private static boolean isServerStatusBar(String lower) {
		return containsAny(lower,
			"veylor", "willkommen", "welcome", "booster", "boost", "restart", "neustart",
			"wartung", "vote", "rabatt", "sale", "ankündigung", "news", "event:",
			"festmahl", "zitadelle", "festival", "feast", "turnier", "wettbewerb",
			"doppelte", "2x ", "3x ", "fly", "flugzeit", "online", "discord.gg");
	}

	private static boolean isTrueBossBar(String lower, boolean dungeonRunActive) {
		if (!dungeonRunActive) {
			// Ohne verifizierten aktiven Dungeon keine beliebigen Server-Bars als Boss anzeigen
			return containsAny(lower, "dungeon-boss", "etagen-boss", "endboss");
		}
		if (containsAny(lower,
			"boss", "wächter", "wachter", "drache", "dragon", "wither", "titan",
			"könig", "koenig", "dämon", "demon", "lord", "oberhaupt", "riese",
			"leviathan", "krake", "koloss", "necromancer", "enderdrache", "hp", "❤", "♥")) {
			return true;
		}
		return true;
	}

	private static boolean containsAny(String text, String... needles) {
		for (String n : needles) {
			if (text.contains(n)) {
				return true;
			}
		}
		return false;
	}

	private static float clamp01(float v) {
		return Math.max(0.0f, Math.min(1.0f, v));
	}
}
