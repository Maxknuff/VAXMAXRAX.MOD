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
import com.veylorsky.miner.MinerRoutePlan;
import com.veylorsky.miner.MinerRoutePlan.ApproachInfo;
import com.veylorsky.miner.MinerRoutePlan.StartPoint;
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
import java.util.Locale;

/**
 * Präzises, vereinfachtes Miner-Makro mit fester Startposition und festen Mittelpunkt-Wegpunkten:
 * <ol>
 *   <li>Lädt immer die fest konfigurierten Koordinaten (Standard: X=1537.5, Fuß-Y=85, Z=1.5, Abbau-Y=84, Süd +Z,
 *       Feld X=1536..1580, Z=0..44, 45×45, 3×3-Flächen, Ebenenabsenkung=3).</li>
 *   <li>Die aktuelle Spielerposition verändert NIEMALS den Feldursprung, die Startkoordinate oder die Route.</li>
 *   <li>Phase {@code MOVING_TO_START}: Steuert zuerst den festen Startpunkt an, prüft Fußhöhe und richtet Blickrichtung aus.</li>
 *   <li>Phase {@code MOVING_TO_CELL} / {@code ALIGNING_DIRECTION}: Läuft strikt entlang gerader Linien und 90°-Linkskurven
 *       zu den festen 3×3-Mittelpunkten im 3-Block-Abstand (kein Hinterherlaufen hinter einzelnen Blöcken).</li>
 *   <li>Phase {@code MINING_CELL}: Steht fest auf dem Mittelpunkt und baut die zugehörige 3×3-Fläche auf {@code currentLayerY} ab.</li>
 *   <li>Phase {@code DESCENDING_LAYER} / {@code VERIFYING_LAYER}: Nach allen 225 Bereichen exakt 3 Blöcke tiefer
 *       ({@code 84→81→78→75→72}, Fuß {@code 85→82→79→76→73}), X/Z bleiben unverändert, dann zurück zu {@code MOVING_TO_START}.</li>
 * </ol>
 */
public final class MinerMacroController {
	private static final float MAX_TURN_STEP_DEG = 18.0f;
	private static final float TURN_ALIGN_TOLERANCE_DEG = 5.0f;
	private static final float AIM_TOLERANCE_DEG = 12.0f;
	private static final float MANUAL_LOOK_INTERRUPT_DEG = 14.0f;
	private static final double WAYPOINT_ARRIVAL_TOLERANCE = 0.45;
	private static final double MAX_APPROACH_DISTANCE = 64.0;
	private static final double START_Y_CHECK_TOLERANCE = 1.5;
	private static final double UNEXPECTED_JUMP_DIST_SQR = 3.5 * 3.5;
	private static final long SERVER_LAG_GAP_MS = 1_500L;
	private static final int MOVE_STUCK_LIMIT_TICKS = 80;

	private static MinerMacroController instance;

	private final ProgressStore progressStore;
	private ProgressData progress;
	private MacroStatus status = MacroStatus.IDLE;
	private MacroPhase phase = MacroPhase.IDLE;
	private String statusMessage = "Bereit";

	private MinerRoutePlan currentPlan = MinerRoutePlan.createVeylorDefault();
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

	// --- Manuelle Konfiguration (NIEMALS automatisch von der Spielerposition überschrieben) ---

	public synchronized void resetToVeylorDefaults(Minecraft mc) {
		ModConfig cfg = ConfigManager.getInstance().getConfig();
		cfg.minerStartX = MinerRoutePlan.VEYLOR_START_X;
		cfg.minerStartY = MinerRoutePlan.VEYLOR_START_FOOT_Y;
		cfg.minerStartZ = MinerRoutePlan.VEYLOR_START_Z;
		cfg.minerMiningY = MinerRoutePlan.VEYLOR_FIRST_MINING_Y;
		cfg.minerOrientation = MinerSpiralRoute.VEYLOR_START_DIRECTION.name();
		cfg.minerOriginX = MinerSpiralRoute.VEYLOR_MIN_X;
		cfg.minerOriginZ = MinerSpiralRoute.VEYLOR_MIN_Z;
		cfg.minerFieldWidth = MinerSpiralRoute.VEYLOR_FIELD_WIDTH;
		cfg.minerFieldLength = MinerSpiralRoute.VEYLOR_FIELD_LENGTH;
		cfg.minerCellSize = MinerSpiralRoute.VEYLOR_CELL_SIZE;
		cfg.minerLayerDropBlocks = MinerSpiralRoute.VEYLOR_LAYER_DROP_BLOCKS;
		ConfigManager.getInstance().save();

		currentPlan = MinerRoutePlan.createFromConfig(cfg);
		sendFeedback(mc, "§b[VeylorSky Miner] §aVeylor-Standard geladen: §fStart ("
			+ fmtCoord(cfg.minerStartX) + ", " + fmtCoord(cfg.minerStartY) + ", " + fmtCoord(cfg.minerStartZ)
			+ "), Abbau Y=" + cfg.minerMiningY
			+ ", Feld X:" + cfg.minerOriginX + "–" + (cfg.minerOriginX + cfg.minerFieldWidth - 1)
			+ " Z:" + cfg.minerOriginZ + "–" + (cfg.minerOriginZ + cfg.minerFieldLength - 1)
			+ ", Y-" + cfg.minerLayerDropBlocks);
	}

