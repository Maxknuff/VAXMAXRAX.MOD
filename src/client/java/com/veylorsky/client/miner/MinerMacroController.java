package com.veylorsky.client.miner;

import com.mojang.blaze3d.platform.InputConstants;
import com.veylorsky.VeylorSkyMod;
import com.veylorsky.client.core.VeylorServerDetector;
import com.veylorsky.config.ConfigManager;
import com.veylorsky.config.ModConfig;
import com.veylorsky.miner.MinerFieldOrientation;
import com.veylorsky.miner.MinerMacroState;
import com.veylorsky.miner.MinerMacroState.MacroPhase;
import com.veylorsky.miner.MinerMacroState.MacroStatus;
import com.veylorsky.miner.MinerMacroState.ProgressData;
import com.veylorsky.miner.MinerMacroState.ProgressStore;
import com.veylorsky.miner.MinerSpiralRoute;
import com.veylorsky.miner.MinerSpiralRoute.FieldBounds;
import com.veylorsky.miner.MinerSpiralRoute.MinerCell;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * Kontrolliert das konfigurierbare automatische Miner-Makro für den Veylor-Miner-Bereich
 * (Exakte Grenzen: X=1536..1580, Z=0..44, 45×45-Feld in 3×3-Abbauflächen = 15×15 = 225 Bereiche
 * als deterministische Links-Spirale mit 90°-Linksdrehungen und Y-3-Ebenenwechsel).
 *
 * Grundsätze:
 * - Verwendet ausschließlich reguläre Minecraft-Spielereingaben (`KeyMapping.setDown` + Blickrichtung),
 *   keinerlei manipulierte Serverpakete und keinerlei Anti-Cheat-Umgehung.
 * - Pausiert sofort kontrolliert bei Tod, Disconnect, Menü-Öffnung, Server-Lag, Feldverlassen,
 *   unerwartetem Teleport, Abbau-Stillstand, fehlendem Untergrund oder manuellem Spielereingriff.
 * - Speichert Fortschritt lokal in {@code config/veylorsky/miner_progress.json} und prüft
 *   vor dem Fortsetzen strikt die Kompatibilität mit der aktuellen Spielsituation.
 */
public final class MinerMacroController {
	private static final float MAX_TURN_STEP_DEG = 18.0f;
	private static final float AIM_TOLERANCE_DEG = 14.0f;
	private static final float MANUAL_LOOK_INTERRUPT_DEG = 12.0f;
	private static final double UNEXPECTED_JUMP_DIST_SQR = 3.5 * 3.5;
	private static final long SERVER_LAG_GAP_MS = 1_500L;
	private static final double MINE_REACH_MAX_3D = 4.45;
	private static final int MOVE_STUCK_LIMIT_TICKS = 80;

	private static MinerMacroController instance;

	private final ProgressStore progressStore;
	private ProgressData progress;
	private MacroStatus status = MacroStatus.IDLE;
	private MacroPhase phase = MacroPhase.IDLE;
	private String statusMessage = "Bereit";

	private List<MinerCell> currentRoute = List.of();
	private FieldBounds currentBounds = null;

	// Laufzeit-Zustand
	private int stepCooldownTicks = 0;
	private int verifyLayerTicks = 0;
	private int ticksWithoutBreak = 0;
	private int lastCellRemainingBlocks = -1;
	private int lastCellTrackedIndex = -1;
	private BlockPos currentTargetBlock = null;

	private int moveStuckTicks = 0;
	private double lastMoveCheckX = 0.0;
	private double lastMoveCheckZ = 0.0;

	private boolean hasLastTickState = false;
	private double lastTickX = 0.0;
	private double lastTickY = 0.0;
	private double lastTickZ = 0.0;
	private long lastTickWallMs = 0L;

	private boolean commandedLookActive = false;
	private float lastCommandedYaw = 0.0f;
	private float lastCommandedPitch = 0.0f;

	private boolean macroHoldingUp = false;
	private boolean macroHoldingDown = false;
	private boolean macroHoldingLeft = false;
	private boolean macroHoldingRight = false;
	private boolean macroHoldingShift = false;
	private boolean macroHoldingAttack = false;

	private MinerMacroController() {
		this.progressStore = new ProgressStore(ConfigManager.getInstance().getModConfigDir());
		this.progress = progressStore.load();
		if (this.progress != null && this.progress.getCompletedCount() > 0) {
			this.status = MacroStatus.PAUSED;
			this.statusMessage = this.progress.lastPauseReason.isBlank()
				? "Gespeicherter Fortschritt geladen"
				: this.progress.lastPauseReason;
		}
	}

	public static synchronized MinerMacroController getInstance() {
		if (instance == null) {
			instance = new MinerMacroController();
		}
		return instance;
	}

	// --- Öffentliche Steuerung ---

	public synchronized void applyVeylorPresetFromPlayer(Minecraft mc) {
		ModConfig cfg = ConfigManager.getInstance().getConfig();
		cfg.minerOriginX = MinerSpiralRoute.VEYLOR_MIN_X;
		cfg.minerOriginZ = MinerSpiralRoute.VEYLOR_MIN_Z;
		cfg.minerFieldWidth = MinerSpiralRoute.VEYLOR_FIELD_WIDTH;
		cfg.minerFieldLength = MinerSpiralRoute.VEYLOR_FIELD_LENGTH;
		cfg.minerCellSize = MinerSpiralRoute.VEYLOR_CELL_SIZE;
		cfg.minerLayerDropBlocks = MinerSpiralRoute.VEYLOR_LAYER_DROP_BLOCKS;
		cfg.minerOrientation = MinerSpiralRoute.VEYLOR_START_DIRECTION.name();
		if (mc != null && mc.player != null) {
			cfg.minerOriginY = mc.player.blockPosition().getY() - 1;
		}
		cfg.minerStartSet = true;
		ConfigManager.getInstance().save();

		sendFeedback(mc, "§b[VeylorSky Miner] §aVeylor-Feld geladen: §fX: "
			+ MinerSpiralRoute.VEYLOR_MIN_X + "–" + MinerSpiralRoute.VEYLOR_MAX_X
			+ ", Z: " + MinerSpiralRoute.VEYLOR_MIN_Z + "–" + MinerSpiralRoute.VEYLOR_MAX_Z
			+ ", Y: " + cfg.minerOriginY
			+ " §7(Links-Spirale, Start: " + MinerSpiralRoute.VEYLOR_START_DIRECTION.displayName + ", Y-" + cfg.minerLayerDropBlocks + ")");
	}

