package com.veylorsky.miner;

/**
 * Automatische Erkennung und 3×3-Bahnenplanung für rechteckige Bedrock-Gruben (3×3 bis 96×96).
 * Übernommen aus GrubenMiner 1.3.1 (für Minecraft 26.3).
 */
public final class Pit {
	public enum Tile { AIR, WALL, ORE, ROCK, OTHER, ENTRY }

	public interface World {
		Tile get(int x, int y, int z);
	}

	public enum Mode { MINE, WALK, DONE, BLOCKED }

	public enum Face {
		UP(0, 1, 0), DOWN(0, -1, 0), EAST(1, 0, 0), WEST(-1, 0, 0), SOUTH(0, 0, 1), NORTH(0, 0, -1);
		public final int dx;
		public final int dy;
		public final int dz;

		Face(int x, int y, int z) {
			dx = x;
			dy = y;
			dz = z;
		}
	}

	public record Action(Mode mode, int x, int y, int z, Face face) {
	}

	private static final Face[] SIDES = {Face.WEST, Face.EAST, Face.NORTH, Face.SOUTH};
	private static final Face[] FACES = Face.values();
	private static final Action BLOCKED = new Action(Mode.BLOCKED, 0, 0, 0, null);
	private static final Action DONE = new Action(Mode.DONE, 0, 0, 0, null);
	private final World world;
	public final int left;
	public final int right;
	public final int near;
	public final int far;
	public final int bottom;
	public final int top;
	private final int width;
	private final int[] queue;
	private final int[] first;
	private int work;

	private Pit(World w, int l, int r, int n, int f, int low, int high, int level) {
		world = w;
		left = l;
		right = r;
		near = n;
		far = f;
		top = high;
		work = level;
		bottom = limitToFloor(low, level);
		width = r - l + 1;
		queue = new int[width * (f - n + 1)];
		first = new int[queue.length];
	}

	// Manual depths cannot take the planner through a continuous bedrock floor.
	private int limitToFloor(int low, int level) {
		outer:
		for (int h = level - 1; h >= low; h--) {
			for (int i = left; i <= right; i++) {
				for (int k = near; k <= far; k++) {
					if (world.get(i, h, k) != Tile.WALL) {
						continue outer;
					}
				}
			}
			return h + 1;
		}
		return low;
	}

	private static boolean boundary(World world, int x, int y, int z) {
		Tile b = world.get(x, y, z);
		return b == Tile.WALL || (b == Tile.ENTRY && world.get(x, y - 1, z) == Tile.WALL);
	}

	private static int edge(World w, int x, int y, int z, Face face) {
		for (int i = 1; i <= 96; i++) {
			if (boundary(w, x + i * face.dx, y, z + i * face.dz)) {
				return i;
			}
		}
		return -1;
	}

	public static Pit detect(World w, int x, int y, int z, int depth) {
		if (depth < 0 || depth > 128) {
			return null;
		}
		for (int row = y; row >= y - 1; row--) {
			int lEdge = edge(w, x, row, z, Face.WEST);
			int rEdge = edge(w, x, row, z, Face.EAST);
			int nEdge = edge(w, x, row, z, Face.NORTH);
			int fEdge = edge(w, x, row, z, Face.SOUTH);
			if (lEdge < 0 || rEdge < 0 || nEdge < 0 || fEdge < 0) {
				continue;
			}
			int l = x - lEdge + 1;
			int r = x + rEdge - 1;
			int n = z - nEdge + 1;
			int f = z + fEdge - 1;
			if (l > x || r < x || n > z || f < z || r - l < 2 || f - n < 2 || r - l >= 96 || f - n >= 96) {
				continue;
			}
			int base = y - depth;
			if (depth == 0) {
				while (y - base <= 128 && w.get(x, base - 1, z) != Tile.WALL) {
					base--;
				}
				if (y - base > 128) {
					continue;
				}
			}
			Pit pit = new Pit(w, l, r, n, f, base, y + 5, y);
			if (!pit.ring(row)) {
				continue;
			}
			boolean ok = true;
			for (int i = l; i <= r && ok; i++) {
				for (int k = n; k <= f; k++) {
					if ((depth == 0 && w.get(i, base - 1, k) != Tile.WALL) || material(w.get(i, y + 6, k))) {
						ok = false;
						break;
					}
				}
			}
			if (ok) {
				return pit;
			}
		}
		return null;
	}

