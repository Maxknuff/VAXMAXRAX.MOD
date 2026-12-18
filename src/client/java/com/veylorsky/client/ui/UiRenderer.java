package com.veylorsky.client.ui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Wiederverwendbare Zeichen-Primitives für das moderne, abgerundete VeylorSky-Design.
 */
public final class UiRenderer {
	private UiRenderer() {
	}

	/**
	 * Zeichnet ein sauber abgerundetes Rechteck (pixelpräzise ohne Texturabhängigkeit).
	 */
	public static void fillRoundedRect(GuiGraphicsExtractor g, int x, int y, int width, int height, int radius, int color) {
		if (width <= 0 || height <= 0) {
			return;
		}
		int r = Math.max(0, Math.min(radius, Math.min(width, height) / 2));
		if (r <= 1) {
			g.fill(x, y, x + width, y + height, color);
			return;
		}

		// Hauptkörper (Mitte ohne Eckenreihen)
		g.fill(x, y + r, x + width, y + height - r, color);

		// Obere und untere abgerundete Zeilen
		for (int dy = 0; dy < r; dy++) {
			int dist = r - dy;
			int inset = (int) Math.ceil(r - Math.sqrt(Math.max(0.0, (double) r * r - (double) dist * dist)));
			int rowLeft = x + inset;
			int rowRight = x + width - inset;
			if (rowRight > rowLeft) {
				g.fill(rowLeft, y + dy, rowRight, y + dy + 1, color);
				g.fill(rowLeft, y + height - 1 - dy, rowRight, y + height - dy, color);
			}
		}
	}

	/**
	 * Zeichnet einen 1px-Rahmen um ein abgerundetes Rechteck.
	 */
	public static void drawRoundedBorder(GuiGraphicsExtractor g, int x, int y, int width, int height, int radius, int borderColor) {
		if (width <= 2 || height <= 2) {
			return;
		}
		int r = Math.max(0, Math.min(radius, Math.min(width, height) / 2));
		if (r <= 1) {
			g.horizontalLine(x, x + width - 1, y, borderColor);
			g.horizontalLine(x, x + width - 1, y + height - 1, borderColor);
			g.verticalLine(x, y, y + height - 1, borderColor);
			g.verticalLine(x + width - 1, y, y + height - 1, borderColor);
			return;
		}

		// Gerade Seitenkanten
		g.verticalLine(x, y + r, y + height - 1 - r, borderColor);
		g.verticalLine(x + width - 1, y + r, y + height - 1 - r, borderColor);

		int prevInset = r;
		for (int dy = 0; dy < r; dy++) {
			int dist = r - dy;
			int inset = (int) Math.ceil(r - Math.sqrt(Math.max(0.0, (double) r * r - (double) dist * dist)));
			if (dy == 0) {
				g.fill(x + inset, y, x + width - inset, y + 1, borderColor);
				g.fill(x + inset, y + height - 1, x + width - inset, y + height, borderColor);
			} else {
				int span = Math.max(1, prevInset - inset);
				// Links & rechts oben
				g.fill(x + inset, y + dy, x + inset + span, y + dy + 1, borderColor);
				g.fill(x + width - inset - span, y + dy, x + width - inset, y + dy + 1, borderColor);
				// Links & rechts unten
				g.fill(x + inset, y + height - 1 - dy, x + inset + span, y + height - dy, borderColor);
				g.fill(x + width - inset - span, y + height - 1 - dy, x + width - inset, y + height - dy, borderColor);
			}
			prevInset = inset;
		}
	}

	/**
	 * Zeichnet eine abgerundete Karte mit Hintergrund, Rahmen und optionalem Akzentbalken links/oben.
	 */
	public static void drawGlassCard(GuiGraphicsExtractor g, int x, int y, int width, int height, int radius, int bgColor, int borderColor) {
		fillRoundedRect(g, x, y, width, height, radius, bgColor);
		drawRoundedBorder(g, x, y, width, height, radius, borderColor);
	}

	/**
	 * Zeichnet einen abgerundeten Fortschrittsbalken mit Türkis/Blau-Füllung.
	 */
	public static void drawProgressBar(GuiGraphicsExtractor g, int x, int y, int width, int height, float progress, int trackColor, int fillStart, int fillEnd) {
		float clamped = Math.max(0.0f, Math.min(1.0f, progress));
		fillRoundedRect(g, x, y, width, height, Math.min(3, height / 2), trackColor);
		int fillWidth = Math.round(width * clamped);
		if (fillWidth > 0) {
			int color = UiTheme.lerpColor(fillStart, fillEnd, clamped);
			fillRoundedRect(g, x, y, Math.max(2, fillWidth), height, Math.min(3, height / 2), color);
		}
	}

	/**
	 * Zeichnet einen kompakten abgerundeten Badge / Pill mit Text.
	 */
	public static void drawPill(GuiGraphicsExtractor g, Font font, String text, int x, int y, int bgColor, int borderColor, int textColor) {
		int padX = 6;
		int w = font.width(text) + padX * 2;
		int h = 14;
		drawGlassCard(g, x, y, w, h, 4, bgColor, borderColor);
		g.text(font, text, x + padX, y + 3, textColor, false);
	}

	public static boolean isHovered(double mouseX, double mouseY, int x, int y, int width, int height) {
		return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
	}
}
