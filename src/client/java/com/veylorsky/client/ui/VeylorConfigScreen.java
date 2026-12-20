package com.veylorsky.client.ui;

import com.mojang.blaze3d.platform.InputConstants;
import com.veylorsky.VeylorSkyMod;
import com.veylorsky.client.VeylorSkyClient;
import com.veylorsky.client.core.LiveGameDataTracker;
import com.veylorsky.client.core.VeylorServerDetector;
import com.veylorsky.client.hud.HudManager;
import com.veylorsky.client.hud.HudWidget;
import com.veylorsky.client.miner.MinerMacroController;
import com.veylorsky.config.ConfigManager;
import com.veylorsky.config.HudWidgetConfig;
import com.veylorsky.config.ModConfig;
import com.veylorsky.economy.FarmingSessionTracker;
import com.veylorsky.economy.PriceCache;
import com.veylorsky.economy.PriceEntry;
import com.veylorsky.economy.ProfitTracker;
import com.veylorsky.miner.MinerFieldOrientation;
import com.veylorsky.miner.MinerMacroState;
import com.veylorsky.parser.BossBarClassifier;
import com.veylorsky.parser.ScoreboardParser;
import com.veylorsky.skyblock.DungeonTracker;
import com.veylorsky.skyblock.IslandBlockValues;
import com.veylorsky.skyblock.IslandLevelCalculator;
import com.veylorsky.skyblock.PetTracker;
import com.veylorsky.skyblock.SessionManager;
import com.veylorsky.skyblock.SkillTracker;
import com.veylorsky.util.GermanNumberParser;
import com.veylorsky.util.NumberFormatter;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;

/**
 * Zentrale, moderne und vollständig interaktive Benutzeroberfläche für Veylor Skyblock Mod:
 * - Responsives Layout für alle Fenstergrößen und GUI-Skalierungen
 * - Interaktives Dashboard mit Live-Scoreboard, Statusbars, Hotbar-Infos & Schnellzugriffen
 * - Kategorisierte Einstellungen mit Live-Suche, funktionierenden Toggles, Slidern & Buttons
 * - Scroll-Steuerung (Mausrad + ziehbarer Scrollbalken) und Backup/Restore
 */
public final class VeylorConfigScreen extends Screen {
	private enum Category {
		DASHBOARD("Übersicht", "Live-Status, Scoreboard & Schnellzugriff"),
		GENERAL("Allgemein & Server", "Veylor-Erkennung, Maus-Sperre & Diagnose"),
		XP_SKILLS("XP & Skills", "Session-System, XP/Stunde & verfolgter Skill"),
		ISLAND_PETS("Insel, Pets & Slayer", "Island-Level, Blockwerte, Pets & /home-Pet"),
		ECONOMY("Wirtschaft & Basar", "Market-Verkaufspreise, 100k-Schwelle & Cache"),
		DUNGEONS("Dungeons & Bosse", "Run-Timer, Boss-HP & Run-Historie"),
		HUD("HUD & Design", "Widgets, Transparenz, Farben & HUD-Editor"),
		INVENTORY("Inventar & Trash", "Tooltips, Mines-Trash, Suche & Item-Schutz"),
		MINER_MACRO("Miner Macro", "45×45 Spirale, 3×3-Abbau & Ebenenwechsel"),
		CONTROLS("Controls / Tasten", "Eigene Tastenbelegungen & Konflikte"),
		CHAT("Chat & Shortcuts", "Chat-Filter, Duplikate & Schnellmenü"),
		BACKUP("Backup & Reset", "Sicherung, Import/Export & Zurücksetzen");

		final String title;
		final String subtitle;

		Category(String title, String subtitle) {
			this.title = title;
			this.subtitle = subtitle;
		}
	}

	private record LayoutMetrics(
		int winW, int winH, int wx, int wy,
		int sideX, int sideY, int sideW, int catBtnH, int catGap,
		int hudBtnY, int hudBtnH,
		int closeBtnX, int closeBtnY, int closeBtnSize,
		int searchX, int searchY, int searchW, int searchH,
		int bodyX, int bodyY, int bodyW, int listTop, int listH
	) {
	}

	private record ClickRegion(int x, int y, int w, int h, Runnable action) {
	}

	private interface SettingItem {
		String label();
		String description();
		Category category();
		int height();
		default boolean isSlider() { return false; }
		void render(GuiGraphicsExtractor g, int x, int y, int width, int mouseX, int mouseY, float animTick);
		boolean mouseClicked(double mx, double my, int x, int y, int width);
		default boolean mouseDragged(double mx, double my, int x, int y, int width) { return false; }
	}

	private final Screen parent;
	private Category activeCategory = Category.DASHBOARD;
	private EditBox searchBox;
	private final List<SettingItem> allSettings = new ArrayList<>();
	private final List<ClickRegion> dashboardClickRegions = new ArrayList<>();
	private final Map<String, Float> toggleAnimations = new HashMap<>();

	private double scrollOffset = 0.0;
	private double targetScroll = 0.0;
	private int contentHeight = 0;
	private SettingItem activeSlider = null;
	private KeyMapping listeningKeyMapping = null;
	private boolean draggingScrollbar = false;
	private String statusNotice = "";
	private long statusNoticeUntilMs = 0L;
	private long openTimeMs;

	public VeylorConfigScreen(Screen parent) {
		super(Component.literal(VeylorSkyMod.MOD_NAME));
		this.parent = parent;
	}

	private LayoutMetrics computeLayout() {
		int winW = Math.max(360, Math.min(700, width - 20));
		int winH = Math.max(210, Math.min(430, height - 16));
		int wx = (width - winW) / 2;
		int wy = (height - winH) / 2;

		int sideX = wx + 12;
		int sideY = wy + 52;
		int sideW = Math.min(152, Math.max(118, winW / 4));
		int hudBtnH = 20;
		int hudBtnY = wy + winH - hudBtnH - 10;

		int catCount = Category.values().length;
		int availSideH = Math.max(120, hudBtnY - sideY - 6);
		int catGap = availSideH >= catCount * 24 ? 3 : 2;
		int catBtnH = Math.max(12, Math.min(22, (availSideH - (catCount - 1) * catGap) / catCount));

		int closeBtnSize = 18;
		int closeBtnX = wx + winW - closeBtnSize - 12;
		int closeBtnY = wy + 12;

		int searchW = Math.min(176, Math.max(110, winW - 260));
		int searchH = 18;
		int searchX = closeBtnX - searchW - 8;
		int searchY = wy + 12;

		int bodyX = sideX + sideW + 14;
		int bodyY = wy + 52;
		int bodyW = (wx + winW - 12) - bodyX;
		int listTop = bodyY + 24;
		int listH = Math.max(60, (wy + winH - 12) - listTop);

		return new LayoutMetrics(
			winW, winH, wx, wy,
			sideX, sideY, sideW, catBtnH, catGap,
			hudBtnY, hudBtnH,
			closeBtnX, closeBtnY, closeBtnSize,
			searchX, searchY, searchW, searchH,
			bodyX, bodyY, bodyW, listTop, listH
		);
	}

	@Override
	protected void init() {
		this.openTimeMs = System.currentTimeMillis();
		String prevSearch = this.searchBox != null ? this.searchBox.getValue() : "";
		clearWidgets();

		LayoutMetrics m = computeLayout();
		this.searchBox = new EditBox(font, m.searchX() + 4, m.searchY() + 4, m.searchW() - 8, m.searchH() - 4, Component.literal("Suche"));
		this.searchBox.setMaxLength(40);
		this.searchBox.setBordered(false);
		this.searchBox.setTextColor(UiTheme.TEXT_PRIMARY);
		this.searchBox.setHint(Component.literal("Suchen...").withColor(UiTheme.TEXT_MUTED));
		this.searchBox.setValue(prevSearch);
		this.searchBox.setResponder(q -> {
			scrollOffset = 0;
			targetScroll = 0;
		});
		addWidget(this.searchBox);

		rebuildSettings();
	}

	@Override
	protected void repositionElements() {
		init();
	}

