package com.veylorsky.client.hud;

import com.veylorsky.client.core.LiveGameDataTracker;
import com.veylorsky.client.core.VeylorServerDetector;
import com.veylorsky.client.ui.ResourcePackTextHelper;
import com.veylorsky.client.ui.UiRenderer;
import com.veylorsky.client.ui.UiTheme;
import com.veylorsky.config.ConfigManager;
import com.veylorsky.parser.BossBarClassifier;
import com.veylorsky.skyblock.PetTracker;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Zeigt klassifizierte obere Statusanzeigen getrennt nach Pets/Haustieren,
 * Mining-/Skill-Fortschritt und Server-Status — mit voller Veylor-Resource-Pack-Unterstützung
 * und ohne leere Platzhalter-Kästchen.
 */
public final class TopStatusWidget implements HudWidget {
	private int dynamicHeight = 48;

	@Override
	public String getId() {
		return "top_status";
	}

	@Override
	public String getDisplayName() {
		return "Pets & Statusanzeigen";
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
		boolean hasTrackedPet = ConfigManager.getInstance().getConfig().petTrackerEnabled && PetTracker.getInstance().hasVerifiedPet();
		return hasTrackedPet
			|| live.getActivePetBar() != null
			|| live.getActiveMiningBar() != null
			|| live.getActiveServerStatusBar() != null
			|| !live.getOtherStatusBars().isEmpty();
	}

	@Override
	public void render(GuiGraphicsExtractor g, Font font, boolean previewMode) {
		LiveGameDataTracker live = LiveGameDataTracker.getInstance();
		PetTracker.PetInfo verifiedPet = ConfigManager.getInstance().getConfig().petTrackerEnabled
			? PetTracker.getInstance().getActivePet()
			: null;
		BossBarClassifier.ClassifiedBar pet = live.getActivePetBar();
		BossBarClassifier.ClassifiedBar mining = live.getActiveMiningBar();
		BossBarClassifier.ClassifiedBar server = live.getActiveServerStatusBar();
		List<BossBarClassifier.ClassifiedBar> others = live.getOtherStatusBars();

		int rowsHeight = 20;
		if (verifiedPet != null || pet != null) {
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
		if (verifiedPet == null && pet == null && mining == null && server == null && others.isEmpty()) {
			rowsHeight = previewMode ? 52 : 38;
		}
		dynamicHeight = rowsHeight + 6;

		UiRenderer.drawGlassCard(g, 0, 0, getBaseWidth(), dynamicHeight, 6, UiTheme.hudBackgroundColor(), UiTheme.BORDER_SUBTLE);
		g.fill(0, 5, 2, dynamicHeight - 5, UiTheme.primaryAccent());
		g.text(font, "Pets & Statusanzeigen", 8, 6, UiTheme.primaryAccent(), false);

		int y = 20;
		if (verifiedPet == null && pet == null && mining == null && server == null && others.isEmpty()) {
			g.text(font, previewMode ? "Aktuelles Pet: Skelett – Level 9" : "Keine aktiven Statusbars",
				8, y, UiTheme.TEXT_SECONDARY, false);
			if (previewMode) {
				UiRenderer.drawProgressBar(g, 8, y + 14, getBaseWidth() - 16, 5, 0.65f, 0xFF1A283B, UiTheme.secondaryAccent(), UiTheme.primaryAccent());
			}
			return;
		}

		if (verifiedPet != null) {
			String petLine = "Aktuelles Pet: " + verifiedPet.formatDetailedDisplay();
			g.text(font, font.plainSubstrByWidth(petLine, getBaseWidth() - 16), 8, y, UiTheme.GOLD, false);
			y += 14;
		} else if (pet != null) {
			Component safePet = ResourcePackTextHelper.sanitizeForHud(live.getActivePetComponent(), font);
			Component line = Component.literal("Pet: ").withColor(UiTheme.TEXT_SECONDARY).append(safePet);
			g.text(font, font.substrByWidth(line, getBaseWidth() - 16).getString(), 8, y, UiTheme.GOLD, false);
			if (!safePet.getString().isEmpty()) {
				UiRenderer.fillRoundedRect(g, 6, y - 1, getBaseWidth() - 12, 11, 2, UiTheme.hudBackgroundColor());
				g.text(font, Component.literal("Pet: ").withColor(UiTheme.TEXT_SECONDARY).append(safePet), 8, y, UiTheme.GOLD, false);
			}
			y += 14;
		}

		if (mining != null) {
			String pct = Math.round(mining.progress() * 100f) + "%";
			Component safeMining = ResourcePackTextHelper.sanitizeForHud(live.getActiveMiningComponent(), font);
			g.text(font, safeMining, 8, y, UiTheme.SUCCESS, false);
			g.text(font, pct, getBaseWidth() - 8 - font.width(pct), y, UiTheme.TEXT_PRIMARY, false);
			UiRenderer.drawProgressBar(g, 8, y + 11, getBaseWidth() - 16, 5, mining.progress(), 0xFF1A283B, UiTheme.secondaryAccent(), UiTheme.SUCCESS);
			y += 22;
		}

		if (server != null) {
			Component safeServer = ResourcePackTextHelper.sanitizeForHud(live.getActiveServerStatusComponent(), font);
			g.text(font, safeServer, 8, y, UiTheme.TEXT_PRIMARY, false);
			y += 14;
		}

		if (!others.isEmpty() && !live.getOtherStatusComponents().isEmpty()) {
			Component safeOther = ResourcePackTextHelper.sanitizeForHud(live.getOtherStatusComponents().get(0), font);
			g.text(font, safeOther, 8, y, UiTheme.TEXT_SECONDARY, false);
		}
	}
}
