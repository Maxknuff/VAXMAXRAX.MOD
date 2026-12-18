package com.veylorsky.client.hud;

import com.veylorsky.client.ui.UiRenderer;
import com.veylorsky.client.ui.UiTheme;
import com.veylorsky.config.ConfigManager;
import com.veylorsky.skyblock.DungeonTracker;
import com.veylorsky.util.NumberFormatter;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.List;

/**
 * Zeigt Dungeon-Timer, echte klassifizierte Boss-HP-Balken und aktuelle Dungeon-Events.
 * Zeigt bewusst keine Kills/Tode an, da diese für Veylor Skyblock nicht relevant sind.
 */
public final class DungeonBossWidget implements HudWidget {
	@Override
	public String getId() {
		return "dungeon_boss";
	}

	@Override
	public String getDisplayName() {
		return "Dungeon & Boss-Timer";
	}

	@Override
	public int getBaseWidth() {
		return 196;
	}

	@Override
	public int getBaseHeight() {
		return 64;
	}

	@Override
	public boolean hasLiveData() {
		if (!ConfigManager.getInstance().getConfig().dungeonTrackerEnabled) {
			return false;
		}
		DungeonTracker dt = DungeonTracker.getInstance();
		return dt.isRunActive() || !dt.getActiveBossName().isBlank();
	}

	@Override
	public void render(GuiGraphicsExtractor g, Font font, boolean previewMode) {
		UiRenderer.drawGlassCard(g, 0, 0, getBaseWidth(), getBaseHeight(), 6, UiTheme.hudBackgroundColor(), UiTheme.BORDER_SUBTLE);
		g.fill(0, 5, 2, getBaseHeight() - 5, UiTheme.DANGER);

		DungeonTracker dt = DungeonTracker.getInstance();
		if (!dt.isRunActive() && dt.getActiveBossName().isBlank()) {
			g.text(font, "Dungeon & Boss-Timer", 8, 6, UiTheme.primaryAccent(), false);
			g.text(font, previewMode ? "Vorschau: Timer & Boss-HP" : "Kein aktiver Run", 8, 22, UiTheme.TEXT_SECONDARY, false);
			UiRenderer.drawProgressBar(g, 8, 36, getBaseWidth() - 16, 6, 0.72f, 0xFF1A283B, UiTheme.DANGER, UiTheme.WARNING);
			g.text(font, previewMode ? "Nur für echte Bossbars" : "", 8, 48, UiTheme.TEXT_MUTED, false);
			return;
		}

		String title = dt.isRunActive() ? dt.getCurrentDungeonName() : "Aktiver Boss";
		g.text(font, font.plainSubstrByWidth(title, 128), 8, 6, UiTheme.primaryAccent(), false);

		String timer = NumberFormatter.formatDurationMs(dt.getElapsedMs());
		int tw = font.width(timer);
		g.text(font, timer, getBaseWidth() - 8 - tw, 6, UiTheme.GOLD, false);

		if (!dt.getActiveBossName().isBlank()) {
			String boss = font.plainSubstrByWidth(dt.getActiveBossName(), getBaseWidth() - 48);
			g.text(font, boss, 8, 21, UiTheme.TEXT_PRIMARY, false);
			float hp = dt.getActiveBossProgress();
			String pct = Math.round(hp * 100f) + "%";
			g.text(font, pct, getBaseWidth() - 8 - font.width(pct), 21, UiTheme.WARNING, false);
			UiRenderer.drawProgressBar(g, 8, 33, getBaseWidth() - 16, 6, hp, 0xFF1A283B, UiTheme.DANGER, UiTheme.WARNING);
		} else {
			g.text(font, "Run läuft...", 8, 24, UiTheme.TEXT_SECONDARY, false);
		}

		List<String> events = dt.getRecentEvents(1);
		if (!events.isEmpty()) {
			String ev = font.plainSubstrByWidth(events.get(0), getBaseWidth() - 16);
			g.text(font, ev, 8, 47, UiTheme.TEXT_SECONDARY, false);
		}
	}
}