	private void rebuildSettings() {
		allSettings.clear();
		ModConfig cfg = ConfigManager.getInstance().getConfig();

		// --- ALLGEMEIN & SERVER ---
		allSettings.add(toggle(Category.GENERAL, "VeylorSky Mod aktiv", "Aktiviert oder deaktiviert sämtliche Mod-Funktionen global.",
			() -> cfg.modEnabled, v -> cfg.modEnabled = v));
		allSettings.add(toggle(Category.GENERAL, "Nur auf Veylor SkyBlock aktiv", "Serverabhängige Features nur aktivieren, wenn Veylor SkyBlock erkannt wurde.",
			() -> cfg.onlyOnVeylorSkyblock, v -> cfg.onlyOnVeylorSkyblock = v));
		allSettings.add(toggle(Category.GENERAL, "Auch in Veylor Survival / Lobby aktiv", "Erlaubt Basar-, AH- und Chat-Features auf dem gesamten Veylor.NET Netzwerk.",
			() -> cfg.allowAllVeylorSubmodes, v -> cfg.allowAllVeylorSubmodes = v));
		allSettings.add(toggle(Category.GENERAL, "Verbindungsstatus im Dashboard", "Zeigt den aktuellen Veylor-Erkennungsstatus oben im Menü.",
			() -> cfg.showServerStatusInGui, v -> cfg.showServerStatusInGui = v));
		allSettings.add(toggle(Category.GENERAL, "Maus-Sperre aktivierbar (Mouse Lock)", "Erlaubt das Sperren ungewollter Kameradrehung per Hotkey (ESC hebt immer auf).",
			() -> cfg.mouseLockFeatureEnabled, v -> cfg.mouseLockFeatureEnabled = v));
		allSettings.add(toggle(Category.GENERAL, "Scoreboard-Diagnose-Modus", "Protokolliert empfangene Scoreboard-Daten gedrosselt und zeigt Live-Details unten.",
			() -> cfg.scoreboardDebugEnabled, v -> cfg.scoreboardDebugEnabled = v));
		allSettings.add(action(Category.GENERAL, "Scoreboard-Diagnose ins Log", "Schreibt die aktuell empfangenen Scoreboard-Zeilen und Treffer sofort ins Log.",
			"Jetzt loggen", () -> {
				LiveGameDataTracker.getInstance().logDiagnosticSnapshotNow("Manuell im Menü");
				setNotice("Scoreboard-Diagnose ins Log geschrieben.");
			}));

		// --- HUD & DESIGN ---
		allSettings.add(action(Category.HUD, "Interaktiven HUD-Editor öffnen", "Positionen per Drag & Drop verschieben und per Mausrad skalieren.",
			"HUD-Editor", () -> minecraft.gui.setScreen(new HudEditorScreen(this))));
		allSettings.add(toggle(Category.HUD, "HUD-Overlay anzeigen", "Schaltet alle eigenen HUD-Widgets ein oder aus.",
			() -> cfg.hudMasterEnabled, v -> cfg.hudMasterEnabled = v));
		allSettings.add(toggle(Category.HUD, "HUD im F3-Debug-Menü ausblenden", "Verhindert Überlappungen mit dem Minecraft-Debug-Bildschirm.",
			() -> cfg.hideHudInF3, v -> cfg.hideHudInF3 = v));
		allSettings.add(slider(Category.HUD, "HUD-Hintergrund-Deckkraft", "Transparenz der abgerundeten HUD-Karten.",
			0.15, 1.0, 0.05, () -> cfg.hudBackgroundOpacity, v -> cfg.hudBackgroundOpacity = v,
			v -> Math.round(v * 100) + "%"));
		allSettings.add(cycle(Category.HUD, "Akzent-Farbschema", "Wechselt zwischen Cyan/Türkis, Ozeanblau und Eis-Türkis.",
			() -> cfg.accentTheme, v -> cfg.accentTheme = v,
			List.of("CYAN_TURQUOISE", "OCEAN_BLUE", "ICE_TEAL"),
			Map.of("CYAN_TURQUOISE", "Cyan & Türkis", "OCEAN_BLUE", "Ozeanblau", "ICE_TEAL", "Eis-Türkis")));
		allSettings.add(toggle(Category.HUD, "Flüssige UI-Animationen", "Sanfte Übergänge für Schalter und Menüs.",
			() -> cfg.animationsEnabled, v -> cfg.animationsEnabled = v));
		allSettings.add(toggle(Category.HUD, "Raster-Snap im HUD-Editor", "Richtet Widgets automatisch an einem feinen Raster aus.",
			() -> cfg.editorGridSnap, v -> cfg.editorGridSnap = v));

		for (HudWidget widget : HudManager.getInstance().getWidgets()) {
			HudWidgetConfig wc = cfg.getWidget(widget.getId());
			allSettings.add(toggle(Category.HUD, "Widget: " + widget.getDisplayName(),
				"Aktiviert dieses HUD-Modul (sobald reale Daten vorliegen).",
				() -> wc.enabled, v -> wc.enabled = v));
		}

		// --- WIRTSCHAFT & BASAR ---
		allSettings.add(toggle(Category.ECONOMY, "Preistracker & Itemwerte", "Speichert reale beobachtete Preise aus Basar, AH und /itemwert.",
			() -> cfg.priceTrackingEnabled, v -> cfg.priceTrackingEnabled = v));
		allSettings.add(toggle(Category.ECONOMY, "Basar / AH / Markt automatisch lesen", "Liest Preise passiv aus geöffneten Veylor-Handelsmenüs (mit Item-Varianten).",
			() -> cfg.autoScrapeMarketMenus, v -> cfg.autoScrapeMarketMenus = v));
		allSettings.add(toggle(Category.ECONOMY, "/itemwert im Chat erfassen", "Übernimmt /itemwert-Durchschnittspreise automatisch in den Cache.",
			() -> cfg.autoRecordItemwert, v -> cfg.autoRecordItemwert = v));
		allSettings.add(toggle(Category.ECONOMY, "Session-Gewinn & Verlust verfolgen", "Berechnet Netto-Gewinn und Coins/Stunde aus realen Transaktionen.",
			() -> cfg.profitTrackerEnabled, v -> cfg.profitTrackerEnabled = v));
		allSettings.add(toggle(Category.ECONOMY, "Aktive Farming-Rate (Veylor Market)", "Berechnet Coins/h ausschließlich aus realen Market-Verkaufspreisen bei aktivem Farming.",
			() -> cfg.farmingRateEnabled, v -> cfg.farmingRateEnabled = v));
		allSettings.add(slider(Category.ECONOMY, "Farming-Rate Aktivierungsschwelle", "Mindest-Verkaufswert gesammelter Items, bevor Coins/h angezeigt wird.",
			0, 500_000, 10_000, () -> cfg.farmingActivationThresholdCoins,
			v -> cfg.farmingActivationThresholdCoins = Math.round(v / 10_000.0) * 10_000.0,
			v -> v <= 0 ? "Sofort (0 Coins)" : NumberFormatter.formatCoins(Math.round(v / 10_000.0) * 10_000.0) + " Coins"));
		allSettings.add(slider(Category.ECONOMY, "Preis-Cache Gültigkeit (Stunden)", "Maximales Alter gespeicherter Preise für Tooltips und Bewertungen.",
			1, 168, 1, () -> cfg.priceCacheMaxAgeHours, v -> cfg.priceCacheMaxAgeHours = (int) Math.round(v),
			v -> Math.round(v) + " Std."));
		allSettings.add(action(Category.ECONOMY, "Session-Profit zurücksetzen", "Setzt Einnahmen, Ausgaben und den Timer dieser Sitzung zurück.",
			"Zurücksetzen", () -> {
				ProfitTracker.getInstance().resetSession();
				setNotice("Session-Profit zurückgesetzt.");
			}));
		allSettings.add(action(Category.ECONOMY, "Gespeicherten Preis-Cache leeren", "Löscht alle lokal gespeicherten Basar-/AH-/Itemwert-Einträge.",
			"Cache leeren", () -> {
				PriceCache.getInstance().clear();
				setNotice("Preis-Cache geleert.");
			}));

		// --- DUNGEONS & BOSSE ---
		allSettings.add(toggle(Category.DUNGEONS, "Dungeon- & Boss-Tracker aktiv", "Zeigt Timer, echte Boss-HP und Events während Runs.",
			() -> cfg.dungeonTrackerEnabled, v -> cfg.dungeonTrackerEnabled = v));
		allSettings.add(toggle(Category.DUNGEONS, "Dungeon-Timer automatisch starten", "Startet den Timer automatisch bei Chat-/Title-Erkennung.",
			() -> cfg.autoStartDungeonTimer, v -> cfg.autoStartDungeonTimer = v));
		allSettings.add(toggle(Category.DUNGEONS, "Obere Statusbars & BossBars klassifizieren", "Trennt Pets, Mining-Fortschritt, Server-Status und echte Bosse sauber.",
			() -> cfg.bossBarTrackingEnabled, v -> cfg.bossBarTrackingEnabled = v));
		allSettings.add(toggle(Category.DUNGEONS, "ActionBar-Analyse (HP / Schutz / XP)", "Liest Leben, Schutz, Mana und Skill-XP über der Hotbar (ohne Rohzeilen-Anzeige).",
			() -> cfg.hotbarTrackingEnabled, v -> cfg.hotbarTrackingEnabled = v));
		allSettings.add(toggle(Category.DUNGEONS, "Dungeon-Run-Historie speichern", "Sichert abgeschlossene Runs lokal in dungeon_history.json.",
			() -> cfg.recordDungeonHistory, v -> cfg.recordDungeonHistory = v));
		allSettings.add(action(Category.DUNGEONS, "Manueller Run-Timer", "Startet oder beendet den lokalen Dungeon-Timer manuell.",
			DungeonTracker.getInstance().isRunActive() ? "Run beenden" : "Run starten", () -> {
				if (DungeonTracker.getInstance().isRunActive()) {
					DungeonTracker.getInstance().endRun(true);
					setNotice("Dungeon-Run beendet.");
				} else {
					DungeonTracker.getInstance().startRun("Manueller Run");
					setNotice("Dungeon-Run gestartet.");
				}
				rebuildSettings();
			}));

		// --- XP & SKILLS ---
		allSettings.add(toggle(Category.XP_SKILLS, "Skill-Tracker aktiv", "Erfasst Skill-XP aus ActionBar und /skills-Menüs.",
			() -> cfg.skillTrackerEnabled, v -> cfg.skillTrackerEnabled = v));
		allSettings.add(toggle(Category.XP_SKILLS, "XP pro Stunde berechnen", "Berechnet XP/h dynamisch aus erhaltenen XP ÷ vergangene Sekunden × 3600.",
			() -> cfg.showXpPerHour, v -> cfg.showXpPerHour = v));
		HudWidgetConfig xpWidgetCfg = cfg.getWidget("skills_xp");
		allSettings.add(toggle(Category.XP_SKILLS, "Kompaktes XP-HUD anzeigen", "Blendet das kleine Skill- & XP/h-Overlay im Spiel ein oder aus.",
			() -> xpWidgetCfg.enabled, v -> xpWidgetCfg.enabled = v));

		// --- INSEL, PETS & SLAYER ---
		allSettings.add(toggle(Category.ISLAND_PETS, "Aktuelles Pet erkennen & anzeigen", "Erkennt dein eigenes Pet (Typ, Level, Seltenheit) aus Entities, /pets und Chat.",
			() -> cfg.petTrackerEnabled, v -> cfg.petTrackerEnabled = v));
		allSettings.add(action(Category.ISLAND_PETS, "Aktives Pet manuell aktualisieren", "Sucht sofort nach deinem eigenen Begleiter-Pet in der Nähe.",
			"Pet scannen", () -> {
				boolean found = LiveGameDataTracker.getInstance().refreshPetNow(minecraft);
				var p = PetTracker.getInstance().getActivePet();
				setNotice(found && p != null ? "Pet erkannt: " + p.formatDetailedDisplay() : "Kein eigenes Pet sicher gefunden.");
			}));
		allSettings.add(toggle(Category.ISLAND_PETS, "Enderdrache nach /home ausrüsten", "Sendet nach abgeschlossenem /home automatisch /pet equip Enderdrache (wenn nötig).",
			() -> cfg.autoEquipEnderdragonOnHome, v -> cfg.autoEquipEnderdragonOnHome = v));
		allSettings.add(slider(Category.ISLAND_PETS, "Insel Ziel-Level (0 = Nächstes)", "Legt das gewünschte Ziel-Level für den Island-Level-Rechner fest.",
			0, 500, 1, () -> cfg.islandTargetLevel, v -> cfg.islandTargetLevel = (int) Math.round(v),
			v -> Math.round(v) <= 0 ? "Auto (+1)" : "Lv. " + Math.round(v)));
		allSettings.add(action(Category.ISLAND_PETS, "Inselwert über /is level abrufen", "Sendet einmalig /is level (spamt niemals /is calc mit 5m Cooldown).",
			"/is level", () -> {
				if (minecraft.player != null && minecraft.player.connection != null) {
					minecraft.player.connection.sendCommand("is level");
					setNotice("/is level gesendet.");
				} else {
					setNotice("Nicht mit einem Server verbunden.");
				}
			}));
		allSettings.add(toggle(Category.ISLAND_PETS, "Slayer- & Auftrags-Tracker", "Erfasst Slayer-Aufträge erst nach 2 passenden Signalen.",
			() -> cfg.slayerTrackerEnabled, v -> cfg.slayerTrackerEnabled = v));

		// --- INVENTAR & TOOLTIPS ---
		allSettings.add(toggle(Category.INVENTORY, "Erweiterte Tooltips aktiv", "Fügt erfasste Marktpreise und Schutz-Status an Item-Tooltips an.",
			() -> cfg.enhancedTooltipsEnabled, v -> cfg.enhancedTooltipsEnabled = v));
		allSettings.add(toggle(Category.INVENTORY, "Basar-Preise in Tooltips", "Zeigt gespeicherte Basar Kauf-/Verkaufspreise.",
			() -> cfg.showBazaarPricesInTooltip, v -> cfg.showBazaarPricesInTooltip = v));
		allSettings.add(toggle(Category.INVENTORY, "Auktionshaus-Preise in Tooltips", "Zeigt den niedrigsten erfassten AH-Preis.",
			() -> cfg.showAhPricesInTooltip, v -> cfg.showAhPricesInTooltip = v));
		allSettings.add(toggle(Category.INVENTORY, "/itemwert in Tooltips", "Zeigt den erfassten /itemwert-Durchschnittspreis.",
			() -> cfg.showItemwertInTooltip, v -> cfg.showItemwertInTooltip = v));
		allSettings.add(toggle(Category.INVENTORY, "Stack-Gesamtwert in Tooltips", "Multipliziert den Einzelpreis automatisch mit der Stack-Größe.",
			() -> cfg.showStackTotalInTooltip, v -> cfg.showStackTotalInTooltip = v));
		allSettings.add(toggle(Category.INVENTORY, "Inventar-Suchleiste", "Fügt eine Live-Suche mit Slot-Hervorhebung in Container-GUIs hinzu.",
			() -> cfg.inventorySearchBarEnabled, v -> cfg.inventorySearchBarEnabled = v));
		allSettings.add(toggle(Category.INVENTORY, "Container- & Inventarwert-Anzeige", "Summiert die real erfassten Werte aller Items im offenen Menü.",
			() -> cfg.inventoryValueOverlayEnabled, v -> cfg.inventoryValueOverlayEnabled = v));
		allSettings.add(toggle(Category.INVENTORY, "Schnellbefehl-Buttons im Inventar", "Zeigt kompakte Veylor-Shortcuts links neben Menüs.",
			() -> cfg.quickActionButtonsEnabled, v -> cfg.quickActionButtonsEnabled = v));
		allSettings.add(toggle(Category.INVENTORY, "Item-Schutz (Slot Lock)", "Schützt markierte Items vor Q-Drop und Verkauf in fremden Menüs.",
			() -> cfg.itemLockEnabled, v -> cfg.itemLockEnabled = v));
		allSettings.add(toggle(Category.INVENTORY, "Mines-Trash Automatik (/mines)", "Verschiebt Cobblestone, Deepslate und Tuff automatisch in das erkannte Trash-/Mülleimer-Menü.",
			() -> cfg.minesAutoTrashEnabled, v -> {
				cfg.minesAutoTrashEnabled = v;
				cfg.minesAutoDepositEnabled = v;
			}));
		allSettings.add(action(Category.INVENTORY, "Geschützte Items zurücksetzen",
			"Aktuell geschützt: " + cfg.lockedItemFingerprints.size() + " Item-Profile.",
			"Alle entsperren", () -> {
				cfg.lockedItemFingerprints.clear();
				ConfigManager.getInstance().save();
				setNotice("Alle Item-Sperren entfernt.");
				rebuildSettings();
			}));

		// --- MINER MACRO (FESTE STARTPOSITION & 45×45 / 3×3 LINKS-SPIRALE) ---
		allSettings.add(toggle(Category.MINER_MACRO, "Miner-Makro aktiviert", "Schaltet das feste 45×45-Links-Spiral-Makro frei (kein automatisches Erraten der Position).",
			() -> cfg.minerMacroEnabled, v -> cfg.minerMacroEnabled = v));
		allSettings.add(action(Category.MINER_MACRO,
			"Veylor-Standard laden",
			"Start: (1537,5 / Fuß 85 / 1,5), Abbau: Y=84, Süd (+Z), Feld: X=1536–1580, Z=0–44, Y-3.",
			"Standard laden", () -> {
				MinerMacroController.getInstance().resetToVeylorDefaults(minecraft);
				rebuildSettings();
				setNotice("Veylor-Standard (1537,5 / 85 / 1,5 | Abbau Y=84) geladen.");
			}));
		allSettings.add(cycle(Category.MINER_MACRO, "Startblickrichtung", "90°-Linksdrehungen: Süden (+Z) → Osten (+X) → Norden (-Z) → Westen (-X).",
			() -> cfg.minerOrientation, v -> cfg.minerOrientation = v,
			List.of("SOUTH", "EAST", "NORTH", "WEST"),
			Map.of("SOUTH", "Süden (+Z)", "EAST", "Osten (+X)", "NORTH", "Norden (-Z)", "WEST", "Westen (-X)")));
		allSettings.add(slider(Category.MINER_MACRO, "Feldbreite (Blöcke)", "Standard für Veylor: 45 Blöcke (X: 1536–1580 = 15 Bereiche).",
			9, 99, 3, () -> cfg.minerFieldWidth, v -> cfg.minerFieldWidth = snapMultipleOfCell(v, cfg.minerCellSize),
			v -> Math.round(v) + " Blöcke"));
		allSettings.add(slider(Category.MINER_MACRO, "Feldlänge (Blöcke)", "Standard für Veylor: 45 Blöcke (Z: 0–44 = 15 Bereiche).",
			9, 99, 3, () -> cfg.minerFieldLength, v -> cfg.minerFieldLength = snapMultipleOfCell(v, cfg.minerCellSize),
			v -> Math.round(v) + " Blöcke"));
		allSettings.add(cycle(Category.MINER_MACRO, "Abbaugröße pro Schritt", "Standard für Veylor: 3×3 Blöcke (225 Bereiche pro Ebene bei 45×45).",
			() -> String.valueOf(cfg.minerCellSize), v -> {
				cfg.minerCellSize = Integer.parseInt(v);
				cfg.ensureDefaults();
				rebuildSettings();
			},
			List.of("1", "3", "5"),
			Map.of("1", "1×1", "3", "3×3", "5", "5×5")));
		allSettings.add(slider(Category.MINER_MACRO, "Ebenenabsenkung (Blöcke)", "Wechselt nach 225 Bereichen um genau diesen Wert tiefer (Standard: 3).",
			1, 9, 1, () -> cfg.minerLayerDropBlocks, v -> cfg.minerLayerDropBlocks = (int) Math.round(v),
			v -> "Y - " + Math.round(v)));
		allSettings.add(slider(Category.MINER_MACRO, "Wartezeit zwischen Schritten (Ticks)", "Kurze Pause nach jedem abgeschlossenen Bereich für Server-Sync.",
			0, 20, 1, () -> cfg.minerStepDelayTicks, v -> cfg.minerStepDelayTicks = (int) Math.round(v),
			v -> Math.round(v) + " Ticks"));
		allSettings.add(slider(Category.MINER_MACRO, "Stillstand-Timeout pro Bereich (Ticks)", "Pausiert automatisch, wenn kein Blockfortschritt stattfindet.",
			40, 400, 20, () -> cfg.minerMineTimeoutTicks, v -> cfg.minerMineTimeoutTicks = (int) Math.round(v),
			v -> Math.round(v / 20.0) + " Sek."));
		allSettings.add(toggle(Category.MINER_MACRO, "Automatischer Ebenenwechsel", "Wechselt nach Abschluss aller 225 Bereiche kontrolliert 3 Blöcke tiefer.",
			() -> cfg.minerAutoDescend, v -> cfg.minerAutoDescend = v));
		allSettings.add(slider(Category.MINER_MACRO, "Maximale Anzahl an Ebenen (0 = ∞)", "Stoppt nach dieser Anzahl vollständig abgebauter Ebenen.",
			0, 64, 1, () -> cfg.minerMaxLayers, v -> cfg.minerMaxLayers = (int) Math.round(v),
			v -> Math.round(v) <= 0 ? "Unbegrenzt" : Math.round(v) + " Ebenen"));
		allSettings.add(toggle(Category.MINER_MACRO, "Automatisch pausieren bei Problemen", "Pausiert bei Lag, Teleport, Feldverlassen, Tod, falscher Höhe oder Stillstand.",
			() -> cfg.minerAutoPauseOnProblem, v -> cfg.minerAutoPauseOnProblem = v));
		allSettings.add(action(Category.MINER_MACRO, "Fortschritt zurücksetzen", "Setzt Ebene, abgeschlossene Bereiche und gespeicherte Route zurück.",
			"Reset", () -> {
				MinerMacroController.getInstance().resetProgress(minecraft);
				setNotice("Miner-Fortschritt zurückgesetzt.");
			}));

		// --- CHAT & SHORTCUTS ---
		allSettings.add(toggle(Category.CHAT, "Wiederholte Chat-Nachrichten bündeln", "Hängt [x2], [x3] an identische Systemmeldungen an.",
			() -> cfg.chatCompactDuplicates, v -> cfg.chatCompactDuplicates = v));
		allSettings.add(toggle(Category.CHAT, "Zeitstempel im System-Chat", "Fügt [HH:mm] vor eingehende Servermeldungen ein.",
			() -> cfg.chatTimestamps, v -> cfg.chatTimestamps = v));
		allSettings.add(toggle(Category.CHAT, "Leere Chat-Zeilen ausblenden", "Entfernt leere Trennzeilen für einen kompakteren Chat.",
			() -> cfg.chatHideEmptyLines, v -> cfg.chatHideEmptyLines = v));
		allSettings.add(toggle(Category.CHAT, "Werbe-Spam im Chat filtern", "Filtert allgemeine Werbe-Tags auf Veylor (Handel bleibt sichtbar).",
			() -> cfg.chatHideSpamAds, v -> cfg.chatHideSpamAds = v));
		allSettings.add(toggle(Category.CHAT, "Schnellmenü aktivieren", "Ermöglicht das Öffnen der Befehls-Palette über die konfigurierte Taste.",
			() -> cfg.quickMenuEnabled, v -> cfg.quickMenuEnabled = v));

		// --- CONTROLS / TASTATURBELEGUNG ---
		allSettings.add(toggle(Category.CONTROLS, "Maus-Sperre aktivierbar (Mouse Lock)", "Erlaubt das Sperren ungewollter Kamerabewegungen (ESC hebt Sperre immer auf).",
			() -> cfg.mouseLockFeatureEnabled, v -> cfg.mouseLockFeatureEnabled = v));
		for (KeyMapping mapping : VeylorSkyClient.getModKeyMappings()) {
			allSettings.add(keybindSetting(Category.CONTROLS, mapping));
		}
		allSettings.add(action(Category.CONTROLS, "Alle Mod-Tasten auf Unbelegt zurücksetzen", "Entfernt alle Mod-Tastenbelegungen ohne feste Vorgaben.",
			"Alle löschen", () -> {
				for (KeyMapping km : VeylorSkyClient.getModKeyMappings()) {
					km.setKey(InputConstants.UNKNOWN);
				}
				KeyMapping.resetMapping();
				minecraft.options.save();
				listeningKeyMapping = null;
				setNotice("Alle Mod-Tasten zurückgesetzt.");
			}));

		// --- BACKUP & RESET ---
		allSettings.add(action(Category.BACKUP, "Konfigurations-Backup erstellen", "Speichert die aktuelle Konfiguration als JSON in config/veylorsky/backups/.",
			"Backup speichern", () -> {
				try {
					Path path = ConfigManager.getInstance().exportBackup(null);
					setNotice("Backup erstellt: " + path.getFileName());
				} catch (Exception e) {
					setNotice("Fehler beim Backup: " + e.getMessage());
				}
			}));
		allSettings.add(action(Category.BACKUP, "Neuestes Backup wiederherstellen", "Lädt die zuletzt gespeicherte Backup-Datei aus dem Backup-Ordner.",
			"Wiederherstellen", () -> {
				List<Path> backups = ConfigManager.getInstance().listBackups();
				if (backups.isEmpty()) {
					setNotice("Kein Backup gefunden.");
				} else if (ConfigManager.getInstance().importBackup(backups.get(0))) {
					rebuildSettings();
					setNotice("Wiederhergestellt: " + backups.get(0).getFileName());
				} else {
					setNotice("Import fehlgeschlagen.");
				}
			}));
		allSettings.add(action(Category.BACKUP, "Konfiguration in Zwischenablage kopieren", "Exportiert alle Einstellungen als JSON-Text.",
			"JSON kopieren", () -> {
				minecraft.keyboardHandler.setClipboard(ConfigManager.getInstance().exportToJson());
				setNotice("Konfiguration in Zwischenablage kopiert.");
			}));
		allSettings.add(action(Category.BACKUP, "Konfiguration aus Zwischenablage importieren", "Liest ein JSON-Backup aus der Zwischenablage ein.",
			"JSON einfügen", () -> {
				String clip = minecraft.keyboardHandler.getClipboard();
				if (ConfigManager.getInstance().importFromJson(clip)) {
					rebuildSettings();
					setNotice("Konfiguration erfolgreich importiert.");
				} else {
					setNotice("Ungültiges JSON in der Zwischenablage.");
				}
			}));
		allSettings.add(action(Category.BACKUP, "HUD-Positionen zurücksetzen", "Setzt alle Widget-Positionen und Skalierungen auf Standard zurück.",
			"HUD-Reset", () -> {
				ConfigManager.getInstance().resetHudLayout();
				setNotice("HUD-Layout zurückgesetzt.");
			}));
		allSettings.add(action(Category.BACKUP, "Alle Einstellungen zurücksetzen", "Stellt die komplette Standardkonfiguration wieder her.",
			"Werkseinstellungen", () -> {
				ConfigManager.getInstance().resetToDefaults();
				rebuildSettings();
				setNotice("Werkseinstellungen wiederhergestellt.");
			}));
	}