	// Sample the remembered footprint, including its rim, before entering after a reset.
	boolean filledAt(int surface) {
		if (surface <= bottom || surface > bottom + 128 || !ring(surface - 1)) {
			return false;
		}
		int filled = 0;
		for (int i = 0; i < 5; i++) {
			for (int k = 0; k < 5; k++) {
				int x = left + (right - left) * i / 4;
				int z = near + (far - near) * k / 4;
				if (walkable(x, surface, z) && material(world.get(x, surface - 1, z))) {
					filled++;
				}
			}
		}
		return filled >= 22;
	}

	Pit restart(int surface, int depth) {
		int base = depth == 0 ? bottom : surface - depth;
		return new Pit(world, left, right, near, far, base, surface + 5, surface);
	}

	// The four capped entrance blocks are a walkable lip over the intact wall.
	// They never become mining targets and a gap in the wall still fails detection.
	boolean ring(int y) {
		int caps = 0;
		for (int i = left; i <= right; i++) {
			if (!boundary(world, i, y, near - 1) || !boundary(world, i, y, far + 1)) {
				return false;
			}
			if (world.get(i, y, near - 1) == Tile.ENTRY) {
				caps++;
			}
			if (world.get(i, y, far + 1) == Tile.ENTRY) {
				caps++;
			}
		}
		for (int k = near; k <= far; k++) {
			if (!boundary(world, left - 1, y, k) || !boundary(world, right + 1, y, k)) {
				return false;
			}
			if (world.get(left - 1, y, k) == Tile.ENTRY) {
				caps++;
			}
			if (world.get(right + 1, y, k) == Tile.ENTRY) {
				caps++;
			}
		}
		return caps <= 4;
	}

	boolean entranceLip(int y) {
		for (int i = left; i <= right; i++) {
			if (world.get(i, y, near - 1) == Tile.ENTRY || world.get(i, y, far + 1) == Tile.ENTRY) {
				return ring(y);
			}
		}
		for (int k = near; k <= far; k++) {
			if (world.get(left - 1, y, k) == Tile.ENTRY || world.get(right + 1, y, k) == Tile.ENTRY) {
				return ring(y);
			}
		}
		return false;
	}

	public boolean inside(int x, int z) {
		return x >= left && x <= right && z >= near && z <= far;
	}

	private static boolean material(Tile b) {
		return b == Tile.ORE || b == Tile.ROCK;
	}

	private boolean ground(int x, int y, int z) {
		Tile b = world.get(x, y, z);
		return material(b) || b == Tile.WALL;
	}

	public boolean walkable(int x, int y, int z) {
		return inside(x, z) && y >= bottom && ground(x, y - 1, z)
			&& world.get(x, y, z) == Tile.AIR && world.get(x, y + 1, z) == Tile.AIR;
	}

	// Score the plane perpendicular to the actual hit face. Never include a foreign block.
	public int footprint(int x, int y, int z, Face face) {
		if (!inside(x, z) || y < bottom || y > top || !material(world.get(x, y, z))) {
			return -1;
		}
		int score = 0;
		for (int i = -1; i <= 1; i++) {
			for (int j = -1; j <= 1; j++) {
				int u = x + (face.dx == 0 ? i : 0);
				int v = y + (face.dy == 0 ? j : 0);
				int w = z + (face.dx != 0 ? i : face.dy != 0 ? j : 0);
				Tile tile = world.get(u, v, w);
				if (tile == Tile.AIR || tile == Tile.WALL) {
					continue;
				}
				if (!inside(u, w) || v < bottom || v > top || !material(tile)) {
					return -1;
				}
				score += tile == Tile.ORE ? 11 : 10;
			}
		}
		return score;
	}

