package com.veylorsky.miner;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Berechnet die deterministische quadratische Links-Spirale (gegen den Uhrzeigersinn von oben)
 * für das exakte Veylor-Miner-Feld:
 * <ul>
 *   <li>X-Grenzen (inklusive): {@code 1536..1580} (45 Blöcke, 15 Spuren: {@code 1536-1538}, …, {@code 1578-1580})</li>
 *   <li>Z-Grenzen (inklusive): {@code 0..44} (45 Blöcke, 15 Spuren: {@code 0-2}, …, {@code 42-44})</li>
 *   <li>Mittelpunkte bei symmetrischem 3×3-Abbau: X = {@code 1537, 1540, …, 1579}, Z = {@code 1, 4, …, 43}</li>
 *   <li>Exakt 225 Bereiche pro Ebene (2.025 Blöcke), keine Lücken, keine Überschneidungen, keine Diagonalen</li>
 *   <li>An jedem Bahnende exakt 90° nach links drehen: {@code SOUTH (+Z) -> EAST (+X) -> NORTH (-Z) -> WEST (-X)}</li>
 * </ul>
 */
public final class MinerSpiralRoute {
	public static final int VEYLOR_MIN_X = 1536;
	public static final int VEYLOR_MAX_X = 1580;
	public static final int VEYLOR_MIN_Z = 0;
	public static final int VEYLOR_MAX_Z = 44;
	public static final int VEYLOR_FIELD_WIDTH = 45;
	public static final int VEYLOR_FIELD_LENGTH = 45;
	public static final int VEYLOR_CELL_SIZE = 3;
	public static final int VEYLOR_LAYER_DROP_BLOCKS = 3;
	public static final MinerFieldOrientation VEYLOR_START_DIRECTION = MinerFieldOrientation.SOUTH;

	public enum TurnKind {
		START("Start"),
		STRAIGHT("Geradeaus"),
		TURN_LEFT_90("90° Links");

		public final String displayName;

		TurnKind(String displayName) {
			this.displayName = displayName;
		}
	}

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
		int cellSize,
		MinerFieldOrientation heading,
		TurnKind turnKind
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
		public int widthBlocks() {
			return (maxX - minX) + 1;
		}

		public int lengthBlocks() {
			return (maxZ - minZ) + 1;
		}

		public boolean contains(double x, double z, double margin) {
			return x >= (minX - margin)
				&& x <= (maxX + 1.0 + margin)
				&& z >= (minZ - margin)
				&& z <= (maxZ + 1.0 + margin);
		}