	private void setNotice(String text) {
		this.statusNotice = text;
		this.statusNoticeUntilMs = System.currentTimeMillis() + 4_000L;
	}

	private void playClickSound() {
		minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		float anim = ConfigManager.getInstance().getConfig().animationsEnabled
			? Math.min(1.0f, (System.currentTimeMillis() - openTimeMs) / 140.0f)
			: 1.0f;
		g.fill(0, 0, width, height, UiTheme.withAlpha(0xB8050A14, anim));

		LayoutMetrics m = computeLayout();
		int maxScroll = Math.max(0, contentHeight - m.listH());
		targetScroll = Math.max(0, Math.min(maxScroll, targetScroll));
		scrollOffset += (targetScroll - scrollOffset) * 0.35;
		if (Math.abs(targetScroll - scrollOffset) < 0.25) {
			scrollOffset = targetScroll;
		}

		UiRenderer.drawGlassCard(g, m.wx(), m.wy(), m.winW(), m.winH(), 10, UiTheme.PANEL_BG_DARK, UiTheme.BORDER_ACTIVE);

		// Header
		g.text(font, "Veylor Skyblock Mod", m.wx() + 14, m.wy() + 11, UiTheme.primaryAccent(), false);
		g.text(font, "v" + VeylorSkyMod.MOD_VERSION, m.wx() + 14 + font.width("Veylor Skyblock Mod ") + 2, m.wy() + 11, UiTheme.TEXT_MUTED, false);

		if (ConfigManager.getInstance().getConfig().showServerStatusInGui) {
			VeylorServerDetector det = VeylorServerDetector.getInstance();
			String badgeText = det.getCurrentMode().getDisplayName();
			int badgeColor = det.areServerFeaturesActive() ? UiTheme.SUCCESS : (det.isOnVeylor() ? UiTheme.WARNING : UiTheme.TEXT_MUTED);
			UiRenderer.drawPill(g, font, badgeText, m.wx() + 14, m.wy() + 25, UiTheme.PANEL_BG_CARD, badgeColor, badgeColor);
		}

		// Suchfeld im Header
		UiRenderer.drawGlassCard(g, m.searchX(), m.searchY(), m.searchW(), m.searchH(), 5, UiTheme.PANEL_BG_INPUT,
			searchBox.isFocused() ? UiTheme.primaryAccent() : UiTheme.BORDER_SUBTLE);
		searchBox.extractRenderState(g, mouseX, mouseY, delta);

		// Close-Button oben rechts
		boolean closeHover = UiRenderer.isHovered(mouseX, mouseY, m.closeBtnX(), m.closeBtnY(), m.closeBtnSize(), m.closeBtnSize());
		UiRenderer.drawGlassCard(g, m.closeBtnX(), m.closeBtnY(), m.closeBtnSize(), m.closeBtnSize(), 4,
			closeHover ? 0x66EF4444 : UiTheme.PANEL_BG_CARD, closeHover ? UiTheme.DANGER : UiTheme.BORDER_SUBTLE);
		g.centeredText(font, "✕", m.closeBtnX() + m.closeBtnSize() / 2, m.closeBtnY() + 5,
			closeHover ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_SECONDARY);

		g.horizontalLine(m.wx() + 12, m.wx() + m.winW() - 13, m.wy() + 44, UiTheme.BORDER_SUBTLE);

		// Linke Sidebar (responsiv, überlappt niemals HUD-Button)
		Category[] cats = Category.values();
		for (int i = 0; i < cats.length; i++) {
			Category cat = cats[i];
			int cy = m.sideY() + i * (m.catBtnH() + m.catGap());
			boolean selected = cat == activeCategory && searchBox.getValue().isBlank();
			boolean hover = UiRenderer.isHovered(mouseX, mouseY, m.sideX(), cy, m.sideW(), m.catBtnH());
			int bg = selected ? 0xE6152942 : (hover ? UiTheme.PANEL_BG_ELEVATED : UiTheme.PANEL_BG_CARD);
			int border = selected ? UiTheme.primaryAccent() : UiTheme.BORDER_SUBTLE;
			UiRenderer.drawGlassCard(g, m.sideX(), cy, m.sideW(), m.catBtnH(), 5, bg, border);
			if (selected) {
				g.fill(m.sideX(), cy + 3, m.sideX() + 2, cy + m.catBtnH() - 3, UiTheme.primaryAccent());
			}
			int textY = cy + Math.max(2, (m.catBtnH() - 8) / 2);
			g.text(font, font.plainSubstrByWidth(cat.title, m.sideW() - 14), m.sideX() + 8, textY,
				selected ? UiTheme.primaryAccent() : UiTheme.TEXT_PRIMARY, false);
		}

		// Direkter HUD-Editor-Shortcut unten in der Sidebar
		boolean hudHover = UiRenderer.isHovered(mouseX, mouseY, m.sideX(), m.hudBtnY(), m.sideW(), m.hudBtnH());
		UiRenderer.drawGlassCard(g, m.sideX(), m.hudBtnY(), m.sideW(), m.hudBtnH(), 5,
			hudHover ? UiTheme.PANEL_BG_ELEVATED : 0xCC0F273A, hudHover ? UiTheme.primaryAccent() : UiTheme.secondaryAccent());
		g.centeredText(font, "HUD-Editor öffnen", m.sideX() + m.sideW() / 2, m.hudBtnY() + (m.hudBtnH() - 8) / 2, UiTheme.primaryAccent());

		// Inhaltsbereich rechts
		String query = searchBox.getValue().trim().toLowerCase(Locale.ROOT);
		boolean searching = !query.isEmpty();

		String sectionTitle = searching ? "Suchergebnisse: \"" + searchBox.getValue().trim() + "\"" : activeCategory.title;
		String sectionSub = searching ? "Alle passenden Optionen über sämtliche Kategorien" : activeCategory.subtitle;
		g.text(font, sectionTitle, m.bodyX(), m.bodyY(), UiTheme.TEXT_PRIMARY, false);
		g.text(font, font.plainSubstrByWidth(sectionSub, m.bodyW()), m.bodyX(), m.bodyY() + 11, UiTheme.TEXT_MUTED, false);

		g.enableScissor(m.bodyX() - 2, m.listTop(), m.bodyX() + m.bodyW() + 2, m.listTop() + m.listH());
		int curY = m.listTop() - (int) Math.round(scrollOffset);
		dashboardClickRegions.clear();

		int itemW = m.bodyW() - 8;
		if (searching) {
			List<SettingItem> matches = getFilteredSettings(query);
			if (matches.isEmpty()) {
				g.text(font, "Keine passenden Einstellungen gefunden.", m.bodyX() + 6, curY + 10, UiTheme.TEXT_SECONDARY, false);
				curY += 32;
			} else {
				for (SettingItem item : matches) {
					item.render(g, m.bodyX(), curY, itemW, mouseX, mouseY, delta);
					curY += item.height() + 6;
				}
			}
		} else if (activeCategory == Category.DASHBOARD) {
			curY = renderDashboard(g, m.bodyX(), curY, itemW, mouseX, mouseY);
		} else {
			if (activeCategory == Category.XP_SKILLS) {
				curY = renderXpSkillsDashboard(g, m.bodyX(), curY, itemW, mouseX, mouseY);
			} else if (activeCategory == Category.MINER_MACRO) {
				curY = renderMinerMacroDashboard(g, m.bodyX(), curY, itemW, mouseX, mouseY);
			}
			for (SettingItem item : allSettings) {
				if (item.category() != activeCategory) {
					continue;
				}
				item.render(g, m.bodyX(), curY, itemW, mouseX, mouseY, delta);
				curY += item.height() + 6;
			}
			if (activeCategory == Category.GENERAL && ConfigManager.getInstance().getConfig().scoreboardDebugEnabled) {
				curY = renderScoreboardDiagnostics(g, m.bodyX(), curY + 4, itemW);
			} else if (activeCategory == Category.ECONOMY) {
				curY = renderPriceCacheBrowser(g, m.bodyX(), curY + 4, itemW);
			} else if (activeCategory == Category.DUNGEONS) {
				curY = renderDungeonHistory(g, m.bodyX(), curY + 4, itemW);
			} else if (activeCategory == Category.XP_SKILLS) {
				curY = renderSkillsOverview(g, m.bodyX(), curY + 4, itemW);
			} else if (activeCategory == Category.ISLAND_PETS) {
				curY = renderIslandBlockValues(g, m.bodyX(), curY + 4, itemW);
			}
		}

		contentHeight = Math.max(0, (curY + (int) Math.round(scrollOffset)) - m.listTop());
		g.disableScissor();

		// Scrollbar anzeigen
		if (contentHeight > m.listH()) {
			int trackX = m.bodyX() + m.bodyW() - 4;
			g.fill(trackX, m.listTop(), trackX + 3, m.listTop() + m.listH(), 0x551E293B);
			float ratio = (float) m.listH() / (float) contentHeight;
			int thumbH = Math.max(18, Math.round(m.listH() * ratio));
			float scrollFrac = maxScroll > 0 ? (float) (scrollOffset / (double) maxScroll) : 0f;
			int thumbY = m.listTop() + Math.round((m.listH() - thumbH) * scrollFrac);
			UiRenderer.fillRoundedRect(g, trackX, thumbY, 3, thumbH, 1, UiTheme.primaryAccent());
		}

		// Status-Meldung unten rechts
		if (!statusNotice.isBlank() && System.currentTimeMillis() < statusNoticeUntilMs) {
			int nw = font.width(statusNotice) + 14;
			int nx = m.wx() + m.winW() - nw - 12;
			int ny = m.wy() + m.winH() - 22;
			UiRenderer.drawGlassCard(g, nx, ny, nw, 16, 4, 0xEE0F273A, UiTheme.primaryAccent());
			g.text(font, statusNotice, nx + 7, ny + 4, UiTheme.TEXT_PRIMARY, false);
		}
	}

