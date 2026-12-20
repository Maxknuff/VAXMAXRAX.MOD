package com.veylorsky.miner;

import java.util.ArrayList;
import java.util.List;

/**
 * Berechnet eine exakte quadratische Spiral-Route (von außen nach innen) über ein konfigurierbares
 * Miner-Feld (Standard: 45×45 Blöcke in 3×3-Bereichen = 15×15 = 225 Teilbereiche).
 *
 * Garantiert:
 * - Jeder Teilbereich wird exakt einmal besucht (keine Lücken, keine Duplikate).
 * - Benachbarte Schritte in der Route liegen stets direkt nebeneinander (Manhattan-Distanz 1 im Raster).
 * - Unterstützt beliebige Feldgrößen (z. B. 9×9 zum Testen, 45×45 für Veylor) und alle 4 Ausrichtungen.
 */
public final class MinerSpiralRoute {
	public record MinerCell(
		int index,
		int gridCol,
		int gridRow,
		int ring,
		int minX,
		int minZ,
		int maxX,
		int maxZ,
		int centerX,
		int centerZ,
		int cellSize
	) {
		public List<int[]> blockCoordsXZ() {
			List<int[]> coords = new ArrayList<>(cellSize * cellSize);
			for (int x = minX; x <= maxX; x++) {
				for (int z = minZ; z <= maxZ; z++) {
					coords.add(new int[]{x, z});
				}
			}
			return coords;
		}
	}

	public record FieldBounds(int minX, int maxX, int minZ, int maxZ) {
		public boolean contains(double x, double z, double margin) {
			return x >= (minX - margin)
				&& x <= (maxX + 1.0 + margin)
				&& z >= (minZ - margin)
				&& z <= (maxZ + 1.0 + margin);
		}
	}

	private MinerSpiralRoute() {
	}

	/**
	 * Prüft, ob Feldbreite, Feldlänge und Abbaugröße gültig und exakt teilbar sind.
	 */
	public static boolean isValidConfiguration(int fieldWidth, int fieldLength, int cellSize) {
		if (cellSize <= 0 || cellSize > 9) {
			return false;
		}
		if (fieldWidth < cellSize || fieldLength < cellSize) {
			return false;
		}
		return fieldWidth % cellSize == 0 && fieldLength % cellSize == 0;
	}

	/**
	 * Berechnet die vollständige spiralförmige Route von der äußeren Kante nach innen.
	 */
	public static List<MinerCell> buildSpiral(
		int originX,
		int originZ,
		MinerFieldOrientation orientation,
		int fieldWidth,
		int fieldLength,
		int cellSize
	) {
		if (!isValidConfiguration(fieldWidth, fieldLength, cellSize)) {
			throw new IllegalArgumentException(
				"Ungültige Miner-Feldkonfiguration: width=" + fieldWidth + ", length=" + fieldLength + ", cellSize=" + cellSize
			);
		}
		MinerFieldOrientation orient = orientation == null ? MinerFieldOrientation.EAST : orientation;
		int cols = fieldWidth / cellSize;
		int rows = fieldLength / cellSize;
		List<MinerCell> cells = new ArrayList<>(cols * rows);

		int top = 0;
		int bottom = rows - 1;
		int left = 0;
		int right = cols - 1;
		int ring = 0;
		int index = 0;

		while (top <= bottom && left <= right) {
			// Obere Kante: links -> rechts
			for (int c = left; c <= right; c++) {
				cells.add(createCell(index++, c, top, ring, originX, originZ, orient, cellSize));
			}
			top++;

			// Rechte Kante: oben -> unten
			for (int r = top; r <= bottom; r++) {
				cells.add(createCell(index++, right, r, ring, originX, originZ, orient, cellSize));
			}
			right--;

			// Untere Kante: rechts -> links
			if (top <= bottom) {
				for (int c = right; c >= left; c--) {
					cells.add(createCell(index++, c, bottom, ring, originX, originZ, orient, cellSize));
				}
				bottom--;
			}

			// Linke Kante: unten -> oben
			if (left <= right) {
				for (int r = bottom; r >= top; r--) {
					cells.add(createCell(index++, left, r, ring, originX, originZ, orient, cellSize));
				}
				left++;
			}

			ring++;
		}

		return cells;
	}

	private static MinerCell createCell(
		int index,
		int gridCol,
		int gridRow,
		int ring,
		int originX,
		int originZ,
		MinerFieldOrientation orient,
		int cellSize
	) {
		int localColStart = gridCol * cellSize;
		int localRowStart = gridRow * cellSize;
		int localColEnd = localColStart + cellSize - 1;
		int localRowEnd = localRowStart + cellSize - 1;
		int localColCenter = localColStart + (cellSize / 2);
		int localRowCenter = localRowStart + (cellSize / 2);

		int x1 = orient.toWorldX(originX, localColStart, localRowStart);
		int z1 = orient.toWorldZ(originZ, localColStart, localRowStart);
		int x2 = orient.toWorldX(originX, localColEnd, localRowEnd);
		int z2 = orient.toWorldZ(originZ, localColEnd, localRowEnd);

		int minX = Math.min(x1, x2);
		int maxX = Math.max(x1, x2);
		int minZ = Math.min(z1, z2);
		int maxZ = Math.max(z1, z2);

		int centerX = orient.toWorldX(originX, localColCenter, localRowCenter);
		int centerZ = orient.toWorldZ(originZ, localColCenter, localRowCenter);

		return new MinerCell(index, gridCol, gridRow, ring, minX, minZ, maxX, maxZ, centerX, centerZ, cellSize);
	}

	public static FieldBounds computeFieldBounds(
		int originX,
		int originZ,
		MinerFieldOrientation orientation,
		int fieldWidth,
		int fieldLength
	) {
		MinerFieldOrientation orient = orientation == null ? MinerFieldOrientation.EAST : orientation;
		int x1 = orient.toWorldX(originX, 0, 0);
		int z1 = orient.toWorldZ(originZ, 0, 0);
		int x2 = orient.toWorldX(originX, fieldWidth - 1, fieldLength - 1);
		int z2 = orient.toWorldZ(originZ, fieldWidth - 1, fieldLength - 1);
		return new FieldBounds(Math.min(x1, x2), Math.max(x1, x2), Math.min(z1, z2), Math.max(z1, z2));
	}
}
