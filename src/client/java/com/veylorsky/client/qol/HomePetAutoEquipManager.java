package com.veylorsky.client.qol;

import com.veylorsky.VeylorSkyMod;
import com.veylorsky.client.core.PetEntityScanner;
import com.veylorsky.client.core.VeylorServerDetector;
import com.veylorsky.config.ConfigManager;
import com.veylorsky.config.ModConfig;
import com.veylorsky.skyblock.PetTracker;
import com.veylorsky.util.GermanNumberParser;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.util.Locale;

/**
 * Rüstet nach einem tatsächlich abgeschlossenen {@code /home}-Teleport auf Veylor automatisch
 * das Enderdrachen-Pet ({@code /pet equip Enderdrache}) aus.
 *
 * Schutzmechanismen:
 * - Sendet den Befehl niemals sofort bei Eingabe von {@code /home}.
 * - Wartet auf echtes Teleport-Paket ({@code handleMovePlayer}/{@code handleRespawn}),
 *   Positions-/Dimensionswechsel oder Bestätigungsnachricht sowie kurzes Nachladen der Insel.
 * - Bricht bei Fehler-/Abbruchmeldungen (z. B. kein Home, Cooldown) sofort ab.
 * - Überspringt den Befehl, wenn bereits das Enderdrachen-Pet ausgerüstet ist.
 * - Führt maximal einmal pro {@code /home} aus und verhindert Endlosschleifen oder Wiederholungsversuche.
 */
public final class HomePetAutoEquipManager {
	private static final HomePetAutoEquipManager INSTANCE = new HomePetAutoEquipManager();
	private static final long HOME_PENDING_TIMEOUT_MS = 20_000L;
	private static final long MIN_AUTO_EQUIP_COOLDOWN_MS = 8_000L;
	private static final int SETTLE_TICKS_AFTER_ARRIVAL = 14;

	private boolean pendingHomeTeleport = false;
	private boolean arrivalConfirmed = false;
	private int settleTicksRemaining = 0;
	private long homeCommandSentMs = 0L;
	private long lastAutoEquipSentMs = 0L;
	private boolean awaitingEquipResponse = false;

	private double originX = 0.0;
	private double originY = 0.0;
	private double originZ = 0.0;
	private ResourceKey<Level> originDimension = null;

	public static HomePetAutoEquipManager getInstance() {
		return INSTANCE;
	}

	public synchronized void onCommandSent(String rawCommand, Minecraft mc) {
		ModConfig cfg = ConfigManager.getInstance().getConfig();
		if (!cfg.modEnabled || !cfg.autoEquipEnderdragonOnHome || rawCommand == null) {
			return;
		}
		if (!VeylorServerDetector.getInstance().isOnVeylor()) {
			return;
		}
		String clean = rawCommand.trim().toLowerCase(Locale.ROOT);
		if (clean.startsWith("/")) {
			clean = clean.substring(1).trim();
		}
		if (clean.equals("home") || clean.startsWith("home ")) {
			this.pendingHomeTeleport = true;
			this.arrivalConfirmed = false;
			this.settleTicksRemaining = SETTLE_TICKS_AFTER_ARRIVAL;
			this.homeCommandSentMs = System.currentTimeMillis();
			this.awaitingEquipResponse = false;
			if (mc != null && mc.player != null && mc.level != null) {
				this.originX = mc.player.getX();
				this.originY = mc.player.getY();
				this.originZ = mc.player.getZ();
				this.originDimension = mc.level.dimension();
			} else {
				this.originDimension = null;
			}
		}
	}

	public synchronized void onTeleportPacketReceived() {
		if (!pendingHomeTeleport) {
			return;
		}
		long elapsed = System.currentTimeMillis() - homeCommandSentMs;
		if (elapsed >= 80L && elapsed <= HOME_PENDING_TIMEOUT_MS) {
			markArrived();
		}
	}

