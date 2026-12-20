package com.veylorsky.miner;

import com.veylorsky.config.ModConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.*;

class MinerSpiralAndStateTest {
	@Test
	void testA_FixedStartPositionAndSeparatedHeights() {
		ModConfig cfg = new ModConfig();
		cfg.ensureDefaults();
		MinerRoutePlan plan = MinerRoutePlan.createFromConfig(cfg);
		MinerRoutePlan.StartPoint sp = plan.getStartPoint();

		assertEquals(1537.5, sp.playerX(), 0.0001);
		assertEquals(85.0, sp.playerFootY(), 0.0001);
		assertEquals(1.5, sp.playerZ(), 0.0001);
		assertEquals(84, sp.miningY());
		assertEquals(MinerFieldOrientation.SOUTH, sp.direction());

		MinerSpiralRoute.MinerCell first = plan.getFirstCell();
		assertEquals(1536, first.minX());
		assertEquals(1538, first.maxX());
		assertEquals(0, first.minZ());
		assertEquals(2, first.maxZ());
		assertEquals(1537, first.centerX());
		assertEquals(1, first.centerZ());
		assertEquals(MinerSpiralRoute.TurnKind.START, first.turnKind());
	}

	@Test
	void testB_ConsecutiveCenterWaypointsAlways3BlocksStraightWithoutDiagonals() {
		MinerRoutePlan plan = MinerRoutePlan.createVeylorDefault();
		List<MinerSpiralRoute.MinerCell> cells = plan.getCells();

		// Erste Linie: (1537, 1) -> (1537, 4) -> ... -> (1537, 43)
		for (int i = 0; i < 15; i++) {
			assertEquals(1537, cells.get(i).centerX());
			assertEquals(1 + i * 3, cells.get(i).centerZ());
			assertEquals(MinerFieldOrientation.SOUTH, cells.get(i).heading());
		}
		// Zweite Linie nach 90°-Linkskurve: (1540, 43) -> (1543, 43) -> ... -> (1579, 43)
		assertEquals(1540, cells.get(15).centerX());
		assertEquals(43, cells.get(15).centerZ());
		assertEquals(MinerSpiralRoute.TurnKind.TURN_LEFT_90, cells.get(15).turnKind());
		assertEquals(MinerFieldOrientation.EAST, cells.get(15).heading());
		assertEquals(1579, cells.get(28).centerX());
		assertEquals(43, cells.get(28).centerZ());

		for (int i = 1; i < cells.size(); i++) {
			MinerSpiralRoute.MinerCell prev = cells.get(i - 1);
			MinerSpiralRoute.MinerCell curr = cells.get(i);
			int dx = curr.centerX() - prev.centerX();
			int dz = curr.centerZ() - prev.centerZ();
			assertEquals(3, Math.abs(dx) + Math.abs(dz),
				"Abstand zwischen Mittelpunkt " + (i - 1) + " und " + i + " muss exakt 3 Blöcke betragen");
			assertTrue(dx == 0 || dz == 0, "Diagonale Bewegung verboten zwischen " + (i - 1) + " und " + i);
		}
	}

	@Test
	void testC_EveryDirectionChangeIsExact90DegreeLeftTurn() {
		MinerRoutePlan plan = MinerRoutePlan.createVeylorDefault();
		List<MinerSpiralRoute.MinerCell> cells = plan.getCells();
		int turnCount = 0;

		for (int i = 1; i < cells.size(); i++) {
			MinerSpiralRoute.MinerCell prev = cells.get(i - 1);
			MinerSpiralRoute.MinerCell curr = cells.get(i);
			if (curr.heading() != prev.heading()) {
				assertEquals(MinerSpiralRoute.TurnKind.TURN_LEFT_90, curr.turnKind());
				assertTrue(MinerFieldOrientation.isExactLeftTurn90(prev.heading(), curr.heading()),
					"Richtungswechsel bei Schritt " + i + " war keine exakte 90°-Linksdrehung");
				turnCount++;
			} else {
				assertEquals(MinerSpiralRoute.TurnKind.STRAIGHT, curr.turnKind());
			}
		}
		assertEquals(28, turnCount, "15×15-Links-Spirale muss exakt 28 Linksdrehungen haben");
	}

	@Test
	void testD_CompletenessAll225CellsAnd2025BlocksInsideVeylorBounds() {
		MinerRoutePlan plan = MinerRoutePlan.createVeylorDefault();
		MinerSpiralRoute.FieldBounds bounds = plan.getBounds();
		List<MinerSpiralRoute.MinerCell> cells = plan.getCells();

		assertEquals(1536, bounds.minX());
		assertEquals(1580, bounds.maxX());
		assertEquals(0, bounds.minZ());
		assertEquals(44, bounds.maxZ());
		assertEquals(225, cells.size());

		Set<String> seenCells = new HashSet<>();
		Set<String> seenBlocks = new HashSet<>();
		Set<Integer> centerXs = new TreeSet<>();
		Set<Integer> centerZs = new TreeSet<>();
		int prevRing = 0;

		for (MinerSpiralRoute.MinerCell c : cells) {
			assertTrue(seenCells.add(c.gridCol() + "," + c.gridRow()));
			assertTrue(c.ring() >= prevRing);
			prevRing = c.ring();
			assertEquals(9, c.blockCoordsXZ().size());
			centerXs.add(c.centerX());
			centerZs.add(c.centerZ());
			for (int[] xz : c.blockCoordsXZ()) {
				assertTrue(bounds.containsBlockInclusive(xz[0], xz[1]));
				assertTrue(seenBlocks.add(xz[0] + "," + xz[1]));
			}
		}

		assertEquals(2025, seenBlocks.size());
		assertEquals(15, centerXs.size());
		assertEquals(15, centerZs.size());
		assertEquals(1558, cells.get(224).centerX());
		assertEquals(22, cells.get(224).centerZ());
		assertEquals(7, cells.get(224).ring());
	}

