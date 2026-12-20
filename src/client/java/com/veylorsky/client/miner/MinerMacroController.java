package com.veylorsky.client.miner;

import com.veylorsky.VeylorSkyMod;
import com.veylorsky.config.ConfigManager;
import com.veylorsky.config.ModConfig;
import com.veylorsky.miner.Aim;
import com.veylorsky.miner.MinerStatus;
import com.veylorsky.miner.MiningInput;
import com.veylorsky.miner.Pit;
import com.veylorsky.miner.Pit.Action;
import com.veylorsky.miner.Pit.Face;
import com.veylorsky.miner.Pit.Mode;
import com.veylorsky.miner.Pit.Tile;
import com.veylorsky.miner.ResetRoute;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.Set;

/**
 * Integrierte GrubenMiner-1.3.1-Clientsteuerung für Veylor Skyblock (Minecraft 26.3 / Fabric).
 *
 * Ersetzt das frühere eigene Miner-Makro vollständig durch die funktionierende
 * Bedrock-Gruben-Erkennung, 3×3-Fadenkreuz-Prüfung, weiche Blickkurve ({@link Aim}),
 * serielle 3-Block-Bahnenplanung mit Wenden, Hintergrundbetrieb ({@link MiningInput})
 * sowie automatische Rückkehr nach einem Minen-Reset ({@link ResetRoute}).
 *
 * Nutzt ausschließlich reguläre Minecraft-Spielereingaben (`keyUp`/`keyAttack` + Blickrichtung),
 * keinerlei manipulierte Pakete und keinerlei externe Abhängigkeiten.
 */
public final class MinerMacroController {
	private static final Set<Block> ORES = Set.of(
		Blocks.COAL_ORE, Blocks.IRON_ORE, Blocks.COPPER_ORE, Blocks.GOLD_ORE,
		Blocks.DIAMOND_ORE, Blocks.LAPIS_ORE, Blocks.REDSTONE_ORE, Blocks.EMERALD_ORE,
		Blocks.DEEPSLATE_COAL_ORE, Blocks.DEEPSLATE_IRON_ORE, Blocks.DEEPSLATE_COPPER_ORE,
		Blocks.DEEPSLATE_GOLD_ORE, Blocks.DEEPSLATE_DIAMOND_ORE, Blocks.DEEPSLATE_LAPIS_ORE,
		Blocks.DEEPSLATE_REDSTONE_ORE, Blocks.DEEPSLATE_EMERALD_ORE,
		Blocks.NETHER_QUARTZ_ORE, Blocks.NETHER_GOLD_ORE, Blocks.ANCIENT_DEBRIS
	);

	private static final MinerMacroController INSTANCE = new MinerMacroController();

	private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
	private final MiningInput keys = MiningInput.CLIENT;
	private final Aim aim = new Aim();

	private ClientLevel level;
	private LocalPlayer player;
	private Pit pit;
	private ResetRoute returning;
	private int requestedDepth;
	private int returnTicks;
	private int outsideTicks;
	private boolean cleared;
	private boolean pausedByMenu;

	private Action followThrough;
	private Action action;
	private int age;
	private int idle;
	private int targets;
	private int settle;
	private int checkChunks;
	private int steps;
	private boolean aligned;
	private boolean rotated;
	private float oldYaw;
	private float oldPitch;

	private MinerStatus status = MinerStatus.IDLE;
	private String statusMessage = "Bereit (F8/Hotkey oder /vs miner start)";

	private MinerMacroController() {
	}

	public static MinerMacroController getInstance() {
		return INSTANCE;
	}

	// --- Öffentliche Steuerung ---

	public synchronized int start(Minecraft mc) {
		int depth = ConfigManager.getInstance().getConfig().minerManualDepth;
		return start(mc, depth);
	}

