package com.veylorsky.client.economy;

import com.veylorsky.client.core.VeylorServerDetector;
import com.veylorsky.config.ConfigManager;
import com.veylorsky.config.ModConfig;
import com.veylorsky.economy.LorePriceParser;
import com.veylorsky.economy.PriceCache;
import com.veylorsky.skyblock.PetTracker;
import com.veylorsky.skyblock.SkillTracker;
import com.veylorsky.util.GermanNumberParser;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.OptionalDouble;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Liest passiv reale Preise und Skill-Fortschritte aus geöffneten Veylor-Menüs (Basar, Auktionshaus, Markt, /skills).
 * Achtet auf exakte Menütitel-Erkennung und Item-Varianten, damit keine fremden Menüs falsch gescraped werden.
 */
public final class ContainerScreenScraper {
	private static final Pattern AH_WORD_PATTERN = Pattern.compile("\\bah\\b", Pattern.CASE_INSENSITIVE);
	private static final Pattern SKILL_HEADER_PATTERN = Pattern.compile(
		"([A-Za-zÄÖÜäöüß\\- ]{3,24})\\s+(?:Level|Stufe|Lvl)\\s+(\\d+)",
		Pattern.CASE_INSENSITIVE
	);
	private static final Pattern XP_FRACTION_PATTERN = Pattern.compile(
		"([\\d.,]+\\s*(?:k|tsd|m|mio)?)\\s*/\\s*([\\d.,]+\\s*(?:k|tsd|m|mio)?)\\s*(?:XP|EP)?",
		Pattern.CASE_INSENSITIVE
	);

	private int scanTickCounter = 0;

