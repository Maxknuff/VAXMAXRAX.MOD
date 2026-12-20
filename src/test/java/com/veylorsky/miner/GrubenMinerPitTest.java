package com.veylorsky.miner;

import org.junit.jupiter.api.Test;

import static com.veylorsky.miner.Pit.Action;
import static com.veylorsky.miner.Pit.Face;
import static com.veylorsky.miner.Pit.Mode.BLOCKED;
import static com.veylorsky.miner.Pit.Mode.DONE;
import static com.veylorsky.miner.Pit.Mode.MINE;
import static com.veylorsky.miner.Pit.Mode.WALK;
import static com.veylorsky.miner.Pit.Tile;
import static com.veylorsky.miner.Pit.Tile.AIR;
import static com.veylorsky.miner.Pit.Tile.ENTRY;
import static com.veylorsky.miner.Pit.Tile.ORE;
import static com.veylorsky.miner.Pit.Tile.OTHER;
import static com.veylorsky.miner.Pit.Tile.ROCK;
import static com.veylorsky.miner.Pit.Tile.WALL;
import static com.veylorsky.miner.Pit.World;
import static org.junit.jupiter.api.Assertions.*;

/**
 * JUnit-5-Portierung aller 15 Simulations-Szenarien aus GrubenMiner 1.3.1 (PitTest).
 */
class GrubenMinerPitTest {
	private static final class SimPit implements World {
		static final int W = 18;
		static final int D = 15;
		static final int H = 9;
		final Tile[][][] cells = new Tile[W][H + 1][D];
		boolean gap;
		boolean floor = true;
		int x = 2;
		int y = 6;
		int z = 2;
		int moves;
		int hits;
		int full;

		SimPit() {
			for (int i = 0; i < W; i++) {
				for (int j = 1; j <= H; j++) {
					for (int k = 0; k < D; k++) {
						cells[i][j][k] = j <= 5 || (j <= 8 && i >= 6 && i <= 15 && k >= 3 && k <= 12)
							? ((i + j + k) % 3 == 0 ? ORE : ROCK) : AIR;
					}
				}
			}
		}

		@Override
		public Tile get(int i, int j, int k) {
			if (j <= 0) {
				return floor ? WALL : OTHER;
			}
			if (i < 0 || k < 0 || i >= W || k >= D) {
				return gap && i == W && k == 7 ? AIR : WALL;
			}
			return j > H ? AIR : cells[i][j][k];
		}

		Pit detect() {
			return Pit.detect(this, x, y, z, 0);
		}

		void apply(Action a, boolean area) {
			if (a.mode() == WALK) {
				assertEquals(1, Math.abs(a.x() - x) + Math.abs(a.z() - z), () -> a.toString());
				assertSame(AIR, get(a.x(), a.y(), a.z()));
				assertSame(AIR, get(a.x(), a.y() + 1, a.z()));
				assertNotSame(AIR, get(a.x(), a.y() - 1, a.z()), "Loch");
				x = a.x();
				y = a.y();
				z = a.z();
				moves++;
				return;
			}
			assertSame(MINE, a.mode(), () -> "Kein Fortschritt bei " + x + "," + y + "," + z + " " + a);
			double dx = a.x() - x + .5 * a.face().dx;
			double dy = a.y() + .5 - y - 1.62 + .5 * a.face().dy;
			double dz = a.z() - z + .5 * a.face().dz;
			assertTrue(dx * dx + dy * dy + dz * dz <= 4.5 * 4.5, "Reichweite");
			assertTrue(get(a.x(), a.y(), a.z()) == ORE || get(a.x(), a.y(), a.z()) == ROCK);
			int n = 0;
			for (int i = -1; i <= 1; i++) {
				for (int j = -1; j <= 1; j++) {
					if (!area && (i != 0 || j != 0)) {
						continue;
					}
					int u = a.x() + (a.face().dx == 0 ? i : 0);
					int v = a.y() + (a.face().dy == 0 ? j : 0);
					int w = a.z() + (a.face().dx != 0 ? i : a.face().dy != 0 ? j : 0);
					Tile b = get(u, v, w);
					assertNotSame(OTHER, b, "Unbekannter Block im 3x3");
					if (b == ORE || b == ROCK) {
						cells[u][v][w] = AIR;
						n++;
					}
				}
			}
			if (n == 9) {
				full++;
			}
			hits++;
			int old = y;
			while (get(x, y - 1, z) == AIR) {
				y--;
			}
			assertTrue(old - y <= 1, "Zu tiefer Fall");
		}
	}

