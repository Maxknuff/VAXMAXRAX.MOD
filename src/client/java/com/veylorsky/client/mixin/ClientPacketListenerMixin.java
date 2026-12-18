package com.veylorsky.client.mixin;

import com.veylorsky.client.core.LiveGameDataTracker;
import com.veylorsky.client.qol.HomePetAutoEquipManager;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundResetScorePacket;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.network.protocol.game.ClientboundSetDisplayObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket;
import net.minecraft.network.protocol.game.ClientboundSetScorePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Überwacht eingehende Scoreboard- und Team-Pakete direkt nach der Verarbeitung durch Minecraft,
 * damit Änderungen während des Spiels sofort erkannt und diagnostiziert werden können.
 */
@Mixin(ClientPacketListener.class)
public class ClientPacketListenerMixin {
	@Inject(method = "handleAddObjective", at = @At("RETURN"))
	private void veylorsky$onAddObjective(ClientboundSetObjectivePacket packet, CallbackInfo ci) {
		LiveGameDataTracker.getInstance().onScoreboardPacketUpdated("Objective:" + packet.getObjectiveName());
	}

	@Inject(method = "handleSetDisplayObjective", at = @At("RETURN"))
	private void veylorsky$onSetDisplayObjective(ClientboundSetDisplayObjectivePacket packet, CallbackInfo ci) {
		LiveGameDataTracker.getInstance().onScoreboardPacketUpdated("Display:" + packet.getSlot().getSerializedName() + "=" + packet.getObjectiveName());
	}

	@Inject(method = "handleSetScore", at = @At("RETURN"))
	private void veylorsky$onSetScore(ClientboundSetScorePacket packet, CallbackInfo ci) {
		LiveGameDataTracker.getInstance().onScoreboardPacketUpdated("SetScore:" + packet.objectiveName());
	}

	@Inject(method = "handleResetScore", at = @At("RETURN"))
	private void veylorsky$onResetScore(ClientboundResetScorePacket packet, CallbackInfo ci) {
		LiveGameDataTracker.getInstance().onScoreboardPacketUpdated("ResetScore:" + packet.objectiveName());
	}

	@Inject(method = "handleSetPlayerTeamPacket", at = @At("RETURN"))
	private void veylorsky$onSetTeam(ClientboundSetPlayerTeamPacket packet, CallbackInfo ci) {
		LiveGameDataTracker.getInstance().onScoreboardPacketUpdated("Team:" + packet.getName());
	}

	@Inject(method = "handleMovePlayer", at = @At("RETURN"))
	private void veylorsky$onMovePlayer(ClientboundPlayerPositionPacket packet, CallbackInfo ci) {
		HomePetAutoEquipManager.getInstance().onTeleportPacketReceived();
	}

	@Inject(method = "handleRespawn", at = @At("RETURN"))
	private void veylorsky$onRespawn(ClientboundRespawnPacket packet, CallbackInfo ci) {
		HomePetAutoEquipManager.getInstance().onTeleportPacketReceived();
	}
}
