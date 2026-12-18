package com.veylorsky.core;

import com.veylorsky.skyblock.DungeonContextEvaluator;
import com.veylorsky.util.GermanNumberParser;

import java.util.List;
import java.util.Locale;

/**
 * Reine Logik zur Erkennung von Veylor.NET und dem aktiven Spielmodus (SkyBlock, Dungeon, Survival, Lobby)
 * anhand von Server-Adresse, Scoreboard, Tablist-Header/Footer und Chat-Markern.
 */
public final class VeylorServerEvaluator {
	private VeylorServerEvaluator() {
	}

	public static boolean isVeylorHost(String serverAddress, List<String> allowedHosts) {
		if (serverAddress == null || serverAddress.isBlank()) {
			return false;
		}
		String host = serverAddress.trim().toLowerCase(Locale.ROOT);
		int portSep = host.indexOf(':');
		if (portSep >= 0) {
			host = host.substring(0, portSep);
		}
		if (host.endsWith(".")) {
			host = host.substring(0, host.length() - 1);
		}
		if (allowedHosts == null || allowedHosts.isEmpty()) {
			return host.equals("veylor.net") || host.endsWith(".veylor.net");
		}
		for (String allowed : allowedHosts) {
			if (allowed == null || allowed.isBlank()) {
				continue;
			}
			String normalized = allowed.trim().toLowerCase(Locale.ROOT);
			if (host.equals(normalized) || host.endsWith("." + normalized)) {
				return true;
			}
		}
		return false;
	}

	public static ServerMode detectMode(
		boolean isConnected,
		boolean isLocalSingleplayer,
		String serverAddress,
		List<String> allowedHosts,
		String scoreboardTitle,
		List<String> scoreboardLines,
		String tabHeader,
		String tabFooter,
		String recentZoneOrChatHint
	) {
		if (!isConnected || isLocalSingleplayer) {
			return ServerMode.OFFLINE;
		}

		boolean hostMatch = isVeylorHost(serverAddress, allowedHosts);
		StringBuilder combined = new StringBuilder();
		appendClean(combined, scoreboardTitle);
		boolean hasScoreboardLines = scoreboardLines != null && !scoreboardLines.isEmpty();
		if (scoreboardLines != null) {
			for (String line : scoreboardLines) {
				appendClean(combined, line);
			}
		}
		appendClean(combined, tabHeader);
		appendClean(combined, tabFooter);
		appendClean(combined, recentZoneOrChatHint);

		String text = combined.toString().toLowerCase(Locale.ROOT);
		boolean brandMatch = text.contains("veylor.net") || text.contains("veylor");

		if (!hostMatch && !brandMatch) {
			return ServerMode.OTHER_SERVER;
		}

		// Dungeon / Boss-Arena Marker (höchste Spezifität — niemals bei allgemeinen Server-Events wie „Festmahl der Zitadelle“)
		if (!DungeonContextEvaluator.isNonDungeonServerEvent(text)
			&& containsAny(text, "katakomben", "dungeon-run", "dungeon etage", "boss-arena", "bossarena", "boss arena", "run timer")) {
			return ServerMode.VEYLOR_DUNGEON;
		}

		// SkyBlock Marker (Scoreboard / Tab / Insel / Mines / Basar / Kontostand)
		if (containsAny(text,
			"skyblock", "sky block", "insel", "island", "insel-level", "is-level", "is level",
			"insellimit", "minion", "cobble", "sky-welt", "deine insel", "skywelt", "basar", "bazaar",
			"mines", "mine:")) {
			return ServerMode.VEYLOR_SKYBLOCK;
		}

		// Survival / Rewind Marker
		if (containsAny(text, "survival", "rewind", "claim", "grundstück", "farmwelt", "citybuild")) {
			return ServerMode.VEYLOR_SURVIVAL;
		}

		// Lobby / Hub Marker
		if (containsAny(text, "lobby", "hub", "spawn-lobby", "wähle einen server")) {
			return ServerMode.VEYLOR_LOBBY;
		}

		// Wenn Veylor-Host verbunden ist und das Scoreboard RP-Logo + Geld/Coins/Bank/Welt zeigt (ohne Lobby/Survival-Marker)
		if (hasScoreboardLines && containsAny(text, "coins", "geld", "kontostand", "guthaben", "bank", "münzen", "taler")) {
			return ServerMode.VEYLOR_SKYBLOCK;
		}

		return ServerMode.VEYLOR_LOBBY;
	}

	private static void appendClean(StringBuilder sb, String value) {
		if (value != null && !value.isBlank()) {
			sb.append(' ').append(GermanNumberParser.normalizeStyledUnicode(value));
		}
	}

	private static boolean containsAny(String text, String... needles) {
		for (String needle : needles) {
			if (text.contains(needle)) {
				return true;
			}
		}
		return false;
	}
}
