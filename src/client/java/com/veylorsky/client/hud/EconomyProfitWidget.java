package com.veylorsky.client.hud;

import com.veylorsky.client.core.LiveGameDataTracker;
import com.veylorsky.client.core.VeylorServerDetector;
import com.veylorsky.client.ui.UiRenderer;
import com.veylorsky.client.ui.UiTheme;
import com.veylorsky.config.ConfigManager;
import com.veylorsky.economy.PriceCache;
import com.veylorsky.economy.ProfitTracker;
import com.veylorsky.util.NumberFormatter;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Zeigt realen Session-Gewinn/Verlust, Coins/Stunde und erfassten Inventarwert aus PriceCache.
 * Zeigt niemals erfundene Profitwerte an, wenn keine reale Datengrundlage vorliegt.
 */
public final class EconomyProfitWidget implements HudWidget {
	@Override
	public String getId() {
		return "economy_profit";
	}

	@Override
	public String getDisplayName() {
		return "Wirtschaft & Profit";
	}

	@Override
	public int getBaseWidth() {
		return 178;
	}

	@Override
	public int getBaseHeight() {
		return 68;
	}

	@Override
	public boolean hasLiveData() {
		if (!VeylorServerDetector.getInstance().areServerFeaturesActive()) {
			return false;
		}
		if (!ConfigManager.getInstance().getConfig().profitTrackerEnabled) {
			return false;
		}
		return ProfitTracker.getInstance().hasRecordedActivity()
			|| LiveGameDataTracker.getInstance().getInventoryRealValue() > 0;
	}

	@Override
	public void render(GuiGraphicsExtractor g, Font font, boolean previewMode) {
		UiRenderer.drawGlassCard(g, 0, 0, getBaseWidth(), getBaseHeight(), 6, UiTheme.hudBackgroundColor(), UiTheme.BORDER_SUBTLE);
		g.fill(0, 5, 2, getBaseHeight() - 5, UiTheme.GOLD);
		g.text(font, "Wirtschaft & Profit", 8, 6, UiTheme.primaryAccent(), false);

		ProfitTracker profit = ProfitTracker.getInstance();
		double net = profit.getNetProfit();
		double cph = profit.getCoinsPerHour();
		double invVal = LiveGameDataTracker.getInstance().getInventoryRealValue();
		int cacheSize = PriceCache.getInstance().size();

		String netStr = profit.hasRecordedActivity()
			? NumberFormatter.formatSignedCoins(net)
			: (previewMode ? "Live Profit" : "-");
		int netColor = !profit.hasRecordedActivity() ? UiTheme.TEXT_MUTED
			: (net > 0 ? UiTheme.SUCCESS : (net < 0 ? UiTheme.DANGER : UiTheme.TEXT_PRIMARY));
		drawRow(g, font, "Netto", netStr, 20, netColor);

		String cphStr = profit.hasRecordedActivity()
			? NumberFormatter.formatSignedCoins(cph) + "/h"
			: (previewMode ? "Coins/h" : "-");
		drawRow(g, font, "Rate", cphStr, 32, UiTheme.TEXT_PRIMARY);

		String invStr = invVal > 0 ? NumberFormatter.formatCoins(invVal) : (previewMode ? "Aus Cache" : "-");
		drawRow(g, font, "Inv-Wert", invStr, 44, UiTheme.GOLD);

		drawRow(g, font, "Preise", cacheSize + " Items", 56, UiTheme.TEXT_SECONDARY);
	}

	private void drawRow(GuiGraphicsExtractor g, Font font, String label, String value, int y, int color) {
		g.text(font, label + ":", 8, y, UiTheme.TEXT_SECONDARY, false);
		int vw = font.width(value);
		g.text(font, value, getBaseWidth() - 8 - vw, y, color, false);
	}
}
