package com.veylorsky.miner;

/**
 * Laufzeit-Status des integrierten GrubenMiner-1.3.1-Systems.
 */
public enum MinerStatus {
	IDLE("Bereit"),
	ACTIVE("Aktiv"),
	PAUSED("Pausiert"),
	WAITING_RESET("Warte auf Reset"),
	RETURNING("Rückweg"),
	CLEARED("Grube leer"),
	STOPPED("Gestoppt");

	public final String displayName;

	MinerStatus(String displayName) {
		this.displayName = displayName;
	}
}
