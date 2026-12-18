package com.veylorsky.client.mixin;

import com.veylorsky.client.qol.MouseLockManager;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Verhindert ungewollte Kamerabewegungen, solange Mouse Lock im Spiel aktiv ist.
 * Sobald ein Menü geöffnet wird, greift die Sperre nicht ein, sodass der Mauszeiger frei bleibt.
 */
@Mixin(MouseHandler.class)
public class MouseHandlerMixin {
	@Shadow
	private double accumulatedDX;

	@Shadow
	private double accumulatedDY;

	@Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
	private void veylorsky$blockLookWhenMouseLocked(double elapsedTime, CallbackInfo ci) {
		if (MouseLockManager.getInstance().isMouseLookLocked()) {
			this.accumulatedDX = 0.0;
			this.accumulatedDY = 0.0;
			ci.cancel();
		}
	}
}
