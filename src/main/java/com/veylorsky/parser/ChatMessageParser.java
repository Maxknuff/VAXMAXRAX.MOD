package com.veylorsky.parser;

import com.veylorsky.skyblock.DungeonContextEvaluator;
import com.veylorsky.util.GermanNumberParser;

import java.util.Locale;
import java.util.OptionalDouble;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parst Chat-Ereignisse von Veylor (Coins-Transaktionen aus Basar/AH/Market/Jobs,
 * /itemwert, Skill-Level-Ups, Dungeon/Boss-Events und strenge Slayer-Meldungen).
 */
public final class ChatMessageParser {
	public enum EventType {
		NONE,
		COIN_INCOME,
		COIN_EXPENSE,
		ITEMWERT_RESULT,
		SKILL_LEVEL_UP,
		DUNGEON_START,
		DUNGEON_END,
		BOSS_SPAWN,
		BOSS_DEFEAT,
		SLAYER_UPDATE,
		ISLAND_LEVEL_INFO,
		PET_SUMMON,
		PET_DESPAWN,
		PET_LEVEL_UP
	}

	public record ParsedChatEvent(
		EventType type,
		Double amount,
		String subject,
		String detail,
		Integer level
	) {
		public static final ParsedChatEvent NONE = new ParsedChatEvent(EventType.NONE, null, "", "", null);
	}

	private static final Pattern ITEMWERT_PATTERN = Pattern.compile(
		"(?:itemwert|durchschnittspreis|marktwert)(?:\\s+(?:von|für))?\\s+(.+?)\\s*[:\\-]\\s*([\\d.,]+\\s*(?:k|tsd|m|mio|b|mrd)?)\\s*(?:coins|€|\\$|taler)?",
		Pattern.CASE_INSENSITIVE
	);

	private static final Pattern COIN_GAIN_PATTERN = Pattern.compile(
		"(?:\\+\\s*([\\d.,]+\\s*(?:k|tsd|m|mio|b|mrd)?)\\s*(?:coins|€|\\$|taler)"
			+ "|(?:für\\s+)?([\\d.,]+\\s*(?:k|tsd|m|mio|b|mrd)?)\\s*(?:coins|€|\\$|taler)\\s*(?:erhalten|bekommen|gutgeschrieben|verdient|gewonnen|verkauft|versteigert)"
			+ "|(?:erhalten|bekommen|verkauft für|verkaufsauftrag.*?für|auktion verkauft[^\\d]*|basar[^\\d]*\\+?|gewinn(?: von)?|belohnung:?)[\\s:]*([\\d.,]+\\s*(?:k|tsd|m|mio|b|mrd)?)\\s*(?:coins|€|\\$|taler))",
		Pattern.CASE_INSENSITIVE
	);

	private static final Pattern COIN_SPEND_PATTERN = Pattern.compile(
		"(?:-\\s*([\\d.,]+\\s*(?:k|tsd|m|mio|b|mrd)?)\\s*(?:coins|€|\\$|taler)"
			+ "|(?:für\\s+)?([\\d.,]+\\s*(?:k|tsd|m|mio|b|mrd)?)\\s*(?:coins|€|\\$|taler)\\s*(?:bezahlt|ausgegeben|abgezogen|verloren|überwiesen|gekauft|ersteigert)"
			+ "|(?:bezahlt|ausgegeben|gekauft für|kaufauftrag.*?für|ersteigert für|abgebucht|kosten:?)[\\s:]*([\\d.,]+\\s*(?:k|tsd|m|mio|b|mrd)?)\\s*(?:coins|€|\\$|taler))",
		Pattern.CASE_INSENSITIVE
	);

	private static final Pattern SKILL_LVL_PATTERN = Pattern.compile(
		"(?:skill\\s+)?([A-Za-zÄÖÜäöüß\\-]{3,24})\\s+(?:auf\\s+)?(?:level|stufe|lvl)\\s+(\\d+)",
		Pattern.CASE_INSENSITIVE
	);

	private static final Pattern SLAYER_PROGRESS_PATTERN = Pattern.compile(
		"(?:slayer|kopfgeld|jagdauftrag).*?(?:gestartet|aktiv|abgeschlossen|besiegt|erledigt|fortschritt|töte|\\d+\\s*/\\s*\\d+)",
		Pattern.CASE_INSENSITIVE
	);

	private static final Pattern ISLAND_VALUE_PATTERN = Pattern.compile(
		"(?:insel[- ]?wert|island[- ]?(?:worth|value)|wert deine(?:r|s) insel|aktueller wert)\\s*[:\\-=]?\\s*([\\d.,]+\\s*(?:k|tsd|m|mio|b|mrd)?)",
		Pattern.CASE_INSENSITIVE
	);