	@Test
	void testPerimeterDetectionAndManualDepthLimit() {
		SimPit sim = new SimPit();
		assertNotNull(sim.detect(), "Bedrock-Grube erkennen");
		sim.gap = true;
		assertNull(sim.detect(), "Offene Wand");
		sim.gap = false;
		sim.floor = false;
		assertNull(sim.detect(), "Ohne Boden keine automatische Tiefe");
		assertNotNull(Pit.detect(sim, sim.x, sim.y, sim.z, 3), "Manuelle Abbaugrenze");
	}

	@Test
	void testWallTargetSelection() {
		SimPit sim = new SimPit();
		sim.x = 3;
		sim.z = 7;
		Pit pit = sim.detect();
		assertNotNull(pit);
		Action a = pit.next(sim.x + .5, sim.y, sim.z + .5, 1.62, 4.5);
		for (int i = 0; i < 20 && a.mode() == WALK; i++) {
			sim.apply(a, true);
			a = pit.next(sim.x + .5, sim.y, sim.z + .5, 1.62, 4.5);
		}
		assertSame(MINE, a.mode());
		assertEquals(6, a.x());
		assertEquals(7, a.y());
		assertSame(Face.WEST, a.face());
	}

	@Test
	void testFullClear3x3And1x1() {
		for (boolean area : new boolean[]{true, false}) {
			SimPit sim = new SimPit();
			sim.cells[17][7][14] = ORE;
			Pit pit = sim.detect();
			assertNotNull(pit);
			boolean done = false;
			for (int i = 0; i < 8000; i++) {
				Action a = pit.next(sim.x + .5, sim.y, sim.z + .5, 1.62, 4.5);
				if (a.mode() == DONE) {
					for (Tile[][] column : sim.cells) {
						for (int j = 1; j <= SimPit.H; j++) {
							for (Tile b : column[j]) {
								assertSame(AIR, b, "Restblock");
							}
						}
					}
					assertTrue(sim.moves > 0 && sim.hits > 0 && (!area || sim.full > 40));
					done = true;
					break;
				}
				sim.apply(a, area);
			}
			assertTrue(done, "Schleife bei area=" + area);
		}
	}

	@Test
	void testObstacleStopsWithoutMiningForeignBlock() {
		SimPit sim = new SimPit();
		sim.cells[6][7][7] = OTHER;
		sim.cells[2][4][2] = AIR;
		sim.x = 3;
		sim.z = 7;
		Pit pit = sim.detect();
		assertNotNull(pit);
		for (int i = 0; i < 300; i++) {
			Action a = pit.next(sim.x + .5, sim.y, sim.z + .5, 1.62, 4.5);
			if (a.mode() == BLOCKED) {
				break;
			}
			assertNotSame(DONE, a.mode());
			sim.apply(a, true);
		}
		assertSame(OTHER, sim.cells[6][7][7]);
	}