	public synchronized void setStartPositionFromPlayer(Minecraft mc) {
		if (mc == null || mc.player == null) {
			return;
		}
		ModConfig cfg = ConfigManager.getInstance().getConfig();
		BlockPos feetPos = mc.player.blockPosition();
		MinerFieldOrientation orient = MinerFieldOrientation.fromYaw(mc.player.getYRot());
		cfg.minerOriginX = feetPos.getX();
		// Der Spieler steht auf der ersten abzubauenden Ebene -> Ziel-Blockebene liegt 1 Block unter den Füßen
		cfg.minerOriginY = feetPos.getY() - 1;
		cfg.minerOriginZ = feetPos.getZ();
		cfg.minerOrientation = orient.name();
		cfg.minerStartSet = true;
		ConfigManager.getInstance().save();

		sendFeedback(mc, "§b[VeylorSky Miner] §aStartposition gesetzt: §f"
			+ cfg.minerOriginX + ", " + cfg.minerOriginY + ", " + cfg.minerOriginZ
			+ " §7(Richtung: §b" + orient.displayName + "§7)");
	}

	public synchronized void setOrientationFromPlayerLook(Minecraft mc) {
		if (mc == null || mc.player == null) {
			return;
		}
		ModConfig cfg = ConfigManager.getInstance().getConfig();
		MinerFieldOrientation orient = MinerFieldOrientation.fromYaw(mc.player.getYRot());
		cfg.minerOrientation = orient.name();
		ConfigManager.getInstance().save();
		sendFeedback(mc, "§b[VeylorSky Miner] §aAusrichtung gesetzt: §b" + orient.displayName);
	}

	public synchronized boolean start(Minecraft mc) {
		ModConfig cfg = ConfigManager.getInstance().getConfig();
		if (!cfg.modEnabled || !cfg.minerMacroEnabled) {
			sendFeedback(mc, "§b[VeylorSky Miner] §cMiner-Makro ist in den Einstellungen deaktiviert.");
			return false;
		}
		if (mc == null || mc.player == null || mc.level == null) {
			sendFeedback(mc, "§b[VeylorSky Miner] §cKein aktives Spiel / Welt geladen.");
			return false;
		}
		if (!mc.player.isAlive()) {
			pause(mc, "Spieler ist nicht am Leben");
			return false;
		}
		if (!MinerSpiralRoute.isValidConfiguration(cfg.minerFieldWidth, cfg.minerFieldLength, cfg.minerCellSize)) {
			status = MacroStatus.PAUSED;
			statusMessage = "Ungültige Feldmaße (" + cfg.minerFieldWidth + "x" + cfg.minerFieldLength + " / " + cfg.minerCellSize + ")";
			sendFeedback(mc, "§b[VeylorSky Miner] §c" + statusMessage);
			return false;
		}
		if (!cfg.minerStartSet) {
			setStartPositionFromPlayer(mc);
		}

		MinerFieldOrientation orient = MinerFieldOrientation.fromNameOrDefault(cfg.minerOrientation);
		currentRoute = MinerSpiralRoute.buildLeftSpiral(
			cfg.minerOriginX, cfg.minerOriginZ,
			cfg.minerFieldWidth, cfg.minerFieldLength, cfg.minerCellSize, orient
		);
		currentBounds = MinerSpiralRoute.computeFieldBounds(
			cfg.minerOriginX, cfg.minerOriginZ,
			cfg.minerFieldWidth, cfg.minerFieldLength
		);

		if (!currentBounds.contains(mc.player.getX(), mc.player.getZ(), cfg.minerSafeBoundsMargin)) {
			status = MacroStatus.PAUSED;
			statusMessage = "Spieler steht außerhalb des Miner-Feldes (X: "
				+ currentBounds.minX() + "–" + currentBounds.maxX()
				+ ", Z: " + currentBounds.minZ() + "–" + currentBounds.maxZ() + ")";
			sendFeedback(mc, "§b[VeylorSky Miner] §c" + statusMessage);
			return false;
		}

		progress = new ProgressData();
		progress.fieldOriginX = cfg.minerOriginX;
		progress.fieldOriginY = cfg.minerOriginY;
		progress.fieldOriginZ = cfg.minerOriginZ;
		progress.orientationName = orient.name();
		progress.fieldWidth = cfg.minerFieldWidth;
		progress.fieldLength = cfg.minerFieldLength;
		progress.cellSize = cfg.minerCellSize;
		progress.layerDropBlocks = cfg.minerLayerDropBlocks;
		progress.currentLayer = 1;
		progress.currentLayerY = cfg.minerOriginY;
		progress.currentCellIndex = 0;
		progress.currentRing = currentRoute.isEmpty() ? 0 : currentRoute.get(0).ring();
		progress.totalCellsPerLayer = currentRoute.size();
		progress.lastSafeX = mc.player.getX();
		progress.lastSafeY = mc.player.getY();
		progress.lastSafeZ = mc.player.getZ();
		progress.dimensionId = mc.level.dimension().toString();
		progress.serverAddress = currentServerTag();
		progress.lastPauseReason = "";
		progressStore.save(progress);

		resetRuntimeCounters(mc);
		status = MacroStatus.ACTIVE;
		phase = MacroPhase.MOVING_TO_CELL;
		statusMessage = "Ebene 1 gestartet (Links-Spirale, 0 / " + currentRoute.size() + ")";
		sendFeedback(mc, "§b[VeylorSky Miner] §aGestartet: §f" + cfg.minerFieldWidth + "×" + cfg.minerFieldLength
			+ " (" + currentRoute.size() + " Bereiche, Start: " + orient.displayName + ", Y-" + cfg.minerLayerDropBlocks + ")");
		return true;
	}