	public synchronized int start(Minecraft mc, int depth) {
		ModConfig cfg = ConfigManager.getInstance().getConfig();
		if (!cfg.modEnabled || !cfg.minerMacroEnabled) {
			return say(mc, "Miner-Makro ist in den Einstellungen deaktiviert.");
		}
		stopInternal(mc, null, MinerStatus.IDLE);
		if (mc == null || mc.player == null || mc.level == null || mc.gameMode == null) {
			statusMessage = "Kein aktives Spiel / Welt geladen.";
			return 0;
		}
		player = mc.player;
		level = mc.level;
		String reason = problem();
		if (reason != null) {
			return stopInternal(mc, reason, MinerStatus.STOPPED);
		}
		if (!player.onGround()) {
			return stopInternal(mc, "Bitte auf festem Boden starten.", MinerStatus.STOPPED);
		}
		pit = Pit.detect(this::block, player.getBlockX(), player.getBlockY(), player.getBlockZ(), depth);
		if (pit == null) {
			return stopInternal(mc,
				"Keine geschlossene Bedrock-Grube erkannt. Auf der oberen Ebene starten. "
					+ "Bei unbekanntem Boden /vs miner start <Tiefe> verwenden.",
				MinerStatus.STOPPED);
		}
		if (!loaded()) {
			return stopInternal(mc, "Grube nicht vollständig geladen. Sichtweite prüfen.", MinerStatus.STOPPED);
		}
		requestedDepth = depth;
		keys.start();
		age = idle = targets = settle = checkChunks = steps = 0;
		pausedByMenu = false;
		status = MinerStatus.ACTIVE;
		statusMessage = buildActiveSummary();
		return say(mc, statusMessage);
	}

	public synchronized int stop(Minecraft mc, String reason) {
		return stopInternal(mc, reason == null ? "Gestoppt." : reason, MinerStatus.STOPPED);
	}

	public synchronized void toggleStartStop(Minecraft mc) {
		if (pit != null) {
			stop(mc, "Gestoppt.");
		} else if (mc != null && mc.gui != null && mc.gui.screen() == null) {
			start(mc);
		}
	}

	public synchronized void toggleCursor(Minecraft mc) {
		if (pit == null || mc == null || mc.gui == null || mc.gui.screen() != null || !mc.isWindowActive()) {
			return;
		}
		keys.toggleCursor();
		if (keys.detached()) {
			mc.mouseHandler.releaseMouse();
		} else {
			mc.mouseHandler.grabMouse();
		}
		say(mc, keys.detached() ? "Maus frei. Hotkey erneut zum Einfangen." : "Maus wieder im Spiel.");
	}

	public synchronized void onDisconnect() {
		stopInternal(Minecraft.getInstance(), null, MinerStatus.IDLE);
	}

	/**
	 * Wertet ausschließlich echte Server-Systemmeldungen auf Veylors Mine-Reset-Hinweis aus.
	 */
	public synchronized void onSystemMessage(String rawText) {
		if (rawText == null || pit == null || !ResetRoute.matches(rawText)) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (player != mc.player || level != mc.level) {
			return;
		}
		release(mc);
		resetAction();
		followThrough = null;
		settle = returnTicks = outsideTicks = 0;
		returning = new ResetRoute(pit, requestedDepth, this::entranceHeight);
		status = MinerStatus.WAITING_RESET;
		statusMessage = "Reset erkannt — warte auf gefüllte Mine.";
		say(mc, statusMessage);
	}