	@Test
	void testFiveContiguousLanesAndFourTurns() {
		SimPit sim = new SimPit();
		sim.x = 1;
		sim.z = 1;
		for (int i = 0; i < SimPit.W; i++) {
			for (int k = 0; k < SimPit.D; k++) {
				for (int h = sim.y; h <= sim.y + 2; h++) {
					sim.cells[i][h][k] = (i < 3 && k < 3) ? AIR : ORE;
				}
			}
		}
		Pit pit = sim.detect();
		assertNotNull(pit);
		int shots = 0;
		for (int i = 0; i < 500; i++) {
			Action a = pit.next(sim.x + .5, sim.y, sim.z + .5, 1.62, 4.5);
			if (a.mode() == MINE) {
				int row = shots / 18;
				int inRow = shots % 18;
				boolean right = row % 2 == 0;
				int col = right ? SimPit.W - 2 : 1;
				if (inRow < 15) {
					int tx = right ? 3 + inRow : SimPit.W - 4 - inRow;
					assertEquals(tx, a.x());
					assertEquals(1 + row * 3, a.z());
					assertEquals(sim.y + 1, a.y());
					assertSame(right ? Face.WEST : Face.EAST, a.face());
					assertEquals(sim.z, a.z());
				} else {
					assertEquals(col, sim.x);
					assertEquals(col, a.x());
					assertEquals(3 + row * 3 + inRow - 15, a.z());
					assertSame(Face.NORTH, a.face());
				}
				shots++;
			}
			sim.apply(a, true);
			if (shots == 87) {
				for (Tile[][] column : sim.cells) {
					for (int h = sim.y; h <= sim.y + 2; h++) {
						for (Tile b : column[h]) {
							assertSame(AIR, b, "Lücke in der Bahn");
						}
					}
				}
				return;
			}
		}
		fail("Bahn nicht abgeschlossen");
	}

	@Test
	void testTransposedPitWithNarrowRim() {
		SimPit sim = new SimPit();
		sim.x = SimPit.W - 2;
		sim.z = SimPit.D - 2;
		for (int i = 0; i < SimPit.W; i++) {
			for (int k = 0; k < SimPit.D; k++) {
				for (int h = sim.y; h <= sim.y + 2; h++) {
					sim.cells[i][h][k] = (i >= SimPit.W - 3 && k >= SimPit.D - 3) ? AIR : ORE;
				}
			}
		}
		World transposed = (a, b, c) -> a < 2 ? WALL : sim.get(c, b, a);
		Pit pit = Pit.detect(transposed, sim.z, sim.y, sim.x, 0);
		assertNotNull(pit);
		int n = 0;
		for (int i = 0; i < 500; i++) {
			Action a = pit.next(sim.z + .5, sim.y, sim.x + .5, 1.62, 4.5);
			if (a.mode() == MINE) {
				if (a.y() < sim.y) {
					break;
				}
				if (n < 15) {
					assertSame(Face.SOUTH, a.face());
					assertEquals(SimPit.W - 4 - n, a.z());
					assertEquals(SimPit.D - 2, a.x());
				}
				n++;
			}
			Face f = a.face() == null ? null : switch (a.face()) {
				case WEST -> Face.NORTH;
				case EAST -> Face.SOUTH;
				case NORTH -> Face.WEST;
				case SOUTH -> Face.EAST;
				default -> a.face();
			};
			sim.apply(new Action(a.mode(), a.z(), a.y(), a.x(), f), true);
		}
		for (int h = sim.y; h <= sim.y + 2; h++) {
			for (int i = 0; i < SimPit.W; i++) {
				for (int k = 2; k < SimPit.D; k++) {
					assertSame(AIR, sim.cells[i][h][k], "Randstreifen " + i + "," + k);
				}
			}
		}
	}

	@Test
	void testAimEasingArcAndWrapAround180() {
		Aim aim = new Aim();
		float yaw = 0;
		float pitch = 0;
		double peak = 0;
		double first = 0;
		double last = 0;
		double arc = 0;
		for (int i = 0; i < 35; i++) {
			boolean ready = aim.step(yaw, pitch, 135, 0);
			double delta = aim.yaw - yaw;
			if (i == 0) {
				first = delta;
			}
			last = delta;
			peak = Math.max(peak, delta);
			arc = Math.max(arc, Math.abs(aim.pitch));
			assertTrue(delta >= 0 && delta < 19, "Blick springt: " + delta);
			yaw = aim.yaw;
			pitch = aim.pitch;
			if (ready) {
				break;
			}
		}
		assertEquals(135f, yaw);
		assertEquals(0f, pitch);
		assertTrue(arc > 2 && peak > first * 2 && peak > last * 2);
		aim.reset();
		aim.step(179, 0, -179, 0);
		assertTrue(aim.yaw >= 179 && aim.yaw <= 181);
	}

