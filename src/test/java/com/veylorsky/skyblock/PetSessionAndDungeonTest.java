package com.veylorsky.skyblock;

import com.veylorsky.parser.ChatMessageParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PetSessionAndDungeonTest {
	@Test
	void excludesServerEventsLikeFestmahlFromDungeonContext(@TempDir Path tempDir) {
		assertTrue(DungeonContextEvaluator.isNonDungeonServerEvent("Festmahl der Zitadelle"));
		assertFalse(DungeonContextEvaluator.isExplicitDungeonStartMessage("Festmahl der Zitadelle startet gleich!"));
		assertFalse(DungeonContextEvaluator.isExplicitDungeonStartMessage("Allgemeines Dungeon Info-Event"));
		assertTrue(DungeonContextEvaluator.isExplicitDungeonStartMessage("Dungeon-Run gestartet! Etage 1"));
		assertFalse(DungeonContextEvaluator.isScoreboardInDungeon("Veylor", "Festmahl der Zitadelle", List.of("Event: Festmahl")));

		DungeonTracker dt = new DungeonTracker(tempDir);
		dt.resetCurrent();
		dt.startRun("Festmahl der Zitadelle", true);
		assertFalse(dt.hasVerifiedActiveDungeon());
	}

	@Test
	void computesDynamicSessionXpPerHourAndAutoEndsOnFiveMinInactivity() {
		SessionManager sm = SessionManager.getInstance();
		SkillTracker skills = SkillTracker.getInstance();
		sm.resetAll();
		skills.resetSession();

		long t0 = 5_000_000L;
		sm.startSession(t0);
		assertTrue(sm.isActive());

		// Nach genau 20 Sekunden: +100 XP -> 100 / 20 * 3600 = 18.000 XP/h (keine künstliche 15s-Konstante!)
		skills.recordXpGain("Bergbau", 100.0, "10%", t0 + 20_000L);
		assertEquals(18_000.0, skills.getSessionTotalXpPerHour(t0 + 20_000L), 0.5);

		// Vor Ablauf von 5 Minuten noch aktiv
		assertFalse(sm.checkInactivityTimeout(t0 + 20_000L + 290_000L));
		assertTrue(sm.isActive());

		// Nach 5 Minuten Inaktivität automatisches Ende
		assertTrue(sm.checkInactivityTimeout(t0 + 20_000L + SessionManager.XP_INACTIVITY_TIMEOUT_MS));
		assertFalse(sm.isActive());
		assertTrue(sm.wasEndedByInactivity());
		assertFalse(skills.getLastXpEventSummary().isBlank());
	}

	@Test
	void parsesOwnPetsRarityTypesAndRejectsCombatMobs() {
		PetTracker.PetInfo p1 = PetTracker.parsePetText("§6[Lv. 9] §eMaxknuff's Skelett", "Maxknuff", "Entity");
		assertNotNull(p1);
		assertEquals("Skelett", p1.name());
		assertEquals(9, p1.level());
		assertEquals("Skelett – Level 9", p1.formatDisplay());

		PetTracker.PetInfo golem = PetTracker.parsePetText("§6[Legendär] [Lv. 9] Maxknuff's Iron Golem", "Maxknuff", "Entity");
		assertNotNull(golem);
		assertEquals("Iron Golem", golem.type());
		assertEquals("Iron Golem", golem.name());
		assertEquals(9, golem.level());
		assertEquals("Legendär", golem.rarity());
		assertEquals("Iron Golem – Level 9", golem.formatDisplay());
		assertEquals("Iron Golem – Level 9 (Legendär)", golem.formatDetailedDisplay());

		PetTracker.PetInfo dragon = PetTracker.parsePetText("§5[Lv. 42] Enderdrache", "Maxknuff", "Chat", "Episch");
		assertNotNull(dragon);
		assertTrue(dragon.isEnderdragon());
		assertEquals("Episch", dragon.rarity());

		// Normaler Kampf-Mob mit HP-Balken darf NICHT als Pet akzeptiert werden
		assertNull(PetTracker.parsePetText("§c[Lv. 12] Skelett §a120/120 ❤", "Maxknuff", "Entity"));

		ChatMessageParser.ParsedChatEvent islandMsg = ChatMessageParser.parse("§aDein Insel-Level: 49 | Inselwert: 245.200");
		assertEquals(ChatMessageParser.EventType.ISLAND_LEVEL_INFO, islandMsg.type());
		assertEquals(49, islandMsg.level());
		assertEquals(245_200.0, islandMsg.amount(), 0.01);
	}
}