	public synchronized void setStartPositionManual(
		Minecraft mc,
		double startX,
		double startFootY,
		double startZ,
		int miningY,
		MinerFieldOrientation direction
	) {
		ModConfig cfg = ConfigManager.getInstance().getConfig();
		cfg.minerStartX = startX;
		cfg.minerStartY = startFootY;
		cfg.minerStartZ = startZ;
		cfg.minerMiningY = miningY;
		if (direction != null) {
			cfg.minerOrientation = direction.name();
		}
		ConfigManager.getInstance().save();
		currentPlan = MinerRoutePlan.createFromConfig(cfg);
		sendFeedback(mc, "§b[VeylorSky Miner] §aStartposition gespeichert: §fX="
			+ fmtCoord(cfg.minerStartX) + ", Fuß-Y=" + fmtCoord(cfg.minerStartY)
			+ ", Z=" + fmtCoord(cfg.minerStartZ) + ", Abbau-Y=" + cfg.minerMiningY
			+ ", Richtung=" + MinerFieldOrientation.fromNameOrDefault(cfg.minerOrientation).displayName);
	}

	// --- Öffentliche Steuerung ---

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

		// Plan ausschließlich aus fest gespeicherter Konfiguration bauen — NIEMALS Spielerposition als Ursprung!
		currentPlan = MinerRoutePlan.createFromConfig(cfg);
		currentRoute = currentPlan.getCells();
		currentBounds = currentPlan.getBounds();
		StartPoint sp = currentPlan.getStartPoint();

		// Aktuelle Spielerposition dient ausschließlich zur Berechnung der Anfahrt & Sicherheitsprüfung
		ApproachInfo approach = currentPlan.computeApproachFrom(
			mc.player.getX(), mc.player.getY(), mc.player.getZ()
		);
		if (approach.horizontalDistance() > MAX_APPROACH_DISTANCE) {
			status = MacroStatus.PAUSED;
			statusMessage = "Startpunkt (" + fmtCoord(sp.playerX()) + ", " + fmtCoord(sp.playerFootY()) + ", "
				+ fmtCoord(sp.playerZ()) + ") ist zu weit entfernt (" + String.format(Locale.GERMANY, "%.1f", approach.horizontalDistance()) + " Blöcke)";
			sendFeedback(mc, "§b[VeylorSky Miner] §c" + statusMessage);
			return false;
		}
		if (Math.abs(approach.deltaY()) > 8.0) {
			status = MacroStatus.PAUSED;
			statusMessage = "Spielerhöhe (Y=" + fmtCoord(mc.player.getY()) + ") weicht stark von Start-Fußhöhe (Y="
				+ fmtCoord(sp.playerFootY()) + ") ab";
			sendFeedback(mc, "§b[VeylorSky Miner] §c" + statusMessage);
			return false;
		}

		progress = new ProgressData();
		progress.startPlayerX = sp.playerX();
		progress.startPlayerY = sp.playerFootY();
		progress.startPlayerZ = sp.playerZ();
		progress.firstMiningY = sp.miningY();
		progress.fieldOriginX = cfg.minerOriginX;
		progress.fieldOriginZ = cfg.minerOriginZ;
		progress.orientationName = sp.direction().name();
		progress.fieldWidth = cfg.minerFieldWidth;
		progress.fieldLength = cfg.minerFieldLength;
		progress.cellSize = cfg.minerCellSize;
		progress.layerDropBlocks = currentPlan.getLayerDropBlocks();
		progress.currentLayer = 1;
		progress.currentLayerY = sp.miningY();
		progress.currentFootY = sp.playerFootY();
		progress.currentCellIndex = 0;
		progress.currentRing = currentRoute.get(0).ring();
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
		phase = MacroPhase.MOVING_TO_START;
		statusMessage = "Fahre zum festen Startpunkt (" + fmtCoord(sp.playerX()) + ", " + fmtCoord(sp.playerFootY())
			+ ", " + fmtCoord(sp.playerZ()) + ")...";
		sendFeedback(mc, "§b[VeylorSky Miner] §aStarte Anfahrt zum festen Startpunkt: §f("
			+ fmtCoord(sp.playerX()) + ", " + fmtCoord(sp.playerFootY()) + ", " + fmtCoord(sp.playerZ())
			+ ") §7| Abbau-Y=" + sp.miningY() + " | Richtung: " + sp.direction().displayName);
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