	public synchronized void onSystemMessage(String rawText) {
		if (rawText == null || rawText.isBlank()) {
			return;
		}
		String lower = GermanNumberParser.normalizeStyledUnicode(GermanNumberParser.stripFormatting(rawText))
			.toLowerCase(Locale.ROOT);

		if (pendingHomeTeleport) {
			if (containsAny(lower, "kein home", "nicht gefunden", "existiert nicht", "cooldown",
				"wartezeit", "abgebrochen", "fehlgeschlagen", "nicht teleportiert", "keine berechtigung")) {
				resetPending();
				return;
			}
			if (containsAny(lower, "teleportiert", "willkommen auf", "zum home", "zuhause angekommen", "insel betreten")) {
				markArrived();
				return;
			}
		}

		if (awaitingEquipResponse && (System.currentTimeMillis() - lastAutoEquipSentMs) <= 10_000L) {
			if (containsAny(lower, "nicht gefunden", "besitzt kein", "kein solches pet", "nicht freigeschaltet",
				"don't own", "do not have", "nicht im besitz", "unbekanntes pet", "fehler")) {
				this.awaitingEquipResponse = false;
				VeylorSkyMod.LOGGER.info("[VeylorSky] Automatisches Pet-Ausrüsten nach /home abgebrochen (Pet laut Server nicht verfügbar): {}", rawText);
			} else if (containsAny(lower, "ausgerüstet", "beschworen", "equipped", "aktiviert")
				&& (lower.contains("enderdrache") || lower.contains("ender dragon") || lower.contains("pet"))) {
				this.awaitingEquipResponse = false;
				PetTracker.getInstance().updatePet("Enderdrache", "Enderdrache", null, "", true, "/home Auto-Equip");
			}
		}
	}

	public synchronized void onClientTick(Minecraft mc, PetEntityScanner petScanner) {
		if (!pendingHomeTeleport) {
			return;
		}
		ModConfig cfg = ConfigManager.getInstance().getConfig();
		if (!cfg.modEnabled || !cfg.autoEquipEnderdragonOnHome || mc == null || mc.player == null || mc.level == null) {
			resetPending();
			return;
		}
		long now = System.currentTimeMillis();
		if ((now - homeCommandSentMs) > HOME_PENDING_TIMEOUT_MS) {
			resetPending();
			return;
		}

		if (!arrivalConfirmed) {
			boolean dimChanged = originDimension != null && !mc.level.dimension().equals(originDimension);
			double dx = mc.player.getX() - originX;
			double dy = mc.player.getY() - originY;
			double dz = mc.player.getZ() - originZ;
			double distSqr = dx * dx + dy * dy + dz * dz;
			if (dimChanged || distSqr >= 16.0) {
				markArrived();
			} else {
				return;
			}
		}

		if (settleTicksRemaining > 0) {
			settleTicksRemaining--;
			return;
		}

		// Nach Abschluss des Teleports & kurzer Ladezeit einmalig prüfen und ausrüsten
		resetPending();
		if (!VeylorServerDetector.getInstance().isOnVeylor()) {
			return;
		}
		if (petScanner != null) {
			petScanner.scan(mc, true);
		}
		if (PetTracker.getInstance().isEnderdragonEquipped()) {
			return;
		}
		if ((now - lastAutoEquipSentMs) < MIN_AUTO_EQUIP_COOLDOWN_MS) {
			return;
		}
		if (mc.player.connection == null) {
			return;
		}

		String targetPet = cfg.homeAutoEquipPetName == null || cfg.homeAutoEquipPetName.isBlank()
			? "Enderdrache"
			: cfg.homeAutoEquipPetName.trim();
		this.lastAutoEquipSentMs = now;
		this.awaitingEquipResponse = true;
		mc.player.connection.sendCommand("pet equip " + targetPet);
		mc.player.sendOverlayMessage(Component.literal("§b[VeylorSky] §6/pet equip " + targetPet + " §7nach /home ausgeführt"));
	}

	public synchronized void reset() {
		resetPending();
		this.awaitingEquipResponse = false;
	}

	private void markArrived() {
		this.arrivalConfirmed = true;
		this.settleTicksRemaining = SETTLE_TICKS_AFTER_ARRIVAL;
	}

	private void resetPending() {
		this.pendingHomeTeleport = false;
		this.arrivalConfirmed = false;
		this.settleTicksRemaining = 0;
		this.originDimension = null;
	}

	private static boolean containsAny(String text, String... needles) {
		for (String n : needles) {
			if (text.contains(n)) {
				return true;
			}
		}
		return false;
	}
}