	public synchronized boolean resume(Minecraft mc) {
		ModConfig cfg = ConfigManager.getInstance().getConfig();
		if (!cfg.modEnabled || !cfg.minerMacroEnabled) {
			sendFeedback(mc, "§b[VeylorSky Miner] §cMiner-Makro ist deaktiviert.");
			return false;
		}
		if (mc == null || mc.player == null || mc.level == null) {
			return false;
		}
		if (progress == null) {
			progress = progressStore.load();
		}
		if (progress == null || progress.totalCellsPerLayer <= 0) {
			sendFeedback(mc, "§b[VeylorSky Miner] §eKein gespeicherter Fortschritt vorhanden — starte neu.");
			return start(mc);
		}
		if (!mc.player.isAlive()) {
			sendFeedback(mc, "§b[VeylorSky Miner] §cFortsetzen nicht möglich: Spieler ist tot.");
			return false;
		}

		// Strenge Kompatibilitätsprüfung vor dem blinden Fortsetzen
		String curDim = mc.level.dimension().toString();
		String curSrv = currentServerTag();
		if (!progress.isCompatibleWith(
			cfg.minerOriginX, cfg.minerOriginY, cfg.minerOriginZ,
			cfg.minerOrientation, cfg.minerFieldWidth, cfg.minerFieldLength, cfg.minerCellSize,
			curDim, curSrv
		)) {
			status = MacroStatus.PAUSED;
			statusMessage = "Gespeicherter Fortschritt passt nicht zur aktuellen Position/Konfiguration!";
			sendFeedback(mc, "§b[VeylorSky Miner] §c" + statusMessage + " Bitte Startposition prüfen oder Fortschritt zurücksetzen.");
			return false;
		}

		MinerFieldOrientation orient = MinerFieldOrientation.fromNameOrDefault(progress.orientationName);
		currentRoute = MinerSpiralRoute.buildLeftSpiral(
			progress.fieldOriginX, progress.fieldOriginZ,
			progress.fieldWidth, progress.fieldLength, progress.cellSize, orient
		);
		currentBounds = MinerSpiralRoute.computeFieldBounds(
			progress.fieldOriginX, progress.fieldOriginZ,
			progress.fieldWidth, progress.fieldLength
		);

		if (!currentBounds.contains(mc.player.getX(), mc.player.getZ(), cfg.minerSafeBoundsMargin)) {
			status = MacroStatus.PAUSED;
			statusMessage = "Spieler steht außerhalb des gespeicherten Miner-Feldes";
			sendFeedback(mc, "§b[VeylorSky Miner] §c" + statusMessage);
			return false;
		}
		if (Math.abs(mc.player.getY() - (progress.currentLayerY + 1.0)) > 4.0) {
			status = MacroStatus.PAUSED;
			statusMessage = "Höhe (Y) weicht stark von Ebene " + progress.currentLayer + " ab (erwartet ~Y=" + (progress.currentLayerY + 1) + ")";
			sendFeedback(mc, "§b[VeylorSky Miner] §c" + statusMessage);
			return false;
		}

		resetRuntimeCounters(mc);
		advanceIndexToNextIncomplete();
		progress.lastPauseReason = "";
		status = MacroStatus.ACTIVE;
		phase = (progress.currentCellIndex >= currentRoute.size()) ? MacroPhase.DESCENDING_LAYER : MacroPhase.MOVING_TO_CELL;
		statusMessage = "Fortgesetzt ab Bereich " + Math.min(currentRoute.size(), progress.currentCellIndex + 1);
		sendFeedback(mc, "§b[VeylorSky Miner] §aFortgesetzt: Ebene §f" + progress.currentLayer
			+ " §7(" + progress.getCompletedCount() + " / " + currentRoute.size() + ")");
		return true;
	}

	public synchronized void pause(Minecraft mc, String reason) {
		releaseAllKeys(mc);
		if (status == MacroStatus.ACTIVE) {
			status = MacroStatus.PAUSED;
		} else if (status == MacroStatus.IDLE && reason != null && !reason.isBlank()) {
			status = MacroStatus.PAUSED;
		}
		phase = MacroPhase.IDLE;
		statusMessage = (reason == null || reason.isBlank()) ? "Manuell pausiert" : reason;
		if (progress != null) {
			progress.lastPauseReason = statusMessage;
			if (mc != null && mc.player != null) {
				progress.lastSafeX = mc.player.getX();
				progress.lastSafeY = mc.player.getY();
				progress.lastSafeZ = mc.player.getZ();
			}
			progressStore.save(progress);
		}
		commandedLookActive = false;
		hasLastTickState = false;
		if (mc != null && mc.player != null) {
			mc.player.sendOverlayMessage(Component.literal("§b[Miner] §ePausiert: §f" + statusMessage));
			VeylorSkyMod.LOGGER.info("[MinerMacro] Pausiert: {}", statusMessage);
		}
	}

	public synchronized void emergencyStop(Minecraft mc, String reason) {
		releaseAllKeys(mc);
		if (mc != null && mc.gameMode != null) {
			mc.gameMode.stopDestroyBlock();
		}
		status = MacroStatus.STOPPED;
		phase = MacroPhase.IDLE;
		statusMessage = (reason == null || reason.isBlank()) ? "Not-Aus ausgelöst" : reason;
		if (progress != null) {
			progress.lastPauseReason = statusMessage;
			progressStore.save(progress);
		}
		commandedLookActive = false;
		hasLastTickState = false;
		if (mc != null && mc.player != null) {
			sendFeedback(mc, "§b[VeylorSky Miner] §cSTOPP: §f" + statusMessage);
		}
	}

	public synchronized void togglePauseOrStart(Minecraft mc) {
		if (status == MacroStatus.ACTIVE) {
			pause(mc, "Manuell pausiert (Hotkey)");
		} else if (status == MacroStatus.PAUSED && progress != null && progress.getCompletedCount() < progress.totalCellsPerLayer) {
			resume(mc);
		} else {
			start(mc);
		}
	}

	public synchronized void resetProgress(Minecraft mc) {
		releaseAllKeys(mc);
		status = MacroStatus.IDLE;
		phase = MacroPhase.IDLE;
		statusMessage = "Fortschritt zurückgesetzt";
		progress = null;
		currentRoute = List.of();
		currentBounds = null;
		commandedLookActive = false;
		hasLastTickState = false;
		progressStore.delete();
		if (mc != null && mc.player != null) {
			sendFeedback(mc, "§b[VeylorSky Miner] §eFortschritt gelöscht.");
		}
	}

	public synchronized void onDisconnect() {
		if (status == MacroStatus.ACTIVE) {
			pause(Minecraft.getInstance(), "Verbindung getrennt");
		} else {
			releaseAllKeys(Minecraft.getInstance());
		}
		hasLastTickState = false;
		commandedLookActive = false;
	}

	// --- Tick-Ausführung ---

