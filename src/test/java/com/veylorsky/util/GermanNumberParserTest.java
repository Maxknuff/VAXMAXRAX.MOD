package com.veylorsky.util;

import org.junit.jupiter.api.Test;

import java.util.OptionalDouble;

import static org.junit.jupiter.api.Assertions.*;

class GermanNumberParserTest {
	@Test
	void stripsMinecraftFormattingCodes() {
		assertEquals("1.250,50 Coins", GermanNumberParser.stripFormatting("§a§l1.250,50 §6Coins§r"));
	}

	@Test
	void parsesGermanAndEnglishNumbers() {
		assertEquals(1250.50, GermanNumberParser.parseFirstNumber("§61.250,50 Coins").orElseThrow(), 0.001);
		assertEquals(12500.0, GermanNumberParser.parseFirstNumber("12,500 Coins").orElseThrow(), 0.001);
		assertEquals(1500000.0, GermanNumberParser.parseFirstNumber("1,5 Mio").orElseThrow(), 0.001);
		assertEquals(250000.0, GermanNumberParser.parseFirstNumber("250k").orElseThrow(), 0.001);
		assertEquals(1250000.0, GermanNumberParser.parseFirstNumber("1.25M").orElseThrow(), 0.001);
	}

	@Test
	void returnsEmptyOnInvalidInput() {
		assertEquals(OptionalDouble.empty(), GermanNumberParser.parseFirstNumber("Kein Zahlenwert"));
		assertEquals(OptionalDouble.empty(), GermanNumberParser.parseFirstNumber(""));
		assertEquals(OptionalDouble.empty(), GermanNumberParser.parseFirstNumber(null));
	}
}
