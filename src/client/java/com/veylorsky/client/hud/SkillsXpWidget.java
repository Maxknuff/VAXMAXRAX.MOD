package com.veylorsky.client.hud;

import com.veylorsky.config.ConfigManager;
import com.veylorsky.client.ui.UiRenderer;
import com.veylorsky.client.ui.UiTheme;
import com.veylorsky.skyblock.SessionManager;
import com.veylorsky.skyblock.SkillTracker;
import com.veylorsky.util.NumberFormatter;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Zeigt den zuletzt aktiven Skill mit Level, Session-XP, XP/Stunde und Fortschrittsbalken.
 */
public final class SkillsXpWidget implements HudWidget {
	@Override
	public String getId() {
		return "skills_xp";
	}

	@Override
	public String getDisplayName() {
		return "Skills & XP-Tracker";
	}

	@Override
	public int getBaseWidth() {
		return 174;
	}

	@Override
	public int getBaseHeight() {
		return 56;
	}

	@Override
	public boolean hasLiveData() {
		return ConfigManager.getInstance().getConfig().skillTrackerEnabled
			&& SkillTracker.getInstance().hasAnySkillData();
	}

	@Override
	public void render(GuiGraphicsExtractor g, Font font, boolean previewMode) {
		UiRenderer.drawGlassCard(g, 0, 0, getBaseWidth(), getBaseHeight(), 6, UiTheme.hudBackgroundColor(), UiTheme.BORDER_SUBTLE);
		g.fill(0, 5, 2, getBaseHeight() - 5, UiTheme.primaryAccent());

		SkillTracker.SkillData skill = SkillTracker.getInstance().getLastActiveSkill();
		if (skill == null) {
			g.text(font, "Skill-Tracker", 8, 6, UiTheme.primaryAccent(), false);
			g.text(font, previewMode ? "Vorschau: /skills öffnen" : "Keine Skill-Daten", 8, 22, UiTheme.TEXT_SECONDARY, false);
			UiRenderer.drawProgressBar(g, 8, 40, getBaseWidth() - 16, 6, 0.35f, 0xFF1A283B, UiTheme.secondaryAccent(), UiTheme.primaryAccent());
			return;
		}

		String title = skill.name + (skill.level >= 0 ? " Lv." + skill.level : "");
		g.text(font, font.plainSubstrByWidth(title, getBaseWidth() - 70), 8, 6, UiTheme.primaryAccent(), false);

		String gainStr = "+" + NumberFormatter.formatExactCoins(skill.lastXpGain) + " XP";
		int gw = font.width(gainStr);
		g.text(font, gainStr, getBaseWidth() - 8 - gw, 6, UiTheme.SUCCESS, false);

		long now = System.currentTimeMillis();
		SessionManager sm = SessionManager.getInstance();
		if (ConfigManager.getInstance().getConfig().showXpPerHour && skill.sessionXpGained > 0) {
			String rate = NumberFormatter.formatCoins(skill.getXpPerHour(now)) + " XP/h";
			String timer = sm.hasStartedBefore()
				? NumberFormatter.formatDurationMs(sm.getElapsedMs(now)) + " • +" + NumberFormatter.formatCoins(skill.sessionXpGained)
				: "Session: " + NumberFormatter.formatCoins(skill.sessionXpGained);
			g.text(font, font.plainSubstrByWidth(timer, getBaseWidth() - 76), 8, 21, UiTheme.TEXT_SECONDARY, false);
			int rw = font.width(rate);
			g.text(font, rate, getBaseWidth() - 8 - rw, 21, UiTheme.TEXT_PRIMARY, false);
		} else if (!skill.progressText.isEmpty()) {
			g.text(font, font.plainSubstrByWidth(skill.progressText, getBaseWidth() - 16), 8, 21, UiTheme.TEXT_SECONDARY, false);
		}

		double frac = skill.getProgressFraction();
		float progress = frac >= 0 ? (float) frac : 0.0f;
		UiRenderer.drawProgressBar(g, 8, 40, getBaseWidth() - 16, 6, progress, 0xFF1A283B, UiTheme.secondaryAccent(), UiTheme.primaryAccent());
	}
}
