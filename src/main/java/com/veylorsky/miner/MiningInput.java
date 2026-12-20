package com.veylorsky.miner;

/**
 * State for this client only. Never sends operating-system input.
 * Übernommen aus GrubenMiner 1.3.1 (für Minecraft 26.3).
 */
public final class MiningInput {
	public static final MiningInput CLIENT = new MiningInput();
	private boolean running;
	private boolean free;
	public boolean forward;
	public boolean attack;

	public void start() {
		running = true;
	}

	public void stop() {
		running = free = false;
		clear();
	}

	public void clear() {
		forward = attack = false;
	}

	public void strike(Pit pit, Pit.Action a, double px, int y, double pz) {
		attack = true;
		forward = pit.canAdvance(a, px, y, pz);
	}

	public void toggleCursor() {
		if (running) {
			free = !free;
		}
	}

	public boolean isRunning() {
		return running;
	}

	public boolean detached() {
		return running && free;
	}

	public boolean pauseOnFocusLoss(boolean setting) {
		return setting && !running;
	}

	public boolean allowAttack(boolean grabbed) {
		return grabbed || (running && attack);
	}

	public boolean canPlay(boolean menu, boolean paused, boolean focused, boolean grabbed) {
		return !menu && !paused && (running || (focused && grabbed));
	}
}
