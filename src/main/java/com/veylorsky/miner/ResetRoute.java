package com.veylorsky.miner;

import java.util.Arrays;

/**
 * Short, non-mining walk from the mine entrance back to the previous mine after a server reset.
 * Übernommen aus GrubenMiner 1.3.1 (für Minecraft 26.3).
 */
public final class ResetRoute {
	public interface Terrain {
		double height(int x, int z, int surface);
	}

	public enum Mode { WAIT, WALK, RESUME, STOP }

	public record Step(Mode mode, int x, int z, Pit pit) {
	}

	private static final Step WAIT = new Step(Mode.WAIT, 0, 0, null);
	private static final Step STOP = new Step(Mode.STOP, 0, 0, null);
	private static final String NOTICE = "ᴍɪɴᴇ ❘ Du wurdest zum Eingang gebracht, damit die Mine sicher aufgefüllt werden kann.";
	private static final int R = 18;
	private static final int WIDTH = 2 * R + 1;
	private static final int MID = R * WIDTH + R;
	private static final int[] OFFSETS = {1, -1, WIDTH, -WIDTH};
	private final int[] queue = new int[WIDTH * WIDTH];
	private final int[] first = new int[WIDTH * WIDTH];
	private final double[] heights = new double[WIDTH * WIDTH];
	private final Pit old;
	private final int depth;
	private final Terrain terrain;
	private int checks;
	private int surface = Integer.MIN_VALUE;
	private boolean confirmed;

	public ResetRoute(Pit old, int depth, Terrain terrain) {
		this.old = old;
		this.depth = depth;
		this.terrain = terrain;
	}

	public boolean confirmed() {
		return confirmed;
	}

	public static boolean matches(String text) {
		return text != null && text.endsWith("aufgefüllt werden kann.") && NOTICE.equals(text.strip());
	}

	private boolean nearby(int x, int z) {
		return x >= old.left - 16 && x <= old.right + 16 && z >= old.near - 16 && z <= old.far + 16;
	}

	private double height(int x, int z) {
		if (!nearby(x, z)) {
			return Double.NaN;
		}
		if (old.inside(x, z)) {
			return old.walkable(x, surface, z) ? surface : Double.NaN;
		}
		return terrain.height(x, z, surface);
	}

	public boolean safeStep(int x, double y, int z) {
		double dy = height(x, z) - y;
		return dy >= -1.05 && dy <= .60;
	}

	public Step next(int x, double y, int z) {
		if (!nearby(x, z)) {
			return STOP;
		}
		// Allow the server to send the teleport, then require two matching surface samples.
		if (++checks <= 20 || (checks % 5 != 0 && surface == Integer.MIN_VALUE)) {
			return WAIT;
		}
		int found = Integer.MIN_VALUE;
		for (int h = (int) Math.floor(y) + 1; h >= (int) Math.floor(y) - 4; h--) {
			if (old.filledAt(h)) {
				found = h;
				break;
			}
			// Do not mistake a lower, partly excavated layer for the refilled surface.
			if (old.entranceLip(h - 1)) {
				break;
			}
		}
		if (found != surface) {
			surface = found;
			return WAIT;
		}
		if (found == Integer.MIN_VALUE) {
			return WAIT;
		}
		confirmed = true;
		double here = height(x, z);
		if (!Double.isFinite(here) || Math.abs(here - y) > .6) {
			return WAIT;
		}
		if (goal(x, z)) {
			return new Step(Mode.RESUME, x, z, old.restart(surface, depth));
		}

		// Find an entire walkable route first. Stop at a missing floor, obstacle or drop.
		Arrays.fill(first, -1);
		int tail = 1;
		first[MID] = MID;
		queue[0] = MID;
		heights[MID] = y;
		for (int head = 0; head < tail; head++) {
			int current = queue[head];
			int cx = current % WIDTH - R;
			int cz = current / WIDTH - R;
			if (Math.abs(cx) == R || Math.abs(cz) == R) {
				continue;
			}
			for (int offset : OFFSETS) {
				int id = current + offset;
				if (first[id] != -1) {
					continue;
				}
				int u = x + id % WIDTH - R;
				int w = z + id / WIDTH - R;
				double h = height(u, w);
				if (!Double.isFinite(h)) {
					first[id] = -2;
					continue;
				}
				double dy = h - heights[current];
				if (dy < -1.05 || dy > .60) {
					continue;
				}
				heights[id] = h;
				first[id] = current == MID ? id : first[current];
				if (goal(u, w)) {
					int start = first[id];
					return new Step(Mode.WALK, x + start % WIDTH - R, z + start / WIDTH - R, null);
				}
				queue[tail++] = id;
			}
		}
		surface = Integer.MIN_VALUE;
		return WAIT;
	}

	private boolean goal(int x, int z) {
		return x > old.left && x < old.right && z > old.near && z < old.far;
	}
}