	private int renderDashboard(GuiGraphicsExtractor g, int x, int y, int w, int mouseX, int mouseY) {
		VeylorServerDetector det = VeylorServerDetector.getInstance();
		LiveGameDataTracker live = LiveGameDataTracker.getInstance();
		ScoreboardParser.ParsedScoreboard sb = live.getScoreboardData();
		ProfitTracker profit = ProfitTracker.getInstance();
		DungeonTracker dt = DungeonTracker.getInstance();

		// Karte 1: Session-Steuerung (Start Session / Session beenden + Live-Zeit & Farming-Status)
		long now = System.currentTimeMillis();
		SessionManager sm = SessionManager.getInstance();
		FarmingSessionTracker farming = FarmingSessionTracker.getInstance();
		FarmingSessionTracker.FarmingState fState = farming.getState(now);
		ModConfig cfg = ConfigManager.getInstance().getConfig();

		UiRenderer.drawGlassCard(g, x, y, w, 48, 6, UiTheme.PANEL_BG_CARD,
			sm.isActive() ? UiTheme.primaryAccent() : UiTheme.BORDER_SUBTLE);
		String sessState = sm.isActive()
			? "Aktiv • " + NumberFormatter.formatDurationMs(sm.getElapsedMs(now))
			: (sm.wasEndedByInactivity()
				? "Auto-Ende (5m Inaktiv) • " + NumberFormatter.formatDurationMs(sm.getElapsedMs(now))
				: (sm.hasStartedBefore() ? "Beendet • " + NumberFormatter.formatDurationMs(sm.getElapsedMs(now)) : "Bereit"));
		g.text(font, "Session: " + sessState, x + 10, y + 8,
			sm.isActive() ? UiTheme.SUCCESS : UiTheme.primaryAccent(), false);

		double totalXp = SkillTracker.getInstance().getTotalSessionXpGained();
		double xpPerH = SkillTracker.getInstance().getSessionTotalXpPerHour(now);
		double farmCph = farming.getMarketSellCoinsPerHour(now, cfg.farmingActivationThresholdCoins);
		String farmTxt = farming.isRateDisplayActive(now, cfg.farmingActivationThresholdCoins) && farmCph > 0
			? NumberFormatter.formatCoins(farmCph) + " Coins/h"
			: (farming.isThresholdReached(cfg.farmingActivationThresholdCoins) ? fState.displayName : "Inaktiv (< 100k)");
		String sessMetrics = "XP: +" + NumberFormatter.formatCoins(totalXp)
			+ " (" + NumberFormatter.formatCoins(xpPerH) + "/h) • Farm-Rate: " + farmTxt;
		g.text(font, font.plainSubstrByWidth(sessMetrics, w - 20), x + 10, y + 21, UiTheme.TEXT_PRIMARY, false);

		int sBtnW = 88;
		int startBx = x + w - (sBtnW * 2) - 14;
		int stopBx = x + w - sBtnW - 8;
		int sBy = y + 32;
		boolean startHover = UiRenderer.isHovered(mouseX, mouseY, startBx, sBy, sBtnW, 13);
		boolean stopHover = UiRenderer.isHovered(mouseX, mouseY, stopBx, sBy, sBtnW, 13);
		UiRenderer.drawGlassCard(g, startBx, sBy, sBtnW, 13, 3,
			startHover ? 0xFF0E7490 : 0xFF155E75, startHover ? UiTheme.primaryAccent() : UiTheme.secondaryAccent());
		g.centeredText(font, "Start Session", startBx + sBtnW / 2, sBy + 3, UiTheme.TEXT_PRIMARY);
		dashboardClickRegions.add(new ClickRegion(startBx, sBy, sBtnW, 13, () -> {
			live.startFullSession();
			setNotice("Session gestartet!");
		}));

		UiRenderer.drawGlassCard(g, stopBx, sBy, sBtnW, 13, 3,
			stopHover ? 0xFF7F1D1D : 0xFF3F1D28, stopHover ? UiTheme.DANGER : UiTheme.BORDER_SUBTLE);
		g.centeredText(font, "Session beenden", stopBx + sBtnW / 2, sBy + 3, UiTheme.TEXT_PRIMARY);
		dashboardClickRegions.add(new ClickRegion(stopBx, sBy, sBtnW, 13, () -> {
			live.endFullSession();
			setNotice("Session beendet.");
		}));
		y += 54;

		// Karte 2: Server, Scoreboard & Konto (klickbar -> Allgemein)
		boolean card1Hover = UiRenderer.isHovered(mouseX, mouseY, x, y, w, 66);
		UiRenderer.drawGlassCard(g, x, y, w, 66, 6,
			card1Hover ? UiTheme.PANEL_BG_ELEVATED : UiTheme.PANEL_BG_CARD,
			card1Hover ? UiTheme.primaryAccent() : UiTheme.BORDER_SUBTLE);
		g.text(font, "Veylor Server & Scoreboard Status", x + 10, y + 7, UiTheme.primaryAccent(), false);
		g.text(font, "Modus: " + det.getCurrentMode().getDisplayName()
			+ (det.getCurrentServerAddress().isBlank() ? "" : " (" + det.getCurrentServerAddress() + ")"),
			x + 10, y + 20, UiTheme.TEXT_PRIMARY, false);

		String coinsStr = sb.coins() != null ? NumberFormatter.formatExactCoins(sb.coins()) + " Coins" : "Keine Scoreboard-Coins";
		String isLvl = sb.islandLevel() != null ? NumberFormatter.formatExactCoins(sb.islandLevel()) : "-";
		g.text(font, "Kontostand: " + coinsStr + "   •   Insel-Level: " + isLvl, x + 10, y + 33, UiTheme.GOLD, false);
		g.text(font, "Features: " + (det.areServerFeaturesActive() ? "Aktiv (Live)" : "Pausiert (nicht auf Veylor SkyBlock)")
			+ "   •   Zeilen: " + sb.cleanLines().size(),
			x + 10, y + 46, det.areServerFeaturesActive() ? UiTheme.SUCCESS : UiTheme.TEXT_SECONDARY, false);
		dashboardClickRegions.add(new ClickRegion(x, y, w, 66, () -> switchCategory(Category.GENERAL)));
		y += 72;

		// Karte 3: Island Level Fortschritt & Diamantblöcke
		IslandLevelCalculator.ProgressReport isl = IslandLevelCalculator.getInstance().computeReport(cfg.islandTargetLevel);
		UiRenderer.drawGlassCard(g, x, y, w, 66, 6, UiTheme.PANEL_BG_CARD, UiTheme.BORDER_SUBTLE);
		g.text(font, "Island Level", x + 10, y + 7, UiTheme.primaryAccent(), false);

		// Ziel-Level Buttons (- / +) & /is level Abruf rechts im Header
		int isCmdW = 54;
		int isCmdX = x + w - isCmdW - 8;
		int minusX = isCmdX - 42;
		int plusX = isCmdX - 20;
		boolean cmdHover = UiRenderer.isHovered(mouseX, mouseY, isCmdX, y + 5, isCmdW, 13);
		boolean minusHover = UiRenderer.isHovered(mouseX, mouseY, minusX, y + 5, 16, 13);
		boolean plusHover = UiRenderer.isHovered(mouseX, mouseY, plusX, y + 5, 16, 13);

		UiRenderer.drawGlassCard(g, minusX, y + 5, 16, 13, 3, minusHover ? UiTheme.PANEL_BG_ELEVATED : UiTheme.PANEL_BG_INPUT, UiTheme.BORDER_SUBTLE);
		g.centeredText(font, "-", minusX + 8, y + 8, UiTheme.TEXT_PRIMARY);
		dashboardClickRegions.add(new ClickRegion(minusX, y + 5, 16, 13, () -> {
			int curTarget = isl.targetLevel();
			cfg.islandTargetLevel = Math.max(1, curTarget - 1);
			ConfigManager.getInstance().save();
		}));

		UiRenderer.drawGlassCard(g, plusX, y + 5, 16, 13, 3, plusHover ? UiTheme.PANEL_BG_ELEVATED : UiTheme.PANEL_BG_INPUT, UiTheme.BORDER_SUBTLE);
		g.centeredText(font, "+", plusX + 8, y + 8, UiTheme.TEXT_PRIMARY);
		dashboardClickRegions.add(new ClickRegion(plusX, y + 5, 16, 13, () -> {
			int curTarget = isl.targetLevel();
			cfg.islandTargetLevel = Math.min(1000, curTarget + 1);
			ConfigManager.getInstance().save();
		}));

		UiRenderer.drawGlassCard(g, isCmdX, y + 5, isCmdW, 13, 3, cmdHover ? 0xFF164E63 : 0xFF0F273A, cmdHover ? UiTheme.primaryAccent() : UiTheme.secondaryAccent());
		g.centeredText(font, "/is level", isCmdX + isCmdW / 2, y + 8, UiTheme.TEXT_PRIMARY);
		dashboardClickRegions.add(new ClickRegion(isCmdX, y + 5, isCmdW, 13, () -> {
			if (minecraft.player != null && minecraft.player.connection != null) {
				minecraft.player.connection.sendCommand("is level");
				setNotice("/is level gesendet.");
			} else {
				setNotice("Nur online auf Veylor verfügbar.");
			}
		}));

		String lvlLine = "Aktuelles Level: " + (isl.currentLevel() != null ? isl.currentLevel() : "Unbekannt")
			+ "  •  Ziellevel: " + isl.targetLevel()
			+ "  (Benötigt: " + NumberFormatter.formatExactCoins(isl.targetRequiredValue()) + ")";
		g.text(font, font.plainSubstrByWidth(lvlLine, w - 20), x + 10, y + 21, UiTheme.TEXT_PRIMARY, false);

		if (isl.hasExactValue()) {
			String valLine = "Inselwert: " + NumberFormatter.formatExactCoins(isl.currentValue())
				+ "  •  Fehlender Wert: " + NumberFormatter.formatExactCoins(isl.missingValue());
			g.text(font, font.plainSubstrByWidth(valLine, w - 20), x + 10, y + 34, UiTheme.GOLD, false);
			String diaLine = isl.requiredDiamondBlocks() > 0
				? "Noch " + NumberFormatter.formatExactCoins(isl.requiredDiamondBlocks()) + " Diamantblöcke bis Level " + isl.targetLevel() + "!"
				: "Ziellevel " + isl.targetLevel() + " bereits erreicht!";
			g.text(font, font.plainSubstrByWidth(diaLine, w - 20), x + 10, y + 47, UiTheme.SUCCESS, false);
		} else {
			g.text(font, "Inselwert noch nicht über /is level erfasst.", x + 10, y + 34, UiTheme.TEXT_SECONDARY, false);
			g.text(font, "Keine Schätzung — klicke /is level für exakte Diamantblöcke.", x + 10, y + 47, UiTheme.TEXT_MUTED, false);
		}
		y += 72;

		// Karte 4 & 5: Wirtschaft & Skills/Dungeons (beide klickbar!)
		int halfW = (w - 8) / 2;
		boolean ecoHover = UiRenderer.isHovered(mouseX, mouseY, x, y, halfW, 64);
		UiRenderer.drawGlassCard(g, x, y, halfW, 64, 6,
			ecoHover ? UiTheme.PANEL_BG_ELEVATED : UiTheme.PANEL_BG_CARD,
			ecoHover ? UiTheme.primaryAccent() : UiTheme.BORDER_SUBTLE);
		g.text(font, "Wirtschaft & Farming", x + 10, y + 8, UiTheme.primaryAccent(), false);
		g.text(font, "Profit: " + NumberFormatter.formatSignedCoins(profit.getNetProfit()), x + 10, y + 22, UiTheme.TEXT_PRIMARY, false);
		g.text(font, farming.isThresholdReached(cfg.farmingActivationThresholdCoins)
			? "Market-Ertrag: " + NumberFormatter.formatCoins(farming.getMarketSellValueGained())
			: "Farming: Inaktiv (< " + NumberFormatter.formatCoins(cfg.farmingActivationThresholdCoins) + ")",
			x + 10, y + 35, UiTheme.TEXT_SECONDARY, false);
		g.text(font, "Inv-Wert: " + NumberFormatter.formatCoins(live.getInventoryRealValue()), x + 10, y + 48, UiTheme.GOLD, false);
		dashboardClickRegions.add(new ClickRegion(x, y, halfW, 64, () -> switchCategory(Category.ECONOMY)));

		int rx = x + halfW + 8;
		boolean skillHover = UiRenderer.isHovered(mouseX, mouseY, rx, y, halfW, 64);
		UiRenderer.drawGlassCard(g, rx, y, halfW, 64, 6,
			skillHover ? UiTheme.PANEL_BG_ELEVATED : UiTheme.PANEL_BG_CARD,
			skillHover ? UiTheme.primaryAccent() : UiTheme.BORDER_SUBTLE);
		g.text(font, "XP, Skills & Dungeons", rx + 10, y + 8, UiTheme.primaryAccent(), false);
		SkillTracker.SkillData lastSkill = SkillTracker.getInstance().getLastActiveSkill();
		String skillTxt = lastSkill != null ? lastSkill.name + (lastSkill.level >= 0 ? " Lv." + lastSkill.level : "") : "Noch keine Daten";
		g.text(font, "Skill: " + font.plainSubstrByWidth(skillTxt, halfW - 55), rx + 10, y + 22, UiTheme.TEXT_PRIMARY, false);
		g.text(font, "Session XP: +" + NumberFormatter.formatCoins(SkillTracker.getInstance().getTotalSessionXpGained()), rx + 10, y + 35, UiTheme.TEXT_SECONDARY, false);
		g.text(font, "Dungeon-Runs: " + dt.getRunHistory().size() + (dt.hasVerifiedActiveDungeon() ? " (Aktiv)" : ""), rx + 10, y + 48, UiTheme.TEXT_SECONDARY, false);
		dashboardClickRegions.add(new ClickRegion(rx, y, halfW, 64, () -> switchCategory(Category.XP_SKILLS)));
		y += 72;

		// Karte 6: Aktuelles Pet & Obere Statusbars (ohne redundante Hotbar-Rohzeile)
		PetTracker.PetInfo activePet = PetTracker.getInstance().getActivePet();
		BossBarClassifier.ClassifiedBar mining = live.getActiveMiningBar();
		BossBarClassifier.ClassifiedBar serverBar = live.getActiveServerStatusBar();
		UiRenderer.drawGlassCard(g, x, y, w, 46, 6, UiTheme.PANEL_BG_CARD, UiTheme.BORDER_SUBTLE);
		g.text(font, "Aktuelles Pet & Obere Statusbars", x + 10, y + 7, UiTheme.secondaryAccent(), false);

		int petBtnW = 76;
		int petBtnX = x + w - petBtnW - 8;
		boolean petBtnHover = UiRenderer.isHovered(mouseX, mouseY, petBtnX, y + 5, petBtnW, 13);
		UiRenderer.drawGlassCard(g, petBtnX, y + 5, petBtnW, 13, 3,
			petBtnHover ? 0xFF164E63 : 0xFF0F273A, petBtnHover ? UiTheme.primaryAccent() : UiTheme.secondaryAccent());
		g.centeredText(font, "Pet scannen", petBtnX + petBtnW / 2, y + 8, UiTheme.TEXT_PRIMARY);
		dashboardClickRegions.add(new ClickRegion(petBtnX, y + 5, petBtnW, 13, () -> {
			boolean ok = live.refreshPetNow(minecraft);
			var p = PetTracker.getInstance().getActivePet();
			setNotice(ok && p != null ? "Pet erkannt: " + p.formatDisplay() : "Kein eigenes Pet sicher gefunden.");
		}));

		String petStr = activePet != null
			? "Aktuelles Pet: " + activePet.formatDetailedDisplay()
			: "Aktuelles Pet: Nicht sicher erkannt";
		g.text(font, font.plainSubstrByWidth(petStr, w - 20), x + 10, y + 20,
			activePet != null ? UiTheme.GOLD : UiTheme.TEXT_MUTED, false);

		String miningLbl = mining != null ? ResourcePackTextHelper.sanitizePlainText(mining.label(), font) : "";
		String serverLbl = serverBar != null ? ResourcePackTextHelper.sanitizePlainText(serverBar.label(), font) : "";
		String progTxt = mining != null ? miningLbl + " (" + Math.round(mining.progress() * 100f) + "%)"
			: (serverBar != null ? serverLbl : "Keine Mining-/Statusbar");
		g.text(font, "Status/Mining: " + font.plainSubstrByWidth(progTxt, w - 95),
			x + 10, y + 32, mining != null ? UiTheme.SUCCESS : UiTheme.TEXT_SECONDARY, false);
		y += 54;

		// Schnellzugriff-Buttons direkt auf dem Dashboard
		int btnW = (w - 12) / 3;
		int btnH = 22;
		y = drawDashboardButtonRow(g, x, y, btnW, btnH, mouseX, mouseY);
		return y + 8;
	}

