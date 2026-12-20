package com.veylorsky.client.hud;

import com.veylorsky.VeylorSkyMod;
import com.veylorsky.client.core.VeylorServerDetector;
import com.veylorsky.client.ui.HudEditorScreen;
import com.veylorsky.config.ConfigManager;
import com.veylorsky.config.HudWidgetConfig;
import com.veylorsky.config.ModConfig;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.List;

/**
 * Verwaltet alle modularen HUD-Widgets und rendert sie über die Fabric-26.3-HUD-API.
 */
public final class HudManager {
	private static final HudManager INSTANCE = new HudManager();

	private final List<HudWidget> widgets = List.of(
		new SkyBlockStatusWidget(),
		new PlayerStatsWidget(),
		new SkillsXpWidget(),
		new MiningProgressWidget(),
		new TopStatusWidget(),
		new DungeonBossWidget(),
		new EconomyProfitWidget(),
		new SlayerQuestWidget(),
		new MinerMacroHudWidget()
	);

	public static HudManager getInstance() {
		return INSTANCE;
	}

	public List<HudWidget> getWidgets() {
		return widgets;
	}

	public void register() {
		HudElementRegistry.attachElementAfter(
			VanillaHudElements.SCOREBOARD,
			VeylorSkyMod.id("hud_overlay"),
			(graphics, deltaTracker) -> renderAll(graphics)
		);
	}

	private void renderAll(GuiGraphicsExtractor graphics) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null || mc.gui.hud.isHidden()) {
			return;
		}
		if (mc.gui.screen() instanceof HudEditorScreen) {
			return;
		}

		ModConfig cfg = ConfigManager.getInstance().getConfig();
		if (!cfg.modEnabled || !cfg.hudMasterEnabled) {
			return;
		}
		if (cfg.hideHudInF3 && mc.getDebugOverlay().showDebugScreen()) {
			return;
		}
		if (!VeylorServerDetector.getInstance().areServerFeaturesActive()) {
			return;
		}

		int screenW = graphics.guiWidth();
		int screenH = graphics.guiHeight();

		for (HudWidget widget : widgets) {
			HudWidgetConfig wc = cfg.getWidget(widget.getId());
			if (!wc.enabled || !widget.hasLiveData()) {
				continue;
			}
			int x = (int) Math.round(wc.xPercent * screenW);
			int y = (int) Math.round(wc.yPercent * screenH);
			float scale = (float) wc.scale;

			graphics.pose().pushMatrix();
			graphics.pose().translate(x, y);
			graphics.pose().scale(scale, scale);
			widget.render(graphics, mc.font, false);
			graphics.pose().popMatrix();
		}
	}
}
