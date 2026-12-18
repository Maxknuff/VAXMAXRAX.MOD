package com.veylorsky.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.veylorsky.VeylorSkyMod;
import com.veylorsky.client.core.LiveGameDataTracker;
import com.veylorsky.client.core.VeylorCommands;
import com.veylorsky.client.hud.HudManager;
import com.veylorsky.client.qol.ChatEnhancer;
import com.veylorsky.client.qol.InventoryOverlayManager;
import com.veylorsky.client.qol.ItemLockManager;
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
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.network.chat.Component;

import java.util.function.Supplier;

/**
 * Client-Einstiegspunkt der Veylor Skyblock Mod.
 * Verdrahtet Konfiguration, Persistenz, Keybindings (inkl. sicherer Rechts-Shift-Erkennung),
 * HUD, Tracker, QoL und Commands.
 */
public final class VeylorSkyClient implements ClientModInitializer {
	private static final KeyMapping.Category KEY_CATEGORY = KeyMapping.Category.register(VeylorSkyMod.id("general"));

	private static Supplier<Screen> pendingScreenSupplier = null;
	private static int pendingScreenDelayTicks = 0;

	private static KeyMapping openConfigKey;
	private KeyMapping openHudEditorKey;
	private KeyMapping openQuickMenuKey;
	private KeyMapping lockItemKey;
	private KeyMapping toggleHudKey;

	private boolean configKeyWasDown = false;

	public static KeyMapping getOpenConfigKey() {
		return openConfigKey;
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

		openConfigKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.veylorsky.open_config", InputConstants.Type.KEYBOARD, InputConstants.KEY_RSHIFT, KEY_CATEGORY));
		openHudEditorKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.veylorsky.open_hud_editor", InputConstants.Type.KEYBOARD, InputConstants.KEY_H, KEY_CATEGORY));
		openQuickMenuKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.veylorsky.open_quick_menu", InputConstants.Type.KEYBOARD, InputConstants.KEY_K, KEY_CATEGORY));
		lockItemKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.veylorsky.lock_item", InputConstants.Type.KEYBOARD, InputConstants.KEY_L, KEY_CATEGORY));
		toggleHudKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.veylorsky.toggle_hud", InputConstants.Type.KEYBOARD, InputConstants.KEY_O, KEY_CATEGORY));

		HudManager.getInstance().register();
		new ChatEnhancer().register();
		new TooltipEnhancer().register();
		new InventoryOverlayManager(lockItemKey).register();
		new VeylorCommands().register();

		// Ermöglicht das Öffnen per Rechts-Shift auch aus dem Pause-/Titel-Menü (ohne Konflikt mit Textfeldern/Keybinds)
		ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
			if (screen instanceof VeylorConfigScreen || screen instanceof ChatScreen || screen instanceof KeyBindsScreen) {
				return;
			}
			ScreenKeyboardEvents.afterKeyPress(screen).register((s, keyEvent) -> {
				if (s.getFocused() instanceof EditBox box && box.canConsumeInput()) {
					return;
				}
				if (keyEvent.key() == InputConstants.KEY_RSHIFT || KeyMappingHelper.isActiveAndMatches(openConfigKey, keyEvent)) {
					configKeyWasDown = true;
					client.gui.setScreen(new VeylorConfigScreen(s));
				}
			});
		});

		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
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

			boolean configOpenedThisTick = false;
			if (mc.gui.screen() == null) {
				while (openConfigKey.consumeClick()) {
					if (!configOpenedThisTick) {
						mc.gui.setScreen(new VeylorConfigScreen(null));
						configOpenedThisTick = true;
					}
				}
			} else {
				// Verbrauchte Klicks leeren, damit sie nicht verzögert feuern
				while (openConfigKey.consumeClick()) {
				}
			}

			// Robuste Flanken-Erkennung für Rechts-Shift / gebundene Taste, falls ein anderer Mod-Keybind den Klick abfängt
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
}
