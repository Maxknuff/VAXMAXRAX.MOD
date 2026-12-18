package com.veylorsky.client.ui;

import com.veylorsky.client.hud.HudManager;
import com.veylorsky.client.hud.HudWidget;
import com.veylorsky.config.ConfigManager;
import com.veylorsky.config.HudWidgetConfig;
import com.veylorsky.config.ModConfig;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import com.mojang.blaze3d.platform.InputConstants;

import java.util.List;
import java.util.Locale;

/**
 * Interaktiver Drag-&-Drop HUD-Editor zum Verschieben, Skalieren und Umschalten aller HUD-Elemente.
 */
public final class HudEditorScreen extends Screen {
	private final Screen parent;
	private String draggingWidgetId = null;
	private String selectedWidgetId = null;
	private double dragOffsetX = 0;
	private double dragOffsetY = 0;

	public HudEditorScreen(Screen parent) {
		super(Component.literal("VeylorSky HUD-Editor"));
		this.parent = parent;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		// Dezenter abgedunkelter Hintergrund + optionales Raster
		g.fill(0, 0, width, height, 0x90060B14);

		ModConfig cfg = ConfigManager.getInstance().getConfig();
		if (cfg.editorGridSnap) {
			int step = Math.max(8, cfg.editorGridSize * 2);
			for (int gx = step; gx < width; gx += step) {
				g.verticalLine(gx, 0, height - 1, 0x1622D3EE);
			}
			for (int gy = step; gy < height; gy += step) {
				g.horizontalLine(0, width - 1, gy, 0x1622D3EE);
			}
			// Zentrale Hilfslinie
			g.verticalLine(width / 2, 0, height - 1, 0x3022D3EE);
			g.horizontalLine(0, width - 1, height / 2, 0x3022D3EE);
		}

		// Alle Widgets in Vorschau rendern
		List<HudWidget> widgets = HudManager.getInstance().getWidgets();
		for (HudWidget widget : widgets) {
			HudWidgetConfig wc = cfg.getWidget(widget.getId());
			int x = (int) Math.round(wc.xPercent * width);
			int y = (int) Math.round(wc.yPercent * height);
			float scale = (float) wc.scale;
			int scaledW = Math.round(widget.getBaseWidth() * scale);
			int scaledH = Math.round(widget.getBaseHeight() * scale);

			boolean hovered = UiRenderer.isHovered(mouseX, mouseY, x, y, scaledW, scaledH);
			boolean selected = widget.getId().equals(selectedWidgetId) || widget.getId().equals(draggingWidgetId);

			g.pose().pushMatrix();
			g.pose().translate(x, y);
			g.pose().scale(scale, scale);
			widget.render(g, font, true);
			if (!wc.enabled) {
				UiRenderer.fillRoundedRect(g, 0, 0, widget.getBaseWidth(), widget.getBaseHeight(), 6, 0x99060B14);
			}
			g.pose().popMatrix();

			int outlineColor = selected ? UiTheme.primaryAccent() : (hovered ? 0xFF38BDF8 : (wc.enabled ? 0x6014B8A6 : 0x60EF4444));
			UiRenderer.drawRoundedBorder(g, x - 1, y - 1, scaledW + 2, scaledH + 2, 6, outlineColor);

			// Kleiner Label-Tag über dem Widget
			String tag = widget.getDisplayName() + (wc.enabled ? "" : " [AUS]") + " (" + String.format(Locale.ROOT, "%.2fx", scale) + ")";
			int tagW = font.width(tag) + 8;
			int tagY = Math.max(2, y - 14);
			UiRenderer.fillRoundedRect(g, x, tagY, tagW, 12, 3, 0xCC0B1320);
			g.text(font, tag, x + 4, tagY + 2, wc.enabled ? UiTheme.TEXT_PRIMARY : UiTheme.DANGER, false);
		}

		renderToolbar(g, mouseX, mouseY, cfg);
	}

	private void renderToolbar(GuiGraphicsExtractor g, int mouseX, int mouseY, ModConfig cfg) {
		int barW = Math.min(470, Math.max(320, width - 16));
		int barH = 42;
		int bx = (width - barW) / 2;
		int by = height - barH - 12;

		UiRenderer.drawGlassCard(g, bx, by, barW, barH, 8, 0xEB0B1320, UiTheme.BORDER_ACTIVE);
		g.centeredText(font, font.plainSubstrByWidth("HUD-Editor • Ziehen: Position | Mausrad: Größe | Rechtsklick: Ein/Aus", barW - 12),
			width / 2, by + 6, UiTheme.TEXT_SECONDARY);

		int btnY = by + 19;
		int gap = 6;
		int btnW = (barW - 20 - gap * 3) / 4;
		drawToolbarBtn(g, bx + 10, btnY, btnW, 17, "Raster: " + (cfg.editorGridSnap ? "AN" : "AUS"), mouseX, mouseY, cfg.editorGridSnap);
		drawToolbarBtn(g, bx + 10 + (btnW + gap), btnY, btnW, 17, "Zurücksetzen", mouseX, mouseY, false);
		drawToolbarBtn(g, bx + 10 + (btnW + gap) * 2, btnY, btnW, 17, "Einstellungen", mouseX, mouseY, false);
		drawToolbarBtn(g, bx + 10 + (btnW + gap) * 3, btnY, btnW, 17, "Speichern", mouseX, mouseY, true);
	}