	public void onContainerTick(AbstractContainerScreen<?> screen) {
		scanTickCounter++;
		if (scanTickCounter % 8 != 0) {
			return;
		}
		ModConfig cfg = ConfigManager.getInstance().getConfig();
		if (!cfg.modEnabled || !VeylorServerDetector.getInstance().areServerFeaturesActive()) {
			return;
		}

		String title = GermanNumberParser.normalizeStyledUnicode(screen.getTitle().getString()).toLowerCase(Locale.ROOT);
		boolean isBazaar = title.contains("basar") || title.contains("bazaar")
			|| title.contains("kaufauftrag") || title.contains("verkaufsauftrag") || title.contains("börse");
		boolean isAuction = title.contains("auktion") || title.contains("auction") || AH_WORD_PATTERN.matcher(title).find();
		boolean isMarket = !isAuction && !isBazaar && (title.contains("markt") || title.contains("market")
			|| title.contains("shop") || title.contains("händler") || title.contains("itemwert") || title.contains("angebote"));
		boolean isMarketMenu = isBazaar || isAuction || isMarket;
		boolean isSkillMenu = title.contains("skill") || title.contains("fähigkeit");
		boolean isPetMenu = title.contains("pet") || title.contains("haustier") || title.contains("begleiter");

		if (!isMarketMenu && !isSkillMenu && !isPetMenu) {
			return;
		}

		for (Slot slot : screen.getMenu().slots) {
			if (slot.container instanceof Inventory) {
				continue;
			}
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) {
				continue;
			}
			ItemLore lore = stack.get(DataComponents.LORE);
			if (lore == null || lore.lines().isEmpty()) {
				continue;
			}
			List<String> lines = new ArrayList<>(lore.lines().size());
			for (Component c : lore.lines()) {
				lines.add(c.getString());
			}
			String displayName = GermanNumberParser.stripFormatting(stack.getHoverName().getString());
			String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
			String variantSig = ItemVariantHelper.computeVariantSignature(stack);

			if (isMarketMenu && cfg.priceTrackingEnabled && cfg.autoScrapeMarketMenus) {
				scrapeMarketItem(isBazaar, isMarket, isAuction, itemId, displayName, variantSig, stack.getCount(), lines);
			}
			if (isSkillMenu && cfg.skillTrackerEnabled) {
				scrapeSkillItem(displayName, lines);
			}
			if (isPetMenu && cfg.petTrackerEnabled) {
				scrapePetItem(displayName, lines);
			}
		}
	}

	private void scrapeMarketItem(
		boolean isBazaar,
		boolean isMarket,
		boolean isAuction,
		String itemId,
		String displayName,
		String variantSig,
		int count,
		List<String> lines
	) {
		LorePriceParser.ParsedLorePrices parsed = LorePriceParser.parseLore(lines, count);
		if (!parsed.hasAny() && !parsed.markedUnsellable()) {
			return;
		}
		PriceCache cache = PriceCache.getInstance();
		if (isMarket) {
			// Im Veylor-Market ausschließlich den echten Spieler-Verkaufspreis für Farming speichern (niemals Ankauf-/AH-Preis!)
			cache.recordMarketSellPrice(itemId, displayName, variantSig, parsed.marketSell(), parsed.markedUnsellable());
			if (parsed.bazaarBuy() != null) {
				cache.recordBazaarPrices(itemId, displayName, variantSig, parsed.bazaarBuy(), null);
			}
		} else if (isBazaar) {
			if (parsed.bazaarBuy() != null || parsed.bazaarSell() != null) {
				cache.recordBazaarPrices(itemId, displayName, variantSig, parsed.bazaarBuy(), parsed.bazaarSell());
			}
			if (parsed.auctionPrice() != null) {
				cache.recordBazaarPrices(itemId, displayName, variantSig, parsed.auctionPrice(), null);
			}
		} else if (isAuction && parsed.auctionPrice() != null) {
			cache.recordAuctionPrice(itemId, displayName, variantSig, parsed.auctionPrice());
		}

		if (parsed.itemwert() != null) {
			cache.recordItemwert(itemId, displayName, variantSig, parsed.itemwert());
		}
	}

	private void scrapePetItem(String displayName, List<String> lines) {
		boolean equipped = false;
		String rarity = PetTracker.extractRarityFromText(displayName);
		String detectedType = PetTracker.detectKnownType(displayName);
		for (String line : lines) {
			String normLine = GermanNumberParser.normalizeStyledUnicode(line);
			String lower = normLine.toLowerCase(Locale.ROOT);
			if (rarity.isEmpty()) {
				rarity = PetTracker.extractRarityFromText(normLine);
			}
			if (detectedType.isEmpty()) {
				detectedType = PetTracker.detectKnownType(normLine);
			}
			if (lower.contains("ausgerüstet") || lower.contains("aktiviert")
				|| lower.contains("bereits beschworen") || lower.contains("aktuell aktiv")
				|| lower.contains("klicke zum einpacken") || lower.contains("klicke zum entfernen")) {
				equipped = true;
			}
		}
		if (!equipped) {
			return;
		}
		PetTracker.PetInfo parsed = PetTracker.parsePetText(displayName, null, "/pets-Menü", rarity);
		if (parsed == null || parsed.level() == null) {
			for (String line : lines) {
				PetTracker.PetInfo lineParsed = PetTracker.parsePetText(line, null, "/pets-Menü", rarity);
				if (lineParsed != null && lineParsed.level() != null) {
					String finalName = parsed != null ? parsed.name() : lineParsed.name();
					String finalType = !detectedType.isEmpty() ? detectedType : (parsed != null ? parsed.type() : lineParsed.type());
					parsed = new PetTracker.PetInfo(finalType, finalName, lineParsed.level(), rarity, true, "/pets-Menü", System.currentTimeMillis());
					break;
				}
			}
		}
		if (parsed != null) {
			String finalType = !detectedType.isEmpty() ? detectedType : parsed.type();
			String finalRarity = !rarity.isEmpty() ? rarity : parsed.rarity();
			PetTracker.getInstance().updatePet(finalType, parsed.name(), parsed.level(), finalRarity, true, "/pets-Menü");
		}
	}

	private void scrapeSkillItem(String displayName, List<String> lines) {
		Matcher header = SKILL_HEADER_PATTERN.matcher(displayName);
		String skillName = null;
		int level = -1;
		if (header.find()) {
			skillName = header.group(1).trim();
			level = Integer.parseInt(header.group(2));
		} else {
			for (String line : lines) {
				Matcher lineHeader = SKILL_HEADER_PATTERN.matcher(GermanNumberParser.stripFormatting(line));
				if (lineHeader.find()) {
					skillName = lineHeader.group(1).trim();
					level = Integer.parseInt(lineHeader.group(2));
					break;
				}
			}
		}
		if (skillName == null || skillName.isBlank()) {
			return;
		}

		double currentXp = -1;
		double nextXp = -1;
		String bonusSummary = "";
		for (String rawLine : lines) {
			String clean = GermanNumberParser.stripFormatting(rawLine);
			Matcher xpMatcher = XP_FRACTION_PATTERN.matcher(clean);
			if (xpMatcher.find()) {
				OptionalDouble cur = GermanNumberParser.parseFirstNumber(xpMatcher.group(1));
				OptionalDouble nxt = GermanNumberParser.parseFirstNumber(xpMatcher.group(2));
				if (cur.isPresent() && nxt.isPresent()) {
					currentXp = cur.getAsDouble();
					nextXp = nxt.getAsDouble();
				}
			} else if (clean.toLowerCase(Locale.ROOT).contains("bonus") || clean.startsWith("+")) {
				bonusSummary = clean;
			}
		}
		SkillTracker.getInstance().recordFromSkillMenu(skillName, level, currentXp, nextXp, bonusSummary);
	}
}
