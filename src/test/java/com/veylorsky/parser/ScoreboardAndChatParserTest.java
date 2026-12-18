package com.veylorsky.parser;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ScoreboardAndChatParserTest {
	@Test
	void parsesScoreboardFieldsIncludingSmallCapsAndTwoLineValues() {
		ScoreboardParser.ParsedScoreboard sb = ScoreboardParser.parse(
			"§b§lᴠᴇʏʟᴏʀ sᴋʏʙʟᴏᴄᴋ",
			List.of(
				"§7Ort: §aSpawn-Insel",
				"§7ᴄᴏɪɴs: §6125.450,50",
				"§7Clanbank: §e2,5 Mio",
				"§7ɪɴsᴇʟ-ʟᴇᴠᴇʟ:",
				"§b148",
				"§7Online: §f42"
			)
		);

		assertEquals("ᴠᴇʏʟᴏʀ sᴋʏʙʟᴏᴄᴋ", sb.title());
		assertEquals("Spawn-Insel", sb.location());
		assertNotNull(sb.coins());
		assertEquals(125450.50, sb.coins(), 0.01);
		assertNotNull(sb.bankCoins());
		assertEquals(2_500_000.0, sb.bankCoins(), 0.01);
		assertNotNull(sb.islandLevel());
		assertEquals(148.0, sb.islandLevel(), 0.01);
		assertEquals(42, sb.onlinePlayers());
		assertEquals(6, sb.cleanLines().size());

		ScoreboardParser.ParsedScoreboard geldBoard = ScoreboardParser.parse(
			"Veylor",
			List.of("§7Kontostand: §689.250 €", "§7────────────────")
		);
		assertNotNull(geldBoard.coins());
		assertEquals(89250.0, geldBoard.coins(), 0.01);
	}

	@Test
	void parsesActionBarStatsHotbarExtrasAndRewards() {
		ActionBarParser.ParsedActionBar ab = ActionBarParser.parse(
			"§c180/200 ❤  §a350 ❈  §b120/150 ✎  §3+24,5 Bergbau XP (45%)  §6+150 Coins (Bergmann)  §e+30 Pet XP  §7Fly: 12m"
		);
		assertEquals(180.0, ab.health(), 0.01);
		assertEquals(200.0, ab.maxHealth(), 0.01);
		assertEquals(350.0, ab.defense(), 0.01);
		assertEquals(120.0, ab.mana(), 0.01);
		assertEquals(150.0, ab.maxMana(), 0.01);
		assertEquals("Bergbau", ab.skillName());
		assertEquals(24.5, ab.skillXpGain(), 0.01);
		assertEquals("45%", ab.skillProgressText());
		assertEquals(150.0, ab.coinGain(), 0.01);
		assertEquals("Bergmann", ab.coinSource());
		assertEquals(30.0, ab.petXpGain(), 0.01);
		assertEquals("Fly: 12m", ab.extraStatusText());
	}

	@Test
	void parsesChatItemwertAndTransactions() {
		ChatMessageParser.ParsedChatEvent itemwert = ChatMessageParser.parse("§b[Markt] §7Itemwert von §fDiamant (7d)§7: §61.250 Coins");
		assertEquals(ChatMessageParser.EventType.ITEMWERT_RESULT, itemwert.type());
		assertEquals("Diamant", itemwert.subject());
		assertEquals(1250.0, itemwert.amount(), 0.01);

		ChatMessageParser.ParsedChatEvent income = ChatMessageParser.parse("§aDu hast 14.500 Coins erhalten!");
		assertEquals(ChatMessageParser.EventType.COIN_INCOME, income.type());
		assertEquals(14500.0, income.amount(), 0.01);

		ChatMessageParser.ParsedChatEvent spend = ChatMessageParser.parse("§cDu hast 2.400 Coins bezahlt.");
		assertEquals(ChatMessageParser.EventType.COIN_EXPENSE, spend.type());
		assertEquals(2400.0, spend.amount(), 0.01);

		ChatMessageParser.ParsedChatEvent levelUp = ChatMessageParser.parse("§bSkill Bergbau auf Stufe 25 aufgestiegen!");
		assertEquals(ChatMessageParser.EventType.SKILL_LEVEL_UP, levelUp.type());
		assertEquals("Bergbau", levelUp.subject());
		assertEquals(25, levelUp.level());
	}
}
