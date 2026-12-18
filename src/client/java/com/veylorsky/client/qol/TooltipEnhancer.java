package com.veylorsky.client.qol;

import com.veylorsky.client.core.VeylorServerDetector;
import com.veylorsky.client.economy.ItemVariantHelper;
import com.veylorsky.config.ConfigManager;
import com.veylorsky.config.ModConfig;
import com.veylorsky.economy.PriceCache;
import com.veylorsky.economy.PriceEntry;
import com.veylorsky.util.NumberFormatter;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;

/**
 * Erweitert Item-Tooltips um reale gespeicherte Veylor-Marktpreise (Basar, AH, /itemwert)
 * passend zur Item-Variante, Stack-Gesamtwert und Item-Schutz-Status.
 */
public final class TooltipEnhancer {
	public void register() {
		ItemTooltipCallback.EVENT.register((stack, tooltipContext, tooltipFlag, lines) -> {
			ModConfig cfg = ConfigManager.getInstance().getConfig();
			if (!cfg.modEnabled || !cfg.enhancedTooltipsEnabled || stack == null || stack.isEmpty()) {
				return;
			}
			if (!VeylorServerDetector.getInstance().areServerFeaturesActive()) {
				return;
			}

			boolean addedSeparator = false;
			if (ItemLockManager.isLocked(stack)) {
				lines.add(Component.literal(" "));
				addedSeparator = true;
				lines.add(Component.literal("🔒 Geschütztes Item (VeylorSky)").withStyle(ChatFormatting.AQUA));
			}

			if (!cfg.priceTrackingEnabled) {
				return;
			}
			String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
			String displayName = stack.getHoverName().getString();
			String variantSig = ItemVariantHelper.computeVariantSignature(stack);
			PriceEntry entry = PriceCache.getInstance().find(itemId, displayName, variantSig, cfg.priceCacheMaxAgeHours);
			if (entry == null) {
				return;
			}

			long now = System.currentTimeMillis();
			String ageText = NumberFormatter.formatRelativeAge(entry.lastUpdatedMs, now);

			if (!addedSeparator) {
				lines.add(Component.literal(" "));
			}
			lines.add(Component.literal("◆ VeylorSky Marktdaten ").withStyle(ChatFormatting.AQUA)
				.append(Component.literal("(" + ageText + ")").withStyle(ChatFormatting.DARK_GRAY)));

			if (cfg.showItemwertInTooltip && entry.itemwertAvg != null && entry.itemwertAvg > 0) {
				lines.add(Component.literal("  Itemwert: ").withStyle(ChatFormatting.GRAY)
					.append(Component.literal(NumberFormatter.formatExactCoins(entry.itemwertAvg) + " Coins")
						.withStyle(ChatFormatting.GOLD)));
			}
			if (cfg.showBazaarPricesInTooltip && entry.bazaarBuyPrice != null && entry.bazaarBuyPrice > 0) {
				lines.add(Component.literal("  Basar Kauf: ").withStyle(ChatFormatting.GRAY)
					.append(Component.literal(NumberFormatter.formatExactCoins(entry.bazaarBuyPrice) + " Coins")
						.withStyle(ChatFormatting.GREEN)));
			}
			if (cfg.showBazaarPricesInTooltip && entry.bazaarSellPrice != null && entry.bazaarSellPrice > 0) {
				lines.add(Component.literal("  Basar Verkauf: ").withStyle(ChatFormatting.GRAY)
					.append(Component.literal(NumberFormatter.formatExactCoins(entry.bazaarSellPrice) + " Coins")
						.withStyle(ChatFormatting.YELLOW)));
			}
			if (cfg.showAhPricesInTooltip && entry.ahLowestBin != null && entry.ahLowestBin > 0) {
				lines.add(Component.literal("  AH Günstigstes: ").withStyle(ChatFormatting.GRAY)
					.append(Component.literal(NumberFormatter.formatExactCoins(entry.ahLowestBin) + " Coins")
						.withStyle(ChatFormatting.AQUA)));
			}

			if (cfg.showStackTotalInTooltip && stack.getCount() > 1) {
				Double preferred = entry.getPreferredUnitPrice();
				if (preferred != null && preferred > 0) {
					double total = preferred * stack.getCount();
					lines.add(Component.literal("  Stack-Wert (" + stack.getCount() + "x): ").withStyle(ChatFormatting.GRAY)
						.append(Component.literal(NumberFormatter.formatCoins(total) + " Coins")
							.withStyle(ChatFormatting.GOLD)));
				}
			}
		});
	}
}
