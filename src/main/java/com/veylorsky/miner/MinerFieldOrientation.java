package com.veylorsky.miner;

import java.util.Locale;

/**
 * Ausrichtung des quadratischen Miner-Feldes ausgehend von der Startposition (Ecke col=0, row=0).
 * {@code forward} zeigt entlang steigender {@code row}-Werte, {@code right} entlang steigender {@code col}-Werte.
 */
public enum MinerFieldOrientation {
	NORTH("Norden (-Z)", 0, -1, 1, 0),
	EAST("Osten (+X)", 1, 0, 0, 1),
	SOUTH("Süden (+Z)", 0, 1, -1, 0),
	WEST("Westen (-X)", -1, 0, 0, -1);

	public final String displayName;
	public final int forwardX;
	public final int forwardZ;
	public final int rightX;
	public final int rightZ;

	MinerFieldOrientation(String displayName, int forwardX, int forwardZ, int rightX, int rightZ) {
		this.displayName = displayName;
		this.forwardX = forwardX;
		this.forwardZ = forwardZ;
		this.rightX = rightX;
		this.rightZ = rightZ;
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
			return EAST;
		}
		String upper = name.trim().toUpperCase(Locale.ROOT);
		for (MinerFieldOrientation o : values()) {
			if (o.name().equals(upper)) {
				return o;
			}
		}
		return EAST;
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
