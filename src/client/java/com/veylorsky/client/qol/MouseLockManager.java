package com.veylorsky.client.qol;

import com.veylorsky.config.ConfigManager;
import com.veylorsky.config.ModConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.network.chat.Component;

/**
 * Steuert die optionale Maus-/Kamera-Sperre („Mouse Lock“) für Farming und Mining.
 * - Sperrt ungewollte Kameradrehungen durch den Mauszeiger im Spiel, während das Fenster aktiv bleibt.
 * - Gibt den Mauszeiger beim Öffnen beliebiger Menüs sofort wieder frei.
 * - Escape oder ein erneuter Hotkey-Druck heben die Sperre jederzeit zuverlässig auf.
 */
public final class MouseLockManager {
	private static final MouseLockManager INSTANCE = new MouseLockManager();

	private boolean locked = false;

	public static MouseLockManager getInstance() {
		return INSTANCE;
	}

	public synchronized void toggle(Minecraft mc) {
		ModConfig cfg = ConfigManager.getInstance().getConfig();
		if (!cfg.modEnabled || !cfg.mouseLockFeatureEnabled) {
			unlock(mc, true);
			return;
		}
		if (locked) {
			unlock(mc, false);
		} else {
			lock(mc);
		}
	}

	public synchronized void lock(Minecraft mc) {
		ModConfig cfg = ConfigManager.getInstance().getConfig();
		if (!cfg.modEnabled || !cfg.mouseLockFeatureEnabled) {
			return;
		}
		this.locked = true;
		if (mc != null && mc.gui != null && mc.gui.screen() == null && mc.mouseHandler != null && mc.isWindowActive()) {
			mc.mouseHandler.grabMouse();
		}
		if (mc != null && mc.player != null) {
			mc.player.sendOverlayMessage(Component.literal("§b[VeylorSky] §6Maus gesperrt §7(ESC oder Hotkey zum Freigeben)"));
		}
	}

	public synchronized void unlock(Minecraft mc, boolean silent) {
		boolean wasLocked = this.locked;
		this.locked = false;
		if (wasLocked && !silent && mc != null && mc.player != null) {
			mc.player.sendOverlayMessage(Component.literal("§b[VeylorSky] §aMaus entsperrt"));
		}
	}

	public synchronized void onClientTick(Minecraft mc) {
		if (!locked) {
			return;
		}
		ModConfig cfg = ConfigManager.getInstance().getConfig();
		if (!cfg.modEnabled || !cfg.mouseLockFeatureEnabled || mc == null || mc.player == null) {
			locked = false;
			return;
		}
		if (mc.gui != null && mc.gui.screen() != null) {
			// Sicherstellen, dass der Mauszeiger in Menüs immer vollständig bedienbar ist
			if (mc.mouseHandler != null && mc.mouseHandler.isMouseGrabbed()) {
				mc.mouseHandler.releaseMouse();
			}
			// Wenn PauseScreen (Escape) geöffnet wurde, Sperre vollständig aufheben
			if (mc.gui.screen() instanceof PauseScreen) {
				unlock(mc, false);
			}
		}
	}

	public synchronized boolean isMouseLookLocked() {
		if (!locked) {
			return false;
		}
		ModConfig cfg = ConfigManager.getInstance().getConfig();
		if (!cfg.modEnabled || !cfg.mouseLockFeatureEnabled) {
			locked = false;
			return false;
		}
		Minecraft mc = Minecraft.getInstance();
		return mc != null && mc.gui != null && mc.gui.screen() == null;
	}

	public synchronized boolean isRawLockedState() {
		return locked;
	}
}