	@Test
	void testMovingStrikeAndBackgroundInputRules() {
		SimPit sim = new SimPit();
		sim.x = 3;
		sim.z = 4;
		Pit pit = sim.detect();
		assertNotNull(pit);
		MiningInput keys = new MiningInput();
		keys.start();
		Action a = pit.next(sim.x + .5, sim.y, sim.z + .5, 1.62, 4.45);
		assertTrue(a.mode() == MINE && a.face() == Face.WEST);
		keys.strike(pit, a, sim.x + .5, sim.y, sim.z + .5);
		assertTrue(keys.forward && keys.attack);
		keys.clear();
		keys.strike(pit, a, 5.25, sim.y, sim.z + .5);
		assertTrue(!keys.forward && keys.attack);
		sim.cells[4][5][4] = AIR;
		keys.clear();
		keys.strike(pit, a, sim.x + .5, sim.y, sim.z + .5);
		assertTrue(!keys.forward && keys.attack);
		sim.cells[4][5][4] = ROCK;
		keys.clear();
		keys.strike(pit, new Action(MINE, sim.x, sim.y - 1, sim.z, Face.UP), sim.x + .5, sim.y, sim.z + .5);
		assertTrue(!keys.forward && keys.attack);

		MiningInput bg = new MiningInput();
		assertTrue(bg.pauseOnFocusLoss(true) && !bg.allowAttack(false));
		bg.start();
		assertFalse(bg.pauseOnFocusLoss(true));
		assertTrue(bg.canPlay(false, false, false, false));
		bg.toggleCursor();
		assertTrue(bg.detached() && !bg.allowAttack(false));
		bg.attack = true;
		assertTrue(bg.allowAttack(false));
		assertFalse(bg.canPlay(true, false, false, false));
		bg.stop();
		assertTrue(!bg.detached() && !bg.forward && !bg.attack);
		assertTrue(bg.pauseOnFocusLoss(true) && !bg.pauseOnFocusLoss(false));
		assertTrue(!bg.allowAttack(false) && bg.allowAttack(true));
	}