	// Only propose exposed faces. The client also checks the game's exact crosshair hit.
	private boolean clearRay(double px, double py, double pz, double dx, double dy, double dz, double distance) {
		int count = (int) Math.ceil(distance * 16);
		for (int i = 1; i < count; i++) {
			double t = (double) i / count;
			if (world.get((int) Math.floor(px + t * dx), (int) Math.floor(py + t * dy),
				(int) Math.floor(pz + t * dz)) != Tile.AIR) {
				return false;
			}
		}
		return true;
	}

	// Work in local coordinates: s runs along a lane, t runs across the lanes.
	private final class Sweep {
		final boolean alongX = width >= far - near + 1;
		final int length = alongX ? width : far - near + 1;
		final int breadth = alongX ? far - near + 1 : width;
		final int x0;
		final int z0;
		final int sx;
		final int sz;
		int lane;
		int direction = 1;
		boolean turning;
		boolean started;

		Sweep(int x, int z) {
			sx = x - left <= right - x ? 1 : -1;
			sz = z - near <= far - z ? 1 : -1;
			x0 = sx > 0 ? left : right;
			z0 = sz > 0 ? near : far;
		}

		int x(int s, int t) {
			return x0 + sx * (alongX ? s : t);
		}

		int z(int s, int t) {
			return z0 + sz * (alongX ? t : s);
		}

		int s(int x, int z) {
			return alongX ? (x - x0) * sx : (z - z0) * sz;
		}

		int t(int x, int z) {
			return alongX ? (z - z0) * sz : (x - x0) * sx;
		}

		int center() {
			return Math.min(lane * 3 + 1, breadth - 1);
		}

		int end() {
			return direction > 0 ? length - 2 : 1;
		}

		Face front(boolean shift) {
			int dx = alongX ? (shift ? 0 : -direction * sx) : (shift ? -sx : 0);
			int dz = alongX ? (shift ? -sz : 0) : (shift ? 0 : -direction * sz);
			return dx > 0 ? Face.EAST : dx < 0 ? Face.WEST : dz > 0 ? Face.SOUTH : Face.NORTH;
		}

		boolean occupied(int s, int t, int y) {
			for (int h = y; h <= Math.min(top, y + 5); h++) {
				if (material(world.get(x(s, t), h, z(s, t)))) {
					return true;
				}
			}
			return false;
		}

		int firstSlice(int y) {
			for (int s = direction > 0 ? 0 : length - 1; s >= 0 && s < length; s += direction) {
				for (int t = lane * 3; t < Math.min(breadth, lane * 3 + 3); t++) {
					if (occupied(s, t, y)) {
						return s;
					}
				}
			}
			return -1;
		}

		// Restrict every candidate to the current cross-section. No side trips to richer ore.
		Action hit(double px, int y, double pz, double eyes, double reach, int slice, boolean shift) {
			double best = -Double.MAX_VALUE;
			double py = y + eyes;
			Action choice = null;
			int center = shift ? end() : center();
			Face wanted = front(shift);
			for (int offset = -1; offset <= 1; offset++) {
				int s = shift ? center + offset : slice;
				int t = shift ? slice : center + offset;
				if (t < 0 || t >= breadth || (!shift && t < lane * 3)) {
					continue;
				}
				int x = x(s, t);
				int z = z(s, t);
				for (int h = y; h <= Math.min(top, y + 5); h++) {
					if (!material(world.get(x, h, z))) {
						continue;
					}
					for (Face face : FACES) {
						if (face.dy == 0 && h == y && y > bottom) {
							continue;
						}
						if (world.get(x + face.dx, h + face.dy, z + face.dz) != Tile.AIR) {
							continue;
						}
						double dx = x + .5 + .5 * face.dx - px;
						double dy = h + .5 + .5 * face.dy - py;
						double dz = z + .5 + .5 * face.dz - pz;
						if (dx * face.dx + dy * face.dy + dz * face.dz >= -.001) {
							continue;
						}
						double dist2 = dx * dx + dy * dy + dz * dz;
						if (dist2 > reach * reach) {
							continue;
						}
						int blocks = footprint(x, h, z, face);
						if (blocks < 0) {
							continue;
						}
						double score = blocks - dist2 * .15 + (face == wanted ? 140 : 0)
							+ (offset == 0 ? 50 : 0) + (h == y + 1 ? 70 : 0);
						if (score <= best || !clearRay(px, py, pz, dx, dy, dz, Math.sqrt(dist2))) {
							continue;
						}
						best = score;
						choice = new Action(Mode.MINE, x, h, z, face);
					}
				}
			}
			return choice;
		}

