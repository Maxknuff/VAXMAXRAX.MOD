package com.veylorsky.client.mixin;

import com.veylorsky.client.qol.MouseLockManager;
import com.veylorsky.miner.MiningInput;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Kombiniert zwei getrennte, konfliktfreie Maus-Schutzfunktionen:
 * 1. VeylorSky Mouse Lock: blockiert ungewollte Kameradrehungen im Spiel (turnPlayer).
 * 2. GrubenMiner 1.3.1 (detached cursor): hält den Mauszeiger beim laufenden Abbau auf Wunsch frei
 *    und ignoriert Mausklicks/Scrollen außerhalb von Menüs.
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

	@Inject(method = "grabMouse()V", at = @At("HEAD"), cancellable = true)
	private void veylorsky$keepCursorFreeWhileMining(CallbackInfo ci) {
		if (MiningInput.CLIENT.detached()) {
			ci.cancel();
		}
	}

	@Inject(
		method = {"onButton(JLnet/minecraft/client/input/MouseButtonInfo;I)V", "onScroll(JDD)V"},
		at = @At("HEAD"),
		cancellable = true
	)
	private void veylorsky$ignoreDetachedMiningMouse(CallbackInfo ci) {
		if (!MiningInput.CLIENT.detached()) {
			return;
		}
		var gui = Minecraft.getInstance().gui;
		if (gui != null && gui.screen() == null && gui.overlay() == null) {
			ci.cancel();
		}
	}
}
