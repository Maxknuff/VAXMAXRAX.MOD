package com.veylorsky.client.core;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.veylorsky.client.VeylorSkyClient;
import com.veylorsky.client.ui.HudEditorScreen;
import com.veylorsky.client.ui.QuickMenuScreen;
import com.veylorsky.client.ui.VeylorConfigScreen;
import com.veylorsky.config.ConfigManager;
import com.veylorsky.economy.PriceCache;
import com.veylorsky.economy.ProfitTracker;
import com.veylorsky.skyblock.DungeonTracker;
import com.veylorsky.skyblock.SkillTracker;
import com.veylorsky.util.NumberFormatter;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.nio.file.Path;

/**
 * Registriert Client-Befehle (/veylor, /vs, /veylorsky) für direkten Zugriff auf Menüs, HUD-Editor und Status.
 */
public final class VeylorCommands {
	public void register() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> {
			registerRoot(dispatcher, "veylor");
			registerRoot(dispatcher, "vs");
			registerRoot(dispatcher, "veylorsky");
		});
	}

	private void registerRoot(CommandDispatcher<FabricClientCommandSource> dispatcher, String name) {
		LiteralArgumentBuilder<FabricClientCommandSource> root = ClientCommands.literal(name)
			.executes(ctx -> {
				VeylorSkyClient.scheduleScreenOpen(() -> new VeylorConfigScreen(null));
				return 1;
			})
			.then(ClientCommands.literal("hud").executes(ctx -> {
				VeylorSkyClient.scheduleScreenOpen(() -> new HudEditorScreen(null));
				return 1;
			}))
			.then(ClientCommands.literal("quick").executes(ctx -> {
				VeylorSkyClient.scheduleScreenOpen(() -> new QuickMenuScreen(null));
				return 1;
			}))
			.then(ClientCommands.literal("status").executes(ctx -> {
				VeylorServerDetector det = VeylorServerDetector.getInstance();
				ProfitTracker profit = ProfitTracker.getInstance();
				var sb = LiveGameDataTracker.getInstance().getScoreboardData();
				String coins = sb.coins() != null ? NumberFormatter.formatExactCoins(sb.coins()) : "-";
				ctx.getSource().sendFeedback(Component.literal("§b[VeylorSky] §fModus: §a" + det.getCurrentMode().getDisplayName()
					+ " §7| Coins: §6" + coins
					+ " §7| Features: " + (det.areServerFeaturesActive() ? "§aAktiv" : "§ePausiert")
					+ " §7| Preis-Cache: §b" + PriceCache.getInstance().size()
					+ " §7| Profit: §6" + NumberFormatter.formatSignedCoins(profit.getNetProfit())
					+ " §7| Skills: §b" + SkillTracker.getInstance().getAllSkills().size()));
				return 1;
			}))
			.then(ClientCommands.literal("debug")
				.then(ClientCommands.literal("scoreboard").executes(ctx -> {
					var live = LiveGameDataTracker.getInstance();
					live.logDiagnosticSnapshotNow("/vs debug scoreboard");
					var snap = live.getDiagnosticSnapshot();
					ctx.getSource().sendFeedback(Component.literal("§b[VeylorSky] §fScoreboard-Diagnose: Quelle=§b" + snap.sourceSlot()
						+ " §f| Obj=§e" + snap.objectiveName()
						+ " §f| Zeilen=§b" + snap.lines().size()
						+ " §f| Coins=§6" + (snap.parsedCoins() != null ? NumberFormatter.formatExactCoins(snap.parsedCoins()) : "Keine")
						+ " §7(" + snap.coinReason() + ")"));
					for (var l : snap.lines()) {
						ctx.getSource().sendFeedback(Component.literal("§7#" + l.index() + " [" + l.teamName() + "/" + l.formatType() + "] §f"
							+ com.veylorsky.util.GermanNumberParser.stripFormatting(l.combinedLine())));
					}
					return 1;
				})))
			.then(ClientCommands.literal("backup").executes(ctx -> {
				try {
					Path p = ConfigManager.getInstance().exportBackup(null);
					ctx.getSource().sendFeedback(Component.literal("§b[VeylorSky] §aBackup gespeichert: §f" + p.getFileName()));
				} catch (Exception e) {
					ctx.getSource().sendError(Component.literal("Backup fehlgeschlagen: " + e.getMessage()).withStyle(ChatFormatting.RED));
				}
				return 1;
			}))
			.then(ClientCommands.literal("dungeon")
				.then(ClientCommands.literal("start").executes(ctx -> {
					DungeonTracker.getInstance().startRun("Manueller Run");
					ctx.getSource().sendFeedback(Component.literal("§b[VeylorSky] §aDungeon-Timer gestartet."));
					return 1;
				}))
				.then(ClientCommands.literal("stop").executes(ctx -> {
					DungeonTracker.getInstance().endRun(true);
					ctx.getSource().sendFeedback(Component.literal("§b[VeylorSky] §eDungeon-Timer beendet."));
					return 1;
				})));

		dispatcher.register(root);
	}
}
