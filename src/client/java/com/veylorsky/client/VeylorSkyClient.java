package com.veylorsky.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.veylorsky.VeylorSkyMod;
import com.veylorsky.client.core.LiveGameDataTracker;
import com.veylorsky.client.core.VeylorCommands;
import com.veylorsky.client.hud.HudManager;
import com.veylorsky.client.miner.MinerMacroController;
import com.veylorsky.client.qol.ChatEnhancer;
import com.veylorsky.client.qol.InventoryOverlayManager;
import com.veylorsky.client.qol.ItemLockManager;
import com.veylorsky.client.qol.MouseLockManager;
import com.veylorsky.client.qol.TooltipEnhancer;
import com.veylorsky.client.ui.HudEditorScreen;
import com.veylorsky.client.ui.QuickMenuScreen;
import com.veylorsky.client.ui.VeylorConfigScreen;
import com.veylorsky.config.ConfigManager;
import com.veylorsky.config.ModConfig;
import com.veylorsky.economy.PriceCache;
import com.veylorsky.skyblock.DungeonTracker;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.function.Supplier;

/**
 * Client-Einstiegspunkt der Veylor Skyblock Mod.
 * Alle Keybindings starten standardmäßig unbelegt ({@link InputConstants#UNKNOWN}) und lassen sich
 * im Mod-Menü unter „Controls / Tastaturbelegung“ sowie in den Minecraft-Steuerungseinstellungen frei festlegen.
 */
public final class VeylorSkyClient implements ClientModInitializer {
	private static final KeyMapping.Category KEY_CATEGORY = KeyMapping.Category.register(VeylorSkyMod.id("general"));

	private static Supplier<Screen> pendingScreenSupplier = null;
	private static int pendingScreenDelayTicks = 0;

	private static KeyMapping openConfigKey;
	private static KeyMapping toggleHudKey;
	private static KeyMapping openHudEditorKey;
	private static KeyMapping openQuickMenuKey;
	private static KeyMapping lockItemKey;
	private static KeyMapping mouseLockKey;
	private static KeyMapping startSessionKey;
	private static KeyMapping stopSessionKey;
	private static KeyMapping minerToggleKey;
	private static KeyMapping minerEmergencyStopKey;
	private static KeyMapping minerCursorKey;
	private static List<KeyMapping> modKeyMappings = List.of();

	private boolean configKeyWasDown = false;
	private boolean mouseLockKeyWasDown = false;

	public static KeyMapping getOpenConfigKey() {
		return openConfigKey;
	}

	public static List<KeyMapping> getModKeyMappings() {
		return modKeyMappings;
	}

	/**
	 * Öffnet einen Screen verzögert im nächsten Client-Tick, damit z. B. das Schließen
	 * des Chat-Screens nach einem Slash-Befehl den neuen Screen nicht sofort überschreibt.
	 */
	public static void scheduleScreenOpen(Supplier<Screen> screenSupplier) {
		pendingScreenSupplier = screenSupplier;
		pendingScreenDelayTicks = 1;
	}

