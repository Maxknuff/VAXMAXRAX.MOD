package com.veylorsky.client.hud;

import com.veylorsky.client.ui.UiRenderer;
import com.veylorsky.client.ui.UiTheme;
import com.veylorsky.config.ConfigManager;
import com.veylorsky.skyblock.SlayerAndQuestTracker;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Zeigt aktive Slayer-, Jagd- oder Kopfgeldaufträge, sofern vom Server bereitgestellt.
 */
public final class SlayerQuestWidget implements HudWidget {
	@Override
	public String getId() {
		return "slayer_quests";
	}

	@Override
	public String getDisplayName() {
		return "Slayer & Aufträge";
	}

	@Override
	public int getBaseWidth() {
		return 178;
	}

	@Override
	public int getBaseHeight() {
		return 48;
	}

	@Override
	public boolean hasLiveData() {
		return ConfigManager.getInstance().getConfig().slayerTrackerEnabled
			&& SlayerAndQuestTracker.getInstance().hasObservedQuest();
	}

	@Override
	public void render(GuiGraphicsExtractor g, Font font, boolean previewMode) {
		UiRenderer.drawGlassCard(g, 0, 0, getBaseWidth(), getBaseHeight(), 6, UiTheme.hudBackgroundColor(), UiTheme.BORDER_SUBTLE);
		g.fill(0, 5, 2, getBaseHeight() - 5, UiTheme.secondaryAccent());
		g.text(font, "Slayer & Aufträge", 8, 6, UiTheme.primaryAccent(), false);

		SlayerAndQuestTracker tracker = SlayerAndQuestTracker.getInstance();
		if (!tracker.hasObservedQuest()) {
			g.text(font, previewMode ? "Vorschau: Aktive Aufträge" : "Kein Auftrag aktiv", 8, 22, UiTheme.TEXT_SECONDARY, false);
			return;
		}
		String quest = font.plainSubstrByWidth(tracker.getActiveQuestName(), getBaseWidth() - 16);
		g.text(font, quest, 8, 20, UiTheme.TEXT_PRIMARY, false);
		String prog = font.plainSubstrByWidth(tracker.getProgressText(), getBaseWidth() - 16);
		g.text(font, prog, 8, 33, UiTheme.SUCCESS, false);
	}
}