	private int drawDashboardButtonRow(GuiGraphicsExtractor g, int x, int y, int btnW, int btnH, int mouseX, int mouseY) {
		record DashBtn(String label, Runnable action) {}
		List<DashBtn> btns = List.of(
			new DashBtn("HUD-Editor", () -> minecraft.gui.setScreen(new HudEditorScreen(this))),
			new DashBtn("Einstellungen", () -> switchCategory(Category.HUD)),
			new DashBtn("Backup sichern", () -> {
				try {
					Path p = ConfigManager.getInstance().exportBackup(null);
					setNotice("Backup erstellt: " + p.getFileName());
				} catch (Exception e) {
					setNotice("Backup-Fehler: " + e.getMessage());
				}
			})
		);
		for (int i = 0; i < btns.size(); i++) {
			DashBtn b = btns.get(i);
			int bx = x + i * (btnW + 6);
			boolean hover = UiRenderer.isHovered(mouseX, mouseY, bx, y, btnW, btnH);
			UiRenderer.drawGlassCard(g, bx, y, btnW, btnH, 5,
				hover ? 0xFF164E63 : 0xFF0F273A, hover ? UiTheme.primaryAccent() : UiTheme.secondaryAccent());
			g.centeredText(font, b.label(), bx + btnW / 2, y + 7, UiTheme.TEXT_PRIMARY);
			dashboardClickRegions.add(new ClickRegion(bx, y, btnW, btnH, b.action()));
		}
		return y + btnH;
	}

	private void switchCategory(Category cat) {
		this.activeCategory = cat;
		this.listeningKeyMapping = null;
		this.searchBox.setValue("");
		this.scrollOffset = 0;
		this.targetScroll = 0;
	}

	private int renderXpSkillsDashboard(GuiGraphicsExtractor g, int x, int y, int w, int mouseX, int mouseY) {
		long now = System.currentTimeMillis();
		SessionManager sm = SessionManager.getInstance();
		SkillTracker st = SkillTracker.getInstance();
		SkillTracker.SkillData cur = st.getLastActiveSkill();

		int cardH = 104;
		UiRenderer.drawGlassCard(g, x, y, w, cardH, 6, UiTheme.PANEL_BG_CARD,
			sm.isActive() ? UiTheme.primaryAccent() : UiTheme.BORDER_SUBTLE);
		g.text(font, "XP & Skills Session-Dashboard", x + 10, y + 8, UiTheme.primaryAccent(), false);

		String statusLabel;
		int statusColor;
		if (sm.isActive()) {
			String rem = NumberFormatter.formatDurationMs(sm.getRemainingInactivityMs(now));
			statusLabel = "Aktiv (Auto-Ende in " + rem + ")";
			statusColor = UiTheme.SUCCESS;
		} else if (sm.wasEndedByInactivity()) {
			statusLabel = "Automatisch beendet (5m Inaktivität)";
			statusColor = UiTheme.WARNING;
		} else if (sm.hasStartedBefore()) {
			statusLabel = "Manuell beendet";
			statusColor = UiTheme.TEXT_SECONDARY;
		} else {
			statusLabel = "Bereit (Start Session klicken)";
			statusColor = UiTheme.TEXT_MUTED;
		}
		g.text(font, font.plainSubstrByWidth(statusLabel, w - 180), x + w - 10 - font.width(font.plainSubstrByWidth(statusLabel, w - 180)), y + 8, statusColor, false);

		String skillStr = cur != null
			? cur.name + (cur.level >= 0 ? " (Lv." + cur.level + ")" : "")
			: "Noch kein Skill erfasst";
		String xpStand = (cur != null && cur.currentXp >= 0 && cur.nextLevelXp > 0)
			? NumberFormatter.formatExactCoins(cur.currentXp) + " / " + NumberFormatter.formatExactCoins(cur.nextLevelXp) + " XP"
			: (cur != null && !cur.progressText.isBlank() ? cur.progressText : "- (öffne /skills)");

		g.text(font, "Aktiver Skill: " + font.plainSubstrByWidth(skillStr, w - 100), x + 10, y + 22, UiTheme.TEXT_PRIMARY, false);
		g.text(font, "Aktueller XP-Stand: " + font.plainSubstrByWidth(xpStand, w - 125), x + 10, y + 34, UiTheme.TEXT_SECONDARY, false);

		double sessionXp = st.getTotalSessionXpGained();
		double xpPerH = st.getSessionTotalXpPerHour(now);
		String elapsed = NumberFormatter.formatDurationMs(sm.getElapsedMs(now));
		g.text(font, "Session-XP: +" + NumberFormatter.formatExactCoins(sessionXp)
			+ "   •   XP/h: " + NumberFormatter.formatCoins(xpPerH),
			x + 10, y + 46, UiTheme.GOLD, false);
		g.text(font, "Vergangene Session-Zeit: " + elapsed + "   •   Status: " + (sm.isActive() ? "Läuft" : "Gestoppt"),
			x + 10, y + 58, UiTheme.TEXT_PRIMARY, false);

		String lastEv = st.getLastXpEventSummary();
		String lastEvLine = lastEv.isBlank()
			? "Letztes XP-Ereignis: Noch keins in dieser Session"
			: "Letztes XP-Ereignis: " + lastEv + " (" + NumberFormatter.formatRelativeAge(st.getLastXpEventTimeMs(), now) + ")";
		g.text(font, font.plainSubstrByWidth(lastEvLine, w - 20), x + 10, y + 70, UiTheme.SUCCESS, false);

		int btnW = (w - 28) / 2;
		int btnY = y + 83;
		boolean startHover = UiRenderer.isHovered(mouseX, mouseY, x + 10, btnY, btnW, 15);
		boolean stopHover = UiRenderer.isHovered(mouseX, mouseY, x + 18 + btnW, btnY, btnW, 15);
		UiRenderer.drawGlassCard(g, x + 10, btnY, btnW, 15, 4,
			startHover ? 0xFF0E7490 : 0xFF155E75, startHover ? UiTheme.primaryAccent() : UiTheme.secondaryAccent());
		g.centeredText(font, "Start Session", x + 10 + btnW / 2, btnY + 4, UiTheme.TEXT_PRIMARY);
		dashboardClickRegions.add(new ClickRegion(x + 10, btnY, btnW, 15, () -> {
			LiveGameDataTracker.getInstance().startFullSession();
			setNotice("Neue Session gestartet (00:00).");
		}));

		UiRenderer.drawGlassCard(g, x + 18 + btnW, btnY, btnW, 15, 4,
			stopHover ? 0xFF7F1D1D : 0xFF3F1D28, stopHover ? UiTheme.DANGER : UiTheme.BORDER_SUBTLE);
		g.centeredText(font, "Session beenden", x + 18 + btnW + btnW / 2, btnY + 4, UiTheme.TEXT_PRIMARY);
		dashboardClickRegions.add(new ClickRegion(x + 18 + btnW, btnY, btnW, 15, () -> {
			LiveGameDataTracker.getInstance().endFullSession();
			setNotice("Session beendet.");
		}));

		return y + cardH + 8;
	}