	private static final Pattern ISLAND_LEVEL_CHAT_PATTERN = Pattern.compile(
		"(?:insel[- ]?level|island[- ]?level|is[- ]?level|level deine(?:r|s) insel)\\s*[:\\-=]?\\s*([\\d.,]+)",
		Pattern.CASE_INSENSITIVE
	);

	private static final Pattern PET_LEVEL_UP_PATTERN = Pattern.compile(
		"(?:dein\\s+)?([A-Za-zÄÖÜäöüß\\- ]{2,24}?)(?:-Pet|\\s+Pet)?\\s+ist\\s+auf\\s+(?:Level|Stufe|Lvl)\\s+(\\d+)\\s+(?:aufgestiegen|gestiegen)",
		Pattern.CASE_INSENSITIVE
	);

	private static final Pattern PET_SUMMON_PATTERN = Pattern.compile(
		"(?:pet|begleiter|haustier)\\s+(?:beschworen|ausgerüstet|aktiviert)\\s*[:\\-]?\\s*(.+)|du\\s+hast\\s+(?:dein\\s+)?([A-Za-zÄÖÜäöüß\\- ]{2,24}?)(?:-Pet|\\s+Pet)\\s*(?:\\((?:Level|Lv\\.?|Stufe)\\s*(\\d+)\\))?\\s+(?:beschworen|geruf|ausgerüstet)",
		Pattern.CASE_INSENSITIVE
	);

	private ChatMessageParser() {
	}

