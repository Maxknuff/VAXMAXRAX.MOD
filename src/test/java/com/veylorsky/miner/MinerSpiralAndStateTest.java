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
	void testSmall9x9LeftTurnSpiralCoversAll81BlocksWithExact90DegreeLeftTurns() {
		List<MinerSpiralRoute.MinerCell> cells = MinerSpiralRoute.buildLeftSpiral(
			0, 0, 9, 9, 3, MinerFieldOrientation.SOUTH
		);

		assertEquals(9, cells.size());
		// Erwartete Links-Spirale (Start (0,0) Richtung Süden +Z, an jeder Ecke 90° links):
		int[][] expected = {
			{0, 0}, {0, 1}, {0, 2}, // Süd (+Z)
			{1, 2}, {2, 2},         // 90° Links -> Ost (+X)
			{2, 1}, {2, 0},         // 90° Links -> Nord (-Z)
			{1, 0},                 // 90° Links -> West (-X)
			{1, 1}                  // 90° Links -> Süd (+Z) ins Zentrum
		};

		Set<String> seenBlocks = new HashSet<>();
		int turnCount = 0;
		for (int i = 0; i < expected.length; i++) {
			MinerSpiralRoute.MinerCell cell = cells.get(i);
			assertEquals(i, cell.index());
			assertEquals(expected[i][0], cell.gridCol(), "Falsche Spalte bei Schritt " + i);
			assertEquals(expected[i][1], cell.gridRow(), "Falsche Zeile bei Schritt " + i);
			if (i == 0) {
				assertEquals(MinerSpiralRoute.TurnKind.START, cell.turnKind());
			} else {
				MinerSpiralRoute.MinerCell prev = cells.get(i - 1);
				if (cell.turnKind() == MinerSpiralRoute.TurnKind.TURN_LEFT_90) {
					assertTrue(MinerFieldOrientation.isExactLeftTurn90(prev.heading(), cell.heading()),
						"Drehung bei Schritt " + i + " muss exakt 90° links sein!");
					turnCount++;
				} else {
					assertEquals(MinerSpiralRoute.TurnKind.STRAIGHT, cell.turnKind());
					assertEquals(prev.heading(), cell.heading());
				}
			}
			for (int[] xz : cell.blockCoordsXZ()) {
				assertTrue(seenBlocks.add(xz[0] + "," + xz[1]), "Doppelter Block: " + xz[0] + "," + xz[1]);
			}
		}
		assertEquals(4, turnCount, "3×3-Links-Spirale hat exakt 4 Linksdrehungen");
		assertEquals(81, seenBlocks.size(), "Alle 9×9 = 81 Blöcke müssen exakt einmal abgedeckt sein");
		assertEquals(0, cells.get(0).ring());
		assertEquals(1, cells.get(8).ring());
	}

	@Test
	void testVeylorExact45x45BoundsSymmetricCentersAndLeftTurnSpiral() {
		List<MinerSpiralRoute.MinerCell> cells = MinerSpiralRoute.buildVeylorLeftSpiral();
		MinerSpiralRoute.FieldBounds bounds = MinerSpiralRoute.computeFieldBounds(
			MinerSpiralRoute.VEYLOR_MIN_X, MinerSpiralRoute.VEYLOR_MIN_Z,
			MinerSpiralRoute.VEYLOR_FIELD_WIDTH, MinerSpiralRoute.VEYLOR_FIELD_LENGTH
		);

		assertEquals(1536, bounds.minX());
		assertEquals(1580, bounds.maxX());
		assertEquals(0, bounds.minZ());
		assertEquals(44, bounds.maxZ());
		assertEquals(45, bounds.widthBlocks());
		assertEquals(45, bounds.lengthBlocks());
		assertEquals(225, cells.size(), "45×45 in 3×3 muss exakt 225 Teilbereiche ergeben");

		Set<Integer> centerXs = new TreeSet<>();
		Set<Integer> centerZs = new TreeSet<>();
		Set<String> seenBlocks = new HashSet<>();
		Set<String> seenCells = new HashSet<>();
		int prevRing = 0;
		int turnCount = 0;

		for (int i = 0; i < cells.size(); i++) {
			MinerSpiralRoute.MinerCell c = cells.get(i);
			assertEquals(i, c.index());
			assertTrue(seenCells.add(c.gridCol() + "," + c.gridRow()));
			assertTrue(c.ring() >= prevRing, "Jede innere Runde muss streng nach innen rücken");
			if (c.ring() > prevRing) {
				assertEquals(prevRing + 1, c.ring(), "Keine Spur darf übersprungen werden");
			}
			prevRing = c.ring();

			// Alle 3×3-Blöcke müssen strikt innerhalb [1536..1580] × [0..44] liegen
			assertTrue(bounds.containsBlockInclusive(c.minX(), c.minZ()));
			assertTrue(bounds.containsBlockInclusive(c.maxX(), c.maxZ()));
			assertEquals(3, (c.maxX() - c.minX()) + 1);
			assertEquals(3, (c.maxZ() - c.minZ()) + 1);
			centerXs.add(c.centerX());
			centerZs.add(c.centerZ());

			for (int[] xz : c.blockCoordsXZ()) {
				assertTrue(bounds.containsBlockInclusive(xz[0], xz[1]),
					"Block außerhalb der Veylor-Grenzen: " + xz[0] + "," + xz[1]);
				assertTrue(seenBlocks.add(xz[0] + "," + xz[1]),
					"Doppelt abgedeckter Block: " + xz[0] + "," + xz[1]);
			}

			if (i > 0) {
				MinerSpiralRoute.MinerCell prev = cells.get(i - 1);
				int dCol = c.gridCol() - prev.gridCol();
				int dRow = c.gridRow() - prev.gridRow();
				// Keine Diagonalen, keine Sprünge
				assertEquals(1, Math.abs(dCol) + Math.abs(dRow),
					"Sprung/Diagonale zwischen Bereich " + (i - 1) + " und " + i);
				assertEquals(c.heading().forwardX, dCol);
				assertEquals(c.heading().forwardZ, dRow);

				if (c.heading() != prev.heading()) {
					assertEquals(MinerSpiralRoute.TurnKind.TURN_LEFT_90, c.turnKind());
					assertTrue(MinerFieldOrientation.isExactLeftTurn90(prev.heading(), c.heading()),
						"Richtungswechsel bei Bereich " + i + " war keine exakte 90°-Linksdrehung: "
							+ prev.heading() + " -> " + c.heading());
					turnCount++;
				} else {
					assertEquals(MinerSpiralRoute.TurnKind.STRAIGHT, c.turnKind());
				}
			}
		}

		// Exakt 2.025 Blöcke abgedeckt
		assertEquals(2025, seenBlocks.size());
		// Symmetrische Mittelpunkte prüfen: 1537, 1540, ..., 1579 und 1, 4, ..., 43
		assertEquals(15, centerXs.size());
		assertEquals(15, centerZs.size());
		int expectedX = 1537;
		for (int cx : centerXs) {
			assertEquals(expectedX, cx);
			expectedX += 3;
		}
		int expectedZ = 1;
		for (int cz : centerZs) {
			assertEquals(expectedZ, cz);
			expectedZ += 3;
		}

		// Exakt 28 Linksdrehungen (2 * 15 - 2) in einer 15×15-Spirale
		assertEquals(28, turnCount);
		// Start-Ecke (1536..1538, 0..2), Zentrum (1557..1559, 21..23)
		assertEquals(1537, cells.get(0).centerX());
		assertEquals(1, cells.get(0).centerZ());
		assertEquals(MinerFieldOrientation.SOUTH, cells.get(0).heading());
		assertEquals(7, cells.get(224).ring());
		assertEquals(1558, cells.get(224).centerX());
		assertEquals(22, cells.get(224).centerZ());

		String ascii = MinerSpiralRoute.renderAsciiSpiral(cells, 15, 15);
		assertTrue(ascii.contains("001v"));
		assertTrue(ascii.contains("225"));
		System.out.println("=== Veylor 45×45 Links-Spirale (15×15 Bereiche, X: 1536..1580, Z: 0..44) ===");
		System.out.println(ascii);
	}

	@Test
	void testAllFourStartDirectionsProduceExactLeftTurnSpiralsInsideVeylorBounds() {
		MinerSpiralRoute.FieldBounds bounds = MinerSpiralRoute.computeFieldBounds(1536, 0, 45, 45);
		for (MinerFieldOrientation startDir : MinerFieldOrientation.values()) {
			List<MinerSpiralRoute.MinerCell> cells = MinerSpiralRoute.buildLeftSpiral(
				1536, 0, 45, 45, 3, startDir
			);
			assertEquals(225, cells.size());
			assertEquals(startDir, cells.get(0).heading());

			Set<String> seenBlocks = new HashSet<>();
			for (int i = 0; i < cells.size(); i++) {
				MinerSpiralRoute.MinerCell c = cells.get(i);
				assertTrue(bounds.containsBlockInclusive(c.minX(), c.minZ()));
				assertTrue(bounds.containsBlockInclusive(c.maxX(), c.maxZ()));
				for (int[] xz : c.blockCoordsXZ()) {
					assertTrue(seenBlocks.add(xz[0] + "," + xz[1]));
				}
				if (i > 0) {
					MinerSpiralRoute.MinerCell prev = cells.get(i - 1);
					if (c.heading() != prev.heading()) {
						assertTrue(MinerFieldOrientation.isExactLeftTurn90(prev.heading(), c.heading()),
							"Keine 90°-Linksdrehung bei Start=" + startDir + ", Schritt=" + i);
					}
				}
			}
			assertEquals(2025, seenBlocks.size());
		}
	}

	@Test
	void testValidationDefaultsLayerDrop3AndProgressPersistence(@TempDir Path tempDir) {
		ModConfig defaults = new ModConfig();
		defaults.ensureDefaults();
		assertEquals(1536, defaults.minerOriginX);
		assertEquals(0, defaults.minerOriginZ);
		assertEquals(45, defaults.minerFieldWidth);
		assertEquals(45, defaults.minerFieldLength);
		assertEquals(3, defaults.minerCellSize);
		assertEquals(3, defaults.minerLayerDropBlocks);
		assertEquals("SOUTH", defaults.minerOrientation);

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
		data.fieldOriginX = 1536;
		data.fieldOriginY = 64;
		data.fieldOriginZ = 0;
		data.orientationName = "SOUTH";
		data.fieldWidth = 45;
		data.fieldLength = 45;
		data.cellSize = 3;
		data.layerDropBlocks = 3;
		data.currentLayer = 3;
		data.currentLayerY = 58; // 64 - 2*3 = 58
		data.currentRing = 2;
		data.totalCellsPerLayer = 225;
		for (int i = 0; i < 147; i++) {
			data.completedCells.add(i);
		}
		data.currentCellIndex = 147;
		data.dimensionId = "minecraft:overworld";
		data.serverAddress = "veylor.net";
		data.lastPauseReason = "Manuell pausiert";
		store.save(data);

		MinerMacroState.ProgressData loaded = store.load();
		assertNotNull(loaded);
		assertEquals(3, loaded.currentLayer);
		assertEquals(58, loaded.currentLayerY);
		assertEquals(3, loaded.layerDropBlocks);
		assertEquals(2, loaded.currentRing);
		assertEquals(147, loaded.getCompletedCount());
		assertEquals(65.333, loaded.getProgressPercent(), 0.01);
		assertTrue(loaded.isCompatibleWith(1536, 64, 0, "SOUTH", 45, 45, 3, "minecraft:overworld", "veylor.net"));
		assertFalse(loaded.isCompatibleWith(1536, 64, 0, "NORTH", 45, 45, 3, "minecraft:overworld", "veylor.net"));
		assertFalse(loaded.isCompatibleWith(1536, 64, 0, "SOUTH", 45, 45, 3, "minecraft:the_nether", "veylor.net"));
		assertFalse(loaded.isCompatibleWith(1536, 64, 0, "SOUTH", 9, 9, 3, "minecraft:overworld", "veylor.net"));
		assertFalse(loaded.isCompatibleWith(1536, 64, 0, "SOUTH", 45, 45, 3, "minecraft:overworld", "other.server"));

		store.delete();
		assertNull(store.load());
	}
}
