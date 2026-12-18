package com.veylorsky.economy;

import com.veylorsky.config.ConfigManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PriceCacheAndLoreTest {
	@Test
	void parsesUnitVsStackPricesAndIgnoresNonPriceAttributes() {
		LorePriceParser.ParsedLorePrices bazaar = LorePriceParser.parseLore(List.of(
			"§7Kaufpreis: §a1.450,50 Coins",
			"§7Verkaufspreis: §e1.320 Coins",
			"§8Klicke zum Handeln"
		), 1);
		assertEquals(1450.50, bazaar.bazaarBuy(), 0.01);
		assertEquals(1320.0, bazaar.bazaarSell(), 0.01);

		LorePriceParser.ParsedLorePrices auctionStack = LorePriceParser.parseLore(List.of(
			"§7Anzahl: 16",
			"§7Sofortkauf: §616.000 Coins",
			"§7Verkäufer: Steve"
		), 16);
		assertEquals(1000.0, auctionStack.auctionPrice(), 0.01);

		// Expliziter Einzelpreis darf bei Stack > 1 nicht erneut geteilt werden
		LorePriceParser.ParsedLorePrices explicitUnit = LorePriceParser.parseLore(List.of(
			"§7Anzahl: 64",
			"§7Einzelpreis: §6250 Coins",
			"§7Gesamtpreis: §616.000 Coins"
		), 64);
		assertEquals(250.0, explicitUnit.auctionPrice(), 0.01);

		// Nicht-Preis-Zeilen wie Mana/Schaden/Abklingzeit dürfen nicht als Marktpreis gewertet werden
		LorePriceParser.ParsedLorePrices statsOnly = LorePriceParser.parseLore(List.of(
			"§7Schaden: §c+120",
			"§7Kosten: §b50 Mana",
			"§7Abklingzeit: §e10s"
		), 1);
		assertFalse(statsOnly.hasAny());
	}

	@Test
	void separatesItemVariantsInPriceCache(@TempDir Path tempDir) {
		PriceCache cache = new PriceCache(tempDir);
		cache.recordBazaarPrices("minecraft:diamond_sword", "Diamantschwert", "", 500.0, 400.0);
		cache.recordAuctionPrice("minecraft:diamond_sword", "Diamantschwert", "e:minecraft:sharpness=5", 25000.0);
		cache.save();

		PriceCache reloaded = new PriceCache(tempDir);
		reloaded.load();

		PriceEntry plain = reloaded.find("minecraft:diamond_sword", "Diamantschwert", "", 24);
		assertNotNull(plain);
		assertEquals(400.0, plain.getPreferredUnitPrice(), 0.01);

		PriceEntry sharp5 = reloaded.find("minecraft:diamond_sword", "Diamantschwert", "e:minecraft:sharpness=5", 24);
		assertNotNull(sharp5);
		assertEquals(25000.0, sharp5.getPreferredUnitPrice(), 0.01);

		// Eine andere Verzauberung darf NICHT den Basispreis oder den Schärfe-V-Preis erben
		assertNull(reloaded.find("minecraft:diamond_sword", "Diamantschwert", "e:minecraft:smite=5", 24));
		assertNull(reloaded.find("minecraft:emerald", "Smaragd", "", 24));
	}

	@Test
	void isolatesVeylorMarketPlayerSellPriceFromBuyAndAuctionPrices(@TempDir Path tempDir) {
		// Typisches Veylor /market-Item: Ankauf viel höher als Spieler-Verkaufspreis
		LorePriceParser.ParsedLorePrices marketItem = LorePriceParser.parseLore(List.of(
			"§7Ankaufpreis: §c500 Coins",
			"§7Verkaufspreis: §a50 Coins",
			"§aRechtsklick zum Verkaufen: 50 Coins"
		), 1);
		assertEquals(500.0, marketItem.bazaarBuy(), 0.01);
		assertEquals(50.0, marketItem.marketSell(), 0.01);

		// Unverkäufliches Item im Market darf keinen marketSell-Preis liefern
		LorePriceParser.ParsedLorePrices unsellable = LorePriceParser.parseLore(List.of(
			"§7Ankaufpreis: §c2.000 Coins",
			"§cNicht verkaufbar"
		), 1);
		assertNull(unsellable.marketSell());
		assertTrue(unsellable.markedUnsellable());

		PriceCache cache = new PriceCache(tempDir);
		cache.recordBazaarPrices("minecraft:iron_ingot", "Eisenbarren", "", 200.0, null);
		cache.recordAuctionPrice("minecraft:iron_ingot", "Eisenbarren", "", 150.0);
		PriceEntry onlyBuyAndAh = cache.find("minecraft:iron_ingot", "Eisenbarren", "", 24);
		assertNotNull(onlyBuyAndAh);
		// Niemals Ankauf- oder AH-Preis für Farming-Verkaufswert nutzen!
		assertNull(onlyBuyAndAh.getMarketSellOnlyPrice());

		cache.recordMarketSellPrice("minecraft:wheat", "Weizen", "", 50.0, false);
		PriceEntry wheat = cache.find("minecraft:wheat", "Weizen", "", 24);
		assertNotNull(wheat);
		assertEquals(50.0, wheat.getMarketSellOnlyPrice(), 0.01);
	}

	@Test
	void exportsAndRestoresConfigBackup(@TempDir Path tempDir) throws IOException {
		ConfigManager cm = new ConfigManager(tempDir);
		cm.load();
		cm.getConfig().hudBackgroundOpacity = 0.45;
		cm.getConfig().chatTimestamps = true;
		cm.getConfig().getWidget("skyblock_status").xPercent = 0.25;
		cm.save();

		Path backup = cm.exportBackup("test-backup");
		cm.resetToDefaults();
		assertEquals(0.78, cm.getConfig().hudBackgroundOpacity, 0.001);
		assertFalse(cm.getConfig().chatTimestamps);

		assertTrue(cm.importBackup(backup));
		assertEquals(0.45, cm.getConfig().hudBackgroundOpacity, 0.001);
		assertTrue(cm.getConfig().chatTimestamps);
		assertEquals(0.25, cm.getConfig().getWidget("skyblock_status").xPercent, 0.001);
	}
}