		// Strenge Kompatibilitätsprüfung gegen die fest gespeicherten Start-/Feldwerte
		String curDim = mc.level.dimension().toString();
		String curSrv = currentServerTag();
		if (!progress.isCompatibleWith(
			cfg.minerStartX, cfg.minerStartY, cfg.minerStartZ, cfg.minerMiningY,
			cfg.minerOriginX, cfg.minerOriginZ,
			cfg.minerOrientation, cfg.minerFieldWidth, cfg.minerFieldLength, cfg.minerCellSize, cfg.minerLayerDropBlocks,
			curDim, curSrv
		)) {
			status = MacroStatus.PAUSED;
			statusMessage = "Gespeicherter Fortschritt passt nicht zur aktuellen Start-/Feldkonfiguration!";
			sendFeedback(mc, "§b[VeylorSky Miner] §c" + statusMessage + " Bitte Fortschritt zurücksetzen.");
			return false;
		}

		currentPlan = MinerRoutePlan.createFromConfig(cfg);
		currentRoute = currentPlan.getCells();
		currentBounds = currentPlan.getBounds();

		if (Math.abs(mc.player.getY() - progress.currentFootY) > 4.0) {
			status = MacroStatus.PAUSED;
			statusMessage = "Fußhöhe (Y=" + fmtCoord(mc.player.getY()) + ") weicht von Ebene "
				+ progress.currentLayer + " ab (erwartet Y=" + fmtCoord(progress.currentFootY) + ")";
			sendFeedback(mc, "§b[VeylorSky Miner] §c" + statusMessage);
			return false;
		}

		resetRuntimeCounters(mc);
		advanceIndexToNextIncomplete();
		progress.lastPauseReason = "";
		status = MacroStatus.ACTIVE;
		if (progress.currentCellIndex >= currentRoute.size()) {
			phase = MacroPhase.DESCENDING_LAYER;
		} else if (progress.getCompletedCount() == 0 && progress.currentCellIndex == 0) {
			phase = MacroPhase.MOVING_TO_START;
		} else {
			phase = MacroPhase.MOVING_TO_CELL;
		}
		statusMessage = "Fortgesetzt: Ebene " + progress.currentLayer
			+ " (Abbau Y=" + progress.currentLayerY + ", Fuß Y=" + fmtCoord(progress.currentFootY) + ")";
		sendFeedback(mc, "§b[VeylorSky Miner] §a" + statusMessage + " §7("
			+ progress.getCompletedCount() + " / " + currentRoute.size() + ")");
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