	private int renderMinerMacroDashboard(GuiGraphicsExtractor g, int x, int y, int w, int mouseX, int mouseY) {
		MinerMacroController ctrl = MinerMacroController.getInstance();
		MinerMacroState.MacroStatus st = ctrl.getStatus();
		ModConfig cfg = ConfigManager.getInstance().getConfig();

		int statusColor = st == MinerMacroState.MacroStatus.ACTIVE ? UiTheme.SUCCESS
			: (st == MinerMacroState.MacroStatus.PAUSED ? UiTheme.WARNING
			: (st == MinerMacroState.MacroStatus.STOPPED ? UiTheme.DANGER : UiTheme.primaryAccent()));

		// Karte 1: Live-Status & Steuerung
		int cardH = 128;
		UiRenderer.drawGlassCard(g, x, y, w, cardH, 6, UiTheme.PANEL_BG_CARD,
			st == MinerMacroState.MacroStatus.ACTIVE ? UiTheme.primaryAccent() : UiTheme.BORDER_SUBTLE);
		g.text(font, "Miner Macro — Steuerung & Status", x + 10, y + 8, UiTheme.primaryAccent(), false);

		String statusBadge = "Status: " + st.displayName;
		g.text(font, statusBadge, x + w - 10 - font.width(statusBadge), y + 8, statusColor, false);

		String maxLvlTxt = cfg.minerMaxLayers > 0 ? String.valueOf(cfg.minerMaxLayers) : "∞";
		int done = ctrl.getCompletedCellsCount();
		int total = ctrl.getTotalCellsPerLayer();
		double pct = ctrl.getProgressPercent();
		String pctStr = String.format(Locale.GERMANY, "%.1f %%", pct);

		g.text(font, "Ebene: " + ctrl.getCurrentLayer() + " / " + maxLvlTxt
			+ "   •   Abbau-Y: " + ctrl.getCurrentLayerY()
			+ "   •   Fuß-Y: " + (int) Math.rint(ctrl.getCurrentFootY()),
			x + 10, y + 22, UiTheme.TEXT_PRIMARY, false);
		g.text(font, font.plainSubstrByWidth("Mittelpunkt: " + ctrl.getCurrentCenterLabel()
			+ " → " + ctrl.getNextCenterLabel()
			+ "   •   Richtung: " + ctrl.getCurrentHeadingLabel(), w - 20),
			x + 10, y + 34, UiTheme.TEXT_SECONDARY, false);
		g.text(font, "Fertige Bereiche: " + done + " / " + total
			+ "   •   Gesamtfortschritt: " + pctStr
			+ "   •   Runde: " + ctrl.getCurrentRingNumber() + " / " + ctrl.getTotalRings(),
			x + 10, y + 46, UiTheme.GOLD, false);

		UiRenderer.drawProgressBar(g, x + 10, y + 60, w - 20, 6,
			(float) (pct / 100.0), 0xFF1A283B, UiTheme.secondaryAccent(), UiTheme.primaryAccent());

		String infoLine = ctrl.getPhase().displayName + " • " + ctrl.getStatusMessage();
		g.text(font, font.plainSubstrByWidth(infoLine, w - 20), x + 10, y + 72, UiTheme.TEXT_SECONDARY, false);
		g.text(font, font.plainSubstrByWidth("Spieler: " + ctrl.getLiveCoordsLabel() + "   •   Feld: " + ctrl.getFieldBoundsLabel(), w - 20),
			x + 10, y + 84, UiTheme.TEXT_MUTED, false);

		// 5 Steuer-Buttons: Start | Pause | Fortsetzen | Not-Aus | Reset
		int gap = 4;
		int btnW = (w - 20 - gap * 4) / 5;
		int btnY = y + 100;
		int btnH = 18;

		drawMinerActionBtn(g, mouseX, mouseY, x + 10, btnY, btnW, btnH, "Start", 0xFF155E75, UiTheme.primaryAccent(), () -> {
			ctrl.start(minecraft);
			setNotice("Anfahrt zum festen Startpunkt gestartet.");
		});
		drawMinerActionBtn(g, mouseX, mouseY, x + 10 + (btnW + gap), btnY, btnW, btnH, "Pause", 0xFF3F3017, UiTheme.WARNING, () -> {
			ctrl.pause(minecraft, "Manuell pausiert");
			setNotice("Miner-Makro pausiert.");
		});
		drawMinerActionBtn(g, mouseX, mouseY, x + 10 + (btnW + gap) * 2, btnY, btnW, btnH, "Fortsetzen", 0xFF134E4A, UiTheme.SUCCESS, () -> {
			ctrl.resume(minecraft);
			setNotice("Fortsetzen angefordert.");
		});
		drawMinerActionBtn(g, mouseX, mouseY, x + 10 + (btnW + gap) * 3, btnY, btnW, btnH, "Not-Aus", 0xFF4C1D24, UiTheme.DANGER, () -> {
			ctrl.emergencyStop(minecraft, "Manuell beendet (Not-Aus)");
			setNotice("Miner-Makro gestoppt.");
		});
		drawMinerActionBtn(g, mouseX, mouseY, x + 10 + (btnW + gap) * 4, btnY, btnW, btnH, "Reset", 0xFF273449, UiTheme.TEXT_SECONDARY, () -> {
			ctrl.resetProgress(minecraft);
			setNotice("Miner-Fortschritt zurückgesetzt.");
		});

		int nextY = y + cardH + 8;

		// Karte 2: Eigener Bereich "Startposition" (manuell einstellbar, niemals auto-überschrieben)
		int spH = 98;
		UiRenderer.drawGlassCard(g, x, nextY, w, spH, 6, UiTheme.PANEL_BG_CARD, UiTheme.BORDER_SUBTLE);
		g.text(font, "Startposition (fest definiert)", x + 10, nextY + 8, UiTheme.primaryAccent(), false);
		drawMinerActionBtn(g, mouseX, mouseY, x + w - 108, nextY + 5, 98, 14, "Veylor-Standard", 0xFF155E75, UiTheme.primaryAccent(), () -> {
			ctrl.resetToVeylorDefaults(minecraft);
			setNotice("Startposition auf Veylor-Standard gesetzt.");
		});

		int rowY = nextY + 25;
		drawMinerStepperRow(g, mouseX, mouseY, x + 10, rowY, w - 20, "Start-X", String.format(Locale.GERMANY, "%.1f", cfg.minerStartX),
			() -> { cfg.minerStartX -= 1.0; ConfigManager.getInstance().save(); },
			() -> { cfg.minerStartX -= 0.5; ConfigManager.getInstance().save(); },
			() -> { cfg.minerStartX += 0.5; ConfigManager.getInstance().save(); },
			() -> { cfg.minerStartX += 1.0; ConfigManager.getInstance().save(); });
		rowY += 17;
		drawMinerStepperRow(g, mouseX, mouseY, x + 10, rowY, w - 20, "Start-Y (Fußhöhe)", String.format(Locale.GERMANY, "%.1f", cfg.minerStartY),
			() -> { cfg.minerStartY -= 3.0; ConfigManager.getInstance().save(); },
			() -> { cfg.minerStartY -= 1.0; ConfigManager.getInstance().save(); },
			() -> { cfg.minerStartY += 1.0; ConfigManager.getInstance().save(); },
			() -> { cfg.minerStartY += 3.0; ConfigManager.getInstance().save(); });
		rowY += 17;
		drawMinerStepperRow(g, mouseX, mouseY, x + 10, rowY, w - 20, "Start-Z", String.format(Locale.GERMANY, "%.1f", cfg.minerStartZ),
			() -> { cfg.minerStartZ -= 1.0; ConfigManager.getInstance().save(); },
			() -> { cfg.minerStartZ -= 0.5; ConfigManager.getInstance().save(); },
			() -> { cfg.minerStartZ += 0.5; ConfigManager.getInstance().save(); },
			() -> { cfg.minerStartZ += 1.0; ConfigManager.getInstance().save(); });
		rowY += 17;
		drawMinerStepperRow(g, mouseX, mouseY, x + 10, rowY, w - 20, "Abbauhöhe (Block-Y)", String.valueOf(cfg.minerMiningY),
			() -> { cfg.minerMiningY -= 3; ConfigManager.getInstance().save(); },
			() -> { cfg.minerMiningY -= 1; ConfigManager.getInstance().save(); },
			() -> { cfg.minerMiningY += 1; ConfigManager.getInstance().save(); },
			() -> { cfg.minerMiningY += 3; ConfigManager.getInstance().save(); });

		return nextY + spH + 8;
	}

	private void drawMinerStepperRow(
		GuiGraphicsExtractor g, int mouseX, int mouseY,
		int rx, int ry, int rw, String label, String valueTxt,
		Runnable bigMinus, Runnable smallMinus, Runnable smallPlus, Runnable bigPlus
	) {
		g.text(font, label, rx, ry + 3, UiTheme.TEXT_SECONDARY, false);
		int bW = 24;
		int valW = 54;
		int right = rx + rw;
		drawMinerActionBtn(g, mouseX, mouseY, right - bW, ry, bW, 14, "++", 0xFF1E293B, UiTheme.primaryAccent(), bigPlus);
		drawMinerActionBtn(g, mouseX, mouseY, right - bW * 2 - 2, ry, bW, 14, "+", 0xFF1E293B, UiTheme.primaryAccent(), smallPlus);
		g.centeredText(font, valueTxt, right - bW * 2 - 4 - valW / 2, ry + 3, UiTheme.TEXT_PRIMARY);
		drawMinerActionBtn(g, mouseX, mouseY, right - bW * 3 - valW - 6, ry, bW, 14, "-", 0xFF1E293B, UiTheme.primaryAccent(), smallMinus);
		drawMinerActionBtn(g, mouseX, mouseY, right - bW * 4 - valW - 8, ry, bW, 14, "--", 0xFF1E293B, UiTheme.primaryAccent(), bigMinus);
	}

	private void drawMinerActionBtn(
		GuiGraphicsExtractor g, int mouseX, int mouseY,
		int bx, int by, int bw, int bh,
		String label, int bgBase, int accent, Runnable action
	) {
		boolean hover = UiRenderer.isHovered(mouseX, mouseY, bx, by, bw, bh);
		UiRenderer.drawGlassCard(g, bx, by, bw, bh, 4,
			hover ? UiTheme.PANEL_BG_ELEVATED : bgBase, hover ? accent : UiTheme.BORDER_SUBTLE);
		g.centeredText(font, font.plainSubstrByWidth(label, bw - 4), bx + bw / 2, by + 5, UiTheme.TEXT_PRIMARY);
		dashboardClickRegions.add(new ClickRegion(bx, by, bw, bh, action));
	}

	private static int snapMultipleOfCell(double value, int cellSize) {
		int cell = Math.max(1, cellSize);
		int snapped = (int) Math.round(value / cell) * cell;
		return Math.max(cell, Math.min(99, snapped));
	}

	private int renderPriceCacheBrowser(GuiGraphicsExtractor g, int x, int y, int w) {
		List<PriceEntry> entries = PriceCache.getInstance().getAllSorted("");
		g.text(font, "Erfasste reale Item-Preise (" + entries.size() + ")", x, y, UiTheme.primaryAccent(), false);
		y += 14;
		if (entries.isEmpty()) {
			UiRenderer.drawGlassCard(g, x, y, w, 30, 5, UiTheme.PANEL_BG_CARD, UiTheme.BORDER_SUBTLE);
			g.text(font, "Noch keine Preise erfasst. Öffne auf Veylor /bazaar, /ah oder nutze /itemwert.", x + 10, y + 10, UiTheme.TEXT_SECONDARY, false);
			return y + 36;
		}
		int limit = Math.min(12, entries.size());
		long now = System.currentTimeMillis();
		for (int i = 0; i < limit; i++) {
			PriceEntry e = entries.get(i);
			UiRenderer.drawGlassCard(g, x, y, w, 24, 5, UiTheme.PANEL_BG_CARD, UiTheme.BORDER_SUBTLE);
			String rawName = e.displayName != null ? e.displayName : e.itemId;
			String name = font.plainSubstrByWidth(ResourcePackTextHelper.sanitizePlainText(rawName, font), w - 180);
			g.text(font, name, x + 8, y + 8, UiTheme.TEXT_PRIMARY, false);
			Double price = e.getPreferredUnitPrice();
			String info = (price != null ? NumberFormatter.formatCoins(price) + " Coins" : "-")
				+ " • " + (e.lastSource != null ? e.lastSource : "?")
				+ " (" + NumberFormatter.formatRelativeAge(e.lastUpdatedMs, now) + ")";
			int iw = font.width(info);
			g.text(font, info, x + w - 8 - iw, y + 8, UiTheme.GOLD, false);
			y += 28;
		}
		return y;
	}