		Action plan(double px, int y, double pz, double eyes, double reach) {
			int cx = (int) Math.floor(px);
			int cz = (int) Math.floor(pz);
			int here = s(cx, cz);
			int across = t(cx, cz);
			while (lane * 3 < breadth) {
				if (turning) {
					int target = Math.min(breadth - 1, lane * 3 + 4);
					if (here != end()) {
						Action walk = toward(cx, y, cz, x(end(), center()), z(end(), center()));
						return walk != null ? walk : BLOCKED;
					}
					// Cut a three-wide connector against the far wall before reversing.
					for (int t = lane * 3 + 3; t <= Math.min(breadth - 1, lane * 3 + 5); t++) {
						if (!occupied(end() - 1, t, y) && !occupied(end(), t, y) && !occupied(end() + 1, t, y)) {
							continue;
						}
						Action cut = hit(px, y, pz, eyes, reach, t, true);
						if (cut != null) {
							return cut;
						}
						Action walk = toward(cx, y, cz, x(end(), t - 1), z(end(), t - 1));
						return walk != null ? walk : BLOCKED;
					}
					if (across != target) {
						Action walk = toward(cx, y, cz, x(end(), target), z(end(), target));
						return walk != null ? walk : BLOCKED;
					}
					direction = -direction;
					lane++;
					turning = false;
					continue;
				}
				int slice = firstSlice(y);
				if (slice < 0) {
					if (!started) {
						lane++;
						continue;
					}
					if ((lane + 1) * 3 >= breadth || !hasLaterLane(y)) {
						return null;
					}
					turning = true;
					continue;
				}
				started = true;
				int approach = Math.clamp(slice - 2 * direction, 0, length - 1);
				boolean inFront = (slice - here) * direction > 0;
				if (across == center() && inFront) {
					Action hit = hit(px, y, pz, eyes, reach, slice, false);
					if (hit != null) {
						return hit;
					}
				}
				Action walk = toward(cx, y, cz, x(approach, center()), z(approach, center()));
				if (walk != null) {
					return walk;
				}
				Action hit = hit(px, y, pz, eyes, reach, slice, false);
				return hit != null ? hit : BLOCKED;
			}
			return null;
		}

		boolean hasLaterLane(int y) {
			for (int t = lane * 3 + 3; t < breadth; t++) {
				for (int s = 0; s < length; s++) {
					if (occupied(s, t, y)) {
						return true;
					}
				}
			}
			return false;
		}
	}

	private Sweep sweep;

	// Forward input follows the crosshair. Only a straight, supported lane is safe.
	public boolean canAdvance(Action a, double px, int y, double pz) {
		if (sweep == null || sweep.turning || a.mode() != Mode.MINE || a.y() != y + 1
			|| a.face() != sweep.front(false) || sweep.t(a.x(), a.z()) != sweep.center()) {
			return false;
		}
		int x = (int) Math.floor(px);
		int z = (int) Math.floor(pz);
		if (sweep.t(x, z) != sweep.center()) {
			return false;
		}
		int dx = -a.face().dx;
		int dz = -a.face().dz;
		double rx = a.x() + .5 - px;
		double rz = a.z() + .5 - pz;
		double gap = rx * dx + rz * dz - .5;
		if (gap < 1.10 || Math.abs(rx * dz - rz * dx) > .32) {
			return false;
		}
		return walkable(x + dx, y, z + dz);
	}

	public String progress() {
		if (sweep == null) {
			return "Abstieg";
		}
		int count = (sweep.breadth + 2) / 3;
		return "Bahn " + Math.min(count, sweep.lane + 1) + "/" + count + (sweep.turning ? " · Wende" : "");
	}