	@Test
	void testE_LayerDescentDropsExactly3BlocksKeepingXZUnchanged() {
		MinerRoutePlan plan = MinerRoutePlan.createVeylorDefault();
		int[] expectedMiningY = {84, 81, 78, 75, 72};
		double[] expectedFootY = {85.0, 82.0, 79.0, 76.0, 73.0};

		for (int i = 0; i < expectedMiningY.length; i++) {
			MinerRoutePlan.LayerHeights h = plan.heightsForLayer(i + 1);
			assertEquals(i + 1, h.layerNumber());
			assertEquals(expectedMiningY[i], h.miningY());
			assertEquals(expectedFootY[i], h.playerFootY(), 0.0001);
		}
		assertEquals(1537.5, plan.getStartPoint().playerX(), 0.0001);
		assertEquals(1.5, plan.getStartPoint().playerZ(), 0.0001);
		assertEquals(1537, plan.getFirstCell().centerX());
		assertEquals(1, plan.getFirstCell().centerZ());
	}

	@Test
	void testF_DifferentPlayerPositionsNeverAlterFixedStartPointOrRoute() {
		MinerRoutePlan plan = MinerRoutePlan.createVeylorDefault();
		double[][] playerPositions = {
			{1534.0, 85.0, -3.0},
			{1560.5, 85.0, 25.5},
			{1582.0, 85.0, 47.0}
		};

		for (double[] pos : playerPositions) {
			MinerRoutePlan.ApproachInfo approach = plan.computeApproachFrom(pos[0], pos[1], pos[2]);
			assertEquals(1537.5, pos[0] + approach.deltaX(), 0.0001);
			assertEquals(85.0, pos[1] + approach.deltaY(), 0.0001);
			assertEquals(1.5, pos[2] + approach.deltaZ(), 0.0001);
			// Fester Startpunkt, Feldgrenzen und Route bleiben komplett unverändert
			assertEquals(1537.5, plan.getStartPoint().playerX(), 0.0001);
			assertEquals(85.0, plan.getStartPoint().playerFootY(), 0.0001);
			assertEquals(1.5, plan.getStartPoint().playerZ(), 0.0001);
			assertEquals(84, plan.getStartPoint().miningY());
			assertEquals(1537, plan.getFirstCell().centerX());
			assertEquals(1, plan.getFirstCell().centerZ());
			assertEquals(225, plan.getCells().size());
		}
	}

	@Test
	void testPersistenceAndCompatibilityChecks(@TempDir Path tempDir) {
		MinerMacroState.ProgressStore store = new MinerMacroState.ProgressStore(tempDir);
		MinerMacroState.ProgressData data = new MinerMacroState.ProgressData();
		data.startPlayerX = 1537.5;
		data.startPlayerY = 85.0;
		data.startPlayerZ = 1.5;
		data.firstMiningY = 84;
		data.fieldOriginX = 1536;
		data.fieldOriginZ = 0;
		data.orientationName = "SOUTH";
		data.fieldWidth = 45;
		data.fieldLength = 45;
		data.cellSize = 3;
		data.layerDropBlocks = 3;
		data.currentLayer = 3;
		data.currentLayerY = 78;
		data.currentFootY = 79.0;
		data.totalCellsPerLayer = 225;
		for (int i = 0; i < 147; i++) {
			data.completedCells.add(i);
		}
		data.dimensionId = "minecraft:overworld";
		data.serverAddress = "veylor.net";
		store.save(data);

		MinerMacroState.ProgressData loaded = store.load();
		assertNotNull(loaded);
		assertEquals(3, loaded.currentLayer);
		assertEquals(78, loaded.currentLayerY);
		assertEquals(79.0, loaded.currentFootY, 0.0001);
		assertEquals(84, loaded.firstMiningY);
		assertEquals(147, loaded.getCompletedCount());
		assertTrue(loaded.isCompatibleWith(1537.5, 85.0, 1.5, 84, 1536, 0, "SOUTH", 45, 45, 3, 3, "minecraft:overworld", "veylor.net"));
		assertFalse(loaded.isCompatibleWith(1538.5, 85.0, 1.5, 84, 1536, 0, "SOUTH", 45, 45, 3, 3, "minecraft:overworld", "veylor.net"));
		assertFalse(loaded.isCompatibleWith(1537.5, 85.0, 1.5, 81, 1536, 0, "SOUTH", 45, 45, 3, 3, "minecraft:overworld", "veylor.net"));
		assertFalse(loaded.isCompatibleWith(1537.5, 85.0, 1.5, 84, 1536, 0, "NORTH", 45, 45, 3, 3, "minecraft:overworld", "veylor.net"));

		store.delete();
		assertNull(store.load());
	}
}