	// --- Tick-Ausführung (vereinfachte, präzise Phasen-Maschine) ---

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
		// Außerhalb von MOVING_TO_START strikte Feldgrenzen prüfen
		if (phase != MacroPhase.MOVING_TO_START && currentBounds != null
			&& !currentBounds.contains(player.getX(), player.getZ(), cfg.minerSafeBoundsMargin)) {
			pause(mc, "Spieler hat das Miner-Feld verlassen");
			return;
		}
		if (detectManualIntervention(mc, player)) {
			pause(mc, "Manueller Spielereingriff erkannt");
			return;
		}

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
			case MOVING_TO_START -> tickMovingToStart(mc, player, level, cfg);
			case MOVING_TO_CELL -> tickMovingToCell(mc, player, level, cfg);
			case ALIGNING_DIRECTION -> tickAligningDirection(mc, player, level, cfg);
			case MINING_CELL -> tickMiningCell(mc, player, level, cfg);
			case DESCENDING_LAYER -> tickDescendingLayer(mc, player, level, cfg);
			case VERIFYING_LAYER -> tickVerifyingLayer(mc, player, level, cfg);
			case IDLE -> {}
		}

		lastCommandedYaw = player.getYRot();
		lastCommandedPitch = player.getXRot();
		commandedLookActive = true;
	}

	/**
	 * Phase 1: Fährt zuerst immer den fest eingestellten Startpunkt (Standard: 1537.5, 85, 1.5) an,
	 * überprüft die Fußhöhe und richtet anschließend die Blickrichtung auf Süden (+Z) aus.
	 */
	private void tickMovingToStart(Minecraft mc, LocalPlayer player, ClientLevel level, ModConfig cfg) {
		setMacroKey(mc.options.keyAttack, false, KeySlot.ATTACK);
		double tx = progress.startPlayerX;
		double tz = progress.startPlayerZ;
		double expectedFootY = progress.currentFootY;

		double dx = tx - player.getX();
		double dz = tz - player.getZ();
		double horizDist = Math.sqrt(dx * dx + dz * dz);

		// Sichere Höhenprüfung
		double dy = Math.abs(player.getY() - expectedFootY);
		if (horizDist <= 1.5 && dy > START_Y_CHECK_TOLERANCE) {
			pause(mc, "Startpunkt-Fußhöhe stimmt nicht (Ist Y=" + fmtCoord(player.getY())
				+ ", erwartet Y=" + fmtCoord(expectedFootY) + ")");
			return;
		}

		if (horizDist > WAYPOINT_ARRIVAL_TOLERANCE) {
			moveSafelyTowardWaypoint(mc, player, level, tx, tz, "Startpunkt (" + fmtCoord(tx) + ", " + fmtCoord(tz) + ")");
			statusMessage = "Anfahrt zum Startpunkt (" + fmtCoord(tx) + ", " + fmtCoord(expectedFootY) + ", " + fmtCoord(tz)
				+ ") • " + String.format(Locale.GERMANY, "%.1f m", horizDist);
			return;
		}

		// Am festen Startpunkt angekommen: stehen bleiben, Höhe prüfen und exakt auf Startrichtung ausrichten
		releaseMovementKeys(mc);
		moveStuckTicks = 0;

		if (dy > 0.75) {
			pause(mc, "Am Startpunkt falsche Fußhöhe (Ist Y=" + fmtCoord(player.getY())
				+ ", erwartet Y=" + fmtCoord(expectedFootY) + ")");
			return;
		}

		MinerFieldOrientation startDir = MinerFieldOrientation.fromNameOrDefault(progress.orientationName);
		boolean aligned = smoothLookToward(player, startDir.minecraftYaw, 0.0f, TURN_ALIGN_TOLERANCE_DEG);
		if (!aligned) {
			statusMessage = "Richte Blickrichtung am Startpunkt aus (" + startDir.displayName + ")...";
			return;
		}

		// Bereit zum Mining am ersten festen Mittelpunkt!
		phase = MacroPhase.MINING_CELL;
		ticksWithoutBreak = 0;
		lastCellTrackedIndex = -1;
		statusMessage = "Startpunkt erreicht — starte 3×3-Abbau auf Y=" + progress.currentLayerY;
	}

	/**
	 * Phase 2: Bewegt sich strikt entlang gerader Linien zum festen Mittelpunkt des aktuellen 3×3-Bereichs.
	 * Es wird niemals ein einzelner zufälliger Block innerhalb der Fläche als Bewegungsziel genutzt.
	 */
	private void tickMovingToCell(Minecraft mc, LocalPlayer player, ClientLevel level, ModConfig cfg) {
		advanceIndexToNextIncomplete();
		if (progress.currentCellIndex >= currentRoute.size()) {
			handleLayerCompleted(mc, player, cfg);
			return;
		}

		MinerCell cell = currentRoute.get(progress.currentCellIndex);
		progress.currentRing = cell.ring();
		setMacroKey(mc.options.keyAttack, false, KeySlot.ATTACK);

		// Vor einer 90°-Linkskurve sauber anhalten und exakt um 90° links drehen
		if (cell.turnKind() == MinerSpiralRoute.TurnKind.TURN_LEFT_90) {
			float dYaw = Math.abs(wrapDegrees(cell.heading().minecraftYaw - player.getYRot()));
			if (dYaw > 10.0f) {
				releaseMovementKeys(mc);
				phase = MacroPhase.ALIGNING_DIRECTION;
				statusMessage = "90° Links → " + cell.heading().displayName;
				return;
			}
		}

		// Sicherheitsprüfung der Fußhöhe
		if (Math.abs(player.getY() - progress.currentFootY) > START_Y_CHECK_TOLERANCE) {
			pause(mc, "Fußhöhe weicht auf Ebene " + progress.currentLayer + " ab (Ist Y="
				+ fmtCoord(player.getY()) + ", erwartet Y=" + fmtCoord(progress.currentFootY) + ")");
			return;
		}

		double wx = cell.centerX() + 0.5;
		double wz = cell.centerZ() + 0.5;
		double dx = wx - player.getX();
		double dz = wz - player.getZ();
		double horizDist = Math.sqrt(dx * dx + dz * dz);

		if (horizDist > WAYPOINT_ARRIVAL_TOLERANCE) {
			moveSafelyTowardWaypoint(mc, player, level, wx, wz, "Mittelpunkt (" + cell.centerX() + ", " + cell.centerZ() + ")");
			statusMessage = "Fahre zu Mittelpunkt (" + cell.centerX() + ", " + cell.centerZ() + ") • "
				+ cell.turnKind().displayName + " (" + cell.heading().displayName + ")";
			return;
		}

		// Fest auf dem Mittelpunkt angekommen — stehen bleiben und 3×3-Bereich abbauen
		releaseMovementKeys(mc);
		moveStuckTicks = 0;
		phase = MacroPhase.MINING_CELL;
		statusMessage = "Mittelpunkt (" + cell.centerX() + ", " + cell.centerZ() + ") erreicht — 3×3-Abbau";
	}

	/**
	 * Phase 3: Führt die exakte 90°-Linksdrehung im Stand aus, bevor die nächste gerade Linie gestartet wird.
	 */
	private void tickAligningDirection(Minecraft mc, LocalPlayer player, ClientLevel level, ModConfig cfg) {
		releaseMovementKeys(mc);
		advanceIndexToNextIncomplete();
		if (progress.currentCellIndex >= currentRoute.size()) {
			handleLayerCompleted(mc, player, cfg);
			return;
		}
		MinerCell cell = currentRoute.get(progress.currentCellIndex);
		boolean aligned = smoothLookToward(player, cell.heading().minecraftYaw, 0.0f, TURN_ALIGN_TOLERANCE_DEG);
		statusMessage = "Drehe 90° Links → " + cell.heading().displayName;
		if (aligned) {
			double wx = cell.centerX() + 0.5;
			double wz = cell.centerZ() + 0.5;
			double horizDist = Math.hypot(wx - player.getX(), wz - player.getZ());
			phase = horizDist > WAYPOINT_ARRIVAL_TOLERANCE ? MacroPhase.MOVING_TO_CELL : MacroPhase.MINING_CELL;
		}
	}

	/**
	 * Phase 4: Steht fest auf dem Mittelpunkt der aktuellen 3×3-Fläche und baut ausschließlich
	 * die 9 Blöcke auf {@code progress.currentLayerY} ab. Kein Umherlaufen zwischen Blöcken!
	 */
	private void tickMiningCell(Minecraft mc, LocalPlayer player, ClientLevel level, ModConfig cfg) {
		advanceIndexToNextIncomplete();
		if (progress.currentCellIndex >= currentRoute.size()) {
			handleLayerCompleted(mc, player, cfg);
			return;
		}

		releaseMovementKeys(mc);
		MinerCell cell = currentRoute.get(progress.currentCellIndex);
		progress.currentRing = cell.ring();
		int y = progress.currentLayerY;

		// Sneaken, falls unter dem Spieler gerade kein fester Block liegt
		boolean supportBelow = hasSolidSupport(level, BlockPos.containing(player.getX(), player.getY() - 0.5, player.getZ()));
		setMacroKey(mc.options.keyShift, !supportBelow, KeySlot.SHIFT);

		BlockPos nextBlock = selectTargetBlockFromCenter(level, cell, y);
		int remaining = countBreakableBlocksInCell(level, cell, y);

		if (remaining == 0 || nextBlock == null) {
			markCellComplete(mc, player, cell.index(), cfg);
			phase = (progress.currentCellIndex >= currentRoute.size()) ? MacroPhase.DESCENDING_LAYER : MacroPhase.MOVING_TO_CELL;
			return;
		}

		// Stillstandsüberwachung
		if (lastCellTrackedIndex != cell.index()) {
			lastCellTrackedIndex = cell.index();
			lastCellRemainingBlocks = remaining;
			ticksWithoutBreak = 0;
		} else if (remaining < lastCellRemainingBlocks) {
			lastCellRemainingBlocks = remaining;
			ticksWithoutBreak = 0;
		} else {
			ticksWithoutBreak++;
		}
		currentTargetBlock = nextBlock;

		if (cfg.minerAutoPauseOnProblem && ticksWithoutBreak >= cfg.minerMineTimeoutTicks) {
			pause(mc, "Abbau in Bereich " + (cell.index() + 1) + " (" + cell.centerX() + ", " + cell.centerZ()
				+ ") schreitet nicht voran (Stillstand/Lag)");
			return;
		}

		double targetX = nextBlock.getX() + 0.5;
		double targetY = nextBlock.getY() + (player.getEyeY() > nextBlock.getY() + 1.0 ? 0.85 : 0.5);
		double targetZ = nextBlock.getZ() + 0.5;
		float[] angles = computeYawPitch(player.getX(), player.getEyeY(), player.getZ(), targetX, targetY, targetZ);
		boolean aimed = smoothLookToward(player, angles[0], angles[1], AIM_TOLERANCE_DEG);
		setMacroKey(mc.options.keyAttack, aimed, KeySlot.ATTACK);

		statusMessage = "Ebene " + progress.currentLayer + " (Y=" + y + ") • Mittelpunkt ("
			+ cell.centerX() + ", " + cell.centerZ() + ") • Rest: " + remaining + "/9";
	}

	private void handleLayerCompleted(Minecraft mc, LocalPlayer player, ModConfig cfg) {
		// Gegen realen Weltzustand verifizieren, dass keine geladenen Restblöcke übrig sind
		if (mc != null && mc.level != null) {
			int incompleteIdx = findFirstIncompleteLoadedCell(mc.level, progress.currentLayerY);
			if (incompleteIdx >= 0) {
				progress.completedCells.remove(incompleteIdx);
				progress.currentCellIndex = incompleteIdx;
				progress.currentRing = currentRoute.get(incompleteIdx).ring();
				progressStore.save(progress);
				phase = MacroPhase.MOVING_TO_CELL;
				statusMessage = "Restblöcke in Bereich " + (incompleteIdx + 1) + " gefunden — fahre hin";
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
		statusMessage = "Ebene " + progress.currentLayer + " fertig — senke " + dropBlocks + " Blöcke ab (Abbau Y="
			+ (progress.currentLayerY - dropBlocks) + ", Fuß Y=" + fmtCoord(progress.currentFootY - dropBlocks) + ")...";
		progressStore.save(progress);
	}

	private void tickDescendingLayer(Minecraft mc, LocalPlayer player, ClientLevel level, ModConfig cfg) {
		setMacroKey(mc.options.keyAttack, false, KeySlot.ATTACK);
		setMacroKey(mc.options.keyShift, true, KeySlot.SHIFT);

		int dropBlocks = Math.max(1, cfg.minerLayerDropBlocks);
		int targetMiningY = progress.currentLayerY - dropBlocks;
		double targetFootY = progress.currentFootY - dropBlocks;
		int landingFeetBlockY = (int) Math.floor(targetFootY);

		BlockPos landingFeet = BlockPos.containing(player.getX(), landingFeetBlockY, player.getZ());
		BlockPos groundUnder = landingFeet.below();
		if (!isSafeLandingColumn(level, landingFeet, groundUnder)) {
			// Alternativ über dem festen Start-Mittelpunkt (1537, 1) prüfen — X/Z bleiben unverändert!
			MinerCell firstNext = currentRoute.get(0);
			BlockPos altFeet = new BlockPos(firstNext.centerX(), landingFeetBlockY, firstNext.centerZ());
			if (!isSafeLandingColumn(level, altFeet, altFeet.below())) {
				pause(mc, "Neue Ebene (Abbau Y=" + targetMiningY + ", Fuß Y=" + fmtCoord(targetFootY)
					+ ") nicht sicher erreichbar (blockiert/Void/Flüssigkeit)");
				return;
			}
			moveSafelyTowardWaypoint(mc, player, level, altFeet.getX() + 0.5, altFeet.getZ() + 0.5, "Ebenenwechsel-Punkt");
			return;
		}

		releaseMovementKeys(mc);
		if (Math.abs(player.getY() - targetFootY) <= 0.65 && player.onGround()) {
			phase = MacroPhase.VERIFYING_LAYER;
			verifyLayerTicks = Math.max(4, cfg.minerStepDelayTicks * 2);
		} else if (player.getY() < targetFootY - 1.5) {
			pause(mc, "Unerwartetes Fallen beim Ebenenwechsel (Ziel Fuß-Y=" + fmtCoord(targetFootY) + ")");
		} else {
			statusMessage = "Senke auf Ebene " + (progress.currentLayer + 1) + " (Abbau Y=" + targetMiningY
				+ ", Fuß Y=" + fmtCoord(targetFootY) + ")...";
		}
	}

	private void tickVerifyingLayer(Minecraft mc, LocalPlayer player, ClientLevel level, ModConfig cfg) {
		releaseMovementKeepShift(mc);
		if (verifyLayerTicks > 0) {
			verifyLayerTicks--;
			return;
		}

		int dropBlocks = Math.max(1, cfg.minerLayerDropBlocks);
		int expectedMiningY = progress.currentLayerY - dropBlocks;
		double expectedFootY = progress.currentFootY - dropBlocks;
		BlockPos feet = player.blockPosition();
		if (!hasSolidSupport(level, feet.below())) {
			pause(mc, "Kein sicherer Boden unter neuer Ebene (Fuß Y=" + fmtCoord(expectedFootY) + ")");
			return;
		}
		if (Math.abs(player.getY() - expectedFootY) > 0.75) {
			pause(mc, "Spieler-Fußhöhe stimmt nach Ebenenwechsel nicht (Ist Y=" + fmtCoord(player.getY())
				+ ", erwartet Y=" + fmtCoord(expectedFootY) + ")");
			return;
		}
		if (currentBounds != null && !currentBounds.contains(player.getX(), player.getZ(), cfg.minerSafeBoundsMargin)) {
			pause(mc, "Spieler außerhalb der Miner-Feldgrenzen nach Ebenenwechsel");
			return;
		}

		progress.currentLayer++;
		progress.currentLayerY = expectedMiningY;
		progress.currentFootY = expectedFootY;
		progress.layerDropBlocks = dropBlocks;
		progress.completedCells.clear();
		progress.currentCellIndex = 0;
		progress.currentRing = currentRoute.get(0).ring();
		progress.lastSafeX = player.getX();
		progress.lastSafeY = player.getY();
		progress.lastSafeZ = player.getZ();
		progressStore.save(progress);

		lastCellTrackedIndex = -1;
		lastCellRemainingBlocks = -1;
		ticksWithoutBreak = 0;
		moveStuckTicks = 0;
		// Wieder sauber zum festen Start-Mittelpunkt (X/Z unverändert) auf der neuen Ebene fahren!
		phase = MacroPhase.MOVING_TO_START;
		stepCooldownTicks = cfg.minerStepDelayTicks;
		statusMessage = "Ebene " + progress.currentLayer + " bereit (Abbau Y=" + expectedMiningY
			+ ", Fuß Y=" + fmtCoord(expectedFootY) + ") — fahre zu Startpunkt";
		sendFeedback(mc, "§b[VeylorSky Miner] §aNeue Ebene §f" + progress.currentLayer
			+ " §7(Abbau Y=" + expectedMiningY + ", Fuß Y=" + fmtCoord(expectedFootY) + ") gestartet.");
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

	private void moveSafelyTowardWaypoint(Minecraft mc, LocalPlayer player, ClientLevel level, double tx, double tz, String label) {
		float[] angles = computeYawPitch(player.getX(), player.getEyeY(), player.getZ(), tx, player.getEyeY() - 0.1, tz);
		smoothLookToward(player, angles[0], angles[1], TURN_ALIGN_TOLERANCE_DEG);

		double angleDiff = Math.abs(wrapDegrees(angles[0] - player.getYRot()));
		boolean goForward = angleDiff <= 45.0;
		setMacroKey(mc.options.keyUp, goForward, KeySlot.UP);
		setMacroKey(mc.options.keyDown, false, KeySlot.DOWN);
		setMacroKey(mc.options.keyLeft, false, KeySlot.LEFT);
		setMacroKey(mc.options.keyRight, false, KeySlot.RIGHT);

		double rad = Math.toRadians(player.getYRot());
		double aheadX = player.getX() - Math.sin(rad) * 0.75;
		double aheadZ = player.getZ() + Math.cos(rad) * 0.75;
		boolean aheadSupported = hasSolidSupport(level, BlockPos.containing(aheadX, player.getY() - 0.5, aheadZ));
		setMacroKey(mc.options.keyShift, !aheadSupported, KeySlot.SHIFT);

		double movedSqr = (player.getX() - lastMoveCheckX) * (player.getX() - lastMoveCheckX)
			+ (player.getZ() - lastMoveCheckZ) * (player.getZ() - lastMoveCheckZ);
		if (movedSqr < 0.002) {
			moveStuckTicks++;
			if (moveStuckTicks >= MOVE_STUCK_LIMIT_TICKS) {
				pause(mc, label + " nicht sicher erreichbar (Spieler steckt fest)");
			}
		} else {
			moveStuckTicks = 0;
			lastMoveCheckX = player.getX();
			lastMoveCheckZ = player.getZ();
		}
	}

	private boolean detectManualIntervention(Minecraft mc, LocalPlayer player) {
		if (isPhysicallyDown(mc.options.keyJump) || InputConstants.isKeyDown(InputConstants.KEY_ESCAPE)) {
			return true;
		}
		if (!macroHoldingDown && isPhysicallyDown(mc.options.keyDown)) return true;
		if (!macroHoldingLeft && isPhysicallyDown(mc.options.keyLeft)) return true;
		if (!macroHoldingRight && isPhysicallyDown(mc.options.keyRight)) return true;
		if (!macroHoldingUp && isPhysicallyDown(mc.options.keyUp)) return true;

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

	/**
	 * Wählt zuerst exakt den festen Mittelpunktblock {@code (centerX, miningY, centerZ)} aus.
	 * Verbleiben danach noch Restblöcke in derselben 3×3-Fläche, werden sie deterministisch
	 * vom festen Spieler-Standpunkt aus nachgebaut.
	 */
	private BlockPos selectTargetBlockFromCenter(ClientLevel level, MinerCell cell, int y) {
		BlockPos center = new BlockPos(cell.centerX(), y, cell.centerZ());
		if (isBreakableBlock(level, center)) {
			return center;
		}
		for (int[] xz : cell.blockCoordsXZ()) {
			BlockPos pos = new BlockPos(xz[0], y, xz[1]);
			if (isBreakableBlock(level, pos)) {
				return pos;
			}
		}
		return null;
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

	private boolean smoothLookToward(LocalPlayer player, float targetYaw, float targetPitch, float toleranceDeg) {
		float dYaw = wrapDegrees(targetYaw - player.getYRot());
		float dPitch = targetPitch - player.getXRot();
		float stepYaw = Math.max(-MAX_TURN_STEP_DEG, Math.min(MAX_TURN_STEP_DEG, dYaw));
		float stepPitch = Math.max(-MAX_TURN_STEP_DEG, Math.min(MAX_TURN_STEP_DEG, dPitch));
		player.setYRot(player.getYRot() + stepYaw);
		player.setXRot(Math.max(-90.0f, Math.min(90.0f, player.getXRot() + stepPitch)));
		return Math.abs(dYaw) <= toleranceDeg && Math.abs(dPitch) <= toleranceDeg;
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

	private void releaseMovementKeys(Minecraft mc) {
		if (mc == null || mc.options == null) {
			return;
		}
		setMacroKey(mc.options.keyUp, false, KeySlot.UP);
		setMacroKey(mc.options.keyDown, false, KeySlot.DOWN);
		setMacroKey(mc.options.keyLeft, false, KeySlot.LEFT);
		setMacroKey(mc.options.keyRight, false, KeySlot.RIGHT);
	}

	private void releaseMovementKeepShift(Minecraft mc) {
		releaseMovementKeys(mc);
		if (mc != null && mc.options != null) {
			setMacroKey(mc.options.keyAttack, false, KeySlot.ATTACK);
			setMacroKey(mc.options.keyShift, true, KeySlot.SHIFT);
		}
	}

	private void releaseAllKeys(Minecraft mc) {
		if (mc == null || mc.options == null) {
			macroHoldingUp = macroHoldingDown = macroHoldingLeft = macroHoldingRight = macroHoldingShift = macroHoldingAttack = false;
			return;
		}
		releaseMovementKeys(mc);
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

	private static String fmtCoord(double v) {
		if (Math.abs(v - Math.rint(v)) < 0.001) {
			return String.valueOf((long) Math.rint(v));
		}
		return String.format(Locale.GERMANY, "%.1f", v);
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
		return progress != null ? progress.currentLayerY : ConfigManager.getInstance().getConfig().minerMiningY;
	}

	public synchronized double getCurrentFootY() {
		return progress != null ? progress.currentFootY : ConfigManager.getInstance().getConfig().minerStartY;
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

	public synchronized String getCurrentCenterLabel() {
		List<MinerCell> route = activeOrPlannedRoute();
		if (route.isEmpty()) {
			return "-";
		}
		int idx = progress != null ? Math.min(route.size() - 1, progress.currentCellIndex) : 0;
		MinerCell c = route.get(idx);
		return "(" + c.centerX() + ", " + c.centerZ() + ")";
	}

	public synchronized String getNextCenterLabel() {
		List<MinerCell> route = activeOrPlannedRoute();
		if (route.isEmpty()) {
			return "-";
		}
		int nextIdx = progress != null ? progress.currentCellIndex + 1 : 1;
		if (nextIdx >= route.size()) {
			return "Ebene -" + getLayerDropBlocks();
		}
		MinerCell c = route.get(nextIdx);
		return "(" + c.centerX() + ", " + c.centerZ() + ")";
	}

	public synchronized String getNextCellCoordsLabel() {
		return getNextCenterLabel();
	}

	public synchronized int getCurrentRingNumber() {
		List<MinerCell> route = activeOrPlannedRoute();
		if (!route.isEmpty() && progress != null && progress.currentCellIndex < route.size()) {
			return route.get(progress.currentCellIndex).ring() + 1;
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
		return switch (phase) {
			case MOVING_TO_START -> "Zum Startpunkt";
			case ALIGNING_DIRECTION -> "90° Links";
			case DESCENDING_LAYER -> "Ebene -" + getLayerDropBlocks();
			case VERIFYING_LAYER -> "Prüfe Ebene";
			default -> {
				List<MinerCell> route = activeOrPlannedRoute();
				if (progress != null && !route.isEmpty() && progress.currentCellIndex < route.size()) {
					yield route.get(progress.currentCellIndex).turnKind().displayName;
				}
				yield "Bereit";
			}
		};
	}

	public synchronized String getCurrentHeadingLabel() {
		List<MinerCell> route = activeOrPlannedRoute();
		if (progress != null && !route.isEmpty() && progress.currentCellIndex < route.size()) {
			return route.get(progress.currentCellIndex).heading().displayName;
		}
		return MinerFieldOrientation.fromNameOrDefault(ConfigManager.getInstance().getConfig().minerOrientation).displayName;
	}

	public synchronized String getNextActionLabel() {
		return switch (phase) {
			case MOVING_TO_START -> "Startpunkt anfahren";
			case ALIGNING_DIRECTION -> "90° Links";
			case MINING_CELL -> ConfigManager.getInstance().getConfig().minerCellSize + "×"
				+ ConfigManager.getInstance().getConfig().minerCellSize + "-Abbau";
			case MOVING_TO_CELL -> "Mittelpunkt anfahren";
			case DESCENDING_LAYER -> "Ebene -" + getLayerDropBlocks();
			case VERIFYING_LAYER -> "Neue Ebene prüfen";
			case IDLE -> status == MacroStatus.PAUSED ? "Pausiert" : "Startbereit";
		};
	}

	public synchronized String getStartPointLabel() {
		ModConfig cfg = ConfigManager.getInstance().getConfig();
		return "(" + fmtCoord(cfg.minerStartX) + ", " + fmtCoord(cfg.minerStartY) + ", " + fmtCoord(cfg.minerStartZ)
			+ ") • Abbau Y=" + cfg.minerMiningY;
	}

	public synchronized String getLiveCoordsLabel() {
		Minecraft mc = Minecraft.getInstance();
		if (mc != null && mc.player != null) {
			return "X: " + fmtCoord(mc.player.getX())
				+ " | Y: " + fmtCoord(mc.player.getY())
				+ " | Z: " + fmtCoord(mc.player.getZ());
		}
		if (progress != null) {
			return "X: " + fmtCoord(progress.lastSafeX)
				+ " | Y: " + fmtCoord(progress.lastSafeY)
				+ " | Z: " + fmtCoord(progress.lastSafeZ);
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

	private List<MinerCell> activeOrPlannedRoute() {
		if (!currentRoute.isEmpty()) {
			return currentRoute;
		}
		try {
			return MinerRoutePlan.createFromConfig(ConfigManager.getInstance().getConfig()).getCells();
		} catch (Exception e) {
			return List.of();
		}
	}
}
