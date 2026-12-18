package com.veylorsky.util;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/**
 * Einheitliche Formatierung für Coins, Compact-Werte, Zeitdauern und Alter von Preisdaten.
 */
public final class NumberFormatter {
	private static final DecimalFormatSymbols GERMAN_SYMBOLS = DecimalFormatSymbols.getInstance(Locale.GERMANY);
	private static final DecimalFormat INTEGER_FORMAT = new DecimalFormat("#,##0", GERMAN_SYMBOLS);
	private static final DecimalFormat DECIMAL_FORMAT = new DecimalFormat("#,##0.##", GERMAN_SYMBOLS);

	private NumberFormatter() {
	}

	public static synchronized String formatCoins(double value) {
		if (Math.abs(value) >= 1_000_000_000.0) {
			return String.format(Locale.GERMANY, "%.2f Mrd", value / 1_000_000_000.0);
		}
		if (Math.abs(value) >= 1_000_000.0) {
			return String.format(Locale.GERMANY, "%.2f Mio", value / 1_000_000.0);
		}
		if (Math.abs(value) >= 100_000.0) {
			return String.format(Locale.GERMANY, "%.1fk", value / 1_000.0);
		}
		if (Math.abs(value - Math.rint(value)) < 0.01) {
			return INTEGER_FORMAT.format(Math.round(value));
		}
		return DECIMAL_FORMAT.format(value);
	}

	public static synchronized String formatExactCoins(double value) {
		if (Math.abs(value - Math.rint(value)) < 0.01) {
			return INTEGER_FORMAT.format(Math.round(value));
		}
		return DECIMAL_FORMAT.format(value);
	}

	public static String formatSignedCoins(double value) {
		String prefix = value > 0 ? "+" : "";
		return prefix + formatCoins(value);
	}

	public static String formatDurationMs(long durationMs) {
		if (durationMs < 0) {
			durationMs = 0;
		}
		long totalSeconds = durationMs / 1000L;
		long hours = totalSeconds / 3600L;
		long minutes = (totalSeconds % 3600L) / 60L;
		long seconds = totalSeconds % 60L;
		if (hours > 0) {
			return String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds);
		}
		return String.format(Locale.ROOT, "%02d:%02d", minutes, seconds);
	}

	public static String formatRelativeAge(long timestampMs, long nowMs) {
		if (timestampMs <= 0 || nowMs < timestampMs) {
			return "gerade eben";
		}
		long diffSec = (nowMs - timestampMs) / 1000L;
		if (diffSec < 60) {
			return "vor " + diffSec + "s";
		}
		long diffMin = diffSec / 60L;
		if (diffMin < 60) {
			return "vor " + diffMin + "m";
		}
		long diffHours = diffMin / 60L;
		if (diffHours < 24) {
			return "vor " + diffHours + "h";
		}
		long diffDays = diffHours / 24L;
		return "vor " + diffDays + "d";
	}
}