	/**
	 * Muss über {@code ClientTickEvents.START_CLIENT_TICK} aufgerufen werden,
	 * damit Bewegung/Angriff vor {@code Minecraft.handleKeybinds()} anliegen.
	 */
	public synchronized void onStartClientTick(Minecraft mc) {
		if (pit == null) {
			return;
		}
		release(mc);
		ModConfig cfg = ConfigManager.getInstance().getConfig();
		if (!cfg.modEnabled || !cfg.minerMacroEnabled) {
			stopInternal(mc, "Miner-Makro in Einstellungen deaktiviert.", MinerStatus.STOPPED);
			return;
		}
		if (mc == null || player != mc.player || level != mc.level || mc.gameMode == null) {
			stopInternal(mc, null, MinerStatus.IDLE);
			return;
		}
		boolean menuOpen = mc.gui != null && (mc.gui.screen() != null || mc.gui.overlay() != null);
		if (!keys.canPlay(menuOpen, mc.isPaused(), mc.isWindowActive(), mc.mouseHandler.isMouseGrabbed()) || player.isUsingItem()) {
			followThrough = null;
			settle = 0;
			resetAction();
			pausedByMenu = menuOpen || mc.isPaused();
			if (returning == null && !cleared) {
				status = MinerStatus.PAUSED;
				statusMessage = menuOpen ? "Pausiert (Menü geöffnet)" : "Pausiert";
			}
			return;
		}
		pausedByMenu = false;

		String reason = problem();
		if (reason != null) {
			stopInternal(mc, reason, MinerStatus.STOPPED);
			return;
		}
		if (mc.getCameraEntity() != player) {
			stopInternal(mc, "Kamera gewechselt.", MinerStatus.STOPPED);
			return;
		}
		if (returning != null) {
			status = returning.confirmed() ? MinerStatus.RETURNING : MinerStatus.WAITING_RESET;
			returnFromEntrance(mc);
			return;
		}
		if (!pit.inside(player.getBlockX(), player.getBlockZ()) || player.getY() < pit.bottom - .05
			|| player.getY() > pit.top + 1 || ((outsideTicks > 0 || ++checkChunks % 20 == 0) && !loaded())) {
			// Das Positionspaket kann einige Ticks vor der Servermeldung eintreffen.
			resetAction();
			followThrough = null;
			settle = 0;
			if (++outsideTicks > 60) {
				stopInternal(mc, "Grube verlassen oder nicht mehr vollständig geladen.", MinerStatus.STOPPED);
			}
			return;
		}
		outsideTicks = 0;
		if (cleared) {
			status = MinerStatus.CLEARED;
			statusMessage = "Grube leer — warte auf nächsten Reset.";
			return;
		}
		status = MinerStatus.ACTIVE;
		if (!player.onGround()) {
			followThrough = null;
			settle = 0;
			resetAction();
			return;
		}
		if (settle > 0) {
			settle--;
			advanceAfterHit(mc);
			return;
		}
		if (action == null) {
			if (followThrough == null && player.getDeltaMovement().horizontalDistanceSqr() > .0016) {
				return;
			}
			followThrough = null;
			action = pit.next(player.getX(), player.getBlockY(), player.getZ(),
				player.getEyeY() - player.getY(), player.blockInteractionRange() - .05);
			if (action.mode() == Mode.DONE) {
				cleared = true;
				resetAction();
				status = MinerStatus.CLEARED;
				statusMessage = "Grube leer — warte auf nächsten Reset.";
				say(mc, statusMessage);
				return;
			}
			if (action.mode() == Mode.BLOCKED) {
				stopInternal(mc, "Kein sicherer Weg oder Restblöcke verdeckt. Position prüfen und neu starten.", MinerStatus.STOPPED);
				return;
			}
		}
		if (++age > 200 || ++idle > 3600 || steps > 384) {
			stopInternal(mc, "Kein Fortschritt. Prüfe Werkzeug, Ziel und Weg.", MinerStatus.STOPPED);
			return;
		}
		if (action.mode() == Mode.WALK) {
			walk(mc);
		} else {
			mine(mc);
		}
		statusMessage = buildActiveSummary();
	}

	/**
	 * Muss über {@code ClientTickEvents.END_CLIENT_TICK} aufgerufen werden,
	 * damit die Kamera zwischen zwei Simulationsticks weich interpoliert wird.
	 */
	public synchronized void onEndClientTick(Minecraft mc) {
		if (rotated && player != null && mc != null && mc.player == player) {
			player.yRotO = oldYaw;
			player.xRotO = oldPitch;
		}
		rotated = false;
	}

	// --- Interne GrubenMiner-1.3.1-Logik ---

	private int say(Minecraft mc, String text) {
		if (mc != null && mc.player != null) {
			mc.player.sendSystemMessage(Component.literal("§b[VeylorSky Miner] §f" + text));
		}
		VeylorSkyMod.LOGGER.info("[Miner] {}", text);
		return 1;
	}

	private String buildActiveSummary() {
		if (pit == null) {
			return "Aus";
		}
		return pit.getWidthX() + " × " + pit.getLengthZ()
			+ " • " + pit.progress()
			+ " • Untergrenze Y=" + pit.bottom
			+ " • " + targets + " Ziele";
	}