	@Override
	public void onInitializeClient() {
		ConfigManager.getInstance();
		PriceCache.getInstance();
		DungeonTracker.getInstance();

		int unbound = InputConstants.UNKNOWN.getValue();
		openConfigKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.veylorsky.open_config", InputConstants.Type.KEYBOARD, unbound, KEY_CATEGORY));
		toggleHudKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.veylorsky.toggle_hud", InputConstants.Type.KEYBOARD, unbound, KEY_CATEGORY));
		openHudEditorKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.veylorsky.open_hud_editor", InputConstants.Type.KEYBOARD, unbound, KEY_CATEGORY));
		openQuickMenuKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.veylorsky.open_quick_menu", InputConstants.Type.KEYBOARD, unbound, KEY_CATEGORY));
		lockItemKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.veylorsky.lock_item", InputConstants.Type.KEYBOARD, unbound, KEY_CATEGORY));
		mouseLockKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.veylorsky.mouse_lock", InputConstants.Type.KEYBOARD, unbound, KEY_CATEGORY));
		startSessionKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.veylorsky.start_session", InputConstants.Type.KEYBOARD, unbound, KEY_CATEGORY));
		stopSessionKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.veylorsky.stop_session", InputConstants.Type.KEYBOARD, unbound, KEY_CATEGORY));
		minerToggleKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.veylorsky.miner_toggle", InputConstants.Type.KEYBOARD, unbound, KEY_CATEGORY));
		minerEmergencyStopKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.veylorsky.miner_emergency_stop", InputConstants.Type.KEYBOARD, unbound, KEY_CATEGORY));
		minerCursorKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.veylorsky.miner_cursor", InputConstants.Type.KEYBOARD, unbound, KEY_CATEGORY));

		modKeyMappings = List.of(
			openConfigKey, toggleHudKey, openHudEditorKey, openQuickMenuKey,
			lockItemKey, mouseLockKey, startSessionKey, stopSessionKey,
			minerToggleKey, minerEmergencyStopKey, minerCursorKey
		);

		HudManager.getInstance().register();
		new ChatEnhancer().register();
		new TooltipEnhancer().register();
		new InventoryOverlayManager(lockItemKey).register();
		new VeylorCommands().register();

		// Ermöglicht das Öffnen des Hauptmenüs per frei belegtem Hotkey auch aus dem Pause-/Titelmenü
		ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
			if (screen instanceof VeylorConfigScreen || screen instanceof ChatScreen || screen instanceof KeyBindsScreen) {
				return;
			}
			ScreenKeyboardEvents.afterKeyPress(screen).register((s, keyEvent) -> {
				if (openConfigKey == null || openConfigKey.isUnbound()) {
					return;
				}
				if (s.getFocused() instanceof EditBox box && box.canConsumeInput()) {
					return;
				}
				if (KeyMappingHelper.isActiveAndMatches(openConfigKey, keyEvent)) {
					configKeyWasDown = true;
					client.gui.setScreen(new VeylorConfigScreen(s));
				}
			});
			ScreenMouseEvents.afterMouseClick(screen).register((s, mouseEvent, consumed) -> {
				if (consumed || openConfigKey == null || openConfigKey.isUnbound()) {
					return false;
				}
				if (s.getFocused() instanceof EditBox box && box.canConsumeInput()) {
					return false;
				}
				if (openConfigKey.matchesMouse(mouseEvent)) {
					client.gui.setScreen(new VeylorConfigScreen(s));
					return true;
				}
				return false;
			});
		});

		ClientTickEvents.START_CLIENT_TICK.register(mc ->
			MinerMacroController.getInstance().onStartClientTick(mc)
		);

		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			MinerMacroController.getInstance().onEndClientTick(mc);
			LiveGameDataTracker.getInstance().onClientTick(mc);

			// Geplante Screens (z. B. über /vs Command) sicher nach ChatScreen-Close öffnen
			if (pendingScreenSupplier != null) {
				if (pendingScreenDelayTicks > 0) {
					pendingScreenDelayTicks--;
				} else {
					Supplier<Screen> supplier = pendingScreenSupplier;
					pendingScreenSupplier = null;
					mc.gui.setScreen(supplier.get());
					return;
				}
			}

			// Escape gibt eine aktive Maus-Sperre jederzeit zuverlässig frei
			if (MouseLockManager.getInstance().isRawLockedState() && mc.isWindowActive()
				&& InputConstants.isKeyDown(InputConstants.KEY_ESCAPE)) {
				MouseLockManager.getInstance().unlock(mc, false);
			}

			boolean configOpenedThisTick = false;
			if (mc.gui.screen() == null && !openConfigKey.isUnbound()) {
				while (openConfigKey.consumeClick()) {
					if (!configOpenedThisTick) {
						mc.gui.setScreen(new VeylorConfigScreen(null));
						configOpenedThisTick = true;
					}
				}
			} else {
				while (openConfigKey.consumeClick()) {
				}
			}

			// Flanken-Erkennung für frei gebundene Tastatur-Config-Taste (auch bei Mehrfachbelegung)
			InputConstants.Key boundConfigKey = KeyMappingHelper.getBoundKeyOf(openConfigKey);
			boolean isDownNow = !openConfigKey.isUnbound()
				&& boundConfigKey.getType() == InputConstants.Type.KEYBOARD
				&& mc.isWindowActive()
				&& InputConstants.isKeyDown(boundConfigKey.getValue());
			if (isDownNow && !configKeyWasDown && !configOpenedThisTick && mc.gui.screen() == null) {
				mc.gui.setScreen(new VeylorConfigScreen(null));
			}
			configKeyWasDown = isDownNow;

			if (mc.gui.screen() != null) {
				drainIdleClicks();
				return;
			}

			while (openHudEditorKey.consumeClick()) {
				mc.gui.setScreen(new HudEditorScreen(null));
			}
			while (openQuickMenuKey.consumeClick()) {
				if (ConfigManager.getInstance().getConfig().quickMenuEnabled) {
					mc.gui.setScreen(new QuickMenuScreen(null));
				}
			}
			while (lockItemKey.consumeClick()) {
				if (mc.player != null && ConfigManager.getInstance().getConfig().itemLockEnabled) {
					ItemLockManager.toggleLock(mc.player.getInventory().getSelectedItem());
				}
			}
			while (toggleHudKey.consumeClick()) {
				ModConfig cfg = ConfigManager.getInstance().getConfig();
				cfg.hudMasterEnabled = !cfg.hudMasterEnabled;
				ConfigManager.getInstance().save();
				if (mc.player != null) {
					mc.player.sendOverlayMessage(Component.literal("§b[VeylorSky] §fHUD: "
						+ (cfg.hudMasterEnabled ? "§aAktiviert" : "§cAusgeblendet")));
				}
			}

			boolean mouseLockToggledThisTick = false;
			while (mouseLockKey.consumeClick()) {
				if (!mouseLockToggledThisTick) {
					MouseLockManager.getInstance().toggle(mc);
					mouseLockToggledThisTick = true;
				}
			}
			InputConstants.Key boundMouseKey = KeyMappingHelper.getBoundKeyOf(mouseLockKey);
			boolean mouseKeyDownNow = !mouseLockKey.isUnbound()
				&& boundMouseKey.getType() == InputConstants.Type.KEYBOARD
				&& mc.isWindowActive()
				&& InputConstants.isKeyDown(boundMouseKey.getValue());
			if (mouseKeyDownNow && !mouseLockKeyWasDown && !mouseLockToggledThisTick) {
				MouseLockManager.getInstance().toggle(mc);
			}
			mouseLockKeyWasDown = mouseKeyDownNow;

			while (startSessionKey.consumeClick()) {
				LiveGameDataTracker.getInstance().startFullSession();
				if (mc.player != null) {
					mc.player.sendOverlayMessage(Component.literal("§b[VeylorSky] §aSession gestartet (00:00)"));
				}
			}
			while (stopSessionKey.consumeClick()) {
				LiveGameDataTracker.getInstance().endFullSession();
				if (mc.player != null) {
					mc.player.sendOverlayMessage(Component.literal("§b[VeylorSky] §eSession beendet"));
				}
			}
			while (minerToggleKey.consumeClick()) {
				MinerMacroController.getInstance().toggleStartStop(mc);
			}
			while (minerEmergencyStopKey.consumeClick()) {
				MinerMacroController.getInstance().stop(mc, "Not-Aus-Hotkey gedrückt.");
			}
			while (minerCursorKey.consumeClick()) {
				MinerMacroController.getInstance().toggleCursor(mc);
			}
		});

		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			LiveGameDataTracker.getInstance().onDisconnect();
			ConfigManager.getInstance().save();
		});

		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
			PriceCache.getInstance().save();
			ConfigManager.getInstance().save();
		});

		VeylorSkyMod.LOGGER.info("{} Client-Systeme erfolgreich geladen.", VeylorSkyMod.MOD_NAME);
	}

	private static void drainIdleClicks() {
		for (KeyMapping km : modKeyMappings) {
			while (km.consumeClick()) {
			}
		}
	}
}
