package com.veylorsky.client.hud;

import com.veylorsky.client.core.LiveGameDataTracker;
import com.veylorsky.client.core.VeylorServerDetector;
import com.veylorsky.client.ui.UiRenderer;
import com.veylorsky.client.ui.UiTheme;
import com.veylorsky.config.ConfigManager;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.Locale;

/**
 * Kompakte, dezente HUD-Anzeige für den aktuellen Mining-Fortschritt (z. B. {@code Mine: 73 %}).
 * Ohne Animationen, ohne riesige Bossbar — nur auf Basis realer Serverdaten.
 */
public final class MiningProgressWidget implements HudWidget {
	private int dynamicWidth = 82;

	@Override
	public String getId() {
		return "mining_progress";
	}

	@Override
	public String getDisplayName() {
		return "Mining-Fortschritt (Kompakt)";
	}

	@Override
	public int getBaseWidth() {
		return dynamicWidth;
	}

	@Override
	public int getBaseHeight() {
		return 18;
	}

	@Override
	public boolean hasLiveData() {
		if (!VeylorServerDetector.getInstance().areServerFeaturesActive()
			|| !ConfigManager.getInstance().getConfig().bossBarTrackingEnabled) {
			return false;
		}
		return LiveGameDataTracker.getInstance().getRealMiningPercent() != null;
	}

	@Override
	public void render(GuiGraphicsExtractor g, Font font, boolean previewMode) {
		Double pct = LiveGameDataTracker.getInstance().getRealMiningPercent();
		String label;
		if (pct != null) {
			label = String.format(Locale.GERMANY, "Mine: %d %%", Math.round(pct));
		} else if (previewMode) {
			label = "Mine: 73 %";
		} else {
			return;
		}

		dynamicWidth = Math.max(70, font.width(label) + 18);
		UiRenderer.drawGlassCard(g, 0, 0, dynamicWidth, getBaseHeight(), 5, UiTheme.hudBackgroundColor(), UiTheme.BORDER_SUBTLE);
		g.fill(0, 4, 2, getBaseHeight() - 4, UiTheme.SUCCESS);
		g.text(font, label, 8, 5, UiTheme.TEXT_PRIMARY, false);
	}
}
