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
 * Zeigt aktive Farming-Rate auf Basis realer Veylor-Market-Verkaufspreise (`marketSellPrice`),
 * Session-Bilanz sowie unverändert stabilen Inventory Value (`PriceCache`).
 * Berechnet niemals Coins/Stunde im Leerlauf oder auf Basis von Ankaufpreisen.
 */
public final class EconomyProfitWidget implements HudWidget {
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
		return 80;
	}

	@Override
	public boolean hasLiveData() {
		if (!VeylorServerDetector.getInstance().areServerFeaturesActive()) {
			return false;
		}
		if (!ConfigManager.getInstance().getConfig().profitTrackerEnabled) {
			return false;
		}
		FarmingSessionTracker farming = FarmingSessionTracker.getInstance();
		return farming.getFarmedTotalItemsCount() > 0
			|| farming.getDirectFarmingCoinGains() > 0
			|| ProfitTracker.getInstance().hasRecordedActivity()
			|| LiveGameDataTracker.getInstance().getInventoryRealValue() > 0;
	}

	@Override
	public void render(GuiGraphicsExtractor g, Font font, boolean previewMode) {
		UiRenderer.drawGlassCard(g, 0, 0, getBaseWidth(), getBaseHeight(), 6, UiTheme.hudBackgroundColor(), UiTheme.BORDER_SUBTLE);
		g.fill(0, 5, 2, getBaseHeight() - 5, UiTheme.GOLD);

		long now = System.currentTimeMillis();
		FarmingSessionTracker farming = FarmingSessionTracker.getInstance();
		FarmingSessionTracker.FarmingState fState = farming.getState(now);
		ProfitTracker profit = ProfitTracker.getInstance();
		double invVal = LiveGameDataTracker.getInstance().getInventoryRealValue();

		g.text(font, "Wirtschaft & Farming", 8, 6, UiTheme.primaryAccent(), false);
		String statusTxt = previewMode && fState == FarmingSessionTracker.FarmingState.IDLE ? "Vorschau" : fState.displayName;
		int statusColor = fState == FarmingSessionTracker.FarmingState.ACTIVE ? UiTheme.SUCCESS
			: (fState == FarmingSessionTracker.FarmingState.PAUSED ? UiTheme.WARNING : UiTheme.TEXT_MUTED);
		g.text(font, statusTxt, getBaseWidth() - 8 - font.width(statusTxt), 6, statusColor, false);

		// 1. Reale Market-Verkaufswert-Rate (Coins/h nur bei aktivem Farming)
		double farmCph = farming.getCombinedFarmingCoinsPerHour(now);
		String farmStr = fState == FarmingSessionTracker.FarmingState.ACTIVE && farmCph > 0
			? NumberFormatter.formatCoins(farmCph) + "/h"
			: (previewMode ? "Market-Verkauf/h" : (fState == FarmingSessionTracker.FarmingState.PAUSED ? "Pausiert" : "-"));
		drawRow(g, font, "Farm-Rate", farmStr, 20, fState == FarmingSessionTracker.FarmingState.ACTIVE ? UiTheme.SUCCESS : UiTheme.TEXT_MUTED);

		// 2. Gefarmter Market-Verkaufswert (oder direkte Coin-Gewinne)
		double farmEarned = farming.getMarketSellValueGained() + farming.getDirectFarmingCoinGains();
		String earnedStr = farmEarned > 0
			? NumberFormatter.formatCoins(farmEarned) + " (" + farming.getFarmedMarketItemsCount() + "x)"
			: (previewMode ? "0 Coins" : "-");
		drawRow(g, font, "Market-Ertrag", earnedStr, 32, UiTheme.TEXT_PRIMARY);

		// 3. Netto Profit aus Session-Transaktionen
		String netStr = profit.hasRecordedActivity()
			? NumberFormatter.formatSignedCoins(profit.getNetProfit())
			: (previewMode ? "Live Profit" : "-");
		int netColor = !profit.hasRecordedActivity() ? UiTheme.TEXT_MUTED
			: (profit.getNetProfit() > 0 ? UiTheme.SUCCESS : (profit.getNetProfit() < 0 ? UiTheme.DANGER : UiTheme.TEXT_PRIMARY));
		drawRow(g, font, "Session Netto", netStr, 44, netColor);

		// 4. Unveränderter Inventory Value
		String invStr = invVal > 0 ? NumberFormatter.formatCoins(invVal) : (previewMode ? "Aus Cache" : "-");
		drawRow(g, font, "Inv-Wert", invStr, 56, UiTheme.GOLD);

		drawRow(g, font, "Cache", PriceCache.getInstance().size() + " Items", 68, UiTheme.TEXT_SECONDARY);
	}

	private void drawRow(GuiGraphicsExtractor g, Font font, String label, String value, int y, int color) {
		g.text(font, label + ":", 8, y, UiTheme.TEXT_SECONDARY, false);
		int vw = font.width(value);
		g.text(font, value, getBaseWidth() - 8 - vw, y, color, false);
	}
}
