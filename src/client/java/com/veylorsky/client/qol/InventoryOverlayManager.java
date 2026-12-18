package com.veylorsky.client.qol;

import com.mojang.blaze3d.platform.InputConstants;
import com.veylorsky.client.core.VeylorServerDetector;
import com.veylorsky.client.economy.ContainerScreenScraper;
import com.veylorsky.client.economy.ItemVariantHelper;
import com.veylorsky.client.mixin.AbstractContainerScreenAccessor;
import com.veylorsky.client.ui.UiRenderer;
import com.veylorsky.client.ui.UiTheme;
import com.veylorsky.client.ui.VeylorConfigScreen;
import com.veylorsky.config.ConfigManager;
import com.veylorsky.config.ModConfig;
import com.veylorsky.economy.PriceCache;
import com.veylorsky.economy.PriceEntry;
import com.veylorsky.util.GermanNumberParser;
import com.veylorsky.util.NumberFormatter;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Erweitert Inventar- und Container-Bildschirme um:
 * - Live-Suchleiste mit Slot-Hervorhebung
 * - Varianten-genaue Container-/Inventar-Wertanzeige (basierend auf realem PriceCache)
 * - Schnellbefehl-Buttons (Basar, AH, Markt, Skills, Insel, Itemwert, Mod-Menü)
 * - Item-Schutz-Indikatoren und Tastenkürzel auf gehoverten Slots
 * - Automatisches Mines-Einlagern für Cobblestone, Deepslate und Tuff
 */
public final class InventoryOverlayManager {
	private record QuickAction(String label, String command, boolean isConfigAction) {
	}

	private static final List<QuickAction> QUICK_ACTIONS = List.of(
		new QuickAction("Basar", "bazaar", false),
		new QuickAction("Auktion", "ah", false),
		new QuickAction("Markt", "market", false),
		new QuickAction("Skills", "skills", false),
		new QuickAction("Insel", "is", false),
		new QuickAction("Itemwert", "itemwert", false),
		new QuickAction("Mod-Menü", "", true)
	);

	private final ContainerScreenScraper scraper = new ContainerScreenScraper();
	private final KeyMapping lockItemKey;
	private String lastSearchQuery = "";

	public InventoryOverlayManager(KeyMapping lockItemKey) {
		this.lockItemKey = lockItemKey;
	}

	public void register() {
		ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
			if (!(screen instanceof AbstractContainerScreen<?> containerScreen)) {
				return;
			}
			ModConfig cfg = ConfigManager.getInstance().getConfig();
			if (!cfg.modEnabled || !VeylorServerDetector.getInstance().areServerFeaturesActive()) {
				return;
			}

			MinesAutoDepositManager.getInstance().onScreenOpened(containerScreen);
			EditBox searchBox = createSearchBox(client.font, scaledWidth, scaledHeight);

			ScreenEvents.afterTick(screen).register(s -> {
				scraper.onContainerTick(containerScreen);
				MinesAutoDepositManager.getInstance().onContainerTick(client, containerScreen);
			});

			ScreenEvents.remove(screen).register(s -> MinesAutoDepositManager.getInstance().onScreenClosed());

			ScreenEvents.afterExtract(screen).register((s, graphics, mouseX, mouseY, delta) ->
				renderOverlay(client, containerScreen, graphics, searchBox, mouseX, mouseY, delta));

			ScreenMouseEvents.allowMouseClick(screen).register((s, mouseEvent) -> {
				if (cfg.inventorySearchBarEnabled && searchBox.mouseClicked(mouseEvent, false)) {
					searchBox.setFocused(true);
					return false;
				}
				if (searchBox.isFocused()) {
					searchBox.setFocused(false);
				}
				if (cfg.quickActionButtonsEnabled
					&& mouseEvent.button() == InputConstants.MOUSE_BUTTON_LEFT
					&& handleQuickActionClick(client, containerScreen, mouseEvent.x(), mouseEvent.y())) {
					return false;
				}
				return true;
			});

			ScreenKeyboardEvents.allowKeyPress(screen).register((s, keyEvent) -> {
				if (cfg.inventorySearchBarEnabled && searchBox.isFocused()) {
					if (keyEvent.key() == InputConstants.KEY_ESCAPE) {
						searchBox.setFocused(false);
						return false;
					}
					searchBox.keyPressed(keyEvent);
					return false;
				}
				if (cfg.itemLockEnabled && KeyMappingHelper.isActiveAndMatches(lockItemKey, keyEvent)) {
					AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) containerScreen;
					Slot hovered = acc.veylorsky$getHoveredSlot();
					if (hovered != null && hovered.hasItem()) {
						ItemLockManager.toggleLock(hovered.getItem());
						return false;
					}
				}
				return true;
			});

