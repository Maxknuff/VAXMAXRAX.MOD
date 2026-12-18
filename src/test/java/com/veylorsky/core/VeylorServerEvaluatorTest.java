package com.veylorsky.core;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class VeylorServerEvaluatorTest {
	@Test
	void matchesVeylorHostsAndSubdomains() {
		List<String> hosts = List.of("veylor.net");
		assertTrue(VeylorServerEvaluator.isVeylorHost("veylor.net", hosts));
		assertTrue(VeylorServerEvaluator.isVeylorHost("play.veylor.net:25565", hosts));
		assertFalse(VeylorServerEvaluator.isVeylorHost("hypixel.net", hosts));
		assertFalse(VeylorServerEvaluator.isVeylorHost("fakeveylor.net", hosts));
	}

	@Test
	void detectsSkyBlockDungeonSurvivalAndOtherServers() {
		List<String> hosts = List.of("veylor.net");

		assertEquals(ServerMode.OFFLINE, VeylorServerEvaluator.detectMode(
			false, false, "veylor.net", hosts, "", List.of(), "", "", ""));

		assertEquals(ServerMode.OTHER_SERVER, VeylorServerEvaluator.detectMode(
			true, false, "mc.example.com", hosts, "ExampleSMP", List.of("Coins: 100"), "", "", ""));

		assertEquals(ServerMode.VEYLOR_SKYBLOCK, VeylorServerEvaluator.detectMode(
			true, false, "veylor.net", hosts, "Veylor SkyBlock",
			List.of("Insel-Level: 42", "Coins: 15.000"), "Veylor.NET", "SkyBlock", ""));

		assertEquals(ServerMode.VEYLOR_DUNGEON, VeylorServerEvaluator.detectMode(
			true, false, "veylor.net", hosts, "Veylor Dungeon",
			List.of("Boss-Arena aktiv"), "", "", ""));

		assertEquals(ServerMode.VEYLOR_SURVIVAL, VeylorServerEvaluator.detectMode(
			true, false, "veylor.net", hosts, "Veylor Rewind",
			List.of("Survival • Claim: 4/10"), "", "", ""));

		// Server-Event „Festmahl der Zitadelle“ auf SkyBlock darf NICHT als Dungeon-Modus erkannt werden
		assertEquals(ServerMode.VEYLOR_SKYBLOCK, VeylorServerEvaluator.detectMode(
			true, false, "veylor.net", hosts, "Veylor SkyBlock",
			List.of("Insel-Level: 49", "Event: Festmahl der Zitadelle"), "", "", "Festmahl der Zitadelle"));
	}
}
