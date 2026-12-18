package com.veylorsky.client.hud;

import com.veylorsky.client.core.LiveGameDataTracker;
import com.veylorsky.client.core.VeylorServerDetector;
import com.veylorsky.client.ui.ResourcePackTextHelper;
import com.veylorsky.client.ui.UiRenderer;
import com.veylorsky.client.ui.UiTheme;
import com.veylorsky.util.NumberFormatter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * Zeigt reale Spieler-Werte (Leben, Verteidigung, Mana, Hotbar-Aktivitäten, Ping und FPS)
 * mit voller Resource-Pack-Unterstützung ohne leere Kästchen.
 */
public final class PlayerStatsWidget implements HudWidget {
	private int dynamicHeight = 58;

	@Override
	public String getId() {
		return "player_stats";
	}

	@Override
	public String getDisplayName() {
		return "Spieler- & Hotbar-Stats";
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
		return VeylorServerDetector.getInstance().areServerFeaturesActive()
			&& Minecraft.getInstance().player != null;
	}

	@Override
	public void render(GuiGraphicsExtractor g, Font font, boolean previewMode) {
		LiveGameDataTracker tracker = LiveGameDataTracker.getInstance();
		Minecraft mc = Minecraft.getInstance();

		Double hp = tracker.getLiveHealth();
		Double maxHp = tracker.getLiveMaxHealth();
		Double def = tracker.getLiveDefense();
		Double mana = tracker.getLiveMana();
		Double maxMana = tracker.getLiveMaxMana();
		Component hotbarComp = ResourcePackTextHelper.sanitizeForHud(tracker.getHotbarExtraComponent(), font);
		String hotbarPlain = ResourcePackTextHelper.sanitizePlainText(tracker.getHotbarExtraStatus(), font);
		Double petXp = tracker.getLastPetXpGain();
		int ping = tracker.getPlayerPingMs();
		int fps = mc.getFps();

		boolean hasMana = mana != null && maxMana != null && maxMana > 0;
		boolean hasHotbarExtra = !hotbarPlain.isBlank();
		boolean hasPetXp = petXp != null && petXp > 0;
		dynamicHeight = 58 + (hasMana ? 12 : 0) + (hasHotbarExtra ? 12 : 0) + (hasPetXp ? 12 : 0);

		UiRenderer.drawGlassCard(g, 0, 0, getBaseWidth(), dynamicHeight, 6, UiTheme.hudBackgroundColor(), UiTheme.BORDER_SUBTLE);
		g.fill(0, 5, 2, dynamicHeight - 5, UiTheme.secondaryAccent());
		g.text(font, "Spieler-Stats", 8, 6, UiTheme.primaryAccent(), false);

		int y = 20;
		String hpText = (hp != null && maxHp != null)
			? NumberFormatter.formatExactCoins(hp) + " / " + NumberFormatter.formatExactCoins(maxHp)
			: (previewMode ? "Live HP" : "-");
		drawRow(g, font, "Leben", hpText, y, 0xFFF87171);
		y += 12;

		String defText = def != null ? NumberFormatter.formatExactCoins(def) : (previewMode ? "Live Def" : "-");
		drawRow(g, font, "Schutz", defText, y, 0xFF38BDF8);
		y += 12;

		if (hasMana) {
			String manaText = NumberFormatter.formatExactCoins(mana) + " / " + NumberFormatter.formatExactCoins(maxMana);
			drawRow(g, font, "Mana", manaText, y, UiTheme.primaryAccent());
			y += 12;
		}

		if (hasPetXp) {
			drawRow(g, font, "Pet XP", "+" + NumberFormatter.formatExactCoins(petXp), y, UiTheme.GOLD);
			y += 12;
		}

		if (hasHotbarExtra) {
			g.text(font, "Hotbar:", 8, y, UiTheme.TEXT_SECONDARY, false);
			int cw = font.width(hotbarComp);
			int maxW = getBaseWidth() - 52;
			if (cw <= maxW && !hotbarComp.getString().isBlank()) {
				g.text(font, hotbarComp, getBaseWidth() - 8 - cw, y, UiTheme.SUCCESS, false);
			} else {
				String cut = font.plainSubstrByWidth(hotbarPlain, maxW);
				g.text(font, cut, getBaseWidth() - 8 - font.width(cut), y, UiTheme.SUCCESS, false);
			}
			y += 12;
		}

		String netText = (ping >= 0 ? ping + " ms" : "- ms") + " • " + fps + " FPS";
		drawRow(g, font, "Netz", netText, y, UiTheme.TEXT_SECONDARY);
	}

	private void drawRow(GuiGraphicsExtractor g, Font font, String label, String value, int y, int color) {
		g.text(font, label + ":", 8, y, UiTheme.TEXT_SECONDARY, false);
		int vw = font.width(value);
		g.text(font, value, getBaseWidth() - 8 - vw, y, color, false);
	}
}