	public synchronized void onClientTick(Minecraft mc) {
		if (status != MacroStatus.ACTIVE) {
			return;
		}
		ModConfig cfg = ConfigManager.getInstance().getConfig();
		if (!cfg.modEnabled || !cfg.minerMacroEnabled) {
			pause(mc, "Makro in Einstellungen deaktiviert");
			return;
		}
		if (mc == null || mc.player == null || mc.level == null || mc.gameMode == null) {
			pause(mc, "Welt/Verbindung nicht verfügbar");
			return;
		}
		LocalPlayer player = mc.player;
		ClientLevel level = mc.level;

		// Sicherheits- & Fehlerprüfungen
		if (!player.isAlive() || player.getHealth() <= 0.0f) {
			pause(mc, "Spieler gestorben");
			return;
		}
		if (mc.gui != null && mc.gui.screen() != null) {
			pause(mc, "Menü geöffnet — Makro sicher pausiert");
			return;
		}
		if (!mc.isWindowActive()) {
			pause(mc, "Spielfenster nicht im Fokus");
			return;
		}

		long nowMs = System.currentTimeMillis();
		if (hasLastTickState) {
			if (cfg.minerAutoPauseOnProblem && (nowMs - lastTickWallMs) > SERVER_LAG_GAP_MS) {
				pause(mc, "Server-/Client-Lag erkannt");
				return;
			}
			double dx = player.getX() - lastTickX;
			double dy = player.getY() - lastTickY;
			double dz = player.getZ() - lastTickZ;
			if (cfg.minerAutoPauseOnProblem && (dx * dx + dy * dy + dz * dz) > UNEXPECTED_JUMP_DIST_SQR) {
				pause(mc, "Unerwartete Positionsänderung / Teleport erkannt");
				return;
			}
		}

		if (progress != null && !progress.dimensionId.isBlank() && !progress.dimensionId.equals(level.dimension().toString())) {
			pause(mc, "Dimension gewechselt");
			return;
		}
		if (currentBounds != null && !currentBounds.contains(player.getX(), player.getZ(), cfg.minerSafeBoundsMargin)) {
			pause(mc, "Spieler hat das Miner-Feld verlassen");
			return;
		}
		if (detectManualIntervention(mc, player)) {
			pause(mc, "Manueller Spielereingriff erkannt");
			return;
		}

		// Tick-Referenzwerte aktualisieren
		lastTickX = player.getX();
		lastTickY = player.getY();
		lastTickZ = player.getZ();
		lastTickWallMs = nowMs;
		hasLastTickState = true;

		if (stepCooldownTicks > 0) {
			stepCooldownTicks--;
			return;
		}

		if (currentRoute.isEmpty() || progress == null) {
			pause(mc, "Route nicht initialisiert");
			return;
		}

		switch (phase) {
			case DESCENDING_LAYER -> tickDescendingLayer(mc, player, level, cfg);
			case VERIFYING_LAYER -> tickVerifyingLayer(mc, player, level, cfg);
			default -> tickActiveCell(mc, player, level, cfg);
		}

		// Aktuelle Blickrichtung als vom Makro gesetzte Referenz merken
		lastCommandedYaw = player.getYRot();
		lastCommandedPitch = player.getXRot();
		commandedLookActive = true;
	}

	private void tickActiveCell(Minecraft mc, LocalPlayer player, ClientLevel level, ModConfig cfg) {
		advanceIndexToNextIncomplete();
		if (progress.currentCellIndex >= currentRoute.size()) {
			handleLayerCompleted(mc, player, cfg);
			return;
		}

		MinerCell cell = currentRoute.get(progress.currentCellIndex);
		progress.currentRing = cell.ring();
		int y = progress.currentLayerY;
		BlockPos nextBlock = selectTargetBlockInCell(level, cell, y, player);
		int remaining = countBreakableBlocksInCell(level, cell, y);

		if (remaining == 0 || nextBlock == null) {
			markCellComplete(mc, player, cell.index(), cfg);
			return;
		}

		// Fortschritts- & Stillstandsüberwachung pro Zelle
		if (lastCellTrackedIndex != cell.index()) {
			lastCellTrackedIndex = cell.index();
			lastCellRemainingBlocks = remaining;
			ticksWithoutBreak = 0;
			currentTargetBlock = nextBlock;
		} else if (remaining < lastCellRemainingBlocks) {
			lastCellRemainingBlocks = remaining;
			ticksWithoutBreak = 0;
		} else {
			ticksWithoutBreak++;
		}
		currentTargetBlock = nextBlock;

		if (cfg.minerAutoPauseOnProblem && ticksWithoutBreak >= cfg.minerMineTimeoutTicks) {
			pause(mc, "Abbau in Bereich " + (cell.index() + 1) + " schreitet nicht voran (Stillstand/Lag)");
			return;
		}

		double targetX = nextBlock.getX() + 0.5;
		double targetY = nextBlock.getY() + (player.getEyeY() > nextBlock.getY() + 1.0 ? 0.85 : 0.5);
		double targetZ = nextBlock.getZ() + 0.5;

		double dx = targetX - player.getX();
		double dy = targetY - player.getEyeY();
		double dz = targetZ - player.getZ();
		double dist3d = Math.sqrt(dx * dx + dy * dy + dz * dz);

		if (dist3d > MINE_REACH_MAX_3D) {
			// Sicher in Reichweite bewegen
			phase = MacroPhase.MOVING_TO_CELL;
			setMacroKey(mc.options.keyAttack, false, KeySlot.ATTACK);
			moveSafelyToward(mc, player, level, targetX, targetZ, y);
		} else {
			// In Reichweite: stehen bleiben, exakt zielen und regulär abbauen
			phase = MacroPhase.MINING_CELL;
			setMacroKey(mc.options.keyUp, false, KeySlot.UP);
			setMacroKey(mc.options.keyDown, false, KeySlot.DOWN);
			setMacroKey(mc.options.keyLeft, false, KeySlot.LEFT);
			setMacroKey(mc.options.keyRight, false, KeySlot.RIGHT);
			moveStuckTicks = 0;

			// Sneaken, falls der Spieler direkt über einem Lochrand steht
			boolean supportBelow = hasSolidSupport(level, BlockPos.containing(player.getX(), player.getY() - 0.5, player.getZ()));
			setMacroKey(mc.options.keyShift, !supportBelow, KeySlot.SHIFT);

			float[] angles = computeYawPitch(player.getX(), player.getEyeY(), player.getZ(), targetX, targetY, targetZ);
			boolean aimed = smoothLookToward(player, angles[0], angles[1]);
			if (aimed) {
				setMacroKey(mc.options.keyAttack, true, KeySlot.ATTACK);
			} else {
				setMacroKey(mc.options.keyAttack, false, KeySlot.ATTACK);
			}
		}

		String turnInfo = cell.turnKind() == MinerSpiralRoute.TurnKind.TURN_LEFT_90
			? "90° Links → " + cell.heading().displayName
			: cell.turnKind().displayName + " (" + cell.heading().displayName + ")";
		statusMessage = "Ebene " + progress.currentLayer + " • Bereich " + (cell.index() + 1) + " / " + currentRoute.size()
			+ " • " + turnInfo;
	}

