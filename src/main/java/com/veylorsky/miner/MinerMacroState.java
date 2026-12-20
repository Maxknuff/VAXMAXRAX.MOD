package com.veylorsky.miner;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.veylorsky.VeylorSkyMod;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Status-Enums, Fortschrittsmodell und lokale JSON-Persistenz für das Miner-Makro
 * ({@code config/veylorsky/miner_progress.json}).
 *
 * Vor jedem Fortsetzen wird streng geprüft, ob Server, Dimension, Feldmaße, Startposition
 * und Spielerabstand noch zum gespeicherten Fortschritt passen.
 */
public final class MinerMacroState {
	public enum MacroStatus {
		IDLE("Bereit"),
		ACTIVE("Aktiv"),
		PAUSED("Pausiert"),
		STOPPED("Beendet"),
		COMPLETED("Abgeschlossen");

		public final String displayName;

		MacroStatus(String displayName) {
			this.displayName = displayName;
		}
	}

	public enum MacroPhase {
		IDLE("Inaktiv"),
		MOVING_TO_START("Bewege zum Startpunkt"),
		MOVING_TO_CELL("Steuere Mittelpunkt an"),
		ALIGNING_DIRECTION("Richte Blickrichtung aus"),
		MINING_CELL("Baue 3×3-Bereich ab"),
		DESCENDING_LAYER("Wechsle Ebene nach unten"),
		VERIFYING_LAYER("Prüfe neue Ebene");

		public final String displayName;

		MacroPhase(String displayName) {
			this.displayName = displayName;
		}
	}

	public static final class ProgressData {
		public double startPlayerX = MinerRoutePlan.VEYLOR_START_X;
		public double startPlayerY = MinerRoutePlan.VEYLOR_START_FOOT_Y;
		public double startPlayerZ = MinerRoutePlan.VEYLOR_START_Z;
		public int firstMiningY = MinerRoutePlan.VEYLOR_FIRST_MINING_Y;
		public int fieldOriginX = MinerSpiralRoute.VEYLOR_MIN_X;
		public int fieldOriginZ = MinerSpiralRoute.VEYLOR_MIN_Z;
		public String orientationName = MinerFieldOrientation.SOUTH.name();
		public int fieldWidth = MinerSpiralRoute.VEYLOR_FIELD_WIDTH;
		public int fieldLength = MinerSpiralRoute.VEYLOR_FIELD_LENGTH;
		public int cellSize = MinerSpiralRoute.VEYLOR_CELL_SIZE;
		public int layerDropBlocks = MinerSpiralRoute.VEYLOR_LAYER_DROP_BLOCKS;
		public int currentLayer = 1;
		public int currentLayerY = MinerRoutePlan.VEYLOR_FIRST_MINING_Y;
		public double currentFootY = MinerRoutePlan.VEYLOR_START_FOOT_Y;
		public int currentCellIndex = 0;
		public int currentRing = 0;
		public int totalCellsPerLayer = 225;
		public Set<Integer> completedCells = new LinkedHashSet<>();
		public double lastSafeX;
		public double lastSafeY;
		public double lastSafeZ;
		public String dimensionId = "";
		public String serverAddress = "";
		public long lastUpdatedMs = 0L;
		public String lastPauseReason = "";

		public int getCompletedCount() {
			return completedCells == null ? 0 : completedCells.size();
		}

		public double getProgressPercent() {
			if (totalCellsPerLayer <= 0) {
				return 0.0;
			}
			return Math.min(100.0, (getCompletedCount() * 100.0) / totalCellsPerLayer);
		}

		public boolean isCompatibleWith(
			double cfgStartX,
			double cfgStartY,
			double cfgStartZ,
			int cfgMiningY,
			int originX,
			int originZ,
			String orientName,
			int width,
			int length,
			int cell,
			int dropBlocks,
			String currentDimension,
			String currentServer
		) {
			if (Math.abs(startPlayerX - cfgStartX) > 0.01
				|| Math.abs(startPlayerY - cfgStartY) > 0.01
				|| Math.abs(startPlayerZ - cfgStartZ) > 0.01
				|| firstMiningY != cfgMiningY) {
				return false;
			}
			if (fieldOriginX != originX || fieldOriginZ != originZ) {
				return false;
			}
			if (fieldWidth != width || fieldLength != length || cellSize != cell || layerDropBlocks != dropBlocks) {
				return false;
			}
			if (orientationName == null || !orientationName.equalsIgnoreCase(orientName)) {
				return false;
			}
			if (dimensionId != null && !dimensionId.isBlank() && currentDimension != null && !dimensionId.equals(currentDimension)) {
				return false;
			}
			if (serverAddress != null && !serverAddress.isBlank() && currentServer != null && !serverAddress.isBlank()
				&& !serverAddress.equalsIgnoreCase(currentServer)) {
				return false;
			}
			return true;
		}

		public void ensureCollections() {
			if (completedCells == null) {
				completedCells = new LinkedHashSet<>();
			}
			if (orientationName == null || orientationName.isBlank()) {
				orientationName = MinerFieldOrientation.SOUTH.name();
			}
			if (layerDropBlocks <= 0) {
				layerDropBlocks = MinerSpiralRoute.VEYLOR_LAYER_DROP_BLOCKS;
			}
			if (dimensionId == null) {
				dimensionId = "";
			}
			if (serverAddress == null) {
				serverAddress = "";
			}
			if (lastPauseReason == null) {
				lastPauseReason = "";
			}
		}
	}

	public static final class ProgressStore {
		private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
		private final Path file;

		public ProgressStore(Path modConfigDir) {
			this.file = modConfigDir.resolve("miner_progress.json");
		}

		public Path getFile() {
			return file;
		}

		public synchronized ProgressData load() {
			if (!Files.exists(file)) {
				return null;
			}
			try {
				String json = Files.readString(file, StandardCharsets.UTF_8);
				ProgressData data = GSON.fromJson(json, ProgressData.class);
				if (data != null) {
					data.ensureCollections();
				}
				return data;
			} catch (Exception e) {
				VeylorSkyMod.LOGGER.warn("Miner-Fortschritt konnte nicht geladen werden: {}", e.getMessage());
				return null;
			}
		}

		public synchronized void save(ProgressData data) {
			if (data == null) {
				return;
			}
			try {
				data.ensureCollections();
				data.lastUpdatedMs = System.currentTimeMillis();
				Files.createDirectories(file.getParent());
				Files.writeString(file, GSON.toJson(data), StandardCharsets.UTF_8);
			} catch (IOException e) {
				VeylorSkyMod.LOGGER.warn("Miner-Fortschritt konnte nicht gespeichert werden: {}", e.getMessage());
			}
		}

		public synchronized void delete() {
			try {
				Files.deleteIfExists(file);
			} catch (IOException e) {
				VeylorSkyMod.LOGGER.warn("Miner-Fortschritt konnte nicht gelöscht werden: {}", e.getMessage());
			}
		}
	}

	private MinerMacroState() {
	}
}