	@Test
	void testResetMessageMatchingAndReturnWalks() {
		String notice = "ᴍɪɴᴇ ❘ Du wurdest zum Eingang gebracht, damit die Mine sicher aufgefüllt werden kann.";
		assertFalse(ResetRoute.matches("ᴍɪɴᴇ ❘ Die Diamantmine wird in 30 Sekunden aufgefüllt."));
		assertFalse(ResetRoute.matches("Spieler: " + notice));
		assertTrue(ResetRoute.matches(notice));

		boolean[] filled = {false};
		World mine = (i, h, k) -> {
			if (h >= 97) return AIR;
			if (h == 63 || i == -1 || i == 45 || k == -1 || k == 45) return WALL;
			if (i < 0 || k < 0 || i >= 45 || k >= 45) return OTHER;
			return h < 91 || filled[0] ? ORE : AIR;
		};
		Pit previous = Pit.detect(mine, 22, 91, 22, 0);
		assertNotNull(previous);
		assertEquals(64, previous.bottom);
		ResetRoute.Terrain spawn = (i, k, surface) -> {
			if (i < 0 || i > 5 || k < -5 || (k == -2 && i == 2)) return Double.NaN;
			return k <= -4 ? 98 : k == -3 ? 97.5 : 97;
		};
		for (int reset = 0; reset < 2; reset++) {
			ResetRoute path = new ResetRoute(previous, 33, spawn);
			int i = 2;
			int k = -4;
			filled[0] = false;
			for (int n = 0; n < 40; n++) {
				assertSame(ResetRoute.Mode.WAIT, path.next(i, 98, k).mode());
			}
			filled[0] = true;
			boolean resumed = false;
			for (int n = 0; n < 150; n++) {
				ResetRoute.Step s = path.next(i, spawn.height(i, k, 97), k);
				if (s.mode() == ResetRoute.Mode.WAIT) continue;
				if (s.mode() == ResetRoute.Mode.RESUME) {
					assertTrue(s.pit() != previous && s.pit().inside(i, k) && s.pit().bottom == 64);
					previous = s.pit();
					Action first = previous.next(i + .5, 97, k + .5, 1.62, 4.45);
					assertTrue(first.mode() == MINE || first.mode() == WALK);
					resumed = true;
					break;
				}
				assertSame(ResetRoute.Mode.WALK, s.mode());
				assertEquals(1, Math.abs(i - s.x()) + Math.abs(k - s.z()));
				i = s.x();
				k = s.z();
				assertTrue(Double.isFinite(spawn.height(i, k, 97)));
			}
			assertTrue(resumed);
		}
		ResetRoute remote = new ResetRoute(previous, 33, spawn);
		assertSame(ResetRoute.Mode.STOP, remote.next(200, 97, 200).mode());
		ResetRoute gap = new ResetRoute(previous, 33, (i, k, s) -> k == -1 ? Double.NaN : 97);
		for (int n = 0; n < 80; n++) {
			assertSame(ResetRoute.Mode.WAIT, gap.next(2, 97, -4).mode());
		}
	}

	@Test
	void testDiamondEntranceSurfaceStartAndBedrockFloorLimit() {
		boolean[] full = {false};
		World mine = (i, h, k) -> {
			if (h == 63) return WALL;
			if (h < 63) return ROCK;
			if (h > 93) return AIR;
			if (k == -1 && i >= 0 && i < 4 && h == 93) return ENTRY;
			if (k == -1 || k == 45 || i == -1 || i == 45) return WALL;
			return full[0] || h < 91 ? ORE : AIR;
		};
		Pit old = Pit.detect(mine, 20, 91, 20, 0);
		assertNotNull(old);
		assertEquals(64, old.bottom);
		ResetRoute route = new ResetRoute(old, 0, (i, k, s) -> k == -1 ? 94.5 : 95);
		for (int tick = 0; tick < 35; tick++) {
			assertSame(ResetRoute.Mode.WAIT, route.next(1, 95, -3).mode());
			assertFalse(route.confirmed());
		}
		full[0] = true;
		int k = -3;
		boolean returned = false;
		for (int tick = 0; tick < 55; tick++) {
			double feet = k < -1 ? 95 : k == -1 ? 94.5 : 94;
			ResetRoute.Step step = route.next(1, feet, k);
			if (step.mode() == ResetRoute.Mode.WAIT) continue;
			assertTrue(route.confirmed());
			if (step.mode() == ResetRoute.Mode.RESUME) {
				assertEquals(1, k);
				assertEquals(64, step.pit().bottom);
				assertSame(MINE, step.pit().next(1.5, 94, 1.5, 1.62, 4.45).mode());
				returned = true;
				break;
			}
			assertSame(ResetRoute.Mode.WALK, step.mode());
			assertEquals(1, step.x());
			assertEquals(k + 1, step.z());
			k++;
		}
		assertTrue(returned);

		World flatMine = (i, h, k2) -> h > 93 ? AIR : h == 63 || i == -1 || k2 == -1 || i == 45 || k2 == 45 ? WALL : ROCK;
		Pit limited = Pit.detect(flatMine, 1, 94, 1, 33);
		assertNotNull(limited);
		assertEquals(64, limited.bottom, "Manuelle Tiefe darf nicht unter Bedrock führen");
	}
}