		public boolean containsBlockInclusive(int x, int z) {
			return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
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
	 * Standard-Methode für das bestätigte Veylor-45×45-Feld ({@code X: 1536..1580, Z: 0..44}).
	 */
	public static List<MinerCell> buildVeylorLeftSpiral() {
		return buildLeftSpiral(
			VEYLOR_MIN_X, VEYLOR_MIN_Z,
			VEYLOR_FIELD_WIDTH, VEYLOR_FIELD_LENGTH,
			VEYLOR_CELL_SIZE, VEYLOR_START_DIRECTION
		);
	}

	/**
	 * Berechnet die vollständige Links-Spirale über dem achsenparallelen Rechteck
	 * {@code [minX .. minX + fieldWidth - 1] × [minZ .. minZ + fieldLength - 1]}.
	 *
	 * Jede Richtungsänderung beträgt exakt 90° nach links (gegen den Uhrzeigersinn von oben):
	 * <ul>
	 *   <li>Start {@code SOUTH (+Z)}: Ecke {@code (minX, minZ)} → Süd → Ost → Nord → West → nach innen</li>
	 *   <li>Start {@code EAST (+X)}: Ecke {@code (minX, maxZ)} → Ost → Nord → West → Süd → nach innen</li>
	 *   <li>Start {@code NORTH (-Z)}: Ecke {@code (maxX, maxZ)} → Nord → West → Süd → Ost → nach innen</li>
	 *   <li>Start {@code WEST (-X)}: Ecke {@code (maxX, minZ)} → West → Süd → Ost → Nord → nach innen</li>
	 * </ul>
	 */
	public static List<MinerCell> buildLeftSpiral(
		int minX,
		int minZ,
		int fieldWidth,
		int fieldLength,
		int cellSize,
		MinerFieldOrientation startDirection
	) {
		if (!isValidConfiguration(fieldWidth, fieldLength, cellSize)) {
			throw new IllegalArgumentException(
				"Ungültige Miner-Feldkonfiguration: width=" + fieldWidth + ", length=" + fieldLength + ", cellSize=" + cellSize
			);
		}
		MinerFieldOrientation dir = startDirection == null ? MinerFieldOrientation.SOUTH : startDirection;
		int cols = fieldWidth / cellSize;
		int rows = fieldLength / cellSize;
		int total = cols * rows;

		boolean[][] visited = new boolean[cols][rows];
		List<MinerCell> cells = new ArrayList<>(total);

		int col = switch (dir) {
			case SOUTH, EAST -> 0;
			case NORTH, WEST -> cols - 1;
		};
		int row = switch (dir) {
			case SOUTH, WEST -> 0;
			case EAST, NORTH -> rows - 1;
		};

		for (int i = 0; i < total; i++) {
			TurnKind turnKind;
			if (i == 0) {
				turnKind = TurnKind.START;
			} else {
				int nextCol = col + dir.forwardX;
				int nextRow = row + dir.forwardZ;
				if (canVisit(nextCol, nextRow, cols, rows, visited)) {
					col = nextCol;
					row = nextRow;
					turnKind = TurnKind.STRAIGHT;
				} else {
					dir = dir.turnLeft90();
					nextCol = col + dir.forwardX;
					nextRow = row + dir.forwardZ;
					if (!canVisit(nextCol, nextRow, cols, rows, visited)) {
						throw new IllegalStateException(
							"Links-Spirale konnte bei Schritt " + i + " nicht abbiegen (col=" + col + ", row=" + row + ", dir=" + dir + ")"
						);
					}
					col = nextCol;
					row = nextRow;
					turnKind = TurnKind.TURN_LEFT_90;
				}
			}

			visited[col][row] = true;
			int ring = Math.min(Math.min(col, cols - 1 - col), Math.min(row, rows - 1 - row));
			int cellMinX = minX + col * cellSize;
			int cellMinZ = minZ + row * cellSize;
			int cellMaxX = cellMinX + cellSize - 1;
			int cellMaxZ = cellMinZ + cellSize - 1;
			int centerX = cellMinX + (cellSize / 2);
			int centerZ = cellMinZ + (cellSize / 2);

			cells.add(new MinerCell(i, col, row, ring, cellMinX, cellMinZ, cellMaxX, cellMaxZ, centerX, centerZ, cellSize, dir, turnKind));
		}

		return cells;
	}

	/**
	 * Alias für Aufrufer mit Origin-Signatur: erzeugt dieselbe achsenparallele Links-Spirale
	 * innerhalb von {@code [originX .. originX + fieldWidth - 1] × [originZ .. originZ + fieldLength - 1]}.
	 */
	public static List<MinerCell> buildSpiral(
		int originX,
		int originZ,
		MinerFieldOrientation orientation,
		int fieldWidth,
		int fieldLength,
		int cellSize
	) {
		return buildLeftSpiral(originX, originZ, fieldWidth, fieldLength, cellSize, orientation);
	}

	public static FieldBounds computeFieldBounds(
		int minX,
		int minZ,
		int fieldWidth,
		int fieldLength
	) {
		return new FieldBounds(minX, minX + fieldWidth - 1, minZ, minZ + fieldLength - 1);
	}

	public static FieldBounds computeFieldBounds(
		int originX,
		int originZ,
		MinerFieldOrientation orientation,
		int fieldWidth,
		int fieldLength
	) {
		return computeFieldBounds(originX, originZ, fieldWidth, fieldLength);
	}

	/**
	 * Erzeugt eine kompakte ASCII-Visualisierung des Rasters (Nord = oben/-Z, Süd = unten/+Z,
	 * West = links/-X, Ost = rechts/+X) mit den Besuchsnummern {@code 001..N} und Richtungspfeilen.
	 */
	public static String renderAsciiSpiral(List<MinerCell> cells, int cols, int rows) {
		int[][] order = new int[cols][rows];
		String[][] arrows = new String[cols][rows];
		for (MinerCell c : cells) {
			order[c.gridCol()][c.gridRow()] = c.index() + 1;
			arrows[c.gridCol()][c.gridRow()] = switch (c.heading()) {
				case SOUTH -> "v";
				case EAST -> ">";
				case NORTH -> "^";
				case WEST -> "<";
			};
		}

		StringBuilder sb = new StringBuilder();
		sb.append("N (-Z) oben | S (+Z) unten | W (-X) links | O (+X) rechts\n");
		for (int r = 0; r < rows; r++) {
			for (int c = 0; c < cols; c++) {
				if (c > 0) {
					sb.append(' ');
				}
				sb.append(String.format(Locale.ROOT, "%03d%s", order[c][r], arrows[c][r]));
			}
			if (r < rows - 1) {
				sb.append('\n');
			}
		}
		return sb.toString();
	}

	private static boolean canVisit(int col, int row, int cols, int rows, boolean[][] visited) {
		return col >= 0 && col < cols && row >= 0 && row < rows && !visited[col][row];
	}
}
