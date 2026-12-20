package com.veylorsky.client.hud;

import com.veylorsky.client.miner.MinerMacroController;
import com.veylorsky.client.ui.UiRenderer;
import com.veylorsky.client.ui.UiTheme;
import com.veylorsky.config.ConfigManager;
import com.veylorsky.miner.MinerMacroState.MacroStatus;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.Locale;

/**
 * Kompaktes HUD-Widget für den Live-Status des Miner-Makros
 * (Position X/Y/Z, Ebene, Runde, Bewegung, Bereiche, Prozent, nächste Aktion).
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
		return 192;
	}

	@Override
	public int getBaseHeight() {
		return 78;
	}

	@Override
	public boolean hasLiveData() {
		if (!ConfigManager.getInstance().getConfig().minerMacroEnabled) {
			return false;
		}
		MacroStatus status = MinerMacroController.getInstance().getStatus();
		return status == MacroStatus.ACTIVE || status == MacroStatus.PAUSED;
	}

	@Override
	public void render(GuiGraphicsExtractor g, Font font, boolean previewMode) {
		MinerMacroController ctrl = MinerMacroController.getInstance();
		MacroStatus status = ctrl.getStatus();

		UiRenderer.drawGlassCard(g, 0, 0, getBaseWidth(), getBaseHeight(), 6, UiTheme.hudBackgroundColor(), UiTheme.BORDER_SUBTLE);
		int stripe = status == MacroStatus.ACTIVE ? UiTheme.SUCCESS : (status == MacroStatus.PAUSED ? UiTheme.WARNING : UiTheme.primaryAccent());
		g.fill(0, 5, 2, getBaseHeight() - 5, stripe);

		g.text(font, "Miner Macro", 8, 6, UiTheme.primaryAccent(), false);
		String stateTxt = previewMode && status == MacroStatus.IDLE ? "Vorschau" : status.displayName;
		g.text(font, stateTxt, getBaseWidth() - 8 - font.width(stateTxt), 6, stripe, false);

		int done = ctrl.getCompletedCellsCount();
		int total = ctrl.getTotalCellsPerLayer();
		double pct = ctrl.getProgressPercent();
		String line1 = "Ebene " + ctrl.getCurrentLayer() + " • " + done + " / " + total;
		String pctStr = String.format(Locale.GERMANY, "%.1f %%", pct);
		g.text(font, line1, 8, 19, UiTheme.TEXT_PRIMARY, false);
		g.text(font, pctStr, getBaseWidth() - 8 - font.width(pctStr), 19, UiTheme.GOLD, false);

		UiRenderer.drawProgressBar(g, 8, 31, getBaseWidth() - 16, 5,
			(float) (pct / 100.0), 0xFF1A283B, UiTheme.secondaryAccent(), UiTheme.primaryAccent());

		String moveLine = previewMode && status == MacroStatus.IDLE
			? "Links-Spirale • Runde 1 / " + ctrl.getTotalRings()
			: ("Runde " + ctrl.getCurrentRingNumber() + "/" + ctrl.getTotalRings()
				+ " • " + ctrl.getCurrentMovementLabel() + " (" + ctrl.getCurrentHeadingLabel() + ")");
		g.text(font, font.plainSubstrByWidth(moveLine, getBaseWidth() - 16), 8, 40, UiTheme.TEXT_SECONDARY, false);

		String nextLine = previewMode && status == MacroStatus.IDLE
			? "Start: " + ctrl.getStartPointLabel()
			: ("Aktuell: " + ctrl.getCurrentCenterLabel() + " → " + ctrl.getNextCenterLabel());
		g.text(font, font.plainSubstrByWidth(nextLine, getBaseWidth() - 16), 8, 52, UiTheme.TEXT_SECONDARY, false);

		String coordLine = previewMode && status == MacroStatus.IDLE
			? ctrl.getFieldBoundsLabel()
			: ("Abbau Y=" + ctrl.getCurrentLayerY() + " | Fuß Y=" + (int) Math.rint(ctrl.getCurrentFootY()) + " • " + ctrl.getCurrentHeadingLabel());
		g.text(font, font.plainSubstrByWidth(coordLine, getBaseWidth() - 16), 8, 64, UiTheme.TEXT_MUTED, false);
	}
}