	private void handleLayerCompleted(Minecraft mc, LocalPlayer player, ModConfig cfg) {
		// Verifiziere gegen den tatsächlichen Weltzustand, dass in keinem geladenen Bereich Restblöcke fehlen
		if (mc != null && mc.level != null) {
			int incompleteIdx = findFirstIncompleteLoadedCell(mc.level, progress.currentLayerY);
			if (incompleteIdx >= 0) {
				progress.completedCells.remove(incompleteIdx);
				progress.currentCellIndex = incompleteIdx;
				progress.currentRing = currentRoute.get(incompleteIdx).ring();
				progressStore.save(progress);
				phase = MacroPhase.MOVING_TO_CELL;
				statusMessage = "Restblöcke in Bereich " + (incompleteIdx + 1) + " gefunden — arbeite nach";
				return;
			}
		}

		releaseAllKeys(mc);
		if (!cfg.minerAutoDescend) {
			status = MacroStatus.COMPLETED;
			phase = MacroPhase.IDLE;
			statusMessage = "Ebene " + progress.currentLayer + " vollständig abgebaut!";
			progressStore.save(progress);
			sendFeedback(mc, "§b[VeylorSky Miner] §a" + statusMessage);
			return;
		}
		if (cfg.minerMaxLayers > 0 && progress.currentLayer >= cfg.minerMaxLayers) {
			status = MacroStatus.COMPLETED;
			phase = MacroPhase.IDLE;
			statusMessage = "Maximale Ebenenanzahl (" + cfg.minerMaxLayers + ") erreicht!";
			progressStore.save(progress);
			sendFeedback(mc, "§b[VeylorSky Miner] §a" + statusMessage);
			return;
		}
		int dropBlocks = Math.max(1, cfg.minerLayerDropBlocks);
		phase = MacroPhase.DESCENDING_LAYER;
		verifyLayerTicks = 0;
		statusMessage = "Ebene " + progress.currentLayer + " fertig — wechsle " + dropBlocks + " Blöcke nach unten (Y-" + dropBlocks + ")...";
		progressStore.save(progress);
	}

	private void tickDescendingLayer(Minecraft mc, LocalPlayer player, ClientLevel level, ModConfig cfg) {
		setMacroKey(mc.options.keyAttack, false, KeySlot.ATTACK);
		setMacroKey(mc.options.keyShift, true, KeySlot.SHIFT);

		int dropBlocks = Math.max(1, cfg.minerLayerDropBlocks);
		int targetLayerY = progress.currentLayerY - dropBlocks;
		int landingFeetY = targetLayerY + 1;

		// Sichere Landeposition prüfen (Fuß- und Kopfposition frei, fester nicht-flüssiger Boden darunter)
		BlockPos landingFeet = BlockPos.containing(player.getX(), landingFeetY, player.getZ());
		BlockPos groundUnder = landingFeet.below();
		if (!isSafeLandingColumn(level, landingFeet, groundUnder)) {
			// Alternativ erste Startzelle der nächsten Runde innerhalb der unveränderten X/Z-Grenzen prüfen
			MinerCell firstNext = currentRoute.get(0);
			BlockPos altFeet = new BlockPos(firstNext.centerX(), landingFeetY, firstNext.centerZ());
			if (!isSafeLandingColumn(level, altFeet, altFeet.below())) {
				pause(mc, "Ziel-Ebene Y=" + targetLayerY + " (Y-" + dropBlocks + ") nicht sicher erreichbar (blockiert/Void/Flüssigkeit)");
				return;
			}
			// Sicher zur Landeposition gehen (X/Z bleiben strikt innerhalb der Feldgrenzen)
			moveSafelyToward(mc, player, level, altFeet.getX() + 0.5, altFeet.getZ() + 0.5, targetLayerY);
			return;
		}

		setMacroKey(mc.options.keyUp, false, KeySlot.UP);
		setMacroKey(mc.options.keyDown, false, KeySlot.DOWN);
		setMacroKey(mc.options.keyLeft, false, KeySlot.LEFT);
		setMacroKey(mc.options.keyRight, false, KeySlot.RIGHT);

		// Prüfen, ob Spieler kontrolliert auf der neuen Ebene (Y - dropBlocks) steht
		if (Math.abs(player.getY() - landingFeetY) <= 0.65 && player.onGround()) {
			phase = MacroPhase.VERIFYING_LAYER;
			verifyLayerTicks = Math.max(4, cfg.minerStepDelayTicks * 2);
		} else if (player.getY() < landingFeetY - 1.5) {
			pause(mc, "Unerwartetes Fallen beim Ebenenwechsel (Y-" + dropBlocks + ") erkannt");
		} else {
			statusMessage = "Senke sicher um " + dropBlocks + " Blöcke auf Ebene " + (progress.currentLayer + 1) + " (Y=" + targetLayerY + ") ab...";
		}
	}

