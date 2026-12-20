package com.veylorsky.miner;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class MinerSpiralAndStateTest {
	@Test
	void testSmall9x9FieldProducesExact9CellSpiralWithoutGapsOrDuplicates() {
		List<MinerSpiralRoute.MinerCell> cells = MinerSpiralRoute.buildSpiral(
			0, 0, MinerFieldOrientation.EAST, 9, 9, 3
		);

		assertEquals(9, cells.size());
		// Erwartete Spiral-Reihenfolge im 3×3-Raster (col, row):
		int[][] expected = {
			{0, 0}, {1, 0}, {2, 0},
			{2, 1}, {2, 2}, {1, 2},
			{0, 2}, {0, 1}, {1, 1}
		};

		Set<String> seenBlocks = new HashSet<>();
		for (int i = 0; i < expected.length; i++) {
			MinerSpiralRoute.MinerCell cell = cells.get(i);
			assertEquals(i, cell.index());
			assertEquals(expected[i][0], cell.gridCol(), "Falsche Spalte bei Schritt " + i);
			assertEquals(expected[i][1], cell.gridRow(), "Falsche Zeile bei Schritt " + i);
			for (int[] xz : cell.blockCoordsXZ()) {
				assertTrue(seenBlocks.add(xz[0] + "," + xz[1]), "Doppelter Block: " + xz[0] + "," + xz[1]);
			}
		}
		assertEquals(81, seenBlocks.size(), "Alle 9×9 = 81 Blöcke müssen exakt einmal abgedeckt sein");
		assertEquals(0, cells.get(0).ring());
		assertEquals(1, cells.get(8).ring());
	}

	@Test
	void testFull45x45FieldProduces225ContiguousSpiralCellsCoveringAll2025Blocks() {
		for (MinerFieldOrientation orient : MinerFieldOrientation.values()) {
			List<MinerSpiralRoute.MinerCell> cells = MinerSpiralRoute.buildSpiral(
				100, 200, orient, 45, 45, 3
			);

			assertEquals(225, cells.size(), "45×45 in 3×3 muss exakt 225 Teilbereiche ergeben (" + orient + ")");
			Set<String> seenCells = new HashSet<>();
			Set<String> seenBlocks = new HashSet<>();
			int prevRing = 0;

			for (int i = 0; i < cells.size(); i++) {
				MinerSpiralRoute.MinerCell c = cells.get(i);
				assertEquals(i, c.index());
				assertTrue(seenCells.add(c.gridCol() + "," + c.gridRow()), "Doppelter Bereich bei " + orient);
				assertTrue(c.ring() >= prevRing, "Spirale muss streng von außen nach innen verlaufen");
				prevRing = c.ring();

				// Jeder Schritt muss unmittelbar neben dem vorherigen liegen (Manhattan-Distanz 1)
				if (i > 0) {
					MinerSpiralRoute.MinerCell prev = cells.get(i - 1);
					int manhattan = Math.abs(c.gridCol() - prev.gridCol()) + Math.abs(c.gridRow() - prev.gridRow());
					assertEquals(1, manhattan, "Sprung in der Spirale zwischen Bereich " + (i - 1) + " und " + i);
				}

				for (int[] xz : c.blockCoordsXZ()) {
					assertTrue(seenBlocks.add(xz[0] + "," + xz[1]), "Doppelter Welt-Block bei " + orient);
				}
			}

			assertEquals(45 * 45, seenBlocks.size(), "Alle 2.025 Blöcke müssen exakt einmal vorkommen (" + orient + ")");
			assertEquals(7, cells.get(224).ring(), "Zentraler Bereich der 15×15-Spirale liegt in Ring 7");
			assertEquals(7, cells.get(224).gridCol());
			assertEquals(7, cells.get(224).gridRow());

			MinerSpiralRoute.FieldBounds bounds = MinerSpiralRoute.computeFieldBounds(100, 200, orient, 45, 45);
			assertTrue(bounds.contains(cells.get(0).centerX() + 0.5, cells.get(0).centerZ() + 0.5, 0.0));
			assertTrue(bounds.contains(cells.get(224).centerX() + 0.5, cells.get(224).centerZ() + 0.5, 0.0));
			assertFalse(bounds.contains(bounds.minX() - 5.0, bounds.minZ() - 5.0, 2.0));
		}
	}

	@Test
	void testValidationProgressPersistenceAndCompatibilityChecks(@TempDir Path tempDir) {
		assertTrue(MinerSpiralRoute.isValidConfiguration(45, 45, 3));
		assertTrue(MinerSpiralRoute.isValidConfiguration(9, 9, 3));
		assertFalse(MinerSpiralRoute.isValidConfiguration(44, 45, 3));
		assertFalse(MinerSpiralRoute.isValidConfiguration(0, 45, 3));
		assertFalse(MinerSpiralRoute.isValidConfiguration(45, 45, 0));

		assertEquals(MinerFieldOrientation.SOUTH, MinerFieldOrientation.fromYaw(0.0f));
		assertEquals(MinerFieldOrientation.WEST, MinerFieldOrientation.fromYaw(90.0f));
		assertEquals(MinerFieldOrientation.NORTH, MinerFieldOrientation.fromYaw(180.0f));
		assertEquals(MinerFieldOrientation.EAST, MinerFieldOrientation.fromYaw(-90.0f));

		MinerMacroState.ProgressStore store = new MinerMacroState.ProgressStore(tempDir);
		MinerMacroState.ProgressData data = new MinerMacroState.ProgressData();
		data.fieldOriginX = 10;
		data.fieldOriginY = 64;
		data.fieldOriginZ = -20;
		data.orientationName = "EAST";
		data.fieldWidth = 45;
		data.fieldLength = 45;
		data.cellSize = 3;
		data.currentLayer = 4;
		data.currentLayerY = 61;
		data.totalCellsPerLayer = 225;
		for (int i = 0; i < 125; i++) {
			data.completedCells.add(i);
		}
		data.currentCellIndex = 125;
		data.dimensionId = "minecraft:overworld";
		data.serverAddress = "veylor.net";
		data.lastPauseReason = "Manuell pausiert";
		store.save(data);

		MinerMacroState.ProgressData loaded = store.load();
		assertNotNull(loaded);
		assertEquals(4, loaded.currentLayer);
		assertEquals(61, loaded.currentLayerY);
		assertEquals(125, loaded.getCompletedCount());
		assertEquals(55.555, loaded.getProgressPercent(), 0.01);
		assertTrue(loaded.isCompatibleWith(10, 64, -20, "EAST", 45, 45, 3, "minecraft:overworld", "veylor.net"));
		assertFalse(loaded.isCompatibleWith(10, 64, -20, "NORTH", 45, 45, 3, "minecraft:overworld", "veylor.net"));
		assertFalse(loaded.isCompatibleWith(10, 64, -20, "EAST", 45, 45, 3, "minecraft:the_nether", "veylor.net"));
		assertFalse(loaded.isCompatibleWith(10, 64, -20, "EAST", 9, 9, 3, "minecraft:overworld", "veylor.net"));
		assertFalse(loaded.isCompatibleWith(10, 64, -20, "EAST", 45, 45, 3, "minecraft:overworld", "other.server"));

		store.delete();
		assertNull(store.load());
	}
}
