package com.veylorsky.client.mixin;

import com.veylorsky.client.core.LiveGameDataTracker;
import net.minecraft.client.gui.Hud;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Erfasst alle ActionBar-/Hotbar-Overlay-Nachrichten (auch über {@code ClientboundSetActionBarTextPacket}),
 * da {@code ClientReceiveMessageEvents} nur System-Chat-Overlays abdeckt.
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
}
