package com.veylorsky.core;

/**
 * Erkennter Spielmodus / Subserver auf dem Veylor.NET-Netzwerk.
 */
public enum ServerMode {
	OFFLINE("Nicht verbunden", false, false),
	OTHER_SERVER("Anderer Server", false, false),
	VEYLOR_LOBBY("Veylor Lobby", true, false),
	VEYLOR_SURVIVAL("Veylor Survival", true, false),
	VEYLOR_SKYBLOCK("Veylor SkyBlock", true, true),
	VEYLOR_DUNGEON("Veylor Dungeon / Boss-Arena", true, true);

	private final String displayName;
	private final boolean onVeylor;
	private final boolean skyblockContext;

	ServerMode(String displayName, boolean onVeylor, boolean skyblockContext) {
		this.displayName = displayName;
		this.onVeylor = onVeylor;
		this.skyblockContext = skyblockContext;
	}

	public String getDisplayName() {
		return displayName;
	}

	public boolean isOnVeylor() {
		return onVeylor;
	}

	public boolean isSkyblockContext() {
		return skyblockContext;
	}
}
