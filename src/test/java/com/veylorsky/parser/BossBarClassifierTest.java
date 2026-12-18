package com.veylorsky.parser;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BossBarClassifierTest {
	@Test
	void distinguishesPetsMiningServerStatusAndTrueBosses() {
		BossBarClassifier.ClassifiedBar pet1 = BossBarClassifier.classify("§6Pet: §e[Lv. 42] Tiger", 0.65f, false);
		assertEquals(BossBarClassifier.BarKind.PET, pet1.kind());

		BossBarClassifier.ClassifiedBar pet2 = BossBarClassifier.classify("§b[Lv. 18] Bienen-Haustier", 0.3f, true);
		assertEquals(BossBarClassifier.BarKind.PET, pet2.kind());

		BossBarClassifier.ClassifiedBar mining = BossBarClassifier.classify("§aBergbau-Fortschritt: 420 / 1.000 Erze", 0.42f, false);
		assertEquals(BossBarClassifier.BarKind.MINING_PROGRESS, mining.kind());

		BossBarClassifier.ClassifiedBar mining2 = BossBarClassifier.classify("§bMining Progress (68%)", 0.68f, true);
		assertEquals(BossBarClassifier.BarKind.MINING_PROGRESS, mining2.kind());

		BossBarClassifier.ClassifiedBar status = BossBarClassifier.classify("§b✦ Veylor.NET • 2x Skill-Booster aktiv!", 1.0f, false);
		assertEquals(BossBarClassifier.BarKind.SERVER_STATUS, status.kind());

		BossBarClassifier.ClassifiedBar boss = BossBarClassifier.classify("§c§lBoss: Wächter der Tiefe (75%)", 0.75f, true);
		assertEquals(BossBarClassifier.BarKind.BOSS, boss.kind());

		// Unbekannte Leiste außerhalb eines Dungeons darf NICHT als Boss erfunden werden
		BossBarClassifier.ClassifiedBar unknown = BossBarClassifier.classify("§7Wartezeit: 12s", 0.5f, false);
		assertEquals(BossBarClassifier.BarKind.UNKNOWN, unknown.kind());

		// Server-Events wie „Festmahl der Zitadelle“ dürfen niemals als Boss oder Dungeon gewertet werden
		BossBarClassifier.ClassifiedBar feast = BossBarClassifier.classify("§d§lFestmahl der Zitadelle §7(Aktiv)", 0.85f, true);
		assertEquals(BossBarClassifier.BarKind.SERVER_STATUS, feast.kind());
	}
}