	private Tile block(int x, int y, int z) {
		if (level == null || y < level.getMinY() || y > level.getMaxY()) {
			return Tile.OTHER;
		}
		var state = level.getBlockState(pos.set(x, y, z));
		if (state.isAir()) {
			return Tile.AIR;
		}
		Block b = state.getBlock();
		if (b == Blocks.BEDROCK) {
			return Tile.WALL;
		}
		if (b == Blocks.DEEPSLATE_BRICKS) {
			return Tile.ENTRY;
		}
		if (b == Blocks.DEEPSLATE || b == Blocks.COBBLED_DEEPSLATE || b == Blocks.TUFF
			|| b == Blocks.STONE || b == Blocks.COBBLESTONE) {
			return Tile.ROCK;
		}
		return ORES.contains(b) ? Tile.ORE : Tile.OTHER;
	}

	private boolean loaded() {
		if (level == null || pit == null) {
			return false;
		}
		for (int x = (pit.left - 1) >> 4; x <= (pit.right + 1) >> 4; x++) {
			for (int z = (pit.near - 1) >> 4; z <= (pit.far + 1) >> 4; z++) {
				if (!level.hasChunk(x, z)) {
					return false;
				}
			}
		}
		return true;
	}

	private String problem() {
		if (player == null) {
			return "Kein Spieler vorhanden.";
		}
		if (!player.isAlive() || player.isSpectator() || player.isPassenger()
			|| player.getAbilities().flying || player.isInWater() || player.isInLava()) {
			return "Zum Abbauen auf trockenem Boden stehen.";
		}
		ItemStack stack = player.getMainHandItem();
		if (stack.isEmpty() || !stack.typeHolder().is(ItemTags.PICKAXES)) {
			return "Nimm deine 3×3-Spitzhacke in die Haupthand.";
		}
		if (stack.isDamageableItem() && stack.getMaxDamage() - stack.getDamageValue() <= 10) {
			return "Nur noch 10 oder weniger Haltbarkeit.";
		}
		return null;
	}

	private void release(Minecraft mc) {
		if (mc != null && mc.options != null) {
			if (keys.forward) {
				mc.options.keyUp.setDown(false);
			}
			if (keys.attack) {
				mc.options.keyAttack.setDown(false);
			}
		}
		keys.clear();
	}

	private void resetAction() {
		action = null;
		aligned = false;
		age = 0;
		aim.reset();
	}

	private int stopInternal(Minecraft mc, String reason, MinerStatus nextStatus) {
		release(mc);
		boolean recapture = keys.detached();
		keys.stop();
		if (recapture && mc != null && mc.isWindowActive() && mc.gui != null
			&& mc.gui.screen() == null && mc.gui.overlay() == null && mc.mouseHandler != null) {
			mc.mouseHandler.grabMouse();
		}
		followThrough = null;
		resetAction();
		pit = null;
		returning = null;
		cleared = false;
		pausedByMenu = false;
		outsideTicks = returnTicks = 0;
		player = null;
		level = null;
		status = nextStatus;
		statusMessage = reason != null ? reason : "Bereit";
		if (reason != null) {
			say(mc, reason);
		}
		return 1;
	}

	private double entranceHeight(int x, int z, int surface) {
		if (level == null || !level.hasChunk(x >> 4, z >> 4)) {
			return Double.NaN;
		}
		for (int h = surface - 2; h <= surface + 3; h++) {
			var state = level.getBlockState(pos.set(x, h, z));
			if (state.isAir() || !state.getFluidState().isEmpty()) {
				continue;
			}
			Block block = state.getBlock();
			if (block == Blocks.MAGMA_BLOCK || block == Blocks.CACTUS || block == Blocks.CAMPFIRE
				|| block == Blocks.SOUL_CAMPFIRE) {
				continue;
			}
			double top;
			if (state.isCollisionShapeFullBlock(level, pos)) {
				top = h + 1;
			} else if (block instanceof SlabBlock || block instanceof StairBlock) {
				top = h + state.getCollisionShape(level, pos).max(Direction.Axis.Y);
			} else {
				continue;
			}
			if (entranceAir(x, h + 1, z) && entranceAir(x, h + 2, z)) {
				return top;
			}
		}
		return Double.NaN;
	}