	private void drawToolbarBtn(GuiGraphicsExtractor g, int x, int y, int w, int h, String label, int mouseX, int mouseY, boolean highlight) {
		boolean hover = UiRenderer.isHovered(mouseX, mouseY, x, y, w, h);
		int bg = hover ? UiTheme.PANEL_BG_ELEVATED : UiTheme.PANEL_BG_CARD;
		int border = hover || highlight ? UiTheme.primaryAccent() : UiTheme.BORDER_SUBTLE;
		UiRenderer.drawGlassCard(g, x, y, w, h, 4, bg, border);
		g.centeredText(font, font.plainSubstrByWidth(label, w - 6), x + w / 2, y + 5, hover || highlight ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_SECONDARY);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		double mx = event.x();
		double my = event.y();
		ModConfig cfg = ConfigManager.getInstance().getConfig();

		// Toolbar-Klicks prüfen
		int barW = Math.min(470, Math.max(320, width - 16));
		int barH = 42;
		int bx = (width - barW) / 2;
		int by = height - barH - 12;
		int btnY = by + 19;
		int gap = 6;
		int btnW = (barW - 20 - gap * 3) / 4;
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			if (UiRenderer.isHovered(mx, my, bx + 10, btnY, btnW, 17)) {
				cfg.editorGridSnap = !cfg.editorGridSnap;
				ConfigManager.getInstance().save();
				return true;
			}
			if (UiRenderer.isHovered(mx, my, bx + 10 + (btnW + gap), btnY, btnW, 17)) {
				ConfigManager.getInstance().resetHudLayout();
				return true;
			}
			if (UiRenderer.isHovered(mx, my, bx + 10 + (btnW + gap) * 2, btnY, btnW, 17)) {
				ConfigManager.getInstance().save();
				minecraft.gui.setScreen(new VeylorConfigScreen(parent));
				return true;
			}
			if (UiRenderer.isHovered(mx, my, bx + 10 + (btnW + gap) * 3, btnY, btnW, 17)) {
				onClose();
				return true;
			}
		}

		// Widget-Treffer (von oben nach unten prüfen)
		List<HudWidget> widgets = HudManager.getInstance().getWidgets();
		for (int i = widgets.size() - 1; i >= 0; i--) {
			HudWidget widget = widgets.get(i);
			HudWidgetConfig wc = cfg.getWidget(widget.getId());
			int x = (int) Math.round(wc.xPercent * width);
			int y = (int) Math.round(wc.yPercent * height);
			int sw = Math.round(widget.getBaseWidth() * (float) wc.scale);
			int sh = Math.round(widget.getBaseHeight() * (float) wc.scale);

			if (UiRenderer.isHovered(mx, my, x, y, sw, sh)) {
				selectedWidgetId = widget.getId();
				if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
					wc.enabled = !wc.enabled;
					ConfigManager.getInstance().save();
					return true;
				}
				if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
					draggingWidgetId = widget.getId();
					dragOffsetX = mx - x;
					dragOffsetY = my - y;
					return true;
				}
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
		if (draggingWidgetId != null && event.button() == InputConstants.MOUSE_BUTTON_LEFT && width > 0 && height > 0) {
			ModConfig cfg = ConfigManager.getInstance().getConfig();
			HudWidgetConfig wc = cfg.getWidget(draggingWidgetId);
			HudWidget draggedWidget = HudManager.getInstance().getWidgets().stream()
				.filter(w -> w.getId().equals(draggingWidgetId))
				.findFirst()
				.orElse(null);

			double newX = event.x() - dragOffsetX;
			double newY = event.y() - dragOffsetY;

			if (cfg.editorGridSnap) {
				int grid = Math.max(4, cfg.editorGridSize);
				newX = Math.round(newX / grid) * (double) grid;
				newY = Math.round(newY / grid) * (double) grid;
			}

			int maxW = draggedWidget != null ? Math.round(draggedWidget.getBaseWidth() * (float) wc.scale) : 60;
			int maxH = draggedWidget != null ? Math.round(draggedWidget.getBaseHeight() * (float) wc.scale) : 24;
			newX = Math.max(0.0, Math.min(Math.max(0.0, width - maxW), newX));
			newY = Math.max(0.0, Math.min(Math.max(0.0, height - maxH), newY));

			wc.xPercent = newX / (double) width;
			wc.yPercent = newY / (double) height;
			wc.clampValues();
			return true;
		}
		return super.mouseDragged(event, deltaX, deltaY);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (draggingWidgetId != null) {
			draggingWidgetId = null;
			ConfigManager.getInstance().save();
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		ModConfig cfg = ConfigManager.getInstance().getConfig();
		List<HudWidget> widgets = HudManager.getInstance().getWidgets();
		for (int i = widgets.size() - 1; i >= 0; i--) {
			HudWidget widget = widgets.get(i);
			HudWidgetConfig wc = cfg.getWidget(widget.getId());
			int x = (int) Math.round(wc.xPercent * width);
			int y = (int) Math.round(wc.yPercent * height);
			int sw = Math.round(widget.getBaseWidth() * (float) wc.scale);
			int sh = Math.round(widget.getBaseHeight() * (float) wc.scale);

			if (UiRenderer.isHovered(mouseX, mouseY, x, y, sw, sh)) {
				wc.scale += scrollY > 0 ? 0.05 : -0.05;
				wc.clampValues();
				ConfigManager.getInstance().save();
				return true;
			}
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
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
		ConfigManager.getInstance().save();
		minecraft.gui.setScreen(parent);
	}
}
