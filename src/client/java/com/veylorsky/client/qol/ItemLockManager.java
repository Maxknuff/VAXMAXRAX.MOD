package com.veylorsky.client.qol;

import com.veylorsky.config.ConfigManager;
import com.veylorsky.config.ModConfig;
import com.veylorsky.util.GermanNumberParser;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * Schützt markierte Items vor versehentlichem Wegwerfen (Q) oder Verkaufen/Verschieben in fremde Menüs.
 */
public final class ItemLockManager {
	private static long lastWarningTimeMs = 0L;

	private ItemLockManager() {
	}

	public static String computeFingerprint(ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return "";
		}
		String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
		String name = GermanNumberParser.stripFormatting(stack.getHoverName().getString());
		ItemLore lore = stack.get(DataComponents.LORE);
		int loreHash = 0;
		if (lore != null && !lore.lines().isEmpty()) {
			StringBuilder sb = new StringBuilder();
			for (Component line : lore.lines()) {
				sb.append(GermanNumberParser.stripFormatting(line.getString())).append('|');
			}
			loreHash = sb.toString().hashCode();
		}
		int enchHash = stack.getEnchantments().hashCode();
		return itemId + "|" + name + "|" + loreHash + "|" + enchHash;
	}

	public static boolean isLocked(ItemStack stack) {
		ModConfig cfg = ConfigManager.getInstance().getConfig();
		if (!cfg.modEnabled || !cfg.itemLockEnabled || stack == null || stack.isEmpty()) {
			return false;
		}
		String fp = computeFingerprint(stack);
		return !fp.isEmpty() && cfg.lockedItemFingerprints.contains(fp);
	}

	public static boolean toggleLock(ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return false;
		}
		ModConfig cfg = ConfigManager.getInstance().getConfig();
		String fp = computeFingerprint(stack);
		if (fp.isEmpty()) {
			return false;
		}
		boolean nowLocked;
		if (cfg.lockedItemFingerprints.contains(fp)) {
			cfg.lockedItemFingerprints.remove(fp);
			nowLocked = false;
		} else {
			cfg.lockedItemFingerprints.add(fp);
			nowLocked = true;
		}
		ConfigManager.getInstance().save();

		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) {
			String itemName = stack.getHoverName().getString();
			Component msg = Component.literal("§b[VeylorSky] §r")
				.append(Component.literal(nowLocked ? "Geschützt: " : "Schutz aufgehoben: ")
					.withStyle(nowLocked ? ChatFormatting.AQUA : ChatFormatting.YELLOW))
				.append(Component.literal(itemName).withStyle(ChatFormatting.WHITE));
			mc.player.sendOverlayMessage(msg);
		}
		mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, nowLocked ? 1.25f : 0.85f));
		return nowLocked;
	}

	public static void notifyBlocked(ItemStack stack) {
		long now = System.currentTimeMillis();
		if (now - lastWarningTimeMs < 750L) {
			return;
		}
		lastWarningTimeMs = now;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) {
			mc.player.sendOverlayMessage(Component.literal("§c§lGeschütztes Item! §7Entsperre es zuerst mit der Schutz-Taste.")
				.withStyle(ChatFormatting.RED));
		}
		mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BASS.value(), 0.75f));
	}
}
