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

import java.util.List;
import java.util.Locale;

/**
 * Automatisches Einlagern von {@code Cobblestone}, {@code Deepslate} und {@code Tuff}
 * beim Öffnen des Veylor-Mines-Einlagerungsmenüs / der Mines-Truhe.
 *
 * Sicherheitsregeln:
 * - Prüft streng auf ein echtes Truhen-Menü ({@link ChestMenu}) mit eindeutigem Mines-Einlagerungs-Titel
 *   (oder explizit nach {@code /mines} geöffneter Mines-Speichertruhe).
 * - Verschiebt niemals in fremde Kisten, Shops, Endertruhen, Backpacks oder Auktionsmenüs.
 * - Verschiebt ausschließlich reine {@link Items#COBBLESTONE}, {@link Items#DEEPSLATE} und {@link Items#TUFF}
 *   (ohne Custom-Namen und nicht per Item-Schutz gesperrt).
 * - Prüft vorab freie Kapazität in der Truhe (leere Slots oder vorhandene passende Stapel < MaxStackSize).
 * - Nutzt reguläre Minecraft-{@link ContainerInput#QUICK_MOVE}-Pakete gedrosselt, um Itemverlust oder Duplizierung auszuschließen.
 */
public final class MinesAutoDepositManager {
	private static final MinesAutoDepositManager INSTANCE = new MinesAutoDepositManager();
	private static final long MINES_COMMAND_WINDOW_MS = 90_000L;

	private long lastMinesCommandMs = 0L;
	private int activeContainerId = -1;
	private boolean sessionFinished = false;
	private int tickDelay = 0;
	private int movedStacksThisSession = 0;
	private int movedItemsThisSession = 0;

	public static MinesAutoDepositManager getInstance() {
		return INSTANCE;
	}

	public void onCommandSent(String command) {
		if (command == null || command.isBlank()) {
			return;
		}
		String clean = command.trim().toLowerCase(Locale.ROOT);
		if (clean.equals("mines") || clean.startsWith("mines ") || clean.equals("mine") || clean.startsWith("mine ")) {
			this.lastMinesCommandMs = System.currentTimeMillis();
		}
	}

	public void onScreenOpened(AbstractContainerScreen<?> screen) {
		if (screen == null || screen.getMenu() == null) {
			return;
		}
		this.activeContainerId = screen.getMenu().containerId;
		this.sessionFinished = false;
		this.tickDelay = 3; // Kurz warten, bis Container-Inhalt vom Server vollständig synchronisiert ist
		this.movedStacksThisSession = 0;
		this.movedItemsThisSession = 0;
	}

	public void onScreenClosed() {
		this.activeContainerId = -1;
		this.sessionFinished = false;
		this.tickDelay = 0;
	}

	public void onContainerTick(Minecraft mc, AbstractContainerScreen<?> screen) {
		ModConfig cfg = ConfigManager.getInstance().getConfig();
		if (!cfg.modEnabled || !cfg.minesAutoDepositEnabled) {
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
		boolean recentMinesCmd = (System.currentTimeMillis() - lastMinesCommandMs) <= MINES_COMMAND_WINDOW_MS;
		if (!isValidMinesDepositChest(title, recentMinesCmd, chestMenu)) {
			sessionFinished = true;
			return;
		}

		if (tickDelay > 0) {
			tickDelay--;
			return;
		}

		// Nächsten passenden Inventar-Slot suchen, der noch Platz in der Truhe hat
		int containerSlotCount = chestMenu.getRowCount() * 9;
		Slot nextSource = findNextDepositableSlot(chestMenu, containerSlotCount);
		if (nextSource == null) {
			finishSession(mc);
			return;
		}

		ItemStack stack = nextSource.getItem();
		int countBefore = stack.getCount();
		mc.gameMode.handleContainerInput(chestMenu.containerId, nextSource.index, 0, ContainerInput.QUICK_MOVE, mc.player);
		movedStacksThisSession++;
		movedItemsThisSession += countBefore;
		tickDelay = 2; // 2 Ticks Pause pro Stack für saubere Server-Synchronisierung
	}

	private void finishSession(Minecraft mc) {
		sessionFinished = true;
		if (movedStacksThisSession > 0 && mc.player != null) {
			mc.player.sendOverlayMessage(Component.literal("§b[VeylorSky] §aMines-Einlagerung: §f"
				+ movedItemsThisSession + " Blöcke (" + movedStacksThisSession + " Stacks) eingelagert")
				.withStyle(ChatFormatting.GREEN));
		}
	}

	private static Slot findNextDepositableSlot(ChestMenu menu, int containerSlotCount) {
		List<Slot> slots = menu.slots;
		for (int i = containerSlotCount; i < slots.size(); i++) {
			Slot invSlot = slots.get(i);
			if (!(invSlot.container instanceof Inventory) || !invSlot.hasItem()) {
				continue;
			}
			ItemStack invStack = invSlot.getItem();
			if (!isAllowedMinesDepositBlock(invStack) || ItemLockManager.isLocked(invStack)) {
				continue;
			}
			if (hasChestCapacityFor(slots, containerSlotCount, invStack)) {
				return invSlot;
			}
		}
		return null;
	}

	public static boolean hasChestCapacityFor(List<Slot> slots, int containerSlotCount, ItemStack candidate) {
		if (candidate == null || candidate.isEmpty()) {
			return false;
		}
		int maxSlots = Math.min(containerSlotCount, slots.size());
		for (int i = 0; i < maxSlots; i++) {
			Slot chestSlot = slots.get(i);
			if (chestSlot.container instanceof Inventory) {
				continue;
			}
			ItemStack existing = chestSlot.getItem();
			if (existing.isEmpty()) {
				return true;
			}
			if (ItemStack.isSameItemSameComponents(existing, candidate)
				&& existing.getCount() < Math.min(existing.getMaxStackSize(), chestSlot.getMaxStackSize(candidate))) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Erlaubt ausschließlich regulären Cobblestone, Deepslate und Tuff (keine Custom-Menüitems).
	 */
	public static boolean isAllowedMinesDepositBlock(ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return false;
		}
		Item item = stack.getItem();
		if (item != Items.COBBLESTONE && item != Items.DEEPSLATE && item != Items.TUFF) {
			return false;
		}
		// Keine umbenannten Spezialitems oder UI-Platzhalter verschieben
		return stack.get(DataComponents.CUSTOM_NAME) == null;
	}

	/**
	 * Strenge Erkennung der Mines-Einlagerungstruhe anhand des Fenstertitels und Inhalts.
	 */
	public static boolean isValidMinesDepositChest(String normalizedLowerTitle, boolean recentMinesCommand, ChestMenu menu) {
		if (!isMinesDepositTitle(normalizedLowerTitle, recentMinesCommand)) {
			return false;
		}
		// Prüfe, ob die Truhe wirklich Speicher-Slots hat (leere Slots oder Cobble/Deepslate/Tuff),
		// und nicht komplett mit UI-Menü-Items (Glasscheiben etc.) gefüllt ist
		int containerSlotCount = Math.min(menu.getRowCount() * 9, menu.slots.size());
		for (int i = 0; i < containerSlotCount; i++) {
			ItemStack s = menu.slots.get(i).getItem();
			if (s.isEmpty() || isAllowedMinesDepositBlock(s)) {
				return true;
			}
		}
		return false;
	}

	public static boolean isMinesDepositTitle(String normalizedLowerTitle, boolean recentMinesCommand) {
		return MinesDepositRules.isMinesDepositTitle(normalizedLowerTitle, recentMinesCommand);
	}
}
