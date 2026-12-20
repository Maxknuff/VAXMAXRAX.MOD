package com.veylorsky.client.hud;

import com.veylorsky.client.miner.MinerMacroController;
import com.veylorsky.client.ui.UiRenderer;
import com.veylorsky.client.ui.UiTheme;
import com.veylorsky.config.ConfigManager;
import com.veylorsky.miner.MinerStatus;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Kompaktes HUD-Widget für den Live-Status des integrierten GrubenMiner 1.3.1
 * (Grubengröße, Bahn/Wende, Untergrenze, abgebaute Ziele, Reset-Status & Mausbindung).
 */
public final class MinerMacroHudWidget implements HudWidget {
	@Override
	public String getId() {
		return "miner_macro";
	}

	@Override
	public String getDisplayName() {
		return "Miner Macro";
	}

	@Override
	public int getBaseWidth() {
		return 184;
	}

	@Override
	public int getBaseHeight() {
		return 66;
	}

	@Override
	public boolean hasLiveData() {
		if (!ConfigManager.getInstance().getConfig().minerMacroEnabled) {
			return false;
		}
		return MinerMacroController.getInstance().isRunning();
	}

	@Override
	public void render(GuiGraphicsExtractor g, Font font, boolean previewMode) {
		MinerMacroController ctrl = MinerMacroController.getInstance();
		MinerStatus st = ctrl.getStatus();

		int stripe = switch (st) {
			case ACTIVE -> UiTheme.SUCCESS;
			case PAUSED, WAITING_RESET, RETURNING -> UiTheme.WARNING;
			case STOPPED -> UiTheme.DANGER;
			default -> UiTheme.primaryAccent();
		};

		UiRenderer.drawGlassCard(g, 0, 0, getBaseWidth(), getBaseHeight(), 6, UiTheme.hudBackgroundColor(), UiTheme.BORDER_SUBTLE);
		g.fill(0, 5, 2, getBaseHeight() - 5, stripe);

		g.text(font, "GrubenMiner", 8, 6, UiTheme.primaryAccent(), false);
		String badge = previewMode && !ctrl.isRunning() ? "Vorschau" : st.displayName;
		g.text(font, badge, getBaseWidth() - 8 - font.width(badge), 6, stripe, false);

		String line1 = previewMode && !ctrl.isRunning()
			? "45 × 45 • Auto-Bedrock"
			: (ctrl.getPitDimensionsLabel() + " • " + ctrl.getLaneProgressLabel());
		g.text(font, font.plainSubstrByWidth(line1, getBaseWidth() - 16), 8, 20, UiTheme.TEXT_PRIMARY, false);

		String line2 = previewMode && !ctrl.isRunning()
			? "Untergrenze: Auto (Bedrock)"
			: ("Unten: " + ctrl.getBottomYLabel() + " • Ziele: " + ctrl.getTargetsMined());
		g.text(font, font.plainSubstrByWidth(line2, getBaseWidth() - 16), 8, 34, UiTheme.GOLD, false);

		String line3 = previewMode && !ctrl.isRunning()
			? "Reset-Rückkehr & 3×3-Fadenkreuz"
			: (ctrl.getCurrentActionLabel() + (ctrl.isCursorDetached() ? " • Maus frei" : ""));
		g.text(font, font.plainSubstrByWidth(line3, getBaseWidth() - 16), 8, 48, UiTheme.TEXT_SECONDARY, false);
	}
}
