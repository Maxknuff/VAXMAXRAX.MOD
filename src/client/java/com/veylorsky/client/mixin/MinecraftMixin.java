package com.veylorsky.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.veylorsky.miner.MiningInput;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Erlaubt sicheren Hintergrundbetrieb (Alt+Tab) und freigegebenen Mauszeiger
 * während der aktive GrubenMiner läuft — ohne gespeicherte Spieloptionen zu verändern.
 * Übernommen aus GrubenMiner 1.3.1 (für Minecraft 26.3).
 */
@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
	@ModifyExpressionValue(
		method = "pauseIfInactive()V",
		at = @At(value = "FIELD", target = "Lnet/minecraft/client/Options;pauseOnLostFocus:Z")
	)
	private boolean veylorsky$minerFocusPause(boolean original) {
		return MiningInput.CLIENT.pauseOnFocusLoss(original);
	}

	@ModifyExpressionValue(
		method = "handleKeybinds()V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/MouseHandler;isMouseGrabbed()Z")
	)
	private boolean veylorsky$minerHeldAttack(boolean original) {
		return MiningInput.CLIENT.allowAttack(original);
	}
}