	public static ParsedChatEvent parse(String rawMessage) {
		if (rawMessage == null || rawMessage.isBlank()) {
			return ParsedChatEvent.NONE;
		}
		String clean = GermanNumberParser.stripFormatting(rawMessage);
		String norm = GermanNumberParser.normalizeStyledUnicode(clean);
		String lower = norm.toLowerCase(Locale.ROOT);

		// 1. /itemwert Antwort erkennen
		Matcher itemwert = ITEMWERT_PATTERN.matcher(norm);
		if (itemwert.find()) {
			String itemName = itemwert.group(1).replaceAll("\\([^)]*\\)", "").trim();
			OptionalDouble price = GermanNumberParser.parseFirstNumber(itemwert.group(2));
			if (price.isPresent() && !itemName.isEmpty()) {
				return new ParsedChatEvent(EventType.ITEMWERT_RESULT, price.getAsDouble(), itemName, clean, null);
			}
		}

		// 2. Island Level / Inselwert (/is level, /is calc)
		Matcher isValMatcher = ISLAND_VALUE_PATTERN.matcher(norm);
		Matcher isLvlMatcher = ISLAND_LEVEL_CHAT_PATTERN.matcher(norm);
		Double isVal = isValMatcher.find() ? GermanNumberParser.parseFirstNumber(isValMatcher.group(1)).orElse(-1.0) : null;
		Integer isLvl = isLvlMatcher.find()
			? (int) Math.round(GermanNumberParser.parseFirstNumber(isLvlMatcher.group(1)).orElse(-1.0))
			: null;
		if ((isVal != null && isVal >= 0) || (isLvl != null && isLvl >= 0)) {
			return new ParsedChatEvent(
				EventType.ISLAND_LEVEL_INFO,
				(isVal != null && isVal >= 0) ? isVal : null,
				"Insel",
				clean,
				(isLvl != null && isLvl >= 0) ? isLvl : null
			);
		}

		// 3. Pet Beschwören / Einpacken / Level-Up
		Matcher petLvlUp = PET_LEVEL_UP_PATTERN.matcher(norm);
		if (petLvlUp.find()) {
			return new ParsedChatEvent(
				EventType.PET_LEVEL_UP,
				null,
				petLvlUp.group(1).trim(),
				clean,
				Integer.parseInt(petLvlUp.group(2))
			);
		}
		if ((lower.contains("pet") || lower.contains("begleiter") || lower.contains("haustier"))
			&& (lower.contains("eingepackt") || lower.contains("verabschiedet") || lower.contains("deaktiviert") || lower.contains("zurückgerufen"))) {
			return new ParsedChatEvent(EventType.PET_DESPAWN, null, "", clean, null);
		}
		Matcher petSummon = PET_SUMMON_PATTERN.matcher(norm);
		if (petSummon.find()) {
			String petText = petSummon.group(1) != null ? petSummon.group(1).trim() : petSummon.group(2).trim();
			Integer petLvl = petSummon.group(3) != null ? Integer.parseInt(petSummon.group(3)) : null;
			return new ParsedChatEvent(EventType.PET_SUMMON, null, petText, clean, petLvl);
		}

		// 4. Dungeon / Boss-Arena Start & Ende (strikt ohne Server-Events wie „Festmahl der Zitadelle“)
		if (DungeonContextEvaluator.isExplicitDungeonStartMessage(norm)) {
			return new ParsedChatEvent(EventType.DUNGEON_START, null, "Dungeon", clean, null);
		}
		if (!DungeonContextEvaluator.isNonDungeonServerEvent(norm)
			&& (containsAll(lower, "dungeon", "abgeschlossen") || containsAll(lower, "dungeon", "beendet")
				|| lower.contains("dungeon fehlgeschlagen") || lower.contains("boss-arena beendet"))) {
			return new ParsedChatEvent(EventType.DUNGEON_END, null, "Dungeon", clean, null);
		}

		// 5. Boss Spawn / Defeat (nur bei echtem Boss-Kontext ohne Server-Event)
		if (!DungeonContextEvaluator.isNonDungeonServerEvent(norm)
			&& (lower.contains("dungeon") || lower.contains("boss-arena") || lower.contains("etage"))
			&& (lower.contains("boss") && (lower.contains("gespawnt") || lower.contains("erschienen") || lower.contains("spawn")))) {
			return new ParsedChatEvent(EventType.BOSS_SPAWN, null, extractBossSubject(clean), clean, null);
		}
		if (!DungeonContextEvaluator.isNonDungeonServerEvent(norm)
			&& (lower.contains("dungeon") || lower.contains("boss-arena") || lower.contains("etage"))
			&& (lower.contains("boss") && (lower.contains("besiegt") || lower.contains("getötet") || lower.contains("defeated")))) {
			return new ParsedChatEvent(EventType.BOSS_DEFEAT, null, extractBossSubject(clean), clean, null);
		}

		// 4. Skill Level-Up
		if (lower.contains("aufgestiegen") || lower.contains("level up") || lower.contains("neue stufe") || lower.contains("level erreicht")) {
			Matcher skillMatcher = SKILL_LVL_PATTERN.matcher(norm);
			if (skillMatcher.find()) {
				int lvl = Integer.parseInt(skillMatcher.group(2));
				return new ParsedChatEvent(EventType.SKILL_LEVEL_UP, null, skillMatcher.group(1).trim(), clean, lvl);
			}
		}

		// 5. Coin-Transaktionen (Einnahmen & Ausgaben)
		Matcher spendMatcher = COIN_SPEND_PATTERN.matcher(norm);
		if (spendMatcher.find()) {
			String token = firstNonNullGroup(spendMatcher);
			OptionalDouble amt = GermanNumberParser.parseFirstNumber(token);
			if (amt.isPresent() && amt.getAsDouble() > 0) {
				String src = lower.contains("basar") || lower.contains("bazaar") ? "Basar"
					: (lower.contains("auktion") || lower.contains("ah") ? "Auktionshaus"
					: (lower.contains("markt") || lower.contains("shop") ? "Markt" : "Ausgabe"));
				return new ParsedChatEvent(EventType.COIN_EXPENSE, amt.getAsDouble(), src, clean, null);
			}
		}

		Matcher gainMatcher = COIN_GAIN_PATTERN.matcher(norm);
		if (gainMatcher.find()) {
			String token = firstNonNullGroup(gainMatcher);
			OptionalDouble amt = GermanNumberParser.parseFirstNumber(token);
			if (amt.isPresent() && amt.getAsDouble() > 0) {
				String src = lower.contains("basar") || lower.contains("bazaar") ? "Basar"
					: (lower.contains("auktion") || lower.contains("ah") ? "Auktionshaus"
					: (lower.contains("markt") || lower.contains("shop") ? "Markt" : "Einnahme"));
				return new ParsedChatEvent(EventType.COIN_INCOME, amt.getAsDouble(), src, clean, null);
			}
		}

		// 6. Slayer / Jagdauftrag (strenges Muster, keine Zufallstreffer)
		if (SLAYER_PROGRESS_PATTERN.matcher(norm).find()) {
			String subject = lower.contains("slayer") ? "Slayer-Auftrag" : "Jagdauftrag";
			return new ParsedChatEvent(EventType.SLAYER_UPDATE, null, subject, clean, null);
		}

		return ParsedChatEvent.NONE;
	}

	private static String firstNonNullGroup(Matcher matcher) {
		for (int i = 1; i <= matcher.groupCount(); i++) {
			if (matcher.group(i) != null) {
				return matcher.group(i);
			}
		}
		return null;
	}

	private static boolean containsAll(String text, String a, String b) {
		return text.contains(a) && text.contains(b);
	}

	private static String extractBossSubject(String clean) {
		int colon = clean.indexOf(':');
		if (colon > 0 && colon + 1 < clean.length()) {
			return clean.substring(colon + 1).trim();
		}
		return clean;
	}
}