	private int renderDungeonHistory(GuiGraphicsExtractor g, int x, int y, int w) {
		List<DungeonTracker.DungeonRunRecord> runs = DungeonTracker.getInstance().getRunHistory();
		g.text(font, "Letzte Dungeon- & Boss-Runs (" + runs.size() + ")", x, y, UiTheme.primaryAccent(), false);
		y += 14;
		if (runs.isEmpty()) {
			UiRenderer.drawGlassCard(g, x, y, w, 30, 5, UiTheme.PANEL_BG_CARD, UiTheme.BORDER_SUBTLE);
			g.text(font, "Noch keine abgeschlossenen Runs aufgezeichnet.", x + 10, y + 10, UiTheme.TEXT_SECONDARY, false);
			return y + 36;
		}
		int limit = Math.min(10, runs.size());
		for (int i = 0; i < limit; i++) {
			DungeonTracker.DungeonRunRecord r = runs.get(i);
			UiRenderer.drawGlassCard(g, x, y, w, 24, 5, UiTheme.PANEL_BG_CARD, UiTheme.BORDER_SUBTLE);
			String title = font.plainSubstrByWidth(ResourcePackTextHelper.sanitizePlainText(r.name(), font), w - 150);
			g.text(font, title, x + 8, y + 8, r.victory() ? UiTheme.SUCCESS : UiTheme.WARNING, false);
			String stats = NumberFormatter.formatDurationMs(r.durationMs())
				+ (r.lastBossName() != null && !r.lastBossName().isBlank()
					? " • " + ResourcePackTextHelper.sanitizePlainText(r.lastBossName(), font)
					: "");
			stats = font.plainSubstrByWidth(stats, 136);
			g.text(font, stats, x + w - 8 - font.width(stats), y + 8, UiTheme.TEXT_SECONDARY, false);
			y += 28;
		}
		return y;
	}

	private int renderSkillsOverview(GuiGraphicsExtractor g, int x, int y, int w) {
		List<SkillTracker.SkillData> skills = SkillTracker.getInstance().getAllSkills();
		g.text(font, "Erfasste Skills (" + skills.size() + ")", x, y, UiTheme.primaryAccent(), false);
		y += 14;
		if (skills.isEmpty()) {
			UiRenderer.drawGlassCard(g, x, y, w, 28, 5, UiTheme.PANEL_BG_CARD, UiTheme.BORDER_SUBTLE);
			g.text(font, "Öffne /skills auf Veylor oder sammle Skill-XP für eine Übersicht.", x + 10, y + 9, UiTheme.TEXT_SECONDARY, false);
			y += 34;
		} else {
			for (SkillTracker.SkillData s : skills) {
				UiRenderer.drawGlassCard(g, x, y, w, 26, 5, UiTheme.PANEL_BG_CARD, UiTheme.BORDER_SUBTLE);
				String name = s.name + (s.level >= 0 ? " (Lv." + s.level + ")" : "");
				g.text(font, name, x + 8, y + 8, UiTheme.TEXT_PRIMARY, false);
				String right = s.sessionXpGained > 0
					? "+" + NumberFormatter.formatCoins(s.sessionXpGained) + " XP (" + NumberFormatter.formatCoins(s.getXpPerHour()) + "/h)"
					: (s.bonusSummary != null ? s.bonusSummary : "");
				right = font.plainSubstrByWidth(right, w - 160);
				g.text(font, right, x + w - 8 - font.width(right), y + 8, UiTheme.primaryAccent(), false);
				y += 30;
			}
		}
		return y + 4;
	}

	private int renderIslandBlockValues(GuiGraphicsExtractor g, int x, int y, int w) {
		g.text(font, "Veylor Insel-Blockwerte (Referenz)", x, y, UiTheme.primaryAccent(), false);
		y += 14;
		int colW = (w - 6) / 2;
		int rows = (IslandBlockValues.VALUES.size() + 1) / 2;
		int cardH = 10 + rows * 11;
		UiRenderer.drawGlassCard(g, x, y, w, cardH, 6, UiTheme.PANEL_BG_CARD, UiTheme.BORDER_SUBTLE);
		for (int i = 0; i < IslandBlockValues.VALUES.size(); i++) {
			var bv = IslandBlockValues.VALUES.get(i);
			int col = i % 2;
			int row = i / 2;
			int bx = x + 8 + col * (colW + 6);
			int by = y + 6 + row * 11;
			g.text(font, bv.displayName(), bx, by, UiTheme.TEXT_SECONDARY, false);
			String valStr = NumberFormatter.formatExactCoins(bv.value());
			g.text(font, valStr, bx + colW - 14 - font.width(valStr), by, UiTheme.GOLD, false);
		}
		return y + cardH + 6;
	}

	private int renderScoreboardDiagnostics(GuiGraphicsExtractor g, int x, int y, int w) {
		var snap = LiveGameDataTracker.getInstance().getDiagnosticSnapshot();
		List<LiveGameDataTracker.ScoreboardLineDebug> lines = snap.lines();
		int maxLines = Math.min(10, lines.size());
		int boxH = 56 + maxLines * 11 + (lines.isEmpty() ? 14 : 0);

		UiRenderer.drawGlassCard(g, x, y, w, boxH, 6, UiTheme.PANEL_BG_CARD, UiTheme.secondaryAccent());
		g.text(font, "Scoreboard-Diagnose (Live)", x + 10, y + 8, UiTheme.primaryAccent(), false);

		String meta = "Quelle: " + snap.sourceSlot() + " | Obj: " + snap.objectiveName()
			+ " | Packet: " + snap.lastPacketEvent();
		g.text(font, font.plainSubstrByWidth(meta, w - 20), x + 10, y + 20, UiTheme.TEXT_SECONDARY, false);

		String coinsTxt = snap.parsedCoins() != null ? NumberFormatter.formatExactCoins(snap.parsedCoins()) : "Keine";
		String eval = "Titel: '" + ResourcePackTextHelper.sanitizePlainText(GermanNumberParser.stripFormatting(snap.rawTitle()), font)
			+ "' -> Coins: " + coinsTxt + " (" + snap.coinReason() + ")";
		g.text(font, font.plainSubstrByWidth(eval, w - 20), x + 10, y + 32, UiTheme.GOLD, false);

		int ly = y + 46;
		if (lines.isEmpty()) {
			g.text(font, "Keine Scoreboard-Zeilen empfangen (Server verbunden?).", x + 10, ly, UiTheme.TEXT_MUTED, false);
		} else {
			for (int i = 0; i < maxLines; i++) {
				var l = lines.get(i);
				String cleanLine = ResourcePackTextHelper.sanitizePlainText(GermanNumberParser.stripFormatting(l.combinedLine()), font);
				String row = "#" + l.index() + " [" + l.teamName() + "/" + l.formatType() + "] " + cleanLine;
				g.text(font, font.plainSubstrByWidth(row, w - 20), x + 10, ly, UiTheme.TEXT_PRIMARY, false);
				ly += 11;
			}
		}
		return y + boxH + 6;
	}

