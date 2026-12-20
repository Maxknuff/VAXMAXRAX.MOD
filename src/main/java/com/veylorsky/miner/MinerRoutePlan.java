package com.veylorsky.miner;

import com.veylorsky.config.ModConfig;

import java.util.List;

/**
 * Unveränderlicher Routen- und Startpunkt-Plan für das Miner-Makro.
 *
 * Wichtiges Grundprinzip:
 * - Die aktuelle Spielerposition definiert NIEMALS den Feldursprung, die Startkoordinate oder die Route.
 * - Spieler-Fußhöhe ({@code playerFootY}, Standard 85) und Block-Abbauhöhe ({@code miningY}, Standard 84)
 *   sind strikt getrennt gespeichert.
 * - Jede Bewegung erfolgt ausschließlich über die festen Mittelpunkt-Wegpunkte der 3×3-Bereiche
 *   im Abstand von exakt 3 Blöcken mit geraden Linien und 90°-Linksdrehungen.
 */
public final class MinerRoutePlan {
	public static final double VEYLOR_START_X = 1537.5;
	public static final double VEYLOR_START_FOOT_Y = 85.0;
	public static final double VEYLOR_START_Z = 1.5;
	public static final int VEYLOR_FIRST_MINING_Y = 84;

	public record StartPoint(
		double playerX,
		double playerFootY,
		double playerZ,
		int miningY,
		MinerFieldOrientation direction
	) {
		public StartPoint withLayerDrop(int dropBlocks) {
			return new StartPoint(playerX, playerFootY - dropBlocks, playerZ, miningY - dropBlocks, direction);
		}
	}

	public record LayerHeights(int layerNumber, int miningY, double playerFootY) {
		public LayerHeights nextLayer(int dropBlocks) {
			return new LayerHeights(layerNumber + 1, miningY - dropBlocks, playerFootY - dropBlocks);
		}
	}

	public record ApproachInfo(double deltaX, double deltaY, double deltaZ, double horizontalDistance) {
	}

	private final StartPoint startPoint;
	private final MinerSpiralRoute.FieldBounds bounds;
	private final int fieldWidth;
	private final int fieldLength;
	private final int cellSize;
	private final int layerDropBlocks;
	private final List<MinerSpiralRoute.MinerCell> cells;

	public MinerRoutePlan(
		StartPoint startPoint,
		int fieldMinX,
		int fieldMinZ,
		int fieldWidth,
		int fieldLength,
		int cellSize,
		int layerDropBlocks
	) {
		if (!MinerSpiralRoute.isValidConfiguration(fieldWidth, fieldLength, cellSize)) {
			throw new IllegalArgumentException(
				"Ungültige Miner-Feldkonfiguration: width=" + fieldWidth + ", length=" + fieldLength + ", cellSize=" + cellSize
			);
		}
		this.startPoint = startPoint;
		this.fieldWidth = fieldWidth;
		this.fieldLength = fieldLength;
		this.cellSize = cellSize;
		this.layerDropBlocks = Math.max(1, layerDropBlocks);
		this.bounds = MinerSpiralRoute.computeFieldBounds(fieldMinX, fieldMinZ, fieldWidth, fieldLength);
		this.cells = MinerSpiralRoute.buildLeftSpiral(
			fieldMinX, fieldMinZ, fieldWidth, fieldLength, cellSize, startPoint.direction()
		);
	}

	public static MinerRoutePlan createVeylorDefault() {
		return new MinerRoutePlan(
			new StartPoint(
				VEYLOR_START_X,
				VEYLOR_START_FOOT_Y,
				VEYLOR_START_Z,
				VEYLOR_FIRST_MINING_Y,
				MinerSpiralRoute.VEYLOR_START_DIRECTION
			),
			MinerSpiralRoute.VEYLOR_MIN_X,
			MinerSpiralRoute.VEYLOR_MIN_Z,
			MinerSpiralRoute.VEYLOR_FIELD_WIDTH,
			MinerSpiralRoute.VEYLOR_FIELD_LENGTH,
			MinerSpiralRoute.VEYLOR_CELL_SIZE,
			MinerSpiralRoute.VEYLOR_LAYER_DROP_BLOCKS
		);
	}

	/**
	 * Erstellt den Plan ausschließlich aus den fest gespeicherten Konfigurationswerten
	 * (verwendet niemals die aktuelle Spielerposition als Ursprung).
	 */
	public static MinerRoutePlan createFromConfig(ModConfig cfg) {
		MinerFieldOrientation dir = MinerFieldOrientation.fromNameOrDefault(cfg.minerOrientation);
		StartPoint sp = new StartPoint(
			cfg.minerStartX,
			cfg.minerStartY,
			cfg.minerStartZ,
			cfg.minerMiningY,
			dir
		);
		return new MinerRoutePlan(
			sp,
			cfg.minerOriginX,
			cfg.minerOriginZ,
			cfg.minerFieldWidth,
			cfg.minerFieldLength,
			cfg.minerCellSize,
			cfg.minerLayerDropBlocks
		);
	}

	/**
	 * Berechnet ausschließlich die Anfahrtsstrecke vom aktuellen Spielerstandort zum festen Startpunkt,
	 * ohne Startpunkt, Feldgrenzen oder Route zu verändern.
	 */
	public ApproachInfo computeApproachFrom(double currentPlayerX, double currentPlayerY, double currentPlayerZ) {
		double dx = startPoint.playerX() - currentPlayerX;
		double dy = startPoint.playerFootY() - currentPlayerY;
		double dz = startPoint.playerZ() - currentPlayerZ;
		double horiz = Math.sqrt(dx * dx + dz * dz);
		return new ApproachInfo(dx, dy, dz, horiz);
	}

	public LayerHeights heightsForLayer(int layerNumber) {
		int n = Math.max(1, layerNumber);
		int offset = (n - 1) * layerDropBlocks;
		return new LayerHeights(n, startPoint.miningY() - offset, startPoint.playerFootY() - offset);
	}

	public StartPoint getStartPoint() {
		return startPoint;
	}

	public MinerSpiralRoute.FieldBounds getBounds() {
		return bounds;
	}

	public int getFieldWidth() {
		return fieldWidth;
	}

	public int getFieldLength() {
		return fieldLength;
	}

	public int getCellSize() {
		return cellSize;
	}

	public int getLayerDropBlocks() {
		return layerDropBlocks;
	}

	public List<MinerSpiralRoute.MinerCell> getCells() {
		return cells;
	}

	public MinerSpiralRoute.MinerCell getFirstCell() {
		return cells.get(0);
	}
}