	private boolean entranceAir(int x, int y, int z) {
		var state = level.getBlockState(pos.set(x, y, z));
		return state.getFluidState().isEmpty() && state.getCollisionShape(level, pos).isEmpty()
			&& state.getBlock() != Blocks.FIRE && state.getBlock() != Blocks.SOUL_FIRE;
	}

	private void returnFromEntrance(Minecraft mc) {
		if (++returnTicks > 1800) {
			stopInternal(mc, returning.confirmed()
				? "Mine gefüllt, aber Rückweg blockiert. Auf der Erzfläche neu starten."
				: "Keine gefüllte Erzfläche erkannt. Auf der Erzfläche neu starten.",
				MinerStatus.STOPPED);
			return;
		}
		if (!player.onGround() || !loaded()) {
			resetAction();
			return;
		}
		int x = player.getBlockX();
		int z = player.getBlockZ();
		double y = player.getY();
		if (action == null) {
			if (player.getDeltaMovement().horizontalDistanceSqr() > .0016) {
				return;
			}
			boolean alreadyConfirmed = returning.confirmed();
			ResetRoute.Step step = returning.next(x, y, z);
			if (!alreadyConfirmed && returning.confirmed()) {
				statusMessage = "Mine ist wieder gefüllt — prüfe Rückweg.";
				say(mc, statusMessage);
			}
			switch (step.mode()) {
				case WAIT -> {
					statusMessage = returning.confirmed()
						? "Mine gefüllt — prüfe sicheren Rückweg..."
						: "Warte nach Reset auf gefüllte Erzfläche...";
					return;
				}
				case STOP -> {
					stopInternal(mc, "Eingang liegt zu weit von der bisherigen Mine entfernt.", MinerStatus.STOPPED);
					return;
				}
				case RESUME -> {
					pit = step.pit();
					returning = null;
					cleared = false;
					age = idle = targets = settle = checkChunks = steps = outsideTicks = 0;
					resetAction();
					status = MinerStatus.ACTIVE;
					statusMessage = "Wieder in der Mine — starte Bahnen von oben.";
					say(mc, statusMessage);
					return;
				}
				case WALK -> action = new Action(Mode.WALK, step.x(), player.getBlockY(), step.z(), null);
			}
		}
		if (++age > 80) {
			stopInternal(mc, "Rückweg blockiert. Bitte Position prüfen.", MinerStatus.STOPPED);
			return;
		}
		double dx = action.x() + .5 - player.getX();
		double dz = action.z() + .5 - player.getZ();
		if (dx * dx + dz * dz < .105 || Math.abs(action.x() - x) + Math.abs(action.z() - z) > 1
			|| !returning.safeStep(action.x(), y, action.z())) {
			resetAction();
			return;
		}
		if (look(dx, 0, dz)) {
			keys.forward = true;
			mc.options.keyUp.setDown(true);
		}
		statusMessage = "Mine gefüllt — laufe zurück zur Erzfläche.";
	}

	private boolean look(double dx, double dy, double dz) {
		oldYaw = player.getYRot();
		oldPitch = player.getXRot();
		double horizontal = Math.hypot(dx, dz);
		boolean vertical = horizontal < .22 && Math.abs(dy) > 1;
		float yaw = vertical ? oldYaw : (float) Math.toDegrees(Math.atan2(-dx, dz));
		float pitch = (float) -Math.toDegrees(Math.atan2(dy, vertical ? 0 : horizontal));
		if (action != null && action.mode() == Mode.WALK) {
			pitch = Math.clamp(oldPitch, -10f, 10f);
		}
		boolean ready = aim.step(oldYaw, oldPitch, yaw, pitch);
		player.setYRot(aim.yaw);
		player.setXRot(aim.pitch);
		rotated = true;
		return ready;
	}

	private void walk(Minecraft mc) {
		double dx = action.x() + .5 - player.getX();
		double dz = action.z() + .5 - player.getZ();
		if (!pit.walkable(action.x(), action.y(), action.z()) || player.getBlockY() != action.y()) {
			resetAction();
			return;
		}
		if (dx * dx + dz * dz < .105) {
			steps++;
			resetAction();
			return;
		}
		if (!look(dx, 0, dz)) {
			return;
		}
		mc.options.keyUp.setDown(true);
		keys.forward = true;
	}

