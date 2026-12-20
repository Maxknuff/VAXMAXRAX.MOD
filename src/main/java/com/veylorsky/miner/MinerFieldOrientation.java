package com.veylorsky.miner;

import java.util.Locale;

/**
 * Himmelsrichtungen und Richtungswechsel für das quadratische Miner-Feld (Minecraft XZ-Ebene:
 * Osten = +X, Westen = -X, Süden = +Z, Norden = -Z).
 *
 * Von oben (+Y nach unten) betrachtet entspricht eine exakte 90°-Linksdrehung gegen den Uhrzeigersinn:
 * {@code SOUTH (+Z) -> EAST (+X) -> NORTH (-Z) -> WEST (-X) -> SOUTH (+Z)}.
 */
public enum MinerFieldOrientation {
	NORTH("Norden (-Z)", 0, -1, 1, 0, 180.0f),
	EAST("Osten (+X)", 1, 0, 0, 1, -90.0f),
	SOUTH("Süden (+Z)", 0, 1, -1, 0, 0.0f),
	WEST("Westen (-X)", -1, 0, 0, -1, 90.0f);

	public final String displayName;
	public final int forwardX;
	public final int forwardZ;
	public final int rightX;
	public final int rightZ;
	public final float minecraftYaw;

	MinerFieldOrientation(String displayName, int forwardX, int forwardZ, int rightX, int rightZ, float minecraftYaw) {
		this.displayName = displayName;
		this.forwardX = forwardX;
		this.forwardZ = forwardZ;
		this.rightX = rightX;
		this.rightZ = rightZ;
		this.minecraftYaw = minecraftYaw;
	}

	/**
	 * Gibt die exakt um 90° nach links gedrehte Himmelsrichtung zurück.
	 */
	public MinerFieldOrientation turnLeft90() {
		return switch (this) {
			case SOUTH -> EAST;
			case EAST -> NORTH;
			case NORTH -> WEST;
			case WEST -> SOUTH;
		};
	}

	/**
	 * Prüft per 2D-Kreuzprodukt in der Minecraft-XZ-Ebene, ob der Wechsel von {@code from}
	 * zu {@code to} exakt eine 90°-Linksdrehung ist ({@code from.x * to.z - from.z * to.x == -1}).
	 */
	public static boolean isExactLeftTurn90(MinerFieldOrientation from, MinerFieldOrientation to) {
		if (from == null || to == null) {
			return false;
		}
		int dot = from.forwardX * to.forwardX + from.forwardZ * to.forwardZ;
		int cross = from.forwardX * to.forwardZ - from.forwardZ * to.forwardX;
		return dot == 0 && cross == -1;
	}

	/**
	 * Wandelt einen lokalen Block-Offset {@code (localCol, localRow)} ab der Startecke in Welt-X um.
	 */
	public int toWorldX(int originX, int localCol, int localRow) {
		return originX + localCol * rightX + localRow * forwardX;
	}

	/**
	 * Wandelt einen lokalen Block-Offset {@code (localCol, localRow)} ab der Startecke in Welt-Z um.
	 */
	public int toWorldZ(int originZ, int localCol, int localRow) {
		return originZ + localCol * rightZ + localRow * forwardZ;
	}

	public static MinerFieldOrientation fromNameOrDefault(String name) {
		if (name == null || name.isBlank()) {
			return SOUTH;
		}
		String upper = name.trim().toUpperCase(Locale.ROOT);
		for (MinerFieldOrientation o : values()) {
			if (o.name().equals(upper)) {
				return o;
			}
		}
		return SOUTH;
	}

	/**
	 * Ermittelt die nächste Himmelsrichtung anhand der Minecraft-Blickrichtung ({@code yRot}).
	 * Minecraft: 0° = Süd (+Z), 90° = West (-X), 180°/-180° = Nord (-Z), -90°/270° = Ost (+X).
	 */
	public static MinerFieldOrientation fromYaw(float yRot) {
		float norm = ((yRot % 360.0f) + 360.0f) % 360.0f;
		if (norm >= 315.0f || norm < 45.0f) {
			return SOUTH;
		}
		if (norm < 135.0f) {
			return WEST;
		}
		if (norm < 225.0f) {
			return NORTH;
		}
		return EAST;
	}
}
