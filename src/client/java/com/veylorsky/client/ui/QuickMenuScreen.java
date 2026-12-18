package com.veylorsky.client.ui;

import com.mojang.blaze3d.platform.InputConstants;
import com.veylorsky.client.core.VeylorServerDetector;
import com.veylorsky.skyblock.DungeonTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Kompaktes Schnellmenü für Veylor-Befehle und Mod-Funktionen (Standard-Taste: K).
 */
public final class QuickMenuScreen extends Screen {
	private record QuickEntry(String title, String subtitle, String command, Runnable customAction) {
	}

	private final Screen parent;
	private final List<QuickEntry> entries = new ArrayList<>();
	private long openTimeMs;

	public QuickMenuScreen(Screen parent) {
		super(Component.literal("VeylorSky Schnellmenü"));
		this.parent = parent;
		buildEntries();
	}

	private void buildEntries() {
		entries.add(new QuickEntry("Basar öffnen", "/bazaar", "bazaar", null));
		entries.add(new QuickEntry("Auktionshaus", "/ah", "ah", null));
		entries.add(new QuickEntry("Server-Markt", "/market", "market", null));
		entries.add(new QuickEntry("Itemwert prüfen", "/itemwert (Item in Hand)", "itemwert", null));
		entries.add(new QuickEntry("Skills-Menü", "/skills", "skills", null));
		entries.add(new QuickEntry("Insel-Menü", "/is", "is", null));
		entries.add(new QuickEntry("Pets & Begleiter", "/pets", "pets", null));
		entries.add(new QuickEntry("Veylor Guide", "/guide", "guide", null));
		entries.add(new QuickEntry("Endertruhe", "/ec", "ec", null));
		entries.add(new QuickEntry(
			DungeonTracker.getInstance().isRunActive() ? "Dungeon-Run beenden" : "Dungeon-Timer starten",
			"Lokaler Timer",
			null,
			() -> {
				if (DungeonTracker.getInstance().isRunActive()) {
					DungeonTracker.getInstance().endRun(true);
				} else {
					DungeonTracker.getInstance().startRun("Manueller Run");
				}
			}
		));
		entries.add(new QuickEntry("HUD-Editor", "Widgets verschieben", null,
			() -> minecraft.gui.setScreen(new HudEditorScreen(parent))));
		entries.add(new QuickEntry("Mod-Einstellungen", "Dashboard & Optionen", null,
			() -> minecraft.gui.setScreen(new VeylorConfigScreen(parent))));
	}

	@Override
	protected void init() {
		this.openTimeMs = System.currentTimeMillis();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		float anim = Math.min(1.0f, (System.currentTimeMillis() - openTimeMs) / 140.0f);
		g.fill(0, 0, width, height, UiTheme.withAlpha(0xAA050A14, anim));

		int cols = 3;
		int cardW = 132;
		int cardH = 38;
		int gap = 8;
		int rows = (int) Math.ceil(entries.size() / (double) cols);
		int panelW = cols * cardW + (cols - 1) * gap + 28;
		int panelH = rows * cardH + (rows - 1) * gap + 50;
		int px = (width - panelW) / 2;
		int py = (height - panelH) / 2;

		UiRenderer.drawGlassCard(g, px, py, panelW, panelH, 10, UiTheme.PANEL_BG_DARK, UiTheme.BORDER_ACTIVE);
		g.text(font, "VeylorSky Schnellmenü", px + 14, py + 12, UiTheme.primaryAccent(), false);

		String modeBadge = VeylorServerDetector.getInstance().getCurrentMode().getDisplayName();
		int mw = font.width(modeBadge);
		g.text(font, modeBadge, px + panelW - 14 - mw, py + 12, UiTheme.TEXT_SECONDARY, false);
		g.horizontalLine(px + 14, px + panelW - 15, py + 26, UiTheme.BORDER_SUBTLE);

		int startX = px + 14;
		int startY = py + 34;
		for (int i = 0; i < entries.size(); i++) {
			QuickEntry e = entries.get(i);
			int col = i % cols;
			int row = i / cols;
			int cx = startX + col * (cardW + gap);
			int cy = startY + row * (cardH + gap);

			boolean hover = UiRenderer.isHovered(mouseX, mouseY, cx, cy, cardW, cardH);
			int bg = hover ? UiTheme.PANEL_BG_ELEVATED : UiTheme.PANEL_BG_CARD;
			int border = hover ? UiTheme.primaryAccent() : UiTheme.BORDER_SUBTLE;
			UiRenderer.drawGlassCard(g, cx, cy, cardW, cardH, 6, bg, border);
			g.text(font, e.title(), cx + 8, cy + 8, hover ? UiTheme.primaryAccent() : UiTheme.TEXT_PRIMARY, false);
			g.text(font, font.plainSubstrByWidth(e.subtitle(), cardW - 16), cx + 8, cy + 21, UiTheme.TEXT_MUTED, false);
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			int cols = 3;
			int cardW = 132;
			int cardH = 38;
			int gap = 8;
			int rows = (int) Math.ceil(entries.size() / (double) cols);
			int panelW = cols * cardW + (cols - 1) * gap + 28;
			int panelH = rows * cardH + (rows - 1) * gap + 50;
			int startX = (width - panelW) / 2 + 14;
			int startY = (height - panelH) / 2 + 34;

			for (int i = 0; i < entries.size(); i++) {
				QuickEntry e = entries.get(i);
				int col = i % cols;
				int row = i / cols;
				int cx = startX + col * (cardW + gap);
				int cy = startY + row * (cardH + gap);
				if (UiRenderer.isHovered(event.x(), event.y(), cx, cy, cardW, cardH)) {
					if (e.customAction() != null) {
						e.customAction().run();
						if (e.title().contains("Dungeon")) {
							onClose();
						}
					} else if (e.command() != null) {
						if (minecraft.player != null && minecraft.player.connection != null) {
							minecraft.player.connection.sendCommand(e.command());
						}
						onClose();
					}
					return true;
				}
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == InputConstants.KEY_ESCAPE) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}
}
