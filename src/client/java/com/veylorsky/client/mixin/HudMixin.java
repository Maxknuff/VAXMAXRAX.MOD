package com.veylorsky.client.mixin;

import com.veylorsky.client.core.LiveGameDataTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.Objective;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Erfasst ActionBar-/Hotbar-Overlay-Nachrichten sowie direkt das aktiv gerenderte
 * Sidebar-Scoreboard-Objective von Minecraft 26.3.
 */
@Mixin(Hud.class)
public class HudMixin {
	@Inject(method = "setOverlayMessage", at = @At("HEAD"))
	private void veylorsky$onSetOverlayMessage(Component message, boolean animateColor, CallbackInfo ci) {
		if (message == null) {
			return;
		}
		String raw = message.getString();
		if (raw.contains("[VeylorSky]")) {
			return;
		}
		LiveGameDataTracker.getInstance().onActionBarReceived(message);
	}

	@Inject(method = "displayScoreboardSidebar", at = @At("HEAD"))
	private void veylorsky$onDisplayScoreboardSidebar(GuiGraphicsExtractor graphics, Objective objective, CallbackInfo ci) {
		if (objective != null) {
			LiveGameDataTracker.getInstance().onSidebarObjectiveRendered(objective);
		}
	}
}
