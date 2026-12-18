package com.veylorsky.client.hud;

import com.veylorsky.client.core.LiveGameDataTracker;
import com.veylorsky.client.core.VeylorServerDetector;
import com.veylorsky.client.ui.UiRenderer;
import com.veylorsky.client.ui.UiTheme;
import com.veylorsky.config.ConfigManager;
import com.veylorsky.parser.BossBarClassifier;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.List;

/**
 * Zeigt klassifizierte obere Statusanzeigen getrennt nach Pets/Haustieren,
 * Mining-/Skill-Fortschritt und Server-Status — niemals als Bossgegner verwechselt.
 */
public final class TopStatusWidget implements HudWidget {
	private int dynamicHeight = 48;

	@Override
	public String getId() {
		return "top_status";
	}

	@Override
	public String getDisplayName() {
		return "Pets, Mining & Statusanzeigen";
	}

	@Override
	public int getBaseWidth() {
		return 196;
	}

	@Override
	public int getBaseHeight() {
		return dynamicHeight;
	}

	@Override
	public boolean hasLiveData() {
		if (!VeylorServerDetector.getInstance().areServerFeaturesActive()
			|| !ConfigManager.getInstance().getConfig().bossBarTrackingEnabled) {
			return false;
		}
		LiveGameDataTracker live = LiveGameDataTracker.getInstance();
		return live.getActivePetBar() != null
			|| live.getActiveMiningBar() != null
			|| live.getActiveServerStatusBar() != null
			|| !live.getOtherStatusBars().isEmpty();
	}

	@Override
	public void render(GuiGraphicsExtractor g, Font font, boolean previewMode) {
		LiveGameDataTracker live = LiveGameDataTracker.getInstance();
		BossBarClassifier.ClassifiedBar pet = live.getActivePetBar();
		BossBarClassifier.ClassifiedBar mining = live.getActiveMiningBar();
		BossBarClassifier.ClassifiedBar server = live.getActiveServerStatusBar();
		List<BossBarClassifier.ClassifiedBar> others = live.getOtherStatusBars();

		int rowsHeight = 20;
		if (pet != null) {
			rowsHeight += 14;
		}
		if (mining != null) {
			rowsHeight += 22;
		}
		if (server != null) {
			rowsHeight += 14;
		}
		if (!others.isEmpty()) {
			rowsHeight += 14;
		}
		if (pet == null && mining == null && server == null && others.isEmpty()) {
			rowsHeight = previewMode ? 52 : 38;
		}
		dynamicHeight = rowsHeight + 6;

		UiRenderer.drawGlassCard(g, 0, 0, getBaseWidth(), dynamicHeight, 6, UiTheme.hudBackgroundColor(), UiTheme.BORDER_SUBTLE);
		g.fill(0, 5, 2, dynamicHeight - 5, UiTheme.primaryAccent());
		g.text(font, "Obere Statusanzeigen", 8, 6, UiTheme.primaryAccent(), false);

		int y = 20;
		if (pet == null && mining == null && server == null && others.isEmpty()) {
			g.text(font, previewMode ? "Vorschau: Pets / Mining / Status" : "Keine aktiven Statusbars",
				8, y, UiTheme.TEXT_SECONDARY, false);
			if (previewMode) {
				UiRenderer.drawProgressBar(g, 8, y + 14, getBaseWidth() - 16, 5, 0.65f, 0xFF1A283B, UiTheme.secondaryAccent(), UiTheme.primaryAccent());
			}
			return;
		}

		if (pet != null) {
			String txt = font.plainSubstrByWidth("Pet: " + pet.label(), getBaseWidth() - 16);
			g.text(font, txt, 8, y, UiTheme.GOLD, false);
			y += 14;
		}

		if (mining != null) {
			String pct = Math.round(mining.progress() * 100f) + "%";
			String txt = font.plainSubstrByWidth("Fortschritt: " + mining.label(), getBaseWidth() - 44);
			g.text(font, txt, 8, y, UiTheme.SUCCESS, false);
			g.text(font, pct, getBaseWidth() - 8 - font.width(pct), y, UiTheme.TEXT_PRIMARY, false);
			UiRenderer.drawProgressBar(g, 8, y + 11, getBaseWidth() - 16, 5, mining.progress(), 0xFF1A283B, UiTheme.secondaryAccent(), UiTheme.SUCCESS);
			y += 22;
		}

		if (server != null) {
			String txt = font.plainSubstrByWidth("Server: " + server.label(), getBaseWidth() - 16);
			g.text(font, txt, 8, y, UiTheme.TEXT_PRIMARY, false);
			y += 14;
		}

		if (!others.isEmpty()) {
			String txt = font.plainSubstrByWidth("Info: " + others.get(0).label(), getBaseWidth() - 16);
			g.text(font, txt, 8, y, UiTheme.TEXT_SECONDARY, false);
		}
	}
}
