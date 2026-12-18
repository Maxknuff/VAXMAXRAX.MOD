package com.veylorsky.skyblock;

/**
 * Zentrale Steuerung für manuelle und automatische Tracking-Sessions (XP, Coins, Farming).
 * - Startet explizit über „Start Session“ (setzt Zähler zurück und misst sekundengenau).
 * - Beendet sich manuell oder automatisch nach 5 Minuten ohne neue XP-Aktivität.
 */
public final class SessionManager {
	public static final long XP_INACTIVITY_TIMEOUT_MS = 300_000L; // 5 Minuten Inaktivität

	private static final SessionManager INSTANCE = new SessionManager();

	private boolean active = false;
	private boolean endedByInactivity = false;
	private long sessionStartMs = 0L;
	private long sessionEndMs = 0L;
	private long lastXpActivityMs = 0L;

	public static SessionManager getInstance() {
		return INSTANCE;
	}

	public synchronized void startSession() {
		startSession(System.currentTimeMillis());
	}

	public synchronized void startSession(long nowMs) {
		this.active = true;
		this.endedByInactivity = false;
		this.sessionStartMs = nowMs;
		this.sessionEndMs = 0L;
		this.lastXpActivityMs = nowMs;
	}

	public synchronized void endSession(boolean dueToInactivity) {
		endSession(dueToInactivity, System.currentTimeMillis());
	}

	public synchronized void endSession(boolean dueToInactivity, long nowMs) {
		if (!active) {
			return;
		}
		this.active = false;
		this.endedByInactivity = dueToInactivity;
		this.sessionEndMs = dueToInactivity && lastXpActivityMs > 0 ? lastXpActivityMs : nowMs;
	}

	public synchronized void recordXpActivity(long nowMs) {
		if (active) {
			this.lastXpActivityMs = nowMs;
		}
	}

	public synchronized boolean checkInactivityTimeout(long nowMs) {
		if (active && lastXpActivityMs > 0 && (nowMs - lastXpActivityMs) >= XP_INACTIVITY_TIMEOUT_MS) {
			endSession(true, nowMs);
			return true;
		}
		return false;
	}

	public synchronized boolean isActive() {
		return active;
	}

	public synchronized boolean wasEndedByInactivity() {
		return endedByInactivity;
	}

	public synchronized boolean hasStartedBefore() {
		return sessionStartMs > 0;
	}

	/**
	 * Liefert die tatsächlich vergangenen Sekunden der aktuellen bzw. zuletzt abgeschlossenen Session.
	 */
	public synchronized double getElapsedSeconds(long nowMs) {
		if (sessionStartMs <= 0) {
			return 0.0;
		}
		long end = active ? nowMs : Math.max(sessionStartMs, sessionEndMs);
		return Math.max(0.0, (end - sessionStartMs) / 1000.0);
	}

	public synchronized long getElapsedMs(long nowMs) {
		if (sessionStartMs <= 0) {
			return 0L;
		}
		long end = active ? nowMs : Math.max(sessionStartMs, sessionEndMs);
		return Math.max(0L, end - sessionStartMs);
	}

	public synchronized long getRemainingInactivityMs(long nowMs) {
		if (!active || lastXpActivityMs <= 0) {
			return 0L;
		}
		return Math.max(0L, XP_INACTIVITY_TIMEOUT_MS - (nowMs - lastXpActivityMs));
	}

	public synchronized void resetAll() {
		this.active = false;
		this.endedByInactivity = false;
		this.sessionStartMs = 0L;
		this.sessionEndMs = 0L;
		this.lastXpActivityMs = 0L;
	}
}