	private List<SettingItem> getFilteredSettings(String query) {
		List<SettingItem> matches = new ArrayList<>();
		for (SettingItem item : allSettings) {
			if (item.label().toLowerCase(Locale.ROOT).contains(query)
				|| item.description().toLowerCase(Locale.ROOT).contains(query)
				|| item.category().title.toLowerCase(Locale.ROOT).contains(query)) {
				matches.add(item);
			}
		}
		return matches;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		double mx = event.x();
		double my = event.y();

		// Falls gerade auf eine neue Tasten-/Mausbelegung gewartet wird: sofort binden
		if (listeningKeyMapping != null) {
			InputConstants.Key mouseKey = InputConstants.Type.MOUSE.getOrCreate(event.button());
			listeningKeyMapping.setKey(mouseKey);
			KeyMapping.resetMapping();
			minecraft.options.save();
			setNotice("Belegt: " + Component.translatable(listeningKeyMapping.getName()).getString()
				+ " -> " + listeningKeyMapping.getTranslatedKeyMessage().getString());
			listeningKeyMapping = null;
			playClickSound();
			return true;
		}

		LayoutMetrics m = computeLayout();

		// 1. Suchfeld (über native EditBox + Screen-Fokus)
		if (UiRenderer.isHovered(mx, my, m.searchX(), m.searchY(), m.searchW(), m.searchH())) {
			searchBox.mouseClicked(event, doubleClick);
			setFocused(searchBox);
			searchBox.setFocused(true);
			return true;
		}
		if (searchBox.isFocused()) {
			searchBox.setFocused(false);
			setFocused(null);
		}

		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			// 2. Schließen-Button (✕)
			if (UiRenderer.isHovered(mx, my, m.closeBtnX(), m.closeBtnY(), m.closeBtnSize(), m.closeBtnSize())) {
				playClickSound();
				onClose();
				return true;
			}

			// 3. Linke Kategorie-Sidebar
			Category[] cats = Category.values();
			for (int i = 0; i < cats.length; i++) {
				int cy = m.sideY() + i * (m.catBtnH() + m.catGap());
				if (UiRenderer.isHovered(mx, my, m.sideX(), cy, m.sideW(), m.catBtnH())) {
					playClickSound();
					switchCategory(cats[i]);
					return true;
				}
			}

			// 4. HUD-Editor Button
			if (UiRenderer.isHovered(mx, my, m.sideX(), m.hudBtnY(), m.sideW(), m.hudBtnH())) {
				playClickSound();
				ConfigManager.getInstance().save();
				minecraft.gui.setScreen(new HudEditorScreen(this));
				return true;
			}

			// 5. Scrollbar-Klick
			if (contentHeight > m.listH()) {
				int trackX = m.bodyX() + m.bodyW() - 8;
				if (UiRenderer.isHovered(mx, my, trackX, m.listTop(), 10, m.listH())) {
					draggingScrollbar = true;
					updateScrollFromMouse(my, m);
					return true;
				}
			}

			// 6. Scrollbarer Inhaltsbereich (Dashboard-Karten + alle Settings)
			if (UiRenderer.isHovered(mx, my, m.bodyX(), m.listTop(), m.bodyW(), m.listH())) {
				String query = searchBox.getValue().trim().toLowerCase(Locale.ROOT);
				if (query.isEmpty() && (activeCategory == Category.DASHBOARD || activeCategory == Category.XP_SKILLS || activeCategory == Category.MINER_MACRO)) {
					for (ClickRegion region : dashboardClickRegions) {
						if (UiRenderer.isHovered(mx, my, region.x(), region.y(), region.w(), region.h())) {
							playClickSound();
							region.action().run();
							return true;
						}
					}
					if (activeCategory == Category.DASHBOARD) {
						return true;
					}
				}

				List<SettingItem> visible = query.isEmpty()
					? allSettings.stream().filter(s -> s.category() == activeCategory).toList()
					: getFilteredSettings(query);
				int curY = m.listTop() - (int) Math.round(scrollOffset);
				int itemW = m.bodyW() - 8;
				for (SettingItem item : visible) {
					if (item.mouseClicked(mx, my, m.bodyX(), curY, itemW)) {
						playClickSound();
						if (item.isSlider()) {
							activeSlider = item;
						}
						ConfigManager.getInstance().save();
						return true;
					}
					curY += item.height() + 6;
				}
			}
		}

		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			LayoutMetrics m = computeLayout();
			if (draggingScrollbar) {
				updateScrollFromMouse(event.y(), m);
				return true;
			}
			if (activeSlider != null) {
				if (activeSlider.mouseDragged(event.x(), event.y(), m.bodyX(), 0, m.bodyW() - 8)) {
					return true;
				}
			}
		}
		return super.mouseDragged(event, deltaX, deltaY);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (draggingScrollbar) {
			draggingScrollbar = false;
			return true;
		}
		if (activeSlider != null) {
			activeSlider = null;
			ConfigManager.getInstance().save();
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		LayoutMetrics m = computeLayout();
		int maxScroll = Math.max(0, contentHeight - m.listH());
		targetScroll = Math.max(0, Math.min(maxScroll, targetScroll - scrollY * 22.0));
		return true;
	}

	private void updateScrollFromMouse(double my, LayoutMetrics m) {
		int maxScroll = Math.max(0, contentHeight - m.listH());
		double frac = Math.max(0.0, Math.min(1.0, (my - m.listTop()) / (double) Math.max(1, m.listH())));
		targetScroll = frac * maxScroll;
		scrollOffset = targetScroll;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (listeningKeyMapping != null) {
			if (event.key() == InputConstants.KEY_ESCAPE) {
				listeningKeyMapping.setKey(InputConstants.UNKNOWN);
				setNotice("Taste gelöscht: " + Component.translatable(listeningKeyMapping.getName()).getString());
			} else {
				listeningKeyMapping.setKey(InputConstants.getKey(event));
				setNotice("Belegt: " + Component.translatable(listeningKeyMapping.getName()).getString()
					+ " -> " + listeningKeyMapping.getTranslatedKeyMessage().getString());
			}
			KeyMapping.resetMapping();
			minecraft.options.save();
			listeningKeyMapping = null;
			playClickSound();
			return true;
		}
		if (searchBox.isFocused()) {
			if (event.key() == InputConstants.KEY_ESCAPE) {
				searchBox.setFocused(false);
				setFocused(null);
				return true;
			}
			return searchBox.keyPressed(event);
		}
		if (event.key() == InputConstants.KEY_ESCAPE) {
			onClose();
			return true;
		}
		if (System.currentTimeMillis() - openTimeMs > 250L
			&& VeylorSkyClient.getOpenConfigKey() != null
			&& !VeylorSkyClient.getOpenConfigKey().isUnbound()
			&& KeyMappingHelper.isActiveAndMatches(VeylorSkyClient.getOpenConfigKey(), event)) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (searchBox.isFocused()) {
			return searchBox.charTyped(event);
		}
		return super.charTyped(event);
	}

	@Override
	public void onClose() {
		ConfigManager.getInstance().save();
		minecraft.gui.setScreen(parent);
	}

	// --- Factory-Methoden für wiederverwendbare Setting-Karten ---

	private SettingItem toggle(Category cat, String label, String desc, Supplier<Boolean> getter, Consumer<Boolean> setter) {
		String key = cat.name() + ":" + label;
		toggleAnimations.putIfAbsent(key, getter.get() ? 1.0f : 0.0f);
		return new SettingItem() {
			@Override public String label() { return label; }
			@Override public String description() { return desc; }
			@Override public Category category() { return cat; }
			@Override public int height() { return 36; }

			@Override
			public void render(GuiGraphicsExtractor g, int x, int y, int w, int mouseX, int mouseY, float dt) {
				boolean on = getter.get();
				float cur = toggleAnimations.getOrDefault(key, on ? 1.0f : 0.0f);
				float target = on ? 1.0f : 0.0f;
				cur += (target - cur) * (ConfigManager.getInstance().getConfig().animationsEnabled ? 0.28f : 1.0f);
				toggleAnimations.put(key, cur);

				boolean hover = UiRenderer.isHovered(mouseX, mouseY, x, y, w, height());
				UiRenderer.drawGlassCard(g, x, y, w, height(), 6,
					hover ? UiTheme.PANEL_BG_ELEVATED : UiTheme.PANEL_BG_CARD,
					hover ? UiTheme.primaryAccent() : UiTheme.BORDER_SUBTLE);

				g.text(font, font.plainSubstrByWidth(label, w - 58), x + 10, y + 7, UiTheme.TEXT_PRIMARY, false);
				g.text(font, font.plainSubstrByWidth(desc, w - 66), x + 10, y + 20, UiTheme.TEXT_MUTED, false);

				int sw = 32;
				int sh = 16;
				int sx = x + w - sw - 10;
				int sy = y + 10;
				int trackColor = UiTheme.lerpColor(0xFF1E293B, UiTheme.secondaryAccent(), cur);
				UiRenderer.fillRoundedRect(g, sx, sy, sw, sh, 8, trackColor);
				UiRenderer.drawRoundedBorder(g, sx, sy, sw, sh, 8, on ? UiTheme.primaryAccent() : UiTheme.BORDER_SUBTLE);
				int knobX = sx + 2 + Math.round(cur * (sw - 16));
				UiRenderer.fillRoundedRect(g, knobX, sy + 2, 12, 12, 6, UiTheme.TEXT_PRIMARY);
			}

			@Override
			public boolean mouseClicked(double mx, double my, int x, int y, int w) {
				if (UiRenderer.isHovered(mx, my, x, y, w, height())) {
					setter.accept(!getter.get());
					return true;
				}
				return false;
			}
		};
	}

	private SettingItem slider(
		Category cat,
		String label,
		String desc,
		double min,
		double max,
		double step,
		DoubleSupplier getter,
		DoubleConsumer setter,
		java.util.function.DoubleFunction<String> formatter
	) {
		return new SettingItem() {
			@Override public String label() { return label; }
			@Override public String description() { return desc; }
			@Override public Category category() { return cat; }
			@Override public int height() { return 42; }
			@Override public boolean isSlider() { return true; }

			@Override
			public void render(GuiGraphicsExtractor g, int x, int y, int w, int mouseX, int mouseY, float dt) {
				boolean hover = UiRenderer.isHovered(mouseX, mouseY, x, y, w, height());
				UiRenderer.drawGlassCard(g, x, y, w, height(), 6,
					hover ? UiTheme.PANEL_BG_ELEVATED : UiTheme.PANEL_BG_CARD,
					hover ? UiTheme.primaryAccent() : UiTheme.BORDER_SUBTLE);

				double val = getter.getAsDouble();
				String valStr = formatter.apply(val);
				g.text(font, font.plainSubstrByWidth(label, w - 70), x + 10, y + 6, UiTheme.TEXT_PRIMARY, false);
				g.text(font, valStr, x + w - 10 - font.width(valStr), y + 6, UiTheme.primaryAccent(), false);
				g.text(font, font.plainSubstrByWidth(desc, w - 20), x + 10, y + 17, UiTheme.TEXT_MUTED, false);

				int barX = x + 10;
				int barY = y + 30;
				int barW = w - 20;
				float pct = (float) ((val - min) / Math.max(0.0001, max - min));
				UiRenderer.drawProgressBar(g, barX, barY, barW, 5, pct, 0xFF1A283B, UiTheme.secondaryAccent(), UiTheme.primaryAccent());
				int thumbX = barX + Math.round(Math.max(0f, Math.min(1f, pct)) * (barW - 8));
				UiRenderer.fillRoundedRect(g, thumbX, barY - 2, 8, 9, 3, UiTheme.TEXT_PRIMARY);
			}

			private void applyFromMouse(double mx, int x, int w) {
				int barX = x + 10;
				int barW = w - 20;
				double pct = Math.max(0.0, Math.min(1.0, (mx - barX) / (double) barW));
				double raw = min + pct * (max - min);
				double snapped = Math.round(raw / step) * step;
				setter.accept(Math.max(min, Math.min(max, snapped)));
			}

			@Override
			public boolean mouseClicked(double mx, double my, int x, int y, int w) {
				if (UiRenderer.isHovered(mx, my, x, y, w, height())) {
					applyFromMouse(mx, x, w);
					return true;
				}
				return false;
			}

			@Override
			public boolean mouseDragged(double mx, double my, int x, int y, int w) {
				applyFromMouse(mx, x, w);
				return true;
			}
		};
	}

	private SettingItem cycle(
		Category cat,
		String label,
		String desc,
		Supplier<String> getter,
		Consumer<String> setter,
		List<String> options,
		Map<String, String> labels
	) {
		return new SettingItem() {
			@Override public String label() { return label; }
			@Override public String description() { return desc; }
			@Override public Category category() { return cat; }
			@Override public int height() { return 36; }

			@Override
			public void render(GuiGraphicsExtractor g, int x, int y, int w, int mouseX, int mouseY, float dt) {
				boolean hover = UiRenderer.isHovered(mouseX, mouseY, x, y, w, height());
				UiRenderer.drawGlassCard(g, x, y, w, height(), 6,
					hover ? UiTheme.PANEL_BG_ELEVATED : UiTheme.PANEL_BG_CARD,
					hover ? UiTheme.primaryAccent() : UiTheme.BORDER_SUBTLE);

				String cur = getter.get();
				String display = labels.getOrDefault(cur, cur);
				int pw = Math.max(82, font.width(display) + 16);
				g.text(font, font.plainSubstrByWidth(label, w - pw - 22), x + 10, y + 7, UiTheme.TEXT_PRIMARY, false);
				g.text(font, font.plainSubstrByWidth(desc, w - pw - 22), x + 10, y + 20, UiTheme.TEXT_MUTED, false);

				int px = x + w - pw - 10;
				int py = y + 9;
				UiRenderer.drawGlassCard(g, px, py, pw, 18, 4, UiTheme.PANEL_BG_INPUT, UiTheme.secondaryAccent());
				g.centeredText(font, display, px + pw / 2, py + 5, UiTheme.primaryAccent());
			}

			@Override
			public boolean mouseClicked(double mx, double my, int x, int y, int w) {
				if (UiRenderer.isHovered(mx, my, x, y, w, height())) {
					int idx = options.indexOf(getter.get());
					String next = options.get((idx + 1) % options.size());
					setter.accept(next);
					return true;
				}
				return false;
			}
		};
	}

	private SettingItem action(Category cat, String label, String desc, String buttonText, Runnable onClick) {
		return new SettingItem() {
			@Override public String label() { return label; }
			@Override public String description() { return desc; }
			@Override public Category category() { return cat; }
			@Override public int height() { return 36; }

			@Override
			public void render(GuiGraphicsExtractor g, int x, int y, int w, int mouseX, int mouseY, float dt) {
				int btnW = Math.max(88, font.width(buttonText) + 16);
				int bx = x + w - btnW - 10;
				int by = y + 9;
				boolean btnHover = UiRenderer.isHovered(mouseX, mouseY, bx, by, btnW, 18);
				boolean cardHover = UiRenderer.isHovered(mouseX, mouseY, x, y, w, height());

				UiRenderer.drawGlassCard(g, x, y, w, height(), 6,
					cardHover ? UiTheme.PANEL_BG_ELEVATED : UiTheme.PANEL_BG_CARD,
					UiTheme.BORDER_SUBTLE);

				g.text(font, font.plainSubstrByWidth(label, w - btnW - 26), x + 10, y + 7, UiTheme.TEXT_PRIMARY, false);
				g.text(font, font.plainSubstrByWidth(desc, w - btnW - 26), x + 10, y + 20, UiTheme.TEXT_MUTED, false);

				UiRenderer.drawGlassCard(g, bx, by, btnW, 18, 4,
					btnHover ? 0xFF164E63 : 0xFF0F273A,
					btnHover ? UiTheme.primaryAccent() : UiTheme.secondaryAccent());
				g.centeredText(font, buttonText, bx + btnW / 2, by + 5, UiTheme.TEXT_PRIMARY);
			}

			@Override
			public boolean mouseClicked(double mx, double my, int x, int y, int w) {
				int btnW = Math.max(88, font.width(buttonText) + 16);
				int bx = x + w - btnW - 10;
				int by = y + 9;
				if (UiRenderer.isHovered(mx, my, bx, by, btnW, 18)) {
					onClick.run();
					return true;
				}
				return false;
			}
		};
	}

	private SettingItem keybindSetting(Category cat, KeyMapping mapping) {
		return new SettingItem() {
			@Override public String label() { return Component.translatable(mapping.getName()).getString(); }
			@Override public String description() { return findKeyConflictText(mapping); }
			@Override public Category category() { return cat; }
			@Override public int height() { return 36; }

			@Override
			public void render(GuiGraphicsExtractor g, int x, int y, int w, int mouseX, int mouseY, float dt) {
				boolean isListening = listeningKeyMapping == mapping;
				boolean unbound = mapping.isUnbound();
				String conflict = findKeyConflictText(mapping);
				boolean hasConflict = !conflict.startsWith("Kein Konflikt");

				int clearW = 20;
				int keyBtnW = 94;
				int clearX = x + w - clearW - 10;
				int keyBtnX = clearX - keyBtnW - 4;
				int by = y + 9;

				boolean cardHover = UiRenderer.isHovered(mouseX, mouseY, x, y, w, height());
				boolean keyHover = UiRenderer.isHovered(mouseX, mouseY, keyBtnX, by, keyBtnW, 18);
				boolean clearHover = UiRenderer.isHovered(mouseX, mouseY, clearX, by, clearW, 18);

				UiRenderer.drawGlassCard(g, x, y, w, height(), 6,
					cardHover ? UiTheme.PANEL_BG_ELEVATED : UiTheme.PANEL_BG_CARD,
					isListening ? UiTheme.primaryAccent() : UiTheme.BORDER_SUBTLE);

				String title = Component.translatable(mapping.getName()).getString();
				g.text(font, font.plainSubstrByWidth(title, w - keyBtnW - clearW - 34), x + 10, y + 7, UiTheme.TEXT_PRIMARY, false);
				g.text(font, font.plainSubstrByWidth(conflict, w - keyBtnW - clearW - 34), x + 10, y + 20,
					hasConflict ? UiTheme.WARNING : UiTheme.TEXT_MUTED, false);

				String keyText = isListening
					? "> Taste drücken <"
					: (unbound ? "Unbelegt" : mapping.getTranslatedKeyMessage().getString());
				int border = isListening ? UiTheme.primaryAccent()
					: (hasConflict ? UiTheme.DANGER : (keyHover ? UiTheme.primaryAccent() : UiTheme.secondaryAccent()));
				int bg = isListening ? 0xFF155E75 : (keyHover ? 0xFF164E63 : UiTheme.PANEL_BG_INPUT);
				UiRenderer.drawGlassCard(g, keyBtnX, by, keyBtnW, 18, 4, bg, border);
				int textColor = isListening ? UiTheme.GOLD : (hasConflict ? UiTheme.WARNING : (unbound ? UiTheme.TEXT_MUTED : UiTheme.TEXT_PRIMARY));
				g.centeredText(font, font.plainSubstrByWidth(keyText, keyBtnW - 8), keyBtnX + keyBtnW / 2, by + 5, textColor);

				UiRenderer.drawGlassCard(g, clearX, by, clearW, 18, 4,
					clearHover ? 0x66EF4444 : UiTheme.PANEL_BG_INPUT,
					clearHover ? UiTheme.DANGER : UiTheme.BORDER_SUBTLE);
				g.centeredText(font, "✕", clearX + clearW / 2, by + 5, unbound ? UiTheme.TEXT_MUTED : UiTheme.TEXT_SECONDARY);
			}

			@Override
			public boolean mouseClicked(double mx, double my, int x, int y, int w) {
				int clearW = 20;
				int keyBtnW = 94;
				int clearX = x + w - clearW - 10;
				int keyBtnX = clearX - keyBtnW - 4;
				int by = y + 9;
				if (UiRenderer.isHovered(mx, my, clearX, by, clearW, 18)) {
					mapping.setKey(InputConstants.UNKNOWN);
					KeyMapping.resetMapping();
					minecraft.options.save();
					listeningKeyMapping = null;
					setNotice("Belegung entfernt: " + label());
					return true;
				}
				if (UiRenderer.isHovered(mx, my, keyBtnX, by, keyBtnW, 18)) {
					listeningKeyMapping = mapping;
					setNotice("Drücke eine Taste / Maustaste (ESC = Unbelegt)");
					return true;
				}
				return false;
			}
		};
	}

	private String findKeyConflictText(KeyMapping target) {
		if (target.isUnbound()) {
			return "Kein Konflikt (Unbelegt — frei wählbar)";
		}
		if (minecraft == null || minecraft.options == null || minecraft.options.keyMappings == null) {
			return "Kein Konflikt";
		}
		List<String> conflicts = new ArrayList<>();
		for (KeyMapping other : minecraft.options.keyMappings) {
			if (other == target || other.isUnbound()) {
				continue;
			}
			if (other.same(target)) {
				conflicts.add(Component.translatable(other.getName()).getString());
			}
		}
		if (conflicts.isEmpty()) {
			return "Kein Konflikt • Unterstützt Tastatur & Maus";
		}
		return "Konflikt mit: " + String.join(", ", conflicts);
	}
}
