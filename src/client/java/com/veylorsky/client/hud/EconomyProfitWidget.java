package com.veylorsky.client.hud;

import com.veylorsky.client.core.LiveGameDataTracker;
import com.veylorsky.client.core.VeylorServerDetector;
import com.veylorsky.client.ui.UiRenderer;
import com.veylorsky.client.ui.UiTheme;
import com.veylorsky.config.ConfigManager;
import com.veylorsky.economy.FarmingSessionTracker;
import com.veylorsky.economy.PriceCache;
import com.veylorsky.economy.ProfitTracker;
import com.veylorsky.util.NumberFormatter;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Zeigt aktive Farming-Rate auf Basis realer Veylor-Market-Verkaufspreise (`marketSellPrice`)
 * erst nach Erreichen der 100k-Schwelle, Session-Bilanz sowie unverändert stabilen Inventory Value.
 */
public final class EconomyProfitWidget implements HudWidget {
	private int dynamicHeight = 68;

	@Override
	public String getId() {
		return "economy_profit";
	}

	@Override
	public String getDisplayName() {
		return "Wirtschaft, Farming & Profit";
	}

	@Override
	public int getBaseWidth() {
		return 184;
	}

	@Override
	public int getBaseHeight() {
		return dynamicHeight;
	}

	@Override
	public boolean hasLiveData() {
		if (!VeylorServerDetector.getInstance().areServerFeaturesActive()) {
			return false;
		}
		if (!ConfigManager.getInstance().getConfig().profitTrackerEnabled) {
			return false;
		}
		double threshold = ConfigManager.getInstance().getConfig().farmingActivationThresholdCoins;
		FarmingSessionTracker farming = FarmingSessionTracker.getInstance();
		return farming.isThresholdReached(threshold)
			|| ProfitTracker.getInstance().hasRecordedActivity()
			|| LiveGameDataTracker.getInstance().getInventoryRealValue() > 0;
	}

	@Override
	public void render(GuiGraphicsExtractor g, Font font, boolean previewMode) {
		long now = System.currentTimeMillis();
		double threshold = ConfigManager.getInstance().getConfig().farmingActivationThresholdCoins;
		FarmingSessionTracker farming = FarmingSessionTracker.getInstance();
		FarmingSessionTracker.FarmingState fState = farming.getState(now);
		boolean thresholdReached = farming.isThresholdReached(threshold);
		boolean rateActive = farming.isRateDisplayActive(now, threshold);
		ProfitTracker profit = ProfitTracker.getInstance();
		double invVal = LiveGameDataTracker.getInstance().getInventoryRealValue();

		boolean showFarmingRows = previewMode || thresholdReached;
		dynamicHeight = showFarmingRows ? 80 : 56;

		UiRenderer.drawGlassCard(g, 0, 0, getBaseWidth(), dynamicHeight, 6, UiTheme.hudBackgroundColor(), UiTheme.BORDER_SUBTLE);
		g.fill(0, 5, 2, dynamicHeight - 5, UiTheme.GOLD);

		g.text(font, "Wirtschaft & Farming", 8, 6, UiTheme.primaryAccent(), false);
		String statusTxt = previewMode && !thresholdReached
			? "Ab " + NumberFormatter.formatCoins(threshold)
			: (rateActive ? "Aktiv" : (thresholdReached && fState == FarmingSessionTracker.FarmingState.PAUSED ? "Pausiert" : ""));
		if (!statusTxt.isEmpty()) {
			int statusColor = rateActive ? UiTheme.SUCCESS : (fState == FarmingSessionTracker.FarmingState.PAUSED ? UiTheme.WARNING : UiTheme.TEXT_MUTED);
			g.text(font, statusTxt, getBaseWidth() - 8 - font.width(statusTxt), 6, statusColor, false);
		}

		int y = 20;
		if (showFarmingRows) {
			double farmCph = farming.getMarketSellCoinsPerHour(now, threshold);
			String farmStr = rateActive && farmCph > 0
				? NumberFormatter.formatCoins(farmCph) + "/h"
				: (previewMode ? "Market-Verkauf/h" : "Pausiert");
			drawRow(g, font, "Farm-Rate", farmStr, y, rateActive ? UiTheme.SUCCESS : UiTheme.TEXT_MUTED);
			y += 12;

			double farmEarned = farming.getMarketSellValueGained();
			String earnedStr = farmEarned > 0
				? NumberFormatter.formatCoins(farmEarned) + " (" + farming.getFarmedMarketItemsCount() + "x)"
				: (previewMode ? "0 Coins" : "-");
			drawRow(g, font, "Market-Ertrag", earnedStr, y, UiTheme.TEXT_PRIMARY);
			y += 12;
		}

		String netStr = profit.hasRecordedActivity()
			? NumberFormatter.formatSignedCoins(profit.getNetProfit())
			: (previewMode ? "Live Profit" : "-");
		int netColor = !profit.hasRecordedActivity() ? UiTheme.TEXT_MUTED
			: (profit.getNetProfit() > 0 ? UiTheme.SUCCESS : (profit.getNetProfit() < 0 ? UiTheme.DANGER : UiTheme.TEXT_PRIMARY));
		drawRow(g, font, "Session Netto", netStr, y, netColor);
		y += 12;

		String invStr = invVal > 0 ? NumberFormatter.formatCoins(invVal) : (previewMode ? "Aus Cache" : "-");
		drawRow(g, font, "Inv-Wert", invStr, y, UiTheme.GOLD);
		y += 12;

		drawRow(g, font, "Cache", PriceCache.getInstance().size() + " Items", y, UiTheme.TEXT_SECONDARY);
	}

	private void drawRow(GuiGraphicsExtractor g, Font font, String label, String value, int y, int color) {
		g.text(font, label + ":", 8, y, UiTheme.TEXT_SECONDARY, false);
		int vw = font.width(value);
		g.text(font, value, getBaseWidth() - 8 - vw, y, color, false);
	}
}