	private void tickVerifyingLayer(Minecraft mc, LocalPlayer player, ClientLevel level, ModConfig cfg) {
		releaseMovementKeepShift(mc);
		if (verifyLayerTicks > 0) {
			verifyLayerTicks--;
			return;
		}

		int dropBlocks = Math.max(1, cfg.minerLayerDropBlocks);
		int expectedLayerY = progress.currentLayerY - dropBlocks;
		BlockPos feet = player.blockPosition();
		if (!hasSolidSupport(level, feet.below())) {
			pause(mc, "Kein sicherer Boden unter neuer Ebene (Y=" + expectedLayerY + ")");
			return;
		}
		if (currentBounds != null && !currentBounds.contains(player.getX(), player.getZ(), cfg.minerSafeBoundsMargin)) {
			pause(mc, "Spieler außerhalb der Miner-Feldgrenzen nach Ebenenwechsel");
			return;
		}

		MinerFieldOrientation startOrient = MinerFieldOrientation.fromNameOrDefault(progress.orientationName);
		progress.currentLayer++;
		progress.currentLayerY = expectedLayerY;
		progress.layerDropBlocks = dropBlocks;
		progress.completedCells.clear();
		progress.currentCellIndex = 0;
		progress.currentRing = currentRoute.isEmpty() ? 0 : currentRoute.get(0).ring();
		progress.lastSafeX = player.getX();
		progress.lastSafeY = player.getY();
		progress.lastSafeZ = player.getZ();
		progressStore.save(progress);

		// Blickrichtung kontrolliert auf die Startrichtung der neuen Links-Spirale ausrichten
		smoothLookToward(player, startOrient.minecraftYaw, 0.0f);

		lastCellTrackedIndex = -1;
		lastCellRemainingBlocks = -1;
		ticksWithoutBreak = 0;
		moveStuckTicks = 0;
		phase = MacroPhase.MOVING_TO_CELL;
		stepCooldownTicks = cfg.minerStepDelayTicks;
		statusMessage = "Ebene " + progress.currentLayer + " gestartet (Y=" + progress.currentLayerY + ", Links-Spirale 0 / " + currentRoute.size() + ")";
		sendFeedback(mc, "§b[VeylorSky Miner] §aNeue Ebene §f" + progress.currentLayer + " §7(Y=" + progress.currentLayerY
			+ ", ΔY=-" + dropBlocks + ") gestartet.");
	}

	private int findFirstIncompleteLoadedCell(ClientLevel level, int y) {
		for (int i = 0; i < currentRoute.size(); i++) {
			MinerCell cell = currentRoute.get(i);
			for (int[] xz : cell.blockCoordsXZ()) {
				BlockPos pos = new BlockPos(xz[0], y, xz[1]);
				if (level.isLoaded(pos) && isBreakableBlock(level, pos)) {
					return i;
				}
			}
		}
		return -1;
	}

	private void markCellComplete(Minecraft mc, LocalPlayer player, int cellIndex, ModConfig cfg) {
		progress.completedCells.add(cellIndex);
		progress.currentCellIndex = cellIndex + 1;
		progress.lastSafeX = player.getX();
		progress.lastSafeY = player.getY();
		progress.lastSafeZ = player.getZ();
		lastCellTrackedIndex = -1;
		lastCellRemainingBlocks = -1;
		ticksWithoutBreak = 0;
		stepCooldownTicks = cfg.minerStepDelayTicks;
		setMacroKey(mc.options.keyAttack, false, KeySlot.ATTACK);
		progressStore.save(progress);
	}

	private void advanceIndexToNextIncomplete() {
		if (progress == null || currentRoute.isEmpty()) {
			return;
		}
		while (progress.currentCellIndex < currentRoute.size()
			&& progress.completedCells.contains(progress.currentCellIndex)) {
			progress.currentCellIndex++;
		}
	}

	private void moveSafelyToward(Minecraft mc, LocalPlayer player, ClientLevel level, double tx, double tz, int layerY) {
		float[] angles = computeYawPitch(player.getX(), player.getEyeY(), player.getZ(), tx, player.getEyeY() - 0.1, tz);
		smoothLookToward(player, angles[0], angles[1]);

		double angleDiff = Math.abs(wrapDegrees(angles[0] - player.getYRot()));
		boolean goForward = angleDiff <= 45.0;
		setMacroKey(mc.options.keyUp, goForward, KeySlot.UP);
		setMacroKey(mc.options.keyDown, false, KeySlot.DOWN);
		setMacroKey(mc.options.keyLeft, false, KeySlot.LEFT);
		setMacroKey(mc.options.keyRight, false, KeySlot.RIGHT);

		// Vorwärts-Bodenprüfung gegen unkontrolliertes Fallen
		double rad = Math.toRadians(player.getYRot());
		double aheadX = player.getX() - Math.sin(rad) * 0.75;
		double aheadZ = player.getZ() + Math.cos(rad) * 0.75;
		boolean aheadSupported = hasSolidSupport(level, BlockPos.containing(aheadX, player.getY() - 0.5, aheadZ));
		setMacroKey(mc.options.keyShift, !aheadSupported, KeySlot.SHIFT);

		// Prüfen, ob wir feststecken
		double movedSqr = (player.getX() - lastMoveCheckX) * (player.getX() - lastMoveCheckX)
			+ (player.getZ() - lastMoveCheckZ) * (player.getZ() - lastMoveCheckZ);
		if (movedSqr < 0.002) {
			moveStuckTicks++;
			if (moveStuckTicks >= MOVE_STUCK_LIMIT_TICKS) {
				pause(mc, "Spieler steckt auf dem Weg zum nächsten Bereich fest");
			}
		} else {
			moveStuckTicks = 0;
			lastMoveCheckX = player.getX();
			lastMoveCheckZ = player.getZ();
		}
	}

	private boolean detectManualIntervention(Minecraft mc, LocalPlayer player) {
		// 1. Physische Sprung-/Escape-Eingabe bricht sofort ab
		if (isPhysicallyDown(mc.options.keyJump) || InputConstants.isKeyDown(InputConstants.KEY_ESCAPE)) {
			return true;
		}
		// 2. Physische Richtungstaste, die das Makro selbst NICHT drückt
		if (!macroHoldingDown && isPhysicallyDown(mc.options.keyDown)) return true;
		if (!macroHoldingLeft && isPhysicallyDown(mc.options.keyLeft)) return true;
		if (!macroHoldingRight && isPhysicallyDown(mc.options.keyRight)) return true;
		if (!macroHoldingUp && isPhysicallyDown(mc.options.keyUp)) return true;

		// 3. Manuelle Maus-/Kameradrehung weg vom Makro-Winkel
		if (commandedLookActive) {
			float dYaw = Math.abs(wrapDegrees(player.getYRot() - lastCommandedYaw));
			float dPitch = Math.abs(player.getXRot() - lastCommandedPitch);
			if (dYaw > MANUAL_LOOK_INTERRUPT_DEG || dPitch > MANUAL_LOOK_INTERRUPT_DEG) {
				return true;
			}
		}
		return false;
	}

	private static boolean isPhysicallyDown(KeyMapping mapping) {
		if (mapping == null || mapping.isUnbound()) {
			return false;
		}
		InputConstants.Key key = KeyMappingHelper.getBoundKeyOf(mapping);
		if (key.getType() != InputConstants.Type.KEYBOARD) {
			return false;
		}
		return InputConstants.isKeyDown(key.getValue());
	}

