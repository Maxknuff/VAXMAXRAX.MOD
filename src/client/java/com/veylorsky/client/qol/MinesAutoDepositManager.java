package com.veylorsky.client.qol;

import com.veylorsky.client.core.VeylorServerDetector;
import com.veylorsky.config.ConfigManager;
import com.veylorsky.config.ModConfig;
import com.veylorsky.qol.MinesDepositRules;
import com.veylorsky.util.GermanNumberParser;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Automatisches Verschieben von {@code Cobblestone}, {@code Deepslate} und {@code Tuff}
 * in das serverseitige Veylor-Trash-/Mülleimer-Menü (statt in die Mines-Truhe).
 *
 * Sicherheitsregeln:
 * - Prüft streng auf ein echtes Trash-/Mülleimer-Container-Menü anhand des Fenstertitels
 *   ({@link MinesDepositRules#isTrashMenuTitle(String)}). Mines-Truhen, Lager, Shops, Basare,
 *   Auktionen, Endertruhen und Rucksäcke werden niemals angefasst.
 * - Verschiebt ausschließlich reine {@link Items#COBBLESTONE}, {@link Items#DEEPSLATE} und {@link Items#TUFF}
 *   (ohne Custom-Namen und nicht per Item-Schutz gesperrt).
 * - Lässt niemals Items auf den Boden fallen und löscht nichts clientseitig.
 * - Prüft freie Trash-Slot-Kapazität (leere Slots bzw. teilgefüllte Stapel ohne UI-Steuerbuttons)
 *   und verhindert doppelte Klicks auf unveränderte Slots.
 */
public final class MinesAutoDepositManager {
	private static final MinesAutoDepositManager INSTANCE = new MinesAutoDepositManager();

	private int activeContainerId = -1;
	private boolean sessionFinished = false;
	private int tickDelay = 0;
	private int movedStacksThisSession = 0;
	private int movedItemsThisSession = 0;

	private int lastAttemptedSlotIndex = -1;
	private int lastAttemptedStackCount = -1;
	private int sameSlotWaitTicks = 0;
	private final Set<Integer> blockedOrSyncedSlots = new HashSet<>();

	public static MinesAutoDepositManager getInstance() {
		return INSTANCE;
	}

	public void onCommandSent(String command) {
		// /mines selbst löst keine Einlagerung in Truhen mehr aus; Trash wird streng über die geöffnete Trash-GUI erkannt.
	}

	public void onScreenOpened(AbstractContainerScreen<?> screen) {
		if (screen == null || screen.getMenu() == null) {
			return;
		}
		this.activeContainerId = screen.getMenu().containerId;
		this.sessionFinished = false;
		this.tickDelay = 4; // Kurz warten, bis Container-Inhalt vom Server vollständig synchronisiert ist
		this.movedStacksThisSession = 0;
		this.movedItemsThisSession = 0;
		this.lastAttemptedSlotIndex = -1;
		this.lastAttemptedStackCount = -1;
		this.sameSlotWaitTicks = 0;
		this.blockedOrSyncedSlots.clear();
	}

	public void onScreenClosed() {
		this.activeContainerId = -1;
		this.sessionFinished = false;
		this.tickDelay = 0;
		this.lastAttemptedSlotIndex = -1;
		this.lastAttemptedStackCount = -1;
		this.sameSlotWaitTicks = 0;
		this.blockedOrSyncedSlots.clear();
	}

	public void onContainerTick(Minecraft mc, AbstractContainerScreen<?> screen) {
		ModConfig cfg = ConfigManager.getInstance().getConfig();
		if (!cfg.modEnabled || !cfg.minesAutoTrashEnabled) {
			return;
		}
		if (!VeylorServerDetector.getInstance().areServerFeaturesActive()) {
			return;
		}
		if (mc.player == null || mc.gameMode == null || sessionFinished) {
			return;
		}
		AbstractContainerMenu menu = screen.getMenu();
		if (menu == null || menu.containerId != activeContainerId) {
			return;
		}
		if (!(menu instanceof ChestMenu chestMenu)) {
			sessionFinished = true;
			return;
		}

		String title = GermanNumberParser.normalizeStyledUnicode(screen.getTitle().getString()).toLowerCase(Locale.ROOT);
		if (!isValidTrashMenu(title, chestMenu)) {
			sessionFinished = true;
			return;
		}

		if (tickDelay > 0) {
			tickDelay--;
			return;
		}

		int containerSlotCount = chestMenu.getRowCount() * 9;
		Slot nextSource = findNextTrashableSlot(chestMenu, containerSlotCount);
		if (nextSource == null) {
			finishSession(mc);
			return;
		}

		ItemStack stack = nextSource.getItem();
		int countBefore = stack.getCount();

		// Doppelklicks vermeiden, falls der vorherige Shift-Klick noch nicht vom Server bestätigt wurde
		if (nextSource.index == lastAttemptedSlotIndex && countBefore == lastAttemptedStackCount) {
			sameSlotWaitTicks++;
			if (sameSlotWaitTicks < 4) {
				return;
			}
			// Server akzeptiert diesen Slot/Trash gerade nicht -> Slot überspringen statt endlos zu klicken
			blockedOrSyncedSlots.add(nextSource.index);
			lastAttemptedSlotIndex = -1;
			lastAttemptedStackCount = -1;
			sameSlotWaitTicks = 0;
			return;
		}

		lastAttemptedSlotIndex = nextSource.index;
		lastAttemptedStackCount = countBefore;
		sameSlotWaitTicks = 0;

		mc.gameMode.handleContainerInput(chestMenu.containerId, nextSource.index, 0, ContainerInput.QUICK_MOVE, mc.player);
		movedStacksThisSession++;
		movedItemsThisSession += countBefore;
		tickDelay = 2; // 2 Ticks Abstand zwischen Stacks für saubere Server-Synchronisierung
	}

	private void finishSession(Minecraft mc) {
		sessionFinished = true;
		if (movedStacksThisSession > 0 && mc.player != null) {
			mc.player.sendOverlayMessage(Component.literal("§b[VeylorSky] §aMines-Trash: §f"
				+ movedItemsThisSession + " Blöcke (" + movedStacksThisSession + " Stacks) in Trash verschoben")
				.withStyle(ChatFormatting.GREEN));
		}
	}

	private Slot findNextTrashableSlot(ChestMenu menu, int containerSlotCount) {
		List<Slot> slots = menu.slots;
		for (int i = containerSlotCount; i < slots.size(); i++) {
			Slot invSlot = slots.get(i);
			if (blockedOrSyncedSlots.contains(invSlot.index)) {
				continue;
			}
			if (!(invSlot.container instanceof Inventory) || !invSlot.hasItem()) {
				continue;
			}
			ItemStack invStack = invSlot.getItem();
			if (!isAllowedMinesTrashBlock(invStack) || ItemLockManager.isLocked(invStack)) {
				continue;
			}
			if (hasTrashCapacityFor(slots, containerSlotCount, invStack)) {
				return invSlot;
			}
		}
		return null;
	}

	public static boolean hasTrashCapacityFor(List<Slot> slots, int containerSlotCount, ItemStack candidate) {
		if (candidate == null || candidate.isEmpty()) {
			return false;
		}
		int maxSlots = Math.min(containerSlotCount, slots.size());
		for (int i = 0; i < maxSlots; i++) {
			Slot containerSlot = slots.get(i);
			if (containerSlot.container instanceof Inventory) {
				continue;
			}
			ItemStack existing = containerSlot.getItem();
			if (existing.isEmpty()) {
				return true;
			}
			if (isProtectedUiControlStack(existing)) {
				continue;
			}
			if (ItemStack.isSameItemSameComponents(existing, candidate)
				&& existing.getCount() < Math.min(existing.getMaxStackSize(), containerSlot.getMaxStackSize(candidate))) {
				return true;
			}
		}
		return false;
	}

	private static boolean isProtectedUiControlStack(ItemStack stack) {
		Component customName = stack.get(DataComponents.CUSTOM_NAME);
		if (customName == null) {
			return false;
		}
		String lower = GermanNumberParser.normalizeStyledUnicode(customName.getString()).toLowerCase(Locale.ROOT);
		return MinesDepositRules.isTrashUiControlLabel(lower);
	}

	/**
	 * Erlaubt ausschließlich regulären Cobblestone, Deepslate und Tuff (keine Custom-Menüitems).
	 */
	public static boolean isAllowedMinesTrashBlock(ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return false;
		}
		Item item = stack.getItem();
		if (item != Items.COBBLESTONE && item != Items.DEEPSLATE && item != Items.TUFF) {
			return false;
		}
		return stack.get(DataComponents.CUSTOM_NAME) == null;
	}

	/**
	 * Strenge Erkennung der serverseitigen Trash-/Mülleimer-Oberfläche anhand des Fenstertitels und Inhalts.
	 */
	public static boolean isValidTrashMenu(String normalizedLowerTitle, ChestMenu menu) {
		if (!MinesDepositRules.isTrashMenuTitle(normalizedLowerTitle)) {
			return false;
		}
		int containerSlotCount = Math.min(menu.getRowCount() * 9, menu.slots.size());
		for (int i = 0; i < containerSlotCount; i++) {
			ItemStack s = menu.slots.get(i).getItem();
			if (s.isEmpty() || isAllowedMinesTrashBlock(s)) {
				return true;
			}
		}
		return false;
	}
}