	private void advanceAfterHit(Minecraft mc) {
		if (followThrough == null) {
			return;
		}
		Face f = followThrough.face();
		double yaw = Math.toRadians(player.getYRot());
		double heading = Math.sin(yaw) * f.dx - Math.cos(yaw) * f.dz;
		if (heading < .97 || !pit.canAdvance(followThrough, player.getX(), player.getBlockY(), player.getZ())) {
			followThrough = null;
			return;
		}
		keys.forward = true;
		mc.options.keyUp.setDown(true);
	}

	private void mine(Minecraft mc) {
		int x = action.x();
		int y = action.y();
		int z = action.z();
		Face face = action.face();
		if (block(x, y, z) == Tile.AIR) {
			targets++;
			idle = steps = 0;
			followThrough = aligned ? action : null;
			advanceAfterHit(mc);
			settle = 2;
			resetAction();
			return;
		}
		if (pit.footprint(x, y, z, face) < 0 || (y < player.getBlockY() && !pit.walkableAfterDrop(x, y, z))) {
			resetAction();
			return;
		}
		if (!look(x + .5 + .5 * face.dx - player.getX(), y + .5 + .5 * face.dy - player.getEyeY(),
			z + .5 + .5 * face.dz - player.getZ())) {
			return;
		}
		if (!aligned) {
			aligned = true;
			return;
		}
		HitResult hit = player.raycastHitResult(1f, player);
		if (!(hit instanceof BlockHitResult b) || hit.getType() != HitResult.Type.BLOCK
			|| !b.getBlockPos().equals(pos.set(x, y, z)) || !b.getDirection().name().equals(face.name())) {
			if (age > 40) {
				resetAction();
			}
			return;
		}
		keys.strike(pit, action, player.getX(), player.getBlockY(), player.getZ());
		mc.options.keyAttack.setDown(true);
		if (keys.forward) {
			mc.options.keyUp.setDown(true);
		}
	}

	// --- Getter für GUI, HUD & Befehle ---

	public synchronized MinerStatus getStatus() {
		return status;
	}

	public synchronized boolean isRunning() {
		return pit != null;
	}

	public synchronized boolean isPausedByMenu() {
		return pausedByMenu;
	}

	public synchronized boolean isWaitingForReset() {
		return returning != null;
	}

	public synchronized boolean isCleared() {
		return cleared;
	}

	public synchronized boolean isCursorDetached() {
		return keys.detached();
	}

	public synchronized String getStatusMessage() {
		return statusMessage;
	}

	public synchronized String getPitDimensionsLabel() {
		if (pit == null) {
			return "Automatisch (3×3 – 96×96)";
		}
		return pit.getWidthX() + " × " + pit.getLengthZ();
	}

	public synchronized String getLaneProgressLabel() {
		if (pit == null) {
			return "-";
		}
		if (returning != null) {
			return returning.confirmed() ? "Rückweg" : "Warte auf Reset";
		}
		if (cleared) {
			return "Leer";
		}
		return pit.progress();
	}

	public synchronized String getBottomYLabel() {
		if (pit == null) {
			int d = ConfigManager.getInstance().getConfig().minerManualDepth;
			return d > 0 ? ("Manuell (-" + d + ")") : "Auto (Bedrock)";
		}
		return "Y=" + pit.bottom;
	}

	public synchronized int getTargetsMined() {
		return targets;
	}

	public synchronized String getCurrentActionLabel() {
		if (pit == null) {
			return "Bereit";
		}
		if (returning != null) {
			return returning.confirmed() ? "Zurück zur Mine" : "Warte auf Füllung";
		}
		if (cleared) {
			return "Warte auf Reset";
		}
		if (action == null) {
			return "Plane nächsten Schritt";
		}
		return action.mode() == Mode.WALK ? "Laufe" : "3×3-Abbau (" + action.x() + ", " + action.y() + ", " + action.z() + ")";
	}
}