	private BlockPos selectTargetBlockInCell(ClientLevel level, MinerCell cell, int y, LocalPlayer player) {
		// Zuerst genau die Mitte des 3×3-Bereichs anvisieren (ideal für 3×3-Abbau!)
		BlockPos center = new BlockPos(cell.centerX(), y, cell.centerZ());
		if (isBreakableBlock(level, center)) {
			return center;
		}
		// Falls noch Restblöcke übrig sind (Lag oder normale Spitzhacke), den nächsten abbauen
		BlockPos best = null;
		double bestDist = Double.MAX_VALUE;
		for (int[] xz : cell.blockCoordsXZ()) {
			BlockPos pos = new BlockPos(xz[0], y, xz[1]);
			if (!isBreakableBlock(level, pos)) {
				continue;
			}
			double d = player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
			if (d < bestDist) {
				bestDist = d;
				best = pos;
			}
		}
		return best;
	}

	private int countBreakableBlocksInCell(ClientLevel level, MinerCell cell, int y) {
		int count = 0;
		for (int[] xz : cell.blockCoordsXZ()) {
			if (isBreakableBlock(level, new BlockPos(xz[0], y, xz[1]))) {
				count++;
			}
		}
		return count;
	}

	private static boolean isBreakableBlock(ClientLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (state.isAir() || state.liquid() || state.canBeReplaced()) {
			return false;
		}
		return state.getDestroySpeed(level, pos) >= 0.0f;
	}

	private static boolean isSafeLandingColumn(ClientLevel level, BlockPos feet, BlockPos ground) {
		BlockState feetState = level.getBlockState(feet);
		BlockState headState = level.getBlockState(feet.above());
		if ((!feetState.isAir() && !feetState.canBeReplaced()) || feetState.liquid()) {
			return false;
		}
		if ((!headState.isAir() && !headState.canBeReplaced()) || headState.liquid()) {
			return false;
		}
		return hasSolidSupport(level, ground);
	}

	private static boolean hasSolidSupport(ClientLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		return !state.isAir() && !state.liquid() && !state.canBeReplaced();
	}

	private boolean smoothLookToward(LocalPlayer player, float targetYaw, float targetPitch) {
		float dYaw = wrapDegrees(targetYaw - player.getYRot());
		float dPitch = targetPitch - player.getXRot();
		float stepYaw = Math.max(-MAX_TURN_STEP_DEG, Math.min(MAX_TURN_STEP_DEG, dYaw));
		float stepPitch = Math.max(-MAX_TURN_STEP_DEG, Math.min(MAX_TURN_STEP_DEG, dPitch));
		player.setYRot(player.getYRot() + stepYaw);
		player.setXRot(Math.max(-90.0f, Math.min(90.0f, player.getXRot() + stepPitch)));
		return Math.abs(dYaw) <= AIM_TOLERANCE_DEG && Math.abs(dPitch) <= AIM_TOLERANCE_DEG;
	}

