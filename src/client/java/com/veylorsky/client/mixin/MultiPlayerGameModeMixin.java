package com.veylorsky.client.mixin;

import com.veylorsky.client.qol.ItemLockManager;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MultiPlayerGameMode.class)
public class MultiPlayerGameModeMixin {
	@Inject(method = "dropItem", at = @At("HEAD"), cancellable = true)
	private void veylorsky$preventLockedDrop(LocalPlayer player, boolean dropStack, CallbackInfo ci) {
		if (player == null) {
			return;
		}
		ItemStack held = player.getInventory().getSelectedItem();
		if (ItemLockManager.isLocked(held)) {
			ItemLockManager.notifyBlocked(held);
			ci.cancel();
		}
	}

	@Inject(method = "handleContainerInput", at = @At("HEAD"), cancellable = true)
	private void veylorsky$preventLockedContainerAction(
		int containerId,
		int slotNum,
		int buttonNum,
		ContainerInput input,
		Player player,
		CallbackInfo ci
	) {
		if (player == null || player.containerMenu == null || player.containerMenu.containerId != containerId) {
			return;
		}
		AbstractContainerMenu menu = player.containerMenu;

		// Klick außerhalb des Menüs zum Wegwerfen eines gehaltenen geschützten Items
		if (slotNum == AbstractContainerMenu.SLOT_CLICKED_OUTSIDE) {
			ItemStack carried = menu.getCarried();
			if (ItemLockManager.isLocked(carried)) {
				ItemLockManager.notifyBlocked(carried);
				ci.cancel();
			}
			return;
		}

		if (!menu.isValidSlotIndex(slotNum)) {
			return;
		}
		Slot slot = menu.getSlot(slotNum);
		ItemStack slotItem = slot.getItem();

		// Q / Ctrl+Q im Inventar oder Container blockieren
		if (input == ContainerInput.THROW && ItemLockManager.isLocked(slotItem)) {
			ItemLockManager.notifyBlocked(slotItem);
			ci.cancel();
			return;
		}

		// Shift-Klick (QUICK_MOVE) aus Spieler-Inventar in ein externes Container-Menü (Shop/AH/Kiste) blockieren
		boolean isExternalContainer = menu != player.inventoryMenu;
		if (isExternalContainer && input == ContainerInput.QUICK_MOVE
			&& slot.container instanceof Inventory && ItemLockManager.isLocked(slotItem)) {
			ItemLockManager.notifyBlocked(slotItem);
			ci.cancel();
			return;
		}

		// Hotbar-Swap (SWAP) mit geschütztem Item in fremdem Container blockieren
		if (isExternalContainer && input == ContainerInput.SWAP && buttonNum >= 0 && buttonNum < 9) {
			ItemStack hotbarStack = player.getInventory().getItem(buttonNum);
			if (ItemLockManager.isLocked(hotbarStack) && !(slot.container instanceof Inventory)) {
				ItemLockManager.notifyBlocked(hotbarStack);
				ci.cancel();
				return;
			}
		}

		// Platzieren eines getragenen geschützten Items in einem fremden Container-Slot blockieren
		if (isExternalContainer && (input == ContainerInput.PICKUP || input == ContainerInput.QUICK_CRAFT)
			&& !(slot.container instanceof Inventory) && ItemLockManager.isLocked(menu.getCarried())) {
			ItemLockManager.notifyBlocked(menu.getCarried());
			ci.cancel();
		}
	}
}
