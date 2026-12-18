package com.veylorsky.client.ui;

import com.veylorsky.config.ConfigManager;

/**
 * Farb- und Akzentpalette der Veylor Skyblock Mod (dunkles Slate-Navy + Blau/Türkis-Akzente).
 */
public final class UiTheme {
	public static final int PANEL_BG_DARK = 0xD80B1320;
	public static final int PANEL_BG_CARD = 0xCC111C2E;
	public static final int PANEL_BG_ELEVATED = 0xE616243A;
	public static final int PANEL_BG_INPUT = 0xE609101C;
	public static final int BORDER_SUBTLE = 0xFF1F3552;
	public static final int BORDER_ACTIVE = 0xFF22D3EE;

	public static final int TEXT_PRIMARY = 0xFFF1F5F9;
	public static final int TEXT_SECONDARY = 0xFF94A3B8;
	public static final int TEXT_MUTED = 0xFF64748B;

	public static final int SUCCESS = 0xFF10B981;
	public static final int WARNING = 0xFFF59E0B;
	public static final int DANGER = 0xFFEF4444;
	public static final int GOLD = 0xFFFBBF24;

	private UiTheme() {
	}

	public static int primaryAccent() {
		String theme = ConfigManager.getInstance().getConfig().accentTheme;
		return switch (theme == null ? "" : theme) {
			case "OCEAN_BLUE" -> 0xFF38BDF8;
			case "ICE_TEAL" -> 0xFF2DD4BF;
			default -> 0xFF22D3EE;
		};
	}

	public static int secondaryAccent() {
		String theme = ConfigManager.getInstance().getConfig().accentTheme;
		return switch (theme == null ? "" : theme) {
			case "OCEAN_BLUE" -> 0xFF0284C7;
			case "ICE_TEAL" -> 0xFF0D9488;
			default -> 0xFF14B8A6;
		};
	}

	public static int withAlpha(int argb, double alphaFactor) {
		int a = (int) Math.max(0, Math.min(255, ((argb >>> 24) & 0xFF) * alphaFactor));
		return (a << 24) | (argb & 0x00FFFFFF);
	}

	public static int hudBackgroundColor() {
		double opacity = ConfigManager.getInstance().getConfig().hudBackgroundOpacity;
		int alpha = (int) Math.max(25, Math.min(255, Math.round(opacity * 255.0)));
		return (alpha << 24) | 0x0B1320;
	}

	public static int lerpColor(int fromArgb, int toArgb, float t) {
		t = Math.max(0.0f, Math.min(1.0f, t));
		int a1 = (fromArgb >>> 24) & 0xFF;
		int r1 = (fromArgb >>> 16) & 0xFF;
		int g1 = (fromArgb >>> 8) & 0xFF;
		int b1 = fromArgb & 0xFF;

		int a2 = (toArgb >>> 24) & 0xFF;
		int r2 = (toArgb >>> 16) & 0xFF;
		int g2 = (toArgb >>> 8) & 0xFF;
		int b2 = toArgb & 0xFF;

		int a = Math.round(a1 + (a2 - a1) * t);
		int r = Math.round(r1 + (r2 - r1) * t);
		int g = Math.round(g1 + (g2 - g1) * t);
		int b = Math.round(b1 + (b2 - b1) * t);
		return (a << 24) | (r << 16) | (g << 8) | b;
	}
}