	private static float[] computeYawPitch(double sx, double sy, double sz, double tx, double ty, double tz) {
		double dx = tx - sx;
		double dy = ty - sy;
		double dz = tz - sz;
		double horiz = Math.sqrt(dx * dx + dz * dz);
		float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
		float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.max(0.0001, horiz)));
		return new float[]{yaw, pitch};
	}

	private static float wrapDegrees(float deg) {
		float d = deg % 360.0f;
		if (d >= 180.0f) d -= 360.0f;
		if (d < -180.0f) d += 360.0f;
		return d;
	}

	private enum KeySlot {
		UP, DOWN, LEFT, RIGHT, SHIFT, ATTACK
	}

	private void setMacroKey(KeyMapping key, boolean down, KeySlot slot) {
		if (key != null) {
			key.setDown(down);
		}
		switch (slot) {
			case UP -> macroHoldingUp = down;
			case DOWN -> macroHoldingDown = down;
			case LEFT -> macroHoldingLeft = down;
			case RIGHT -> macroHoldingRight = down;
			case SHIFT -> macroHoldingShift = down;
			case ATTACK -> macroHoldingAttack = down;
		}
	}

	private void releaseMovementKeepShift(Minecraft mc) {
		if (mc == null || mc.options == null) {
			return;
		}
		setMacroKey(mc.options.keyUp, false, KeySlot.UP);
		setMacroKey(mc.options.keyDown, false, KeySlot.DOWN);
		setMacroKey(mc.options.keyLeft, false, KeySlot.LEFT);
		setMacroKey(mc.options.keyRight, false, KeySlot.RIGHT);
		setMacroKey(mc.options.keyAttack, false, KeySlot.ATTACK);
		setMacroKey(mc.options.keyShift, true, KeySlot.SHIFT);
	}

	private void releaseAllKeys(Minecraft mc) {
		if (mc == null || mc.options == null) {
			macroHoldingUp = macroHoldingDown = macroHoldingLeft = macroHoldingRight = macroHoldingShift = macroHoldingAttack = false;
			return;
		}
		setMacroKey(mc.options.keyUp, false, KeySlot.UP);
		setMacroKey(mc.options.keyDown, false, KeySlot.DOWN);
		setMacroKey(mc.options.keyLeft, false, KeySlot.LEFT);
		setMacroKey(mc.options.keyRight, false, KeySlot.RIGHT);
		setMacroKey(mc.options.keyShift, false, KeySlot.SHIFT);
		setMacroKey(mc.options.keyAttack, false, KeySlot.ATTACK);
	}

	private void resetRuntimeCounters(Minecraft mc) {
		stepCooldownTicks = 0;
		verifyLayerTicks = 0;
		ticksWithoutBreak = 0;
		lastCellRemainingBlocks = -1;
		lastCellTrackedIndex = -1;
		currentTargetBlock = null;
		moveStuckTicks = 0;
		hasLastTickState = false;
		commandedLookActive = false;
		if (mc != null && mc.player != null) {
			lastMoveCheckX = mc.player.getX();
			lastMoveCheckZ = mc.player.getZ();
		}
	}

	private static String currentServerTag() {
		String addr = VeylorServerDetector.getInstance().getCurrentServerAddress();
		return addr == null ? "" : addr;
	}

	private static void sendFeedback(Minecraft mc, String message) {
		if (mc != null && mc.player != null) {
			mc.player.sendOverlayMessage(Component.literal(message));
		}
		VeylorSkyMod.LOGGER.info(message.replaceAll("§[0-9a-fA-Fk-oK-OrR]", ""));
	}

	// --- Getter für GUI & HUD ---

	public synchronized MacroStatus getStatus() {
		return status;
	}

	public synchronized MacroPhase getPhase() {
		return phase;
	}

	public synchronized String getStatusMessage() {
		return statusMessage;
	}

	public synchronized int getCurrentLayer() {
		return progress != null ? progress.currentLayer : 1;
	}

	public synchronized int getCurrentLayerY() {
		return progress != null ? progress.currentLayerY : ConfigManager.getInstance().getConfig().minerOriginY;
	}

	public synchronized int getCompletedCellsCount() {
		return progress != null ? progress.getCompletedCount() : 0;
	}

	public synchronized int getTotalCellsPerLayer() {
		if (progress != null && progress.totalCellsPerLayer > 0) {
			return progress.totalCellsPerLayer;
		}
		ModConfig cfg = ConfigManager.getInstance().getConfig();
		if (MinerSpiralRoute.isValidConfiguration(cfg.minerFieldWidth, cfg.minerFieldLength, cfg.minerCellSize)) {
			return (cfg.minerFieldWidth / cfg.minerCellSize) * (cfg.minerFieldLength / cfg.minerCellSize);
		}
		return 0;
	}

	public synchronized double getProgressPercent() {
		int total = getTotalCellsPerLayer();
		if (total <= 0) {
			return 0.0;
		}
		return Math.min(100.0, (getCompletedCellsCount() * 100.0) / total);
	}

	public synchronized int getNextCellDisplayNumber() {
		int total = getTotalCellsPerLayer();
		if (progress == null || total <= 0) {
			return 1;
		}
		return Math.min(total, progress.currentCellIndex + 1);
	}

	public synchronized String getNextCellCoordsLabel() {
		if (progress == null || currentRoute.isEmpty() || progress.currentCellIndex >= currentRoute.size()) {
			return "-";
		}
		MinerCell c = currentRoute.get(progress.currentCellIndex);
		return "Bereich " + (c.index() + 1) + " (" + c.centerX() + ", " + c.centerZ() + ")";
	}

	public synchronized int getCurrentRingNumber() {
		if (!currentRoute.isEmpty() && progress != null && progress.currentCellIndex < currentRoute.size()) {
			return currentRoute.get(progress.currentCellIndex).ring() + 1;
		}
		if (progress != null) {
			return progress.currentRing + 1;
		}
		return 1;
	}

	public synchronized int getTotalRings() {
		ModConfig cfg = ConfigManager.getInstance().getConfig();
		if (!MinerSpiralRoute.isValidConfiguration(cfg.minerFieldWidth, cfg.minerFieldLength, cfg.minerCellSize)) {
			return 1;
		}
		int cols = cfg.minerFieldWidth / cfg.minerCellSize;
		int rows = cfg.minerFieldLength / cfg.minerCellSize;
		return Math.max(1, (Math.min(cols, rows) + 1) / 2);
	}

	public synchronized String getCurrentMovementLabel() {
		if (phase == MacroPhase.DESCENDING_LAYER) {
			return "Ebene -" + ConfigManager.getInstance().getConfig().minerLayerDropBlocks;
		}
		if (phase == MacroPhase.VERIFYING_LAYER) {
			return "Ausrichten";
		}
		if (progress != null && !currentRoute.isEmpty() && progress.currentCellIndex < currentRoute.size()) {
			MinerCell c = currentRoute.get(progress.currentCellIndex);
			return c.turnKind().displayName;
		}
		return "Bereit";
	}

	public synchronized String getCurrentHeadingLabel() {
		if (progress != null && !currentRoute.isEmpty() && progress.currentCellIndex < currentRoute.size()) {
			return currentRoute.get(progress.currentCellIndex).heading().displayName;
		}
		return MinerFieldOrientation.fromNameOrDefault(ConfigManager.getInstance().getConfig().minerOrientation).displayName;
	}

	public synchronized String getNextActionLabel() {
		return switch (phase) {
			case MINING_CELL -> ConfigManager.getInstance().getConfig().minerCellSize + "×"
				+ ConfigManager.getInstance().getConfig().minerCellSize + "-Abbau";
			case MOVING_TO_CELL -> {
				if (progress != null && !currentRoute.isEmpty() && progress.currentCellIndex < currentRoute.size()) {
					MinerCell c = currentRoute.get(progress.currentCellIndex);
					if (c.turnKind() == MinerSpiralRoute.TurnKind.TURN_LEFT_90) {
						yield "90° Links";
					}
				}
				yield "Ansteuern";
			}
			case DESCENDING_LAYER -> "Ebene -" + ConfigManager.getInstance().getConfig().minerLayerDropBlocks;
			case VERIFYING_LAYER -> "Neue Ebene prüfen";
			case IDLE -> status == MacroStatus.PAUSED ? "Pausiert" : "Wartet";
		};
	}

	public synchronized String getLiveCoordsLabel() {
		Minecraft mc = Minecraft.getInstance();
		if (mc != null && mc.player != null) {
			return "X: " + mc.player.blockPosition().getX()
				+ " | Y: " + mc.player.blockPosition().getY()
				+ " | Z: " + mc.player.blockPosition().getZ();
		}
		if (progress != null) {
			return "X: " + (int) Math.floor(progress.lastSafeX)
				+ " | Y: " + (int) Math.floor(progress.lastSafeY)
				+ " | Z: " + (int) Math.floor(progress.lastSafeZ);
		}
		return "X: – | Y: – | Z: –";
	}

	public synchronized String getFieldBoundsLabel() {
		ModConfig cfg = ConfigManager.getInstance().getConfig();
		FieldBounds b = MinerSpiralRoute.computeFieldBounds(
			cfg.minerOriginX, cfg.minerOriginZ, cfg.minerFieldWidth, cfg.minerFieldLength
		);
		return "X: " + b.minX() + "–" + b.maxX() + " | Z: " + b.minZ() + "–" + b.maxZ();
	}

	public synchronized int getLayerDropBlocks() {
		return Math.max(1, ConfigManager.getInstance().getConfig().minerLayerDropBlocks);
	}

	public synchronized boolean hasSavedProgress() {
		return progress != null && progress.getCompletedCount() > 0;
	}

	public synchronized BlockPos getCurrentTargetBlock() {
		return currentTargetBlock;
	}
}