			ScreenKeyboardEvents.allowCharType(screen).register((s, charEvent) -> {
				if (cfg.inventorySearchBarEnabled && searchBox.isFocused()) {
					searchBox.charTyped(charEvent);
					return false;
				}
				return true;
			});
		});
	}

	private EditBox createSearchBox(Font font, int screenW, int screenH) {
		int boxW = 164;
		int boxH = 18;
		int x = (screenW - boxW) / 2;
		int y = screenH - 26;
		EditBox box = new EditBox(font, x, y, boxW, boxH, Component.literal("Suche"));
		box.setMaxLength(48);
		box.setBordered(false);
		box.setTextColor(UiTheme.TEXT_PRIMARY);
		box.setHint(Component.literal("Item-Suche...").withColor(UiTheme.TEXT_MUTED));
		box.setValue(lastSearchQuery);
		box.setResponder(val -> lastSearchQuery = val);
		return box;
	}

	private void renderOverlay(
		Minecraft mc,
		AbstractContainerScreen<?> screen,
		GuiGraphicsExtractor g,
		EditBox searchBox,
		int mouseX,
		int mouseY,
		float delta
	) {
		ModConfig cfg = ConfigManager.getInstance().getConfig();
		AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) screen;
		int leftPos = acc.veylorsky$getLeftPos();
		int topPos = acc.veylorsky$getTopPos();
		int imgW = acc.veylorsky$getImageWidth();

		String query = cfg.inventorySearchBarEnabled ? searchBox.getValue().trim().toLowerCase(Locale.ROOT) : "";
		boolean filtering = !query.isEmpty();

		double containerValue = 0.0;
		double playerInvValue = 0.0;
		int containerPricedCount = 0;
		PriceCache cache = PriceCache.getInstance();
		int maxAge = cfg.priceCacheMaxAgeHours;

		for (Slot slot : screen.getMenu().slots) {
			if (!slot.isActive()) {
				continue;
			}
			ItemStack stack = slot.getItem();
			int sx = leftPos + slot.x;
			int sy = topPos + slot.y;

			if (!stack.isEmpty()) {
				if (cfg.inventoryValueOverlayEnabled && cfg.priceTrackingEnabled) {
					String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
					String name = stack.getHoverName().getString();
					String variantSig = ItemVariantHelper.computeVariantSignature(stack);
					PriceEntry entry = cache.find(itemId, name, variantSig, maxAge);
					if (entry != null) {
						Double unit = entry.getPreferredUnitPrice();
						if (unit != null && unit > 0) {
							double val = unit * stack.getCount();
							if (slot.container instanceof Inventory) {
								playerInvValue += val;
							} else {
								containerValue += val;
								containerPricedCount += stack.getCount();
							}
						}
					}
				}

				if (filtering) {
					if (matchesSearch(stack, query)) {
						g.outline(sx - 1, sy - 1, 18, 18, UiTheme.primaryAccent());
					} else {
						g.fill(sx, sy, sx + 16, sy + 16, 0xA8050910);
					}
				}

				if (cfg.itemLockEnabled && ItemLockManager.isLocked(stack)) {
					g.fill(sx + 11, sy + 1, sx + 15, sy + 5, UiTheme.primaryAccent());
					g.fill(sx + 12, sy + 2, sx + 14, sy + 4, UiTheme.GOLD);
				}
			} else if (filtering) {
				g.fill(sx, sy, sx + 16, sy + 16, 0x60050910);
			}
		}

		if (cfg.inventorySearchBarEnabled) {
			int bx = searchBox.getX() - 6;
			int by = searchBox.getY() - 3;
			int bw = searchBox.getWidth() + 12;
			int bh = searchBox.getHeight() + 2;
			int border = searchBox.isFocused() ? UiTheme.primaryAccent() : UiTheme.BORDER_SUBTLE;
			UiRenderer.drawGlassCard(g, bx, by, bw, bh, 5, UiTheme.PANEL_BG_INPUT, border);
			searchBox.extractRenderState(g, mouseX, mouseY, delta);
		}

		if (cfg.inventoryValueOverlayEnabled && cfg.priceTrackingEnabled) {
			List<String> valueLines = new ArrayList<>();
			if (containerPricedCount > 0) {
				valueLines.add("Container-Wert: " + NumberFormatter.formatCoins(containerValue) + " Coins");
			}
			if (playerInvValue > 0) {
				valueLines.add("Inventar-Wert: " + NumberFormatter.formatCoins(playerInvValue) + " Coins");
			}
			if (!valueLines.isEmpty()) {
				int panelW = 165;
				int panelH = 12 + valueLines.size() * 12;
				int px = Math.min(screen.width - panelW - 6, leftPos + imgW + 8);
				int py = Math.max(8, topPos);
				if (px > leftPos + imgW + 2) {
					UiRenderer.drawGlassCard(g, px, py, panelW, panelH, 5, UiTheme.PANEL_BG_CARD, UiTheme.BORDER_SUBTLE);
					for (int i = 0; i < valueLines.size(); i++) {
						g.text(mc.font, valueLines.get(i), px + 8, py + 7 + i * 12, UiTheme.GOLD, false);
					}
				}
			}
		}

		if (cfg.quickActionButtonsEnabled && leftPos >= 74) {
			int px = Math.max(6, leftPos - 70);
			int py = Math.max(8, topPos);
			int btnW = 62;
			int btnH = 15;
			int gap = 3;
			for (int i = 0; i < QUICK_ACTIONS.size(); i++) {
				QuickAction action = QUICK_ACTIONS.get(i);
				int by = py + i * (btnH + gap);
				boolean hover = UiRenderer.isHovered(mouseX, mouseY, px, by, btnW, btnH);
				int bg = hover ? UiTheme.PANEL_BG_ELEVATED : UiTheme.PANEL_BG_CARD;
				int border = hover ? UiTheme.primaryAccent() : UiTheme.BORDER_SUBTLE;
				int txt = action.isConfigAction() ? UiTheme.primaryAccent() : UiTheme.TEXT_PRIMARY;
				UiRenderer.drawGlassCard(g, px, by, btnW, btnH, 4, bg, border);
				g.centeredText(mc.font, action.label(), px + btnW / 2, by + 4, txt);
			}
		}
	}

	private boolean handleQuickActionClick(Minecraft mc, AbstractContainerScreen<?> screen, double mouseX, double mouseY) {
		AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) screen;
		int leftPos = acc.veylorsky$getLeftPos();
		int topPos = acc.veylorsky$getTopPos();
		if (leftPos < 74) {
			return false;
		}
		int px = Math.max(6, leftPos - 70);
		int py = Math.max(8, topPos);
		int btnW = 62;
		int btnH = 15;
		int gap = 3;

		for (int i = 0; i < QUICK_ACTIONS.size(); i++) {
			QuickAction action = QUICK_ACTIONS.get(i);
			int by = py + i * (btnH + gap);
			if (UiRenderer.isHovered(mouseX, mouseY, px, by, btnW, btnH)) {
				if (action.isConfigAction()) {
					mc.gui.setScreen(new VeylorConfigScreen(screen));
				} else if (mc.player != null && mc.player.connection != null) {
					mc.player.connection.sendCommand(action.command());
				}
				return true;
			}
		}
		return false;
	}

	private static boolean matchesSearch(ItemStack stack, String query) {
		String name = GermanNumberParser.stripFormatting(stack.getHoverName().getString()).toLowerCase(Locale.ROOT);
		if (name.contains(query)) {
			return true;
		}
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore != null) {
			for (Component c : lore.lines()) {
				String clean = GermanNumberParser.stripFormatting(c.getString()).toLowerCase(Locale.ROOT);
				if (clean.contains(query)) {
					return true;
				}
			}
		}
		return false;
	}
}
