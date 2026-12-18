package com.veylorsky.client.hud;

import com.veylorsky.client.core.LiveGameDataTracker;
import com.veylorsky.client.core.VeylorServerDetector;
import com.veylorsky.client.ui.ResourcePackTextHelper;
import com.veylorsky.client.ui.UiRenderer;
import com.veylorsky.client.ui.UiTheme;
import com.veylorsky.parser.ScoreboardParser;
import com.veylorsky.util.NumberFormatter;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

/**
 * Zeigt den erkannten Veylor-Spielmodus sowie reale Scoreboard-Daten (Coins, Bank, Insel-Level, Zone).
 */
public final class SkyBlockStatusWidget implements HudWidget {
	private int dynamicHeight = 56;

	@Override
	public String getId() {
		return "skyblock_status";
	}

	@Override
	public String getDisplayName() {
		return "SkyBlock Status & Kontostand";
	}

	@Override
	public int getBaseWidth() {
		return 178;
	}

	@Override
	public int getBaseHeight() {
		return dynamicHeight;
	}

	@Override
	public boolean hasLiveData() {
		return VeylorServerDetector.getInstance().areServerFeaturesActive();
	}

	@Override
	public void render(GuiGraphicsExtractor g, Font font, boolean previewMode) {
		LiveGameDataTracker tracker = LiveGameDataTracker.getInstance();
		ScoreboardParser.ParsedScoreboard sb = tracker.getScoreboardData();
		VeylorServerDetector detector = VeylorServerDetector.getInstance();

		List<String[]> rows = new ArrayList<>();
		if (sb.location() != null && !sb.location().isBlank()) {
			String cleanLoc = ResourcePackTextHelper.sanitizePlainText(sb.location(), font);
			if (!cleanLoc.isBlank()) {
				rows.add(new String[]{"Zone", cleanLoc, String.valueOf(UiTheme.primaryAccent())});
			}
		}
		if (sb.coins() != null) {
			rows.add(new String[]{"Coins", NumberFormatter.formatExactCoins(sb.coins()), String.valueOf(UiTheme.GOLD)});
		}
		if (sb.bankCoins() != null) {
			rows.add(new String[]{"Bank", NumberFormatter.formatCoins(sb.bankCoins()), String.valueOf(UiTheme.GOLD)});
		}
		if (sb.islandLevel() != null) {
			rows.add(new String[]{"Insel-Lv", NumberFormatter.formatExactCoins(sb.islandLevel()), String.valueOf(UiTheme.SUCCESS)});
		}

		if (rows.isEmpty() && previewMode) {
			rows.add(new String[]{"Layout", "Live-Daten vom Server", String.valueOf(UiTheme.TEXT_SECONDARY)});
			rows.add(new String[]{"Coins", "Aus Scoreboard", String.valueOf(UiTheme.TEXT_MUTED)});
		} else if (rows.isEmpty()) {
			rows.add(new String[]{"Status", "Warte auf Scoreboard", String.valueOf(UiTheme.TEXT_SECONDARY)});
		}

		dynamicHeight = 24 + rows.size() * 12;
		UiRenderer.drawGlassCard(g, 0, 0, getBaseWidth(), dynamicHeight, 6, UiTheme.hudBackgroundColor(), UiTheme.BORDER_SUBTLE);
		g.fill(0, 5, 2, dynamicHeight - 5, UiTheme.primaryAccent());

		String header = detector.isOnVeylor() ? detector.getCurrentMode().getDisplayName() : "Veylor SkyBlock";
		g.text(font, header, 8, 6, UiTheme.primaryAccent(), false);

		int y = 20;
		for (String[] row : rows) {
			g.text(font, row[0] + ":", 8, y, UiTheme.TEXT_SECONDARY, false);
			int valColor = Integer.parseInt(row[2]);
			String val = font.plainSubstrByWidth(row[1], getBaseWidth() - 62);
			int valW = font.width(val);
			g.text(font, val, getBaseWidth() - 8 - valW, y, valColor, false);
			y += 12;
		}
	}
}