	public int getWorkY() {
		return work;
	}

	public int getWidthX() {
		return right - left + 1;
	}

	public int getLengthZ() {
		return far - near + 1;
	}

	public boolean walkableAfterDrop(int x, int y, int z) {
		return y >= bottom && ground(x, y - 1, z);
	}

	private boolean canSink(int x, int y, int z) {
		return walkableAfterDrop(x, y - 1, z) && footprint(x, y - 1, z, Face.UP) > 0;
	}

	// Flood-fill only the accessible floor. Remember the first step, never cut corners.
	private Action toward(int x, int y, int z, int gx, int gz) {
		if (x == gx && z == gz) {
			return null;
		}
		int dx = Integer.signum(gx - x);
		int dz = Integer.signum(gz - z);
		if ((dx == 0 || dz == 0) && walkable(x + dx, y, z + dz)) {
			return new Action(Mode.WALK, x + dx, y, z + dz, null);
		}
		return route(x, y, z, false, gx, gz);
	}

	private Action route(int x, int y, int z, boolean sink, int gx, int gz) {
		int closest = -1;
		int distance = Math.abs(gx - x) + Math.abs(gz - z);
		java.util.Arrays.fill(first, -1);
		int start = (z - near) * width + x - left;
		int end = 1;
		first[start] = start;
		queue[0] = start;
		for (int pos = 0; pos < end; pos++) {
			int id = queue[pos];
			int u = left + id % width;
			int w = near + id / width;
			if (id != start) {
				int d = Math.abs(gx - u) + Math.abs(gz - w);
				if (sink ? canSink(u, y, w) : d < distance) {
					closest = first[id];
					distance = d;
					if (sink || d == 0) {
						break;
					}
				}
			}
			for (Face side : SIDES) {
				int a = u + side.dx;
				int b = w + side.dz;
				if (!inside(a, b)) {
					continue;
				}
				int next = (b - near) * width + a - left;
				if (first[next] >= 0 || !walkable(a, y, b)) {
					continue;
				}
				first[next] = id == start ? next : first[id];
				queue[end++] = next;
			}
		}
		return closest < 0 ? null : new Action(Mode.WALK, left + closest % width, y, near + closest / width, null);
	}

	private boolean remaining(int lo, int hi) {
		for (int h = lo; h <= hi; h++) {
			for (int i = left; i <= right; i++) {
				for (int k = near; k <= far; k++) {
					if (material(world.get(i, h, k))) {
						return true;
					}
				}
			}
		}
		return false;
	}

	public Action next(double px, int y, double pz, double eyes, double reach) {
		int x = (int) Math.floor(px);
		int z = (int) Math.floor(pz);
		if (!walkable(x, y, z) || y > top || !ring(y - 1)) {
			return BLOCKED;
		}
		if (y <= work) {
			if (sweep == null || y != work) {
				sweep = new Sweep(x, z);
			}
			work = y;
			Action action = sweep.plan(px, y, pz, eyes, reach);
			if (action != null) {
				return action;
			}
			if (remaining(y, top)) {
				return BLOCKED;
			}
			if (y == bottom || !remaining(bottom, y - 1)) {
				return DONE;
			}
			// Prepare the next band at a corner so its first pass starts at the wall.
			int gx = x - left <= right - x ? left + 1 : right - 1;
			int gz = z - near <= far - z ? near + 1 : far - 1;
			if (canSink(gx, y, gz) && walkable(gx, y, gz)) {
				Action travel = toward(x, y, z, gx, gz);
				if (travel != null) {
					return travel;
				}
			}
			sweep = null;
			work = Math.max(bottom, y - 3);
		}
		// Open a 3x3 shaft one layer at a time, always with solid ground immediately below.
		if (canSink(x, y, z)) {
			return new Action(Mode.MINE, x, y - 1, z, Face.UP);
		}
		Action step = route(x, y, z, true, x, z);
		return step != null ? step : BLOCKED;
	}
}
