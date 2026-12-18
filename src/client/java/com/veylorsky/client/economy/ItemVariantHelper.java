package com.veylorsky.client.economy;

import com.veylorsky.util.GermanNumberParser;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.ItemEnchantments;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Erzeugt eine deterministische Varianten-Signatur für ein {@link ItemStack} anhand seiner
 * Attribute (Verzauberungen, gespeicherte Buch-Verzauberungen, Tranktyp, Custom-Model, Seltenheit),
 * damit verschiedene Item-Varianten im {@code PriceCache} und beim Inventory Value niemals verwechselt werden.
 */
public final class ItemVariantHelper {
	private static final List<String> RARITY_MARKERS = List.of(
		"mythisch", "mythic", "legendär", "legendary", "episch", "epic",
		"selten", "rare", "ungewöhnlich", "uncommon", "spezial", "special"
	);

	private ItemVariantHelper() {
	}

	public static String computeVariantSignature(ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return "";
		}
		List<String> parts = new ArrayList<>();

		// 1. Verzauberungen auf Ausrüstung / Werkzeug
		ItemEnchantments ench = stack.get(DataComponents.ENCHANTMENTS);
		if (ench != null && !ench.isEmpty()) {
			parts.add("e:" + formatEnchantments(ench));
		}

		// 2. Gespeicherte Verzauberungen (z. B. Verzauberte Bücher)
		ItemEnchantments stored = stack.get(DataComponents.STORED_ENCHANTMENTS);
		if (stored != null && !stored.isEmpty()) {
			parts.add("se:" + formatEnchantments(stored));
		}

		// 3. Tränke / Pfeile
		PotionContents potion = stack.get(DataComponents.POTION_CONTENTS);
		if (potion != null) {
			potion.potion().ifPresent(holder -> parts.add("pot:" + holder.getRegisteredName()));
			if (!potion.customEffects().isEmpty()) {
				parts.add("ce:" + potion.customEffects().size());
			}
		}

		// 4. Custom Model Data (z. B. Custom-Items / Texturen auf Veylor)
		CustomModelData cmd = stack.get(DataComponents.CUSTOM_MODEL_DATA);
		if (cmd != null) {
			parts.add("cmd:" + cmd.hashCode());
		}

		// 5. Seltenheit / Custom-Lore-Attribute (ohne Auktions-/Basar-Menüzeilen)
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore != null && !lore.lines().isEmpty()) {
			String rarity = detectRarity(lore.lines());
			if (!rarity.isEmpty()) {
				parts.add("r:" + rarity);
			}
		}

		if (parts.isEmpty()) {
			return "";
		}
		return String.join(";", parts);
	}

	private static String formatEnchantments(ItemEnchantments enchantments) {
		List<String> list = new ArrayList<>();
		enchantments.entrySet().forEach(e -> {
			String id = e.getKey().getRegisteredName();
			list.add(id + "=" + e.getIntValue());
		});
		Collections.sort(list);
		return String.join(",", list);
	}

	private static String detectRarity(List<Component> lines) {
		for (Component line : lines) {
			String norm = GermanNumberParser.normalizeStyledUnicode(line.getString()).toLowerCase(Locale.ROOT);
			if (norm.contains("preis") || norm.contains("gebot") || norm.contains("verkäufer") || norm.contains("klicke")) {
				continue;
			}
			for (String marker : RARITY_MARKERS) {
				if (norm.contains(marker)) {
					return marker;
				}
			}
		}
		return "";
	}
}
